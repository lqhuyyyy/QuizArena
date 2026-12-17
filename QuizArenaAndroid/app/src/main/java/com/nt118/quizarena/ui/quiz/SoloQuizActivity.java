package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.nt118.quizarena.R;
import com.nt118.quizarena.api.ApiClient;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.AiFeedbackRequest;
import com.nt118.quizarena.model.AiFeedbackResponse;
import com.nt118.quizarena.model.ApiResponse;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.utils.QuizExportUtils;
import com.nt118.quizarena.utils.ScoreCalculator;

import java.io.File;
import java.io.IOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Chế độ Tự luyện Cá nhân (SoloQuizActivity)
 * - Tự luyện thoải mái không khóa hết giờ, tính điểm thưởng tốc độ qua ScoreCalculator
 * - Phản hồi Đúng/Sai tức thì + Giải thích chi tiết từ AI sau từng câu
 * - Tổng kết điểm, tự động gọi /api/ai/study-feedback nhận xét lỗ hổng kiến thức
 * - Lưu lịch sử làm bài lên Firestore, cộng dồn XP & xuất phiếu kết quả .txt
 * ============================================================================
 */
public class SoloQuizActivity extends AppCompatActivity {

    private QuizSet quizSet;
    private List<Question> questions = new ArrayList<>();
    private boolean offlineMode = false;

    private int currentIndex = 0;
    private int totalScore = 0;
    private int correctCount = 0;
    private long questionStartMs = 0L;
    private boolean answeredCurrent = false;
    private boolean scoreIncremented = false;
    private final List<Map<String, String>> wrongQuestions = new ArrayList<>();
    private QuizAttempt completedAttempt;

    private NestedScrollView scrollSoloQuiz;
    private LinearLayout layoutQuestionStage;
    private LinearLayout layoutBottomBar;
    private LinearLayout layoutSummary;

    private TextView tvHeaderTitle;
    private TextView tvScoreBadge;
    private TextView tvProgress;
    private LinearProgressIndicator progressQuiz;
    private TextView tvModePill;
    private TextView tvQuestion;
    private MaterialButton[] optionButtons;
    private MaterialCardView cardAiExplain;
    private TextView tvExplainTitle;
    private TextView tvExplanation;
    private MaterialButton btnNext;

