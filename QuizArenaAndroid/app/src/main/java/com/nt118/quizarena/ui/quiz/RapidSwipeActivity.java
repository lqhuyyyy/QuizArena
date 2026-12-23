package com.nt118.quizarena.ui.quiz;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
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
import com.nt118.quizarena.data.FirebaseRepository;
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
import java.util.Locale;
import java.util.Random;

/**
 * Chế độ Vuốt Đúng/Sai nhanh (Tinder-style Rapid Review):
 * - Vuốt trái = Sai, vuốt phải = Đúng để ôn nhanh 20 nhận định trong 60 giây trên xe buýt
 * - Vật lý bám tay 1:1, nghiêng thẻ theo hướng vuốt, con dấu ĐÚNG/SAI động, rung Haptic khi qua ngưỡng
 * - Hỗ trợ nút bấm 1 tay chuẩn WCAG 2.2 AA và tự động tôn trọng Reduced Motion
 */
public class RapidSwipeActivity extends AppCompatActivity {

    public static final String EXTRA_BUS_RAPID_20 = "EXTRA_BUS_RAPID_20";

    private QuizSet sourceQuiz;
    private boolean busMode20 = false;
    private List<InteractiveStudyEngine.RapidStatement> deck = new ArrayList<>();
    private int currentIndex = 0;
    private int correctCount = 0;
    private int currentStreak = 0;
    private int maxStreak = 0;
    private long remainingMs = InteractiveStudyEngine.DEFAULT_RAPID_TIME_SEC * 1000L;
    private long totalDurationMs = InteractiveStudyEngine.DEFAULT_RAPID_TIME_SEC * 1000L;
    private boolean animatingOut = false;
    private boolean sessionEnded = false;
    private boolean hapticTriggeredForDrag = false;
    private float downRawX = 0f;
    private float downRawY = 0f;

    private CountDownTimer timer;
    private GameExperienceHelper gameExperience;
    private QuizThemeCatalog.QuizTheme activeTheme;

