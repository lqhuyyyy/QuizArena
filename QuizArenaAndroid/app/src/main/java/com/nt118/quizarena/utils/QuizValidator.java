package com.nt118.quizarena.utils;

import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import java.util.List;

/**
 * Tầng Core Dùng Chung: Kiểm tra tính hợp lệ dữ liệu đầu vào (dùng chung cho Form & JUnit Test).
 */
public final class QuizValidator {
    private QuizValidator() {}

    public static boolean isValidRoomPin(String pin) {
        if (pin == null) return false;
        String trimmed = pin.trim();
        return trimmed.matches("^\\d{6}$");
    }

    public static boolean isValidEmail(String email) {
        if (email == null) return false;
        String trimmed = email.trim();
        return trimmed.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    }

    public static boolean isValidQuizSet(QuizSet quizSet) {
        if (quizSet == null || quizSet.getTitle() == null || quizSet.getTitle().trim().isEmpty()) {
            return false;
        }
        List<Question> questions = quizSet.getQuestions();
        if (questions == null || questions.isEmpty()) {
            return false;
        }
        for (Question q : questions) {
            if (q == null || q.getQuestionText() == null || q.getQuestionText().trim().isEmpty()) {
                return false;
            }
            if (q.getOptions() == null || q.getOptions().size() != 4) {
                return false;
            }
            if (q.getCorrectOption() < 0 || q.getCorrectOption() > 3) {
                return false;
            }
        }
        return true;
    }
}
