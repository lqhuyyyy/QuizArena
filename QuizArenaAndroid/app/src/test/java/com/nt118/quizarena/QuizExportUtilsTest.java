package com.nt118.quizarena;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.utils.QuizExportUtils;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class QuizExportUtilsTest {

    private QuizSet buildSampleQuiz() {
        Question q = new Question(
                "Giao thuc nao dam bao truyen tin cay co bat tay 3 buoc?",
                Arrays.asList("UDP", "TCP", "ICMP", "ARP"),
                1,
                "TCP dung SYN -> SYN-ACK -> ACK.",
                15
        );
        return new QuizSet(
                "quiz_test_1",
                "uid_huy",
                "Le Quang Huy",
                "Mang May Tinh & TCP/IP!",
                "De on tap chuong 4",
                "medium",
                Collections.singletonList(q)
        );
    }

    @Test
    public void buildExportContent_includesQuizQuestionsAndAttemptSummary() {
        QuizSet quiz = buildSampleQuiz();
        QuizAttempt attempt = new QuizAttempt(
                "att_1",
                "uid_huy",
                "Le Quang Huy",
                quiz.getId(),
                quiz.getTitle(),
                "SOLO",
                950,
                1,
                1,
                "Rat tot, hay giu vung phong do!"
        );

        String content = QuizExportUtils.buildExportContent(quiz, attempt);

        assertTrue(content.contains("Mang May Tinh & TCP/IP!"));
        assertTrue(content.contains("950 diem"));
        assertTrue(content.contains("1/1"));
        assertTrue(content.contains("Rat tot, hay giu vung phong do!"));
        assertTrue(content.contains("B. TCP"));
        assertTrue(content.contains("Dap an dung: B"));
        assertTrue(content.contains("TCP dung SYN -> SYN-ACK -> ACK."));
    }

    @Test
    public void buildSafeFileName_sanitizesSpecialCharsAndAddsPrefix() {
        QuizSet quiz = buildSampleQuiz();

        String studyFile = QuizExportUtils.buildSafeFileName(quiz, false);
        String resultFile = QuizExportUtils.buildSafeFileName(quiz, true);

        assertTrue(studyFile.startsWith("BoDe_"));
        assertTrue(studyFile.endsWith(".txt"));
        assertFalse(studyFile.contains("/"));
        assertFalse(studyFile.contains("&"));
        assertFalse(studyFile.contains("!"));

        assertTrue(resultFile.startsWith("KetQua_"));
        assertTrue(resultFile.endsWith(".txt"));
    }
}
