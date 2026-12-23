package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.firestore.DocumentSnapshot;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.QuizSetAdapter;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.ui.auth.ProfileActivity;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.ui.common.CurvedArcCategoryBar;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.AvatarHelper;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.SessionManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Trang chủ & Ngân hàng đề (MainActivity)
 * Giao diện tối giản & hiện đại:
 * - Header tinh gọn: Avatar con vật (bấm mở Hồ sơ) + Dark Mode + Tìm kiếm riêng
 * - Thanh chọn danh mục vòng cung bán nguyệt (CurvedArcCategoryBar)
 * - Lưới bộ đề 2 cột nền sáng mềm + Floating Jet-Black Pill Bottom Dock (5 tab)
 * ============================================================================
 */
public class MainActivity extends AppCompatActivity {

    private enum FilterMode {
        MINE, AI, ALL, OFFLINE, HARD
    }

    private QuizSetAdapter quizSetAdapter;
    private NestedScrollView scrollHomeRoot;
    private RecyclerView rvQuizSets;
    private View layoutHomeLoadMore;
    private View progressHomeLoadMore;
    private TextView tvHomeLoadMoreStatus;
    private TextView tvSectionTitle;
    private TextView tvQuizListSummary;
    private TextView tvQuizEmptyState;
    private MaterialCardView cardHomeAvatar;
    private TextView tvHomeAvatarInitial;
    private ImageView ivHomeAvatarPhoto;
    private ImageButton btnToggleTheme;
    private ImageButton btnOpenSearchHome;
    private TextView tvHeadline;
    private CurvedArcCategoryBar arcCategoryBar;
    private View bottomDockView;
    private SessionManager sessionManager;
    private OfflineQuizDbHelper offlineDbHelper;

    private final List<QuizSet> cloudQuizSets = new ArrayList<>();
    private final List<QuizSet> offlineQuizSets = new ArrayList<>();
    private final Set<String> offlineQuizIds = new HashSet<>();
    private final List<QuizSet> displayedItems = new ArrayList<>();
    private final Set<String> displayedItemIds = new HashSet<>();

    private FilterMode currentFilter = FilterMode.ALL;
    private String currentUserUid = "";
    private DocumentSnapshot lastCloudCursor = null;
    private boolean hasMoreCloudPages = false;
    private boolean isLoadingCloudPage = false;
    private int activeCloudRequestToken = 0;
    private static String lastSyncedThemeUid = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        sessionManager = new SessionManager(this);
        offlineDbHelper = new OfflineQuizDbHelper(this);

