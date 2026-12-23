package com.nt118.quizarena.model;

import java.io.Serializable;

/**
 * Thẻ ghi nhớ kiến thức (Study Flashcard) gắn kèm một bộ đề để học trước / ôn tập kiến thức,
 * tách biệt hoàn toàn với câu hỏi làm bài thi.
 */
public class StudyFlashcard implements Serializable {
    private String front;
    private String back;
    private String hint;

    public StudyFlashcard() {
    }

    public StudyFlashcard(String front, String back, String hint) {
        this.front = front;
        this.back = back;
        this.hint = hint;
    }

    public String getFront() { return front; }
    public void setFront(String front) { this.front = front; }

    public String getBack() { return back; }
    public void setBack(String back) { this.back = back; }

    public String getHint() { return hint; }
    public void setHint(String hint) { this.hint = hint; }
}
