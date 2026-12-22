package com.nt118.quizarena.ui.arena;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.ui.quiz.MainActivity;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/** Kết quả trận đấu: hiện Podium Top 3, bảng xếp hạng đầy đủ và lưu kết quả vào lịch sử. */
public class MatchResultActivity extends AppCompatActivity {
    public static final String EXTRA_MATCH_RESULT = "EXTRA_MATCH_RESULT";
    public static final String EXTRA_PLAYER_USER_ID = "EXTRA_PLAYER_USER_ID";
    private static final String STATE_SAVE_STATUS = "state_save_status";
    private static final String STATE_SAVE_COMPLETED = "state_save_completed";
    private static final String STATE_ATTEMPT_ID = "state_attempt_id";

    private TextView tvPinMeta;
    private TextView tvQuizTitle;
    private TextView tvSummary;
    private TextView tvMyRank;
    private TextView tvMyScore;
    private TextView tvMyAccuracy;
    private TextView tvSaveStatus;
    private MaterialCardView cardPodium;
    private LeaderboardAdapter leaderboardAdapter;
    private JSONObject matchResult;
    private String playerUserId;
    private String attemptId;
    private boolean attemptSaveCompleted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_match_result);

        tvPinMeta = findViewById(R.id.tvResultPinMeta);
        tvQuizTitle = findViewById(R.id.tvResultQuizTitle);
        tvSummary = findViewById(R.id.tvPodiumSummary);
        tvMyRank = findViewById(R.id.tvMyRank);
        tvMyScore = findViewById(R.id.tvMyScore);
        tvMyAccuracy = findViewById(R.id.tvMyAccuracy);
        tvSaveStatus = findViewById(R.id.tvResultSaveStatus);
        cardPodium = findViewById(R.id.cardResultPodium);

        QuizThemeCatalog.QuizTheme activeTheme = ThemeBinder.applyOrRecreateIfChanged(this);
        if (activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.styleGlassCard(cardPodium, activeTheme);
        }

        RecyclerView rvLeaderboard = findViewById(R.id.rvResultLeaderboard);
        rvLeaderboard.setLayoutManager(new LinearLayoutManager(this));
        leaderboardAdapter = new LeaderboardAdapter();
        rvLeaderboard.setAdapter(leaderboardAdapter);

        playerUserId = getIntent().getStringExtra(EXTRA_PLAYER_USER_ID);
        if (playerUserId == null || playerUserId.trim().isEmpty()) {
            playerUserId = SocialAuthHelper.resolvePlayerUid(this);
        }

        findViewById(R.id.btnResultHistory).setOnClickListener(v -> {
            startActivity(new Intent(this, HistoryActivity.class));
            finish();
        });

        findViewById(R.id.btnResultHome).setOnClickListener(v -> {
            Intent homeIntent = new Intent(this, MainActivity.class);
            homeIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(homeIntent);
            finish();
        });

        String resultJson = getIntent().getStringExtra(EXTRA_MATCH_RESULT);
        if (resultJson == null) {
            tvSummary.setText("Không nhận được dữ liệu kết quả trận đấu.");
            tvSaveStatus.setText("");
            return;
        }

        try {
            matchResult = new JSONObject(resultJson);
            attemptId = savedInstanceState == null ? null : savedInstanceState.getString(STATE_ATTEMPT_ID);
            if (attemptId == null || attemptId.trim().isEmpty()) {
                attemptId = buildStableAttemptId(matchResult);
            }
            renderResult(matchResult);
            if (savedInstanceState == null) {
                saveCurrentUserAttempt(matchResult);
            } else {
                tvSaveStatus.setText(savedInstanceState.getString(STATE_SAVE_STATUS, ""));
                attemptSaveCompleted = savedInstanceState.getBoolean(STATE_SAVE_COMPLETED, false);
                if (!attemptSaveCompleted) saveCurrentUserAttempt(matchResult);
            }
        } catch (JSONException e) {
            tvSummary.setText("Dữ liệu kết quả không hợp lệ.");
            tvSaveStatus.setText("");
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (tvSaveStatus != null) {
            outState.putString(STATE_SAVE_STATUS, tvSaveStatus.getText().toString());
            outState.putBoolean(STATE_SAVE_COMPLETED, attemptSaveCompleted);
            outState.putString(STATE_ATTEMPT_ID, attemptId);
        }
    }

    private void renderResult(JSONObject result) {
        String roomPin = result.optString("roomPin", "");
        String quizTitle = result.optString("quizTitle", "Trận đấu QuizArena");
        int totalQuestions = result.optInt("totalQuestions", 0);

        tvPinMeta.setText(roomPin.isEmpty() ? "PIN: ------" : "PIN: " + roomPin);
        tvQuizTitle.setText(quizTitle);

        JSONArray leaderboard = result.optJSONArray("leaderboard");
        if (leaderboard == null || leaderboard.length() == 0) {
            tvSummary.setText("Trận đấu đã kết thúc nhưng chưa có bảng xếp hạng.");
            return;
        }

        tvSummary.setText(leaderboard.length() + " người chơi tham gia • " + totalQuestions + " câu hỏi");
        leaderboardAdapter.setLeaderboard(leaderboard, playerUserId, totalQuestions);
        renderPodium(leaderboard);
        renderPersonalStats(leaderboard, totalQuestions);
    }

    private void renderPodium(JSONArray leaderboard) {
        cardPodium.setVisibility(View.VISIBLE);
        bindPodiumSlot(leaderboard.optJSONObject(0),
                null,
                findViewById(R.id.tvPodium1Initial),
                findViewById(R.id.tvPodium1Name),
                findViewById(R.id.tvPodium1Score));

        LinearLayout slot2 = findViewById(R.id.layoutPodium2);
        bindPodiumSlot(leaderboard.optJSONObject(1),
                slot2,
                findViewById(R.id.tvPodium2Initial),
                findViewById(R.id.tvPodium2Name),
                findViewById(R.id.tvPodium2Score));

        LinearLayout slot3 = findViewById(R.id.layoutPodium3);
        bindPodiumSlot(leaderboard.optJSONObject(2),
                slot3,
                findViewById(R.id.tvPodium3Initial),
                findViewById(R.id.tvPodium3Name),
                findViewById(R.id.tvPodium3Score));
    }

    private void bindPodiumSlot(JSONObject player, View container,
                                TextView tvInitial, TextView tvName, TextView tvScore) {
        if (player == null) {
            if (container != null) container.setVisibility(View.INVISIBLE);
            return;
        }
        if (container != null) container.setVisibility(View.VISIBLE);
        String name = player.optString("displayName", "Người chơi").trim();
        if (name.isEmpty()) name = "Người chơi";
        tvInitial.setText(name.substring(0, 1).toUpperCase(Locale.getDefault()));
        tvName.setText(name);
        tvScore.setText(NumberFormat.getNumberInstance(Locale.US).format(player.optInt("score", 0)) + " đ");
    }

    private void renderPersonalStats(JSONArray leaderboard, int totalQuestions) {
        JSONObject ownResult = findOwnResult(leaderboard);
        if (ownResult == null) {
            tvMyRank.setText("--");
            tvMyScore.setText("0 đ");
            tvMyAccuracy.setText("0%");
            return;
        }

        int rank = ownResult.optInt("rank", 0);
        int score = ownResult.optInt("score", 0);
        int correctCount = ownResult.optInt("correctCount", 0);
        int percent = totalQuestions > 0 ? Math.round(100f * correctCount / totalQuestions) : 0;

        tvMyRank.setText("#" + rank);
        tvMyScore.setText(NumberFormat.getNumberInstance(Locale.US).format(score) + " đ");
        tvMyAccuracy.setText(correctCount + "/" + totalQuestions + " (" + percent + "%)");
    }

    private JSONObject findOwnResult(JSONArray leaderboard) {
        if (leaderboard == null) return null;
        for (int i = 0; i < leaderboard.length(); i++) {
            JSONObject player = leaderboard.optJSONObject(i);
            if (player != null && playerUserId.equals(player.optString("userId"))) {
                return player;
            }
        }
        return null;
    }

    private void saveCurrentUserAttempt(JSONObject result) {
        JSONArray leaderboard = result.optJSONArray("leaderboard");
        if (leaderboard == null) return;

        JSONObject ownResult = findOwnResult(leaderboard);
        if (ownResult == null) {
            tvSaveStatus.setText("Không tìm thấy kết quả của tài khoản này để lưu.");
            return;
        }

        String userUid = playerUserId;
        String displayName = SocialAuthHelper.resolveDisplayName(this);
        final int earnedScore = ownResult.optInt("score");
        String quizTitle = result.optString("quizTitle", "Trận đấu QuizArena");

        QuizAttempt attempt = new QuizAttempt(
                attemptId,
                userUid,
                displayName,
                result.optString("quizSetId", ""),
                quizTitle,
                "ARENA",
                earnedScore,
                ownResult.optInt("correctCount"),
                result.optInt("totalQuestions"),
                "Xếp hạng chung cuộc: #" + ownResult.optInt("rank")
        );

        tvSaveStatus.setText("Đang lưu kết quả vào lịch sử…");
        FirebaseRepository.getInstance().saveAttempt(this, attempt, new FirebaseRepository.DataCallback<QuizAttempt>() {
            @Override
            public void onSuccess(QuizAttempt savedAttempt) {
                if (isFinishing() || isDestroyed() || isChangingConfigurations()) return;
                attemptSaveCompleted = true;
                tvSaveStatus.setText("Đã lưu kết quả vào lịch sử.");
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed() || isChangingConfigurations()) return;
                tvSaveStatus.setText("Không lưu được kết quả: " + message);
            }
        });
    }

    private String buildStableAttemptId(JSONObject result) {
        long finishedAt = result.optLong("finishedAt", 0L);
        if (finishedAt <= 0L) return "arena_" + UUID.randomUUID();
        String identity = result.optString("roomPin", "") + ":" + finishedAt + ":" + playerUserId;
        String stableSuffix = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
        return "arena_" + stableSuffix;
    }
}
