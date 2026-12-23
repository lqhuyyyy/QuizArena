package com.nt118.quizarena.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.nt118.quizarena.utils.QuizThemeCatalog;

import java.util.Random;

/**
 * Canvas cảnh quan sống động chi tiết 60fps cho 5 Chủ đề Quiz Arena:
 * - Tuyết Giáng Sinh: bông tuyết 6 cánh, rừng thông phủ tuyết, trăng mùa đông & Ông già Noel cưỡi xe tuần lộc
 * - Biển Sâu: sóng nước, tia sáng mặt trời xuyên biển, sứa phát sáng, đàn cá, rùa biển, san hô/rong biển & bọt khí
 * - Rừng Xanh: đồi sương nhiều lớp, cây thông/tán cổ thụ, hươu nai, chim bay, bướm & đom đóm phát sáng
 * - Không Gian: tinh vân nhiều lớp, Sao Thổ có vành đai, hành tinh xanh, mặt trăng, sao 4 cánh lấp lánh & sao băng
 * - Mặc định: nền sạch tối giản không chạy vòng lặp frame.
 */
public class ThemeAtmosphereView extends View {

    private static final int PARTICLE_COUNT = 28;

    private static final class Particle {
        float xNorm;
        float yNorm;
        float sizeDp;
        float speed;
        float phase;
        float baseAlpha;
        boolean special;
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path sharedPath = new Path();
    private final RectF sharedRect = new RectF();
    private final Particle[] particles = new Particle[PARTICLE_COUNT];

    private QuizThemeCatalog.QuizTheme activeTheme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
    private boolean miniPreviewMode = false;
    private boolean animating = false;
    private long lastFrameMs = 0L;
    private float elapsedSec = 0f;

    private final Runnable frameTicker = new Runnable() {
        @Override
        public void run() {
            if (!animating || !isAttachedToWindow()) return;
            long now = System.currentTimeMillis();
            float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.05f, (now - lastFrameMs) / 1000f);
            lastFrameMs = now;
            elapsedSec += dt;
            stepParticles(dt);
            invalidate();
            postOnAnimation(this);
        }
    };

    public ThemeAtmosphereView(Context context) {
        this(context, null);
    }

