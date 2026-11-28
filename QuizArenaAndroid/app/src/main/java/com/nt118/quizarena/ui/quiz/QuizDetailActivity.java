package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.arena.LobbyActivity;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Chi tiết Bộ đề (QuizDetailActivity)
 * ============================================================================
 */
public class QuizDetailActivity extends AppCompatActivity {

    private QuizSet quizSet;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz_detail);

        quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        TextView tvTitle = findViewById(R.id.tvDetailTitle);
        TextView tvDesc = findViewById(R.id.tvDetailDesc);
        tvTitle.setText(quizSet.getTitle());
        tvDesc.setText(quizSet.getDescription() + "\nSố lượng câu hỏi: " + quizSet.getQuestions().size());

        findViewById(R.id.btnStartSolo).setOnClickListener(v -> {
            Intent intent = new Intent(this, SoloQuizActivity.class);
            intent.putExtra("EXTRA_QUIZ_SET", quizSet);
            startActivity(intent);
        });

        findViewById(R.id.btnHostArenaRoom).setOnClickListener(v -> {
            Intent intent = new Intent(this, LobbyActivity.class);
            intent.putExtra("EXTRA_MODE", "HOST");
            intent.putExtra("EXTRA_QUIZ_SET", quizSet);
            startActivity(intent);
        });

        findViewById(R.id.btnSaveSqliteOffline).setOnClickListener(v -> {
            OfflineQuizDbHelper dbHelper = new OfflineQuizDbHelper(this);
            dbHelper.saveQuizOffline(quizSet);
            Toast.makeText(this, "TODO [TV1]: Hoàn thiện lưu bộ đề vào SQLite OfflineQuizDbHelper!", Toast.LENGTH_SHORT).show();
        });
    }
}
