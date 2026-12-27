package com.laowangbenzun.qslcard;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.BitmapShader;
import android.view.View;

/**
 * 轻量真背景模糊采样器（Backdrop Blur 2.0 · 真高斯模糊 + 窄带采样）：
 *
 * 原理：
 * 1. 将玻璃后方的背景层与内容层绘制到独立低分辨率离屏位图（不绘制玻璃自身所在 View，天然无自反馈鬼影）；
 * 2. 对低分辨率像素数组做 3 轮可分离盒式滤波（水平 + 垂直），数学上等价于高斯模糊核（σ ≈ 2.45 texel），
 *    彻底消除纯双线性放大产生的马赫带分段条纹，文字与照片硬边完全融化为柔光色云；
 * 3. 玻璃内通过 BitmapShader 双线性插值放大采样，并依据屏幕坐标精确对位。
 *
 * 安全与性能：
 * - 悬浮 Dock 只截取 Dock 附近的一条窄带（约 150dp 高），View.draw 自动裁剪剔除无关卡片，滚动开销亚毫秒级；
 * - 所有 Bitmap / Shader / int[] 缓冲只创建一次反复复用，刷新时不触发 GC；
 * - 不修改任何被采样 View 的 visibility / alpha / layout 属性，零闪烁；带重入锁保护。
 */
public class BackdropBlur {
    private static final int RAW_W = 160;
    private static final int BLUR_W = 72;
    private static final int BOX_RADIUS = 2;
    private static final int BOX_PASSES = 3;

    private Bitmap rawBmp, blurBmp;
    private Canvas rawCanvas, blurCanvas;
    private BitmapShader shader;
    private int rawH = 1, blurH = 1;
    private int[] pixBufA, pixBufB;

    private final Paint filterPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix resetMatrix = new Matrix();
    private final RectF tmpDst = new RectF();
    private final int[] locTmp = new int[2];

    private boolean ready;
    private boolean capturing;
    private int srcScreenX, srcScreenY;
    private float srcW, srcH;

    public boolean isReady() { return ready; }
    public int getBitmapWidth() { return blurBmp != null ? blurBmp.getWidth() : 1; }
    public int getBitmapHeight() { return blurBmp != null ? blurBmp.getHeight() : 1; }

    /**
     * 计算 View 在屏幕上的位置：沿父 View 链累加布局坐标（未附着 View 也准确），已附着时再叠加窗口屏幕偏移。
     */
    public static void screenPosOf(View v, int[] out) {
        if (v == null || out == null || out.length < 2) return;
        int sx = 0, sy = 0;
        View cur = v, root = v;
        while (cur != null) {
            sx += cur.getLeft();
            sy += cur.getTop();
            root = cur;
            cur = (cur.getParent() instanceof View) ? (View) cur.getParent() : null;
        }
        if (root != null && root.getParent() != null) {
            int[] rl = new int[2];
            root.getLocationOnScreen(rl);
            sx += rl[0] - root.getLeft();
            sy += rl[1] - root.getTop();
        }
        out[0] = sx;
        out[1] = sy;
    }

