package com.nt118.quizarena.utils;

import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;

import java.util.List;
import java.util.Locale;

/**
 * Tầng Core Dùng Chung: Kiểm tra tính hợp lệ dữ liệu đầu vào (dùng chung cho Form & JUnit Test).
 */
public final class QuizValidator {
    private static final String PHONE_EMAIL_PREFIX = "phone.";
    private static final String PHONE_EMAIL_DOMAIN = "@phone.quizarena.local";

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

    /**
     * Chuẩn hóa số điện thoại (xóa khoảng trắng/dấu gạch, đổi đầu +84 hoặc 84 sang 0).
     */
    public static String normalizePhone(String rawPhone) {
        if (rawPhone == null) return "";
        String cleaned = rawPhone.trim().replaceAll("[\\s\\-.()]", "");
        if (cleaned.startsWith("+84")) {
            cleaned = "0" + cleaned.substring(3);
        } else if (cleaned.startsWith("84") && cleaned.length() >= 11) {
            cleaned = "0" + cleaned.substring(2);
        }
        return cleaned;
    }

    /**
     * Kiểm tra số điện thoại hợp lệ (hỗ trợ chuẩn Việt Nam 9-11 số đầu 0/+84 và quốc tế 9-15 số).
     */
    public static boolean isValidPhone(String phone) {
        String normalized = normalizePhone(phone);
        if (normalized.isEmpty()) return false;
        return normalized.matches("^(0\\d{8,10}|\\+?\\d{9,15})$");
    }

    public static boolean isValidEmailOrPhone(String identifier) {
        return isValidEmail(identifier) || isValidPhone(identifier);
    }

    /**
     * Ánh xạ Email hoặc Số điện thoại sang định danh tương thích Firebase Email/Password Auth.
     */
    public static String toFirebaseAuthEmail(String identifier) {
        if (isValidEmail(identifier)) {
            return identifier.trim().toLowerCase(Locale.US);
        }
        if (isValidPhone(identifier)) {
            String digits = normalizePhone(identifier).replace("+", "");
            return PHONE_EMAIL_PREFIX + digits + PHONE_EMAIL_DOMAIN;
        }
        return "";
    }

    public static boolean isSyntheticPhoneEmail(String email) {
        return email != null
                && email.startsWith(PHONE_EMAIL_PREFIX)
                && email.endsWith(PHONE_EMAIL_DOMAIN);
    }

    public static String extractDisplayIdentifier(String authEmail) {
        if (authEmail == null) return "";
        if (isSyntheticPhoneEmail(authEmail)) {
            return authEmail.substring(
                    PHONE_EMAIL_PREFIX.length(),
                    authEmail.length() - PHONE_EMAIL_DOMAIN.length()
            );
        }
        return authEmail;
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
            if (!isValidQuestion(q)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidQuestion(Question q) {
        if (q == null || q.getQuestionText() == null || q.getQuestionText().trim().isEmpty()) {
            return false;
        }
        List<String> opts = q.getOptions();
        if (opts == null) return false;
        for (String opt : opts) {
            if (opt == null || opt.trim().isEmpty()) {
                return false;
            }
        }
        String type = q.getNormalizedType();
        if (Question.TYPE_TRUE_FALSE.equals(type)) {
            return opts.size() == 2 && (q.getCorrectOption() == 0 || q.getCorrectOption() == 1);
        }
        if (Question.TYPE_ORDERING.equals(type)) {
            return opts.size() >= 3 && opts.size() <= 8;
        }
        return opts.size() == 4 && q.getCorrectOption() >= 0 && q.getCorrectOption() <= 3;
    }
}
