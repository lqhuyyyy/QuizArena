package com.nt118.quizarena.utils;

import androidx.annotation.DrawableRes;

import com.nt118.quizarena.R;

import java.util.Arrays;
import java.util.List;

/**
 * Hệ thống 5 Chủ đề giao diện chuẩn UI/UX Pro Max (Minimalism & Atmospheric Glassmorphism):
 * - Mặc định (Warm Swiss Editorial — tôn trọng Light/Dark hệ thống)
 * - Tuyết Giáng Sinh (Alpine Winter Twilight + tuyết rơi nhẹ)
 * - Biển Sâu (Abyssal Bioluminescence + bọt khí & ánh sáng đáy biển)
 * - Rừng Xanh (Misty Canopy + đom đóm vàng dịu nhẹ)
 * - Không Gian (Deep Nebula Starfield + sao lấp lánh & sao băng)
 *
 * Tất cả chủ đề đều đạt độ tương phản chữ >= 4.5:1 (WCAG AA).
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
        @DrawableRes
        public final int iconRes;
        public final int gradientTop;
        public final int gradientMid;
        public final int gradientBottom;
        public final int accentColor;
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
                @DrawableRes int iconRes,
                int gradientTop,
                int gradientMid,
                int gradientBottom,
                int accentColor,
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
            this.iconRes = iconRes;
            this.gradientTop = gradientTop;
            this.gradientMid = gradientMid;
            this.gradientBottom = gradientBottom;
            this.accentColor = accentColor;
            this.secondaryAccentColor = secondaryAccentColor;
            this.cardSurfaceColor = cardSurfaceColor;
            this.cardStrokeColor = cardStrokeColor;
            this.textPrimaryColor = textPrimaryColor;
            this.textSecondaryColor = textSecondaryColor;
            this.pillSurfaceColor = pillSurfaceColor;
        }
    }

    private static final List<QuizTheme> THEMES = Arrays.asList(
            new QuizTheme(
                    THEME_DEFAULT,
                    "Mặc định",
                    "Warm Editorial",
                    false,
                    R.drawable.ic_theme_default,
                    0xFFF7F6F2,
                    0xFFF2EFE8,
                    0xFFEAE5DC,
                    0xFFE54826,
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
                    "Alpine Winter",
                    true,
                    R.drawable.ic_theme_christmas,
                    0xFF0E1F30,
                    0xFF17354C,
                    0xFF214A63,
                    0xFFE11D48,
                    0xFF34D399,
                    0xD6142A3E,
                    0x4DE0F2FE,
                    0xFFF8FAFC,
                    0xFFCBD5E1,
                    0x33E0F2FE
            ),
            new QuizTheme(
                    THEME_OCEAN,
                    "Biển Sâu",
                    "Abyssal Aqua",
                    true,
                    R.drawable.ic_theme_ocean,
                    0xFF041422,
                    0xFF082B46,
                    0xFF0E4A6E,
                    0xFF22D3EE,
                    0xFF38BDF8,
                    0xD6082338,
                    0x4D38BDF8,
                    0xFFF0F9FF,
                    0xFFBAE6FD,
                    0x2E38BDF8
            ),
            new QuizTheme(
                    THEME_FOREST,
                    "Rừng Xanh",
                    "Misty Canopy",
                    true,
                    R.drawable.ic_theme_forest,
                    0xFF091D15,
                    0xFF103324,
                    0xFF1B4B35,
                    0xFF34D399,
                    0xFFFBBF24,
                    0xD60F2A1E,
                    0x4D34D399,
                    0xFFECFDF5,
                    0xFFA7F3D0,
                    0x2E34D399
            ),
            new QuizTheme(
                    THEME_SPACE,
                    "Không Gian",
                    "Deep Nebula",
                    true,
                    R.drawable.ic_theme_space,
                    0xFF070614,
                    0xFF120D2D,
                    0xFF1E154A,
                    0xFFA78BFA,
                    0xFF38BDF8,
                    0xD614112E,
                    0x4DA78BFA,
                    0xFFF5F3FF,
                    0xFFDDD6FE,
                    0x2EA78BFA
            )
    );

    private QuizThemeCatalog() {}

    public static List<QuizTheme> getAllThemes() {
        return THEMES;
    }

    public static boolean isValidThemeId(String id) {
        if (id == null) return false;
        String clean = id.trim().toLowerCase();
        for (QuizTheme t : THEMES) {
            if (t.id.equals(clean)) return true;
        }
        return false;
    }

    public static QuizTheme resolve(String id) {
        if (id != null) {
            String clean = id.trim().toLowerCase();
            for (QuizTheme t : THEMES) {
                if (t.id.equals(clean)) return t;
            }
        }
        return THEMES.get(0);
    }
}
