package com.nt118.quizarena.ui.quiz;

import android.content.res.ColorStateList;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.QuizSetAdapter;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.QuizCategoryCatalog;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.SearchHistoryManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Trang Tìm kiếm bộ đề riêng:
 * - Lưu lịch sử tìm kiếm gần đây theo tài khoản (tối đa 10 từ khóa)
 * - Đề xuất từ khóa tìm kiếm thông minh từ lịch sử & kho bộ đề hiện có
 * - Lọc trực tiếp bộ đề Cloud + Offline và mở chi tiết bộ đề
 */
public class SearchActivity extends AppCompatActivity {

    private EditText edtSearchInput;
    private View btnClearInput;
    private View layoutRecentSection;
    private ChipGroup chipGroupRecent;
    private View layoutSuggestionsSection;
    private ChipGroup chipGroupSuggestions;
    private View layoutResultHeader;
    private TextView tvResultCount;
    private RecyclerView rvResults;
    private TextView tvEmptyState;

    private SearchHistoryManager historyManager;
    private OfflineQuizDbHelper offlineDbHelper;
    private QuizSetAdapter quizAdapter;
    private QuizThemeCatalog.QuizTheme activeTheme;

    private String currentUserUid = "";
    private final List<QuizSet> allMergedQuizzes = new ArrayList<>();
    private final Set<String> offlineQuizIds = new LinkedHashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        currentUserUid = SocialAuthHelper.resolvePlayerUid(this);
        historyManager = new SearchHistoryManager(this);
        offlineDbHelper = new OfflineQuizDbHelper(this);

        bindViews();
        setupRecyclerView();
        setupActions();
        loadQuizzes();
        renderRecentChips();
        renderSuggestions("");

