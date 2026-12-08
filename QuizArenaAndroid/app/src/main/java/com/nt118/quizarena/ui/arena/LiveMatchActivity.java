package com.nt118.quizarena.ui.arena;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.nt118.quizarena.R;
import com.nt118.quizarena.model.UserProfile;
import com.nt118.quizarena.network.ArenaSocketManager;
import com.nt118.quizarena.network.SocketEvents;
import com.nt118.quizarena.utils.SessionManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.socket.client.Socket;

/** Màn thi đấu: nhận câu hỏi, gửi đáp án và hiển thị xếp hạng từng câu. */
public class LiveMatchActivity extends AppCompatActivity {
    public static final String EXTRA_ROOM_PIN = "EXTRA_ROOM_PIN";
    public static final String EXTRA_INITIAL_QUESTION = "EXTRA_INITIAL_QUESTION";

    private final java.util.List<MaterialButton> answerButtons = new java.util.ArrayList<>();
    private ArenaSocketManager socketManager;
    private Socket socket;
    private CountDownTimer questionTimer;
    private LinearProgressIndicator progressTimer;
    private LinearLayout answerContainer;
    private TextView tvQuestionCounter;
    private TextView tvQuestion;
    private TextView tvTimer;
    private TextView tvFeedback;
    private TextView tvLeaderboard;
    private String roomPin = "";
    private int currentQuestionIndex = -1;
    private int currentTimeLimitMs = 15000;
    private int selectedOption = -1;
    private boolean answerSubmitted;
    private boolean finishingMatch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live_match);

        progressTimer = findViewById(R.id.progressMatchTimer);
        answerContainer = findViewById(R.id.layoutMatchAnswers);
        tvQuestionCounter = findViewById(R.id.tvMatchQuestionCounter);
        tvQuestion = findViewById(R.id.tvMatchQuestion);
        tvTimer = findViewById(R.id.tvMatchTimer);
        tvFeedback = findViewById(R.id.tvMatchFeedback);
        tvLeaderboard = findViewById(R.id.tvMatchLeaderboard);
        roomPin = getIntent().getStringExtra(EXTRA_ROOM_PIN);
        if (roomPin == null) roomPin = "";

        socketManager = ArenaSocketManager.getInstance();
        socket = socketManager.connect(this);
        socketManager.onMainThread(SocketEvents.NEW_QUESTION, args -> handleNewQuestion(args));
        socketManager.onMainThread(SocketEvents.QUESTION_RESULT, args -> handleQuestionResult(args));
        socketManager.onMainThread(SocketEvents.MATCH_FINISHED, args -> handleMatchFinished(args));
        socketManager.onMainThread(SocketEvents.ARENA_ERROR, args -> handleArenaError(args));

        String initialQuestion = getIntent().getStringExtra(EXTRA_INITIAL_QUESTION);
        if (initialQuestion != null) {
            handleNewQuestion(initialQuestion);
        } else {
            tvQuestion.setText("Đang chờ câu hỏi từ máy chủ…");
            tvTimer.setText("--");
        }
    }

    private void handleNewQuestion(Object... args) {
        if (args.length == 0 || args[0] == null || isFinishing()) return;
        try {
            JSONObject question = new JSONObject(args[0].toString());
            displayQuestion(question);
        } catch (JSONException e) {
            Toast.makeText(this, "Dữ liệu câu hỏi từ server không hợp lệ.", Toast.LENGTH_LONG).show();
        }
    }

    private void displayQuestion(JSONObject question) {
        cancelQuestionTimer();
        roomPin = question.optString("roomPin", roomPin);
        currentQuestionIndex = question.optInt("questionIndex", -1);
        int totalQuestions = question.optInt("totalQuestions", 0);
        currentTimeLimitMs = Math.max(1000, question.optInt("timeLimitSec", 15) * 1000);
        selectedOption = -1;
        answerSubmitted = false;

        tvQuestionCounter.setText("Câu " + (currentQuestionIndex + 1) + " / " + totalQuestions);
        tvQuestion.setText(question.optString("questionText", "(Thiếu nội dung câu hỏi)"));
        tvFeedback.setText("Chọn một đáp án trước khi hết giờ.");
        progressTimer.setMax(100);
        progressTimer.setProgress(100);
        answerContainer.removeAllViews();
        answerButtons.clear();

        JSONArray options = question.optJSONArray("options");
        if (options == null || options.length() == 0) {
            tvFeedback.setText("Câu hỏi này chưa có lựa chọn đáp án.");
            return;
        }

        for (int i = 0; i < options.length(); i++) {
            final int optionIndex = i;
            MaterialButton button = new MaterialButton(this);
            button.setText((char) ('A' + i) + ".  " + options.optString(i));
            button.setAllCaps(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.bottomMargin = (int) (8 * getResources().getDisplayMetrics().density);
            answerContainer.addView(button, params);
            answerButtons.add(button);
            button.setOnClickListener(v -> submitAnswer(optionIndex));
        }

        startQuestionTimer(question.optLong("deadlineAt", 0L));
    }

    private void startQuestionTimer(long deadlineAt) {
        long remainingMs = deadlineAt > 0L
                ? deadlineAt - System.currentTimeMillis()
                : currentTimeLimitMs;
        remainingMs = Math.max(0L, Math.min(remainingMs, currentTimeLimitMs));
        if (remainingMs == 0L) {
            disableAnswerButtons();
            tvTimer.setText("Hết giờ");
            return;
        }

        final long initialRemainingMs = remainingMs;
        questionTimer = new CountDownTimer(remainingMs, 100L) {
            @Override
            public void onTick(long millisUntilFinished) {
                int progress = (int) Math.ceil(100.0 * millisUntilFinished / currentTimeLimitMs);
                progressTimer.setProgress(Math.max(0, Math.min(100, progress)));
                tvTimer.setText(String.format(java.util.Locale.getDefault(), "Còn %.1f giây", millisUntilFinished / 1000.0));
            }

            @Override
            public void onFinish() {
                progressTimer.setProgress(0);
                tvTimer.setText("Hết giờ");
                disableAnswerButtons();
                if (!answerSubmitted) tvFeedback.setText("Đã hết giờ, đang chờ kết quả câu hỏi…");
            }
        }.start();
        // Tránh cảnh báo lint về biến thời lượng khi cấu hình màn hình thay đổi.
        if (initialRemainingMs < currentTimeLimitMs) {
            progressTimer.setProgress((int) (100.0 * initialRemainingMs / currentTimeLimitMs));
        }
    }

    private void submitAnswer(int optionIndex) {
        if (answerSubmitted || socket == null || !socket.connected()) {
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
            socket.emit(SocketEvents.SUBMIT_ANSWER, payload);

            selectedOption = optionIndex;
            answerSubmitted = true;
            for (int i = 0; i < answerButtons.size(); i++) {
                answerButtons.get(i).setEnabled(false);
                if (i == selectedOption) answerButtons.get(i).setText("Đã chọn: " + answerButtons.get(i).getText());
            }
            tvFeedback.setText("Đã gửi đáp án. Chờ những người chơi còn lại…");
        } catch (JSONException e) {
            Toast.makeText(this, "Không gửi được đáp án.", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleQuestionResult(Object... args) {
        if (args.length == 0 || args[0] == null || isFinishing()) return;
        try {
            JSONObject result = new JSONObject(args[0].toString());
            cancelQuestionTimer();
            disableAnswerButtons();

            int correctOption = result.optInt("correctOption", -1);
            for (int i = 0; i < answerButtons.size(); i++) {
                if (i == correctOption) answerButtons.get(i).setText("✓ " + answerButtons.get(i).getText());
            }

            String personalResult = "Bạn chưa gửi đáp án.";
            UserProfile user = new SessionManager(this).getCurrentUser();
            String userUid = user == null ? "guest_uid" : user.getUid();
            JSONArray answers = result.optJSONArray("answers");
            if (answers != null) {
                for (int i = 0; i < answers.length(); i++) {
                    JSONObject answer = answers.optJSONObject(i);
                    if (answer != null && userUid.equals(answer.optString("userId"))) {
                        personalResult = answer.optBoolean("isCorrect")
                                ? "Bạn trả lời đúng, được +" + answer.optInt("points") + " điểm."
                                : "Đáp án chưa đúng, được 0 điểm.";
                        break;
                    }
                }
            }
            String explanation = result.optString("explanation", "");
            tvFeedback.setText(personalResult + (explanation.isEmpty() ? "" : "\n" + explanation));
            tvTimer.setText("Đã chốt câu hỏi");
            renderLeaderboard(result.optJSONArray("leaderboard"));
        } catch (JSONException e) {
            Toast.makeText(this, "Không đọc được kết quả câu hỏi.", Toast.LENGTH_SHORT).show();
        }
    }

    private void renderLeaderboard(JSONArray leaderboard) {
        if (leaderboard == null) return;
        StringBuilder text = new StringBuilder("BẢNG XẾP HẠNG\n");
        for (int i = 0; i < leaderboard.length(); i++) {
            JSONObject player = leaderboard.optJSONObject(i);
            if (player == null) continue;
            text.append(player.optInt("rank", i + 1)).append(". ")
                    .append(player.optString("displayName", "Người chơi"))
                    .append(" — ").append(player.optInt("score")).append(" điểm\n");
        }
        tvLeaderboard.setText(text.toString().trim());
        tvLeaderboard.setVisibility(View.VISIBLE);
    }

    private void handleMatchFinished(Object... args) {
        if (finishingMatch || args.length == 0 || args[0] == null) return;
        finishingMatch = true;
        cancelQuestionTimer();
        emitLeaveRoom();
        Intent intent = new Intent(this, MatchResultActivity.class);
        intent.putExtra(MatchResultActivity.EXTRA_MATCH_RESULT, args[0].toString());
        startActivity(intent);
        finish();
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

    private void disableAnswerButtons() {
        for (MaterialButton button : answerButtons) button.setEnabled(false);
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

    @Override
    protected void onDestroy() {
        cancelQuestionTimer();
        if (socket != null) {
            if (isFinishing() && !finishingMatch) emitLeaveRoom();
            socket.off(SocketEvents.NEW_QUESTION);
            socket.off(SocketEvents.QUESTION_RESULT);
            socket.off(SocketEvents.MATCH_FINISHED);
            socket.off(SocketEvents.ARENA_ERROR);
        }
        super.onDestroy();
    }
}
