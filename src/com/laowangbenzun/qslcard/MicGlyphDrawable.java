package com.laowangbenzun.qslcard;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** 自绘线性矢量麦克风小图标（零 PNG 依赖，颜色可随主题与录音态切换）。 */
public final class MicGlyphDrawable extends Drawable {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int color;

    public MicGlyphDrawable(int color) {
        this.color = color;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setColor(int c) {
        this.color = c;
        invalidateSelf();
    }

    public void setStrokeFactor(float factor) {
        paint.setStrokeWidth(2.0f * factor);
        invalidateSelf();
    }

    @Override
    public int getIntrinsicWidth() {
        return 48;
    }

    @Override
    public int getIntrinsicHeight() {
        return 48;
    }

    @Override
    protected void onBoundsChange(android.graphics.Rect bounds) {
        super.onBoundsChange(bounds);
        float w = bounds.width();
        paint.setStrokeWidth(Math.max(1.5f, w * 0.082f));
    }

    @Override
    public void draw(Canvas canvas) {
        android.graphics.Rect b = getBounds();
        float s = Math.min(b.width(), b.height()) / 24f;
        float ox = b.left + (b.width() - 24f * s) / 2f;
        float oy = b.top + (b.height() - 24f * s) / 2f;
        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(s, s);
        paint.setColor(color);

        // 麦头圆角矩形（上半部）
        rect.set(8.2f, 2.2f, 15.8f, 14.2f);
        canvas.drawRoundRect(rect, 3.8f, 3.8f, paint);
        // U 形收音托弧（下半圆）
        rect.set(4.4f, 6.5f, 19.6f, 19.0f);
        canvas.drawArc(rect, 15f, 150f, false, paint);
        // 立杆与底座
        canvas.drawLine(12f, 18.7f, 12f, 21.4f, paint);
        canvas.drawLine(8.2f, 21.4f, 15.8f, 21.4f, paint);

        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
