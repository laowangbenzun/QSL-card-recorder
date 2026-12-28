package com.laowangbenzun.qslcard;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** 纯代码矢量线性图标：不依赖 XML drawable 资源表，圆角线帽，任何环境都能清晰渲染。 */
public class IconDrawable extends Drawable {
    public static final int BACK = 0;
    public static final int SEARCH = 1;
    public static final int ADD = 2;
    public static final int CHEVRON_RIGHT = 3;
    public static final int CAMERA = 4;
    public static final int CLOSE = 5;
    public static final int CHEVRON_DOWN = 6;
    public static final int INFO = 7;
    public static final int STATS = 8;

    private final int kind;
    private int color;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int intrinsicPx;

    public IconDrawable(int kind, int color) {
        this(kind, color, 24);
    }

    public IconDrawable(int kind, int color, int intrinsicPx) {
        this.kind = kind;
        this.color = color;
        this.intrinsicPx = intrinsicPx;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
    }

    public int getKind() { return kind; }
    public int getColor() { return color; }

    public void setColor(int c) {
        color = c;
        paint.setColor(c);
        invalidateSelf();
    }

    @Override
    public int getIntrinsicWidth() { return intrinsicPx; }

    @Override
    public int getIntrinsicHeight() { return intrinsicPx; }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float bw = b.width();
        float bh = b.height();
        if (bw <= 0 || bh <= 0) return;
        float s = Math.min(bw, bh) / 24f;
        float ox = b.left + (bw - 24f * s) / 2f;
        float oy = b.top + (bh - 24f * s) / 2f;
        int save = canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(s, s);
        paint.setColor(color);
        paint.setStrokeWidth(2.2f);

        switch (kind) {
            case BACK:
                path.reset();
                path.moveTo(14.5f, 5.5f);
                path.lineTo(8f, 12f);
                path.lineTo(14.5f, 18.5f);
                canvas.drawPath(path, paint);
                break;
            case CHEVRON_RIGHT:
                path.reset();
                path.moveTo(9.5f, 5.5f);
                path.lineTo(16f, 12f);
                path.lineTo(9.5f, 18.5f);
                canvas.drawPath(path, paint);
                break;
            case SEARCH:
                paint.setStrokeWidth(2.1f);
                canvas.drawCircle(10.8f, 10.8f, 6.3f, paint);
                path.reset();
                path.moveTo(15.6f, 15.6f);
                path.lineTo(20f, 20f);
                canvas.drawPath(path, paint);
                break;
            case ADD:
                paint.setStrokeWidth(2.4f);
                path.reset();
                path.moveTo(12f, 5.2f);
                path.lineTo(12f, 18.8f);
                path.moveTo(5.2f, 12f);
                path.lineTo(18.8f, 12f);
                canvas.drawPath(path, paint);
                break;
            case CAMERA:
                paint.setStrokeWidth(1.8f);
                path.reset();
                path.moveTo(4f, 7.5f);
                path.lineTo(7.2f, 7.5f);
                path.lineTo(8.6f, 5.2f);
                path.lineTo(15.4f, 5.2f);
                path.lineTo(16.8f, 7.5f);
                path.lineTo(20f, 7.5f);
                path.cubicTo(21.2f, 7.5f, 21.2f, 8.4f, 21.2f, 8.7f);
                path.lineTo(21.2f, 18f);
                path.lineTo(20f, 19.2f);
                path.lineTo(4f, 19.2f);
                path.lineTo(2.8f, 18f);
                path.lineTo(2.8f, 8.7f);
                path.cubicTo(2.8f, 8.0f, 3.3f, 7.5f, 4f, 7.5f);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawCircle(12f, 13f, 3.2f, paint);
                break;
            case CLOSE:
                paint.setStrokeWidth(2.0f);
                path.reset();
                path.moveTo(6.8f, 6.8f);
                path.lineTo(17.2f, 17.2f);
                path.moveTo(17.2f, 6.8f);
                path.lineTo(6.8f, 17.2f);
                canvas.drawPath(path, paint);
                break;
            case CHEVRON_DOWN:
                paint.setStrokeWidth(2.2f);
                path.reset();
                path.moveTo(6.5f, 9.5f);
                path.lineTo(12f, 15f);
                path.lineTo(17.5f, 9.5f);
                canvas.drawPath(path, paint);
                break;
            case INFO:
                paint.setStrokeWidth(1.9f);
                path.reset();
                canvas.drawCircle(12f, 12f, 8.6f, paint);
                paint.setStrokeWidth(2.3f);
                path.moveTo(12f, 11.4f);
                path.lineTo(12f, 16.4f);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12f, 7.8f, 1.4f, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case STATS:
                paint.setStrokeWidth(2.7f);
                path.reset();
                path.moveTo(5.8f, 13.6f);
                path.lineTo(5.8f, 19.0f);
                path.moveTo(12f, 5.6f);
                path.lineTo(12f, 19.0f);
                path.moveTo(18.2f, 9.8f);
                path.lineTo(18.2f, 19.0f);
                canvas.drawPath(path, paint);
                break;
            default:
                break;
        }
        canvas.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
