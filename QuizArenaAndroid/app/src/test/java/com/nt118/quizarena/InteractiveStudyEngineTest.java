package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.StudyFlashcard;
import com.nt118.quizarena.utils.InteractiveStudyEngine;
import com.nt118.quizarena.utils.QuizValidator;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Unit test kiểm chứng chặt chẽ quy tắc tương tác đúng định dạng & Flashcard ôn tập kiến thức:
 * - Vuốt Đúng/Sai chỉ áp dụng cho bộ đề thực sự có câu TRUE_FALSE (không bịa câu từ MCQ)
 * - Kéo thả Sắp xếp chỉ áp dụng cho bộ đề thực sự có câu ORDERING
 * - Flashcard ôn tập ưu tiên studyFlashcards AI từ PDF, tự fallback hợp lệ cho đề cũ
 */
public class InteractiveStudyEngineTest {

    private QuizSet buildPureMcqQuiz() {
        List<Question> qs = Arrays.asList(
                new Question(Question.TYPE_MCQ, "Cổng HTTPS mặc định là gì?",
                        Arrays.asList("80", "443", "22", "53"), 1, "HTTPS chạy trên cổng 443.", 15),
                new Question(Question.TYPE_MCQ, "SQLite là gì?",
                        Arrays.asList("CSDL cục bộ", "Trình duyệt", "Giao thức mạng", "Ngôn ngữ ảnh"), 0, "CSDL nhúng cục bộ.", 15)
        );
        return new QuizSet("mcq_1", "u1", "Huy", "Đề MCQ thuần", "Mô tả", "easy", qs);
    }

    private QuizSet buildMixedInteractiveQuiz() {
        List<Question> qs = Arrays.asList(
                new Question(Question.TYPE_MCQ, "Cổng HTTPS mặc định?",
                        Arrays.asList("80", "443", "21", "25"), 1, "Cổng 443.", 15),
                new Question(Question.TYPE_TRUE_FALSE, "UDP đảm bảo thứ tự gói tin giống TCP.",
                        Arrays.asList("Đúng", "Sai"), 1, "Sai — chỉ TCP đảm bảo thứ tự gói tin.", 15),
                new Question(Question.TYPE_TRUE_FALSE, "onCreate() chạy trước onResume() trong Android.",
                        Arrays.asList("Đúng", "Sai"), 0, "Đúng — onCreate -> onStart -> onResume.", 15),
                new Question(Question.TYPE_ORDERING, "Sắp xếp 3 bước bắt tay TCP",
                        Arrays.asList("Client gửi SYN", "Server trả SYN-ACK", "Client gửi ACK"), 0,
                        "SYN -> SYN-ACK -> ACK.", 25)
        );
        QuizSet set = new QuizSet("mix_1", "u1", "Huy", "Đề đa định dạng", "Mô tả", "medium", qs);
        set.setStudyFlashcards(Arrays.asList(
                new StudyFlashcard("Bắt tay 3 bước TCP", "SYN → SYN-ACK → ACK", "Đồng bộ Sequence Number hai phía."),
                new StudyFlashcard("Khác biệt TCP và UDP", "TCP tin cậy có kết nối; UDP nhanh phi kết nối", "Video call hay dùng UDP.")
        ));
        return set;
    }

    @Test
    public void formatMatching_pureMcqQuizDoesNotEmitTrueFalseOrOrderingChallenges() {
        QuizSet pureMcq = buildPureMcqQuiz();
        assertFalse(pureMcq.hasTrueFalseQuestions());
        assertFalse(pureMcq.hasOrderingQuestions());
        assertEquals("Trắc nghiệm", pureMcq.getFormatBadgeLabel());

        assertTrue("Đề MCQ thuần không được bịa câu Vuốt Đúng/Sai",
                InteractiveStudyEngine.buildTrueFalseStatementsFromQuiz(pureMcq).isEmpty());
        assertTrue("Đề MCQ thuần không được tạo bài Sắp xếp không liên quan",
                InteractiveStudyEngine.buildOrderingChallengesFromQuiz(pureMcq).isEmpty());
    }

