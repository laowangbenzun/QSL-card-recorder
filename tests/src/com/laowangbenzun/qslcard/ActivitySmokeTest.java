package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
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
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class ActivitySmokeTest {

    private Context ctx;
    private QslDb db;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        Consent.setAgreed(ctx);
        ThemeMode.set(ctx, ThemeMode.SYSTEM);
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        if (f.get(null) != null) ((QslDb) f.get(null)).close();
        f.set(null, null);
        db = QslDb.get(ctx);
        db.getWritableDatabase().delete("cards", null, null);
        File dir = new File(ctx.getFilesDir(), "cards");
        File[] fs = dir.listFiles();
        if (fs != null) for (File file : fs) file.delete();
    }

    private static View findByText(View root, String text) {
        if (root instanceof TextView && text.contentEquals(((TextView) root).getText())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                View v = findByText(g.getChildAt(i), text);
                if (v != null) return v;
            }
        }
        return null;
    }

    private static void setField(Activity a, String name, String value) throws Exception {
        Field f = a.getClass().getDeclaredField(name);
        f.setAccessible(true);
        ((EditText) f.get(a)).setText(value);
    }

    @Test
    public void testMainActivityStartsNormally() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        assertFalse(c.get().isFinishing());
        c.pause().stop().destroy();
    }

    @Test
    public void testSaveNewIncomingViaUiLinksOutgoing() throws Exception {
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();

        setField(act, "etCallsign", "bg1test");
        setField(act, "etBand", "20m");
        setField(act, "etFreq", "14.270");
        View saveBtn = findByText(act.getWindow().getDecorView(), "保存");
        assertNotNull(saveBtn);
        saveBtn.performClick();
        assertTrue(act.isFinishing());
        c.pause().stop().destroy();

        List<QslCard> all = db.all();
        assertEquals(2, all.size()); // 1 来卡 + 自动联动 1 张去卡
        boolean foundIn = false, foundOut = false;
        for (QslCard k : all) {
            if (k.type == 0 && "BG1TEST".equals(k.callsign)) foundIn = true;
            if (k.type == 1 && "BG1TEST".equals(k.callsign) && !k.sent && !k.done) foundOut = true;
        }
        assertTrue(foundIn);
        assertTrue("新建来卡应自动在去卡生成待寄出记录", foundOut);
    }

    @Test
    public void testUnsavedImportedPhotoIsCleanedOnExit() throws Exception {
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();

        new File(ctx.getFilesDir(), "cards").mkdirs();
        File orphan = new File(new File(ctx.getFilesDir(), "cards"), "orphan-session.jpg");
        FileOutputStream fos = new FileOutputStream(orphan);
        fos.write(1);
        fos.close();

        Field sf = EditCardActivity.class.getDeclaredField("sessionImports");
        sf.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<String> imports = (List<String>) sf.get(c.get());
        imports.add(orphan.getAbsolutePath());

        // 不点保存，直接退出页面
        c.pause().stop().destroy();
        assertFalse("未保存退出的临时照片应在退出时被清理", orphan.exists());
        assertEquals(0, db.all().size());
    }

    @Test
    public void testSavedImportedPhotoSurvivesOnDestroy() throws Exception {
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();

        new File(ctx.getFilesDir(), "cards").mkdirs();
        File photo = new File(new File(ctx.getFilesDir(), "cards"), "saved-session.jpg");
        FileOutputStream fos = new FileOutputStream(photo);
        fos.write(2);
        fos.close();

        Field sf = EditCardActivity.class.getDeclaredField("sessionImports");
        sf.setAccessible(true);
        ((List<String>) sf.get(act)).add(photo.getAbsolutePath());
        Field cf = EditCardActivity.class.getDeclaredField("card");
        cf.setAccessible(true);
        ((QslCard) cf.get(act)).frontPath = photo.getAbsolutePath();

        setField(act, "etCallsign", "BA1PH");
        findByText(act.getWindow().getDecorView(), "保存").performClick();
        c.pause().stop().destroy();

        assertTrue("已保存并被数据库引用的照片不能被 onDestroy 清理", photo.exists());
    }

    @Test
    public void testCreatingAnotherOutgoingWithSameCallsignDoesNotOverwriteExisting() throws Exception {
        QslCard o = new QslCard();
        o.type = 1;
        o.callsign = "BH6MULTI";
        o.band = "20m";
        o.sent = true;
        o.done = false;
        long past = System.currentTimeMillis() - 20L * 86400_000L;
        o.sentAt = past;
        long origId = db.insert(o);
        long storedSentAt = db.get(origId).sentAt;

        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();
        setField(act, "etCallsign", "bh6multi");
        setField(act, "etBand", "40m");
        setField(act, "etFreq", "7.030");
        findByText(act.getWindow().getDecorView(), "保存").performClick();
        c.pause().stop().destroy();

        assertEquals("同呼号再次新建去卡必须新增独立记录，不得覆盖旧卡", 2, db.all().size());
        QslCard orig = db.get(origId);
        assertEquals("20m", orig.band);
        assertEquals(storedSentAt, orig.sentAt);
    }

    @Test
    public void testMainActivityDoesNotAutoMergeSameCallsign() throws Exception {
        for (int d = 0; d < 2; d++) {
            QslCard o = new QslCard();
            o.type = 1;
            o.callsign = "BH6KEEP2";
            o.band = "20m";
            o.sent = true;
            o.date = 1767225600000L + d * 86400000L;
            db.insert(o);
        }
        assertEquals(2, db.all().size());
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        assertEquals("启动主界面绝不能自动合并同呼号去卡", 2, db.all().size());
        c.pause().stop().destroy();
    }

    private static void setCardField(Activity a, String name, Object value) throws Exception {
        Field f = a.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(a, value);
    }

    @Test
    public void testUiSavesNewQsoFieldsAndAutoBandFromFreq() throws Exception {
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();

        setField(act, "etCallsign", "bg2qso");
        setField(act, "etBand", "40m");      // 故意先填错波段，靠频率 14.074 自动纠正为 20m
        setField(act, "etFreq", "14.074");
        setField(act, "etRstSent", "599");
        setField(act, "etRstRcvd", "-12");
        setField(act, "etGrid", "ol23ab");
        setField(act, "etQth", "上海");
        setField(act, "etSubmode", "usb");
        setField(act, "etPower", "100");
        setCardField(act, "card", cardWithTime(act, "08:30"));

        findByText(act.getWindow().getDecorView(), "保存").performClick();
        assertTrue(act.isFinishing());
        c.pause().stop().destroy();

        QslCard savedIn = null, savedOut = null;
        for (QslCard k : db.all()) {
            if (k.type == 0) savedIn = k; else savedOut = k;
        }
        assertNotNull(savedIn);
        assertEquals("BG2QSO", savedIn.callsign);
        assertEquals("频率 14.074 应自动把波段纠正为 20m", "20m", savedIn.band);
        assertEquals("08:30", savedIn.timeOn);
        assertEquals("599", savedIn.rstSent);
        assertEquals("-12", savedIn.rstRcvd);
        assertEquals("网格应规范化为大写", "OL23AB", savedIn.gridsquare);
        assertEquals("上海", savedIn.qth);
        assertEquals("USB", savedIn.submode);
        assertEquals("100", savedIn.power);
        assertNotNull("来卡联动去卡仍应正常生成", savedOut);
        assertEquals("自动去卡应继承本次通联 UTC 时间", "08:30", savedOut.timeOn);
        assertEquals("OL23AB", savedOut.gridsquare);
    }

    private QslCard cardWithTime(EditCardActivity act, String hhmm) throws Exception {
        Field cf = EditCardActivity.class.getDeclaredField("card");
        cf.setAccessible(true);
        QslCard card = (QslCard) cf.get(act);
        card.timeOn = hhmm;
        return card;
    }

    private static long localDay(String ymd) throws Exception {
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        df.setLenient(false);
        return df.parse(ymd).getTime();
    }

    @Test
    public void testSettingsPanelHasAdifEntriesAndPreviewDialog() throws Exception {
        Intent i = new Intent(ctx, MainActivity.class);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i).setup();
        MainActivity act = c.get();
        Field pf = MainActivity.class.getDeclaredField("panel");
        pf.setAccessible(true);
        Object panelObj = pf.get(act);
        SettingsPanel panel = (SettingsPanel) panelObj;
        View root = panel;
        assertNotNull(findByText(root, "导出 ADIF（.adi 通联日志）"));
        assertNotNull(findByText(root, "导入 ADIF（.adi 通联日志）"));

        AdifIO.ImportPreview preview = new AdifIO.ImportPreview();
        java.util.Map<String, String> m = new java.util.HashMap<>();
        m.put("CALL", "JA1XYZ"); m.put("QSO_DATE", "20251205");
        preview.records.add(m);
        preview.candidateCount = 1;
        panel.showImportAdifOptions(preview);
        c.pause().stop().destroy();
    }

    @Test
    public void testAboutActivityShowsTestBuildChangelog() throws Exception {
        ActivityController<AboutActivity> c = Robolectric.buildActivity(AboutActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        assertTrue("关于页第一条日志标题不能为空",
                Changelog.ALL[0].version != null && !Changelog.ALL[0].version.isEmpty());
        assertNotNull("关于页更新日志第一条必须可见（支持测试版日志置顶展示）",
                findByText(root, Changelog.ALL[0].version));
        assertNotNull("已发布的 2.0 正式版日志仍需保留在下方",
                findByText(root, "2.0"));
        assertNotNull("历史正式版 1.0.1 日志仍需保留", findByText(root, "1.0.1"));
        assertNotNull("关于页必须有 2.4 新特性一览入口按钮", findByText(root, "2.4 新特性一览"));
        assertNotNull("关于页底部灰色构建字已更新",
                findByText(root, "使用 DeepSeek V4.1 Flash / Kimi K3.2 Flash 构建"));
        c.pause().stop().destroy();
    }

    @Test
    public void testCardDetailRendersNewQsoFields() throws Exception {
        QslCard k = new QslCard();
        k.type = 0; k.callsign = "BA1VIEW"; k.band = "20m"; k.mode = "SSB"; k.submode = "USB";
        k.freq = "14.270"; k.timeOn = "08:30"; k.gridsquare = "OL23AB"; k.qth = "武汉";
        k.rstSent = "59"; k.rstRcvd = "58";
        k.date = System.currentTimeMillis();
        long id = db.insert(k);

        Intent i = new Intent(ctx, CardDetailActivity.class);
        i.putExtra(CardDetailActivity.EXTRA_ID, id);
        ActivityController<CardDetailActivity> c = Robolectric.buildActivity(CardDetailActivity.class, i).setup();
        View root = c.get().getWindow().getDecorView();
        assertNotNull(findByText(root, "08:30 UTC"));
        assertNotNull(findByText(root, "OL23AB"));
        assertNotNull(findByText(root, "SSB (USB)"));
        assertNotNull(findByText(root, "发出 59 / 收到 58"));
        c.pause().stop().destroy();
    }

    private QslCard insertOutgoing(String call, String ymd, String timeOn, boolean sent, boolean done, long sentAt) {
        QslCard o = new QslCard();
        o.type = 1; o.callsign = call; o.band = "20m"; o.mode = "SSB"; o.freq = "14.200";
        o.date = 0;
        try { o.date = localDay(ymd); } catch (Exception e) { throw new RuntimeException(e); }
        o.timeOn = timeOn; o.sent = sent; o.done = done; o.sentAt = sentAt;
        long id = db.insert(o);
        return db.get(id);
    }

    @Test
    public void testIncomingMarksOnlyMatchingQsoDoneAndKeepsSentAt() throws Exception {
        long pastA = System.currentTimeMillis() - 25L * 86400_000L;
        long pastB = System.currentTimeMillis() - 10L * 86400_000L;
        QslCard outA = insertOutgoing("BA7XX", "2025-12-01", "08:00", true, false, pastA);
        QslCard outB = insertOutgoing("BA7XX", "2025-12-05", "09:00", true, false, pastB);
        long sentAStored = db.get(outA.id).sentAt;
        long sentBStored = db.get(outB.id).sentAt;

        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();
        setField(act, "etCallsign", "BA7XX");
        setField(act, "etBand", "20m");
        setField(act, "etFreq", "14.200");
        Field cf = EditCardActivity.class.getDeclaredField("card");
        cf.setAccessible(true);
        QslCard card = (QslCard) cf.get(act);
        card.date = localDay("2025-12-05");
        card.timeOn = "09:05"; // 与 outB 差 5 分钟

        findByText(act.getWindow().getDecorView(), "保存").performClick();
        c.pause().stop().destroy();

        assertEquals("不应为已有对应去卡的通联重复建去卡（去卡数仍为 2）", 2, db.count("", 1, null, null, null, -1));
        assertTrue("同一次通联的去卡 outB 应标为已回卡", db.get(outB.id).done);
        assertEquals("outB 原寄出时间不能被覆盖", sentBStored, db.get(outB.id).sentAt);
        assertFalse("12-01 的另一条同呼号去卡绝不能被误标已回卡", db.get(outA.id).done);
        assertEquals(sentAStored, db.get(outA.id).sentAt);
    }

    @Test
    public void testIncomingForNewQsoDoesNotMarkOldPendingOutgoingDone() throws Exception {
        QslCard oldOut = insertOutgoing("BA7YY", "2025-12-01", "08:00", false, false, 0);
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();
        setField(act, "etCallsign", "BA7YY");
        setField(act, "etBand", "20m");
        setField(act, "etFreq", "14.200");
        Field cf = EditCardActivity.class.getDeclaredField("card");
        cf.setAccessible(true);
        QslCard card = (QslCard) cf.get(act);
        card.date = localDay("2025-12-05");
        card.timeOn = "10:00";

        findByText(act.getWindow().getDecorView(), "保存").performClick();
        c.pause().stop().destroy();

        assertEquals("不同日期的通联应各自拥有独立去卡（去卡共 2 条）", 2, db.count("", 1, null, null, null, -1));
        assertFalse("旧日期待寄出去卡不能被新来卡误标已回卡", db.get(oldOut.id).done);
        boolean hasNewPending = false;
        for (QslCard k : db.all()) {
            if (k.type == 1 && !k.done && k.date == localDay("2025-12-05")) hasNewPending = true;
        }
        assertTrue("应为 12-05 这次新通联生成待寄出去卡", hasNewPending);
    }
}
