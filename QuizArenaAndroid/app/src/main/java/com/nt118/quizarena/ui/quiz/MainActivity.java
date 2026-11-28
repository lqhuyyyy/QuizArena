package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.ui.arena.HistoryActivity;
import com.nt118.quizarena.ui.arena.LobbyActivity;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

import java.util.List;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Trang chủ & Ngân hàng đề (MainActivity)
 * Nhánh làm việc: feat/member1-ai-quiz-offline
 * ============================================================================
 *
 * TODO [Thành viên 1]:
 * 1. Thiết kế item_quiz_set.xml và tạo QuizSetAdapter gắn vào rvQuizSets.
 * 2. Bổ sung bộ lọc Tab / Chip: "Tất cả đề Cloud (Firestore)" vs "Đã lưu Offline (SQLite)".
 * 3. Bổ sung ô tìm kiếm từ khóa bộ đề theo thời gian thực.
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SessionManager sessionManager = new SessionManager(this);
        UserProfile user = sessionManager.getCurrentUser();
        TextView tvWelcome = findViewById(R.id.tvWelcomeUser);
        if (user != null) {
            tvWelcome.setText("Xin chào, " + user.getDisplayName());
        }

        EditText edtPin = findViewById(R.id.edtRoomPinHome);
        findViewById(R.id.btnQuickJoinPin).setOnClickListener(v -> {
            String pin = edtPin.getText().toString().trim();
            if (!QuizValidator.isValidRoomPin(pin)) {
                edtPin.setError("Mã PIN phải gồm đúng 6 chữ số");
                return;
            }
            Intent intent = new Intent(this, LobbyActivity.class);
            intent.putExtra("EXTRA_MODE", "JOIN");
            intent.putExtra("EXTRA_ROOM_PIN", pin);
            startActivity(intent);
        });

        findViewById(R.id.btnGoAiCreate).setOnClickListener(v ->
                startActivity(new Intent(this, AiGenerateActivity.class)));

        findViewById(R.id.btnGoHistoryHome).setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));

        findViewById(R.id.btnOpenSampleQuizDetail).setOnClickListener(v -> {
            Intent intent = new Intent(this, QuizDetailActivity.class);
            intent.putExtra("EXTRA_QUIZ_SET", FirebaseRepository.getInstance().getDefaultSeedQuiz());
            startActivity(intent);
        });

        loadQuizSetsPreview();
    }

    private void loadQuizSetsPreview() {
        TextView tvSummary = findViewById(R.id.tvQuizListSummary);
        FirebaseRepository.getInstance().fetchQuizSets(this, new FirebaseRepository.DataCallback<List<QuizSet>>() {
            @Override
            public void onSuccess(List<QuizSet> result) {
                tvSummary.setText("Ngân hàng đề hiện có: " + result.size() + " bộ đề (TODO [TV1]: gắn RecyclerView Adapter)");
            }

            @Override
            public void onError(String message) {
                Toast.makeText(MainActivity.this, "Lỗi tải đề: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
