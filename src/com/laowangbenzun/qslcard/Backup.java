package com.laowangbenzun.qslcard;

import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 导出备份：一个 zip，内含 qsl-cards.csv 与 photos/ 下的照片。
 * 安全约定：
 * 1. 导出先完整写入临时文件，成功后再写入用户指定的位置，避免留下半截 zip。
 * 2. 导入先解压校验、生成当前数据的自动安全备份，再原子替换照片目录并事务写库；
 *    任一步失败都会把照片目录回滚到导入前状态。
 */
public class Backup {

    private static final long MAX_CSV_BYTES = 50L * 1024 * 1024;
    private static final long MAX_ENTRY_BYTES = 200L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024;

    private static String lastRestoreSummary = "";

    public static String getLastRestoreSummary() {
        return lastRestoreSummary;
    }

    public static String suggestName() {
        return "qsl-backup-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".zip";
    }

    public static File getSafetyBackupFile(Context c) {
        return new File(new File(c.getFilesDir(), "safety-backup"), "last-import-safety.zip");
    }

    public static boolean hasSafetyBackup(Context c) {
        File f = getSafetyBackupFile(c);
        return f.exists() && f.length() > 0;
    }

    /** 导出到用户选好的位置（SAF Uri）。返回 "ok:张数" 或 "err:原因"。 */
    public static String export(Context c, QslDb db, Uri uri) {
        File tmp = new File(c.getCacheDir(), "export-" + System.currentTimeMillis() + ".zip");
        OutputStream raw = null;
        try {
            int count = writeZipToFile(c, db, tmp);
            raw = openOutputStream(c, uri);
            if (raw == null) return "err:无法写入所选文件";
            copyFileToStream(tmp, raw);
            raw.flush();
            raw.close();
            raw = null;
            return "ok:" + count;
        } catch (Throwable t) {
            String msg = t.getMessage();
            return "err:" + (msg == null ? t.getClass().getSimpleName() : msg);
        } finally {
            if (raw != null) {
                try { raw.close(); } catch (Throwable ignored) { }
            }
            tmp.delete();
        }
    }

    /** 对账回填前的独立安全快照路径（与「导入前自动备份」分开存放，互不覆盖）。 */
    public static File getReconcileSafetyFile(Context c) {
        return new File(new File(c.getFilesDir(), "safety-backup"), "last-reconcile-safety.zip");
    }

    public static boolean hasReconcileSafetyBackup(Context c) {
        File f = getReconcileSafetyFile(c);
        return f.exists() && f.length() > 0;
    }

    /**
     * 对账写库前创建安全快照（先写临时文件再原子替换，保证旧快照要么完好要么被完整新快照替换）。
     * 返回 "ok:张数" 或 "err:原因"。
     */
    public static String createReconcileSafetyBackup(Context c, QslDb db) {
        File safety = getReconcileSafetyFile(c);
        File tmp = null;
        try {
            File parent = safety.getParentFile();
            if (!parent.exists() && !parent.mkdirs()) {
                return "err:无法创建备份目录";
            }
            tmp = new File(parent, "reconcile-safety-" + System.currentTimeMillis() + ".tmp");
            int count = writeZipToFile(c, db, tmp);
            File old = new File(parent, "last-reconcile-safety.prev.zip");
            if (old.exists()) old.delete();
            if (safety.exists() && !safety.renameTo(old)) {
                if (!safety.delete()) {
                    tmp.delete();
                    return "err:无法替换旧快照";
                }
            }
            if (!tmp.renameTo(safety)) {
                copyFile(tmp, safety);
                tmp.delete();
            } else if (old.exists()) {
                old.delete();
            }
            if (!safety.exists() || safety.length() == 0) {
                return "err:生成的安全快照为空";
            }
            return "ok:" + count;
        } catch (Throwable t) {
            String msg = t.getMessage();
            return "err:" + (msg == null ? t.getClass().getSimpleName() : msg);
        } finally {
            if (tmp != null && tmp.exists()) tmp.delete();
        }
    }

