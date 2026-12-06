package com.laowangbenzun.qslcard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** 支持双指缩放、双击放大、单指拖动的大图控件。 */
public class ZoomImageView extends ImageView {

    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private Bitmap bmp;
    private float minScale = 1f;
    private float curScale = 1f;
    private float lastX, lastY;

    public ZoomImageView(Context c) {
        super(c);
        setScaleType(ScaleType.MATRIX);
        setBackgroundColor(0xFF000000);

        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float target = curScale * d.getScaleFactor();
                float max = minScale * 4f;
                if (target < minScale) target = minScale;
                if (target > max) target = max;
                float f = target / curScale;
                matrix.postScale(f, f, d.getFocusX(), d.getFocusY());
                curScale = target;
                setImageMatrix(matrix);
                return true;
            }
        });

        gestureDetector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (curScale > minScale * 1.2f) {
                    fit();
                } else {
                    zoomTo(minScale * 2.2f, e.getX(), e.getY());
                }
                return true;
            }
        });
    }

    public void setPhoto(Bitmap b) {
        bmp = b;
        setImageBitmap(b);
        fit();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        fit();
    }

    private void fit() {
        if (bmp == null || getWidth() == 0 || getHeight() == 0) return;
        float s = Math.min((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
        matrix.reset();
        matrix.postScale(s, s);
        matrix.postTranslate((getWidth() - bmp.getWidth() * s) / 2f,
                (getHeight() - bmp.getHeight() * s) / 2f);
        curScale = s;
        minScale = s;
        setImageMatrix(matrix);
    }

    private void zoomTo(float target, float px, float py) {
        float max = minScale * 4f;
        if (target > max) target = max;
        float f = target / curScale;
        matrix.postScale(f, f, px, py);
        curScale = target;
        clamp();
        setImageMatrix(matrix);
    }

    private void clamp() {
        if (bmp == null) return;
        RectF r = new RectF(0, 0, bmp.getWidth(), bmp.getHeight());
        matrix.mapRect(r);
        float dx = 0, dy = 0;
        if (r.width() <= getWidth()) {
            dx = (getWidth() - r.width()) / 2f - r.left;
        } else if (r.left > 0) {
            dx = -r.left;
        } else if (r.right < getWidth()) {
            dx = getWidth() - r.right;
        }
        if (r.height() <= getHeight()) {
            dy = (getHeight() - r.height()) / 2f - r.top;
        } else if (r.top > 0) {
            dy = -r.top;
        } else if (r.bottom < getHeight()) {
            dy = getHeight() - r.bottom;
        }
        if (dx != 0 || dy != 0) matrix.postTranslate(dx, dy);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        scaleDetector.onTouchEvent(e);
        gestureDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress() && e.getPointerCount() == 1 && curScale > minScale * 1.001f) {
                    float dx = e.getX() - lastX;
                    float dy = e.getY() - lastY;
                    lastX = e.getX();
                    lastY = e.getY();
                    matrix.postTranslate(dx, dy);
                    clamp();
                    setImageMatrix(matrix);
                }
                break;
            default:
                break;
        }
        return true;
    }
}
