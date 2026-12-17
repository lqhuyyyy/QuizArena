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

import java.util.HashMap;
import java.util.Map;

import io.socket.client.Socket;
import io.socket.emitter.Emitter;

/** Phòng chờ và điều phối chuyển sang trận đấu khi server phát câu hỏi đầu tiên. */
public class LobbyActivity extends AppCompatActivity {

    private static final String STATE_CURRENT_PIN = "state_lobby_current_pin";
    private static final String STATE_ROOM_REQUEST_SENT = "state_lobby_request_sent";

    private final Gson gson = new Gson();
    private final Map<String, Emitter.Listener> socketListeners = new HashMap<>();
    private TextView tvLobbyPin;
    private TextView tvLobbySocketStatus;
    private TextView tvLobbyQuizTitle;
    private TextView tvLobbyQuizMeta;
    private TextView tvLobbyPlayerCount;
    private TextView tvLobbyWaitHint;
    private MaterialButton btnStartMatch;
    private LobbyPlayerAdapter playerAdapter;
    private Socket socket;
    private ArenaSocketManager socketManager;
    private String currentPin = "";
    private String currentUserId = "";
    private String requestedMode;
    private String requestedJoinPin;
    private QuizSet quizSet;
    private String displayName = "";
    private boolean roomRequestSent;
    private boolean socketConnectedHandled;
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

        requestedMode = getIntent().getStringExtra("EXTRA_MODE");
        requestedJoinPin = getIntent().getStringExtra("EXTRA_ROOM_PIN");
        quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        if (savedInstanceState != null) {
            currentPin = savedInstanceState.getString(STATE_CURRENT_PIN, "");
            roomRequestSent = savedInstanceState.getBoolean(STATE_ROOM_REQUEST_SENT, false);
        }

        currentUserId = SocialAuthHelper.resolvePlayerUid(this);
        displayName = SocialAuthHelper.resolveDisplayName(this);

        socketManager = ArenaSocketManager.getInstance();
        socket = socketManager.connect(this);
        updateConnectionBadge(socket != null && socket.connected());
        listen(Socket.EVENT_CONNECT, args -> onSocketConnected());
        listen(Socket.EVENT_DISCONNECT, args -> onSocketDisconnected());
        listen(SocketEvents.ROOM_CREATED, args -> updateRoomUi(args));
        listen(SocketEvents.ROOM_UPDATED, args -> updateRoomUi(args));
        listen(SocketEvents.NEW_QUESTION, args -> enterMatchWithQuestion(args));
        listen(SocketEvents.ARENA_ERROR, args -> showSocketError(args));

        // The Socket.IO client can buffer emits, but waiting for CONNECT lets us
        // distinguish the first room request from a real reconnection.
        if (socket != null && socket.connected()) onSocketConnected();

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

    private void onSocketConnected() {
        if (isFinishing() || isDestroyed()) return;
        if (socketConnectedHandled) return;
        socketConnectedHandled = true;
        updateConnectionBadge(true);
        if (!roomRequestSent) {
            roomRequestSent = true;
            sendInitialRoomRequest();
            return;
        }

        String pinToRejoin = !currentPin.isEmpty() ? currentPin : requestedJoinPin;
        if (pinToRejoin != null && !pinToRejoin.trim().isEmpty()) {
            emitJoinRoom(pinToRejoin.trim());
        }
    }

    private void onSocketDisconnected() {
        if (isFinishing() || isDestroyed()) return;
        socketConnectedHandled = false;
        updateConnectionBadge(false);
    }

    private void listen(String event, ArenaSocketManager.MainThreadListener listener) {
        socketListeners.put(event, socketManager.onMainThread(event, listener));
    }

    private void removeSocketListeners() {
        for (Map.Entry<String, Emitter.Listener> entry : socketListeners.entrySet()) {
            socketManager.removeMainThreadListener(entry.getKey(), entry.getValue());
        }
        socketListeners.clear();
    }

    private void sendInitialRoomRequest() {
        try {
            if ("JOIN".equals(requestedMode) && requestedJoinPin != null) {
                emitJoinRoom(requestedJoinPin);
                return;
            }

            JSONObject payload = new JSONObject(gson.toJson(quizSet));
            payload.put("quizSetId", quizSet.getId());
            payload.put("quizTitle", quizSet.getTitle());
            payload.put("userId", currentUserId);
            payload.put("displayName", displayName);
            socket.emit(SocketEvents.CREATE_ROOM, payload);
        } catch (JSONException e) {
            roomRequestSent = false;
            Toast.makeText(this, "Không tạo được dữ liệu phòng: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void emitJoinRoom(String pin) {
        try {
            JSONObject payload = new JSONObject();
            payload.put("roomPin", pin);
            payload.put("userId", currentUserId);
            payload.put("displayName", displayName);
            socket.emit(SocketEvents.JOIN_ROOM, payload);
        } catch (JSONException e) {
            Toast.makeText(this, "Không gửi được yêu cầu vào lại phòng.", Toast.LENGTH_SHORT).show();
        }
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

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CURRENT_PIN, currentPin);
        outState.putBoolean(STATE_ROOM_REQUEST_SENT, roomRequestSent);
    }

    private void updateRoomUi(Object... args) {
        if (isFinishing() || isDestroyed()) return;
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
        if (isFinishing() || isDestroyed()) return;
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

        }
        removeSocketListeners();
        super.onDestroy();
    }
}
