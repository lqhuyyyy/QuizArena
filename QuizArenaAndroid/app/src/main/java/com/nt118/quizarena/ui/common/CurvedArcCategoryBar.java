package com.nt118.quizarena.ui.common;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;
import com.nt118.quizarena.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Thanh chọn danh mục xếp theo vòng cung bán nguyệt (Curved Arc Category Selector)
 * chuẩn thiết kế từ video tham khảo VID_THAM_KHAO.mp4.
 */
public class CurvedArcCategoryBar extends ViewGroup {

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

    private static final float ACTIVE_SCALE = 1.08f;

    private final List<CategoryItem> items = new ArrayList<>();
    private final List<NodeHolder> holders = new ArrayList<>();
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arcPath = new Path();

    private int selectedIndex = 2;
    private OnCategorySelectedListener listener;

    private float arcDropPx;
    private int circleSizePx;
    private final int topSafetyPx;
    private final int activeLiftPx;
    private final int bottomSafetyPx;
    private float startXPx;
    private float slotWidthPx;

    public CurvedArcCategoryBar(Context context) {
        this(context, null);
    }

    public CurvedArcCategoryBar(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public CurvedArcCategoryBar(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);

        topSafetyPx = dp(12);
        activeLiftPx = dp(8);
        bottomSafetyPx = dp(10);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(dpF(1.2f));
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setColor(ContextCompat.getColor(context, R.color.arc_guide_line));
    }

