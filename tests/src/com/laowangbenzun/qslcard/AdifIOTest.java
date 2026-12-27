package com.laowangbenzun.qslcard;

import android.content.Context;
import android.net.Uri;

import org.robolectric.RuntimeEnvironment;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class AdifIOTest {
    private Context ctx;
    private QslDb db;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        Consent.setAgreed(ctx);
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        QslDb old = (QslDb) f.get(null);
        if (old != null) {
            try { old.close(); } catch (Throwable ignored) {}
        }
        f.set(null, null);
        db = QslDb.get(ctx);
        db.getWritableDatabase().delete("cards", null, null);
        db.getWritableDatabase().delete("card_qsos", null, null);
        Defaults.setStationCallsign(ctx, "BH6TJU");
        Defaults.setMyGrid(ctx, "PM04AA");
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void testParseLengthChineseTypesAndHeaderIsolation() throws Exception {
        String text = "Test header comment line\n"
                + "<ADIF_VER:5>3.1.4\n<PROGRAMID:4>Test\n<EOH>\n"
                + "<CALL:6>BH6TJU<QSO_DATE:8:D>20251226<TIME_ON:4>0830<QTH:4>湖北武汉<BAND:3>20m<EOR>\n"
                + "<call:5>BA1AA<QSO_DATE:8>20251226<TIME_ON:6>235959<EOR>\n"
                + "<CALL:5>TAIL1<QSO_DATE:8>20251225"; // 尾缺 <EOR> 容错
        Adif.ParseResult r = Adif.parse(new ByteArrayInputStream(text.getBytes(Charset.forName("UTF-8"))));
        assertTrue(r.headerFound);
        assertEquals(3, r.records.size());
        assertFalse("header 里的 PROGRAMID 绝不能混进第一条记录", r.records.get(0).containsKey("PROGRAMID"));
        assertEquals("BH6TJU", r.records.get(0).get("CALL"));
        assertEquals("湖北武汉", r.records.get(0).get("QTH"));
        assertEquals("20251226", r.records.get(0).get("QSO_DATE"));
        assertEquals("BA1AA", r.records.get(1).get("CALL"));
        assertEquals("TAIL1", r.records.get(2).get("CALL"));
        QslCard c = Adif.fromAdifFields(r.records.get(1), "", "", 0);
        assertEquals("23:59", c.timeOn);
    }

    @Test
    public void testParseMalformedRecoversToNextRecordWithoutHang() throws Exception {
        String bad = "<<<<<><A:abc>xyz<EOR><B:-5>bad<EOR><C:99999999>short<EOR>"
                + "<CALL:50>THIS_CALL_IS_LONGER_THAN_FIFTY_CHARS_SO_IT_WILL_BE_BROKEN!!";
        String good = "<CALL:5>JA1AB<QSO_DATE:8>20251226<TIME_ON:4>1200<EOR>";
        String combined = "<EOH>\n" + bad + "\n" + good + "\n";
        long start = System.currentTimeMillis();
        Adif.ParseResult r = Adif.parseText(combined);
        assertTrue("解析畸形文件必须在极短时间内完成", System.currentTimeMillis() - start < 2000L);
        assertEquals(1, r.records.size());
        assertEquals("JA1AB", r.records.get(0).get("CALL"));
        assertTrue("残缺记录应计入 malformed", r.malformed >= 1);
    }

    @Test
    public void testGzipAndUtf8BomAutoDetect() throws Exception {
        String plain = "<EOH>\n<CALL:5>W1ABC<QSO_DATE:8>20251201<BAND:3>20m<MODE:2>CW<EOR>\n";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        GZIPOutputStream gz = new GZIPOutputStream(bos);
        gz.write(plain.getBytes(Charset.forName("UTF-8")));
        gz.finish();
        // 伪装成普通 .adi 后缀的 gzip 压缩字节流（LoTW 常见形式）
        Adif.ParseResult r = Adif.parse(new ByteArrayInputStream(bos.toByteArray()));
        assertEquals(1, r.records.size());
        assertEquals("W1ABC", r.records.get(0).get("CALL"));
        assertEquals("CW", r.records.get(0).get("MODE"));

        byte[] utf8 = plain.getBytes(Charset.forName("UTF-8"));
        ByteArrayOutputStream withBom = new ByteArrayOutputStream();
        withBom.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        withBom.write(utf8);
        Adif.ParseResult r2 = Adif.parse(new ByteArrayInputStream(withBom.toByteArray()));
        assertEquals(1, r2.records.size());
        assertEquals("W1ABC", r2.records.get(0).get("CALL"));
    }

    @Test
    public void testThirdPartyLotwStyleAdifFieldsIgnoredCleanly() throws Exception {
        String real = "<adif_ver:5>3.0.0<programid:4>TQSL<EOH>"
                + "<call:8>DL1ABC/P<qso_date:8>20240815<time_on:6>235959<time_off:4>0005"
                + "<band:3>20m<mode:3>SSB<freq:6>14.250<rst_sent:3>599<rst_rcvd:2>59"
                + "<gridsquare:6>JN48CH<cqz:2>14<ituz:1>1<app_lotw_qso_uploaded:1>Y<eor>";
        Adif.ParseResult r = Adif.parse(new ByteArrayInputStream(real.getBytes(Charset.forName("UTF-8"))));
        assertEquals(1, r.records.size());
        AdifIO.ImportSummary sum = AdifIO.importRecords(ctx, db,
                java.util.Collections.singletonList(r.records.get(0)), AdifIO.MODE_ALL_OUTGOING);
        assertEquals(1, sum.added);
        QslCard k = db.all().get(0);
        assertEquals("DL1ABC/P", k.callsign);
        assertEquals("23:59", k.timeOn);
        assertEquals("20m", k.band);
        assertEquals("14.250", k.freq);
        assertEquals("599", k.rstSent);
        assertEquals("59", k.rstRcvd);
        assertEquals("JN48CH", k.gridsquare);
        assertEquals("BH6TJU", k.myCallsign); // 文件无 MY_CALLSIGN 时用设置默认呼号兜底
        assertFalse(k.sent); // MODE_ALL_OUTGOING 下无 QSL_SENT=Y 时为待寄出
    }

    @Test
    public void testWrongLengthSwallowingTagIsRejectedNotSaved() throws Exception {
        // 声明长度 9 会吞掉下一个 '<' 导致 QSO_DATE 标签残缺，校验必须拒绝入库
        String brokenLen = "<EOH><CALL:9>DL1ABC/P<QSO_DATE:8>20240815<TIME_ON:4>1200<BAND:3>20m<EOR>";
        Adif.ParseResult r = Adif.parseText(brokenLen);
        AdifIO.ImportSummary sum = AdifIO.importRecords(ctx, db, r.records, AdifIO.MODE_ALL_OUTGOING);
        assertEquals(0, sum.added);
        assertTrue(sum.skippedInvalid >= 1);
        assertEquals(0, db.all().size());
    }

    @Test
    public void testToAdifFieldsQslAndModeMapping() {
        QslCard o = new QslCard();
        o.type = 1; o.callsign = "ja1qsl"; o.band = "20M"; o.mode = "USB"; o.freq = "14.074";
        o.timeOn = "08:05"; o.sent = false; o.done = false;
        o.date = 1764892800000L; // 2025-12-05 附近（具体按格式化校验一致性即可）
        Map<String, String> f = Adif.toAdifFields(o, "BH6TJU", "PM04AA");
        assertEquals("JA1QSL", f.get("CALL"));
        assertEquals("Q", f.get("QSL_SENT"));
        assertEquals("CARD", f.get("QSL_SENT_VIA"));
        assertFalse(f.containsKey("QSL_RCVD"));
        assertFalse("待寄出不写 QSLSDATE", f.containsKey("QSLSDATE"));
        assertEquals("SSB", f.get("MODE"));
        assertEquals("USB", f.get("SUBMODE"));
        assertEquals("14.074", f.get("FREQ"));
        assertEquals("20m", f.get("BAND"));
        assertEquals("BH6TJU", f.get("MY_CALLSIGN"));
        assertEquals("PM04AA", f.get("MY_GRIDSQUARE"));

        o.sent = true;
        o.done = true;
        o.sentAt = 1764936000000L;
        Map<String, String> f2 = Adif.toAdifFields(o, "BH6TJU", "PM04AA");
        assertEquals("Y", f2.get("QSL_SENT"));
        assertEquals("Y", f2.get("QSL_RCVD"));
        assertTrue(f2.containsKey("QSLSDATE"));

        QslCard in = new QslCard();
        in.type = 0; in.callsign = "BG2A"; in.band = "40m"; in.mode = "SSB"; in.submode = "USB";
        in.date = 1764892800000L; in.timeOn = "";
        Map<String, String> fi = Adif.toAdifFields(in, "", "");
        assertEquals("Y", fi.get("QSL_RCVD"));
        assertFalse(fi.containsKey("QSL_SENT"));
        assertFalse("未填时间不伪造 TIME_ON", fi.containsKey("TIME_ON"));
    }

    @Test
    public void testEndToEndFileExportAndImportRoundTrip() throws Exception {
        QslCard in = new QslCard();
        in.type = 0; in.callsign = "BA7ADI"; in.band = "20m"; in.mode = "SSB"; in.submode = "USB";
        in.freq = "14.270"; in.date = localDay("2025-12-05"); in.timeOn = "08:05";
        in.rstSent = "59"; in.rstRcvd = "-12"; in.gridsquare = "OL23AB";
        in.qth = "湖北武汉"; in.myCallsign = "BH6TJU/P"; in.myGrid = "PM04AA"; in.power = "25";
        in.notes = "ADIF往返测试,带逗号";
        db.insert(in);

        QslCard out = new QslCard();
        out.type = 1; out.callsign = "JA1OUT"; out.band = "40m"; out.mode = "CW";
        out.date = localDay("2025-12-06"); out.timeOn = "16:30";
        out.sent = true; out.done = true;
        db.insert(out);

        File file = new File(ctx.getCacheDir(), "roundtrip.adi");
        Uri uri = Uri.fromFile(file);
        AdifIO.ExportSummary ex = AdifIO.exportTo(ctx, uri, -1);
        assertEquals(2, ex.exportedCount);
        assertTrue(file.exists() && file.length() > 100);

        // 清空后从文件重新导入
        db.getWritableDatabase().delete("cards", null, null);
        db.getWritableDatabase().delete("card_qsos", null, null);
        assertEquals(0, db.all().size());

        AdifIO.ImportPreview pv = AdifIO.previewFrom(ctx, uri);
        assertNull(pv.error);
        assertEquals(2, pv.records.size());

        // MODE_AUTO：来卡记录带 QSL_RCVD=Y 进 type=0；去卡记录带 QSL_SENT=Y 进 type=1
        AdifIO.ImportSummary sum = AdifIO.importRecords(ctx, db, pv.records, AdifIO.MODE_AUTO);
        assertEquals(2, sum.added);
        assertEquals(0, sum.skippedInvalid);

        QslCard rIn = null, rOut = null;
        for (QslCard k : db.all()) {
            if (k.type == 0) rIn = k; else rOut = k;
        }
        assertNotNull(rIn);
        assertNotNull(rOut);
        assertEquals("BA7ADI", rIn.callsign);
        assertEquals("08:05", rIn.timeOn);
        assertEquals("USB", rIn.submode);
        assertEquals("-12", rIn.rstRcvd);
        assertEquals("OL23AB", rIn.gridsquare);
        assertEquals("湖北武汉", rIn.qth);
        assertEquals("BH6TJU/P", rIn.myCallsign);
        assertEquals("25", rIn.power);
        assertEquals("ADIF往返测试,带逗号", rIn.notes);
        assertEquals(in.date, rIn.date);

        assertEquals("JA1OUT", rOut.callsign);
        assertEquals("16:30", rOut.timeOn);
        assertEquals("CW", rOut.mode);
        assertTrue(rOut.done && rOut.sent);

        // 导出范围过滤测试：仅去卡
        File outOnlyFile = new File(ctx.getCacheDir(), "only_out.adi");
        AdifIO.ExportSummary exOut = AdifIO.exportTo(ctx, Uri.fromFile(outOnlyFile), 1);
        assertEquals(1, exOut.exportedCount);
        assertEquals(1, AdifIO.previewFrom(ctx, Uri.fromFile(outOnlyFile)).records.size());
    }

    private static long localDay(String ymd) throws Exception {
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        df.setLenient(false);
        return df.parse(ymd).getTime();
    }

    private static Map<String, String> rec(String call, String date, String time, String band, String mode) {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        m.put("CALL", call);
        if (date != null) m.put("QSO_DATE", date);
        if (time != null) m.put("TIME_ON", time);
        if (band != null) m.put("BAND", band);
        if (mode != null) m.put("MODE", mode);
        return m;
    }

    @Test
    public void testImportDedupNeverOverwritesNonEmptyOrSentAtOrPhotos() throws Exception {
        QslCard existing = new QslCard();
        existing.type = 1; existing.callsign = "JA1XYZ"; existing.band = "20m"; existing.mode = "SSB";
        existing.date = localDay("2025-12-05"); existing.timeOn = "08:00";
        existing.sent = true; existing.done = false;
        long past = System.currentTimeMillis() - 12L * 86400_000L;
        existing.sentAt = past;
        existing.rstSent = "59";
        existing.frontPath = "/data/photos/keep_front.jpg";
        existing.notes = "原有备注不动";
        long id = db.insert(existing);
        long storedSentAt = db.get(id).sentAt;

        List<Map<String, String>> batch = new java.util.ArrayList<>();
        // 1. 同一次 QSO（时间差 5 分钟），试图把 RST_SENT 改成 599、补网格 OL23AB、标记已回卡、QSL_SENT=N
        Map<String, String> r1 = rec("ja1xyz", "20251205", "0805", "20m", "SSB");
        r1.put("RST_SENT", "599");
        r1.put("GRIDSQUARE", "OL23AB");
        r1.put("QSL_SENT", "N");
        r1.put("QSL_RCVD", "Y");
        batch.add(r1);
        // 2. 文件内完全重复的记录
        batch.add(new java.util.LinkedHashMap<>(r1));
        // 3. 同呼号但不同日期的新通联 → 独立新增
        batch.add(rec("JA1XYZ", "20251210", "0900", "40m", "SSB"));
        // 4. 无呼号坏记录
        batch.add(rec("", "20251205", "0800", "20m", "SSB"));

        AdifIO.ImportSummary sum = AdifIO.importRecords(ctx, db, batch, AdifIO.MODE_ALL_OUTGOING);
        assertEquals("不同日期的新通联应新增 1 条", 1, sum.added);
        assertEquals("第一条同 QSO 记录有补全与状态推进，应更新 1 条", 1, sum.updated);
        assertEquals("文件内第二条完全相同的重复记录应跳过", 1, sum.skippedDup);
        assertEquals(1, sum.skippedInvalid);

        assertEquals("去卡总数应为 2（原 1 条更新 + 新日期新增 1 条）", 2, db.count("", 1, null, null, null, -1));
        QslCard after = db.get(id);
        assertEquals("非空 rstSent=59 绝不能被覆盖成 599", "59", after.rstSent);
        assertEquals("原本为空的 gridsquare 应被补全", "OL23AB", after.gridsquare);
        assertTrue("QSL_RCVD=Y 应把去卡推进为已回卡", after.done);
        assertTrue("QSL_SENT=N 不能把已寄出的 sent 改回 false", after.sent);
        assertEquals("原寄出时间绝不能被覆盖", storedSentAt, after.sentAt);
        assertEquals("照片路径绝不能被清空", "/data/photos/keep_front.jpg", after.frontPath);
        assertEquals("原有非空备注不能被覆盖", "原有备注不动", after.notes);
    }

    @Test
    public void testModeAutoSkipsPlainLogsAndNeverChainCreatesOppositeCards() throws Exception {
        List<Map<String, String>> plainLogs = java.util.Arrays.asList(
                rec("BG1AA", "20251205", "1200", "20m", "FT8"),
                rec("BG1BB", "20251205", "1201", "20m", "FT8"),
                rec("BG1CC", "20251205", "1202", "40m", "FT8")
        );
        // 普通电脑日志没有 QSL_* 标记，自动模式应该 0 新增、3 条无标记跳过
        AdifIO.ImportSummary autoSum = AdifIO.importRecords(ctx, db, plainLogs, AdifIO.MODE_AUTO);
        assertEquals(0, autoSum.added);
        assertEquals(3, autoSum.skippedNoQslMark);
        assertEquals(0, db.all().size());

        // 用户选“全部作为去卡”导入 FT8 日志 → 只进 type=1 待寄出，绝不为每条自动配一张来卡
        AdifIO.ImportSummary outSum = AdifIO.importRecords(ctx, db, plainLogs, AdifIO.MODE_ALL_OUTGOING);
        assertEquals(3, outSum.added);
        assertEquals(3, db.count("", 1, null, null, null, -1));
        assertEquals("导入日志绝不能自动连锁生成来卡", 0, db.count("", 0, null, null, null, -1));
        for (QslCard k : db.all()) {
            assertEquals("未标 QSL_SENT=Y 的通联默认待寄出", false, k.sent);
            assertEquals(false, k.done);
        }

        // 清空后用 AUTO 导入带 QSL_RCVD=Y 的记录 → 只进来卡，不自动生成去卡
        db.getWritableDatabase().delete("cards", null, null);
        db.getWritableDatabase().delete("card_qsos", null, null);
        Map<String, String> gotCard = rec("BG2CC", "20251206", "1300", "40m", "CW");
        gotCard.put("QSL_RCVD", "Y");
        AdifIO.ImportSummary inSum = AdifIO.importRecords(ctx, db, java.util.Collections.singletonList(gotCard), AdifIO.MODE_AUTO);
        assertEquals(1, inSum.added);
        assertEquals(1, db.count("", 0, null, null, null, -1));
        assertEquals("导来卡绝不能自动连锁生成去卡", 0, db.count("", 1, null, null, null, -1));
    }
}
