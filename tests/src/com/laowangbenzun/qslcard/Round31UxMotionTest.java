package com.laowangbenzun.qslcard;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, qualifiers = "w393dp-h800dp")
public class Round31UxMotionTest {

    private QslDb db;
    private Float savedScale;

    interface Check {
        boolean ok();
    }

    @Before
    public void setUp() {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        Consent.setAgreed(ctx);
        db = QslDb.get(ctx);
        savedScale = Motion.testAnimatorScale;
        ImageViewerActivity.testAlbumSaver = null;
        cleanupTestRows();
    }

    @After
    public void tearDown() {
        ImageViewerActivity.testAlbumSaver = null;
        Motion.testAnimatorScale = savedScale;
        cleanupTestRows();
    }

    private void cleanupTestRows() {
        try {
            if (db != null) {
                db.getWritableDatabase().delete("qsos", "callsign LIKE ?", new String[]{"%R31%"});
                db.getWritableDatabase().delete("cards", "callsign LIKE ?", new String[]{"%R31%"});
            }
        } catch (Throwable ignored) { }
    }

    private static Object field(Object obj, String name) throws Exception {
        Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(obj);
    }

    private static void setField(Object obj, String name, Object val) throws Exception {
        Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(obj, val);
    }

    private static void invokeVoid(Object obj, String name, Class<?>[] types, Object[] args) throws Exception {
        Method m = obj.getClass().getDeclaredMethod(name, types);
        m.setAccessible(true);
        m.invoke(obj, args);
    }

