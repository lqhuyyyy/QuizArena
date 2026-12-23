package com.nt118.quizarena.model;

public class AiGenerateRequest {
    private String rawText;
    private int count;
    private String difficulty;
    private String questionFormat;     // "MCQ" | "TRUE_FALSE" | "ORDERING" | "MIXED"
    private boolean includeFlashcards;

    public AiGenerateRequest(String rawText, int count, String difficulty) {
        this(rawText, count, difficulty, "MCQ", false);
    }

    public AiGenerateRequest(String rawText, int count, String difficulty,
                             String questionFormat, boolean includeFlashcards) {
        this.rawText = rawText;
        this.count = count;
        this.difficulty = difficulty;
        this.questionFormat = questionFormat;
        this.includeFlashcards = includeFlashcards;
    }

    public String getRawText() { return rawText; }
    public int getCount() { return count; }
    public String getDifficulty() { return difficulty; }
    public String getQuestionFormat() { return questionFormat; }
    public boolean isIncludeFlashcards() { return includeFlashcards; }
}
