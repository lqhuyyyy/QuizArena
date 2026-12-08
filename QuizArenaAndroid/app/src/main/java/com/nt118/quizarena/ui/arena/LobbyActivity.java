package com.nt118.quizarena.ui.arena;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.gson.Gson;
import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.RoomPlayer;
import com.nt118.quizarena.model.RoomState;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.network.ArenaSocketManager;
import com.nt118.quizarena.network.SocketEvents;
import com.nt118.quizarena.utils.SessionManager;

import org.json.JSONException;
import org.json.JSONObject;

import io.socket.client.Socket;

/** Phòng chờ và điều phối chuyển sang trận đấu khi server phát câu hỏi đầu tiên. */
public class LobbyActivity extends AppCompatActivity {

    private final Gson gson = new Gson();
    private TextView tvLobbyPin;
    private TextView tvLobbyPlayers;
    private MaterialButton btnStartMatch;
    private Socket socket;
    private String currentPin = "";
    private String currentUserId = "guest_uid";
    private boolean isTransitioningToMatch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lobby);

        tvLobbyPin = findViewById(R.id.tvLobbyPin);
        tvLobbyPlayers = findViewById(R.id.tvLobbyPlayers);
        btnStartMatch = findViewById(R.id.btnStartArenaMatch);
        btnStartMatch.setVisibility(View.GONE);

        String mode = getIntent().getStringExtra("EXTRA_MODE");
        String joinPin = getIntent().getStringExtra("EXTRA_ROOM_PIN");
        QuizSet quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        UserProfile user = new SessionManager(this).getCurrentUser();
        currentUserId = user != null && user.getUid() != null ? user.getUid() : "guest_uid";
        String displayName = user != null ? user.getDisplayName() : "Khách LDPlayer";

        ArenaSocketManager manager = ArenaSocketManager.getInstance();
        socket = manager.connect(this);
        manager.onMainThread(SocketEvents.ROOM_CREATED, args -> updateRoomUi(args));
        manager.onMainThread(SocketEvents.ROOM_UPDATED, args -> updateRoomUi(args));
        manager.onMainThread(SocketEvents.NEW_QUESTION, args -> enterMatchWithQuestion(args));
        manager.onMainThread(SocketEvents.ARENA_ERROR, args -> showSocketError(args));

        try {
            if ("JOIN".equals(mode) && joinPin != null) {
                JSONObject payload = new JSONObject();
                payload.put("roomPin", joinPin);
                payload.put("userId", currentUserId);
                payload.put("displayName", displayName);
                socket.emit(SocketEvents.JOIN_ROOM, payload);
            } else {
                JSONObject payload = new JSONObject(gson.toJson(quizSet));
                payload.put("quizSetId", quizSet.getId());
                payload.put("quizTitle", quizSet.getTitle());
                payload.put("userId", currentUserId);
                payload.put("displayName", displayName);
                socket.emit(SocketEvents.CREATE_ROOM, payload);
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Không tạo được dữ liệu phòng: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }

        btnStartMatch.setOnClickListener(v -> {
            if (currentPin.isEmpty()) {
                Toast.makeText(this, "Đang chờ server tạo phòng…", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                JSONObject request = new JSONObject();
                request.put("roomPin", currentPin);
                socket.emit(SocketEvents.START_MATCH, request);
                btnStartMatch.setEnabled(false);
                btnStartMatch.setText("Đang bắt đầu trận…");
            } catch (JSONException e) {
                Toast.makeText(this, "Không gửi được yêu cầu bắt đầu trận.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateRoomUi(Object... args) {
        if (args.length == 0 || args[0] == null) return;
        RoomState state = gson.fromJson(args[0].toString(), RoomState.class);
        if (state == null) return;

        currentPin = state.getRoomPin() == null ? "" : state.getRoomPin();
        tvLobbyPin.setText(currentPin.isEmpty() ? "------" : currentPin);

        StringBuilder summary = new StringBuilder("Đề thi: ")
                .append(state.getQuizTitle() == null ? "QuizArena" : state.getQuizTitle())
                .append("\nSố câu hỏi: ").append(state.getQuestionCount())
                .append("\n\nNgười chơi trong phòng:\n");

        boolean currentUserIsHost = false;
        if (state.getPlayers() != null) {
            for (RoomPlayer player : state.getPlayers()) {
                summary.append("• ").append(player.getDisplayName());
                if (player.isHost()) {
                    summary.append(" (Chủ phòng)");
                    if (currentUserId.equals(player.getUserId())) currentUserIsHost = true;
                }
                summary.append("\n");
            }
        }
        tvLobbyPlayers.setText(summary.toString());

        btnStartMatch.setVisibility(currentUserIsHost ? View.VISIBLE : View.GONE);
        btnStartMatch.setEnabled(currentUserIsHost && !currentPin.isEmpty() && "WAITING".equals(state.getStatus()));
        if (btnStartMatch.isEnabled()) btnStartMatch.setText("🚀 Bắt Đầu Trận Đấu");
    }

    private void enterMatchWithQuestion(Object... args) {
        if (isTransitioningToMatch || args.length == 0 || args[0] == null) return;
        isTransitioningToMatch = true;

        Intent intent = new Intent(this, LiveMatchActivity.class);
        intent.putExtra(LiveMatchActivity.EXTRA_ROOM_PIN, currentPin);
        // Chuyển luôn câu đầu tiên qua Intent để không mất event khi LiveMatchActivity vừa mở.
        intent.putExtra(LiveMatchActivity.EXTRA_INITIAL_QUESTION, args[0].toString());
        startActivity(intent);
        finish();
    }

    private void showSocketError(Object... args) {
        if (args.length == 0 || args[0] == null) return;
        String message = args[0].toString();
        try {
            message = new JSONObject(message).optString("message", message);
        } catch (JSONException ignored) {
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        btnStartMatch.setEnabled(true);
        btnStartMatch.setText("🚀 Bắt Đầu Trận Đấu");
    }

    @Override
    protected void onDestroy() {
        if (socket != null) {
            if (isFinishing() && !isTransitioningToMatch) {
                try {
                    JSONObject request = new JSONObject();
                    request.put("roomPin", currentPin);
                    socket.emit(SocketEvents.LEAVE_ROOM, request);
                } catch (JSONException ignored) {
                }
            }

            socket.off(SocketEvents.ROOM_CREATED);
            socket.off(SocketEvents.ROOM_UPDATED);
            if (!isTransitioningToMatch) {
                socket.off(SocketEvents.NEW_QUESTION);
                socket.off(SocketEvents.ARENA_ERROR);
            }
        }
        super.onDestroy();
    }
}
