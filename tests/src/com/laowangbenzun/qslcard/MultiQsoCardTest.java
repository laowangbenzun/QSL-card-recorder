package com.laowangbenzun.qslcard;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.annotation.Config;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class MultiQsoCardTest {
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
        clearTables();
        File photoDir = new File(ctx.getFilesDir(), "cards");
        if (photoDir.exists()) {
            File[] fs = photoDir.listFiles();
            if (fs != null) for (File x : fs) { if (x.isFile()) x.delete(); }
        }
    }

    private void clearTables() {
        SQLiteDatabase s = db.getWritableDatabase();
        s.delete("card_qsos", null, null);
        s.delete("cards", null, null);
    }

    private static long day(String yyyyMmDd) throws Exception {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setLenient(false);
        return sdf.parse(yyyyMmDd).getTime();
    }

    private static QslCard makeCard(String call, int type, String band, String mode, String dateStr, String timeOn) throws Exception {
        QslCard c = new QslCard();
        c.callsign = call;
        c.type = type;
        c.band = band;
        c.mode = mode;
        c.date = day(dateStr);
        c.timeOn = timeOn;
        c.qth = "Shanghai";
        return c;
    }

    private static QsoItem makeItem(String band, String mode, String dateStr, String timeOn) throws Exception {
        QsoItem q = new QsoItem();
        q.band = band;
        q.mode = mode;
        q.date = day(dateStr);
        q.timeOn = timeOn;
        q.rstSent = "599";
        q.rstRcvd = "59";
        return q;
    }

    private File makePhoto(String name, String content) throws Exception {
        File d = new File(ctx.getFilesDir(), "cards");
        d.mkdirs();
        File f = new File(d, name);
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(content.getBytes("UTF-8"));
        fos.close();
        return f;
    }

    @Test
    public void testUpgradeFromV8ToV9CreatesExtraTableAndKeepsCard() throws Exception {
        clearTables();
        db.close();
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        f.set(null, null);

        File dbFile = ctx.getDatabasePath("qsl.db");
        dbFile.delete();
        // 复制一份当前库的 schema 太复杂，这里用建 v9 结构后删掉 card_qsos 并 setVersion(8) 的方式最准确还原 v8 库结构
        db = QslDb.get(ctx);
        db.getWritableDatabase().delete("card_qsos", null, null);
        db.getWritableDatabase().execSQL("DROP TABLE card_qsos");
        QslCard c = makeCard("BH4V8", 0, "40m", "CW", "2026-12-20", "12:00");
        long cid = db.insert(c);
        SQLiteDatabase w = db.getWritableDatabase();
        w.setVersion(8);
        w.close();
        f.set(null, null);

        db = QslDb.get(ctx);
        assertEquals(11, db.getWritableDatabase().getVersion());
        QslCard back = db.get(cid);
        assertNotNull(back);
        assertEquals("BH4V8", back.callsign);
        assertEquals(0, db.countExtraQsos(cid));
        QsoItem it = makeItem("20m", "SSB", "2026-12-20", "12:30");
        db.replaceExtraQsos(cid, Arrays.asList(it));
        assertEquals(1, db.getExtraQsos(cid).size());
    }

    @Test
    public void testExtraQsoCrudOwnershipAndCascadeDelete() throws Exception {
        QslCard c = makeCard("JA1AA", 1, "20m", "SSB", "2026-12-01", "08:00");
        long id = db.insert(c);
        assertTrue(id > 0);

        QsoItem q2 = makeItem("40m", "CW", "2026-12-01", "08:10");
        q2.cardId = 99999; // 故意写错 cardId，必须被强制归属到主卡 id
        QsoItem q3 = makeItem("15m", "FT8", "2026-12-01", "08:20");
        q3.submode = "FT8";
        db.replaceExtraQsos(id, Arrays.asList(q2, q3));

        List<QsoItem> got = db.getExtraQsos(id);
        assertEquals(2, got.size());
        assertEquals(id, got.get(0).cardId);
        assertEquals("40m", got.get(0).band);
        assertEquals("15m", got.get(1).band);
        assertTrue(got.get(0).summary().contains("40m"));

        Map<Long, List<QsoItem>> all = db.getAllExtraQsos();
        assertEquals(2, all.get(Long.valueOf(id)).size());

        db.replaceExtraQsos(id, Arrays.asList(q3));
        assertEquals(1, db.getExtraQsos(id).size());
        assertEquals("15m", db.getExtraQsos(id).get(0).band);

        db.delete(id);
        assertNull(db.get(id));
        assertEquals(0, db.getExtraQsos(id).size());
        assertEquals(0, db.getWritableDatabase().compileStatement("SELECT COUNT(*) FROM card_qsos").simpleQueryForLong());
    }

    @Test
    public void testBandAndModeFilterMatchesExtraDetails() throws Exception {
        QslCard c = makeCard("DL1ZZ", 1, "20m", "SSB", "2026-12-05", "09:00");
        long id = db.insert(c);
        db.replaceExtraQsos(id, Arrays.asList(makeItem("40m", "CW", "2026-12-05", "10:00")));

        assertEquals(1, db.page("", 1, "20m", "", "", -1, 0, 50, 0).size());
        assertEquals(1, db.page("", 1, "40m", "", "", -1, 0, 50, 0).size());
        assertEquals(1, db.page("", 1, "", "CW", "", -1, 0, 50, 0).size());
        assertEquals(1, db.count("", 1, "40m", "CW", "", -1));
        assertEquals(0, db.page("", 1, "15m", "", "", -1, 0, 50, 0).size());
        // 来卡筛选不会被去卡命中
        assertEquals(0, db.page("", 0, "40m", "", "", -1, 0, 50, 0).size());
    }

    @Test
    public void testPendingOutgoingMatchFindsExtraDetail() throws Exception {
        QslCard out = makeCard("W1AW", 1, "40m", "CW", "2026-12-10", "02:00");
        long outId = db.insert(out);
        db.replaceExtraQsos(outId, Arrays.asList(makeItem("20m", "SSB", "2026-12-10", "03:00")));

        QslCard incSame = makeCard("W1AW", 0, "20m", "SSB", "2026-12-10", "03:15");
        assertNotNull(db.findMatchingPendingOutgoing(incSame));
        assertEquals(outId, db.findMatchingPendingOutgoing(incSame).id);
        assertTrue(db.existsOutgoingForSameQso(incSame));

        // 超出 30 分钟窗口：不算同一次通联
        QslCard incLate = makeCard("W1AW", 0, "20m", "SSB", "2026-12-10", "03:40");
        assertNull(db.findMatchingPendingOutgoing(incLate));
        assertFalse(db.existsOutgoingForSameQso(incLate));

        // 已回卡后仍能被 existsOutgoingForSameQso 识别，而 findMatchingPendingOutgoing 只找未回卡
        db.setDone(outId, true);
        assertNull(db.findMatchingPendingOutgoing(incSame));
        assertTrue(db.existsOutgoingForSameQso(incSame));
    }

    @Test
    public void testMergeIntoCardCollectsAndDedupes() throws Exception {
        QslCard a = makeCard("VK3AA", 1, "20m", "SSB", "2026-12-11", "08:00");
        long aid = db.insert(a);
        db.replaceExtraQsos(aid, Arrays.asList(makeItem("40m", "CW", "2026-12-11", "09:00")));

        QslCard b = makeCard("VK3AA", 1, "40m", "CW", "2026-12-11", "09:10"); // 与 a 的附加明细同一 QSO
        long bid = db.insert(b);
        db.replaceExtraQsos(bid, Arrays.asList(makeItem("15m", "FT8", "2026-12-11", "10:00"))); // 独有的明细应被保留

        QslCard c = makeCard("VK3AA", 1, "17m", "SSB", "2026-12-11", "11:00");
        c.sent = true;
        c.sentAt = day("2026-12-12");
        long cid = db.insert(c);

        db.mergeIntoCard(aid, Arrays.asList(Long.valueOf(bid), Long.valueOf(cid), Long.valueOf(aid)));

        assertEquals(1, db.all().size());
        QslCard kept = db.get(aid);
        assertNotNull(kept);
        assertTrue("合并后寄出状态取并集", kept.sent);
        assertEquals(Long.valueOf(day("2026-12-12")), Long.valueOf(kept.sentAt));

        List<QsoItem> ex = db.getExtraQsos(aid);
        // 期望：a 原明细 40m CW + b 独有明细 15m FT8 + c 主通联 17m SSB = 3 条附加明细（共 4 条通联）
        assertEquals(3, ex.size());
        assertEquals(0, db.countExtraQsos(bid));
        assertEquals(0, db.getExtraQsos(bid).size());
    }

    @Test
    public void testMergePhotoSafetyAndBorrowing() throws Exception {
        File p1 = makePhoto("photo_a.jpg", "AAA");
        File p2 = makePhoto("photo_b.jpg", "BBB");

        QslCard a = makeCard("JA9XX", 0, "20m", "SSB", "2026-12-12", "05:00");
        a.frontPath = p1.getAbsolutePath();
        long aid = db.insert(a);

        QslCard b = makeCard("JA9XX", 0, "40m", "SSB", "2026-12-12", "06:00");
        b.frontPath = p2.getAbsolutePath();
        long bid = db.insert(b);

        try {
            db.mergeIntoCard(aid, Arrays.asList(Long.valueOf(bid)));
            fail("不同正面照片必须拒绝合并");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("照片"));
        }
        assertNotNull(db.get(bid));
        assertTrue(p1.exists());
        assertTrue(p2.exists());

        // 不同呼号拒绝
        QslCard otherCall = makeCard("JA9YY", 0, "20m", "SSB", "2026-12-12", "05:05");
        long oid = db.insert(otherCall);
        try {
            db.mergeIntoCard(aid, Arrays.asList(Long.valueOf(oid)));
            fail("不同呼号必须拒绝合并");
        } catch (IllegalArgumentException expected) { }
        assertNotNull(db.get(oid));

        // 主卡无照片时可借用副卡照片，合并后照片仍被主卡引用不会被删
        db.delete(bid);
        QslCard noPhoto = makeCard("BY1BQ", 0, "20m", "SSB", "2026-12-12", "07:00");
        long nId = db.insert(noPhoto);
        File p3 = makePhoto("photo_c.jpg", "CCC");
        QslCard withPhoto = makeCard("BY1BQ", 0, "40m", "CW", "2026-12-12", "07:30");
        withPhoto.frontPath = p3.getAbsolutePath();
        long wId = db.insert(withPhoto);

        db.mergeIntoCard(nId, Arrays.asList(Long.valueOf(wId)));
        QslCard merged = db.get(nId);
        assertEquals(p3.getAbsolutePath(), merged.frontPath);
        assertTrue("被主卡借用的照片绝不能在合并后被清理", p3.exists());
        assertEquals(1, mergedExtrasCount(nId));
    }

    private int mergedExtrasCount(long id) {
        return db.getExtraQsos(id).size();
    }

    @Test
    public void testRestoreAllWithExtrasIgnoresOrphanRows() throws Exception {
        QslCard c1 = makeCard("K1ORPH", 0, "20m", "SSB", "2026-12-13", "01:00");
        c1.id = 101;
        QslCard c2 = makeCard("K2ORPH", 1, "40m", "CW", "2026-12-13", "02:00");
        c2.id = 102;

        QsoItem e1 = makeItem("15m", "FT8", "2026-12-13", "01:10");
        e1.cardId = 101;
        QsoItem e2 = makeItem("10m", "SSB", "2026-12-13", "01:20");
        e2.cardId = 101;
        QsoItem orphan = makeItem("6m", "SSB", "2026-12-13", "01:30");
        orphan.cardId = 999; // 不在本次卡片列表中的孤儿行

        db.restoreAll(Arrays.asList(c1, c2), Arrays.asList(e1, e2, orphan));
        assertEquals(2, db.all().size());
        assertEquals(2, db.getExtraQsos(101).size());
        assertEquals(0, db.getExtraQsos(999).size());
    }

    @Test
    public void testBackupZipRoundTripAndLegacyZipCompatibility() throws Exception {
        QslCard c = makeCard("BD1ZIP", 1, "20m", "SSB", "2026-12-14", "14:30");
        c.sent = true;
        c.done = true;
        c.sentAt = day("2026-12-15");
        long id = db.insert(c);

        QsoItem q1 = makeItem("40m", "CW", "2026-12-14", "14:40");
        q1.rstRcvd = "599";
        QsoItem q2 = makeItem("15m", "FT8", "2026-12-14", "15:10");
        q2.submode = "FT8";
        q2.grid = "OL23AB";
        q2.power = "50";
        db.replaceExtraQsos(id, Arrays.asList(q1, q2));

        File zip = new File(ctx.getCacheDir(), "multi_qso_backup.zip");
        assertTrue(Backup.export(ctx, db, Uri.fromFile(zip)).startsWith("ok:"));

        ZipFile zf = new ZipFile(zip);
        assertNotNull("备份 zip 内必须包含 extra_qsos.csv", zf.getEntry("extra_qsos.csv"));
        zf.close();

        // 模拟全新设备恢复
        clearTables();
        String res = Backup.restore(ctx, db, Uri.fromFile(zip));
        assertTrue("恢复失败: " + res, res.startsWith("ok:"));
        List<QslCard> all = db.all();
        assertEquals(1, all.size());
        List<QsoItem> ex = db.getExtraQsos(all.get(0).id);
        assertEquals(2, ex.size());
        assertEquals("40m", ex.get(0).band);
        assertEquals("CW", ex.get(0).mode);
        assertEquals("599", ex.get(0).rstRcvd);
        assertEquals("15m", ex.get(1).band);
        assertEquals("OL23AB", ex.get(1).grid);
        assertEquals("50", ex.get(1).power);
        assertEquals(Long.valueOf(c.sentAt), Long.valueOf(all.get(0).sentAt));

        // 构造不含 extra_qsos.csv 的旧版备份 zip，导入时必须成功且明细为空
        File oldZip = new File(ctx.getCacheDir(), "legacy_no_extra.zip");
        ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(oldZip)));
        zos.putNextEntry(new ZipEntry("qsl-cards.csv"));
        StringBuilder csv = new StringBuilder("﻿id,callsign,band,mode,freq,category,done,sent,sent_at,date,type,contact_type,contact,notes,front,back,created,updated\n");
        csv.append("501,\"OLD1\",20m,CW,14.0,\"\",0,1,1700000000000,").append(day("2024-01-01"))
                .append(",0,\"\",\"\",\"\",\"\",\"\",\"\",1700000000000,1700000000000\n");
        zos.write(csv.toString().getBytes("UTF-8"));
        zos.closeEntry();
        zos.close();

        clearTables();
        String r2 = Backup.restore(ctx, db, Uri.fromFile(oldZip));
        assertTrue("旧版无明细文件的备份必须可恢复: " + r2, r2.startsWith("ok:"));
        assertEquals(1, db.all().size());
        assertEquals(0, db.getExtraQsos(501).size());
    }

    @Test
    public void testAdifExportExpandsAndImportRecognizesExtraDetails() throws Exception {
        QslCard out = makeCard("JH1ADI", 1, "20m", "USB", "2026-12-15", "09:00");
        out.sent = true;
        out.done = true;
        out.sentAt = day("2026-12-16");
        long outId = db.insert(out);
        db.replaceExtraQsos(outId, Arrays.asList(
                makeItem("40m", "CW", "2026-12-15", "10:00"),
                makeItem("15m", "SSB", "2026-12-15", "11:00")));

        QslCard normal = makeCard("BY4ADI", 0, "80m", "CW", "2026-12-15", "12:00");
        db.insert(normal);

        File adi = new File(ctx.getCacheDir(), "multi_qso_export.adi");
        AdifIO.ExportSummary ex = AdifIO.exportTo(ctx, Uri.fromFile(adi), -1);
        assertEquals("合卡展开后总 QSO 数应为 3 + 1 = 4 条", 4, ex.exportedCount);
        assertEquals(2, ex.exportedCards);

        Adif.ParseResult pr = Adif.parse(new FileInputStream(adi));
        assertEquals(4, pr.records.size());
        // 校验展开的明细携带主卡的方向和介质标记，且参数来自明细
        boolean foundCw40 = false, foundSsb15 = false;
        for (Map<String, String> rec : pr.records) {
            assertEquals("CARD", rec.get("QSL_SENT_VIA") != null ? "CARD" : (rec.get("QSL_RCVD_VIA") != null ? "CARD" : null));
            if ("JH1ADI".equals(rec.get("CALL"))) {
                assertEquals("OUT", rec.get("APP_QSLCR_CARDTYPE"));
                if ("CW".equals(rec.get("MODE")) && "40M".equalsIgnoreCase(rec.get("BAND"))) foundCw40 = true;
                if ("15M".equalsIgnoreCase(rec.get("BAND"))) foundSsb15 = true;
            }
        }
        assertTrue("导出必须包含附加明细 CW 40m", foundCw40);
        assertTrue("导出必须包含附加明细 15m", foundSsb15);

        // 同一库重复导入这些 QSO：明细已被合卡覆盖，不得新建重复卡片
        AdifIO.ImportSummary is = AdifIO.importRecords(ctx, pr.records, AdifIO.MODE_AUTO);
        assertEquals(2, db.all().size());
        assertEquals(0, is.added);
        assertEquals(1 + 3, is.skippedDup + is.updated + is.skippedInvalid);

        // 导入一个合卡附加明细对应的全新去卡 ADIF 记录（同方向桶）：识别为已被合卡明细覆盖，不重复建卡
        Map<String, String> cwRec = null;
        for (Map<String, String> r : pr.records) {
            if ("JH1ADI".equals(r.get("CALL")) && "CW".equals(r.get("MODE"))) { cwRec = r; break; }
        }
        assertNotNull(cwRec);
        List<Map<String, String>> extList = new ArrayList<Map<String, String>>();
        Map<String, String> extCopy = new java.util.HashMap<String, String>(cwRec);
        extCopy.put("TIME_ON", "1015"); // 与明细 10:00 相差 15 分钟，属同一 QSO
        extList.add(extCopy);
        AdifIO.ImportSummary is2 = AdifIO.importRecords(ctx, extList, AdifIO.MODE_AUTO);
        assertEquals(0, is2.added);
        assertTrue(is2.skippedDup >= 1);
        assertEquals("外部 ADIF 命中合卡附加明细时不应新增卡片", 2, db.all().size());
    }

    @Test
    public void testEditAndDetailActivitiesShowAndPersistExtraQso() throws Exception {
        QslCard c = makeCard("BH6TEST", 0, "20m", "SSB", "2026-12-20", "08:00");
        long id = db.insert(c);

        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_ID, id);
        ActivityController<EditCardActivity> controller = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = controller.get();

        // 1) 打开新增明细弹窗
        act.showExtraQsoDialog(-1);
        // PAUSED Looper 下先 idle 让 Dialog 的 OnShowListener 执行，挂上自定义校验点击监听
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dlg);
        assertTrue(dlg.isShowing());

        View root = dlg.getWindow().getDecorView();
        // 先填非法网格测试拦截
        setEditByHint(root, "如 OL23AB", "ZZ99");
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue("非法网格必须被拦截且弹窗不关闭", dlg.isShowing());

        // 填入合法值（频率 7.030 应自动识别为 40m）
        setEditByHint(root, "yyyy-MM-dd", "2026-12-20");
        setEditByHint(root, "如 08:30，可空", "08:45");
        setEditByHint(root, "如 40m", "40m");
        setEditByHint(root, "MHz，可空", "7.030");
        setEditByHint(root, "如 CW / SSB / FT8", "cw");
        setEditByHint(root, "如 OL23AB", "PM01ab");
        setEditByHint(root, "瓦，可空", "100");
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse("合法填写后弹窗应关闭", dlg.isShowing());

        // 保存整张卡片
        Method saveM = EditCardActivity.class.getDeclaredMethod("save");
        saveM.setAccessible(true);
        saveM.invoke(act);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        controller.pause().stop().destroy();

        List<QsoItem> saved = db.getExtraQsos(id);
        assertEquals(1, saved.size());
        assertEquals("40m", saved.get(0).band);
        assertEquals("CW", saved.get(0).mode);
        assertEquals("08:45", saved.get(0).timeOn);
        assertEquals("PM01AB", saved.get(0).grid);
        assertEquals("100", saved.get(0).power);

        // 2) 详情页显示 2 条通联
        Intent di = new Intent(ctx, CardDetailActivity.class);
        di.putExtra(CardDetailActivity.EXTRA_ID, id);
        ActivityController<CardDetailActivity> dc = Robolectric.buildActivity(CardDetailActivity.class, di).setup();
        View droot = dc.get().getWindow().getDecorView();
        assertNotNull("详情页必须展示合卡通联汇总标题", findTextContains(droot, "本卡确认的通联（共 2 条）"));
        dc.pause().stop().destroy();
    }

    private static void setEditByHint(View root, String hint, String val) {
        EditText et = findEditByHint(root, hint);
        assertNotNull("找不到 hint 为 " + hint + " 的输入框", et);
        et.setText(val);
    }

    private static EditText findEditByHint(View v, String hint) {
        if (v instanceof EditText) {
            CharSequence h = ((EditText) v).getHint();
            if (h != null && hint.contentEquals(h)) return (EditText) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText r = findEditByHint(g.getChildAt(i), hint);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static View findTextContains(View v, String needle) {
        if (v instanceof TextView && !(v instanceof EditText)) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.toString().contains(needle)) return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findTextContains(g.getChildAt(i), needle);
                if (r != null) return r;
            }
        }
        return null;
    }
}
