package com.laowangbenzun.qslcard;

import android.content.Context;
import android.view.View;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.animation.ValueAnimator;

/**
 * 漫射柔光玻璃 3.0（Frosted Glass · Clean Optical Model）：
 * 物理模型 = 通透薄染色玻璃膜（低 alpha 透出模糊极光光场） + 顶部内漫射受光（无线条填充渐变，圆角顺滑不断裂）
 *            + 环绕四角的连续极细折射棱线（恒定细线宽，无双线浮雕感） + 极细外折射描边 + 触点柔光内透。
 * 彻底去除：底部灰黑晕染暗带、局部脏光斑、黑白噪点颗粒、滚动斜光带、青色圆环与中心截断式白色发光条。
 * 所有 Shader 缓存复用零每帧分配；带 Shader 图层共享同一个 ColorMatrixColorFilter 线性衰减 setAlpha。
 */
public class GlassDrawable extends Drawable {

    private final Context ctx;
    private boolean darkMode;
    private float radius;
    private float[] radii;
    private int colorTop, colorBottom;
    private int rimTop, rimSide;
    private int borderColor, borderWidth;
    private int glowCenterColor, glowMidColor;
    private int glowRadiusDp = 220;
    private boolean opticsEnabled = true;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private LinearGradient fillShader;
    private int fillL = -1, fillT = -1, fillR = -1, fillB = -1, fillCT = 0, fillCB = 0;

    private LinearGradient rimShader;
    private int rimL = -1, rimT = -1, rimR = -1, rimCol = 0, rimSideCol = 0;
    private float rimY2 = -1f;
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rectF = new RectF();
    private final RectF innerRectF = new RectF();
    private final Path clipPath = new Path();
    private final Path borderPath = new Path();

    // 环绕玻璃切面的连续极细折射棱线（恒定细线宽 + 沿高度缓慢过渡的柔和透明度）
    private final Paint edgeLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private LinearGradient edgeLineShader;
    private int elT = -1, elB = -1, elKey = 0;

    private RadialGradient glowUnitShader;
    private final Matrix glowMatrix = new Matrix();
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // 真背景模糊采样层（悬浮 Dock / 弹窗接入：先画模糊后方色云，再叠薄 tint 膜）
    private BackdropBlur backdrop;
    private View backdropAnchor;
    private final Paint backdropPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix backdropMatrix = new Matrix();
    private final int[] backdropLoc = new int[2];

    private float gx, gy;
    private boolean pointSet;
    private float pressAlpha, pressRadiusFactor = 1f;
    private float bloomAlpha, bloomRadiusFactor = 0.2f;
    private boolean pressed;
    private ValueAnimator pressAnim;
    private ValueAnimator bloomAnim;
    private float scrollLightPhase = 0.5f;
    private float specCenterX = -1f;

    private int drawableAlpha = 255;
    private int filterAlphaApplied = 255;
    private final ColorMatrix alphaMatrix = new ColorMatrix();
    private ColorMatrixColorFilter alphaFilter = new ColorMatrixColorFilter(alphaMatrix);