    public void setCategories(List<CategoryItem> categories, int defaultIndex, OnCategorySelectedListener l) {
        this.listener = l;
        items.clear();
        holders.clear();
        removeAllViews();

        if (categories == null || categories.isEmpty()) return;
        items.addAll(categories);
        selectedIndex = Math.max(0, Math.min(defaultIndex, items.size() - 1));

        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            NodeHolder holder = buildNodeView(items.get(i));
            holder.root.setOnClickListener(v -> selectIndex(idx, true, true));
            holders.add(holder);
            addView(holder.root);
        }
        applySelectionVisuals(false);
        requestLayout();
    }

    public void selectIndex(int index, boolean animate, boolean notify) {
        if (index < 0 || index >= holders.size()) return;
        int prev = selectedIndex;
        selectedIndex = index;
        applySelectionVisuals(animate);
        if (animate && prev != index) {
            triggerNeighborBounce(index);
        }
        if (notify && listener != null) {
            listener.onCategorySelected(index, items.get(index));
        }
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    private NodeHolder buildNodeView(CategoryItem item) {
        Context ctx = getContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setClipChildren(false);
        root.setClipToPadding(false);

        MaterialCardView card = new MaterialCardView(ctx);
        card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surface_arc_node));
        card.setCardElevation(dpF(4f));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(ctx, R.color.stroke_subtle));
        card.setClickable(false);

        ImageView icon = new ImageView(ctx);
        icon.setImageResource(item.iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        if (item.iconTintColor != 0) {
            icon.setColorFilter(item.iconTintColor);
        }
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER);
        card.addView(icon, iconLp);

        TextView label = new TextView(ctx);
        label.setText(item.label);
        label.setTextSize(11.5f);
        label.setMaxLines(1);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = dp(6);

        root.addView(card, new LinearLayout.LayoutParams(dp(54), dp(54)));
        root.addView(label, labelLp);
        return new NodeHolder(root, card, label);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int totalW = MeasureSpec.getSize(widthMeasureSpec);
        int usableW = Math.max(0, totalW - getPaddingLeft() - getPaddingRight());
        int n = Math.max(1, getChildCount());

        float contentW = Math.min(usableW, dpF(420f));
        startXPx = getPaddingLeft() + (usableW - contentW) / 2f;
        slotWidthPx = contentW / n;

        circleSizePx = Math.round(Math.min(dpF(56f), Math.max(dpF(42f), slotWidthPx - dpF(8f))));
        arcDropPx = Math.max(dpF(22f), Math.min(dpF(34f), contentW * 0.09f));

        int maxChildH = 0;
        int nodeW = Math.round(slotWidthPx);
        int childWSpec = MeasureSpec.makeMeasureSpec(nodeW, MeasureSpec.EXACTLY);
        int childHSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);

        for (int i = 0; i < holders.size(); i++) {
            NodeHolder h = holders.get(i);
            LayoutParams cardLp = h.card.getLayoutParams();
            if (cardLp.width != circleSizePx || cardLp.height != circleSizePx) {
                cardLp.width = circleSizePx;
                cardLp.height = circleSizePx;
                h.card.setRadius(circleSizePx / 2f);
            }
            h.root.measure(childWSpec, childHSpec);
            maxChildH = Math.max(maxChildH, h.root.getMeasuredHeight());
        }

        int desiredH = Math.round(getPaddingTop() + topSafetyPx + activeLiftPx
                + arcDropPx + maxChildH + bottomSafetyPx + getPaddingBottom());
        setMeasuredDimension(totalW, resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int n = holders.size();
        if (n == 0) return;
        float center = (n - 1) / 2f;

        for (int i = 0; i < n; i++) {
            View child = holders.get(i).root;
            float u = (center == 0f) ? 0f : (i - center) / center;
            float dy = arcDropPx * (u * u);

            int cx = Math.round(startXPx + (i + 0.5f) * slotWidthPx);
            int w = child.getMeasuredWidth();
            int h = child.getMeasuredHeight();
            int left = cx - (w / 2);
            int top = Math.round(getPaddingTop() + topSafetyPx + activeLiftPx + dy);
            child.layout(left, top, left + w, top + h);
        }

        float x0 = startXPx + 0.5f * slotWidthPx;
        float x2 = startXPx + (n - 0.5f) * slotWidthPx;
        float xm = (x0 + x2) / 2f;
        float yCenter = getPaddingTop() + topSafetyPx + activeLiftPx + circleSizePx + dpF(2f);
        float yEdge = yCenter + arcDropPx;
        arcPath.reset();
        arcPath.moveTo(x0, yEdge);
        arcPath.quadTo(xm, yCenter - arcDropPx, x2, yEdge);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (holders.size() >= 3) {
            canvas.drawPath(arcPath, arcPaint);
        }
    }

    private void applySelectionVisuals(boolean animate) {
        int activeStroke = ContextCompat.getColor(getContext(), R.color.arc_stroke_active);
        int idleStroke = ContextCompat.getColor(getContext(), R.color.stroke_subtle);
        int activeText = ContextCompat.getColor(getContext(), R.color.ink_primary);
        int idleText = ContextCompat.getColor(getContext(), R.color.ink_muted);

        PathInterpolator settle = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        OvershootInterpolator pop = new OvershootInterpolator(1.6f);

        for (int i = 0; i < holders.size(); i++) {
            NodeHolder h = holders.get(i);
            boolean active = (i == selectedIndex);
            h.card.setStrokeWidth(active ? dp(2) : dp(1));
            h.card.setStrokeColor(active ? activeStroke : idleStroke);
            h.card.setCardElevation(active ? dpF(10f) : dpF(4f));
            h.root.setZ(active ? dpF(6f) : 0f);
            h.label.setTextColor(active ? activeText : idleText);
            h.label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);

            float targetY = active ? -activeLiftPx : 0f;
            float targetScale = active ? ACTIVE_SCALE : 1.0f;

            h.root.animate().cancel();
            if (animate) {
                h.root.animate()
                        .translationY(targetY)
                        .scaleX(targetScale)
                        .scaleY(targetScale)
                        .setDuration(280L)
                        .setInterpolator(active ? pop : settle)
                        .start();
            } else {
                h.root.setTranslationY(targetY);
                h.root.setScaleX(targetScale);
                h.root.setScaleY(targetScale);
            }
        }
    }

    private void triggerNeighborBounce(int activeIdx) {
        PathInterpolator spring = new PathInterpolator(0.34f, 1.56f, 0.64f, 1f);
        int[] neighbors = {activeIdx - 1, activeIdx + 1};
        for (int nIdx : neighbors) {
            if (nIdx >= 0 && nIdx < holders.size()) {
                View v = holders.get(nIdx).root;
                ObjectAnimator dip = ObjectAnimator.ofFloat(v, View.TRANSLATION_Y, 0f, dpF(2.5f), 0f);
                dip.setDuration(250L);
                dip.setInterpolator(spring);
                dip.start();
            }
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private static final class NodeHolder {
        final LinearLayout root;
        final MaterialCardView card;
        final TextView label;

        NodeHolder(LinearLayout root, MaterialCardView card, TextView label) {
            this.root = root;
            this.card = card;
            this.label = label;
        }
    }
}
