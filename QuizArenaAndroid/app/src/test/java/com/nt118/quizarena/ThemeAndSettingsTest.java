package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.utils.GameExperienceHelper;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.SessionManager;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Unit test cho hệ thống 5 Chủ đề 2 biến thể Sáng/Tối (Mặc định, Tuyết Giáng Sinh, Biển Sâu, Rừng Xanh, Không Gian),
 * kiểm định toán học tương phản chữ WCAG AA/AAA, Meme reactions và khởi tạo username mặc định.
 */
public class ThemeAndSettingsTest {

    @Test
    public void themeCatalog_containsAllFiveExpectedThemesInBothLightAndDarkMode() {
        for (boolean darkMode : new boolean[]{false, true}) {
            List<QuizThemeCatalog.QuizTheme> all = QuizThemeCatalog.getAllThemes(darkMode);
            assertEquals(5, all.size());

            Set<String> expectedIds = new HashSet<>(Arrays.asList(
                    QuizThemeCatalog.THEME_DEFAULT,
                    QuizThemeCatalog.THEME_CHRISTMAS,
                    QuizThemeCatalog.THEME_OCEAN,
                    QuizThemeCatalog.THEME_FOREST,
                    QuizThemeCatalog.THEME_SPACE
            ));

            for (QuizThemeCatalog.QuizTheme t : all) {
                assertTrue(expectedIds.remove(t.id));
                assertNotNull(t.name);
                assertFalse(t.name.trim().isEmpty());
                assertTrue(QuizThemeCatalog.isValidThemeId(t.id));
                assertEquals(!darkMode, t.lightBackdrop);
                if (QuizThemeCatalog.THEME_DEFAULT.equals(t.id)) {
                    assertFalse(t.atmospheric);
                } else {
                    assertTrue(t.atmospheric);
                }
            }
            assertTrue(expectedIds.isEmpty());
        }
    }

    @Test
    public void themeCatalog_allAtmosphericLightAndDarkPalettesMeetWcagContrastAndSoftness() {
        for (boolean darkMode : new boolean[]{false, true}) {
            for (QuizThemeCatalog.QuizTheme t : QuizThemeCatalog.getAllThemes(darkMode)) {
                if (!t.atmospheric) continue;

                String label = t.id + (darkMode ? "[DARK]" : "[LIGHT]");
                int cardOverMid = compositeOverOpaque(t.cardSurfaceColor, t.gradientMid);

                double primaryOnCard = contrastRatio(t.textPrimaryColor, cardOverMid);
                double secondaryOnCard = contrastRatio(t.textSecondaryColor, cardOverMid);
                double primaryOnPill = contrastRatio(t.textPrimaryColor, t.pillSurfaceColor);
                double secondaryOnPill = contrastRatio(t.textSecondaryColor, t.pillSurfaceColor);
                double primaryOnTop = contrastRatio(t.textPrimaryColor, t.gradientTop);
                double primaryOnBottom = contrastRatio(t.textPrimaryColor, t.gradientBottom);
                double textOnAccent = contrastRatio(t.accentTextColor, t.accentColor);

                assertTrue(label + " textPrimary on card must be >= 7.0 (was " + primaryOnCard + ")",
                        primaryOnCard >= 7.0);
                assertTrue(label + " textSecondary on card must be >= 4.5 (was " + secondaryOnCard + ")",
                        secondaryOnCard >= 4.5);
                assertTrue(label + " textPrimary on pill must be >= 7.0 (was " + primaryOnPill + ")",
                        primaryOnPill >= 7.0);
                assertTrue(label + " textSecondary on pill must be >= 4.5 (was " + secondaryOnPill + ")",
                        secondaryOnPill >= 4.5);
                assertTrue(label + " textPrimary on top backdrop must be >= 7.0 (was " + primaryOnTop + ")",
                        primaryOnTop >= 7.0);
                assertTrue(label + " textPrimary on bottom backdrop must be >= 5.0 (was " + primaryOnBottom + ")",
                        primaryOnBottom >= 5.0);
                assertTrue(label + " accentText on accent button must be >= 4.5 (was " + textOnAccent + ")",
                        textOnAccent >= 4.5);

                double topLum = relativeLuminance(t.gradientTop);
                double midLum = relativeLuminance(t.gradientMid);
                if (!darkMode) {
                    assertTrue(label + " Light Mode top backdrop must be soft pastel (lum >= 0.65, was " + topLum + ")",
                            topLum >= 0.65);
                } else {
                    assertTrue(label + " Dark Mode mid backdrop must be softer twilight, not pitch black (lum >= 0.04, was " + midLum + ")",
                            midLum >= 0.04);
                }
            }
        }
    }

