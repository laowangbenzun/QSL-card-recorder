package com.laowangbenzun.qslcard;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/**
 * 支持双指缩放、双击放大、单指拖动的大图控件（多指 id 追踪防双指抬起瞬移 + 动画任意时刻打断 curScale 精确同步）。
 */
public class ZoomImageView extends ImageView {

    private final Matrix matrix = new Matrix();
    private final float[] mVals = new float[9];
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private Bitmap bmp;
    private float minScale = 1f;
    private float curScale = 1f;
    private float lastX, lastY;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private ValueAnimator zoomAnim;
    private VelocityTracker velocityTracker;
    private float swipeAccumDx;
    private float swipeDownX, swipeDownY;
    private boolean swipingHorizontally;
    private OnPhotoSwipeListener swipeListener;

    public interface OnPhotoSwipeListener {
        void onHorizontalFling(int dir);
    }

    public void setOnPhotoSwipeListener(OnPhotoSwipeListener l) {
        swipeListener = l;
    }

    public ZoomImageView(Context c) {
        super(c);
        setScaleType(ScaleType.MATRIX);
        setBackgroundColor(0xFF000000);

        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                cancelZoomAnim();
                float target = curScale * d.getScaleFactor();
                float max = minScale * 4f;
                if (target < minScale) target = minScale;
                if (target > max) target = max;
                float f = curScale > 0f ? target / curScale : 1f;
                matrix.postScale(f, f, d.getFocusX(), d.getFocusY());
                clamp();
                syncScaleFromMatrix();
                setImageMatrix(matrix);
                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector detector) {
                super.onScaleEnd(detector);
                syncScaleFromMatrix();
                clamp();
                setImageMatrix(matrix);
            }
        });

        gestureDetector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (curScale > minScale * 1.2f) {
                    animateFit();
                } else {
                    animateZoomTo(minScale * 2.2f, e.getX(), e.getY());
                }
                return true;
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        fit();
    }

    private void fit() {
        if (bmp == null || bmp.isRecycled() || getWidth() == 0 || getHeight() == 0) return;
        float s = Math.min((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
        matrix.reset();
        matrix.postScale(s, s);
        matrix.postTranslate((getWidth() - bmp.getWidth() * s) / 2f,
                (getHeight() - bmp.getHeight() * s) / 2f);
        curScale = s;
        minScale = s;
        setImageMatrix(matrix);
    }

    public void setPhoto(Bitmap b) {
        cancelZoomAnim();
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        swipingHorizontally = false;
        swipeAccumDx = 0f;
        Bitmap old = bmp;
        bmp = b;
        if (b == null) setImageDrawable(null);
        else setImageBitmap(b);
        if (old != null && old != b && !old.isRecycled()) {
            try { old.recycle(); } catch (Throwable ignored) {}
        }
        fit();
    }

    public void recycleBitmap() {
        cancelZoomAnim();
        Bitmap old = bmp;
        bmp = null;
        setImageDrawable(null);
        if (old != null && !old.isRecycled()) {
            try { old.recycle(); } catch (Throwable ignored) {}
        }
    }

    private void cancelZoomAnim() {
        if (zoomAnim != null) {
            zoomAnim.cancel();
            zoomAnim = null;
        }
    }

    /** 从当前 matrix 实际缩放值同步 curScale，保证动画中途被打断后 curScale 与屏幕所见严格一致。 */
    private void syncScaleFromMatrix() {
        matrix.getValues(mVals);
        float sx = mVals[Matrix.MSCALE_X];
        if (sx > 0f) curScale = sx;
    }

    public float getCurrentScale() { return curScale; }
    public float getMinScale() { return minScale; }

    private void animateMatrixTo(final Matrix endM, final float endScale, final boolean isFit) {
        cancelZoomAnim();
        final Matrix startM = new Matrix(matrix);
        zoomAnim = ValueAnimator.ofFloat(0f, 1f);
        zoomAnim.setDuration(260);
        zoomAnim.setInterpolator(Motion.EMPHASIZED);
        final float[] sv = new float[9];
        final float[] ev = new float[9];
        final float[] ov = new float[9];
        startM.getValues(sv);
        endM.getValues(ev);
        zoomAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = ((Float) animation.getAnimatedValue()).floatValue();
                for (int i = 0; i < 9; i++) ov[i] = sv[i] + (ev[i] - sv[i]) * t;
                matrix.setValues(ov);
                clamp();
                syncScaleFromMatrix();
                setImageMatrix(matrix);
            }
        });
        zoomAnim.addListener(new AnimatorListenerAdapter() {
            private boolean finished = false;

            private void finishUp(boolean completed, Animator animator) {
                if (finished) return;
                finished = true;
                if (completed) {
                    matrix.set(endM);
                    clamp();
                    setImageMatrix(matrix);
                    curScale = endScale;
                    if (isFit) minScale = endScale;
                } else {
                    // 被新手势打断：保持当前停在半路的矩阵，curScale 取当前真实矩阵比例，绝不跳回旧值
                    syncScaleFromMatrix();
                    clamp();
                    setImageMatrix(matrix);
                }
                if (zoomAnim == animator) zoomAnim = null;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                finishUp(true, animation);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                finishUp(false, animation);
            }
        });
        zoomAnim.start();
    }

    private void animateZoomTo(float target, float px, float py) {
        float max = minScale * 4f;
        if (target > max) target = max;
        if (!Motion.animationsEnabled(getContext())) {
            zoomTo(target, px, py);
            return;
        }
        Matrix endM = new Matrix(matrix);
        float f = curScale > 0f ? target / curScale : 1f;
        endM.postScale(f, f, px, py);
        Matrix mSave = new Matrix(endM);
        Matrix bak = new Matrix(matrix);
        matrix.set(mSave);
        clamp();
        matrix.getValues(evTmp);
        matrix.set(bak);
        mSave.setValues(evTmp);
        animateMatrixTo(mSave, target, false);
    }

    private final float[] evTmp = new float[9];

    private void animateFit() {
        if (bmp == null || bmp.isRecycled() || getWidth() == 0 || getHeight() == 0) {
            fit();
            return;
        }
        if (!Motion.animationsEnabled(getContext())) {
            fit();
            return;
        }
        float s = Math.min((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
        Matrix endM = new Matrix();
        endM.postScale(s, s);
        endM.postTranslate((getWidth() - bmp.getWidth() * s) / 2f,
                (getHeight() - bmp.getHeight() * s) / 2f);
        animateMatrixTo(endM, s, true);
    }

    private void zoomTo(float target, float px, float py) {
        float max = minScale * 4f;
        if (target > max) target = max;
        float f = curScale > 0f ? target / curScale : 1f;
        matrix.postScale(f, f, px, py);
        clamp();
        syncScaleFromMatrix();
        setImageMatrix(matrix);
    }

    private final RectF tmpRect = new RectF();

    private void clamp() {
        if (bmp == null || bmp.isRecycled()) return;
        tmpRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
        matrix.mapRect(tmpRect);
        float dx = 0, dy = 0;
        if (tmpRect.width() <= getWidth()) {
            dx = (getWidth() - tmpRect.width()) / 2f - tmpRect.left;
        } else if (tmpRect.left > 0) {
            dx = -tmpRect.left;
        } else if (tmpRect.right < getWidth()) {
            dx = getWidth() - tmpRect.right;
        }
        if (tmpRect.height() <= getHeight()) {
            dy = (getHeight() - tmpRect.height()) / 2f - tmpRect.top;
        } else if (tmpRect.top > 0) {
            dy = -tmpRect.top;
        } else if (tmpRect.bottom < getHeight()) {
            dy = getHeight() - tmpRect.bottom;
        }
        if (dx != 0 || dy != 0) matrix.postTranslate(dx, dy);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (zoomAnim != null && a == MotionEvent.ACTION_DOWN) {
            cancelZoomAnim();
            syncScaleFromMatrix();
        }
        scaleDetector.onTouchEvent(e);
        gestureDetector.onTouchEvent(e);
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(e);

        switch (a) {
            case MotionEvent.ACTION_DOWN: {
                cancelZoomAnim();
                activePointerId = e.getPointerId(0);
                lastX = e.getX();
                lastY = e.getY();
                swipeDownX = e.getX();
                swipeDownY = e.getY();
                swipeAccumDx = 0f;
                swipingHorizontally = false;
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                // 第二根手指加入时进入缩放意图：清掉横滑状态，防止误切图
                swipingHorizontally = false;
                swipeAccumDx = 0f;
                break;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int upId = e.getPointerId(e.getActionIndex());
                if (upId == activePointerId) {
                    int newIdx = e.getActionIndex() == 0 ? 1 : 0;
                    if (newIdx < e.getPointerCount()) {
                        activePointerId = e.getPointerId(newIdx);
                        lastX = e.getX(newIdx);
                        lastY = e.getY(newIdx);
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID;
                    }
                    // 切换手指后重新以当前触点作为基准，杜绝用旧 DOWN 位置计算 dx 导致图片瞬移飞出屏幕
                    swipeDownX = lastX;
                    swipeDownY = lastY;
                    swipingHorizontally = false;
                    swipeAccumDx = 0f;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                int idx = activePointerId != MotionEvent.INVALID_POINTER_ID
                        ? e.findPointerIndex(activePointerId) : -1;
                if (idx < 0) {
                    if (e.getPointerCount() > 0) {
                        activePointerId = e.getPointerId(0);
                        idx = 0;
                        lastX = e.getX(0);
                        lastY = e.getY(0);
                    } else {
                        break;
                    }
                }
                float curX = e.getX(idx);
                float curY = e.getY(idx);
                if (!scaleDetector.isInProgress() && curScale > minScale * 1.001f) {
                    float dx = curX - lastX;
                    float dy = curY - lastY;
                    lastX = curX;
                    lastY = curY;
                    matrix.postTranslate(dx, dy);
                    clamp();
                    setImageMatrix(matrix);
                } else if (!scaleDetector.isInProgress() && curScale <= minScale * 1.05f
                        && swipeListener != null && e.getPointerCount() == 1) {
                    float totalDx = curX - swipeDownX;
                    float totalDy = curY - swipeDownY;
                    int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                    if (Math.abs(totalDx) > slop * 1.5f && Math.abs(totalDx) > Math.abs(totalDy) * 1.3f) {
                        swipingHorizontally = true;
                    }
                    if (swipingHorizontally) {
                        swipeAccumDx = totalDx;
                        matrix.reset();
                        float s = minScale;
                        matrix.postScale(s, s);
                        float tx = (getWidth() - (bmp != null ? bmp.getWidth() * s : getWidth())) / 2f;
                        float ty = (getHeight() - (bmp != null ? bmp.getHeight() * s : getHeight())) / 2f;
                        matrix.postTranslate(tx + totalDx * 0.62f, ty);
                        curScale = s;
                        setImageMatrix(matrix);
                    }
                }
                lastX = curX;
                lastY = curY;
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000);
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                boolean isUp = a == MotionEvent.ACTION_UP;
                if (isUp && swipingHorizontally
                        && Math.abs(swipeAccumDx) > getResources().getDisplayMetrics().density * 56f) {
                    int dir = swipeAccumDx < 0 ? 1 : -1;
                    fit();
                    swipingHorizontally = false;
                    swipeAccumDx = 0f;
                    activePointerId = MotionEvent.INVALID_POINTER_ID;
                    if (swipeListener != null) swipeListener.onHorizontalFling(dir);
                    return true;
                } else if (swipingHorizontally) {
                    // 未达阈值松手：260ms 平滑弹簧回弹归位，不再 fit() 瞬跳回原位
                    animateFit();
                } else if (curScale <= minScale * 1.05f && bmp != null) {
                    // 双指捏合略缩放了一点点后松手：柔和吸附回适配尺寸
                    float s = minScale;
                    if (Math.abs(curScale - s) / s > 0.004f || Math.abs(curScale - minScale) > 0.001f) {
                        animateFit();
                    }
                }
                swipingHorizontally = false;
                swipeAccumDx = 0f;
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                break;
            }
            default:
                break;
        }
        return true;
    }
}
