package com.laowangbenzun.qslcard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * 柔光玻璃下方的「环境色光池」：让半透明玻璃控件透出柔和环境色调，
 * 慢速呼吸漂移不抢视觉焦点；指尖触控光流带惯性阻尼平滑跟随指尖、松手留柔和余晖淡出。
 */
public class AuroraBackdrop extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private Palette p;
    private RadialGradient gradA, gradB, gradC, gradD;
    private RadialGradient touchUnitShader;
    private final Matrix touchMatrix = new Matrix();
    private ValueAnimator breathAnim;
    private float breathPhase = 0.5f;
    private float touchX, touchY, targetTouchX, targetTouchY, touchAlpha;
    private ValueAnimator touchFollowAnim;
    private boolean touchActive;
    private long lastBreathDrawMs = 0L;
    private long lastFollowDrawMs = 0L;
    private long lastFollowTickMs = 0L;

    public AuroraBackdrop(Context context, Palette palette) {
        super(context);
        p = palette;
        buildShaders();
    }

    public void setPalette(Palette palette) {
        p = palette;
        buildShaders();
        invalidate();
    }

    private void buildShaders() {
        gradA = radial(p.ambientA);
        gradB = radial(p.ambientB);
        gradC = radial(p.ambientC);
        gradD = radial(p.dark ? 0x4228B8E8 : 0x46FFA0B8);
        int rgb = p.ambientTouch | 0xFF000000;
        touchUnitShader = new RadialGradient(0f, 0f, 1f,
                new int[]{rgb, (rgb & 0x00FFFFFF) | 0x55000000, rgb & 0x00FFFFFF},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
    }

    private static RadialGradient radial(int color) {
        int a0 = (color >>> 24) & 0xFF;
        int rgb = color & 0x00FFFFFF;
        int c1 = (((int) (a0 * 0.72f)) & 0xFF) << 24 | rgb;
        int c2 = (((int) (a0 * 0.24f)) & 0xFF) << 24 | rgb;
        return new RadialGradient(0, 0, 100f, new int[]{color, c1, c2, rgb},
                new float[]{0f, 0.34f, 0.7f, 1f}, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        canvas.drawColor(p.bg);

        float dx = (breathPhase - 0.5f) * w * 0.045f;
        float dy = (0.5f - breathPhase) * h * 0.022f;

        drawPool(canvas, gradA, w * 0.88f + dx, h * 0.06f + dy, w * 1.08f);
        drawPool(canvas, gradB, w * 0.04f - dx * 0.8f, h * 0.34f - dy, w * 1.0f);
        drawPool(canvas, gradC, w * 0.90f + dx * 0.5f, h * 0.68f + dy * 1.2f, w * 1.06f);
        drawPool(canvas, gradD, w * 0.14f - dx * 0.6f, h * 0.94f, w * 0.98f);

        if (touchAlpha > 0.004f) {
            int a = Math.round(((p.ambientTouch >>> 24) & 0xFF) * touchAlpha);
            float radius = Math.min(w, h) * 0.42f;
            touchMatrix.reset();
            touchMatrix.setScale(radius, radius);
            touchMatrix.postTranslate(touchX, touchY);
            touchUnitShader.setLocalMatrix(touchMatrix);
            paint.setShader(touchUnitShader);
            paint.setAlpha(Math.max(0, Math.min(255, a)));
            canvas.drawCircle(touchX, touchY, radius, paint);
            paint.setAlpha(255);
            paint.setShader(null);
        }
    }

    private void drawPool(Canvas canvas, RadialGradient grad, float cx, float cy, float radius) {
        matrix.reset();
        matrix.setScale(radius / 100f, radius / 100f);
        matrix.postTranslate(cx, cy);
        grad.setLocalMatrix(matrix);
        paint.setShader(grad);
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
    }

    public void setTouchLight(float x, float y, boolean active) {
        if (!Motion.animationsEnabled(getContext())) {
            stopTouchFollow();
            touchX = x;
            touchY = y;
            targetTouchX = x;
            targetTouchY = y;
            touchAlpha = active ? 1f : 0f;
            touchActive = active;
            invalidate();
            return;
        }
        targetTouchX = x;
        targetTouchY = y;
        if (active) {
            // 全新落指时以指尖当前位置为起点（余晖位置不跨界乱窜）；惯性跟手交给统一帧时钟平滑插值
            if (!touchActive) {
                touchX = x;
                touchY = y;
            }
            touchActive = true;
            // 即时一点柔光热度保证轻点也可见，随后由统一时钟平滑升至满光强（不再只停在 0.34 发虚）
            if (touchAlpha < 0.3f) touchAlpha = 0.3f;
        } else {
            touchActive = false;
            if (touchAlpha <= 0.004f) {
                touchAlpha = 0f;
                stopTouchFollow();
                invalidate();
                return;
            }
        }
        startTouchFollow();
        invalidate();
    }

    /**
     * 单一帧时钟同时驱动「触点惯性跟随」与「光强趋近包络」：
     * 按住时光强平滑趋近 1 并稳定保持、位置带阻尼跟随指尖；松手时光强平滑衰减为温暖余晖直至归零后自动停表。
     * 彻底消除淡出动画与跟手/增亮逻辑互相覆盖光强导致的“按着屏幕光却自己熄灭”或重按亮度卡住问题。
     */
    private void startTouchFollow() {
        if (touchFollowAnim != null && touchFollowAnim.isRunning()) return;
        stopTouchFollow();
        lastFollowTickMs = 0L;
        touchFollowAnim = ValueAnimator.ofFloat(0f, 1f);
        touchFollowAnim.setDuration(16);
        touchFollowAnim.setRepeatCount(ValueAnimator.INFINITE);
        touchFollowAnim.setInterpolator(new LinearInterpolator());
        touchFollowAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                long now = android.os.SystemClock.uptimeMillis();
                float dtMs = lastFollowTickMs > 0L ? (float) (now - lastFollowTickMs) : 16f;
                lastFollowTickMs = now;
                if (dtMs < 2f) dtMs = 16f;
                if (dtMs > 64f) dtMs = 64f;

                float dx = targetTouchX - touchX;
                float dy = targetTouchY - touchY;
                float posTau = touchActive ? 38f : 85f;
                float kp = 1f - (float) Math.exp(-dtMs / posTau);
                touchX += dx * kp;
                touchY += dy * kp;

                float targetA = touchActive ? 1f : 0f;
                float aTau = touchActive ? 72f : 105f;
                float ka = 1f - (float) Math.exp(-dtMs / aTau);
                touchAlpha += (targetA - touchAlpha) * ka;
                if (Math.abs(targetA - touchAlpha) < 0.002f) touchAlpha = targetA;

                if (!touchActive && touchAlpha <= 0.004f) {
                    touchAlpha = 0f;
                    touchX = targetTouchX;
                    touchY = targetTouchY;
                    stopTouchFollow();
                    invalidate();
                    return;
                }
                if (now - lastFollowDrawMs >= 14L) {
                    lastFollowDrawMs = now;
                    invalidate();
                }
            }
        });
        touchFollowAnim.start();
    }

    private void stopTouchFollow() {
        if (touchFollowAnim != null) {
            touchFollowAnim.cancel();
            touchFollowAnim = null;
        }
        lastFollowTickMs = 0L;
    }

    public float getTouchAlpha() { return touchAlpha; }
    public float getTouchX() { return touchX; }
    public float getTouchY() { return touchY; }
    public boolean isTouchActive() { return touchActive; }
    public float getBreathPhase() { return breathPhase; }

    public boolean isBreathing() { return breathAnim != null && breathAnim.isRunning(); }

    private void syncBreath() {
        boolean should = isShown() && getWindowVisibility() == View.VISIBLE
                && Motion.animationsEnabled(getContext());
        if (should) {
            if (breathAnim == null || !breathAnim.isRunning()) {
                if (breathAnim != null) breathAnim.cancel();
                breathAnim = ValueAnimator.ofFloat(0f, 1f);
                breathAnim.setDuration(9000);
                breathAnim.setRepeatCount(ValueAnimator.INFINITE);
                breathAnim.setRepeatMode(ValueAnimator.REVERSE);
                breathAnim.setInterpolator(new LinearInterpolator());
                breathAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator animation) {
                        breathPhase = animation.getAnimatedFraction();
                        long now = android.os.SystemClock.uptimeMillis();
                        if (now - lastBreathDrawMs >= 30L) {
                            lastBreathDrawMs = now;
                            invalidate();
                        }
                    }
                });
                breathAnim.start();
            }
        } else {
            boolean changed = breathAnim != null || breathPhase != 0.5f;
            if (breathAnim != null) {
                breathAnim.cancel();
                breathAnim = null;
            }
            breathPhase = 0.5f;
            if (changed) invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        syncBreath();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncBreath();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (breathAnim != null) {
            breathAnim.cancel();
            breathAnim = null;
        }
        stopTouchFollow();
        touchAlpha = 0f;
        touchActive = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        syncBreath();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        syncBreath();
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (!isVisible) {
            if (breathAnim != null) {
                breathAnim.cancel();
                breathAnim = null;
                breathPhase = 0.5f;
                invalidate();
            }
            stopTouchFollow();
            touchAlpha = 0f;
            touchActive = false;
        } else {
            syncBreath();
        }
    }
}
