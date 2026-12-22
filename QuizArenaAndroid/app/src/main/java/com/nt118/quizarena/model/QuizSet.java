package com.nt118.quizarena.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class QuizSet implements Serializable {
    private String id;
    private String creatorUid;
    private String creatorName;
    private String title;
    private String description;
    private String category;   // Chủ đề bộ đề (ví dụ: "Mạng máy tính", "Tiếng Anh", "Toán học"...)
    private String difficulty; // "easy" | "medium" | "hard"
    private boolean publicQuiz = true;
    private String generatedBy;
    private long createdAt;
    private List<Question> questions = new ArrayList<>();

    public QuizSet() {
    }

    public QuizSet(String id, String creatorUid, String creatorName, String title, String description, String difficulty, List<Question> questions) {
        this.id = id;
        this.creatorUid = creatorUid;
        this.creatorName = creatorName;
        this.title = title;
        this.description = description;
        this.category = "Kiến thức tổng hợp";
        this.difficulty = difficulty;
        this.questions = questions;
        this.createdAt = System.currentTimeMillis();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCreatorUid() { return creatorUid; }
    public void setCreatorUid(String creatorUid) { this.creatorUid = creatorUid; }

    public String getCreatorName() { return creatorName; }
    public void setCreatorName(String creatorName) { this.creatorName = creatorName; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getDifficulty() { return difficulty; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }

    public boolean isPublicQuiz() { return publicQuiz; }
    public void setPublicQuiz(boolean publicQuiz) { this.publicQuiz = publicQuiz; }

    public String getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(String generatedBy) { this.generatedBy = generatedBy; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public List<Question> getQuestions() { return questions; }
    public void setQuestions(List<Question> questions) { this.questions = questions; }
}
