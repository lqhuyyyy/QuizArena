package com.nt118.quizarena.adapter;

import android.content.Context;
import android.view.LayoutInflater;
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
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Adapter hiển thị lưới 2 cột nền sáng mềm chuẩn phong cách VID_THAM_KHAO.mp4.
 */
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
        Context ctx = holder.itemView.getContext();

        holder.tvTitle.setText(quiz.getTitle() != null ? quiz.getTitle() : "Bộ đề Quiz Arena");

        List<Question> questions = quiz.getQuestions();
        int count = questions != null ? questions.size() : 0;
        int secPerQ = (questions != null && !questions.isEmpty() && questions.get(0) != null)
                ? questions.get(0).getTimeLimitSec() : 15;

        String diff = quiz.getDifficulty() != null ? quiz.getDifficulty().toLowerCase(Locale.US) : "medium";
        String diffLabel = "easy".equals(diff) ? "Dễ" : ("hard".equals(diff) ? "Khó" : "Trung bình");
        boolean isSavedOffline = quiz.getId() != null && offlineQuizIds.contains(quiz.getId());
        String generatedBy = quiz.getGeneratedBy() != null ? quiz.getGeneratedBy().toLowerCase(Locale.US) : "";

        // Phối màu huy hiệu tròn trực quan theo nguồn/độ khó
        if (isSavedOffline) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.arena_success_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_category_offline);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.arena_success));
            holder.tvOverlayBadge.setText("✓ SQLite • " + diffLabel);
        } else if (generatedBy.contains("gemini")) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.brand_coral_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_nav_ai);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.brand_coral));
            holder.tvOverlayBadge.setText("AI • " + diffLabel);
        } else if ("hard".equals(diff)) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.arena_amber_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_nav_arena);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.arena_accent));
            holder.tvOverlayBadge.setText("🔥 " + diffLabel);
        } else {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.arena_primary_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_nav_arena);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.arena_primary));
            holder.tvOverlayBadge.setText(diffLabel);
        }

        String creator = quiz.getCreatorName() != null && !quiz.getCreatorName().isEmpty()
                ? quiz.getCreatorName() : "Quiz Arena AI";
        holder.tvSubtitle.setText(quiz.isPublicQuiz() ? creator : "🔒 Riêng tư • " + creator);
        holder.tvMetaStat.setText(count + " câu · " + secPerQ + "s");

        boolean isOwner = !currentUserUid.isEmpty()
                && quiz.getCreatorUid() != null
                && currentUserUid.equals(quiz.getCreatorUid());
        boolean canDelete = deleteListener != null && (offlineTabMode || isOwner);
        if (canDelete) {
            holder.btnDelete.setVisibility(View.VISIBLE);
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
        final MaterialCardView cardMedallion;
        final ImageView ivMedallionIcon;
        final TextView tvOverlayBadge;
        final ImageButton btnDelete;
        final TextView tvTitle;
        final TextView tvSubtitle;
        final TextView tvMetaStat;
        final ImageButton btnPlayNow;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            cardMedallion = itemView.findViewById(R.id.cardQuizMedallion);
            ivMedallionIcon = itemView.findViewById(R.id.ivItemMedallionIcon);
            tvOverlayBadge = itemView.findViewById(R.id.tvItemOverlayBadge);
            btnDelete = itemView.findViewById(R.id.btnItemDelete);
            tvTitle = itemView.findViewById(R.id.tvItemQuizTitle);
            tvSubtitle = itemView.findViewById(R.id.tvItemSubtitle);
            tvMetaStat = itemView.findViewById(R.id.tvItemMetaStat);
            btnPlayNow = itemView.findViewById(R.id.btnItemPlayNow);
        }
    }
}