        edtSearchInput.requestFocus();
        edtSearchInput.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(edtSearchInput, InputMethodManager.SHOW_IMPLICIT);
        }, 120L);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activeTheme = ThemeBinder.applyOrRecreateIfChanged(this);
        quizAdapter.setActiveTheme(activeTheme);
        renderRecentChips();
        renderSuggestions(getCurrentQuery());
        loadQuizzes();
    }

    private void bindViews() {
        edtSearchInput = findViewById(R.id.edtSearchPageInput);
        btnClearInput = findViewById(R.id.btnSearchClearInput);
        layoutRecentSection = findViewById(R.id.layoutRecentSearchSection);
        chipGroupRecent = findViewById(R.id.chipGroupRecentSearches);
        layoutSuggestionsSection = findViewById(R.id.layoutSuggestionsSection);
        chipGroupSuggestions = findViewById(R.id.chipGroupSuggestions);
        layoutResultHeader = findViewById(R.id.layoutSearchResultHeader);
        tvResultCount = findViewById(R.id.tvSearchResultCount);
        rvResults = findViewById(R.id.rvSearchResults);
        tvEmptyState = findViewById(R.id.tvSearchEmptyState);
    }

    private void setupRecyclerView() {
        rvResults.setLayoutManager(new GridLayoutManager(this, 2));
        rvResults.addItemDecoration(new GridSpacingDecoration(2, dp(10)));
        quizAdapter = new QuizSetAdapter(quizSet -> {
            String currentQuery = edtSearchInput.getText() != null ? edtSearchInput.getText().toString().trim() : "";
            if (!currentQuery.isEmpty()) {
                historyManager.addQuery(currentUserUid, currentQuery);
                renderRecentChips();
            }
            Intent intent = new Intent(SearchActivity.this, QuizDetailActivity.class);
            intent.putExtra("EXTRA_QUIZ_SET", quizSet);
            intent.putExtra(QuizDetailActivity.EXTRA_OFFLINE_MODE, false);
            startActivity(intent);
        });
        rvResults.setAdapter(quizAdapter);
    }

    private void setupActions() {
        findViewById(R.id.btnSearchBack).setOnClickListener(v -> finish());

        btnClearInput.setOnClickListener(v -> {
            edtSearchInput.setText("");
            edtSearchInput.requestFocus();
        });

        findViewById(R.id.btnClearAllRecent).setOnClickListener(v -> {
            historyManager.clearAll(currentUserUid);
            renderRecentChips();
            renderSuggestions(getCurrentQuery());
        });

        edtSearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = getCurrentQuery();
                if (!q.isEmpty()) {
                    historyManager.addQuery(currentUserUid, q);
                    renderRecentChips();
                }
                performSearch(q);
                return true;
            }
            return false;
        });

        edtSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s != null ? s.toString().trim() : "";
                btnClearInput.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                renderSuggestions(q);
                performSearch(q);
            }

            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void loadQuizzes() {
        List<QuizSet> offlineList = offlineDbHelper.getAllOfflineQuizzes(currentUserUid);
        offlineQuizIds.clear();
        offlineQuizIds.addAll(offlineDbHelper.getOfflineQuizIds(currentUserUid));
        mergeAndRefresh(offlineList, null);

        FirebaseRepository.getInstance().fetchQuizSets(this, new FirebaseRepository.DataCallback<List<QuizSet>>() {
            @Override
            public void onSuccess(List<QuizSet> cloudList) {
                if (isFinishing() || isDestroyed()) return;
                mergeAndRefresh(offlineList, cloudList);
            }

            @Override
            public void onError(String message) {
                // Vẫn dùng danh sách bộ đề Offline đã tải cục bộ
            }
        });
    }

    private void mergeAndRefresh(List<QuizSet> offlineList, List<QuizSet> cloudList) {
        Map<String, QuizSet> byId = new LinkedHashMap<>();
        if (cloudList != null) {
            for (QuizSet q : cloudList) {
                if (q != null && isVisibleToUser(q) && q.getId() != null) {
                    byId.put(q.getId(), q);
                }
            }
        }
        if (offlineList != null) {
            for (QuizSet q : offlineList) {
                if (q != null && q.getId() != null && !byId.containsKey(q.getId())) {
                    byId.put(q.getId(), q);
                }
            }
        }
        allMergedQuizzes.clear();
        allMergedQuizzes.addAll(byId.values());
        quizAdapter.updateState(offlineQuizIds, currentUserUid, false);
        renderSuggestions(getCurrentQuery());
        performSearch(getCurrentQuery());
    }

    private boolean isVisibleToUser(QuizSet q) {
        return q.isPublicQuiz()
                || (currentUserUid != null && !currentUserUid.isEmpty() && currentUserUid.equals(q.getCreatorUid()));
    }

    private void renderRecentChips() {
        List<String> recent = historyManager.getRecentQueries(currentUserUid);
        chipGroupRecent.removeAllViews();
        if (recent.isEmpty()) {
            layoutRecentSection.setVisibility(View.GONE);
            return;
        }
        layoutRecentSection.setVisibility(View.VISIBLE);
        for (String term : recent) {
            Chip chip = createEditorialChip(term, true);
            chip.setOnClickListener(v -> applyQuery(term, true));
            chip.setOnCloseIconClickListener(v -> {
                historyManager.removeQuery(currentUserUid, term);
                renderRecentChips();
                renderSuggestions(getCurrentQuery());
            });
            chipGroupRecent.addView(chip);
        }
    }

    private void renderSuggestions(String currentQuery) {
        String lower = currentQuery == null ? "" : currentQuery.trim().toLowerCase(Locale.ROOT);
        Set<String> suggestions = new LinkedHashSet<>();

        // Ưu tiên gợi ý khớp từ lịch sử tìm kiếm gần đây
        for (String recent : historyManager.getRecentQueries(currentUserUid)) {
            if (!lower.isEmpty() && recent.toLowerCase(Locale.ROOT).contains(lower)
                    && !recent.equalsIgnoreCase(currentQuery)) {
                suggestions.add(recent);
            }
        }

        // Đề xuất các chủ đề chuẩn từ danh mục để tìm kiếm nhanh 50+ bộ đề
        for (String category : QuizCategoryCatalog.getAllCategories()) {
            if (suggestions.size() >= 10) break;
            if (lower.isEmpty() || category.toLowerCase(Locale.ROOT).contains(lower)) {
                suggestions.add(category);
            }
        }

        // Bổ sung gợi ý từ tên bộ đề khớp nếu người dùng đang gõ
        if (!lower.isEmpty()) {
            for (QuizSet q : allMergedQuizzes) {
                if (q.getTitle() != null && !q.getTitle().trim().isEmpty()) {
                    String shortTitle = shortenTopic(q.getTitle().trim());
                    if (shortTitle.toLowerCase(Locale.ROOT).contains(lower)) {
                        suggestions.add(shortTitle);
                    }
                }
                if (suggestions.size() >= 10) break;
            }
        }

        chipGroupSuggestions.removeAllViews();
        if (suggestions.isEmpty()) {
            layoutSuggestionsSection.setVisibility(View.GONE);
            return;
        }
        layoutSuggestionsSection.setVisibility(View.VISIBLE);
        for (String s : suggestions) {
            Chip chip = createEditorialChip(s, false);
            chip.setOnClickListener(v -> applyQuery(s, true));
            chipGroupSuggestions.addView(chip);
        }
    }

    private Chip createEditorialChip(String text, boolean closable) {
        Chip chip = new Chip(this);
        chip.setText(text);
        chip.setCloseIconVisible(closable);
        chip.setCheckable(false);
        chip.setTextSize(12.5f);
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        chip.setTextColor(atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(this, R.color.ink_primary));
        chip.setChipBackgroundColor(ColorStateList.valueOf(
                atmo ? activeTheme.pillSurfaceColor : ContextCompat.getColor(this, R.color.surface_card_soft)));
        chip.setChipStrokeColor(ColorStateList.valueOf(
                atmo ? activeTheme.cardStrokeColor : ContextCompat.getColor(this, R.color.surface_card_stroke)));
        if (closable && atmo) {
            chip.setCloseIconTint(ColorStateList.valueOf(activeTheme.textSecondaryColor));
        }
        chip.setChipStrokeWidth(dp(1));
        chip.setChipCornerRadius(dp(16));
        return chip;
    }

    private String shortenTopic(String title) {
        String cleaned = title.replaceAll("\\[.*?\\]", "").trim();
        int colonIdx = cleaned.indexOf(':');
        if (colonIdx > 3 && colonIdx < 24) {
            cleaned = cleaned.substring(0, colonIdx).trim();
        }
        if (cleaned.length() > 24) {
            cleaned = cleaned.substring(0, 24).trim();
        }
        return cleaned;
    }

    private void applyQuery(String query, boolean saveToHistory) {
        if (query == null || query.trim().isEmpty()) return;
        String trimmed = query.trim();
        if (saveToHistory) {
            historyManager.addQuery(currentUserUid, trimmed);
            renderRecentChips();
        }
        edtSearchInput.setText(trimmed);
        edtSearchInput.setSelection(trimmed.length());
        performSearch(trimmed);
    }

    private void performSearch(String query) {
        String lower = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) {
            layoutResultHeader.setVisibility(View.GONE);
            tvEmptyState.setVisibility(View.GONE);
            quizAdapter.submitList(new ArrayList<>());
            return;
        }

        List<QuizSet> matches = new ArrayList<>();
        for (QuizSet q : allMergedQuizzes) {
            String title = q.getTitle() != null ? q.getTitle().toLowerCase(Locale.ROOT) : "";
            String desc = q.getDescription() != null ? q.getDescription().toLowerCase(Locale.ROOT) : "";
            String cat = q.getCategory() != null ? q.getCategory().toLowerCase(Locale.ROOT) : "";
            String creator = q.getCreatorName() != null ? q.getCreatorName().toLowerCase(Locale.ROOT) : "";
            String diff = q.getDifficulty() != null ? q.getDifficulty().toLowerCase(Locale.ROOT) : "";
            String diffVi = "easy".equals(diff) ? "dễ" : ("hard".equals(diff) ? "khó" : "trung bình");
            String source = q.getGeneratedBy() != null ? q.getGeneratedBy().toLowerCase(Locale.ROOT) : "";
            boolean isOff = q.getId() != null && offlineQuizIds.contains(q.getId());

            if (title.contains(lower) || desc.contains(lower) || cat.contains(lower)
                    || creator.contains(lower)
                    || diff.contains(lower) || diffVi.contains(lower)
                    || source.contains(lower) || (isOff && ("offline".contains(lower) || "đã lưu".contains(lower)))) {
                matches.add(q);
            }
        }

        layoutResultHeader.setVisibility(View.VISIBLE);
        tvResultCount.setText(matches.size() + " bộ đề");
        quizAdapter.submitList(matches);
        tvEmptyState.setVisibility(matches.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String getCurrentQuery() {
        return edtSearchInput.getText() != null ? edtSearchInput.getText().toString().trim() : "";
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static final class GridSpacingDecoration extends RecyclerView.ItemDecoration {
        private final int spanCount;
        private final int spacingPx;

        GridSpacingDecoration(int spanCount, int spacingPx) {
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
            if (pos >= spanCount) outRect.top = spacingPx;
        }
    }
}
