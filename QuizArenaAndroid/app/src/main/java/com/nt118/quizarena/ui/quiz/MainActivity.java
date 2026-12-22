package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.QuizSetAdapter;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.arena.LobbyActivity;
import com.nt118.quizarena.ui.auth.LoginActivity;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.ui.common.CurvedArcCategoryBar;
import com.nt118.quizarena.utils.QuizValidator;
import com.nt118.quizarena.utils.SessionManager;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Trang chủ & Ngân hàng đề (MainActivity)
 * Giao diện hiện đại chuẩn VID_THAM_KHAO.mp4:
 * - Tiêu đề 2 sắc độ, thanh tìm kiếm mềm + vào nhanh phòng PIN 6 số
 * - Thanh chọn danh mục vòng cung bán nguyệt (CurvedArcCategoryBar)
 * - Lưới bộ đề 2 cột nền sáng mềm + Floating Jet-Black Pill Bottom Dock
 * ============================================================================
 */
public class MainActivity extends AppCompatActivity {

    private enum FilterMode {
        MINE, AI, ALL, OFFLINE, HARD
    }

    private QuizSetAdapter quizSetAdapter;
    private RecyclerView rvQuizSets;
    private TextView tvSectionTitle;
    private TextView tvQuizListSummary;
    private TextView tvQuizEmptyState;
    private TextView tvUserXpBadge;
    private MaterialButton btnToggleTheme;
    private CurvedArcCategoryBar arcCategoryBar;
    private View bottomDockView;
    private SessionManager sessionManager;
    private OfflineQuizDbHelper offlineDbHelper;

    private final List<QuizSet> cloudQuizSets = new ArrayList<>();
    private final List<QuizSet> offlineQuizSets = new ArrayList<>();
    private final Set<String> offlineQuizIds = new HashSet<>();

    private FilterMode currentFilter = FilterMode.ALL;
    private String currentSearchQuery = "";
    private String currentUserUid = "";
    private static String lastSyncedThemeUid = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        sessionManager = new SessionManager(this);
        offlineDbHelper = new OfflineQuizDbHelper(this);

        tvSectionTitle = findViewById(R.id.tvSectionTitle);
        tvQuizListSummary = findViewById(R.id.tvQuizListSummary);
        tvQuizEmptyState = findViewById(R.id.tvQuizEmptyState);
        tvUserXpBadge = findViewById(R.id.tvUserXpBadge);
        btnToggleTheme = findViewById(R.id.btnToggleThemeHome);
        arcCategoryBar = findViewById(R.id.arcCategoryBar);
        bottomDockView = findViewById(R.id.bottomNavView);

        setupEditorialHeadline();
        setupRecyclerView();
        setupCurvedCategoryArc();
        setupActions();

