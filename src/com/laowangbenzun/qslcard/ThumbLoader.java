package com.laowangbenzun.qslcard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * 后台解码 + 内存 LRU + 磁盘缩略图缓存。
 * 网格里只解码到需要的小尺寸，避免每格都读原图。
 */
public class ThumbLoader {

    private final LruCache<String, Bitmap> mem;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final File cacheDir;

    public ThumbLoader(Context c) {
        cacheDir = new File(c.getCacheDir(), "thumbs_v2");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        mem = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount();
            }
        };
    }

    /** 释放解码线程池与主线程待派发回调，宿主 Activity onDestroy 必须调用，杜绝每次进出页面泄漏 2 条线程。 */
    public void shutdown() {
        try {
            pool.shutdownNow();
        } catch (Throwable ignored) {
        }
        main.removeCallbacksAndMessages(null);
    }

    /** 缓存键含修改时间与文件长度：同路径覆盖/替换照片后立即刷新缩略图，不读旧缓存。 */
    static String makeKey(String path, int size) {
        File f = new File(path);
        return path + "@" + f.lastModified() + "_" + f.length() + "#" + size;
    }

    static String hashFileName(String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] dig = md.digest(key.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(dig.length * 2);
            for (int i = 0; i < dig.length; i++) {
                String h = Integer.toHexString(dig[i] & 0xFF);
                if (h.length() == 1) sb.append('0');
                sb.append(h);
            }
            return sb.toString() + ".jpg";
        } catch (Throwable t) {
            return Integer.toHexString(key.hashCode()) + "_" + key.length() + ".jpg";
        }
    }

    public void load(final String path, final int size, final ImageView iv) {
        if (iv == null) return;
        if (path == null || path.isEmpty()) {
            iv.setTag(null);
            iv.setImageDrawable(null);
            return;
        }
        final String key = makeKey(path, size);
        iv.setTag(key);
        Bitmap cached = mem.get(key);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageDrawable(null);
        try {
            pool.execute(new Runnable() {
                public void run() {
                    final Bitmap b = decode(path, size);
                    if (b == null || b.isRecycled()) return;
                    mem.put(key, b);
                    main.post(new Runnable() {
                        public void run() {
                            if (key.equals(iv.getTag())) iv.setImageBitmap(b);
                        }
                    });
                }
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    private Bitmap decode(String path, int size) {
        try {
            return decodeInternal(path, size);
        } catch (Throwable t) {
            return null;
        }
    }

    private Bitmap decodeInternal(String path, int size) {
        File src = new File(path);
        if (!src.exists()) return null;

        File cached = new File(cacheDir, hashFileName(makeKey(path, size)));
        if (cached.exists()) {
            Bitmap b = BitmapFactory.decodeFile(cached.getAbsolutePath());
            if (b != null) return b;
        }

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0) return null;

        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) {
            sample *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeFile(path, opts);
        if (b == null) return null;

        int max = Math.max(b.getWidth(), b.getHeight());
        if (max > size) {
            float s = size / (float) max;
            Bitmap scaled = Bitmap.createScaledBitmap(b,
                    Math.max(1, Math.round(b.getWidth() * s)),
                    Math.max(1, Math.round(b.getHeight() * s)), true);
            b.recycle();
            b = scaled;
        }

        // 临时文件写入后原子重命名，避免并发读/写入中断留下半截 JPG
        File tmp = new File(cacheDir, cached.getName() + "." + Thread.currentThread().getId() + ".tmp");
        try {
            FileOutputStream fos = new FileOutputStream(tmp);
            b.compress(Bitmap.CompressFormat.JPEG, 82, fos);
            fos.flush();
            fos.close();
            if (cached.exists()) cached.delete();
            tmp.renameTo(cached);
        } catch (IOException ignored) {
        } finally {
            if (tmp.exists()) tmp.delete();
        }
        return b;
    }
}
