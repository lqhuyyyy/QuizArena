package com.nt118.quizarena.ui.common;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.nt118.quizarena.R;
import com.nt118.quizarena.ui.arena.ArenaHubActivity;
import com.nt118.quizarena.ui.arena.HistoryActivity;
import com.nt118.quizarena.ui.auth.ProfileActivity;
import com.nt118.quizarena.ui.quiz.AiGenerateActivity;
import com.nt118.quizarena.ui.quiz.MainActivity;

/**
 * Bộ điều phối thanh điều hướng nổi dạng viên thuốc đen (Floating Jet-Black Pill Bottom Dock)
 * với vòng tròn cam san hô #FF4D24 trượt mượt giữa 5 tab (Trang chủ • Tạo đề AI • Đấu trường • Lịch sử • Hồ sơ).
 */
public final class BottomNavHelper {

    private static final int[] TAB_IDS = {
            R.id.nav_home, R.id.nav_ai, R.id.nav_arena, R.id.nav_history, R.id.nav_profile
    };
    private static final int[] ICON_IDS = {
            R.id.ivDockHome, R.id.ivDockAi, R.id.ivDockArena, R.id.ivDockHistory, R.id.ivDockProfile
    };
    private static int lastActiveIndex = 0;

    private BottomNavHelper() {}

    public static void setup(Activity activity, View dockRoot, int selectedItemId) {
        if (dockRoot == null) return;

        for (int tabId : TAB_IDS) {
            View slot = dockRoot.findViewById(tabId);
            if (slot == null) continue;
            slot.setOnClickListener(v -> {
                if (tabId == selectedItemId) return;
                Intent intent = buildIntent(activity, tabId);
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    activity.startActivity(intent);
                    activity.overridePendingTransition(0, 0);
                    if (!(activity instanceof MainActivity)) {
                        activity.finish();
                    }
                }
            });
        }

        // Bảo vệ khoảng cách đáy với thanh điều hướng cử chỉ Android 15/16
        final int baseBottomPad = dockRoot.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(dockRoot, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), baseBottomPad + sys.bottom);
            return insets;
        });

        select(dockRoot, selectedItemId);
    }

    public static void select(View dockRoot, int selectedItemId) {
        if (dockRoot == null) return;
        final int targetIndex = indexOf(selectedItemId);
        final View indicator = dockRoot.findViewById(R.id.viewDockActiveIndicator);
        final View track = dockRoot.findViewById(R.id.dockTrack);
        if (indicator == null || track == null) return;

        int inactiveColor = ContextCompat.getColor(dockRoot.getContext(), R.color.dock_icon_inactive);
        for (int i = 0; i < ICON_IDS.length; i++) {
            ImageView icon = dockRoot.findViewById(ICON_IDS[i]);
            if (icon == null) continue;
            boolean active = (i == targetIndex);
            icon.setColorFilter(active ? Color.WHITE : inactiveColor);
            icon.animate()
                    .scaleX(active ? 1.1f : 1f)
                    .scaleY(active ? 1.1f : 1f)
                    .setDuration(200L)
                    .start();
        }

        track.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                track.getViewTreeObserver().removeOnPreDrawListener(this);
                View fromSlot = dockRoot.findViewById(TAB_IDS[lastActiveIndex]);
                View toSlot = dockRoot.findViewById(TAB_IDS[targetIndex]);
                if (fromSlot == null || toSlot == null) return true;

                float fromX = fromSlot.getLeft() + (fromSlot.getWidth() - indicator.getWidth()) / 2f;
                float toX = toSlot.getLeft() + (toSlot.getWidth() - indicator.getWidth()) / 2f;

                indicator.animate().cancel();
                if (lastActiveIndex != targetIndex) {
                    indicator.setTranslationX(fromX);
                    indicator.animate()
                            .translationX(toX)
                            .setDuration(320L)
                            .setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f))
                            .start();
                } else {
                    indicator.setTranslationX(toX);
                }
                lastActiveIndex = targetIndex;
                return true;
            }
        });
    }

    private static int indexOf(int tabId) {
        for (int i = 0; i < TAB_IDS.length; i++) {
            if (TAB_IDS[i] == tabId) return i;
        }
        return 0;
    }

    private static Intent buildIntent(Activity activity, int tabId) {
        if (tabId == R.id.nav_home) {
            return new Intent(activity, MainActivity.class);
        } else if (tabId == R.id.nav_ai) {
            return new Intent(activity, AiGenerateActivity.class);
        } else if (tabId == R.id.nav_arena) {
            return new Intent(activity, ArenaHubActivity.class);
        } else if (tabId == R.id.nav_history) {
            return new Intent(activity, HistoryActivity.class);
        } else if (tabId == R.id.nav_profile) {
            return new Intent(activity, ProfileActivity.class);
        }
        return null;
    }
}
