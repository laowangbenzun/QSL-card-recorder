package com.laowangbenzun.qslcard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * 语音录入声波动画控件（HyperOS 柔光风格，自绘 7 根圆角能量柱）：
 * - RECORDING：随麦克风实时音量平滑起伏；
 * - LOADING：AI 解析中呈正弦流动波纹；
 * - IDLE / DONE：静态柔和波形。
 * 仅在可见时自驱动重绘，离开界面自动停帧省电。
 */
public final class VoiceWaveView extends View {

    public static final int MODE_IDLE = 0;
    public static final int MODE_RECORDING = 1;
    public static final int MODE_LOADING = 2;
    public static final int MODE_DONE = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int mode = MODE_IDLE;
    private int barColor = 0xFF1B66DE;
    private float level; // 0..1 实时平滑音量
    private float phase;
    private boolean runningLoop;

    public VoiceWaveView(Context context) {
        super(context);
    }

    public void setColor(int color) {
        this.barColor = color;
        invalidate();
    }

    public void setMode(int mode) {
        this.mode = mode;
        if (mode == MODE_RECORDING || mode == MODE_LOADING) startLoop();
        else stopLoop();
        invalidate();
    }

    public int getMode() {
        return mode;
    }

    public void setLevel(float l) {
        float clamped = Math.max(0f, Math.min(1f, l));
        // 平滑趋近，避免跳变刺眼
        this.level = this.level * 0.45f + clamped * 0.55f;
        invalidate();
    }

    private final Runnable frameTick = new Runnable() {
        @Override
        public void run() {
            if (!runningLoop || !isShown()) {
                runningLoop = false;
                return;
            }
            phase += (mode == MODE_LOADING ? 0.24f : 0.17f);
            if (mode == MODE_RECORDING) level *= 0.94f;
            invalidate();
            postDelayed(this, 40);
        }
    };

    private void startLoop() {
        if (runningLoop) return;
        runningLoop = true;
        postDelayed(frameTick, 20);
    }

    private void stopLoop() {
        runningLoop = false;
        removeCallbacks(frameTick);
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            if (mode == MODE_RECORDING || mode == MODE_LOADING) startLoop();
        } else {
            stopLoop();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopLoop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = 7;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float barW = dp(3.2f);
        float gap = dp(2.4f);
        float totalW = n * barW + (n - 1) * gap;
        float left = (w - totalW) / 2f;
        float cy = h / 2f;
        paint.setColor(barColor);
        for (int i = 0; i < n; i++) {
            float centerFactor = 1f - Math.abs(i - (n - 1) / 2f) / ((n + 1) / 2f); // 中间高两边低
            float base = 0.22f + 0.2f * centerFactor;
            float amp = 0f;
            if (mode == MODE_RECORDING) {
                amp = (0.12f + level * 0.85f * centerFactor)
                        * (0.75f + 0.25f * (float) Math.sin(phase * 1.7 + i * 0.85));
            } else if (mode == MODE_LOADING) {
                amp = 0.25f + 0.45f * (0.5f + 0.5f * (float) Math.sin(phase - i * 0.75));
            } else if (mode == MODE_DONE) {
                base = 0.35f + 0.25f * centerFactor;
            }
            float ratio = Math.min(1f, Math.max(0.12f, base + amp * 0.7f));
            float bh = Math.max(barW, ratio * h);
            float x = left + i * (barW + gap);
            rect.set(x, cy - bh / 2f, x + barW, cy + bh / 2f);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint);
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
