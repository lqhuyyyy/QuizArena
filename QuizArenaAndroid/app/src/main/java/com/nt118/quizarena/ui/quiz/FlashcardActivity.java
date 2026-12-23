package com.nt118.quizarena.ui.quiz;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.GameExperienceHelper;
import com.nt118.quizarena.utils.InteractiveStudyEngine;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Chế độ Flashcard 2 mặt tự động (Auto Two-Sided 3D Flip):
 * - Chuyển trực tiếp bất kỳ QuizSet nào sang thẻ ghi nhớ 2 mặt mà không cần tạo dữ liệu mới
 * - Hiệu ứng lật thẻ 3D trục Y mượt mà (tôn trọng Reduced Motion -> chuyển sang fade)
 * - Hỗ trợ chạm lật thẻ, vuốt ngang chuyển thẻ, nút bấm 1 tay chuẩn WCAG 2.2 AA & hàng đợi ôn lại Leitner
 */
public class FlashcardActivity extends AppCompatActivity {

    private QuizSet sourceQuiz;
    private final List<InteractiveStudyEngine.FlashcardItem> allCards = new ArrayList<>();
    private final List<InteractiveStudyEngine.FlashcardItem> pendingQueue = new ArrayList<>();
    private int currentIndex = 0;
    private int masteredCount = 0;
    private int reviewClicks = 0;
    private int flipCount = 0;
    private boolean showingBack = false;
    private boolean flipInProgress = false;
    private AnimatorSet activeFlipAnimator;

    private float downRawX = 0f;
    private float downRawY = 0f;
    private boolean isHorizontalSwipe = false;
    private int touchSlopPx = 24;

    private GameExperienceHelper gameExperience;
    private QuizThemeCatalog.QuizTheme activeTheme;

    private TextView tvSubtitle;
    private TextView tvCounter;
    private TextView tvReviewPill;
    private TextView tvMasteredPill;
    private LinearProgressIndicator progressMastery;
    private View layoutPlayStage;
    private View layoutSummary;
    private View frameCardStage;

    private MaterialCardView cardFront;
    private TextView tvFrontCategory;
    private TextView tvFrontTag;
    private TextView tvFrontEyebrow;
    private TextView tvFrontQuestion;
    private TextView tvFrontHint;
    private ImageView ivFrontFlipHint;

    private MaterialCardView cardBack;
    private TextView tvBackTag;
    private TextView tvBackAnswerLabel;
    private TextView tvBackAnswer;
    private TextView tvBackExplainLabel;
    private TextView tvBackExplanation;
    private TextView tvBackHint;
    private ImageView ivBackFlipHint;