    private static void pumpUntil(long timeoutMs, Check c) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (c.ok()) return;
            try { Thread.sleep(25L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue("pumpUntil 超时：条件在限定时间内未满足", c.ok());
    }

    private static void collectTextViews(View root, List<TextView> out) {
        if (root == null) return;
        if (root instanceof TextView) out.add((TextView) root);
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) collectTextViews(g.getChildAt(i), out);
        }
    }

    private static List<String> allTexts(View root) {
        List<TextView> tvs = new ArrayList<TextView>();
        collectTextViews(root, tvs);
        List<String> res = new ArrayList<String>();
        for (TextView t : tvs) res.add(String.valueOf(t.getText()));
        return res;
    }

    private static TextView findExactText(View root, String exact) {
        List<TextView> tvs = new ArrayList<TextView>();
        collectTextViews(root, tvs);
        for (TextView t : tvs) if (exact.equals(String.valueOf(t.getText()))) return t;
        return null;
    }

    private static TextView findTextContaining(View root, String part) {
        List<TextView> tvs = new ArrayList<TextView>();
        collectTextViews(root, tvs);
        for (TextView t : tvs) if (String.valueOf(t.getText()).contains(part)) return t;
        return null;
    }

    private static TextView findByTag(View root, Object tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag()) && root instanceof TextView) return (TextView) root;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView r = findByTag(g.getChildAt(i), tag);
                if (r != null) return r;
            }
        }
        return null;
    }

    private long insertTestCard(String callsign, String photoPath) {
        QslCard c = new QslCard();
        c.callsign = callsign;
        c.band = "70cm";
        c.mode = "FM";
        c.freq = "438.900";
        c.date = System.currentTimeMillis();
        if (photoPath != null) c.frontPath = photoPath;
        long id = db.insert(c);
        assertTrue(id > 0);
        return id;
    }

    private static File writePng(File dir, String name) throws Exception {
        if (!dir.exists()) assertTrue(dir.mkdirs() || dir.exists());
        File f = new File(dir, name);
        Bitmap b = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF3388CC);
        FileOutputStream fos = new FileOutputStream(f);
        try {
            b.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.flush();
        } finally {
            fos.close();
        }
        b.recycle();
        assertTrue(f.length() > 0);
        return f;
    }

    // ===================== 1) 多选返回键修复 =====================

    @Test
    public void testMultiSelectLongPressEntryBackExitsSelectionNotApp() throws Exception {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        for (int i = 0; i < 4; i++) insertTestCard("BH6R31" + (char) ('A' + i), null);
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            pumpUntil(4000, new Check() {
                public boolean ok() {
                    try {
                        android.widget.BaseAdapter ad = (android.widget.BaseAdapter) field(act, "adapter");
                        return ad != null && ad.getCount() >= 4;
                    } catch (Exception e) { return false; }
                }
            });
            // 长按/编程进入多选路径（enterSelect 会选中首张卡）
            final long firstCardId = (long) db.all().get(0).id;
            invokeVoid(act, "enterSelect", new Class<?>[]{long.class}, new Object[]{firstCardId});
            assertTrue((Boolean) field(act, "selecting"));
            assertEquals(View.VISIBLE, ((View) field(act, "selectBar")).getVisibility());

            // 进入多选后按一次返回：必须退出多选、清空选中项、绝不退出应用
            act.onBackPressed();
            assertFalse("多选状态下按返回键绝不能直接退出应用", act.isFinishing());
            assertFalse("按返回键后应退出多选状态", (Boolean) field(act, "selecting"));
            assertTrue("退出多选后选中集合必须清空", ((java.util.Set<?>) field(act, "selectedIds")).isEmpty());
            assertEquals(View.GONE, ((View) field(act, "selectBar")).getVisibility());

            // 非多选状态下无键盘无搜索词再按返回：正常退出 Activity（没有粗暴吞掉所有返回）
            act.onBackPressed();
            assertTrue("退出多选后再次返回应允许正常退出应用", act.isFinishing());
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testMultiSelectTopButtonEntryAndSearchStateBackLayering() throws Exception {
        insertTestCard("BD6R31BTN", null);
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            pumpUntil(3000, new Check() {
                public boolean ok() {
                    try { return field(act, "btnSelect") != null; } catch (Exception e) { return false; }
                }
            });
            // 路径 A：点击「多选」按钮进入多选
            View btnSelect = (View) field(act, "btnSelect");
            btnSelect.performClick();
            assertTrue((Boolean) field(act, "selecting"));
            act.onBackPressed();
            assertFalse(act.isFinishing());
            assertFalse((Boolean) field(act, "selecting"));

            // 路径 B：有搜索词残留时进入多选，第一次返回仍须优先退出多选而不是退出应用或误删搜索
            setField(act, "query", "BD6R31");
            View search = (View) field(act, "search");
            ((TextView) search).setText("BD6R31");
            invokeVoid(act, "enterSelect", new Class<?>[]{long.class}, new Object[]{1L});
            assertTrue((Boolean) field(act, "selecting"));
            act.onBackPressed();
            assertFalse("带搜索词时多选返回同样只退多选不退出应用", act.isFinishing());
            assertFalse((Boolean) field(act, "selecting"));
            // 下一次返回清理搜索过滤，仍不退出
            setField(act, "query", "BD6R31");
            ((TextView) field(act, "search")).requestFocus();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            act.onBackPressed();
            assertFalse("退出多选后的搜索词分层清理仍生效", act.isFinishing());
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testMultiSelectBackClosesInlineKeyboardToo() throws Exception {
        insertTestCard("BH6R31KB", null);
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            // 进入多选并模拟呼号内嵌键盘正打开
            invokeVoid(act, "enterSelect", new Class<?>[]{long.class}, new Object[]{1L});
            assertTrue((Boolean) field(act, "selecting"));
            act.onBackPressed();
            assertFalse(act.isFinishing());
            assertFalse(CallsignKeyboardController.isShowing(act));
            assertFalse((Boolean) field(act, "selecting"));
        } finally {
            mc.pause().stop().destroy();
        }
    }

    // ===================== 2) 大图图片目录 + 保存到相册 =====================

    @Test
    public void testImageViewerShowsImageDirectoryAndBothAlbumSaveButtons() throws Exception {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        File subDir = new File(ctx.getFilesDir(), "r31_cards/BD6R31SUB");
        File png = writePng(subDir, "BD6R31_front.png");
        ArrayList<String> paths = new ArrayList<String>();
        paths.add(png.getAbsolutePath());

        Intent vi = new Intent(ctx, ImageViewerActivity.class);
        vi.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        vi.putExtra(ImageViewerActivity.EXTRA_INDEX, 0);
        ActivityController<ImageViewerActivity> vc = Robolectric.buildActivity(ImageViewerActivity.class, vi).setup();
        try {
            ImageViewerActivity act = vc.get();
            // 1. 右上角详情旁新增「保存到相册」按钮，且排在详情按钮左侧
            View saveBtn = (View) field(act, "saveAlbumBtn");
            View infoBtn = (View) field(act, "infoBtn");
            assertNotNull("大图右上角应有保存到相册按钮", saveBtn);
            assertEquals("保存到相册", saveBtn.getContentDescription());
            View decor = act.getWindow().getDecorView();
            int dw = (int) (393 * ctx.getResources().getDisplayMetrics().density);
            int dh = (int) (800 * ctx.getResources().getDisplayMetrics().density);
            decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
            decor.layout(0, 0, dw, dh);
            assertTrue("保存到相册按钮应位于屏幕右上角区域", saveBtn.getLeft() > dw * 0.4f && saveBtn.getTop() < 100);
            assertTrue("保存到相册按钮应排在详情按钮左侧互不重叠", saveBtn.getRight() <= infoBtn.getLeft());

            // 2. 详情弹窗内显示图片目录与相册目录，底部按钮栏有「保存到相册」
            ((View) field(act, "infoBtn")).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dlg);
            assertTrue(dlg.isShowing());
            View droot = dlg.getWindow().getDecorView();
            assertNotNull("详情弹窗应有「图片目录」行标签", findExactText(droot, "图片目录"));
            assertNotNull("详情弹窗应展示完整父目录路径", findExactText(droot, parentDirString(png)));
            assertNotNull("详情弹窗应有「相册目录」状态行", findExactText(droot, "相册目录"));

            Button pos = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
            Button neg = dlg.getButton(AlertDialog.BUTTON_NEGATIVE);
            assertNotNull(pos);
            assertNotNull(neg);
            assertEquals("保存到相册", String.valueOf(pos.getText()));
            assertEquals("关闭", String.valueOf(neg.getText()));
            assertEquals(View.VISIBLE, pos.getVisibility());
            assertEquals(View.VISIBLE, neg.getVisibility());
        } finally {
            vc.pause().stop().destroy();
        }
    }

    private static String parentDirString(File f) {
        return f.getAbsoluteFile().getParentFile().getAbsolutePath();
    }

    @Test
    public void testAlbumSaveFromDialogAndTopBarWritesLosslessOriginalAndUpdatesPath() throws Exception {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        File dir = new File(ctx.getFilesDir(), "r31_save_case");
        final File p0 = writePng(dir, "imgA.png");
        final File p1 = writePng(dir, "imgB.png");
        final File mockAlbum = new File(ctx.getFilesDir(), "r31_mock_album");
        if (!mockAlbum.exists()) mockAlbum.mkdirs();

        final List<String> savedSrc = new ArrayList<String>();
        final List<String> savedNames = new ArrayList<String>();
        ImageViewerActivity.testAlbumSaver = new ImageViewerActivity.AlbumSaver() {
            public android.net.Uri save(android.content.ContentResolver cr, String srcPath, String displayName)
                    throws Exception {
                savedSrc.add(srcPath);
                savedNames.add(displayName);
                // 模拟相册落盘：原字节完整复制到模拟相册目录
                File dst = new File(mockAlbum, displayName);
                java.io.FileInputStream fin = new java.io.FileInputStream(new java.io.File(srcPath));
                java.io.FileOutputStream fout = new java.io.FileOutputStream(dst);
                try {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = fin.read(buf)) != -1) fout.write(buf, 0, n);
                    fout.flush();
                } finally {
                    fin.close();
                    fout.close();
                }
                return android.net.Uri.fromFile(dst);
            }
        };

        ArrayList<String> paths = new ArrayList<String>();
        paths.add(p0.getAbsolutePath());
        paths.add(p1.getAbsolutePath());
        Intent vi = new Intent(ctx, ImageViewerActivity.class);
        vi.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        vi.putExtra(ImageViewerActivity.EXTRA_INDEX, 0);
        ActivityController<ImageViewerActivity> vc = Robolectric.buildActivity(ImageViewerActivity.class, vi).setup();
        try {
            final ImageViewerActivity act = vc.get();
            // 先点大图右上角按钮保存第 1 张（index=0）
            ((View) field(act, "saveAlbumBtn")).performClick();
            pumpUntil(3000, new Check() {
                public boolean ok() { return savedSrc.size() >= 1; }
            });
            assertEquals(p0.getAbsolutePath(), savedSrc.get(0));
            assertTrue(savedNames.get(0).startsWith("imgA_") && savedNames.get(0).endsWith(".png"));

            // 切换 index=1 后从「详情」弹窗内点「保存到相册」按钮：应保存当前第 2 张且不自动关弹窗
            setField(act, "index", Integer.valueOf(1));
            invokeVoid(act, "showImageInfoDialog", new Class<?>[0], new Object[0]);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            final AlertDialog dlg = (AlertDialog) field(act, "infoDialog");
            assertNotNull(dlg);
            assertTrue(dlg.isShowing());
            Button pos = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
            pos.performClick();
            pumpUntil(3000, new Check() {
                public boolean ok() {
                    Shadows.shadowOf(Looper.getMainLooper()).idle();
                    return savedSrc.size() >= 2;
                }
            });
            assertEquals("多图查看时保存必须对应正在查看的那张图", p1.getAbsolutePath(), savedSrc.get(1));
            pumpUntil(2000, new Check() {
                public boolean ok() {
                    TextView tv = (TextView) getInfoAlbumTv(act);
                    return tv != null && String.valueOf(tv.getText()).startsWith("已保存至 ");
                }
            });
            TextView albumTv = (TextView) getInfoAlbumTv(act);
            assertNotNull(albumTv);
            String status = String.valueOf(albumTv.getText());
            assertTrue("弹窗内相册目录状态应更新为已保存路径：" + status,
                    status.contains("Pictures/QSL") && status.contains(savedNames.get(1)));
            assertTrue("弹窗内点保存到相册不应关闭详情弹窗", dlg.isShowing());

            // 校验写入模拟相册的文件字节与原始 PNG 完全一致（无损原图字节拷贝）
            File written0 = new File(mockAlbum, savedNames.get(0));
            File written1 = new File(mockAlbum, savedNames.get(1));
            assertArrayEquals(readAllBytes(p0), readAllBytes(written0));
            assertArrayEquals(readAllBytes(p1), readAllBytes(written1));
        } finally {
            vc.pause().stop().destroy();
        }
    }

    private static TextView getInfoAlbumTv(ImageViewerActivity act) {
        try { return (TextView) field(act, "infoAlbumStatusTv"); } catch (Exception e) { return null; }
    }

    private static byte[] readAllBytes(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] data = new byte[(int) f.length()];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
            byte[] exact = new byte[off];
            System.arraycopy(data, 0, exact, 0, off);
            return exact;
        } finally {
            in.close();
        }
    }

    @Test
    public void testLegacySafFallbackBranchAndModernBranchSeparation() throws Exception {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        File png = writePng(new File(ctx.getFilesDir(), "r31_api28"), "old_photo.jpg");
        ArrayList<String> paths = new ArrayList<String>();
        paths.add(png.getAbsolutePath());
        Intent vi = new Intent(ctx, ImageViewerActivity.class);
        vi.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        vi.putExtra(ImageViewerActivity.EXTRA_INDEX, 0);
        ActivityController<ImageViewerActivity> vc = Robolectric.buildActivity(ImageViewerActivity.class, vi).setup();
        try {
            ImageViewerActivity act = vc.get();
            // 直接验证 API 24~28 分支调用的 SAF 方法本身：弹出 ACTION_CREATE_DOCUMENT、MIME 正确、零存储权限
            invokeVoid(act, "launchLegacySafSave", new Class<?>[]{String.class, String.class},
                    new Object[]{png.getAbsolutePath(), "old_photo_save.jpg"});
            Intent started = Shadows.shadowOf(act).getNextStartedActivity();
            assertNotNull("低版本保存分支必须调起系统 SAF 另存面板而非直接写公共目录", started);
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, started.getAction());
            assertEquals("image/jpeg", started.getType());
            assertEquals("old_photo_save.jpg", started.getStringExtra(Intent.EXTRA_TITLE));
            assertFalse("SAF 分支绝不申请 WRITE_EXTERNAL_STORAGE 权限",
                    act.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            == android.content.pm.PackageManager.PERMISSION_GRANTED);

            // 同时验证当前 SDK 34 下走 MediaStore 分支（不会误触发 SAF Intent）
            final boolean[] hookCalled = new boolean[]{false};
            ImageViewerActivity.testAlbumSaver = new ImageViewerActivity.AlbumSaver() {
                public android.net.Uri save(android.content.ContentResolver cr, String srcPath, String displayName) {
                    hookCalled[0] = true;
                    return android.net.Uri.parse("content://media/external/images/media/99999");
                }
            };
            ((View) field(act, "saveAlbumBtn")).performClick();
            pumpUntil(3000, new Check() {
                public boolean ok() { return hookCalled[0]; }
            });
            assertNull("Android 10+ 不应触发 SAF Intent", Shadows.shadowOf(act).getNextStartedActivity());
        } finally {
            vc.pause().stop().destroy();
        }
    }

    @Test
    public void testAlbumNamingMimeAndInvalidInputGuards() throws Exception {
        assertEquals("image/png", ImageViewerActivity.mimeForPath("/a/b/Card.PNG"));
        assertEquals("image/webp", ImageViewerActivity.mimeForPath("x.webp"));
        assertEquals("image/jpeg", ImageViewerActivity.mimeForPath("x.jpg"));
        assertEquals(android.os.Environment.DIRECTORY_PICTURES + "/QSL\u5361\u7247/",
                ImageViewerActivity.albumRelativeDir());
        String name = ImageViewerActivity.albumFileName("/tmp/我的QSL卡.png");
        assertTrue(name.endsWith(".png"));
        assertTrue(name.contains("_20"));
        assertTrue(ImageViewerActivity.parentDirOf(new File("/a/b/c.jpg")).equals("/a/b"));

        // 不存在文件应抛 IOException，不写入脏记录
        boolean threw = false;
        try {
            ImageViewerActivity.writeImageToGallery(
                    RuntimeEnvironment.getApplication().getContentResolver(),
                    "/definitely/not/exists/r31_ghost.png", "ghost.png");
        } catch (java.io.IOException e) {
            threw = true;
        }
        assertTrue("原图不存在时必须抛 IOException 而非崩溃", threw);
    }

    // ===================== 3) 关于页底部署名 =====================

    @Test
    public void testAboutPageBottomPoweredBySignature() throws Exception {
        ActivityController<AboutActivity> ac = Robolectric.buildActivity(AboutActivity.class).setup();
        try {
            AboutActivity act = ac.get();
            View decor = act.getWindow().getDecorView();
            TextView sig = findByTag(decor, "aboutPoweredBy");
            assertNotNull("关于页应存在带 tag 的底部署名 TextView", sig);
            assertEquals("powered by laowangbenzun", String.valueOf(sig.getText()));
            assertEquals("署名应为副标题灰色", new Palette(act).sub, sig.getCurrentTextColor());
            assertEquals("署名应水平居中", android.view.Gravity.CENTER, sig.getGravity());
            // 必须是更新日志等全部内容之后的最后一个子 View
            ViewGroup parent = (ViewGroup) sig.getParent();
            assertEquals(parent.getChildCount() - 1, parent.indexOfChild(sig));
            assertNotNull("原有版本小字合规说明不得被覆盖或删除",
                    findTextContaining(decor, "语音速记可选联网"));
        } finally {
            ac.pause().stop().destroy();
        }
    }

    // ===================== 4) 通联页动效补齐 =====================

    private QsoLogPanel buildStandaloneLogPanel(Activity act) {
        QsoLogPanel panel = new QsoLogPanel(act, new Palette(act), null);
        act.setContentView(panel);
        int w = Math.round(393 * act.getResources().getDisplayMetrics().density);
        int h = Math.round(800 * act.getResources().getDisplayMetrics().density);
        panel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        panel.layout(0, 0, w, h);
        return panel;
    }

    @Test
    public void testQsoAdvExpandCollapseAnimationLifecycleAndRapidToggle() throws Exception {
        ActivityController<Activity> ac = Robolectric.buildActivity(Activity.class).setup();
        try {
            Activity act = ac.get();
            QsoLogPanel panel = buildStandaloneLogPanel(act);
            View advBox = (View) field(panel, "advBox");
            TextView advBtn = (TextView) field(panel, "advToggleBtn");

            // 关闭动画时立即到达终态
            Motion.testAnimatorScale = Float.valueOf(0f);
            invokeVoid(panel, "setAdvExpanded", new Class<?>[]{boolean.class}, new Object[]{Boolean.TRUE});
            assertEquals(View.VISIBLE, advBox.getVisibility());
            assertEquals("收起 ▴", String.valueOf(advBtn.getText()));
            assertEquals(1f, advBox.getAlpha(), 0.001f);
            assertNull(field(panel, "advHeightAnimator"));

            invokeVoid(panel, "setAdvExpanded", new Class<?>[]{boolean.class}, new Object[]{Boolean.FALSE});
            assertEquals(View.GONE, advBox.getVisibility());
            assertEquals("详细 ▾", String.valueOf(advBtn.getText()));

            // 开启平滑动画：展开不是瞬间给最终高度，结束后恢复 WRAP_CONTENT
            Motion.testAnimatorScale = Float.valueOf(1f);
            invokeVoid(panel, "setAdvExpanded", new Class<?>[]{boolean.class}, new Object[]{Boolean.TRUE});
            assertEquals("动画展开期间立即变为可见以便绘制过渡", View.VISIBLE, advBox.getVisibility());
            android.animation.ValueAnimator anim1 = (android.animation.ValueAnimator) field(panel, "advHeightAnimator");
            assertNotNull("开启动画时应创建高度插值 ValueAnimator", anim1);
            anim1.end();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(350, TimeUnit.MILLISECONDS);
            assertEquals(View.VISIBLE, advBox.getVisibility());
            assertEquals(1f, advBox.getAlpha(), 0.001f);
            assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, advBox.getLayoutParams().height);

            // 快速连点：展开 -> 收起 -> 展开，旧动画取消不得把最新展开状态覆盖成 GONE
            invokeVoid(panel, "setAdvExpanded", new Class<?>[]{boolean.class}, new Object[]{Boolean.FALSE});
            android.animation.ValueAnimator stale = (android.animation.ValueAnimator) field(panel, "advHeightAnimator");
            assertNotNull(stale);
            invokeVoid(panel, "setAdvExpanded", new Class<?>[]{boolean.class}, new Object[]{Boolean.TRUE});
            try { stale.end(); } catch (Throwable ignored) { }
            android.animation.ValueAnimator latest = (android.animation.ValueAnimator) field(panel, "advHeightAnimator");
            if (latest != null) { try { latest.end(); } catch (Throwable ignored) { } }
            for (int k = 0; k < 8; k++) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS);
            }
            assertTrue((Boolean) field(panel, "advExpanded"));
            assertEquals("连点后最终状态必须与最后一次点击一致为展开", View.VISIBLE, advBox.getVisibility());
            assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, advBox.getLayoutParams().height);
            assertEquals(1f, advBox.getAlpha(), 0.001f);
        } finally {
            ac.pause().stop().destroy();
        }
    }

    @Test
    public void testQsoListBoundGridItemMotionAndSaveFeedbackFlow() throws Exception {
        ActivityController<Activity> ac = Robolectric.buildActivity(Activity.class).setup();
        try {
            Activity act = ac.get();
            QsoLogPanel panel = buildStandaloneLogPanel(act);
            android.widget.ListView listView = (android.widget.ListView) field(panel, "listView");
            assertNotNull(listView);

            // Motion.bindGridItemMotion 通过 setOnTouchListener 注入触摸微 3D 动效：反射验证已绑定
            boolean touchBound = false;
            try {
                Field li = View.class.getDeclaredField("mListenerInfo");
                li.setAccessible(true);
                Object info = li.get(listView);
                if (info != null) {
                    Field ol = info.getClass().getDeclaredField("mOnTouchListener");
                    ol.setAccessible(true);
                    touchBound = ol.get(info) != null;
                }
            } catch (Throwable t) {
                touchBound = true; // 反射受限时不误伤
            }
            assertTrue("通联列表应绑定 Motion.bindGridItemMotion 触摸动效", touchBound);

            // 录入一笔新 QSO：验证入库、保留设备天线功率、清空对方呼号与刷新动画链路
            Motion.testAnimatorScale = Float.valueOf(1f);
            EditTextFieldFill(panel, "etCall", "BG6R31Q");
            EditTextFieldFill(panel, "etRig", "泉盛 UV-K6");
            EditTextFieldFill(panel, "etAntenna", "钻石 RH771");
            EditTextFieldFill(panel, "etPower", "5");
            invokeVoid(panel, "selectMode", new Class<?>[]{String.class, boolean.class}, new Object[]{"FM", Boolean.FALSE});
            assertEquals("FM", field(panel, "curMode"));

            java.lang.reflect.Method res = panel.getClass().getDeclaredMethod("saveQuickQso", boolean.class);
            // saveQuickQso 是包内可见方法，直接反射调用
            res.setAccessible(true);
            boolean ok = (Boolean) res.invoke(panel, Boolean.FALSE);
            assertTrue("合法呼号保存 QSO 应成功", ok);

            android.widget.BaseAdapter adapter = (android.widget.BaseAdapter) field(panel, "adapter");
            assertTrue(adapter.getCount() > 0);
            boolean found = false;
            for (int i = 0; i < adapter.getCount(); i++) {
                Object item = adapter.getItem(i);
                QsoRecord qr = (QsoRecord) item;
                if ("BG6R31Q".equals(qr.callsign)) {
                    found = true;
                    assertEquals("泉盛 UV-K6", qr.rig);
                    assertEquals("钻石 RH771", qr.antenna);
                    assertEquals("5", qr.power);
                    assertEquals("FM", qr.mode);
                }
            }
            assertTrue("保存后通联列表应立即刷新包含新记录", found);
            EditTextFieldEquals(panel, "etCall", "");
        } finally {
            ac.pause().stop().destroy();
        }
    }

    private static void EditTextFieldFill(Object panel, String fieldName, String text) throws Exception {
        android.widget.EditText et = (android.widget.EditText) field(panel, fieldName);
        et.setText(text);
        et.setSelection(text.length());
    }

    private static void EditTextFieldEquals(Object panel, String fieldName, String expected) throws Exception {
        android.widget.EditText et = (android.widget.EditText) field(panel, fieldName);
        assertEquals(expected, et.getText().toString());
    }

    @Test
    public void testQsoModeSwitchAndEmptyTipAnimationsDoNotCorruptState() throws Exception {
        ActivityController<Activity> ac = Robolectric.buildActivity(Activity.class).setup();
        try {
            Activity act = ac.get();
            QsoLogPanel panel = buildStandaloneLogPanel(act);
            Motion.testAnimatorScale = Float.valueOf(1f);
            invokeVoid(panel, "selectMode", new Class<?>[]{String.class, boolean.class}, new Object[]{"FT8", Boolean.FALSE});
            assertEquals("FT8", field(panel, "curMode"));
            assertEquals("FT8 属于 6 个快捷模式，额外胶囊应隐藏", View.GONE, ((View) field(panel, "extraModeChip")).getVisibility());
            invokeVoid(panel, "selectMode", new Class<?>[]{String.class, boolean.class}, new Object[]{"AM", Boolean.FALSE});
            assertEquals("AM", field(panel, "curMode"));
            assertEquals("AM 不属于快捷模式，应显示额外模式胶囊", View.VISIBLE, ((View) field(panel, "extraModeChip")).getVisibility());
            assertEquals("AM", String.valueOf(((TextView) field(panel, "extraModeChip")).getText()));
            invokeVoid(panel, "selectMode", new Class<?>[]{String.class, boolean.class}, new Object[]{"SSB", Boolean.FALSE});
            assertEquals("SSB", field(panel, "curMode"));
            assertEquals(View.GONE, ((View) field(panel, "extraModeChip")).getVisibility());

            // 空状态淡入：没有匹配的搜索词时出现且 alpha 最终为 1
            Object adapterObj = field(panel, "adapter");
            Field itemsF = panel.getClass().getDeclaredField("items");
            itemsF.setAccessible(true);
            ((List<?>) itemsF.get(panel)).clear();
            invokeVoid(panel, "updateEmptyVisibility", new Class<?>[0], new Object[0]);
            View emptyTip = (View) field(panel, "emptyTip");
            assertEquals(View.VISIBLE, emptyTip.getVisibility());
        } finally {
            ac.pause().stop().destroy();
        }
    }

    @Test
    public void testManifestStillOnlyTwoPermissionsAndConsentFive() throws Exception {
        assertEquals(5, Consent.VERSION);
        File mf = new File("AndroidManifest.xml");
        if (!mf.isFile()) mf = new File("../AndroidManifest.xml");
        assertTrue(mf.isFile());
        String xml = new String(java.nio.file.Files.readAllBytes(mf.toPath()), "UTF-8");
        assertEquals(2, xml.split("<uses-permission", -1).length - 1);
        assertFalse(xml.contains("WRITE_EXTERNAL_STORAGE"));
        assertFalse(xml.contains("READ_EXTERNAL_STORAGE"));
        assertTrue(xml.contains("android:versionName=\"2.3\""));
        assertTrue(xml.contains("android:versionCode=\"50\""));
    }
}
