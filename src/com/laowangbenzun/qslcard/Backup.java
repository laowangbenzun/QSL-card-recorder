package com.laowangbenzun.qslcard;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 导出备份：一个 zip，内含 qsl-cards.csv 与 photos/ 下的照片。
 * 写到用户通过系统文件选择器指定的位置。
 */
public class Backup {

    public static String suggestName() {
        return "qsl-backup-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".zip";
    }

    /** 把 CSV + 照片写进用户选好的文件（SAF 返回的 Uri）。返回 "ok:张数"。 */
    public static String export(Context c, QslDb db, Uri uri) {
        OutputStream raw = null;
        try {
            raw = c.getContentResolver().openOutputStream(uri, "wt");
            if (raw == null) raw = c.getContentResolver().openOutputStream(uri);
            if (raw == null) return "err:无法写入所选文件";

            List<QslCard> all = db.all();
            ZipOutputStream zip = new ZipOutputStream(raw);

            StringBuilder csv = new StringBuilder("\uFEFF");
            csv.append("id,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated\r\n");
            for (int i = 0; i < all.size(); i++) {
                QslCard k = all.get(i);
                csv.append(k.id).append(',');
                csv.append(esc(k.callsign)).append(',');
                csv.append(k.type == 1 ? "去卡" : "来卡").append(',');
                csv.append(esc(k.category)).append(',');
                csv.append(esc(k.contactType)).append(',');
                csv.append(esc(k.contact)).append(',');
                csv.append(fmt(k.date)).append(',');
                csv.append(esc(k.band)).append(',');
                csv.append(esc(k.mode)).append(',');
                csv.append(esc(k.freq)).append(',');
                csv.append(typeStatus(k)).append(',');
                csv.append(esc(k.notes)).append(',');
                csv.append(esc(k.frontPath)).append(',');
                csv.append(esc(k.backPath)).append(',');
                csv.append(fmtDate(k.created)).append(',');
                csv.append(fmtDate(k.updated)).append("\r\n");
            }
            zip.putNextEntry(new ZipEntry("qsl-cards.csv"));
            zip.write(csv.toString().getBytes("UTF-8"));
            zip.closeEntry();

            File cardDir = new File(c.getFilesDir(), "cards");
            for (int i = 0; i < all.size(); i++) {
                QslCard k = all.get(i);
                addPhoto(zip, cardDir, k, 0);
                addPhoto(zip, cardDir, k, 1);
            }
            zip.finish();
            zip.close();
            raw = null;
            return "ok:" + all.size();
        } catch (Throwable t) {
            String msg = t.getMessage();
            return "err:" + (msg == null ? t.getClass().getSimpleName() : msg);
        } finally {
            if (raw != null) {
                try {
                    raw.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }


    /** 覆盖导入：先解压到缓存并校验，全部没问题后再替换现有数据。 */
    public static String restore(Context c, QslDb db, Uri uri) {
        File tmp = new File(c.getCacheDir(), "restore-tmp");
        clearDir(tmp);
        if (!tmp.exists()) tmp.mkdirs();
        try {
            InputStream in = c.getContentResolver().openInputStream(uri);
            if (in == null) return "err:无法读取备份文件";
            ZipInputStream zin = new ZipInputStream(in);
            String csv = null;
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zin.getNextEntry()) != null) {
                String n = e.getName();
                if ("qsl-cards.csv".equals(n)) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    int k;
                    while ((k = zin.read(buf)) > 0) bo.write(buf, 0, k);
                    csv = new String(bo.toByteArray(), "UTF-8");
                } else if (n.startsWith("photos/") && n.length() > 7) {
                    String file = new File(n).getName();
                    if (file.isEmpty() || file.contains("..")) {
                        zin.closeEntry();
                        continue;
                    }
                    FileOutputStream fo = new FileOutputStream(new File(tmp, file));
                    int k;
                    while ((k = zin.read(buf)) > 0) fo.write(buf, 0, k);
                    fo.close();
                }
                zin.closeEntry();
            }
            zin.close();
            if (csv == null) return "err:不是本应用的备份（缺少 qsl-cards.csv）";
            List<QslCard> cards = parseCsv(csv);
            if (cards.isEmpty()) return "err:备份里没有卡片记录";

            // 校验通过，从这里才开始动现有数据。
            File cardDir = new File(c.getFilesDir(), "cards");
            if (!cardDir.exists()) cardDir.mkdirs();
            clearDir(cardDir);
            clearDir(new File(c.getCacheDir(), "thumbs"));
            File[] staged = tmp.listFiles();
            if (staged != null) {
                for (int i = 0; i < staged.length; i++) {
                    File dest = new File(cardDir, staged[i].getName());
                    if (!staged[i].renameTo(dest)) {
                        copyFile(staged[i], dest);
                    }
                }
            }
            for (int i = 0; i < cards.size(); i++) {
                QslCard k = cards.get(i);
                File f = new File(cardDir, k.id + "-front.jpg");
                if (f.exists()) k.frontPath = f.getAbsolutePath();
                File b = new File(cardDir, k.id + "-back.jpg");
                if (b.exists()) k.backPath = b.getAbsolutePath();
            }
            db.restoreAll(cards);
            return "ok:" + cards.size();
        } catch (Throwable t) {
            String msg = t.getMessage();
            return "err:" + (msg == null ? t.getClass().getSimpleName() : msg);
        } finally {
            clearDir(tmp);
        }
    }