    private TextView tvSummaryScore;
    private TextView tvSummaryMeta;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flashcard);

        touchSlopPx = ViewConfiguration.get(this).getScaledTouchSlop();
        sourceQuiz = resolveInitialQuiz((QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET"));
        gameExperience = new GameExperienceHelper(this);

        bindViews();
        configure3DCamera();
        setupListeners();
        startNewSession(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activeTheme = ThemeBinder.applyOrRecreateIfChanged(this);
        applyCardThemeColors();
        if (gameExperience != null) {
            gameExperience.startBackgroundMusic();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (gameExperience != null) {
            gameExperience.stopSpeaking();
            gameExperience.stopBackgroundMusic();
        }
    }

    @Override
    protected void onDestroy() {
        cancelActiveFlip();
        if (gameExperience != null) {
            gameExperience.release();
        }
        super.onDestroy();
    }

    private QuizSet resolveInitialQuiz(QuizSet extraQuiz) {
        if (extraQuiz != null && (extraQuiz.hasCustomStudyFlashcards()
                || (extraQuiz.getQuestions() != null && !extraQuiz.getQuestions().isEmpty()))) {
            return extraQuiz;
        }
        return FirebaseRepository.getInstance().getDefaultSeedQuiz();
    }

    private void bindViews() {
        tvSubtitle = findViewById(R.id.tvFlashcardSubtitle);
        tvCounter = findViewById(R.id.tvFlashcardCounter);
        tvReviewPill = findViewById(R.id.tvFlashcardReviewPill);
        tvMasteredPill = findViewById(R.id.tvFlashcardMasteredPill);
        progressMastery = findViewById(R.id.progressFlashcardMastery);
        layoutPlayStage = findViewById(R.id.layoutFlashcardPlayStage);
        layoutSummary = findViewById(R.id.layoutFlashcardSummary);
        frameCardStage = findViewById(R.id.frameFlashcardStage);

        cardFront = findViewById(R.id.cardFlashcardFront);
        tvFrontCategory = findViewById(R.id.tvFlashcardFrontCategory);
        tvFrontTag = findViewById(R.id.tvFlashcardFrontTag);
        tvFrontEyebrow = findViewById(R.id.tvFlashcardFrontEyebrow);
        tvFrontQuestion = findViewById(R.id.tvFlashcardFrontQuestion);
        tvFrontHint = findViewById(R.id.tvFlashcardFrontHint);
        ivFrontFlipHint = findViewById(R.id.ivFlashcardFrontFlipHint);

        cardBack = findViewById(R.id.cardFlashcardBack);
        tvBackTag = findViewById(R.id.tvFlashcardBackTag);
        tvBackAnswerLabel = findViewById(R.id.tvFlashcardBackAnswerLabel);
        tvBackAnswer = findViewById(R.id.tvFlashcardBackAnswer);
        tvBackExplainLabel = findViewById(R.id.tvFlashcardBackExplainLabel);
        tvBackExplanation = findViewById(R.id.tvFlashcardBackExplanation);
        tvBackHint = findViewById(R.id.tvFlashcardBackHint);
        ivBackFlipHint = findViewById(R.id.ivFlashcardBackFlipHint);

        tvSummaryScore = findViewById(R.id.tvFlashcardSummaryScore);
        tvSummaryMeta = findViewById(R.id.tvFlashcardSummaryMeta);
    }

    private void configure3DCamera() {
        float cameraDistance = 14000f * getResources().getDisplayMetrics().density;
        cardFront.setCameraDistance(cameraDistance);
        cardBack.setCameraDistance(cameraDistance);
        cardFront.setCardElevation(0f);
        cardBack.setCardElevation(0f);
    }

    private void cancelActiveFlip() {
        if (activeFlipAnimator != null) {
            activeFlipAnimator.cancel();
            activeFlipAnimator = null;
        }
        flipInProgress = false;
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupListeners() {
        findViewById(R.id.btnFlashcardClose).setOnClickListener(v -> finish());
        findViewById(R.id.btnFlashcardDoneBack).setOnClickListener(v -> finish());

        findViewById(R.id.btnFlashcardShuffle).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (!pendingQueue.isEmpty()) {
                Collections.shuffle(pendingQueue, new Random());
                currentIndex = 0;
                bindCurrentCard(true);
                Toast.makeText(this, "Đã xáo trộn thứ tự thẻ ghi nhớ.", Toast.LENGTH_SHORT).show();
            } else {
                startNewSession(true);
            }
        });

        findViewById(R.id.btnFlashcardFlip).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            flipCard();
        });

        findViewById(R.id.btnFlashcardPrev).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            navigateRelative(-1);
        });

        findViewById(R.id.btnFlashcardNext).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            navigateRelative(+1);
        });

        findViewById(R.id.btnFlashcardNeedReview).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            markNeedReview();
        });

        findViewById(R.id.btnFlashcardMastered).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            markMastered();
        });

        findViewById(R.id.btnFlashcardRestart).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            startNewSession(false);
        });

        View btnToSolo = findViewById(R.id.btnFlashcardToSwipe);
        boolean hasExamQuestions = sourceQuiz != null
                && sourceQuiz.getQuestions() != null
                && !sourceQuiz.getQuestions().isEmpty();
        btnToSolo.setVisibility(hasExamQuestions ? View.VISIBLE : View.GONE);
        btnToSolo.setOnClickListener(v -> {
            Intent intent = new Intent(this, SoloQuizActivity.class);
            intent.putExtra("EXTRA_QUIZ_SET", sourceQuiz);
            startActivity(intent);
            finish();
        });

        View.OnTouchListener cardTouchListener = (v, event) -> {
            if (flipInProgress || pendingQueue.isEmpty()) return false;
            float width = Math.max(frameCardStage.getWidth(), 1);
            float swipeThreshold = width * 0.24f;

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    isHorizontalSwipe = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downRawX;
                    float dy = event.getRawY() - downRawY;
                    if (!isHorizontalSwipe && Math.abs(dx) > touchSlopPx && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                        isHorizontalSwipe = true;
                    }
                    if (isHorizontalSwipe) {
                        v.setTranslationX(dx * 0.65f);
                        if (!isReducedMotion()) {
                            v.setRotation(Math.max(-8f, Math.min(8f, (dx / width) * 10f)));
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    float totalDx = event.getRawX() - downRawX;
                    if (isHorizontalSwipe) {
                        v.animate().translationX(0f).rotation(0f).setDuration(isReducedMotion() ? 60L : 170L).start();
                        if (Math.abs(totalDx) >= swipeThreshold) {
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                            navigateRelative(totalDx < 0f ? +1 : -1);
                        }
                    } else {
                        v.setTranslationX(0f);
                        v.setRotation(0f);
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        flipCard();
                    }
                    isHorizontalSwipe = false;
                    return true;

                case MotionEvent.ACTION_CANCEL:
                    v.animate().translationX(0f).rotation(0f).setDuration(140L).start();
                    isHorizontalSwipe = false;
                    return true;

                default:
                    return false;
            }
        };

        cardFront.setOnTouchListener(cardTouchListener);
        cardBack.setOnTouchListener(cardTouchListener);
    }

    private void startNewSession(boolean shuffled) {
        allCards.clear();
        allCards.addAll(InteractiveStudyEngine.buildFlashcards(sourceQuiz));
        if (allCards.isEmpty()) {
            Toast.makeText(this, "Bộ đề chưa có câu hỏi để chuyển sang Flashcard.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        pendingQueue.clear();
        pendingQueue.addAll(allCards);
        if (shuffled) {
            Collections.shuffle(pendingQueue, new Random());
        }

        currentIndex = 0;
        masteredCount = 0;
        reviewClicks = 0;
        flipCount = 0;
        showingBack = false;
        flipInProgress = false;

        String quizTitle = (sourceQuiz != null && sourceQuiz.getTitle() != null && !sourceQuiz.getTitle().trim().isEmpty())
                ? sourceQuiz.getTitle().trim()
                : "Bộ đề ôn tập";
        tvSubtitle.setText(quizTitle);

        layoutSummary.setVisibility(View.GONE);
        layoutPlayStage.setVisibility(View.VISIBLE);
        bindCurrentCard(false);
    }

    private void bindCurrentCard(boolean subtleFade) {
        if (pendingQueue.isEmpty()) {
            showCompletionSummary();
            return;
        }
        if (currentIndex < 0) currentIndex = pendingQueue.size() - 1;
        if (currentIndex >= pendingQueue.size()) currentIndex = 0;

        InteractiveStudyEngine.FlashcardItem item = pendingQueue.get(currentIndex);
        cancelActiveFlip();
        showingBack = false;

        cardFront.animate().cancel();
        cardBack.animate().cancel();
        cardFront.setVisibility(View.VISIBLE);
        cardBack.setVisibility(View.GONE);
        cardFront.setRotationY(0f);
        cardFront.setRotation(0f);
        cardFront.setTranslationX(0f);
        cardFront.setScaleX(1f);
        cardFront.setScaleY(1f);
        cardFront.setAlpha(subtleFade ? 0.25f : 1f);
        cardBack.setRotationY(0f);
        cardBack.setRotation(0f);
        cardBack.setTranslationX(0f);
        cardBack.setScaleX(1f);
        cardBack.setScaleY(1f);
        cardBack.setAlpha(1f);

        if (subtleFade) {
            cardFront.animate().alpha(1f).setDuration(140L).start();
        }

        tvFrontCategory.setText(item.category);
        tvFrontQuestion.setText(item.frontQuestion);
        tvBackAnswer.setText(item.backAnswer);
        tvBackExplanation.setText(item.backExplanation);

        updateProgressIndicators();
        if (gameExperience != null) {
            gameExperience.speakQuestion(item.frontQuestion);
        }
    }

    private void updateProgressIndicators() {
        int total = Math.max(1, allCards.size());
        int remaining = pendingQueue.size();
        tvCounter.setText("Thẻ " + (currentIndex + 1) + " / " + Math.max(1, remaining));
        tvReviewPill.setText("Ôn lại: " + reviewClicks);
        tvMasteredPill.setText("Đã thuộc: " + masteredCount + "/" + total);
        progressMastery.setProgress(Math.round(100f * masteredCount / total));
    }

    private void flipCard() {
        if (flipInProgress || pendingQueue.isEmpty()) return;
        cancelActiveFlip();
        flipInProgress = true;
        flipCount++;

        final View outgoing = showingBack ? cardBack : cardFront;
        final View incoming = showingBack ? cardFront : cardBack;
        showingBack = !showingBack;

        if (isReducedMotion()) {
            AnimatorSet fadeOut = new AnimatorSet();
            fadeOut.playTogether(ObjectAnimator.ofFloat(outgoing, View.ALPHA, 1f, 0f));
            fadeOut.setDuration(100L);

            AnimatorSet fadeIn = new AnimatorSet();
            fadeIn.playTogether(ObjectAnimator.ofFloat(incoming, View.ALPHA, 0f, 1f));
            fadeIn.setDuration(110L);

            fadeOut.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    outgoing.setVisibility(View.GONE);
                    outgoing.setAlpha(1f);
                    incoming.setAlpha(0f);
                    incoming.setVisibility(View.VISIBLE);
                }
            });

            AnimatorSet seq = new AnimatorSet();
            seq.playSequentially(fadeOut, fadeIn);
            seq.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    flipInProgress = false;
                    activeFlipAnimator = null;
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    flipInProgress = false;
                    activeFlipAnimator = null;
                }
            });
            activeFlipAnimator = seq;
            seq.start();
            return;
        }

        // Tránh góc kỳ dị đúng 90° trên GPU/HWUI để lật 3D luôn đạt 60fps không vỡ bóng đổ
        AnimatorSet firstHalf = new AnimatorSet();
        firstHalf.playTogether(
                ObjectAnimator.ofFloat(outgoing, View.ROTATION_Y, 0f, 84f),
                ObjectAnimator.ofFloat(outgoing, View.SCALE_Y, 1f, 0.96f),
                ObjectAnimator.ofFloat(outgoing, View.ALPHA, 1f, 0.2f)
        );
        firstHalf.setDuration(145L);
        firstHalf.setInterpolator(new AccelerateInterpolator());
        firstHalf.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                outgoing.setVisibility(View.GONE);
                outgoing.setRotationY(0f);
                outgoing.setScaleY(1f);
                outgoing.setAlpha(1f);

                incoming.setRotationY(-84f);
                incoming.setScaleY(0.96f);
                incoming.setAlpha(0.2f);
                incoming.setVisibility(View.VISIBLE);
            }
        });

        AnimatorSet secondHalf = new AnimatorSet();
        secondHalf.playTogether(
                ObjectAnimator.ofFloat(incoming, View.ROTATION_Y, -84f, 0f),
                ObjectAnimator.ofFloat(incoming, View.SCALE_Y, 0.96f, 1f),
                ObjectAnimator.ofFloat(incoming, View.ALPHA, 0.2f, 1f)
        );
        secondHalf.setDuration(155L);
        secondHalf.setInterpolator(new DecelerateInterpolator());

        AnimatorSet seq = new AnimatorSet();
        seq.playSequentially(firstHalf, secondHalf);
        seq.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                incoming.setRotationY(0f);
                incoming.setScaleY(1f);
                incoming.setAlpha(1f);
                flipInProgress = false;
                activeFlipAnimator = null;
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                flipInProgress = false;
                activeFlipAnimator = null;
            }
        });
        activeFlipAnimator = seq;
        seq.start();
    }

    private void navigateRelative(int delta) {
        if (flipInProgress || pendingQueue.isEmpty()) return;
        currentIndex = (currentIndex + delta + pendingQueue.size()) % pendingQueue.size();
        bindCurrentCard(true);
    }

    private void markNeedReview() {
        if (flipInProgress || pendingQueue.isEmpty()) return;
        reviewClicks++;
        if (pendingQueue.size() > 1) {
            InteractiveStudyEngine.FlashcardItem current = pendingQueue.remove(currentIndex);
            pendingQueue.add(current);
            if (currentIndex >= pendingQueue.size()) {
                currentIndex = 0;
            }
        }
        bindCurrentCard(true);
    }

    private void markMastered() {
        if (flipInProgress || pendingQueue.isEmpty()) return;
        pendingQueue.remove(currentIndex);
        masteredCount++;
        if (gameExperience != null) {
            gameExperience.playCorrectSfx();
        }
        if (pendingQueue.isEmpty()) {
            updateProgressIndicators();
            if (gameExperience != null) {
                gameExperience.playFinishSfx();
            }
            showCompletionSummary();
        } else {
            if (currentIndex >= pendingQueue.size()) {
                currentIndex = 0;
            }
            bindCurrentCard(true);
        }
    }

    private void showCompletionSummary() {
        layoutPlayStage.setVisibility(View.GONE);
        layoutSummary.setVisibility(View.VISIBLE);
        int total = allCards.size();
        tvSummaryScore.setText("Đã thuộc " + masteredCount + " / " + total);
        tvSummaryMeta.setText("Tổng " + flipCount + " lượt lật thẻ · " + reviewClicks
                + " lần ôn lại · Đã sẵn sàng kiến thức để bước vào bài kiểm tra");
    }

    private void applyCardThemeColors() {
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        if (atmo) {
            ThemeBinder.styleGlassCard(cardFront, activeTheme);
            ThemeBinder.styleGlassCard(cardBack, activeTheme);
            int opaqueSurface = ColorUtils.compositeColors(activeTheme.cardSurfaceColor, activeTheme.gradientTop);
            cardFront.setCardBackgroundColor(opaqueSurface);
            cardBack.setCardBackgroundColor(opaqueSurface);
            cardBack.setStrokeColor(ContextCompat.getColor(this, R.color.arena_success));
            cardBack.setStrokeWidth(Math.round(1.6f * getResources().getDisplayMetrics().density));

            tvFrontQuestion.setTextColor(activeTheme.textPrimaryColor);
            tvFrontTag.setTextColor(activeTheme.textSecondaryColor);
            tvFrontEyebrow.setTextColor(activeTheme.textSecondaryColor);
            tvFrontHint.setTextColor(activeTheme.textSecondaryColor);
            ivFrontFlipHint.setImageTintList(ColorStateList.valueOf(activeTheme.textSecondaryColor));

            tvBackTag.setTextColor(activeTheme.textSecondaryColor);
            tvBackAnswerLabel.setTextColor(activeTheme.textSecondaryColor);
            tvBackExplainLabel.setTextColor(activeTheme.textSecondaryColor);
            tvBackExplanation.setTextColor(activeTheme.textPrimaryColor);
            tvBackHint.setTextColor(activeTheme.textSecondaryColor);
            ivBackFlipHint.setImageTintList(ColorStateList.valueOf(activeTheme.textSecondaryColor));

            progressMastery.setIndicatorColor(activeTheme.accentColor);
            progressMastery.setTrackColor(activeTheme.pillSurfaceColor);
        } else {
            int cardBg = ContextCompat.getColor(this, R.color.surface_card_soft);
            int stroke = ContextCompat.getColor(this, R.color.surface_card_stroke);
            int primary = ContextCompat.getColor(this, R.color.ink_primary);
            int secondary = ContextCompat.getColor(this, R.color.ink_secondary);
            int muted = ContextCompat.getColor(this, R.color.ink_muted);

            cardFront.setCardBackgroundColor(cardBg);
            cardFront.setStrokeColor(stroke);
            cardBack.setCardBackgroundColor(cardBg);
            cardBack.setStrokeColor(ContextCompat.getColor(this, R.color.arena_success));

            tvFrontQuestion.setTextColor(primary);
            tvFrontTag.setTextColor(muted);
            tvFrontEyebrow.setTextColor(muted);
            tvFrontHint.setTextColor(muted);
            ivFrontFlipHint.setImageTintList(ColorStateList.valueOf(muted));

            tvBackTag.setTextColor(muted);
            tvBackAnswerLabel.setTextColor(muted);
            tvBackExplainLabel.setTextColor(muted);
            tvBackExplanation.setTextColor(secondary);
            tvBackHint.setTextColor(muted);
            ivBackFlipHint.setImageTintList(ColorStateList.valueOf(muted));

            progressMastery.setIndicatorColor(ContextCompat.getColor(this, R.color.arena_success));
            progressMastery.setTrackColor(ContextCompat.getColor(this, R.color.surface_input_soft));
        }
    }

    private boolean isReducedMotion() {
        try {
            return Settings.Global.getFloat(
                    getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Exception ignored) {
            return false;
        }
    }
}
