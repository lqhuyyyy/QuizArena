package com.nt118.quizarena.ui.quiz;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.OrderStepAdapter;
import com.nt118.quizarena.api.ApiClient;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.AiFeedbackRequest;
import com.nt118.quizarena.model.AiFeedbackResponse;
import com.nt118.quizarena.model.ApiResponse;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.GameExperienceHelper;
import com.nt118.quizarena.utils.InteractiveStudyEngine;
import com.nt118.quizarena.utils.QuizExportUtils;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.ScoreCalculator;

import java.io.File;
import java.io.IOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Chế độ Tự luyện Cá nhân (SoloQuizActivity)
 * Hỗ trợ đầy đủ 3 định dạng câu hỏi ngay trong bài thi:
 * - MCQ: Trắc nghiệm 4 đáp án A/B/C/D
 * - TRUE_FALSE: Vuốt thẻ sang trái (Sai) / sang phải (Đúng) + nút 1 chạm chuẩn WCAG 2.2 AA
 * - ORDERING: Kéo thả sắp xếp thứ tự (ItemTouchHelper) + nút ▲/▼ chuẩn WCAG 2.2 AA
 * (Flashcard được tách riêng thành chế độ ôn tập kiến thức trước khi thi, không hiện trong lúc thi.)
 * ============================================================================
 */
public class SoloQuizActivity extends AppCompatActivity {

    private QuizSet quizSet;
    private List<Question> questions = new ArrayList<>();
    private boolean offlineMode = false;

    private int currentIndex = 0;
    private int totalScore = 0;
    private int correctCount = 0;
    private int currentStreak = 0;
    private long questionStartMs = 0L;
    private boolean answeredCurrent = false;
    private final List<Map<String, String>> wrongQuestions = new ArrayList<>();
    private QuizAttempt completedAttempt;
    private GameExperienceHelper gameExperience;
    private QuizThemeCatalog.QuizTheme activeTheme;

    // Trạng thái cử chỉ vuốt cho câu TRUE_FALSE
    private float swipeDownRawX = 0f;
    private float swipeDownRawY = 0f;
    private boolean swipeHapticTriggered = false;

    // Trạng thái kéo thả cho câu ORDERING
    private final List<String> workingOrderSteps = new ArrayList<>();
    private OrderStepAdapter orderAdapter;
    private ItemTouchHelper orderTouchHelper;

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
    private MaterialCardView cardQuestion;

    // Container 1: MCQ
    private View layoutMcqContainer;
    private MaterialButton[] optionButtons;

    // Container 2: Swipe TRUE_FALSE
    private View layoutSwipeContainer;
    private MaterialCardView cardSwipeTarget;
    private TextView tvSwipeBadge;
    private TextView tvSwipeHintDir;
    private TextView tvSwipeStatement;
    private TextView tvSwipeSubHint;
    private TextView tvStampTrue;
    private TextView tvStampFalse;
    private MaterialButton btnSwipeFalse;
    private MaterialButton btnSwipeTrue;

    // Container 3: Drag & Drop ORDERING
    private View layoutOrderContainer;
    private RecyclerView rvOrderSteps;
    private MaterialButton btnConfirmOrder;

    private MaterialCardView cardMemeBanner;
    private TextView tvMemeTag;
    private TextView tvMemeTitle;
    private TextView tvMemeCaption;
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
        setupOrderRecyclerView();
        gameExperience = new GameExperienceHelper(this);
        applyActiveTheme();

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
        cardQuestion = findViewById(R.id.cardSoloQuestion);

        layoutMcqContainer = findViewById(R.id.layoutSoloMcqContainer);
        optionButtons = new MaterialButton[]{
                findViewById(R.id.btnSoloOpt0),
                findViewById(R.id.btnSoloOpt1),
                findViewById(R.id.btnSoloOpt2),
                findViewById(R.id.btnSoloOpt3)
        };

