package com.nt118.quizarena.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.nt118.quizarena.R;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class QuizSetAdapter extends RecyclerView.Adapter<QuizSetAdapter.ViewHolder> {

    public interface OnQuizClickListener {
        void onQuizSelected(QuizSet quizSet);
    }

    public interface OnQuizDeleteListener {
        void onQuizDeleteRequested(QuizSet quizSet);
    }

    private final List<QuizSet> items = new ArrayList<>();
    private final Set<String> offlineQuizIds = new HashSet<>();
    private final OnQuizClickListener listener;
    private final OnQuizDeleteListener deleteListener;
    private String currentUserUid = "";
    private boolean offlineTabMode = false;

    public QuizSetAdapter(OnQuizClickListener listener) {
        this(listener, null);
    }

    public QuizSetAdapter(OnQuizClickListener listener, OnQuizDeleteListener deleteListener) {
        this.listener = listener;
        this.deleteListener = deleteListener;
    }

    public void updateState(Set<String> offlineIds, String currentUserUid, boolean offlineTabMode) {
        this.offlineQuizIds.clear();
        if (offlineIds != null) {
            this.offlineQuizIds.addAll(offlineIds);
        }
        this.currentUserUid = currentUserUid != null ? currentUserUid : "";
        this.offlineTabMode = offlineTabMode;
    }

    public void submitList(List<QuizSet> newList) {
        items.clear();
        if (newList != null) {
            items.addAll(newList);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_quiz_set, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        QuizSet quiz = items.get(position);
        holder.tvTitle.setText(quiz.getTitle() != null ? quiz.getTitle() : "Bộ đề QuizArena");

        String generatedBy = quiz.getGeneratedBy() != null ? quiz.getGeneratedBy().toLowerCase(Locale.US) : "";
        if (generatedBy.contains("gemini")) {
            holder.tvCategory.setText("✨ Gemini AI");
        } else if (quiz.getId() != null && quiz.getId().startsWith("seed_")) {
            holder.tvCategory.setText("🎓 Mẫu NT118");
        } else {
            holder.tvCategory.setText("📚 Chuyên ngành");
        }

        String diff = quiz.getDifficulty() != null ? quiz.getDifficulty().toLowerCase(Locale.US) : "medium";
        if ("easy".equals(diff)) {
            holder.tvDifficulty.setText("Dễ");
            holder.tvDifficulty.setBackgroundResource(R.drawable.bg_pill_green);
            holder.tvDifficulty.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_success_text));
        } else if ("hard".equals(diff)) {
            holder.tvDifficulty.setText("Khó");
            holder.tvDifficulty.setBackgroundResource(R.drawable.bg_pill_red);
            holder.tvDifficulty.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_danger_text));
        } else {
            holder.tvDifficulty.setText("Trung bình");
            holder.tvDifficulty.setBackgroundResource(R.drawable.bg_pill_amber);
            holder.tvDifficulty.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_amber_text));
        }

        holder.tvVisibilityBadge.setVisibility(quiz.isPublicQuiz() ? View.GONE : View.VISIBLE);

        List<Question> questions = quiz.getQuestions();
        int count = questions != null ? questions.size() : 0;
        int secPerQ = (questions != null && !questions.isEmpty() && questions.get(0) != null)
                ? questions.get(0).getTimeLimitSec() : 15;
        holder.tvQuestionMeta.setText("⏱ " + count + " câu • " + secPerQ + "s/câu");

        boolean isSavedOffline = quiz.getId() != null && offlineQuizIds.contains(quiz.getId());
        holder.tvOfflineBadge.setVisibility(isSavedOffline ? View.VISIBLE : View.GONE);

        String creator = quiz.getCreatorName() != null && !quiz.getCreatorName().isEmpty()
                ? quiz.getCreatorName() : "QuizArena AI";
        holder.tvCreator.setText("👤 " + creator);

        boolean isOwner = !currentUserUid.isEmpty()
                && quiz.getCreatorUid() != null
                && currentUserUid.equals(quiz.getCreatorUid());
        boolean canDelete = deleteListener != null && (offlineTabMode || isOwner);
        if (canDelete) {
            holder.btnDelete.setVisibility(View.VISIBLE);
            holder.btnDelete.setText(offlineTabMode ? "🗑 Gỡ" : "🗑 Xóa");
            holder.btnDelete.setOnClickListener(v -> deleteListener.onQuizDeleteRequested(quiz));
        } else {
            holder.btnDelete.setVisibility(View.GONE);
            holder.btnDelete.setOnClickListener(null);
        }

        View.OnClickListener click = v -> {
            if (listener != null) listener.onQuizSelected(quiz);
        };
        holder.itemView.setOnClickListener(click);
        holder.btnPlayNow.setOnClickListener(click);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvCategory;
        final TextView tvDifficulty;
        final TextView tvVisibilityBadge;
        final TextView tvTitle;
        final TextView tvQuestionMeta;
        final TextView tvOfflineBadge;
        final TextView tvCreator;
        final MaterialButton btnDelete;
        final MaterialButton btnPlayNow;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCategory = itemView.findViewById(R.id.tvItemCategory);
            tvDifficulty = itemView.findViewById(R.id.tvItemDifficulty);
            tvVisibilityBadge = itemView.findViewById(R.id.tvItemVisibilityBadge);
            tvTitle = itemView.findViewById(R.id.tvItemQuizTitle);
            tvQuestionMeta = itemView.findViewById(R.id.tvItemQuestionMeta);
            tvOfflineBadge = itemView.findViewById(R.id.tvItemOfflineBadge);
            tvCreator = itemView.findViewById(R.id.tvItemCreator);
            btnDelete = itemView.findViewById(R.id.btnItemDelete);
            btnPlayNow = itemView.findViewById(R.id.btnItemPlayNow);
        }
    }
}
