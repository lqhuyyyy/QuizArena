package com.nt118.quizarena.ui.arena;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Adapter hiển thị từng lượt làm bài / thi đấu trong màn hình Lịch sử. */
public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder> {

    private final List<QuizAttempt> attempts = new ArrayList<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
    private QuizThemeCatalog.QuizTheme activeTheme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);

    public void setActiveTheme(QuizThemeCatalog.QuizTheme theme) {
        this.activeTheme = theme != null ? theme : QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
        notifyDataSetChanged();
    }

    public void setAttempts(List<QuizAttempt> items) {
        attempts.clear();
        if (items != null) {
            attempts.addAll(items);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_history_attempt, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        QuizAttempt attempt = attempts.get(position);
        String mode = attempt.getMode() == null ? "SOLO" : attempt.getMode();
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        if (holder.itemView instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) holder.itemView;
            if (atmo) {
                ThemeBinder.styleGlassCard(card, activeTheme);
            } else {
                card.setCardBackgroundColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.surface_card_soft));
                card.setStrokeColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.surface_card_stroke));
            }
        }
        android.content.Context ctx = holder.itemView.getContext();
        holder.tvTitle.setTextColor(atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(ctx, R.color.ink_primary));
        holder.tvDate.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_muted));
        if (holder.tvScoreLabel != null) {
            holder.tvScoreLabel.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_muted));
        }
        if (holder.tvAccuracyLabel != null) {
            holder.tvAccuracyLabel.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_muted));
        }
        holder.tvFeedback.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_secondary));
        if (atmo) {
            ThemeBinder.applyBackgroundPreservingPadding(
                    holder.tvFeedback, ThemeBinder.createThemedPillDrawable(ctx, activeTheme, 14f));
        } else {
            ThemeBinder.applyBackgroundPreservingPadding(
                    holder.tvFeedback, ContextCompat.getDrawable(ctx, R.drawable.bg_pill_input));
        }

        if ("ARENA".equalsIgnoreCase(mode)) {
            holder.tvModeBadge.setText("Đấu trường");
            holder.tvModeBadge.setBackgroundResource(R.drawable.bg_pill_dark_overlay);
            holder.tvModeBadge.setTextColor(0xFFFFFFFF);
        } else if ("OFFLINE".equalsIgnoreCase(mode)) {
            holder.tvModeBadge.setText("Offline");
            holder.tvModeBadge.setBackgroundResource(R.drawable.bg_pill_green);
            holder.tvModeBadge.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_success_text));
        } else {
            holder.tvModeBadge.setText("Tự luyện");
            holder.tvModeBadge.setBackgroundResource(R.drawable.bg_pill_coral);
            holder.tvModeBadge.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.brand_coral));
        }

        holder.tvDate.setText(dateFormat.format(new Date(attempt.getCompletedAt())));
        holder.tvTitle.setText(attempt.getQuizTitle() == null || attempt.getQuizTitle().isEmpty()
                ? "Bài quiz"
                : attempt.getQuizTitle());

        String formattedScore = NumberFormat.getNumberInstance(Locale.US).format(attempt.getScore());
        if ("ARENA".equalsIgnoreCase(mode)) {
            holder.tvScore.setText("+" + formattedScore + " XP");
            holder.tvScore.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.brand_coral));
        } else {
            holder.tvScore.setText(formattedScore + " đ (không XP)");
            holder.tvScore.setTextColor(atmo
                    ? activeTheme.textSecondaryColor
                    : ContextCompat.getColor(ctx, R.color.ink_secondary));
        }

        int total = Math.max(0, attempt.getTotalQuestions());
        int correct = Math.max(0, attempt.getCorrectCount());
        int percent = total > 0 ? Math.round(100f * correct / total) : 0;
        holder.tvAccuracy.setText(correct + "/" + total + " câu (" + percent + "%)");

        String feedback = attempt.getAiFeedback();
        if (feedback != null && !feedback.trim().isEmpty()) {
            holder.tvFeedback.setText(feedback.trim());
            holder.tvFeedback.setVisibility(View.VISIBLE);
        } else {
            holder.tvFeedback.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return attempts.size();
    }

    static class HistoryViewHolder extends RecyclerView.ViewHolder {
        final TextView tvModeBadge;
        final TextView tvDate;
        final TextView tvTitle;
        final TextView tvScoreLabel;
        final TextView tvScore;
        final TextView tvAccuracyLabel;
        final TextView tvAccuracy;
        final TextView tvFeedback;

        HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvModeBadge = itemView.findViewById(R.id.tvAttemptModeBadge);
            tvDate = itemView.findViewById(R.id.tvAttemptDate);
            tvTitle = itemView.findViewById(R.id.tvAttemptTitle);
            tvScoreLabel = itemView.findViewById(R.id.tvAttemptScoreLabel);
            tvScore = itemView.findViewById(R.id.tvAttemptScore);
            tvAccuracyLabel = itemView.findViewById(R.id.tvAttemptAccuracyLabel);
            tvAccuracy = itemView.findViewById(R.id.tvAttemptAccuracy);
            tvFeedback = itemView.findViewById(R.id.tvAttemptFeedback);
        }
    }
}
