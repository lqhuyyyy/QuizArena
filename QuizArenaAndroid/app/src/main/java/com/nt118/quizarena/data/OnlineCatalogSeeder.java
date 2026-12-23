package com.nt118.quizarena.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nt118.quizarena.model.QuizSet;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Nạp tự động 200 bộ đề đa thể loại (10 chủ đề × 20 bộ đề) lên Cloud Firestore (kho đề Online)
 * nếu trên server chưa đủ.
 * Tối ưu chi phí đọc Firestore:
 * - Chỉ kiểm tra duy nhất 1 document mốc (catalog_200) bằng Source.SERVER (tốn đúng 1 read).
 * - Ghi hàng loạt theo từng lô 50 bộ đề (WriteBatch) và đánh dấu đã nạp trong SharedPreferences.
 * - KHÔNG BAO GIỜ trả kho đề này khi ngoại tuyến; khi tắt mạng, người dùng chỉ thấy các đề đã lưu về SQLite.
 */
public final class OnlineCatalogSeeder {

    public static final String ASSET_PATH = "online_quiz_catalog_200.json";
    private static final String SENTINEL_DOC_ID = "catalog_200";
    private static final String PREFS_NAME = "quizarena_catalog_seed";
    private static final String KEY_SEEDED_V200 = "seeded_v200";
    private static final int BATCH_CHUNK_SIZE = 50;

    private static final AtomicBoolean SEED_IN_PROGRESS = new AtomicBoolean(false);
    private static volatile boolean seededThisSession = false;

    private OnlineCatalogSeeder() {}

    public static List<QuizSet> loadCatalogTemplate(Context context) {
        try (InputStream is = context.getApplicationContext().getAssets().open(ASSET_PATH);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            Type listType = new TypeToken<List<QuizSet>>() {}.getType();
            List<QuizSet> parsed = new Gson().fromJson(sb.toString(), listType);
            return parsed != null ? parsed : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * Đảm bảo kho 200 bộ đề Online đã tồn tại trên Firestore Server mà không tốn lượt đọc thừa.
     */
    public static void ensureCatalogSeededToCloud(Context context, Runnable onDone) {
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (seededThisSession || prefs.getBoolean(KEY_SEEDED_V200, false)) {
            seededThisSession = true;
            if (onDone != null) onDone.run();
            return;
        }
        if (!SEED_IN_PROGRESS.compareAndSet(false, true)) {
            if (onDone != null) onDone.run();
            return;
        }

        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            // Kiểm tra duy nhất 1 document mốc (catalog_200) từ Server (chỉ tốn 1 read)
            db.collection(FirebaseRepository.COL_QUIZ_SETS)
                    .document(SENTINEL_DOC_ID)
                    .get(Source.SERVER)
                    .addOnSuccessListener(doc -> {
                        if (doc != null && doc.exists()) {
                            prefs.edit().putBoolean(KEY_SEEDED_V200, true).apply();
                            seededThisSession = true;
                            SEED_IN_PROGRESS.set(false);
                            if (onDone != null) onDone.run();
                            return;
                        }
                        List<QuizSet> catalog = loadCatalogTemplate(appCtx);
                        if (catalog.isEmpty()) {
                            SEED_IN_PROGRESS.set(false);
                            if (onDone != null) onDone.run();
                            return;
                        }
                        commitChunksRecursive(db, catalog, 0, prefs, onDone);
                    })
                    .addOnFailureListener(err -> {
                        SEED_IN_PROGRESS.set(false);
                        if (onDone != null) onDone.run();
                    });
        } catch (Exception e) {
            SEED_IN_PROGRESS.set(false);
            if (onDone != null) onDone.run();
        }
    }

    private static void commitChunksRecursive(FirebaseFirestore db, List<QuizSet> catalog, int startIndex,
                                              SharedPreferences prefs, Runnable onDone) {
        if (startIndex >= catalog.size()) {
            prefs.edit().putBoolean(KEY_SEEDED_V200, true).apply();
            seededThisSession = true;
            SEED_IN_PROGRESS.set(false);
            if (onDone != null) onDone.run();
            return;
        }
        int end = Math.min(startIndex + BATCH_CHUNK_SIZE, catalog.size());
        WriteBatch batch = db.batch();
        for (int i = startIndex; i < end; i++) {
            QuizSet item = catalog.get(i);
            if (item != null && item.getId() != null) {
                batch.set(db.collection(FirebaseRepository.COL_QUIZ_SETS).document(item.getId()), item);
            }
        }
        batch.commit()
                .addOnSuccessListener(unused -> commitChunksRecursive(db, catalog, end, prefs, onDone))
                .addOnFailureListener(err -> {
                    SEED_IN_PROGRESS.set(false);
                    if (onDone != null) onDone.run();
                });
    }
}
