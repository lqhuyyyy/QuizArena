package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.QuizSetAdapter;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.arena.HistoryActivity;
import com.nt118.quizarena.ui.arena.LobbyActivity;
import com.nt118.quizarena.ui.auth.LoginActivity;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Trang chủ & Ngân hàng đề (MainActivity)
 * - Đồng bộ danh sách đề từ Cloud Firestore & bộ nhớ cục bộ SQLite Offline
 * - Lọc 3 chế độ (Tất cả đề Cloud / Đề của tôi / Đã lưu Offline), tìm kiếm real-time
 * - Đồng bộ điểm XP tích lũy, chuyển Dark Mode, xóa đề của mình & Đăng xuất
 * ============================================================================
 */
public class MainActivity extends AppCompatActivity {

    private enum FilterMode {
        ALL, MINE, OFFLINE
    }

    private QuizSetAdapter quizSetAdapter;
    private TextView tvQuizListSummary;
    private TextView tvQuizEmptyState;
    private TextView tvUserXpBadge;
    private MaterialButton btnToggleTheme;
    private SessionManager sessionManager;
    private OfflineQuizDbHelper offlineDbHelper;

    private final List<QuizSet> cloudQuizSets = new ArrayList<>();
    private final List<QuizSet> offlineQuizSets = new ArrayList<>();
    private final Set<String> offlineQuizIds = new HashSet<>();

    private FilterMode currentFilter = FilterMode.ALL;
    private String currentSearchQuery = "";
    private String currentUserUid = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        sessionManager = new SessionManager(this);
        offlineDbHelper = new OfflineQuizDbHelper(this);
        tvQuizListSummary = findViewById(R.id.tvQuizListSummary);
        tvQuizEmptyState = findViewById(R.id.tvQuizEmptyState);
        tvUserXpBadge = findViewById(R.id.tvUserXpBadge);
        btnToggleTheme = findViewById(R.id.btnToggleThemeHome);

        setupRecyclerView();
        setupActions();

