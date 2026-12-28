package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

/** 第 29 号测试包专项：通联设备名称（rig）、天线名称（antenna）、功率（power）全链路与 AI 提示词同步。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class Round29GearPowerTest {

    private Context ctx;
    private QslDb db;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        Consent.setAgreed(ctx);
        resetSingleton();
        db = QslDb.get(ctx);
        clearDb();
        clearGearDefaults();
    }

    @After
    public void tearDown() throws Exception {
        clearGearDefaults();
        clearDb();
        // 还原本方呼号默认值，避免影响后续测试类
        Defaults.setStationCallsign(ctx, "");
    }

    private void clearGearDefaults() {
        Defaults.setRig(ctx, "");
        Defaults.setAntenna(ctx, "");
        Defaults.setPower(ctx, "");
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
        SQLiteDatabase w = db.getWritableDatabase();
        w.delete("cards", null, null);
        w.delete("card_qsos", null, null);
        w.delete("qsos", null, null);
    }

    private static void dropColsByTableRebuild(SQLiteDatabase raw, String table, String... dropCols) {
        List<String> names = new java.util.ArrayList<String>();
        List<String> defs = new java.util.ArrayList<String>();
        java.util.Set<String> dropSet = new java.util.HashSet<String>();
        for (String d : dropCols) dropSet.add(d);
        Cursor c = raw.rawQuery("PRAGMA table_info(" + table + ")", null);
        try {
            int iName = c.getColumnIndex("name");
            int iType = c.getColumnIndex("type");
            int iPk = c.getColumnIndex("pk");
            while (c.moveToNext()) {
                String n = c.getString(iName);
                if (dropSet.contains(n)) continue;
                String ty = c.getString(iType);
                if (ty == null || ty.length() == 0) ty = "TEXT";
                names.add(n);
                String def = n + " " + ty;
                if ("id".equals(n) && c.getInt(iPk) > 0) def = "id INTEGER PRIMARY KEY AUTOINCREMENT";
                defs.add(def);
            }
        } finally {
            c.close();
        }
        StringBuilder cols = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) cols.append(", ");
            cols.append(names.get(i));
        }
        String tmpTable = table + "_bak_r29";
        raw.beginTransaction();
        try {
            raw.execSQL("ALTER TABLE " + table + " RENAME TO " + tmpTable);
            raw.execSQL("CREATE TABLE " + table + " (" + joinStr(defs, ", ") + ")");
            raw.execSQL("INSERT INTO " + table + " (" + cols + ") SELECT " + cols + " FROM " + tmpTable);
            raw.execSQL("DROP TABLE " + tmpTable);
            raw.setTransactionSuccessful();
        } finally {
            raw.endTransaction();
        }
    }

    private static String joinStr(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    private static Object fieldGet(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void fieldSet(Object target, String name, Object val) throws Exception {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, val);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static boolean tableHasColumn(SQLiteDatabase db, String table, String col) {
        Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null);
        try {
            int idx = c.getColumnIndex("name");
            while (c.moveToNext()) {
                if (col.equals(c.getString(idx))) return true;
            }
        } finally {
            c.close();
        }
        return false;
    }

    // ===================== 1. 本地离线规则解析 =====================

    @Test
    public void testRound29LocalParserExtractsRigAntennaPowerWithoutPollutingCallsign() {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";

        VoiceQsoResult r = VoiceQsoParser.parse("BH6TJU 这里是 BG4DXC 我用的是全是用K6 功率十瓦 天线八木 信号五九", h);
        assertEquals("本方呼号必须剔除，取对方呼号", "BG4DXC", r.call);
        assertEquals("泉盛 UV-K6", r.rig);
        assertEquals("10", r.power);
        assertEquals("八木", r.antenna);
        assertEquals("设备型号不应重复混进备注 comment", "", r.comment);
        assertEquals("59", r.rstSent);
        assertEquals("59", r.rstRcvd);

        VoiceQsoResult r2 = VoiceQsoParser.parse("BA1ABC 宝丰UV5R 功率零点五瓦 天线是钻石SG7900", h);
        assertTrue("型号与天线功率提取后呼号仍应干净识别: " + r2.call, r2.call.startsWith("BA1ABC"));
        assertTrue(r2.rig, r2.rig.contains("宝锋 UV-5R"));
        assertEquals("0.5", r2.power);
        assertTrue("天线应为钻石SG7900，实际: " + r2.antenna, r2.antenna.contains("钻石") && r2.antenna.contains("SG7900"));

        // 「车载」绝不能被当成天线，保留 /M 后缀口令
        VoiceQsoResult r3 = VoiceQsoParser.parse("BG5XYZ 车载 信号五九", h);
        assertEquals("未提具体天线时 antenna 留空，不能抢车载后缀", "", r3.antenna);
        assertTrue("车载后缀 /M 应正常保留在呼号上: " + r3.call, r3.call.contains("/M") || r.altCalls.toString().contains("/M"));

        // 无「瓦/W」单位的频率与信号报告绝不能被当成发射功率
        VoiceQsoResult r4 = VoiceQsoParser.parse("438.900 信号五九 BG4XYZ", h);
        assertEquals("", r4.power);

        // 功率数字规范化单测
        assertEquals("25", VoiceQsoParser.normalizePowerString("二十五瓦"));
        assertEquals("0.5", VoiceQsoParser.normalizePowerString("半瓦"));
        assertEquals("10", VoiceQsoParser.normalizePowerString("10W"));
        assertEquals("0.5", VoiceQsoParser.normalizePowerString("0.5瓦特"));
        assertEquals("12.5", VoiceQsoParser.normalizePowerString("十二点五瓦"));
        assertEquals("", VoiceQsoParser.normalizePowerString("99999W"));
        assertEquals("", VoiceQsoParser.normalizePowerString("0瓦"));
    }

    // ===================== 2. AI System Prompt 与清洗兜底 =====================

    @Test
    public void testRound29PromptContainsRigAntennaPowerAndStaysDynamicAndMatchesSettingsPreview() throws Exception {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BA7XYZ";
        String p1 = AiVoiceEngine.buildSystemPrompt(h);
        assertTrue(p1.contains("\"rig\":\"\""));
        assertTrue(p1.contains("\"antenna\":\"\""));
        assertTrue(p1.contains("\"power\":\"\""));
        assertTrue(p1.contains("设备名称"));
        assertTrue(p1.contains("天线名称"));
        assertTrue(p1.contains("发射功率"));
        assertTrue(p1.contains("泉盛 UV-K6"));
        assertTrue(p1.contains("BA7XYZ"));
        assertFalse("Prompt 绝不能写死用户个人呼号 BH6TJU", p1.contains("BH6TJU"));
        assertFalse(p1.contains("BH6TGU"));

        ActivityController<Activity> mc = Robolectric.buildActivity(Activity.class).setup();
        try {
            Activity act = mc.get();
            Defaults.setStationCallsign(act, "BG6TEST");
            SettingsPanel sp = new SettingsPanel(act, new Palette(act));
            String preview = sp.buildVoicePromptForPreview();
            assertTrue("设置页展示的提示词预览必须与最新模板同步含 rig/antenna/power", preview.contains("\"rig\":\"\"") && preview.contains("\"antenna\":\"\"") && preview.contains("\"power\":\"\""));
            assertTrue(preview.contains("BG6TEST"));
            assertFalse(preview.contains("BH6TJU"));
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound29AiSanitizeCleansRigAntennaPowerAndFallsBackToTranscript() throws Exception {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";

        // Case A：AI 输出不规范（power 带「瓦」、antenna 带引导词、型号混进 comment）→ 本地清洗归位
        String jsonA = "{\"call\":\"BG4DXC\",\"rig\":\"泉盛 UV-K6\",\"antenna\":\"天线是八木天线\",\"power\":\"10瓦\",\"comment\":\"全是用K6\"}";
        VoiceQsoResult ra = AiVoiceEngine.parseAndSanitizeContent(jsonA, h, "BG4DXC 全是用K6 天线是八木天线 功率十瓦");
        assertEquals("BG4DXC", ra.call);
        assertEquals("泉盛 UV-K6", ra.rig);
        assertEquals("八木", ra.antenna);
        assertEquals("10", ra.power);
        assertFalse("型号必须从 comment 剥离", ra.comment.contains("UV-K6"));

        // Case B：AI 漏填三字段 → 从原声转写本地兜底提取
        String jsonB = "{\"call\":\"BG4DXC\",\"comment\":\"\"}";
        VoiceQsoResult rb = AiVoiceEngine.parseAndSanitizeContent(jsonB, h, "BG4DXC 宝风UV5R 天线八木 功率五瓦");
        assertTrue(rb.rig, rb.rig.contains("宝锋 UV-5R"));
        assertEquals("八木", rb.antenna);
        assertEquals("5", rb.power);

        // Case C：防幻觉与超范围拦截（原声无设备/天线/功率，AI 给超范围功率）
        String jsonC = "{\"call\":\"BG4DXC\",\"freq\":\"438.9\",\"rstSent\":\"59\",\"rstRcvd\":\"59\",\"power\":\"99999W\"}";
        VoiceQsoResult rc = AiVoiceEngine.parseAndSanitizeContent(jsonC, h, "BG4DXC 信号五九");
        assertEquals("", rc.power);
        assertEquals("", rc.rig);
        assertEquals("", rc.antenna);
        assertEquals("438.9", rc.freq);
    }

    // ===================== 3. 数据库 v10 -> v11 升级与 CRUD =====================

    @Test
    public void testRound29DbV10ToV11UpgradePreservesDataAndCrudAllFields() throws Exception {
        // 先关闭当前连接，用原生 SQLite 把完整 v11 库改造成「不含 rig/antenna 列、版本号为 10」的真实 v10 库
        resetSingleton();
        File dbFile = ctx.getDatabasePath("qsl.db");
        assertTrue(dbFile.exists());
        SQLiteDatabase raw = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null, SQLiteDatabase.OPEN_READWRITE);
        dropColsByTableRebuild(raw, "cards", "rig", "antenna");
        dropColsByTableRebuild(raw, "qsos", "rig", "antenna");
        dropColsByTableRebuild(raw, "card_qsos", "rig", "antenna");
        assertEquals(11, raw.getVersion());
        long dayMs = QsoTime.currentUtcDayLocalEpoch();
        raw.execSQL("INSERT INTO qsos (callsign, qso_date, time_on, band, mode, freq, rst_sent, rst_rcvd, power, comment, created, updated) VALUES " +
                "('BA1V10', " + dayMs + ", '11:20', '20m', 'SSB', '14.270', '59', '59', '10', 'v10 legacy qso', 1700000000000, 1700000000000)");
        raw.execSQL("INSERT INTO cards (callsign, band, mode, date, type, power, notes, created, updated) VALUES " +
                "('BA1CARD', '40m', 'CW', " + dayMs + ", 0, '50', 'v10 legacy card', 1700000000000, 1700000000000)");
        raw.setVersion(10);
        raw.close();

        // 触发 App 正常打开数据库走 onUpgrade(10 -> 11)
        db = QslDb.get(ctx);
        SQLiteDatabase w = db.getWritableDatabase();
        assertEquals(11, w.getVersion());
        assertTrue(tableHasColumn(w, "qsos", "rig") && tableHasColumn(w, "qsos", "antenna"));
        assertTrue(tableHasColumn(w, "cards", "rig") && tableHasColumn(w, "cards", "antenna"));
        assertTrue(tableHasColumn(w, "card_qsos", "rig") && tableHasColumn(w, "card_qsos", "antenna"));

        // 老数据完好保留
        List<QsoRecord> qsos = db.allQsos();
        assertEquals(1, qsos.size());
        QsoRecord legacy = qsos.get(0);
        assertEquals("BA1V10", legacy.callsign);
        assertEquals("10", legacy.power);
        assertEquals("", legacy.rig);
        assertEquals("", legacy.antenna);
        assertEquals("v10 legacy qso", legacy.comment);

        List<QslCard> cards = db.all();
        assertEquals(1, cards.size());
        assertEquals("50", cards.get(0).power);
        assertEquals("", cards.get(0).rig);

        // 新字段 CRUD 存取更新验证
        QsoRecord q = new QsoRecord();
        q.callsign = "BG4DXC";
        q.date = dayMs;
        q.timeOn = "12:05";
        q.band = "70cm";
        q.mode = "FM";
        q.freq = "438.900";
        q.rstSent = "59";
        q.rstRcvd = "59";
        q.rig = "泉盛 UV-K6";
        q.antenna = "八木";
        q.power = "5";
        long qid = db.insertQso(q);
        assertTrue(qid > 0);
        QsoRecord got = db.getQso(qid);
        assertEquals("泉盛 UV-K6", got.rig);
        assertEquals("八木", got.antenna);
        assertEquals("5", got.power);

        got.rig = "宝锋 UV-5R";
        got.antenna = "车载双段";
        got.power = "25";
        db.updateQso(got);
        QsoRecord got2 = db.getQso(qid);
        assertEquals("宝锋 UV-5R", got2.rig);
        assertEquals("车载双段", got2.antenna);
        assertEquals("25", got2.power);

        QslCard c = new QslCard();
        c.callsign = "BG4CARD";
        c.band = "2m";
        c.mode = "FM";
        c.date = dayMs;
        c.rig = "八重洲 FT-70DR";
        c.antenna = "钻石 SG-7900";
        c.power = "20";
        long cid = db.insert(c);
        assertTrue(cid > 0);
        QslCard cg = db.get(cid);
        assertEquals("八重洲 FT-70DR", cg.rig);
        assertEquals("钻石 SG-7900", cg.antenna);
        assertEquals("20", cg.power);
    }

    // ===================== 4. 备份导出恢复往返 + 旧版备份兼容 =====================

    @Test
    public void testRound29BackupExportRestoreRoundTripAndLegacyCsvWithoutRigAntenna() throws Exception {
        long dayMs = QsoTime.currentUtcDayLocalEpoch();
        QslCard c = new QslCard();
        c.callsign = "BG4BK";
        c.band = "2m";
        c.mode = "FM";
        c.date = dayMs;
        c.timeOn = "09:30";
        c.rig = "泉盛 UV-K6";
        c.antenna = "玻璃钢";
        c.power = "5";
        long cid = db.insert(c);

        QsoRecord q = new QsoRecord();
        q.callsign = "BG4BK";
        q.date = dayMs;
        q.timeOn = "09:30";
        q.band = "2m";
        q.mode = "FM";
        q.freq = "145.000";
        q.power = "5";
        q.rig = "泉盛 UV-K6";
        q.antenna = "玻璃钢";
        q.comment = "备份测试";
        db.insertQso(q);

        File zip = new File(ctx.getCacheDir(), "round29_backup.zip");
        assertTrue(Backup.export(ctx, db, Uri.fromFile(zip)).startsWith("ok:"));
        clearDb();
        assertEquals(0, db.allQsos().size());
        String rr = Backup.restore(ctx, db, Uri.fromFile(zip));
        assertTrue(rr, rr.startsWith("ok:"));

        QslCard rc = db.get(cid);
        assertNotNull(rc);
        assertEquals("泉盛 UV-K6", rc.rig);
        assertEquals("玻璃钢", rc.antenna);
        assertEquals("5", rc.power);
        List<QsoRecord> rq = db.allQsos();
        assertEquals(1, rq.size());
        assertEquals("泉盛 UV-K6", rq.get(0).rig);
        assertEquals("玻璃钢", rq.get(0).antenna);
        assertEquals("5", rq.get(0).power);
        assertEquals("备份测试", rq.get(0).comment);

        // 构造不含 rig/antenna 列的 -28 版旧备份 ZIP，恢复时绝不能越界报错且老字段完整
        File legacyZip = new File(ctx.getCacheDir(), "round29_legacy28.zip");
        ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(legacyZip)));
        zos.putNextEntry(new ZipEntry("qsl-cards.csv"));
        String cardsCsv = "\uFEFFid,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated,sent_at,time_on,rst_sent,rst_rcvd,gridsquare,qth,my_callsign,my_grid,submode,power\r\n"
                + "501,\"OLD-CS\",来卡,\"\",\"\",\"\",2026-12-20,20m,SSB,14.27,,\"旧备注\",\"\",\"\",1700000000000,1700000000000,0,09:00,59,59,,\"武汉\",\"\",\"\",\"\",\"20\"\r\n";
        zos.write(cardsCsv.getBytes("UTF-8"));
        zos.closeEntry();

        zos.putNextEntry(new ZipEntry("extra_qsos.csv"));
        zos.write(("\uFEFFcard_id,band,mode,submode,freq,date,time_on,rst_sent,rst_rcvd,grid,power\r\n").getBytes("UTF-8"));
        zos.closeEntry();

        zos.putNextEntry(new ZipEntry("qsos.csv"));
        String qsosCsv = "\uFEFFid,callsign,date,time_on,band,mode,submode,freq,rst_sent,rst_rcvd,grid,qth,power,name,comment,my_callsign,my_grid,out_card_id,in_card_id,lotw_rcvd,created,updated\r\n"
                + "601,\"OLD-CS\",2026-12-20,09:00,20m,SSB,,14.270,59,59,,,20,,\"老版功率\",\"\",\"\",0,0,0,1700000000000,1700000000000\r\n";
        zos.write(qsosCsv.getBytes("UTF-8"));
        zos.closeEntry();
        zos.close();

        String rr2 = Backup.restore(ctx, db, Uri.fromFile(legacyZip));
        assertTrue("旧版少列备份必须正常恢复: " + rr2, rr2.startsWith("ok:"));
        List<QsoRecord> lq = db.allQsos();
        assertEquals(1, lq.size());
        assertEquals("OLD-CS", lq.get(0).callsign);
        assertEquals("20", lq.get(0).power);
        assertEquals("老版功率", lq.get(0).comment);
        assertEquals("", lq.get(0).rig);
        assertEquals("", lq.get(0).antenna);
        List<QslCard> lc = db.all();
        assertEquals(1, lc.size());
        assertEquals("20", lc.get(0).power);
        assertEquals("", lc.get(0).rig);
    }

    // ===================== 5. ADIF MY_RIG / MY_ANTENNA / TX_PWR 往返 =====================

    @Test
    public void testRound29AdifRoundTripRigAntennaPower() throws Exception {
        QsoRecord q = new QsoRecord();
        q.callsign = "BG4DXC";
        q.date = QsoTime.currentUtcDayLocalEpoch();
        q.timeOn = "13:00";
        q.band = "70cm";
        q.mode = "FM";
        q.freq = "438.900";
        q.power = "10";
        q.rig = "泉盛 UV-K6";
        q.antenna = "八木";

        Map<String, String> f = Adif.toAdifFields(q.toViewCard(), "BH6TJU", "OL23");
        assertEquals("10", f.get("TX_PWR"));
        assertEquals("泉盛 UV-K6", f.get("MY_RIG"));
        assertEquals("八木", f.get("MY_ANTENNA"));

        String adi = Adif.formatHeader() + Adif.formatRecord(f);
        Adif.ParseResult pr = Adif.parse(new ByteArrayInputStream(adi.getBytes(Charset.forName("UTF-8"))));
        assertEquals(1, pr.records.size());
        QslCard back = Adif.fromAdifFields(pr.records.get(0), "BH6TJU", "OL23", 1);
        assertNotNull(back);
        assertEquals("泉盛 UV-K6", back.rig);
        assertEquals("八木", back.antenna);
        assertEquals("10", back.power);
    }

    // ===================== 6. 通联面板主区常显、语音填入、保存与默认记忆 =====================

    @Test
    public void testRound29PanelMainRowVoiceFillAndSaveRetainsAndRemembersDefaults() throws Exception {
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            java.lang.reflect.Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            QsoLogPanel panel = (QsoLogPanel) fieldGet(act, "logPanel");
            assertNotNull(panel);

            EditText etRig = (EditText) fieldGet(panel, "etRig");
            EditText etAntenna = (EditText) fieldGet(panel, "etAntenna");
            EditText etPower = (EditText) fieldGet(panel, "etPower");
            View advBox = (View) fieldGet(panel, "advBox");
            TextView advToggle = (TextView) fieldGet(panel, "advToggleBtn");

            // 三控件必须在折叠区 advBox 之外（主表单常显可见）
            assertTrue(etRig != null && etAntenna != null && etPower != null);
            assertTrue(!isDescendantOf(etRig, advBox));
            assertTrue(!isDescendantOf(etAntenna, advBox));
            assertTrue(!isDescendantOf(etPower, advBox));
            assertTrue("设备/天线/功率所在整条父容器链必须可见（不在收起折叠区内）",
                    isVisibleChain(etRig) && isVisibleChain(etAntenna) && isVisibleChain(etPower));

            // 先清空默认草稿干扰
            etRig.setText("");
            etAntenna.setText("");
            etPower.setText("");
            advToggle.setText("详细 ▾");

            VoiceQsoResult r = new VoiceQsoResult();
            r.call = "BG4DXC";
            r.band = "70cm";
            r.freq = "438.900";
            r.mode = "FM";
            r.rstSent = "59";
            r.rstRcvd = "59";
            r.rig = "泉盛 UV-K6";
            r.antenna = "八木";
            r.power = "10W"; // 即使外部传带单位字符串也会被清洗为纯数字
            List<String> changed = panel.applyVoiceResult(r);
            assertTrue(changed.contains("设备") && changed.contains("天线") && changed.contains("功率"));
            assertEquals("泉盛 UV-K6", etRig.getText().toString());
            assertEquals("八木", etAntenna.getText().toString());
            assertEquals("10", etPower.getText().toString());
            assertFalse("三字段在主表单常显，填入时无需点亮折叠「详细」蓝点", advToggle.getText().toString().contains("•"));

            // 保存入库验证
            assertTrue("填好合法呼号后 saveQuickQso 应成功入库", panel.saveQuickQso(true));
            List<QsoRecord> all = db.allQsos();
            QsoRecord saved = null;
            for (QsoRecord q : all) {
                if ("BG4DXC".equals(q.callsign)) saved = q;
            }
            assertNotNull("数据库中必须查到刚保存的通联", saved);
            assertEquals("泉盛 UV-K6", saved.rig);
            assertEquals("八木", saved.antenna);
            assertEquals("10", saved.power);

            // 保存后三框保留不清空且同步记忆为默认
            assertEquals("连续通联保存后设备框应保留不清空", "泉盛 UV-K6", etRig.getText().toString());
            assertEquals("连续通联保存后天线框应保留不清空", "八木", etAntenna.getText().toString());
            assertEquals("连续通联保存后功率框应保留不清空", "10", etPower.getText().toString());
            assertEquals("泉盛 UV-K6", Defaults.rig(act));
            assertEquals("八木", Defaults.antenna(act));
            assertEquals("10", Defaults.power(act));

            // 模拟打开新面板（syncDefaultsFromSettings）自动带出记忆默认值
            panel.syncDefaultsFromSettings(true);
            assertEquals("泉盛 UV-K6", etRig.getText().toString());
            assertEquals("八木", etAntenna.getText().toString());
            assertEquals("10", etPower.getText().toString());

            // 列表 adapter 渲染验证（tvExtra 含设备/天线/功率）
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            ListView lv = (ListView) fieldGet(panel, "listView");
            if (lv != null && lv.getAdapter() != null && lv.getAdapter().getCount() > 0) {
                View row = lv.getAdapter().getView(0, null, lv);
                String allText = collectText(row);
                assertTrue("列表项第二行应展示设备/天线/功率，实际: " + allText,
                        allText.contains("泉盛 UV-K6") && allText.contains("八木") && allText.contains("10W"));
            }
        } finally {
            mc.pause().stop().destroy();
        }
    }

    // ===================== 7. 语音历史 JSON 兼容与去卡草稿透传 =====================

    @Test
    public void testRound29VoiceHistoryRoundTripAndEditCardDraftCarriesRigAntenna() throws Exception {
        VoiceQsoResult r = new VoiceQsoResult();
        r.call = "BG4DXC";
        r.rig = "泉盛 UV-K6";
        r.antenna = "八木";
        r.power = "10";
        VoiceQsoResult restored = VoiceQsoResult.fromJson(r.toJson());
        assertNotNull(restored);
        assertEquals("泉盛 UV-K6", restored.rig);
        assertEquals("八木", restored.antenna);
        assertEquals("10", restored.power);

        // 旧版历史记录 JSON 不含这三个键：fromJson 正常解析且默认空串
        VoiceQsoResult old = VoiceQsoResult.fromJson("{\"call\":\"BG4DXC\",\"band\":\"70cm\"}");
        assertNotNull(old);
        assertEquals("BG4DXC", old.call);
        assertEquals("", old.rig);
        assertEquals("", old.antenna);
        assertEquals("", old.power);

        VoiceQsoResult onlyRig = new VoiceQsoResult();
        onlyRig.rig = "泉盛 UV-K6";
        assertTrue("仅含设备名称也应视为包含有效非命令参数", onlyRig.hasNonCommandFields());

        // 通联「生成去卡草稿」透传到 EditCardActivity
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            QsoLogPanel panel = (QsoLogPanel) fieldGet(act, "logPanel");
            QsoRecord q = new QsoRecord();
            q.id = 88001;
            q.callsign = "BG4DXC";
            q.date = QsoTime.currentUtcDayLocalEpoch();
            q.timeOn = "10:00";
            q.band = "70cm";
            q.mode = "FM";
            q.freq = "438.900";
            q.rig = "泉盛 UV-K6";
            q.antenna = "八木";
            q.power = "10";
            panel.openOutCardDraftFor(q);

            Intent started = Shadows.shadowOf(act).getNextStartedActivity();
            assertNotNull("应启动 EditCardActivity 草稿", started);
            assertEquals("泉盛 UV-K6", started.getStringExtra(EditCardActivity.EXTRA_DRAFT_RIG));
            assertEquals("八木", started.getStringExtra(EditCardActivity.EXTRA_DRAFT_ANTENNA));
            assertEquals("10", started.getStringExtra(EditCardActivity.EXTRA_DRAFT_POWER));

            ActivityController<EditCardActivity> ec = Robolectric.buildActivity(EditCardActivity.class, started).setup();
            try {
                EditCardActivity editAct = ec.get();
                QslCard draft = (QslCard) fieldGet(editAct, "card");
                assertEquals("泉盛 UV-K6", draft.rig);
                assertEquals("八木", draft.antenna);
                assertEquals("10", draft.power);
            } finally {
                ec.pause().stop().destroy();
            }
        } finally {
            mc.pause().stop().destroy();
        }
    }

    private static boolean isDescendantOf(View child, View ancestor) {
        if (child == null || ancestor == null) return false;
        android.view.ViewParent p = child.getParent();
        while (p != null) {
            if (p == ancestor) return true;
            if (!(p instanceof View)) break;
            p = p.getParent();
        }
        return false;
    }

    private static boolean isVisibleChain(View v) {
        View cur = v;
        while (cur != null) {
            if (cur.getVisibility() != View.VISIBLE) return false;
            android.view.ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return true;
    }

    private static String collectText(View v) {
        StringBuilder sb = new StringBuilder();
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append(' ');
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) sb.append(collectText(vg.getChildAt(i)));
        }
        return sb.toString();
    }
}
