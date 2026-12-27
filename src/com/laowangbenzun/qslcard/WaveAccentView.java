package com.laowangbenzun.qslcard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** 电台主题装饰图形：空态徽标（柔光渐变徽章 + 电波）与卡片背景淡电波水印。 */
public class WaveAccentView extends View {
    public static final int KIND_EMBLEM = 0;
    public static final int KIND_WATERMARK = 1;

    private final int kind;
    private final Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float glowPulse;
    private ValueAnimator pulseAnim;

    public WaveAccentView(Context context, Palette palette, int kind) {
        super(context);
        this.p = palette;
        this.kind = kind;
    }

    public int getKind() { return kind; }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (kind == KIND_EMBLEM) drawEmblem(canvas, w, h);
        else drawWatermark(canvas, w, h);
    }

    private void drawEmblem(Canvas canvas, float w, float h) {
        float s = Math.min(w, h);
        float cx = w / 2f, cy = h / 2f;
        float haloR = s * (0.46f + glowPulse * 0.06f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x1A3482FF);
        canvas.drawCircle(cx, cy, haloR, paint);

        float pad = s * 0.11f;
        RectF box = new RectF(pad, pad, w - pad, h - pad);
        float r = s * 0.25f;
        paint.setShader(new LinearGradient(0, pad, w, h, 0xFF3B92FF, 0xFF2E6BF0, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(box, r, r, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, s * 0.012f));
        paint.setColor(0x66FFFFFF);
        RectF rim = new RectF(box.left + s * 0.014f, box.top + s * 0.014f, box.right - s * 0.014f, box.bottom - s * 0.014f);
        canvas.drawRoundRect(rim, r, r, paint);

        float wx = cx, wy = cy + s * 0.04f;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(s * 0.034f);
        paint.setColor(Color.WHITE);
        for (int i = 1; i <= 3; i++) {
            float rr = s * (0.05f + i * 0.062f);
            path.reset();
            path.addArc(new RectF(wx - rr, wy - rr, wx + rr, wy + rr), 205f, 130f);
            canvas.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(wx, wy, s * 0.032f, paint);
        paint.setStrokeWidth(s * 0.03f);
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawLine(wx, wy, wx, box.bottom - s * 0.13f, paint);
    }

    private void drawWatermark(Canvas canvas, float w, float h) {
        float cx = w * 0.85f, cy = h * 0.32f;
        int accentRgb = p.accent & 0x00FFFFFF;
        // 柔和底晕 + 4 段内收电波弧：完整落在右上区域，不与左上频段胶囊或类别胶囊重叠
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(((p.dark ? 16 : 11) << 24) | accentRgb);
        canvas.drawCircle(cx, cy, h * 0.23f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(1.8f, h * 0.019f));
        for (int i = 1; i <= 4; i++) {
            float rr = h * (0.12f + i * 0.14f);
            int alpha = (p.dark ? 48 : 38) - i * 5;
            paint.setColor(((alpha & 0xFF) << 24) | accentRgb);
            path.reset();
            path.addArc(new RectF(cx - rr, cy - rr, cx + rr, cy + rr), 124f, 112f);
            canvas.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(((p.dark ? 68 : 52) << 24) | accentRgb);
        canvas.drawCircle(cx, cy, h * 0.042f, paint);
    }

    public float getGlowPulse() { return glowPulse; }

    private void syncPulse() {
        boolean should = kind == KIND_EMBLEM && isShown()
                && getWindowVisibility() == android.view.View.VISIBLE
                && Motion.animationsEnabled(getContext());
        if (should && (pulseAnim == null || !pulseAnim.isRunning())) {
            pulseAnim = ValueAnimator.ofFloat(0f, 1f);
            pulseAnim.setDuration(2600);
            pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnim.setRepeatMode(ValueAnimator.REVERSE);
            pulseAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    glowPulse = animation.getAnimatedFraction();
                    invalidate();
                }
            });
            pulseAnim.start();
        } else if (!should) {
            stopPulse();
        }
    }

    private void stopPulse() {
        if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncPulse();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (pulseAnim != null) { pulseAnim.cancel(); pulseAnim = null; }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        syncPulse();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        syncPulse();
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (!isVisible) stopPulse();
        else syncPulse();
    }
}