        BottomNavigationView bottomNav = findViewById(R.id.bottomNavView);
        BottomNavHelper.setup(this, bottomNav, R.id.nav_home);
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavView);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_home);
        }
        currentUserUid = SocialAuthHelper.resolvePlayerUid(this);
        bindHeader();
        reloadOfflineCache();
        applyFilterAndSearch();
        loadCloudQuizSets();
    }

    private void bindHeader() {
        String displayName = SocialAuthHelper.resolveDisplayName(this);
        TextView tvWelcome = findViewById(R.id.tvWelcomeUser);
        TextView tvAvatar = findViewById(R.id.tvHomeAvatarInitial);

        tvWelcome.setText("Xin chào, " + displayName + " 👋");
        tvAvatar.setText(String.valueOf(Character.toUpperCase(displayName.charAt(0))));
        btnToggleTheme.setText(sessionManager.isDarkMode() ? "☀️" : "🌙");

        FirebaseRepository.getInstance().fetchUserTotalScore(this, currentUserUid,
                new FirebaseRepository.DataCallback<Integer>() {
                    @Override
                    public void onSuccess(Integer totalScore) {
                        int safeScore = totalScore != null ? totalScore : 0;
                        String formatted = NumberFormat.getIntegerInstance(Locale.US).format(safeScore);
                        tvUserXpBadge.setText("⚡ " + formatted + " XP");
                    }

                    @Override
                    public void onError(String message) {
                        // Giữ nguyên XP đang hiển thị nếu tạm mất mạng
                    }
                });
    }

    private void setupRecyclerView() {
        RecyclerView rvQuizSets = findViewById(R.id.rvQuizSets);
        rvQuizSets.setLayoutManager(new LinearLayoutManager(this));

        quizSetAdapter = new QuizSetAdapter(
                quizSet -> {
                    Intent intent = new Intent(MainActivity.this, QuizDetailActivity.class);
                    intent.putExtra("EXTRA_QUIZ_SET", quizSet);
                    intent.putExtra(QuizDetailActivity.EXTRA_OFFLINE_MODE, currentFilter == FilterMode.OFFLINE);
                    startActivity(intent);
                },
                this::confirmDeleteQuiz
        );
        rvQuizSets.setAdapter(quizSetAdapter);
    }

    private void setupActions() {
        btnToggleTheme.setOnClickListener(v -> {
            boolean nextDark = !sessionManager.isDarkMode();
            sessionManager.setDarkMode(nextDark);
            AppCompatDelegate.setDefaultNightMode(
                    nextDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
        });

        findViewById(R.id.btnLogoutHome).setOnClickListener(v -> confirmLogout());

        EditText edtPin = findViewById(R.id.edtRoomPinHome);
        findViewById(R.id.btnQuickJoinPin).setOnClickListener(v -> {
            String pin = edtPin.getText().toString().trim();
            if (!QuizValidator.isValidRoomPin(pin)) {
                edtPin.setError("Mã PIN phải gồm đúng 6 chữ số");
                return;
            }
            Intent intent = new Intent(this, LobbyActivity.class);
            intent.putExtra("EXTRA_MODE", "JOIN");
            intent.putExtra("EXTRA_ROOM_PIN", pin);
            startActivity(intent);
        });

        findViewById(R.id.btnGoAiCreate).setOnClickListener(v ->
                startActivity(new Intent(this, AiGenerateActivity.class)));

        findViewById(R.id.btnGoHistoryHome).setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));

        EditText edtSearch = findViewById(R.id.edtSearchQuiz);
        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s != null ? s.toString().trim() : "";
                applyFilterAndSearch();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        ChipGroup filterGroup = findViewById(R.id.chipGroupHomeFilter);
        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipFilterMine)) {
                currentFilter = FilterMode.MINE;
            } else if (checkedIds.contains(R.id.chipFilterOffline)) {
                currentFilter = FilterMode.OFFLINE;
                reloadOfflineCache();
            } else {
                currentFilter = FilterMode.ALL;
            }
            applyFilterAndSearch();
        });
    }

    private void reloadOfflineCache() {
        offlineQuizSets.clear();
        offlineQuizSets.addAll(offlineDbHelper.getAllOfflineQuizzes());
        offlineQuizIds.clear();
        offlineQuizIds.addAll(offlineDbHelper.getOfflineQuizIds());
    }

    private void loadCloudQuizSets() {
        FirebaseRepository.getInstance().fetchQuizSets(this, new FirebaseRepository.DataCallback<List<QuizSet>>() {
            @Override
            public void onSuccess(List<QuizSet> result) {
                cloudQuizSets.clear();
                if (result != null) {
                    cloudQuizSets.addAll(result);
                }
                applyFilterAndSearch();
            }

            @Override
            public void onError(String message) {
                if (currentFilter != FilterMode.OFFLINE) {
                    Toast.makeText(MainActivity.this,
                            "Không tải được đề Cloud (" + message + "). Bạn có thể chuyển sang tab Offline SQLite!",
                            Toast.LENGTH_SHORT).show();
                }
                applyFilterAndSearch();
            }
        });
    }

    private void applyFilterAndSearch() {
        List<QuizSet> source = new ArrayList<>();
        if (currentFilter == FilterMode.OFFLINE) {
            source.addAll(offlineQuizSets);
        } else if (currentFilter == FilterMode.MINE) {
            for (QuizSet quiz : cloudQuizSets) {
                if (quiz != null && currentUserUid.equals(quiz.getCreatorUid())) {
                    source.add(quiz);
                }
            }
        } else {
            for (QuizSet quiz : cloudQuizSets) {
                if (quiz != null && (quiz.isPublicQuiz() || currentUserUid.equals(quiz.getCreatorUid()))) {
                    source.add(quiz);
                }
            }
        }

        List<QuizSet> filtered = new ArrayList<>();
        String queryLower = currentSearchQuery.toLowerCase(Locale.getDefault());
        for (QuizSet quiz : source) {
            if (queryLower.isEmpty() || matchesQuery(quiz, queryLower)) {
                filtered.add(quiz);
            }
        }

        quizSetAdapter.updateState(offlineQuizIds, currentUserUid, currentFilter == FilterMode.OFFLINE);
        quizSetAdapter.submitList(filtered);

        String suffix = currentFilter == FilterMode.OFFLINE ? " bộ đề Offline)" : " bộ đề)";
        tvQuizListSummary.setText("(" + filtered.size() + suffix);

        if (filtered.isEmpty()) {
            tvQuizEmptyState.setVisibility(View.VISIBLE);
            if (!queryLower.isEmpty()) {
                tvQuizEmptyState.setText("Không tìm thấy bộ đề nào khớp từ khóa \"" + currentSearchQuery + "\".");
            } else if (currentFilter == FilterMode.OFFLINE) {
                tvQuizEmptyState.setText("Chưa có bộ đề nào lưu Offline.\nMở một bộ đề bất kỳ và bấm \"Lưu Offline (SQLite)\" để ôn tập không cần mạng!");
            } else if (currentFilter == FilterMode.MINE) {
                tvQuizEmptyState.setText("Bạn chưa tạo bộ đề nào.\nBấm \"✨ + Tạo đề bằng AI\" để tạo bộ đề đầu tiên từ PDF hoặc chủ đề!");
            } else {
                tvQuizEmptyState.setText("Ngân hàng đề hiện chưa có dữ liệu.");
            }
        } else {
            tvQuizEmptyState.setVisibility(View.GONE);
        }
    }

    private boolean matchesQuery(QuizSet quiz, String queryLower) {
        String title = quiz.getTitle() != null ? quiz.getTitle().toLowerCase(Locale.getDefault()) : "";
        String desc = quiz.getDescription() != null ? quiz.getDescription().toLowerCase(Locale.getDefault()) : "";
        String creator = quiz.getCreatorName() != null ? quiz.getCreatorName().toLowerCase(Locale.getDefault()) : "";
        return title.contains(queryLower) || desc.contains(queryLower) || creator.contains(queryLower);
    }

    private void confirmDeleteQuiz(QuizSet quiz) {
        if (quiz == null || quiz.getId() == null) return;
        boolean isOfflineTab = (currentFilter == FilterMode.OFFLINE);
        String title = isOfflineTab ? "Gỡ bộ đề Offline?" : "Xóa bộ đề trên Cloud?";
        String message = isOfflineTab
                ? "Gỡ \"" + quiz.getTitle() + "\" khỏi bộ nhớ SQLite cục bộ? (Dữ liệu Cloud vẫn giữ nguyên)."
                : "Xóa vĩnh viễn \"" + quiz.getTitle() + "\" khỏi Cloud Firestore?";

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Hủy", null)
                .setPositiveButton(isOfflineTab ? "Gỡ Offline" : "Xóa", (dialog, which) -> {
                    if (isOfflineTab) {
                        offlineDbHelper.deleteOfflineQuiz(quiz.getId());
                        reloadOfflineCache();
                        applyFilterAndSearch();
                        Toast.makeText(this, "Đã gỡ bộ đề khỏi SQLite Offline.", Toast.LENGTH_SHORT).show();
                    } else {
                        FirebaseRepository.getInstance().deleteQuizSet(this, quiz.getId(),
                                new FirebaseRepository.DataCallback<Void>() {
                                    @Override
                                    public void onSuccess(Void unused) {
                                        cloudQuizSets.removeIf(q -> quiz.getId().equals(q.getId()));
                                        applyFilterAndSearch();
                                        Toast.makeText(MainActivity.this, "Đã xóa bộ đề thành công.", Toast.LENGTH_SHORT).show();
                                    }

                                    @Override
                                    public void onError(String err) {
                                        Toast.makeText(MainActivity.this, "Không thể xóa: " + err, Toast.LENGTH_LONG).show();
                                    }
                                });
                    }
                })
                .show();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Đăng xuất tài khoản")
                .setMessage("Bạn có chắc muốn đăng xuất khỏi QuizArena AI không?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất", (dialog, which) -> {
                    SocialAuthHelper.signOut(this);
                    Intent intent = new Intent(this, LoginActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .show();
    }
}
