package com.nt118.quizarena.ui.arena;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.utils.SessionManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Kết quả trận đấu: hiện thứ hạng cuối và lưu kết quả cá nhân vào lịch sử. */
public class MatchResultActivity extends AppCompatActivity {
    public static final String EXTRA_MATCH_RESULT = "EXTRA_MATCH_RESULT";

    private TextView tvSummary;
    private TextView tvSaveStatus;
    private JSONObject matchResult;
    private UserProfile currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_match_result);

        tvSummary = findViewById(R.id.tvPodiumSummary);
        tvSaveStatus = findViewById(R.id.tvResultSaveStatus);
        currentUser = new SessionManager(this).getCurrentUser();

        String resultJson = getIntent().getStringExtra(EXTRA_MATCH_RESULT);
        if (resultJson == null) {
            tvSummary.setText("Không nhận được dữ liệu kết quả trận đấu.");
            tvSaveStatus.setText("");
            return;
        }

        try {
            matchResult = new JSONObject(resultJson);
            renderResult(matchResult);
            if (savedInstanceState == null) saveCurrentUserAttempt(matchResult);
        } catch (JSONException e) {
            tvSummary.setText("Dữ liệu kết quả không hợp lệ.");
            tvSaveStatus.setText("");
        }
    }

    private void renderResult(JSONObject result) throws JSONException {
        JSONArray leaderboard = result.optJSONArray("leaderboard");
        if (leaderboard == null || leaderboard.length() == 0) {
            tvSummary.setText("Trận đấu đã kết thúc nhưng chưa có bảng xếp hạng.");
            return;
        }

        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < leaderboard.length(); i++) {
            JSONObject player = leaderboard.optJSONObject(i);
            if (player == null) continue;
            int rank = player.optInt("rank", i + 1);
            String medal = rank == 1 ? "🥇 " : rank == 2 ? "🥈 " : rank == 3 ? "🥉 " : "";
            summary.append(medal).append(rank).append(". ")
                    .append(player.optString("displayName", "Người chơi"))
                    .append(" — ").append(player.optInt("score"))
                    .append(" điểm (đúng ").append(player.optInt("correctCount"))
                    .append(" câu)\n");
        }
        tvSummary.setText(summary.toString().trim());
    }

    private void saveCurrentUserAttempt(JSONObject result) {
        JSONArray leaderboard = result.optJSONArray("leaderboard");
        if (leaderboard == null) return;

        String userUid = currentUser != null && currentUser.getUid() != null
                ? currentUser.getUid() : "guest_uid";
        String displayName = currentUser != null && currentUser.getDisplayName() != null
                ? currentUser.getDisplayName() : "Khách LDPlayer";
        JSONObject ownResult = null;
        for (int i = 0; i < leaderboard.length(); i++) {
            JSONObject player = leaderboard.optJSONObject(i);
            if (player != null && userUid.equals(player.optString("userId"))) {
                ownResult = player;
                break;
            }
        }
        if (ownResult == null) {
            tvSaveStatus.setText("Không tìm thấy kết quả của tài khoản này để lưu.");
            return;
        }

        String quizTitle = result.optString("quizTitle", "Trận đấu QuizArena");
        QuizAttempt attempt = new QuizAttempt(
                null,
                userUid,
                displayName,
                result.optString("quizSetId", ""),
                quizTitle,
                "ARENA",
                ownResult.optInt("score"),
                ownResult.optInt("correctCount"),
                result.optInt("totalQuestions"),
                "Xếp hạng chung cuộc: #" + ownResult.optInt("rank")
        );

        tvSaveStatus.setText("Đang lưu kết quả vào lịch sử…");
        FirebaseRepository.getInstance().saveAttempt(this, attempt, new FirebaseRepository.DataCallback<QuizAttempt>() {
            @Override
            public void onSuccess(QuizAttempt savedAttempt) {
                tvSaveStatus.setText("Đã lưu kết quả vào lịch sử.");
            }

            @Override
            public void onError(String message) {
                tvSaveStatus.setText("Không lưu được kết quả: " + message);
            }
        });
    }
}