    public ThemeAtmosphereView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ThemeAtmosphereView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        initParticles();
    }

    public void setTheme(QuizThemeCatalog.QuizTheme theme) {
        if (theme == null) theme = QuizThemeCatalog.resolve(QuizThemeCatalog.THEME_DEFAULT);
        this.activeTheme = theme;
        rebuildShaders(getWidth(), getHeight());
        updateAnimationState();
        invalidate();
    }

    public void setMiniPreviewMode(boolean mini) {
        this.miniPreviewMode = mini;
        invalidate();
    }

    private void initParticles() {
        Random rnd = new Random(1182026L);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            Particle p = new Particle();
            p.xNorm = rnd.nextFloat();
            p.yNorm = rnd.nextFloat();
            p.sizeDp = 1.6f + rnd.nextFloat() * 3.6f;
            p.speed = 0.018f + rnd.nextFloat() * 0.030f;
            p.phase = rnd.nextFloat() * (float) (Math.PI * 2.0);
            p.baseAlpha = 0.25f + rnd.nextFloat() * 0.55f;
            p.special = (i % 4 == 0);
            particles[i] = p;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildShaders(w, h);
    }

    private void rebuildShaders(int w, int h) {
        if (w <= 0 || h <= 0) return;
        bgPaint.setShader(new LinearGradient(
                0f, 0f, w * 0.2f, h,
                new int[]{activeTheme.gradientTop, activeTheme.gradientMid, activeTheme.gradientBottom},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));

        int alpha1 = activeTheme.atmospheric ? (activeTheme.lightBackdrop ? 0x1E000000 : 0x2A000000) : 0x10000000;
        int alpha2 = activeTheme.atmospheric ? (activeTheme.lightBackdrop ? 0x18000000 : 0x22000000) : 0x0A000000;
        int glow1 = (activeTheme.accentColor & 0x00FFFFFF) | alpha1;
        int glow2 = (activeTheme.secondaryAccentColor & 0x00FFFFFF) | alpha2;
        glowPaint.setShader(new RadialGradient(
                w * 0.80f, h * 0.16f, Math.max(w, h) * 0.58f,
                glow1, 0x00000000, Shader.TileMode.CLAMP
        ));
        glowPaint2.setShader(new RadialGradient(
                w * 0.18f, h * 0.78f, Math.max(w, h) * 0.55f,
                glow2, 0x00000000, Shader.TileMode.CLAMP
        ));
    }

    private void stepParticles(float dt) {
        String id = activeTheme.id;
        for (Particle p : particles) {
            if (QuizThemeCatalog.THEME_CHRISTMAS.equals(id)) {
                p.yNorm += p.speed * dt;
                p.xNorm += (float) Math.sin(elapsedSec * 1.1f + p.phase) * 0.010f * dt;
                if (p.yNorm > 1.05f) p.yNorm = -0.05f;
                if (p.xNorm < -0.05f) p.xNorm = 1.05f;
                if (p.xNorm > 1.05f) p.xNorm = -0.05f;
            } else if (QuizThemeCatalog.THEME_OCEAN.equals(id)) {
                p.yNorm -= p.speed * 1.1f * dt;
                p.xNorm += (float) Math.sin(elapsedSec * 1.5f + p.phase) * 0.010f * dt;
                if (p.yNorm < -0.05f) p.yNorm = 1.05f;
            } else if (QuizThemeCatalog.THEME_FOREST.equals(id)) {
                p.xNorm += (float) Math.cos(elapsedSec * 0.65f + p.phase) * 0.012f * dt;
                p.yNorm += (float) Math.sin(elapsedSec * 0.52f + p.phase) * 0.010f * dt;
                if (p.xNorm < 0f) p.xNorm += 1f;
                if (p.xNorm > 1f) p.xNorm -= 1f;
                if (p.yNorm < 0f) p.yNorm += 1f;
                if (p.yNorm > 1f) p.yNorm -= 1f;
            }
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawRect(0f, 0f, w, h, bgPaint);
        canvas.drawRect(0f, 0f, w, h, glowPaint);
        canvas.drawRect(0f, 0f, w, h, glowPaint2);

        if (!activeTheme.atmospheric) return;

        String id = activeTheme.id;
        if (QuizThemeCatalog.THEME_CHRISTMAS.equals(id)) {
            drawChristmasScene(canvas, w, h);
        } else if (QuizThemeCatalog.THEME_OCEAN.equals(id)) {
            drawOceanScene(canvas, w, h);
        } else if (QuizThemeCatalog.THEME_FOREST.equals(id)) {
            drawForestScene(canvas, w, h);
        } else if (QuizThemeCatalog.THEME_SPACE.equals(id)) {
            drawSpaceScene(canvas, w, h);
        }
    }

    // =========================================================================
    // 1. TUYẾT GIÁNG SINH: Trăng, Ông già Noel & tuần lộc, cây thông, bông tuyết 6 cánh
    // =========================================================================
    private void drawChristmasScene(Canvas canvas, int w, int h) {
        boolean light = activeTheme.lightBackdrop;
        // Trăng / mặt trời mùa đông dịu sáng góc trên phải
        float moonR = miniPreviewMode ? dp(14f) : dp(30f);
        float moonX = w * 0.84f;
        float moonY = miniPreviewMode ? h * 0.28f : h * 0.12f;
        fillPaint.setColor(light ? 0x35F59E0B : 0x28FEF9C3);
        canvas.drawCircle(moonX, moonY, moonR * 1.55f, fillPaint);
        fillPaint.setColor(light ? 0x70FCD34D : 0x55FFFBEB);
        canvas.drawCircle(moonX, moonY, moonR, fillPaint);

        // Ông già Noel cưỡi xe trượt tuyết & đàn tuần lộc bay ngang bầu trời
        float santaProgress = ((elapsedSec * 0.045f) % 1.45f) - 0.22f;
        float santaX = miniPreviewMode ? w * 0.64f : (w * santaProgress);
        float santaY = (miniPreviewMode ? h * 0.36f : h * 0.17f)
                + (float) Math.sin(elapsedSec * 1.6f) * dp(miniPreviewMode ? 2f : 6f);
        drawSantaAndReindeer(canvas, santaX, santaY, miniPreviewMode ? 0.55f : 1.0f);

        // Đồi tuyết mềm & hàng cây thông Noel dọc chân màn hình
        fillPaint.setColor(light ? 0x99FFFFFF : 0x36DCEEFF);
        sharedPath.reset();
        sharedPath.moveTo(0f, h);
        sharedPath.lineTo(0f, h * (miniPreviewMode ? 0.82f : 0.90f));
        sharedPath.quadTo(w * 0.30f, h * (miniPreviewMode ? 0.72f : 0.85f), w * 0.60f, h * (miniPreviewMode ? 0.80f : 0.89f));
        sharedPath.quadTo(w * 0.84f, h * (miniPreviewMode ? 0.86f : 0.92f), w, h * (miniPreviewMode ? 0.76f : 0.87f));
        sharedPath.lineTo(w, h);
        sharedPath.close();
        canvas.drawPath(sharedPath, fillPaint);

        if (miniPreviewMode) {
            drawPineTree(canvas, w * 0.78f, h * 0.95f, dp(18f), dp(26f), true);
            drawPineTree(canvas, w * 0.89f, h * 0.98f, dp(14f), dp(20f), true);
        } else {
            drawPineTree(canvas, w * 0.08f, h * 0.96f, dp(34f), dp(58f), true);
            drawPineTree(canvas, w * 0.22f, h * 0.98f, dp(26f), dp(42f), true);
            drawPineTree(canvas, w * 0.76f, h * 0.97f, dp(30f), dp(48f), true);
            drawPineTree(canvas, w * 0.91f, h * 0.96f, dp(40f), dp(68f), true);
        }

        // Bông tuyết 6 cánh & hạt tuyết rơi nhiều lớp (xanh băng sắc nét ở Light Mode, trắng sáng ở Dark Mode)
        int snowCrystalHex = light ? 0x0038BDF8 : 0x00F1F5F9;
        int snowDotHex = light ? 0x007DD3FC : 0x00E2F1FF;
        int count = miniPreviewMode ? 14 : PARTICLE_COUNT;
        for (int i = 0; i < count; i++) {
            Particle p = particles[i];
            float px = p.xNorm * w;
            float py = p.yNorm * h;
            int alpha = Math.round(255 * p.baseAlpha);
            if (p.special) {
                float r = dp(miniPreviewMode ? 4.2f : (5.5f + p.sizeDp));
                drawSnowflakeCrystal(canvas, px, py, r, elapsedSec * 0.45f + p.phase, (alpha << 24) | snowCrystalHex);
            } else {
                fillPaint.setColor((alpha << 24) | snowDotHex);
                canvas.drawCircle(px, py, dp(miniPreviewMode ? p.sizeDp * 0.55f : p.sizeDp * 0.85f), fillPaint);
            }
        }
    }

    private void drawSantaAndReindeer(Canvas canvas, float cx, float cy, float scale) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);

        // Vệt bụi sao vàng lấp lánh phía sau xe trượt
        for (int i = 1; i <= 5; i++) {
            int a = Math.max(20, 110 - i * 18);
            fillPaint.setColor((a << 24) | 0x00FDE68A);
            canvas.drawCircle(-dp(18f + i * 9f), (float) Math.sin(elapsedSec * 4f + i) * dp(2.5f), dp(1.8f), fillPaint);
        }

        // Xe trượt tuyết (sleigh)
        fillPaint.setColor(0x6CE11D48);
        sharedPath.reset();
        sharedPath.moveTo(-dp(18f), dp(4f));
        sharedPath.lineTo(dp(6f), dp(4f));
        sharedPath.quadTo(dp(11f), dp(4f), dp(10f), -dp(4f));
        sharedPath.lineTo(-dp(14f), -dp(4f));
        sharedPath.close();
        canvas.drawPath(sharedPath, fillPaint);

        // Càng trượt tuyết cong
        strokePaint.setColor(0x78FDE68A);
        strokePaint.setStrokeWidth(dp(1.6f));
        sharedPath.reset();
        sharedPath.moveTo(-dp(21f), dp(7f));
        sharedPath.lineTo(dp(11f), dp(7f));
        sharedPath.quadTo(dp(16f), dp(7f), dp(16f), dp(2f));
        canvas.drawPath(sharedPath, strokePaint);

        // Thân & mũ Ông già Noel
        fillPaint.setColor(0x78FFFFFF);
        canvas.drawCircle(-dp(4f), -dp(8f), dp(4.2f), fillPaint);
        fillPaint.setColor(0x7CE11D48);
        sharedPath.reset();
        sharedPath.moveTo(-dp(8f), -dp(10f));
        sharedPath.lineTo(-dp(3f), -dp(16f));
        sharedPath.lineTo(dp(1f), -dp(10f));
        sharedPath.close();
        canvas.drawPath(sharedPath, fillPaint);

        // Dây cương nối tuần lộc
        strokePaint.setColor(0x55FDE68A);
        strokePaint.setStrokeWidth(dp(1f));
        canvas.drawLine(dp(8f), -dp(2f), dp(48f), -dp(4f), strokePaint);

        // 2 chú tuần lộc đang phi nước đại
        drawReindeer(canvas, dp(28f), dp(0f), elapsedSec * 6f);
        drawReindeer(canvas, dp(52f), -dp(2f), elapsedSec * 6f + 1.4f);

        canvas.restore();
    }

    private void drawReindeer(Canvas canvas, float rx, float ry, float gallopPhase) {
        boolean light = activeTheme.lightBackdrop;
        float bounce = (float) Math.sin(gallopPhase) * dp(1.8f);
        canvas.save();
        canvas.translate(rx, ry + bounce);
        int bodyColor = light ? 0x8592400E : 0x72F8FAFC;
        fillPaint.setColor(bodyColor);
        // Thân tuần lộc
        sharedRect.set(-dp(7f), -dp(3f), dp(6f), dp(3.5f));
        canvas.drawRoundRect(sharedRect, dp(3f), dp(3f), fillPaint);
        // Cổ & đầu
        canvas.drawCircle(dp(7.5f), -dp(5.5f), dp(3f), fillPaint);
        // Mũi đỏ Rudolph dễ thương
        fillPaint.setColor(0xB8E11D48);
        canvas.drawCircle(dp(10.5f), -dp(5.2f), dp(1.3f), fillPaint);
        // Sừng tuần lộc & chân phi
        strokePaint.setColor(bodyColor);
        strokePaint.setStrokeWidth(dp(1.2f));
        canvas.drawLine(dp(6f), -dp(8f), dp(4f), -dp(13f), strokePaint);
        canvas.drawLine(dp(7.5f), -dp(8f), dp(9.5f), -dp(13f), strokePaint);
        canvas.drawLine(-dp(4f), dp(3f), -dp(7f), dp(8f), strokePaint);
        canvas.drawLine(dp(4f), dp(3f), dp(8f), dp(8f), strokePaint);
        canvas.restore();
    }

    private void drawPineTree(Canvas canvas, float cx, float bottomY, float width, float height, boolean withSnowAndLights) {
        // Thân cây
        fillPaint.setColor(0x4578350F);
        canvas.drawRect(cx - width * 0.11f, bottomY - height * 0.16f, cx + width * 0.11f, bottomY, fillPaint);

        // 3 tầng tán lá thông
        fillPaint.setColor(0x5210B981);
        for (int tier = 0; tier < 3; tier++) {
            float tTop = bottomY - height * (0.48f + tier * 0.26f);
            float tBot = bottomY - height * (0.14f + tier * 0.24f);
            float halfW = width * (0.56f - tier * 0.13f);
            sharedPath.reset();
            sharedPath.moveTo(cx, tTop);
            sharedPath.lineTo(cx - halfW, tBot);
            sharedPath.lineTo(cx + halfW, tBot);
            sharedPath.close();
            canvas.drawPath(sharedPath, fillPaint);

            if (withSnowAndLights) {
                // Mũ tuyết trên đỉnh từng tầng tán
                fillPaint.setColor(0x55F1F5F9);
                sharedPath.reset();
                sharedPath.moveTo(cx, tTop);
                sharedPath.lineTo(cx - halfW * 0.42f, tTop + (tBot - tTop) * 0.42f);
                sharedPath.lineTo(cx + halfW * 0.42f, tTop + (tBot - tTop) * 0.42f);
                sharedPath.close();
                canvas.drawPath(sharedPath, fillPaint);
                fillPaint.setColor(0x5210B981);
            }
        }

        if (withSnowAndLights && !miniPreviewMode) {
            float blink = 0.5f + 0.5f * (float) Math.sin(elapsedSec * 2.5f + cx);
            int a = Math.round(70 + 95 * blink);
            fillPaint.setColor((a << 24) | 0x00FDE68A);
            canvas.drawCircle(cx, bottomY - height, dp(3f), fillPaint);
            fillPaint.setColor((a << 24) | 0x00FB7185);
            canvas.drawCircle(cx - width * 0.16f, bottomY - height * 0.44f, dp(2.2f), fillPaint);
            fillPaint.setColor((a << 24) | 0x0038BDF8);
            canvas.drawCircle(cx + width * 0.18f, bottomY - height * 0.30f, dp(2.2f), fillPaint);
        }
    }

    private void drawSnowflakeCrystal(Canvas canvas, float cx, float cy, float r, float rotRad, int color) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate((float) Math.toDegrees(rotRad));
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(dp(1.2f));
        for (int arm = 0; arm < 6; arm++) {
            canvas.rotate(60f);
            canvas.drawLine(0f, 0f, 0f, -r, strokePaint);
            canvas.drawLine(0f, -r * 0.62f, -r * 0.25f, -r * 0.82f, strokePaint);
            canvas.drawLine(0f, -r * 0.62f, r * 0.25f, -r * 0.82f, strokePaint);
        }
        canvas.restore();
    }

    // =========================================================================
    // 2. BIỂN SÂU: Sóng, tia sáng caustic, sứa phát sáng, cá, rùa biển, san hô & bọt khí
    // =========================================================================
    private void drawOceanScene(Canvas canvas, int w, int h) {
        boolean light = activeTheme.lightBackdrop;
        // Dải tia sáng mặt trời xuyên mặt nước phía trên
        fillPaint.setColor(light ? 0x2638BDF8 : 0x167DD3FC);
        for (int i = 0; i < 3; i++) {
            float sway = (float) Math.sin(elapsedSec * 0.6f + i * 1.4f) * dp(12f);
            float topX = w * (0.20f + i * 0.30f) + sway;
            sharedPath.reset();
            sharedPath.moveTo(topX - dp(16f), 0f);
            sharedPath.lineTo(topX + dp(24f), 0f);
            sharedPath.lineTo(topX + dp(70f), h * 0.65f);
            sharedPath.lineTo(topX - dp(40f), h * 0.65f);
            sharedPath.close();
            canvas.drawPath(sharedPath, fillPaint);
        }

        // Sóng nước dịu nhẹ sát đỉnh màn hình
        strokePaint.setColor(light ? 0x550284C7 : 0x387DD3FC);
        strokePaint.setStrokeWidth(dp(1.8f));
        sharedPath.reset();
        float waveBaseY = miniPreviewMode ? h * 0.22f : h * 0.06f;
        for (int x = 0; x <= w; x += Math.max(12, w / 22)) {
            float y = waveBaseY + (float) Math.sin(x * 0.025f + elapsedSec * 1.8f) * dp(3.5f);
            if (x == 0) sharedPath.moveTo(x, y);
            else sharedPath.lineTo(x, y);
        }
        canvas.drawPath(sharedPath, strokePaint);

        // Rạn san hô & rong biển đung đưa dọc đáy đại dương
        drawCoralAndSeaweed(canvas, w, h);

        // Sứa biển phát sáng trôi dập dềnh
        if (miniPreviewMode) {
            drawJellyfish(canvas, w * 0.78f, h * 0.48f + (float) Math.sin(elapsedSec * 1.5f) * dp(2.5f), 0.62f);
        } else {
            drawJellyfish(canvas, w * 0.82f, h * 0.26f + (float) Math.sin(elapsedSec * 1.3f) * dp(10f), 1.0f);
            drawJellyfish(canvas, w * 0.16f, h * 0.62f + (float) Math.cos(elapsedSec * 1.1f) * dp(8f), 0.78f);

            // Rùa biển bơi chậm tầng trên
            float turtleX = w * (1.12f - ((elapsedSec * 0.028f) % 1.25f));
            drawSeaTurtle(canvas, turtleX, h * 0.16f + (float) Math.sin(elapsedSec * 0.9f) * dp(5f));

            // Đàn cá nhỏ bơi ngang tầng giữa
            float schoolX = w * (((elapsedSec * 0.055f) % 1.30f) - 0.15f);
            drawFish(canvas, schoolX, h * 0.44f, dp(12f), true);
            drawFish(canvas, schoolX - dp(22f), h * 0.47f, dp(9f), true);
            drawFish(canvas, schoolX - dp(12f), h * 0.41f, dp(8f), true);
        }

        // Bọt khí nổi trong suốt
        int count = miniPreviewMode ? 12 : PARTICLE_COUNT;
        strokePaint.setStrokeWidth(dp(1.1f));
        int bubbleFillHex = light ? 0x0038BDF8 : 0x007DD3FC;
        int bubbleStrokeHex = light ? 0x000284C7 : 0x00BAE6FD;
        for (int i = 0; i < count; i++) {
            Particle p = particles[i];
            float px = p.xNorm * w;
            float py = p.yNorm * h;
            float r = dp(miniPreviewMode ? p.sizeDp * 0.85f : p.sizeDp * 1.35f);
            int fillA = Math.round(255 * p.baseAlpha * 0.24f);
            int strokeA = Math.round(255 * p.baseAlpha * 0.72f);
            fillPaint.setColor((fillA << 24) | bubbleFillHex);
            strokePaint.setColor((strokeA << 24) | bubbleStrokeHex);
            canvas.drawCircle(px, py, r, fillPaint);
            canvas.drawCircle(px, py, r, strokePaint);
        }
    }

    private void drawJellyfish(Canvas canvas, float cx, float cy, float scale) {
        boolean light = activeTheme.lightBackdrop;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);

        float pulse = 1f + 0.06f * (float) Math.sin(elapsedSec * 2.6f);
        // Quầng phát sáng sinh học
        fillPaint.setColor(light ? 0x2606B6D4 : 0x2022D3EE);
        canvas.drawCircle(0f, 0f, dp(26f), fillPaint);

        // Vòm đầu sứa bán nguyệt
        fillPaint.setColor(light ? 0x5C0284C7 : 0x5238BDF8);
        sharedRect.set(-dp(16f) * pulse, -dp(13f), dp(16f) * pulse, dp(11f));
        canvas.drawArc(sharedRect, 180f, 180f, true, fillPaint);

        strokePaint.setColor(light ? 0x800369A1 : 0x78BAE6FD);
        strokePaint.setStrokeWidth(dp(1.4f));
        canvas.drawArc(sharedRect, 180f, 180f, false, strokePaint);

        // 4 xúc tu uốn lượn mềm mại
        strokePaint.setColor(light ? 0x620284C7 : 0x587DD3FC);
        strokePaint.setStrokeWidth(dp(1.3f));
        for (int t = -1; t <= 2; t++) {
            float startX = (t - 0.5f) * dp(7f);
            float sway = (float) Math.sin(elapsedSec * 3.0f + t) * dp(4f);
            sharedPath.reset();
            sharedPath.moveTo(startX, -dp(1f));
            sharedPath.quadTo(startX + sway, dp(12f), startX - sway * 0.7f, dp(24f));
            canvas.drawPath(sharedPath, strokePaint);
        }
        canvas.restore();
    }

    private void drawFish(Canvas canvas, float cx, float cy, float len, boolean facingRight) {
        canvas.save();
        canvas.translate(cx, cy);
        if (!facingRight) canvas.scale(-1f, 1f);
        fillPaint.setColor(activeTheme.lightBackdrop ? 0x5E0284C7 : 0x48BAE6FD);
        sharedRect.set(-len, -len * 0.45f, len, len * 0.45f);
        canvas.drawOval(sharedRect, fillPaint);
        // Đuôi cá
        sharedPath.reset();
        sharedPath.moveTo(-len * 0.85f, 0f);
        sharedPath.lineTo(-len * 1.45f, -len * 0.45f);
        sharedPath.lineTo(-len * 1.45f, len * 0.45f);
        sharedPath.close();
        canvas.drawPath(sharedPath, fillPaint);
        canvas.restore();
    }

    private void drawSeaTurtle(Canvas canvas, float cx, float cy) {
        boolean light = activeTheme.lightBackdrop;
        canvas.save();
        canvas.translate(cx, cy);
        fillPaint.setColor(light ? 0x580D9488 : 0x4238BDF8);
        // Mai rùa
        sharedRect.set(-dp(15f), -dp(9f), dp(15f), dp(9f));
        canvas.drawOval(sharedRect, fillPaint);
        // Đầu rùa hướng trái
        canvas.drawCircle(-dp(18f), -dp(1f), dp(4.5f), fillPaint);
        // Vây bơi đập nhẹ
        float flap = (float) Math.sin(elapsedSec * 2.4f) * dp(4f);
        strokePaint.setColor(light ? 0x5E0D9488 : 0x4838BDF8);
        strokePaint.setStrokeWidth(dp(4f));
        canvas.drawLine(-dp(6f), -dp(6f), -dp(12f), -dp(16f) + flap, strokePaint);
        canvas.drawLine(-dp(6f), dp(6f), -dp(12f), dp(16f) - flap, strokePaint);
        canvas.restore();
    }

    private void drawCoralAndSeaweed(Canvas canvas, int w, int h) {
        // Rong biển đung đưa
        strokePaint.setColor(0x422DD4BF);
        strokePaint.setStrokeWidth(dp(miniPreviewMode ? 2.5f : 4.2f));
        float[] xs = miniPreviewMode ? new float[]{0.86f, 0.92f} : new float[]{0.06f, 0.11f, 0.88f, 0.94f};
        for (int i = 0; i < xs.length; i++) {
            float baseX = w * xs[i];
            float weedH = dp(miniPreviewMode ? 22f : (48f + (i % 2) * 22f));
            float sway = (float) Math.sin(elapsedSec * 1.4f + i) * dp(7f);
            sharedPath.reset();
            sharedPath.moveTo(baseX, h);
            sharedPath.quadTo(baseX + sway, h - weedH * 0.55f, baseX - sway * 0.6f, h - weedH);
            canvas.drawPath(sharedPath, strokePaint);
        }
        // Rạn san hô đáy biển
        if (!miniPreviewMode) {
            fillPaint.setColor(0x380EA5E9);
            canvas.drawCircle(w * 0.20f, h * 0.99f, dp(34f), fillPaint);
            canvas.drawCircle(w * 0.80f, h * 0.99f, dp(40f), fillPaint);
            fillPaint.setColor(0x30F472B6);
            canvas.drawCircle(w * 0.26f, h * 0.98f, dp(16f), fillPaint);
        }
    }

    // =========================================================================
    // 3. RỪNG XANH: Đồi núi sương, rừng cây nhiều lớp, hươu nai, chim bay, bướm & đom đóm
    // =========================================================================
    private void drawForestScene(Canvas canvas, int w, int h) {
        // 2 tầng đồi núi sương chiều sâu
        fillPaint.setColor(0x3010B981);
        sharedPath.reset();
        sharedPath.moveTo(0f, h);
        sharedPath.lineTo(0f, h * (miniPreviewMode ? 0.72f : 0.82f));
        sharedPath.quadTo(w * 0.35f, h * (miniPreviewMode ? 0.56f : 0.73f), w * 0.70f, h * (miniPreviewMode ? 0.70f : 0.80f));
        sharedPath.quadTo(w * 0.88f, h * (miniPreviewMode ? 0.78f : 0.84f), w, h * (miniPreviewMode ? 0.66f : 0.78f));
        sharedPath.lineTo(w, h);
        sharedPath.close();
        canvas.drawPath(sharedPath, fillPaint);

        fillPaint.setColor(0x45064E3B);
        sharedPath.reset();
        sharedPath.moveTo(0f, h);
        sharedPath.lineTo(0f, h * (miniPreviewMode ? 0.82f : 0.89f));
        sharedPath.quadTo(w * 0.50f, h * (miniPreviewMode ? 0.74f : 0.84f), w, h * (miniPreviewMode ? 0.84f : 0.90f));
        sharedPath.lineTo(w, h);
        sharedPath.close();
        canvas.drawPath(sharedPath, fillPaint);

        // Rừng cây & tán cổ thụ
        if (miniPreviewMode) {
            drawPineTree(canvas, w * 0.76f, h * 0.96f, dp(17f), dp(26f), false);
            drawPineTree(canvas, w * 0.88f, h * 0.98f, dp(14f), dp(22f), false);
        } else {
            drawPineTree(canvas, w * 0.08f, h * 0.95f, dp(36f), dp(64f), false);
            drawPineTree(canvas, w * 0.19f, h * 0.97f, dp(28f), dp(48f), false);
            drawBroadleafTree(canvas, w * 0.88f, h * 0.96f, dp(42f));
            // Chú hươu nai đứng trên triền đồi
            drawForestDeer(canvas, w * 0.74f, h * 0.86f);
            // Đàn chim rừng bay ngang trời
            float birdX = w * (((elapsedSec * 0.038f) % 1.25f) - 0.12f);
            drawBird(canvas, birdX, h * 0.15f, dp(9f), elapsedSec * 5.0f);
            drawBird(canvas, birdX - dp(22f), h * 0.18f, dp(7f), elapsedSec * 5.0f + 1.1f);
            // Bướm phát sáng bay dập dềnh
            float bfX = w * 0.25f + (float) Math.sin(elapsedSec * 0.8f) * dp(24f);
            float bfY = h * 0.34f + (float) Math.cos(elapsedSec * 1.3f) * dp(12f);
            drawButterfly(canvas, bfX, bfY, elapsedSec * 7.5f);
        }

        // Đom đóm vàng ấm áp phát sáng nhịp thở & lá rừng
        boolean light = activeTheme.lightBackdrop;
        int count = miniPreviewMode ? 12 : PARTICLE_COUNT;
        for (int i = 0; i < count; i++) {
            Particle p = particles[i];
            float px = p.xNorm * w;
            float py = p.yNorm * h;
            float rad = dp(miniPreviewMode ? p.sizeDp * 0.7f : p.sizeDp);
            float pulse = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(elapsedSec * 1.9f + p.phase));
            int haloA = Math.round(255 * p.baseAlpha * pulse * 0.30f);
            int coreA = Math.round(255 * p.baseAlpha * pulse);
            int hex = (i % 3 == 0) ? (light ? 0x00059669 : 0x0034D399) : (light ? 0x00D97706 : 0x00FDE68A);
            fillPaint.setColor((haloA << 24) | hex);
            canvas.drawCircle(px, py, rad * 2.4f, fillPaint);
            fillPaint.setColor((coreA << 24) | hex);
            canvas.drawCircle(px, py, rad * 0.72f, fillPaint);
        }
    }

    private void drawBroadleafTree(Canvas canvas, float cx, float bottomY, float radius) {
        fillPaint.setColor(0x4578350F);
        canvas.drawRect(cx - dp(4f), bottomY - radius * 1.4f, cx + dp(4f), bottomY, fillPaint);
        fillPaint.setColor(activeTheme.lightBackdrop ? 0x58059669 : 0x4834D399);
        canvas.drawCircle(cx, bottomY - radius * 1.55f, radius * 0.78f, fillPaint);
        canvas.drawCircle(cx - radius * 0.5f, bottomY - radius * 1.25f, radius * 0.56f, fillPaint);
        canvas.drawCircle(cx + radius * 0.45f, bottomY - radius * 1.25f, radius * 0.54f, fillPaint);
    }

    private void drawForestDeer(Canvas canvas, float cx, float cy) {
        int deerColor = activeTheme.lightBackdrop ? 0x7A78350F : 0x62A7F3D0;
        canvas.save();
        canvas.translate(cx, cy);
        fillPaint.setColor(deerColor);
        // Thân hươu
        sharedRect.set(-dp(13f), -dp(5f), dp(10f), dp(5f));
        canvas.drawRoundRect(sharedRect, dp(5f), dp(5f), fillPaint);
        // Cổ & đầu
        strokePaint.setColor(deerColor);
        strokePaint.setStrokeWidth(dp(4.2f));
        canvas.drawLine(dp(6f), -dp(2f), dp(11f), -dp(14f), strokePaint);
        canvas.drawCircle(dp(13f), -dp(16f), dp(4f), fillPaint);
        // Gạc hươu thanh mảnh & 4 chân
        strokePaint.setStrokeWidth(dp(1.5f));
        canvas.drawLine(dp(11f), -dp(19f), dp(8f), -dp(26f), strokePaint);
        canvas.drawLine(dp(13f), -dp(19f), dp(16f), -dp(26f), strokePaint);
        canvas.drawLine(dp(15f), -dp(23f), dp(19f), -dp(25f), strokePaint);
        strokePaint.setStrokeWidth(dp(2.1f));
        canvas.drawLine(-dp(9f), dp(4f), -dp(10f), dp(16f), strokePaint);
        canvas.drawLine(-dp(4f), dp(4f), -dp(4f), dp(16f), strokePaint);
        canvas.drawLine(dp(4f), dp(4f), dp(4f), dp(16f), strokePaint);
        canvas.drawLine(dp(8f), dp(4f), dp(9f), dp(16f), strokePaint);
        canvas.restore();
    }

    private void drawBird(Canvas canvas, float cx, float cy, float span, float flapPhase) {
        float wingY = (float) Math.sin(flapPhase) * span * 0.45f;
        strokePaint.setColor(activeTheme.lightBackdrop ? 0x6A065F46 : 0x55ECFDF5);
        strokePaint.setStrokeWidth(dp(1.6f));
        sharedPath.reset();
        sharedPath.moveTo(cx - span, cy - wingY);
        sharedPath.quadTo(cx - span * 0.45f, cy - span * 0.45f, cx, cy);
        sharedPath.quadTo(cx + span * 0.45f, cy - span * 0.45f, cx + span, cy - wingY);
        canvas.drawPath(sharedPath, strokePaint);
    }

    private void drawButterfly(Canvas canvas, float cx, float cy, float phase) {
        float wingW = dp(5.5f) * (0.55f + 0.45f * Math.abs((float) Math.sin(phase)));
        fillPaint.setColor(activeTheme.lightBackdrop ? 0x7AD97706 : 0x66FDE68A);
        canvas.drawOval(cx - wingW - dp(1f), cy - dp(4f), cx - dp(0.5f), cy + dp(4f), fillPaint);
        canvas.drawOval(cx + dp(0.5f), cy - dp(4f), cx + wingW + dp(1f), cy + dp(4f), fillPaint);
    }

    // =========================================================================
    // 4. KHÔNG GIAN: Hành tinh Sao Thổ có vành đai, hành tinh xanh, mặt trăng, sao 4 cánh & sao băng
    // =========================================================================
    private void drawSpaceScene(Canvas canvas, int w, int h) {
        // Sao Thổ có vành đai góc trên phải
        float saturnX = w * 0.82f;
        float saturnY = miniPreviewMode ? h * 0.48f : h * 0.16f;
        float saturnR = dp(miniPreviewMode ? 12f : 26f);
        drawSaturn(canvas, saturnX, saturnY, saturnR);

        if (!miniPreviewMode) {
            // Hành tinh xanh nhỏ góc dưới trái
            float earthX = w * 0.14f;
            float earthY = h * 0.78f;
            float earthR = dp(18f);
            fillPaint.setColor(0x2838BDF8);
            canvas.drawCircle(earthX, earthY, earthR * 1.45f, fillPaint);
            fillPaint.setColor(0x5838BDF8);
            canvas.drawCircle(earthX, earthY, earthR, fillPaint);
            fillPaint.setColor(0x4034D399);
            canvas.drawCircle(earthX - dp(5f), earthY - dp(3f), dp(6f), fillPaint);
            canvas.drawCircle(earthX + dp(6f), earthY + dp(4f), dp(5f), fillPaint);

            // Mặt trăng nhỏ góc trên trái
            float moonX = w * 0.16f;
            float moonY = h * 0.22f;
            fillPaint.setColor(0x45E2E8F0);
            canvas.drawCircle(moonX, moonY, dp(10f), fillPaint);
            fillPaint.setColor(0x3094A3B8);
            canvas.drawCircle(moonX - dp(3f), moonY - dp(2f), dp(2.4f), fillPaint);
            canvas.drawCircle(moonX + dp(3f), moonY + dp(3f), dp(1.8f), fillPaint);
        }

        // Bầu trời sao lấp lánh + ngôi sao 4 cánh
        boolean light = activeTheme.lightBackdrop;
        int count = miniPreviewMode ? 14 : PARTICLE_COUNT;
        for (int i = 0; i < count; i++) {
            Particle p = particles[i];
            float px = p.xNorm * w;
            float py = p.yNorm * h;
            float twinkle = 0.28f + 0.72f * (0.5f + 0.5f * (float) Math.sin(elapsedSec * 2.2f + p.phase));
            int alpha = Math.round(255 * p.baseAlpha * twinkle);
            int hex;
            if (light) {
                hex = (i % 5 == 0) ? 0x006D28D9 : ((i % 7 == 0) ? 0x002563EB : 0x007C3AED);
            } else {
                hex = (i % 5 == 0) ? 0x00C4B5FD : ((i % 7 == 0) ? 0x007DD3FC : 0x00FFFFFF);
            }
            if (p.special) {
                drawFourPointStar(canvas, px, py, dp(miniPreviewMode ? 3.8f : (4.5f + p.sizeDp * 0.7f)), (alpha << 24) | hex);
            } else {
                fillPaint.setColor((alpha << 24) | hex);
                canvas.drawCircle(px, py, dp(p.sizeDp * 0.55f), fillPaint);
            }
        }

        // 2 Sao băng lướt chéo định kỳ
        if (!miniPreviewMode) {
            drawShootingStar(canvas, w, h, elapsedSec % 5.5f, 0.88f, 0.08f);
            drawShootingStar(canvas, w, h, (elapsedSec + 2.7f) % 6.2f, 0.56f, 0.34f);
        }
    }

    private void drawSaturn(Canvas canvas, float cx, float cy, float r) {
        boolean light = activeTheme.lightBackdrop;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(-18f);

        // Vành đai sau
        strokePaint.setColor(light ? 0x557C3AED : 0x45C4B5FD);
        strokePaint.setStrokeWidth(r * 0.22f);
        sharedRect.set(-r * 2.05f, -r * 0.52f, r * 2.05f, r * 0.52f);
        canvas.drawArc(sharedRect, 180f, 180f, false, strokePaint);

        // Thân hành tinh Sao Thổ
        fillPaint.setColor(light ? 0x6E7C3AED : 0x66A78BFA);
        canvas.drawCircle(0f, 0f, r, fillPaint);
        fillPaint.setColor(light ? 0x48F59E0B : 0x35FDE68A);
        sharedRect.set(-r * 0.92f, -r * 0.24f, r * 0.92f, r * 0.14f);
        canvas.drawOval(sharedRect, fillPaint);

        // Vành đai trước
        strokePaint.setColor(light ? 0x856D28D9 : 0x75DDD6FE);
        strokePaint.setStrokeWidth(r * 0.22f);
        sharedRect.set(-r * 2.05f, -r * 0.52f, r * 2.05f, r * 0.52f);
        canvas.drawArc(sharedRect, 0f, 180f, false, strokePaint);

        canvas.restore();
    }

    private void drawFourPointStar(Canvas canvas, float cx, float cy, float r, int color) {
        fillPaint.setColor(color);
        float inner = r * 0.24f;
        sharedPath.reset();
        sharedPath.moveTo(cx, cy - r);
        sharedPath.lineTo(cx + inner, cy - inner);
        sharedPath.lineTo(cx + r, cy);
        sharedPath.lineTo(cx + inner, cy + inner);
        sharedPath.lineTo(cx, cy + r);
        sharedPath.lineTo(cx - inner, cy + inner);
        sharedPath.lineTo(cx - r, cy);
        sharedPath.lineTo(cx - inner, cy - inner);
        sharedPath.close();
        canvas.drawPath(sharedPath, fillPaint);
    }

    private void drawShootingStar(Canvas canvas, int w, int h, float cycle, float startXRatio, float startYRatio) {
        if (cycle >= 1.15f) return;
        boolean light = activeTheme.lightBackdrop;
        float t = cycle / 1.15f;
        float sx = w * (startXRatio - 0.48f * t);
        float sy = h * (startYRatio + 0.22f * t);
        float len = dp(44f);
        int alpha = Math.round(220 * (float) Math.sin(t * Math.PI));
        strokePaint.setColor((alpha << 24) | (light ? 0x006D28D9 : 0x00E0E7FF));
        strokePaint.setStrokeWidth(dp(1.8f));
        canvas.drawLine(sx, sy, sx + len, sy - len * 0.46f, strokePaint);
        fillPaint.setColor((alpha << 24) | (light ? 0x004C1D95 : 0x00FFFFFF));
        canvas.drawCircle(sx, sy, dp(2.2f), fillPaint);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateAnimationState();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) updateAnimationState();
        else stopAnimation();
    }

    private void updateAnimationState() {
        if (!activeTheme.atmospheric || !isAttachedToWindow() || getVisibility() != VISIBLE || isReducedMotion()) {
            stopAnimation();
            return;
        }
        if (!animating) {
            animating = true;
            lastFrameMs = 0L;
            postOnAnimation(frameTicker);
        }
    }

    private void stopAnimation() {
        animating = false;
        removeCallbacks(frameTicker);
    }

    private boolean isReducedMotion() {
        try {
            float scale = Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return scale == 0f;
        } catch (Exception e) {
            return false;
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
