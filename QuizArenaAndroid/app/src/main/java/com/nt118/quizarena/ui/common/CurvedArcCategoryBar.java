package com.nt118.quizarena.ui.common;

import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;
import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.util.ArrayList;
import java.util.List;

/**
 * Thanh lọc danh mục Editorial Pill Rail (chuẩn UI/UX Pro Max — Minimalism & Swiss Style):
 * - Thiết kế pill đơn sắc thanh lịch (Active: Obsidian #18181B / Inactive: Elevated White + hairline 1dp)
 * - Vector icon mảnh đồng nhất, không lạm dụng vòng tròn cầu vồng lòe loẹt
 * - Cuộn ngang mượt mà, tự căn giữa mục đang chọn, giữ nguyên API cho MainActivity.
 */
public class CurvedArcCategoryBar extends HorizontalScrollView {

    public static final class CategoryItem {
        public final String key;
        public final String label;
        @DrawableRes
        public final int iconRes;
        public final int iconTintColor;

        public CategoryItem(String key, String label, @DrawableRes int iconRes, int iconTintColor) {
            this.key = key;
            this.label = label;
            this.iconRes = iconRes;
            this.iconTintColor = iconTintColor;
        }
    }

    public interface OnCategorySelectedListener {
        void onCategorySelected(int index, CategoryItem item);
    }

    private final LinearLayout rowContainer;
    private final List<CategoryItem> items = new ArrayList<>();
    private final List<PillHolder> holders = new ArrayList<>();
    private int selectedIndex = 0;
    private OnCategorySelectedListener listener;
    private QuizThemeCatalog.QuizTheme activeQuizTheme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);

    public CurvedArcCategoryBar(Context context) {
        this(context, null);
    }

    public CurvedArcCategoryBar(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public CurvedArcCategoryBar(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);
        setClipChildren(false);

        rowContainer = new LinearLayout(context);
        rowContainer.setOrientation(LinearLayout.HORIZONTAL);
        rowContainer.setGravity(Gravity.CENTER_VERTICAL);
        rowContainer.setPadding(0, dp(4), 0, dp(6));
        addView(rowContainer, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    public void setCategories(List<CategoryItem> categories, int defaultIndex, OnCategorySelectedListener l) {
        this.listener = l;
        items.clear();
        holders.clear();
        rowContainer.removeAllViews();

        if (categories == null || categories.isEmpty()) return;
        items.addAll(categories);
        selectedIndex = Math.max(0, Math.min(defaultIndex, items.size() - 1));

        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            PillHolder holder = buildPillView(items.get(i), i == items.size() - 1);
            holder.card.setOnClickListener(v -> selectIndex(idx, true, true));
            holders.add(holder);
            rowContainer.addView(holder.card);
        }
        applySelectionVisuals(false);
    }

    public void selectIndex(int index, boolean animate, boolean notify) {
        if (index < 0 || index >= holders.size()) return;
        selectedIndex = index;
        applySelectionVisuals(animate);
        scrollToPill(index);
        if (notify && listener != null) {
            listener.onCategorySelected(index, items.get(index));
        }
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public void applyQuizTheme(QuizThemeCatalog.QuizTheme theme) {
        this.activeQuizTheme = theme != null ? theme : QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
        applySelectionVisuals(false);
    }

    private PillHolder buildPillView(CategoryItem item, boolean isLast) {
        Context ctx = getContext();

        MaterialCardView card = new MaterialCardView(ctx);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, dp(38));
        cardLp.setMarginEnd(isLast ? 0 : dp(8));
        card.setLayoutParams(cardLp);
        card.setRadius(dpF(19f));
        card.setClickable(true);
        card.setFocusable(true);
        card.setStrokeWidth(dp(1));

        LinearLayout inner = new LinearLayout(ctx);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(13), 0, dp(14), 0);

        ImageView icon = new ImageView(ctx);
        icon.setImageResource(item.iconRes);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(15), dp(15));
        iconLp.setMarginEnd(dp(6));
        inner.addView(icon, iconLp);

        TextView label = new TextView(ctx);
        label.setText(item.label);
        label.setTextSize(12.5f);
        label.setMaxLines(1);
        label.setIncludeFontPadding(false);
        Typeface font = ResourcesCompat.getFont(ctx, R.font.plus_jakarta_sans_semibold);
        if (font != null) {
            label.setTypeface(font);
        }
        inner.addView(label, new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        card.addView(inner, new FrameLayoutParamsHelper().matchWrapCenter());
        return new PillHolder(card, icon, label);
    }

    private void applySelectionVisuals(boolean animate) {
        Context ctx = getContext();
        boolean atmo = activeQuizTheme != null && activeQuizTheme.atmospheric;
        int activeBg = atmo ? activeQuizTheme.accentColor : ContextCompat.getColor(ctx, R.color.cta_jet_bg);
        int activeInk = atmo ? activeQuizTheme.accentTextColor : ContextCompat.getColor(ctx, R.color.cta_jet_text);
        int idleBg = atmo ? activeQuizTheme.cardSurfaceColor : ContextCompat.getColor(ctx, R.color.surface_card_soft);
        int idleStroke = atmo ? activeQuizTheme.cardStrokeColor : ContextCompat.getColor(ctx, R.color.surface_card_stroke);
        int idleInk = atmo ? activeQuizTheme.textSecondaryColor : ContextCompat.getColor(ctx, R.color.ink_secondary);

        PathInterpolator ease = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        Typeface boldFont = ResourcesCompat.getFont(ctx, R.font.plus_jakarta_sans_semibold);
        Typeface medFont = ResourcesCompat.getFont(ctx, R.font.plus_jakarta_sans_medium);

        for (int i = 0; i < holders.size(); i++) {
            PillHolder h = holders.get(i);
            boolean active = (i == selectedIndex);

            h.card.setCardBackgroundColor(active ? activeBg : idleBg);
            h.card.setStrokeColor(active ? activeBg : idleStroke);
            h.card.setCardElevation(active ? dpF(2.5f) : dpF(0.5f));
            h.icon.setColorFilter(active ? activeInk : idleInk);
            h.label.setTextColor(active ? activeInk : idleInk);
            if (active && boldFont != null) {
                h.label.setTypeface(boldFont);
            } else if (!active && medFont != null) {
                h.label.setTypeface(medFont);
            } else {
                h.label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            }

            if (animate) {
                h.card.animate().cancel();
                float targetScale = active ? 1.02f : 1.0f;
                h.card.animate()
                        .scaleX(targetScale)
                        .scaleY(targetScale)
                        .setDuration(180L)
                        .setInterpolator(ease)
                        .start();
            } else {
                h.card.setScaleX(1f);
                h.card.setScaleY(1f);
            }
        }
    }

    private void scrollToPill(int index) {
        if (index < 0 || index >= holders.size()) return;
        View pill = holders.get(index).card;
        post(() -> {
            int targetX = pill.getLeft() - (getWidth() - pill.getWidth()) / 2;
            smoothScrollTo(Math.max(0, targetX), 0);
        });
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private static final class FrameLayoutParamsHelper {
        android.widget.FrameLayout.LayoutParams matchWrapCenter() {
            return new android.widget.FrameLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.CENTER_VERTICAL);
        }
    }

    private static final class PillHolder {
        final MaterialCardView card;
        final ImageView icon;
        final TextView label;

        PillHolder(MaterialCardView card, ImageView icon, TextView label) {
            this.card = card;
            this.icon = icon;
            this.label = label;
        }
    }
}
