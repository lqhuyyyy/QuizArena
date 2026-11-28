package com.nt118.quizarena.utils;

/**
 * Tầng Core Dùng Chung: Tính điểm thưởng theo tốc độ trả lời (dùng chung cho Solo & Arena + JUnit Test).
 */
public final class ScoreCalculator {
    public static final int MAX_QUESTION_SCORE = 1000;
    public static final int MIN_CORRECT_SCORE = 500;

    private ScoreCalculator() {}

    /**
     * Tính điểm cho 1 câu trả lời.
     * - Sai hoặc hết giờ: 0 điểm.
     * - Đúng ngay lập tức (0 ms): 1000 điểm.
     * - Đúng ở giây cuối cùng: tối thiểu 500 điểm.
     */
    public static int calculateQuestionScore(boolean isCorrect, long elapsedMs, int timeLimitSec) {
        if (!isCorrect) {
            return 0;
        }
        long limitMs = Math.max(timeLimitSec, 1) * 1000L;
        if (elapsedMs >= limitMs) {
            return 0;
        }
        long clampedElapsed = Math.max(elapsedMs, 0L);
        double ratio = (double) clampedElapsed / (2.0 * limitMs);
        int computed = (int) Math.floor(MAX_QUESTION_SCORE * (1.0 - ratio));
        return Math.max(computed, MIN_CORRECT_SCORE);
    }
}
