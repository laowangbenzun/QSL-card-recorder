package com.laowangbenzun.qslcard;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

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
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/** 第 30 号测试包专项：主页一言签名（默认开启、每次启动仅 GET 一次、点按本地换句不联网、隐私政策更新与 Consent.VERSION 6）。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class Round30HitokotoTest {

    private Context ctx;
    private QslDb db;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        HitokotoManager.resetForTest(ctx);
        Motion.testAnimatorScale = 0f;
        Consent.setAgreed(ctx);
        Defaults.setHitokotoEnabled(ctx, true);
        resetDbSingleton();
        db = QslDb.get(ctx);
        clearDb();
    }

    @After
    public void tearDown() throws Exception {
        HitokotoManager.resetForTest(ctx);
        Defaults.setHitokotoEnabled(ctx, true);
        Consent.setAgreed(ctx);
        Motion.testAnimatorScale = 1f;
        clearDb();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static void resetDbSingleton() throws Exception {
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        Object old = f.get(null);
        if (old != null) {
            try { ((QslDb) old).close(); } catch (Throwable ignored) { }
        }
        f.set(null, null);
    }

    private void clearDb() {
        if (db == null) return;
        db.getWritableDatabase().delete("cards", null, null);
        db.getWritableDatabase().delete("qsos", null, null);
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void invoke(Object target, String name, Class<?>[] types, Object[] args) throws Exception {
        Method m = target.getClass().getDeclaredMethod(name, types);
        m.setAccessible(true);
        m.invoke(target, args);
    }

    private static String okJson(String text, String from, String fromWhoRaw, String uuid, String type) {
        return "{\"id\":1,\"uuid\":\"" + uuid + "\",\"hitokoto\":\"" + text + "\",\"type\":\"" + type
                + "\",\"from\":\"" + from + "\",\"from_who\":" + fromWhoRaw + ",\"length\":" + text.length() + "}";
    }

    private static final class FakeTransport implements HitokotoClient.Transport {
        final AtomicInteger count = new AtomicInteger(0);
        final List<String> urls = new ArrayList<String>();
        String nextBody = okJson("悠悠天宇旷，切切故乡情。", "西江夜行", "\"张九龄\"", "uuid-100", "i");
        Exception failure;

        @Override
        public String get(String url, int connectTimeoutMs, int readTimeoutMs) throws Exception {
            count.incrementAndGet();
            urls.add(url);
            if (connectTimeoutMs > 4000 || readTimeoutMs > 5000) {
                throw new IOException("timeouts too long");
            }
            if (failure != null) throw failure;
            return nextBody;
        }
    }

    @Test
    public void testConsentVersionPrivacyTextAndDefaultSwitch() throws Exception {
        assertEquals("协议新增一言与默认开启的更新检查，必须升级同意版本号", 6, Consent.VERSION);
        ctx.getSharedPreferences("defaults", Context.MODE_PRIVATE).edit().remove("hitokoto_enabled").commit();
        assertTrue("一言签名默认应为开启", Defaults.hitokotoEnabled(ctx));
        Defaults.setHitokotoEnabled(ctx, false);
        assertFalse(Defaults.hitokotoEnabled(ctx));
        Defaults.setHitokotoEnabled(ctx, true);
        assertTrue(Defaults.hitokotoEnabled(ctx));

        Field f = AgreementActivity.class.getDeclaredField("AGREEMENT");
        f.setAccessible(true);
        String text = (String) f.get(null);
        assertTrue(text.contains("2027年1月1日"));
        assertTrue(text.contains("https://v1.hitokoto.cn"));
        assertTrue(text.contains("主页一言签名"));
        assertTrue(text.contains("每次应用启动"));
        assertTrue(text.contains("软件更新检查"));
        assertTrue(text.contains("https://api.github.com/repos/laowangbenzun/QSL-card-recorder/releases/latest"));
        assertTrue(text.contains("关闭自动检查"));
        assertTrue(text.contains("不使用上述语音功能、关闭主页一言签名且不启用软件更新检查时"));
        assertTrue("协议须明确关闭开关后不再发起一言请求", text.contains("不再发起一言网络请求"));
        assertTrue("原有 INTERNET 与麦克风最小权限说明必须保留",
                text.contains("INTERNET") && text.contains("RECORD_AUDIO") && text.contains("不保存原始音频文件"));
        assertFalse(text.contains("INTERNET 仅用于你主动发起的「AI 语音速记」云端识别/纠错及设置页的「测试连接」；不使用上述语音功能时"));
    }

    @Test
    public void testParseJsonNullAuthorErrorPayloadAndNewlineSanitize() {
        HitokotoClient.HitokotoItem a = HitokotoClient.parseJson(
                okJson("遗忘比绝望更强有力。", "西方哲学", "null", "u-1", "k"));
        assertNotNull(a);
        assertEquals("遗忘比绝望更强有力。", a.text);
        assertEquals("", a.fromWho);
        assertFalse("null 作者绝不显示字符串 null", a.sourceLabel().contains("null"));
        assertEquals("西方哲学", a.sourceLabel());
        assertEquals("https://hitokoto.cn/?uuid=u-1", a.pageUrl());

        HitokotoClient.HitokotoItem b = HitokotoClient.parseJson(
                okJson("悠悠天宇旷，\n切切故乡情。", "西江夜行", "\"张九龄\"", "u-2", "i"));
        assertNotNull(b);
        assertFalse("换行必须折叠为单行，防止副标题撑出两行", b.text.contains("\n"));
        assertTrue(b.text.contains("悠悠天宇旷"));
        assertEquals("西江夜行 · 张九龄", b.sourceLabel());

        assertNull(HitokotoClient.parseJson("{\"status\":400,\"message\":\"很抱歉，没有分类有句子符合长度区间。\",\"data\":[],\"ts\":1766387200000}"));
        assertNull(HitokotoClient.parseJson(""));
        assertNull(HitokotoClient.parseJson("not json"));
        assertNull(HitokotoClient.parseJson("{\"hitokoto\":null}"));

        String url = HitokotoClient.buildUrl();
        assertTrue(url.startsWith("https://v1.hitokoto.cn/"));
        assertTrue(url.contains("c=i") && url.contains("c=k") && url.contains("c=d"));
        assertTrue(url.contains("encode=json") && url.contains("charset=utf-8"));
        assertTrue(url.contains("min_length=4&max_length=20"));
        String edge = HitokotoClient.buildUrl(new String[]{"z", "a"}, 50, 30);
        assertTrue(edge.contains("c=a&") && !edge.contains("c=z"));
        assertTrue(edge.contains("min_length=50&max_length=51"));
    }

    @Test
    public void testDefaultTransportAgainstLocalLoopbackServer() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", new HttpHandler() {
            public void handle(HttpExchange ex) throws IOException {
                byte[] body = okJson("明月出天山，苍茫云海间。", "关山月", "\"李白\"", "u-local", "i")
                        .getBytes(Charset.forName("UTF-8"));
                ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
                ex.sendResponseHeaders(200, body.length);
                OutputStream os = ex.getResponseBody();
                os.write(body);
                os.close();
            }
        });
        server.createContext("/bad", new HttpHandler() {
            public void handle(HttpExchange ex) throws IOException {
                byte[] body = "{\"status\":400,\"message\":\"bad param\"}".getBytes(Charset.forName("UTF-8"));
                ex.sendResponseHeaders(400, body.length);
                OutputStream os = ex.getResponseBody();
                os.write(body);
                os.close();
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            HitokotoClient.Transport tr = new HitokotoClient.DefaultTransport();
            String body = tr.get("http://127.0.0.1:" + port + "/ok", 2000, 2000);
            HitokotoClient.HitokotoItem item = HitokotoClient.parseJson(body);
            assertNotNull(item);
            assertEquals("明月出天山，苍茫云海间。", item.text);
            assertEquals("关山月 · 李白", item.sourceLabel());

            boolean threw = false;
            try {
                tr.get("http://127.0.0.1:" + port + "/bad", 2000, 2000);
            } catch (HitokotoClient.HttpException e) {
                threw = true;
                assertEquals(400, e.statusCode);
            }
            assertTrue("HTTP 400 必须抛 HttpException", threw);
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testStartupFetchOnlyOnceAcrossRecreateAndClickNeverFetchesAgain() throws Exception {
        final FakeTransport ft = new FakeTransport();
        HitokotoManager.setTransportForTest(ft);

        HitokotoClient.HitokotoItem first = HitokotoManager.performStartupFetchIfNeeded(ctx);
        assertNotNull(first);
        assertEquals("悠悠天宇旷，切切故乡情。", first.text);
        assertEquals(1, ft.count.get());

        HitokotoManager.performStartupFetchIfNeeded(ctx);
        assertEquals(1, ft.count.get());
        HitokotoManager.onAppMainActivityStart(ctx);

        ActivityController<MainActivity> mc1 = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act1 = mc1.get();
        TextView sub1 = (TextView) field(act1, "subTitle");
        assertEquals("悠悠天宇旷，切切故乡情。", sub1.getText().toString());

        ActivityController<MainActivity> mc2 = mc1.recreate();
        MainActivity act2 = mc2.get();
        TextView sub2 = (TextView) field(act2, "subTitle");
        assertEquals("重建后仍显示同一句，不闪回固定文案也不重新联网", "悠悠天宇旷，切切故乡情。", sub2.getText().toString());
        assertEquals("整个进程生命周期只 GET 一次", 1, ft.count.get());

        sub2.performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        String afterClick = sub2.getText().toString();
        assertTrue("点按后应切换为内置本地寄语", afterClick.length() > 0 && !"悠悠天宇旷，切切故乡情。".equals(afterClick));
        assertEquals("点按换句绝不发起网络请求", 1, ft.count.get());

        mc2.pause().stop().destroy();
    }

    @Test
    public void testNoNetworkBeforeConsentAndWhenDisabled() throws Exception {
        final FakeTransport ft = new FakeTransport();
        HitokotoManager.setTransportForTest(ft);

        Defaults.setHitokotoEnabled(ctx, false);
        assertNull(HitokotoManager.performStartupFetchIfNeeded(ctx));
        ActivityController<MainActivity> offMc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity offAct = offMc.get();
        TextView offSub = (TextView) field(offAct, "subTitle");
        assertEquals("关闭一言开关时副标题保持原产品文案", "记录每一次空中相遇", offSub.getText().toString());
        assertEquals(0, ft.count.get());
        invoke(offAct, "selectPage", new Class<?>[]{int.class, boolean.class}, new Object[]{2, false});
        assertEquals("每一次通联都有据可循", offSub.getText().toString());
        invoke(offAct, "selectPage", new Class<?>[]{int.class, boolean.class}, new Object[]{3, false});
        assertEquals("备份数据与个性偏好", offSub.getText().toString());
        offMc.pause().stop().destroy();

        Defaults.setHitokotoEnabled(ctx, true);
        Consent.revoke(ctx);
        assertFalse(Consent.hasAgreed(ctx));
        ActivityController<MainActivity> unMc = Robolectric.buildActivity(MainActivity.class).create().start();
        MainActivity unAct = unMc.get();
        assertNull("未同意协议时主页副标题未初始化（直接跳转协议页）", field(unAct, "subTitle"));
        HitokotoManager.onAppMainActivityStart(unAct);
        unMc.pause().stop().destroy();
        assertEquals("未同意协议绝不联网拉取一言", 0, ft.count.get());

        Consent.setAgreed(ctx);
        ActivityController<MainActivity> okMc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity okAct = okMc.get();
        for (int i = 0; i < 50; i++) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            TextView s = (TextView) field(okAct, "subTitle");
            if ("悠悠天宇旷，切切故乡情。".contentEquals(s.getText())) break;
            Thread.sleep(20);
        }
        TextView okSub = (TextView) field(okAct, "subTitle");
        assertEquals("同意后启动主页应显示拉到的一言", "悠悠天宇旷，切切故乡情。", okSub.getText().toString());
        assertEquals(1, ft.count.get());

        Defaults.setHitokotoEnabled(ctx, false);
        invoke(okAct, "updateSubTitleForPage", new Class<?>[]{int.class, boolean.class}, new Object[]{0, false});
        assertEquals("记录每一次空中相遇", okSub.getText().toString());
        okMc.pause().stop().destroy();
    }

    @Test
    public void testLongPressShowsSourceAndNullSafeAndLocalCacheFallback() throws Exception {
        final FakeTransport ft = new FakeTransport();
        ft.nextBody = okJson("遗忘比绝望更强有力。", "西方哲学", "null", "u-null", "k");
        HitokotoManager.setTransportForTest(ft);
        HitokotoManager.performStartupFetchIfNeeded(ctx);

        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        TextView sub = (TextView) field(act, "subTitle");
        assertEquals("遗忘比绝望更强有力。", sub.getText().toString());

        sub.performLongClick();
        AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("长按副标题应弹出出处详情弹窗", dlg);
        String msg = dialogText(dlg);
        assertTrue(msg.contains("遗忘比绝望更强有力。"));
        assertTrue(msg.contains("西方哲学"));
        assertTrue(msg.contains("哲学"));
        assertFalse("弹窗中绝不出现 null 字样", msg.contains("null"));
        assertNotNull("网络一言句必须有「查看原句」按钮", dlg.getButton(AlertDialog.BUTTON_POSITIVE));
        dlg.dismiss();

        sub.performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        sub.performLongClick();
        AlertDialog dlg2 = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dlg2);
        assertTrue(dialogText(dlg2).contains("未发起网络请求"));
        android.widget.Button posBtn = dlg2.getButton(AlertDialog.BUTTON_POSITIVE);
        assertTrue("本地寄语弹窗不应展示「查看原句」外链按钮", posBtn == null || posBtn.getVisibility() != View.VISIBLE);
        dlg2.dismiss();
        assertEquals("长按与本地换句全过程只发过启动那一次 GET", 1, ft.count.get());
        mc.pause().stop().destroy();
    }

    @Test
    public void testOfflineFailureFallsBackLocallyAndColdStartUsesDiskCache() throws Exception {
        FakeTransport fail = new FakeTransport();
        fail.failure = new java.net.SocketTimeoutException("mock timeout");
        HitokotoManager.setTransportForTest(fail);
        HitokotoClient.HitokotoItem fb = HitokotoManager.performStartupFetchIfNeeded(ctx);
        assertNotNull(fb);
        assertTrue(fb.localFallback);
        assertTrue("本地兜底句长度必须精简适合副标题", fb.text.length() <= 22);
        assertTrue(fb.pageUrl().length() == 0);
        assertEquals(1, fail.count.get());

        HitokotoManager.resetForTest(ctx);
        FakeTransport ok = new FakeTransport();
        ok.nextBody = okJson("青山一道同云雨，明月何曾是两乡", "送柴侍御", "\"王昌龄\"", "u-cache", "i");
        HitokotoManager.setTransportForTest(ok);
        HitokotoManager.performStartupFetchIfNeeded(ctx);
        assertNotNull(HitokotoManager.currentItem(ctx));

        HitokotoManager.resetMemoryForTest();
        assertEquals("新进程刚启动瞬间可先从磁盘缓存恢复上次的一言", "青山一道同云雨，明月何曾是两乡",
                HitokotoManager.currentItem(ctx).text);
        FakeTransport fail2 = new FakeTransport();
        fail2.failure = new IOException("offline");
        HitokotoManager.setTransportForTest(fail2);
        HitokotoClient.HitokotoItem r = HitokotoManager.performStartupFetchIfNeeded(ctx);
        assertEquals("启动拉取失败时保留上次缓存句展示", "青山一道同云雨，明月何曾是两乡", r.text);
    }

    @Test
    public void testSettingsPanelToggleReflectsDefaultOnAndUpdatesPrefs() throws Exception {
        ActivityController<android.app.Activity> ac = Robolectric.buildActivity(android.app.Activity.class).setup();
        SettingsPanel panel = new SettingsPanel(ac.get(), new Palette(ac.get()));
        assertTrue("初始默认开启写入 prefs", Defaults.hitokotoEnabled(ctx));

        View toggleTrack = findToggleTrackForLabel(panel, "主页一言签名");
        assertNotNull("设置页「启动与输入」中必须存在主页一言签名开关", toggleTrack);
        toggleTrack.performClick();
        assertFalse("点击开关后应立即关闭并持久化", Defaults.hitokotoEnabled(ctx));
        toggleTrack.performClick();
        assertTrue("再次点击恢复开启", Defaults.hitokotoEnabled(ctx));
        ac.pause().stop().destroy();
    }

    @Test
    public void testStartupInputHintCollapsesIntoInfoDialog() throws Exception {
        ActivityController<android.app.Activity> ac = Robolectric.buildActivity(android.app.Activity.class).setup();
        SettingsPanel panel = new SettingsPanel(ac.get(), new Palette(ac.get()));
        assertFalse("两段长说明不应再直接铺在设置页",
                hasTextContaining(panel, "默认开启：每次应用启动向公益接口一言"));
        View icon = findByContentDescription(panel, "启动与输入说明");
        assertNotNull("主页一言签名开关旁必须有感叹号说明入口", icon);
        View toggle = findToggleTrackForLabel(panel, "主页一言签名");
        assertNotNull(toggle);
        assertSame("感叹号应与开关位于同一设置行", toggle.getParent(), icon.getParent());
        assertTrue("感叹号应可点击", icon.performClick());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dlg);
        assertTrue(dlg.isShowing());
        String text = dialogText(dlg);
        assertTrue("说明弹窗应保留主页一言完整说明",
                text.contains("「主页一言签名」默认开启：每次应用启动向公益接口一言"));
        assertTrue("说明弹窗应保留呼号输入键盘说明",
                text.contains("内嵌呼号键盘在呼号框聚焦时自动弹出"));
        ac.pause().stop().destroy();
    }

    private static String dialogText(AlertDialog dlg) {
        if (dlg == null || dlg.getWindow() == null) return "";
        StringBuilder sb = new StringBuilder();
        collectTexts(dlg.getWindow().getDecorView(), sb);
        return sb.toString();
    }

    private static void collectTexts(View v, StringBuilder sb) {
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectTexts(g.getChildAt(i), sb);
        }
    }

    private static View findToggleTrackForLabel(View root, String label) {
        if (!(root instanceof android.view.ViewGroup)) return null;
        android.view.ViewGroup vg = (android.view.ViewGroup) root;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child instanceof android.view.ViewGroup) {
                android.view.ViewGroup row = (android.view.ViewGroup) child;
                boolean labelHit = false;
                for (int j = 0; j < row.getChildCount(); j++) {
                    View sub = row.getChildAt(j);
                    if (sub instanceof TextView && label.contentEquals(((TextView) sub).getText())) labelHit = true;
                }
                if (labelHit) {
                    for (int j = 0; j < row.getChildCount(); j++) {
                        View sub = row.getChildAt(j);
                        if (!(sub instanceof TextView) && sub.isClickable()) return sub;
                    }
                }
                View deep = findToggleTrackForLabel(child, label);
                if (deep != null) return deep;
            }
        }
        return null;
    }

    private static boolean hasTextContaining(View root, String needle) {
        if (root instanceof TextView && ((TextView) root).getText().toString().contains(needle)) return true;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (hasTextContaining(vg.getChildAt(i), needle)) return true;
            }
        }
        return false;
    }

    private static View findByContentDescription(View root, String desc) {
        if (root == null) return null;
        CharSequence cd = root.getContentDescription();
        if (cd != null && desc.contentEquals(cd)) return root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findByContentDescription(vg.getChildAt(i), desc);
                if (found != null) return found;
            }
        }
        return null;
    }
}
