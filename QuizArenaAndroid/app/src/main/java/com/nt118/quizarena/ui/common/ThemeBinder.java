package com.nt118.quizarena.ui.common;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.nt118.quizarena.R;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.SessionManager;

/**
 * Bộ đồng bộ Chủ đề toàn ứng dụng (ThemeBinder):
 * - Gắn ThemeAtmosphereView toàn màn hình trên mọi Activity (Home, Search, Tạo đề, Chi tiết, Solo, Arena, Lobby, Live, Kết quả, Lịch sử, Cài đặt)
 * - Tự động chuyển các thẻ trắng/xám sang kính mờ tương phản cao (WCAG AA >= 7:1) và giữ nguyên các nút nhấn thương hiệu / avatar / thanh dock
 * - Khi chọn "Mặc định", khôi phục nguyên bản Warm Swiss Editorial Light/Dark.
 */
public final class ThemeBinder {

    private static final String TAG_ATMOSPHERE = "quiz_arena_atmosphere_backdrop";
    private static final int TAG_APPLIED_THEME_KEY = 0x7A118001;

    private ThemeBinder() {}

    /**
     * Áp dụng chủ đề hiện tại cho Activity; nếu người dùng vừa đổi chủ đề từ màn Cài đặt
     * rồi quay lại Activity đang mở sẵn, tự động recreate() để khôi phục sạch toàn bộ màu chữ/thẻ.
     */
    public static QuizThemeCatalog.QuizTheme applyOrRecreateIfChanged(Activity activity) {
        SessionManager sm = new SessionManager(activity);
        String targetId = sm.getGameThemeId();
        ViewGroup contentFrame = activity.findViewById(android.R.id.content);
        if (contentFrame != null) {
            Object prev = contentFrame.getTag(TAG_APPLIED_THEME_KEY);
            if (prev instanceof String && !targetId.equals(prev)) {
                activity.recreate();
                return QuizThemeCatalog.resolve(targetId);
            }
            contentFrame.setTag(TAG_APPLIED_THEME_KEY, targetId);
        }
        return applyToActivity(activity);
    }

    public static QuizThemeCatalog.QuizTheme applyToActivity(Activity activity) {
        SessionManager sm = new SessionManager(activity);
        QuizThemeCatalog.QuizTheme theme = QuizThemeCatalog.resolve(sm.getGameThemeId());

        ViewGroup contentFrame = activity.findViewById(android.R.id.content);
        if (contentFrame == null || contentFrame.getChildCount() == 0) {
            return theme;
        }

        ThemeAtmosphereView backdrop = contentFrame.findViewWithTag(TAG_ATMOSPHERE);
        View rootLayout = null;
        for (int i = 0; i < contentFrame.getChildCount(); i++) {
            View child = contentFrame.getChildAt(i);
            if (!TAG_ATMOSPHERE.equals(child.getTag())) {
                rootLayout = child;
                break;
            }
        }

        Window window = activity.getWindow();
        WindowInsetsControllerCompat insetsCtrl = window != null
                ? new WindowInsetsControllerCompat(window, window.getDecorView())
                : null;

        if (!theme.atmospheric) {
            if (backdrop != null) {
                backdrop.setVisibility(View.GONE);
            }
            if (rootLayout != null) {
                rootLayout.setBackgroundColor(ContextCompat.getColor(activity, R.color.canvas_bg));
            }
            if (window != null) {
                int canvas = ContextCompat.getColor(activity, R.color.canvas_bg);
                window.setStatusBarColor(canvas);
                window.setNavigationBarColor(canvas);
                if (insetsCtrl != null) {
                    boolean lightBars = !sm.isDarkMode();
                    insetsCtrl.setAppearanceLightStatusBars(lightBars);
                    insetsCtrl.setAppearanceLightNavigationBars(lightBars);
                }
            }
            return theme;
        }

        if (backdrop == null) {
            backdrop = new ThemeAtmosphereView(activity);
            backdrop.setTag(TAG_ATMOSPHERE);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            contentFrame.addView(backdrop, 0, lp);
        }
        backdrop.setVisibility(View.VISIBLE);
        backdrop.setTheme(theme);

        if (rootLayout != null) {
            rootLayout.setBackgroundColor(Color.TRANSPARENT);
            applyGlassHierarchy(rootLayout, theme);
        }
        if (window != null) {
            window.setStatusBarColor(theme.gradientTop);
            window.setNavigationBarColor(theme.gradientBottom);
            if (insetsCtrl != null) {
                insetsCtrl.setAppearanceLightStatusBars(false);
                insetsCtrl.setAppearanceLightNavigationBars(false);
            }
        }
        return theme;
    }

