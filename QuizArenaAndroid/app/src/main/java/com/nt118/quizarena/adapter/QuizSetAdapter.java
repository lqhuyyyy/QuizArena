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

import android.content.res.ColorStateList;
import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Adapter hiển thị lưới 2 cột Editorial Bento (UI/UX Pro Max):
 * - Căn trái editorial, viền hairline 1dp, squircle vector icon theo nguồn, tag độ khó tinh gọn không emoji.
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
    private QuizThemeCatalog.QuizTheme activeTheme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);

    public void setActiveTheme(QuizThemeCatalog.QuizTheme theme) {
        this.activeTheme = theme != null ? theme : QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
        notifyDataSetChanged();
    }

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

    public void appendItems(List<QuizSet> extraItems) {
        if (extraItems == null || extraItems.isEmpty()) return;
        int start = items.size();
        items.addAll(extraItems);
        notifyItemRangeInserted(start, extraItems.size());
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
        boolean atmo = activeTheme != null && activeTheme.atmospheric;

        if (holder.itemView instanceof MaterialCardView) {
            MaterialCardView rootCard = (MaterialCardView) holder.itemView;
            rootCard.setCardBackgroundColor(atmo
                    ? activeTheme.cardSurfaceColor
                    : ContextCompat.getColor(ctx, R.color.surface_card_soft));
            rootCard.setStrokeColor(atmo
                    ? activeTheme.cardStrokeColor
                    : ContextCompat.getColor(ctx, R.color.surface_card_stroke));
        }
        holder.tvTitle.setTextColor(atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(ctx, R.color.ink_primary));
        holder.tvSubtitle.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_muted));
        holder.tvMetaStat.setTextColor(atmo ? activeTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_secondary));
        holder.btnPlayNow.setBackgroundTintList(atmo ? ColorStateList.valueOf(activeTheme.pillSurfaceColor) : null);
        holder.btnPlayNow.setImageTintList(ColorStateList.valueOf(atmo
                ? activeTheme.textPrimaryColor : ContextCompat.getColor(ctx, R.color.ink_primary)));

        holder.tvTitle.setText(quiz.getTitle() != null ? quiz.getTitle() : "Bộ đề Quiz Arena");

        List<Question> questions = quiz.getQuestions();
        int count = questions != null ? questions.size() : 0;
        int secPerQ = (questions != null && !questions.isEmpty() && questions.get(0) != null)
                ? questions.get(0).getTimeLimitSec() : 15;

        String diff = quiz.getDifficulty() != null ? quiz.getDifficulty().toLowerCase(Locale.US) : "medium";
        boolean isSavedOffline = quiz.getId() != null && offlineQuizIds.contains(quiz.getId());
        String generatedBy = quiz.getGeneratedBy() != null ? quiz.getGeneratedBy().toLowerCase(Locale.US) : "";

        boolean pureTrueFalse = quiz.hasTrueFalseQuestions()
                && !quiz.hasOrderingQuestions() && quiz.countMcqQuestions() == 0;
        boolean pureOrdering = quiz.hasOrderingQuestions()
                && !quiz.hasTrueFalseQuestions() && quiz.countMcqQuestions() == 0;
        boolean mixedInteractive = (quiz.hasTrueFalseQuestions() || quiz.hasOrderingQuestions())
                && !(pureTrueFalse || pureOrdering);

        // Squircle vector icon theo nguồn & định dạng bộ đề (không dùng emoji)
        if (isSavedOffline) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.arena_success_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_category_offline);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.arena_success));
        } else if (pureOrdering) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.arena_primary_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_drag_order);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.arena_primary));
        } else if (pureTrueFalse) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.brand_coral_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_swipe_cards);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.brand_coral));
        } else if (generatedBy.contains("ai") || generatedBy.contains("gemini")) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.brand_coral_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_nav_ai);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.brand_coral));
        } else if ("hard".equals(diff)) {
            holder.cardMedallion.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.arena_amber_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_flame);
            holder.ivMedallionIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.arena_amber_text));
        } else {
            holder.cardMedallion.setCardBackgroundColor(atmo
                    ? activeTheme.pillSurfaceColor
                    : ContextCompat.getColor(ctx, R.color.surface_input_soft));
            holder.ivMedallionIcon.setImageResource(R.drawable.ic_book_open);
            holder.ivMedallionIcon.setColorFilter(atmo
                    ? activeTheme.textPrimaryColor
                    : ContextCompat.getColor(ctx, R.color.ink_primary));
        }

        // Tag độ khó mềm tinh gọn, tương phản chuẩn WCAG AA
        if ("easy".equals(diff)) {
            holder.tvOverlayBadge.setText("Dễ");
            holder.tvOverlayBadge.setBackgroundResource(R.drawable.bg_pill_green);
            holder.tvOverlayBadge.setTextColor(ContextCompat.getColor(ctx, R.color.arena_success_text));
        } else if ("hard".equals(diff)) {
            holder.tvOverlayBadge.setText("Khó");
            holder.tvOverlayBadge.setBackgroundResource(R.drawable.bg_pill_red);
            holder.tvOverlayBadge.setTextColor(ContextCompat.getColor(ctx, R.color.arena_danger_text));
        } else {
            holder.tvOverlayBadge.setText("Trung bình");
            holder.tvOverlayBadge.setBackgroundResource(R.drawable.bg_pill_amber);
            holder.tvOverlayBadge.setTextColor(ContextCompat.getColor(ctx, R.color.arena_amber_text));
        }

        String cat = (quiz.getCategory() != null && !quiz.getCategory().trim().isEmpty())
                ? quiz.getCategory().trim() : null;
        String creator = quiz.getCreatorName() != null && !quiz.getCreatorName().isEmpty()
                ? quiz.getCreatorName() : "Quiz Arena";
        if (isSavedOffline) {
            holder.tvSubtitle.setText(cat != null ? ("Đã lưu · " + cat) : ("Đã lưu · " + creator));
        } else if (!quiz.isPublicQuiz()) {
            holder.tvSubtitle.setText("Riêng tư · " + (cat != null ? cat : creator));
        } else {
            holder.tvSubtitle.setText(cat != null ? ("Online · " + cat) : ("Online · " + creator));
        }
        if (pureTrueFalse) {
            holder.tvMetaStat.setText(count + " câu · Đúng/Sai");
        } else if (pureOrdering) {
            holder.tvMetaStat.setText(count + " câu · Sắp xếp");
        } else if (mixedInteractive) {
            holder.tvMetaStat.setText(count + " câu · Đa dạng");
        } else {
            holder.tvMetaStat.setText(count + " câu · " + secPerQ + "s");
        }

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