        layoutSwipeContainer = findViewById(R.id.layoutSoloSwipeContainer);
        cardSwipeTarget = findViewById(R.id.cardSoloSwipeTarget);
        tvSwipeBadge = findViewById(R.id.tvSoloSwipeBadge);
        tvSwipeHintDir = findViewById(R.id.tvSoloSwipeHintDir);
        tvSwipeStatement = findViewById(R.id.tvSoloSwipeStatement);
        tvSwipeSubHint = findViewById(R.id.tvSoloSwipeSubHint);
        tvStampTrue = findViewById(R.id.tvSoloStampTrue);
        tvStampFalse = findViewById(R.id.tvSoloStampFalse);
        btnSwipeFalse = findViewById(R.id.btnSoloSwipeFalse);
        btnSwipeTrue = findViewById(R.id.btnSoloSwipeTrue);

        layoutOrderContainer = findViewById(R.id.layoutSoloOrderContainer);
        rvOrderSteps = findViewById(R.id.rvSoloOrderSteps);
        btnConfirmOrder = findViewById(R.id.btnSoloConfirmOrder);

        cardMemeBanner = findViewById(R.id.cardSoloMemeBanner);
        tvMemeTag = findViewById(R.id.tvSoloMemeTag);
        tvMemeTitle = findViewById(R.id.tvSoloMemeTitle);
        tvMemeCaption = findViewById(R.id.tvSoloMemeCaption);
        cardAiExplain = findViewById(R.id.cardSoloAiExplain);
        tvExplainTitle = findViewById(R.id.tvSoloExplainTitle);
        tvExplanation = findViewById(R.id.tvSoloExplanation);
        btnNext = findViewById(R.id.btnSoloNext);

