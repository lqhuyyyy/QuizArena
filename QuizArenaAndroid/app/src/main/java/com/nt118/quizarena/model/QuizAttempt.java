package com.nt118.quizarena.model;

import java.io.Serializable;

public class QuizAttempt implements Serializable {
    private String id;
    private String userUid;
    private String displayName;
    private String quizSetId;
    private String quizTitle;
    private String mode; // "SOLO" | "ARENA" | "OFFLINE"
    private int score;
    private int correctCount;
    private int totalQuestions;
    private String aiFeedback;
    private long completedAt;

    public QuizAttempt() {
    }

    public QuizAttempt(String id, String userUid, String displayName, String quizSetId, String quizTitle,
                       String mode, int score, int correctCount, int totalQuestions, String aiFeedback) {
        this.id = id;
        this.userUid = userUid;
        this.displayName = displayName;
        this.quizSetId = quizSetId;
        this.quizTitle = quizTitle;
        this.mode = mode;
        this.score = score;
        this.correctCount = correctCount;
        this.totalQuestions = totalQuestions;
        this.aiFeedback = aiFeedback;
        this.completedAt = System.currentTimeMillis();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserUid() { return userUid; }
    public void setUserUid(String userUid) { this.userUid = userUid; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getQuizSetId() { return quizSetId; }
    public void setQuizSetId(String quizSetId) { this.quizSetId = quizSetId; }

    public String getQuizTitle() { return quizTitle; }
    public void setQuizTitle(String quizTitle) { this.quizTitle = quizTitle; }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }

    public int getCorrectCount() { return correctCount; }
    public void setCorrectCount(int correctCount) { this.correctCount = correctCount; }

    public int getTotalQuestions() { return totalQuestions; }
    public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }

    public String getAiFeedback() { return aiFeedback; }
    public void setAiFeedback(String aiFeedback) { this.aiFeedback = aiFeedback; }

    public long getCompletedAt() { return completedAt; }
    public void setCompletedAt(long completedAt) { this.completedAt = completedAt; }
}
