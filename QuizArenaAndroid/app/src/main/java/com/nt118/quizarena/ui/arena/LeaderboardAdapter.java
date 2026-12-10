package com.nt118.quizarena.ui.arena;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Adapter dùng chung cho bảng xếp hạng trong trận đấu và bảng vinh danh kết quả. */
public class LeaderboardAdapter extends RecyclerView.Adapter<LeaderboardAdapter.LeaderboardViewHolder> {

    public static class Entry {
        public final int rank;
        public final String userId;
        public final String displayName;
        public final int score;
        public final int correctCount;

        public Entry(int rank, String userId, String displayName, int score, int correctCount) {
            this.rank = rank;
            this.userId = userId;
            this.displayName = displayName;
            this.score = score;
            this.correctCount = correctCount;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private String currentUserId = "";
    private int totalQuestions = 0;

    public void setLeaderboard(JSONArray leaderboardArray, String currentUserId, int totalQuestions) {
        this.currentUserId = currentUserId == null ? "" : currentUserId;
        this.totalQuestions = Math.max(0, totalQuestions);
        entries.clear();

        if (leaderboardArray != null) {
            for (int i = 0; i < leaderboardArray.length(); i++) {
                JSONObject obj = leaderboardArray.optJSONObject(i);
                if (obj == null) continue;
                entries.add(new Entry(
                        obj.optInt("rank", i + 1),
                        obj.optString("userId", ""),
                        obj.optString("displayName", "Người chơi"),
                        obj.optInt("score", 0),
                        obj.optInt("correctCount", 0)
                ));
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public LeaderboardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_leaderboard, parent, false);
        return new LeaderboardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LeaderboardViewHolder holder, int position) {
        Entry entry = entries.get(position);
        boolean isCurrentUser = !currentUserId.isEmpty() && currentUserId.equals(entry.userId);

        holder.tvRank.setText(String.valueOf(entry.rank));
        int badgeColor;
        if (entry.rank == 1) {
            badgeColor = ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_accent);
        } else if (entry.rank == 2) {
            badgeColor = ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_secondary);
        } else if (entry.rank == 3) {
            badgeColor = ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_primary);
        } else {
            badgeColor = ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_text_secondary);
        }
        holder.tvRank.setBackgroundTintList(ColorStateList.valueOf(badgeColor));

        holder.tvName.setText(isCurrentUser ? entry.displayName + " (Bạn)" : entry.displayName);
        String meta = totalQuestions > 0
                ? entry.correctCount + "/" + totalQuestions + " câu đúng"
                : entry.correctCount + " câu đúng";
        holder.tvMeta.setText(meta);

        String formattedScore = NumberFormat.getNumberInstance(Locale.US).format(entry.score);
        holder.tvScore.setText(formattedScore + " đ");

        int strokeColor = isCurrentUser
                ? ContextCompat.getColor(holder.itemView.getContext(), R.color.arena_primary)
                : ContextCompat.getColor(holder.itemView.getContext(), R.color.google_btn_stroke);
        holder.card.setStrokeColor(strokeColor);
        holder.card.setStrokeWidth(isCurrentUser ? 4 : 2);
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    static class LeaderboardViewHolder extends RecyclerView.ViewHolder {
        final MaterialCardView card;
        final TextView tvRank;
        final TextView tvName;
        final TextView tvMeta;
        final TextView tvScore;

        LeaderboardViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.cardLeaderboardItem);
            tvRank = itemView.findViewById(R.id.tvRankBadge);
            tvName = itemView.findViewById(R.id.tvLeaderboardName);
            tvMeta = itemView.findViewById(R.id.tvLeaderboardMeta);
            tvScore = itemView.findViewById(R.id.tvLeaderboardScore);
        }
    }
}
