package com.nt118.quizarena.model;

import java.util.List;
import java.util.Map;

public class AiFeedbackRequest {
    private String quizTitle;
    private int correctCount;
    private int totalQuestions;
    private List<Map<String, String>> wrongQuestions;

    public AiFeedbackRequest(String quizTitle, int correctCount, int totalQuestions, List<Map<String, String>> wrongQuestions) {
        this.quizTitle = quizTitle;
        this.correctCount = correctCount;
        this.totalQuestions = totalQuestions;
        this.wrongQuestions = wrongQuestions;
    }

    public String getQuizTitle() { return quizTitle; }
    public int getCorrectCount() { return correctCount; }
    public int getTotalQuestions() { return totalQuestions; }
    public List<Map<String, String>> getWrongQuestions() { return wrongQuestions; }
}
