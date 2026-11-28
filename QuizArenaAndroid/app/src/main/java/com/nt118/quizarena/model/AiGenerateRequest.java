package com.nt118.quizarena.model;

public class AiGenerateRequest {
    private String rawText;
    private int count;
    private String difficulty;

    public AiGenerateRequest(String rawText, int count, String difficulty) {
        this.rawText = rawText;
        this.count = count;
        this.difficulty = difficulty;
    }

    public String getRawText() { return rawText; }
    public int getCount() { return count; }
    public String getDifficulty() { return difficulty; }
}
