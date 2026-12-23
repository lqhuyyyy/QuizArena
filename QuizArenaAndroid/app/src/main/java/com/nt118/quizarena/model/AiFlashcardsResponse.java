package com.nt118.quizarena.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Phản hồi từ API /api/ai/generate-flashcards: bộ Flashcard ôn tập kiến thức trích xuất từ PDF/ghi chú.
 */
public class AiFlashcardsResponse {
    private String title;
    private String description;
    private String generatedBy;
    private List<StudyFlashcard> flashcards = new ArrayList<>();

    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getGeneratedBy() { return generatedBy; }
    public List<StudyFlashcard> getFlashcards() { return flashcards; }
}
