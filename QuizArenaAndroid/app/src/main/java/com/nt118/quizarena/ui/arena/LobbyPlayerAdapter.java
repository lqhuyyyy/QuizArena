package com.nt118.quizarena.ui.arena;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.model.RoomPlayer;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.AvatarHelper;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Adapter hiển thị danh sách người chơi trong phòng chờ PIN 6 số. */
public class LobbyPlayerAdapter extends RecyclerView.Adapter<LobbyPlayerAdapter.PlayerViewHolder> {

    private final List<RoomPlayer> players = new ArrayList<>();
    private String currentUserId = "";

    public void setPlayers(List<RoomPlayer> newPlayers, String currentUserId) {
        this.currentUserId = currentUserId == null ? "" : currentUserId;
        players.clear();
        if (newPlayers != null) {
            players.addAll(newPlayers);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PlayerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_lobby_player, parent, false);
        return new PlayerViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PlayerViewHolder holder, int position) {
        RoomPlayer player = players.get(position);
        String name = player.getDisplayName() == null || player.getDisplayName().trim().isEmpty()
                ? "Người chơi"
                : player.getDisplayName().trim();
        boolean isCurrentUser = !currentUserId.isEmpty() && currentUserId.equals(player.getUserId());
        SessionManager sm = new SessionManager(holder.itemView.getContext());
        QuizThemeCatalog.QuizTheme activeTheme = QuizThemeCatalog.resolve(sm.getGameThemeId(), sm.isDarkMode());
        if (holder.itemView instanceof MaterialCardView) {
            MaterialCardView rowCard = (MaterialCardView) holder.itemView;
            if (activeTheme.atmospheric) {
                ThemeBinder.styleGlassCard(rowCard, activeTheme);
                holder.tvName.setTextColor(activeTheme.textPrimaryColor);
                holder.tvRole.setTextColor(activeTheme.textSecondaryColor);
            } else {
                rowCard.setCardBackgroundColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.surface_card_soft));
                rowCard.setStrokeColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.surface_card_stroke));
                holder.tvName.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.ink_primary));
                holder.tvRole.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.ink_muted));
            }
        }
        String seed = player.getUserId() != null ? player.getUserId() : name;
        String avatarKey = isCurrentUser ? AvatarHelper.resolveStoredAvatarKey(holder.itemView.getContext()) : null;
        AvatarHelper.bindAvatar(holder.tvInitial, holder.ivPhoto, holder.cardAvatar, avatarKey, seed, sm.isDarkMode());
        holder.tvName.setText(isCurrentUser ? name + " (Bạn)" : name);
        holder.tvRole.setText(player.isHost() ? "Điều phối phòng đấu" : "Thành viên tham gia");
        holder.tvHostBadge.setVisibility(player.isHost() ? View.VISIBLE : View.GONE);
        holder.tvStatus.setText(player.isDisconnected() ? "Đang kết nối lại" : "Sẵn sàng");
        if (player.isDisconnected() && activeTheme.atmospheric) {
            ThemeBinder.applyBackgroundPreservingPadding(
                    holder.tvStatus, ThemeBinder.createThemedPillDrawable(holder.itemView.getContext(), activeTheme, 12f));
            holder.tvStatus.setTextColor(activeTheme.textSecondaryColor);
        } else {
            holder.tvStatus.setBackgroundResource(player.isDisconnected()
                    ? R.drawable.bg_pill_input : R.drawable.bg_pill_green);
            holder.tvStatus.setTextColor(androidx.core.content.ContextCompat.getColor(holder.itemView.getContext(),
                    player.isDisconnected() ? R.color.ink_secondary : R.color.arena_success_text));
        }
    }

    @Override
    public int getItemCount() {
        return players.size();
    }

    static class PlayerViewHolder extends RecyclerView.ViewHolder {
        final MaterialCardView cardAvatar;
        final TextView tvInitial;
        final ImageView ivPhoto;
        final TextView tvName;
        final TextView tvRole;
        final TextView tvHostBadge;
        final TextView tvStatus;

        PlayerViewHolder(@NonNull View itemView) {
            super(itemView);
            cardAvatar = itemView.findViewById(R.id.cardLobbyPlayerAvatar);
            tvInitial = itemView.findViewById(R.id.tvPlayerInitial);
            ivPhoto = itemView.findViewById(R.id.ivPlayerPhoto);
            tvName = itemView.findViewById(R.id.tvPlayerName);
            tvRole = itemView.findViewById(R.id.tvPlayerRole);
            tvHostBadge = itemView.findViewById(R.id.tvHostBadge);
            tvStatus = itemView.findViewById(R.id.tvPlayerStatus);
        }
    }
}
