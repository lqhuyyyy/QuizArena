package com.nt118.quizarena.ui.arena;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.nt118.quizarena.R;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 2 (Đồng đội): Màn hình Thi đấu Đồng bộ Thời gian thực
 * ============================================================================
 *
 * TODO [Thành viên 2]:
 * 1. Lắng nghe SocketEvents.NEW_QUESTION để hiển thị câu hỏi + chạy CountDownTimer cập nhật progressMatchTimer.
 * 2. Khi chọn đáp án, gửi SocketEvents.SUBMIT_ANSWER kèm elapsedMs.
 * 3. Lắng nghe SocketEvents.QUESTION_RESULT để hiện đáp án đúng + Bảng xếp hạng trực tiếp sau mỗi câu.
 */
public class LiveMatchActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live_match);

        findViewById(R.id.btnFinishMatchPreview).setOnClickListener(v ->
                startActivity(new Intent(this, MatchResultActivity.class)));
    }
}
