package com.laowangbenzun.qslcard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/** 把相册里选中的图片复制进私有目录，压到长边 1600px。 */
public final class ImageStore {

    private static final int MAX_SIDE = 1600;
    private static final int QUALITY = 88;

    private ImageStore() {
    }

    public static String importImage(Context c, Uri uri) throws IOException {
        File dir = new File(c.getFilesDir(), "cards");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建图片目录");

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("读不到这张图片");
        try {
            BitmapFactory.decodeStream(in, null, bounds);
        } finally {
            in.close();
        }
        if (bounds.outWidth <= 0) throw new IOException("不是有效图片");

        int sample = 1;
        int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
        while (maxSide / (sample * 2) >= MAX_SIDE) sample *= 2;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        in = c.getContentResolver().openInputStream(uri);
        Bitmap bm;
        try {
            bm = BitmapFactory.decodeStream(in, null, opts);
        } finally {
            in.close();
        }
        if (bm == null) throw new IOException("解码失败");

        bm = rotate(bm, ExifReader.read(c.getContentResolver(), uri));

        int max = Math.max(bm.getWidth(), bm.getHeight());
        if (max > MAX_SIDE) {
            float s = MAX_SIDE / (float) max;
            Bitmap scaled = Bitmap.createScaledBitmap(bm,
                    Math.max(1, Math.round(bm.getWidth() * s)),
                    Math.max(1, Math.round(bm.getHeight() * s)), true);
            bm.recycle();
            bm = scaled;
        }

        File out = new File(dir, System.currentTimeMillis() + "_"
                + UUID.randomUUID().toString().substring(0, 6) + ".jpg");
        FileOutputStream fos = new FileOutputStream(out);
        try {
            bm.compress(Bitmap.CompressFormat.JPEG, QUALITY, fos);
        } finally {
            fos.close();
            bm.recycle();
        }
        return out.getAbsolutePath();
    }

    /** 按 EXIF 方向转正，避免竖拍的照片存成横的。 */
    private static Bitmap rotate(Bitmap bm, int orientation) {
        int deg;
        switch (orientation) {
            case 3: deg = 180; break;
            case 5:
            case 6: deg = 90; break;
            case 7:
            case 8: deg = 270; break;
            default: return bm;
        }
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.postRotate(deg);
        Bitmap out = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
        if (out != bm) bm.recycle();
        return out;
    }
}
