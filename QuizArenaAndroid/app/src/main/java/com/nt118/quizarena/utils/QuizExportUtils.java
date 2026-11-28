package com.nt118.quizarena.utils;

import android.content.Context;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;
import java.io.File;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Xuất file ra App-Specific External Storage
 * Áp dụng kiến thức Lab 4 (getExternalFilesDir - không cần xin quyền bộ nhớ nhạy cảm)
 * ============================================================================
 */
public final class QuizExportUtils {
    private QuizExportUtils() {}

    /**
     * TODO [Thành viên 1]:
     * Xuất nội dung bộ câu hỏi hoặc phiếu điểm ôn tập ra file .txt trong thư mục:
     * context.getExternalFilesDir("exports")
     */
    public static File exportAttemptSummary(Context context, QuizSet quizSet, QuizAttempt attempt) {
        File exportDir = context.getExternalFilesDir("exports");
        if (exportDir != null && !exportDir.exists()) {
            exportDir.mkdirs();
        }
        // TODO [Thành viên 1]: Dùng try-with-resources (FileOutputStream) ghi thông tin kết quả & giải thích AI
        return new File(exportDir, "ket_qua_on_tap.txt");
    }
}
