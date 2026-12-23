package com.nt118.quizarena.ui.arena;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.ui.quiz.AiGenerateActivity;
import com.nt118.quizarena.ui.quiz.MainActivity;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.QuizValidator;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Màn hình Đấu Trường riêng biệt (thay cho hộp thoại popup chọn option):
 * - Nhập mã PIN 6 số để tham gia phòng thi đấu thời gian thực
 * - Chọn bộ đề đã lưu về máy để mở phòng làm Chủ phòng (Host)
 * - Áp dụng đồng bộ 5 chủ đề khí quyển (ThemeBinder)
 */
public class ArenaHubActivity extends AppCompatActivity {

    private View bottomDockView;
    private EditText edtJoinPin;
    private TextView tvArenaXp;
    private TextView tvSavedCount;
    private RecyclerView rvSavedQuizzes;
    private MaterialCardView cardJoinPin;
    private MaterialCardView cardEmptySaved;
    private OfflineQuizDbHelper offlineDbHelper;
    private SavedHostQuizAdapter adapter;
    private QuizThemeCatalog.QuizTheme activeTheme;
    private String currentUserUid = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_arena_hub);

        offlineDbHelper = new OfflineQuizDbHelper(this);
        bottomDockView = findViewById(R.id.bottomNavView);
        edtJoinPin = findViewById(R.id.edtArenaJoinPin);
        tvArenaXp = findViewById(R.id.tvArenaHubXp);
        tvSavedCount = findViewById(R.id.tvArenaSavedCount);
        rvSavedQuizzes = findViewById(R.id.rvArenaSavedQuizzes);
        cardJoinPin = findViewById(R.id.cardArenaJoinPin);
        cardEmptySaved = findViewById(R.id.cardArenaEmptySaved);

        rvSavedQuizzes.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SavedHostQuizAdapter(this::launchHostLobby);
        rvSavedQuizzes.setAdapter(adapter);

        setupActions();
        BottomNavHelper.setup(this, bottomDockView, R.id.nav_arena);
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavHelper.select(bottomDockView, R.id.nav_arena);
        currentUserUid = SocialAuthHelper.resolvePlayerUid(this);
        applyActiveTheme();
        loadSavedQuizzes();
        loadArenaXp();
    }

    private void setupActions() {
        findViewById(R.id.btnArenaJoinNow).setOnClickListener(v -> attemptJoinByPin());
        edtJoinPin.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                attemptJoinByPin();
                return true;
            }
            return false;
        });

        findViewById(R.id.btnArenaXpBadge).setOnClickListener(v -> {
            Intent intent = new Intent(this, HistoryActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        findViewById(R.id.btnArenaBrowseBank).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        findViewById(R.id.btnArenaCreateQuiz).setOnClickListener(v -> {
            Intent intent = new Intent(this, AiGenerateActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });
    }

    private void applyActiveTheme() {
        activeTheme = ThemeBinder.applyOrRecreateIfChanged(this);
        adapter.setActiveTheme(activeTheme);
        if (activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.styleBackdropText(findViewById(R.id.tvArenaHubTitle), activeTheme, false);
            ThemeBinder.styleBackdropText(findViewById(R.id.tvArenaHostHeading), activeTheme, false);
            ThemeBinder.styleBackdropText(tvSavedCount, activeTheme, true);
            ThemeBinder.styleGlassCard(cardJoinPin, activeTheme);
            ThemeBinder.styleGlassCard(cardEmptySaved, activeTheme);
            ((TextView) findViewById(R.id.tvArenaJoinTitle)).setTextColor(activeTheme.textPrimaryColor);
            ((TextView) findViewById(R.id.tvArenaEmptyTitle)).setTextColor(activeTheme.textPrimaryColor);
            ((TextView) findViewById(R.id.tvArenaEmptyBody)).setTextColor(activeTheme.textSecondaryColor);
        } else {
            int primary = ContextCompat.getColor(this, R.color.ink_primary);
            int secondary = ContextCompat.getColor(this, R.color.ink_secondary);
            int muted = ContextCompat.getColor(this, R.color.ink_muted);
            ((TextView) findViewById(R.id.tvArenaHubTitle)).setTextColor(primary);
            ((TextView) findViewById(R.id.tvArenaHostHeading)).setTextColor(primary);
            tvSavedCount.setTextColor(muted);
            cardJoinPin.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface_card_soft));
            cardJoinPin.setStrokeColor(ContextCompat.getColor(this, R.color.surface_card_stroke));
            cardEmptySaved.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface_card_soft));
            cardEmptySaved.setStrokeColor(ContextCompat.getColor(this, R.color.surface_card_stroke));
            ((TextView) findViewById(R.id.tvArenaJoinTitle)).setTextColor(primary);
            ((TextView) findViewById(R.id.tvArenaEmptyTitle)).setTextColor(primary);
            ((TextView) findViewById(R.id.tvArenaEmptyBody)).setTextColor(secondary);
        }
    }

    private void loadSavedQuizzes() {
        List<QuizSet> saved = offlineDbHelper.getAllOfflineQuizzes(currentUserUid);
        tvSavedCount.setText(saved.size() + " bộ đề");
        adapter.submitList(saved);
        if (saved.isEmpty()) {
            rvSavedQuizzes.setVisibility(View.GONE);
            cardEmptySaved.setVisibility(View.VISIBLE);
        } else {
            rvSavedQuizzes.setVisibility(View.VISIBLE);
            cardEmptySaved.setVisibility(View.GONE);
        }
    }

    private void loadArenaXp() {
        FirebaseRepository.getInstance().fetchUserAccountState(this, currentUserUid,
                new FirebaseRepository.DataCallback<FirebaseRepository.UserAccountState>() {
                    @Override
                    public void onSuccess(FirebaseRepository.UserAccountState state) {
                        if (isFinishing() || isDestroyed() || state == null) return;
                        String xp = NumberFormat.getIntegerInstance(Locale.US).format(state.totalScore);
                        tvArenaXp.setText(xp + " XP");
                    }

                    @Override
                    public void onError(String message) {}
                });
    }

    private void attemptJoinByPin() {
        if (!FirebaseRepository.getInstance().isNetworkAvailable(this)) {
            Toast.makeText(this, "Cần kết nối mạng để tham gia phòng thi đấu.", Toast.LENGTH_SHORT).show();
            return;
        }
        String pin = edtJoinPin.getText() != null ? edtJoinPin.getText().toString().trim() : "";
        if (!QuizValidator.isValidRoomPin(pin)) {
            edtJoinPin.setError("Mã PIN phải gồm đúng 6 chữ số");
            edtJoinPin.requestFocus();
            return;
        }
        edtJoinPin.setError(null);
        Intent intent = new Intent(this, LobbyActivity.class);
        intent.putExtra("EXTRA_MODE", "JOIN");
        intent.putExtra("EXTRA_ROOM_PIN", pin);
        startActivity(intent);
    }

    private void launchHostLobby(QuizSet quizSet) {
        if (quizSet == null || quizSet.getQuestions() == null || quizSet.getQuestions().isEmpty()) {
            Toast.makeText(this, "Bộ đề chưa có câu hỏi hợp lệ.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!FirebaseRepository.getInstance().isNetworkAvailable(this)) {
            Toast.makeText(this, "Cần kết nối mạng để mở phòng thi đấu trực tuyến.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, LobbyActivity.class);
        intent.putExtra("EXTRA_MODE", "HOST");
        intent.putExtra("EXTRA_QUIZ_SET", quizSet);
        startActivity(intent);
    }

    private static final class SavedHostQuizAdapter extends RecyclerView.Adapter<SavedHostQuizAdapter.VH> {
        interface OnHostClick {
            void onHost(QuizSet quizSet);
        }

        private final List<QuizSet> items = new ArrayList<>();
        private final OnHostClick onHostClick;
        private QuizThemeCatalog.QuizTheme activeTheme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);

        SavedHostQuizAdapter(OnHostClick onHostClick) {
            this.onHostClick = onHostClick;
        }

        void setActiveTheme(QuizThemeCatalog.QuizTheme theme) {
            this.activeTheme = theme != null ? theme : QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
            notifyDataSetChanged();
        }

        void submitList(List<QuizSet> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_arena_saved_quiz, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            QuizSet q = items.get(position);
            boolean atmo = activeTheme != null && activeTheme.atmospheric;
            if (atmo) {
                ThemeBinder.styleGlassCard(h.cardRow, activeTheme);
                h.tvTitle.setTextColor(activeTheme.textPrimaryColor);
                h.tvMeta.setTextColor(activeTheme.textSecondaryColor);
                h.btnHost.setBackgroundTintList(ColorStateList.valueOf(activeTheme.accentColor));
                h.btnHost.setTextColor(activeTheme.accentTextColor);
            } else {
                h.cardRow.setCardBackgroundColor(ContextCompat.getColor(h.itemView.getContext(), R.color.surface_card_soft));
                h.cardRow.setStrokeColor(ContextCompat.getColor(h.itemView.getContext(), R.color.surface_card_stroke));
                h.tvTitle.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.ink_primary));
                h.tvMeta.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.ink_muted));
                h.btnHost.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(h.itemView.getContext(), R.color.cta_jet_bg)));
                h.btnHost.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.cta_jet_text));
            }

            h.tvTitle.setText(q.getTitle() != null ? q.getTitle() : "Bộ đề Quiz Arena");
            int count = q.getQuestions() != null ? q.getQuestions().size() : 0;
            String diff = "easy".equalsIgnoreCase(q.getDifficulty()) ? "Dễ"
                    : ("hard".equalsIgnoreCase(q.getDifficulty()) ? "Khó" : "Trung bình");
            String cat = (q.getCategory() != null && !q.getCategory().trim().isEmpty())
                    ? q.getCategory().trim() + " · " : "";
            h.tvMeta.setText(cat + count + " câu · " + diff);

            View.OnClickListener click = v -> onHostClick.onHost(q);
            h.cardRow.setOnClickListener(click);
            h.btnHost.setOnClickListener(click);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final MaterialCardView cardRow;
            final TextView tvTitle;
            final TextView tvMeta;
            final MaterialButton btnHost;

            VH(@NonNull View itemView) {
                super(itemView);
                cardRow = itemView.findViewById(R.id.cardArenaQuizRow);
                tvTitle = itemView.findViewById(R.id.tvArenaRowTitle);
                tvMeta = itemView.findViewById(R.id.tvArenaRowMeta);
                btnHost = itemView.findViewById(R.id.btnArenaRowHost);
            }
        }
    }
}
