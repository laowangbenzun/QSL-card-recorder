package com.laowangbenzun.qslcard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * 手绘路径打勾多选圆钮（不依赖任何字体的 ✓ 字形，彻底杜绝部分 ROM 字体缺字方框或基线偏移）：
 * 勾选时填充圆柔和放大回弹，白色打勾路径沿长度精确描绘 0->100%；取消勾选平滑收回。
 */
public class CheckDotView extends View {

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path checkPath = new Path();

    private boolean checked;
    private float checkProgress = 0f;
    private float circleScale = 1f;
    private int accentColor = 0xFF2D7BF7;
    private int borderColor = 0xFF8A93A6;
    private int unselectedFill = 0x80FFFFFF;
    private int checkColor = Color.WHITE;
    private ValueAnimator anim;
    private final float density;

    public CheckDotView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        checkPaint.setStyle(Paint.Style.STROKE);
        checkPaint.setStrokeCap(Paint.Cap.ROUND);
        checkPaint.setStrokeJoin(Paint.Join.ROUND);
        checkPaint.setStrokeWidth(2.1f * density);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(1f, 1.25f * density));
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setColors(int accent, int border, int fillUnselected, int check) {
        accentColor = accent;
        borderColor = border;
        unselectedFill = fillUnselected;
        checkColor = check;
        invalidate();
    }

    public boolean isChecked() { return checked; }

    public float getCheckProgress() { return checkProgress; }

    /** 无动画直接落终态（列表复用绑定默认走此方法，绝不串状态）。 */
    public void setCheckedImmediate(boolean value) {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        checked = value;
        checkProgress = value ? 1f : 0f;
        circleScale = 1f;
        invalidate();
    }

    /** 用户点击触发的状态切换：带手绘描绘与弹性放大。 */
    public void setCheckedAnimated(boolean value) {
        if (checked == value && anim == null) {
            setCheckedImmediate(value);
            return;
        }
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        checked = value;
        if (!Motion.animationsEnabled(getContext())) {
            setCheckedImmediate(value);
            return;
        }
        final float fromP = checkProgress;
        final float toP = value ? 1f : 0f;
        final float startScale = value ? Math.min(circleScale, 0.76f) : circleScale;
        circleScale = startScale;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(value ? 320 : 190);
        anim.setInterpolator(new android.view.animation.LinearInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = animation.getAnimatedFraction();
                checkProgress = fromP + (toP - fromP) * (value ? Motion.EASE_OUT.getInterpolation(t) : t);
                if (value) {
                    circleScale = startScale + (1f - startScale) * Motion.SPRING.getInterpolation(t);
                } else {
                    circleScale = startScale + (1f - startScale) * t;
                }
                invalidate();
            }
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (anim == animation) anim = null;
            }
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        super.onDetachedFromWindow();
    }

    private static int blendAlpha(int c1, int c2, float t) {
        float k = t < 0f ? 0f : (t > 1f ? 1f : t);
        int a = (int) ((c1 >>> 24) + (((c2 >>> 24) & 0xFF) - (c1 >>> 24)) * k + 0.5f);
        int r = ((c1 >> 16) & 0xFF);
        int g = ((c1 >> 8) & 0xFF);
        int b = (c1 & 0xFF);
        // 未选中的圆圈在浅色下接近白底，填充渐变只调 alpha 与色彩向主色靠拢
        int rr = (int) (r + (((c2 >> 16) & 0xFF) - r) * k + 0.5f);
        int gg = (int) (g + (((c2 >> 8) & 0xFF) - g) * k + 0.5f);
        int bb = (int) (b + ((c2 & 0xFF) - b) * k + 0.5f);
        return ((a & 0xFF) << 24) | ((rr & 0xFF) << 16) | ((gg & 0xFF) << 8) | (bb & 0xFF);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float r = Math.min(w, h) * 0.5f - strokePaint.getStrokeWidth() * 0.6f;

        int fillCol = blendAlpha(unselectedFill, accentColor, checkProgress);
        fillPaint.setColor(fillCol);
        canvas.drawCircle(cx, cy, Math.max(1f, r * circleScale), fillPaint);

        // 勾选完成后细描边与主色融为一体，未选中时保持清晰轮廓
        int strokeCol = blendAlpha(borderColor, accentColor, checkProgress);
        strokePaint.setColor(strokeCol);
        canvas.drawCircle(cx, cy, Math.max(1f, r * circleScale), strokePaint);

        if (checkProgress > 0.005f) {
            float x0 = cx - w * 0.205f, y0 = cy + h * 0.015f;
            float x1 = cx - w * 0.055f, y1 = cy + h * 0.165f;
            float x2 = cx + w * 0.225f, y2 = cy - h * 0.165f;
            float l1 = (float) Math.hypot(x1 - x0, y1 - y0);
            float l2 = (float) Math.hypot(x2 - x1, y2 - y1);
            float len = checkProgress * (l1 + l2);
            checkPaint.setColor(checkColor);
            checkPath.reset();
            checkPath.moveTo(x0, y0);
            if (len <= l1) {
                float f = l1 > 0f ? len / l1 : 0f;
                checkPath.lineTo(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f);
            } else {
                checkPath.lineTo(x1, y1);
                float rest = Math.min(l2, len - l1);
                float f2 = l2 > 0f ? rest / l2 : 0f;
                checkPath.lineTo(x1 + (x2 - x1) * f2, y1 + (y2 - y1) * f2);
            }
            canvas.drawPath(checkPath, checkPaint);
        }
    }
}
