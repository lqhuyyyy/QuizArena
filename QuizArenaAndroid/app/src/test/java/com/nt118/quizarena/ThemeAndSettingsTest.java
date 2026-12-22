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
 * Unit test cho hệ thống 5 Chủ đề (Mặc định, Tuyết Giáng Sinh, Biển Sâu, Rừng Xanh, Không Gian),
 * Meme reactions và khởi tạo username mặc định.
 */
public class ThemeAndSettingsTest {

    @Test
    public void themeCatalog_containsAllFiveExpectedThemes() {
        List<QuizThemeCatalog.QuizTheme> all = QuizThemeCatalog.getAllThemes();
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
            if (QuizThemeCatalog.THEME_DEFAULT.equals(t.id)) {
                assertFalse(t.atmospheric);
            } else {
                assertTrue(t.atmospheric);
            }
        }
        assertTrue(expectedIds.isEmpty());
    }

    @Test
    public void themeCatalog_resolvesFallbackSafelyForUnknownValues() {
        assertEquals(QuizThemeCatalog.THEME_DEFAULT, QuizThemeCatalog.resolve(null).id);
        assertEquals(QuizThemeCatalog.THEME_DEFAULT, QuizThemeCatalog.resolve("unknown_theme").id);
        assertEquals(QuizThemeCatalog.THEME_CHRISTMAS, QuizThemeCatalog.resolve("CHRISTMAS").id);
        assertEquals(QuizThemeCatalog.THEME_SPACE, QuizThemeCatalog.resolve(" space ").id);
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
}
