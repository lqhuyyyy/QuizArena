package com.nt118.quizarena.ui.quiz;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.OrderStepAdapter;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.GameExperienceHelper;
import com.nt118.quizarena.utils.InteractiveStudyEngine;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Màn luyện chuyên sâu câu hỏi Sắp xếp thứ tự (chỉ chạy với các bộ đề thực sự có câu dạng ORDERING).
 */
public class DragOrderActivity extends AppCompatActivity {

    private List<InteractiveStudyEngine.OrderingChallenge> challenges = new ArrayList<>();
    private int currentChallengeIdx = 0;
    private final List<String> workingSteps = new ArrayList<>();
    private InteractiveStudyEngine.OrderEvaluation lastEvaluation = null;

    private LinearLayout layoutTopicPills;
    private TextView tvProgressBadge;
    private TextView tvCategoryBadge;
    private TextView tvResultPill;
    private TextView tvChallengeTitle;
    private TextView tvChallengeHint;
    private TextView tvExplanation;
    private RecyclerView rvOrderSteps;
    private MaterialButton btnShuffle;
    private MaterialButton btnCheck;

    private OrderStepAdapter adapter;
    private ItemTouchHelper itemTouchHelper;
    private GameExperienceHelper gameExperience;
    private QuizThemeCatalog.QuizTheme activeTheme;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_drag_order);

        QuizSet sourceQuiz = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        challenges = InteractiveStudyEngine.buildOrderingChallengesFromQuiz(sourceQuiz);
        if (challenges.isEmpty()) {
            Toast.makeText(this, "Bộ đề này không có câu hỏi dạng Sắp xếp thứ tự.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        gameExperience = new GameExperienceHelper(this);

        bindViews();
        setupRecyclerView();
        setupActions();
        loadChallenge(0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activeTheme = ThemeBinder.applyOrRecreateIfChanged(this);
        renderTopicPills();
        if (adapter != null) {
            adapter.setActiveTheme(activeTheme);
        }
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
        if (gameExperience != null) {
            gameExperience.release();
        }
        super.onDestroy();
    }

    private void bindViews() {
        layoutTopicPills = findViewById(R.id.layoutOrderTopicPills);
        tvProgressBadge = findViewById(R.id.tvOrderProgressBadge);
        tvCategoryBadge = findViewById(R.id.tvOrderCategoryBadge);
        tvResultPill = findViewById(R.id.tvOrderResultPill);
        tvChallengeTitle = findViewById(R.id.tvOrderChallengeTitle);
        tvChallengeHint = findViewById(R.id.tvOrderChallengeHint);
        tvExplanation = findViewById(R.id.tvOrderExplanation);
        rvOrderSteps = findViewById(R.id.rvOrderSteps);
        btnShuffle = findViewById(R.id.btnOrderShuffle);
        btnCheck = findViewById(R.id.btnOrderCheck);
    }

    private void setupRecyclerView() {
        rvOrderSteps.setLayoutManager(new LinearLayoutManager(this));
        adapter = new OrderStepAdapter(
                holder -> {
                    if (itemTouchHelper != null) {
                        holder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        itemTouchHelper.startDrag(holder);
                    }
                },
                this::moveStepByButton
        );
        rvOrderSteps.setAdapter(adapter);

        ItemTouchHelper.SimpleCallback dragCallback = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean isLongPressDragEnabled() { return false; }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                int from = viewHolder.getBindingAdapterPosition();
                int to = target.getBindingAdapterPosition();
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false;

                Collections.swap(workingSteps, from, to);
                clearEvaluationState();
                adapter.notifyItemMoved(from, to);
                adapter.refreshSlotNumbersVisible(recyclerView);
                viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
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
                        c.setCardElevation(dp(8));
                        int accent = (activeTheme != null && activeTheme.atmospheric)
                                ? activeTheme.accentColor
                                : ContextCompat.getColor(DragOrderActivity.this, R.color.brand_coral);
                        c.setStrokeColor(accent);
                        c.setStrokeWidth(dp(2));
                    }
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                viewHolder.itemView.animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                if (viewHolder.itemView instanceof MaterialCardView) {
                    ((MaterialCardView) viewHolder.itemView).setCardElevation(dp(1));
                }
                adapter.notifyDataSetChanged();
            }
        };

        itemTouchHelper = new ItemTouchHelper(dragCallback);
        itemTouchHelper.attachToRecyclerView(rvOrderSteps);
    }

    private void setupActions() {
        findViewById(R.id.btnOrderClose).setOnClickListener(v -> finish());

        btnShuffle.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            loadChallenge(currentChallengeIdx);
        });

        btnCheck.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (lastEvaluation != null && lastEvaluation.perfect) {
                if (currentChallengeIdx + 1 < challenges.size()) {
                    loadChallenge(currentChallengeIdx + 1);
                } else {
                    finish();
                }
                return;
            }
            evaluateCurrentOrder();
        });
    }

    private void loadChallenge(int index) {
        currentChallengeIdx = Math.max(0, Math.min(index, challenges.size() - 1));
        InteractiveStudyEngine.OrderingChallenge ch = challenges.get(currentChallengeIdx);

        workingSteps.clear();
        workingSteps.addAll(InteractiveStudyEngine.shuffleStepsForChallenge(ch.correctSteps, new Random()));
        lastEvaluation = null;

        tvProgressBadge.setText((currentChallengeIdx + 1) + " / " + challenges.size());
        tvCategoryBadge.setText(ch.category);
        tvChallengeTitle.setText(ch.title);
        tvChallengeHint.setText(ch.promptHint);
        tvResultPill.setVisibility(View.GONE);
        tvExplanation.setVisibility(View.GONE);
        btnCheck.setText("Kiểm tra thứ tự");

        renderTopicPills();
        adapter.submit(workingSteps, null);
    }

    private void moveStepByButton(int fromPos, int delta) {
        int toPos = fromPos + delta;
        if (fromPos < 0 || toPos < 0 || fromPos >= workingSteps.size() || toPos >= workingSteps.size()) return;
        Collections.swap(workingSteps, fromPos, toPos);
        clearEvaluationState();
        adapter.notifyItemMoved(fromPos, toPos);
        adapter.notifyItemRangeChanged(Math.min(fromPos, toPos), Math.abs(toPos - fromPos) + 1);
    }

    private void clearEvaluationState() {
        if (lastEvaluation != null) {
            lastEvaluation = null;
            tvResultPill.setVisibility(View.GONE);
            tvExplanation.setVisibility(View.GONE);
            btnCheck.setText("Kiểm tra thứ tự");
            adapter.clearEvaluationOnly();
        }
    }

    private void evaluateCurrentOrder() {
        InteractiveStudyEngine.OrderingChallenge ch = challenges.get(currentChallengeIdx);
        lastEvaluation = InteractiveStudyEngine.evaluateOrder(workingSteps, ch.correctSteps);

        tvResultPill.setVisibility(View.VISIBLE);
        tvResultPill.setText(lastEvaluation.correctCount + "/" + lastEvaluation.totalCount + " đúng vị trí");
        if (lastEvaluation.perfect) {
            tvResultPill.setBackgroundResource(R.drawable.bg_pill_green);
            tvResultPill.setTextColor(ContextCompat.getColor(this, R.color.arena_success_text));
            if (gameExperience != null) gameExperience.playCorrectSfx();
            btnCheck.setText(currentChallengeIdx + 1 < challenges.size()
                    ? "Câu sắp xếp tiếp theo"
                    : "Hoàn thành");
            Toast.makeText(this, "Xuất sắc! Bạn đã xếp chuẩn xác 100%.", Toast.LENGTH_SHORT).show();
        } else {
            tvResultPill.setBackgroundResource(R.drawable.bg_pill_red);
            tvResultPill.setTextColor(ContextCompat.getColor(this, R.color.arena_danger_text));
            if (gameExperience != null) gameExperience.playWrongSfx();
            btnCheck.setText("Kiểm tra lại");
        }

        tvExplanation.setVisibility(View.VISIBLE);
        String exp = ch.summaryExplanation != null ? ch.summaryExplanation.trim() : "";
        tvExplanation.setText(exp.startsWith("Ghi nhớ") ? exp : ("Ghi nhớ: " + exp));
        if (activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.applyBackgroundPreservingPadding(
                    tvExplanation, ThemeBinder.createThemedPillDrawable(this, activeTheme, 12f));
            tvExplanation.setTextColor(activeTheme.textSecondaryColor);
        }

        adapter.submit(workingSteps, lastEvaluation);
    }

    private void renderTopicPills() {
        layoutTopicPills.removeAllViews();
        if (challenges.size() <= 1) {
            layoutTopicPills.setVisibility(View.GONE);
            return;
        }
        layoutTopicPills.setVisibility(View.VISIBLE);
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        int activeBg = atmo ? activeTheme.accentColor : ContextCompat.getColor(this, R.color.cta_jet_bg);
        int activeInk = atmo ? activeTheme.accentTextColor : ContextCompat.getColor(this, R.color.cta_jet_text);
        int idleBg = atmo ? activeTheme.cardSurfaceColor : ContextCompat.getColor(this, R.color.surface_card_soft);
        int idleStroke = atmo ? activeTheme.cardStrokeColor : ContextCompat.getColor(this, R.color.surface_card_stroke);
        int idleInk = atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(this, R.color.ink_secondary);

        for (int i = 0; i < challenges.size(); i++) {
            final int idx = i;
            boolean selected = (i == currentChallengeIdx);
            MaterialCardView pill = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            if (i < challenges.size() - 1) lp.setMarginEnd(dp(8));
            pill.setLayoutParams(lp);
            pill.setRadius(dp(18));
            pill.setCardElevation(selected ? dp(2) : 0);
            pill.setStrokeWidth(dp(1));
            pill.setCardBackgroundColor(selected ? activeBg : idleBg);
            pill.setStrokeColor(selected ? activeBg : idleStroke);
            pill.setClickable(true);
            pill.setFocusable(true);

            TextView tv = new TextView(this);
            tv.setText(challenges.get(i).shortLabel);
            tv.setTextSize(12.5f);
            tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            tv.setTextColor(selected ? activeInk : idleInk);
            tv.setPadding(dp(14), 0, dp(14), 0);
            tv.setGravity(android.view.Gravity.CENTER);
            pill.addView(tv, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

            pill.setOnClickListener(v -> loadChallenge(idx));
            layoutTopicPills.addView(pill);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
