package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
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
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/**
 * 第 33 号测试包专项：软件更新检查。
 * 覆盖 GitHub 正式版解析与版本比较、同意/开关/24 小时节流、设置页开关、
 * 更新弹窗与链接安全，以及主界面启动后的自动检查。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class Round33UpdateTest {

    private static final String RELEASE_JSON = "{"
            + "\"tag_name\":\"v2.4\","
            + "\"name\":\"QSL 卡片记录 2.4\","
            + "\"draft\":false,"
            + "\"prerelease\":false,"
            + "\"body\":\"2.4 更新内容：\\n- 语音听写功率识别改进\\n- 新增更新检查\","
            + "\"html_url\":\"https://github.com/laowangbenzun/QSL-card-recorder/releases/tag/v2.4\","
            + "\"assets\":["
            + "{\"name\":\"QSL-Card-Recorder-2.4.apk\",\"browser_download_url\":\"https://github.com/laowangbenzun/QSL-card-recorder/releases/download/v2.4/QSL-Card-Recorder-2.4.apk\"},"
            + "{\"name\":\"checksums.txt\",\"browser_download_url\":\"https://example.com/checksums.txt\"}"
            + "]}";

    private Context ctx;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        UpdateManager.resetForTest();
        Consent.setAgreed(ctx);
        Defaults.setAutoUpdateCheckEnabled(ctx, true);
        Defaults.setLastUpdateCheckMs(ctx, 0L);
        Defaults.setHitokotoEnabled(ctx, false);
    }

    @After
    public void tearDown() {
        UpdateManager.resetForTest();
        Consent.setAgreed(ctx);
        Defaults.setAutoUpdateCheckEnabled(ctx, true);
        Defaults.setLastUpdateCheckMs(ctx, 0L);
        Defaults.setHitokotoEnabled(ctx, true);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void testUpdateClientParsesReleaseAndComparesVersions() {
        UpdateClient.Release r = UpdateClient.parseLatestRelease(RELEASE_JSON);
        assertNotNull("合法正式版 JSON 应能解析", r);
        assertEquals("2.4", r.version);
        assertEquals("v2.4", r.tagName);
        assertEquals("QSL 卡片记录 2.4", r.title);
        assertTrue(r.notes.contains("语音听写功率识别改进"));
        assertEquals("https://github.com/laowangbenzun/QSL-card-recorder/releases/tag/v2.4",
                r.pageUrl);
        assertEquals("QSL-Card-Recorder-2.4.apk", r.apkName);
        assertTrue(r.apkUrl.endsWith("/QSL-Card-Recorder-2.4.apk"));
        assertTrue("API 地址必须指向本仓库的 latest release",
                UpdateClient.API_URL.contains("/laowangbenzun/QSL-card-recorder/releases/latest"));

        assertNull("草稿版本不应提示更新",
                UpdateClient.parseLatestRelease(RELEASE_JSON.replace("\"draft\":false", "\"draft\":true")));
        assertNull("预发布版本不应提示更新",
                UpdateClient.parseLatestRelease(RELEASE_JSON.replace("\"prerelease\":false", "\"prerelease\":true")));
        assertNull(UpdateClient.parseLatestRelease("{}"));
        assertNull(UpdateClient.parseLatestRelease("not-json"));

        assertTrue(UpdateClient.isNewer("2.3", "2.4"));
        assertTrue(UpdateClient.isNewer("2.3.9", "2.4.0"));
        assertTrue(UpdateClient.isNewer("2.3", "v2.3.1"));
        assertFalse(UpdateClient.isNewer("2.4", "2.4"));
        assertFalse(UpdateClient.isNewer("2.4", "2.4.0"));
        assertFalse(UpdateClient.isNewer("2.4.0", "2.4"));
        assertFalse(UpdateClient.isNewer("2.4", "2.3.9"));
        assertFalse("无法解析的当前版本不提示更新", UpdateClient.isNewer("", "2.4"));
        assertEquals("2.4", UpdateClient.normalizeVersion("v2.4"));
    }

    @Test
    public void testConsentSettingDailyThrottleAndManualCheck() {
        FakeTransport ft = new FakeTransport();
        long t0 = 1_000_000_000_000L;

        UpdateManager.Result first =
                UpdateManager.performAutoCheckIfDue(ctx, t0, "2.3", ft);
        assertEquals(UpdateManager.Status.UPDATE_AVAILABLE, first.status);
        assertTrue(first.hasUpdate());
        assertNotNull(first.release);
        assertEquals("2.4", first.release.version);
        assertEquals("成功检查后应记录本次时间", t0, Defaults.lastUpdateCheckMs(ctx));
        assertEquals(1, ft.calls);
        assertEquals(UpdateClient.API_URL, ft.lastUrl);
        assertEquals(UpdateClient.CONNECT_TIMEOUT_MS, ft.lastConnectTimeout);
        assertEquals(UpdateClient.READ_TIMEOUT_MS, ft.lastReadTimeout);

        UpdateManager.Result throttled = UpdateManager.performAutoCheckIfDue(
                ctx, t0 + UpdateManager.AUTO_CHECK_INTERVAL_MS - 1, "2.3", ft);
        assertEquals("不到 24 小时不重复自动检查", UpdateManager.Status.SKIPPED, throttled.status);
        assertEquals(1, ft.calls);

        UpdateManager.Result dueAgain = UpdateManager.performAutoCheckIfDue(
                ctx, t0 + UpdateManager.AUTO_CHECK_INTERVAL_MS, "2.3", ft);
        assertEquals("满 24 小时应再次检查", UpdateManager.Status.UPDATE_AVAILABLE, dueAgain.status);
        assertEquals(2, ft.calls);

        Defaults.setAutoUpdateCheckEnabled(ctx, false);
        UpdateManager.Result disabled = UpdateManager.performAutoCheckIfDue(
                ctx, t0 + 2 * UpdateManager.AUTO_CHECK_INTERVAL_MS, "2.3", ft);
        assertEquals("关闭自动检查后不再联网", UpdateManager.Status.SKIPPED, disabled.status);
        assertEquals(2, ft.calls);

        UpdateManager.Result manual = UpdateManager.performCheck(ctx, "2.3", ft);
        assertEquals("关闭自动开关后仍可手动检查", UpdateManager.Status.UPDATE_AVAILABLE, manual.status);
        assertEquals(3, ft.calls);

        UpdateManager.Result same = UpdateManager.performCheck(ctx, "2.4", ft);
        assertEquals("当前版本已是最新时不提示更新", UpdateManager.Status.UP_TO_DATE, same.status);
        assertFalse(same.hasUpdate());
        assertEquals(4, ft.calls);

        Consent.revoke(ctx);
        assertEquals("未同意协议时自动检查静默跳过", UpdateManager.Status.SKIPPED,
                UpdateManager.performAutoCheckIfDue(
                        ctx, t0 + 3 * UpdateManager.AUTO_CHECK_INTERVAL_MS, "2.3", ft).status);
        assertEquals("未同意协议时手动检查也不联网", UpdateManager.Status.SKIPPED,
                UpdateManager.performCheck(ctx, "2.3", ft).status);
        assertEquals(4, ft.calls);

        Consent.setAgreed(ctx);
        Defaults.setAutoUpdateCheckEnabled(ctx, true);
        Defaults.setLastUpdateCheckMs(ctx, 0L);
        assertEquals("无网络传输环境时自动检查静默跳过", UpdateManager.Status.SKIPPED,
                UpdateManager.performAutoCheckIfDue(ctx, t0, "2.3", null).status);
        UpdateManager.Result noTransport = UpdateManager.performCheck(ctx, "2.3", null);
        assertEquals("手动检查在无网络环境要给出错误", UpdateManager.Status.ERROR, noTransport.status);

        FakeTransport offline = new FakeTransport();
        offline.failure = new IOException("offline");
        UpdateManager.Result error = UpdateManager.performCheck(ctx, "2.3", offline);
        assertEquals(UpdateManager.Status.ERROR, error.status);
        assertTrue(error.message.contains("检查更新失败"));

        FakeTransport rateLimited = new FakeTransport();
        rateLimited.failure = new UpdateClient.HttpException(403, "rate limited");
        UpdateManager.Result limited = UpdateManager.performCheck(ctx, "2.3", rateLimited);
        assertEquals(UpdateManager.Status.ERROR, limited.status);
        assertTrue(limited.message.contains("频繁"));
    }

    @Test
    public void testSettingsPanelUpdateToggleDefaultsOnAndPersists() {
        ctx.getSharedPreferences("defaults", Context.MODE_PRIVATE)
                .edit().remove("auto_update_check").commit();
        assertTrue("自动检查更新默认应开启", Defaults.autoUpdateCheckEnabled(ctx));

        ActivityController<Activity> ac = Robolectric.buildActivity(Activity.class).setup();
        SettingsPanel panel = new SettingsPanel(ac.get(), new Palette(ac.get()));
        String texts = collectTexts(panel);
        assertTrue("设置页应有软件更新分区", texts.contains("软件更新"));
        assertTrue("设置页应有手动检查入口", texts.contains("检查软件更新"));
        assertTrue("设置页应说明默认开启且每天最多一次",
                texts.contains("默认开启，每天最多检查一次"));

        View toggle = findToggleTrackForLabel(panel, "自动检查更新");
        assertNotNull("设置页必须存在自动检查更新开关", toggle);
        assertTrue("初始显示默认开启", Defaults.autoUpdateCheckEnabled(ctx));
        toggle.performClick();
        assertFalse("关闭开关应持久化", Defaults.autoUpdateCheckEnabled(ctx));
        toggle.performClick();
        assertTrue("重新开启应持久化", Defaults.autoUpdateCheckEnabled(ctx));
        ac.pause().stop().destroy();
    }

    @Test
    public void testUpdateDialogShowsReleaseAndOnlyOpensHttpLinks() {
        ActivityController<Activity> ac = Robolectric.buildActivity(Activity.class).setup();
        UpdateManager.setCurrentVersionForTest("2.3");
        UpdateClient.Release r = UpdateClient.parseLatestRelease(RELEASE_JSON);
        UpdateUi.showUpdateAvailable(ac.get(), r);

        AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("有新版本时应弹出更新提示", dlg);
        String text = collectTexts(dlg.getWindow().getDecorView());
        assertTrue(text.contains("发现新版本 2.4"));
        assertTrue(text.contains("当前版本：2.3"));
        assertTrue(text.contains("最新版本：2.4"));
        assertTrue(text.contains("语音听写功率识别改进"));
        assertNotNull(dlg.getButton(AlertDialog.BUTTON_POSITIVE));
        assertEquals("下载 APK", dlg.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        assertEquals("稍后", dlg.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
        assertNotNull(dlg.getButton(AlertDialog.BUTTON_NEUTRAL));
        dlg.dismiss();

        assertFalse("非 http/https 链接必须拒绝",
                UpdateUi.openUrl(ac.get(), "javascript:alert(1)"));
        assertTrue(UpdateUi.openUrl(ac.get(), "https://example.com/release"));
        Intent started = Shadows.shadowOf(ac.get()).getNextStartedActivity();
        assertNotNull("合法链接应交给系统浏览器打开", started);
        assertEquals(Intent.ACTION_VIEW, started.getAction());
        assertEquals("https://example.com/release", started.getDataString());
        ac.pause().stop().destroy();
    }

    @Test
    public void testMainActivityAutoChecksOnResumeOncePerDay() throws Exception {
        FakeTransport ft = new FakeTransport();
        UpdateManager.setTransportForTest(ft);
        UpdateManager.setCurrentVersionForTest("2.3");

        ActivityController<MainActivity> mc =
                Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper looper = Shadows.shadowOf(Looper.getMainLooper());
        looper.idleFor(1250, TimeUnit.MILLISECONDS);

        AlertDialog dlg = null;
        long deadline = System.currentTimeMillis() + 5000L;
        while (System.currentTimeMillis() < deadline) {
            looper.idle();
            dlg = ShadowAlertDialog.getLatestAlertDialog();
            if (dlg != null && collectTexts(dlg.getWindow().getDecorView())
                    .contains("发现新版本 2.4")) break;
            Thread.sleep(20L);
        }
        assertNotNull("启动后约 1.2 秒应自动检查并弹出新版本提示", dlg);
        assertTrue(collectTexts(dlg.getWindow().getDecorView()).contains("发现新版本 2.4"));
        assertEquals("自动检查只发起一次网络请求", 1, ft.calls);
        dlg.dismiss();

        mc.pause().resume();
        looper.idleFor(1250, TimeUnit.MILLISECONDS);
        Thread.sleep(120L);
        looper.idle();
        assertEquals("24 小时内再次回到前台不重复联网", 1, ft.calls);
        mc.pause().stop().destroy();
    }

    private static final class FakeTransport implements UpdateClient.Transport {
        int calls;
        String lastUrl;
        int lastConnectTimeout;
        int lastReadTimeout;
        Exception failure;

        @Override
        public String get(String url, int connectTimeoutMs, int readTimeoutMs) throws Exception {
            calls++;
            lastUrl = url;
            lastConnectTimeout = connectTimeoutMs;
            lastReadTimeout = readTimeoutMs;
            if (failure != null) throw failure;
            return RELEASE_JSON;
        }
    }

    private static String collectTexts(View v) {
        StringBuilder sb = new StringBuilder();
        collectTexts(v, sb);
        return sb.toString();
    }

    private static void collectTexts(View v, StringBuilder sb) {
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectTexts(g.getChildAt(i), sb);
        }
    }

    private static View findToggleTrackForLabel(View root, String label) {
        if (!(root instanceof ViewGroup)) return null;
        ViewGroup vg = (ViewGroup) root;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (!(child instanceof ViewGroup)) continue;
            ViewGroup row = (ViewGroup) child;
            boolean labelHit = false;
            for (int j = 0; j < row.getChildCount(); j++) {
                View sub = row.getChildAt(j);
                if (sub instanceof TextView && label.contentEquals(((TextView) sub).getText())) {
                    labelHit = true;
                }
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
        return null;
    }
}
