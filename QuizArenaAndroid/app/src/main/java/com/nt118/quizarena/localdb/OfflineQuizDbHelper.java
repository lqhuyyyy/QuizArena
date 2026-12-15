package com.nt118.quizarena.localdb;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.google.gson.Gson;
import com.nt118.quizarena.model.QuizSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Lưu bộ đề Offline bằng SQLite (Lab 4)
 * Nhánh làm việc: feat/member1-ai-quiz-offline
 * ============================================================================
 */
public class OfflineQuizDbHelper extends SQLiteOpenHelper {

    public static final String DATABASE_NAME = "QuizArenaOffline.db";
    public static final int DATABASE_VERSION = 1;

    public static final String TABLE_OFFLINE_QUIZ = "offline_quiz_sets";
    public static final String COL_ID = "quiz_id";
    public static final String COL_TITLE = "title";
    public static final String COL_DIFFICULTY = "difficulty";
    public static final String COL_JSON_PAYLOAD = "json_payload";
    public static final String COL_SAVED_AT = "saved_at";

    private final Gson gson = new Gson();

    public OfflineQuizDbHelper(Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createSql = "CREATE TABLE " + TABLE_OFFLINE_QUIZ + " ("
                + COL_ID + " TEXT PRIMARY KEY, "
                + COL_TITLE + " TEXT NOT NULL, "
                + COL_DIFFICULTY + " TEXT, "
                + COL_JSON_PAYLOAD + " TEXT NOT NULL, "
                + COL_SAVED_AT + " INTEGER)";
        db.execSQL(createSql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_OFFLINE_QUIZ);
        onCreate(db);
    }

    /**
     * Lưu hoặc cập nhật một bộ đề vào SQLite cục bộ để làm bài khi không có Internet.
     */
    public boolean saveQuizOffline(QuizSet quizSet) {
        if (quizSet == null || quizSet.getTitle() == null || quizSet.getTitle().trim().isEmpty()) {
            return false;
        }
        String quizId = quizSet.getId();
        if (quizId == null || quizId.trim().isEmpty()) {
            quizId = "offline_" + UUID.randomUUID().toString().substring(0, 8);
            quizSet.setId(quizId);
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_ID, quizId);
        values.put(COL_TITLE, quizSet.getTitle().trim());
        values.put(COL_DIFFICULTY, quizSet.getDifficulty() != null ? quizSet.getDifficulty() : "medium");
        values.put(COL_JSON_PAYLOAD, gson.toJson(quizSet));
        values.put(COL_SAVED_AT, System.currentTimeMillis());

        long rowId = db.insertWithOnConflict(TABLE_OFFLINE_QUIZ, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        return rowId != -1L;
    }

    /**
     * Đọc toàn bộ các bộ đề đã lưu Offline (mới lưu nhất lên đầu).
     */
    public List<QuizSet> getAllOfflineQuizzes() {
        List<QuizSet> result = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_OFFLINE_QUIZ,
                new String[]{COL_ID, COL_JSON_PAYLOAD},
                null,
                null,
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

    /**
     * Kiểm tra một bộ đề đã được lưu trong SQLite chưa (dùng tham số ? chống SQL Injection).
     */
    public boolean isQuizSavedOffline(String quizId) {
        if (quizId == null || quizId.trim().isEmpty()) {
            return false;
        }
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_OFFLINE_QUIZ,
                new String[]{COL_ID},
                COL_ID + " = ?",
                new String[]{quizId.trim()},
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

    /**
     * Lấy tập hợp các ID bộ đề đã lưu Offline để hiển thị badge "Đã lưu SQLite" trên Trang chủ.
     */
    public Set<String> getOfflineQuizIds() {
        Set<String> ids = new HashSet<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_OFFLINE_QUIZ,
                new String[]{COL_ID},
                null,
                null,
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

    /**
     * Xóa bộ đề khỏi bộ nhớ SQLite cục bộ.
     */
    public boolean deleteOfflineQuiz(String quizId) {
        if (quizId == null || quizId.trim().isEmpty()) {
            return false;
        }
        SQLiteDatabase db = getWritableDatabase();
        int deletedRows = db.delete(TABLE_OFFLINE_QUIZ, COL_ID + " = ?", new String[]{quizId.trim()});
        return deletedRows > 0;
    }
}
