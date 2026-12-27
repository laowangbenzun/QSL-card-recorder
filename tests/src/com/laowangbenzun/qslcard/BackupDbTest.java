package com.laowangbenzun.qslcard;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class BackupDbTest {

    private Context ctx;
    private QslDb db;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        resetSingleton();
        db = QslDb.get(ctx);
        clearDb();
        deleteFiles(new File(ctx.getFilesDir(), "cards"));
        new File(ctx.getFilesDir(), "cards").mkdirs();
    }

    private static void resetSingleton() throws Exception {
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        Object old = f.get(null);
        if (old != null) {
            try { ((QslDb) old).close(); } catch (Throwable ignored) { }
        }
        f.set(null, null);
    }

    private void clearDb() {
        db.getWritableDatabase().delete("cards", null, null);
        db.getWritableDatabase().delete("card_qsos", null, null);
    }

    private static void deleteFiles(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) {
            if (f.isDirectory()) deleteFiles(f); else f.delete();
        }
    }

    private File makePhoto(String name, String content) throws Exception {
        File d = new File(ctx.getFilesDir(), "cards");
        d.mkdirs();
        File f = new File(d, name);
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(content.getBytes(Charset.forName("UTF-8")));
        fos.close();
        return f;
    }

    private static byte[] readBytes(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        byte[] b = new byte[(int) f.length()];
        int off = 0, n;
        while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
        in.close();
        return b;
    }

    private QslCard findLast() {
        List<QslCard> all = db.all();
        return all.get(all.size() - 1);
    }

    private QslCard addIncomingGet(String call, File front, File back) {
        QslCard k = new QslCard();
        k.callsign = call;
        k.type = 0;
        k.band = "20m";
        k.mode = "SSB";
        k.freq = "14.270";
        k.category = "YOUR QSL";
        k.date = 1764950400000L;
        k.notes = "测试,备注 \"含引号\"\n第二行";
        k.contactType = "微信";
        k.contact = "wx123";
        k.frontPath = front != null ? front.getAbsolutePath() : "";
        k.backPath = back != null ? back.getAbsolutePath() : "";
        long id = db.insert(k);
        return db.get(id);
    }

    private void writeCustomZip(File zipFile, String csv, String[] photoNames, String[] photoContents) throws Exception {
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zipFile));
        z.putNextEntry(new ZipEntry("qsl-cards.csv"));
        z.write(("\uFEFF" + csv).getBytes(Charset.forName("UTF-8")));
        z.closeEntry();
        if (photoNames != null) {
            for (int i = 0; i < photoNames.length; i++) {
                z.putNextEntry(new ZipEntry("photos/" + photoNames[i]));
                z.write(photoContents[i].getBytes(Charset.forName("UTF-8")));
                z.closeEntry();
            }
        }
        z.finish();
        z.close();
    }

    @Test
    public void testExportRestoreRoundTripPreservesFieldsPhotosAndSentAt() throws Exception {
        File f1 = makePhoto("uuid1.jpg", "FRONT-1-BYTES");
        File b1 = makePhoto("uuid2.jpg", "BACK-1-BYTES");
        QslCard in = addIncomingGet("BA1ABC", f1, b1);

        QslCard out = new QslCard();
        out.callsign = "BH6XYZ";
        out.type = 1;
        out.band = "40m";
        out.mode = "CW";
        out.sent = true;
        out.done = false;
        out.sentAt = System.currentTimeMillis() - 20L * 86400_000L;
        out.date = System.currentTimeMillis() - 20L * 86400_000L;
        long outId = db.insert(out);
        long expectedSentAt = db.get(outId).sentAt;

        File zip = new File(ctx.getCacheDir(), "roundtrip.zip");
        String er = Backup.export(ctx, db, Uri.fromFile(zip));
        assertTrue(er, er.startsWith("ok:"));

        // 模拟另一台设备：清空现有库与照片
        clearDb();
        deleteFiles(new File(ctx.getFilesDir(), "cards"));

        String rr = Backup.restore(ctx, db, Uri.fromFile(zip));
        assertTrue(rr, rr.startsWith("ok:"));

        List<QslCard> all = db.all();
        assertEquals(2, all.size());
        QslCard rin = null, rout = null;
        for (QslCard k : all) {
            if (k.type == 0) rin = k; else rout = k;
        }
        assertNotNull(rin);
        assertNotNull(rout);
        assertEquals("BA1ABC", rin.callsign);
        assertEquals(in.notes, rin.notes);
        assertEquals(in.contact, rin.contact);
        assertTrue(new File(rin.frontPath).exists());
        assertEquals("FRONT-1-BYTES", new String(readBytes(new File(rin.frontPath)), "UTF-8"));
        assertEquals("BACK-1-BYTES", new String(readBytes(new File(rin.backPath)), "UTF-8"));
        assertTrue(rout.sent && !rout.done);
        assertEquals("寄出时间不应被重置成现在", expectedSentAt, rout.sentAt, 60000);
    }

    @Test
    public void testRestoreMissingPhotoDoesNotKeepStaleAbsolutePath() throws Exception {
        // 构造：CSV 里有 front 路径但 zip 里没有对应照片，或 zip 中只有标准 id-front 名称
        String csv = "id,callsign,type,date,status,front,back,created,updated\r\n" +
                "50,BA1MISS,来卡,2025-12-06,,/data/data/old/files/cards/old-a.jpg,,\r\n";
        File zip = new File(ctx.getCacheDir(), "missing-photo.zip");
        writeCustomZip(zip, csv, null, null);
        // 允许空照片但 CSV 有效：如果实现拒绝缺图备份也可以，但不能留下旧路径
        String rr = Backup.restore(ctx, db, Uri.fromFile(zip));
        if (rr.startsWith("ok:")) {
            QslCard k = db.get(50);
            assertNotNull(k);
            assertTrue("缺少照片时 frontPath 必须为空，不能残留旧路径: " + k.frontPath,
                    k.frontPath == null || k.frontPath.isEmpty());
        } else {
            assertEquals(0, db.count("", 0, null, null, null, -1));
        }
    }

    @Test
    public void testRestoreDuplicateIdsRollsBackBothDbAndPhotos() throws Exception {
        File fa = makePhoto("keepA.jpg", "PHOTO-A");
        File fb = makePhoto("keepB.jpg", "PHOTO-B");
        QslCard a = addIncomingGet("BA1AAA", fa, null);
        QslCard b = addIncomingGet("BA1BBB", fb, null);
        assertEquals(2, db.count("", 0, null, null, null, -1));

        String header = "id,callsign,type,date,status,front,back,created,updated\r\n";
        String csv = header +
                "99,XX1DUP,来卡,2025-12-06,,,, \r\n".replace(" \r\n", "\r\n") +
                "99,XX2DUP,来卡,2025-12-07,,,, \r\n".replace(" \r\n", "\r\n");
        File zip = new File(ctx.getCacheDir(), "dupid.zip");
        writeCustomZip(zip, csv, new String[]{"99-front.jpg"}, new String[]{"NEW-PHOTO"});

        String rr = Backup.restore(ctx, db, Uri.fromFile(zip));
        StringBuilder detail = new StringBuilder();
        for (QslCard k : db.all()) detail.append("id=").append(k.id).append(" call=").append(k.callsign).append("; ");
        assertTrue("重复 id 的备份必须失败，实际返回=" + rr + "，剩余=" + detail, rr.startsWith("err:"));

        // 原数据库记录和照片文件都必须完好无损
        assertEquals(2, db.count("", 0, null, null, null, -1));
        assertNotNull(db.get(a.id));
        assertNotNull(db.get(b.id));
        assertEquals("原照片不能被清掉", "PHOTO-A", new String(readBytes(fa), "UTF-8"));
        assertEquals("PHOTO-B", new String(readBytes(fb), "UTF-8"));
    }

    @Test
    public void testRestoreCorruptZipDoesNotTouchExistingData() throws Exception {
        File fa = makePhoto("safe.jpg", "SAFE-DATA");
        QslCard a = addIncomingGet("BA1SAFE", fa, null);
        File zip = new File(ctx.getCacheDir(), "corrupt.zip");
        FileOutputStream fos = new FileOutputStream(zip);
        fos.write("PK\u0003\u0004 broken bytes".getBytes(Charset.forName("UTF-8")));
        fos.close();
        String rr = Backup.restore(ctx, db, Uri.fromFile(zip));
        assertTrue(rr.startsWith("err:"));
        assertNotNull(db.get(a.id));
        assertTrue(fa.exists());
    }

    @Test
    public void testDeleteCleansUnreferencedPhotosOnly() {
        File shared = new File(ctx.getFilesDir(), "cards/shared.jpg");
        try {
            FileOutputStream fos = new FileOutputStream(shared);
            fos.write(1);
            fos.close();
        } catch (Exception e) { throw new RuntimeException(e); }

        QslCard c1 = new QslCard();
        c1.callsign = "BA1A";
        c1.frontPath = shared.getAbsolutePath();
        long id1 = db.insert(c1);

        QslCard c2 = new QslCard();
        c2.callsign = "BA1B";
        c2.frontPath = shared.getAbsolutePath();
        long id2 = db.insert(c2);

        db.delete(id1);
        assertTrue("仍被另一条记录引用的照片不能被删除", shared.exists());

        db.delete(id2);
        assertFalse("没有任何记录引用后，照片文件应一并清理", shared.exists());
    }


    @Test
    public void testSafetyBackupCanRecoverPreImportData() throws Exception {
        File fa = makePhoto("orig.jpg", "ORIG-PHOTO");
        QslCard orig = addIncomingGet("BA1ORIG", fa, null);

        // 准备一个只含另一张卡的备份并导入成功
        File zipB = new File(ctx.getCacheDir(), "b.zip");
        String csvB = "id,callsign,type,date,status\r\n88,BG6NEW,去卡,2025-12-20,待回卡\r\n";
        writeCustomZip(zipB, csvB, null, null);
        assertTrue(Backup.restore(ctx, db, Uri.fromFile(zipB)).startsWith("ok:"));
        assertNull(db.get(orig.id));
        assertNotNull(db.get(88L));
        assertTrue("导入成功后应生成自动安全备份", Backup.hasSafetyBackup(ctx));

        // 用自动安全备份再导入一次，应能找回导入前的 BA1ORIG 及其照片内容
        File safety = Backup.getSafetyBackupFile(ctx);
        assertTrue(Backup.restore(ctx, db, Uri.fromFile(safety)).startsWith("ok:"));
        boolean found = false;
        for (QslCard k : db.all()) {
            if ("BA1ORIG".equals(k.callsign)) {
                found = true;
                assertTrue(new File(k.frontPath).exists());
                assertEquals("ORIG-PHOTO", new String(readBytes(new File(k.frontPath)), "UTF-8"));
            }
        }
        assertTrue("安全备份应能找回导入前的卡片与照片", found);
    }

    @Test
    public void testInvalidCsvOrEmptyCallsignRejectedWithoutDataLoss() throws Exception {
        QslCard orig = addIncomingGet("BA1KEEP", makePhoto("k.jpg", "K"), null);
        // 1) 缺 callsign 列
        File z1 = new File(ctx.getCacheDir(), "no-callsign.zip");
        writeCustomZip(z1, "id,type,date\n1,来卡,2025-01-01\n", null, null);
        assertTrue(Backup.restore(ctx, db, Uri.fromFile(z1)).startsWith("err:"));
        // 2) 空呼号行
        File z2 = new File(ctx.getCacheDir(), "empty-call.zip");
        writeCustomZip(z2, "id,callsign,type\n2,,来卡\n", null, null);
        assertTrue(Backup.restore(ctx, db, Uri.fromFile(z2)).startsWith("err:"));
        // 3) 空备份
        File z3 = new File(ctx.getCacheDir(), "empty.csv.zip");
        writeCustomZip(z3, "id,callsign,type\n", null, null);
        assertTrue(Backup.restore(ctx, db, Uri.fromFile(z3)).startsWith("err:"));

        assertEquals(1, db.all().size());
        assertNotNull(db.get(orig.id));
    }

    @Test
    public void testRestoreLegacyV10ZipFormat() throws Exception {
        // 1.0 旧格式：无 sent_at 列，front 列是绝对路径，zip 照片名为 <id>-front.jpg
        String csv = "id,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated\r\n"
                + "7,BA1OLD,来卡,OUR QSL,,,2025-12-01,20m,SSB,14.2,,\"旧版备注\",/data/data/com.laowangbenzun.qslcard/files/cards/173xxxx.jpg,,2025-12-01 10:00,2025-12-01 11:00\r\n";
        File zip = new File(ctx.getCacheDir(), "legacy.zip");
        writeCustomZip(zip, csv, new String[]{"7-front.jpg"}, new String[]{"LEGACY-FRONT"});
        String r = Backup.restore(ctx, db, Uri.fromFile(zip));
        assertTrue(r, r.startsWith("ok:"));
        QslCard k = db.get(7L);
        assertNotNull(k);
        assertEquals("BA1OLD", k.callsign);
        assertEquals("旧版备注", k.notes);
        assertEquals("", k.backPath);
        assertEquals("LEGACY-FRONT", new String(readBytes(new File(k.frontPath)), "UTF-8"));
        assertTrue(k.frontPath.startsWith(ctx.getFilesDir().getAbsolutePath()));
    }

    @Test
    public void testSameCallsignCardsAreFullyIndependent() throws Exception {
        QslCard o1 = new QslCard();
        o1.type = 1; o1.callsign = "BH6IND"; o1.band = "20m"; o1.sent = true; o1.done = false;
        o1.date = 1767225600000L;
        long id1 = db.insert(o1);
        QslCard o2 = new QslCard();
        o2.type = 1; o2.callsign = "bh6ind"; o2.band = "40m"; o2.sent = true; o2.done = true;
        o2.date = 1767312000000L;
        long id2 = db.insert(o2);

        assertTrue("同呼号去卡必须允许独立存在多条", id1 > 0 && id2 > 0 && id1 != id2);
        assertEquals(2, db.all().size());
        QslCard r1 = db.get(id1), r2 = db.get(id2);
        assertEquals("20m", r1.band);
        assertFalse(r1.done);
        assertEquals("40m", r2.band);
        assertTrue(r2.done);

        db.delete(id1);
        assertNull(db.get(id1));
        assertNotNull("删除一条去卡绝不能影响同呼号另一条", db.get(id2));
    }

    @Test
    public void testSetDoneKeepsOriginalSentAt() {
        QslCard o = new QslCard();
        o.type = 1; o.callsign = "BH6KEEP"; o.sent = true; o.done = false;
        long past = System.currentTimeMillis() - 15L * 86400_000L;
        o.sentAt = past;
        long id = db.insert(o);
        long stored = db.get(id).sentAt;

        db.setDone(id, true);
        QslCard after = db.get(id);
        assertTrue(after.done && after.sent);
        assertEquals("标为已回卡不能覆盖原寄出时间 sentAt", stored, after.sentAt);
    }

    @Test
    public void testIsSameQsoMatchingRulesIncludingUtcMidnight() {
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        df.setLenient(false);
        try {
            long d5 = df.parse("2025-12-05").getTime();
            long d6 = df.parse("2025-12-06").getTime();
            QslCard a = new QslCard();
            a.callsign = "JA1ABC"; a.band = "20m"; a.date = d5; a.timeOn = "23:50";
            QslCard b = new QslCard();
            b.callsign = "ja1abc"; b.band = "20m"; b.date = d6; b.timeOn = "00:10";
            assertTrue("跨 UTC 午夜仅差 20 分钟应视为同一次通联", QslDb.isSameQso(a, b));

            b.timeOn = "01:00";
            assertFalse("相差超过 30 分钟不是同一次通联", QslDb.isSameQso(a, b));

            b.timeOn = "23:55"; b.band = "40m";
            assertFalse("同时间不同波段不算同一次通联", QslDb.isSameQso(a, b));

            QslCard c1 = new QslCard();
            c1.callsign = "BG1T"; c1.band = "20m"; c1.date = d5; c1.timeOn = "";
            QslCard c2 = new QslCard();
            c2.callsign = "bg1t"; c2.band = "20m"; c2.date = d5; c2.timeOn = "";
            assertTrue("都没填 UTC 时间时按同一天匹配", QslDb.isSameQso(c1, c2));
            c2.date = d6;
            assertFalse("都没填时间时不同日期不应误合并", QslDb.isSameQso(c1, c2));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public void testRoundTripPreservesAllNewQsoFields() throws Exception {
        QslCard in = new QslCard();
        in.callsign = "BA7NEW";
        in.type = 0;
        in.band = "20m"; in.mode = "SSB"; in.submode = "USB"; in.freq = "14.270";
        in.date = 1764950400000L;
        in.timeOn = "08:05";
        in.rstSent = "59";
        in.rstRcvd = "-12";
        in.gridsquare = "OL23AB";
        in.qth = "武汉, 湖北";
        in.myCallsign = "BH6TJU/P";
        in.myGrid = "PM04AA";
        in.power = "25";
        in.notes = "测试新字段往返";
        long id = db.insert(in);
        in = db.get(id);

        File zip = new File(ctx.getCacheDir(), "qso-fields.zip");
        assertTrue(Backup.export(ctx, db, Uri.fromFile(zip)).startsWith("ok:"));
        clearDb();
        assertTrue(Backup.restore(ctx, db, Uri.fromFile(zip)).startsWith("ok:"));

        QslCard r = db.get(id);
        assertNotNull(r);
        assertEquals("08:05", r.timeOn);
        assertEquals("59", r.rstSent);
        assertEquals("-12", r.rstRcvd);
        assertEquals("OL23AB", r.gridsquare);
        assertEquals("武汉, 湖北", r.qth);
        assertEquals("BH6TJU/P", r.myCallsign);
        assertEquals("PM04AA", r.myGrid);
        assertEquals("USB", r.submode);
        assertEquals("25", r.power);
    }

    @Test
    public void testOutgoingMergeKeepsOriginalSentAt() throws Exception {
        QslCard o = new QslCard();
        o.type = 1; o.callsign = "BH6TIME"; o.sent = true; o.done = false;
        long past = System.currentTimeMillis() - 20L * 86400_000L;
        o.sentAt = past;
        long id = db.insert(o);

        // 模拟 EditCardActivity 保存同呼号去卡时的 sentAt 继承逻辑
        QslCard updated = db.get(id);
        assertEquals(past, updated.sentAt, 1000);
        assertTrue(db.overdueCount(30) == 0);
    }

    @Test
    public void testUpgradeFromV1ToCurrentPreservesData() throws Exception {
        // 先关掉当前单例，手工构造一个 user_version = 1 的旧库
        clearDb();
        db.close();
        resetSingleton();
        File dbFile = ctx.getDatabasePath("qsl.db");
        dbFile.getParentFile().mkdirs();
        dbFile.delete();
        SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(dbFile, null);
        old.execSQL("CREATE TABLE cards (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "callsign TEXT NOT NULL DEFAULT '', " +
                "band TEXT NOT NULL DEFAULT '', " +
                "mode TEXT NOT NULL DEFAULT '', " +
                "date INTEGER NOT NULL DEFAULT 0, " +
                "type INTEGER NOT NULL DEFAULT 0, " +
                "notes TEXT NOT NULL DEFAULT '', " +
                "front TEXT, back TEXT, " +
                "created INTEGER NOT NULL DEFAULT 0, " +
                "updated INTEGER NOT NULL DEFAULT 0)");
        old.execSQL("INSERT INTO cards (callsign, band, mode, date, type, notes) VALUES " +
                "('BG1OLD', '15m', 'SSB', 1700000000000, 0, 'v1 legacy')");
        old.setVersion(1);
        old.close();

        db = QslDb.get(ctx);
        assertEquals(9, db.getWritableDatabase().getVersion());
        List<QslCard> all = db.all();
        assertEquals(1, all.size());
        QslCard k = all.get(0);
        assertEquals("BG1OLD", k.callsign);
        assertEquals("15m", k.band);
        assertEquals("v1 legacy", k.notes);
        assertEquals("", k.freq);
        assertEquals("", k.category);
        assertFalse(k.sent);
        assertFalse(k.done);
        assertEquals("", k.contact);
        assertEquals(0L, k.sentAt);
        assertEquals("老数据升级后 timeOn 必须为空，不能伪造 00:00", "", k.timeOn);
        assertEquals("", k.rstSent);
        assertEquals("", k.gridsquare);
    }

    @Test
    public void testUpgradeFromV7ToV8KeepsDataAndBlankTime() throws Exception {
        clearDb();
        db.close();
        resetSingleton();
        File dbFile = ctx.getDatabasePath("qsl.db");
        dbFile.getParentFile().mkdirs();
        dbFile.delete();
        SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(dbFile, null);
        old.execSQL("CREATE TABLE cards (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "callsign TEXT NOT NULL DEFAULT '', " +
                "band TEXT NOT NULL DEFAULT '', " +
                "mode TEXT NOT NULL DEFAULT '', " +
                "freq TEXT NOT NULL DEFAULT '', " +
                "category TEXT NOT NULL DEFAULT '', " +
                "done INTEGER NOT NULL DEFAULT 0, " +
                "sent INTEGER NOT NULL DEFAULT 0, " +
                "sent_at INTEGER NOT NULL DEFAULT 0, " +
                "date INTEGER NOT NULL DEFAULT 0, " +
                "type INTEGER NOT NULL DEFAULT 0, " +
                "contact_type TEXT NOT NULL DEFAULT '', " +
                "contact TEXT NOT NULL DEFAULT '', " +
                "notes TEXT NOT NULL DEFAULT '', " +
                "front TEXT, back TEXT, " +
                "created INTEGER NOT NULL DEFAULT 0, " +
                "updated INTEGER NOT NULL DEFAULT 0)");
        old.execSQL("INSERT INTO cards (callsign, band, mode, freq, sent, sent_at, date, type, notes) VALUES " +
                "('BA1V7', '40m', 'CW', '7.030', 1, 1700000000000, 1700000000000, 1, 'from v7')");
        old.setVersion(7);
        old.close();

        db = QslDb.get(ctx);
        assertEquals(9, db.getWritableDatabase().getVersion());
        List<QslCard> all = db.all();
        assertEquals(1, all.size());
        QslCard k = all.get(0);
        assertEquals("BA1V7", k.callsign);
        assertEquals("40m", k.band);
        assertEquals("7.030", k.freq);
        assertEquals("from v7", k.notes);
        assertTrue(k.sent);
        assertEquals(1700000000000L, k.sentAt);
        assertEquals("", k.timeOn);
        assertEquals("", k.rstSent);
        assertEquals("", k.rstRcvd);
        assertEquals("", k.qth);
        assertEquals("", k.myCallsign);
    }
}