        tvSummaryModeBadge = findViewById(R.id.tvSummaryModeBadge);
        tvSummaryScore = findViewById(R.id.tvSummaryScore);
        tvSummaryAccuracy = findViewById(R.id.tvSummaryAccuracy);
        tvSummarySaveStatus = findViewById(R.id.tvSummarySaveStatus);
        progressSummaryAi = findViewById(R.id.progressSummaryAi);
        tvSummaryAiFeedback = findViewById(R.id.tvSummaryAiFeedback);
    }

    private void setupOrderRecyclerView() {
        rvOrderSteps.setLayoutManager(new LinearLayoutManager(this));
        orderAdapter = new OrderStepAdapter(
                holder -> {
                    if (!answeredCurrent && orderTouchHelper != null) {
                        if (scrollSoloQuiz != null) {
                            scrollSoloQuiz.requestDisallowInterceptTouchEvent(true);
                        }
                        holder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        orderTouchHelper.startDrag(holder);
                    }
                },
                (fromPos, delta) -> {
                    if (answeredCurrent) return;
                    int toPos = fromPos + delta;
                    if (fromPos < 0 || toPos < 0 || fromPos >= workingOrderSteps.size() || toPos >= workingOrderSteps.size()) {
                        return;
                    }
                    Collections.swap(workingOrderSteps, fromPos, toPos);
                    orderAdapter.notifyItemMoved(fromPos, toPos);
                    orderAdapter.notifyItemRangeChanged(Math.min(fromPos, toPos), Math.abs(toPos - fromPos) + 1);
                }
        );
        rvOrderSteps.setAdapter(orderAdapter);

        ItemTouchHelper.SimpleCallback cb = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean isLongPressDragEnabled() {
                return false;
            }

            @Override
            public boolean onMove(@NonNull RecyclerView rv,
                                  @NonNull RecyclerView.ViewHolder vh,
                                  @NonNull RecyclerView.ViewHolder target) {
                if (answeredCurrent) return false;
                int from = vh.getBindingAdapterPosition();
                int to = target.getBindingAdapterPosition();
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false;
                Collections.swap(workingOrderSteps, from, to);
                orderAdapter.notifyItemMoved(from, to);
                orderAdapter.refreshSlotNumbersVisible(rv);
                vh.itemView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {}

            @Override
            public void onSelectedChanged(@Nullable RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    viewHolder.itemView.animate().scaleX(1.02f).scaleY(1.02f).setDuration(120L).start();
                    if (viewHolder.itemView instanceof MaterialCardView) {
                        MaterialCardView c = (MaterialCardView) viewHolder.itemView;
                        c.setCardElevation(dp(6));
                        int accent = (activeTheme != null && activeTheme.atmospheric)
                                ? activeTheme.accentColor
                                : ContextCompat.getColor(SoloQuizActivity.this, R.color.brand_coral);
                        c.setStrokeColor(accent);
                        c.setStrokeWidth(dp(2));
                    }
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                if (scrollSoloQuiz != null) {
                    scrollSoloQuiz.requestDisallowInterceptTouchEvent(false);
                }
                viewHolder.itemView.animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                if (viewHolder.itemView instanceof MaterialCardView) {
                    ((MaterialCardView) viewHolder.itemView).setCardElevation(dp(1));
                }
                orderAdapter.notifyDataSetChanged();
            }
        };
        orderTouchHelper = new ItemTouchHelper(cb);
        orderTouchHelper.attachToRecyclerView(rvOrderSteps);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupActions() {
        findViewById(R.id.btnSoloClose).setOnClickListener(v -> finish());

        findViewById(R.id.btnSoloAskAi).setOnClickListener(v -> {
            if (!answeredCurrent) {
                Toast.makeText(this, "Hãy hoàn thành câu hỏi này trước để xem giải thích!", Toast.LENGTH_SHORT).show();
                return;
            }
            cardAiExplain.setVisibility(View.VISIBLE);
            scrollSoloQuiz.post(() -> scrollSoloQuiz.smoothScrollTo(0, cardAiExplain.getBottom()));
        });

        btnNext.setOnClickListener(v -> {
            if (!answeredCurrent) {
                Toast.makeText(this, "Vui lòng trả lời câu hỏi hiện tại trước khi tiếp tục!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (currentIndex + 1 < questions.size()) {
                currentIndex++;
                renderCurrentQuestion();
            } else {
                finishSoloQuiz();
            }
        });

        btnSwipeFalse.setOnClickListener(v -> {
            if (answeredCurrent || currentIndex >= questions.size()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            onTrueFalseDecided(questions.get(currentIndex), false);
        });

        btnSwipeTrue.setOnClickListener(v -> {
            if (answeredCurrent || currentIndex >= questions.size()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            onTrueFalseDecided(questions.get(currentIndex), true);
        });

        cardSwipeTarget.setOnTouchListener((v, event) -> {
            if (answeredCurrent || currentIndex >= questions.size()) return false;
            Question currentQ = questions.get(currentIndex);
            if (!currentQ.isTrueFalse()) return false;

            float width = Math.max(v.getWidth(), 1);
            float threshold = width * 0.24f;

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    swipeDownRawX = event.getRawX();
                    swipeDownRawY = event.getRawY();
                    swipeHapticTriggered = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - swipeDownRawX;
                    float dy = event.getRawY() - swipeDownRawY;
                    if (Math.abs(dx) > Math.abs(dy)) {
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    v.setTranslationX(dx);
                    if (!isReducedMotion()) {
                        v.setRotation(Math.max(-14f, Math.min(14f, (dx / width) * 14f)));
                    }
                    float ratio = Math.min(1f, Math.abs(dx) / threshold);
                    if (dx > 0f) {
                        tvStampTrue.setAlpha(ratio);
                        tvStampFalse.setAlpha(0f);
                        cardSwipeTarget.setStrokeColor(ratio > 0.2f
                                ? ContextCompat.getColor(this, R.color.arena_success)
                                : resolveSwipeBaseStroke());
                    } else if (dx < 0f) {
                        tvStampFalse.setAlpha(ratio);
                        tvStampTrue.setAlpha(0f);
                        cardSwipeTarget.setStrokeColor(ratio > 0.2f
                                ? ContextCompat.getColor(this, R.color.arena_danger)
                                : resolveSwipeBaseStroke());
                    }
                    if (Math.abs(dx) >= threshold && !swipeHapticTriggered) {
                        swipeHapticTriggered = true;
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    } else if (Math.abs(dx) < threshold * 0.8f) {
                        swipeHapticTriggered = false;
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    float finalDx = event.getRawX() - swipeDownRawX;
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && Math.abs(finalDx) >= threshold) {
                        onTrueFalseDecided(currentQ, finalDx > 0f);
                    } else {
                        snapSoloSwipeCardBack();
                    }
                    return true;

                default:
                    return false;
            }
        });

        btnConfirmOrder.setOnClickListener(v -> {
            if (answeredCurrent || currentIndex >= questions.size()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            onOrderConfirmed(questions.get(currentIndex));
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

    @Override
    protected void onResume() {
        super.onResume();
        if (gameExperience != null) {
            gameExperience.startBackgroundMusic();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (gameExperience != null) {
            gameExperience.stopBackgroundMusic();
            gameExperience.stopSpeaking();
        }
    }

    @Override
    protected void onDestroy() {
        if (gameExperience != null) {
            gameExperience.release();
        }
        super.onDestroy();
    }

    private void applyActiveTheme() {
        activeTheme = ThemeBinder.applyToActivity(this);
        if (orderAdapter != null) {
            orderAdapter.setActiveTheme(activeTheme);
        }
        if (activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.styleBackdropIconButton(findViewById(R.id.btnSoloClose), activeTheme);
            ThemeBinder.styleBackdropText(tvHeaderTitle, activeTheme, false);
            tvProgress.setTextColor(activeTheme.accentColor);
            progressQuiz.setIndicatorColor(activeTheme.accentColor);
            progressQuiz.setTrackColor(activeTheme.pillSurfaceColor);
            ThemeBinder.styleGlassCard(cardQuestion, activeTheme);
            ThemeBinder.styleGlassCard(cardAiExplain, activeTheme);
            ThemeBinder.styleGlassCard(cardMemeBanner, activeTheme);
            tvQuestion.setTextColor(activeTheme.textPrimaryColor);
            tvModePill.setTextColor(activeTheme.textSecondaryColor);
            tvExplanation.setTextColor(activeTheme.textPrimaryColor);
            tvMemeTitle.setTextColor(activeTheme.textPrimaryColor);
            tvMemeCaption.setTextColor(activeTheme.textSecondaryColor);
            tvScoreBadge.setBackgroundTintList(ColorStateList.valueOf(activeTheme.pillSurfaceColor));
            tvScoreBadge.setTextColor(activeTheme.textPrimaryColor);
        }
        applySwipeCardBaseAppearance();
    }

    private void applySwipeCardBaseAppearance() {
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        if (atmo) {
            int opaqueBg = ColorUtils.compositeColors(activeTheme.cardSurfaceColor, activeTheme.gradientTop);
            cardSwipeTarget.setCardBackgroundColor(opaqueBg);
            cardSwipeTarget.setStrokeColor(activeTheme.cardStrokeColor);
            tvSwipeStatement.setTextColor(activeTheme.textPrimaryColor);
            tvSwipeHintDir.setTextColor(activeTheme.textSecondaryColor);
            tvSwipeSubHint.setTextColor(activeTheme.textSecondaryColor);
        } else {
            cardSwipeTarget.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface_card_soft));
            cardSwipeTarget.setStrokeColor(ContextCompat.getColor(this, R.color.surface_card_stroke));
            tvSwipeStatement.setTextColor(ContextCompat.getColor(this, R.color.ink_primary));
            tvSwipeHintDir.setTextColor(ContextCompat.getColor(this, R.color.ink_muted));
            tvSwipeSubHint.setTextColor(ContextCompat.getColor(this, R.color.ink_muted));
        }
    }

    private void renderCurrentQuestion() {
        if (questions.isEmpty()) return;
        Question q = questions.get(currentIndex);
        answeredCurrent = false;
        questionStartMs = System.currentTimeMillis();

        int total = questions.size();
        tvProgress.setText("Câu hỏi " + (currentIndex + 1) + " / " + total);
        progressQuiz.setProgress((currentIndex + 1) * 100 / Math.max(1, total));
        updateScoreBadge();

        String modeLabel = offlineMode ? "Offline" : "Solo";
        if (gameExperience != null) {
            gameExperience.speakQuestion(q.getQuestionText());
        }

        cardMemeBanner.setVisibility(View.GONE);
        cardAiExplain.setVisibility(View.GONE);
        btnNext.setEnabled(false);
        btnNext.setText(currentIndex == total - 1
                ? "Hoàn thành & Xem Tổng Kết"
                : "Câu tiếp theo");

        if (q.isTrueFalse()) {
            // Chế độ câu hỏi ĐÚNG / SAI (Vuốt thẻ trái/phải + 2 nút 1 chạm)
            cardQuestion.setVisibility(View.GONE);
            layoutMcqContainer.setVisibility(View.GONE);
            layoutOrderContainer.setVisibility(View.GONE);
            layoutSwipeContainer.setVisibility(View.VISIBLE);

            cardSwipeTarget.animate().cancel();
            cardSwipeTarget.setTranslationX(0f);
            cardSwipeTarget.setRotation(0f);
            cardSwipeTarget.setAlpha(1f);
            tvStampTrue.setAlpha(0f);
            tvStampFalse.setAlpha(0f);
            applySwipeCardBaseAppearance();

            tvSwipeBadge.setText(modeLabel + " · Vuốt Đúng/Sai · " + q.getTimeLimitSec() + "s");
            tvSwipeStatement.setText(q.getQuestionText());
            tvSwipeSubHint.setText("Vuốt thẻ sang trái (Sai) hoặc sang phải (Đúng), hay bấm nút bên dưới.");
            btnSwipeFalse.setEnabled(true);
            btnSwipeTrue.setEnabled(true);
            btnSwipeFalse.setAlpha(1f);
            btnSwipeTrue.setAlpha(1f);

        } else if (q.isOrdering()) {
            // Chế độ câu hỏi SẮP XẾP THỨ TỰ (Kéo thả + nút ▲/▼)
            cardQuestion.setVisibility(View.VISIBLE);
            layoutMcqContainer.setVisibility(View.GONE);
            layoutSwipeContainer.setVisibility(View.GONE);
            layoutOrderContainer.setVisibility(View.VISIBLE);

            tvModePill.setText(modeLabel + " · Sắp xếp thứ tự (" + q.getOptions().size() + " bước)");
            tvQuestion.setText(q.getQuestionText());

            workingOrderSteps.clear();
            workingOrderSteps.addAll(InteractiveStudyEngine.shuffleStepsForChallenge(q.getOptions(), new Random()));
            orderAdapter.setInteractionLocked(false);
            orderAdapter.submit(workingOrderSteps, null);
            btnConfirmOrder.setVisibility(View.VISIBLE);
            btnConfirmOrder.setEnabled(true);
            btnConfirmOrder.setText("Xác nhận thứ tự");

        } else {
            // Chế độ câu hỏi TRẮC NGHIỆM 4 ĐÁP ÁN (MCQ)
            cardQuestion.setVisibility(View.VISIBLE);
            layoutMcqContainer.setVisibility(View.VISIBLE);
            layoutSwipeContainer.setVisibility(View.GONE);
            layoutOrderContainer.setVisibility(View.GONE);

            tvModePill.setText(modeLabel + " · Chọn 1 đáp án đúng · " + q.getTimeLimitSec() + "s");
            tvQuestion.setText(q.getQuestionText());

            boolean atmo = activeTheme != null && activeTheme.atmospheric;
            int defaultBg = atmo ? activeTheme.cardSurfaceColor : ContextCompat.getColor(this, R.color.surface_card_soft);
            int defaultBorder = atmo ? activeTheme.cardStrokeColor : ContextCompat.getColor(this, R.color.stroke_subtle);
            int defaultText = atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(this, R.color.ink_primary);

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
        }

        scrollSoloQuiz.post(() -> scrollSoloQuiz.scrollTo(0, 0));
    }

    private void onTrueFalseDecided(Question q, boolean userPickedTrue) {
        if (answeredCurrent) return;
        answeredCurrent = true;

        boolean expectedTrue = q.isTrueFalseStatementCorrect();
        boolean isCorrect = (userPickedTrue == expectedTrue);

        snapSoloSwipeCardBack();
        btnSwipeFalse.setEnabled(false);
        btnSwipeTrue.setEnabled(false);
        btnSwipeFalse.setAlpha(userPickedTrue ? 0.45f : 1f);
        btnSwipeTrue.setAlpha(userPickedTrue ? 1f : 0.45f);

        int strokeColor = ContextCompat.getColor(this, isCorrect ? R.color.arena_success : R.color.arena_danger);
        cardSwipeTarget.setStrokeColor(strokeColor);
        cardSwipeTarget.setStrokeWidth(dp(2));
        tvStampTrue.setAlpha(expectedTrue ? 1f : 0f);
        tvStampFalse.setAlpha(expectedTrue ? 0f : 1f);
        tvSwipeSubHint.setText(isCorrect
                ? "Bạn đã chọn " + (userPickedTrue ? "ĐÚNG" : "SAI") + " — chính xác!"
                : "Bạn chọn " + (userPickedTrue ? "ĐÚNG" : "SAI") + " · Đáp án chuẩn là " + (expectedTrue ? "ĐÚNG" : "SAI") + ".");

        int earnedScore = recordAnswerOutcome(
                q,
                isCorrect,
                userPickedTrue ? "Đúng" : "Sai",
                expectedTrue ? "Đúng" : "Sai"
        );

        String fallbackExp = "Nhận định trên là " + (expectedTrue ? "ĐÚNG" : "SAI") + ".";
        showResultFeedback(q, isCorrect, earnedScore,
                isCorrect
                        ? "CHÍNH XÁC (+" + earnedScore + " ĐIỂM) · GIẢI THÍCH"
                        : "CHƯA CHÍNH XÁC (ĐÁP ÁN: " + (expectedTrue ? "ĐÚNG" : "SAI") + ") · GIẢI THÍCH",
                fallbackExp);
    }

    private void onOrderConfirmed(Question q) {
        if (answeredCurrent) return;
        answeredCurrent = true;

        InteractiveStudyEngine.OrderEvaluation eval =
                InteractiveStudyEngine.evaluateOrder(workingOrderSteps, q.getOptions());
        orderAdapter.setInteractionLocked(true);
        orderAdapter.submit(workingOrderSteps, eval);
        btnConfirmOrder.setVisibility(View.GONE);

        int earnedScore = recordAnswerOutcome(
                q,
                eval.perfect,
                eval.correctCount + "/" + eval.totalCount + " bước đúng vị trí",
                "Thứ tự chuẩn " + eval.totalCount + " bước"
        );

        String fallbackExp = "Đúng " + eval.correctCount + "/" + eval.totalCount + " vị trí.";
        showResultFeedback(q, eval.perfect, earnedScore,
                eval.perfect
                        ? "XẾP CHUẨN 100% (+" + earnedScore + " ĐIỂM) · GHI NHỚ"
                        : "ĐÚNG " + eval.correctCount + "/" + eval.totalCount + " VỊ TRÍ · XEM THỨ TỰ CHUẨN",
                fallbackExp);
    }

    private void onOptionSelected(Question q, int selectedIdx) {
        if (answeredCurrent) return;
        answeredCurrent = true;

        int correctIdx = Math.max(0, Math.min(3, q.getCorrectOption()));
        boolean isCorrect = (selectedIdx == correctIdx);

        int earnedScore = recordAnswerOutcome(
                q,
                isCorrect,
                getOptionLabel(q, selectedIdx),
                getOptionLabel(q, correctIdx)
        );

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

        showResultFeedback(q, isCorrect, earnedScore,
                isCorrect
                        ? "CHÍNH XÁC (+" + earnedScore + " ĐIỂM) · GIẢI THÍCH"
                        : "CHƯA CHÍNH XÁC (ĐÁP ÁN " + (char) ('A' + correctIdx) + ") · GIẢI THÍCH",
                "Đáp án chính xác là " + getOptionLabel(q, correctIdx) + ".");
    }

    private int recordAnswerOutcome(Question q, boolean isCorrect, String selectedLabel, String correctLabel) {
        long elapsedMs = Math.max(0L, System.currentTimeMillis() - questionStartMs);
        int limitSec = q.getTimeLimitSec();
        int earnedScore = 0;

        if (isCorrect) {
            long limitMs = Math.max(limitSec, 1) * 1000L;
            long scoredElapsed = Math.min(elapsedMs, limitMs - 1L);
            earnedScore = ScoreCalculator.calculateQuestionScore(true, scoredElapsed, limitSec);
            totalScore += earnedScore;
            correctCount++;
            currentStreak++;
            if (gameExperience != null) gameExperience.playCorrectSfx();
        } else {
            currentStreak = 0;
            if (gameExperience != null) gameExperience.playWrongSfx();
            Map<String, String> wrongItem = new HashMap<>();
            wrongItem.put("questionText", q.getQuestionText());
            wrongItem.put("selectedAnswer", selectedLabel);
            wrongItem.put("correctAnswer", correctLabel);
            wrongQuestions.add(wrongItem);
        }
        updateScoreBadge();
        return earnedScore;
    }

    private void showResultFeedback(Question q, boolean isCorrect, int earnedScore,
                                    String headerTitle, String fallbackExplanation) {
        int greenText = ContextCompat.getColor(this, R.color.arena_success_text);
        int redText = ContextCompat.getColor(this, R.color.arena_danger_text);

        String explanationText = (q.getExplanation() != null && !q.getExplanation().trim().isEmpty())
                ? q.getExplanation().trim()
                : fallbackExplanation;
        tvExplainTitle.setText(headerTitle);
        tvExplainTitle.setTextColor(isCorrect ? greenText : redText);
        tvExplanation.setText(explanationText);

        if (gameExperience != null && gameExperience.isMemeEnabled()) {
            GameExperienceHelper.MemeReaction meme = GameExperienceHelper.pickMemeReaction(isCorrect, currentStreak);
            tvMemeTag.setText(meme.tag);
            tvMemeTag.setBackgroundResource(meme.positive ? R.drawable.bg_pill_green : R.drawable.bg_pill_amber);
            tvMemeTag.setTextColor(ContextCompat.getColor(this,
                    meme.positive ? R.color.arena_success_text : R.color.arena_amber_text));
            tvMemeTitle.setText(meme.title);
            tvMemeCaption.setText(meme.caption);
            cardMemeBanner.setVisibility(View.VISIBLE);
            cardMemeBanner.setAlpha(0f);
            cardMemeBanner.animate().alpha(1f).setDuration(200L).start();
        } else {
            cardMemeBanner.setVisibility(View.GONE);
        }

        cardAiExplain.setVisibility(View.VISIBLE);
        btnNext.setEnabled(true);
        scrollSoloQuiz.post(() -> scrollSoloQuiz.smoothScrollTo(0, cardAiExplain.getBottom()));
    }

    private void snapSoloSwipeCardBack() {
        cardSwipeTarget.animate()
                .translationX(0f)
                .rotation(0f)
                .setDuration(isReducedMotion() ? 60L : 200L)
                .setInterpolator(new OvershootInterpolator(1.1f))
                .start();
        if (!answeredCurrent) {
            tvStampTrue.animate().alpha(0f).setDuration(100L).start();
            tvStampFalse.animate().alpha(0f).setDuration(100L).start();
            cardSwipeTarget.setStrokeColor(resolveSwipeBaseStroke());
        }
    }

    private int resolveSwipeBaseStroke() {
        if (activeTheme != null && activeTheme.atmospheric) {
            return activeTheme.cardStrokeColor;
        }
        return ContextCompat.getColor(this, R.color.surface_card_stroke);
    }

    private boolean isReducedMotion() {
        try {
            return Settings.Global.getFloat(
                    getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void finishSoloQuiz() {
        if (gameExperience != null) {
            gameExperience.stopSpeaking();
            gameExperience.playFinishSfx();
        }
        layoutQuestionStage.setVisibility(View.GONE);
        layoutBottomBar.setVisibility(View.GONE);
        layoutSummary.setVisibility(View.VISIBLE);

        int total = Math.max(1, questions.size());
        int accuracy = Math.round(100f * correctCount / total);
        String formattedScore = NumberFormat.getIntegerInstance(Locale.US).format(totalScore);

        tvSummaryModeBadge.setText(offlineMode ? "TỰ LUYỆN OFFLINE" : "TỰ LUYỆN SOLO");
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
                    ? "Chế độ Offline (không cộng XP) — lịch sử sẽ tự đồng bộ khi có mạng"
                    : "Đã lưu lịch sử tự luyện trên thiết bị (không cộng XP).");
            persistAttempt(false);
        } else {
            progressSummaryAi.setVisibility(View.VISIBLE);
            tvSummaryAiFeedback.setText("AI đang phân tích bài làm để đưa ra gợi ý ôn tập...");
            tvSummarySaveStatus.setText("Đang lưu lịch sử tự luyện (Solo không cộng XP)...");
            persistAttempt(true);
            requestAiStudyFeedback(accuracy, total);
        }

        scrollSoloQuiz.post(() -> scrollSoloQuiz.scrollTo(0, 0));
    }

    private void requestAiStudyFeedback(int accuracy, int total) {
        final QuizAttempt requestedAttempt = completedAttempt;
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
                        if (isFinishing() || isDestroyed() || completedAttempt != requestedAttempt) return;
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
                        if (isFinishing() || isDestroyed() || completedAttempt != requestedAttempt) return;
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
        final QuizAttempt savingAttempt = completedAttempt;
        FirebaseRepository.getInstance().saveAttempt(this, savingAttempt,
                new FirebaseRepository.DataCallback<QuizAttempt>() {
                    @Override
                    public void onSuccess(QuizAttempt saved) {
                        if (isFinishing() || isDestroyed() || completedAttempt != savingAttempt) return;
                        if (showCloudStatus) {
                            boolean isLocalAccount = savingAttempt.getUserUid() != null
                                    && (savingAttempt.getUserUid().startsWith("mock_")
                                    || savingAttempt.getUserUid().startsWith("guest_"));
                            tvSummarySaveStatus.setText(isLocalAccount
                                    || !FirebaseRepository.getInstance().isFirebaseConfigured(SoloQuizActivity.this)
                                    ? "Đã lưu lịch sử tự luyện trên thiết bị (không cộng XP)."
                                    : "Đã lưu lịch sử tự luyện trên Cloud (Solo không cộng XP).");
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed() || completedAttempt != savingAttempt) return;
                        if (showCloudStatus) {
                            tvSummarySaveStatus.setText("Chưa đồng bộ được Cloud (" + message + ")");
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
                + ". Hãy mở mục Flashcard ôn tập kiến thức trước khi làm lại nhé!";
    }

    private void exportCompletedAttempt() {
        try {
            File exportedFile = QuizExportUtils.exportAttemptSummary(this, quizSet, completedAttempt);
            new AlertDialog.Builder(this)
                    .setTitle("Xuất phiếu kết quả thành công")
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
        currentStreak = 0;
        wrongQuestions.clear();
        completedAttempt = null;

        layoutSummary.setVisibility(View.GONE);
        layoutQuestionStage.setVisibility(View.VISIBLE);
        layoutBottomBar.setVisibility(View.VISIBLE);
        renderCurrentQuestion();
    }

    private void updateScoreBadge() {
        String formatted = NumberFormat.getIntegerInstance(Locale.US).format(totalScore);
        tvScoreBadge.setText(formatted + " điểm");
    }

    private String getOptionLabel(Question q, int idx) {
        char letter = (char) ('A' + Math.max(0, Math.min(3, idx)));
        if (q.getOptions() != null && idx >= 0 && idx < q.getOptions().size()) {
            return letter + ". " + q.getOptions().get(idx);
        }
        return String.valueOf(letter);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