    public GlassDrawable(Context ctx, int colorTop, int colorBottom, int radiusPx) {
        this.ctx = ctx;
        this.colorTop = colorTop;
        this.colorBottom = colorBottom;
        this.radius = radiusPx;
        this.radii = new float[]{radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx};
        boolean dark = (ctx.getResources().getConfiguration().uiMode & 0x30) == 0x20;
        this.darkMode = dark;
        this.rimTop = dark ? 0x22FFFFFF : 0x40FFFFFF;
        this.rimSide = dark ? 0x0EFFFFFF : 0x14FFFFFF;
        this.borderColor = dark ? 0x22FFFFFF : 0x152A4A7A;
        this.borderWidth = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.6f));
        rimPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setColor(this.borderColor);
        borderPaint.setStrokeWidth(this.borderWidth);
        edgeLinePaint.setStyle(Paint.Style.STROKE);
        if (dark) {
            this.glowCenterColor = 0x38A8D4FF;
            this.glowMidColor = 0x145B9BFF;
        } else {
            this.glowCenterColor = 0xC8FFFFFF;
            this.glowMidColor = 0x36FFFFFF;
        }
    }

    public static GlassDrawable soft(Context ctx, Palette p, float radiusDp) {
        GlassDrawable g = new GlassDrawable(ctx, p.glassTop, p.glassBottom, Motion.dp(ctx, radiusDp));
        g.opticsEnabled = true;
        g.setRimColors(p.rimTop, p.rimSide);
        g.setBorder(p.glassBorder, Math.max(1, Math.round(Motion.dp(ctx, 0.6f))));
        return g;
    }

    public static GlassDrawable solidCard(Context ctx, Palette p, float radiusDp) {
        GlassDrawable g = new GlassDrawable(ctx, p.solidTop, p.solidBottom, Motion.dp(ctx, radiusDp));
        g.opticsEnabled = true;
        g.setRimColors(p.rimTop, p.rimSide);
        g.setBorder(p.glassBorder, Math.max(1, Math.round(Motion.dp(ctx, 0.6f))));
        return g;
    }

    public static GlassDrawable accent(Context ctx, Palette p, float radiusDp) {
        GlassDrawable g = new GlassDrawable(ctx,
                p.dark ? 0xFF2E7CF6 : 0xFF2D7BF7,
                p.dark ? 0xFF4A98FF : 0xFF55AAFF,
                Motion.dp(ctx, radiusDp));
        g.opticsEnabled = true;
        g.setRimColors(0x52FFFFFF, 0x16FFFFFF);
        g.setBorder(0x2EFFFFFF, Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.6f)));
        g.glowCenterColor = 0x8CFFFFFF;
        g.glowMidColor = 0x28D8F0FF;
        return g;
    }

    public static GlassDrawable tonal(Context ctx, int fillColor, float radiusPx) {
        GlassDrawable g = new GlassDrawable(ctx, fillColor, fillColor, Math.round(radiusPx));
        g.opticsEnabled = false;
        g.setRimColors(0x00000000, 0x00000000);
        g.setBorder(0x00000000, 0);
        return g;
    }

    /** 将 tonal 升级为柔和玻璃胶囊（开启干净漫射顶光与细棱线，不添加任何灰底暗边）。 */
    public GlassDrawable asGlass() {
        opticsEnabled = true;
        if (rimTop == 0 && rimSide == 0) {
            rimTop = darkMode ? 0x24FFFFFF : 0x4CFFFFFF;
            rimSide = darkMode ? 0x0CFFFFFF : 0x1AFFFFFF;
        }
        invalidateSelf();
        return this;
    }

    public void setBackdrop(BackdropBlur blur, View anchorView) {
        backdrop = blur;
        backdropAnchor = anchorView;
        backdropPaint.setFilterBitmap(true);
        invalidateSelf();
    }

    public BackdropBlur getBackdrop() { return backdrop; }

    public void setOpticsEnabled(boolean enabled) { opticsEnabled = enabled; invalidateSelf(); }
    public boolean isOpticsEnabled() { return opticsEnabled; }
    public void setScrollLightPhase(float phase) { scrollLightPhase = Math.max(0f, Math.min(1f, phase)); }
    public float getScrollLightPhase() { return scrollLightPhase; }
    public float getSpecCenterX() { return specCenterX; }

    public void setBorder(int color, int widthPx) {
        borderColor = color;
        borderWidth = widthPx;
        borderPaint.setColor(color);
        borderPaint.setStrokeWidth(widthPx);
        applyDrawableAlphaFilter();
        invalidateSelf();
    }

    public void setRimColors(int topColor, int sideColor) {
        rimTop = topColor;
        rimSide = sideColor;
        invalidateSelf();
    }

    public void setColors(int topColor, int bottomColor) {
        colorTop = topColor;
        colorBottom = bottomColor;
        invalidateSelf();
    }

    public void setRadiusPx(float px) {
        radius = px;
        radii = new float[]{px, px, px, px, px, px, px, px};
        invalidateSelf();
    }

    public void setCornerRadii(float[] r) {
        radii = r;
        if (r != null && r.length >= 2) radius = r[0];
        invalidateSelf();
    }

    public float getCornerRadius() { return radius; }
    public int getFillTop() { return colorTop; }
    public int getFillBottom() { return colorBottom; }
    public int getBorderColor() { return borderColor; }
    public int getBorderWidth() { return borderWidth; }
    public int getRimTopColor() { return rimTop; }
    public float getGlowAlpha() { return Math.max(pressAlpha, bloomAlpha); }
    public float getPressRadiusFactor() { return pressRadiusFactor; }
    public float getBloomAlpha() { return bloomAlpha; }

    public void setTouchPoint(float x, float y) {
        Rect b = getBounds();
        boolean inBounds = x >= -b.width() * 0.25f && x <= b.width() * 1.25f;
        gx = b.left + x;
        gy = b.top + y;
        pointSet = x > -1000f && inBounds;
        if (pointSet) specCenterX = gx;
        invalidateSelf();
    }

    public void pulse() {
        Rect b = getBounds();
        gx = b.left + b.width() * 0.5f;
        gy = b.top + b.height() * 0.45f;
        pointSet = true;
        runBloom();
    }

    public void pulseAt(float x, float y) {
        Rect b = getBounds();
        gx = b.left + x;
        gy = b.top + y;
        pointSet = true;
        runBloom();
    }

    @Override
    public boolean isStateful() { return true; }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean nowPressed = false;
        if (state != null) {
            for (int s : state) {
                if (s == android.R.attr.state_pressed || s == android.R.attr.state_hovered) {
                    nowPressed = true;
                    break;
                }
            }
        }
        if (nowPressed != pressed) {
            pressed = nowPressed;
            animatePress(nowPressed ? 1f : 0f, nowPressed ? 1.15f : 0.8f, nowPressed);
        }
        return super.onStateChange(state);
    }

    private void animatePress(final float targetAlpha, final float targetFactor, boolean expanding) {
        if (pressAnim != null) { pressAnim.cancel(); pressAnim = null; }
        if (!Motion.animationsEnabled(ctx)) {
            pressAlpha = targetAlpha;
            pressRadiusFactor = targetFactor;
            invalidateSelf();
            return;
        }
        final float fromA = pressAlpha, fromF = pressRadiusFactor;
        pressAnim = ValueAnimator.ofFloat(0f, 1f);
        pressAnim.setDuration(expanding ? 240 : 380);
        pressAnim.setInterpolator(expanding ? Motion.EMPHASIZED : Motion.EASE_OUT);
        pressAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = animation.getAnimatedFraction();
                pressAlpha = fromA + (targetAlpha - fromA) * t;
                pressRadiusFactor = fromF + (targetFactor - fromF) * t;
                invalidateSelf();
            }
        });
        pressAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (pressAnim == animation) pressAnim = null;
            }
        });
        pressAnim.start();
    }

    private void runBloom() {
        if (bloomAnim != null) { bloomAnim.cancel(); bloomAnim = null; }
        if (!Motion.animationsEnabled(ctx)) { bloomAlpha = 0f; invalidateSelf(); return; }
        bloomAlpha = 0f;
        bloomRadiusFactor = 0.2f;
        bloomAnim = ValueAnimator.ofFloat(0f, 1f);
        bloomAnim.setDuration(620);
        bloomAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        bloomAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = animation.getAnimatedFraction();
                float easeOutT = 1f - (float) Math.pow(1f - t, 2.4);
                bloomRadiusFactor = 0.18f + easeOutT * 1.25f;
                bloomAlpha = (float) (Math.sin(t * Math.PI) * (1.0 - t * 0.3)) * 0.72f;
                invalidateSelf();
            }
        });
        bloomAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cleaned = false;
            private void clean() {
                if (cleaned) return;
                cleaned = true;
                bloomAnim = null;
                bloomAlpha = 0f;
                invalidateSelf();
            }
            @Override public void onAnimationEnd(android.animation.Animator animation) { clean(); }
            @Override public void onAnimationCancel(android.animation.Animator animation) { clean(); }
        });
        bloomAnim.start();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;

        rectF.set(b);
        if (radii == null || radii.length != 8) {
            radii = new float[]{radius, radius, radius, radius, radius, radius, radius, radius};
        }
        float[] effRadii = clampedRadii(b.width() * 0.5f, b.height() * 0.5f);

        clipPath.reset();
        clipPath.addRoundRect(rectF, effRadii, Path.Direction.CW);
        clipPath.close();

        applyDrawableAlphaFilter();
        float alphaScale = drawableAlpha / 255f;

        int save = canvas.save();
        canvas.clipPath(clipPath);

        // 1a. 真背景模糊底层（后方锐利照片/卡片已被多级降采样融成柔光色云，按屏幕坐标对位）
        boolean hasBackdrop = backdrop != null && backdrop.isReady() && backdropAnchor != null;
        if (hasBackdrop) {
            BackdropBlur.screenPosOf(backdropAnchor, backdropLoc);
            backdrop.applyMatrixForAnchor(backdropMatrix, backdropLoc[0], backdropLoc[1], b.left, b.top);
            backdropPaint.setShader(backdrop.getShader());
            canvas.drawRoundRect(rectF, effRadii[0], effRadii[0], backdropPaint);
            backdropPaint.setShader(null);
        }

        // 1. 通透薄染色玻璃底（真实透出下方极光光场/模糊背景）
        if (fillShader == null || fillL != b.left || fillT != b.top || fillR != b.right || fillB != b.bottom
                || fillCT != colorTop || fillCB != colorBottom) {
            fillL = b.left; fillT = b.top; fillR = b.right; fillB = b.bottom;
            fillCT = colorTop; fillCB = colorBottom;
            fillShader = new LinearGradient(0, b.top, 0, b.bottom, colorTop, colorBottom, Shader.TileMode.CLAMP);
        }
        fillPaint.setShader(fillShader);
        canvas.drawRoundRect(rectF, effRadii[0], effRadii[0], fillPaint);
        fillPaint.setShader(null);

        // 2. 顶部天光内漫射（FILL 渐变，无线条、圆角平滑过渡、向下自然消散）
        if (opticsEnabled && (rimTop != 0 || rimSide != 0)) {
            float rimEnd = b.top + b.height() * 0.62f;
            if (rimShader == null || rimL != b.left || rimT != b.top || rimR != b.right
                    || Float.compare(rimY2, rimEnd) != 0 || rimCol != rimTop || rimSideCol != rimSide) {
                rimL = b.left; rimT = b.top; rimR = b.right; rimY2 = rimEnd;
                rimCol = rimTop; rimSideCol = rimSide;
                rimShader = new LinearGradient(0, b.top, 0, rimEnd,
                        new int[]{rimTop, rimSide, 0x00FFFFFF},
                        new float[]{0f, 0.34f, 1f}, Shader.TileMode.CLAMP);
            }
            rimPaint.setShader(rimShader);
            canvas.drawRoundRect(rectF, effRadii[0], effRadii[0], rimPaint);
            rimPaint.setShader(null);
        }

        // 3. 触点柔光内透（大范围柔和径向光，无色散圈、无圆环）
        float diag = (float) Math.sqrt(b.width() * b.width() + b.height() * b.height());
        float baseRadius = Math.max(Motion.dp(ctx, glowRadiusDp) * 0.62f, diag * 0.62f);
        float cx = pointSet ? gx : b.centerX();
        float cy = pointSet ? gy : b.centerY();
        drawGlow(canvas, cx, cy, baseRadius * pressRadiusFactor, pressAlpha * alphaScale);
        drawGlow(canvas, cx, cy, baseRadius * bloomRadiusFactor, bloomAlpha * alphaScale);

        // 4. 环绕四角的连续极细折射棱线（恒定 0.55dp 细线宽，内侧贴合边界，四角圆润顺滑）
        if (opticsEnabled && (rimTop != 0 || rimSide != 0)) {
            float sw = Math.max(1f, ctx.getResources().getDisplayMetrics().density * 0.6f);
            edgeLinePaint.setStrokeWidth(sw);
            int topA = darkMode ? 0x30FFFFFF : 0x78FFFFFF;
            int sideA = darkMode ? 0x14FFFFFF : 0x38FFFFFF;
            int botA = darkMode ? 0x20FFFFFF : 0x44FFFFFF;
            int key = topA ^ sideA ^ botA;
            if (edgeLineShader == null || elT != b.top || elB != b.bottom || elKey != key) {
                elT = b.top; elB = b.bottom; elKey = key;
                edgeLineShader = new LinearGradient(0, b.top, 0, b.bottom,
                        new int[]{topA, sideA, botA},
                        new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
            }
            float inset = sw * 0.5f + 0.6f;
            innerRectF.set(b);
            innerRectF.inset(inset, inset);
            float ir = Math.max(0f, effRadii[0] - inset);
            edgeLinePaint.setShader(edgeLineShader);
            canvas.drawRoundRect(innerRectF, ir, ir, edgeLinePaint);
            edgeLinePaint.setShader(null);
        }

        canvas.restoreToCount(save);

        // 5. 极细外折射描边（内缩半线宽，不溢出边界）
        if (borderColor != 0 && borderWidth > 0) {
            float inset = borderWidth * 0.5f;
            innerRectF.set(b);
            innerRectF.inset(inset, inset);
            borderPath.reset();
            borderPath.addRoundRect(innerRectF, radiiMinus(inset), Path.Direction.CW);
            borderPath.close();
            canvas.drawPath(borderPath, borderPaint);
        }
    }

    private float[] borderRadiiArr;
    private float[] radiiMinus(float inset) {
        if (borderRadiiArr == null) borderRadiiArr = new float[8];
        float maxR = Math.min(rectF.width(), rectF.height()) * 0.5f;
        float scale = 1f;
        for (int i = 0; i < 8; i++) {
            float v = radii[i] - inset;
            borderRadiiArr[i] = v > 0f ? v : 0f;
        }
        for (int i = 0; i < 4; i++) {
            float rx = borderRadiiArr[i * 2];
            if (rx > maxR - inset && rx > 0f) scale = Math.min(scale, (maxR - inset) / rx);
        }
        if (scale < 1f) for (int i = 0; i < 8; i++) borderRadiiArr[i] *= scale;
        return borderRadiiArr;
    }

    private void drawGlow(Canvas canvas, float cx, float cy, float r, float alpha) {
        if (alpha <= 0.004f || r <= 1f) return;
        if (glowUnitShader == null) {
            glowUnitShader = new RadialGradient(0f, 0f, 1f,
                    new int[]{glowCenterColor, glowMidColor, glowCenterColor & 0x00FFFFFF},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
        }
        glowMatrix.reset();
        glowMatrix.setScale(r, r);
        glowMatrix.postTranslate(cx, cy);
        glowUnitShader.setLocalMatrix(glowMatrix);
        glowPaint.setShader(glowUnitShader);
        glowPaint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha * 255f))));
        canvas.drawCircle(cx, cy, r, glowPaint);
        glowPaint.setAlpha(255);
        glowPaint.setShader(null);
    }

    private float[] effRadiiTmp;
    private float[] clampedRadii(float maxRx, float maxRy) {
        float scale = 1f;
        for (int i = 0; i < 4; i++) {
            float rx = radii[i * 2], ry = radii[i * 2 + 1];
            if (rx > maxRx && rx > 0f) scale = Math.min(scale, maxRx / rx);
            if (ry > maxRy && ry > 0f) scale = Math.min(scale, maxRy / ry);
        }
        if (scale >= 1f) return radii;
        if (effRadiiTmp == null) effRadiiTmp = new float[8];
        for (int i = 0; i < 8; i++) effRadiiTmp[i] = radii[i] * scale;
        return effRadiiTmp;
    }

    private void applyDrawableAlphaFilter() {
        if (filterAlphaApplied == drawableAlpha) return;
        filterAlphaApplied = drawableAlpha;
        ColorFilter cf = null;
        if (drawableAlpha < 255) {
            float k = Math.max(0f, Math.min(1f, drawableAlpha / 255f));
            alphaMatrix.reset();
            float[] arr = alphaMatrix.getArray();
            arr[18] = k;
            alphaFilter = new ColorMatrixColorFilter(alphaMatrix);
            cf = alphaFilter;
        }
        fillPaint.setColorFilter(cf);
        rimPaint.setColorFilter(cf);
        borderPaint.setColorFilter(cf);
        edgeLinePaint.setColorFilter(cf);
        backdropPaint.setColorFilter(cf);
    }

    @Override
    public void setAlpha(int alpha) {
        drawableAlpha = Math.max(0, Math.min(255, alpha));
        fillPaint.setAlpha(255);
        applyDrawableAlphaFilter();
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        rimPaint.setColorFilter(colorFilter);
        borderPaint.setColorFilter(colorFilter);
        edgeLinePaint.setColorFilter(colorFilter);
        if (colorFilter != null) {
            drawableAlpha = 255;
            filterAlphaApplied = 255;
        } else {
            filterAlphaApplied = -1;
            applyDrawableAlphaFilter();
        }
        invalidateSelf();
    }

    @Override
    public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