    @Test
    public void formatMatching_mixedQuizExtractsExactTrueFalseAndOrderingQuestionsOnly() {
        QuizSet mixed = buildMixedInteractiveQuiz();
        assertTrue(mixed.hasTrueFalseQuestions());
        assertTrue(mixed.hasOrderingQuestions());
        assertEquals(2, mixed.countTrueFalseQuestions());
        assertEquals(1, mixed.countOrderingQuestions());
        assertEquals("Đa định dạng", mixed.getFormatBadgeLabel());

        List<InteractiveStudyEngine.RapidStatement> tfDeck =
                InteractiveStudyEngine.buildTrueFalseStatementsFromQuiz(mixed);
        assertEquals(2, tfDeck.size());
        assertFalse(tfDeck.get(0).statementIsTrue);
        assertTrue(tfDeck.get(1).statementIsTrue);

        List<InteractiveStudyEngine.OrderingChallenge> ordDeck =
                InteractiveStudyEngine.buildOrderingChallengesFromQuiz(mixed);
        assertEquals(1, ordDeck.size());
        assertEquals(3, ordDeck.get(0).correctSteps.size());
    }

    @Test
    public void flashcards_prioritizesCuratedStudyFlashcardsAndFallsBackGracefully() {
        QuizSet mixedWithCurated = buildMixedInteractiveQuiz();
        List<InteractiveStudyEngine.FlashcardItem> curated =
                InteractiveStudyEngine.buildFlashcards(mixedWithCurated);
        assertEquals(2, curated.size());
        assertTrue(curated.get(0).curatedKnowledgeCard);
        assertEquals("Bắt tay 3 bước TCP", curated.get(0).frontQuestion);

        QuizSet legacyWithoutCurated = buildPureMcqQuiz();
        List<InteractiveStudyEngine.FlashcardItem> fallback =
                InteractiveStudyEngine.buildFlashcards(legacyWithoutCurated);
        assertEquals(2, fallback.size());
        assertFalse(fallback.get(0).curatedKnowledgeCard);
        assertEquals("443", fallback.get(0).backAnswer);
    }

    @Test
    public void validator_acceptsAllThreeValidFormatsAndRejectsBrokenQuestions() {
        assertTrue(QuizValidator.isValidQuizSet(buildPureMcqQuiz()));
        assertTrue(QuizValidator.isValidQuizSet(buildMixedInteractiveQuiz()));

        Question invalidTf = new Question(Question.TYPE_TRUE_FALSE, "Test",
                Arrays.asList("Đúng", "Sai"), 2, "", 15);
        assertFalse(QuizValidator.isValidQuestion(invalidTf));

        Question invalidOrderingTooShort = new Question(Question.TYPE_ORDERING, "Test",
                Arrays.asList("Bước 1", "Bước 2"), 0, "", 20);
        assertFalse(QuizValidator.isValidQuestion(invalidOrderingTooShort));
    }

    @Test
    public void orderingShuffleAndEvaluation_workAccurately() {
        List<String> expected = Arrays.asList("Bước 1", "Bước 2", "Bước 3", "Bước 4");
        List<String> shuffled = InteractiveStudyEngine.shuffleStepsForChallenge(expected, new Random(123L));
        assertNotEquals(expected, shuffled);

        InteractiveStudyEngine.OrderEvaluation perfect =
                InteractiveStudyEngine.evaluateOrder(expected, expected);
        assertTrue(perfect.perfect);
        assertEquals(4, perfect.correctCount);

        List<String> reversed = new ArrayList<>(expected);
        Collections.reverse(reversed);
        InteractiveStudyEngine.OrderEvaluation rev =
                InteractiveStudyEngine.evaluateOrder(reversed, expected);
        assertFalse(rev.perfect);
        assertEquals(0, rev.correctCount);
        assertEquals(4, rev.expectedPositions[0]);
        assertEquals(1, rev.expectedPositions[3]);
    }
}
