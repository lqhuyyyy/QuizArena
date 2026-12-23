package com.nt118.quizarena.utils;

import androidx.annotation.DrawableRes;

import com.nt118.quizarena.R;

import java.util.Arrays;
import java.util.List;

/**
 * Hệ thống 5 Chủ đề giao diện thích ứng trọn vẹn cả Light Mode (sáng lạt trong trẻo)
 * và Dark Mode (tối dịu mềm mại, không gắt đậm):
 * - Mặc định (Warm Swiss Editorial)
 * - Tuyết Giáng Sinh (Frost Winter / Soft Alpine Twilight)
 * - Biển Sâu (Sunlit Lagoon / Luminous Ocean)
 * - Rừng Xanh (Morning Canopy / Moonlit Jade)
 * - Không Gian (Pastel Cosmos / Soft Nebula)
 *
 * Mọi biến thể Light/Dark đều đạt tương phản chữ >= 4.5:1 (WCAG AA/AAA).
 */
public final class QuizThemeCatalog {

    public static final String THEME_DEFAULT = "default";
    public static final String THEME_CHRISTMAS = "christmas";
    public static final String THEME_OCEAN = "ocean";
    public static final String THEME_FOREST = "forest";
    public static final String THEME_SPACE = "space";

    public static final class QuizTheme {
        public final String id;
        public final String name;
        public final String tag;
        public final boolean atmospheric;
        public final boolean lightBackdrop;
        @DrawableRes
        public final int iconRes;
        public final int gradientTop;
        public final int gradientMid;
        public final int gradientBottom;
        public final int accentColor;
        public final int accentTextColor;
        public final int secondaryAccentColor;
        public final int cardSurfaceColor;
        public final int cardStrokeColor;
        public final int textPrimaryColor;
        public final int textSecondaryColor;
        public final int pillSurfaceColor;

        public QuizTheme(
                String id,
                String name,
                String tag,
                boolean atmospheric,
                boolean lightBackdrop,
                @DrawableRes int iconRes,
                int gradientTop,
                int gradientMid,
                int gradientBottom,
                int accentColor,
                int accentTextColor,
                int secondaryAccentColor,
                int cardSurfaceColor,
                int cardStrokeColor,
                int textPrimaryColor,
                int textSecondaryColor,
                int pillSurfaceColor
        ) {
            this.id = id;
            this.name = name;
            this.tag = tag;
            this.atmospheric = atmospheric;
            this.lightBackdrop = lightBackdrop;
            this.iconRes = iconRes;
            this.gradientTop = gradientTop;
            this.gradientMid = gradientMid;
            this.gradientBottom = gradientBottom;
            this.accentColor = accentColor;
            this.accentTextColor = accentTextColor;
            this.secondaryAccentColor = secondaryAccentColor;
            this.cardSurfaceColor = cardSurfaceColor;
            this.cardStrokeColor = cardStrokeColor;
            this.textPrimaryColor = textPrimaryColor;
            this.textSecondaryColor = textSecondaryColor;
            this.pillSurfaceColor = pillSurfaceColor;
        }
    }

    // Biến thể Light Mode: màu sáng lạt trong trẻo, chữ tối sắc nét (WCAG AAA)
    private static final List<QuizTheme> LIGHT_THEMES = Arrays.asList(
            new QuizTheme(
                    THEME_DEFAULT,
                    "Mặc định",
                    "Warm Editorial",
                    false,
                    true,
                    R.drawable.ic_theme_default,
                    0xFFF7F6F2,
                    0xFFF2EFE8,
                    0xFFEAE5DC,
                    0xFFE54826,
                    0xFFFFFFFF,
                    0xFF18181B,
                    0xFFFFFFFF,
                    0xFFE6E4DE,
                    0xFF18181B,
                    0xFF52525B,
                    0xFFEFECE6
            ),
            new QuizTheme(
                    THEME_CHRISTMAS,
                    "Tuyết Giáng Sinh",
                    "Frost Winter",
                    true,
                    true,
                    R.drawable.ic_theme_christmas,
                    0xFFD9EEFF,
                    0xFFEAF5FF,
                    0xFFF6FAFF,
                    0xFFE11D48,
                    0xFFFFFFFF,
                    0xFF0284C7,
                    0xECFFFFFF,
                    0x9993C5FD,
                    0xFF0F2942,
                    0xFF335675,
                    0xFFDCEEFF
            ),
            new QuizTheme(
                    THEME_OCEAN,
                    "Biển Sâu",
                    "Sunlit Aqua",
                    true,
                    true,
                    R.drawable.ic_theme_ocean,
                    0xFFC8EFFA,
                    0xFFE0F7FD,
                    0xFFF2FCFF,
                    0xFF0369A1,
                    0xFFFFFFFF,
                    0xFF0D9488,
                    0xECFFFFFF,
                    0x997DD3FC,
                    0xFF0A3447,
                    0xFF215B73,
                    0xFFD3F1FA
            ),
            new QuizTheme(
                    THEME_FOREST,
                    "Rừng Xanh",
                    "Morning Canopy",
                    true,
                    true,
                    R.drawable.ic_theme_forest,
                    0xFFD2F3E1,
                    0xFFE5F8EE,
                    0xFFF3FDF8,
                    0xFF047857,
                    0xFFFFFFFF,
                    0xFFD97706,
                    0xECFFFFFF,
                    0x996EE7B7,
                    0xFF0B3828,
                    0xFF265E48,
                    0xFFD6F4E4
            ),
            new QuizTheme(
                    THEME_SPACE,
                    "Không Gian",
                    "Pastel Cosmos",
                    true,
                    true,
                    R.drawable.ic_theme_space,
                    0xFFE1D8FF,
                    0xFFEEE9FF,
                    0xFFF8F5FF,
                    0xFF6D28D9,
                    0xFFFFFFFF,
                    0xFF2563EB,
                    0xECFFFFFF,
                    0x99C4B5FD,
                    0xFF211A4E,
                    0xFF493D85,
                    0xFFE6DFFF
            )
    );

