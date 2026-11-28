package com.nt118.quizarena.localdb;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.google.gson.Gson;
import com.nt118.quizarena.model.QuizSet;

import java.util.ArrayList;
import java.util.List;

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
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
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
     * TODO [Thành viên 1]:
     * 1. Dùng ContentValues + db.insertWithOnConflict(..., CONFLICT_REPLACE) lưu QuizSet (chuyển sang JSON bằng gson.toJson).
     * 2. Viết hàm getAllOfflineQuizzes() dùng db.query() + Cursor đọc lại danh sách QuizSet khi máy mất mạng.
     * 3. Viết hàm deleteOfflineQuiz(String quizId) xóa bộ đề khỏi máy.
     */
    public boolean saveQuizOffline(QuizSet quizSet) {
        // TODO [Thành viên 1]: Triển khai ghi vào bảng offline_quiz_sets
        return quizSet != null && gson.toJson(quizSet) != null;
    }

    public List<QuizSet> getAllOfflineQuizzes() {
        // TODO [Thành viên 1]: Đọc từ SQLite Cursor và giải mã bằng gson.fromJson(...)
        return new ArrayList<>();
    }
}
