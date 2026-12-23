package com.nt118.quizarena.ui.arena;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.OrderStepAdapter;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.network.ArenaSocketManager;
import com.nt118.quizarena.network.SocketEvents;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.GameExperienceHelper;
import com.nt118.quizarena.utils.InteractiveStudyEngine;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.socket.client.Ack;
import io.socket.client.Socket;
import io.socket.emitter.Emitter;

/**
 * Màn thi đấu Real-time (Socket.IO): hỗ trợ 3 định dạng câu hỏi trong lúc thi:
 * - MCQ: 4 lựa chọn A/B/C/D
 * - TRUE_FALSE: Vuốt thẻ trái (Sai) / phải (Đúng) + 2 nút 1 chạm
 * - ORDERING: Kéo thả sắp xếp thứ tự + nút ▲/▼ + gửi thứ tự chấm điểm trên Server
 */
public class LiveMatchActivity extends AppCompatActivity {
    public static final String EXTRA_ROOM_PIN = "EXTRA_ROOM_PIN";
    public static final String EXTRA_INITIAL_QUESTION = "EXTRA_INITIAL_QUESTION";
    public static final String EXTRA_PLAYER_USER_ID = "EXTRA_PLAYER_USER_ID";

    private static final String STATE_QUESTION_JSON = "state_question_json";
    private static final String STATE_LOCAL_DEADLINE = "state_local_deadline";
    private static final String STATE_SELECTED_OPTION = "state_selected_option";
    private static final String STATE_ANSWER_SUBMITTED = "state_answer_submitted";
    private static final String STATE_LAST_RESULT_JSON = "state_last_result_json";
    private static final String STATE_STREAK = "state_streak";

    private final List<MaterialButton> answerButtons = new ArrayList<>();
    private final List<String> currentOptionTexts = new ArrayList<>();
    private final List<String> workingOrderSteps = new ArrayList<>();
    private final Map<String, Emitter.Listener> socketListeners = new HashMap<>();

    private ArenaSocketManager socketManager;
    private Socket socket;
    private CountDownTimer questionTimer;
    private LinearProgressIndicator progressTimer;
    private LinearLayout answerContainer;
    private MaterialCardView cardLeaderboard;
    private LeaderboardAdapter leaderboardAdapter;
    private TextView tvPinBadge;
    private TextView tvQuestionCounter;
    private TextView tvStreak;
    private TextView tvQuestion;
    private TextView tvTimer;
    private TextView tvFeedback;

    // Thành phần động cho câu TRUE_FALSE / ORDERING
    private MaterialCardView liveSwipeCard;
    private OrderStepAdapter liveOrderAdapter;
    private ItemTouchHelper liveOrderTouchHelper;
    private MaterialButton liveConfirmOrderBtn;

