package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.utils.QuizCategoryCatalog;
import com.nt118.quizarena.utils.QuizValidator;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Unit test kiểm chứng danh mục 10 chủ đề và toàn vẹn dữ liệu 50 bộ đề đa thể loại (250 câu hỏi).
 */
public class CatalogAndOfflineRulesTest {

    @Test
    public void categoryCatalog_hasTenDistinctCategoriesAndNormalizesFallback() {
        List<String> cats = QuizCategoryCatalog.getAllCategories();
        assertEquals(10, cats.size());
        assertEquals(10, new HashSet<>(cats).size());
        assertEquals(QuizCategoryCatalog.DEFAULT_CATEGORY, QuizCategoryCatalog.normalize(""));
        assertEquals("Mạng máy tính", QuizCategoryCatalog.normalize("  mạng máy tính "));
    }

    @Test
    public void onlineCatalogAsset_containsFiftyValidDiverseQuizzes() throws Exception {
        File assetFile = new File("src/main/assets/online_quiz_catalog_50.json");
        assertTrue("Phải tồn tại online_quiz_catalog_50.json", assetFile.exists());

        String raw = new String(Files.readAllBytes(assetFile.toPath()), StandardCharsets.UTF_8);
        Type listType = new TypeToken<List<QuizSet>>() {}.getType();
        List<QuizSet> quizzes = new Gson().fromJson(raw, listType);

        assertNotNull(quizzes);
        assertEquals(50, quizzes.size());

        Set<String> ids = new HashSet<>();
        Set<String> seenCategories = new HashSet<>();
        int totalQuestions = 0;

        for (QuizSet q : quizzes) {
            assertTrue("Bộ đề không hợp lệ: " + q.getTitle(), QuizValidator.isValidQuizSet(q));
            assertTrue("ID bị trùng: " + q.getId(), ids.add(q.getId()));
            assertNotNull(q.getCategory());
            assertFalse(q.getCategory().trim().isEmpty());
            seenCategories.add(q.getCategory());
            assertFalse("Không chứa chữ Gemini trong generatedBy",
                    q.getGeneratedBy() != null && q.getGeneratedBy().toLowerCase().contains("gemini"));

            assertEquals(5, q.getQuestions().size());
            for (Question item : q.getQuestions()) {
                assertEquals(4, item.getOptions().size());
                assertTrue(item.getCorrectOption() >= 0 && item.getCorrectOption() < 4);
                assertFalse(item.getExplanation() == null || item.getExplanation().trim().isEmpty());
                totalQuestions++;
            }
        }

        assertEquals(10, seenCategories.size());
        assertEquals(250, totalQuestions);
    }
}