        BottomNavHelper.setup(this, bottomDockView, R.id.nav_home);
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavHelper.select(bottomDockView, R.id.nav_home);
        currentUserUid = SocialAuthHelper.resolvePlayerUid(this);
        bindHeader();
        reloadOfflineCache();
        applyFilterAndSearch(false);
        loadCloudQuizSets();
        syncSavedQuizzesFromCloud();
    }

    private void setupEditorialHeadline() {
        TextView tvHeadline = findViewById(R.id.tvHomeEditorialHeadline);
        String part1 = "Sẵn sàng? ";
        String part2 = "Học & Đấu.";
        SpannableString span = new SpannableString(part1 + part2);
        int inkPrimary = ContextCompat.getColor(this, R.color.ink_primary);
        int inkMuted = ContextCompat.getColor(this, R.color.ink_headline_muted);

        span.setSpan(new ForegroundColorSpan(inkPrimary), 0, part1.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.BOLD), 0, part1.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new ForegroundColorSpan(inkMuted), part1.length(), span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.NORMAL), part1.length(), span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvHeadline.setText(span);
    }

    private void bindHeader() {
        String displayName = SocialAuthHelper.resolveDisplayName(this);
        TextView tvWelcome = findViewById(R.id.tvWelcomeUser);
        TextView tvAvatar = findViewById(R.id.tvHomeAvatarInitial);

        tvWelcome.setText(displayName);
        tvAvatar.setText(String.valueOf(Character.toUpperCase(displayName.charAt(0))));
        btnToggleTheme.setText(sessionManager.isDarkMode() ? "☀️" : "🌙");

        FirebaseRepository.getInstance().fetchUserAccountState(this, currentUserUid,
                new FirebaseRepository.DataCallback<FirebaseRepository.UserAccountState>() {
                    @Override
                    public void onSuccess(FirebaseRepository.UserAccountState state) {
                        if (isFinishing() || isDestroyed() || state == null) return;
                        String formatted = NumberFormat.getIntegerInstance(Locale.US).format(state.totalScore);
                        tvUserXpBadge.setText("⚡ " + formatted + " XP");

                        if (state.darkMode != null && !currentUserUid.equals(lastSyncedThemeUid)) {
                            lastSyncedThemeUid = currentUserUid;
                            if (state.darkMode != sessionManager.isDarkMode()) {
                                sessionManager.setDarkMode(state.darkMode);
                                AppCompatDelegate.setDefaultNightMode(
                                        state.darkMode ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
                                );
                            }
                        }
                    }

                    @Override
                    public void onError(String message) {
                        // Giữ nguyên XP & giao diện đang hiển thị nếu tạm mất mạng
                    }
                });
    }

    private void setupRecyclerView() {
        rvQuizSets = findViewById(R.id.rvQuizSets);
        rvQuizSets.setLayoutManager(new GridLayoutManager(this, 2));
        rvQuizSets.addItemDecoration(new GridSpacingItemDecoration(2, dp(12)));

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

    private void setupCurvedCategoryArc() {
        List<CurvedArcCategoryBar.CategoryItem> categories = Arrays.asList(
                new CurvedArcCategoryBar.CategoryItem(
                        "MINE", "Của tôi", R.drawable.ic_input_person,
                        ContextCompat.getColor(this, R.color.arena_primary)),
                new CurvedArcCategoryBar.CategoryItem(
                        "AI", "Gemini AI", R.drawable.ic_nav_ai,
                        ContextCompat.getColor(this, R.color.brand_coral)),
                new CurvedArcCategoryBar.CategoryItem(
                        "ALL", "Tất cả", R.drawable.ic_category_all,
                        ContextCompat.getColor(this, R.color.ink_primary)),
                new CurvedArcCategoryBar.CategoryItem(
                        "OFFLINE", "Offline", R.drawable.ic_category_offline,
                        ContextCompat.getColor(this, R.color.arena_success)),
                new CurvedArcCategoryBar.CategoryItem(
                        "HARD", "Nâng cao", R.drawable.ic_nav_arena,
                        ContextCompat.getColor(this, R.color.arena_accent))
        );

        arcCategoryBar.setCategories(categories, 2, (index, item) -> {
            if ("MINE".equals(item.key)) {
                currentFilter = FilterMode.MINE;
            } else if ("AI".equals(item.key)) {
                currentFilter = FilterMode.AI;
            } else if ("OFFLINE".equals(item.key)) {
                currentFilter = FilterMode.OFFLINE;
                reloadOfflineCache();
            } else if ("HARD".equals(item.key)) {
                currentFilter = FilterMode.HARD;
            } else {
                currentFilter = FilterMode.ALL;
            }
            applyFilterAndSearch(true);
        });
    }

    private void setupActions() {
        btnToggleTheme.setOnClickListener(v -> {
            boolean nextDark = !sessionManager.isDarkMode();
            sessionManager.setDarkMode(nextDark);
            lastSyncedThemeUid = currentUserUid;
            FirebaseRepository.getInstance().saveUserDarkMode(this, currentUserUid, nextDark);
            AppCompatDelegate.setDefaultNightMode(
                    nextDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
        });

        findViewById(R.id.btnLogoutHome).setOnClickListener(v -> confirmLogout());
        findViewById(R.id.btnOpenPinDialog).setOnClickListener(v -> showQuickJoinPinDialog());

        EditText edtSearch = findViewById(R.id.edtSearchQuiz);
        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s != null ? s.toString().trim() : "";
                applyFilterAndSearch(false);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void showQuickJoinPinDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        container.setPadding(pad, dp(12), pad, dp(4));

        EditText edtPin = new EditText(this);
        edtPin.setHint("Nhập mã PIN 6 chữ số...");
        edtPin.setInputType(InputType.TYPE_CLASS_NUMBER);
        edtPin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        edtPin.setBackgroundResource(R.drawable.bg_pill_input);
        edtPin.setPadding(dp(16), dp(14), dp(16), dp(14));
        edtPin.setLetterSpacing(0.15f);
        edtPin.setTextColor(ContextCompat.getColor(this, R.color.ink_primary));
        edtPin.setHintTextColor(ContextCompat.getColor(this, R.color.ink_muted));
        container.addView(edtPin);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("⚔️ Vào phòng Đấu trường")
                .setMessage("Nhập mã PIN 6 số từ người tạo phòng để thi đấu trực tuyến.")
                .setView(container)
                .setNegativeButton("Đóng", null)
                .setPositiveButton("Vào Phòng →", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = edtPin.getText().toString().trim();
            if (!QuizValidator.isValidRoomPin(pin)) {
                edtPin.setError("Mã PIN phải gồm đúng 6 chữ số");
                return;
            }
            dialog.dismiss();
            Intent intent = new Intent(MainActivity.this, LobbyActivity.class);
            intent.putExtra("EXTRA_MODE", "JOIN");
            intent.putExtra("EXTRA_ROOM_PIN", pin);
            startActivity(intent);
        }));
        dialog.show();
    }

    private void reloadOfflineCache() {
        offlineQuizSets.clear();
        offlineQuizSets.addAll(offlineDbHelper.getAllOfflineQuizzes(currentUserUid));
        offlineQuizIds.clear();
        offlineQuizIds.addAll(offlineDbHelper.getOfflineQuizIds(currentUserUid));
    }

    /**
     * Đồng bộ danh sách bộ đề đã lưu của riêng tài khoản từ Cloud Firestore về SQLite cục bộ.
     */
    private void syncSavedQuizzesFromCloud() {
        final String uidSnapshot = currentUserUid;
        FirebaseRepository.getInstance().fetchUserSavedQuizzes(this, uidSnapshot,
                new FirebaseRepository.DataCallback<List<QuizSet>>() {
                    @Override
                    public void onSuccess(List<QuizSet> syncedList) {
                        if (isFinishing() || isDestroyed() || syncedList == null) return;
                        offlineDbHelper.mergeSyncedOfflineQuizzes(uidSnapshot, syncedList);
                        if (uidSnapshot.equals(currentUserUid)) {
                            reloadOfflineCache();
                            applyFilterAndSearch(false);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        // Khi không có mạng, giữ nguyên bộ nhớ đệm SQLite cục bộ
                    }
                });
    }

    private void loadCloudQuizSets() {
        FirebaseRepository.getInstance().fetchQuizSets(this, new FirebaseRepository.DataCallback<List<QuizSet>>() {
            @Override
            public void onSuccess(List<QuizSet> result) {
                cloudQuizSets.clear();
                if (result != null) {
                    cloudQuizSets.addAll(result);
                }
                applyFilterAndSearch(false);
            }

            @Override
            public void onError(String message) {
                if (currentFilter != FilterMode.OFFLINE) {
                    Toast.makeText(MainActivity.this,
                            "Không tải được đề Cloud (" + message + "). Chọn mục Offline trên vòng cung để học không cần mạng!",
                            Toast.LENGTH_SHORT).show();
                }
                applyFilterAndSearch(false);
            }
        });
    }

    private void applyFilterAndSearch(boolean animateTransition) {
        List<QuizSet> source = new ArrayList<>();
        String heading = "Ngân hàng bộ đề";

        if (currentFilter == FilterMode.OFFLINE) {
            heading = "Đã lưu Offline (SQLite)";
            source.addAll(offlineQuizSets);
        } else if (currentFilter == FilterMode.MINE) {
            heading = "Bộ đề của tôi";
            for (QuizSet quiz : cloudQuizSets) {
                if (quiz != null && currentUserUid.equals(quiz.getCreatorUid())) {
                    source.add(quiz);
                }
            }
        } else if (currentFilter == FilterMode.AI) {
            heading = "Bộ đề sinh bằng Gemini AI";
            for (QuizSet quiz : cloudQuizSets) {
                if (quiz != null && (quiz.isPublicQuiz() || currentUserUid.equals(quiz.getCreatorUid()))) {
                    String gen = quiz.getGeneratedBy() != null ? quiz.getGeneratedBy().toLowerCase(Locale.US) : "";
                    if (gen.contains("gemini") || gen.contains("fallback")) {
                        source.add(quiz);
                    }
                }
            }
        } else if (currentFilter == FilterMode.HARD) {
            heading = "Thử thách Nâng cao";
            for (QuizSet quiz : cloudQuizSets) {
                if (quiz != null && (quiz.isPublicQuiz() || currentUserUid.equals(quiz.getCreatorUid()))) {
                    if ("hard".equalsIgnoreCase(quiz.getDifficulty())) {
                        source.add(quiz);
                    }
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

        tvSectionTitle.setText(heading);
        tvQuizListSummary.setText("(" + filtered.size() + " bộ đề)");

        quizSetAdapter.updateState(offlineQuizIds, currentUserUid, currentFilter == FilterMode.OFFLINE);
        submitFilteredWithCrossfade(filtered, animateTransition);

        if (filtered.isEmpty()) {
            tvQuizEmptyState.setVisibility(View.VISIBLE);
            if (!queryLower.isEmpty()) {
                tvQuizEmptyState.setText("Không tìm thấy bộ đề nào khớp \"" + currentSearchQuery + "\".");
            } else if (currentFilter == FilterMode.OFFLINE) {
                tvQuizEmptyState.setText("Chưa có bộ đề lưu Offline.\nMở một bộ đề và bấm \"Lưu Offline (SQLite)\" để ôn tập không cần mạng!");
            } else if (currentFilter == FilterMode.MINE || currentFilter == FilterMode.AI) {
                tvQuizEmptyState.setText("Chưa có bộ đề nào trong mục này.\nBấm biểu tượng ✨ ở thanh dưới để dùng Gemini AI tạo đề từ PDF ngay!");
            } else if (currentFilter == FilterMode.HARD) {
                tvQuizEmptyState.setText("Chưa có bộ đề mức Khó.\nBạn có thể tạo bộ đề mức Khó bằng Gemini AI!");
            } else {
                tvQuizEmptyState.setText("Ngân hàng đề hiện chưa có dữ liệu.");
            }
        } else {
            tvQuizEmptyState.setVisibility(View.GONE);
        }
    }

    private void submitFilteredWithCrossfade(List<QuizSet> nextItems, boolean animate) {
        if (!animate) {
            quizSetAdapter.submitList(nextItems);
            rvQuizSets.setAlpha(1f);
            rvQuizSets.setTranslationY(0f);
            return;
        }
        rvQuizSets.animate().cancel();
        float offsetPx = dp(10);
        rvQuizSets.animate()
                .alpha(0f)
                .translationY(offsetPx * 0.5f)
                .setDuration(130L)
                .setInterpolator(new PathInterpolator(0.4f, 0f, 1f, 1f))
                .withEndAction(() -> {
                    quizSetAdapter.submitList(nextItems);
                    rvQuizSets.setTranslationY(offsetPx);
                    rvQuizSets.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setDuration(280L)
                            .setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f))
                            .start();
                })
                .start();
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
                ? "Gỡ \"" + quiz.getTitle() + "\" khỏi danh sách đã lưu (SQLite & tài khoản Firestore)?"
                : "Xóa vĩnh viễn \"" + quiz.getTitle() + "\" khỏi Cloud Firestore?";

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Hủy", null)
                .setPositiveButton(isOfflineTab ? "Gỡ đã lưu" : "Xóa", (dialog, which) -> {
                    if (isOfflineTab) {
                        offlineDbHelper.deleteOfflineQuiz(currentUserUid, quiz.getId());
                        FirebaseRepository.getInstance().deleteUserSavedQuiz(this, currentUserUid, quiz.getId(),
                                new FirebaseRepository.DataCallback<Void>() {
                                    @Override public void onSuccess(Void unused) { }
                                    @Override public void onError(String message) {
                                        if (!isFinishing()) Toast.makeText(MainActivity.this,
                                                "Đã gỡ trên thiết bị, chưa gỡ được trên Cloud: " + message,
                                                Toast.LENGTH_LONG).show();
                                    }
                                });
                        reloadOfflineCache();
                        applyFilterAndSearch(true);
                        Toast.makeText(this, "Đã gỡ bộ đề khỏi danh sách đã lưu.", Toast.LENGTH_SHORT).show();
                    } else {
                        FirebaseRepository.getInstance().deleteQuizSet(this, quiz.getId(),
                                new FirebaseRepository.DataCallback<Void>() {
                                    @Override
                                    public void onSuccess(Void unused) {
                                        offlineDbHelper.deleteOfflineQuiz(currentUserUid, quiz.getId());
                                        FirebaseRepository.getInstance().deleteUserSavedQuiz(
                                                MainActivity.this, currentUserUid, quiz.getId(), null);
                                        cloudQuizSets.removeIf(q -> quiz.getId().equals(q.getId()));
                                        reloadOfflineCache();
                                        applyFilterAndSearch(true);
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
                .setMessage("Bạn có chắc muốn đăng xuất khỏi Quiz Arena không?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất", (dialog, which) -> {
                    lastSyncedThemeUid = "";
                    SocialAuthHelper.signOut(this);
                    Intent intent = new Intent(this, LoginActivity.class);
                    intent.putExtra(LoginActivity.EXTRA_SKIP_ONBOARDING, true);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static final class GridSpacingItemDecoration extends RecyclerView.ItemDecoration {
        private final int spanCount;
        private final int spacingPx;

        GridSpacingItemDecoration(int spanCount, int spacingPx) {
            this.spanCount = spanCount;
            this.spacingPx = spacingPx;
        }

        @Override
        public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                                   @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
            int pos = parent.getChildAdapterPosition(view);
            if (pos == RecyclerView.NO_POSITION) return;
            int col = pos % spanCount;
            outRect.left = col * spacingPx / spanCount;
            outRect.right = spacingPx - (col + 1) * spacingPx / spanCount;
            if (pos >= spanCount) {
                outRect.top = spacingPx;
            }
        }
    }
}
