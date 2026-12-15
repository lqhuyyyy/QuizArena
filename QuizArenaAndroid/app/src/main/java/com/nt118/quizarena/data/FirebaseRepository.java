package com.nt118.quizarena.data;

import android.content.Context;

import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.UserProfile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Tầng Core Dùng Chung: Quản lý dữ liệu chính trên Google Cloud Firestore.
 * Tự động nhận diện trạng thái cấu hình Firebase:
 * - Nếu đã có app/google-services.json: Đọc/ghi trực tiếp lên Cloud Firestore (collections: users, quiz_sets, attempts).
 * - Nếu chưa có google-services.json: Chuyển mượt sang kho dữ liệu mẫu trong RAM để cả 2 thành viên code & test không bị chặn!
 */
public class FirebaseRepository {
    public static final String COL_USERS = "users";
    public static final String COL_QUIZ_SETS = "quiz_sets";
    public static final String COL_ATTEMPTS = "attempts";

    private static FirebaseRepository instance;
    private final List<QuizSet> fallbackQuizSets = new ArrayList<>();
    private final List<QuizAttempt> fallbackAttempts = new ArrayList<>();

    public interface DataCallback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    private FirebaseRepository() {
        seedFallbackData();
    }

    public static synchronized FirebaseRepository getInstance() {
        if (instance == null) {
            instance = new FirebaseRepository();
        }
        return instance;
    }

    public boolean isFirebaseConfigured(Context context) {
        try {
            return !FirebaseApp.getApps(context.getApplicationContext()).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    public void saveUserProfile(Context context, UserProfile profile, DataCallback<UserProfile> callback) {
        if (!isFirebaseConfigured(context)) {
            if (callback != null) callback.onSuccess(profile);
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(COL_USERS)
                .document(profile.getUid())
                .set(profile)
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess(profile);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onError(e.getMessage());
                });
    }

    public void fetchQuizSets(Context context, DataCallback<List<QuizSet>> callback) {
        if (!isFirebaseConfigured(context)) {
            callback.onSuccess(new ArrayList<>(fallbackQuizSets));
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(COL_QUIZ_SETS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<QuizSet> result = new ArrayList<>();
                    for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                        QuizSet set = doc.toObject(QuizSet.class);
                        if (set != null) {
                            set.setId(doc.getId());
                            result.add(set);
                        }
                    }
                    if (result.isEmpty()) {
                        result.addAll(fallbackQuizSets);
                    }
                    callback.onSuccess(result);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void saveQuizSet(Context context, QuizSet quizSet, DataCallback<QuizSet> callback) {
        if (quizSet.getId() == null || quizSet.getId().isEmpty()) {
            quizSet.setId("quiz_" + UUID.randomUUID().toString().substring(0, 8));
        }
        if (quizSet.getCreatedAt() == 0L) {
            quizSet.setCreatedAt(System.currentTimeMillis());
        }

        if (!isFirebaseConfigured(context)) {
            fallbackQuizSets.add(0, quizSet);
            callback.onSuccess(quizSet);
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(COL_QUIZ_SETS)
                .document(quizSet.getId())
                .set(quizSet)
                .addOnSuccessListener(unused -> callback.onSuccess(quizSet))
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void deleteQuizSet(Context context, String quizId, DataCallback<Void> callback) {
        if (quizId == null || quizId.trim().isEmpty()) {
            if (callback != null) callback.onError("ID bộ đề không hợp lệ.");
            return;
        }
        if (!isFirebaseConfigured(context)) {
            fallbackQuizSets.removeIf(q -> quizId.equals(q.getId()));
            if (callback != null) callback.onSuccess(null);
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(COL_QUIZ_SETS)
                .document(quizId)
                .delete()
                .addOnSuccessListener(unused -> {
                    fallbackQuizSets.removeIf(q -> quizId.equals(q.getId()));
                    if (callback != null) callback.onSuccess(null);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onError(e.getMessage());
                });
    }

    public void fetchUserTotalScore(Context context, String uid, DataCallback<Integer> callback) {
        if (callback == null) return;
        if (uid == null || uid.trim().isEmpty() || !isFirebaseConfigured(context)) {
            callback.onSuccess(0);
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(COL_USERS)
                .document(uid)
                .get()
                .addOnSuccessListener(doc -> {
                    Long score = doc.getLong("totalScore");
                    callback.onSuccess(score != null ? score.intValue() : 0);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void saveAttempt(Context context, QuizAttempt attempt, DataCallback<QuizAttempt> callback) {
        if (attempt.getId() == null || attempt.getId().isEmpty()) {
            attempt.setId("att_" + UUID.randomUUID().toString().substring(0, 8));
        }
        if (attempt.getCompletedAt() == 0L) {
            attempt.setCompletedAt(System.currentTimeMillis());
        }

        if (!isFirebaseConfigured(context)) {
            fallbackAttempts.add(0, attempt);
            if (callback != null) callback.onSuccess(attempt);
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(COL_ATTEMPTS)
                .document(attempt.getId())
                .set(attempt)
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess(attempt);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onError(e.getMessage());
                });
    }

    public void fetchUserAttempts(Context context, String userUid, DataCallback<List<QuizAttempt>> callback) {
        if (!isFirebaseConfigured(context)) {
            callback.onSuccess(new ArrayList<>(fallbackAttempts));
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(COL_ATTEMPTS)
                .whereEqualTo("userUid", userUid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<QuizAttempt> list = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        QuizAttempt item = doc.toObject(QuizAttempt.class);
                        if (item != null) list.add(item);
                    }
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public QuizSet getDefaultSeedQuiz() {
        return fallbackQuizSets.get(0);
    }

    private void seedFallbackData() {
        List<Question> netQuestions = Arrays.asList(
                new Question(
                        "Giao thức nào thuộc tầng Giao vận (Transport Layer) đảm bảo truyền dữ liệu tin cậy có bắt tay 3 bước?",
                        Arrays.asList("UDP", "TCP", "ICMP", "ARP"),
                        1,
                        "TCP thiết lập kết nối qua 3 bước SYN -> SYN-ACK -> ACK và kiểm soát lỗi, thứ tự gói tin.",
                        15
                ),
                new Question(
                        "Trong Android, thư viện nào thường dùng để ánh xạ HTTP RESTful API JSON sang đối tượng Java?",
                        Arrays.asList("Retrofit 2 + Gson", "SQLiteOpenHelper", "MediaPlayer", "SensorManager"),
                        0,
                        "Retrofit 2 kết hợp GsonConverterFactory tự động tuần tự hóa / giải tuần tự hóa JSON.",
                        15
                ),
                new Question(
                        "Khi kết nối LDPlayer với Server trên máy tính qua lệnh adb reverse tcp:3000 tcp:3000, App gọi địa chỉ nào?",
                        Arrays.asList("http://127.0.0.1:3000/", "http://0.0.0.0:21/", "ftp://localhost/", "ws://255.255.255.255/"),
                        0,
                        "Cơ chế adb reverse chuyển tiếp lưu lượng cổng 3000 trên loopback của thiết bị về thẳng cổng 3000 của PC.",
                        15
                )
        );

        fallbackQuizSets.add(new QuizSet(
                "seed_nt118_network",
                "sv1_huy",
                "Lê Quang Huy",
                "Ôn tập Lập trình Mạng & Di động NT118",
                "Bộ đề mẫu có sẵn giúp Thành viên 1 & Thành viên 2 (Nguyễn Thái Hùng) test độc lập ngay sau khi git clone.",
                "medium",
                netQuestions
        ));
    }
}
