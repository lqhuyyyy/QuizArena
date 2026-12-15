package com.nt118.quizarena.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nt118.quizarena.R;
import com.nt118.quizarena.model.Question;

import java.util.ArrayList;
import java.util.List;

public class QuestionPreviewAdapter extends RecyclerView.Adapter<QuestionPreviewAdapter.ViewHolder> {

    public interface OnQuestionRemoveListener {
        void onQuestionRemoved(int position, Question question);
    }

    private final List<Question> questions = new ArrayList<>();
    private final boolean showFullAnswers;
    private OnQuestionRemoveListener removeListener;

    public QuestionPreviewAdapter(boolean showFullAnswers) {
        this.showFullAnswers = showFullAnswers;
    }

    public void setOnQuestionRemoveListener(OnQuestionRemoveListener removeListener) {
        this.removeListener = removeListener;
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
        holder.tvIndex.setText("Câu " + (position + 1));
        holder.tvQuestion.setText(q.getQuestionText());

        if (showFullAnswers) {
            char correctChar = (char) ('A' + Math.max(0, Math.min(3, q.getCorrectOption())));
            holder.tvAnswerBadge.setVisibility(View.VISIBLE);
            holder.tvAnswerBadge.setBackgroundResource(R.drawable.bg_pill_green);
            holder.tvAnswerBadge.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_success_text));
            holder.tvAnswerBadge.setText("✓ Đáp án: " + correctChar);

            StringBuilder opts = new StringBuilder();
            List<String> list = q.getOptions();
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    opts.append((char) ('A' + i)).append(". ").append(list.get(i));
                    if (i < list.size() - 1) opts.append("\n");
                }
            }
            holder.tvOptions.setVisibility(View.VISIBLE);
            holder.tvOptions.setText(opts.toString());

            if (q.getExplanation() != null && !q.getExplanation().isEmpty()) {
                holder.tvExplanation.setVisibility(View.VISIBLE);
                holder.tvExplanation.setText("💡 GIẢI THÍCH GEMINI AI: " + q.getExplanation());
            } else {
                holder.tvExplanation.setVisibility(View.GONE);
            }
        } else {
            holder.tvAnswerBadge.setVisibility(View.VISIBLE);
            holder.tvAnswerBadge.setBackgroundResource(R.drawable.bg_pill_input);
            holder.tvAnswerBadge.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.ink_secondary));
            holder.tvAnswerBadge.setText("⏱ " + q.getTimeLimitSec() + " giây");
            holder.tvOptions.setVisibility(View.GONE);
            holder.tvExplanation.setVisibility(View.GONE);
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
        final TextView btnRemove;
        final TextView tvQuestion;
        final TextView tvOptions;
        final TextView tvExplanation;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvIndex = itemView.findViewById(R.id.tvPreviewIndex);
            tvAnswerBadge = itemView.findViewById(R.id.tvPreviewAnswerBadge);
            btnRemove = itemView.findViewById(R.id.btnPreviewRemoveQuestion);
            tvQuestion = itemView.findViewById(R.id.tvPreviewQuestionText);
            tvOptions = itemView.findViewById(R.id.tvPreviewOptions);
            tvExplanation = itemView.findViewById(R.id.tvPreviewExplanation);
        }
    }
}
