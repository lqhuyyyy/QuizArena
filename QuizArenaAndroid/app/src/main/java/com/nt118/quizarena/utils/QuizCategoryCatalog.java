package com.nt118.quizarena.utils;

import java.util.Arrays;
import java.util.List;

/**
 * Danh mục 10 chủ đề chuẩn cho ngân hàng đề online và tính năng tìm kiếm.
 */
public final class QuizCategoryCatalog {

    public static final String DEFAULT_CATEGORY = "Kiến thức tổng hợp";

    private static final List<String> CATEGORIES = Arrays.asList(
            "Công nghệ thông tin",
            "Lập trình & Thuật toán",
            "Mạng máy tính",
            "Trí tuệ nhân tạo",
            "Tiếng Anh",
            "Toán học",
            "Khoa học tự nhiên",
            "Lịch sử & Địa lý",
            "Kinh tế & Quản trị",
            "Kiến thức tổng hợp"
    );

    private QuizCategoryCatalog() {}

    public static List<String> getAllCategories() {
        return CATEGORIES;
    }

    public static String normalize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return DEFAULT_CATEGORY;
        }
        String trimmed = raw.trim();
        for (String c : CATEGORIES) {
            if (c.equalsIgnoreCase(trimmed)) {
                return c;
            }
        }
        return trimmed;
    }
}
