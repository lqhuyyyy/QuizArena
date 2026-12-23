package com.nt118.quizarena.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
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
 * - Tự động thích ứng 2 biến thể Light Mode (sáng lạt trong trẻo) & Dark Mode (tối dịu mềm mại)
 * - Đồng bộ thẻ kính mờ, khung dropzone nét đứt, thanh pill, ô nhập liệu, chip chọn và nút bấm đạt chuẩn WCAG AA/AAA (>= 4.5:1)
 * - Bảo vệ các thẻ anh hùng nền tối (dock_bg), huy hiệu màu thương hiệu và nút ngữ nghĩa không bị mất tương phản.
 */
public final class ThemeBinder {

    private static final String TAG_ATMOSPHERE = "quiz_arena_atmosphere_backdrop";
    private static final int TAG_APPLIED_THEME_KEY = 0x7A118001;

    private ThemeBinder() {}

    /**
     * Áp dụng chủ đề hiện tại (kèm trạng thái Light/Dark Mode) cho Activity;
     * nếu người dùng vừa đổi chủ đề hoặc bật/tắt Dark Mode ở màn khác rồi quay lại,
     * tự động recreate() để khôi phục sạch toàn bộ màu nền, viền và chữ.
     */
    public static QuizThemeCatalog.QuizTheme applyOrRecreateIfChanged(Activity activity) {
        SessionManager sm = new SessionManager(activity);
        String targetId = sm.getGameThemeId();
        boolean darkMode = sm.isDarkMode();
        String targetKey = targetId + ":" + darkMode;

        ViewGroup contentFrame = activity.findViewById(android.R.id.content);
        if (contentFrame != null) {
            Object prev = contentFrame.getTag(TAG_APPLIED_THEME_KEY);
            if (prev instanceof String && !targetKey.equals(prev)) {
                activity.recreate();
                return QuizThemeCatalog.resolve(targetId, darkMode);
            }
            contentFrame.setTag(TAG_APPLIED_THEME_KEY, targetKey);
        }
        return applyToActivity(activity);
    }

