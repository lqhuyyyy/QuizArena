package com.nt118.quizarena;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.utils.QuizValidator;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class QuizValidatorTest {

    @Test
    public void roomPin_validSixDigits_returnsTrue() {
        assertTrue(QuizValidator.isValidRoomPin("482910"));
    }

    @Test
    public void roomPin_invalidFormat_returnsFalse() {
        assertFalse(QuizValidator.isValidRoomPin("12345"));
        assertFalse(QuizValidator.isValidRoomPin("12A456"));
    }

    @Test
    public void emailValidation_worksCorrectly() {
        assertTrue(QuizValidator.isValidEmail("24520669@gm.uit.edu.vn"));
        assertFalse(QuizValidator.isValidEmail("invalid-email"));
    }

    @Test
    public void phoneValidationAndNormalization_worksForVietnamAndInternational() {
        assertTrue(QuizValidator.isValidPhone("0912345678"));
        assertTrue(QuizValidator.isValidPhone("+84 912-345-678"));
        assertTrue(QuizValidator.isValidEmailOrPhone("0912345678"));
        assertTrue(QuizValidator.isValidEmailOrPhone("huy@uit.edu.vn"));
        assertFalse(QuizValidator.isValidPhone("12345"));
        assertFalse(QuizValidator.isValidEmailOrPhone("abc"));

        assertEquals("0912345678", QuizValidator.normalizePhone("+84 912-345-678"));
        String mapped = QuizValidator.toFirebaseAuthEmail("+84 912 345 678");
        assertTrue(QuizValidator.isSyntheticPhoneEmail(mapped));
        assertEquals("0912345678", QuizValidator.extractDisplayIdentifier(mapped));
    }

    @Test
    public void quizSetValidation_validSet_returnsTrue() {
        Question q = new Question(
                "TCP thuộc tầng nào?",
                Arrays.asList("Application", "Transport", "Network", "Physical"),
                1,
                "TCP nằm ở tầng Transport.",
                15
        );
        QuizSet set = new QuizSet("id1", "u1", "Huy", "Đề Mạng", "Mô tả", "easy", Collections.singletonList(q));
        assertTrue(QuizValidator.isValidQuizSet(set));
    }
}
