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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
        cacheDir = new File(c.getCacheDir(), "thumbs");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        mem = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount();
            }
        };
    }

    public void load(final String path, final int size, final ImageView iv) {
        final String key = path + "#" + size;
        iv.setTag(key);
        Bitmap cached = mem.get(key);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageDrawable(null);
        pool.execute(new Runnable() {
            public void run() {
                final Bitmap b = decode(path, size);
                if (b == null) return;
                mem.put(key, b);
                main.post(new Runnable() {
                    public void run() {
                        if (key.equals(iv.getTag())) iv.setImageBitmap(b);
                    }
                });
            }
        });
    }

    private Bitmap decode(String path, int size) {
        File src = new File(path);
        if (!src.exists()) return null;

        File cached = new File(cacheDir, Integer.toHexString((path + "#" + size).hashCode()) + ".jpg");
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

        try {
            FileOutputStream fos = new FileOutputStream(cached);
            b.compress(Bitmap.CompressFormat.JPEG, 82, fos);
            fos.close();
        } catch (IOException ignored) {
        }
        return b;
    }
}
