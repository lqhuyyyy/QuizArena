package com.nt118.quizarena.utils;

import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.StudyFlashcard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Bộ xử lý dữ liệu thuần Java cho các định dạng câu hỏi cảm ứng & ôn tập kiến thức Flashcard:
 * 1. Đúng/Sai thực (Question.TYPE_TRUE_FALSE): trích xuất nhận định Đúng/Sai từ chính bộ đề phù hợp.
 * 2. Sắp xếp thứ tự thực (Question.TYPE_ORDERING): trích xuất bài tập sắp xếp từ chính bộ đề + xáo trộn + chấm điểm từng vị trí.
 * 3. Flashcard ôn tập kiến thức: ưu tiên bộ studyFlashcards do AI/ngân hàng biên soạn từ tài liệu;
 *    tự động tạo thẻ tóm tắt kiến thức từ câu hỏi (MCQ / Đúng-Sai / Sắp xếp) nếu bộ đề cũ chưa có sẵn.
 */
public final class InteractiveStudyEngine {

    public static final int DEFAULT_RAPID_TIME_SEC = 60;

    private InteractiveStudyEngine() {}

    // =========================================================================
    // 1. NHẬN ĐỊNH ĐÚNG / SAI THỰC (TRUE_FALSE QUESTIONS ONLY)
    // =========================================================================
    public static final class RapidStatement {
        public final String category;
        public final String questionPrompt;
        public final String proposedAnswer;
        public final boolean statementIsTrue;
        public final String trueAnswer;
        public final String explanation;
        public final int timeLimitSec;

        public RapidStatement(String category, String questionPrompt, String proposedAnswer,
                              boolean statementIsTrue, String trueAnswer, String explanation, int timeLimitSec) {
            this.category = category;
            this.questionPrompt = questionPrompt;
            this.proposedAnswer = proposedAnswer;
            this.statementIsTrue = statementIsTrue;
            this.trueAnswer = trueAnswer;
            this.explanation = explanation;
            this.timeLimitSec = timeLimitSec > 0 ? timeLimitSec : 15;
        }
    }

    /**
     * Chỉ trích xuất các câu hỏi có định dạng TRUE_FALSE thực sự từ QuizSet (không bịa câu từ MCQ).
     */
    public static List<RapidStatement> buildTrueFalseStatementsFromQuiz(QuizSet quizSet) {
        List<RapidStatement> result = new ArrayList<>();
        if (quizSet == null || quizSet.getQuestions() == null) return result;
        String cat = (quizSet.getCategory() != null && !quizSet.getCategory().trim().isEmpty())
                ? quizSet.getCategory().trim() : QuizCategoryCatalog.DEFAULT_CATEGORY;

        for (Question q : quizSet.getQuestions()) {
            if (q == null || !q.isTrueFalse() || q.getQuestionText() == null || q.getQuestionText().trim().isEmpty()) {
                continue;
            }
            boolean isTrue = q.isTrueFalseStatementCorrect();
            String answerLabel = isTrue ? "Đúng" : "Sai";
            String exp = (q.getExplanation() != null && !q.getExplanation().trim().isEmpty())
                    ? q.getExplanation().trim()
                    : ("Nhận định này là " + answerLabel + ".");
            result.add(new RapidStatement(
                    cat,
                    q.getQuestionText().trim(),
                    "Vuốt phải nếu ĐÚNG · Vuốt trái nếu SAI",
                    isTrue,
                    answerLabel,
                    exp,
                    q.getTimeLimitSec()
            ));
        }
        return result;
    }

    // =========================================================================
    // 2. FLASHCARD ÔN TẬP KIẾN THỨC (KNOWLEDGE STUDY ONLY — NOT EXAM)
    // =========================================================================
    public static final class FlashcardItem {
        public final int originalIndex;
        public final String category;
        public final String frontQuestion;
        public final String backAnswer;
        public final String backExplanation;
        public final boolean curatedKnowledgeCard;

