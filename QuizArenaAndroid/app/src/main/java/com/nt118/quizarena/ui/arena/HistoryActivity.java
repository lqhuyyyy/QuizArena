package com.nt118.quizarena.ui.arena;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Lịch sử làm bài và thi đấu của tài khoản hiện tại. */
public class HistoryActivity extends AppCompatActivity {
    private TextView tvHistoryInfo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        tvHistoryInfo = findViewById(R.id.tvHistoryInfo);

        UserProfile user = new SessionManager(this).getCurrentUser();
        if (user == null || user.getUid() == null) {
            tvHistoryInfo.setText("Đăng nhập để xem lịch sử làm bài và thi đấu.");
            return;
        }

        tvHistoryInfo.setText("Đang tải lịch sử…");
        FirebaseRepository.getInstance().fetchUserAttempts(this, user.getUid(),
                new FirebaseRepository.DataCallback<List<QuizAttempt>>() {
                    @Override
                    public void onSuccess(List<QuizAttempt> attempts) {
                        renderAttempts(attempts, user.getUid());
                    }

                    @Override
                    public void onError(String message) {
                        tvHistoryInfo.setText("Không tải được lịch sử.");
                        Toast.makeText(HistoryActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void renderAttempts(List<QuizAttempt> attempts, String userUid) {
        List<QuizAttempt> ownAttempts = new ArrayList<>();
        if (attempts != null) {
            for (QuizAttempt attempt : attempts) {
                if (attempt != null && userUid.equals(attempt.getUserUid())) ownAttempts.add(attempt);
            }
        }
        ownAttempts.sort(Comparator.comparingLong(QuizAttempt::getCompletedAt).reversed());

        if (ownAttempts.isEmpty()) {
            tvHistoryInfo.setText("Chưa có lịch sử. Hoàn thành một trận đấu hoặc bài quiz để xem kết quả tại đây.");
            return;
        }

        SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
        StringBuilder text = new StringBuilder();
        for (QuizAttempt attempt : ownAttempts) {
            text.append("• ").append(attempt.getQuizTitle() == null ? "Bài quiz" : attempt.getQuizTitle())
                    .append("\n  Chế độ: ").append(attempt.getMode() == null ? "—" : attempt.getMode())
                    .append(" | Điểm: ").append(attempt.getScore())
                    .append(" | Đúng: ").append(attempt.getCorrectCount()).append("/").append(attempt.getTotalQuestions())
                    .append("\n  ").append(dateFormat.format(new Date(attempt.getCompletedAt())));
            if (attempt.getAiFeedback() != null && !attempt.getAiFeedback().isEmpty()) {
                text.append("\n  ").append(attempt.getAiFeedback());
            }
            text.append("\n\n");
        }
        tvHistoryInfo.setText(text.toString().trim());
    }
}
