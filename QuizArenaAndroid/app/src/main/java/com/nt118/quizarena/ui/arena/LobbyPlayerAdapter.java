package com.nt118.quizarena.ui.arena;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nt118.quizarena.R;
import com.nt118.quizarena.model.RoomPlayer;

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

        holder.tvInitial.setText(name.substring(0, 1).toUpperCase(Locale.getDefault()));
        holder.tvName.setText(isCurrentUser ? name + " (Bạn)" : name);
        holder.tvRole.setText(player.isHost() ? "Điều phối phòng đấu" : "Thành viên tham gia");
        holder.tvHostBadge.setVisibility(player.isHost() ? View.VISIBLE : View.GONE);
        holder.tvStatus.setText(player.isDisconnected() ? "Đang kết nối lại" : "Sẵn sàng");
        holder.tvStatus.setBackgroundResource(player.isDisconnected()
                ? R.drawable.bg_pill_input : R.drawable.bg_pill_green);
        holder.tvStatus.setTextColor(androidx.core.content.ContextCompat.getColor(holder.itemView.getContext(),
                player.isDisconnected() ? R.color.ink_secondary : R.color.arena_success_text));
    }

    @Override
    public int getItemCount() {
        return players.size();
    }

    static class PlayerViewHolder extends RecyclerView.ViewHolder {
        final TextView tvInitial;
        final TextView tvName;
        final TextView tvRole;
        final TextView tvHostBadge;
        final TextView tvStatus;

        PlayerViewHolder(@NonNull View itemView) {
            super(itemView);
            tvInitial = itemView.findViewById(R.id.tvPlayerInitial);
            tvName = itemView.findViewById(R.id.tvPlayerName);
            tvRole = itemView.findViewById(R.id.tvPlayerRole);
            tvHostBadge = itemView.findViewById(R.id.tvHostBadge);
            tvStatus = itemView.findViewById(R.id.tvPlayerStatus);
        }
    }
}
