package com.nt118.quizarena.ui.arena;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizAttempt;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.SessionManager;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Lịch sử làm bài và thi đấu của tài khoản hiện tại. */
public class HistoryActivity extends AppCompatActivity {

    private final List<QuizAttempt> allOwnAttempts = new ArrayList<>();
    private TextView tvHistoryInfo;
    private TextView tvStatTotalMatches;
    private TextView tvStatAvgAccuracy;
    private TextView tvStatTotalPoints;
    private RecyclerView rvHistoryAttempts;
    private HistoryAdapter historyAdapter;
    private String activeFilterMode = "ALL";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        tvHistoryInfo = findViewById(R.id.tvHistoryInfo);
        tvStatTotalMatches = findViewById(R.id.tvStatTotalMatches);
        tvStatAvgAccuracy = findViewById(R.id.tvStatAvgAccuracy);
        tvStatTotalPoints = findViewById(R.id.tvStatTotalPoints);
        rvHistoryAttempts = findViewById(R.id.rvHistoryAttempts);

        rvHistoryAttempts.setLayoutManager(new LinearLayoutManager(this));
        historyAdapter = new HistoryAdapter();
        rvHistoryAttempts.setAdapter(historyAdapter);

        findViewById(R.id.btnHistoryBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnHistoryRefresh).setOnClickListener(v -> loadHistory());

        ChipGroup chipGroup = findViewById(R.id.chipGroupHistoryFilter);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipFilterArena)) {
                activeFilterMode = "ARENA";
            } else if (checkedIds.contains(R.id.chipFilterSolo)) {
                activeFilterMode = "SOLO";
            } else {
                activeFilterMode = "ALL";
            }
            applyFilterAndRender();
        });

        BottomNavHelper.setup(this, findViewById(R.id.bottomNavView), R.id.nav_history);
        loadHistory();
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavHelper.select(findViewById(R.id.bottomNavView), R.id.nav_history);
        QuizThemeCatalog.QuizTheme theme = ThemeBinder.applyOrRecreateIfChanged(this);
        if (historyAdapter != null) {
            historyAdapter.setActiveTheme(theme);
        }
    }

    private void loadHistory() {
        UserProfile user = new SessionManager(this).getCurrentUser();
        if (user == null || user.getUid() == null) {
            allOwnAttempts.clear();
            historyAdapter.setAttempts(allOwnAttempts);
            updateSummaryStats(allOwnAttempts);
            tvHistoryInfo.setText("Đăng nhập để xem lịch sử làm bài và thi đấu.");
            tvHistoryInfo.setVisibility(View.VISIBLE);
            rvHistoryAttempts.setVisibility(View.GONE);
            return;
        }

        tvHistoryInfo.setText("Đang tải lịch sử…");
        tvHistoryInfo.setVisibility(View.VISIBLE);
        FirebaseRepository.getInstance().fetchUserAttempts(this, user.getUid(),
                new FirebaseRepository.DataCallback<List<QuizAttempt>>() {
                    @Override
                    public void onSuccess(List<QuizAttempt> attempts) {
                        if (isFinishing() || isDestroyed()) return;
                        allOwnAttempts.clear();
                        if (attempts != null) {
                            for (QuizAttempt attempt : attempts) {
                                if (attempt != null && user.getUid().equals(attempt.getUserUid())) {
                                    allOwnAttempts.add(attempt);
                                }
                            }
                        }
                        allOwnAttempts.sort(Comparator.comparingLong(QuizAttempt::getCompletedAt).reversed());
                        updateSummaryStats(allOwnAttempts);
                        applyFilterAndRender();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        tvHistoryInfo.setText("Không tải được lịch sử.");
                        tvHistoryInfo.setVisibility(View.VISIBLE);
                        rvHistoryAttempts.setVisibility(View.GONE);
                        Toast.makeText(HistoryActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void updateSummaryStats(List<QuizAttempt> attempts) {
        int totalMatches = attempts.size();
        int totalXp = FirebaseRepository.sumArenaXp(attempts);
        int totalCorrect = 0;
        int totalQuestions = 0;

        for (QuizAttempt attempt : attempts) {
            totalCorrect += Math.max(0, attempt.getCorrectCount());
            totalQuestions += Math.max(0, attempt.getTotalQuestions());
        }

        int avgAccuracy = totalQuestions > 0 ? Math.round(100f * totalCorrect / totalQuestions) : 0;
        tvStatTotalMatches.setText(String.valueOf(totalMatches));
        tvStatAvgAccuracy.setText(avgAccuracy + "%");
        tvStatTotalPoints.setText(formatCompactPoints(totalXp));
    }

    private String formatCompactPoints(int points) {
        if (points >= 10000) {
            return String.format(Locale.US, "%.1fk", points / 1000.0);
        }
        return NumberFormat.getNumberInstance(Locale.US).format(points);
    }

    private void applyFilterAndRender() {
        List<QuizAttempt> filtered = new ArrayList<>();
        for (QuizAttempt attempt : allOwnAttempts) {
            String mode = attempt.getMode() == null ? "SOLO" : attempt.getMode();
            if ("ALL".equals(activeFilterMode)) {
                filtered.add(attempt);
            } else if ("ARENA".equals(activeFilterMode) && "ARENA".equalsIgnoreCase(mode)) {
                filtered.add(attempt);
            } else if ("SOLO".equals(activeFilterMode) && !"ARENA".equalsIgnoreCase(mode)) {
                filtered.add(attempt);
            }
        }

        historyAdapter.setAttempts(filtered);
        if (filtered.isEmpty()) {
            tvHistoryInfo.setText(allOwnAttempts.isEmpty()
                    ? "Chưa có lịch sử. Hoàn thành một trận đấu hoặc bài quiz để xem kết quả tại đây."
                    : "Không có lượt đấu nào trong mục đã chọn.");
            tvHistoryInfo.setVisibility(View.VISIBLE);
            rvHistoryAttempts.setVisibility(View.GONE);
        } else {
            tvHistoryInfo.setVisibility(View.GONE);
            rvHistoryAttempts.setVisibility(View.VISIBLE);
        }
    }
}
