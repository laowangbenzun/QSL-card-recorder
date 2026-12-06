package com.laowangbenzun.qslcard;

import android.content.ContentResolver;
import android.net.Uri;

import java.io.IOException;
import java.io.InputStream;

/** 读取 JPEG 的 EXIF 方向（仅方向，够用）。 */
public final class ExifReader {

    private ExifReader() {
    }

    public static int read(ContentResolver cr, Uri uri) {
        byte[] buf = new byte[128 * 1024];
        int len = 0;
        InputStream in = null;
        try {
            in = cr.openInputStream(uri);
            if (in == null) return 1;
            while (len < buf.length) {
                int n = in.read(buf, len, buf.length - len);
                if (n < 0) break;
                len += n;
            }
        } catch (Exception e) {
            return 1;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
        }
        return orientation(buf, len);
    }

    static int orientation(byte[] b, int len) {
        if (len < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8) return 1;
        int i = 2;
        while (i + 4 <= len) {
            if ((b[i] & 0xFF) != 0xFF) {
                i++;
                continue;
            }
            int marker = b[i + 1] & 0xFF;
            if (marker == 0xD9 || marker == 0xDA) break;
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                i += 2;
                continue;
            }
            int size = ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
            if (size < 2 || i + 2 + size > len) break;
            if (marker == 0xE1 && size > 8
                    && b[i + 4] == 'E' && b[i + 5] == 'x' && b[i + 6] == 'i' && b[i + 7] == 'f') {
                return parseTiff(b, i + 10, len);
            }
            i += 2 + size;
        }
        return 1;
    }

    private static int parseTiff(byte[] b, int off, int len) {
        if (off + 8 > len) return 1;
        boolean little = b[off] == 'I' && b[off + 1] == 'I';
        boolean big = b[off] == 'M' && b[off + 1] == 'M';
        if (!little && !big) return 1;
        int ifd = off + readInt(b, off + 4, little);
        if (ifd < off || ifd + 2 > len) return 1;
        int count = readShort(b, ifd, little);
        for (int k = 0; k < count; k++) {
            int e = ifd + 2 + k * 12;
            if (e + 12 > len) break;
            if (readShort(b, e, little) == 0x0112) {
                return readShort(b, e + 2, little) == 3 ? readShort(b, e + 8, little) : 1;
            }
        }
        return 1;
    }

    private static int readShort(byte[] b, int o, boolean le) {
        if (o + 2 > b.length) return 0;
        int x = b[o] & 0xFF;
        int y = b[o + 1] & 0xFF;
        return le ? (y << 8) | x : (x << 8) | y;
    }

    private static int readInt(byte[] b, int o, boolean le) {
        if (o + 4 > b.length) return 0;
        int x0 = b[o] & 0xFF;
        int x1 = b[o + 1] & 0xFF;
        int x2 = b[o + 2] & 0xFF;
        int x3 = b[o + 3] & 0xFF;
        return le ? (x3 << 24) | (x2 << 16) | (x1 << 8) | x0
                : (x0 << 24) | (x1 << 16) | (x2 << 8) | x3;
    }
}