        scrollHomeRoot = findViewById(R.id.scrollHomeRoot);
        layoutHomeLoadMore = findViewById(R.id.layoutHomeLoadMore);
        progressHomeLoadMore = findViewById(R.id.progressHomeLoadMore);
        tvHomeLoadMoreStatus = findViewById(R.id.tvHomeLoadMoreStatus);
        tvSectionTitle = findViewById(R.id.tvSectionTitle);
        tvQuizListSummary = findViewById(R.id.tvQuizListSummary);
        tvQuizEmptyState = findViewById(R.id.tvQuizEmptyState);
        cardHomeAvatar = findViewById(R.id.cardHomeAvatar);
        tvHomeAvatarInitial = findViewById(R.id.tvHomeAvatarInitial);
        ivHomeAvatarPhoto = findViewById(R.id.ivHomeAvatarPhoto);
        btnToggleTheme = findViewById(R.id.btnToggleThemeHome);
        btnOpenSearchHome = findViewById(R.id.btnOpenSearchHome);
        tvHeadline = findViewById(R.id.tvHomeEditorialHeadline);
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
        applyActiveQuizTheme();
        bindHeader();
        reloadOfflineCache();
        applyFilterAndSearch(false);
        if (currentFilter != FilterMode.OFFLINE) {
            loadCloudPage(true);
        }
        syncSavedQuizzesFromCloud();
    }

    private void applyActiveQuizTheme() {
        QuizThemeCatalog.QuizTheme theme = ThemeBinder.applyOrRecreateIfChanged(this);
        arcCategoryBar.applyQuizTheme(theme);
        quizSetAdapter.setActiveTheme(theme);
        setupEditorialHeadline(theme);

        if (theme.atmospheric) {
            tvSectionTitle.setTextColor(theme.textPrimaryColor);
            tvQuizListSummary.setTextColor(theme.textSecondaryColor);
            tvHomeLoadMoreStatus.setTextColor(theme.textSecondaryColor);
            ThemeBinder.styleBackdropIconButton(btnToggleTheme, theme);
            ThemeBinder.styleBackdropIconButton(btnOpenSearchHome, theme);
        } else {
            tvSectionTitle.setTextColor(ContextCompat.getColor(this, R.color.ink_primary));
            tvQuizListSummary.setTextColor(ContextCompat.getColor(this, R.color.ink_muted));
            tvHomeLoadMoreStatus.setTextColor(ContextCompat.getColor(this, R.color.ink_muted));
            int inkPrimary = ContextCompat.getColor(this, R.color.ink_primary);
            btnToggleTheme.setBackgroundTintList(null);
            btnToggleTheme.setImageTintList(android.content.res.ColorStateList.valueOf(inkPrimary));
            btnOpenSearchHome.setBackgroundTintList(null);
            btnOpenSearchHome.setImageTintList(android.content.res.ColorStateList.valueOf(inkPrimary));
        }
    }

    private void setupEditorialHeadline() {
        setupEditorialHeadline(QuizThemeCatalog.resolve(sessionManager.getGameThemeId(), sessionManager.isDarkMode()));
    }

    private void setupEditorialHeadline(QuizThemeCatalog.QuizTheme theme) {
        String part1 = "Sẵn sàng? ";
        String part2 = "Học & Đấu.";
        SpannableString span = new SpannableString(part1 + part2);
        boolean atmo = theme != null && theme.atmospheric;
        int inkPrimary = atmo ? theme.textPrimaryColor : ContextCompat.getColor(this, R.color.ink_primary);
        int inkMuted = atmo ? theme.textSecondaryColor : ContextCompat.getColor(this, R.color.ink_headline_muted);

        span.setSpan(new ForegroundColorSpan(inkPrimary), 0, part1.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.BOLD), 0, part1.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new ForegroundColorSpan(inkMuted), part1.length(), span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new StyleSpan(Typeface.NORMAL), part1.length(), span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvHeadline.setText(span);
    }

    private void bindHeader() {
        boolean isDark = sessionManager.isDarkMode();
        String avatarKey = AvatarHelper.resolveStoredAvatarKey(this);
        AvatarHelper.bindAvatar(tvHomeAvatarInitial, ivHomeAvatarPhoto, cardHomeAvatar,
                avatarKey, currentUserUid, isDark);
        btnToggleTheme.setImageResource(isDark ? R.drawable.ic_sun : R.drawable.ic_moon);

        FirebaseRepository.getInstance().fetchUserAccountState(this, currentUserUid,
                new FirebaseRepository.DataCallback<FirebaseRepository.UserAccountState>() {
                    @Override
                    public void onSuccess(FirebaseRepository.UserAccountState state) {
                        if (isFinishing() || isDestroyed() || state == null) return;

                        if (AvatarHelper.isValidStoredAvatar(state.avatarUrl)) {
                            UserProfile cur = sessionManager.getCurrentUser();
                            if (cur != null && !state.avatarUrl.equals(cur.getAvatarUrl())) {
                                cur.setAvatarUrl(state.avatarUrl);
                                sessionManager.saveUser(cur);
                            }
                            AvatarHelper.bindAvatar(
                                    tvHomeAvatarInitial,
                                    ivHomeAvatarPhoto,
                                    cardHomeAvatar,
                                    state.avatarUrl,
                                    currentUserUid,
                                    sessionManager.isDarkMode()
                            );
                        }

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
                        // Giữ nguyên giao diện đang hiển thị nếu tạm mất mạng
                    }
                });
    }

    private void setupRecyclerView() {
        rvQuizSets = findViewById(R.id.rvQuizSets);
        rvQuizSets.setLayoutManager(new GridLayoutManager(this, 2));
        rvQuizSets.addItemDecoration(new GridSpacingItemDecoration(2, dp(10)));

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

        // Cuộn sâu xuống gần cuối trang -> tự động tải tiếp 20 bộ đề kế tiếp mượt mà
        scrollHomeRoot.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    if (scrollY <= oldScrollY) return;
                    if (currentFilter == FilterMode.OFFLINE || currentFilter == FilterMode.MINE) return;
                    if (!hasMoreCloudPages || isLoadingCloudPage) return;
                    View child = v.getChildAt(0);
                    if (child == null) return;
                    int distanceToBottom = child.getMeasuredHeight() - (scrollY + v.getMeasuredHeight());
                    if (distanceToBottom <= dp(280)) {
                        loadCloudPage(false);
                    }
                });

        layoutHomeLoadMore.setOnClickListener(v -> {
            if (hasMoreCloudPages && !isLoadingCloudPage && currentFilter != FilterMode.OFFLINE) {
                loadCloudPage(false);
            }
        });
    }

    private void setupCurvedCategoryArc() {
        List<CurvedArcCategoryBar.CategoryItem> categories = Arrays.asList(
                new CurvedArcCategoryBar.CategoryItem("ALL", "Tất cả", R.drawable.ic_category_all, 0),
                new CurvedArcCategoryBar.CategoryItem("OFFLINE", "Đã lưu", R.drawable.ic_category_offline, 0),
                new CurvedArcCategoryBar.CategoryItem("MINE", "Của tôi", R.drawable.ic_input_person, 0),
                new CurvedArcCategoryBar.CategoryItem("AI", "Đề AI", R.drawable.ic_nav_ai, 0),
                new CurvedArcCategoryBar.CategoryItem("HARD", "Nâng cao", R.drawable.ic_flame, 0)
        );

        arcCategoryBar.setCategories(categories, 0, (index, item) -> {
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
            cloudQuizSets.clear();
            lastCloudCursor = null;
            hasMoreCloudPages = false;
            isLoadingCloudPage = false;
            activeCloudRequestToken++;
            applyFilterAndSearch(true);
            if (currentFilter != FilterMode.OFFLINE) {
                loadCloudPage(true);
            }
        });
    }

    private void setupActions() {
        cardHomeAvatar.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, ProfileActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        btnToggleTheme.setOnClickListener(v -> {
            boolean nextDark = !sessionManager.isDarkMode();
            sessionManager.setDarkMode(nextDark);
            lastSyncedThemeUid = currentUserUid;
            FirebaseRepository.getInstance().saveUserDarkMode(this, currentUserUid, nextDark);
            AppCompatDelegate.setDefaultNightMode(
                    nextDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
        });

        findViewById(R.id.btnOpenSearchHome).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SearchActivity.class)));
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

    private void loadCloudPage(boolean reset) {
        if (currentFilter == FilterMode.OFFLINE) {
            updateLoadMoreFooter();
            return;
        }
        if (!reset && (isLoadingCloudPage || !hasMoreCloudPages)) {
            return;
        }
        final int token = reset ? ++activeCloudRequestToken : activeCloudRequestToken;
        final DocumentSnapshot cursor = reset ? null : lastCloudCursor;
        isLoadingCloudPage = true;
        updateLoadMoreFooter();

        FirebaseRepository.getInstance().fetchQuizSetsByFilter(
                this,
                currentFilter.name(),
                currentUserUid,
                cursor,
                FirebaseRepository.DEFAULT_PAGE_SIZE,
                new FirebaseRepository.DataCallback<FirebaseRepository.QuizPageResult>() {
                    @Override
                    public void onSuccess(FirebaseRepository.QuizPageResult page) {
                        if (isFinishing() || isDestroyed() || token != activeCloudRequestToken) return;
                        isLoadingCloudPage = false;
                        if (reset) {
                            cloudQuizSets.clear();
                        }
                        List<QuizSet> incoming = page != null ? page.quizzes : new ArrayList<>();
                        Set<String> existingCloudIds = new HashSet<>();
                        for (QuizSet q : cloudQuizSets) {
                            if (q != null && q.getId() != null) existingCloudIds.add(q.getId());
                        }
                        List<QuizSet> uniqueIncoming = new ArrayList<>();
                        for (QuizSet q : incoming) {
                            if (q != null && q.getId() != null && existingCloudIds.add(q.getId())) {
                                cloudQuizSets.add(q);
                                uniqueIncoming.add(q);
                            }
                        }
                        lastCloudCursor = page != null ? page.lastVisible : cursor;
                        hasMoreCloudPages = page != null && page.hasMore;

                        if (reset) {
                            applyFilterAndSearch(false);
                        } else {
                            appendFilteredCloudItems(uniqueIncoming);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed() || token != activeCloudRequestToken) return;
                        isLoadingCloudPage = false;
                        hasMoreCloudPages = false;
                        if (reset) {
                            // Tắt mạng -> xóa sạch danh sách kho đề Online, chỉ giữ lại các đề người dùng đã lưu về máy (SQLite)
                            cloudQuizSets.clear();
                            applyFilterAndSearch(false);
                        } else {
                            updateLoadMoreFooter();
                        }
                    }
                }
        );
    }

    private void appendFilteredCloudItems(List<QuizSet> newlyFetched) {
        List<QuizSet> toAppend = new ArrayList<>();
        for (QuizSet quiz : newlyFetched) {
            if (quiz == null || quiz.getId() == null) continue;
            if (!(quiz.isPublicQuiz() || currentUserUid.equals(quiz.getCreatorUid()))) continue;
            if (displayedItemIds.add(quiz.getId())) {
                displayedItems.add(quiz);
                toAppend.add(quiz);
            }
        }
        if (!toAppend.isEmpty()) {
            quizSetAdapter.updateState(offlineQuizIds, currentUserUid, false);
            quizSetAdapter.appendItems(toAppend);
            tvQuizEmptyState.setVisibility(View.GONE);
        }
        updateSummaryAndFooter(false);
    }

    private void updateSummaryAndFooter(boolean isOfflineNow) {
        if (currentFilter == FilterMode.ALL && !isOfflineNow) {
            tvQuizListSummary.setText(FirebaseRepository.formatAllTabCountLabel(
                    displayedItems.size(), true, hasMoreCloudPages));
        } else if ((currentFilter == FilterMode.AI || currentFilter == FilterMode.HARD)
                && !isOfflineNow && hasMoreCloudPages && displayedItems.size() > 0) {
            tvQuizListSummary.setText(displayedItems.size() + "+ bộ đề");
        } else {
            tvQuizListSummary.setText(displayedItems.size() + " bộ đề");
        }
        updateLoadMoreFooter();
    }

    private void updateLoadMoreFooter() {
        if (layoutHomeLoadMore == null) return;
        boolean canPaginate = currentFilter != FilterMode.OFFLINE && currentFilter != FilterMode.MINE;
        if (!canPaginate || displayedItems.isEmpty()) {
            layoutHomeLoadMore.setVisibility(View.GONE);
            return;
        }
        if (isLoadingCloudPage) {
            layoutHomeLoadMore.setVisibility(View.VISIBLE);
            progressHomeLoadMore.setVisibility(View.VISIBLE);
            tvHomeLoadMoreStatus.setText("Đang tải thêm bộ đề...");
        } else if (hasMoreCloudPages) {
            layoutHomeLoadMore.setVisibility(View.VISIBLE);
            progressHomeLoadMore.setVisibility(View.GONE);
            tvHomeLoadMoreStatus.setText("Lướt tiếp hoặc chạm để tải thêm");
        } else {
            layoutHomeLoadMore.setVisibility(View.GONE);
        }
    }

    private void applyFilterAndSearch(boolean animateTransition) {
        List<QuizSet> source = new ArrayList<>();
        boolean isOfflineNow = !FirebaseRepository.getInstance().isNetworkAvailable(this) && cloudQuizSets.isEmpty();
        String heading = isOfflineNow ? "Bộ đề đã lưu (Ngoại tuyến)" : "Kho đề Online";

        if (currentFilter == FilterMode.OFFLINE) {
            heading = "Bộ đề đã lưu Offline";
            source.addAll(offlineQuizSets);
        } else if (currentFilter == FilterMode.MINE) {
            heading = "Bộ đề của tôi";
            List<QuizSet> pool = isOfflineNow ? offlineQuizSets : cloudQuizSets;
            for (QuizSet quiz : pool) {
                if (quiz != null && currentUserUid.equals(quiz.getCreatorUid())) {
                    source.add(quiz);
                }
            }
        } else if (currentFilter == FilterMode.AI) {
            heading = "Bộ đề tạo bằng AI";
            List<QuizSet> pool = isOfflineNow ? offlineQuizSets : cloudQuizSets;
            for (QuizSet quiz : pool) {
                if (quiz != null && (quiz.isPublicQuiz() || currentUserUid.equals(quiz.getCreatorUid()))) {
                    String gen = quiz.getGeneratedBy() != null ? quiz.getGeneratedBy().toLowerCase(Locale.US) : "";
                    if (gen.contains("ai") || gen.contains("gemini") || gen.contains("fallback")) {
                        source.add(quiz);
                    }
                }
            }
        } else if (currentFilter == FilterMode.HARD) {
            heading = "Thử thách Nâng cao";
            List<QuizSet> pool = isOfflineNow ? offlineQuizSets : cloudQuizSets;
            for (QuizSet quiz : pool) {
                if (quiz != null && (quiz.isPublicQuiz() || currentUserUid.equals(quiz.getCreatorUid()))) {
                    if ("hard".equalsIgnoreCase(quiz.getDifficulty())) {
                        source.add(quiz);
                    }
                }
            }
        } else {
            // Mục Tất cả: khi có mạng gộp Kho Online + Đã lưu; khi tắt mạng CHỈ hiện Đã lưu (không hiện đề Online chưa lưu)
            Set<String> seenIds = new HashSet<>();
            for (QuizSet quiz : offlineQuizSets) {
                if (quiz != null && quiz.getId() != null && seenIds.add(quiz.getId())) {
                    source.add(quiz);
                }
            }
            if (!isOfflineNow) {
                for (QuizSet quiz : cloudQuizSets) {
                    if (quiz != null && quiz.getId() != null
                            && (quiz.isPublicQuiz() || currentUserUid.equals(quiz.getCreatorUid()))
                            && seenIds.add(quiz.getId())) {
                        source.add(quiz);
                    }
                }
            }
        }

        displayedItems.clear();
        displayedItemIds.clear();
        for (QuizSet item : source) {
            if (item != null && item.getId() != null && displayedItemIds.add(item.getId())) {
                displayedItems.add(item);
            }
        }

        tvSectionTitle.setText(heading);
        updateSummaryAndFooter(isOfflineNow);

        quizSetAdapter.updateState(offlineQuizIds, currentUserUid, currentFilter == FilterMode.OFFLINE);
        submitFilteredWithCrossfade(new ArrayList<>(displayedItems), animateTransition);

        if (displayedItems.isEmpty()) {
            tvQuizEmptyState.setVisibility(View.VISIBLE);
            if (isOfflineNow) {
                tvQuizEmptyState.setText("Đang tắt mạng — chỉ hiển thị bộ đề bạn đã lưu về máy.\nHãy bật mạng để khám phá kho 200+ bộ đề Online và lưu về học Offline.");
            } else if (currentFilter == FilterMode.OFFLINE) {
                tvQuizEmptyState.setText("Chưa có bộ đề đã lưu.\nMở một bộ đề từ Kho Online và bấm \"Lưu về máy\" để học Offline hoặc tạo phòng thi.");
            } else if (currentFilter == FilterMode.MINE || currentFilter == FilterMode.AI) {
                tvQuizEmptyState.setText("Chưa có bộ đề nào trong mục này.\nMở tab Tạo đề ở thanh dưới để tự tạo hoặc dùng AI sinh câu hỏi.");
            } else if (currentFilter == FilterMode.HARD) {
                tvQuizEmptyState.setText("Chưa có bộ đề mức Khó.");
            } else {
                tvQuizEmptyState.setText("Kho đề đang tải hoặc chưa có dữ liệu.");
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
