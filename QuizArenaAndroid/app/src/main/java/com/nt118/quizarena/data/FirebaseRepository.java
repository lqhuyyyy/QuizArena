package com.nt118.quizarena.data;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    public static final String SUBCOL_SAVED_QUIZZES = "saved_quizzes";

    public static final class UserAccountState {
        public final int totalScore;
        public final Boolean darkMode;
        public final String avatarUrl;

        public UserAccountState(int totalScore, Boolean darkMode) {
            this(totalScore, darkMode, null);
        }

        public UserAccountState(int totalScore, Boolean darkMode, String avatarUrl) {
            this.totalScore = totalScore;
            this.darkMode = darkMode;
            this.avatarUrl = avatarUrl;
        }
    }

    private static FirebaseRepository instance;
    private final List<QuizSet> fallbackQuizSets = new ArrayList<>();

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

    public boolean isNetworkAvailable(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                    .getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return true;
        }
    }

    public static final int DEFAULT_PAGE_SIZE = 20;

    public static final class QuizPageResult {
        public final List<QuizSet> quizzes;
        public final DocumentSnapshot lastVisible;
        public final boolean hasMore;

        public QuizPageResult(List<QuizSet> quizzes, DocumentSnapshot lastVisible, boolean hasMore) {
            this.quizzes = quizzes != null ? quizzes : new ArrayList<>();
            this.lastVisible = lastVisible;
            this.hasMore = hasMore;
        }
    }

    /**
     * Định dạng nhãn số lượng bộ đề ở Trang chủ:
     * Mục "Tất cả" khi trực tuyến và kho lớn (còn trang hoặc >= 100 đề) hiển thị gọn "100+ bộ đề".
     */
    public static String formatAllTabCountLabel(int visibleCount, boolean isOnlineAllTab, boolean hasMore) {
        if (isOnlineAllTab && (hasMore || visibleCount >= 100)) {
            return "100+ bộ đề";
        }
        return Math.max(0, visibleCount) + " bộ đề";
    }

    public void fetchQuizSetsPage(Context context, DocumentSnapshot startAfter, int pageSize,
                                  DataCallback<QuizPageResult> callback) {
        fetchQuizSetsByFilter(context, "ALL", "", startAfter, pageSize, callback);
    }

    /**
     * Phân trang kho đề Online trực tiếp từ Server (Source.SERVER) — chỉ đọc 20 bộ đề mỗi lượt cuộn,
     * không tạo truy vấn cần composite index và tuyệt đối không trả đề Online khi tắt mạng.
     */
    public void fetchQuizSetsByFilter(Context context, String filterKey, String userUid,
                                      DocumentSnapshot startAfter, int pageSize,
                                      DataCallback<QuizPageResult> callback) {
        if (!isNetworkAvailable(context)) {
            callback.onError("Không có kết nối mạng.");
            return;
        }
        int safePageSize = Math.max(1, pageSize);
        if (!isFirebaseConfigured(context)) {
            List<QuizSet> copy = new ArrayList<>(fallbackQuizSets);
            callback.onSuccess(new QuizPageResult(copy, null, false));
            return;
        }

        Runnable executeQuery = () -> {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            String mode = filterKey != null ? filterKey.toUpperCase(java.util.Locale.US) : "ALL";

            if ("MINE".equals(mode)) {
                db.collection(COL_QUIZ_SETS)
                        .whereEqualTo("creatorUid", userUid != null ? userUid : "")
                        .get(Source.SERVER)
                        .addOnSuccessListener(snap -> {
                            List<QuizSet> items = parseQuizSnapshots(context, snap.getDocuments());
                            items.sort((a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                            callback.onSuccess(new QuizPageResult(items, null, false));
                        })
                        .addOnFailureListener(e -> callback.onError(e.getMessage()));
                return;
            }

            if ("HARD".equals(mode)) {
                Query q = db.collection(COL_QUIZ_SETS)
                        .whereEqualTo("difficulty", "hard")
                        .limit(safePageSize);
                if (startAfter != null) {
                    q = q.startAfter(startAfter);
                }
                q.get(Source.SERVER)
                        .addOnSuccessListener(snap -> {
                            List<DocumentSnapshot> docs = snap.getDocuments();
                            List<QuizSet> items = parseQuizSnapshots(context, docs);
                            DocumentSnapshot last = docs.isEmpty() ? startAfter : docs.get(docs.size() - 1);
                            callback.onSuccess(new QuizPageResult(items, last, docs.size() >= safePageSize));
                        })
                        .addOnFailureListener(e -> callback.onError(e.getMessage()));
                return;
            }

            // Mục ALL hoặc AI: truy vấn theo createdAt DESC (single-field index mặc định), mỗi lượt 20-30 doc
            int queryLimit = "AI".equals(mode) ? Math.max(safePageSize, 30) : safePageSize;
            Query q = db.collection(COL_QUIZ_SETS)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(queryLimit);
            if (startAfter != null) {
                q = q.startAfter(startAfter);
            }
            q.get(Source.SERVER)
                    .addOnSuccessListener(snap -> {
                        List<DocumentSnapshot> docs = snap.getDocuments();
                        List<QuizSet> items = parseQuizSnapshots(context, docs);
                        if ("AI".equals(mode)) {
                            List<QuizSet> aiOnly = new ArrayList<>();
                            for (QuizSet quiz : items) {
                                String gen = quiz.getGeneratedBy() != null
                                        ? quiz.getGeneratedBy().toLowerCase(java.util.Locale.US) : "";
                                if (gen.contains("ai") || gen.contains("gemini") || gen.contains("fallback")) {
                                    aiOnly.add(quiz);
                                }
                            }
                            items = aiOnly;
                        }
                        DocumentSnapshot last = docs.isEmpty() ? startAfter : docs.get(docs.size() - 1);
                        callback.onSuccess(new QuizPageResult(items, last, docs.size() >= queryLimit));
                    })
                    .addOnFailureListener(e -> callback.onError(e.getMessage()));
        };

        if (startAfter == null) {
            OnlineCatalogSeeder.ensureCatalogSeededToCloud(context, executeQuery);
        } else {
            executeQuery.run();
        }
    }

    private List<QuizSet> parseQuizSnapshots(Context context, List<DocumentSnapshot> docs) {
        List<QuizSet> result = new ArrayList<>();
        if (docs == null) return result;
        for (DocumentSnapshot doc : docs) {
            QuizSet set = doc.toObject(QuizSet.class);
            if (set != null) {
                set.setId(doc.getId());
                OnlineCatalogSeeder.enrichOfficialCatalogIfNeeded(context, set);
                result.add(set);
            }
        }
        return result;
    }

    public void fetchQuizSets(Context context, DataCallback<List<QuizSet>> callback) {
        if (!isNetworkAvailable(context)) {
            callback.onError("Không có kết nối mạng.");
            return;
        }
        if (!isFirebaseConfigured(context)) {
            callback.onSuccess(new ArrayList<>(fallbackQuizSets));
            return;
        }
        OnlineCatalogSeeder.ensureCatalogSeededToCloud(context, () ->
                FirebaseFirestore.getInstance()
                        .collection(COL_QUIZ_SETS)
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .get(Source.SERVER)
                        .addOnSuccessListener(querySnapshot ->
                                callback.onSuccess(parseQuizSnapshots(context, querySnapshot.getDocuments())))
                        .addOnFailureListener(e -> callback.onError(e.getMessage()))
        );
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
        fetchUserAccountState(context, uid, new DataCallback<UserAccountState>() {
            @Override
            public void onSuccess(UserAccountState state) {
                callback.onSuccess(state != null ? state.totalScore : 0);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /**
     * Chỉ cộng XP cho chế độ Đấu trường trực tiếp (ARENA); Solo & Offline chỉ lưu lịch sử ôn luyện.
     */
    public static boolean shouldAwardXp(QuizAttempt attempt) {
        return attempt != null
                && "ARENA".equalsIgnoreCase(attempt.getMode())
                && attempt.getScore() > 0;
    }

    /**
     * Tính tổng XP hợp lệ từ danh sách lượt làm bài (chỉ tính chế độ ARENA).
     */
    public static int sumArenaXp(List<QuizAttempt> attempts) {
        if (attempts == null) return 0;
        int total = 0;
        for (QuizAttempt attempt : attempts) {
            if (shouldAwardXp(attempt)) {
                total += attempt.getScore();
            }
        }
        return total;
    }

    /**
     * Đọc trạng thái tài khoản trên Cloud Firestore (tổng XP từ Đấu trường ARENA + chế độ Dark Mode).
     * Đồng thời tự đồng bộ lại users/{uid}.totalScore nếu bị lệch với tổng XP các trận ARENA.
     */
    public void fetchUserAccountState(Context context, String uid, DataCallback<UserAccountState> callback) {
        if (callback == null) return;
        if (isLocalOnlyUid(uid) || !isFirebaseConfigured(context)) {
            int localArenaXp = sumArenaXp(new OfflineQuizDbHelper(context).getOfflineAttempts(uid));
            callback.onSuccess(new UserAccountState(localArenaXp, null));
            return;
        }
        retryPendingAttempts(context, uid);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection(COL_USERS)
                .document(uid)
                .get()
                .addOnSuccessListener(doc -> {
                    Long storedScoreObj = doc.getLong("totalScore");
                    int storedScore = storedScoreObj != null ? storedScoreObj.intValue() : 0;
                    Boolean darkMode = doc.contains("darkMode") ? doc.getBoolean("darkMode") : null;
                    String avatarUrl = doc.getString("avatarUrl");

                    fetchUserAttempts(context, uid, new DataCallback<List<QuizAttempt>>() {
                        @Override
                        public void onSuccess(List<QuizAttempt> attempts) {
                            int arenaXp = sumArenaXp(attempts);
                            callback.onSuccess(new UserAccountState(arenaXp, darkMode, avatarUrl));
                            if (storedScore != arenaXp) {
                                Map<String, Object> sync = new HashMap<>();
                                sync.put("uid", uid);
                                sync.put("totalScore", arenaXp);
                                db.collection(COL_USERS).document(uid).set(sync, SetOptions.merge());
                            }
                        }

                        @Override
                        public void onError(String message) {
                            int pendingArenaXp = sumArenaXp(new OfflineQuizDbHelper(context).getPendingAttempts(uid));
                            callback.onSuccess(new UserAccountState(Math.max(storedScore, pendingArenaXp), darkMode, avatarUrl));
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    int pendingArenaXp = sumArenaXp(new OfflineQuizDbHelper(context).getPendingAttempts(uid));
                    if (pendingArenaXp > 0) {
                        callback.onSuccess(new UserAccountState(pendingArenaXp, null));
                    } else {
                        callback.onError(e.getMessage());
                    }
                });
    }

    /**
     * Đồng bộ cài đặt Dark Mode của tài khoản lên Cloud Firestore (users/{uid}.darkMode).
     */
    public void saveUserDarkMode(Context context, String uid, boolean darkMode) {
        if (isLocalOnlyUid(uid) || !isFirebaseConfigured(context)) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("uid", uid);
        updates.put("darkMode", darkMode);
        FirebaseFirestore.getInstance()
                .collection(COL_USERS)
                .document(uid)
                .set(updates, SetOptions.merge());
    }

    /**
     * Lưu một bộ đề vào danh sách đã lưu riêng của tài khoản trên Cloud Firestore.
     * Thử subcollection users/{uid}/saved_quizzes/{quizId}; nếu Rules chưa mở subcollection (PERMISSION_DENIED),
     * tự động fallback lưu gọn trong field savedQuizzesMap của document users/{uid}.
     */
    public void saveUserSavedQuiz(Context context, String uid, QuizSet quizSet, DataCallback<QuizSet> callback) {
        if (quizSet == null || quizSet.getId() == null || quizSet.getId().trim().isEmpty()) {
            if (callback != null) callback.onError("Bộ đề không hợp lệ.");
            return;
        }
        if (isLocalOnlyUid(uid) || !isFirebaseConfigured(context)) {
            if (callback != null) callback.onSuccess(quizSet);
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection(COL_USERS)
                .document(uid)
                .collection(SUBCOL_SAVED_QUIZZES)
                .document(quizSet.getId())
                .set(quizSet)
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess(quizSet);
                })
                .addOnFailureListener(e -> {
                    if (isPermissionDenied(e)) {
                        saveSavedQuizInUserDoc(db, uid, quizSet, callback);
                    } else if (callback != null) {
                        callback.onError(e.getMessage());
                    }
                });
    }

    private void saveSavedQuizInUserDoc(FirebaseFirestore db, String uid, QuizSet quizSet, DataCallback<QuizSet> callback) {
        Map<String, Object> nested = new HashMap<>();
        nested.put(quizSet.getId(), new Gson().toJson(quizSet));
        Map<String, Object> payload = new HashMap<>();
        payload.put("uid", uid);
        payload.put("savedQuizzesMap", nested);
        db.collection(COL_USERS)
                .document(uid)
                .set(payload, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess(quizSet);
                })
                .addOnFailureListener(err -> {
                    if (callback != null) callback.onError(err.getMessage());
                });
    }

    /**
     * Xóa bộ đề khỏi danh sách đã lưu riêng của tài khoản trên Cloud Firestore.
     */
    public void deleteUserSavedQuiz(Context context, String uid, String quizId, DataCallback<Void> callback) {
        if (quizId == null || quizId.trim().isEmpty()) {
            if (callback != null) callback.onError("ID bộ đề không hợp lệ.");
            return;
        }
        if (isLocalOnlyUid(uid) || !isFirebaseConfigured(context)) {
            if (callback != null) callback.onSuccess(null);
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection(COL_USERS)
                .document(uid)
                .collection(SUBCOL_SAVED_QUIZZES)
                .document(quizId)
                .delete()
                .addOnSuccessListener(unused -> {
                    deleteSavedQuizInUserDoc(db, uid, quizId, null);
                    if (callback != null) callback.onSuccess(null);
                })
                .addOnFailureListener(e -> {
                    if (isPermissionDenied(e)) {
                        deleteSavedQuizInUserDoc(db, uid, quizId, callback);
                    } else if (callback != null) {
                        callback.onError(e.getMessage());
                    }
                });
    }

    private void deleteSavedQuizInUserDoc(FirebaseFirestore db, String uid, String quizId, DataCallback<Void> callback) {
        Map<String, Object> nested = new HashMap<>();
        nested.put(quizId, FieldValue.delete());
        Map<String, Object> payload = new HashMap<>();
        payload.put("savedQuizzesMap", nested);
        db.collection(COL_USERS)
                .document(uid)
                .set(payload, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess(null);
                })
                .addOnFailureListener(err -> {
                    if (callback != null) callback.onError(err.getMessage());
                });
    }

    /**
     * Tải toàn bộ danh sách bộ đề đã lưu riêng của tài khoản từ Cloud Firestore.
     */
    public void fetchUserSavedQuizzes(Context context, String uid, DataCallback<List<QuizSet>> callback) {
        if (callback == null) return;
        if (isLocalOnlyUid(uid) || !isFirebaseConfigured(context)) {
            callback.onSuccess(null);
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection(COL_USERS)
                .document(uid)
                .collection(SUBCOL_SAVED_QUIZZES)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<QuizSet> list = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        QuizSet set = doc.toObject(QuizSet.class);
                        if (set != null) {
                            if (set.getId() == null || set.getId().isEmpty()) {
                                set.setId(doc.getId());
                            }
                            list.add(set);
                        }
                    }
                    if (!list.isEmpty()) {
                        list.sort((a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                        callback.onSuccess(list);
                    } else {
                        fetchSavedQuizzesFromUserDoc(db, uid, callback);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isPermissionDenied(e)) {
                        fetchSavedQuizzesFromUserDoc(db, uid, callback);
                    } else {
                        callback.onError(e.getMessage());
                    }
                });
    }

    @SuppressWarnings("unchecked")
    private void fetchSavedQuizzesFromUserDoc(FirebaseFirestore db, String uid, DataCallback<List<QuizSet>> callback) {
        db.collection(COL_USERS)
                .document(uid)
                .get()
                .addOnSuccessListener(doc -> {
                    List<QuizSet> list = new ArrayList<>();
                    Object rawMap = doc.get("savedQuizzesMap");
                    if (rawMap instanceof Map) {
                        Gson gson = new Gson();
                        Map<String, Object> map = (Map<String, Object>) rawMap;
                        for (Map.Entry<String, Object> entry : map.entrySet()) {
                            if (entry.getValue() instanceof String) {
                                try {
                                    QuizSet set = gson.fromJson((String) entry.getValue(), QuizSet.class);
                                    if (set != null) {
                                        if (set.getId() == null || set.getId().isEmpty()) {
                                            set.setId(entry.getKey());
                                        }
                                        list.add(set);
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    }
                    list.sort((a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                    callback.onSuccess(list);
                })
                .addOnFailureListener(err -> callback.onError(err.getMessage()));
    }

    private boolean isPermissionDenied(Exception e) {
        String msg = e != null && e.getMessage() != null ? e.getMessage() : "";
        return msg.contains("PERMISSION_DENIED") || msg.contains("insufficient permissions");
    }

    private boolean isLocalOnlyUid(String uid) {
        return uid == null || uid.trim().isEmpty()
                || uid.startsWith("mock_")
                || uid.startsWith("guest_");
    }

    public void saveAttempt(Context context, QuizAttempt attempt, DataCallback<QuizAttempt> callback) {
        if (attempt == null || attempt.getUserUid() == null || attempt.getUserUid().trim().isEmpty()) {
            if (callback != null) callback.onError("Không xác định được tài khoản để lưu lịch sử.");
            return;
        }
        if (attempt.getId() == null || attempt.getId().isEmpty()) {
            attempt.setId("att_" + UUID.randomUUID());
        }
        if (attempt.getCompletedAt() == 0L) {
            attempt.setCompletedAt(System.currentTimeMillis());
        }

        if (isLocalOnlyUid(attempt.getUserUid()) || !isFirebaseConfigured(context)) {
            boolean saved = new OfflineQuizDbHelper(context).saveAttemptOffline(attempt);
            if (callback != null) {
                if (saved) callback.onSuccess(attempt);
                else callback.onError("Không thể lưu lịch sử vào SQLite trên thiết bị.");
            }
            return;
        }

        // Keep a local copy until the attempt and its XP have been saved together.
        QuizAttempt snapshot = new Gson().fromJson(new Gson().toJson(attempt), QuizAttempt.class);
        OfflineQuizDbHelper local = new OfflineQuizDbHelper(context);
        if (!local.queueAttempt(snapshot)) {
            if (callback != null) callback.onError("Không thể lưu kết quả chờ đồng bộ trên thiết bị.");
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        var attemptRef = db.collection(COL_ATTEMPTS).document(snapshot.getId());
        var userRef = db.collection(COL_USERS).document(snapshot.getUserUid());
        db.runTransaction(transaction -> {
            DocumentSnapshot existing = transaction.get(attemptRef);
            if (!existing.exists()) {
                transaction.set(attemptRef, snapshot);
                if (shouldAwardXp(snapshot)) {
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("uid", snapshot.getUserUid());
                    updates.put("totalScore", FieldValue.increment(snapshot.getScore()));
                    transaction.set(userRef, updates, SetOptions.merge());
                }
            } else if (snapshot.getAiFeedback() != null && !snapshot.getAiFeedback().isEmpty()) {
                transaction.update(attemptRef, "aiFeedback", snapshot.getAiFeedback());
            }
            return null;
        }).addOnSuccessListener(unused -> {
            local.removePendingAttempt(snapshot);
            if (callback != null) callback.onSuccess(snapshot);
        }).addOnFailureListener(e -> {
            if (callback != null) callback.onError("Đã lưu trên thiết bị, chờ đồng bộ. " + e.getMessage());
        });
    }

    public void retryPendingAttempts(Context context, String uid) {
        if (isLocalOnlyUid(uid) || !isFirebaseConfigured(context)) return;
        for (QuizAttempt attempt : new OfflineQuizDbHelper(context).getPendingAttempts(uid)) {
            saveAttempt(context, attempt, null);
        }
    }

    public void fetchUserAttempts(Context context, String userUid, DataCallback<List<QuizAttempt>> callback) {
        if (callback == null) return;
        if (isLocalOnlyUid(userUid) || !isFirebaseConfigured(context)) {
            callback.onSuccess(new OfflineQuizDbHelper(context).getOfflineAttempts(userUid));
            return;
        }
        retryPendingAttempts(context, userUid);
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
                    for (QuizAttempt pending : new OfflineQuizDbHelper(context).getPendingAttempts(userUid)) {
                        if (list.stream().noneMatch(item -> pending.getId().equals(item.getId()))) list.add(pending);
                    }
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> {
                    List<QuizAttempt> pending = new OfflineQuizDbHelper(context).getPendingAttempts(userUid);
                    if (!pending.isEmpty()) callback.onSuccess(pending);
                    else callback.onError(e.getMessage());
                });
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
