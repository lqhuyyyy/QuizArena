package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.QuestionPreviewAdapter;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.arena.LobbyActivity;
import com.nt118.quizarena.utils.QuizExportUtils;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Chi tiết Bộ đề (QuizDetailActivity)
 * - Hiển thị chi tiết bộ đề, độ khó, số câu & xem trước danh sách câu hỏi
 * - Lưu / Gỡ bộ đề trong SQLite Offline (Lab 4)
 * - Xuất phiếu ôn tập .txt ra App-Specific External Storage (Lab 4)
 * - Bắt đầu chế độ Tự luyện Solo hoặc Mở phòng Đấu trường PIN 6 số
 * ============================================================================
 */
public class QuizDetailActivity extends AppCompatActivity {

    public static final String EXTRA_OFFLINE_MODE = "EXTRA_OFFLINE_MODE";

    private QuizSet quizSet;
    private boolean offlineMode = false;
    private String currentUserUid = "";
    private OfflineQuizDbHelper offlineDbHelper;
    private MaterialButton btnSaveSqliteOffline;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz_detail);

        currentUserUid = SocialAuthHelper.resolvePlayerUid(this);
        offlineDbHelper = new OfflineQuizDbHelper(this);
        btnSaveSqliteOffline = findViewById(R.id.btnSaveSqliteOffline);
        findViewById(R.id.btnDetailBack).setOnClickListener(v -> finish());

        quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        offlineMode = getIntent().getBooleanExtra(EXTRA_OFFLINE_MODE, false);
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        bindQuizMetadata();
        setupQuestionList();
        setupActions();
        refreshOfflineButtonState();
    }

    private void bindQuizMetadata() {
        List<Question> questions = quizSet.getQuestions();
        int qCount = questions != null ? questions.size() : 0;
        int secPerQ = (questions != null && !questions.isEmpty() && questions.get(0) != null)
                ? questions.get(0).getTimeLimitSec() : 15;

        ((TextView) findViewById(R.id.tvDetailTitle)).setText(
                quizSet.getTitle() != null ? quizSet.getTitle() : "Bộ đề QuizArena");

        TextView tvDesc = findViewById(R.id.tvDetailDesc);
        if (quizSet.getDescription() != null && !quizSet.getDescription().trim().isEmpty()) {
            tvDesc.setVisibility(View.VISIBLE);
            tvDesc.setText(quizSet.getDescription().trim());
        } else {
            tvDesc.setVisibility(View.GONE);
        }

        TextView tvModeTag = findViewById(R.id.tvDetailModeTag);
        if (offlineMode) {
            tvModeTag.setText("📴 Chế độ Offline (SQLite)");
            tvModeTag.setBackgroundResource(R.drawable.bg_pill_green);
            tvModeTag.setTextColor(ContextCompat.getColor(this, R.color.arena_success_text));
        } else if (!quizSet.isPublicQuiz()) {
            tvModeTag.setText("🔒 Bộ đề riêng tư");
            tvModeTag.setBackgroundResource(R.drawable.bg_pill_red);
            tvModeTag.setTextColor(ContextCompat.getColor(this, R.color.arena_danger_text));
        } else if (quizSet.getGeneratedBy() != null && quizSet.getGeneratedBy().toLowerCase(Locale.US).contains("gemini")) {
            tvModeTag.setText("✨ Sinh bởi Gemini AI");
        } else {
            tvModeTag.setText("🎓 Ngân hàng đề NT118");
        }

        TextView tvDifficulty = findViewById(R.id.tvDetailDifficulty);
        String diff = quizSet.getDifficulty() != null ? quizSet.getDifficulty().toLowerCase(Locale.US) : "medium";
        if ("easy".equals(diff)) {
            tvDifficulty.setText("🌱 Dễ");
            tvDifficulty.setBackgroundResource(R.drawable.bg_pill_green);
            tvDifficulty.setTextColor(ContextCompat.getColor(this, R.color.arena_success_text));
        } else if ("hard".equals(diff)) {
            tvDifficulty.setText("🔥 Khó");
            tvDifficulty.setBackgroundResource(R.drawable.bg_pill_red);
            tvDifficulty.setTextColor(ContextCompat.getColor(this, R.color.arena_danger_text));
        } else {
            tvDifficulty.setText("⚡ Trung bình");
            tvDifficulty.setBackgroundResource(R.drawable.bg_pill_amber);
            tvDifficulty.setTextColor(ContextCompat.getColor(this, R.color.arena_amber_text));
        }

        ((TextView) findViewById(R.id.tvDetailQuestionCount)).setText("📚 " + qCount + " câu hỏi");
        ((TextView) findViewById(R.id.tvDetailTimeLimit)).setText("⏱ " + secPerQ + " giây/câu");
        ((TextView) findViewById(R.id.tvDetailPreviewHeader)).setText("Danh sách câu hỏi xem trước (" + qCount + ")");

        String creator = quizSet.getCreatorName() != null && !quizSet.getCreatorName().trim().isEmpty()
                ? quizSet.getCreatorName().trim() : "Lê Quang Huy";
        String sourceModel = quizSet.getGeneratedBy() != null && !quizSet.getGeneratedBy().trim().isEmpty()
                ? quizSet.getGeneratedBy().trim() : "QuizArena AI";
        ((TextView) findViewById(R.id.tvDetailAuthor)).setText("👤 " + creator + " • ✨ " + sourceModel);

        String currentUid = SocialAuthHelper.resolvePlayerUid(this);
        MaterialButton btnDelete = findViewById(R.id.btnDetailDelete);
        if (currentUid.equals(quizSet.getCreatorUid()) && quizSet.getId() != null) {
            btnDelete.setVisibility(View.VISIBLE);
            btnDelete.setOnClickListener(v -> confirmDeleteQuiz());
        } else {
            btnDelete.setVisibility(View.GONE);
        }
    }

    private void setupQuestionList() {
        RecyclerView rvQuestions = findViewById(R.id.rvDetailQuestions);
        rvQuestions.setLayoutManager(new LinearLayoutManager(this));
        QuestionPreviewAdapter adapter = new QuestionPreviewAdapter(false);
        adapter.submitList(quizSet.getQuestions());
        rvQuestions.setAdapter(adapter);
    }

    private void setupActions() {
        findViewById(R.id.btnStartSolo).setOnClickListener(v -> {
            if (quizSet.getQuestions() == null || quizSet.getQuestions().isEmpty()) {
                Toast.makeText(this, "Bộ đề chưa có câu hỏi nào.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, SoloQuizActivity.class);
            intent.putExtra("EXTRA_QUIZ_SET", quizSet);
            intent.putExtra(EXTRA_OFFLINE_MODE, offlineMode);
            startActivity(intent);
        });

        findViewById(R.id.btnHostArenaRoom).setOnClickListener(v -> {
            if (quizSet.getQuestions() == null || quizSet.getQuestions().isEmpty()) {
                Toast.makeText(this, "Bộ đề chưa có câu hỏi để mở phòng.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, LobbyActivity.class);
            intent.putExtra("EXTRA_MODE", "HOST");
            intent.putExtra("EXTRA_QUIZ_SET", quizSet);
            startActivity(intent);
        });

        btnSaveSqliteOffline.setOnClickListener(v -> toggleOfflineStorage());
        findViewById(R.id.btnExportQuizTxt).setOnClickListener(v -> exportQuizToTxt());
    }

    private void toggleOfflineStorage() {
        boolean alreadySaved = quizSet.getId() != null
                && offlineDbHelper.isQuizSavedOffline(currentUserUid, quizSet.getId());
        if (alreadySaved) {
            boolean removed = offlineDbHelper.deleteOfflineQuiz(currentUserUid, quizSet.getId());
            FirebaseRepository.getInstance().deleteUserSavedQuiz(this, currentUserUid, quizSet.getId(),
                    new FirebaseRepository.DataCallback<Void>() {
                        @Override public void onSuccess(Void unused) { }
                        @Override public void onError(String message) {
                            if (!isFinishing()) Toast.makeText(QuizDetailActivity.this,
                                    "Đã gỡ trên thiết bị, chưa gỡ được trên Cloud: " + message, Toast.LENGTH_LONG).show();
                        }
                    });
            if (removed) {
                Toast.makeText(this, "Đã gỡ khỏi danh sách trên thiết bị.", Toast.LENGTH_SHORT).show();
            }
        } else {
            boolean saved = offlineDbHelper.saveQuizOffline(currentUserUid, quizSet);
            if (saved) {
                Toast.makeText(this, "Đã lưu trên thiết bị.", Toast.LENGTH_SHORT).show();
                FirebaseRepository.getInstance().saveUserSavedQuiz(this, currentUserUid, quizSet,
                        new FirebaseRepository.DataCallback<QuizSet>() {
                            @Override public void onSuccess(QuizSet saved) { }
                            @Override public void onError(String message) {
                                if (!isFinishing()) Toast.makeText(QuizDetailActivity.this,
                                        "Chưa đồng bộ được lên Cloud: " + message, Toast.LENGTH_LONG).show();
                            }
                        });
            } else {
                Toast.makeText(this, "Không thể lưu bộ đề vào SQLite.", Toast.LENGTH_SHORT).show();
            }
        }
        refreshOfflineButtonState();
    }

    private void refreshOfflineButtonState() {
        boolean isSaved = quizSet.getId() != null
                && offlineDbHelper.isQuizSavedOffline(currentUserUid, quizSet.getId());
        if (isSaved) {
            btnSaveSqliteOffline.setText("✓ Đã lưu (Cloud + Offline)");
            btnSaveSqliteOffline.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.arena_success_soft)));
            btnSaveSqliteOffline.setTextColor(ContextCompat.getColor(this, R.color.arena_success_text));
        } else {
            btnSaveSqliteOffline.setText("💾 Lưu Offline (SQLite)");
            btnSaveSqliteOffline.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(this, android.R.color.transparent)));
            btnSaveSqliteOffline.setTextColor(ContextCompat.getColor(this, R.color.ink_primary));
        }
    }

    private void exportQuizToTxt() {
        try {
            File exportedFile = QuizExportUtils.exportAttemptSummary(this, quizSet, null);
            new AlertDialog.Builder(this)
                    .setTitle("📄 Xuất file ôn tập thành công")
                    .setMessage("Tên file:\n" + exportedFile.getName()
                            + "\n\nĐường dẫn lưu (App-Specific Storage):\n"
                            + exportedFile.getAbsolutePath())
                    .setPositiveButton("Đóng", null)
                    .show();
        } catch (IOException e) {
            Toast.makeText(this, "Lỗi xuất file .txt: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmDeleteQuiz() {
        new AlertDialog.Builder(this)
                .setTitle("Xóa bộ đề này?")
                .setMessage("Bộ đề \"" + quizSet.getTitle() + "\" sẽ bị xóa khỏi Cloud Firestore và bộ nhớ Offline (nếu có).")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (dialog, which) -> {
                    FirebaseRepository.getInstance().deleteQuizSet(this, quizSet.getId(),
                            new FirebaseRepository.DataCallback<Void>() {
                                @Override
                                public void onSuccess(Void unused) {
                                    offlineDbHelper.deleteOfflineQuiz(currentUserUid, quizSet.getId());
                                    FirebaseRepository.getInstance().deleteUserSavedQuiz(
                                            QuizDetailActivity.this, currentUserUid, quizSet.getId(), null);
                                    Toast.makeText(QuizDetailActivity.this, "Đã xóa bộ đề.", Toast.LENGTH_SHORT).show();
                                    finish();
                                }

                                @Override
                                public void onError(String message) {
                                    Toast.makeText(QuizDetailActivity.this, "Lỗi xóa: " + message, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .show();
    }
}