    private void ensureBuffers(int srcWidth, int bandHeightPx) {
        float ratio = (float) bandHeightPx / (float) Math.max(1, srcWidth);
        int wantRawH = Math.max(10, Math.round(RAW_W * ratio));
        int wantBlurH = Math.max(8, Math.round(BLUR_W * ratio));
        if (blurBmp != null && Math.abs(rawH - wantRawH) <= 2 && blurH == wantBlurH) return;
        rawH = wantRawH;
        blurH = wantBlurH;
        rawBmp = Bitmap.createBitmap(RAW_W, rawH, Bitmap.Config.ARGB_8888);
        blurBmp = Bitmap.createBitmap(BLUR_W, blurH, Bitmap.Config.ARGB_8888);
        rawCanvas = new Canvas(rawBmp);
        blurCanvas = new Canvas(blurBmp);
        int n = BLUR_W * blurH;
        pixBufA = new int[n];
        pixBufB = new int[n];
        shader = new BitmapShader(blurBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        ready = false;
    }

    /**
     * 抓取背景层 + 内容层（不含玻璃自身）的完整或指定纵向带区域。
     *
     * @param bandTopY    采样上边界相对 background 左上角的纵向像素偏移（-1 表示从头）
     * @param bandBottomY 采样下边界相对 background 左上角的纵向像素偏移（-1 表示到底）
     */
    public void captureLayers(View background, View content, int fallbackBgColor, int bandTopY, int bandBottomY) {
        if (capturing) return;
        View ref = (background != null && background.getWidth() > 0 && background.getHeight() > 0) ? background : content;
        if (ref == null || ref.getWidth() <= 0 || ref.getHeight() <= 0 || ref.getVisibility() != View.VISIBLE) return;

        capturing = true;
        try {
            int w = ref.getWidth();
            int top = bandTopY >= 0 ? Math.max(0, bandTopY) : 0;
            int bottom = bandBottomY >= 0 ? Math.min(ref.getHeight(), bandBottomY) : ref.getHeight();
            if (bottom - top < 8) { top = 0; bottom = ref.getHeight(); }
            int bandH = bottom - top;

            ensureBuffers(w, bandH);
            screenPosOf(ref, locTmp);
            srcScreenX = locTmp[0];
            srcScreenY = locTmp[1] + top;
            srcW = w;
            srcH = bandH;

            rawCanvas.save();
            resetMatrix.reset();
            rawCanvas.setMatrix(resetMatrix);
            rawCanvas.drawColor(fallbackBgColor);
            rawCanvas.scale((float) RAW_W / (float) w, (float) rawH / (float) bandH);

            if (background != null && background.getWidth() > 0 && background.getHeight() > 0) {
                screenPosOf(background, locTmp);
                rawCanvas.save();
                rawCanvas.translate(locTmp[0] - srcScreenX, locTmp[1] - srcScreenY);
                background.draw(rawCanvas);
                rawCanvas.restore();
            }
            if (content != null && content != background && content.getWidth() > 0 && content.getHeight() > 0) {
                screenPosOf(content, locTmp);
                rawCanvas.save();
                rawCanvas.translate(locTmp[0] - srcScreenX, locTmp[1] - srcScreenY);
                content.draw(rawCanvas);
                rawCanvas.restore();
            }
            rawCanvas.restore();

            blurAndDownsample();
            ready = true;
        } catch (Throwable ignored) {
        } finally {
            capturing = false;
        }
    }

    public void captureLayers(View background, View content, int fallbackBgColor) {
        captureLayers(background, content, fallbackBgColor, -1, -1);
    }

    /** 单层一次性抓取（用于弹窗对后方 Activity 的静态全屏模糊采样）。 */
    public void capture(View source, int fallbackBgColor) {
        if (capturing || source == null || source.getWidth() <= 0 || source.getHeight() <= 0) return;
        if (source.getVisibility() != View.VISIBLE) return;
        capturing = true;
        try {
            int w = source.getWidth(), h = source.getHeight();
            ensureBuffers(w, h);
            screenPosOf(source, locTmp);
            srcScreenX = locTmp[0];
            srcScreenY = locTmp[1];
            srcW = w;
            srcH = h;

            rawCanvas.save();
            resetMatrix.reset();
            rawCanvas.setMatrix(resetMatrix);
            rawCanvas.drawColor(fallbackBgColor);
            rawCanvas.scale((float) RAW_W / (float) w, (float) rawH / (float) h);
            source.draw(rawCanvas);
            rawCanvas.restore();

            blurAndDownsample();
            ready = true;
        } catch (Throwable ignored) {
        } finally {
            capturing = false;
        }
    }

    /** 双线性降采样到小位图后，在 int[] 上做多轮可分离盒式模糊（近似高斯核）。 */
    private void blurAndDownsample() {
        tmpDst.set(0, 0, BLUR_W, blurH);
        blurCanvas.drawBitmap(rawBmp, null, tmpDst, filterPaint);
        blurBmp.getPixels(pixBufA, 0, BLUR_W, 0, 0, BLUR_W, blurH);
        for (int pass = 0; pass < BOX_PASSES; pass++) {
            blurHorizontal(pixBufA, pixBufB, BLUR_W, blurH, BOX_RADIUS);
            blurVertical(pixBufB, pixBufA, BLUR_W, blurH, BOX_RADIUS);
        }
        blurBmp.setPixels(pixBufA, 0, BLUR_W, 0, 0, BLUR_W, blurH);
    }

    private static void blurHorizontal(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int sr = 0, sg = 0, sb = 0, sa = 0;
            for (int x = -r; x <= r; x++) {
                int c = src[row + clamp(x, w)];
                sa += (c >>> 24); sr += ((c >> 16) & 0xFF); sg += ((c >> 8) & 0xFF); sb += (c & 0xFF);
            }
            for (int x = 0; x < w; x++) {
                dst[row + x] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int outC = src[row + clamp(x - r, w)];
                int inC = src[row + clamp(x + r + 1, w)];
                sa += (inC >>> 24) - (outC >>> 24);
                sr += ((inC >> 16) & 0xFF) - ((outC >> 16) & 0xFF);
                sg += ((inC >> 8) & 0xFF) - ((outC >> 8) & 0xFF);
                sb += (inC & 0xFF) - (outC & 0xFF);
            }
        }
    }

    private static void blurVertical(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int x = 0; x < w; x++) {
            int sr = 0, sg = 0, sb = 0, sa = 0;
            for (int y = -r; y <= r; y++) {
                int c = src[clamp(y, h) * w + x];
                sa += (c >>> 24); sr += ((c >> 16) & 0xFF); sg += ((c >> 8) & 0xFF); sb += (c & 0xFF);
            }
            for (int y = 0; y < h; y++) {
                int idx = y * w + x;
                dst[idx] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int outC = src[clamp(y - r, h) * w + x];
                int inC = src[clamp(y + r + 1, h) * w + x];
                sa += (inC >>> 24) - (outC >>> 24);
                sr += ((inC >> 16) & 0xFF) - ((outC >> 16) & 0xFF);
                sg += ((inC >> 8) & 0xFF) - ((outC >> 8) & 0xFF);
                sb += (inC & 0xFF) - (outC & 0xFF);
            }
        }
    }

    private static int clamp(int v, int max) {
        return v < 0 ? 0 : (v >= max ? max - 1 : v);
    }

    /** 根据宿主 View 在屏幕上的位置与玻璃 Bounds 偏移，计算模糊采样矩阵并绑定到 Shader。 */
    public void applyMatrixForAnchor(Matrix out, int anchorScreenX, int anchorScreenY, float bLeft, float bTop) {
        if (!ready || shader == null) return;
        float offX = (float) (anchorScreenX - srcScreenX) + bLeft;
        float offY = (float) (anchorScreenY - srcScreenY) + bTop;
        float kx = srcW / (float) BLUR_W;
        float ky = srcH / (float) blurH;
        out.setScale(kx, ky);
        out.postTranslate(-offX, -offY);
        shader.setLocalMatrix(out);
    }

    public Shader getShader() {
        return shader;
    }
}