        public FlashcardItem(int originalIndex, String category, String frontQuestion,
                             String backAnswer, String backExplanation, boolean curatedKnowledgeCard) {
            this.originalIndex = originalIndex;
            this.category = category;
            this.frontQuestion = frontQuestion;
            this.backAnswer = backAnswer;
            this.backExplanation = backExplanation;
            this.curatedKnowledgeCard = curatedKnowledgeCard;
        }
    }

    /**
     * Trả danh sách Flashcard ôn tập kiến thức cho một QuizSet:
     * - Ưu tiên sử dụng bộ studyFlashcards do AI / ngân hàng đề biên soạn từ tài liệu gốc.
     * - Nếu bộ đề cũ chưa có studyFlashcards, tự động chuyển đổi kiến thức từ các câu hỏi (MCQ / Đúng-Sai / Sắp xếp).
     */
    public static List<FlashcardItem> buildFlashcards(QuizSet quizSet) {
        List<FlashcardItem> cards = new ArrayList<>();
        if (quizSet == null) return cards;

        String cat = (quizSet.getCategory() != null && !quizSet.getCategory().trim().isEmpty())
                ? quizSet.getCategory().trim() : QuizCategoryCatalog.DEFAULT_CATEGORY;

        List<StudyFlashcard> curated = quizSet.getStudyFlashcards();
        if (curated != null && !curated.isEmpty()) {
            int idx = 1;
            for (StudyFlashcard sf : curated) {
                if (sf == null) continue;
                String front = sf.getFront() != null ? sf.getFront().trim() : "";
                String back = sf.getBack() != null ? sf.getBack().trim() : "";
                if (front.isEmpty() || back.isEmpty()) continue;
                String hint = (sf.getHint() != null && !sf.getHint().trim().isEmpty())
                        ? sf.getHint().trim()
                        : "Ghi nhớ trọng tâm kiến thức này trước khi làm bài kiểm tra.";
                cards.add(new FlashcardItem(idx++, cat, front, back, hint, true));
            }
            if (!cards.isEmpty()) {
                return cards;
            }
        }

        if (quizSet.getQuestions() == null) return cards;
        int index = 1;
        for (Question q : quizSet.getQuestions()) {
            if (q == null || q.getQuestionText() == null || q.getQuestionText().trim().isEmpty()) continue;
            List<String> opts = q.getOptions();
            if (opts == null || opts.isEmpty()) continue;

            String front = q.getQuestionText().trim();
            String back;
            if (q.isTrueFalse()) {
                back = q.isTrueFalseStatementCorrect() ? "Nhận định ĐÚNG" : "Nhận định SAI";
            } else if (q.isOrdering()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < opts.size(); i++) {
                    if (i > 0) sb.append("\n");
                    sb.append(i + 1).append(". ").append(opts.get(i).trim());
                }
                back = sb.toString();
            } else {
                int correctIdx = Math.max(0, Math.min(opts.size() - 1, q.getCorrectOption()));
                back = opts.get(correctIdx).trim();
            }

            String exp = (q.getExplanation() != null && !q.getExplanation().trim().isEmpty())
                    ? q.getExplanation().trim()
                    : "Ghi nhớ kiến thức cốt lõi này trước khi bước vào bài thi.";
            cards.add(new FlashcardItem(index++, cat, front, back, exp, false));
        }
        return cards;
    }

    // =========================================================================
    // 3. SẮP XẾP THỨ TỰ THỰC (ORDERING QUESTIONS ONLY)
    // =========================================================================
    public static final class OrderingChallenge {
        public final String id;
        public final String shortLabel;
        public final String category;
        public final String title;
        public final String promptHint;
        public final List<String> correctSteps;
        public final String summaryExplanation;

        public OrderingChallenge(String id, String shortLabel, String category, String title,
                                 String promptHint, List<String> correctSteps, String summaryExplanation) {
            this.id = id;
            this.shortLabel = shortLabel;
            this.category = category;
            this.title = title;
            this.promptHint = promptHint;
            this.correctSteps = Collections.unmodifiableList(new ArrayList<>(correctSteps));
            this.summaryExplanation = summaryExplanation;
        }
    }

    public static final class OrderEvaluation {
        public final int correctCount;
        public final int totalCount;
        public final boolean perfect;
        public final boolean[] slotMatches;
        public final int[] expectedPositions; // 1-indexed correct position for each current item

        public OrderEvaluation(int correctCount, int totalCount, boolean[] slotMatches, int[] expectedPositions) {
            this.correctCount = correctCount;
            this.totalCount = totalCount;
            this.perfect = (totalCount > 0 && correctCount == totalCount);
            this.slotMatches = slotMatches;
            this.expectedPositions = expectedPositions;
        }
    }

    /**
     * Chỉ trích xuất các câu hỏi có định dạng ORDERING thực sự từ QuizSet.
     */
    public static List<OrderingChallenge> buildOrderingChallengesFromQuiz(QuizSet quizSet) {
        List<OrderingChallenge> list = new ArrayList<>();
        if (quizSet == null || quizSet.getQuestions() == null) return list;

        String cat = (quizSet.getCategory() != null && !quizSet.getCategory().trim().isEmpty())
                ? quizSet.getCategory().trim() : QuizCategoryCatalog.DEFAULT_CATEGORY;

        int num = 1;
        for (Question q : quizSet.getQuestions()) {
            if (q == null || !q.isOrdering() || q.getOptions() == null || q.getOptions().size() < 3) {
                continue;
            }
            String title = q.getQuestionText() != null ? q.getQuestionText().trim() : ("Câu sắp xếp " + num);
            String exp = (q.getExplanation() != null && !q.getExplanation().trim().isEmpty())
                    ? q.getExplanation().trim()
                    : "Sắp xếp đúng tuần tự các bước từ vị trí #1 đến vị trí cuối.";
            list.add(new OrderingChallenge(
                    "ord_" + num,
                    "Câu " + num,
                    cat,
                    title,
                    "Kéo thả hoặc bấm ▲ ▼ để xếp đúng thứ tự từ trên xuống dưới",
                    q.getOptions(),
                    exp
            ));
            num++;
        }
        return list;
    }

    /**
     * Xáo trộn danh sách bước sao cho đảm bảo KHÔNG trùng khớp sẵn 100% với đáp án gốc.
     */
    public static List<String> shuffleStepsForChallenge(List<String> correctSteps, Random rng) {
        List<String> shuffled = new ArrayList<>(correctSteps);
        if (shuffled.size() <= 1) return shuffled;
        Random random = rng != null ? rng : new Random();
        for (int attempt = 0; attempt < 10; attempt++) {
            Collections.shuffle(shuffled, random);
            if (!shuffled.equals(correctSteps)) {
                return shuffled;
            }
        }
        Collections.swap(shuffled, 0, shuffled.size() - 1);
        return shuffled;
    }

    public static OrderEvaluation evaluateOrder(List<String> currentOrder, List<String> correctOrder) {
        int n = correctOrder != null ? correctOrder.size() : 0;
        boolean[] matches = new boolean[n];
        int[] expected = new int[n];
        int correctCount = 0;

        for (int i = 0; i < n; i++) {
            String cur = (currentOrder != null && i < currentOrder.size()) ? currentOrder.get(i) : "";
            int realIdx = correctOrder.indexOf(cur);
            expected[i] = realIdx >= 0 ? (realIdx + 1) : (i + 1);
            boolean ok = cur != null && cur.equals(correctOrder.get(i));
            matches[i] = ok;
            if (ok) correctCount++;
        }
        return new OrderEvaluation(correctCount, n, matches, expected);
    }
}
