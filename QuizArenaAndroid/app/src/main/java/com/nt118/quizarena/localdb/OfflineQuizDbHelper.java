package com.nt118.quizarena.localdb;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.google.gson.Gson;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Lưu bộ đề Offline bằng SQLite (Lab 4)
 * - Phân tách dữ liệu cục bộ theo từng tài khoản (owner_uid)
 * - Đóng vai trò bộ nhớ đệm Offline đồng bộ hai chiều với Cloud Firestore (users/{uid}/saved_quizzes)
 * ============================================================================
 */
public class OfflineQuizDbHelper extends SQLiteOpenHelper {

    public static final String DATABASE_NAME = "QuizArenaOffline.db";
    public static final int DATABASE_VERSION = 4;

    public static final String TABLE_OFFLINE_QUIZ = "offline_quiz_sets";
    public static final String COL_OWNER_UID = "owner_uid";
    public static final String COL_ID = "quiz_id";
    public static final String COL_TITLE = "title";
    public static final String COL_DIFFICULTY = "difficulty";
    public static final String COL_JSON_PAYLOAD = "json_payload";
    public static final String COL_SAVED_AT = "saved_at";

    public static final String TABLE_OFFLINE_ATTEMPTS = "offline_quiz_attempts";
    private static final String TABLE_PENDING_ATTEMPTS = "pending_attempts";
    private static final String COL_ATTEMPT_ID = "attempt_id";
    private static final String COL_ATTEMPT_OWNER_UID = "owner_uid";
    private static final String COL_ATTEMPT_JSON = "json_payload";
    private static final String COL_COMPLETED_AT = "completed_at";

    private static final String DEFAULT_OWNER = "default_local";

    private final Gson gson = new Gson();

    public OfflineQuizDbHelper(Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createOfflineQuizTable(db);
        createOfflineAttemptTable(db);
        createPendingAttemptTable(db);
    }

