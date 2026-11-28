package com.nt118.quizarena.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Question implements Serializable {
    private String questionText;
    private List<String> options = new ArrayList<>();
    private int correctOption;
    private String explanation;
    private int timeLimitSec = 15;

    public Question() {
    }

    public Question(String questionText, List<String> options, int correctOption, String explanation, int timeLimitSec) {
        this.questionText = questionText;
        this.options = options;
        this.correctOption = correctOption;
        this.explanation = explanation;
        this.timeLimitSec = timeLimitSec;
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