    private static void copyFile(File from, File to) throws Exception {
        InputStream in = new FileInputStream(from);
        OutputStream out = new FileOutputStream(to);
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
            try { out.close(); } catch (Throwable ignored) { }
        }
    }

    private static List<QslCard> parseCsv(String text) {
        List<String[]> rows = new ArrayList<String[]>();
        List<String> cur = new ArrayList<String>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        int i = 0;
        while (i < text.length()) {
            char ch = text.charAt(i++);
            if (quoted) {
                if (ch == '"') {
                    if (i < text.length() && text.charAt(i) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                cur.add(field.toString());
                field.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i < text.length() && text.charAt(i) == '\n') i++;
                cur.add(field.toString());
                field.setLength(0);
                rows.add(cur.toArray(new String[0]));
                cur = new ArrayList<String>();
            } else {
                field.append(ch);
            }
        }
        if (field.length() > 0 || !cur.isEmpty()) {
            cur.add(field.toString());
            rows.add(cur.toArray(new String[0]));
        }
        if (rows.isEmpty()) return new ArrayList<QslCard>();
        String[] head = rows.get(0);
        if (head.length > 0 && head[0].startsWith("\uFEFF")) head[0] = head[0].substring(1);
        Map<String, Integer> col = new HashMap<String, Integer>();
        for (int j = 0; j < head.length; j++) col.put(head[j].trim(), Integer.valueOf(j));
        List<QslCard> out = new ArrayList<QslCard>();
        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            if (row.length < 3) continue;
            QslCard k = new QslCard();
            k.id = num(row, col, "id");
            k.callsign = cell(row, col, "callsign");
            k.type = "去卡".equals(cell(row, col, "type")) ? 1 : 0;
            k.category = cell(row, col, "category");
            k.contactType = cell(row, col, "contact_type");
            k.contact = cell(row, col, "contact");
            k.date = parseDate(cell(row, col, "date"), "yyyy-MM-dd");
            k.band = cell(row, col, "band");
            k.mode = cell(row, col, "mode");
            k.freq = cell(row, col, "freq");
            String st = cell(row, col, "status");
            k.sent = "待回卡".equals(st) || "已回卡".equals(st);
            k.done = "已回卡".equals(st);
            k.notes = cell(row, col, "notes");
            k.created = parseDate(cell(row, col, "created"), "yyyy-MM-dd HH:mm");
            k.updated = parseDate(cell(row, col, "updated"), "yyyy-MM-dd HH:mm");
            if (k.sent && k.sentAt == 0) k.sentAt = k.updated;
            if (k.id <= 0) k.id = r;
            out.add(k);
        }
        return out;
    }

    private static String cell(String[] row, Map<String, Integer> col, String name) {
        Integer i = col.get(name);
        if (i == null || i.intValue() >= row.length) return "";
        return row[i.intValue()];
    }

    private static long num(String[] row, Map<String, Integer> col, String name) {
        try {
            return Long.parseLong(cell(row, col, name).trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    private static long parseDate(String s, String pattern) {
        if (s == null || s.trim().isEmpty()) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
            f.setLenient(false);
            return f.parse(s.trim()).getTime();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void clearDir(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (int i = 0; i < fs.length; i++) {
            if (fs[i].isDirectory()) clearDir(fs[i]);
            else fs[i].delete();
        }
    }

    private static String typeStatus(QslCard k) {
        if (k.type != 1) return "";
        return k.done ? "已回卡" : (k.sent ? "待回卡" : "待寄出");
    }

    private static void addPhoto(ZipOutputStream zip, File cardDir, QslCard k, int which) throws Exception {
        String path = which == 0 ? k.frontPath : k.backPath;
        if (path == null || path.isEmpty()) return;
        File f = new File(path);
        if (!f.exists()) {
            f = new File(cardDir, new File(path).getName());
            if (!f.exists()) return;
        }
        zip.putNextEntry(new ZipEntry("photos/" + k.id + (which == 0 ? "-front" : "-back") + ".jpg"));
        FileInputStream in = new FileInputStream(f);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
        in.close();
        zip.closeEntry();
    }

    private static String esc(String s) {
        if (s == null) return "";
        String t = s.replace("\"", "\"\"");
        if (t.indexOf(',') >= 0 || t.indexOf('"') >= 0 || t.indexOf('\n') >= 0 || t.indexOf('\r') >= 0) {
            return "\"" + t + "\"";
        }
        return t;
    }

    private static String fmt(long ms) {
        if (ms <= 0) return "";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms));
    }

    private static String fmtDate(long ms) {
        if (ms <= 0) return "";
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(ms));
    }
}
