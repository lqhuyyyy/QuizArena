package com.nt118.quizarena.ui.common;

import android.app.Activity;
import android.content.Intent;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.ui.arena.HistoryActivity;
import com.nt118.quizarena.ui.arena.LobbyActivity;
import com.nt118.quizarena.ui.quiz.AiGenerateActivity;
import com.nt118.quizarena.ui.quiz.MainActivity;

/**
 * Tiện ích gắn thanh BottomNavigationView 4 tab chuẩn mẫu Stitch
 * (Trang chủ • Tạo đề AI • Đấu trường • Lịch sử) cho các màn hình chính.
 */
public final class BottomNavHelper {
    private BottomNavHelper() {}

    public static void setup(Activity activity, BottomNavigationView bottomNav, int selectedItemId) {
        if (bottomNav == null) return;
        bottomNav.setSelectedItemId(selectedItemId);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == selectedItemId) {
                return true;
            }
            Intent intent = null;
            if (itemId == R.id.nav_home) {
                intent = new Intent(activity, MainActivity.class);
            } else if (itemId == R.id.nav_ai) {
                intent = new Intent(activity, AiGenerateActivity.class);
            } else if (itemId == R.id.nav_arena) {
                intent = new Intent(activity, LobbyActivity.class);
            } else if (itemId == R.id.nav_history) {
                intent = new Intent(activity, HistoryActivity.class);
            }

            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                activity.startActivity(intent);
                activity.overridePendingTransition(0, 0);
                if (!(activity instanceof MainActivity) && itemId != R.id.nav_arena) {
                    activity.finish();
                }
                return true;
            }
            return false;
        });
    }
}
