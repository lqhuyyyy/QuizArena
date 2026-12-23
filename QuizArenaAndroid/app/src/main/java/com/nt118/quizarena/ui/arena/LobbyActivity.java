package com.nt118.quizarena.ui.arena;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.gson.Gson;
import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.RoomPlayer;
import com.nt118.quizarena.model.RoomState;
import com.nt118.quizarena.network.ArenaSocketManager;
import com.nt118.quizarena.network.SocketEvents;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.GameExperienceHelper;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.socket.client.Socket;
import io.socket.client.Ack;
import io.socket.emitter.Emitter;

/** Phòng chờ và điều phối chuyển sang trận đấu khi server phát câu hỏi đầu tiên. */
public class LobbyActivity extends AppCompatActivity {

    private static final String STATE_CURRENT_PIN = "state_lobby_current_pin";
    private static final String STATE_ROOM_REQUEST_SENT = "state_lobby_request_sent";
    private static final String STATE_REQUEST_ID = "state_lobby_request_id";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String requestId = UUID.randomUUID().toString();

    private final Gson gson = new Gson();
    private final Map<String, Emitter.Listener> socketListeners = new HashMap<>();
    private TextView tvLobbyPin;
    private TextView tvLobbySocketStatus;
    private TextView tvLobbyQuizTitle;
    private TextView tvLobbyQuizMeta;
    private TextView tvLobbyPlayerCount;
    private TextView tvLobbyWaitHint;
    private MaterialButton btnChangeQuiz;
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
    private String currentQuizId;
    private boolean quizUpdatePending;
    private GameExperienceHelper gameExperience;
    private QuizThemeCatalog.QuizTheme activeTheme;
    private final Runnable retryRoomRequest = () -> {
        if (!isFinishing() && !isDestroyed() && currentPin.isEmpty()
                && socket != null && socket.connected()) {
            sendInitialRoomRequest();
            scheduleRoomRetry();
        }
    };
    private final Runnable quizUpdateTimeout = () -> {
        quizUpdatePending = false;
        btnChangeQuiz.setEnabled(socket != null && socket.connected());
        Toast.makeText(this, "Chưa nhận được xác nhận đổi đề. Hãy kiểm tra phòng và thử lại.", Toast.LENGTH_LONG).show();
    };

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
        btnChangeQuiz = findViewById(R.id.btnChangeLobbyQuiz);
        btnChangeQuiz.setVisibility(View.GONE);
        btnChangeQuiz.setOnClickListener(v -> showQuizPickerDialog());
        btnStartMatch = findViewById(R.id.btnStartArenaMatch);
        btnStartMatch.setVisibility(View.GONE);

        RecyclerView rvPlayers = findViewById(R.id.rvLobbyPlayers);
        rvPlayers.setLayoutManager(new LinearLayoutManager(this));
        playerAdapter = new LobbyPlayerAdapter();
        rvPlayers.setAdapter(playerAdapter);

        findViewById(R.id.btnLobbyLeave).setOnClickListener(v -> finish());
        findViewById(R.id.btnCopyPin).setOnClickListener(v -> copyPinToClipboard());

        gameExperience = new GameExperienceHelper(this);
        activeTheme = ThemeBinder.applyOrRecreateIfChanged(this);
        if (activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.styleBackdropIconButton(findViewById(R.id.btnLobbyLeave), activeTheme);
            ThemeBinder.styleBackdropText(findViewById(R.id.tvLobbyHeaderTitle), activeTheme, false);
            ThemeBinder.styleBackdropText(tvLobbyPlayerCount, activeTheme, false);
            ThemeBinder.styleBackdropText(tvLobbyWaitHint, activeTheme, true);
        }

