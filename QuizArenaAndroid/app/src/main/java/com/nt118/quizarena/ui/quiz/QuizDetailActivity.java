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
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.QuizExportUtils;
import com.nt118.quizarena.utils.QuizThemeCatalog;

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
    private QuestionPreviewAdapter questionAdapter;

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
        applyActiveTheme();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyActiveTheme();
    }

    private void applyActiveTheme() {
        QuizThemeCatalog.QuizTheme theme = ThemeBinder.applyOrRecreateIfChanged(this);
        if (questionAdapter != null) {
            questionAdapter.setActiveTheme(theme);
        }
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
        String categoryLabel = (quizSet.getCategory() != null && !quizSet.getCategory().trim().isEmpty())
                ? quizSet.getCategory().trim() : null;
        if (categoryLabel != null) {
            tvModeTag.setText(categoryLabel);
            tvModeTag.setBackgroundResource(R.drawable.bg_pill_coral);
            tvModeTag.setTextColor(ContextCompat.getColor(this, R.color.brand_coral));
        } else if (offlineMode) {
            tvModeTag.setText("Đã lưu Offline");
            tvModeTag.setBackgroundResource(R.drawable.bg_pill_green);
            tvModeTag.setTextColor(ContextCompat.getColor(this, R.color.arena_success_text));
        } else if (!quizSet.isPublicQuiz()) {
            tvModeTag.setText("Riêng tư");
            tvModeTag.setBackgroundResource(R.drawable.bg_pill_red);
            tvModeTag.setTextColor(ContextCompat.getColor(this, R.color.arena_danger_text));
        } else if (quizSet.getGeneratedBy() != null
                && (quizSet.getGeneratedBy().toLowerCase(Locale.US).contains("gemini")
                || quizSet.getGeneratedBy().toLowerCase(Locale.US).contains("ai"))) {
            tvModeTag.setText("Tạo bằng AI");
        } else {
            tvModeTag.setText("Kho đề Online");
        }

        TextView tvDifficulty = findViewById(R.id.tvDetailDifficulty);
        String diff = quizSet.getDifficulty() != null ? quizSet.getDifficulty().toLowerCase(Locale.US) : "medium";
        if ("easy".equals(diff)) {
            tvDifficulty.setText("Dễ");
            tvDifficulty.setBackgroundResource(R.drawable.bg_pill_green);
            tvDifficulty.setTextColor(ContextCompat.getColor(this, R.color.arena_success_text));
        } else if ("hard".equals(diff)) {
            tvDifficulty.setText("Khó");
            tvDifficulty.setBackgroundResource(R.drawable.bg_pill_red);
            tvDifficulty.setTextColor(ContextCompat.getColor(this, R.color.arena_danger_text));
        } else {
            tvDifficulty.setText("Trung bình");
            tvDifficulty.setBackgroundResource(R.drawable.bg_pill_amber);
            tvDifficulty.setTextColor(ContextCompat.getColor(this, R.color.arena_amber_text));
        }

        ((TextView) findViewById(R.id.tvDetailQuestionCount)).setText(qCount + " câu hỏi");
        ((TextView) findViewById(R.id.tvDetailTimeLimit)).setText(secPerQ + " giây/câu");
        ((TextView) findViewById(R.id.tvDetailFormatBadge)).setText(quizSet.getFormatBadgeLabel());
        ((TextView) findViewById(R.id.tvDetailPreviewHeader)).setText("Danh sách câu hỏi (" + qCount + ")");

        int fcCount = quizSet.hasCustomStudyFlashcards()
                ? quizSet.getStudyFlashcards().size()
                : qCount;
        String fcSubtitle = quizSet.hasCustomStudyFlashcards()
                ? (fcCount + " thẻ kiến thức biên soạn sẵn · Học trước khi làm bài")
                : (fcCount + " thẻ ghi nhớ tóm tắt từ nội dung bộ đề");
        ((TextView) findViewById(R.id.tvDetailFlashcardMeta)).setText(fcSubtitle);

        String creator = quizSet.getCreatorName() != null && !quizSet.getCreatorName().trim().isEmpty()
                ? quizSet.getCreatorName().trim() : "Lê Quang Huy";
        String rawSource = quizSet.getGeneratedBy() != null && !quizSet.getGeneratedBy().trim().isEmpty()
                ? quizSet.getGeneratedBy().trim() : "Quiz Arena";
        String sourceModel = rawSource.toLowerCase(Locale.US).contains("gemini") ? "AI" : rawSource;
        ((TextView) findViewById(R.id.tvDetailAuthor)).setText(creator + " · " + sourceModel);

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
        questionAdapter = new QuestionPreviewAdapter(false);
        questionAdapter.submitList(quizSet.getQuestions());
        rvQuestions.setAdapter(questionAdapter);
    }

    private void setupActions() {
        findViewById(R.id.btnStartSolo).setOnClickListener(v -> {
            if (quizSet.getQuestions() == null || quizSet.getQuestions().isEmpty()) {
                Toast.makeText(this, "Bộ đề chưa có câu hỏi nào.", Toast.LENGTH_SHORT).show();
                return;
            }
            requireSavedBeforeAction(() -> {
                boolean isOfflineNow = !FirebaseRepository.getInstance().isNetworkAvailable(this);
                Intent intent = new Intent(this, SoloQuizActivity.class);
                intent.putExtra("EXTRA_QUIZ_SET", quizSet);
                intent.putExtra(EXTRA_OFFLINE_MODE, offlineMode || isOfflineNow);
                startActivity(intent);
            });
        });

        findViewById(R.id.btnHostArenaRoom).setOnClickListener(v -> {
            if (quizSet.getQuestions() == null || quizSet.getQuestions().isEmpty()) {
                Toast.makeText(this, "Bộ đề chưa có câu hỏi để mở phòng.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!FirebaseRepository.getInstance().isNetworkAvailable(this)) {
                Toast.makeText(this, "Cần kết nối mạng để mở phòng thi đấu trực tuyến.", Toast.LENGTH_SHORT).show();
                return;
            }
            requireSavedBeforeAction(() -> {
                Intent intent = new Intent(this, LobbyActivity.class);
                intent.putExtra("EXTRA_MODE", "HOST");
                intent.putExtra("EXTRA_QUIZ_SET", quizSet);
                startActivity(intent);
            });
        });

        btnSaveSqliteOffline.setOnClickListener(v -> toggleOfflineStorage());
        findViewById(R.id.btnExportQuizTxt).setOnClickListener(v -> exportQuizToTxt());

        // Flashcard là tính năng Ôn tập kiến thức trước khi làm bài (tách biệt với chế độ thi)
        findViewById(R.id.cardDetailStudyFlashcard).setOnClickListener(v -> {
            if (!quizSet.hasCustomStudyFlashcards()
                    && (quizSet.getQuestions() == null || quizSet.getQuestions().isEmpty())) {
                Toast.makeText(this, "Bộ đề chưa có nội dung để ôn tập Flashcard.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, FlashcardActivity.class);
            intent.putExtra("EXTRA_QUIZ_SET", quizSet);
            startActivity(intent);
        });

        // Chỉ hiện nút Vuốt Đúng/Sai hoặc Luyện Sắp xếp khi bộ đề thực sự có câu hỏi định dạng tương ứng
        int tfCount = quizSet.countTrueFalseQuestions();
        int ordCount = quizSet.countOrderingQuestions();
        View contextualRow = findViewById(R.id.layoutDetailContextualModes);
        MaterialButton btnQuickTf = findViewById(R.id.btnDetailQuickTrueFalse);
        MaterialButton btnQuickOrd = findViewById(R.id.btnDetailQuickOrdering);

        if (tfCount > 0 || ordCount > 0) {
            contextualRow.setVisibility(View.VISIBLE);
            if (tfCount > 0) {
                btnQuickTf.setVisibility(View.VISIBLE);
                btnQuickTf.setText("Vuốt Đúng/Sai (" + tfCount + " câu)");
                btnQuickTf.setOnClickListener(v -> {
                    Intent intent = new Intent(this, RapidSwipeActivity.class);
                    intent.putExtra("EXTRA_QUIZ_SET", quizSet);
                    startActivity(intent);
                });
            }
            if (ordCount > 0) {
                btnQuickOrd.setVisibility(View.VISIBLE);
                btnQuickOrd.setText("Luyện Sắp xếp (" + ordCount + " câu)");
                if (tfCount > 0) {
                    android.widget.LinearLayout.LayoutParams lp =
                            (android.widget.LinearLayout.LayoutParams) btnQuickOrd.getLayoutParams();
                    lp.setMarginStart(Math.round(8 * getResources().getDisplayMetrics().density));
                    btnQuickOrd.setLayoutParams(lp);
                }
                btnQuickOrd.setOnClickListener(v -> {
                    Intent intent = new Intent(this, DragOrderActivity.class);
                    intent.putExtra("EXTRA_QUIZ_SET", quizSet);
                    startActivity(intent);
                });
            }
        } else {
            contextualRow.setVisibility(View.GONE);
        }
    }

    private boolean isQuizSavedLocally() {
        return quizSet != null
                && quizSet.getId() != null
                && offlineDbHelper.isQuizSavedOffline(currentUserUid, quizSet.getId());
    }

    /**
     * Quy tắc Kho đề Online -> Lưu về máy:
     * Người dùng muốn tự luyện hoặc tạo phòng thi với bộ đề từ kho Online cần lưu bộ đề về thiết bị trước.
     */
    private void requireSavedBeforeAction(Runnable onReady) {
        if (isQuizSavedLocally()) {
            onReady.run();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Lưu bộ đề về máy")
                .setMessage("Bộ đề này đang ở Kho Online. Bạn cần lưu về máy để học Solo, học khi tắt mạng hoặc mở phòng thi đấu.")
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Lưu & Tiếp tục", (d, w) -> {
                    if (saveCurrentQuizLocallyAndCloud()) {
                        refreshOfflineButtonState();
                        onReady.run();
                    }
                })
                .show();
    }

    private boolean saveCurrentQuizLocallyAndCloud() {
        boolean saved = offlineDbHelper.saveQuizOffline(currentUserUid, quizSet);
        if (saved) {
            Toast.makeText(this, "Đã lưu bộ đề về máy (dùng được cả Offline).", Toast.LENGTH_SHORT).show();
            FirebaseRepository.getInstance().saveUserSavedQuiz(this, currentUserUid, quizSet,
                    new FirebaseRepository.DataCallback<QuizSet>() {
                        @Override public void onSuccess(QuizSet s) {}
                        @Override public void onError(String message) {}
                    });
        } else {
            Toast.makeText(this, "Không thể lưu bộ đề về máy.", Toast.LENGTH_SHORT).show();
        }
        return saved;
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
        boolean isSaved = isQuizSavedLocally();
        if (isSaved) {
            int okText = ContextCompat.getColor(this, R.color.arena_success_text);
            btnSaveSqliteOffline.setText("Đã lưu về máy");
            btnSaveSqliteOffline.setIconResource(R.drawable.ic_check);
            btnSaveSqliteOffline.setIconTint(ColorStateList.valueOf(okText));
            btnSaveSqliteOffline.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.arena_success_soft)));
            btnSaveSqliteOffline.setTextColor(okText);
        } else {
            int coral = ContextCompat.getColor(this, R.color.brand_coral);
            btnSaveSqliteOffline.setText("Lưu về máy");
            btnSaveSqliteOffline.setIconResource(R.drawable.ic_download);
            btnSaveSqliteOffline.setIconTint(ColorStateList.valueOf(coral));
            btnSaveSqliteOffline.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_coral_soft)));
            btnSaveSqliteOffline.setTextColor(coral);
        }
    }

    private void exportQuizToTxt() {
        try {
            File exportedFile = QuizExportUtils.exportAttemptSummary(this, quizSet, null);
            new AlertDialog.Builder(this)
                    .setTitle("Xuất file ôn tập thành công")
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