    private void createPendingAttemptTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_PENDING_ATTEMPTS + " ("
                + "owner_uid TEXT NOT NULL, attempt_id TEXT NOT NULL, json_payload TEXT NOT NULL, "
                + "PRIMARY KEY (owner_uid, attempt_id))");
    }

    private void createOfflineQuizTable(SQLiteDatabase db) {
        String createSql = "CREATE TABLE " + TABLE_OFFLINE_QUIZ + " ("
                + COL_OWNER_UID + " TEXT NOT NULL, "
                + COL_ID + " TEXT NOT NULL, "
                + COL_TITLE + " TEXT NOT NULL, "
                + COL_DIFFICULTY + " TEXT, "
                + COL_JSON_PAYLOAD + " TEXT NOT NULL, "
                + COL_SAVED_AT + " INTEGER, "
                + "PRIMARY KEY (" + COL_OWNER_UID + ", " + COL_ID + "))";
        db.execSQL(createSql);
    }

    private void createOfflineAttemptTable(SQLiteDatabase db) {
        String createSql = "CREATE TABLE IF NOT EXISTS " + TABLE_OFFLINE_ATTEMPTS + " ("
                + COL_ATTEMPT_OWNER_UID + " TEXT NOT NULL, "
                + COL_ATTEMPT_ID + " TEXT NOT NULL, "
                + COL_ATTEMPT_JSON + " TEXT NOT NULL, "
                + COL_COMPLETED_AT + " INTEGER NOT NULL, "
                + "PRIMARY KEY (" + COL_ATTEMPT_OWNER_UID + ", " + COL_ATTEMPT_ID + "))";
        db.execSQL(createSql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            migrateVersionOneQuizTable(db);
        }
        if (oldVersion < 3) {
            createOfflineAttemptTable(db);
        }
        if (oldVersion < 4) createPendingAttemptTable(db);
    }

    public boolean queueAttempt(QuizAttempt attempt) {
        ContentValues values = new ContentValues();
        values.put("owner_uid", attempt.getUserUid());
        values.put("attempt_id", attempt.getId());
        values.put("json_payload", gson.toJson(attempt));
        return getWritableDatabase().insertWithOnConflict(TABLE_PENDING_ATTEMPTS, null, values,
                SQLiteDatabase.CONFLICT_REPLACE) != -1;
    }

    public List<QuizAttempt> getPendingAttempts(String uid) {
        List<QuizAttempt> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(TABLE_PENDING_ATTEMPTS,
                new String[]{"json_payload"}, "owner_uid = ?", new String[]{uid},
                null, null, null)) {
            while (cursor.moveToNext()) {
                QuizAttempt attempt = gson.fromJson(cursor.getString(0), QuizAttempt.class);
                if (attempt != null) result.add(attempt);
            }
        }
        return result;
    }

    public void removePendingAttempt(QuizAttempt attempt) {
        getWritableDatabase().delete(TABLE_PENDING_ATTEMPTS,
                "owner_uid = ? AND attempt_id = ? AND json_payload = ?",
                new String[]{attempt.getUserUid(), attempt.getId(), gson.toJson(attempt)});
    }

    private void migrateVersionOneQuizTable(SQLiteDatabase db) {
        String legacyTable = TABLE_OFFLINE_QUIZ + "_v1";
        db.execSQL("ALTER TABLE " + TABLE_OFFLINE_QUIZ + " RENAME TO " + legacyTable);
        createOfflineQuizTable(db);
        db.execSQL("INSERT INTO " + TABLE_OFFLINE_QUIZ + " ("
                        + COL_OWNER_UID + ", " + COL_ID + ", " + COL_TITLE + ", "
                        + COL_DIFFICULTY + ", " + COL_JSON_PAYLOAD + ", " + COL_SAVED_AT + ") "
                        + "SELECT '" + DEFAULT_OWNER + "', " + COL_ID + ", " + COL_TITLE + ", "
                        + COL_DIFFICULTY + ", " + COL_JSON_PAYLOAD + ", " + COL_SAVED_AT
                        + " FROM " + legacyTable);
        db.execSQL("DROP TABLE " + legacyTable);
    }

    private String safeOwner(String ownerUid) {
        return (ownerUid == null || ownerUid.trim().isEmpty()) ? DEFAULT_OWNER : ownerUid.trim();
    }

    private void claimLegacyQuizRows(SQLiteDatabase db, String ownerUid) {
        String owner = safeOwner(ownerUid);
        if (DEFAULT_OWNER.equals(owner)) return;
        db.beginTransaction();
        try {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_OFFLINE_QUIZ + " ("
                            + COL_OWNER_UID + ", " + COL_ID + ", " + COL_TITLE + ", "
                            + COL_DIFFICULTY + ", " + COL_JSON_PAYLOAD + ", " + COL_SAVED_AT + ") "
                            + "SELECT ?, " + COL_ID + ", " + COL_TITLE + ", " + COL_DIFFICULTY + ", "
                            + COL_JSON_PAYLOAD + ", " + COL_SAVED_AT + " FROM " + TABLE_OFFLINE_QUIZ
                            + " WHERE " + COL_OWNER_UID + " = ?",
                    new Object[]{owner, DEFAULT_OWNER});
            db.delete(TABLE_OFFLINE_QUIZ, COL_OWNER_UID + " = ?", new String[]{DEFAULT_OWNER});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public boolean saveQuizOffline(QuizSet quizSet) {
        return saveQuizOffline(DEFAULT_OWNER, quizSet);
    }

    /**
     * Lưu hoặc cập nhật một bộ đề vào SQLite cục bộ theo đúng tài khoản ownerUid.
     */
    public boolean saveQuizOffline(String ownerUid, QuizSet quizSet) {
        if (quizSet == null || quizSet.getTitle() == null || quizSet.getTitle().trim().isEmpty()) {
            return false;
        }
        String quizId = quizSet.getId();
        if (quizId == null || quizId.trim().isEmpty()) {
            quizId = "offline_" + UUID.randomUUID().toString().substring(0, 8);
            quizSet.setId(quizId);
        }

        SQLiteDatabase db = getWritableDatabase();
        claimLegacyQuizRows(db, ownerUid);
        ContentValues values = new ContentValues();
        values.put(COL_OWNER_UID, safeOwner(ownerUid));
        values.put(COL_ID, quizId);
        values.put(COL_TITLE, quizSet.getTitle().trim());
        values.put(COL_DIFFICULTY, quizSet.getDifficulty() != null ? quizSet.getDifficulty() : "medium");
        values.put(COL_JSON_PAYLOAD, gson.toJson(quizSet));
        values.put(COL_SAVED_AT, System.currentTimeMillis());

        long rowId = db.insertWithOnConflict(TABLE_OFFLINE_QUIZ, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        return rowId != -1L;
    }

    /**
     * Gộp bộ đề từ Cloud Firestore vào cache SQLite mà không xóa các bộ đề chỉ có trên thiết bị.
     */
    public void mergeSyncedOfflineQuizzes(String ownerUid, List<QuizSet> syncedQuizzes) {
        String owner = safeOwner(ownerUid);
        SQLiteDatabase db = getWritableDatabase();
        claimLegacyQuizRows(db, owner);
        db.beginTransaction();
        try {
            if (syncedQuizzes != null) {
                long now = System.currentTimeMillis();
                for (int i = 0; i < syncedQuizzes.size(); i++) {
                    QuizSet quiz = syncedQuizzes.get(i);
                    if (quiz == null || quiz.getTitle() == null || quiz.getTitle().trim().isEmpty()) continue;
                    String quizId = quiz.getId();
                    if (quizId == null || quizId.trim().isEmpty()) continue;
                    ContentValues values = new ContentValues();
                    values.put(COL_OWNER_UID, owner);
                    values.put(COL_ID, quizId);
                    values.put(COL_TITLE, quiz.getTitle().trim());
                    values.put(COL_DIFFICULTY, quiz.getDifficulty() != null ? quiz.getDifficulty() : "medium");
                    values.put(COL_JSON_PAYLOAD, gson.toJson(quiz));
                    values.put(COL_SAVED_AT, quiz.getCreatedAt() > 0L ? quiz.getCreatedAt() : (now - i));
                    // A saved local snapshot takes precedence over an older cloud copy.
                    db.insertWithOnConflict(TABLE_OFFLINE_QUIZ, null, values, SQLiteDatabase.CONFLICT_IGNORE);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Xóa toàn bộ bộ đề đang lưu Offline (SQLite) của tài khoản hiện tại trên thiết bị.
     */
    public int clearOfflineQuizzes(String ownerUid) {
        SQLiteDatabase db = getWritableDatabase();
        return db.delete(TABLE_OFFLINE_QUIZ, COL_OWNER_UID + " = ?", new String[]{safeOwner(ownerUid)});
    }

    public List<QuizSet> getAllOfflineQuizzes() {
        return getAllOfflineQuizzes(DEFAULT_OWNER);
    }

    /**
     * Đọc toàn bộ các bộ đề đã lưu Offline của riêng tài khoản ownerUid (mới lưu nhất lên đầu).
     */
    public List<QuizSet> getAllOfflineQuizzes(String ownerUid) {
        List<QuizSet> result = new ArrayList<>();
        SQLiteDatabase db = getWritableDatabase();
        claimLegacyQuizRows(db, ownerUid);
        Cursor cursor = db.query(
                TABLE_OFFLINE_QUIZ,
                new String[]{COL_ID, COL_JSON_PAYLOAD},
                COL_OWNER_UID + " = ?",
                new String[]{safeOwner(ownerUid)},
                null,
                null,
                COL_SAVED_AT + " DESC"
        );
        try {
            int idIdx = cursor.getColumnIndexOrThrow(COL_ID);
            int jsonIdx = cursor.getColumnIndexOrThrow(COL_JSON_PAYLOAD);
            while (cursor.moveToNext()) {
                String json = cursor.getString(jsonIdx);
                QuizSet parsed = gson.fromJson(json, QuizSet.class);
                if (parsed != null) {
                    if (parsed.getId() == null || parsed.getId().isEmpty()) {
                        parsed.setId(cursor.getString(idIdx));
                    }
                    result.add(parsed);
                }
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    public boolean isQuizSavedOffline(String quizId) {
        return isQuizSavedOffline(DEFAULT_OWNER, quizId);
    }

    /**
     * Kiểm tra một bộ đề đã được lưu trong SQLite của tài khoản ownerUid chưa.
     */
    public boolean isQuizSavedOffline(String ownerUid, String quizId) {
        if (quizId == null || quizId.trim().isEmpty()) {
            return false;
        }
        SQLiteDatabase db = getWritableDatabase();
        claimLegacyQuizRows(db, ownerUid);
        Cursor cursor = db.query(
                TABLE_OFFLINE_QUIZ,
                new String[]{COL_ID},
                COL_OWNER_UID + " = ? AND " + COL_ID + " = ?",
                new String[]{safeOwner(ownerUid), quizId.trim()},
                null,
                null,
                null,
                "1"
        );
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    public Set<String> getOfflineQuizIds() {
        return getOfflineQuizIds(DEFAULT_OWNER);
    }

    /**
     * Lấy tập hợp các ID bộ đề đã lưu Offline của riêng tài khoản ownerUid.
     */
    public Set<String> getOfflineQuizIds(String ownerUid) {
        Set<String> ids = new HashSet<>();
        SQLiteDatabase db = getWritableDatabase();
        claimLegacyQuizRows(db, ownerUid);
        Cursor cursor = db.query(
                TABLE_OFFLINE_QUIZ,
                new String[]{COL_ID},
                COL_OWNER_UID + " = ?",
                new String[]{safeOwner(ownerUid)},
                null,
                null,
                null
        );
        try {
            int idIdx = cursor.getColumnIndexOrThrow(COL_ID);
            while (cursor.moveToNext()) {
                String id = cursor.getString(idIdx);
                if (id != null) ids.add(id);
            }
        } finally {
            cursor.close();
        }
        return ids;
    }

    public boolean deleteOfflineQuiz(String quizId) {
        return deleteOfflineQuiz(DEFAULT_OWNER, quizId);
    }

    /**
     * Xóa bộ đề khỏi bộ nhớ SQLite cục bộ của riêng tài khoản ownerUid.
     */
    public boolean deleteOfflineQuiz(String ownerUid, String quizId) {
        if (quizId == null || quizId.trim().isEmpty()) {
            return false;
        }
        SQLiteDatabase db = getWritableDatabase();
        claimLegacyQuizRows(db, ownerUid);
        int deletedRows = db.delete(
                TABLE_OFFLINE_QUIZ,
                COL_OWNER_UID + " = ? AND " + COL_ID + " = ?",
                new String[]{safeOwner(ownerUid), quizId.trim()}
        );
        return deletedRows > 0;
    }

    public boolean saveAttemptOffline(QuizAttempt attempt) {
        if (attempt == null || attempt.getUserUid() == null || attempt.getUserUid().trim().isEmpty()) {
            return false;
        }
        if (attempt.getId() == null || attempt.getId().trim().isEmpty()) {
            attempt.setId("att_" + UUID.randomUUID());
        }
        if (attempt.getCompletedAt() <= 0L) {
            attempt.setCompletedAt(System.currentTimeMillis());
        }

        ContentValues values = new ContentValues();
        values.put(COL_ATTEMPT_OWNER_UID, safeOwner(attempt.getUserUid()));
        values.put(COL_ATTEMPT_ID, attempt.getId());
        values.put(COL_ATTEMPT_JSON, gson.toJson(attempt));
        values.put(COL_COMPLETED_AT, attempt.getCompletedAt());
        long rowId = getWritableDatabase().insertWithOnConflict(
                TABLE_OFFLINE_ATTEMPTS, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        return rowId != -1L;
    }

    public List<QuizAttempt> getOfflineAttempts(String ownerUid) {
        List<QuizAttempt> result = new ArrayList<>();
        Cursor cursor = getReadableDatabase().query(
                TABLE_OFFLINE_ATTEMPTS,
                new String[]{COL_ATTEMPT_ID, COL_ATTEMPT_JSON},
                COL_ATTEMPT_OWNER_UID + " = ?",
                new String[]{safeOwner(ownerUid)},
                null,
                null,
                COL_COMPLETED_AT + " DESC"
        );
        try {
            int idIndex = cursor.getColumnIndexOrThrow(COL_ATTEMPT_ID);
            int jsonIndex = cursor.getColumnIndexOrThrow(COL_ATTEMPT_JSON);
            while (cursor.moveToNext()) {
                QuizAttempt attempt = gson.fromJson(cursor.getString(jsonIndex), QuizAttempt.class);
                if (attempt != null) {
                    if (attempt.getId() == null || attempt.getId().isEmpty()) {
                        attempt.setId(cursor.getString(idIndex));
                    }
                    result.add(attempt);
                }
            }
        } finally {
            cursor.close();
        }
        return result;
    }
}
