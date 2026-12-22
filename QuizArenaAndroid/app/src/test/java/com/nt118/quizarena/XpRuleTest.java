package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizAttempt;

import org.junit.Test;

import java.util.Arrays;

public class XpRuleTest {

    @Test
    public void shouldAwardXp_onlyForPositiveArenaAttempts() {
        QuizAttempt arena = new QuizAttempt("a1", "u1", "PoPo", "q1", "Test", "ARENA", 767, 1, 3, "");
        QuizAttempt arenaZero = new QuizAttempt("a2", "u1", "PoPo", "q1", "Test", "ARENA", 0, 0, 3, "");
        QuizAttempt solo = new QuizAttempt("s1", "u1", "PoPo", "q1", "Test", "SOLO", 1800, 2, 3, "");
        QuizAttempt offline = new QuizAttempt("o1", "u1", "PoPo", "q1", "Test", "OFFLINE", 2400, 3, 3, "");

        assertTrue(FirebaseRepository.shouldAwardXp(arena));
        assertFalse(FirebaseRepository.shouldAwardXp(arenaZero));
        assertFalse(FirebaseRepository.shouldAwardXp(solo));
        assertFalse(FirebaseRepository.shouldAwardXp(offline));
        assertFalse(FirebaseRepository.shouldAwardXp(null));
    }

    @Test
    public void sumArenaXp_ignoresSoloAndOfflineScores() {
        QuizAttempt arena1 = new QuizAttempt("a1", "u1", "PoPo", "q1", "Test", "ARENA", 767, 1, 3, "");
        QuizAttempt arena2 = new QuizAttempt("a2", "u1", "PoPo", "q2", "Test", "ARENA", 1233, 2, 3, "");
        QuizAttempt solo = new QuizAttempt("s1", "u1", "PoPo", "q1", "Test", "SOLO", 1800, 2, 3, "");
        QuizAttempt offline = new QuizAttempt("o1", "u1", "PoPo", "q1", "Test", "OFFLINE", 2400, 3, 3, "");

        assertEquals(2000, FirebaseRepository.sumArenaXp(Arrays.asList(arena1, solo, offline, arena2)));
    }
}