    public static QuizThemeCatalog.QuizTheme applyToActivity(Activity activity) {
        SessionManager sm = new SessionManager(activity);
        boolean darkMode = sm.isDarkMode();
        QuizThemeCatalog.QuizTheme theme = QuizThemeCatalog.resolve(sm.getGameThemeId(), darkMode);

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
                    boolean lightBars = !darkMode;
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
                insetsCtrl.setAppearanceLightStatusBars(theme.lightBackdrop);
                insetsCtrl.setAppearanceLightNavigationBars(theme.lightBackdrop);
            }
        }
        return theme;
    }

    /**
     * Duyệt cây giao diện an toàn để đồng bộ thẻ kính mờ, khung dropzone nét đứt, thanh pill,
     * ô nhập liệu, chip chọn và nút bấm theo đúng chế độ Sáng/Tối của chủ đề khí quyển.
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
                || id == R.id.btnModeAi
                || id == R.id.btnModeManual
                || id == R.id.cardSwipeFront
                || id == R.id.cardSwipeBack
                || id == R.id.cardSoloSwipeTarget
                || id == R.id.cardFlashcardFront
                || id == R.id.cardFlashcardBack
                || id == R.id.layoutOrderTopicPills
                || view instanceof ThemeAtmosphereView
                || view instanceof CurvedArcCategoryBar
                || view instanceof RecyclerView) {
            return;
        }

        // Bỏ qua các thẻ chứa ThemeAtmosphereView con (như thẻ preview chủ đề)
        if (view instanceof ViewGroup && containsAtmosphereChild((ViewGroup) view)) {
            return;
        }

        Context ctx = view.getContext();

        // Đồng bộ các khung chứa dùng drawable hình khối đặc biệt
        if (id == R.id.layoutDropzonePdf) {
            applyBackgroundPreservingPadding(view, createThemedCardDrawable(ctx, theme, 18f, true));
        } else if (id == R.id.layoutAuthorModeToggle) {
            applyBackgroundPreservingPadding(view, createThemedPillDrawable(ctx, theme, 16f));
        } else if (id == R.id.layoutSearchPillBar) {
            applyBackgroundPreservingPadding(view, createThemedCardDrawable(ctx, theme, 22f, false));
        } else if (!(view instanceof MaterialCardView) && !(view instanceof MaterialButton)
                && !(view instanceof EditText) && !(view instanceof Chip)
                && !(view instanceof ImageButton) && !(view instanceof TextView)) {
            if (id == R.id.layoutSoloTopBar
                    || id == R.id.layoutSoloBottomBar
                    || id == R.id.layoutSwipeTopBar
                    || id == R.id.layoutOrderTopBar
                    || id == R.id.layoutOrderBottomBar
                    || id == R.id.layoutFlashcardTopBar) {
                view.setBackgroundColor(Color.TRANSPARENT);
            } else if (view.getBackground() instanceof ColorDrawable) {
                int bgColor = ((ColorDrawable) view.getBackground()).getColor();
                int canvasColor = ContextCompat.getColor(ctx, R.color.canvas_bg);
                if (bgColor == canvasColor) {
                    view.setBackgroundColor(Color.TRANSPARENT);
                }
            }
        }

        if (view instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) view;
            int bg = card.getCardBackgroundColor().getDefaultColor();
            int dockBg = ContextCompat.getColor(ctx, R.color.dock_bg);
            // Giữ nguyên các thẻ anh hùng nền tối (PIN phòng, Podium, Tổng kết) và thẻ icon màu thương hiệu
            if (bg == dockBg || isVibrantAccentColor(bg)) {
                return;
            }
            styleGlassCard(card, theme);
        } else if (view instanceof MaterialButton) {
            styleThemedButton((MaterialButton) view, theme);
            return;
        } else if (view instanceof Chip) {
            styleThemedChip((Chip) view, theme);
            return;
        } else if (view instanceof MaterialSwitch) {
            ((MaterialSwitch) view).setTextColor(theme.textPrimaryColor);
            return;
        } else if (view instanceof EditText) {
            EditText edt = (EditText) view;
            edt.setTextColor(theme.textPrimaryColor);
            edt.setHintTextColor(theme.textSecondaryColor);
            if (edt.getBackground() != null) {
                applyBackgroundPreservingPadding(edt, createThemedPillDrawable(ctx, theme, 14f));
            }
            return;
        } else if (view instanceof ImageButton) {
            ImageButton imgBtn = (ImageButton) view;
            if (id == R.id.btnSearchClearInput) {
                imgBtn.setImageTintList(ColorStateList.valueOf(theme.textSecondaryColor));
            } else {
                styleBackdropIconButton(imgBtn, theme);
            }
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
            // Các nhãn dạng pill/empty dùng @drawable/bg_pill_input (StateListDrawable) -> chuyển sang pill theo chủ đề
            if (tv.getBackground() instanceof StateListDrawable) {
                applyBackgroundPreservingPadding(tv, createThemedPillDrawable(ctx, theme, 16f));
            }
            int currentTextColor = tv.getCurrentTextColor();
            // Ở Light Mode: bảo vệ chữ trắng đặt trên huy hiệu tối màu (như bg_pill_dark_overlay)
            if (theme.lightBackdrop && ColorUtils.calculateLuminance(currentTextColor) > 0.85) {
                return;
            }
            if (isNeutralColor(currentTextColor)) {
                Typeface tf = tv.getTypeface();
                boolean isBold = tf != null && tf.isBold();
                double lum = ColorUtils.calculateLuminance(currentTextColor);
                boolean isPrimary = isBold || lum < 0.08 || (!theme.lightBackdrop && lum > 0.80);
                tv.setTextColor(isPrimary ? theme.textPrimaryColor : theme.textSecondaryColor);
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

    private static void styleThemedChip(Chip chip, QuizThemeCatalog.QuizTheme theme) {
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        ColorStateList bgColors = new ColorStateList(states,
                new int[]{theme.accentColor, theme.pillSurfaceColor});
        ColorStateList textColors = new ColorStateList(states,
                new int[]{theme.accentTextColor, theme.textPrimaryColor});
        ColorStateList strokeColors = new ColorStateList(states,
                new int[]{theme.accentColor, theme.cardStrokeColor});

        chip.setChipBackgroundColor(bgColors);
        chip.setTextColor(textColors);
        chip.setChipStrokeColor(strokeColors);
        chip.setChipStrokeWidth(chip.getResources().getDisplayMetrics().density);
        chip.setCheckedIconTint(ColorStateList.valueOf(theme.accentTextColor));
        chip.setCloseIconTint(ColorStateList.valueOf(theme.textSecondaryColor));
    }

    private static void styleThemedButton(MaterialButton btn, QuizThemeCatalog.QuizTheme theme) {
        Context ctx = btn.getContext();
        ColorStateList bgTint = btn.getBackgroundTintList();
        int bgColor = bgTint != null ? bgTint.getDefaultColor() : Color.TRANSPARENT;

        // Giữ nguyên nút nhấn màu thương hiệu (vd: brand_coral)
        boolean hasSolidVibrantBg = Color.alpha(bgColor) > 200 && isVibrantAccentColor(bgColor);
        if (hasSolidVibrantBg) {
            return;
        }

        // Giữ nguyên nút văn bản màu nhấn (vd: chữ đỏ xóa tài khoản, chữ coral "+ Thêm câu hỏi")
        int curText = btn.getCurrentTextColor();
        if (!isNeutralColor(curText)) {
            return;
        }

        int ctaJetBg = ContextCompat.getColor(ctx, R.color.cta_jet_bg);
        int dockBg = ContextCompat.getColor(ctx, R.color.dock_bg);
        boolean isPrimaryCta = btn.getStrokeWidth() == 0
                && Color.alpha(bgColor) > 200
                && (bgColor == ctaJetBg || bgColor == dockBg);

        if (isPrimaryCta) {
            btn.setBackgroundTintList(ColorStateList.valueOf(theme.accentColor));
            btn.setTextColor(theme.accentTextColor);
            btn.setIconTint(ColorStateList.valueOf(theme.accentTextColor));
        } else {
            // Nút viền (OutlinedButton), nút trong suốt, hoặc nút nền surface_card_soft
            btn.setBackgroundTintList(ColorStateList.valueOf(theme.pillSurfaceColor));
            btn.setStrokeColor(ColorStateList.valueOf(theme.cardStrokeColor));
            if (btn.getStrokeWidth() <= 0) {
                btn.setStrokeWidth(Math.round(ctx.getResources().getDisplayMetrics().density));
            }
            btn.setTextColor(theme.textPrimaryColor);
            btn.setIconTint(ColorStateList.valueOf(theme.textPrimaryColor));
        }
    }

    public static GradientDrawable createThemedPillDrawable(Context ctx, QuizThemeCatalog.QuizTheme theme, float cornerDp) {
        return createGlassSurfaceDrawable(ctx, theme.pillSurfaceColor, theme.cardStrokeColor, cornerDp, false);
    }

    public static GradientDrawable createThemedCardDrawable(Context ctx, QuizThemeCatalog.QuizTheme theme,
                                                            float cornerDp, boolean dashed) {
        return createGlassSurfaceDrawable(ctx, theme.cardSurfaceColor, theme.cardStrokeColor, cornerDp, dashed);
    }

    private static GradientDrawable createGlassSurfaceDrawable(Context ctx, int fillColor, int strokeColor,
                                                               float cornerDp, boolean dashed) {
        float density = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fillColor);
        drawable.setCornerRadius(cornerDp * density);
        int strokePx = Math.max(1, Math.round((dashed ? 1.3f : 1f) * density));
        if (dashed) {
            drawable.setStroke(strokePx, strokeColor, 6f * density, 5f * density);
        } else {
            drawable.setStroke(strokePx, strokeColor);
        }
        return drawable;
    }

    public static void applyBackgroundPreservingPadding(View view, Drawable drawable) {
        if (view == null) return;
        int pl = view.getPaddingLeft();
        int pt = view.getPaddingTop();
        int pr = view.getPaddingRight();
        int pb = view.getPaddingBottom();
        view.setBackground(drawable);
        view.setPadding(pl, pt, pr, pb);
    }

    private static boolean containsAtmosphereChild(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            if (vg.getChildAt(i) instanceof ThemeAtmosphereView) return true;
        }
        return false;
    }

    /** Nhận diện màu chữ/icon trung tính (đen, xám, trắng nhạt) để đổi sang màu chữ tương phản của chủ đề. */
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

    /** Áp dụng tương phản chữ sắc nét cho tiêu đề/nhãn đặt trực tiếp trên nền chủ đề khí quyển. */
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
