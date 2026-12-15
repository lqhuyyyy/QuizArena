package com.nt118.quizarena.ui.arena;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.gson.Gson;
import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.RoomPlayer;
import com.nt118.quizarena.model.RoomState;
import com.nt118.quizarena.network.ArenaSocketManager;
import com.nt118.quizarena.network.SocketEvents;

import org.json.JSONException;
import org.json.JSONObject;

import io.socket.client.Socket;

/** Phòng chờ và điều phối chuyển sang trận đấu khi server phát câu hỏi đầu tiên. */
public class LobbyActivity extends AppCompatActivity {

    private final Gson gson = new Gson();
    private TextView tvLobbyPin;
    private TextView tvLobbySocketStatus;
    private TextView tvLobbyQuizTitle;
    private TextView tvLobbyQuizMeta;
    private TextView tvLobbyPlayerCount;
    private TextView tvLobbyWaitHint;
    private MaterialButton btnStartMatch;
    private LobbyPlayerAdapter playerAdapter;
    private Socket socket;
    private String currentPin = "";
    private String currentUserId = "";
    private boolean isTransitioningToMatch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lobby);

        tvLobbyPin = findViewById(R.id.tvLobbyPin);
        tvLobbySocketStatus = findViewById(R.id.tvLobbySocketStatus);
        tvLobbyQuizTitle = findViewById(R.id.tvLobbyQuizTitle);
        tvLobbyQuizMeta = findViewById(R.id.tvLobbyQuizMeta);
        tvLobbyPlayerCount = findViewById(R.id.tvLobbyPlayerCount);
        tvLobbyWaitHint = findViewById(R.id.tvLobbyWaitHint);
        btnStartMatch = findViewById(R.id.btnStartArenaMatch);
        btnStartMatch.setVisibility(View.GONE);

        RecyclerView rvPlayers = findViewById(R.id.rvLobbyPlayers);
        rvPlayers.setLayoutManager(new LinearLayoutManager(this));
        playerAdapter = new LobbyPlayerAdapter();
        rvPlayers.setAdapter(playerAdapter);

        findViewById(R.id.btnLobbyLeave).setOnClickListener(v -> finish());
        findViewById(R.id.btnCopyPin).setOnClickListener(v -> copyPinToClipboard());

        String mode = getIntent().getStringExtra("EXTRA_MODE");
        String joinPin = getIntent().getStringExtra("EXTRA_ROOM_PIN");
        QuizSet quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        currentUserId = SocialAuthHelper.resolvePlayerUid(this);
        String displayName = SocialAuthHelper.resolveDisplayName(this);

        ArenaSocketManager manager = ArenaSocketManager.getInstance();
        socket = manager.connect(this);
        updateConnectionBadge(socket != null && socket.connected());
        manager.onMainThread(Socket.EVENT_CONNECT, args -> updateConnectionBadge(true));
        manager.onMainThread(Socket.EVENT_DISCONNECT, args -> updateConnectionBadge(false));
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

    private void updateConnectionBadge(boolean connected) {
        if (tvLobbySocketStatus == null) return;
        tvLobbySocketStatus.setText(connected ? "● WebSocket Đã Kết Nối" : "● Đang kết nối...");
        tvLobbySocketStatus.setBackgroundResource(connected ? R.drawable.bg_pill_green : R.drawable.bg_pill_input);
        tvLobbySocketStatus.setTextColor(ContextCompat.getColor(
                this, connected ? R.color.arena_success_text : R.color.ink_secondary));
    }

    private void copyPinToClipboard() {
        if (currentPin.isEmpty()) {
            Toast.makeText(this, "Chưa có mã PIN để sao chép.", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("QuizArena PIN", currentPin));
            Toast.makeText(this, "Đã sao chép mã PIN: " + currentPin, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateRoomUi(Object... args) {
        if (args.length == 0 || args[0] == null) return;
        RoomState state = gson.fromJson(args[0].toString(), RoomState.class);
        if (state == null) return;

        updateConnectionBadge(socket != null && socket.connected());
        currentPin = state.getRoomPin() == null ? "" : state.getRoomPin();
        tvLobbyPin.setText(currentPin.isEmpty() ? "------" : currentPin);

        String quizTitle = state.getQuizTitle() == null ? "QuizArena" : state.getQuizTitle();
        tvLobbyQuizTitle.setText(quizTitle);
        tvLobbyQuizMeta.setText(state.getQuestionCount() + " câu hỏi • Trạng thái: "
                + ("WAITING".equals(state.getStatus()) ? "Đang chờ" : state.getStatus()));

        int playerCount = state.getPlayers() == null ? 0 : state.getPlayers().size();
        tvLobbyPlayerCount.setText(playerCount + " người");
        playerAdapter.setPlayers(state.getPlayers(), currentUserId);

        boolean currentUserIsHost = false;
        if (state.getPlayers() != null) {
            for (RoomPlayer player : state.getPlayers()) {
                if (player.isHost() && currentUserId.equals(player.getUserId())) {
                    currentUserIsHost = true;
                    break;
                }
            }
        }

        btnStartMatch.setVisibility(currentUserIsHost ? View.VISIBLE : View.GONE);
        tvLobbyWaitHint.setVisibility(currentUserIsHost ? View.GONE : View.VISIBLE);
        btnStartMatch.setEnabled(currentUserIsHost && !currentPin.isEmpty() && "WAITING".equals(state.getStatus()));
        if (btnStartMatch.isEnabled()) {
            btnStartMatch.setText("🚀 Bắt Đầu Trận Đấu");
        }
    }

    private void enterMatchWithQuestion(Object... args) {
        if (isTransitioningToMatch || args.length == 0 || args[0] == null) return;
        isTransitioningToMatch = true;

        Intent intent = new Intent(this, LiveMatchActivity.class);
        intent.putExtra(LiveMatchActivity.EXTRA_ROOM_PIN, currentPin);
        intent.putExtra(LiveMatchActivity.EXTRA_PLAYER_USER_ID, currentUserId);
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

            socket.off(Socket.EVENT_CONNECT);
            socket.off(Socket.EVENT_DISCONNECT);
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
