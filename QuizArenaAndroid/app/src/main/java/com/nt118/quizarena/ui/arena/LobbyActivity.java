package com.nt118.quizarena.ui.arena;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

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

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 2 (Đồng đội): Phòng chờ mã PIN 6 số (LobbyActivity)
 * Nhánh làm việc: feat/member2-auth-realtime-arena
 * ============================================================================
 *
 * Đã nối sẵn mẫu create_room / join_room với Live Server Monitor!
 * TODO [Thành viên 2]:
 * 1. Thay TextView tvLobbyPlayers bằng RecyclerView + LobbyPlayerAdapter đẹp mắt.
 * 2. Ẩn nút btnStartArenaMatch nếu người chơi không phải là Host.
 * 3. Khi nhận sự kiện NEW_QUESTION từ Server, tự động chuyển sang LiveMatchActivity.
 */
public class LobbyActivity extends AppCompatActivity {

    private TextView tvLobbyPin;
    private TextView tvLobbyPlayers;
    private String currentPin = "";
    private final Gson gson = new Gson();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lobby);

        tvLobbyPin = findViewById(R.id.tvLobbyPin);
        tvLobbyPlayers = findViewById(R.id.tvLobbyPlayers);

        String mode = getIntent().getStringExtra("EXTRA_MODE");
        String joinPin = getIntent().getStringExtra("EXTRA_ROOM_PIN");
        QuizSet quizSet = (QuizSet) getIntent().getSerializableExtra("EXTRA_QUIZ_SET");
        if (quizSet == null) {
            quizSet = FirebaseRepository.getInstance().getDefaultSeedQuiz();
        }

        UserProfile user = new SessionManager(this).getCurrentUser();
        String userId = user != null ? user.getUid() : "guest_uid";
        String displayName = user != null ? user.getDisplayName() : "Khách LDPlayer";

        ArenaSocketManager manager = ArenaSocketManager.getInstance();
        Socket socket = manager.connect(this);

        manager.onMainThread(SocketEvents.ROOM_CREATED, args -> updateRoomUi(args));
        manager.onMainThread(SocketEvents.ROOM_UPDATED, args -> updateRoomUi(args));
        manager.onMainThread(SocketEvents.ARENA_ERROR, args -> {
            if (args.length > 0) {
                Toast.makeText(this, args[0].toString(), Toast.LENGTH_LONG).show();
            }
        });

        try {
            if ("JOIN".equals(mode) && joinPin != null) {
                JSONObject payload = new JSONObject();
                payload.put("roomPin", joinPin);
                payload.put("userId", userId);
                payload.put("displayName", displayName);
                socket.emit(SocketEvents.JOIN_ROOM, payload);
            } else {
                JSONObject payload = new JSONObject(gson.toJson(quizSet));
                payload.put("quizSetId", quizSet.getId());
                payload.put("quizTitle", quizSet.getTitle());
                payload.put("userId", userId);
                payload.put("displayName", displayName);
                socket.emit(SocketEvents.CREATE_ROOM, payload);
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Lỗi tạo gói tin JSON: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }

        findViewById(R.id.btnStartArenaMatch).setOnClickListener(v -> {
            try {
                JSONObject req = new JSONObject();
                req.put("roomPin", currentPin);
                socket.emit(SocketEvents.START_MATCH, req);
            } catch (JSONException ignored) {}
            startActivity(new Intent(this, LiveMatchActivity.class));
        });
    }

    private void updateRoomUi(Object... args) {
        if (args.length == 0 || args[0] == null) return;
        RoomState state = gson.fromJson(args[0].toString(), RoomState.class);
        if (state == null) return;
        currentPin = state.getRoomPin();
        tvLobbyPin.setText(currentPin);

        StringBuilder sb = new StringBuilder("Đề thi: ").append(state.getQuizTitle()).append("\n\nNgười chơi trong phòng:\n");
        for (RoomPlayer p : state.getPlayers()) {
            sb.append("• ").append(p.getDisplayName()).append(p.isHost() ? " (Chủ phòng)" : "").append("\n");
        }
        tvLobbyPlayers.setText(sb.toString());
    }
}