    /** 把应用内的自动安全备份 zip 导出到用户选好的位置。 */
    public static String exportSafetyBackup(Context c, Uri uri) {
        File src = getSafetyBackupFile(c);
        if (!src.exists() || src.length() == 0) return "err:没有可导出的自动备份";
        OutputStream raw = null;
        try {
            raw = openOutputStream(c, uri);
            if (raw == null) return "err:无法写入所选文件";
            copyFileToStream(src, raw);
            raw.flush();
            raw.close();
            raw = null;
            return "ok:1";
        } catch (Throwable t) {
            String msg = t.getMessage();
            return "err:" + (msg == null ? t.getClass().getSimpleName() : msg);
        } finally {
            if (raw != null) {
                try { raw.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private static OutputStream openOutputStream(Context c, Uri uri) {
        try {
            OutputStream os = c.getContentResolver().openOutputStream(uri, "wt");
            if (os != null) return os;
        } catch (Throwable ignored) {
        }
        try {
            return c.getContentResolver().openOutputStream(uri);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 把全部数据与照片写成一个完整 zip 文件，返回卡片张数。 */
    private static int writeZipToFile(Context c, QslDb db, File outFile) throws Exception {
        List<QslCard> all = db.all();
        File cardDir = new File(c.getFilesDir(), "cards");
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("id,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated,sent_at,time_on,rst_sent,rst_rcvd,gridsquare,qth,my_callsign,my_grid,submode,power,rig,antenna\r\n");

        List<String> photoEntries = new ArrayList<String>();
        List<File> photoFiles = new ArrayList<File>();
        for (int i = 0; i < all.size(); i++) {
            QslCard k = all.get(i);
            File ff = resolvePhotoFile(cardDir, k.frontPath);
            File bf = resolvePhotoFile(cardDir, k.backPath);
            String frontName = ff != null && ff.exists() ? k.id + "-front.jpg" : "";
            String backName = bf != null && bf.exists() ? k.id + "-back.jpg" : "";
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
            csv.append(esc(frontName)).append(',');
            csv.append(esc(backName)).append(',');
            csv.append(fmtDate(k.created)).append(',');
            csv.append(fmtDate(k.updated)).append(',');
            csv.append(k.sentAt > 0 ? String.valueOf(k.sentAt) : "");
            csv.append(',').append(esc(k.timeOn));
            csv.append(',').append(esc(k.rstSent));
            csv.append(',').append(esc(k.rstRcvd));
            csv.append(',').append(esc(k.gridsquare));
            csv.append(',').append(esc(k.qth));
            csv.append(',').append(esc(k.myCallsign));
            csv.append(',').append(esc(k.myGrid));
            csv.append(',').append(esc(k.submode));
            csv.append(',').append(esc(k.power));
            csv.append(',').append(esc(k.rig));
            csv.append(',').append(esc(k.antenna)).append("\r\n");
            if (!frontName.isEmpty()) {
                photoEntries.add("photos/" + frontName);
                photoFiles.add(ff);
            }
            if (!backName.isEmpty()) {
                photoEntries.add("photos/" + backName);
                photoFiles.add(bf);
            }
        }

        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(outFile));
        try {
            zip.putNextEntry(new ZipEntry("qsl-cards.csv"));
            zip.write(csv.toString().getBytes("UTF-8"));
            zip.closeEntry();

            StringBuilder exCsv = new StringBuilder("\uFEFF");
            exCsv.append("card_id,band,mode,submode,freq,date,time_on,rst_sent,rst_rcvd,grid,power,rig,antenna\r\n");
            Map<Long, List<QsoItem>> extrasMap = db.getAllExtraQsos();
            for (int i = 0; i < all.size(); i++) {
                List<QsoItem> list = extrasMap.get(Long.valueOf(all.get(i).id));
                if (list == null) continue;
                for (int j = 0; j < list.size(); j++) {
                    QsoItem q = list.get(j);
                    exCsv.append(q.cardId).append(',')
                            .append(esc(q.band)).append(',')
                            .append(esc(q.mode)).append(',')
                            .append(esc(q.submode)).append(',')
                            .append(esc(q.freq)).append(',')
                            .append(fmt(q.date)).append(',')
                            .append(esc(q.timeOn)).append(',')
                            .append(esc(q.rstSent)).append(',')
                            .append(esc(q.rstRcvd)).append(',')
                            .append(esc(q.grid)).append(',')
                            .append(esc(q.power)).append(',')
                            .append(esc(q.rig)).append(',')
                            .append(esc(q.antenna)).append("\r\n");
                }
            }
            zip.putNextEntry(new ZipEntry("extra_qsos.csv"));
            zip.write(exCsv.toString().getBytes("UTF-8"));
            zip.closeEntry();

            // QSO 通联日志独立条目：旧版 App 恢复时只找 qsl-cards.csv / extra_qsos.csv，会自动忽略本条目，互不干扰
            StringBuilder qsCsv = new StringBuilder("\uFEFF");
            qsCsv.append("id,callsign,date,time_on,band,mode,submode,freq,rst_sent,rst_rcvd,grid,qth,power,name,comment,my_callsign,my_grid,out_card_id,in_card_id,lotw_rcvd,created,updated,rig,antenna\r\n");
            List<QsoRecord> allQsos = db.allQsos();
            for (int i = 0; i < allQsos.size(); i++) {
                QsoRecord q = allQsos.get(i);
                qsCsv.append(q.id).append(',')
                        .append(esc(q.callsign)).append(',')
                        .append(fmt(q.date)).append(',')
                        .append(esc(q.timeOn)).append(',')
                        .append(esc(q.band)).append(',')
                        .append(esc(q.mode)).append(',')
                        .append(esc(q.submode)).append(',')
                        .append(esc(q.freq)).append(',')
                        .append(esc(q.rstSent)).append(',')
                        .append(esc(q.rstRcvd)).append(',')
                        .append(esc(q.grid)).append(',')
                        .append(esc(q.qth)).append(',')
                        .append(esc(q.power)).append(',')
                        .append(esc(q.name)).append(',')
                        .append(esc(q.comment)).append(',')
                        .append(esc(q.myCallsign)).append(',')
                        .append(esc(q.myGrid)).append(',')
                        .append(q.outCardId > 0 ? q.outCardId : 0).append(',')
                        .append(q.inCardId > 0 ? q.inCardId : 0).append(',')
                        .append(q.lotwRcvd ? 1 : 0).append(',')
                        .append(q.created).append(',')
                        .append(q.updated).append(',')
                        .append(esc(q.rig)).append(',')
                        .append(esc(q.antenna)).append("\r\n");
            }
            zip.putNextEntry(new ZipEntry("qsos.csv"));
            zip.write(qsCsv.toString().getBytes("UTF-8"));
            zip.closeEntry();
            for (int i = 0; i < photoEntries.size(); i++) {
                zip.putNextEntry(new ZipEntry(photoEntries.get(i)));
                InputStream in = new FileInputStream(photoFiles.get(i));
                try {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
                } finally {
                    in.close();
                }
                zip.closeEntry();
            }
            zip.finish();
        } finally {
            try { zip.close(); } catch (Throwable ignored) { }
        }
        if (!outFile.exists() || outFile.length() == 0) {
            throw new IllegalStateException("备份文件生成失败");
        }
        return all.size();
    }

    private static File resolvePhotoFile(File cardDir, String path) {
        if (path == null || path.isEmpty()) return null;
        File f = new File(path);
        if (f.exists()) return f;
        File alt = new File(cardDir, f.getName());
        return alt.exists() ? alt : f;
    }

    /** 覆盖导入。返回 "ok:张数" 或 "err:原因"；详细说明见 getLastRestoreSummary()。 */
    public static String restore(Context c, QslDb db, Uri uri) {
        File tmp = new File(c.getCacheDir(), "restore-tmp");
        File cardDir = new File(c.getFilesDir(), "cards");
        File bakDir = new File(c.getFilesDir(), "cards-rollback");
        boolean swappedPhotos = false;

        clearDir(tmp);
        if (!tmp.exists()) tmp.mkdirs();

        try {
            // ---------- 1. 解压与严格校验（此阶段完全不动现有数据） ----------
            InputStream rawIn = c.getContentResolver().openInputStream(uri);
            if (rawIn == null) return "err:无法读取备份文件";
            String csv = null;
            String extraCsv = null;
            String qsoLogCsv = null;
            Map<String, File> stagedPhotos = new HashMap<String, File>();
            long totalBytes = 0;
            ZipInputStream zin = new ZipInputStream(rawIn);
            try {
                ZipEntry e;
                byte[] buf = new byte[16384];
                while ((e = zin.getNextEntry()) != null) {
                    String n = e.getName();
                    if (n == null || n.startsWith("/") || n.indexOf('\\') >= 0
                            || n.equals("..") || n.startsWith("../") || n.indexOf("/../") >= 0) {
                        throw new IllegalArgumentException("备份压缩包含非法文件路径");
                    }
                    if ("qsl-cards.csv".equals(n)) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        int k;
                        while ((k = zin.read(buf)) > 0) {
                            totalBytes += k;
                            if (bo.size() > MAX_CSV_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                throw new IllegalArgumentException("备份文件过大，已中止导入");
                            }
                            bo.write(buf, 0, k);
                        }
                        csv = new String(bo.toByteArray(), "UTF-8");
                    } else if ("extra_qsos.csv".equals(n)) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        int k;
                        while ((k = zin.read(buf)) > 0) {
                            totalBytes += k;
                            if (bo.size() > MAX_CSV_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                throw new IllegalArgumentException("备份明细数据过大，已中止导入");
                            }
                            bo.write(buf, 0, k);
                        }
                        extraCsv = new String(bo.toByteArray(), "UTF-8");
                    } else if ("qsos.csv".equals(n)) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        int k;
                        while ((k = zin.read(buf)) > 0) {
                            totalBytes += k;
                            if (bo.size() > MAX_CSV_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                throw new IllegalArgumentException("备份通联日志数据过大，已中止导入");
                            }
                            bo.write(buf, 0, k);
                        }
                        qsoLogCsv = new String(bo.toByteArray(), "UTF-8");
                    } else if (n.startsWith("photos/") && n.length() > 7
                            && n.substring(7).indexOf('/') < 0) {
                        String fileName = n.substring(7);
                        if (fileName.equals(".") || fileName.equals("..")) continue;
                        File dest = new File(tmp, fileName);
                        FileOutputStream fo = new FileOutputStream(dest);
                        long entrySize = 0;
                        try {
                            int k;
                            while ((k = zin.read(buf)) > 0) {
                                entrySize += k;
                                totalBytes += k;
                                if (entrySize > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                    throw new IllegalArgumentException("备份照片数据过大，已中止导入");
                                }
                                fo.write(buf, 0, k);
                            }
                        } finally {
                            fo.close();
                        }
                        stagedPhotos.put(fileName, dest);
                    }
                    zin.closeEntry();
                }
            } finally {
                try { zin.close(); } catch (Throwable ignored) { }
            }

            if (csv == null) return "err:不是本应用的备份（缺少 qsl-cards.csv）";
            List<ParsedRow> rows = parseCsv(csv);
            if (rows.isEmpty()) return "err:备份里没有卡片记录（为保护数据，不导入空备份）";

            // 匹配照片：优先 CSV front/back 文件名，回退 1.0 备份的 <id>-front.jpg；无照片明确留空
            List<String> srcNames = new ArrayList<String>();
            List<String> dstNames = new ArrayList<String>();
            int missingCount = 0;
            List<QslCard> cards = new ArrayList<QslCard>();
            for (int i = 0; i < rows.size(); i++) {
                ParsedRow r = rows.get(i);
                QslCard k = r.card;
                k.frontPath = "";
                k.backPath = "";
                String fn = pickPhoto(stagedPhotos, r.frontRef, k.id + "-front.jpg");
                String bn = pickPhoto(stagedPhotos, r.backRef, k.id + "-back.jpg");
                if (fn != null) {
                    String dst = k.id + "-front.jpg";
                    srcNames.add(fn);
                    dstNames.add(dst);
                    k.frontPath = new File(cardDir, dst).getAbsolutePath();
                } else if (!r.frontRef.trim().isEmpty()) {
                    missingCount++;
                }
                if (bn != null) {
                    String dst = k.id + "-back.jpg";
                    srcNames.add(bn);
                    dstNames.add(dst);
                    k.backPath = new File(cardDir, dst).getAbsolutePath();
                } else if (!r.backRef.trim().isEmpty()) {
                    missingCount++;
                }
                cards.add(k);
            }

            // ---------- 2. 导入前自动生成当前数据的安全备份 ----------
            List<QslCard> originalCards = db.all();
            if (!originalCards.isEmpty()) {
                try {
                    File safety = getSafetyBackupFile(c);
                    File parent = safety.getParentFile();
                    if (!parent.exists()) parent.mkdirs();
                    File safetyTmp = new File(parent, "safety.tmp");
                    writeZipToFile(c, db, safetyTmp);
                    if (safety.exists() && !safety.delete()) {
                        safetyTmp.delete();
                        throw new IllegalStateException("无法更新旧的安全备份");
                    }
                    if (!safetyTmp.renameTo(safety)) {
                        copyFile(safetyTmp, safety);
                        safetyTmp.delete();
                    }
                    if (!safety.exists() || safety.length() == 0) {
                        throw new IllegalStateException("安全备份文件为空");
                    }
                } catch (Throwable t) {
                    String msg = t.getMessage();
                    return "err:导入前自动备份当前数据失败，已取消导入（现有数据未改动）："
                            + (msg == null ? t.getClass().getSimpleName() : msg);
                }
            }

            // ---------- 3. 原子替换照片目录 + 事务写库，失败整体回滚 ----------
            if (!cardDir.exists() && bakDir.exists()) {
                bakDir.renameTo(cardDir);
            }
            if (bakDir.exists()) deleteRecursively(bakDir);
            boolean hadOldCardDir = cardDir.exists();
            if (hadOldCardDir && !cardDir.renameTo(bakDir)) {
                return "err:无法备份当前照片目录，已取消导入（现有数据未改动）";
            }
            swappedPhotos = true;
            if (!cardDir.exists() && !cardDir.mkdirs()) {
                throw new IllegalStateException("无法创建新的照片目录");
            }

            for (int i = 0; i < srcNames.size(); i++) {
                File src = stagedPhotos.get(srcNames.get(i));
                File dest = new File(cardDir, dstNames.get(i));
                copyFile(src, dest);
            }
            Set<Long> cardIdSet = new HashSet<Long>();
            for (int i = 0; i < cards.size(); i++) cardIdSet.add(Long.valueOf(cards.get(i).id));
            List<QsoItem> extraItems = parseExtraCsv(extraCsv, cardIdSet);
            // 区分：备份含 qsos.csv（返回非 null 列表，精确替换日志表）与旧版备份不含 qsos.csv（返回 null，保留现有日志仅解绑失效引用）
            List<QsoRecord> qsoLogs = qsoLogCsv == null ? null : parseQsoLogCsv(qsoLogCsv);

            clearThumbCache(c);
            db.restoreAll(cards, extraItems, qsoLogs); // insertOrThrow + 单事务，任一行失败抛异常

            // 成功：清理回滚目录
            if (bakDir.exists()) deleteRecursively(bakDir);
            clearDir(tmp);
            clearThumbCache(c);

            int inCount = 0, outCount = 0;
            for (int i = 0; i < cards.size(); i++) {
                if (cards.get(i).type == 1) outCount++; else inCount++;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("已恢复 ").append(cards.size()).append(" 张卡片（来卡 ")
                    .append(inCount).append(" 张、去卡 ").append(outCount)
                    .append(" 张），照片 ").append(srcNames.size()).append(" 张。");
            if (!extraItems.isEmpty()) {
                sb.append("\n已一并恢复合卡附加通联明细 ").append(extraItems.size()).append(" 条。");
            }
            if (qsoLogs != null) {
                sb.append("\n已一并恢复 QSO 通联日志 ").append(qsoLogs.size()).append(" 条。");
            } else {
                sb.append("\n备份为旧版格式（不含通联日志），已保留本机现有 QSO 通联日志并自动解除失效卡片关联。");
            }
            if (missingCount > 0) {
                sb.append("\n注意：有 ").append(missingCount).append(" 处照片在备份文件中缺失，已留空。");
            }
            if (!originalCards.isEmpty()) {
                sb.append("\n导入前的数据已自动备份，可在「设置 → 数据 → 导出上次导入前的自动备份」找回。");
            }
            lastRestoreSummary = sb.toString();
            return "ok:" + cards.size();
        } catch (Throwable t) {
            String msg = t.getMessage();
            if (msg == null) msg = t.getClass().getSimpleName();
            if (swappedPhotos) {
                try {
                    if (cardDir.exists()) deleteRecursively(cardDir);
                    if (bakDir.exists()) {
                        if (!bakDir.renameTo(cardDir)) {
                            cardDir.mkdirs();
                            copyDir(bakDir, cardDir);
                        }
                    }
                } catch (Throwable ignored) { }
                clearThumbCache(c);
            }
            return "err:导入失败（" + msg + "）。原有卡片和照片已保留/恢复。";
        } finally {
            clearDir(tmp);
        }
    }

    private static String pickPhoto(Map<String, File> staged, String csvRef, String fallbackName) {
        if (csvRef != null && !csvRef.trim().isEmpty()) {
            String base = new File(csvRef.trim().replace('\\', '/')).getName();
            if (staged.containsKey(base)) return base;
        }
        if (staged.containsKey(fallbackName)) return fallbackName;
        return null;
    }

    private static class ParsedRow {
        QslCard card;
        String frontRef = "";
        String backRef = "";
    }

    private static void clearThumbCache(Context c) {
        clearDir(new File(c.getCacheDir(), "thumbs"));
    }

    private static void deleteRecursively(File dir) {
        if (dir == null || !dir.exists()) return;
        clearDir(dir);
        dir.delete();
    }

    private static void copyDir(File from, File to) throws Exception {
        if (!to.exists()) to.mkdirs();
        File[] fs = from.listFiles();
        if (fs == null) return;
        for (int i = 0; i < fs.length; i++) {
            File dest = new File(to, fs[i].getName());
            if (fs[i].isDirectory()) copyDir(fs[i], dest);
            else copyFile(fs[i], dest);
        }
    }

    private static void copyFileToStream(File from, OutputStream out) throws Exception {
        InputStream in = new FileInputStream(from);
        try {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
        }
    }

    private static void copyFile(File from, File to) throws Exception {
        InputStream in = new FileInputStream(from);
        OutputStream out = new FileOutputStream(to);
        try {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
            try { out.close(); } catch (Throwable ignored) { }
        }
    }

    private static List<String[]> readCsvRows(String text) {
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
        if (quoted) throw new IllegalArgumentException("CSV 存在未闭合的引号，文件可能已损坏");
        if (field.length() > 0 || !cur.isEmpty()) {
            cur.add(field.toString());
            rows.add(cur.toArray(new String[0]));
        }
        return rows;
    }

    private static List<ParsedRow> parseCsv(String text) {
        List<String[]> rows = readCsvRows(text);
        if (rows.isEmpty()) throw new IllegalArgumentException("CSV 为空");

        String[] head = rows.get(0);
        if (head.length > 0 && head[0].startsWith("\uFEFF")) head[0] = head[0].substring(1);
        Map<String, Integer> col = new HashMap<String, Integer>();
        for (int j = 0; j < head.length; j++) col.put(head[j].trim(), Integer.valueOf(j));
        if (!col.containsKey("callsign")) {
            throw new IllegalArgumentException("CSV 缺少 callsign 列，不是有效的卡片备份");
        }

        List<ParsedRow> out = new ArrayList<ParsedRow>();
        Set<Long> usedIds = new HashSet<Long>();
        long nextAutoId = 1;
        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            boolean allBlank = true;
            for (int j = 0; j < row.length; j++) {
                if (!row[j].trim().isEmpty()) { allBlank = false; break; }
            }
            if (allBlank) continue;

            QslCard k = new QslCard();
            k.id = num(row, col, "id");
            k.callsign = cell(row, col, "callsign").trim();
            if (k.callsign.isEmpty()) {
                throw new IllegalArgumentException("CSV 第 " + (r + 1) + " 行缺少呼号，已中止导入");
            }
            String tp = cell(row, col, "type").trim();
            k.type = ("去卡".equals(tp) || "1".equals(tp) || "out".equalsIgnoreCase(tp)) ? 1 : 0;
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
            k.sentAt = num(row, col, "sent_at");
            if (k.sentAt <= 0 && k.sent) k.sentAt = k.updated;
            // 新版通联字段：旧备份无这些列时 cell 返回 ""，保持默认空值
            String rawTime = cell(row, col, "time_on").trim();
            String normTime = QsoTime.normalize(rawTime);
            k.timeOn = normTime != null ? normTime : rawTime;
            k.rstSent = cell(row, col, "rst_sent").trim();
            k.rstRcvd = cell(row, col, "rst_rcvd").trim();
            String rawGrid = cell(row, col, "gridsquare").trim();
            String normGrid = GridLocator.normalize(rawGrid);
            k.gridsquare = normGrid != null ? normGrid : rawGrid;
            k.qth = cell(row, col, "qth");
            k.myCallsign = cell(row, col, "my_callsign").trim().toUpperCase(Locale.US);
            String rawMyGrid = cell(row, col, "my_grid").trim();
            String normMyGrid = GridLocator.normalize(rawMyGrid);
            k.myGrid = normMyGrid != null ? normMyGrid : rawMyGrid;
            k.submode = cell(row, col, "submode").trim().toUpperCase(Locale.US);
            k.power = cell(row, col, "power").trim();
            k.rig = cell(row, col, "rig").trim();
            k.antenna = cell(row, col, "antenna").trim();

            if (k.id <= 0) {
                while (usedIds.contains(Long.valueOf(nextAutoId))) nextAutoId++;
                k.id = nextAutoId++;
            } else if (usedIds.contains(Long.valueOf(k.id))) {
                throw new IllegalArgumentException("CSV 中存在重复的记录 ID: " + k.id);
            }
            usedIds.add(Long.valueOf(k.id));
            ParsedRow pr = new ParsedRow();
            pr.card = k;
            pr.frontRef = cell(row, col, "front");
            pr.backRef = cell(row, col, "back");
            out.add(pr);
        }
        return out;
    }

    private static List<QsoItem> parseExtraCsv(String text, Set<Long> validCardIds) {
        List<QsoItem> out = new ArrayList<QsoItem>();
        if (text == null || text.trim().isEmpty()) return out;
        List<String[]> rows = readCsvRows(text);
        if (rows.size() < 2) return out;
        String[] head = rows.get(0);
        if (head.length > 0 && head[0].startsWith("\uFEFF")) head[0] = head[0].substring(1);
        Map<String, Integer> col = new HashMap<String, Integer>();
        for (int j = 0; j < head.length; j++) col.put(head[j].trim(), Integer.valueOf(j));

        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            long cid = num(row, col, "card_id");
            if (cid <= 0 || !validCardIds.contains(Long.valueOf(cid))) continue;
            QsoItem q = new QsoItem();
            q.cardId = cid;
            q.band = cell(row, col, "band").trim();
            q.mode = cell(row, col, "mode").trim().toUpperCase(Locale.US);
            q.submode = cell(row, col, "submode").trim().toUpperCase(Locale.US);
            q.freq = cell(row, col, "freq").trim();
            String dateCell = cell(row, col, "date").trim();
            if (dateCell.matches("[0-9]{10,}")) {
                try { q.date = Long.parseLong(dateCell); } catch (Exception ignored) { }
            } else {
                q.date = parseDate(dateCell, "yyyy-MM-dd");
            }
            String rt = QsoTime.normalize(cell(row, col, "time_on"));
            q.timeOn = rt != null ? rt : "";
            q.rstSent = cell(row, col, "rst_sent").trim();
            q.rstRcvd = cell(row, col, "rst_rcvd").trim();
            String rawG = cell(row, col, "grid").trim();
            String ng = GridLocator.normalize(rawG);
            q.grid = ng != null ? ng : rawG;
            q.power = cell(row, col, "power").trim();
            q.rig = cell(row, col, "rig").trim();
            q.antenna = cell(row, col, "antenna").trim();
            out.add(q);
        }
        return out;
    }

    private static long parseEpochOrDate(String s, String pattern) {
        String t = s == null ? "" : s.trim();
        if (t.matches("[0-9]{10,}")) {
            try { return Long.parseLong(t); } catch (Throwable ignored) { }
        }
        return parseDate(t, pattern);
    }

    private static List<QsoRecord> parseQsoLogCsv(String text) {
        List<QsoRecord> out = new ArrayList<QsoRecord>();
        if (text == null || text.trim().isEmpty()) return out;
        List<String[]> rows = readCsvRows(text);
        if (rows.isEmpty()) return out;
        String[] head = rows.get(0);
        if (head.length > 0 && head[0].startsWith("\uFEFF")) head[0] = head[0].substring(1);
        Map<String, Integer> col = new HashMap<String, Integer>();
        for (int j = 0; j < head.length; j++) col.put(head[j].trim(), Integer.valueOf(j));

        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            String call = cell(row, col, "callsign").trim().toUpperCase(Locale.US);
            if (call.isEmpty()) continue;
            QsoRecord q = new QsoRecord();
            q.id = num(row, col, "id");
            q.callsign = call;
            String dateCell = cell(row, col, "date").trim();
            if (dateCell.matches("[0-9]{10,}")) {
                try { q.date = Long.parseLong(dateCell); } catch (Throwable ignored) { }
            } else {
                q.date = parseDate(dateCell, "yyyy-MM-dd");
            }
            String rt = QsoTime.normalize(cell(row, col, "time_on"));
            q.timeOn = rt != null ? rt : "";
            q.band = cell(row, col, "band").trim();
            q.mode = cell(row, col, "mode").trim().toUpperCase(Locale.US);
            q.submode = cell(row, col, "submode").trim().toUpperCase(Locale.US);
            q.freq = cell(row, col, "freq").trim();
            q.rstSent = cell(row, col, "rst_sent").trim();
            q.rstRcvd = cell(row, col, "rst_rcvd").trim();
            String rawG = cell(row, col, "grid").trim();
            String ng = GridLocator.normalize(rawG);
            q.grid = ng != null ? ng : rawG;
            q.qth = cell(row, col, "qth");
            q.power = cell(row, col, "power").trim();
            q.rig = cell(row, col, "rig").trim();
            q.antenna = cell(row, col, "antenna").trim();
            q.name = cell(row, col, "name");
            q.comment = cell(row, col, "comment");
            q.myCallsign = cell(row, col, "my_callsign").trim().toUpperCase(Locale.US);
            String rawMG = cell(row, col, "my_grid").trim();
            String nmg = GridLocator.normalize(rawMG);
            q.myGrid = nmg != null ? nmg : rawMG;
            q.outCardId = Math.max(0L, num(row, col, "out_card_id"));
            q.inCardId = Math.max(0L, num(row, col, "in_card_id"));
            String lotw = cell(row, col, "lotw_rcvd").trim();
            q.lotwRcvd = "1".equals(lotw) || "Y".equalsIgnoreCase(lotw) || "true".equalsIgnoreCase(lotw);
            q.created = parseEpochOrDate(cell(row, col, "created"), "yyyy-MM-dd HH:mm");
            q.updated = parseEpochOrDate(cell(row, col, "updated"), "yyyy-MM-dd HH:mm");
            out.add(q);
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
            if (fs[i].isDirectory()) deleteRecursively(fs[i]);
            else fs[i].delete();
        }
    }

    private static String typeStatus(QslCard k) {
        if (k.type != 1) return "";
        return k.done ? "已回卡" : (k.sent ? "待回卡" : "待寄出");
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