    /**
     * Duyệt cây giao diện an toàn để đồng bộ thẻ kính mờ, chữ sáng tương phản cao, ô nhập và nút viền
     * trên toàn bộ màn hình khi người dùng bật 1 trong 4 chủ đề khí quyển.
     */
    public static void applyGlassHierarchy(View view, QuizThemeCatalog.QuizTheme theme) {
        if (view == null || theme == null || !theme.atmospheric) return;

        int id = view.getId();
        if (id == R.id.bottomNavView
                || id == R.id.cardFloatingDock
                || id == R.id.cardHomeAvatar
                || id == R.id.cardProfileHeroAvatar
                || id == R.id.cardThemePreviewSelector
                || id == R.id.cardThemeOptionRoot
                || id == R.id.cardGuestUpgrade
                || id == R.id.layoutAvatarPickerRow
                || view instanceof ThemeAtmosphereView
                || view instanceof CurvedArcCategoryBar
                || view instanceof RecyclerView) {
            return;
        }

        // Bỏ qua các thẻ chứa ThemeAtmosphereView con (như thẻ preview chủ đề)
        if (view instanceof ViewGroup && containsAtmosphereChild((ViewGroup) view)) {
            return;
        }

        // Xử lý thanh top bar/bottom bar/khung con có nền canvas_bg cứng để lộ trọn cảnh nền chủ đề
        if (!(view instanceof MaterialCardView) && !(view instanceof MaterialButton)
                && !(view instanceof EditText) && !(view instanceof Chip)
                && !(view instanceof ImageButton)) {
            if (id == R.id.layoutSoloTopBar || id == R.id.layoutSoloBottomBar) {
                view.setBackgroundColor(Color.TRANSPARENT);
            } else if (view.getBackground() instanceof ColorDrawable) {
                int bgColor = ((ColorDrawable) view.getBackground()).getColor();
                int canvasColor = ContextCompat.getColor(view.getContext(), R.color.canvas_bg);
                if (bgColor == canvasColor) {
                    view.setBackgroundColor(Color.TRANSPARENT);
                }
            }
        }

        if (view instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) view;
            int bg = card.getCardBackgroundColor().getDefaultColor();
            boolean isSemanticAccent = isVibrantAccentColor(bg);
            if (!isSemanticAccent) {
                styleGlassCard(card, theme);
            }
        } else if (view instanceof MaterialButton) {
            styleThemedButton((MaterialButton) view, theme);
            return;
        } else if (view instanceof Chip) {
            Chip chip = (Chip) view;
            chip.setTextColor(theme.textPrimaryColor);
            chip.setChipBackgroundColor(ColorStateList.valueOf(theme.pillSurfaceColor));
            chip.setChipStrokeColor(ColorStateList.valueOf(theme.cardStrokeColor));
            return;
        } else if (view instanceof MaterialSwitch) {
            ((MaterialSwitch) view).setTextColor(theme.textPrimaryColor);
            return;
        } else if (view instanceof EditText) {
            EditText edt = (EditText) view;
            edt.setTextColor(theme.textPrimaryColor);
            edt.setHintTextColor(theme.textSecondaryColor);
            if (edt.getBackground() != null) {
                edt.setBackgroundTintList(ColorStateList.valueOf(theme.pillSurfaceColor));
            }
            return;
        } else if (view instanceof ImageButton) {
            styleBackdropIconButton((ImageButton) view, theme);
            return;
        } else if (view instanceof ImageView) {
            ImageView iv = (ImageView) view;
            ColorStateList tint = iv.getImageTintList();
            if (tint != null && isNeutralColor(tint.getDefaultColor())) {
                iv.setImageTintList(ColorStateList.valueOf(theme.textSecondaryColor));
            }
            return;
        } else if (view instanceof TextView) {
            TextView tv = (TextView) view;
            int currentTextColor = tv.getCurrentTextColor();
            if (isNeutralColor(currentTextColor)) {
                Typeface tf = tv.getTypeface();
                boolean isBold = tf != null && tf.isBold();
                boolean isDarkPrimary = ColorUtils.calculateLuminance(currentTextColor) < 0.08;
                tv.setTextColor((isBold || isDarkPrimary) ? theme.textPrimaryColor : theme.textSecondaryColor);
            }
            return;
        }

        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyGlassHierarchy(vg.getChildAt(i), theme);
            }
        }
    }

    private static void styleThemedButton(MaterialButton btn, QuizThemeCatalog.QuizTheme theme) {
        ColorStateList bgTint = btn.getBackgroundTintList();
        int bgColor = bgTint != null ? bgTint.getDefaultColor() : Color.TRANSPARENT;
        boolean hasSolidVibrantBg = Color.alpha(bgColor) > 200 && isVibrantAccentColor(bgColor);
        if (hasSolidVibrantBg) {
            return;
        }
        int curText = btn.getCurrentTextColor();
        if (!isNeutralColor(curText)) {
            // Giữ nút chữ đỏ xóa tài khoản / chữ coral nổi bật
            return;
        }
        boolean isOutlinedOrTransparent = Color.alpha(bgColor) < 120 || ColorUtils.calculateLuminance(bgColor) > 0.55;
        if (isOutlinedOrTransparent) {
            btn.setBackgroundTintList(ColorStateList.valueOf(theme.pillSurfaceColor));
            btn.setStrokeColor(ColorStateList.valueOf(theme.cardStrokeColor));
            btn.setTextColor(theme.textPrimaryColor);
            btn.setIconTint(ColorStateList.valueOf(theme.textPrimaryColor));
        } else {
            // Nút CTA obsidian tối -> dùng màu accent nổi bật của chủ đề
            btn.setBackgroundTintList(ColorStateList.valueOf(theme.accentColor));
            btn.setTextColor(Color.WHITE);
            btn.setIconTint(ColorStateList.valueOf(Color.WHITE));
        }
    }

    private static boolean containsAtmosphereChild(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            if (vg.getChildAt(i) instanceof ThemeAtmosphereView) return true;
        }
        return false;
    }

    /** Nhận diện màu chữ/icon trung tính (đen, xám, trắng nhạt) để tự đổi sang màu sáng chủ đề mà không làm hỏng màu semantic (đỏ/xanh/cam). */
    private static boolean isNeutralColor(int color) {
        if (Color.alpha(color) < 40) return false;
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        return hsl[1] < 0.24f;
    }

    private static boolean isVibrantAccentColor(int color) {
        if (Color.alpha(color) < 120) return false;
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        return hsl[1] >= 0.35f;
    }

    /** Áp dụng mặt kính mờ (Frosted Glass) tương phản cao cho thẻ nội dung trên nền chủ đề khí quyển. */
    public static void styleGlassCard(MaterialCardView card, QuizThemeCatalog.QuizTheme theme) {
        if (card == null || theme == null || !theme.atmospheric) return;
        card.setCardBackgroundColor(theme.cardSurfaceColor);
        card.setStrokeColor(theme.cardStrokeColor);
        card.setStrokeWidth(Math.round(card.getResources().getDisplayMetrics().density));
    }

    /** Áp dụng tương phản chữ sáng sắc nét cho tiêu đề/nhãn đặt trực tiếp trên nền chủ đề khí quyển. */
    public static void styleBackdropText(TextView view, QuizThemeCatalog.QuizTheme theme, boolean secondary) {
        if (view == null || theme == null || !theme.atmospheric) return;
        view.setTextColor(secondary ? theme.textSecondaryColor : theme.textPrimaryColor);
    }

    /** Áp dụng nút tròn kính mờ trên nền chủ đề khí quyển. */
    public static void styleBackdropIconButton(ImageButton btn, QuizThemeCatalog.QuizTheme theme) {
        if (btn == null || theme == null || !theme.atmospheric) return;
        btn.setBackgroundTintList(ColorStateList.valueOf(theme.pillSurfaceColor));
        btn.setImageTintList(ColorStateList.valueOf(theme.textPrimaryColor));
    }
}
