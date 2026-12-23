package com.nt118.quizarena.model;

import com.google.firebase.firestore.Exclude;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mô hình Câu hỏi đa định dạng hỗ trợ 3 kiểu tương tác trong bài thi:
 * - MCQ: Trắc nghiệm 4 lựa chọn (options.size() == 4, correctOption 0..3)
 * - TRUE_FALSE: Nhận định Đúng/Sai vuốt thẻ trái/phải (options = ["Đúng", "Sai"], correctOption 0=Đúng / 1=Sai)
 * - ORDERING: Sắp xếp thứ tự kéo thả (options lưu chính xác thứ tự đúng từ đầu đến cuối, 3..8 bước)
 */
public class Question implements Serializable {
    public static final String TYPE_MCQ = "MCQ";
    public static final String TYPE_TRUE_FALSE = "TRUE_FALSE";
    public static final String TYPE_ORDERING = "ORDERING";

    private String questionType = TYPE_MCQ;
    private String questionText;
    private List<String> options = new ArrayList<>();
    private int correctOption;
    private String explanation;
    private int timeLimitSec = 15;

    public Question() {
    }

    public Question(String questionText, List<String> options, int correctOption, String explanation, int timeLimitSec) {
        this(TYPE_MCQ, questionText, options, correctOption, explanation, timeLimitSec);
    }

    public Question(String questionType, String questionText, List<String> options,
                    int correctOption, String explanation, int timeLimitSec) {
        this.questionType = normalizeType(questionType, options);
        this.questionText = questionText;
        this.options = options != null ? new ArrayList<>(options) : new ArrayList<>();
        this.correctOption = correctOption;
        this.explanation = explanation;
        this.timeLimitSec = timeLimitSec;
    }

    public String getQuestionType() {
        return normalizeType(questionType, options);
    }

    public void setQuestionType(String questionType) {
        this.questionType = questionType;
    }

    @Exclude
    public String getNormalizedType() {
        return normalizeType(questionType, options);
    }

    @Exclude
    public boolean isMcq() {
        return TYPE_MCQ.equals(getNormalizedType());
    }

    @Exclude
    public boolean isTrueFalse() {
        return TYPE_TRUE_FALSE.equals(getNormalizedType());
    }

    @Exclude
    public boolean isOrdering() {
        return TYPE_ORDERING.equals(getNormalizedType());
    }

    /**
     * Với câu hỏi TRUE_FALSE: correctOption == 0 nghĩa là nhận định ĐÚNG; == 1 nghĩa là SAI.
     */
    @Exclude
    public boolean isTrueFalseStatementCorrect() {
        return correctOption == 0;
    }

    public static String normalizeType(String rawType, List<String> options) {
        if (rawType != null && !rawType.trim().isEmpty()) {
            String upper = rawType.trim().toUpperCase(Locale.US);
            if (TYPE_TRUE_FALSE.equals(upper) || "TF".equals(upper) || "BOOLEAN".equals(upper)) {
                return TYPE_TRUE_FALSE;
            }
            if (TYPE_ORDERING.equals(upper) || "ORDER".equals(upper) || "DRAG_ORDER".equals(upper)) {
                return TYPE_ORDERING;
            }
            if (TYPE_MCQ.equals(upper)) {
                return TYPE_MCQ;
            }
        }
        if (options != null && options.size() == 2) {
            return TYPE_TRUE_FALSE;
        }
        return TYPE_MCQ;
    }

    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    public List<String> getOptions() { return options; }
    public void setOptions(List<String> options) { this.options = options; }

    public int getCorrectOption() { return correctOption; }
    public void setCorrectOption(int correctOption) { this.correctOption = correctOption; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public int getTimeLimitSec() { return timeLimitSec > 0 ? timeLimitSec : 15; }
    public void setTimeLimitSec(int timeLimitSec) { this.timeLimitSec = timeLimitSec; }
}
