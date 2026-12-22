package com.nt118.quizarena.data;

import android.content.Context;

import com.google.firebase.firestore.FirebaseFirestore;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Nạp tự động 50 bộ đề đa thể loại lên Cloud Firestore (kho đề Online) nếu trên server chưa đủ.
 * Lưu ý quan trọng:
 * - Lớp này CHỈ chạy khi thiết bị đang có kết nối mạng và truy vấn trực tiếp Server thành công.
 * - KHÔNG BAO GIỜ trả kho đề này khi ngoại tuyến; khi tắt mạng, người dùng chỉ thấy các bộ đề đã lưu về SQLite.
 */
public final class OnlineCatalogSeeder {

    private static final String ASSET_PATH = "online_quiz_catalog_50.json";
    private static final AtomicBoolean SEED_IN_PROGRESS = new AtomicBoolean(false);
    private static volatile boolean seededThisSession = false;

    private OnlineCatalogSeeder() {}

    public interface SeedCallback {
        void onComplete(List<QuizSet> addedQuizzes);
    }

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
     * Kiểm tra danh sách bộ đề hiện có trên Cloud Firestore Server;
     * nếu còn thiếu bộ đề nào trong 50 bộ đề kho Online thì đồng bộ hàng loạt lên Firestore.
     */
    public static void seedMissingToCloud(Context context, List<QuizSet> currentServerQuizzes, SeedCallback callback) {
        if (seededThisSession || !SEED_IN_PROGRESS.compareAndSet(false, true)) {
            if (callback != null) callback.onComplete(new ArrayList<>());
            return;
        }

        Set<String> existingIds = new HashSet<>();
        if (currentServerQuizzes != null) {
            for (QuizSet q : currentServerQuizzes) {
                if (q != null && q.getId() != null) {
                    existingIds.add(q.getId());
                }
            }
        }

        List<QuizSet> catalog = loadCatalogTemplate(context);
        List<QuizSet> missing = new ArrayList<>();
        for (QuizSet item : catalog) {
            if (item != null && item.getId() != null && !existingIds.contains(item.getId())) {
                missing.add(item);
            }
        }

        if (missing.isEmpty()) {
            seededThisSession = true;
            SEED_IN_PROGRESS.set(false);
            if (callback != null) callback.onComplete(new ArrayList<>());
            return;
        }

        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            WriteBatch batch = db.batch();
            for (QuizSet item : missing) {
                batch.set(db.collection(FirebaseRepository.COL_QUIZ_SETS).document(item.getId()), item);
            }
            batch.commit()
                    .addOnSuccessListener(unused -> {
                        seededThisSession = true;
                        SEED_IN_PROGRESS.set(false);
                        if (callback != null) callback.onComplete(missing);
                    })
                    .addOnFailureListener(err -> {
                        SEED_IN_PROGRESS.set(false);
                        if (callback != null) callback.onComplete(new ArrayList<>());
                    });
        } catch (Exception e) {
            SEED_IN_PROGRESS.set(false);
            if (callback != null) callback.onComplete(new ArrayList<>());
        }
    }
}