    @Test
    public void themeCatalog_resolvesFallbackSafelyForUnknownValues() {
        assertEquals(QuizThemeCatalog.THEME_DEFAULT, QuizThemeCatalog.resolve(null).id);
        assertEquals(QuizThemeCatalog.THEME_DEFAULT, QuizThemeCatalog.resolve("unknown_theme").id);
        assertEquals(QuizThemeCatalog.THEME_CHRISTMAS, QuizThemeCatalog.resolve("CHRISTMAS").id);
        assertEquals(QuizThemeCatalog.THEME_SPACE, QuizThemeCatalog.resolve(" space ", true).id);
        assertFalse(QuizThemeCatalog.resolve("ocean", true).lightBackdrop);
        assertTrue(QuizThemeCatalog.resolve("ocean", false).lightBackdrop);
    }

    @Test
    public void memeReaction_returnsValidPositiveNegativeAndStreakCopy() {
        GameExperienceHelper.MemeReaction correct = GameExperienceHelper.pickMemeReaction(true, 1);
        assertTrue(correct.positive);
        assertFalse(correct.title.isEmpty());

        GameExperienceHelper.MemeReaction streak = GameExperienceHelper.pickMemeReaction(true, 4);
        assertTrue(streak.positive);
        assertTrue(streak.tag.contains("4"));

        GameExperienceHelper.MemeReaction wrong = GameExperienceHelper.pickMemeReaction(false, 0);
        assertFalse(wrong.positive);
        assertFalse(wrong.caption.isEmpty());
    }

    @Test
    public void defaultHandle_generatesSafeAlphanumericUsername() {
        String handle = SessionManager.buildDefaultHandle("Huy Quang!", "uid_abc_12345");
        assertTrue(handle.startsWith("huyquang_"));
        assertFalse(handle.contains(" "));
    }

    @Test
    public void themeBgm_mapsAllFiveThemesToDistinctTracksAndRawMp3FilesExist() {
        Set<Integer> resIds = new HashSet<>();
        Set<String> titles = new HashSet<>();
        for (QuizThemeCatalog.QuizTheme theme : QuizThemeCatalog.getAllThemes()) {
            int resId = GameExperienceHelper.resolveThemeBgmRes(theme.id);
            String title = GameExperienceHelper.resolveThemeBgmTitle(theme.id);
            assertTrue("Raw resource phải khác 0 cho " + theme.id, resId != 0);
            assertTrue("Mỗi chủ đề phải có bản nhạc riêng", resIds.add(resId));
            assertNotNull(title);
            assertFalse(title.trim().isEmpty());
            assertTrue("Mỗi chủ đề phải có tên track riêng", titles.add(title));
        }
        assertEquals(5, resIds.size());
        assertEquals(GameExperienceHelper.resolveThemeBgmRes(QuizThemeCatalog.THEME_DEFAULT),
                GameExperienceHelper.resolveThemeBgmRes("invalid_theme"));

        // Kiểm tra cả 5 file nhạc nền MP3 đã có trong res/raw và đủ dung lượng chuẩn
        String[] expectedRawFiles = {
                "bgm_default.mp3",
                "bgm_christmas.mp3",
                "bgm_ocean.mp3",
                "bgm_forest.mp3",
                "bgm_space.mp3"
        };
        File rawDir = new File("src/main/res/raw");
        if (!rawDir.exists()) {
            rawDir = new File("app/src/main/res/raw");
        }
        assertTrue("Thư mục res/raw phải tồn tại", rawDir.isDirectory());
        for (String name : expectedRawFiles) {
            File mp3 = new File(rawDir, name);
            assertTrue("Thiếu file nhạc nền: " + name, mp3.isFile());
            assertTrue("File nhạc nền quá nhỏ: " + name, mp3.length() > 100_000L);
        }
    }

    private static int compositeOverOpaque(int fgArgb, int bgRgb) {
        int a = (fgArgb >>> 24) & 0xFF;
        double alpha = a / 255.0;
        int fr = (fgArgb >>> 16) & 0xFF;
        int fg = (fgArgb >>> 8) & 0xFF;
        int fb = fgArgb & 0xFF;
        int br = (bgRgb >>> 16) & 0xFF;
        int bg = (bgRgb >>> 8) & 0xFF;
        int bb = bgRgb & 0xFF;

        int r = (int) Math.round(fr * alpha + br * (1.0 - alpha));
        int g = (int) Math.round(fg * alpha + bg * (1.0 - alpha));
        int b = (int) Math.round(fb * alpha + bb * (1.0 - alpha));
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static double relativeLuminance(int argb) {
        double r = linearize(((argb >>> 16) & 0xFF) / 255.0);
        double g = linearize(((argb >>> 8) & 0xFF) / 255.0);
        double b = linearize((argb & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearize(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double contrastRatio(int color1, int color2) {
        double l1 = relativeLuminance(color1);
        double l2 = relativeLuminance(color2);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }
}