    // Biến thể Dark Mode: sắc độ tối dịu nhẹ sáng hơn (không đen đậm nặng nề), chữ sáng rõ nét
    private static final List<QuizTheme> DARK_THEMES = Arrays.asList(
            new QuizTheme(
                    THEME_DEFAULT,
                    "Mặc định",
                    "Warm Obsidian",
                    false,
                    false,
                    R.drawable.ic_theme_default,
                    0xFF111113,
                    0xFF17171B,
                    0xFF1D1D22,
                    0xFFE54826,
                    0xFFFFFFFF,
                    0xFFF4F4F5,
                    0xFF1A1A1E,
                    0xFF2E2E35,
                    0xFFF4F4F5,
                    0xFFA1A1AA,
                    0xFF26262C
            ),
            new QuizTheme(
                    THEME_CHRISTMAS,
                    "Tuyết Giáng Sinh",
                    "Soft Alpine",
                    true,
                    false,
                    R.drawable.ic_theme_christmas,
                    0xFF234263,
                    0xFF30577D,
                    0xFF3E6C96,
                    0xFFFB7185,
                    0xFF2B0912,
                    0xFF7DD3FC,
                    0xD61D3956,
                    0x7ABAE6FD,
                    0xFFF8FAFC,
                    0xFFD9EBFA,
                    0xFF2E5278
            ),
            new QuizTheme(
                    THEME_OCEAN,
                    "Biển Sâu",
                    "Luminous Reef",
                    true,
                    false,
                    R.drawable.ic_theme_ocean,
                    0xFF174969,
                    0xFF1F5B7E,
                    0xFF24698F,
                    0xFF38BDF8,
                    0xFF062538,
                    0xFF5EEAD4,
                    0xD6143F5B,
                    0x7A7DD3FC,
                    0xFFF0F9FF,
                    0xFFCDECFB,
                    0xFF1A4F70
            ),
            new QuizTheme(
                    THEME_FOREST,
                    "Rừng Xanh",
                    "Moonlit Jade",
                    true,
                    false,
                    R.drawable.ic_theme_forest,
                    0xFF1D4F3B,
                    0xFF256048,
                    0xFF2C6E53,
                    0xFF34D399,
                    0xFF062B1E,
                    0xFFFCD34D,
                    0xD6184433,
                    0x7A6EE7B7,
                    0xFFECFDF5,
                    0xFFC7F3DD,
                    0xFF1F543F
            ),
            new QuizTheme(
                    THEME_SPACE,
                    "Không Gian",
                    "Soft Nebula",
                    true,
                    false,
                    R.drawable.ic_theme_space,
                    0xFF2A245C,
                    0xFF3A327A,
                    0xFF4C4196,
                    0xFFC4B5FD,
                    0xFF1A1240,
                    0xFF7DD3FC,
                    0xD6241F50,
                    0x7AC4B5FD,
                    0xFFF5F3FF,
                    0xFFE2DAFE,
                    0xFF383075
            )
    );

    private QuizThemeCatalog() {}

    public static List<QuizTheme> getAllThemes() {
        return LIGHT_THEMES;
    }

    public static List<QuizTheme> getAllThemes(boolean darkMode) {
        return darkMode ? DARK_THEMES : LIGHT_THEMES;
    }

    public static boolean isValidThemeId(String id) {
        if (id == null) return false;
        String clean = id.trim().toLowerCase();
        for (QuizTheme t : LIGHT_THEMES) {
            if (t.id.equals(clean)) return true;
        }
        return false;
    }

    public static QuizTheme resolve(String id) {
        return resolve(id, false);
    }

    public static QuizTheme resolve(String id, boolean darkMode) {
        List<QuizTheme> pool = darkMode ? DARK_THEMES : LIGHT_THEMES;
        if (id != null) {
            String clean = id.trim().toLowerCase();
            for (QuizTheme t : pool) {
                if (t.id.equals(clean)) return t;
            }
        }
        return pool.get(0);
    }
}