    private TextView tvSummaryModeBadge;
    private TextView tvSummaryScore;
    private TextView tvSummaryAccuracy;
    private TextView tvSummarySaveStatus;
    private LinearProgressIndicator progressSummaryAi;
    private TextView tvSummaryAiFeedback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_solo_quiz);

        bindViews();

        quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        offlineMode = getIntent().getBooleanExtra(QuizDetailActivity.EXTRA_OFFLINE_MODE, false);
        if (quizSet == null || quizSet.getQuestions() == null || quizSet.getQuestions().isEmpty()) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }
        questions = new ArrayList<>(quizSet.getQuestions());

        if (offlineMode) {
            tvHeaderTitle.setText("Tự Luyện Offline");
        }

        setupActions();
        renderCurrentQuestion();
    }

    private void bindViews() {
        scrollSoloQuiz = findViewById(R.id.scrollSoloQuiz);
        layoutQuestionStage = findViewById(R.id.layoutSoloQuestionStage);
        layoutBottomBar = findViewById(R.id.layoutSoloBottomBar);
        layoutSummary = findViewById(R.id.layoutSoloSummary);

        tvHeaderTitle = findViewById(R.id.tvSoloHeaderTitle);
        tvScoreBadge = findViewById(R.id.tvSoloScoreBadge);
        tvProgress = findViewById(R.id.tvSoloProgress);
        progressQuiz = findViewById(R.id.progressSoloQuiz);
        tvModePill = findViewById(R.id.tvSoloModePill);
        tvQuestion = findViewById(R.id.tvSoloQuestion);
        cardAiExplain = findViewById(R.id.cardSoloAiExplain);
        tvExplainTitle = findViewById(R.id.tvSoloExplainTitle);
        tvExplanation = findViewById(R.id.tvSoloExplanation);
        btnNext = findViewById(R.id.btnSoloNext);

        optionButtons = new MaterialButton[]{
                findViewById(R.id.btnSoloOpt0),
                findViewById(R.id.btnSoloOpt1),
                findViewById(R.id.btnSoloOpt2),
                findViewById(R.id.btnSoloOpt3)
        };

        tvSummaryModeBadge = findViewById(R.id.tvSummaryModeBadge);
        tvSummaryScore = findViewById(R.id.tvSummaryScore);
        tvSummaryAccuracy = findViewById(R.id.tvSummaryAccuracy);
        tvSummarySaveStatus = findViewById(R.id.tvSummarySaveStatus);
        progressSummaryAi = findViewById(R.id.progressSummaryAi);
        tvSummaryAiFeedback = findViewById(R.id.tvSummaryAiFeedback);
    }

    private void setupActions() {
        findViewById(R.id.btnSoloClose).setOnClickListener(v -> finish());

        findViewById(R.id.btnSoloAskAi).setOnClickListener(v -> {
            if (!answeredCurrent) {
                Toast.makeText(this, "Hãy chọn 1 đáp án trước để xem giải thích từ AI!", Toast.LENGTH_SHORT).show();
                return;
            }
            cardAiExplain.setVisibility(View.VISIBLE);
            scrollSoloQuiz.post(() -> scrollSoloQuiz.smoothScrollTo(0, cardAiExplain.getBottom()));
        });

        btnNext.setOnClickListener(v -> {
            if (!answeredCurrent) {
                Toast.makeText(this, "Vui lòng chọn 1 đáp án trước khi tiếp tục!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (currentIndex + 1 < questions.size()) {
                currentIndex++;
                renderCurrentQuestion();
            } else {
                finishSoloQuiz();
            }
        });

        findViewById(R.id.btnSummaryExportTxt).setOnClickListener(v -> exportCompletedAttempt());
        findViewById(R.id.btnSummaryRetry).setOnClickListener(v -> restartQuiz());
        findViewById(R.id.btnSummaryGoHome).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }

    private void renderCurrentQuestion() {
        if (questions.isEmpty()) return;
        Question q = questions.get(currentIndex);
        answeredCurrent = false;
        questionStartMs = System.currentTimeMillis();

        int total = questions.size();
        tvProgress.setText("● Câu hỏi " + (currentIndex + 1) + " / " + total);
        progressQuiz.setProgress((currentIndex + 1) * 100 / Math.max(1, total));
        updateScoreBadge();

        String modeLabel = offlineMode ? "Offline SQLite" : "Tự luyện Solo";
        tvModePill.setText(modeLabel + " • Gợi ý " + q.getTimeLimitSec() + "s để đạt điểm tốc độ tối đa");
        tvQuestion.setText(q.getQuestionText());

        int defaultBg = ContextCompat.getColor(this, R.color.surface_social_btn);
        int defaultBorder = ContextCompat.getColor(this, R.color.stroke_subtle);
        int defaultText = ContextCompat.getColor(this, R.color.ink_primary);

        List<String> opts = q.getOptions();
        for (int i = 0; i < optionButtons.length; i++) {
            MaterialButton btn = optionButtons[i];
            if (opts != null && i < opts.size()) {
                final int idx = i;
                btn.setVisibility(View.VISIBLE);
                btn.setEnabled(true);
                btn.setBackgroundTintList(ColorStateList.valueOf(defaultBg));
                btn.setStrokeColor(ColorStateList.valueOf(defaultBorder));
                btn.setTextColor(defaultText);
                btn.setText((char) ('A' + i) + ".  " + opts.get(i));
                btn.setOnClickListener(v -> onOptionSelected(q, idx));
            } else {
                btn.setVisibility(View.GONE);
                btn.setOnClickListener(null);
            }
        }

        cardAiExplain.setVisibility(View.GONE);
        btnNext.setEnabled(false);
        btnNext.setText(currentIndex == total - 1
                ? "Hoàn thành & Xem Tổng Kết ✓"
                : "Câu tiếp theo →");

        scrollSoloQuiz.post(() -> scrollSoloQuiz.scrollTo(0, 0));
    }

    private void onOptionSelected(Question q, int selectedIdx) {
        if (answeredCurrent) return;
        answeredCurrent = true;

        long elapsedMs = Math.max(0L, System.currentTimeMillis() - questionStartMs);
        int limitSec = q.getTimeLimitSec();
        int correctIdx = Math.max(0, Math.min(3, q.getCorrectOption()));
        boolean isCorrect = (selectedIdx == correctIdx);

        // Chế độ Solo thư giãn: không khóa khi vượt thời gian; trả lời đúng vẫn tối thiểu 500 điểm
        int earnedScore = 0;
        if (isCorrect) {
            long limitMs = Math.max(limitSec, 1) * 1000L;
            long scoredElapsed = Math.min(elapsedMs, limitMs - 1L);
            earnedScore = ScoreCalculator.calculateQuestionScore(true, scoredElapsed, limitSec);
            totalScore += earnedScore;
            correctCount++;
        } else {
            Map<String, String> wrongItem = new HashMap<>();
            wrongItem.put("questionText", q.getQuestionText());
            wrongItem.put("selectedAnswer", getOptionLabel(q, selectedIdx));
            wrongItem.put("correctAnswer", getOptionLabel(q, correctIdx));
            wrongQuestions.add(wrongItem);
        }

        int greenBg = ContextCompat.getColor(this, R.color.arena_success_soft);
        int greenText = ContextCompat.getColor(this, R.color.arena_success_text);
        int redBg = ContextCompat.getColor(this, R.color.arena_danger_soft);
        int redText = ContextCompat.getColor(this, R.color.arena_danger_text);

        for (int i = 0; i < optionButtons.length; i++) {
            MaterialButton btn = optionButtons[i];
            btn.setEnabled(false);
            if (i == correctIdx) {
                btn.setBackgroundTintList(ColorStateList.valueOf(greenBg));
                btn.setStrokeColor(ColorStateList.valueOf(greenText));
                btn.setTextColor(greenText);
                btn.setText("✓ " + btn.getText());
            } else if (i == selectedIdx) {
                btn.setBackgroundTintList(ColorStateList.valueOf(redBg));
                btn.setStrokeColor(ColorStateList.valueOf(redText));
                btn.setTextColor(redText);
                btn.setText("✕ " + btn.getText());
            }
        }

        updateScoreBadge();

        String explanationText = (q.getExplanation() != null && !q.getExplanation().trim().isEmpty())
                ? q.getExplanation().trim()
                : "Đáp án chính xác là " + getOptionLabel(q, correctIdx) + ".";
        if (isCorrect) {
            tvExplainTitle.setText("✓ CHÍNH XÁC! (+" + earnedScore + " ĐIỂM) • GIẢI THÍCH AI");
            tvExplainTitle.setTextColor(greenText);
        } else {
            tvExplainTitle.setText("✕ CHƯA CHÍNH XÁC (ĐÁP ÁN: " + (char) ('A' + correctIdx) + ") • GIẢI THÍCH AI");
            tvExplainTitle.setTextColor(redText);
        }
        tvExplanation.setText(explanationText);
        cardAiExplain.setVisibility(View.VISIBLE);
        btnNext.setEnabled(true);

        scrollSoloQuiz.post(() -> scrollSoloQuiz.smoothScrollTo(0, cardAiExplain.getBottom()));
    }

    private void finishSoloQuiz() {
        layoutQuestionStage.setVisibility(View.GONE);
        layoutBottomBar.setVisibility(View.GONE);
        layoutSummary.setVisibility(View.VISIBLE);

        int total = Math.max(1, questions.size());
        int accuracy = Math.round(100f * correctCount / total);
        String formattedScore = NumberFormat.getIntegerInstance(Locale.US).format(totalScore);

        tvSummaryModeBadge.setText(offlineMode
                ? "📴 CHẾ ĐỘ TỰ LUYỆN OFFLINE (SQLITE)"
                : "🎯 CHẾ ĐỘ TỰ LUYỆN SOLO");
        tvSummaryScore.setText(formattedScore + " điểm");
        tvSummaryAccuracy.setText("Đúng " + correctCount + " / " + total + " câu (" + accuracy + "%)");

        String uid = SocialAuthHelper.resolvePlayerUid(this);
        String displayName = SocialAuthHelper.resolveDisplayName(this);
        String mode = offlineMode ? "OFFLINE" : "SOLO";

        completedAttempt = new QuizAttempt(
                "att_" + UUID.randomUUID(),
                uid,
                displayName,
                quizSet.getId(),
                quizSet.getTitle(),
                mode,
                totalScore,
                correctCount,
                total,
                ""
        );

        if (offlineMode) {
            String localFeedback = buildLocalFeedback(accuracy, total);
            completedAttempt.setAiFeedback(localFeedback);
            progressSummaryAi.setVisibility(View.GONE);
            tvSummaryAiFeedback.setText(localFeedback);
            boolean canSyncCloud = FirebaseRepository.getInstance().isFirebaseConfigured(this)
                    && !uid.startsWith("mock_") && !uid.startsWith("guest_");
            tvSummarySaveStatus.setText(canSyncCloud
                    ? "📴 Chế độ Offline — kết quả & XP sẽ đồng bộ lên Firestore khi có mạng"
                    : "📴 Kết quả đã lưu trên thiết bị; tài khoản khách/fallback không đồng bộ Cloud.");
            persistAttempt(false);
        } else {
            progressSummaryAi.setVisibility(View.VISIBLE);
            tvSummaryAiFeedback.setText("🤖 Gemini AI đang phân tích các câu trả lời của bạn để đưa ra gợi ý ôn tập...");
            tvSummarySaveStatus.setText("☁️ Đang đồng bộ lịch sử & cộng +" + formattedScore + " XP lên Firestore...");
            persistAttempt(true);
            requestAiStudyFeedback(accuracy, total);
        }

        scrollSoloQuiz.post(() -> scrollSoloQuiz.scrollTo(0, 0));
    }

    private void requestAiStudyFeedback(int accuracy, int total) {
        AiFeedbackRequest request = new AiFeedbackRequest(
                quizSet.getTitle(),
                correctCount,
                total,
                wrongQuestions
        );

        ApiClient.getService(this).requestStudyFeedback(request)
                .enqueue(new Callback<ApiResponse<AiFeedbackResponse>>() {
                    @Override
                    public void onResponse(@NonNull Call<ApiResponse<AiFeedbackResponse>> call,
                                           @NonNull Response<ApiResponse<AiFeedbackResponse>> response) {
                        if (isFinishing() || isDestroyed()) return;
                        progressSummaryAi.setVisibility(View.GONE);

                        String feedbackText = null;
                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().isSuccess()
                                && response.body().getData() != null) {
                            feedbackText = response.body().getData().getFeedback();
                        }

                        if (feedbackText == null || feedbackText.trim().isEmpty()) {
                            feedbackText = buildLocalFeedback(accuracy, total);
                        }
                        tvSummaryAiFeedback.setText(feedbackText.trim());
                        if (completedAttempt != null) {
                            completedAttempt.setAiFeedback(feedbackText.trim());
                            persistAttempt(true);
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<ApiResponse<AiFeedbackResponse>> call,
                                          @NonNull Throwable t) {
                        if (isFinishing() || isDestroyed()) return;
                        progressSummaryAi.setVisibility(View.GONE);
                        String fallback = buildLocalFeedback(accuracy, total)
                                + "\n\n(Không kết nối được Backend AI lúc này — hiển thị nhận xét tự động cục bộ.)";
                        tvSummaryAiFeedback.setText(fallback);
                        if (completedAttempt != null) {
                            completedAttempt.setAiFeedback(fallback);
                            persistAttempt(true);
                        }
                    }
                });
    }

    private void persistAttempt(boolean showCloudStatus) {
        if (completedAttempt == null) return;
        FirebaseRepository.getInstance().saveAttempt(this, completedAttempt,
                new FirebaseRepository.DataCallback<QuizAttempt>() {
                    @Override
                    public void onSuccess(QuizAttempt saved) {
                        if (isFinishing() || isDestroyed()) return;
                        if (!scoreIncremented) {
                            scoreIncremented = true;
                            SocialAuthHelper.incrementUserTotalScore(
                                    SoloQuizActivity.this, completedAttempt.getUserUid(), completedAttempt.getScore());
                        }
                        if (showCloudStatus) {
                            boolean isLocalAccount = completedAttempt.getUserUid() != null
                                    && (completedAttempt.getUserUid().startsWith("mock_")
                                    || completedAttempt.getUserUid().startsWith("guest_"));
                            tvSummarySaveStatus.setText(isLocalAccount
                                    || !FirebaseRepository.getInstance().isFirebaseConfigured(SoloQuizActivity.this)
                                    ? "Đã lưu lịch sử trên thiết bị."
                                    : "☁️ Đã lưu lịch sử bài làm & cập nhật XP trên Cloud Firestore");
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        if (showCloudStatus) {
                            tvSummarySaveStatus.setText("⚠️ Chưa đồng bộ được Cloud (" + message + ")");
                        }
                    }
                });
    }

    private String buildLocalFeedback(int accuracy, int total) {
        if (wrongQuestions.isEmpty()) {
            return "Xuất sắc! Bạn đã trả lời đúng trọn vẹn " + correctCount + "/" + total
                    + " câu (100%). Hãy thử mở Phòng Thi Đấu PIN 6 số để đua tốc độ cùng bạn bè!";
        }
        String firstWrong = wrongQuestions.get(0).get("questionText");
        if (firstWrong != null && firstWrong.length() > 90) {
            firstWrong = firstWrong.substring(0, 90) + "...";
        }
        return "Bạn đạt " + correctCount + "/" + total + " câu (" + accuracy + "%). "
                + "Bạn cần ôn lại " + wrongQuestions.size() + " câu chưa chính xác"
                + (firstWrong != null ? " — đặc biệt lưu ý câu: \"" + firstWrong + "\"" : "")
                + ". Bấm \"Làm lại\" để củng cố kiến thức đạt 100% nhé!";
    }

    private void exportCompletedAttempt() {
        try {
            File exportedFile = QuizExportUtils.exportAttemptSummary(this, quizSet, completedAttempt);
            new AlertDialog.Builder(this)
                    .setTitle("📄 Xuất phiếu kết quả thành công")
                    .setMessage("Tên file:\n" + exportedFile.getName()
                            + "\n\nĐường dẫn (App-Specific Storage):\n"
                            + exportedFile.getAbsolutePath())
                    .setPositiveButton("Đóng", null)
                    .show();
        } catch (IOException e) {
            Toast.makeText(this, "Lỗi xuất file .txt: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void restartQuiz() {
        currentIndex = 0;
        totalScore = 0;
        correctCount = 0;
        wrongQuestions.clear();
        completedAttempt = null;

        layoutSummary.setVisibility(View.GONE);
        layoutQuestionStage.setVisibility(View.VISIBLE);
        layoutBottomBar.setVisibility(View.VISIBLE);
        renderCurrentQuestion();
    }

    private void updateScoreBadge() {
        String formatted = NumberFormat.getIntegerInstance(Locale.US).format(totalScore);
        tvScoreBadge.setText("⚡ " + formatted + " điểm");
    }

    private String getOptionLabel(Question q, int idx) {
        char letter = (char) ('A' + Math.max(0, Math.min(3, idx)));
        if (q.getOptions() != null && idx >= 0 && idx < q.getOptions().size()) {
            return letter + ". " + q.getOptions().get(idx);
        }
        return String.valueOf(letter);
    }
}