    private TextView tvSubtitle;
    private TextView tvTimer;
    private TextView tvCounter;
    private TextView tvStreak;
    private TextView tvScore;
    private LinearProgressIndicator progressDeck;
    private View layoutPlayStage;
    private View layoutSummary;
    private TextView tvFeedbackBanner;
    private MaterialCardView cardBack;
    private TextView tvBackCardPreview;
    private MaterialCardView cardFront;
    private TextView tvCardCategory;
    private TextView tvCardQuestionPrompt;
    private TextView tvCardProposedAnswer;
    private TextView tvStampTrue;
    private TextView tvStampFalse;
    private TextView tvSummaryScore;
    private TextView tvSummaryMeta;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rapid_swipe);

        sourceQuiz = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        busMode20 = getIntent().getBooleanExtra(EXTRA_BUS_RAPID_20, sourceQuiz == null);
        gameExperience = new GameExperienceHelper(this);

        bindViews();
        setupListeners();
        startNewSession();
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
            gameExperience.stopBackgroundMusic();
        }
    }

    @Override
    protected void onDestroy() {
        cancelTimer();
        if (gameExperience != null) {
            gameExperience.release();
        }
        super.onDestroy();
    }

    private void bindViews() {
        tvSubtitle = findViewById(R.id.tvSwipeSubtitle);
        tvTimer = findViewById(R.id.tvSwipeTimer);
        tvCounter = findViewById(R.id.tvSwipeCounter);
        tvStreak = findViewById(R.id.tvSwipeStreak);
        tvScore = findViewById(R.id.tvSwipeScore);
        progressDeck = findViewById(R.id.progressSwipeDeck);
        layoutPlayStage = findViewById(R.id.layoutSwipePlayStage);
        layoutSummary = findViewById(R.id.layoutSwipeSummary);
        tvFeedbackBanner = findViewById(R.id.tvSwipeFeedbackBanner);
        cardBack = findViewById(R.id.cardSwipeBack);
        tvBackCardPreview = findViewById(R.id.tvBackCardPreview);
        cardFront = findViewById(R.id.cardSwipeFront);
        tvCardCategory = findViewById(R.id.tvCardCategory);
        tvCardQuestionPrompt = findViewById(R.id.tvCardQuestionPrompt);
        tvCardProposedAnswer = findViewById(R.id.tvCardProposedAnswer);
        tvStampTrue = findViewById(R.id.tvStampTrue);
        tvStampFalse = findViewById(R.id.tvStampFalse);
        tvSummaryScore = findViewById(R.id.tvSwipeSummaryScore);
        tvSummaryMeta = findViewById(R.id.tvSwipeSummaryMeta);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupListeners() {
        findViewById(R.id.btnSwipeClose).setOnClickListener(v -> finish());
        findViewById(R.id.btnSwipeDoneBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSwipeReplay).setOnClickListener(v -> startNewSession());

        findViewById(R.id.btnSwipeFalse).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            commitSwipeDecision(false);
        });
        findViewById(R.id.btnSwipeTrue).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            commitSwipeDecision(true);
        });

        cardFront.setOnTouchListener((v, event) -> {
            if (animatingOut || sessionEnded || deck.isEmpty()) return false;
            float width = Math.max(v.getWidth(), 1);
            float threshold = width * 0.25f;

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    hapticTriggeredForDrag = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downRawX;
                    float dy = (event.getRawY() - downRawY) * 0.22f;
                    v.setTranslationX(dx);
                    v.setTranslationY(dy);
                    if (!isReducedMotion()) {
                        v.setRotation(Math.max(-18f, Math.min(18f, (dx / width) * 18f)));
                    }
                    float ratio = Math.min(1f, Math.abs(dx) / threshold);
                    updateDragVisuals(dx, ratio);

                    if (Math.abs(dx) >= threshold && !hapticTriggeredForDrag) {
                        hapticTriggeredForDrag = true;
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    } else if (Math.abs(dx) < threshold * 0.8f) {
                        hapticTriggeredForDrag = false;
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    float finalDx = event.getRawX() - downRawX;
                    if (Math.abs(finalDx) >= threshold) {
                        commitSwipeDecision(finalDx > 0f);
                    } else {
                        snapFrontCardBack();
                    }
                    return true;

                default:
                    return false;
            }
        });
    }

    private void startNewSession() {
        cancelTimer();
        deck = loadDeck();
        if (deck.isEmpty()) {
            Toast.makeText(this, "Bộ đề này không có câu hỏi dạng Đúng / Sai.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        currentIndex = 0;
        correctCount = 0;
        currentStreak = 0;
        maxStreak = 0;
        animatingOut = false;
        sessionEnded = false;

        int seconds = Math.max(30, deck.size() * 12);
        totalDurationMs = seconds * 1000L;
        remainingMs = totalDurationMs;

        String titleHint = (sourceQuiz != null && sourceQuiz.getTitle() != null)
                ? sourceQuiz.getTitle()
                : (deck.size() + " câu Đúng / Sai · " + seconds + "s");
        tvSubtitle.setText(titleHint);

        layoutSummary.setVisibility(View.GONE);
        layoutPlayStage.setVisibility(View.VISIBLE);
        tvFeedbackBanner.setText("Vuốt trái nếu nhận định SAI · Vuốt phải nếu nhận định ĐÚNG");
        resetFeedbackBannerAppearance();

        bindCurrentCard();
        startCountdown(totalDurationMs);
    }

    private List<InteractiveStudyEngine.RapidStatement> loadDeck() {
        if (sourceQuiz == null) {
            return new ArrayList<>();
        }
        return InteractiveStudyEngine.buildTrueFalseStatementsFromQuiz(sourceQuiz);
    }

    private void startCountdown(long durationMs) {
        cancelTimer();
        updateTimerLabel(durationMs);
        timer = new CountDownTimer(durationMs, 250L) {
            @Override
            public void onTick(long millisUntilFinished) {
                remainingMs = millisUntilFinished;
                updateTimerLabel(millisUntilFinished);
            }

            @Override
            public void onFinish() {
                remainingMs = 0L;
                updateTimerLabel(0L);
                if (!sessionEnded) {
                    finishSession(true);
                }
            }
        }.start();
    }

    private void updateTimerLabel(long ms) {
        int sec = (int) Math.ceil(ms / 1000.0);
        int m = sec / 60;
        int s = sec % 60;
        tvTimer.setText(String.format(Locale.US, "%02d:%02d", m, s));
    }

    private void bindCurrentCard() {
        if (currentIndex >= deck.size()) {
            finishSession(false);
            return;
        }
        InteractiveStudyEngine.RapidStatement current = deck.get(currentIndex);
        cardFront.animate().cancel();
        cardFront.setTranslationX(0f);
        cardFront.setTranslationY(0f);
        cardFront.setRotation(0f);
        cardFront.setAlpha(1f);
        tvStampTrue.setAlpha(0f);
        tvStampFalse.setAlpha(0f);
        applyCardThemeColors();

        tvCardCategory.setText(current.category);
        tvCardQuestionPrompt.setText(current.questionPrompt);
        tvCardProposedAnswer.setText(current.proposedAnswer);

        if (currentIndex + 1 < deck.size()) {
            cardBack.setVisibility(View.VISIBLE);
            cardBack.setScaleX(0.94f);
            cardBack.setScaleY(0.94f);
            cardBack.setTranslationY(dp(12));
            cardBack.setAlpha(0.68f);
            tvBackCardPreview.setText(deck.get(currentIndex + 1).questionPrompt);
            tvBackCardPreview.setAlpha(0f);
        } else {
            cardBack.setVisibility(View.INVISIBLE);
        }

        tvCounter.setText("Thẻ " + (currentIndex + 1) + " / " + deck.size());
        tvStreak.setText("Chuỗi x" + currentStreak);
        tvScore.setText(correctCount + " đúng");
        progressDeck.setProgress((currentIndex + 1) * 100 / Math.max(1, deck.size()));
    }

    private void updateDragVisuals(float dx, float ratio) {
        if (dx > 0f) {
            tvStampTrue.setAlpha(ratio);
            tvStampFalse.setAlpha(0f);
            cardFront.setStrokeColor(ratio > 0.2f
                    ? ContextCompat.getColor(this, R.color.arena_success)
                    : resolveBaseStrokeColor());
        } else if (dx < 0f) {
            tvStampFalse.setAlpha(ratio);
            tvStampTrue.setAlpha(0f);
            cardFront.setStrokeColor(ratio > 0.2f
                    ? ContextCompat.getColor(this, R.color.arena_danger)
                    : resolveBaseStrokeColor());
        } else {
            tvStampTrue.setAlpha(0f);
            tvStampFalse.setAlpha(0f);
            cardFront.setStrokeColor(resolveBaseStrokeColor());
        }

        if (cardBack.getVisibility() == View.VISIBLE) {
            float scale = 0.94f + 0.06f * ratio;
            cardBack.setScaleX(scale);
            cardBack.setScaleY(scale);
            cardBack.setTranslationY(dp(12) * (1f - ratio));
            cardBack.setAlpha(0.68f + 0.32f * ratio);
            tvBackCardPreview.setAlpha(ratio);
        }
    }

    private void snapFrontCardBack() {
        long duration = isReducedMotion() ? 60L : 220L;
        cardFront.animate()
                .translationX(0f)
                .translationY(0f)
                .rotation(0f)
                .setDuration(duration)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .start();
        tvStampTrue.animate().alpha(0f).setDuration(120L).start();
        tvStampFalse.animate().alpha(0f).setDuration(120L).start();
        cardFront.setStrokeColor(resolveBaseStrokeColor());
        if (cardBack.getVisibility() == View.VISIBLE) {
            cardBack.animate()
                    .scaleX(0.94f).scaleY(0.94f)
                    .translationY(dp(12))
                    .alpha(0.68f)
                    .setDuration(duration)
                    .start();
            tvBackCardPreview.animate().alpha(0f).setDuration(120L).start();
        }
    }

    private void commitSwipeDecision(boolean swipedTrue) {
        if (animatingOut || sessionEnded || currentIndex >= deck.size()) return;
        animatingOut = true;

        InteractiveStudyEngine.RapidStatement item = deck.get(currentIndex);
        boolean userCorrect = (swipedTrue == item.statementIsTrue);

        if (userCorrect) {
            correctCount++;
            currentStreak++;
            if (currentStreak > maxStreak) maxStreak = currentStreak;
            if (gameExperience != null) gameExperience.playCorrectSfx();
            tvFeedbackBanner.setBackgroundResource(R.drawable.bg_pill_green);
            tvFeedbackBanner.setTextColor(ContextCompat.getColor(this, R.color.arena_success_text));
            tvFeedbackBanner.setText(item.statementIsTrue
                    ? "Chính xác! Nhận định này là ĐÚNG."
                    : "Chính xác! Đáp án thật là: " + item.trueAnswer);
        } else {
            currentStreak = 0;
            if (gameExperience != null) gameExperience.playWrongSfx();
            tvFeedbackBanner.setBackgroundResource(R.drawable.bg_pill_red);
            tvFeedbackBanner.setTextColor(ContextCompat.getColor(this, R.color.arena_danger_text));
            tvFeedbackBanner.setText("Chưa đúng · Đáp án chuẩn: " + item.trueAnswer);
        }

        tvStampTrue.setAlpha(swipedTrue ? 1f : 0f);
        tvStampFalse.setAlpha(swipedTrue ? 0f : 1f);

        Runnable advance = () -> {
            currentIndex++;
            animatingOut = false;
            bindCurrentCard();
        };

        if (isReducedMotion()) {
            cardFront.animate()
                    .alpha(0f)
                    .setDuration(110L)
                    .withEndAction(advance)
                    .start();
        } else {
            float targetX = (swipedTrue ? 1f : -1f) * Math.max(cardFront.getWidth() * 1.35f, dp(420));
            cardFront.animate()
                    .translationX(targetX)
                    .rotation(swipedTrue ? 20f : -20f)
                    .alpha(0f)
                    .setDuration(230L)
                    .setInterpolator(new AccelerateInterpolator())
                    .withEndAction(advance)
                    .start();
            if (cardBack.getVisibility() == View.VISIBLE) {
                cardBack.animate()
                        .scaleX(1f).scaleY(1f)
                        .translationY(0f)
                        .alpha(1f)
                        .setDuration(210L)
                        .start();
            }
        }
    }

    private void finishSession(boolean timedOut) {
        sessionEnded = true;
        cancelTimer();
        layoutPlayStage.setVisibility(View.GONE);
        layoutSummary.setVisibility(View.VISIBLE);

        int answered = Math.min(currentIndex, deck.size());
        int total = deck.size();
        int percent = total > 0 ? Math.round(100f * correctCount / total) : 0;
        int usedSec = (int) Math.max(1L, Math.round((totalDurationMs - remainingMs) / 1000.0));

        tvSummaryScore.setText(correctCount + " / " + total + " đúng");
        String prefix = timedOut ? "Hết giờ · " : "";
        tvSummaryMeta.setText(prefix + "Đã duyệt " + answered + "/" + total
                + " thẻ (" + percent + "%) · " + usedSec + "s · Chuỗi tối đa x" + maxStreak);
    }

    private void applyCardThemeColors() {
        TextView tvHintDir = findViewById(R.id.tvCardHintDirection);
        TextView tvQLabel = findViewById(R.id.tvCardQuestionLabel);
        TextView tvSLabel = findViewById(R.id.tvCardStatementLabel);
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        if (atmo) {
            ThemeBinder.styleGlassCard(cardFront, activeTheme);
            ThemeBinder.styleGlassCard(cardBack, activeTheme);
            int opaqueFrontBg = ColorUtils.compositeColors(activeTheme.cardSurfaceColor, activeTheme.gradientTop);
            cardFront.setCardBackgroundColor(opaqueFrontBg);
            tvCardQuestionPrompt.setTextColor(activeTheme.textPrimaryColor);
            tvCardProposedAnswer.setTextColor(activeTheme.textPrimaryColor);
            tvBackCardPreview.setTextColor(activeTheme.textSecondaryColor);
            if (tvHintDir != null) tvHintDir.setTextColor(activeTheme.textSecondaryColor);
            if (tvQLabel != null) tvQLabel.setTextColor(activeTheme.textSecondaryColor);
            if (tvSLabel != null) tvSLabel.setTextColor(activeTheme.textSecondaryColor);
            ThemeBinder.applyBackgroundPreservingPadding(
                    tvCardProposedAnswer, ThemeBinder.createThemedPillDrawable(this, activeTheme, 14f));
            progressDeck.setIndicatorColor(activeTheme.accentColor);
            progressDeck.setTrackColor(activeTheme.pillSurfaceColor);
        } else {
            int bg = ContextCompat.getColor(this, R.color.surface_card_soft);
            int stroke = ContextCompat.getColor(this, R.color.surface_card_stroke);
            int inkPrimary = ContextCompat.getColor(this, R.color.ink_primary);
            int inkMuted = ContextCompat.getColor(this, R.color.ink_muted);
            cardFront.setCardBackgroundColor(bg);
            cardFront.setStrokeColor(stroke);
            cardBack.setCardBackgroundColor(bg);
            cardBack.setStrokeColor(stroke);
            tvCardQuestionPrompt.setTextColor(inkPrimary);
            tvCardProposedAnswer.setTextColor(inkPrimary);
            tvBackCardPreview.setTextColor(inkMuted);
            if (tvHintDir != null) tvHintDir.setTextColor(inkMuted);
            if (tvQLabel != null) tvQLabel.setTextColor(inkMuted);
            if (tvSLabel != null) tvSLabel.setTextColor(inkMuted);
            tvCardProposedAnswer.setBackgroundResource(R.drawable.bg_pill_input);
            progressDeck.setIndicatorColor(ContextCompat.getColor(this, R.color.brand_coral));
            progressDeck.setTrackColor(ContextCompat.getColor(this, R.color.surface_input_soft));
        }
    }

    private void resetFeedbackBannerAppearance() {
        if (activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.applyBackgroundPreservingPadding(
                    tvFeedbackBanner, ThemeBinder.createThemedPillDrawable(this, activeTheme, 14f));
            tvFeedbackBanner.setTextColor(activeTheme.textSecondaryColor);
        } else {
            tvFeedbackBanner.setBackgroundResource(R.drawable.bg_pill_input);
            tvFeedbackBanner.setTextColor(ContextCompat.getColor(this, R.color.ink_secondary));
        }
    }

    private int resolveBaseStrokeColor() {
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

    private void cancelTimer() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