        requestedMode = getIntent().getStringExtra("EXTRA_MODE");
        requestedJoinPin = getIntent().getStringExtra("EXTRA_ROOM_PIN");
        quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        if (savedInstanceState != null) {
            currentPin = savedInstanceState.getString(STATE_CURRENT_PIN, "");
            roomRequestSent = savedInstanceState.getBoolean(STATE_ROOM_REQUEST_SENT, false);
            requestId = savedInstanceState.getString(STATE_REQUEST_ID, requestId);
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
        if (!roomRequestSent || currentPin.isEmpty()) {
            roomRequestSent = true;
            sendInitialRoomRequest();
            scheduleRoomRetry();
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
        handler.removeCallbacks(retryRoomRequest);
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
            payload.put("requestId", requestId);
            socket.emit(SocketEvents.CREATE_ROOM, payload);
        } catch (JSONException e) {
            roomRequestSent = false;
            Toast.makeText(this, "Không tạo được dữ liệu phòng: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void scheduleRoomRetry() {
        handler.removeCallbacks(retryRoomRequest);
        handler.postDelayed(retryRoomRequest, 8000L);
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
        if (!connected && activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.applyBackgroundPreservingPadding(
                    tvLobbySocketStatus, ThemeBinder.createThemedPillDrawable(this, activeTheme, 12f));
            tvLobbySocketStatus.setTextColor(activeTheme.textSecondaryColor);
        } else {
            ThemeBinder.applyBackgroundPreservingPadding(
                    tvLobbySocketStatus,
                    ContextCompat.getDrawable(this, connected ? R.drawable.bg_pill_green : R.drawable.bg_pill_input));
            tvLobbySocketStatus.setTextColor(ContextCompat.getColor(
                    this, connected ? R.color.arena_success_text : R.color.ink_secondary));
        }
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
        outState.putString(STATE_REQUEST_ID, requestId);
    }

    private void updateRoomUi(Object... args) {
        if (isFinishing() || isDestroyed()) return;
        if (args.length == 0 || args[0] == null) return;
        RoomState state = gson.fromJson(args[0].toString(), RoomState.class);
        if (state == null) return;

        updateConnectionBadge(socket != null && socket.connected());
        currentPin = state.getRoomPin() == null ? "" : state.getRoomPin();
        currentQuizId = state.getQuizSetId();
        if (!currentPin.isEmpty()) handler.removeCallbacks(retryRoomRequest);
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

        boolean canHostAct = currentUserIsHost && !currentPin.isEmpty() && "WAITING".equals(state.getStatus());
        btnChangeQuiz.setVisibility(canHostAct ? View.VISIBLE : View.GONE);
        btnChangeQuiz.setEnabled(canHostAct && !quizUpdatePending);
        btnStartMatch.setVisibility(currentUserIsHost ? View.VISIBLE : View.GONE);
        tvLobbyWaitHint.setVisibility(currentUserIsHost ? View.GONE : View.VISIBLE);
        btnStartMatch.setEnabled(canHostAct);
        if (btnStartMatch.isEnabled()) {
            btnStartMatch.setText("Bắt Đầu Trận Đấu");
        }
    }

    private void showQuizPickerDialog() {
        if (currentPin.isEmpty()) {
            Toast.makeText(this, "Đang chờ server tạo phòng…", Toast.LENGTH_SHORT).show();
            return;
        }
        // Quy tắc Kho Online -> Lưu về máy: Chủ phòng chọn từ danh sách bộ đề đã lưu về thiết bị
        List<QuizSet> savedQuizzes = new OfflineQuizDbHelper(this).getAllOfflineQuizzes(currentUserId);
        presentQuizPicker(savedQuizzes);
    }

    private void presentQuizPicker(List<QuizSet> savedQuizzes) {
        Map<String, QuizSet> merged = new LinkedHashMap<>();
        if (savedQuizzes != null) {
            for (QuizSet item : savedQuizzes) {
                addQuizCandidate(merged, item);
            }
        }
        if (quizSet != null) {
            addQuizCandidate(merged, quizSet);
        }

        List<QuizSet> candidates = new ArrayList<>(merged.values());
        if (candidates.isEmpty()) {
            Toast.makeText(this, "Bạn chưa lưu bộ đề nào. Hãy lưu bộ đề từ Kho Online trước.", Toast.LENGTH_LONG).show();
            return;
        }

        String currentId = currentQuizId;
        CharSequence[] labels = new CharSequence[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            QuizSet item = candidates.get(i);
            int count = item.getQuestions() != null ? item.getQuestions().size() : 0;
            String title = item.getTitle() != null ? item.getTitle().trim() : "Bộ đề QuizArena";
            boolean isCurrent = currentId != null && currentId.equals(item.getId());
            labels[i] = title + " (" + count + " câu)" + (isCurrent ? " • đang chọn" : "");
        }

        new AlertDialog.Builder(this)
                .setTitle("Chọn bộ đề thi đấu")
                .setItems(labels, (dialog, which) -> emitUpdateRoomQuiz(candidates.get(which)))
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void addQuizCandidate(Map<String, QuizSet> merged, QuizSet item) {
        if (item == null || item.getQuestions() == null || item.getQuestions().isEmpty()) return;
        String key = (item.getId() != null && !item.getId().trim().isEmpty())
                ? item.getId().trim()
                : String.valueOf(item.getTitle());
        if (!merged.containsKey(key)) {
            merged.put(key, item);
        }
    }

    private void emitUpdateRoomQuiz(QuizSet selected) {
        if (selected == null || selected.getQuestions() == null || selected.getQuestions().isEmpty()) {
            Toast.makeText(this, "Bộ đề được chọn chưa có câu hỏi.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            JSONObject payload = new JSONObject(gson.toJson(selected));
            payload.put("roomPin", currentPin);
            payload.put("quizSetId", selected.getId());
            payload.put("quizTitle", selected.getTitle());
            if (socket == null || !socket.connected()) {
                Toast.makeText(this, "Mất kết nối. Hãy thử lại khi đã kết nối.", Toast.LENGTH_SHORT).show();
                return;
            }
            quizUpdatePending = true;
            btnChangeQuiz.setEnabled(false);
            handler.postDelayed(quizUpdateTimeout, 8000L);
            socket.emit(SocketEvents.UPDATE_ROOM_QUIZ, payload, (Ack) args -> handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                handler.removeCallbacks(quizUpdateTimeout);
                quizUpdatePending = false;
                btnChangeQuiz.setEnabled(socket != null && socket.connected());
            }));
            Toast.makeText(this, "Đang đổi sang: " + selected.getTitle(), Toast.LENGTH_SHORT).show();
        } catch (JSONException e) {
            btnChangeQuiz.setEnabled(true);
            Toast.makeText(this, "Không gửi được yêu cầu đổi bộ đề.", Toast.LENGTH_SHORT).show();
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
        handler.removeCallbacks(quizUpdateTimeout);
        quizUpdatePending = false;
        if (currentPin.isEmpty()) handler.removeCallbacks(retryRoomRequest);
        btnChangeQuiz.setEnabled(true);
        btnStartMatch.setEnabled(true);
        btnStartMatch.setText("Bắt Đầu Trận Đấu");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (gameExperience != null) {
            gameExperience.startBackgroundMusic();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (gameExperience != null) {
            gameExperience.stopBackgroundMusic();
        }
    }

    @Override
    protected void onDestroy() {
        if (gameExperience != null) {
            gameExperience.release();
        }
        handler.removeCallbacks(retryRoomRequest);
        handler.removeCallbacks(quizUpdateTimeout);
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
