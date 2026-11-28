package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.utils.ScoreCalculator;
import org.junit.Test;

public class ScoreCalculatorTest {

    @Test
    public void wrongAnswer_alwaysReturnsZero() {
        assertEquals(0, ScoreCalculator.calculateQuestionScore(false, 1200, 15));
    }

    @Test
    public void instantCorrectAnswer_returnsMaxScore() {
        assertEquals(1000, ScoreCalculator.calculateQuestionScore(true, 0, 15));
    }

    @Test
    public void halfTimeCorrectAnswer_returns750() {
        assertEquals(750, ScoreCalculator.calculateQuestionScore(true, 7500, 15));
    }

    @Test
    public void nearTimeoutCorrectAnswer_neverBelowMinimum() {
        int score = ScoreCalculator.calculateQuestionScore(true, 14900, 15);
        assertTrue(score >= ScoreCalculator.MIN_CORRECT_SCORE);
    }

    @Test
    public void expiredAnswer_returnsZero() {
        assertEquals(0, ScoreCalculator.calculateQuestionScore(true, 15000, 15));
    }
}
