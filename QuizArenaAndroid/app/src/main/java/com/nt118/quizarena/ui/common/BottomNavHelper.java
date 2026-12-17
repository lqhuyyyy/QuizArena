package com.nt118.quizarena.ui.common;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.nt118.quizarena.R;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.arena.HistoryActivity;
import com.nt118.quizarena.ui.arena.LobbyActivity;
import com.nt118.quizarena.ui.quiz.AiGenerateActivity;
import com.nt118.quizarena.ui.quiz.MainActivity;
import com.nt118.quizarena.utils.QuizValidator;

/**
 * Bộ điều phối thanh điều hướng nổi dạng viên thuốc đen (Floating Jet-Black Pill Bottom Dock)
 * với vòng tròn cam san hô #FF4D24 trượt mượt giữa 4 tab (Trang chủ • Tạo đề AI • Đấu trường • Lịch sử).
 */
public final class BottomNavHelper {

    private static final int[] TAB_IDS = {
            R.id.nav_home, R.id.nav_ai, R.id.nav_arena, R.id.nav_history
    };
    private static final int[] ICON_IDS = {
            R.id.ivDockHome, R.id.ivDockAi, R.id.ivDockArena, R.id.ivDockHistory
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
                if (tabId == R.id.nav_arena) {
                    showArenaActions(activity);
                    return;
                }
                Intent intent = buildIntent(activity, tabId);
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    activity.startActivity(intent);
                    activity.overridePendingTransition(0, 0);
                    if (!(activity instanceof MainActivity) && tabId != R.id.nav_arena) {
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
        } else if (tabId == R.id.nav_history) {
            return new Intent(activity, HistoryActivity.class);
        }
        return null;
    }

    private static void showArenaActions(Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle("Đấu trường")
                .setItems(new String[]{"Tạo phòng bằng đề mẫu", "Nhập mã PIN phòng"}, (dialog, which) -> {
                    if (which == 0) {
                        QuizSet sampleQuiz = FirebaseRepository.getInstance().getDefaultSeedQuiz();
                        Intent intent = new Intent(activity, LobbyActivity.class);
                        intent.putExtra("EXTRA_MODE", "HOST");
                        intent.putExtra("EXTRA_QUIZ_SET", sampleQuiz);
                        activity.startActivity(intent);
                    } else {
                        showJoinPinDialog(activity);
                    }
                })
                .show();
    }

    private static void showJoinPinDialog(Activity activity) {
        EditText pinInput = new EditText(activity);
        pinInput.setHint("Mã PIN gồm 6 chữ số");
        pinInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        pinInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});

        LinearLayout container = new LinearLayout(activity);
        int padding = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        container.setPadding(padding, padding / 2, padding, 0);
        container.addView(pinInput);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Vào phòng đấu")
                .setView(container)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Vào phòng", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();
            if (!QuizValidator.isValidRoomPin(pin)) {
                pinInput.setError("Mã PIN phải gồm đúng 6 chữ số");
                return;
            }
            Intent intent = new Intent(activity, LobbyActivity.class);
            intent.putExtra("EXTRA_MODE", "JOIN");
            intent.putExtra("EXTRA_ROOM_PIN", pin);
            activity.startActivity(intent);
            dialog.dismiss();
        }));
        dialog.show();
    }
}