    private String roomPin = "";
    private String playerUserId = "";
    private String currentQuestionJson;
    private String currentQuestionType = Question.TYPE_MCQ;
    private String lastResultJson;
    private long currentLocalDeadlineAt;
    private int currentQuestionIndex = -1;
    private int totalQuestions = 0;
    private int currentTimeLimitMs = 15000;
    private int selectedOption = -1;
    private int currentStreak = 0;
    private boolean answerSubmitted;
    private boolean answerPending;
    private int answerRequestVersion;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean finishingMatch;
    private GameExperienceHelper gameExperience;
    private QuizThemeCatalog.QuizTheme activeTheme;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live_match);

        progressTimer = findViewById(R.id.progressMatchTimer);
        answerContainer = findViewById(R.id.layoutMatchAnswers);
        cardLeaderboard = findViewById(R.id.cardMatchLeaderboard);
        tvPinBadge = findViewById(R.id.tvMatchPinBadge);
        tvQuestionCounter = findViewById(R.id.tvMatchQuestionCounter);
        tvStreak = findViewById(R.id.tvMatchStreak);
        tvQuestion = findViewById(R.id.tvMatchQuestion);
        tvTimer = findViewById(R.id.tvMatchTimer);
        tvFeedback = findViewById(R.id.tvMatchFeedback);

        RecyclerView rvLeaderboard = findViewById(R.id.rvMatchLeaderboard);
        rvLeaderboard.setLayoutManager(new LinearLayoutManager(this));
        leaderboardAdapter = new LeaderboardAdapter();
        rvLeaderboard.setAdapter(leaderboardAdapter);

        findViewById(R.id.btnMatchExit).setOnClickListener(v -> confirmExitMatch());
        gameExperience = new GameExperienceHelper(this);
        activeTheme = ThemeBinder.applyToActivity(this);
        if (activeTheme != null && activeTheme.atmospheric) {
            ThemeBinder.styleBackdropIconButton(findViewById(R.id.btnMatchExit), activeTheme);
            ThemeBinder.styleBackdropText(findViewById(R.id.tvMatchHeaderTitle), activeTheme, false);
            ThemeBinder.styleGlassCard(findViewById(R.id.cardMatchTimer), activeTheme);
            ThemeBinder.styleGlassCard(findViewById(R.id.cardMatchQuestion), activeTheme);
            ThemeBinder.styleGlassCard(cardLeaderboard, activeTheme);
            tvQuestion.setTextColor(activeTheme.textPrimaryColor);
            tvFeedback.setTextColor(activeTheme.textSecondaryColor);
            progressTimer.setIndicatorColor(activeTheme.accentColor);
            progressTimer.setTrackColor(activeTheme.pillSurfaceColor);
            tvTimer.setTextColor(activeTheme.accentColor);
        }

        roomPin = getIntent().getStringExtra(EXTRA_ROOM_PIN);
        if (roomPin == null) roomPin = "";
        updatePinBadge();

        playerUserId = getIntent().getStringExtra(EXTRA_PLAYER_USER_ID);
        if (playerUserId == null || playerUserId.trim().isEmpty()) {
            playerUserId = SocialAuthHelper.resolvePlayerUid(this);
        }

        socketManager = ArenaSocketManager.getInstance();
        socket = socketManager.connect(this);
        listen(Socket.EVENT_CONNECT, args -> emitRoomRejoin());
        listen(SocketEvents.NEW_QUESTION, args -> handleNewQuestion(args));
        listen(SocketEvents.QUESTION_RESULT, args -> handleQuestionResult(args));
        listen(SocketEvents.MATCH_FINISHED, args -> handleMatchFinished(args));
        listen(SocketEvents.ARENA_ERROR, args -> handleArenaError(args));

        if (savedInstanceState != null) {
            restoreSavedMatchState(savedInstanceState);
            if (socket != null && socket.connected()) emitRoomRejoin();
        } else {
            String initialQuestion = getIntent().getStringExtra(EXTRA_INITIAL_QUESTION);
            if (initialQuestion != null) {
                handleNewQuestion(initialQuestion);
            } else {
                tvQuestion.setText("Đang chờ câu hỏi từ máy chủ…");
                tvTimer.setText("--");
            }
        }
    }

    private void confirmExitMatch() {
        new AlertDialog.Builder(this)
                .setTitle("Thoát trận đấu?")
                .setMessage("Bạn sẽ rời khỏi phòng đấu hiện tại.")
                .setPositiveButton("Thoát", (d, w) -> finish())
                .setNegativeButton("Ở lại", null)
                .show();
    }

    private void updatePinBadge() {
        tvPinBadge.setText(roomPin.isEmpty() ? "PIN: ------" : "PIN: " + roomPin);
    }

    private void restoreSavedMatchState(Bundle savedInstanceState) {
        currentStreak = savedInstanceState.getInt(STATE_STREAK, 0);
        tvStreak.setText("Chuỗi x" + currentStreak);

        String savedQuestion = savedInstanceState.getString(STATE_QUESTION_JSON);
        if (savedQuestion == null) {
            tvQuestion.setText("Đang chờ câu hỏi từ máy chủ…");
            tvTimer.setText("--");
            return;
        }
        try {
            currentQuestionJson = savedQuestion;
            long savedDeadline = savedInstanceState.getLong(STATE_LOCAL_DEADLINE, 0L);
            int savedSelected = savedInstanceState.getInt(STATE_SELECTED_OPTION, -1);
            boolean savedSubmitted = savedInstanceState.getBoolean(STATE_ANSWER_SUBMITTED, false);
            String savedResult = savedInstanceState.getString(STATE_LAST_RESULT_JSON);

            displayQuestion(new JSONObject(savedQuestion), savedDeadline);
            if (savedSubmitted && savedSelected >= 0 && savedSelected < answerButtons.size()) {
                markOptionAsSelected(savedSelected);
            }
            if (savedResult != null) {
                applyQuestionResultJson(savedResult, false);
            }
        } catch (JSONException e) {
            tvQuestion.setText("Đang chờ câu hỏi từ máy chủ…");
            tvTimer.setText("--");
        }
    }

    private void handleNewQuestion(Object... args) {
        if (args.length == 0 || args[0] == null || isFinishing()) return;
        try {
            currentQuestionJson = args[0].toString();
            lastResultJson = null;
            JSONObject question = new JSONObject(currentQuestionJson);
            displayQuestion(question, 0L);
        } catch (JSONException e) {
            Toast.makeText(this, "Dữ liệu câu hỏi từ server không hợp lệ.", Toast.LENGTH_LONG).show();
        }
    }

    private void displayQuestion(JSONObject question, long restoredLocalDeadlineAt) {
        cancelQuestionTimer();
        answerRequestVersion++;
        answerPending = false;
        roomPin = question.optString("roomPin", roomPin);
        updatePinBadge();
        currentQuestionIndex = question.optInt("questionIndex", -1);
        totalQuestions = question.optInt("totalQuestions", 0);
        currentTimeLimitMs = Math.max(1000, (int) Math.round(question.optDouble("timeLimitSec", 15.0) * 1000.0));
        selectedOption = -1;
        answerSubmitted = false;

        liveSwipeCard = null;
        liveOrderAdapter = null;
        liveOrderTouchHelper = null;
        liveConfirmOrderBtn = null;

        tvQuestionCounter.setText("Câu " + (currentQuestionIndex + 1) + " / " + totalQuestions);
        tvStreak.setText("Chuỗi x" + currentStreak);
        String qText = question.optString("questionText", "(Thiếu nội dung câu hỏi)");
        tvQuestion.setText(qText);
        if (gameExperience != null) {
            gameExperience.speakQuestion(qText);
        }
        progressTimer.setMax(100);
        progressTimer.setProgress(100);
        answerContainer.removeAllViews();
        answerButtons.clear();
        currentOptionTexts.clear();
        workingOrderSteps.clear();

        JSONArray options = question.optJSONArray("options");
        if (options == null || options.length() == 0) {
            tvFeedback.setText("Câu hỏi này chưa có lựa chọn đáp án.");
            return;
        }

        List<String> optionList = new ArrayList<>();
        for (int i = 0; i < options.length(); i++) {
            optionList.add(options.optString(i));
        }
        currentQuestionType = Question.normalizeType(question.optString("questionType", ""), optionList);

        if (Question.TYPE_TRUE_FALSE.equals(currentQuestionType)) {
            tvFeedback.setText("Vuốt thẻ sang trái (Sai) hoặc sang phải (Đúng), hay bấm nút trước khi hết giờ.");
            renderTrueFalseInteractiveControls(optionList);
        } else if (Question.TYPE_ORDERING.equals(currentQuestionType)) {
            tvFeedback.setText("Kéo thả hoặc bấm ▲ ▼ để xếp đúng thứ tự rồi bấm \"Gửi thứ tự\".");
            renderOrderingInteractiveControls(optionList);
        } else {
            tvFeedback.setText("Chọn một đáp án trước khi hết giờ.");
            renderMcqButtons(optionList);
        }

        if (restoredLocalDeadlineAt > 0L) {
            currentLocalDeadlineAt = restoredLocalDeadlineAt;
        } else {
            long deadlineAt = question.optLong("deadlineAt", 0L);
            long serverTime = question.optLong("serverTime", 0L);
            long remainingFromPacket = (serverTime > 0L && deadlineAt > 0L)
                    ? Math.max(0L, Math.min(deadlineAt - serverTime, currentTimeLimitMs))
                    : (deadlineAt > 0L
                        ? Math.max(0L, Math.min(deadlineAt - System.currentTimeMillis(), currentTimeLimitMs))
                        : currentTimeLimitMs);
            currentLocalDeadlineAt = System.currentTimeMillis() + remainingFromPacket;
        }
        startQuestionTimer(currentLocalDeadlineAt);

        if (question.optBoolean("alreadyAnswered", false)) {
            if (Question.TYPE_ORDERING.equals(currentQuestionType)) {
                answerSubmitted = true;
                disableAllInputs();
                tvFeedback.setText("Đã gửi thứ tự sắp xếp. Chờ những người chơi còn lại…");
            } else {
                int serverSelectedOption = question.optInt("selectedOption", -1);
                if (serverSelectedOption >= 0 && serverSelectedOption < answerButtons.size()) {
                    markOptionAsSelected(serverSelectedOption);
                }
            }
        }
    }

    private void renderMcqButtons(List<String> optionList) {
        float density = getResources().getDisplayMetrics().density;
        int verticalPad = (int) (10 * density);
        int horizontalPad = (int) (12 * density);
        int cornerRadiusPx = (int) (14 * density);

        for (int i = 0; i < optionList.size(); i++) {
            final int optionIndex = i;
            String label = (char) ('A' + i) + ".  " + optionList.get(i);
            currentOptionTexts.add(label);

            MaterialButton button = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            button.setText(label);
            button.setAllCaps(false);
            button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            button.setCornerRadius(cornerRadiusPx);
            button.setStrokeWidth((int) (1.2f * density));
            boolean atmo = activeTheme != null && activeTheme.atmospheric;
            button.setStrokeColor(ColorStateList.valueOf(atmo
                    ? activeTheme.cardStrokeColor : ContextCompat.getColor(this, R.color.stroke_subtle)));
            button.setBackgroundTintList(ColorStateList.valueOf(atmo
                    ? activeTheme.cardSurfaceColor : ContextCompat.getColor(this, R.color.surface_card_soft)));
            button.setTextColor(atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(this, R.color.ink_primary));
            button.setPadding(horizontalPad, verticalPad, horizontalPad, verticalPad);
            button.setTextSize(13.5f);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.bottomMargin = (int) (8 * density);
            answerContainer.addView(button, params);
            answerButtons.add(button);
            button.setOnClickListener(v -> submitAnswer(optionIndex));
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void renderTrueFalseInteractiveControls(List<String> optionList) {
        float density = getResources().getDisplayMetrics().density;
        boolean atmo = activeTheme != null && activeTheme.atmospheric;

        // Thẻ vuốt ngang trái (Sai = index 1) / phải (Đúng = index 0)
        MaterialCardView swipeCard = new MaterialCardView(this);
        swipeCard.setRadius(18f * density);
        swipeCard.setCardElevation(0f);
        swipeCard.setStrokeWidth(Math.round(1.4f * density));
        int baseBg = atmo
                ? ColorUtils.compositeColors(activeTheme.cardSurfaceColor, activeTheme.gradientTop)
                : ContextCompat.getColor(this, R.color.surface_card_soft);
        int baseStroke = atmo ? activeTheme.cardStrokeColor : ContextCompat.getColor(this, R.color.surface_card_stroke);
        swipeCard.setCardBackgroundColor(baseBg);
        swipeCard.setStrokeColor(baseStroke);

        TextView tvSwipePrompt = new TextView(this);
        tvSwipePrompt.setText("← Vuốt trái: SAI   ·   Vuốt phải: ĐÚNG →");
        tvSwipePrompt.setGravity(Gravity.CENTER);
        tvSwipePrompt.setTextSize(13.5f);
        tvSwipePrompt.setTypeface(null, android.graphics.Typeface.BOLD);
        tvSwipePrompt.setTextColor(atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(this, R.color.ink_primary));
        int pad = Math.round(18 * density);
        tvSwipePrompt.setPadding(pad, pad, pad, pad);
        swipeCard.addView(tvSwipePrompt);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = Math.round(10 * density);
        answerContainer.addView(swipeCard, cardLp);
        liveSwipeCard = swipeCard;

        final float[] downPos = new float[2];
        swipeCard.setOnTouchListener((v, event) -> {
            if (answerSubmitted || answerPending) return false;
            float width = Math.max(v.getWidth(), 1);
            float threshold = width * 0.22f;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    downPos[0] = event.getRawX();
                    downPos[1] = event.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downPos[0];
                    float dy = event.getRawY() - downPos[1];
                    if (Math.abs(dx) > Math.abs(dy)) {
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    v.setTranslationX(dx * 0.8f);
                    v.setRotation(Math.max(-10f, Math.min(10f, (dx / width) * 10f)));
                    if (dx > width * 0.1f) {
                        swipeCard.setStrokeColor(ContextCompat.getColor(this, R.color.arena_success));
                        tvSwipePrompt.setText("ĐÚNG → (Thả để gửi)");
                    } else if (dx < -width * 0.1f) {
                        swipeCard.setStrokeColor(ContextCompat.getColor(this, R.color.arena_danger));
                        tvSwipePrompt.setText("← SAI (Thả để gửi)");
                    } else {
                        swipeCard.setStrokeColor(baseStroke);
                        tvSwipePrompt.setText("← Vuốt trái: SAI   ·   Vuốt phải: ĐÚNG →");
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    float finalDx = event.getRawX() - downPos[0];
                    v.animate().translationX(0f).rotation(0f).setDuration(180L)
                            .setInterpolator(new OvershootInterpolator(1.1f)).start();
                    swipeCard.setStrokeColor(baseStroke);
                    tvSwipePrompt.setText("← Vuốt trái: SAI   ·   Vuốt phải: ĐÚNG →");
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && Math.abs(finalDx) >= threshold) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        // index 0 = "Đúng", index 1 = "Sai"
                        submitAnswer(finalDx > 0f ? 0 : 1);
                    }
                    return true;
                default:
                    return false;
            }
        });

        // 2 nút 1 chạm chuẩn WCAG 2.2 AA (trái = Sai [idx 1], phải = Đúng [idx 0])
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        answerContainer.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String trueLabel = optionList.size() > 0 ? optionList.get(0) : "Đúng";
        String falseLabel = optionList.size() > 1 ? optionList.get(1) : "Sai";
        currentOptionTexts.add(trueLabel);
        currentOptionTexts.add(falseLabel);

        MaterialButton btnFalse = createTrueFalseButton(falseLabel, false, density);
        MaterialButton btnTrue = createTrueFalseButton(trueLabel, true, density);

        LinearLayout.LayoutParams lpFalse = new LinearLayout.LayoutParams(0, Math.round(52 * density), 1f);
        lpFalse.setMarginEnd(Math.round(7 * density));
        LinearLayout.LayoutParams lpTrue = new LinearLayout.LayoutParams(0, Math.round(52 * density), 1f);
        lpTrue.setMarginStart(Math.round(7 * density));

        row.addView(btnFalse, lpFalse);
        row.addView(btnTrue, lpTrue);

        // Giữ đúng thứ tự index: answerButtons[0] = Đúng, answerButtons[1] = Sai
        answerButtons.add(btnTrue);
        answerButtons.add(btnFalse);
        btnTrue.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            submitAnswer(0);
        });
        btnFalse.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            submitAnswer(1);
        });
    }

    private MaterialButton createTrueFalseButton(String label, boolean isTrueBtn, float density) {
        MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14.5f);
        btn.setTypeface(null, android.graphics.Typeface.BOLD);
        btn.setCornerRadius(Math.round(15 * density));
        btn.setStrokeWidth(Math.round(1.2f * density));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        int bg = ContextCompat.getColor(this, isTrueBtn ? R.color.arena_success_soft : R.color.arena_danger_soft);
        int stroke = ContextCompat.getColor(this, isTrueBtn ? R.color.arena_success : R.color.arena_danger);
        int text = ContextCompat.getColor(this, isTrueBtn ? R.color.arena_success_text : R.color.arena_danger_text);
        btn.setBackgroundTintList(ColorStateList.valueOf(bg));
        btn.setStrokeColor(ColorStateList.valueOf(stroke));
        btn.setTextColor(text);
        btn.setIconResource(isTrueBtn ? R.drawable.ic_check : R.drawable.ic_close);
        btn.setIconTint(ColorStateList.valueOf(text));
        btn.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        return btn;
    }

    private void renderOrderingInteractiveControls(List<String> serverShuffledSteps) {
        workingOrderSteps.clear();
        workingOrderSteps.addAll(serverShuffledSteps);

        RecyclerView rv = new RecyclerView(this);
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setNestedScrollingEnabled(false);

        liveOrderAdapter = new OrderStepAdapter(
                holder -> {
                    if (!answerSubmitted && !answerPending && liveOrderTouchHelper != null) {
                        rv.getParent().requestDisallowInterceptTouchEvent(true);
                        holder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        liveOrderTouchHelper.startDrag(holder);
                    }
                },
                (fromPos, delta) -> {
                    if (answerSubmitted || answerPending) return;
                    int toPos = fromPos + delta;
                    if (fromPos < 0 || toPos < 0 || fromPos >= workingOrderSteps.size() || toPos >= workingOrderSteps.size()) return;
                    Collections.swap(workingOrderSteps, fromPos, toPos);
                    liveOrderAdapter.notifyItemMoved(fromPos, toPos);
                    liveOrderAdapter.notifyItemRangeChanged(Math.min(fromPos, toPos), Math.abs(toPos - fromPos) + 1);
                }
        );
        liveOrderAdapter.setActiveTheme(activeTheme);
        liveOrderAdapter.submit(workingOrderSteps, null);
        rv.setAdapter(liveOrderAdapter);

        ItemTouchHelper.SimpleCallback dragCb = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean isLongPressDragEnabled() { return false; }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder vh,
                                  @NonNull RecyclerView.ViewHolder target) {
                if (answerSubmitted || answerPending) return false;
                int from = vh.getBindingAdapterPosition();
                int to = target.getBindingAdapterPosition();
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false;
                Collections.swap(workingOrderSteps, from, to);
                liveOrderAdapter.notifyItemMoved(from, to);
                liveOrderAdapter.refreshSlotNumbersVisible(recyclerView);
                vh.itemView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {}

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                if (recyclerView.getParent() != null) {
                    recyclerView.getParent().requestDisallowInterceptTouchEvent(false);
                }
                liveOrderAdapter.notifyDataSetChanged();
            }
        };
        liveOrderTouchHelper = new ItemTouchHelper(dragCb);
        liveOrderTouchHelper.attachToRecyclerView(rv);

        answerContainer.addView(rv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        float density = getResources().getDisplayMetrics().density;
        MaterialButton confirmBtn = new MaterialButton(this);
        confirmBtn.setText("Gửi thứ tự sắp xếp");
        confirmBtn.setAllCaps(false);
        confirmBtn.setTextColor(0xFFFFFFFF);
        confirmBtn.setTextSize(14f);
        confirmBtn.setTypeface(null, android.graphics.Typeface.BOLD);
        confirmBtn.setCornerRadius(Math.round(14 * density));
        confirmBtn.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_coral)));
        confirmBtn.setIconResource(R.drawable.ic_check);
        confirmBtn.setIconTint(ColorStateList.valueOf(0xFFFFFFFF));
        confirmBtn.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.round(48 * density));
        btnLp.topMargin = Math.round(8 * density);
        answerContainer.addView(confirmBtn, btnLp);
        liveConfirmOrderBtn = confirmBtn;
        confirmBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            submitOrderAnswer();
        });
    }

    private void startQuestionTimer(long localDeadlineAt) {
        long remainingMs = Math.max(0L, Math.min(localDeadlineAt - System.currentTimeMillis(), currentTimeLimitMs));
        if (remainingMs == 0L) {
            disableAllInputs();
            progressTimer.setProgress(0);
            tvTimer.setText("Hết giờ");
            return;
        }

        final long initialRemainingMs = remainingMs;
        questionTimer = new CountDownTimer(remainingMs, 100L) {
            @Override
            public void onTick(long millisUntilFinished) {
                int progress = (int) Math.ceil(100.0 * millisUntilFinished / currentTimeLimitMs);
                progressTimer.setProgress(Math.max(0, Math.min(100, progress)));
                tvTimer.setText(String.format(Locale.getDefault(), "Còn %.1fs", millisUntilFinished / 1000.0));
            }

            @Override
            public void onFinish() {
                progressTimer.setProgress(0);
                tvTimer.setText("Hết giờ");
                disableAllInputs();
                if (!answerSubmitted) tvFeedback.setText("Đã hết giờ, đang chờ kết quả câu hỏi…");
            }
        }.start();

        if (initialRemainingMs < currentTimeLimitMs) {
            progressTimer.setProgress((int) (100.0 * initialRemainingMs / currentTimeLimitMs));
        }
    }

    private void submitAnswer(int optionIndex) {
        if (answerSubmitted || answerPending || socket == null || !socket.connected()) {
            if (socket == null || !socket.connected()) {
                Toast.makeText(this, "Mất kết nối tới phòng đấu.", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        try {
            JSONObject payload = new JSONObject();
            payload.put("roomPin", roomPin);
            payload.put("questionIndex", currentQuestionIndex);
            payload.put("selectedOption", optionIndex);
            answerPending = true;
            int requestVersion = ++answerRequestVersion;
            disableAllInputs();
            tvFeedback.setText("Đang gửi đáp án…");
            socket.emit(SocketEvents.SUBMIT_ANSWER, payload, (Ack) args -> handler.post(() -> {
                if (isFinishing() || isDestroyed() || requestVersion != answerRequestVersion
                        || !answerPending || lastResultJson != null) return;
                answerPending = false;
                boolean accepted = args.length > 0 && args[0] instanceof JSONObject
                        && ((JSONObject) args[0]).optBoolean("success", false);
                if (accepted) {
                    markOptionAsSelected(optionIndex);
                } else {
                    boolean hasTime = System.currentTimeMillis() < currentLocalDeadlineAt;
                    for (MaterialButton button : answerButtons) button.setEnabled(hasTime);
                    tvFeedback.setText(hasTime ? "Chưa gửi được đáp án. Hãy thử lại." : "Đã hết giờ.");
                }
            }));
            scheduleAnswerRejoinCheck(requestVersion);
        } catch (JSONException e) {
            Toast.makeText(this, "Không gửi được đáp án.", Toast.LENGTH_SHORT).show();
        }
    }

    private void submitOrderAnswer() {
        if (answerSubmitted || answerPending || socket == null || !socket.connected()) {
            if (socket == null || !socket.connected()) {
                Toast.makeText(this, "Mất kết nối tới phòng đấu.", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        try {
            JSONObject payload = new JSONObject();
            payload.put("roomPin", roomPin);
            payload.put("questionIndex", currentQuestionIndex);
            payload.put("orderedAnswers", new JSONArray(workingOrderSteps));
            answerPending = true;
            int requestVersion = ++answerRequestVersion;
            disableAllInputs();
            tvFeedback.setText("Đang gửi thứ tự sắp xếp…");

            socket.emit(SocketEvents.SUBMIT_ANSWER, payload, (Ack) args -> handler.post(() -> {
                if (isFinishing() || isDestroyed() || requestVersion != answerRequestVersion
                        || !answerPending || lastResultJson != null) return;
                answerPending = false;
                boolean accepted = args.length > 0 && args[0] instanceof JSONObject
                        && ((JSONObject) args[0]).optBoolean("success", false);
                if (accepted) {
                    answerSubmitted = true;
                    tvFeedback.setText("Đã gửi thứ tự sắp xếp. Chờ những người chơi còn lại…");
                } else {
                    boolean hasTime = System.currentTimeMillis() < currentLocalDeadlineAt;
                    if (hasTime) {
                        if (liveOrderAdapter != null) liveOrderAdapter.setInteractionLocked(false);
                        if (liveConfirmOrderBtn != null) liveConfirmOrderBtn.setEnabled(true);
                    }
                    tvFeedback.setText(hasTime ? "Chưa gửi được thứ tự. Hãy thử lại." : "Đã hết giờ.");
                }
            }));
            scheduleAnswerRejoinCheck(requestVersion);
        } catch (JSONException e) {
            Toast.makeText(this, "Không gửi được thứ tự.", Toast.LENGTH_SHORT).show();
        }
    }

    private void scheduleAnswerRejoinCheck(int requestVersion) {
        handler.postDelayed(() -> {
            if (isFinishing() || isDestroyed() || requestVersion != answerRequestVersion
                    || !answerPending || lastResultJson != null) return;
            tvFeedback.setText("Đang kiểm tra trạng thái đáp án với máy chủ…");
            if (socket != null && socket.connected()) emitRoomRejoin();
        }, 5000L);
    }

    private void markOptionAsSelected(int optionIndex) {
        selectedOption = optionIndex;
        answerSubmitted = true;
        int coralColor = ContextCompat.getColor(this, R.color.brand_coral);
        int coralSoftBg = ContextCompat.getColor(this, R.color.brand_coral_soft);
        for (int i = 0; i < answerButtons.size(); i++) {
            MaterialButton button = answerButtons.get(i);
            button.setEnabled(false);
            if (i == selectedOption && i < currentOptionTexts.size()) {
                button.setText("Đã chọn: " + currentOptionTexts.get(i));
                button.setStrokeColor(ColorStateList.valueOf(coralColor));
                button.setBackgroundTintList(ColorStateList.valueOf(coralSoftBg));
                button.setTextColor(coralColor);
            }
        }
        if (liveSwipeCard != null) {
            liveSwipeCard.setAlpha(0.6f);
        }
        tvFeedback.setText("Đã gửi đáp án. Chờ những người chơi còn lại…");
    }

    private void handleQuestionResult(Object... args) {
        if (args.length == 0 || args[0] == null || isFinishing()) return;
        lastResultJson = args[0].toString();
        applyQuestionResultJson(lastResultJson, true);
    }

    private void applyQuestionResultJson(String resultJson, boolean updateStreak) {
        try {
            answerPending = false;
            answerRequestVersion++;
            JSONObject result = new JSONObject(resultJson);
            cancelQuestionTimer();
            disableAllInputs();

            String resType = result.optString("questionType", currentQuestionType);
            if (Question.TYPE_ORDERING.equals(resType)) {
                JSONArray correctArr = result.optJSONArray("correctOrder");
                if (correctArr != null && liveOrderAdapter != null) {
                    List<String> correctSteps = new ArrayList<>();
                    for (int i = 0; i < correctArr.length(); i++) {
                        correctSteps.add(correctArr.optString(i));
                    }
                    InteractiveStudyEngine.OrderEvaluation eval =
                            InteractiveStudyEngine.evaluateOrder(workingOrderSteps, correctSteps);
                    liveOrderAdapter.setInteractionLocked(true);
                    liveOrderAdapter.submit(workingOrderSteps, eval);
                }
            } else {
                int correctOption = result.optInt("correctOption", -1);
                int successBg = ContextCompat.getColor(this, R.color.arena_success_soft);
                int successText = ContextCompat.getColor(this, R.color.arena_success_text);
                int dangerBg = ContextCompat.getColor(this, R.color.arena_danger_soft);
                int dangerText = ContextCompat.getColor(this, R.color.arena_danger_text);

                for (int i = 0; i < answerButtons.size(); i++) {
                    MaterialButton button = answerButtons.get(i);
                    String baseText = i < currentOptionTexts.size() ? currentOptionTexts.get(i) : button.getText().toString();
                    if (i == correctOption) {
                        button.setText("✓  " + baseText);
                        button.setBackgroundTintList(ColorStateList.valueOf(successBg));
                        button.setStrokeColor(ColorStateList.valueOf(successText));
                        button.setTextColor(successText);
                    } else if (i == selectedOption) {
                        button.setText("✕  " + baseText);
                        button.setBackgroundTintList(ColorStateList.valueOf(dangerBg));
                        button.setStrokeColor(ColorStateList.valueOf(dangerText));
                        button.setTextColor(dangerText);
                    }
                }
            }

            boolean answeredCorrectly = false;
            String personalResult = "Bạn chưa gửi đáp án.";
            JSONArray answers = result.optJSONArray("answers");
            if (answers != null) {
                for (int i = 0; i < answers.length(); i++) {
                    JSONObject answer = answers.optJSONObject(i);
                    if (answer != null && playerUserId.equals(answer.optString("userId"))) {
                        answeredCorrectly = answer.optBoolean("isCorrect");
                        personalResult = answeredCorrectly
                                ? "Chính xác! Bạn được +" + answer.optInt("points") + " điểm."
                                : "Đáp án chưa đúng (0 điểm).";
                        break;
                    }
                }
            }

            if (updateStreak) {
                currentStreak = answeredCorrectly ? currentStreak + 1 : 0;
                if (gameExperience != null) {
                    if (answeredCorrectly) gameExperience.playCorrectSfx();
                    else gameExperience.playWrongSfx();
                }
            }
            tvStreak.setText("Chuỗi x" + currentStreak);

            String explanation = result.optString("explanation", "");
            String memeLine = "";
            if (gameExperience != null && gameExperience.isMemeEnabled()) {
                GameExperienceHelper.MemeReaction meme =
                        GameExperienceHelper.pickMemeReaction(answeredCorrectly, currentStreak);
                memeLine = "\n[" + meme.tag + "] " + meme.title + " — " + meme.caption;
            }
            tvFeedback.setText(personalResult + memeLine + (explanation.isEmpty() ? "" : "\n" + explanation));
            tvTimer.setText("Đã chốt câu");
            renderLeaderboard(result.optJSONArray("leaderboard"));
        } catch (JSONException e) {
            Toast.makeText(this, "Không đọc được kết quả câu hỏi.", Toast.LENGTH_SHORT).show();
        }
    }

    private void renderLeaderboard(JSONArray leaderboard) {
        if (leaderboard == null) return;
        leaderboardAdapter.setLeaderboard(leaderboard, playerUserId, totalQuestions);
        cardLeaderboard.setVisibility(View.VISIBLE);
    }

    private void handleMatchFinished(Object... args) {
        if (finishingMatch || args.length == 0 || args[0] == null) return;
        finishingMatch = true;
        cancelQuestionTimer();
        emitLeaveRoom();
        Intent intent = new Intent(this, MatchResultActivity.class);
        intent.putExtra(MatchResultActivity.EXTRA_MATCH_RESULT, args[0].toString());
        intent.putExtra(MatchResultActivity.EXTRA_PLAYER_USER_ID, playerUserId);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (currentQuestionJson != null) {
            outState.putString(STATE_QUESTION_JSON, currentQuestionJson);
        }
        outState.putLong(STATE_LOCAL_DEADLINE, currentLocalDeadlineAt);
        outState.putInt(STATE_SELECTED_OPTION, selectedOption);
        outState.putBoolean(STATE_ANSWER_SUBMITTED, answerSubmitted);
        outState.putInt(STATE_STREAK, currentStreak);
        if (lastResultJson != null) {
            outState.putString(STATE_LAST_RESULT_JSON, lastResultJson);
        }
    }

    private void handleArenaError(Object... args) {
        if (args.length == 0 || args[0] == null) return;
        String message = args[0].toString();
        try {
            message = new JSONObject(message).optString("message", message);
        } catch (JSONException ignored) {
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void disableAllInputs() {
        for (MaterialButton button : answerButtons) button.setEnabled(false);
        if (liveOrderAdapter != null) liveOrderAdapter.setInteractionLocked(true);
        if (liveConfirmOrderBtn != null) liveConfirmOrderBtn.setEnabled(false);
    }

    private void cancelQuestionTimer() {
        if (questionTimer != null) {
            questionTimer.cancel();
            questionTimer = null;
        }
    }

    private void emitLeaveRoom() {
        if (socket == null) return;
        try {
            JSONObject request = new JSONObject();
            request.put("roomPin", roomPin);
            socket.emit(SocketEvents.LEAVE_ROOM, request);
        } catch (JSONException ignored) {
        }
    }

    private void emitRoomRejoin() {
        if (isFinishing() || isDestroyed()) return;
        if (socket == null || roomPin.isEmpty() || playerUserId.isEmpty()) return;
        try {
            JSONObject request = new JSONObject();
            request.put("roomPin", roomPin);
            request.put("userId", playerUserId);
            request.put("displayName", SocialAuthHelper.resolveDisplayName(this));
            socket.emit(SocketEvents.JOIN_ROOM, request);
        } catch (JSONException ignored) {
        }
    }

    private void listen(String event, ArenaSocketManager.MainThreadListener listener) {
        socketListeners.put(event, socketManager.onMainThread(event, listener));
    }

    private void removeSocketListeners() {
        for (Map.Entry<String, Emitter.Listener> entry : socketListeners.entrySet()) {
            socketManager.removeMainThreadListener(entry.getKey(), entry.getValue());
        }
        socketListeners.clear();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (gameExperience != null) gameExperience.startBackgroundMusic();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (gameExperience != null) {
            gameExperience.stopBackgroundMusic();
            gameExperience.stopSpeaking();
        }
    }

    @Override
    protected void onDestroy() {
        if (gameExperience != null) {
            gameExperience.release();
        }
        handler.removeCallbacksAndMessages(null);
        cancelQuestionTimer();
        if (socket != null) {
            if (isFinishing() && !finishingMatch) emitLeaveRoom();
        }
        removeSocketListeners();
        super.onDestroy();
    }
}
