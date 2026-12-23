package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.utils.QuizCategoryCatalog;
import com.nt118.quizarena.utils.QuizValidator;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Unit test kiểm chứng danh mục 10 chủ đề, toàn vẹn dữ liệu 200 bộ đề đa định dạng
 * (MCQ, TRUE_FALSE vuốt thẻ, ORDERING kéo thả + studyFlashcards ôn tập) và nhãn "100+ bộ đề".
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
    public void onlineCatalogAsset_containsTwoHundredValidMultiFormatQuizzesWithFlashcards() throws Exception {
        File assetFile = new File("src/main/assets/online_quiz_catalog_200.json");
        if (!assetFile.exists()) {
            assetFile = new File("app/src/main/assets/online_quiz_catalog_200.json");
        }
        assertTrue("Phải tồn tại online_quiz_catalog_200.json", assetFile.exists());

        String raw = new String(Files.readAllBytes(assetFile.toPath()), StandardCharsets.UTF_8);
        assertFalse("Không chứa chữ Gemini trong toàn bộ kho đề",
                raw.toLowerCase().contains("gemini"));

        Type listType = new TypeToken<List<QuizSet>>() {}.getType();
        List<QuizSet> quizzes = new Gson().fromJson(raw, listType);

        assertNotNull(quizzes);
        assertEquals(200, quizzes.size());

        Set<String> ids = new HashSet<>();
        Set<String> titles = new HashSet<>();
        Map<String, Integer> categoryCounts = new HashMap<>();
        int mcqQuizzes = 0;
        int tfQuizzes = 0;
        int ordQuizzes = 0;
        int mixedQuizzes = 0;
        int totalQuestions = 0;

        for (QuizSet q : quizzes) {
            assertTrue("Bộ đề không hợp lệ: " + q.getTitle(), QuizValidator.isValidQuizSet(q));
            assertTrue("ID bị trùng: " + q.getId(), ids.add(q.getId()));
            assertTrue("Tiêu đề bị trùng: " + q.getTitle(), titles.add(q.getTitle()));
            assertNotNull(q.getCategory());
            assertFalse(q.getCategory().trim().isEmpty());
            assertTrue("Mỗi bộ đề phải có sẵn studyFlashcards ôn tập: " + q.getId(),
                    q.hasCustomStudyFlashcards());
            categoryCounts.put(q.getCategory(), categoryCounts.getOrDefault(q.getCategory(), 0) + 1);

            int mcqCount = q.countMcqQuestions();
            int tfCount = q.countTrueFalseQuestions();
            int ordCount = q.countOrderingQuestions();
            int distinctTypes = (mcqCount > 0 ? 1 : 0) + (tfCount > 0 ? 1 : 0) + (ordCount > 0 ? 1 : 0);
            if (distinctTypes >= 2) mixedQuizzes++;
            else if (tfCount > 0) tfQuizzes++;
            else if (ordCount > 0) ordQuizzes++;
            else mcqQuizzes++;

            assertTrue("Bộ đề phải có ít nhất 3 câu hỏi", q.getQuestions().size() >= 3);
            for (Question item : q.getQuestions()) {
                assertEquals("Các lựa chọn/bước không được trùng nhau ở câu: " + item.getQuestionText(),
                        item.getOptions().size(), new HashSet<>(item.getOptions()).size());
                assertFalse(item.getExplanation() == null || item.getExplanation().trim().isEmpty());
                totalQuestions++;
            }
        }

        assertEquals(10, categoryCounts.size());
        for (String expectedCat : QuizCategoryCatalog.getAllCategories()) {
            assertEquals("Mỗi chủ đề phải có đúng 20 bộ đề: " + expectedCat,
                    Integer.valueOf(20), categoryCounts.get(expectedCat));
        }
        assertTrue("Phải có đề Trắc nghiệm thuần", mcqQuizzes >= 50);
        assertTrue("Phải có đề chuyên Vuốt Đúng/Sai", tfQuizzes >= 20);
        assertTrue("Phải có đề chuyên Sắp xếp thứ tự", ordQuizzes >= 15);
        assertTrue("Phải có đề Đa định dạng", mixedQuizzes >= 30);
        assertTrue(totalQuestions >= 900);

        // Trang đầu tiên 20 bộ đề (sắp xếp createdAt giảm dần) phủ đều cả 10 chủ đề & đủ các định dạng
        List<QuizSet> sortedDesc = new ArrayList<>(quizzes);
        sortedDesc.sort(Comparator.comparingLong(QuizSet::getCreatedAt).reversed());
        Set<String> firstPageCategories = new HashSet<>();
        boolean page1HasTf = false;
        boolean page1HasOrd = false;
        for (int i = 0; i < 20; i++) {
            QuizSet item = sortedDesc.get(i);
            firstPageCategories.add(item.getCategory());
            if (item.hasTrueFalseQuestions()) page1HasTf = true;
            if (item.hasOrderingQuestions()) page1HasOrd = true;
        }
        assertEquals("20 bộ đề đầu tiên phải phủ đủ 10 thể loại", 10, firstPageCategories.size());
        assertTrue("Trang 1 phải có câu Đúng/Sai", page1HasTf);
        assertTrue("Trang 1 phải có câu Sắp xếp thứ tự", page1HasOrd);
    }

    @Test
    public void allTabCountLabel_showsHundredPlusWhenOnlineAllTabHasMoreOrHundredPlus() {
        assertEquals("100+ bộ đề", FirebaseRepository.formatAllTabCountLabel(20, true, true));
        assertEquals("100+ bộ đề", FirebaseRepository.formatAllTabCountLabel(100, true, false));
        assertEquals("100+ bộ đề", FirebaseRepository.formatAllTabCountLabel(180, true, false));
        assertEquals("12 bộ đề", FirebaseRepository.formatAllTabCountLabel(12, true, false));
        assertEquals("20 bộ đề", FirebaseRepository.formatAllTabCountLabel(20, false, true));
        assertEquals("0 bộ đề", FirebaseRepository.formatAllTabCountLabel(-5, false, false));
    }
}
