package com.nt118.quizarena.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.util.ArrayList;
import java.util.List;

public class QuestionPreviewAdapter extends RecyclerView.Adapter<QuestionPreviewAdapter.ViewHolder> {

    public interface OnQuestionRemoveListener {
        void onQuestionRemoved(int position, Question question);
    }

    public interface OnQuestionEditListener {
        void onQuestionEditRequested(int position, Question question);
    }

    private final List<Question> questions = new ArrayList<>();
    private final boolean showFullAnswers;
    private OnQuestionRemoveListener removeListener;
    private OnQuestionEditListener editListener;
    private QuizThemeCatalog.QuizTheme activeTheme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);

    public void setActiveTheme(QuizThemeCatalog.QuizTheme theme) {
        this.activeTheme = theme != null ? theme : QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
        notifyDataSetChanged();
    }

    public QuestionPreviewAdapter(boolean showFullAnswers) {
        this.showFullAnswers = showFullAnswers;
    }

    public void setOnQuestionRemoveListener(OnQuestionRemoveListener removeListener) {
        this.removeListener = removeListener;
        notifyDataSetChanged();
    }

    public void setOnQuestionEditListener(OnQuestionEditListener editListener) {
        this.editListener = editListener;
        notifyDataSetChanged();
    }

    public void submitList(List<Question> list) {
        questions.clear();
        if (list != null) {
            questions.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_question_preview, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Question q = questions.get(position);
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
        holder.tvQuestion.setTextColor(atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(ctx, R.color.ink_primary));
        holder.tvOptions.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_secondary));
        holder.tvExplanation.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_secondary));
        holder.btnEdit.setTextColor(atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(ctx, R.color.ink_primary));
        if (atmo) {
            ThemeBinder.applyBackgroundPreservingPadding(
                    holder.tvExplanation, ThemeBinder.createThemedPillDrawable(ctx, activeTheme, 12f));
            ThemeBinder.applyBackgroundPreservingPadding(
                    holder.btnEdit, ThemeBinder.createThemedPillDrawable(ctx, activeTheme, 12f));
        } else {
            ThemeBinder.applyBackgroundPreservingPadding(
                    holder.tvExplanation, ContextCompat.getDrawable(ctx, R.drawable.bg_pill_input));
            ThemeBinder.applyBackgroundPreservingPadding(
                    holder.btnEdit, ContextCompat.getDrawable(ctx, R.drawable.bg_pill_input));
        }

        String typeTag = q.isTrueFalse() ? " · Đúng/Sai" : (q.isOrdering() ? " · Sắp xếp" : "");
        holder.tvIndex.setText("Câu " + (position + 1) + typeTag);
        holder.tvQuestion.setText(q.getQuestionText());

        if (showFullAnswers) {
            holder.tvAnswerBadge.setVisibility(View.VISIBLE);
            holder.tvAnswerBadge.setBackgroundResource(R.drawable.bg_pill_green);
            holder.tvAnswerBadge.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_success_text));

            StringBuilder opts = new StringBuilder();
            List<String> list = q.getOptions();
            if (q.isTrueFalse()) {
                holder.tvAnswerBadge.setText("Đáp án: " + (q.isTrueFalseStatementCorrect() ? "Đúng" : "Sai"));
                opts.append("Vuốt phải: Đúng  ·  Vuốt trái: Sai");
            } else if (q.isOrdering()) {
                int stepCount = list != null ? list.size() : 0;
                holder.tvAnswerBadge.setText("Thứ tự chuẩn (" + stepCount + " bước)");
                if (list != null) {
                    for (int i = 0; i < list.size(); i++) {
                        opts.append(i + 1).append(". ").append(list.get(i));
                        if (i < list.size() - 1) opts.append("\n");
                    }
                }
            } else {
                char correctChar = (char) ('A' + Math.max(0, Math.min(3, q.getCorrectOption())));
                holder.tvAnswerBadge.setText("Đáp án: " + correctChar);
                if (list != null) {
                    for (int i = 0; i < list.size(); i++) {
                        opts.append((char) ('A' + i)).append(". ").append(list.get(i));
                        if (i < list.size() - 1) opts.append("\n");
                    }
                }
            }
            holder.tvOptions.setVisibility(View.VISIBLE);
            holder.tvOptions.setText(opts.toString());

            if (q.getExplanation() != null && !q.getExplanation().isEmpty()) {
                holder.tvExplanation.setVisibility(View.VISIBLE);
                holder.tvExplanation.setText("Giải thích: " + q.getExplanation());
            } else {
                holder.tvExplanation.setVisibility(View.GONE);
            }
        } else {
            holder.tvAnswerBadge.setVisibility(View.VISIBLE);
            if (atmo) {
                ThemeBinder.applyBackgroundPreservingPadding(
                        holder.tvAnswerBadge, ThemeBinder.createThemedPillDrawable(ctx, activeTheme, 12f));
                holder.tvAnswerBadge.setTextColor(activeTheme.textSecondaryColor);
            } else {
                ThemeBinder.applyBackgroundPreservingPadding(
                        holder.tvAnswerBadge, ContextCompat.getDrawable(ctx, R.drawable.bg_pill_input));
                holder.tvAnswerBadge.setTextColor(ContextCompat.getColor(ctx, R.color.ink_secondary));
            }
            String modeSuffix = q.isTrueFalse() ? "Vuốt Đ/S · " : (q.isOrdering() ? "Kéo thả · " : "");
            holder.tvAnswerBadge.setText(modeSuffix + q.getTimeLimitSec() + "s");
            holder.tvOptions.setVisibility(View.GONE);
            holder.tvExplanation.setVisibility(View.GONE);
        }

        if (editListener != null) {
            holder.btnEdit.setVisibility(View.VISIBLE);
            holder.btnEdit.setOnClickListener(v -> {
                int adapterPos = holder.getBindingAdapterPosition();
                if (adapterPos != RecyclerView.NO_POSITION && adapterPos < questions.size()) {
                    editListener.onQuestionEditRequested(adapterPos, questions.get(adapterPos));
                }
            });
        } else {
            holder.btnEdit.setVisibility(View.GONE);
            holder.btnEdit.setOnClickListener(null);
        }

        if (removeListener != null) {
            holder.btnRemove.setVisibility(View.VISIBLE);
            holder.btnRemove.setOnClickListener(v -> {
                int adapterPos = holder.getBindingAdapterPosition();
                if (adapterPos != RecyclerView.NO_POSITION && adapterPos < questions.size()) {
                    removeListener.onQuestionRemoved(adapterPos, questions.get(adapterPos));
                }
            });
        } else {
            holder.btnRemove.setVisibility(View.GONE);
            holder.btnRemove.setOnClickListener(null);
        }
    }

    @Override
    public int getItemCount() {
        return questions.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvIndex;
        final TextView tvAnswerBadge;
        final TextView btnEdit;
        final TextView btnRemove;
        final TextView tvQuestion;
        final TextView tvOptions;
        final TextView tvExplanation;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvIndex = itemView.findViewById(R.id.tvPreviewIndex);
            tvAnswerBadge = itemView.findViewById(R.id.tvPreviewAnswerBadge);
            btnEdit = itemView.findViewById(R.id.btnPreviewEditQuestion);
            btnRemove = itemView.findViewById(R.id.btnPreviewRemoveQuestion);
            tvQuestion = itemView.findViewById(R.id.tvPreviewQuestionText);
            tvOptions = itemView.findViewById(R.id.tvPreviewOptions);
            tvExplanation = itemView.findViewById(R.id.tvPreviewExplanation);
        }
    }
}
