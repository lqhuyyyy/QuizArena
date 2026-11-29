package com.nt118.quizarena.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.nt118.quizarena.R;
import com.nt118.quizarena.api.ApiClient;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.ServerHealth;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.network.ArenaSocketManager;
import com.nt118.quizarena.network.SocketEvents;
import com.nt118.quizarena.ui.arena.HistoryActivity;
import com.nt118.quizarena.ui.arena.LiveMatchActivity;
import com.nt118.quizarena.ui.arena.LobbyActivity;
import com.nt118.quizarena.ui.auth.LoginActivity;
import com.nt118.quizarena.ui.quiz.AiGenerateActivity;
import com.nt118.quizarena.ui.quiz.MainActivity;
import com.nt118.quizarena.ui.quiz.QuizDetailActivity;
import com.nt118.quizarena.utils.SessionManager;

import io.socket.client.Socket;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Màn hình Điều phối Phát triển (DevHubActivity):
 * Giúp Thành viên 1 và Thành viên 2 (Nguyễn Thái Hùng) mở thẳng tới màn hình mình đang code mà không cần chờ nhau!
 */
public class DevHubActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private TextView tvEnvStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dev_hub);

        sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            sessionManager.saveUser(new UserProfile("sv1_huy", "24520669@gm.uit.edu.vn", "Lê Quang Huy (SV1)", "dev_mock", 0));
        }

        tvEnvStatus = findViewById(R.id.tvEnvStatus);

        findViewById(R.id.btnMockUser1).setOnClickListener(v -> {
            sessionManager.saveUser(new UserProfile("sv1_huy", "24520669@gm.uit.edu.vn", "Lê Quang Huy (SV1)", "dev_mock", 0));
            refreshStatusBanner();
            Toast.makeText(this, "Đã chuyển sang tài khoản test SV1", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnMockUser2).setOnClickListener(v -> {
            sessionManager.saveUser(new UserProfile("sv2_teammate", "sv2@gm.uit.edu.vn", "Nguyễn Thái Hùng (SV2)", "dev_mock", 0));
            refreshStatusBanner();
            Toast.makeText(this, "Đã chuyển sang tài khoản test SV2", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnPingServer).setOnClickListener(v -> testBackendConnection());
        findViewById(R.id.btnConfigUrl).setOnClickListener(v -> showServerUrlDialog());

        MaterialSwitch switchDark = findViewById(R.id.switchDarkMode);
        switchDark.setChecked(sessionManager.isDarkMode());
        switchDark.setOnCheckedChangeListener((buttonView, isChecked) -> {
            sessionManager.setDarkMode(isChecked);
            AppCompatDelegate.setDefaultNightMode(
                    isChecked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
        });

        // Điều hướng nhanh Phân hệ Thành viên 1
        findViewById(R.id.btnOpenMain).setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
        findViewById(R.id.btnOpenAiGen).setOnClickListener(v -> startActivity(new Intent(this, AiGenerateActivity.class)));
        findViewById(R.id.btnOpenSolo).setOnClickListener(v -> startActivity(new Intent(this, QuizDetailActivity.class)));

        // Điều hướng nhanh Phân hệ Thành viên 2 (Nguyễn Thái Hùng)
        findViewById(R.id.btnOpenLogin).setOnClickListener(v -> startActivity(new Intent(this, LoginActivity.class)));
        findViewById(R.id.btnOpenLobby).setOnClickListener(v -> startActivity(new Intent(this, LobbyActivity.class)));
        findViewById(R.id.btnOpenLiveMatch).setOnClickListener(v -> startActivity(new Intent(this, LiveMatchActivity.class)));
        findViewById(R.id.btnOpenHistory).setOnClickListener(v -> startActivity(new Intent(this, HistoryActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatusBanner();
    }

    private void refreshStatusBanner() {
        UserProfile user = sessionManager.getCurrentUser();
        boolean fbReady = FirebaseRepository.getInstance().isFirebaseConfigured(this);
        String fbLabel = fbReady ? "Firebase Cloud LIVE" : "Chế độ Dev Fallback (chưa chép google-services.json)";
        String userLabel = user != null ? user.getDisplayName() : "Chưa đăng nhập";
        tvEnvStatus.setText("User: " + userLabel + "\nServer: " + sessionManager.getServerUrl() + "\nDB: " + fbLabel);
    }

    private void testBackendConnection() {
        Toast.makeText(this, "Đang kiểm tra kết nối tới " + sessionManager.getServerUrl(), Toast.LENGTH_SHORT).show();
        ApiClient.getService(this).checkHealth().enqueue(new Callback<ServerHealth>() {
            @Override
            public void onResponse(Call<ServerHealth> call, Response<ServerHealth> response) {
                if (response.isSuccessful() && response.body() != null) {
                    ServerHealth h = response.body();
                    Socket socket = ArenaSocketManager.getInstance().connect(DevHubActivity.this);
                    ArenaSocketManager.getInstance().onMainThread(SocketEvents.PONG_ARENA, args ->
                            Toast.makeText(DevHubActivity.this,
                                    "✅ REST + WebSocket OK! Phòng đang mở: " + h.getActiveRoomCount(),
                                    Toast.LENGTH_LONG).show()
                    );
                    socket.emit(SocketEvents.PING_ARENA, "Hello from LDPlayer");
                } else {
                    Toast.makeText(DevHubActivity.this, "⚠️ REST trả mã lỗi: " + response.code(), Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(Call<ServerHealth> call, Throwable t) {
                Toast.makeText(DevHubActivity.this,
                        "❌ Không gọi được Backend (" + t.getMessage() + "). Hãy chạy Start-QuizArena-Dev.bat!",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showServerUrlDialog() {
        EditText input = new EditText(this);
        input.setText(sessionManager.getServerUrl());
        new AlertDialog.Builder(this)
                .setTitle("Cấu hình địa chỉ Backend Node.js")
                .setMessage("Mặc định dùng http://127.0.0.1:3000/ khi chạy qua adb reverse, hoặc nhập IP LAN máy tính (VD: http://192.168.1.8:3000/)")
                .setView(input)
                .setPositiveButton("Lưu", (d, w) -> {
                    sessionManager.setServerUrl(input.getText().toString());
                    ApiClient.resetClient();
                    ArenaSocketManager.getInstance().disconnect();
                    refreshStatusBanner();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }
}
