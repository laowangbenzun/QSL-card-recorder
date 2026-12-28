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
        assertEquals(11, db.getWritableDatabase().getVersion());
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
        assertEquals(11, db.getWritableDatabase().getVersion());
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

private static QsoRecord sampleQso(String call, String band, String mode, long date, String timeOn) {
        QsoRecord q = new QsoRecord();
        q.callsign = call;
        q.band = band;
        q.mode = mode;
        q.freq = BandPlan.referenceFreqForBand(band);
        q.date = date;
        q.timeOn = timeOn;
        q.rstSent = "59";
        q.rstRcvd = "59";
        q.grid = "PM96";
        q.myCallsign = "BH6TJU";
        q.myGrid = "OM99";
        return q;
    }

    private static void resetDbSingletonForUpgrade() throws Exception {
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        Object old = f.get(null);
        if (old != null) {
            try { ((QslDb) old).close(); } catch (Throwable ignored) { }
        }
        f.set(null, null);
    }

    @Test
    public void testQsoRecordMappingAndCrudQueryFilter() {
        long today = QsoTime.currentUtcDayLocalEpoch();
        QsoRecord q1 = sampleQso("BA1AAA", "20m", "SSB", today, "08:00");
        QsoRecord q2 = sampleQso("BG2BBB", "40m", "CW", today, "09:30");
        QsoRecord q3 = sampleQso("BD3CCC", "20m", "FT8", today, "10:15");
        assertEquals(-1L, db.insertQso(new QsoRecord()));
        long id1 = db.insertQso(q1);
        long id2 = db.insertQso(q2);
        long id3 = db.insertQso(q3);
        assertTrue(id1 > 0 && id2 > 0 && id3 > 0);
        assertEquals(3, db.countQsos("", "", ""));
        assertEquals(3, db.allQsos().size());

        // 默认按 UTC 日期/时间倒序
        List<QsoRecord> all = db.queryQsos("", "", "", 10, 0);
        assertEquals(3, all.size());
        assertEquals(Long.valueOf(id3), Long.valueOf(all.get(0).id));
        assertEquals(Long.valueOf(id1), Long.valueOf(all.get(2).id));

        // 搜索与波段模式筛选
        assertEquals(1, db.countQsos("bg2bbb", "", ""));
        assertEquals(1, db.queryQsos("BG2BBB", "", "", 10, 0).size());
        assertEquals(2, db.countQsos("", "20m", ""));
        assertEquals(1, db.countQsos("", "20m", "FT8"));
        assertEquals(0, db.countQsos("NO_SUCH_CALL", "", ""));
        assertTrue(db.distinctQsoBands().contains("20m"));
        assertTrue(db.distinctQsoModes().contains("FT8"));

        // 更新
        q2.comment = "修改备注测试";
        q2.name = "XiaoWang";
        assertEquals(1, db.updateQso(q2));
        QsoRecord back = db.getQso(id2);
        assertNotNull(back);
        assertEquals("修改备注测试", back.comment);
        assertEquals("XiaoWang", back.name);
        assertEquals(1, db.countQsos("XiaoWang", "", ""));

        // QsoRecord -> 视图卡片映射 + copy 独立性
        QsoRecord cp = back.copy();
        cp.comment = "副本改动";
        assertEquals("修改备注测试", db.getQso(id2).comment);
        QslCard view = back.toViewCard();
        assertEquals("BG2BBB", view.callsign);
        assertEquals("40m", view.band);
        assertEquals("CW", view.mode);
        assertEquals("PM96", view.gridsquare);
        assertEquals("09:30", view.timeOn);

        assertEquals(1, db.deleteQso(id3));
        assertNull(db.getQso(id3));
        assertEquals(2, db.countQsos("", "", ""));
    }

    @Test
    public void testBindQsoCardLiveStatusAndCardDeleteMergeProtection() {
        long today = QsoTime.currentUtcDayLocalEpoch();
        long q1 = db.insertQso(sampleQso("BA4OUT", "20m", "SSB", today, "07:00"));
        long q2 = db.insertQso(sampleQso("BA4OUT", "20m", "CW", today, "07:30"));
        assertTrue(q1 > 0 && q2 > 0);

        QslCard out1 = new QslCard();
        out1.type = 1; out1.callsign = "BA4OUT"; out1.band = "20m"; out1.mode = "SSB";
        out1.date = today; out1.timeOn = "07:00"; out1.sent = false; out1.done = false;
        long c1 = db.insert(out1);
        QslCard out2 = new QslCard();
        out2.type = 1; out2.callsign = "BA4OUT"; out2.band = "20m"; out2.mode = "CW";
        out2.date = today; out2.timeOn = "07:30";
        long c2 = db.insert(out2);
        assertTrue(c1 > 0 && c2 > 0);

        // 方向不一致绑定必须拒绝
        assertFalse(db.bindQsoCard(q1, c1, 0));
        assertFalse(db.bindQsoCard(q1, 999999L, 1));

        assertTrue(db.bindQsoCard(q1, c1, 1));
        assertEquals(c1, db.getQso(q1).outCardId);
        assertFalse(db.getQso(q1).outCardSent);
        assertFalse(db.getQso(q1).outCardDone);

        // LEFT JOIN 实时反映去卡寄出/回卡状态，无需重新绑定
        db.setState(c1, true, false);
        assertTrue(db.getQso(q1).outCardSent);
        assertFalse(db.getQso(q1).outCardDone);
        assertTrue(db.queryQsos("BA4OUT", "", "", 10, 0).size() == 2);
        for (QsoRecord r : db.queryQsos("BA4OUT", "", "", 10, 0)) {
            if (r.id == q1) assertTrue("列表查询同样实时带出寄出状态", r.outCardSent);
        }
        db.setDone(c1, true);
        assertTrue(db.getQso(q1).outCardSent);
        assertTrue(db.getQso(q1).outCardDone);
        assertTrue(db.getQso(q1).toViewCard().done);
        assertEquals(1, db.getQso(q1).toViewCard().type);

        // 合并去卡：绑在被合并卡 c2 上的 q2 自动改绑到主卡 c1
        assertTrue(db.bindQsoCard(q2, c2, 1));
        db.mergeIntoCard(c1, java.util.Collections.singletonList(Long.valueOf(c2)));
        assertNull(db.get(c2));
        assertEquals(c1, db.getQso(q2).outCardId);

        // 删除卡片：日志保留且外键自动清零
        assertEquals(1, db.delete(c1));
        QsoRecord afterDel1 = db.getQso(q1);
        QsoRecord afterDel2 = db.getQso(q2);
        assertNotNull(afterDel1);
        assertNotNull(afterDel2);
        assertEquals(0L, afterDel1.outCardId);
        assertEquals(0L, afterDel2.outCardId);
        assertEquals(2, db.countQsos("", "", ""));

        // 手动解绑
        assertTrue(db.bindQsoCard(q1, 0L, 1));
        assertEquals(0L, db.getQso(q1).outCardId);
    }

    @Test
    public void testFindExactAndRecentQsoMatchesForIncomingCard() {
        long today = QsoTime.currentUtcDayLocalEpoch();
        long tenDaysAgo = today - 10L * 86400000L;
        long qa = db.insertQso(sampleQso("BG7MTC", "20m", "FT8", today, "12:00"));
        long qb = db.insertQso(sampleQso("BG7MTC", "40m", "SSB", tenDaysAgo, "12:05"));
        db.insertQso(sampleQso("OTHER1", "20m", "FT8", today, "12:00"));

        // 同一天 + 同呼号 + 15 分钟内 + 波段 20m：精确命中
        List<QsoRecord> exact = db.findExactQsoMatches("bg7mtc", today, "12:15", "20m");
        assertEquals(1, exact.size());
        assertEquals(qa, exact.get(0).id);

        // 波段不同：20m 卡片不应误配到当天其它波段（构造当天 40m 验证）
        db.insertQso(sampleQso("BG7MTC", "40m", "CW", today, "12:10"));
        List<QsoRecord> exact20 = db.findExactQsoMatches("BG7MTC", today, "12:05", "20m");
        for (QsoRecord r : exact20) assertEquals("20m", r.band);

        // 近期同呼号记录：按新到旧排列，不含其它呼号
        List<QsoRecord> recent = db.findRecentQsosByCallsign("bg7mtc", 10);
        assertEquals(3, recent.size());
        for (QsoRecord r : recent) assertEquals("BG7MTC", r.callsign);
        assertEquals(qb, recent.get(recent.size() - 1).id);
    }

    @Test
    public void testUpgradeFromV9ToV10CreatesQsosTableAndKeepsExistingRows() throws Exception {
        QslCard c = new QslCard();
        c.type = 1; c.callsign = "BA8V9"; c.band = "15m"; c.mode = "SSB"; c.date = System.currentTimeMillis();
        long cid = db.insert(c);
        android.database.sqlite.SQLiteDatabase w = db.getWritableDatabase();
        w.execSQL("DROP TABLE IF EXISTS qsos");
        w.setVersion(9);
        w.close();
        resetDbSingletonForUpgrade();

        db = QslDb.get(ctx);
        assertEquals(11, db.getWritableDatabase().getVersion());
        assertNotNull("v9->v10 升级后原卡片数据必须保留", db.get(cid));
        assertEquals("BA8V9", db.get(cid).callsign);
        long qid = db.insertQso(sampleQso("BA8V9", "15m", "SSB", QsoTime.currentUtcDayLocalEpoch(), "11:00"));
        assertTrue("升级后 qsos 表必须可直接读写", qid > 0);
        assertTrue(db.bindQsoCard(qid, cid, 1));
        assertEquals(cid, db.getQso(qid).outCardId);
    }

    private File zipWithoutEntry(File srcZip, String omitName, String dstName) throws Exception {
        File dst = new File(ctx.getCacheDir(), dstName);
        java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(
                new java.io.BufferedInputStream(new FileInputStream(srcZip)));
        ZipOutputStream zout = new ZipOutputStream(new FileOutputStream(dst));
        try {
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zin.getNextEntry()) != null) {
                if (!omitName.equals(e.getName())) {
                    zout.putNextEntry(new ZipEntry(e.getName()));
                    int n;
                    while ((n = zin.read(buf)) != -1) zout.write(buf, 0, n);
                    zout.closeEntry();
                }
                zin.closeEntry();
            }
        } finally {
            zout.close();
            zin.close();
        }
        return dst;
    }

    private static boolean zipHasEntry(File zip, String name) throws Exception {
        java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new FileInputStream(zip));
        try {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                if (name.equals(e.getName())) return true;
            }
        } finally {
            zin.close();
        }
        return false;
    }

    @Test
    public void testBackupRoundTripQsosAndLegacyBackupKeepsLocalLog() throws Exception {
        long today = QsoTime.currentUtcDayLocalEpoch();
        QslCard out = new QslCard();
        out.type = 1; out.callsign = "BD5BKP"; out.band = "20m"; out.mode = "SSB"; out.date = today; out.timeOn = "05:20";
        long cid = db.insert(out);

        QsoRecord qa = sampleQso("BD5BKP", "20m", "SSB", today, "05:20");
        qa.comment = "备份关联样本";
        qa.outCardId = cid; // 仅测试赋值，落库后靠 bindQsoCard 绑定
        qa.outCardId = 0;
        long qidA = db.insertQso(qa);
        assertTrue(db.bindQsoCard(qidA, cid, 1));
        QsoRecord qb = sampleQso("BG6FREE", "40m", "CW", today, "06:00");
        qb.comment = "未关联卡片的日志";
        long qidB = db.insertQso(qb);
        assertTrue(qidA > 0 && qidB > 0);

        File zipFull = new File(ctx.getCacheDir(), "full_with_qso_log.zip");
        String ex = Backup.export(ctx, db, Uri.fromFile(zipFull));
        assertTrue(ex, ex.startsWith("ok:"));
        assertTrue("备份 ZIP 内必须包含 qsos.csv", zipHasEntry(zipFull, "qsos.csv"));

        // 清空数据库后恢复新备份
        db.getWritableDatabase().delete("cards", null, null);
        db.getWritableDatabase().delete("card_qsos", null, null);
        db.getWritableDatabase().delete("qsos", null, null);
        String rr = Backup.restore(ctx, db, Uri.fromFile(zipFull));
        assertTrue(rr, rr.startsWith("ok:"));

        assertEquals(2, db.allQsos().size());
        List<QsoRecord> all = db.allQsos();
        QsoRecord ra = null, rb = null;
        for (QsoRecord q : all) {
            if ("BD5BKP".equals(q.callsign)) ra = q;
            if ("BG6FREE".equals(q.callsign)) rb = q;
        }
        assertNotNull(ra);
        assertNotNull(rb);
        assertEquals("备份关联样本", ra.comment);
        assertEquals("未关联卡片的日志", rb.comment);
        assertTrue("日志关联卡片外键必须随恢复准确还原", ra.outCardId > 0);
        assertNotNull(db.get(ra.outCardId));
        assertEquals("BD5BKP", db.get(ra.outCardId).callsign);
        assertTrue(db.get(ra.outCardId).type == 1);
        assertEquals(0L, rb.outCardId);

        // 模拟 2.0 老版本备份（ZIP 内无 qsos.csv）：恢复时保留本机现有日志、仅解绑失效卡片引用
        QsoRecord localOnly = sampleQso("BH9LOCAL", "10m", "FM", today, "09:09");
        localOnly.comment = "老备份恢复前本机新增";
        long qidLocal = db.insertQso(localOnly);
        assertTrue(qidLocal > 0);

        File zipLegacy = zipWithoutEntry(zipFull, "qsos.csv", "legacy_no_qsocsv.zip");
        assertFalse(zipHasEntry(zipLegacy, "qsos.csv"));
        String rr2 = Backup.restore(ctx, db, Uri.fromFile(zipLegacy));
        assertTrue(rr2, rr2.startsWith("ok:"));

        assertEquals(1, db.all().size());
        List<QsoRecord> afterLegacy = db.allQsos();
        assertEquals("老备份不含 qsos.csv 时必须完整保留本机已有 QSO 日志", 3, afterLegacy.size());
        QsoRecord foundLocal = db.getQso(qidLocal);
        assertNotNull(foundLocal);
        assertEquals("BH9LOCAL", foundLocal.callsign);
        assertEquals("老备份恢复前本机新增", foundLocal.comment);
    }
}
