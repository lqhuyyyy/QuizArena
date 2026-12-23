package com.nt118.quizarena.adapter;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.InteractiveStudyEngine;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter dùng chung cho câu hỏi Sắp xếp thứ tự (Drag & Drop + nút ▲/▼ chuẩn WCAG 2.2 AA)
 * trên cả SoloQuizActivity, LiveMatchActivity và DragOrderActivity.
 */
public class OrderStepAdapter extends RecyclerView.Adapter<OrderStepAdapter.VH> {

    public interface OnStartDragListener {
        void onStartDrag(RecyclerView.ViewHolder holder);
    }

    public interface OnButtonMoveListener {
        void onMoveRequested(int position, int delta);
    }

    private List<String> steps = new ArrayList<>();
    private InteractiveStudyEngine.OrderEvaluation evaluation;
    private boolean interactionLocked = false;
    private QuizThemeCatalog.QuizTheme activeTheme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
    private final OnStartDragListener dragListener;
    private final OnButtonMoveListener moveListener;

    public OrderStepAdapter(OnStartDragListener dragListener, OnButtonMoveListener moveListener) {
        this.dragListener = dragListener;
        this.moveListener = moveListener;
    }

    public void setActiveTheme(QuizThemeCatalog.QuizTheme theme) {
        this.activeTheme = theme != null ? theme : QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
        notifyDataSetChanged();
    }

    public void setInteractionLocked(boolean locked) {
        this.interactionLocked = locked;
        notifyDataSetChanged();
    }

    public boolean isInteractionLocked() {
        return interactionLocked;
    }

    public void submit(List<String> list, InteractiveStudyEngine.OrderEvaluation eval) {
        this.steps = list != null ? list : new ArrayList<>();
        this.evaluation = eval;
        notifyDataSetChanged();
    }

    public void clearEvaluationOnly() {
        this.evaluation = null;
    }

    public void refreshSlotNumbersVisible(RecyclerView rv) {
        for (int i = 0; i < rv.getChildCount(); i++) {
            View child = rv.getChildAt(i);
            RecyclerView.ViewHolder vh = rv.getChildViewHolder(child);
            if (vh instanceof VH) {
                int pos = vh.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    ((VH) vh).tvSlotNumber.setText(String.valueOf(pos + 1));
                }
            }
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order_step, parent, false);
        return new VH(v);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Context ctx = h.itemView.getContext();
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        String label = steps.get(position);

        h.tvSlotNumber.setText(String.valueOf(position + 1));
        h.tvStepLabel.setText(label);

        if (atmo) {
            ThemeBinder.styleGlassCard(h.cardRoot, activeTheme);
            h.tvStepLabel.setTextColor(activeTheme.textPrimaryColor);
            h.ivDragHandle.setImageTintList(ColorStateList.valueOf(activeTheme.textSecondaryColor));
            h.btnUp.setImageTintList(ColorStateList.valueOf(activeTheme.textSecondaryColor));
            h.btnDown.setImageTintList(ColorStateList.valueOf(activeTheme.textSecondaryColor));
            ThemeBinder.applyBackgroundPreservingPadding(
                    h.tvSlotNumber, ThemeBinder.createThemedPillDrawable(ctx, activeTheme, 10f));
            h.tvSlotNumber.setTextColor(activeTheme.textPrimaryColor);
        } else {
            h.cardRoot.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surface_card_soft));
            h.cardRoot.setStrokeColor(ContextCompat.getColor(ctx, R.color.surface_card_stroke));
            h.cardRoot.setStrokeWidth(Math.round(ctx.getResources().getDisplayMetrics().density));
            h.tvStepLabel.setTextColor(ContextCompat.getColor(ctx, R.color.ink_primary));
            int sec = ContextCompat.getColor(ctx, R.color.ink_secondary);
            h.ivDragHandle.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ink_muted)));
            h.btnUp.setImageTintList(ColorStateList.valueOf(sec));
            h.btnDown.setImageTintList(ColorStateList.valueOf(sec));
            h.tvSlotNumber.setBackgroundResource(R.drawable.bg_pill_input);
            h.tvSlotNumber.setTextColor(ContextCompat.getColor(ctx, R.color.ink_primary));
        }

        if (evaluation != null && position < evaluation.slotMatches.length) {
            h.tvStatus.setVisibility(View.VISIBLE);
            if (evaluation.slotMatches[position]) {
                h.cardRoot.setStrokeColor(ContextCompat.getColor(ctx, R.color.arena_success));
                h.cardRoot.setStrokeWidth(Math.round(1.6f * ctx.getResources().getDisplayMetrics().density));
                h.tvStatus.setBackgroundResource(R.drawable.bg_pill_green);
                h.tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.arena_success_text));
                h.tvStatus.setText("✓ Đúng vị trí");
            } else {
                h.cardRoot.setStrokeColor(ContextCompat.getColor(ctx, R.color.arena_danger));
                h.cardRoot.setStrokeWidth(Math.round(1.6f * ctx.getResources().getDisplayMetrics().density));
                h.tvStatus.setBackgroundResource(R.drawable.bg_pill_red);
                h.tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.arena_danger_text));
                h.tvStatus.setText("Vị trí đúng: #" + evaluation.expectedPositions[position]);
            }
        } else {
            h.tvStatus.setVisibility(View.GONE);
        }

        boolean canUp = !interactionLocked && position > 0;
        boolean canDown = !interactionLocked && position < steps.size() - 1;
        h.btnUp.setEnabled(canUp);
        h.btnUp.setAlpha(canUp ? 1f : 0.25f);
        h.btnDown.setEnabled(canDown);
        h.btnDown.setAlpha(canDown ? 1f : 0.25f);
        h.ivDragHandle.setAlpha(interactionLocked ? 0.25f : 1f);

        h.btnUp.setOnClickListener(v -> {
            if (interactionLocked) return;
            int pos = h.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (moveListener != null) moveListener.onMoveRequested(pos, -1);
            }
        });
        h.btnDown.setOnClickListener(v -> {
            if (interactionLocked) return;
            int pos = h.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (moveListener != null) moveListener.onMoveRequested(pos, +1);
            }
        });

        h.ivDragHandle.setOnTouchListener((v, event) -> {
            if (interactionLocked) return false;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (v.getParent() != null) {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragListener != null) dragListener.onStartDrag(h);
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return steps.size();
    }

    public static final class VH extends RecyclerView.ViewHolder {
        public final MaterialCardView cardRoot;
        public final ImageView ivDragHandle;
        public final TextView tvSlotNumber;
        public final TextView tvStepLabel;
        public final TextView tvStatus;
        public final ImageButton btnUp;
        public final ImageButton btnDown;

        VH(@NonNull View itemView) {
            super(itemView);
            cardRoot = itemView.findViewById(R.id.cardOrderStepRoot);
            ivDragHandle = itemView.findViewById(R.id.ivOrderDragHandle);
            tvSlotNumber = itemView.findViewById(R.id.tvOrderSlotNumber);
            tvStepLabel = itemView.findViewById(R.id.tvOrderStepLabel);
            tvStatus = itemView.findViewById(R.id.tvOrderSlotStatus);
            btnUp = itemView.findViewById(R.id.btnOrderMoveUp);
            btnDown = itemView.findViewById(R.id.btnOrderMoveDown);
        }
    }
}
