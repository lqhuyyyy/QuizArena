package com.nt118.quizarena.ui.quiz;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Chế độ Tự luyện Cá nhân (SoloQuizActivity)
 * ============================================================================
 *
 * TODO [Thành viên 1]:
 * 1. Xử lý sự kiện chọn đáp án -> đổi màu Xanh (đúng) / Đỏ (sai) và hiện lời giải thích q.getExplanation().
 * 2. Chuyển câu tiếp theo, tính điểm qua ScoreCalculator.calculateQuestionScore(...).
 * 3. Cuối bài gọi ApiClient.getService(this).requestStudyFeedback(...) để lấy lời khuyên ôn tập từ Gemini AI,
 *    lưu lịch sử vào FirebaseRepository.saveAttempt(...) và hỗ trợ nút xuất phiếu điểm QuizExportUtils.
 */
public class SoloQuizActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_solo_quiz);

        QuizSet quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        if (!quizSet.getQuestions().isEmpty()) {
            Question first = quizSet.getQuestions().get(0);
            ((TextView) findViewById(R.id.tvSoloProgress)).setText("Câu 1 / " + quizSet.getQuestions().size());
            ((TextView) findViewById(R.id.tvSoloQuestion)).setText(first.getQuestionText());
            ((Button) findViewById(R.id.btnSoloOpt0)).setText("A. " + first.getOptions().get(0));
            ((Button) findViewById(R.id.btnSoloOpt1)).setText("B. " + first.getOptions().get(1));
            ((Button) findViewById(R.id.btnSoloOpt2)).setText("C. " + first.getOptions().get(2));
            ((Button) findViewById(R.id.btnSoloOpt3)).setText("D. " + first.getOptions().get(3));
        }
    }
}
