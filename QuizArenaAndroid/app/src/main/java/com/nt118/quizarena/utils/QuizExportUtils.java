package com.nt118.quizarena.utils;

import android.content.Context;
import android.os.Environment;

import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Xuất file ra App-Specific External Storage
 * Áp dụng kiến thức Lab 4 (getExternalFilesDir - tương thích Scoped Storage Android 10+)
 * ============================================================================
 */
public final class QuizExportUtils {
    private QuizExportUtils() {}

    /**
     * Tạo nội dung văn bản UTF-8 cho đề ôn tập hoặc phiếu kết quả làm bài.
     */
    public static String buildExportContent(QuizSet quizSet, QuizAttempt attempt) {
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
        StringBuilder sb = new StringBuilder();
        sb.append("==================================================\n");
        sb.append("              QUIZARENA AI - PHIEU ON TAP         \n");
        sb.append("==================================================\n");

        if (quizSet != null) {
            sb.append("Bo de      : ").append(safe(quizSet.getTitle(), "Khong co tieu de")).append("\n");
            sb.append("Do kho     : ").append(safe(quizSet.getDifficulty(), "medium")).append("\n");
            sb.append("Tac gia    : ").append(safe(quizSet.getCreatorName(), "QuizArena AI")).append("\n");
            if (quizSet.getDescription() != null && !quizSet.getDescription().trim().isEmpty()) {
                sb.append("Mo ta      : ").append(quizSet.getDescription().trim()).append("\n");
            }
        }
        sb.append("Thoi gian  : ").append(fmt.format(new Date())).append("\n");

        if (attempt != null) {
            sb.append("\n--- KET QUA LAM BAI ------------------------------\n");
            sb.append("Nguoi lam  : ").append(safe(attempt.getDisplayName(), "Sinh vien")).append("\n");
            sb.append("Che do     : ").append(safe(attempt.getMode(), "SOLO")).append("\n");
            sb.append("Diem so    : ").append(attempt.getScore()).append(" diem\n");
            sb.append("So cau dung: ").append(attempt.getCorrectCount()).append("/")
                    .append(attempt.getTotalQuestions()).append("\n");
            if (attempt.getAiFeedback() != null && !attempt.getAiFeedback().trim().isEmpty()) {
                sb.append("Nhan xet AI: ").append(attempt.getAiFeedback().trim()).append("\n");
            }
        }

        if (quizSet != null && quizSet.getQuestions() != null && !quizSet.getQuestions().isEmpty()) {
            sb.append("\n--- DANH SACH CAU HOI & DAP AN -------------------\n");
            List<Question> questions = quizSet.getQuestions();
            for (int i = 0; i < questions.size(); i++) {
                Question q = questions.get(i);
                if (q == null) continue;
                sb.append("\nCau ").append(i + 1).append(": ").append(safe(q.getQuestionText(), "")).append("\n");
                List<String> opts = q.getOptions();
                if (opts != null) {
                    for (int j = 0; j < opts.size(); j++) {
                        sb.append("   ").append((char) ('A' + j)).append(". ").append(opts.get(j)).append("\n");
                    }
                }
                int correctIdx = Math.max(0, Math.min(3, q.getCorrectOption()));
                sb.append("   => Dap an dung: ").append((char) ('A' + correctIdx)).append("\n");
                if (q.getExplanation() != null && !q.getExplanation().trim().isEmpty()) {
                    sb.append("   => Giai thich : ").append(q.getExplanation().trim()).append("\n");
                }
            }
        }

        sb.append("\n==================================================\n");
        return sb.toString();
    }

    /**
     * Tạo tên file an toàn từ tiêu đề bộ đề.
     */
    public static String buildSafeFileName(QuizSet quizSet, boolean isAttemptReport) {
        String rawTitle = quizSet != null && quizSet.getTitle() != null ? quizSet.getTitle() : "quiz";
        String slug = rawTitle.replaceAll("[^a-zA-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (slug.isEmpty()) slug = "quiz";
        if (slug.length() > 28) slug = slug.substring(0, 28);
        String prefix = isAttemptReport ? "KetQua_" : "BoDe_";
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        return prefix + slug + "_" + stamp + ".txt";
    }

    /**
     * Ghi file .txt ra App-Specific External Storage (/sdcard/Android/data/<pkg>/files/exports/)
     * và fallback sang Internal Storage nếu bộ nhớ ngoài không sẵn sàng.
     */
    public static File exportAttemptSummary(Context context, QuizSet quizSet, QuizAttempt attempt) throws IOException {
        File exportDir = null;
        if (Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            exportDir = context.getExternalFilesDir("exports");
        }
        if (exportDir == null) {
            exportDir = new File(context.getFilesDir(), "exports");
        }
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            throw new IOException("Không tạo được thư mục xuất file: " + exportDir.getAbsolutePath());
        }

        File outFile = new File(exportDir, buildSafeFileName(quizSet, attempt != null));
        String content = buildExportContent(quizSet, attempt);

        try (FileOutputStream fos = new FileOutputStream(outFile, false);
             OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
            writer.write(content);
            writer.flush();
        }
        return outFile;
    }

    private static String safe(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
