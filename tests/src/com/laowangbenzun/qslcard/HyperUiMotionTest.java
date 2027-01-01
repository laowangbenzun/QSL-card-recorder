package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Looper;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import android.widget.Button;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/** HyperOS 4 柔光玻璃与生命感动效专项回归测试。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class HyperUiMotionTest {
    private Context ctx;
    private QslDb db;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        Motion.testAnimatorScale = 0f;
        Consent.setAgreed(ctx);
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        QslDb old = (QslDb) f.get(null);
        if (old != null) {
            try { old.close(); } catch (Throwable ignored) {}
        }
        f.set(null, null);
        db = QslDb.get(ctx);
        SQLiteDatabase s = db.getWritableDatabase();
        s.delete("card_qsos", null, null);
        s.delete("cards", null, null);
    }

    @After
    public void tearDown() {
        ThemeMode.set(ctx, ThemeMode.SYSTEM);
        Motion.testAnimatorScale = null;
        Consent.setAgreed(ctx);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    private static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private static View findByText(View v, String exact) {
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE
                && exact.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findByText(g.getChildAt(i), exact);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static View findTextContains(View v, String needle) {
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE
                && ((TextView) v).getText().toString().contains(needle)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findTextContains(g.getChildAt(i), needle);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static float lum(int c) {
        double r = ((c >> 16) & 255) / 255.0;
        double g = ((c >> 8) & 255) / 255.0;
        double b = (c & 255) / 255.0;
        r = r <= 0.03928 ? r / 12.92 : Math.pow((r + 0.055) / 1.055, 2.4);
        g = g <= 0.03928 ? g / 12.92 : Math.pow((g + 0.055) / 1.055, 2.4);
        b = b <= 0.03928 ? b / 12.92 : Math.pow((b + 0.055) / 1.055, 2.4);
        return (float) (0.2126 * r + 0.7152 * g + 0.0722 * b);
    }

    private static float contrast(int a, int b) {
        float la = lum(a), lb = lum(b);
        return (Math.max(la, lb) + 0.05f) / (Math.min(la, lb) + 0.05f);
    }

    private static int blendOver(int fgWithAlpha, int bg) {
        int a = (fgWithAlpha >>> 24) & 0xFF;
        float af = a / 255f;
        int r = Math.round(af * ((fgWithAlpha >> 16) & 255) + (1 - af) * ((bg >> 16) & 255));
        int g = Math.round(af * ((fgWithAlpha >> 8) & 255) + (1 - af) * ((bg >> 8) & 255));
        int b = Math.round(af * (fgWithAlpha & 255) + (1 - af) * (bg & 255));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Test
    public void testPaletteSoftLightGlassTokensAndWcagContrast() {
        Palette lp = new Palette(ctx);
        assertFalse(lp.dark);
        // 柔光玻璃是半透明渐变，而密集信息卡 solidTop 不透明度更高（自适应通透度）
        assertTrue((lp.glassTop >>> 24) < 250);
        assertTrue((lp.solidTop >>> 24) > (lp.glassTop >>> 24));
        assertTrue(lp.glassTop != lp.glassBottom);

        assertTrue("浅色主文字在卡片上对比度需 >= 12", contrast(lp.text, lp.card) >= 12f);
        assertTrue("浅色次文字在卡片上对比度需 >= 4.5", contrast(lp.sub, lp.card) >= 4.5f);
        assertTrue("浅色次文字在输入框底上对比度需 >= 4.5", contrast(lp.sub, lp.field) >= 4.5f);
        assertTrue("浅色蓝字在卡片上需 >= 4.5", contrast(lp.accent, lp.card) >= 4.5f);
        assertTrue("浅色蓝字在蓝胶囊软底上需 >= 4.5",
                contrast(lp.accent, blendOver(lp.accentSoft, lp.card)) >= 4.5f);
        assertTrue("成功绿软底文字需 >= 4.5",
                contrast(lp.ok, blendOver(lp.okBg, lp.card)) >= 4.5f);
        assertTrue("琥珀软底文字需 >= 4.5",
                contrast(lp.warn, blendOver(lp.warnBg, lp.card)) >= 4.5f);

        Configuration nc = new Configuration(ctx.getResources().getConfiguration());
        nc.uiMode = (nc.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
        Context nightCtx = ctx.createConfigurationContext(nc);
        Palette dp = new Palette(nightCtx);
        assertTrue(dp.dark);
        assertNotEquals(lp.bg, dp.bg);
        assertTrue(contrast(dp.text, dp.card) >= 12f);
        assertTrue(contrast(dp.sub, dp.card) >= 4.5f);
        assertTrue(contrast(dp.accent, dp.card) >= 4.5f);
    }

    @Test
    public void testGlassDrawableRimHighlightAndTouchGlowState() {
        Palette p = new Palette(ctx);
        GlassDrawable gd = GlassDrawable.soft(ctx, p, 24f);
        assertTrue(gd.isStateful());
        assertEquals(dp(ctx, 24), gd.getCornerRadius(), 1f);
        assertEquals(p.rimTop, gd.getRimTopColor());
        assertTrue(gd.getBorderColor() != 0);

        FrameLayout v = new FrameLayout(ctx);
        v.setBackground(gd);
        gd.setBounds(0, 0, 400, 300);
        v.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 400, 300);

        // 动画关闭时按下立即出现柔光、松手立即消散，保证系统关闭动画也有干净反馈
        v.setPressed(true);
        assertTrue(gd.getGlowAlpha() > 0.99f);
        gd.setTouchPoint(80f, 40f);

        Bitmap bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888);
        gd.draw(new Canvas(bmp)); // 验证完整圆角+渐变+光晕+高光边绘制流程无异常

        v.setPressed(false);
        assertEquals(0f, gd.getGlowAlpha(), 0.001f);

        // 开启弹簧/曲线动画时，按压光晕通过 ValueAnimator 平滑升起并在松手后衰减
        Motion.testAnimatorScale = 1f;
        v.setPressed(true);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS);
        assertTrue("动画开启按压后柔光应升起: " + gd.getGlowAlpha(), gd.getGlowAlpha() > 0.5f);
        v.setPressed(false);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(600, TimeUnit.MILLISECONDS);
        assertTrue("松手后柔光应消散: " + gd.getGlowAlpha(), gd.getGlowAlpha() < 0.05f);
    }

    private static MotionEvent touchEvent(long downTime, int action, float x, float y) {
        return MotionEvent.obtain(downTime, downTime + 40, action, x, y, 0);
    }

    @Test
    public void testPressFeedbackNeverConsumesClickAndRebounds() {
        Motion.testAnimatorScale = 0f;
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        FrameLayout wrap = new FrameLayout(host);
        host.setContentView(wrap);
        ViewGroup content = (ViewGroup) host.getWindow().getDecorView().findViewById(android.R.id.content);
        content.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 600, 600);
        FrameLayout v = new FrameLayout(host);
        v.setBackground(GlassDrawable.soft(ctx, new Palette(ctx), 22f));
        wrap.addView(v, new FrameLayout.LayoutParams(300, 100));
        content.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 600, 600);
        final int[] clicks = {0};
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View view) { clicks[0]++; }
        });
        Motion.pressFeedback(v, 0.9f);

        MotionEvent d1 = touchEvent(10, MotionEvent.ACTION_DOWN, 80, 40);
        v.dispatchTouchEvent(d1);
        assertEquals(0.9f, v.getScaleX(), 0.001f);
        MotionEvent u1 = touchEvent(10, MotionEvent.ACTION_UP, 80, 40);
        v.dispatchTouchEvent(u1);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1f, v.getScaleX(), 0.001f);
        assertEquals("OnTouchListener 返回 false 时点击事件必须完整派发", 1, clicks[0]);

        // 手指滑出按钮有效范围 -> 自动松开，抬起不触发误点
        v.dispatchTouchEvent(touchEvent(50, MotionEvent.ACTION_DOWN, 60, 40));
        assertEquals(0.9f, v.getScaleX(), 0.001f);
        v.dispatchTouchEvent(touchEvent(50, MotionEvent.ACTION_MOVE, 800, 40));
        assertEquals(1f, v.getScaleX(), 0.001f);
        v.dispatchTouchEvent(touchEvent(50, MotionEvent.ACTION_UP, 800, 40));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, clicks[0]);

        // 动画开启时：弹簧回弹最终收敛回 1
        Motion.testAnimatorScale = 1f;
        v.dispatchTouchEvent(touchEvent(100, MotionEvent.ACTION_DOWN, 80, 40));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
        assertTrue(v.getScaleX() < 0.98f);
        v.dispatchTouchEvent(touchEvent(100, MotionEvent.ACTION_UP, 80, 40));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(900, TimeUnit.MILLISECONDS);
        assertEquals(1f, v.getScaleX(), 0.01f);
    }

    @Test
    public void testGridItemMotionKeepsAdapterItemClickIntact() {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final Context c = host;
        android.widget.GridView grid = new android.widget.GridView(c);
        grid.setNumColumns(2);
        grid.setAdapter(new android.widget.BaseAdapter() {
            public int getCount() { return 4; }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup p) {
                TextView t = new TextView(c);
                t.setText("item-" + i);
                t.setGravity(Gravity.CENTER);
                t.setPadding(10, 20, 10, 20);
                return t;
            }
        });
        final int[] itemClicks = {0};
        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                itemClicks[0]++;
            }
        });
        Motion.bindGridItemMotion(grid);
        host.setContentView(grid);
        ViewGroup content = (ViewGroup) host.getWindow().getDecorView().findViewById(android.R.id.content);
        content.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 600, 800);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        content.layout(0, 0, 600, 800);

        assertTrue(grid.getChildCount() > 0);
        View first = grid.getChildAt(0);
        float cx = (first.getLeft() + first.getRight()) / 2f;
        float cy = (first.getTop() + first.getBottom()) / 2f;
        long dt = android.os.SystemClock.uptimeMillis();
        grid.dispatchTouchEvent(MotionEvent.obtain(dt, dt, MotionEvent.ACTION_DOWN, cx, cy, 0));
        assertTrue("按下时卡片应有轻缩放反馈", first.getScaleX() < 1f);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS);
        long et = android.os.SystemClock.uptimeMillis();
        grid.dispatchTouchEvent(MotionEvent.obtain(dt, Math.max(et, dt + 60), MotionEvent.ACTION_UP, cx, cy, 0));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1f, first.getScaleX(), 0.001f);
        assertEquals("GridView 原生 onItemClick 不能被按压动效吞掉", 1, itemClicks[0]);

        // 手指大幅纵向位移代表滚动列表：立即释放卡片缩放，不误触点击
        long dt2 = android.os.SystemClock.uptimeMillis();
        grid.dispatchTouchEvent(MotionEvent.obtain(dt2, dt2, MotionEvent.ACTION_DOWN, cx, cy, 0));
        assertTrue(first.getScaleX() < 1f);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(60, TimeUnit.MILLISECONDS);
        grid.dispatchTouchEvent(MotionEvent.obtain(dt2, android.os.SystemClock.uptimeMillis() + 40, MotionEvent.ACTION_MOVE, cx, cy + 200, 0));
        assertEquals("开始滚动列表时必须松开按压回弹", 1f, first.getScaleX(), 0.001f);
        grid.dispatchTouchEvent(MotionEvent.obtain(dt2, android.os.SystemClock.uptimeMillis() + 60, MotionEvent.ACTION_UP, cx, cy + 200, 0));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, itemClicks[0]);
    }

    @Test
    public void testAuroraBackdropBreathLifecycleAndTouchLight() {
        Palette p = new Palette(ctx);
        final AuroraBackdrop av = new AuroraBackdrop(ctx, p) {
            boolean fakeWindowGone = false;
            public int getWindowVisibility() {
                return fakeWindowGone ? View.GONE : View.VISIBLE;
            }
        };

        Motion.testAnimatorScale = 1f;
        ActivityController<android.app.Activity> c =
                Robolectric.buildActivity(android.app.Activity.class).setup();
        c.get().setContentView(av);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        ViewGroup content = (ViewGroup) c.get().getWindow().getDecorView().findViewById(android.R.id.content);
        content.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 1080, 2200);
        av.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.EXACTLY));
        av.layout(0, 0, 1080, 2200);
        assertTrue("动画开启且可见时环境光应缓慢呼吸 isShown=" + av.isShown() + " winVis=" + av.getWindowVisibility() + " animEn=" + Motion.animationsEnabled(av.getContext()) + " attached=" + av.isAttachedToWindow(), av.isBreathing());
        av.draw(new Canvas(Bitmap.createBitmap(200, 400, Bitmap.Config.ARGB_8888)));

        av.setTouchLight(200f, 300f, true);
        av.setVisibility(View.GONE);
        assertFalse("View 隐藏时必须暂停呼吸动画节省电量", av.isBreathing());
        av.setVisibility(View.VISIBLE);
        assertTrue("恢复可见后呼吸动画应自动继续", av.isBreathing());

        c.pause().stop().destroy();

        Motion.testAnimatorScale = 0f;
        av.setVisibility(View.VISIBLE);
        av.setTouchLight(120f, 200f, true);
        assertEquals(1f, av.getTouchAlpha(), 0.001f);
        av.setTouchLight(120f, 200f, false);
        assertEquals(0f, av.getTouchAlpha(), 0.001f);

        WaveAccentView emblem = new WaveAccentView(ctx, p, WaveAccentView.KIND_EMBLEM);
        emblem.measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY));
        emblem.layout(0, 0, 200, 200);
        emblem.draw(new Canvas(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)));
        assertEquals(WaveAccentView.KIND_EMBLEM, emblem.getKind());

        WaveAccentView wm = new WaveAccentView(ctx, p, WaveAccentView.KIND_WATERMARK);
        wm.measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(150, View.MeasureSpec.EXACTLY));
        wm.layout(0, 0, 200, 150);
        wm.draw(new Canvas(Bitmap.createBitmap(200, 150, Bitmap.Config.ARGB_8888)));
        assertEquals(WaveAccentView.KIND_WATERMARK, wm.getKind());
    }

    @Test
    public void testUiDialogStylingPreservesOnShowListenerAndButtonClicks() {
        ActivityController<android.app.Activity> c =
                Robolectric.buildActivity(android.app.Activity.class).setup();
        android.app.Activity act = c.get();
        final boolean[] shown = {false};
        final boolean[] clicked = {false};

        AlertDialog dlg = Ui.dialog(act)
                .setTitle("测试标题")
                .setMessage("测试内容")
                .setPositiveButton("确定", null)
                .setNegativeButton("取消", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                shown[0] = true;
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        clicked[0] = true;
                        dlg.dismiss();
                    }
                });
            }
        });
        dlg.show();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue("自定义 OnShowListener 不得被 Ui.dialog 吞掉", shown[0]);
        assertTrue("positive bg=" + dlg.getButton(AlertDialog.BUTTON_POSITIVE).getBackground().getClass(), dlg.getButton(AlertDialog.BUTTON_POSITIVE).getBackground() instanceof GlassDrawable);
        assertTrue("negative bg=" + dlg.getButton(AlertDialog.BUTTON_NEGATIVE).getBackground().getClass(), dlg.getButton(AlertDialog.BUTTON_NEGATIVE).getBackground() instanceof GlassDrawable);

        dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue("调用方在 OnShow 中替换的按钮点击监听器必须生效", clicked[0]);
        assertFalse(dlg.isShowing());
        c.pause().stop().destroy();
    }

    @Test
    public void testMainActivityFloatingDockGlassCardsAndPageSwitch() throws Exception {
        QslCard k = new QslCard();
        k.type = 0; k.callsign = "BA1GLASS"; k.band = "20m"; k.mode = "SSB";
        k.date = System.currentTimeMillis();
        db.insert(k);

        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Thread.sleep(150);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

        assertNotNull(field(a, "aurora"));
        View fab = (View) field(a, "fab");
        assertTrue(fab.getBackground() instanceof GlassDrawable);
        TextView[] navLabels = (TextView[]) field(a, "navLabels");
        assertEquals("来卡", navLabels[0].getText().toString());
        assertEquals("去卡", navLabels[1].getText().toString());
        assertEquals("通联", navLabels[2].getText().toString());
        assertEquals("设置", navLabels[3].getText().toString());
        FrameLayout[] navPills = (FrameLayout[]) field(a, "navPills");
        assertEquals(4, navPills.length);
        assertEquals(1f, navPills[0].getAlpha(), 0.001f);

        // 列表卡片使用圆角柔光玻璃或照片底+圆角轮廓裁剪
        android.widget.GridView grid = (android.widget.GridView) field(a, "grid");
        assertEquals(2, grid.getNumColumns());
        View item = ((android.widget.BaseAdapter) field(a, "adapter")).getView(0, null, grid);
        assertTrue(item.getBackground() instanceof GlassDrawable);
        assertTrue(item.getClipToOutline());
        assertEquals(dp(ctx, 22), ((GlassDrawable) item.getBackground()).getCornerRadius(), 1f);

        // 切到去卡与设置页：直接点击真实底部导航标签（与真机操作一致）
        Method selectPage = MainActivity.class.getDeclaredMethod("selectPage", int.class);
        selectPage.setAccessible(true);
        selectPage.invoke(a, 1);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals("去卡页应为单列 (page=" + field(a, "page") + ", currentType=" + field(a, "currentType") + ")",
                1, grid.getNumColumns());
        assertEquals(1f, navPills[1].getAlpha(), 0.001f);
        assertEquals(0f, navPills[0].getAlpha(), 0.001f);
        // 回归保护：未选中页的 NavIcon 不得放在会隐藏透明度的 navPills 内部（曾导致未选中页图标隐形）
        View[] navIcons = (View[]) field(a, "navIcons");
        for (int i = 1; i < navIcons.length; i++) {
            View icon = navIcons[i];
            assertEquals(View.VISIBLE, icon.getVisibility());
            android.view.ViewParent par = icon.getParent();
            while (par instanceof View) {
                View pv = (View) par;
                if (pv == navPills[i]) fail("navIcon must not be child of alpha-hidden navPills[" + i + "]");
                assertEquals(1f, pv.getAlpha(), 0.001f);
                par = pv.getParent();
            }
        }

        selectPage.invoke(a, MainActivity.PAGE_LOG);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        View logPanelView = (View) field(a, "logPanel");
        assertEquals(View.VISIBLE, logPanelView.getVisibility());
        assertEquals(View.GONE, ((View) field(a, "listPage")).getVisibility());
        assertEquals(View.GONE, ((View) field(a, "settingsPage")).getVisibility());
        assertEquals(View.GONE, fab.getVisibility());

        selectPage.invoke(a, MainActivity.PAGE_SETTINGS);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        View settingsPage = (View) field(a, "settingsPage");
        assertEquals(View.VISIBLE, settingsPage.getVisibility());
        assertEquals(View.GONE, logPanelView.getVisibility());
        assertEquals(View.GONE, fab.getVisibility());
        c.pause().stop().destroy();
    }

    @Test
    public void testEditCardFiveGlassSectionsFocusBorderAndSegmentedSwitch() throws Exception {
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class).setup();
        EditCardActivity act = c.get();
        View root = act.getWindow().getDecorView();

        LinearLayout formRoot = (LinearLayout) field(act, "formRoot");
        assertEquals("编辑页应分组为 5 张圆角柔光大卡", 5, formRoot.getChildCount());
        for (int i = 0; i < formRoot.getChildCount(); i++) {
            assertTrue(formRoot.getChildAt(i).getBackground() instanceof GlassDrawable);
            assertTrue(formRoot.getChildAt(i).getClipToOutline());
        }

        android.widget.EditText etCallsign = (android.widget.EditText) field(act, "etCallsign");
        GlassDrawable bg = (GlassDrawable) etCallsign.getBackground();
        assertEquals(dp(ctx, 16), bg.getCornerRadius(), 1f);
        assertEquals(new Palette(ctx).fieldStroke, bg.getBorderColor());
        etCallsign.requestFocus();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals("聚焦输入框边框应变为主题蓝", new Palette(ctx).fieldFocusStroke,
                ((GlassDrawable) etCallsign.getBackground()).getBorderColor());

        View tabOut = (View) field(act, "tabOut");
        tabOut.performClick();
        QslCard card = (QslCard) field(act, "card");
        assertEquals(1, card.type);
        assertEquals(View.VISIBLE, ((View) field(act, "statusRow")).getVisibility());
        assertEquals(View.GONE, ((View) field(act, "photoCard")).getVisibility());

        // 保存按钮保持精确文案 "保存"、渐变玻璃胶囊背景与同步保存退出行为
        etCallsign.setText("BG2SAVE");
        View saveBtn = findByText(root, "保存");
        assertNotNull(saveBtn);
        assertTrue(saveBtn.getBackground() instanceof GlassDrawable);
        saveBtn.performClick();
        assertTrue(act.isFinishing());
        assertEquals(1, db.all().size());
        c.pause().stop().destroy();
    }

    @Test
    public void testCardDetailHeroExactStringsAndMorphSettlesCleanly() throws Exception {
        QslCard k = new QslCard();
        k.type = 0; k.callsign = "BA1MORPH"; k.band = "20m"; k.mode = "SSB"; k.submode = "USB";
        k.freq = "14.270"; k.timeOn = "08:30"; k.gridsquare = "OL23AB";
        k.rstSent = "59"; k.rstRcvd = "58"; k.date = 1767225600000L;
        long id = db.insert(k);
        List<QsoItem> extras = new ArrayList<QsoItem>();
        QsoItem q = new QsoItem();
        q.date = 1767312000000L; q.band = "40m"; q.mode = "CW";
        extras.add(q);
        db.replaceExtraQsos(id, extras);

        // 1. 关闭动画时：一镜到底直接终态，无缩放偏移残留
        Intent i = new Intent(ctx, CardDetailActivity.class);
        i.putExtra(CardDetailActivity.EXTRA_ID, id);
        i.putExtra("src_has", true);
        i.putExtra("src_l", 40); i.putExtra("src_t", 300);
        i.putExtra("src_r", 520); i.putExtra("src_b", 560);
        ActivityController<CardDetailActivity> c = Robolectric.buildActivity(CardDetailActivity.class, i).setup();
        View root = c.get().getWindow().getDecorView();
        assertNotNull(findByText(root, "08:30 UTC"));
        assertNotNull(findByText(root, "SSB (USB)"));
        assertNotNull(findByText(root, "OL23AB"));
        assertNotNull(findByText(root, "发出 59 / 收到 58"));
        assertNotNull(findTextContains(root, "本卡确认的通联（共 2 条）"));
        LinearLayout content = (LinearLayout) field(c.get(), "content");
        View sv = (View) content.getParent();
        assertEquals(1f, sv.getScaleX(), 0.001f);
        assertEquals(0f, sv.getTranslationY(), 0.001f);

        // onResume 重新 render 不能重播/破坏页面状态
        c.pause().resume();
        assertNotNull(findByText(root, "OL23AB"));
        c.get().finish();
        assertTrue(c.get().isFinishing()); // finish 必须同步触发
        c.stop().destroy();

        // 2. 开启弹簧/曲线动画时：展开结束后尺寸/位移必须准确收敛回 1/0
        Motion.testAnimatorScale = 1f;
        ActivityController<CardDetailActivity> c2 = Robolectric.buildActivity(CardDetailActivity.class, i).setup();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(2000, TimeUnit.MILLISECONDS);
        LinearLayout content2 = (LinearLayout) field(c2.get(), "content");
        View sv2 = (View) content2.getParent();
        assertEquals("一镜到底结束后 scaleX 必须回到 1，不能停留在放大/缩小态", 1f, sv2.getScaleX(), 0.02f);
        assertEquals("一镜到底结束后 translationX 必须回到 0", 0f, sv2.getTranslationX(), 1.5f);
        assertEquals("一镜到底结束后 translationY 必须回到 0", 0f, sv2.getTranslationY(), 1.5f);
        c2.pause().stop().destroy();
    }

    @Test
    public void testAgreementAboutAndLogActivitiesGlassTheme() {
        ActivityController<AboutActivity> c1 = Robolectric.buildActivity(AboutActivity.class).setup();
        View r1 = c1.get().getWindow().getDecorView();
        assertNotNull(findByText(r1, Changelog.ALL[0].version));
        assertNotNull(findByText(r1, "1.0.1"));
        c1.pause().stop().destroy();

        ActivityController<LogActivity> c2 = Robolectric.buildActivity(LogActivity.class).setup();
        View r2 = c2.get().getWindow().getDecorView();
        View copy = findByText(r2, "复制日志");
        View clear = findByText(r2, "清空日志");
        assertNotNull(copy);
        assertNotNull(clear);
        assertTrue(copy.getBackground() instanceof GlassDrawable);
        c2.pause().stop().destroy();

        Consent.revoke(ctx);
        ActivityController<AgreementActivity> c3 = Robolectric.buildActivity(AgreementActivity.class).setup();
        View r3 = c3.get().getWindow().getDecorView();
        View agree = findByText(r3, "同意并继续");
        assertNotNull(agree);
        assertTrue(agree.getBackground() instanceof GlassDrawable);
        agree.performClick();
        assertTrue(Consent.hasAgreed(ctx));
        assertTrue(c3.get().isFinishing());
        c3.pause().stop().destroy();
    }

    @Test
    public void testDialogTitleAndListItemsReadableOnGlass() throws Exception {
        Motion.testAnimatorScale = 0f;
        final Activity host = Robolectric.buildActivity(Activity.class).setup().get();
        Palette p = new Palette(host);
        assertFalse("测试需在浅色主题下验证白玻璃上的文字对比", p.dark);

        // 1) setSingleChoiceItems：标题与异步创建的 CheckedTextView 必须是深色正文色
        AlertDialog d1 = Ui.dialog(host)
                .setTitle("筛选波段")
                .setSingleChoiceItems(new String[]{"全部波段", "20m", "40m"}, 0, null)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", null)
                .create();
        d1.show();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        dispatchLayoutAndGlobalLayout(d1);

        int alertId = host.getResources().getIdentifier("alertTitle", "id", "android");
        View title1 = alertId != 0 ? d1.findViewById(alertId) : null;
        assertNotNull("API 21+ 应能通过 alertTitle 找到弹窗标题", title1);
        int titleColor = ((TextView) title1).getCurrentTextColor();
        assertEquals(p.text, titleColor);
        assertTrue("浅色玻璃弹窗标题不能是白色/近白色", (titleColor & 0x00FFFFFF) < 0x00CCCCCC);

        List<android.widget.CheckedTextView> ctvs = new ArrayList<android.widget.CheckedTextView>();
        collectByClass(d1.getWindow().getDecorView(), android.widget.CheckedTextView.class, ctvs);
        assertTrue("单选列表应已生成 CheckedTextView 子项，实际=" + ctvs.size(), ctvs.size() >= 3);
        for (android.widget.CheckedTextView ctv : ctvs) {
            int col = ctv.getCurrentTextColor();
            assertEquals("单选项必须染成 p.text，文本=" + ctv.getText(), p.text, col);
            assertTrue("单选项不得为白字（白底白字不可见）", (col & 0x00FFFFFF) < 0x00CCCCCC);
        }
        d1.dismiss();

        // 2) setItems：普通 TextView 列表项同样必须染成深色
        AlertDialog d2 = Ui.dialog(host)
                .setTitle("选择操作")
                .setItems(new String[]{"拍照", "从相册选择", "取消任务"}, null)
                .setPositiveButton("关闭", null)
                .create();
        d2.show();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        dispatchLayoutAndGlobalLayout(d2);

        List<TextView> listTexts = new ArrayList<TextView>();
        collectListTextViews(d2.getWindow().getDecorView(), false, listTexts);
        assertTrue("setItems 列表应生成文本子项，实际=" + listTexts.size(), listTexts.size() >= 3);
        for (TextView tv : listTexts) {
            int col = tv.getCurrentTextColor();
            assertEquals("setItems 文本项必须染成 p.text，文本=" + tv.getText(), p.text, col);
            assertTrue("setItems 文本项不得为白字", (col & 0x00FFFFFF) < 0x00CCCCCC);
        }
        d2.dismiss();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static void dispatchLayoutAndGlobalLayout(AlertDialog d) throws Exception {
        View decor = d.getWindow().getDecorView();
        float density = decor.getResources().getDisplayMetrics().density;
        int w = Math.round(330 * density), h = Math.round(700 * density);
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
        java.lang.reflect.Method m = android.view.ViewTreeObserver.class.getDeclaredMethod("dispatchOnGlobalLayout");
        m.setAccessible(true);
        m.invoke(decor.getViewTreeObserver());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static <T extends View> void collectByClass(View v, Class<T> cls, List<T> out) {
        if (cls.isInstance(v)) out.add(cls.cast(v));
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectByClass(g.getChildAt(i), cls, out);
        }
    }

    private static void collectListTextViews(View v, boolean inList, List<TextView> out) {
        boolean cur = inList || v instanceof android.widget.AdapterView;
        if (cur && v instanceof TextView && !(v instanceof Button) && !(v instanceof android.widget.EditText)) {
            out.add((TextView) v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectListTextViews(g.getChildAt(i), cur, out);
        }
    }

    @Test
    public void testSearchClearFilterResetAndMultiSelectBar() throws Exception {
        QslCard in = new QslCard();
        in.type = 0; in.callsign = "BA1CLR"; in.band = "20m"; in.mode = "SSB";
        in.category = "OUR QSL"; in.date = System.currentTimeMillis();
        db.insert(in);
        QslCard out = new QslCard();
        out.type = 1; out.callsign = "BA1OUT"; out.band = "40m"; out.mode = "CW";
        out.sent = false; out.done = false; out.date = System.currentTimeMillis();
        db.insert(out);

        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = c.get();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

        EditText search = (EditText) field(act, "search");
        assertNull(search.getCompoundDrawables()[2]);
        search.setText("BA1");
        assertNotNull("输入后搜索框右侧必须显示一键清空图标", search.getCompoundDrawables()[2]);
        assertTrue(search.getCompoundDrawables()[2] instanceof IconDrawable);
        assertEquals(IconDrawable.CLOSE, ((IconDrawable) search.getCompoundDrawables()[2]).getKind());

        // 模拟手指点击右侧清空图标热区 -> 立即清空文字、图标隐藏、query 同步置空
        if (search.getWidth() <= 0) {
            int ws = View.MeasureSpec.makeMeasureSpec(dp(ctx, 300), View.MeasureSpec.EXACTLY);
            int hs = View.MeasureSpec.makeMeasureSpec(dp(ctx, 46), View.MeasureSpec.EXACTLY);
            search.measure(ws, hs);
            search.layout(0, 0, search.getMeasuredWidth(), search.getMeasuredHeight());
        }
        float tapX = search.getWidth() - dp(ctx, 16);
        float tapY = search.getHeight() / 2f;
        long now = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent down = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, tapX, tapY, 0);
        android.view.MotionEvent up = android.view.MotionEvent.obtain(now, now + 24, android.view.MotionEvent.ACTION_UP, tapX, tapY, 0);
        search.dispatchTouchEvent(down);
        search.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
        assertEquals("点清空后搜索文字必须立即清空", 0, search.getText().length());
        assertNull("清空后右侧图标必须隐藏", search.getCompoundDrawables()[2]);
        assertEquals("", field(act, "query"));

        // 筛选激活态与“重置”胶囊样式
        Field fb = MainActivity.class.getDeclaredField("fBand");
        fb.setAccessible(true);
        fb.set(act, "20m");
        java.lang.reflect.Method uc = MainActivity.class.getDeclaredMethod("updateChips");
        uc.setAccessible(true);
        uc.invoke(act);
        TextView chipReset = (TextView) field(act, "chipReset");
        assertEquals(View.VISIBLE, chipReset.getVisibility());
        assertTrue("重置按钮必须有胶囊背景而非裸字", chipReset.getBackground() instanceof GlassDrawable);
        TextView chipBand = (TextView) field(act, "chipBand");
        assertEquals("波段被筛选激活后必须直接显示波段名", "20m", chipBand.getText().toString());
        fb.set(act, "");
        uc.invoke(act);
        assertEquals(View.GONE, chipReset.getVisibility());

        // 多选玻璃操作条与页面其它控件显隐协调
        View btnSelect = (View) field(act, "btnSelect");
        btnSelect.performClick();
        LinearLayout selectBar = (LinearLayout) field(act, "selectBar");
        assertEquals(View.VISIBLE, selectBar.getVisibility());
        assertTrue(selectBar.getBackground() instanceof GlassDrawable);
        assertEquals(View.GONE, ((View) field(act, "filterScroll")).getVisibility());
        assertEquals(View.GONE, ((View) field(act, "searchRow")).getVisibility());
        assertEquals(View.GONE, ((View) field(act, "countText")).getVisibility());
        assertEquals(View.GONE, ((View) field(act, "fab")).getVisibility());

        View allBtn = findTextContains(selectBar, "全选");
        assertNotNull("多选条必须提供一键全选入口", allBtn);
        allBtn.performClick();
        android.widget.BaseAdapter ad = (android.widget.BaseAdapter) field(act, "adapter");
        TextView sc = (TextView) field(act, "selectCountText");
        assertEquals("已选 " + ad.getCount() + " 张", sc.getText().toString());
        assertTrue("全选后按钮需给出反馈", sc.getText().length() > 0);

        // 多选态下：顶部“操作”按钮带矢量下拉图标；来卡多选时勾选圆点位于左上且频段胶囊让位隐藏
        TextView actBtn = null;
        for (int ci = 0; ci < selectBar.getChildCount(); ci++) {
            View cvb = selectBar.getChildAt(ci);
            if (cvb instanceof TextView && "操作".contentEquals(((TextView) cvb).getText())) actBtn = (TextView) cvb;
        }
        assertNotNull(actBtn);
        assertNotNull(actBtn.getCompoundDrawables()[2]);
        assertEquals(IconDrawable.CHEVRON_DOWN, ((IconDrawable) actBtn.getCompoundDrawables()[2]).getKind());
        GridView gridSel = (GridView) field(act, "grid");
        View incCard = ad.getView(0, null, gridSel);
        Object incHolder = incCard.getTag();
        View incDot = (View) field(incHolder, "selDot");
        TextView incBand = (TextView) field(incHolder, "bandPill");
        assertEquals(View.VISIBLE, incDot.getVisibility());
        assertEquals(View.GONE, incBand.getVisibility());

        View cancelSel = findByText(selectBar, "取消");
        assertNotNull(cancelSel);
        cancelSel.performClick();
        assertEquals(View.GONE, selectBar.getVisibility());
        assertEquals(View.VISIBLE, ((View) field(act, "searchRow")).getVisibility());
        assertEquals(View.VISIBLE, ((View) field(act, "filterScroll")).getVisibility());
        assertEquals(View.VISIBLE, ((View) field(act, "countText")).getVisibility());
        assertEquals(View.VISIBLE, ((View) field(act, "fab")).getVisibility());

        // 卡片视觉细节：去卡显示左色条且无孤点水印；无照片来卡显示左上频段胶囊
        GridView grid = (GridView) field(act, "grid");
        boolean sawOut = false, sawInGlass = false;
        for (int i = 0; i < ad.getCount(); i++) {
            QslCard qc = (QslCard) ad.getItem(i);
            View cv = ad.getView(i, null, grid);
            Object h = cv.getTag();
            View sb = (View) field(h, "statusBar");
            TextView bp = (TextView) field(h, "bandPill");
            View wv = (View) field(h, "wave");
            assertNotNull(sb);
            assertNotNull(bp);
            if (qc.type == 1) {
                sawOut = true;
                assertEquals(View.VISIBLE, sb.getVisibility());
                assertEquals(View.GONE, bp.getVisibility());
                assertEquals("去卡横卡不应再出现右侧悬空孤点水印", View.GONE, wv.getVisibility());
            } else if (qc.frontPath == null || qc.frontPath.isEmpty()) {
                sawInGlass = true;
                assertEquals(View.GONE, sb.getVisibility());
                assertEquals(View.GONE, wv.getVisibility());
                if (qc.band != null && !qc.band.isEmpty()) {
                    assertEquals(View.VISIBLE, bp.getVisibility());
                    assertEquals(qc.band, bp.getText().toString());
                }
            }
        }
        assertTrue("来卡页无照片玻璃卡应验证通过", sawInGlass);
        // 切到去卡页检查横卡左色条与去孤点
        android.widget.FrameLayout[] navPillsArr = (android.widget.FrameLayout[]) field(act, "navPills");
        View outTabItem = (View) ((View) navPillsArr[1].getParent()).getParent();
        outTabItem.performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        for (int i = 0; i < ad.getCount(); i++) {
            QslCard qc = (QslCard) ad.getItem(i);
            if (qc.type != 1) continue;
            View cv = ad.getView(i, null, grid);
            Object h = cv.getTag();
            assertEquals(View.VISIBLE, ((View) field(h, "statusBar")).getVisibility());
            assertEquals(View.GONE, ((TextView) field(h, "bandPill")).getVisibility());
            assertEquals(View.GONE, ((View) field(h, "wave")).getVisibility());
            sawOut = true;
        }
        // 去卡多选时：勾选圆圈在左侧独立槽位垂直居中，文字左移让位，状态竖条让位隐藏，绝不压住呼号
        btnSelect.performClick();
        for (int i = 0; i < ad.getCount(); i++) {
            QslCard qc = (QslCard) ad.getItem(i);
            if (qc.type != 1) continue;
            View cv = ad.getView(i, null, grid);
            Object h = cv.getTag();
            View dot = (View) field(h, "selDot");
            View txtBox = (View) field(h, "txt");
            View sb = (View) field(h, "statusBar");
            assertEquals(View.VISIBLE, dot.getVisibility());
            assertEquals(View.GONE, sb.getVisibility());
            android.widget.FrameLayout.LayoutParams dlp = (android.widget.FrameLayout.LayoutParams) dot.getLayoutParams();
            assertEquals(dlp.leftMargin + dot.getLayoutParams().width, dp(ctx, 34));
            assertTrue(dlp.leftMargin + dp(ctx, 22) <= ((android.widget.FrameLayout.LayoutParams) txtBox.getLayoutParams()).leftMargin);
            assertTrue(dlp.gravity == (Gravity.START | Gravity.CENTER_VERTICAL) || (dlp.gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.CENTER_VERTICAL);
        }
        exitSelectViaCancel(act);
        assertTrue("去卡页横卡应验证通过", sawOut);
        c.pause().stop().destroy();
    }

    private static void exitSelectViaCancel(MainActivity act) throws Exception {
        LinearLayout sb = (LinearLayout) field(act, "selectBar");
        View c = findByText(sb, "取消");
        if (c != null) c.performClick();
    }

    private static TextView findAnyTextTag(View v, String text, boolean needDot) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (text.contentEquals(t.getText()) && (!needDot || t.getCompoundDrawables()[0] != null)) return t;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView r = findAnyTextTag(g.getChildAt(i), text, needDot);
                if (r != null) return r;
            }
        }
        return null;
    }

    @Test
    public void testDetailBottomActionBarAndHeroDot() throws Exception {
        QslCard o = new QslCard();
        o.type = 1; o.callsign = "BH6QA"; o.band = "20m"; o.mode = "SSB"; o.freq = "14.270";
        o.date = System.currentTimeMillis(); o.sent = false; o.done = false;
        long id = db.insert(o);

        Intent i = new Intent(ctx, CardDetailActivity.class);
        i.putExtra(CardDetailActivity.EXTRA_ID, id);
        ActivityController<CardDetailActivity> ctrl = Robolectric.buildActivity(CardDetailActivity.class, i).setup();
        CardDetailActivity act = ctrl.get();
        View root = act.getWindow().getDecorView();

        LinearLayout bb = (LinearLayout) field(act, "bottomBar");
        assertNotNull(bb);
        assertTrue(bb.getBackground() instanceof GlassDrawable);
        assertNotNull(findByText(root, "改状态"));

        View markSent = findByText(root, "标记已寄出");
        assertNotNull(markSent);
        markSent.performClick();
        QslCard after1 = db.get(id);
        assertTrue(after1.sent);
        assertFalse(after1.done);
        assertTrue(after1.sentAt > 0);
        assertNotNull(findByText(root, "标记已回卡"));

        View markDone = findByText(root, "标记已回卡");
        markDone.performClick();
        QslCard after2 = db.get(id);
        assertTrue(after2.done);
        assertTrue(after2.sent);
        assertEquals("再次标记回卡不得改写首次寄出时间 sentAt", after1.sentAt, after2.sentAt);
        assertNotNull("已回卡后右主按钮应切换为编辑卡片", findByText(root, "编辑卡片"));
        assertNotNull("已回卡 Hero 胶囊必须带左侧状态色圆点", findAnyTextTag(root, "已回卡", true));
        assertFalse(act.isFinishing());

        // 改状态弹窗可打开并正常显示可读选项
        findByText(root, "改状态").performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        android.app.AlertDialog dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dlg);
        assertTrue(dlg.isShowing());
        dlg.dismiss();
        act.finish();
        ctrl.pause().stop().destroy();
    }

    @Test
    public void testCallsignInstantUppercaseAndDockPillSettles() throws Exception {
        Intent ei = new Intent(ctx, EditCardActivity.class);
        ei.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> ec = Robolectric.buildActivity(EditCardActivity.class, ei).setup();
        EditText et = (EditText) field(ec.get(), "etCallsign");
        et.setText("bh7xyz/p");
        assertEquals("呼号输入与粘贴应当场全大写（含斜杠后缀）", "BH7XYZ/P", et.getText().toString());
        ec.pause().stop().destroy();

        Motion.testAnimatorScale = 1f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        FrameLayout[] pills = (FrameLayout[]) field(act, "navPills");
        View item1 = (View) ((View) pills[1].getParent()).getParent();
        item1.performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1800, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1f, pills[1].getAlpha(), 0.01f);
        assertEquals("Dock 胶囊滑动结束后 translationX 必须归 0", 0f, pills[1].getTranslationX(), 1.5f);
        assertEquals("Dock 胶囊回弹结束后 scaleX 必须归 1", 1f, pills[1].getScaleX(), 0.01f);
        assertEquals(0f, pills[0].getAlpha(), 0.01f);
        assertEquals(1f, pills[0].getScaleX(), 0.01f);

        View item0 = (View) ((View) pills[0].getParent()).getParent();
        item0.performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1800, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1f, pills[0].getAlpha(), 0.01f);
        assertEquals(0f, pills[0].getTranslationX(), 1.5f);
        assertEquals(1f, pills[0].getScaleX(), 0.01f);
        mc.pause().stop().destroy();
        Motion.testAnimatorScale = 0f;
    }


    private static final String PNG_320_180_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAUAAAAC0CAYAAADl5PURAAADv0lEQVR4nO3EVQIQVBoG0G85ICGCgZIqoCiCICUgiLzPON3d3d09s6e7lzv/Pr7zcE4OfGRtgEY5OAE0ylMTQKMc+ujaAI1yeAJolCMTQKMc/XBtgEZ5egJolGMTQKM887G1ARrl+ATQKCcmgEZ59uNrAzTKcxNAozw/ATTKC59YG6BRTk4AjfLiBNAoL31ybYBGOTUBNMrpCaBRznxqbYBGOTsBNMq5CaBRzn96bYBGeXkCaJRXJoBGefUzawM0yoUJoFEuTgCNcumzawM0ymsTQKO8PgE0yuXP" +
                "rQ3QKG9MAI3y5gTQKFc+vzZAo7w1ATTK1QmgUa59YW2ARnl7AmiU6xNAo9z44toAjfLOBNAoNyeARrn1pbUBGuX2BNAodyaARrn75bUBGuXdCaBR7k0AjXL/K2sDNMqDCaBR3psAGuXhV9cGaJRHE0CjvD8BNMrjr60N0CgfTACN8mQCaJQDX18boFEOTgCN8tQE0CiHvrE2QKMcngAa5cgE0ChHv7k2QKM8PQE0yrEJoFGe+dbaAI1yfAJolBMTQKM8++21ARrluQmgUZ6fABrlhe+sDdAoJyeARnlxAmiUl767NkCjnJoAGuX0BNAoZ763NkCjnJ0AGuXcBNAo" +
                "57+/NkCjvDwBNMorE0CjvPqDtQEa5cIE0CgXJ4BGufTDtQEa5bUJoFFenwAa5fKP1gZolDcmgEZ5cwJolCs/XhugUd6aABrl6gTQKNd+sjZAo7w9ATTK9QmgUW78dG2ARnlnAmiUmxNAo9z62doAjXJ7AmiUOxNAo9z9+doAjfLuBNAo9yaARrn/i7UBGuXBBNAo700AjfLwl2sDNMqjCaBR3p8AGuXxr9YGaJQPJoBGeTIBNMqBX68N0CgHJ4BGeWoCaJRDv1kboFEOTwCNcmQCaJSjv10boFGengAa5dgE0CjP/G5tgEY5PgE0yokJoFGe/f3aAI3y3ATQKM9P" +
                "AI3ywh/WBmiUkxNAo7w4ATTKS39cG6BRTk0AjXJ6AmiUM39aG6BRzk4AjXJuAmiU839eG6BRXp4AGuWVCaBRXv3L2gCNcmECaJSLE0CjXPrr2gCN8toE0CivTwCNcvlvawM0yhsTQKO8OQE0ypW/rw3QKG9NAI1ydQJolGv/WBugUd6eABrl+gTQKDf+uTZAo7wzATTKzQmgUW79a22ARrk9ATTKnQmgUe7+e22ARnl3AmiUexNAo9z/z9oAjfJgAmiU9yaARnn437UBGuXRBNAo708AjfL4f2sDNMoHE0CjPJkAGv0fm5lPOOn2eQcAAAAASUVORK5CYII=";

    private static float safeListSwipeY(View filterScroll, ViewGroup pager, Context ctx) {
        float lower = (filterScroll.getVisibility() == View.VISIBLE
                ? filterScroll.getTop() + filterScroll.getHeight() : dp(ctx, 16)) + dp(ctx, 8);
        float upper = pager.getHeight() - dp(ctx, 118);
        if (upper <= lower) return Math.max(dp(ctx, 20), lower * 0.5f);
        return (lower + upper) * 0.5f;
    }

    private static java.io.File writeSamplePng(Context ctx, String name) throws Exception {
        String b64 = PNG_320_180_B64;
        byte[] bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
        java.io.File f = new java.io.File(ctx.getCacheDir(), name);
        java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
        fos.write(bytes);
        fos.close();
        return f;
    }

    private static MotionEvent ev(long downTime, long eventTime, int action, float x, float y) {
        return MotionEvent.obtain(downTime, eventTime, action, x, y, 0);
    }

    @Test
    public void testKeyboardDismissKeepsQueryAndLayeredBack() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        EditText search = (EditText) field(act, "search");
        View cancelBtn = (View) field(act, "cancelBtn");

        // 点击搜索框弹出键盘：进入搜索输入态，显示取消按钮
        search.requestFocus();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(search.hasFocus());
        assertEquals("键盘弹出时取消按钮应可见", View.VISIBLE, cancelBtn.getVisibility());

        // 输入搜索词并等待防抖生效
        search.setText("JA1");
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600, TimeUnit.MILLISECONDS);
        assertEquals("JA1", field(act, "query"));

        // 键盘弹出 -> 用户手势下滑/按键收起键盘：应自动退出搜索输入态，但保留搜索词与过滤
        act.onImeVisibility(true);
        act.onImeVisibility(false);
        assertFalse("键盘收起后搜索框不应继续保持输入焦点", search.hasFocus());
        assertEquals("键盘收起后“取消”按钮应自动隐藏，无需手动点取消", View.GONE, cancelBtn.getVisibility());
        assertEquals("收起键盘不得误清空已输入的搜索词", "JA1", search.getText().toString());
        assertEquals("收起键盘应保留搜索过滤结果", "JA1", field(act, "query"));

        // 分层返回：第一次按返回只收键盘保词；第二次返回清空搜索过滤；第三次正常退出 Activity
        search.requestFocus();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        act.onBackPressed();
        assertFalse(act.isFinishing());
        assertFalse(search.hasFocus());
        assertEquals("第一次返回只应收起键盘，不清除搜索词", "JA1", field(act, "query"));
        assertEquals(View.GONE, cancelBtn.getVisibility());

        act.onBackPressed();
        assertFalse(act.isFinishing());
        assertEquals("", field(act, "query"));
        assertEquals(0, search.getText().length());

        act.onBackPressed();
        assertTrue("无焦点且无搜索过滤时第三次返回正常退出", act.isFinishing());
        mc.pause().stop().destroy();
    }

    @Test
    @org.robolectric.annotation.Config(sdk = 34, manifest = Config.NONE, qualifiers = "w393dp-h800dp")
    public void testMainPagesHorizontalSwipeWithFollowAndRebound() throws Exception {
        // 种入不同波段的卡片，让筛选胶囊自然处于可见状态，模拟真实有卡列表场景
        String[] bands = {"20m", "40m", "15m"};
        for (int i = 0; i < bands.length; i++) {
            QslCard c = new QslCard();
            c.callsign = "BA1SW" + i;
            c.type = 0;
            c.band = bands[i];
            c.mode = "SSB";
            c.date = System.currentTimeMillis();
            db.insert(c);
        }
        Motion.testAnimatorScale = 1f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
        MainActivity act = mc.get();
        ViewGroup pager = (ViewGroup) field(act, "pagerContent");
        View listPage = (View) field(act, "listPage");
        View settingsPage = (View) field(act, "settingsPage");
        View filterScroll = (View) field(act, "filterScroll");
        EditText search = (EditText) field(act, "search");
        FrameLayout[] pills = (FrameLayout[]) field(act, "navPills");

        View decor = act.getWindow().getDecorView();
        int dw = dp(ctx, 393), dh = dp(ctx, 800);
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);
        assertTrue(pager.getWidth() > dp(ctx, 300));
        assertEquals(0, ((Integer) field(act, "page")).intValue());
        search.clearFocus();

        // 第一次：手指左滑，中途验证跟手位移与 Dock 胶囊联动，松手后应切到去卡（page=1）
        float baseY = safeListSwipeY(filterScroll, pager, ctx);
        long t0 = android.os.SystemClock.uptimeMillis();
        float x0 = dp(ctx, 340), x1 = dp(ctx, 30);
        pager.dispatchTouchEvent(ev(t0, t0, MotionEvent.ACTION_DOWN, x0, baseY));
        // 连续多帧横滑：首帧完成拦截交接，后续帧持续跟手
        float[] xs = {dp(ctx, 290), dp(ctx, 240), dp(ctx, 160)};
        long[] ts = {t0 + 35, t0 + 70, t0 + 105};
        for (int k = 0; k < xs.length; k++) {
            pager.dispatchTouchEvent(ev(t0, ts[k], MotionEvent.ACTION_MOVE, xs[k], baseY + dp(ctx, 2)));
        }
        assertTrue("连续横滑拖动中列表必须跟手左移（tx=" + listPage.getTranslationX() + "）",
                listPage.getTranslationX() < -dp(ctx, 30));
        assertTrue("Dock 当前胶囊应随手指向右侧下一 Tab 方向移动", pills[0].getTranslationX() > 0f);
        pager.dispatchTouchEvent(ev(t0, t0 + 140, MotionEvent.ACTION_MOVE, x1, baseY));
        pager.dispatchTouchEvent(ev(t0, t0 + 160, MotionEvent.ACTION_UP, x1, baseY));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);

        assertEquals(1, ((Integer) field(act, "page")).intValue());
        assertEquals(View.VISIBLE, listPage.getVisibility());
        assertEquals(View.GONE, settingsPage.getVisibility());
        assertEquals(0f, listPage.getTranslationX(), 0.5f);
        assertEquals(1f, listPage.getAlpha(), 0.01f);

        // 第二次左滑：去卡 -> 通联日志（page=PAGE_LOG）
        baseY = safeListSwipeY(filterScroll, pager, ctx);
        long t1 = android.os.SystemClock.uptimeMillis() + 100;
        pager.dispatchTouchEvent(ev(t1, t1, MotionEvent.ACTION_DOWN, x0, baseY));
        pager.dispatchTouchEvent(ev(t1, t1 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 230), baseY));
        pager.dispatchTouchEvent(ev(t1, t1 + 80, MotionEvent.ACTION_MOVE, dp(ctx, 120), baseY));
        pager.dispatchTouchEvent(ev(t1, t1 + 160, MotionEvent.ACTION_UP, x1, baseY));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        assertEquals("横滑左滑第二次应从去卡切到通联日志", MainActivity.PAGE_LOG,
                ((Integer) field(act, "page")).intValue());
        View logPanelView = (View) field(act, "logPanel");
        assertEquals(View.VISIBLE, logPanelView.getVisibility());
        assertEquals(View.GONE, settingsPage.getVisibility());
        assertEquals(View.GONE, listPage.getVisibility());

        // 第三次左滑：从通联日志下方列表区（取录入卡底部与底部 Dock 排除线之间的实测安全区中点）滑向设置页
        View decorForLog = act.getWindow().getDecorView();
        decorForLog.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decorForLog.layout(0, 0, dw, dh);
        View entryV = ((QsoLogPanel) logPanelView).getEntryCardView();
        float topSafe = entryV.getBottom() + dp(ctx, 12);
        float botSafe = pager.getHeight() - dp(ctx, 114);
        assertTrue("日志录入卡与 Dock 之间应留有可横滑区域 (density=" + ctx.getResources().getDisplayMetrics().density
                + ", dw=" + dw + ", dh=" + dh + ", pagerH=" + pager.getHeight()
                + ", logH=" + logPanelView.getHeight() + ", entryH=" + entryV.getHeight()
                + ", top=" + topSafe + ", bot=" + botSafe + ")", botSafe > topSafe);
        float logListY = (topSafe + botSafe) * 0.5f;
        long t1b = android.os.SystemClock.uptimeMillis() + 2200;
        pager.dispatchTouchEvent(ev(t1b, t1b, MotionEvent.ACTION_DOWN, x0, logListY));
        pager.dispatchTouchEvent(ev(t1b, t1b + 40, MotionEvent.ACTION_MOVE, dp(ctx, 230), logListY));
        pager.dispatchTouchEvent(ev(t1b, t1b + 80, MotionEvent.ACTION_MOVE, dp(ctx, 120), logListY));
        pager.dispatchTouchEvent(ev(t1b, t1b + 160, MotionEvent.ACTION_UP, x1, logListY));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        assertEquals("横滑左滑第三次应从通联日志切到设置", MainActivity.PAGE_SETTINGS,
                ((Integer) field(act, "page")).intValue());
        assertEquals(View.VISIBLE, settingsPage.getVisibility());
        assertEquals(View.GONE, logPanelView.getVisibility());

        // 最右页（设置页）继续左滑触发橡皮筋阻尼并回弹归位，不越界
        long t1c = android.os.SystemClock.uptimeMillis() + 4500;
        pager.dispatchTouchEvent(ev(t1c, t1c, MotionEvent.ACTION_DOWN, x0, logListY));
        pager.dispatchTouchEvent(ev(t1c, t1c + 50, MotionEvent.ACTION_MOVE, dp(ctx, 180), logListY));
        pager.dispatchTouchEvent(ev(t1c, t1c + 100, MotionEvent.ACTION_MOVE, dp(ctx, 40), logListY));
        assertTrue("设置页为最右页向左拖动应阻尼受限", Math.abs(settingsPage.getTranslationX()) < dp(ctx, 90));
        pager.dispatchTouchEvent(ev(t1c, t1c + 160, MotionEvent.ACTION_UP, dp(ctx, 40), logListY));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        assertEquals(MainActivity.PAGE_SETTINGS, ((Integer) field(act, "page")).intValue());
        assertEquals(0f, settingsPage.getTranslationX(), 1.5f);

        // 右滑三次回到来卡（设置 -> 通联 -> 去卡 -> 来卡）；每步按当前可见页实时计算安全横滑 y
        for (int i = 0; i < 3; i++) {
            int curPage = ((Integer) field(act, "page")).intValue();
            float swipeY = safeListSwipeY(filterScroll, pager, ctx);
            if (curPage == MainActivity.PAGE_LOG) {
                float tSafe = ((QsoLogPanel) logPanelView).getEntryCardView().getBottom() + dp(ctx, 12);
                float bSafe = pager.getHeight() - dp(ctx, 114);
                swipeY = bSafe > tSafe ? (tSafe + bSafe) * 0.5f : safeListSwipeY(filterScroll, pager, ctx);
            }
            long t2 = android.os.SystemClock.uptimeMillis() + 7000 + i * 2000;
            float sx = dp(ctx, 35), ex = dp(ctx, 345);
            pager.dispatchTouchEvent(ev(t2, t2, MotionEvent.ACTION_DOWN, sx, swipeY));
            pager.dispatchTouchEvent(ev(t2, t2 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 90), swipeY));
            pager.dispatchTouchEvent(ev(t2, t2 + 90, MotionEvent.ACTION_MOVE, dp(ctx, 200), swipeY));
            pager.dispatchTouchEvent(ev(t2, t2 + 160, MotionEvent.ACTION_UP, ex, swipeY));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        }
        assertEquals(0, ((Integer) field(act, "page")).intValue());
        assertEquals(View.VISIBLE, listPage.getVisibility());

        // 边界与回弹：开启动画验证橡皮筋阻尼与弹簧回弹归位；来卡页最左页继续右滑不越界
        Motion.testAnimatorScale = 1f;
        baseY = safeListSwipeY(filterScroll, pager, ctx);
        long t3 = android.os.SystemClock.uptimeMillis() + 5000;
        pager.dispatchTouchEvent(ev(t3, t3, MotionEvent.ACTION_DOWN, dp(ctx, 40), baseY));
        pager.dispatchTouchEvent(ev(t3, t3 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 140), baseY));
        pager.dispatchTouchEvent(ev(t3, t3 + 100, MotionEvent.ACTION_MOVE, dp(ctx, 320), baseY));
        assertTrue("最左页向右橡皮筋拉动位移应被阻尼限制", Math.abs(listPage.getTranslationX()) < dp(ctx, 90));
        pager.dispatchTouchEvent(ev(t3, t3 + 160, MotionEvent.ACTION_UP, dp(ctx, 320), baseY));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1200, TimeUnit.MILLISECONDS);
        assertEquals(0, ((Integer) field(act, "page")).intValue());
        assertEquals(0f, listPage.getTranslationX(), 1.5f);
        assertEquals(1f, listPage.getAlpha(), 0.01f);

        // 微小左滑回弹（位移小且慢）
        baseY = safeListSwipeY(filterScroll, pager, ctx);
        pager.dispatchTouchEvent(ev(t3 + 500, t3 + 500, MotionEvent.ACTION_DOWN, dp(ctx, 200), baseY));
        pager.dispatchTouchEvent(ev(t3 + 500, t3 + 640, MotionEvent.ACTION_MOVE, dp(ctx, 195), baseY));
        pager.dispatchTouchEvent(ev(t3 + 500, t3 + 680, MotionEvent.ACTION_MOVE, dp(ctx, 192), baseY));
        pager.dispatchTouchEvent(ev(t3 + 500, t3 + 720, MotionEvent.ACTION_UP, dp(ctx, 188), baseY));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(800, TimeUnit.MILLISECONDS);
        assertEquals("微小滑动不应误翻页", 0, ((Integer) field(act, "page")).intValue());
        assertEquals(0f, listPage.getTranslationX(), 1f);

        // 横向筛选栏上的横滑应留给筛选胶囊自身滚动
        assertEquals("有卡数据下横向筛选栏应可见", View.VISIBLE, filterScroll.getVisibility());
        assertTrue(filterScroll.getHeight() > 0);
        float fy = filterScroll.getTop() + listPage.getTop() + filterScroll.getHeight() * 0.5f;
        long t4 = t3 + 2000;
        pager.dispatchTouchEvent(ev(t4, t4, MotionEvent.ACTION_DOWN, dp(ctx, 320), fy));
        pager.dispatchTouchEvent(ev(t4, t4 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 220), fy));
        pager.dispatchTouchEvent(ev(t4, t4 + 80, MotionEvent.ACTION_MOVE, dp(ctx, 40), fy));
        pager.dispatchTouchEvent(ev(t4, t4 + 120, MotionEvent.ACTION_UP, dp(ctx, 40), fy));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("从筛选栏起手的横滑不得触发主页面翻页", 0, ((Integer) field(act, "page")).intValue());

        // 搜索聚焦输入态禁止横滑误切换
        baseY = safeListSwipeY(filterScroll, pager, ctx);
        search.requestFocus();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        long t5 = t4 + 1000;
        pager.dispatchTouchEvent(ev(t5, t5, MotionEvent.ACTION_DOWN, dp(ctx, 340), baseY));
        pager.dispatchTouchEvent(ev(t5, t5 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 180), baseY));
        pager.dispatchTouchEvent(ev(t5, t5 + 80, MotionEvent.ACTION_MOVE, dp(ctx, 30), baseY));
        pager.dispatchTouchEvent(ev(t5, t5 + 120, MotionEvent.ACTION_UP, dp(ctx, 30), baseY));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("搜索输入聚焦时横滑不得切换页面", 0, ((Integer) field(act, "page")).intValue());
        mc.pause().stop().destroy();
    }

    @Test
    public void testImageViewerInfoPanelShowsImageAndCardDetails() throws Exception {
        Motion.testAnimatorScale = 0f;
        java.io.File photo = writeSamplePng(ctx, "qsl_info_card_front.png");
        java.io.File orphan = writeSamplePng(ctx, "unlinked_external.png");

        QslCard card = new QslCard();
        card.callsign = "DL1DATA";
        card.type = 0;
        card.band = "20m";
        card.mode = "FT8";
        card.freq = "14.074";
        card.qth = "Berlin";
        card.gridsquare = "JO62";
        card.rstSent = "599";
        card.rstRcvd = "579";
        card.date = System.currentTimeMillis();
        card.timeOn = "08:30";
        card.frontPath = photo.getAbsolutePath();
        long id = db.insert(card);
        assertTrue(id > 0);

        ArrayList<String> paths = new ArrayList<>();
        paths.add(photo.getAbsolutePath());
        paths.add(orphan.getAbsolutePath());

        Intent vi = new Intent(ctx, ImageViewerActivity.class);
        vi.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        vi.putExtra(ImageViewerActivity.EXTRA_INDEX, 0);
        ActivityController<ImageViewerActivity> vc = Robolectric.buildActivity(ImageViewerActivity.class, vi).setup();
        ImageViewerActivity vact = vc.get();

        View infoBtn = (View) field(vact, "infoBtn");
        assertNotNull("大图查看器右上角应有详情按钮", infoBtn);
        assertEquals("图片详情", infoBtn.getContentDescription());

        // 布局后验证按钮确实位于右上角区域
        View decor = vact.getWindow().getDecorView();
        int dw = dp(ctx, 393), dh = dp(ctx, 800);
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);
        View rootFrame = (View) field(vact, "image");
        int rootW = rootFrame.getParent() instanceof View ? ((View) rootFrame.getParent()).getWidth() : dw;
        assertTrue("详情按钮位于屏幕右半侧偏右上方", infoBtn.getLeft() > rootW * 0.6f && infoBtn.getTop() < dp(ctx, 80));

        infoBtn.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dlg);
        assertTrue(dlg.isShowing());
        View dialogContent = dlg.getWindow().getDecorView();

        // 文件信息：尺寸、格式、文件名；卡片信息：呼号、波段模式、频率、网格、信号报告
        assertNotNull(findTextContains(dialogContent, "qsl_info_card_front.png"));
        assertNotNull("应展示真实像素宽高 320 × 180", findTextContains(dialogContent, "320 × 180"));
        assertNotNull("应展示图片格式", findTextContains(dialogContent, "PNG"));
        assertNotNull(findTextContains(dialogContent, "DL1DATA"));
        assertNotNull(findTextContains(dialogContent, "20m"));
        assertNotNull(findTextContains(dialogContent, "14.074"));
        assertNotNull(findTextContains(dialogContent, "JO62"));
        assertNotNull(findTextContains(dialogContent, "579"));
        dlg.dismiss();

        // 第二张图未关联任何卡片：应安全显示文件信息并给出友好未关联说明，不崩溃
        Intent vi2 = new Intent(ctx, ImageViewerActivity.class);
        vi2.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        vi2.putExtra(ImageViewerActivity.EXTRA_INDEX, 1);
        ActivityController<ImageViewerActivity> vc2 = Robolectric.buildActivity(ImageViewerActivity.class, vi2).setup();
        ImageViewerActivity vact2 = vc2.get();
        ((View) field(vact2, "infoBtn")).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dlg2 = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dlg2);
        assertTrue(dlg2.isShowing());
        View c2 = dlg2.getWindow().getDecorView();
        assertNotNull(findTextContains(c2, "unlinked_external.png"));
        assertNotNull(findTextContains(c2, "未匹配到本应用内的卡片记录"));
        dlg2.dismiss();

        vc.pause().stop().destroy();
        vc2.pause().stop().destroy();
    }

    @Test
    public void testPrivacyAgreementRemovesQrzAndPolishesClauses() throws Exception {
        Field f = AgreementActivity.class.getDeclaredField("AGREEMENT");
        f.setAccessible(true);
        String text = (String) f.get(null);
        assertNotNull(text);
        assertFalse("隐私政策正文中不得再包含 QRZ 字样", text.toLowerCase(java.util.Locale.US).contains("qrz"));
        assertFalse(text.contains("qrz.com"));
        assertTrue("修正原文错别字“未经营者许可”为“未经作者许可”", text.contains("未经作者许可") && !text.contains("未经营者许可"));
        assertTrue(text.contains("二、数据与隐私") && text.contains("纯本地存储") && text.contains("第三方统计") && text.contains("INTERNET"));
        assertTrue(text.contains("ADIF") && text.contains("更新日期：2027年"));

        ActivityController<AgreementActivity> ac = Robolectric.buildActivity(AgreementActivity.class).setup();
        View root = ac.get().getWindow().getDecorView();
        assertNotNull(findByText(root, "同意并继续"));
        assertNull("协议页 UI 展示文本中不应出现 QRZ 链接", findTextContains(root, "qrz.com"));
        assertNull(findTextContains(root, "QRZ"));
        assertNotNull(findTextContains(root, "纯本地存储"));
        ac.pause().stop().destroy();
    }

    @Test
    public void testDetailEntranceStaggerAndStatePulseSettle() throws Exception {
        QslCard c = new QslCard();
        c.callsign = "W1MOT";
        c.type = 1;
        c.band = "40m";
        c.mode = "CW";
        c.date = System.currentTimeMillis();
        long id = db.insert(c);

        Motion.testAnimatorScale = 1f;
        Intent di = new Intent(ctx, CardDetailActivity.class);
        di.putExtra("id", id);
        ActivityController<CardDetailActivity> dc = Robolectric.buildActivity(CardDetailActivity.class, di).setup();
        CardDetailActivity act = dc.get();
        ViewGroup content = (ViewGroup) field(act, "content");
        View bottomBar = (View) field(act, "bottomBar");
        assertTrue(content.getChildCount() >= 2);

        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2000, TimeUnit.MILLISECONDS);
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            assertEquals("首屏错落浮现结束后卡片 alpha 必须为 1", 1f, child.getAlpha(), 0.01f);
            assertEquals("首屏错落浮现结束后位移必须归零", 0f, child.getTranslationY(), 1.5f);
            assertEquals(1f, child.getScaleX(), 0.01f);
        }
        assertEquals(1f, bottomBar.getAlpha(), 0.01f);
        assertEquals(0f, bottomBar.getTranslationY(), 1f);

        // 点击底部状态操作触发重新 render + 状态确认脉冲：二次渲染不重播入场闪烁，脉冲结束后缩放归 1
        View btn = findByText(bottomBar, "标记已寄出");
        assertNotNull(btn);
        btn.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1200, TimeUnit.MILLISECONDS);
        assertTrue(db.get(id).sent);
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            assertEquals("二次 render 卡片不得残留半透明或位移", 1f, child.getAlpha(), 0.01f);
            assertEquals(0f, child.getTranslationY(), 1f);
        }
        View bar2 = (View) field(act, "bottomBar");
        assertEquals(1f, bar2.getAlpha(), 0.01f);
        View newPrimary = findByText(bar2, "标记已回卡");
        assertNotNull(newPrimary);
        assertEquals("确认脉冲结束后按钮缩放必须归 1", 1f, newPrimary.getScaleX(), 0.01f);
        dc.pause().stop().destroy();

        // 关闭动画模式：首屏与重绘全部立即落准，不留透明或位移
        Motion.testAnimatorScale = 0f;
        ActivityController<CardDetailActivity> dc2 = Robolectric.buildActivity(CardDetailActivity.class, di).setup();
        ViewGroup content2 = (ViewGroup) field(dc2.get(), "content");
        for (int i = 0; i < content2.getChildCount(); i++) {
            assertEquals(1f, content2.getChildAt(i).getAlpha(), 0f);
            assertEquals(0f, content2.getChildAt(i).getTranslationY(), 0f);
        }
        dc2.pause().stop().destroy();
    }


    /** 模拟 Activity.recreate 对 uiMode 的重置效果并记录调用次数，验证开关分支精确触发。 */
    public static class RecordingActivity extends Activity {
        int recreateCalls;

        @Override
        public void recreate() {
            recreateCalls++;
            int m = ThemeMode.get(this);
            boolean dark = (m == ThemeMode.DARK) || (m == ThemeMode.SYSTEM && ThemeMode.systemIsDark(this));
            Configuration cfg = new Configuration(getResources().getConfiguration());
            cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | (dark ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
            getResources().updateConfiguration(cfg, getResources().getDisplayMetrics());
        }
    }

    @Test
    public void testThemeSegmentControlAndPersistence() throws Exception {
        Intent intent = new Intent(ctx, MainActivity.class);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, intent).setup();
        try {
            MainActivity act = c.get();
            assertEquals(ThemeMode.SYSTEM, ThemeMode.get(ctx));
            Method selectPage = MainActivity.class.getDeclaredMethod("selectPage", int.class);
            selectPage.setAccessible(true);
            selectPage.invoke(act, MainActivity.PAGE_SETTINGS);
            assertEquals(MainActivity.PAGE_SETTINGS, ((Integer) field(act, "page")).intValue());
            View settingsPage = (View) field(act, "settingsPage");
            assertEquals(View.VISIBLE, settingsPage.getVisibility());

            SettingsPanel panel = (SettingsPanel) field(act, "panel");
            assertNotNull("设置页应有外观分组标题", findByText(panel, "外观"));
            assertNotNull("设置页应有外观主题标签", findByText(panel, "外观主题"));

            Field tf = SettingsPanel.class.getDeclaredField("themeSegs");
            tf.setAccessible(true);
            TextView[] segs = (TextView[]) tf.get(panel);
            assertNotNull(segs);
            assertEquals(3, segs.length);
            assertEquals("跟随系统", segs[0].getText().toString());
            assertEquals("浅色模式", segs[1].getText().toString());
            assertEquals("深色模式", segs[2].getText().toString());

            Palette pal = new Palette(act);
            assertTrue("默认选中跟随系统分段（主色文字）", pal.accent == segs[0].getCurrentTextColor());
            assertTrue("未选中的深色分段为次色文字", pal.sub == segs[2].getCurrentTextColor());
            assertTrue("默认跟随系统分段 setSelected(true)", segs[0].isSelected());
            assertFalse(segs[2].isSelected());

            TextView badge = (TextView) field(panel, "themeNowBadge");
            assertEquals(ThemeMode.systemIsDark(ctx) ? "当前为深色" : "当前为浅色",
                    badge.getText().toString());
            assertTrue(ThemeMode.shortLabel(ThemeMode.DARK).equals("深色模式"));
        } finally {
            ThemeMode.set(ctx, ThemeMode.SYSTEM);
            c.pause().stop().destroy();
        }
    }

    @Test
    public void testThemeWrapInjectsUiModeAcrossActivitiesAndSystemBars() throws Exception {
        // 保持原配置以便测试后完整还原
        Configuration orig = new Configuration(ctx.getResources().getConfiguration());
        try {
            Configuration lightSys = new Configuration(orig);
            lightSys.uiMode = (lightSys.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | Configuration.UI_MODE_NIGHT_NO;
            ctx.getResources().updateConfiguration(lightSys, ctx.getResources().getDisplayMetrics());
            assertFalse("本用例基线系统为浅色", ThemeMode.systemIsDark(ctx));

            // 1) SYSTEM 原样返回不包装，确保系统配置可自然热更新
            ThemeMode.set(ctx, ThemeMode.SYSTEM);
            assertSame(ctx, ThemeMode.wrapContext(ctx));

            // 2) DARK 包装后 uiMode / Palette / 边界配置保持正确
            ThemeMode.set(ctx, ThemeMode.DARK);
            Context darkCtx = ThemeMode.wrapContext(ctx);
            assertNotSame(ctx, darkCtx);
            assertEquals(Configuration.UI_MODE_NIGHT_YES,
                    darkCtx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            assertEquals(orig.densityDpi, darkCtx.getResources().getConfiguration().densityDpi);
            Palette darkPal = new Palette(darkCtx);
            assertTrue(darkPal.dark);
            assertEquals(0xFF0C0F16, darkPal.bg);
            assertEquals(0xFF4C94FF, darkPal.accent);

            // 3) LIGHT 包装强制浅色，即便系统被切到深色也仍是浅色
            Configuration darkSys = new Configuration(ctx.getResources().getConfiguration());
            darkSys.uiMode = (darkSys.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | Configuration.UI_MODE_NIGHT_YES;
            ctx.getResources().updateConfiguration(darkSys, ctx.getResources().getDisplayMetrics());
            assertTrue("当前系统为深色", ThemeMode.systemIsDark(ctx));
            assertTrue("DARK 下 isDarkEffective 为 true", ThemeMode.isDarkEffective(ctx, ThemeMode.DARK));
            assertFalse("LIGHT 下 isDarkEffective 强制 false", ThemeMode.isDarkEffective(ctx, ThemeMode.LIGHT));

            ThemeMode.set(ctx, ThemeMode.LIGHT);
            Context lightCtx = ThemeMode.wrapContext(ctx);
            assertEquals(Configuration.UI_MODE_NIGHT_NO,
                    lightCtx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            Palette lightPal = new Palette(lightCtx);
            assertFalse(lightPal.dark);
            assertEquals(0xFFF3F6FB, lightPal.bg);

            // 4) 真实 Activity 启动（BasePage.attachBaseContext 生效）：协议页、关于页、主页都跟随强制浅色
            ActivityController<AgreementActivity> cA = Robolectric.buildActivity(AgreementActivity.class).setup();
            ActivityController<AboutActivity> cB = Robolectric.buildActivity(AboutActivity.class).setup();
            ActivityController<MainActivity> cM = Robolectric.buildActivity(MainActivity.class).setup();
            try {
                assertTrue(cA.get() instanceof BasePage);
                assertTrue(cB.get() instanceof BasePage);
                assertTrue(cM.get() instanceof BasePage);
                for (Activity a : new Activity[]{cA.get(), cB.get(), cM.get()}) {
                    assertEquals("Activity resources uiMode 应为强制浅色", Configuration.UI_MODE_NIGHT_NO,
                            a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                    assertFalse(new Palette(a).dark);
                    assertEquals("浅色状态栏底色", 0xFFF3F6FB, a.getWindow().getStatusBarColor());
                    assertTrue("浅色状态栏字色标志 LIGHT_STATUS_BAR 已开启",
                            (a.getWindow().getDecorView().getSystemUiVisibility()
                                    & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0);
                }

                // 切到强制深色重新创建 Activity（系统仍是深色也一致，随后把系统改浅验证强制深色不受系统影响）
                ThemeMode.set(ctx, ThemeMode.DARK);
                ActivityController<MainActivity> cM2 = Robolectric.buildActivity(MainActivity.class).setup();
                try {
                    MainActivity a2 = cM2.get();
                    Palette p2 = (Palette) field(a2, "p");
                    assertTrue("MainActivity 内 p 为深色 Palette", p2.dark);
                    assertEquals(Configuration.UI_MODE_NIGHT_YES,
                            a2.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                    assertEquals(0xFF0C0F16, a2.getWindow().getStatusBarColor());
                    assertEquals(0, a2.getWindow().getDecorView().getSystemUiVisibility()
                            & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
                } finally {
                    cM2.pause().stop().destroy();
                }
            } finally {
                cA.pause().stop().destroy();
                cB.pause().stop().destroy();
                cM.pause().stop().destroy();
            }
        } finally {
            ThemeMode.set(ctx, ThemeMode.SYSTEM);
            ctx.getResources().updateConfiguration(orig, ctx.getResources().getDisplayMetrics());
        }
    }

    @Test
    public void testThemeSwitchRecreateBranchesAndPageRetention() throws Exception {
        Configuration orig = new Configuration(ctx.getResources().getConfiguration());
        ActivityController<RecordingActivity> rc = null;
        ActivityController<MainActivity> c1 = null, c2 = null;
        try {
            // 基线：系统固定为浅色
            Configuration lightSys = new Configuration(orig);
            lightSys.uiMode = (lightSys.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | Configuration.UI_MODE_NIGHT_NO;
            ctx.getResources().updateConfiguration(lightSys, ctx.getResources().getDisplayMetrics());
            ThemeMode.set(ctx, ThemeMode.SYSTEM);

            rc = Robolectric.buildActivity(RecordingActivity.class).setup();
            RecordingActivity act = rc.get();
            SettingsPanel panel = new SettingsPanel(act, new Palette(act));
            act.setContentView(panel);
            act.getResources().updateConfiguration(lightSys, act.getResources().getDisplayMetrics());
            // 让 act 的配置处于 SYSTEM 浅色初态（不继承上面可能污染的配置）
            Configuration actCfg = new Configuration(act.getResources().getConfiguration());
            actCfg.uiMode = (actCfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
            act.getResources().updateConfiguration(actCfg, act.getResources().getDisplayMetrics());

            assertEquals(0, act.recreateCalls);
            // 切深色：有效深浅色改变 → recreate 1 次，主题持久化并立即更新选中态
            panel.applyThemeMode(ThemeMode.DARK);
            assertEquals(1, act.recreateCalls);
            assertEquals(ThemeMode.DARK, ThemeMode.get(ctx));
            assertEquals(2, ctx.getSharedPreferences("qsl_theme", Context.MODE_PRIVATE).getInt("mode", -1));
            assertEquals(0xFF0C0F16, ThemeMode.targetWindowBg(act, ThemeMode.DARK));
            assertEquals(0xFFF3F6FB, ThemeMode.targetWindowBg(act, ThemeMode.LIGHT));
            Field tf = SettingsPanel.class.getDeclaredField("themeSegs");
            tf.setAccessible(true);
            TextView[] segs = (TextView[]) tf.get(panel);
            assertTrue(segs[2].isSelected());
            assertFalse(segs[0].isSelected());

            // 重复点同一档：不重复保存、不再 recreate
            panel.applyThemeMode(ThemeMode.DARK);
            assertEquals(1, act.recreateCalls);

            // 系统改成深色但当前选 LIGHT（固定浅色）再选 SYSTEM（跟随系统→深色）：有效浅色→深色仍需 recreate
            ThemeMode.set(ctx, ThemeMode.LIGHT);
            panel.applyThemeMode(ThemeMode.LIGHT); // 同模式早退，recreateCalls 不变
            assertEquals(1, act.recreateCalls);

            // 先把偏好切回 SYSTEM（模拟另一个上下文设置）并同步 act 到深色后再切 DARK：已同为深色，不应多余重建
            ThemeMode.set(ctx, ThemeMode.SYSTEM);
            Configuration darkCfg = new Configuration(act.getResources().getConfiguration());
            darkCfg.uiMode = (darkCfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
            ctx.getResources().updateConfiguration(darkCfg, ctx.getResources().getDisplayMetrics());
            act.getResources().updateConfiguration(darkCfg, act.getResources().getDisplayMetrics());
            assertEquals(ThemeMode.SYSTEM, ThemeMode.get(ctx));
            panel.applyThemeMode(ThemeMode.DARK);
            assertEquals("已经是深色且目标是深色时无需重建", 1, act.recreateCalls);
            assertEquals(ThemeMode.DARK, ThemeMode.get(ctx));
            assertEquals("当前为深色", ((TextView) field(panel, "themeNowBadge")).getText().toString());

            // 真实 MainActivity：设置页（page=2）在 recreate/重建后能恢复页码与滚动位置，并换上新 Palette
            ThemeMode.set(ctx, ThemeMode.DARK);
            ctx.getResources().updateConfiguration(lightSys, ctx.getResources().getDisplayMetrics());
            Intent intent = new Intent(ctx, MainActivity.class);
            c1 = Robolectric.buildActivity(MainActivity.class, intent).setup();
            MainActivity a1 = c1.get();
            assertTrue("持久化为深色后，即便系统浅色主页也是深色",
                    ((Palette) field(a1, "p")).dark);
            Method selectPage = MainActivity.class.getDeclaredMethod("selectPage", int.class);
            selectPage.setAccessible(true);
            selectPage.invoke(a1, MainActivity.PAGE_SETTINGS);

            View decor1 = a1.getWindow().getDecorView();
            int dw = dp(ctx, 393), dh = dp(ctx, 800);
            decor1.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
            decor1.layout(0, 0, dw, dh);
            ScrollView settingsSv = (ScrollView) field(a1, "settingsPage");
            settingsSv.scrollTo(0, dp(ctx, 120));
            assertTrue("设置页带外观卡后内容超出视口可滚动，scrollY>0", settingsSv.getScrollY() > 0);
            int savedScroll = settingsSv.getScrollY();

            android.os.Bundle state = new android.os.Bundle();
            c1.saveInstanceState(state);
            assertEquals(MainActivity.PAGE_SETTINGS, state.getInt("main_page"));
            assertEquals(savedScroll, state.getInt("settings_scroll"));
            c1.pause().stop().destroy();
            c1 = null;

            // 模拟切浅色后重建：仍留在设置页并恢复滚动位置
            ThemeMode.set(ctx, ThemeMode.LIGHT);
            c2 = Robolectric.buildActivity(MainActivity.class, intent).create(state).start().postCreate(state).resume().visible();
            MainActivity a2 = c2.get();
            assertEquals(MainActivity.PAGE_SETTINGS, ((Integer) field(a2, "page")).intValue());
            assertEquals(View.VISIBLE, ((View) field(a2, "settingsPage")).getVisibility());
            assertFalse("重建后 p 已切为浅色 Palette", ((Palette) field(a2, "p")).dark);

            View decor2 = a2.getWindow().getDecorView();
            decor2.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
            decor2.layout(0, 0, dw, dh);
            ((ScrollView) field(a2, "settingsPage")).getViewTreeObserver().dispatchOnGlobalLayout();
            assertEquals(savedScroll, ((ScrollView) field(a2, "settingsPage")).getScrollY());
        } finally {
            ThemeMode.set(ctx, ThemeMode.SYSTEM);
            ctx.getResources().updateConfiguration(orig, ctx.getResources().getDisplayMetrics());
            if (rc != null) rc.pause().stop().destroy();
            if (c1 != null) c1.pause().stop().destroy();
            if (c2 != null) c2.pause().stop().destroy();
        }
    }


    // ===================== 09 轮：物理横滑、动效去瞬跳与全局 Bug 修复回归 =====================

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static void pumpUntil(long timeoutMs, Check cond) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (cond.ok()) return;
            Thread.sleep(40L);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("等待条件在限定时间内未满足", cond.ok());
    }

    private interface Check { boolean ok(); }

    @Test
    public void testThumbLoaderCacheKeyCollisionProofAndPoolShutdown() throws Exception {
        java.io.File f = new java.io.File(ctx.getCacheDir(), "thumb_key_test.jpg");
        java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
        fos.write(new byte[]{1, 2, 3});
        fos.close();
        f.setLastModified(1700000000000L);
        String k1 = ThumbLoader.makeKey(f.getAbsolutePath(), 320);
        fos = new java.io.FileOutputStream(f);
        fos.write(new byte[]{4, 5, 6, 7});
        fos.close();
        f.setLastModified(1700000100000L);
        String k2 = ThumbLoader.makeKey(f.getAbsolutePath(), 320);
        assertFalse("同路径文件被替换（修改时间/长度变化）后缓存键必须改变", k1.equals(k2));

        // Java 经典 hashCode 碰撞 "Aa" 与 "BB"：int 哈希相同，但 MD5 缓存文件名必须不同
        assertEquals("Aa".hashCode(), "BB".hashCode());
        assertFalse("MD5 文件名必须区分哈希碰撞字符串",
                ThumbLoader.hashFileName("Aa").equals(ThumbLoader.hashFileName("BB")));
        assertTrue(ThumbLoader.hashFileName(k1).endsWith(".jpg"));
        assertEquals(36, ThumbLoader.hashFileName(k1).length());

        ThumbLoader tl = new ThumbLoader(ctx);
        tl.shutdown();
        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        tl.load(f.getAbsolutePath(), 320, iv); // 关闭后调用不得抛 RejectedExecutionException
        assertNotNull(iv.getTag());

        QslCard c = new QslCard();
        c.type = 0; c.callsign = "BA1POOL"; c.date = System.currentTimeMillis();
        long cid = db.insert(c);

        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        ThumbLoader tMain = (ThumbLoader) field(mc.get(), "thumbs");
        mc.pause().stop().destroy();
        assertTrue("MainActivity 销毁后 ThumbLoader 线程池必须 shutdown",
                ((java.util.concurrent.ExecutorService) field(tMain, "pool")).isShutdown());

        Intent di = new Intent(ctx, CardDetailActivity.class);
        di.putExtra(CardDetailActivity.EXTRA_ID, cid);
        ActivityController<CardDetailActivity> dc = Robolectric.buildActivity(CardDetailActivity.class, di).setup();
        ThumbLoader tDet = (ThumbLoader) field(dc.get(), "thumbs");
        dc.pause().stop().destroy();
        assertTrue("CardDetailActivity 销毁后 ThumbLoader 线程池必须 shutdown",
                ((java.util.concurrent.ExecutorService) field(tDet, "pool")).isShutdown());

        ActivityController<EditCardActivity> ec = Robolectric.buildActivity(EditCardActivity.class).setup();
        ThumbLoader tEd = (ThumbLoader) field(ec.get(), "thumbs");
        ec.pause().stop().destroy();
        assertTrue("EditCardActivity 销毁后 ThumbLoader 线程池必须 shutdown",
                ((java.util.concurrent.ExecutorService) field(tEd, "pool")).isShutdown());
    }

    @Test
    public void testGlassDrawableShadersReusedAcrossDraws() throws Exception {
        GlassDrawable gd = GlassDrawable.soft(ctx, new Palette(ctx), 22f);
        gd.setBounds(0, 0, 200, 160);
        setField(gd, "pressAlpha", 0.85f);
        Bitmap bmp = Bitmap.createBitmap(200, 160, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        gd.draw(cv);
        Object fill1 = field(gd, "fillShader");
        Object rim1 = field(gd, "rimShader");
        Object glow1 = field(gd, "glowUnitShader");
        assertNotNull(fill1);
        assertNotNull(rim1);
        assertNotNull(glow1);
        for (int i = 0; i < 10; i++) gd.draw(cv);
        assertSame("多次重绘不得重新分配基底渐变 Shader", fill1, field(gd, "fillShader"));
        assertSame("多次重绘不得重新分配高光边 Shader", rim1, field(gd, "rimShader"));
        assertSame("多次重绘不得重新分配光晕径向 Shader", glow1, field(gd, "glowUnitShader"));
    }

    @Test
    public void testMotionPopAndConfirmPulseNoSnapAndSettleOne() throws Exception {
        Motion.testAnimatorScale = 1f;
        View v = new View(ctx);
        v.layout(0, 0, 120, 120);

        v.setScaleX(1f); v.setScaleY(1f);
        Motion.confirmPulse(v);
        // 修复前 confirmPulse 调用瞬间硬设 scale=1.07f 造成第一帧瞬跳；现在从当前 1.0 平滑起步
        assertEquals("confirmPulse 首帧不得瞬跳到 1.07", 1f, v.getScaleX(), 0.005f);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1000, TimeUnit.MILLISECONDS);
        assertEquals("脉冲结束必须精确收敛回 1", 1f, v.getScaleX(), 0.001f);

        v.setScaleX(1f); v.setScaleY(1f);
        Motion.pop(v);
        assertTrue("pop 首帧不得瞬跳到 0.92", v.getScaleX() > 0.99f);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1000, TimeUnit.MILLISECONDS);
        assertEquals(1f, v.getScaleX(), 0.001f);

        Motion.pressFeedback(v, 0.92f);
        v.dispatchTouchEvent(MotionEvent.obtain(10, 10, MotionEvent.ACTION_DOWN, 50, 50, 0));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS);
        Motion.confirmPulse(v);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1200, TimeUnit.MILLISECONDS);
        assertEquals("按压缩放与 confirmPulse 重叠后最终也必须收敛到 1", 1f, v.getScaleX(), 0.01f);

        // 动画开关关闭时同步落到目标值
        Motion.testAnimatorScale = 0f;
        assertFalse(Motion.animationsEnabled(ctx));
        v.setScaleX(0.8f);
        Motion.confirmPulse(v);
        assertEquals(1f, v.getScaleX(), 0.001f);
        Motion.testAnimatorScale = 1f;
        assertTrue("testAnimatorScale 动态切换必须立即生效不被缓存", Motion.animationsEnabled(ctx));

        // 物理横滑插值曲线：无瞬跳、单调、起步比线性快承接甩动惯性、尾段平滑收敛
        android.animation.TimeInterpolator curve = Motion.pagerSettleCurve(0.25f);
        assertEquals(0f, curve.getInterpolation(0f), 0.0001f);
        assertEquals(1f, curve.getInterpolation(1f), 0.0001f);
        float prev = 0f;
        for (int i = 1; i <= 100; i++) {
            float val = curve.getInterpolation(i / 100f);
            assertTrue("插值曲线必须单调不回弹", val >= prev - 1e-5f);
            prev = val;
        }
        assertTrue("横滑曲线前 10% 进度应快于线性以承接手势惯性",
                curve.getInterpolation(0.1f) > 0.1f);
    }

    @Test
    public void testZoomImageViewRecyclesBitmapAndUnzoomedSwipeSwitchesPhoto() {
        ZoomImageView ziv = new ZoomImageView(ctx);
        ziv.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY));
        ziv.layout(0, 0, 400, 300);
        Bitmap b1 = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888);
        Bitmap b2 = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888);
        ziv.setPhoto(b1);
        assertFalse(b1.isRecycled());
        ziv.setPhoto(b2);
        assertTrue("切换大图时必须安全回收上一张 Bitmap", b1.isRecycled());
        assertFalse(b2.isRecycled());

        final int[] fling = {0};
        ziv.setOnPhotoSwipeListener(new ZoomImageView.OnPhotoSwipeListener() {
            @Override
            public void onHorizontalFling(int dir) { fling[0] += dir; }
        });
        long t = 1000L;
        ziv.onTouchEvent(ev(t, t, MotionEvent.ACTION_DOWN, 340, 150));
        ziv.onTouchEvent(ev(t, t + 40, MotionEvent.ACTION_MOVE, 220, 152));
        ziv.onTouchEvent(ev(t, t + 80, MotionEvent.ACTION_UP, 60, 150));
        assertEquals("未放大时向左滑应触发下一张回调", 1, fling[0]);
        ziv.onTouchEvent(ev(t + 200, t + 200, MotionEvent.ACTION_DOWN, 60, 150));
        ziv.onTouchEvent(ev(t + 200, t + 240, MotionEvent.ACTION_MOVE, 180, 150));
        ziv.onTouchEvent(ev(t + 200, t + 280, MotionEvent.ACTION_UP, 340, 150));
        assertEquals("向右滑应触发上一张回调", 0, fling[0]);

        ziv.recycleBitmap();
        assertTrue("页面销毁主动释放位图后 b2 应已回收", b2.isRecycled());
        ziv.setPhoto(null);
    }

    @Test
    public void testImageViewerFailedDecodeClearsOldPhotoAndRecyclesBitmap() throws Exception {
        final java.io.File good = new java.io.File(ctx.getCacheDir(), "viewer_ok_09.png");
        Bitmap gb = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
        java.io.FileOutputStream gfos = new java.io.FileOutputStream(good);
        gb.compress(Bitmap.CompressFormat.PNG, 100, gfos);
        gfos.close();
        gb.recycle();
        // 第二张为不存在的文件（例如原图被系统清理软件删除），或 0 字节空文件
        java.io.File bad = new java.io.File(ctx.getCacheDir(), "viewer_deleted_09.jpg");

        ArrayList<String> paths = new ArrayList<String>();
        paths.add(good.getAbsolutePath());
        paths.add(bad.getAbsolutePath());
        Intent vi = new Intent(ctx, ImageViewerActivity.class);
        vi.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        vi.putExtra(ImageViewerActivity.EXTRA_INDEX, 0);
        final ActivityController<ImageViewerActivity> vc =
                Robolectric.buildActivity(ImageViewerActivity.class, vi).setup();
        final ImageViewerActivity act = vc.get();
        final ZoomImageView ziv = (ZoomImageView) field(act, "image");

        pumpUntil(4000, new Check() {
            public boolean ok() { return ziv.getDrawable() != null; }
        });
        Bitmap firstBmp = ((android.graphics.drawable.BitmapDrawable) ziv.getDrawable()).getBitmap();

        Method showM = ImageViewerActivity.class.getDeclaredMethod("show", int.class, int.class);
        showM.setAccessible(true);
        showM.invoke(act, 1, 1);
        pumpUntil(4000, new Check() {
            public boolean ok() {
                try {
                    TextView c = (TextView) field(act, "counter");
                    return String.valueOf(c.getText()).contains("读取失败");
                } catch (Exception e) {
                    return false;
                }
            }
        });
        assertNull("读取下一张失败时不得继续展示上一张旧照片误导用户", ziv.getDrawable());
        assertTrue("上一张大图位图在切走/清空后必须被回收释放", firstBmp.isRecycled());
        vc.pause().stop().destroy();
    }

    @Test
    public void testEditCardSaveWhileImportingAutoContinuesWithPhotoPreserved() throws Exception {
        final java.io.File png = new java.io.File(ctx.getCacheDir(), "edit_import_race_09.png");
        Bitmap epb = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
        java.io.FileOutputStream efos = new java.io.FileOutputStream(png);
        epb.compress(Bitmap.CompressFormat.PNG, 100, efos);
        efos.close();
        epb.recycle();
        final ActivityController<EditCardActivity> controller =
                Robolectric.buildActivity(EditCardActivity.class).setup();
        final EditCardActivity act = controller.get();
        final EditText etCall = (EditText) field(act, "etCallsign");
        etCall.setText("BG9IMP");

        Method imp = EditCardActivity.class.getDeclaredMethod("importInto", boolean.class, android.net.Uri.class, boolean.class);
        imp.setAccessible(true);
        Method saveM = EditCardActivity.class.getDeclaredMethod("save");
        saveM.setAccessible(true);

        imp.invoke(act, true, android.net.Uri.fromFile(png), false);
        assertEquals(1, ((Integer) field(act, "pendingImports")).intValue());
        saveM.invoke(act);
        assertFalse("照片仍在后台导入时不得立即带着空路径 finish", act.isFinishing());
        assertTrue(((Boolean) field(act, "pendingSaveAfterImport")).booleanValue());

        pumpUntil(6000, new Check() {
            public boolean ok() { return act.isFinishing(); }
        });
        assertTrue("导入完成后自动续存应结束页面", act.isFinishing());
        controller.pause().stop().destroy();

        List<QslCard> all = db.all();
        QslCard saved = null;
        for (QslCard c : all) {
            if ("BG9IMP".equals(c.callsign)) { saved = c; break; }
        }
        assertNotNull("卡片必须已写入数据库", saved);
        assertNotNull("保存的卡片必须带上已导入照片路径", saved.frontPath);
        assertTrue("照片文件在保存与页面销毁后必须仍然存在（未被误清理）",
                new java.io.File(saved.frontPath).exists());
    }

    @Test
    public void testHorizontalSwipeCommitUsesSnapshotContinuousSlideAndPrefetchesNeighbor() throws Exception {
        QslCard c0 = new QslCard();
        c0.type = 0; c0.callsign = "BA1S0"; c0.band = "20m"; c0.mode = "FT8";
        c0.date = System.currentTimeMillis();
        db.insert(c0);
        QslCard c1 = new QslCard();
        c1.type = 1; c1.callsign = "BA1S1"; c1.band = "40m"; c1.mode = "CW";
        c1.date = System.currentTimeMillis();
        db.insert(c1);

        final ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        final MainActivity act = mc.get();
        pumpUntil(4000, new Check() {
            public boolean ok() {
                try {
                    java.util.Map<?, ?> cache = (java.util.Map<?, ?>) field(act, "pageCache");
                    for (Object k : cache.keySet()) {
                        if (String.valueOf(k).startsWith("1|")) return true;
                    }
                } catch (Exception ignored) {}
                return false;
            }
        });
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);

        Motion.testAnimatorScale = 1f;
        ViewGroup pager = (ViewGroup) field(act, "pagerContent");
        View listPage = (View) field(act, "listPage");
        View filterScroll = (View) field(act, "filterScroll");
        EditText search = (EditText) field(act, "search");
        search.clearFocus();

        View decor = act.getWindow().getDecorView();
        int dw = dp(ctx, 393), dh = dp(ctx, 800);
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);

        int baseChildCount = pager.getChildCount();
        float baseY = safeListSwipeY(filterScroll, pager, ctx);
        long t0 = android.os.SystemClock.uptimeMillis();
        pager.dispatchTouchEvent(ev(t0, t0, MotionEvent.ACTION_DOWN, dp(ctx, 340), baseY));
        pager.dispatchTouchEvent(ev(t0, t0 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 290), baseY));
        pager.dispatchTouchEvent(ev(t0, t0 + 80, MotionEvent.ACTION_MOVE, dp(ctx, 230), baseY));
        pager.dispatchTouchEvent(ev(t0, t0 + 120, MotionEvent.ACTION_MOVE, dp(ctx, 160), baseY));
        assertEquals("手指拖动位移必须 1:1 跟手", -dp(ctx, 180), listPage.getTranslationX(), 2f);
        assertEquals("跟手期间页面不得变淡发灰", 1f, listPage.getAlpha(), 0.01f);

        pager.dispatchTouchEvent(ev(t0, t0 + 150, MotionEvent.ACTION_UP, dp(ctx, 150), baseY));
        assertEquals(1, ((Integer) field(act, "page")).intValue());
        assertEquals("提交滑动应立即挂载旧页快照层", baseChildCount + 1, pager.getChildCount());

        // 交接启动瞬间（推进时间前）：新页已相邻于旧页快照、alpha 恒为 1，正在交接动画中
        assertTrue("提交后应立即处于横滑交接状态", (Boolean) field(act, "swipeAnimating"));
        assertEquals("新页滑入 alpha 必须始终为 1（无交叉淡入淡出断档）", 1f, listPage.getAlpha(), 0.01f);
        float startInTx = listPage.getTranslationX();
        assertTrue("新页交接起点应来自相邻侧全幅滑入而不是原地淡入，startTx=" + startInTx,
                Math.abs(startInTx) > dw * 0.4f);

        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        assertEquals("交接结束后快照层必须移除，不留残影", baseChildCount, pager.getChildCount());
        assertFalse((Boolean) field(act, "swipeAnimating"));
        assertEquals(0f, listPage.getTranslationX(), 0.5f);
        assertEquals(1f, listPage.getAlpha(), 0.001f);
        assertEquals(1, ((GridView) field(act, "grid")).getNumColumns());

        GridView grid = (GridView) field(act, "grid");
        Method reloadM = MainActivity.class.getDeclaredMethod("reload", int.class, int.class);
        reloadM.setAccessible(true);
        reloadM.invoke(act, 0, 0);
        assertEquals(1f, grid.getAlpha(), 0.001f);
        pumpUntil(3000, new Check() {
            public boolean ok() {
                try { return !(Boolean) field(act, "loading"); } catch (Exception e) { return false; }
            }
        });
        assertEquals(1f, grid.getAlpha(), 0.001f);
        mc.pause().stop().destroy();
    }

    @Test
    public void testDockPillGlidesFromPreviousTabWithoutTeleportAndSettles() throws Exception {
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
        Motion.testAnimatorScale = 1f;
        View decor = act.getWindow().getDecorView();
        int dw = dp(ctx, 393), dh = dp(ctx, 800);
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);

        FrameLayout[] pills = (FrameLayout[]) field(act, "navPills");
        View item2 = (View) ((View) pills[2].getParent()).getParent();
        item2.performClick();
        assertEquals("新激活胶囊必须以 alpha=1 从旧位置滑入，不得先透明消失", 1f, pills[2].getAlpha(), 0.01f);
        assertEquals("新胶囊滑行过程 scaleX 保持 1，不做 0.72 瞬跳", 1f, pills[2].getScaleX(), 0.001f);
        assertTrue("切向右侧 Tab 2 时新胶囊应从左侧起点滑过来，tx=" + pills[2].getTranslationX(),
                pills[2].getTranslationX() < 0f);

        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        assertEquals(1f, pills[2].getAlpha(), 0.001f);
        assertEquals(0f, pills[2].getTranslationX(), 1f);
        assertEquals(1f, pills[2].getScaleX(), 0.001f);
        assertEquals(0f, pills[0].getAlpha(), 0.001f);
        assertEquals(1f, pills[0].getScaleX(), 0.001f);

        View item0 = (View) ((View) pills[0].getParent()).getParent();
        item0.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        assertEquals(1f, pills[0].getAlpha(), 0.001f);
        assertEquals(0f, pills[0].getTranslationX(), 1f);
        assertEquals(0f, pills[2].getAlpha(), 0.001f);
        mc.pause().stop().destroy();
    }

    @Test
    public void testSettingsPanelAsyncCallbacksSafeAfterActivityDestroy() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        SettingsPanel panel = (SettingsPanel) field(act, "panel");
        java.io.File out = new java.io.File(ctx.getCacheDir(), "exp_after_destroy_09.zip");
        panel.exportTo(android.net.Uri.fromFile(out));
        panel.exportAdifTo(android.net.Uri.fromFile(new java.io.File(ctx.getCacheDir(), "adif_after_destroy_09.adi")));
        mc.pause().stop().destroy();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2500, TimeUnit.MILLISECONDS);
    }

    private static Object wavePulse(View w) throws Exception {
        Field f = WaveAccentView.class.getDeclaredField("pulseAnim");
        f.setAccessible(true);
        return f.get(w);
    }

    @Test
    public void testWaveAccentViewStopsInfinitePulseWhenWindowHidden() throws Exception {
        ActivityController<Activity> c = Robolectric.buildActivity(Activity.class).setup();
        Motion.testAnimatorScale = 1f;
        final boolean[] winGone = {false};
        WaveAccentView emblem = new WaveAccentView(c.get(), new Palette(c.get()), WaveAccentView.KIND_EMBLEM) {
            @Override
            public int getWindowVisibility() {
                return winGone[0] ? View.GONE : View.VISIBLE;
            }
        };
        c.get().setContentView(emblem);
        emblem.measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY));
        emblem.layout(0, 0, 200, 200);
        Method sync = WaveAccentView.class.getDeclaredMethod("syncPulse");
        sync.setAccessible(true);
        sync.invoke(emblem);
        Object pa = wavePulse(emblem);
        assertNotNull("可见窗口内徽标脉冲动画应启动", pa);
        assertTrue(((android.animation.ValueAnimator) pa).isRunning());

        winGone[0] = true;
        emblem.onWindowVisibilityChanged(View.GONE);
        assertNull("窗口不可见（退到后台）时脉冲动画必须停止", wavePulse(emblem));

        winGone[0] = false;
        emblem.onWindowVisibilityChanged(View.VISIBLE);
        sync.invoke(emblem);
        assertNotNull("窗口恢复可见后脉冲动画应恢复", wavePulse(emblem));
        emblem.setVisibility(View.GONE);
        assertNull("聚合不可见时脉冲动画必须停止", wavePulse(emblem));
        emblem.setVisibility(View.VISIBLE);
        assertNotNull("重新显示后脉冲动画应恢复", wavePulse(emblem));
        emblem.onVisibilityAggregated(false);
        assertNull("onVisibilityAggregated(false) 时必须停止脉冲", wavePulse(emblem));
        c.pause().stop().destroy();
    }

    // ===================== 10 轮：超流体动效精美提升与深层 Bug 修复专项回归 =====================

    private static Object getFieldOn(Class<?> cls, Object target, String name) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void callVoidOn(Class<?> cls, Object target, String name, Class<?>[] sig, Object[] args) throws Exception {
        Method m = cls.getDeclaredMethod(name, sig);
        m.setAccessible(true);
        m.invoke(target, args);
    }

    /** 测试用：模拟“配置变更（如旋转/深色切换）销毁”的编辑页，isChangingConfigurations() 恒为 true。 */
    public static class ConfigChangeEditActivity extends EditCardActivity {
        @Override
        public boolean isChangingConfigurations() {
            return true;
        }
    }

    @Test
    public void testGlassDrawableAlphaModulatesShaderFillRimAndBorder() throws Exception {
        GlassDrawable gd = new GlassDrawable(ctx, 0xFA2A2E3C, 0xFA222633, 12);
        gd.setRimColors(0x33FFFFFF, 0x11FFFFFF);
        gd.setBorder(0x22FFFFFF, 1);
        gd.setBounds(0, 0, 120, 80);

        android.graphics.Paint fillP = (android.graphics.Paint) field(gd, "fillPaint");
        android.graphics.Paint rimP = (android.graphics.Paint) field(gd, "rimPaint");
        android.graphics.Paint borP = (android.graphics.Paint) field(gd, "borderPaint");

        gd.setAlpha(255);
        assertNull(fillP.getColorFilter());
        assertNull(rimP.getColorFilter());
        assertEquals(255, fillP.getAlpha());

        gd.setAlpha(128);
        assertEquals(Integer.valueOf(128), (Integer) field(gd, "drawableAlpha"));
        // 关键修复 1：fillPaint 不再同时 setAlpha 与 ColorMatrix 双重衰减
        assertEquals("fillPaint 自身 alpha 应保持 255 由统一滤镜线性调制，避免 Shader 填充按 k² 双重变暗",
                255, fillP.getAlpha());
        // 关键修复 2：基底（带 Shader）、高光、描边共用同一滤镜，交叉淡化速度完全一致
        assertNotNull(rimP.getColorFilter());
        assertNotNull(borP.getColorFilter());
        assertSame(rimP.getColorFilter(), borP.getColorFilter());
        android.graphics.ColorFilter cf = fillP.getColorFilter();
        assertSame(rimP.getColorFilter(), cf);
        assertTrue(cf instanceof android.graphics.ColorMatrixColorFilter);

        Field mField = android.graphics.ColorMatrixColorFilter.class.getDeclaredField("mMatrix");
        mField.setAccessible(true);
        float[] mArr = ((android.graphics.ColorMatrix) mField.get(cf)).getArray();
        assertEquals("alpha 通道缩放系数必须严格等于 drawableAlpha/255", 128f / 255f, mArr[18], 0.001f);
        assertEquals("RGB 通道不得被改变（只缩放 alpha）", 1f, mArr[0], 0.001f);
        assertEquals(0f, mArr[1], 0.001f);

        // 关键修复 3：胶囊高度 24px、圆角 80px 时圆角半径必须等比钳制在半宽/半高以内，绝不产生空 Path
        GlassDrawable chip = new GlassDrawable(ctx, 0xFA2A2E3C, 0xFA222633, 80);
        chip.setBounds(0, 0, 160, 24);
        Method cr = GlassDrawable.class.getDeclaredMethod("clampedRadii", float.class, float.class);
        cr.setAccessible(true);
        float[] rr = (float[]) cr.invoke(chip, 80f, 12f);
        for (int i = 0; i < 4; i++) {
            assertTrue("rx 不得超出半宽 maxRx", rr[i * 2] <= 80.01f);
            assertTrue("ry 不得超出半高 maxRy", rr[i * 2 + 1] <= 12.01f);
        }
        // 比例缩放保持四角同心圆曲率比例不变
        assertEquals("80px 圆角在高度 24px 胶囊中应按比例缩至 12px", 12f, rr[0], 0.001f);
        assertEquals("四个圆角必须保持一致的缩放比例（同心曲率不变形）", rr[0], rr[2], 0.001f);
        Bitmap b = Bitmap.createBitmap(160, 24, Bitmap.Config.ARGB_8888);
        chip.draw(new Canvas(b)); // 完整走一遍绘制路径不抛异常
        assertFalse(field(gd, "radii") == null);
        b.recycle();

        gd.setAlpha(255);
        assertNull(rimP.getColorFilter());
        assertNull(borP.getColorFilter());
    }

    @Test
    public void testAuroraBackdropRetouchCancelsFadeInertiaFollowAndIdleStops() throws Exception {
        Motion.testAnimatorScale = 1f;
        AuroraBackdrop ab = new AuroraBackdrop(ctx, new Palette(ctx));
        ab.layout(0, 0, 400, 800);

        ab.setTouchLight(100f, 200f, true);
        assertTrue(ab.isTouchActive());
        ab.setTouchLight(100f, 200f, false);
        float alphaAtRelease = ab.getTouchAlpha();
        assertTrue("松手余晖未结束时应保留光强", alphaAtRelease > 0.05f);

        // 在淡出进行中再次按下：旧淡出动画必须被取消，不得把新触摸的光拖灭
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(40, TimeUnit.MILLISECONDS);
        ab.setTouchLight(110f, 205f, true);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(900, TimeUnit.MILLISECONDS);
        assertTrue("重新按住时旧淡出不得继续把光拉向 0", ab.getTouchAlpha() > 0.5f);
        assertTrue(ab.isTouchActive());

        // 惯性平滑跟随：目标大幅移动时触点不应瞬移，而是指数平滑趋近
        ab.setTouchLight(110f, 205f, true);
        ab.setTouchLight(310f, 205f, true);
        float xRightAfter = ab.getTouchX();
        assertTrue("惯性跟手不得瞬移到终点 x=" + xRightAfter, xRightAfter < 305f);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(900, TimeUnit.MILLISECONDS);
        assertEquals("最终平滑收敛到手指目标 x", 310f, ab.getTouchX(), 3f);

        ab.setTouchLight(310f, 205f, false);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(800, TimeUnit.MILLISECONDS);
        assertTrue("真正松手后柔光应淡出归零", ab.getTouchAlpha() < 0.01f);

        // 关闭动画模式同步落准
        Motion.testAnimatorScale = 0f;
        ab.setTouchLight(50f, 60f, true);
        assertEquals(50f, ab.getTouchX(), 0.001f);
        ab.setTouchLight(50f, 60f, false);
        assertEquals(0f, ab.getTouchAlpha(), 0.001f);
        Motion.testAnimatorScale = 1f;
    }

    @Test
    public void testBasePageUnifiesAuroraTouchLightAcrossAllPages() throws Exception {
        Motion.testAnimatorScale = 1f;
        ActivityController<AgreementActivity> a1 = Robolectric.buildActivity(AgreementActivity.class).setup();
        ActivityController<AboutActivity> a2 = Robolectric.buildActivity(AboutActivity.class).setup();
        ActivityController<LogActivity> a3 = Robolectric.buildActivity(LogActivity.class).setup();
        Activity[] acts = {a1.get(), a2.get(), a3.get()};
        try {
            for (Activity act : acts) {
                View root = act.getWindow().getDecorView();
                AuroraBackdrop ab = findAuroraInView(root);
                assertNotNull("每个页面都应含 AuroraBackdrop", ab);
                assertFalse("触摸前不应处于触控态", ab.isTouchActive());
                // 直接派发 DOWN 事件（会经 BasePage.dispatchTouchEvent 统一转发给极光）
                act.dispatchTouchEvent(ev(100, 100, MotionEvent.ACTION_DOWN, 120, 260));
                assertTrue("BasePage 应驱动 " + act.getClass().getSimpleName() + " 的极光触控态", ab.isTouchActive());
                assertTrue(ab.getTouchAlpha() > 0f);
                act.dispatchTouchEvent(ev(100, 130, MotionEvent.ACTION_UP, 120, 260));
                assertFalse(ab.isTouchActive());
            }
        } finally {
            a1.pause().stop().destroy();
            a2.pause().stop().destroy();
            a3.pause().stop().destroy();
            Motion.testAnimatorScale = 0f;
        }
    }

    private static AuroraBackdrop findAuroraInView(View v) {
        if (v instanceof AuroraBackdrop) return (AuroraBackdrop) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                AuroraBackdrop r = findAuroraInView(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    @Test
    public void testMotionFluidStretchEnvelopeAndPressFeedbackNotClobberedByGlow() throws Exception {
        assertEquals(0f, Motion.fluidStretch(0f), 0.0001f);
        assertEquals(0f, Motion.fluidStretch(1f), 0.0001f);
        assertTrue("胶囊液态拉伸包络中段应有明显峰值", Motion.fluidStretch(0.5f) > 0.18f);
        assertEquals("拉伸包络前后对称", Motion.fluidStretch(0.23f), Motion.fluidStretch(0.77f), 0.001f);

        Motion.testAnimatorScale = 1f;
        TextView btn = new TextView(ctx);
        btn.setClickable(true);
        btn.layout(0, 0, 200, 80);
        Motion.pressFeedback(btn, 0.92f);
        btn.dispatchTouchEvent(ev(100, 100, MotionEvent.ACTION_DOWN, 60, 40));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(220, TimeUnit.MILLISECONDS);
        assertTrue("按钮按压缩放不得被 attachGlowTracking 覆盖监听器而失效，当前 scale=" + btn.getScaleX(),
                btn.getScaleX() < 0.95f);
        btn.dispatchTouchEvent(ev(100, 300, MotionEvent.ACTION_UP, 60, 40));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS);
        assertEquals("松手后弹性收敛回 1", 1f, btn.getScaleX(), 0.005f);

        // 按钮尚未 layout（width=0）即开始动画时，pivot 也必须在 layout 后自动校正为中心
        final TextView btn2 = new TextView(ctx);
        btn2.setClickable(true);
        btn2.layout(0, 0, 0, 0);
        Motion.pressFeedback(btn2, 0.9f);
        btn2.dispatchTouchEvent(ev(200, 200, MotionEvent.ACTION_DOWN, 10, 10));
        btn2.layout(0, 0, 200, 100);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS);
        assertEquals("未布局即开始的缩放动画 layout 后 pivotX 应居中", 100f, btn2.getPivotX(), 0.5f);
        assertEquals("pivotY 应居中", 50f, btn2.getPivotY(), 0.5f);
        btn2.dispatchTouchEvent(ev(200, 400, MotionEvent.ACTION_CANCEL, 10, 10));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS);
        assertEquals(1f, btn2.getScaleX(), 0.005f);
        Motion.testAnimatorScale = 0f;
    }

    @Test
    public void testStaggerChildrenInNoBlankStartAndSettlesCleanly() throws Exception {
        Motion.testAnimatorScale = 1f;
        LinearLayout g = new LinearLayout(ctx);
        g.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 5; i++) {
            TextView t = new TextView(ctx);
            t.layout(0, i * 80, 360, i * 80 + 70);
            g.addView(t, new LinearLayout.LayoutParams(360, 70));
        }
        g.layout(0, 0, 360, 450);
        Motion.staggerChildrenIn(g, 20L, 40L);
        // 首帧立即有柔和半透明（不先全透明空屏）
        for (int i = 0; i < g.getChildCount(); i++) {
            float a = g.getChildAt(i).getAlpha();
            assertTrue("首帧 alpha 不应为 0（避免闪空白）：i=" + i + " a=" + a, a >= 0.2f);
            assertTrue(a < 0.5f);
        }
        // 再次触发重播不残留半透明：结束全部精确归 1
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(30, TimeUnit.MILLISECONDS);
        Motion.staggerChildrenIn(g, 20L, 40L);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2500, TimeUnit.MILLISECONDS);
        for (int i = 0; i < g.getChildCount(); i++) {
            assertEquals(1f, g.getChildAt(i).getAlpha(), 0.001f);
            assertEquals(0f, g.getChildAt(i).getTranslationY(), 0.001f);
            assertEquals(1f, g.getChildAt(i).getScaleX(), 0.001f);
        }
        Motion.testAnimatorScale = 0f;
    }

    @Test
    public void testMorphFromRectUniformScaleNoTextStretchAndCleansPlate() throws Exception {
        FrameLayout rootFrame = new FrameLayout(ctx);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(root, new FrameLayout.LayoutParams(-1, -1));
        ScrollView sv = new ScrollView(ctx);
        LinearLayout col = new LinearLayout(ctx);
        TextView tv = new TextView(ctx);
        tv.setText("BH6TJU 详情文字");
        col.addView(tv);
        sv.addView(col);
        root.addView(sv, new LinearLayout.LayoutParams(-1, dp(ctx, 640)));

        int dw = dp(ctx, 390), dh = dp(ctx, 780);
        rootFrame.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        rootFrame.layout(0, 0, dw, dh);

        Motion.testAnimatorScale = 1f;
        int beforeCount = rootFrame.getChildCount();
        Method rm = Motion.class.getDeclaredMethod("runMorphNow", View.class, View.class, android.graphics.Rect.class);
        rm.setAccessible(true);
        android.graphics.Rect srcRect = new android.graphics.Rect(20, 300, 170, 390);

        // 第一次：推进到中段后取消（模拟用户连续点击/中途打断），必须彻底清理底板并复位内容层
        rm.invoke(null, rootFrame, sv, srcRect);
        assertEquals("展开过程应插入共享玻璃底板", beforeCount + 1, rootFrame.getChildCount());
        android.animation.ValueAnimator va = findRunningMorphAnimator();
        assertNotNull("应能找到正在运行的共享展开 ValueAnimator", va);

        va.setCurrentPlayTime(110L);
        float sx = sv.getScaleX();
        assertTrue("动画 110ms 处缩放应处于起始与 1 之间（实际 " + sx + "）", sx > 0.2f && sx < 0.99f);
        assertEquals("任意时刻内容层必须等比缩放（scaleX == scaleY，文字绝不拉面条）", sx, sv.getScaleY(), 0.0001f);
        assertTrue("展开时应有平滑位移淡入", sv.getAlpha() > 0.4f && sv.getAlpha() <= 1f);

        va.cancel();
        assertEquals("取消时底板必须从父容器移除", beforeCount, rootFrame.getChildCount());
        assertEquals(1f, sv.getScaleX(), 0.001f);
        assertEquals(1f, sv.getScaleY(), 0.001f);
        assertEquals(0f, sv.getTranslationX(), 0.001f);
        assertEquals(0f, sv.getTranslationY(), 0.001f);
        assertEquals(1f, sv.getAlpha(), 0.001f);

        // 第二次：自然播放至结束（end）同样必须精确归位并移除底板
        rm.invoke(null, rootFrame, sv, srcRect);
        android.animation.ValueAnimator va2 = findRunningMorphAnimator();
        assertNotNull(va2);
        va2.setCurrentPlayTime(60L);
        assertEquals(sv.getScaleX(), sv.getScaleY(), 0.0001f);
        va2.end();
        assertEquals("自然结束后底板移除不留残影", beforeCount, rootFrame.getChildCount());
        assertEquals(1f, sv.getScaleX(), 0.001f);
        assertEquals(0f, sv.getTranslationX(), 0.001f);

        // 关闭动画模式：直接复位且不插入底板
        Motion.testAnimatorScale = 0f;
        Motion.morphFromRect(rootFrame, sv, srcRect);
        assertEquals(beforeCount, rootFrame.getChildCount());
        assertEquals(1f, sv.getScaleX(), 0.001f);
    }

    private static android.animation.ValueAnimator findRunningMorphAnimator() throws Exception {
        Class<?> ahCls = Class.forName("android.animation.AnimationHandler");
        Method gi = ahCls.getDeclaredMethod("getInstance");
        gi.setAccessible(true);
        Object ah = gi.invoke(null);
        for (Field fa : ahCls.getDeclaredFields()) {
            fa.setAccessible(true);
            Object val = fa.get(ah);
            if (val instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> anims = (List<Object>) val;
                for (int i = anims.size() - 1; i >= 0; i--) {
                    Object o = anims.get(i);
                    if (o instanceof android.animation.ValueAnimator
                            && ((android.animation.ValueAnimator) o).getDuration() == 440L) {
                        return (android.animation.ValueAnimator) o;
                    }
                }
            }
        }
        return null;
    }

    @Test
    public void testNewCardPrefillsDefaultStationAndSavePersistsIt() throws Exception {
        Defaults.setStationCallsign(ctx, "BH6TJU");
        Defaults.setMyGrid(ctx, "PM04AB");
        try {
            Intent it = new Intent(ctx, EditCardActivity.class);
            it.putExtra(EditCardActivity.EXTRA_TYPE, 1);
            ActivityController<EditCardActivity> mc = Robolectric.buildActivity(EditCardActivity.class, it).setup();
            EditCardActivity act = mc.get();
            EditText myCall = (EditText) getFieldOn(EditCardActivity.class, act, "etMyCallsign");
            EditText myGrid = (EditText) getFieldOn(EditCardActivity.class, act, "etMyGrid");
            assertEquals("新建去卡应预填默认本台呼号（此前被空输入框漏填并在保存时清空）", "BH6TJU", myCall.getText().toString());
            assertEquals("新建去卡应预填默认本方网格", "PM04AB", myGrid.getText().toString());

            EditText cs = (EditText) getFieldOn(EditCardActivity.class, act, "etCallsign");
            cs.setText("DL5AA");
            EditText band = (EditText) getFieldOn(EditCardActivity.class, act, "etBand");
            band.setText("20m");
            // 点顶部“保存”
            View rootView = act.getWindow().getDecorView();
            View saveBtn = findByText(rootView, "保存");
            assertNotNull(saveBtn);
            saveBtn.performClick();

            List<QslCard> all = db.all();
            boolean found = false;
            for (QslCard c : all) {
                if ("DL5AA".equals(c.callsign)) {
                    found = true;
                    assertEquals("保存后必须保留默认本台呼号", "BH6TJU", c.myCallsign);
                    assertEquals("保存后必须保留默认本方网格", "PM04AB", c.myGrid);
                }
            }
            assertTrue(found);
            mc.pause().stop().destroy();
        } finally {
            Defaults.setStationCallsign(ctx, "");
            Defaults.setMyGrid(ctx, "");
        }
    }

    @Test
    public void testEditCardConfigChangeKeepsDraftPhotosAndRestoresAllFields() throws Exception {
        Motion.testAnimatorScale = 0f;
        java.io.File photoDir = new java.io.File(ctx.getFilesDir(), "cards");
        photoDir.mkdirs();
        java.io.File sessionPic = new java.io.File(photoDir, "draft_cfg_keep_10.png");
        Bitmap bmp = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888);
        java.io.FileOutputStream fos = new java.io.FileOutputStream(sessionPic);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        bmp.recycle();

        Intent it = new Intent(ctx, ConfigChangeEditActivity.class);
        it.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        ActivityController<ConfigChangeEditActivity> c1 = Robolectric.buildActivity(ConfigChangeEditActivity.class, it).setup();
        ConfigChangeEditActivity act1 = c1.get();

        ((EditText) getFieldOn(EditCardActivity.class, act1, "etCallsign")).setText("BG7DRA");
        ((EditText) getFieldOn(EditCardActivity.class, act1, "etNotes")).setText("旋转切深色也不能丢草稿");
        ((EditText) getFieldOn(EditCardActivity.class, act1, "etRstRcvd")).setText("57");
        ((EditText) getFieldOn(EditCardActivity.class, act1, "etPower")).setText("50");
        ((EditText) getFieldOn(EditCardActivity.class, act1, "etGrid")).setText("OL23AB");

        QslItemHolder.addQso(act1);

        QslCard cardObj = (QslCard) getFieldOn(EditCardActivity.class, act1, "card");
        cardObj.frontPath = sessionPic.getAbsolutePath();
        @SuppressWarnings("unchecked")
        List<String> imports = (List<String>) getFieldOn(EditCardActivity.class, act1, "sessionImports");
        imports.add(sessionPic.getAbsolutePath());

        android.os.Bundle state = new android.os.Bundle();
        callVoidOn(EditCardActivity.class, act1, "onSaveInstanceState",
                new Class<?>[]{android.os.Bundle.class}, new Object[]{state});
        // 触发 isChangingConfigurations()=true 的销毁（修复前这里会把未保存的新照片从磁盘删掉！）
        c1.pause().stop().destroy();
        assertTrue("配置变更销毁绝不能删除用户刚选尚未保存的新照片", sessionPic.exists());

        // 用保存下来的 Bundle 重建普通编辑页实例，验证全部草稿恢复
        Intent it2 = new Intent(ctx, EditCardActivity.class);
        it2.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        ActivityController<EditCardActivity> c2 = Robolectric.buildActivity(EditCardActivity.class, it2)
                .create(state).start().postCreate(state).resume();
        EditCardActivity act2 = c2.get();
        assertEquals("BG7DRA", ((EditText) getFieldOn(EditCardActivity.class, act2, "etCallsign")).getText().toString());
        assertEquals("旋转切深色也不能丢草稿", ((EditText) getFieldOn(EditCardActivity.class, act2, "etNotes")).getText().toString());
        assertEquals("57", ((EditText) getFieldOn(EditCardActivity.class, act2, "etRstRcvd")).getText().toString());
        assertEquals("50", ((EditText) getFieldOn(EditCardActivity.class, act2, "etPower")).getText().toString());
        assertEquals("OL23AB", ((EditText) getFieldOn(EditCardActivity.class, act2, "etGrid")).getText().toString());
        assertEquals(sessionPic.getAbsolutePath(),
                ((QslCard) getFieldOn(EditCardActivity.class, act2, "card")).frontPath);
        @SuppressWarnings("unchecked")
        List<QsoItem> restoredExtra = (List<QsoItem>) getFieldOn(EditCardActivity.class, act2, "extraQsos");
        assertEquals("已添加的多 QSO 明细在重建后不得丢失", 1, restoredExtra.size());
        assertEquals("15m", restoredExtra.get(0).band);
        assertEquals("CW", restoredExtra.get(0).mode);
        assertEquals("重建后多 QSO 列表视图也已重绘", 1,
                ((ViewGroup) getFieldOn(EditCardActivity.class, act2, "extraQsoListView")).getChildCount());
        c2.pause().stop().destroy();

        // 对照组：真正退出不保存（非配置变更销毁）时，未引用草稿照片仍被正常清理不泄漏
        java.io.File abandonedPic = new java.io.File(photoDir, "draft_abandon_10.png");
        java.io.FileOutputStream fos2 = new java.io.FileOutputStream(abandonedPic);
        Bitmap b2 = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888);
        b2.compress(Bitmap.CompressFormat.PNG, 100, fos2);
        fos2.close();
        b2.recycle();

        ActivityController<EditCardActivity> c3 = Robolectric.buildActivity(EditCardActivity.class, it2).setup();
        @SuppressWarnings("unchecked")
        List<String> imp3 = (List<String>) getFieldOn(EditCardActivity.class, c3.get(), "sessionImports");
        imp3.add(abandonedPic.getAbsolutePath());
        c3.pause().stop().destroy();
        assertFalse("真正放弃退出时仍应清理未被引用的草稿照片", abandonedPic.exists());

        sessionPic.delete();
    }

    /** 小组装类避免在主测试方法里写冗长泛型反射样板。 */
    private static class QslItemHolder {
        static void addQso(EditCardActivity act) throws Exception {
            QsoItem q = new QsoItem();
            q.band = "15m";
            q.mode = "CW";
            q.freq = "21.074";
            q.timeOn = "09:15";
            q.rstSent = "599";
            q.rstRcvd = "599";
            q.grid = "JO62";
            q.date = System.currentTimeMillis();
            q.power = "";
            @SuppressWarnings("unchecked")
            List<QsoItem> list = (List<QsoItem>) getFieldOn(EditCardActivity.class, act, "extraQsos");
            list.add(q);
            // 序列化往返自检
            String ser = EditCardActivity.serializeQso(q);
            QsoItem rt = EditCardActivity.deserializeQso(ser);
            assertNotNull(rt);
            assertEquals("15m", rt.band);
            assertEquals("", rt.power);
            assertEquals(q.date, rt.date);
        }
    }

    @Test
    public void testZoomImageViewPointerSwitchNoTeleportAndInterruptedZoomSyncsScale() throws Exception {
        Motion.testAnimatorScale = 0f;
        ZoomImageView ziv = new ZoomImageView(ctx);
        ziv.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY));
        ziv.layout(0, 0, 400, 300);
        Bitmap bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888);
        ziv.setPhoto(bmp);
        final int[] fling = {0};
        ziv.setOnPhotoSwipeListener(new ZoomImageView.OnPhotoSwipeListener() {
            public void onHorizontalFling(int dir) { fling[0] += dir; }
        });

        // 先用零动画时长把照片精确放大到 2.4 倍 minScale（避开 ScaleGestureDetector 触控斜率阈值依赖）
        Method zto = ziv.getClass().getDeclaredMethod("zoomTo", float.class, float.class, float.class);
        zto.setAccessible(true);
        zto.invoke(ziv, ziv.getMinScale() * 2.4f, 200f, 150f);
        assertEquals(ziv.getMinScale() * 2.4f, ziv.getCurrentScale(), 0.01f);

        long t0 = 5000L;
        ziv.onTouchEvent(ev(t0, t0, MotionEvent.ACTION_DOWN, 100, 150));
        ziv.onTouchEvent(multiPointerEv(t0, t0 + 20, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                new int[]{0, 1}, new float[][]{{100, 150}, {300, 150}}));

        // 抬起左指（pointer 0，位于 x=100），切到剩余右指（id=1 当前坐标 x=300）
        MotionEvent pu = multiPointerEv(t0, t0 + 90, MotionEvent.ACTION_POINTER_UP | (0 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                new int[]{0, 1}, new float[][]{{100, 150}, {300, 150}});
        assertEquals("测试前提：多点事件应含 2 个指针", 2, pu.getPointerCount());
        assertEquals(300f, pu.getX(1), 0.1f);
        ziv.onTouchEvent(pu);

        float[] before = new float[9];
        ziv.getImageMatrix().getValues(before);
        // 剩余手指向右平移 10px（若仍错误使用最初 DOWN 的 x=100 做基准会移动 210px 甚至触边钳制）
        ziv.onTouchEvent(multiPointerEv(t0, t0 + 120, MotionEvent.ACTION_MOVE,
                new int[]{1}, new float[][]{{310, 150}}));
        float[] after = new float[9];
        ziv.getImageMatrix().getValues(after);
        float shiftX = after[android.graphics.Matrix.MTRANS_X] - before[android.graphics.Matrix.MTRANS_X];
        assertEquals("双指抬起一指后剩余单指拖动 10px 位移应约为 10px（修复前会因减旧基准坐标瞬移上百像素）",
                10f, shiftX, 1.5f);
        assertEquals("双指后单指移动不得触发误切图", 0, fling[0]);
        ziv.onTouchEvent(multiPointerEv(t0, t0 + 160, MotionEvent.ACTION_UP, new int[]{1}, new float[][]{{310, 150}}));

        // 捏合略缩小后松手若未达切图阈值，smooth 回弹且动画取消时 curScale 与真实矩阵同步
        Motion.testAnimatorScale = 1f;
        Method az = ZoomImageView.class.getDeclaredMethod("animateZoomTo", float.class, float.class, float.class);
        az.setAccessible(true);
        float minS = ziv.getMinScale();
        az.invoke(ziv, minS * 2.4f, 200f, 150f);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(30, TimeUnit.MILLISECONDS);
        ziv.onTouchEvent(ev(7000, 7000, MotionEvent.ACTION_DOWN, 200, 150));
        float[] curVals = new float[9];
        ziv.getImageMatrix().getValues(curVals);
        assertEquals("双击/捏合动画被手指打断后 curScale 必须与屏幕当前矩阵同步，绝不跳回旧值",
                curVals[android.graphics.Matrix.MSCALE_X], ziv.getCurrentScale(), 0.005f);
        ziv.onTouchEvent(ev(7000, 7100, MotionEvent.ACTION_UP, 200, 150));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600, TimeUnit.MILLISECONDS);

        // 未达阈值横滑松手（先恢复未放大适配状态 fit()）：不触发回调且平滑归位到适配尺寸
        Method fitM = ZoomImageView.class.getDeclaredMethod("fit");
        fitM.setAccessible(true);
        fitM.invoke(ziv);
        assertEquals(ziv.getMinScale(), ziv.getCurrentScale(), 0.001f);
        ziv.onTouchEvent(ev(8000, 8000, MotionEvent.ACTION_DOWN, 200, 150));
        ziv.onTouchEvent(ev(8000, 8040, MotionEvent.ACTION_MOVE, 200 - dp(ctx, 30), 150));
        ziv.onTouchEvent(ev(8000, 8080, MotionEvent.ACTION_UP, 200 - dp(ctx, 30), 150));
        assertEquals(0, fling[0]);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(800, TimeUnit.MILLISECONDS);
        float[] v2 = new float[9];
        ziv.getImageMatrix().getValues(v2);
        assertEquals("未超阈值松手必须弹回原适配缩放", ziv.getMinScale(), v2[android.graphics.Matrix.MSCALE_X], 0.01f);
        Motion.testAnimatorScale = 0f;
        ziv.recycleBitmap();
    }

    private static MotionEvent multiPointerEv(long downTime, long eventTime, int action, int[] ids, float[][] xy) {
        int n = ids.length;
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            pp[i] = new MotionEvent.PointerProperties();
            pp[i].id = ids[i];
            pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            pc[i] = new MotionEvent.PointerCoords();
            pc[i].x = xy[i][0];
            pc[i].y = xy[i][1];
            pc[i].pressure = 1f;
            pc[i].size = 1f;
        }
        return MotionEvent.obtain(downTime, eventTime, action, n, pp, pc, 0, 0, 1f, 1f, 0, 0, 4098, 0);
    }

    @Test
    public void testQslDbTransactionalBatchMethodsPreserveSentAtAndCleanSafely() throws Exception {
        QslDb dbx = QslDb.get(ctx);
        List<Long> ids = new ArrayList<Long>();
        long firstSentAt = 1700000000000L;

        // 卡片 0：已寄出保留原 sentAt，并与卡片 4 共用一张正面照片（测引用保护）
        java.io.File dir = new java.io.File(ctx.getFilesDir(), "cards");
        dir.mkdirs();
        java.io.File sharedPhoto = new java.io.File(dir, "shared_batch10.png");
        java.io.FileOutputStream f1 = new java.io.FileOutputStream(sharedPhoto);
        Bitmap bb = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
        bb.compress(Bitmap.CompressFormat.PNG, 100, f1);
        f1.close();
        bb.recycle();

        for (int i = 0; i < 5; i++) {
            QslCard c = new QslCard();
            c.type = 1;
            c.callsign = "BA10" + i;
            c.band = "40m";
            c.mode = "SSB";
            c.category = "OLD";
            c.sent = (i % 2 == 0);
            c.done = false;
            c.sentAt = (i % 2 == 0) ? (firstSentAt + i) : 0;
            c.date = System.currentTimeMillis() - i * 10000L;
            if (i == 0 || i == 4) c.frontPath = sharedPhoto.getAbsolutePath();
            long id = dbx.insert(c);
            QsoItem q = new QsoItem();
            q.band = "20m"; q.mode = "CW"; q.date = c.date;
            dbx.replaceExtraQsos(id, java.util.Collections.singletonList(q));
            ids.add(id);
        }

        // 批量置为待回卡（sent=true, done=false）：已寄出的保留原 sent_at，未寄出的补上 sent_at
        int n1 = dbx.batchSetState(ids, true, false);
        assertEquals(5, n1);
        assertEquals("已寄出卡片原 sentAt 不得被覆盖", Long.valueOf(firstSentAt),
                Long.valueOf(dbx.get(ids.get(0)).sentAt));
        assertTrue(dbx.get(ids.get(1)).sentAt > 0);
        assertTrue(dbx.get(ids.get(1)).sent);

        int n2 = dbx.batchSetCategory(ids.subList(0, 3), "OUR QSL");
        assertEquals(3, n2);
        assertEquals("OUR QSL", dbx.get(ids.get(0)).category);
        assertEquals("OLD", dbx.get(ids.get(3)).category);

        int n3 = dbx.batchDelete(ids.subList(0, 4));
        assertEquals(4, n3);
        for (int i = 0; i < 4; i++) {
            assertNull(dbx.get(ids.get(i)));
            assertTrue("删除卡片时附属 QSO 明细应在同事务清理", dbx.getExtraQsos(ids.get(i)).isEmpty());
        }
        assertNotNull("未选中的第 5 张不受影响", dbx.get(ids.get(4)));
        assertTrue("共享照片仍被第 5 张引用时绝不能删文件", sharedPhoto.exists());

        dbx.batchDelete(ids.subList(4, 5));
        assertFalse("最后引用者删除后孤立照片应清理", sharedPhoto.exists());
    }

    @Test
    public void testMainActivitySelectionSurvivesReloadAndUsesAnimatedCheckDot() throws Exception {
        for (int i = 0; i < 6; i++) {
            QslCard c = new QslCard();
            c.callsign = "BH6SEL" + i;
            c.band = "20m";
            c.mode = "SSB";
            c.date = System.currentTimeMillis() - i * 60000L;
            db.insert(c);
        }
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        pumpUntil(4000, new Check() {
            public boolean ok() {
                try {
                    android.widget.BaseAdapter ad = (android.widget.BaseAdapter) field(act, "adapter");
                    return ad != null && ad.getCount() >= 6;
                } catch (Exception e) { return false; }
            }
        });

        long targetId = db.all().get(0).id;
        callVoidOn(MainActivity.class, act, "enterSelect", new Class<?>[]{long.class}, new Object[]{targetId});
        assertTrue((Boolean) field(act, "selecting"));
        assertEquals(View.VISIBLE, ((View) field(act, "selectBar")).getVisibility());

        // 模拟异步 reload 返回：修复前会执行 exitSelect() 强行踢出多选！
        callVoidOn(MainActivity.class, act, "reload", new Class<?>[]{int.class, int.class}, new Object[]{0, 0});
        pumpUntil(4000, new Check() {
            public boolean ok() {
                try { return !(Boolean) field(act, "loading"); } catch (Exception e) { return false; }
            }
        });
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue("后台 reload 完成绝不能强行打断用户正在进行的批量选择", (Boolean) field(act, "selecting"));
        assertTrue(((java.util.Set<?>) field(act, "selectedIds")).contains(targetId));
        assertEquals(View.VISIBLE, ((View) field(act, "selectBar")).getVisibility());

        // 布局并验证可见卡片 selDot 为手绘 CheckDotView 且打勾进度正确
        int dw = dp(ctx, 393), dh = dp(ctx, 800);
        View decor = act.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);
        GridView grid = (GridView) field(act, "grid");
        assertTrue(grid.getChildCount() > 0);
        boolean foundCheckedDot = false;
        for (int i = 0; i < grid.getChildCount(); i++) {
            Object h = grid.getChildAt(i).getTag();
            if (h == null) continue;
            View d = (View) fieldOnHolder(h, "selDot");
            assertTrue("多选圆点应为手绘路径 CheckDotView 而非字体勾字符", d instanceof CheckDotView);
            assertEquals(View.VISIBLE, d.getVisibility());
            if (((CheckDotView) d).isChecked()) {
                assertEquals("选中卡勾选进度在动画关闭时立即到位为 1", 1f, ((CheckDotView) d).getCheckProgress(), 0.001f);
                foundCheckedDot = true;
            }
        }
        assertTrue("屏幕可见项中至少有一张处于选中勾选态", foundCheckedDot);
        mc.pause().stop().destroy();
    }

    private static Object fieldOnHolder(Object holder, String name) throws Exception {
        Field f = holder.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(holder);
    }

    @Test
    public void testMainActivityPageCacheInvalidatedAndRetapScrollsTopAndSubtitleUpdates() throws Exception {
        for (int i = 0; i < 40; i++) {
            QslCard c = new QslCard();
            c.callsign = "BG0P" + i;
            c.band = "40m";
            c.mode = "SSB";
            c.date = System.currentTimeMillis() - i * 1000L;
            db.insert(c);
        }
        Motion.testAnimatorScale = 0f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        pumpUntil(4000, new Check() {
            public boolean ok() {
                try { return !(Boolean) field(act, "loading"); } catch (Exception e) { return false; }
            }
        });
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        @SuppressWarnings("unchecked")
        java.util.Map<Object, Object> cache = (java.util.Map<Object, Object>) field(act, "pageCache");
        cache.put("stale_test_key", new Object());
        mc.pause().resume();
        assertFalse("onResume 返回主页时必须清空预取快照缓存防幽灵卡片", cache.containsKey("stale_test_key"));

        int dw = dp(ctx, 393), dh = dp(ctx, 800);
        View decor = act.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);
        pumpUntil(4000, new Check() {
            public boolean ok() {
                try { return !(Boolean) field(act, "loading"); } catch (Exception e) { return false; }
            }
        });
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        setField(act, "firstShow", Boolean.FALSE);
        GridView grid = (GridView) field(act, "grid");
        if (grid.getCount() > 5) grid.setSelection(5);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        android.widget.FrameLayout[] navPills = (android.widget.FrameLayout[]) field(act, "navPills");
        View item0 = (View) ((View) navPills[0].getParent()).getParent();
        item0.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        grid.measure(View.MeasureSpec.makeMeasureSpec(dw - dp(ctx, 32), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh - dp(ctx, 220), View.MeasureSpec.EXACTLY));
        grid.layout(0, 0, dw - dp(ctx, 32), dh - dp(ctx, 220));
        assertEquals("动画关闭时再点当前 Tab 应立即回到列表顶部", 0, grid.getFirstVisiblePosition());

        // 切到去卡页副标题应情境流转
        View item1 = (View) ((View) navPills[1].getParent()).getParent();
        item1.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        TextView sub = (TextView) field(act, "subTitle");
        assertNotNull(sub);
        assertEquals("寄出每一份空中约定", sub.getText().toString());
        mc.pause().stop().destroy();
    }

    @Test
    public void testMainActivitySearchQueryAndTextSurviveStateRestore() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act = mc.get();
        EditText search = (EditText) field(act, "search");
        setField(act, "query", "BG1ABC");
        search.setText("BG1ABC");

        android.os.Bundle b = new android.os.Bundle();
        callVoidOn(MainActivity.class, act, "onSaveInstanceState",
                new Class<?>[]{android.os.Bundle.class}, new Object[]{b});
        mc.pause().stop().destroy();

        ActivityController<MainActivity> mc2 = Robolectric.buildActivity(MainActivity.class)
                .create(b).start().postCreate(b).resume().visible();
        MainActivity act2 = mc2.get();
        assertEquals("BG1ABC", field(act2, "query"));
        EditText s2 = (EditText) field(act2, "search");
        assertEquals("旋转重建后搜索框文字和过滤条件必须一致保留", "BG1ABC", s2.getText().toString());
        mc2.pause().stop().destroy();
    }

    @Test
    public void testCardDetailRenderRestoresScrollPositionAcrossRebind() throws Exception {
        Motion.testAnimatorScale = 0f;
        QslCard c = new QslCard();
        c.callsign = "JA1DETAIL";
        c.type = 1;
        c.band = "15m";
        c.mode = "SSB";
        c.date = System.currentTimeMillis();
        long id = db.insert(c);
        List<QsoItem> extras = new ArrayList<QsoItem>();
        for (int i = 0; i < 28; i++) {
            QsoItem q = new QsoItem();
            q.band = (i % 2 == 0) ? "20m" : "40m";
            q.mode = "SSB";
            q.timeOn = String.format(java.util.Locale.US, "%02d:%02d", i % 24, i % 60);
            q.date = c.date - i * 3600000L;
            q.rstSent = "59";
            q.rstRcvd = "59";
            extras.add(q);
        }
        db.replaceExtraQsos(id, extras);

        Intent it = new Intent(ctx, CardDetailActivity.class);
        it.putExtra(CardDetailActivity.EXTRA_ID, id);
        ActivityController<CardDetailActivity> mc = Robolectric.buildActivity(CardDetailActivity.class, it).setup();
        CardDetailActivity act = mc.get();
        View decor = act.getWindow().getDecorView();
        int dw = dp(ctx, 390), dh = dp(ctx, 760);
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);

        ScrollView sv = (ScrollView) field(act, "sv");
        sv.scrollTo(0, 380);
        final int wantY = sv.getScrollY();
        assertTrue("长详情内容必须足够高可滚动", wantY > 100);

        callVoidOn(CardDetailActivity.class, act, "render", new Class<?>[0], new Object[0]);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertEquals("详情页从编辑返回或重绘时必须恢复之前的滚动位置而不是跳回顶部", wantY, sv.getScrollY());
        mc.pause().stop().destroy();
    }

    @Test
    public void testImageViewerIndexSurvivesRotationBundle() throws Exception {
        java.io.File f1 = new java.io.File(ctx.getCacheDir(), "viewer_rot_1.png");
        java.io.File f2 = new java.io.File(ctx.getCacheDir(), "viewer_rot_2.png");
        for (java.io.File f : new java.io.File[]{f1, f2}) {
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            Bitmap bmp = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
            bmp.recycle();
        }
        ArrayList<String> paths = new ArrayList<String>();
        paths.add(f1.getAbsolutePath());
        paths.add(f2.getAbsolutePath());
        Intent it = new Intent(ctx, ImageViewerActivity.class);
        it.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        it.putExtra(ImageViewerActivity.EXTRA_INDEX, 0);
        ActivityController<ImageViewerActivity> mc = Robolectric.buildActivity(ImageViewerActivity.class, it).setup();
        setField(mc.get(), "index", Integer.valueOf(1));
        android.os.Bundle b = new android.os.Bundle();
        Method m = ImageViewerActivity.class.getDeclaredMethod("onSaveInstanceState", android.os.Bundle.class);
        m.setAccessible(true);
        m.invoke(mc.get(), b);
        mc.pause().stop().destroy();

        ActivityController<ImageViewerActivity> mc2 = Robolectric.buildActivity(ImageViewerActivity.class, it)
                .create(b).start().postCreate(b).resume();
        assertEquals("大图查看页配置重建后应停留在原来浏览的页码",
                Integer.valueOf(1), (Integer) field(mc2.get(), "index"));
        mc2.pause().stop().destroy();
    }


    // ==================== 第 11 轮：四阶光学柔光玻璃与超流体动效专项测试 ====================

    private static class NoRecreateActivity extends Activity {
        int recreateCalls;
        @Override public void recreate() { recreateCalls++; }
    }

    private static void drawOnBitmap(android.graphics.drawable.Drawable d, int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        d.draw(cv);
        bmp.recycle();
    }

    private static android.graphics.Paint paintField(Object target, String name) throws Exception {
        return (android.graphics.Paint) getFieldOn(target.getClass(), target, name);
    }

    @Test
    public void testGlassAsGlassOpticsAndCleanTonalDefault() {
        Palette p = new Palette(ctx);
        GlassDrawable tonal = GlassDrawable.tonal(ctx, p.accentSoft, dp(ctx, 18));
        assertFalse("tonal 徽标默认应保持干净扁平无光学高光", tonal.isOpticsEnabled());
        assertEquals(0, tonal.getRimTopColor());
        GlassDrawable upgraded = tonal.asGlass();
        assertSame(tonal, upgraded);
        assertTrue(upgraded.isOpticsEnabled());
        assertTrue(upgraded.getRimTopColor() != 0);
        assertEquals((float) dp(ctx, 18), tonal.getCornerRadius(), 0.01f);
        assertEquals(p.accentSoft, tonal.getFillTop());
        assertEquals(0, tonal.getBorderColor());
        tonal.setOpticsEnabled(false);
        assertFalse(tonal.isOpticsEnabled());

        assertTrue(GlassDrawable.soft(ctx, p, 22).isOpticsEnabled());
        assertTrue(GlassDrawable.solidCard(ctx, p, 22).isOpticsEnabled());
        assertTrue(GlassDrawable.accent(ctx, p, 22).isOpticsEnabled());
    }

    @Test
    public void testGlassOpticsShadersCachedAcrossFramesTouchesAndEdgeCase() throws Exception {
        Palette p = new Palette(ctx);
        GlassDrawable g = GlassDrawable.soft(ctx, p, 24);
        g.setBounds(0, 0, 420, 220);
        setField(g, "pressAlpha", Float.valueOf(0.8f));
        setField(g, "bloomAlpha", Float.valueOf(0.5f));
        setField(g, "pressRadiusFactor", Float.valueOf(1.1f));
        g.setTouchPoint(100f, 30f);
        g.draw(new Canvas(Bitmap.createBitmap(420, 220, Bitmap.Config.ARGB_8888)));

        String[] shaderFields = {"fillShader", "rimShader", "edgeLineShader", "glowUnitShader"};
        Object[] firstShaders = new Object[shaderFields.length];
        for (int i = 0; i < shaderFields.length; i++) {
            firstShaders[i] = getFieldOn(GlassDrawable.class, g, shaderFields[i]);
            assertNotNull("漫射玻璃图层 Shader 应已建立: " + shaderFields[i], firstShaders[i]);
        }

        for (int i = 1; i <= 12; i++) {
            g.setScrollLightPhase((i % 10) / 10f);
            g.setTouchPoint(30f + i * 25f, 20f + i);
            g.setAlpha(150 + (i % 100));
            drawOnBitmap(g, 420, 220);
            for (int k = 0; k < shaderFields.length; k++) {
                assertSame("跨帧/触控/相位/透明度变化不得重建 Shader: " + shaderFields[k],
                        firstShaders[k], getFieldOn(GlassDrawable.class, g, shaderFields[k]));
            }
        }

        // 尺寸未变化时重复绘制缓存不变；改变 Bounds 尺寸时合理重建一次后再次保持稳定
        g.setAlpha(255);
        for (int i = 0; i < 5; i++) drawOnBitmap(g, 420, 220);
        assertSame(firstShaders[0], getFieldOn(GlassDrawable.class, g, "fillShader"));
        assertSame(firstShaders[3], getFieldOn(GlassDrawable.class, g, "glowUnitShader"));
        g.setBounds(0, 0, 600, 300);
        drawOnBitmap(g, 600, 300);
        Object newFill = getFieldOn(GlassDrawable.class, g, "fillShader");
        assertNotNull(newFill);
        for (int i = 0; i < 5; i++) drawOnBitmap(g, 600, 300);
        assertSame("尺寸稳定后基底 Shader 应恢复跨帧复用", newFill, getFieldOn(GlassDrawable.class, g, "fillShader"));
    }

    @Test
    public void testGlassOpticsAllLayersShareSingleAlphaFilter() throws Exception {
        GlassDrawable g = GlassDrawable.soft(ctx, new Palette(ctx), 24);
        g.setAlpha(128);
        android.graphics.ColorFilter base = paintField(g, "fillPaint").getColorFilter();
        assertNotNull(base);
        String[] filterPaints = {"rimPaint", "borderPaint", "edgeLinePaint", "backdropPaint"};
        for (String pn : filterPaints) {
            assertSame("图层 " + pn + " 必须共享同一个整体 alpha 滤镜", base,
                    paintField(g, pn).getColorFilter());
        }
        assertEquals(255, paintField(g, "fillPaint").getAlpha());

        g.setAlpha(255);
        assertNull(paintField(g, "fillPaint").getColorFilter());
        for (String pn : filterPaints) {
            assertNull(paintField(g, pn).getColorFilter());
        }
    }

    @Test
    public void testGlassTouchGlowFollowsFingerAndReleasesSmoothly() throws Exception {
        Motion.testAnimatorScale = 1f;
        try {
            GlassDrawable g = GlassDrawable.soft(ctx, new Palette(ctx), 24);
            g.setBounds(0, 0, 500, 200);
            assertEquals(0f, g.getGlowAlpha(), 0.001f);

            g.setTouchPoint(400f, 30f);
            g.onStateChange(new int[]{android.R.attr.state_pressed});
            android.animation.ValueAnimator pressAnim = (android.animation.ValueAnimator) getFieldOn(GlassDrawable.class, g, "pressAnim");
            assertNotNull(pressAnim);
            pressAnim.setCurrentPlayTime(240L);
            assertTrue("按住时触点柔光内透强度应平滑升起", g.getGlowAlpha() > 0.5f);

            drawOnBitmap(g, 500, 200);
            android.graphics.Matrix gm = (android.graphics.Matrix) getFieldOn(GlassDrawable.class, g, "glowMatrix");
            float[] vals = new float[9];
            gm.getValues(vals);
            assertEquals("按压光晕矩阵中心应跟随触点 X=400（而非玻璃正中）", 400f, vals[android.graphics.Matrix.MTRANS_X], 1.5f);
            assertEquals("按压光晕矩阵中心应跟随触点 Y=30", 30f, vals[android.graphics.Matrix.MTRANS_Y], 1.5f);

            g.setTouchPoint(-9999f, -9999f);
            g.onStateChange(new int[0]);
            pressAnim = (android.animation.ValueAnimator) getFieldOn(GlassDrawable.class, g, "pressAnim");
            assertNotNull(pressAnim);
            pressAnim.setCurrentPlayTime(380L);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue("松手动画结束后按压光强应精确归零", g.getGlowAlpha() < 0.01f);

            g.pulseAt(120f, 60f);
            android.animation.ValueAnimator bloomAnim = (android.animation.ValueAnimator) getFieldOn(GlassDrawable.class, g, "bloomAnim");
            assertNotNull(bloomAnim);
            bloomAnim.setCurrentPlayTime(200L);
            assertTrue("波纹光效中段 bloomAlpha 应大于 0", g.getBloomAlpha() > 0.1f);
            bloomAnim.setCurrentPlayTime(620L);
            assertEquals("波纹光效末帧 bloomAlpha 必须归零", 0f, g.getBloomAlpha(), 0.001f);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertNull("结束后 bloomAnim 引用应清理为 null 防泄漏", getFieldOn(GlassDrawable.class, g, "bloomAnim"));

            Motion.testAnimatorScale = 0f;
            g.pulseAt(50f, 50f);
            assertEquals(0f, g.getBloomAlpha(), 0.001f);
        } finally {
            Motion.testAnimatorScale = 0f;
        }
    }

    @Test
    public void testLiquidSpringCurveStartsSoftOvershootsAndSettles() {
        android.animation.TimeInterpolator ls = Motion.LIQUID_SPRING;
        assertEquals(0f, ls.getInterpolation(0f), 0.0f);
        assertEquals(1f, ls.getInterpolation(1f), 0.0f);
        assertEquals(0f, ls.getInterpolation(-0.3f), 0.0f);
        assertEquals(1f, ls.getInterpolation(1.3f), 0.0f);
        assertTrue("液态弹簧起步导数为 0（前 1% 位移极小二次缓起）不生硬跳变", ls.getInterpolation(0.01f) < 0.007f);
        float peak = 0f;
        for (int i = 1; i < 100; i++) {
            float v = ls.getInterpolation(i / 100f);
            peak = Math.max(peak, v);
            if (i >= 90) assertTrue("后段应收敛接近 1: v=" + v, Math.abs(v - 1f) < 0.015f);
        }
        assertTrue("应有约 3.8% 精致超调而非平淡直线或剧烈过冲: peak=" + peak, peak > 1.02f && peak < 1.06f);
        assertEquals(1f, ls.getInterpolation(0.999f), 0.002f);
    }

    @Test
    public void testDialogLiquidPopSpringEnvelopeAndCancelClean() {
        Motion.testAnimatorScale = 1f;
        try {
            FrameLayout decor = new FrameLayout(ctx);
            Motion.dialogLiquidPop(decor);
            assertTrue(decor.getAlpha() >= 0.3f && decor.getAlpha() < 0.4f);
            assertTrue(decor.getScaleX() >= 0.88f && decor.getScaleX() < 0.95f);
            assertTrue(decor.getTranslationY() > 0f);
            assertNotNull(decor.getTag(R.id.tag_dialog_pop_anim));

            for (int i = 0; i < 25; i++) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(45, TimeUnit.MILLISECONDS);
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1f, decor.getAlpha(), 0.0001f);
            assertEquals(1f, decor.getScaleX(), 0.0001f);
            assertEquals(1f, decor.getScaleY(), 0.0001f);
            assertEquals(0f, decor.getTranslationY(), 0.0001f);
            assertNull(decor.getTag(R.id.tag_dialog_pop_anim));

            // 打断接续与中途取消分支同步确定性验证：再次弹入取消旧动画，新动画取消后精确复位
            Motion.dialogLiquidPop(decor);
            android.animation.ValueAnimator first =
                    (android.animation.ValueAnimator) decor.getTag(R.id.tag_dialog_pop_anim);
            assertNotNull(first);
            Motion.dialogLiquidPop(decor);
            assertFalse("重复弹入必须先取消上一个弹簧动画", first.isRunning());
            android.animation.ValueAnimator second =
                    (android.animation.ValueAnimator) decor.getTag(R.id.tag_dialog_pop_anim);
            assertNotNull(second);
            assertNotSame(first, second);
            second.cancel();
            assertEquals(1f, decor.getAlpha(), 0.0001f);
            assertEquals(1f, decor.getScaleX(), 0.0001f);
            assertEquals(1f, decor.getScaleY(), 0.0001f);
            assertEquals(0f, decor.getTranslationY(), 0.0001f);
            assertNull(decor.getTag(R.id.tag_dialog_pop_anim));

            // 动画关闭立即归位
            Motion.testAnimatorScale = 0f;
            Motion.dialogLiquidPop(decor);
            assertEquals(1f, decor.getScaleX(), 0.0f);
            assertEquals(1f, decor.getAlpha(), 0.0f);
        } finally {
            Motion.testAnimatorScale = 0f;
        }
    }

    @Test
    public void testDialogUsesFadeWindowGlassSurfaceAndGlassButtons() throws Exception {
        java.io.File stylesFile = new java.io.File("res/values/styles.xml");
        java.io.File fadeInFile = new java.io.File("res/anim/hyper_dialog_fade_in.xml");
        assertTrue(stylesFile.isFile() && fadeInFile.isFile());
        String stylesXml = new String(java.nio.file.Files.readAllBytes(stylesFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        String fadeXml = new String(java.nio.file.Files.readAllBytes(fadeInFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        int stIdx = stylesXml.indexOf("name=\"QslDialogWindowAnim\"");
        assertTrue(stIdx > 0);
        String winAnimBlock = stylesXml.substring(stIdx, Math.min(stylesXml.length(), stIdx + 500));
        assertTrue("弹窗窗口进入动画必须指向纯淡入资源 hyper_dialog_fade_in",
                winAnimBlock.contains("@anim/hyper_dialog_fade_in"));
        assertTrue("弹窗窗口退出动画必须为快速纯淡出",
                winAnimBlock.contains("@anim/hyper_fade_out_quick"));
        assertTrue("hyper_dialog_fade_in.xml 必须是纯 Alpha 动画不带缩放/位移节点",
                fadeXml.contains("<alpha") && !fadeXml.contains("<scale") && !fadeXml.contains("<translate"));

        AlertDialog d = Ui.dialog(ctx)
                .setTitle("四阶柔光").setMessage("弹窗内容")
                .setPositiveButton("确定", null).setNegativeButton("取消", null)
                .show();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        try {
            View decor = d.getWindow().getDecorView();
            assertEquals(R.style.QslDialogWindowAnim, d.getWindow().getAttributes().windowAnimations);
            Button pos = d.getButton(AlertDialog.BUTTON_POSITIVE);
            Button neg = d.getButton(AlertDialog.BUTTON_NEGATIVE);
            assertNotNull(pos);
            assertNotNull(neg);
            assertTrue(pos.getBackground() instanceof GlassDrawable);
            assertTrue(((GlassDrawable) pos.getBackground()).isOpticsEnabled());
            assertTrue(neg.getBackground() instanceof GlassDrawable);
            assertEquals(1f, decor.getAlpha(), 0.001f);
            assertEquals(1f, decor.getScaleX(), 0.001f);
            assertEquals(0f, decor.getTranslationY(), 0.001f);
        } finally {
            d.dismiss();
        }
    }

    private static float thumbVisualLeft(View thumb) {
        return thumb.getLeft() + thumb.getTranslationX();
    }

    @Test
    public void testLiquidSegmentThumbInSettingsPanelGlidesAndSettles() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<NoRecreateActivity> mc = Robolectric.buildActivity(NoRecreateActivity.class).setup();
        try {
            NoRecreateActivity act = mc.get();
            SettingsPanel panel = new SettingsPanel(act, new Palette(act));
            FrameLayout host = new FrameLayout(act);
            host.addView(panel, new FrameLayout.LayoutParams(-1, -2));
            act.setContentView(host);
            View decor = act.getWindow().getDecorView();
            decor.measure(View.MeasureSpec.makeMeasureSpec(dp(ctx, 380), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dp(ctx, 1600), View.MeasureSpec.EXACTLY));
            decor.layout(0, 0, dp(ctx, 380), dp(ctx, 1600));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            View thumb = (View) field(panel, "themeThumb");
            LinearLayout row = (LinearLayout) field(panel, "themeTabsRow");
            TextView[] segs = (TextView[]) field(panel, "themeSegs");
            assertNotNull(thumb);
            assertTrue(segs[0].getWidth() > 0);
            assertEquals("初次构建滑块应直接落位在默认分段下方",
                    row.getLeft() + segs[0].getLeft(), thumbVisualLeft(thumb), 1.5f);

            Motion.testAnimatorScale = 1f;
            panel.applyThemeMode(ThemeMode.DARK);
            assertTrue(segs[2].isSelected());
            assertFalse(segs[0].isSelected());
            assertNotNull("切换分段后滑块应启动滑行拉伸动画", thumb.getTag(R.id.tag_seg_thumb_anim));
            for (int i = 0; i < 30; i++) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(40, TimeUnit.MILLISECONDS);
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            decor.measure(View.MeasureSpec.makeMeasureSpec(dp(ctx, 380), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dp(ctx, 1600), View.MeasureSpec.EXACTLY));
            decor.layout(0, 0, dp(ctx, 380), dp(ctx, 1600));
            assertNull(thumb.getTag(R.id.tag_seg_thumb_anim));
            assertEquals("动画结束后滑块精确落在深色模式分段下",
                    row.getLeft() + segs[2].getLeft(), thumbVisualLeft(thumb), 1.5f);
            assertEquals(1f, thumb.getScaleX(), 0.001f);
            assertEquals(1f, thumb.getScaleY(), 0.001f);
        } finally {
            Motion.testAnimatorScale = 0f;
            ThemeMode.set(actContext(mc), ThemeMode.SYSTEM);
            mc.pause().stop().destroy();
        }
    }

    private static Context actContext(ActivityController<?> mc) {
        return mc.get();
    }

    @Test
    public void testLiquidSegmentThumbInEditCardSwitchesTypeThumb() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<EditCardActivity> mc = Robolectric.buildActivity(EditCardActivity.class).setup();
        try {
            EditCardActivity act = mc.get();
            View decor = act.getWindow().getDecorView();
            decor.measure(View.MeasureSpec.makeMeasureSpec(dp(ctx, 380), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dp(ctx, 2000), View.MeasureSpec.EXACTLY));
            decor.layout(0, 0, dp(ctx, 380), dp(ctx, 2000));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            View thumb = (View) field(act, "typeThumb");
            LinearLayout row = (LinearLayout) field(act, "typeTabsRow");
            TextView tabIn = (TextView) field(act, "tabIn");
            TextView tabOut = (TextView) field(act, "tabOut");
            assertNotNull(thumb);
            assertEquals(row.getLeft() + tabIn.getLeft(), thumbVisualLeft(thumb), 1.5f);

            tabOut.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            decor.layout(0, 0, dp(ctx, 380), dp(ctx, 2000));
            assertEquals("点击去卡后液态滑块应立即跟随到去卡下方",
                    row.getLeft() + tabOut.getLeft(), thumbVisualLeft(thumb), 1.5f);
            assertEquals(1f, thumb.getScaleX(), 0.001f);

            tabIn.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(row.getLeft() + tabIn.getLeft(), thumbVisualLeft(thumb), 1.5f);
        } finally {
            mc.pause().stop().destroy();
        }
    }

    private static GridView buildTwoColumnGrid(Context c) {
        GridView grid = new GridView(c);
        grid.setNumColumns(2);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(8);
        grid.setAdapter(new android.widget.BaseAdapter() {
            @Override public int getCount() { return 8; }
            @Override public Object getItem(int position) { return position; }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = new TextView(c);
                tv.setText("C" + position);
                tv.setBackground(GlassDrawable.solidCard(c, new Palette(c), 18));
                tv.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, dp(c, 110)));
                return tv;
            }
        });
        return grid;
    }

    private static void layoutHost(Activity act, View root, int w, int h) {
        View decor = act.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, w, h);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void testGridItemMotionHitsRightColumnNotLeftAndResetsTilt() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            FrameLayout host = new FrameLayout(act);
            GridView grid = buildTwoColumnGrid(act);
            host.addView(grid, new FrameLayout.LayoutParams(-1, -1));
            act.setContentView(host);
            final int[] clicks = {0};
            grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
                @Override public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    clicks[0]++;
                }
            });
            Motion.bindGridItemMotion(grid);
            layoutHost(act, host, dp(ctx, 400), dp(ctx, 900));

            assertTrue(grid.getChildCount() >= 2);
            View leftCard = grid.getChildAt(0);
            View rightCard = grid.getChildAt(1);
            // 按在右列卡片的偏右位置（靠近右边缘）
            float rx = rightCard.getRight() - dp(ctx, 8);
            float ry = (rightCard.getTop() + rightCard.getBottom()) / 2f;
            long dt = android.os.SystemClock.uptimeMillis();
            grid.dispatchTouchEvent(MotionEvent.obtain(dt, dt, MotionEvent.ACTION_DOWN, rx, ry, 0));

            assertEquals("点击左列时不应缩放", 1f, leftCard.getScaleX(), 0.0001f);
            assertEquals("点右列应精确缩放右列自身（修复只比 Y 坐标误缩放左列 Bug）", 0.97f, rightCard.getScaleX(), 0.0001f);
            assertTrue("右边缘按压应产生微 3D 横向捏持倾斜", rightCard.getRotationY() > 0.5f);

            Shadows.shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS);
            long et = android.os.SystemClock.uptimeMillis();
            grid.dispatchTouchEvent(MotionEvent.obtain(dt, Math.max(et, dt + 80), MotionEvent.ACTION_UP, rx, ry, 0));
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1f, rightCard.getScaleX(), 0.001f);
            assertEquals(0f, rightCard.getRotationX(), 0.001f);
            assertEquals(0f, rightCard.getRotationY(), 0.001f);
            assertEquals("触控监听不得吞掉 GridView 原生点击", 1, clicks[0]);

            // resetVisualState 与 hardResetScale 必须同时清理 3D 旋转，防止列表复用歪斜
            View rv = grid.getChildAt(2);
            rv.setRotationX(6f);
            rv.setRotationY(-5f);
            Motion.resetVisualState(rv);
            assertEquals(0f, rv.getRotationX(), 0f);
            assertEquals(0f, rv.getRotationY(), 0f);
            rv.setRotationX(3f);
            rv.setRotationY(4f);
            Motion.hardResetScale(rv);
            assertEquals(0f, rv.getRotationX(), 0f);
            assertEquals(0f, rv.getRotationY(), 0f);
        } finally {
            Motion.testAnimatorScale = 0f;
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testDriveGlassScrollLightPhasesAndBoundsClamping() throws Exception {
        GlassDrawable g = GlassDrawable.soft(ctx, new Palette(ctx), 20);
        g.setScrollLightPhase(-3f);
        assertEquals(0f, g.getScrollLightPhase(), 0f);
        g.setScrollLightPhase(4f);
        assertEquals(1f, g.getScrollLightPhase(), 0f);

        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            FrameLayout host = new FrameLayout(act);
            GridView grid = buildTwoColumnGrid(act);
            host.addView(grid, new FrameLayout.LayoutParams(-1, -1));
            act.setContentView(host);
            layoutHost(act, host, dp(ctx, 400), dp(ctx, 700));

            Motion.driveGlassScrollLight(grid);
            float prevPhase = -1f;
            int checked = 0;
            for (int i = 0; i < grid.getChildCount(); i++) {
                android.graphics.drawable.Drawable bg = grid.getChildAt(i).getBackground();
                assertTrue(bg instanceof GlassDrawable);
                float ph = ((GlassDrawable) bg).getScrollLightPhase();
                assertTrue(ph >= 0.09f && ph <= 0.91f);
                if (i >= 2 && i % 2 == 0) {
                    assertTrue("下方行的玻璃流光相位应不小于上方行", ph >= prevPhase - 0.0001f);
                    prevPhase = ph;
                }
                checked++;
            }
            assertTrue(checked >= 4);

            // 非 GlassDrawable 子项应安全跳过不抛异常
            grid.getChildAt(0).setBackgroundColor(0xFF000000);
            Motion.driveGlassScrollLight(grid);
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testMainUiDockSearchButtonsGlassUpgradedWithoutTypeChange() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            android.widget.FrameLayout[] navPills = (android.widget.FrameLayout[]) field(act, "navPills");
            assertTrue(navPills[0].getBackground() instanceof GlassDrawable);
            assertTrue(((GlassDrawable) navPills[0].getBackground()).isOpticsEnabled());

            View fab = (View) field(act, "fab");
            assertTrue(fab.getBackground() instanceof GlassDrawable);
            assertEquals(0f, fab.getElevation(), 0.01f);

            TextView btnSelect = (TextView) field(act, "btnSelect");
            assertTrue(btnSelect.getBackground() instanceof GlassDrawable);
            assertTrue(((GlassDrawable) btnSelect.getBackground()).isOpticsEnabled());

            EditText search = (EditText) field(act, "search");
            assertTrue("搜索框背景仍须保留 TransitionDrawable 真交叉淡化结构",
                    search.getBackground() instanceof android.graphics.drawable.TransitionDrawable);
            android.graphics.drawable.TransitionDrawable td =
                    (android.graphics.drawable.TransitionDrawable) search.getBackground();
            assertTrue("搜索框空闲底色层应升级为柔光玻璃",
                    td.getDrawable(0) instanceof GlassDrawable
                            && ((GlassDrawable) td.getDrawable(0)).isOpticsEnabled());
            assertTrue("搜索框聚焦底色层应升级为柔光玻璃",
                    td.getDrawable(1) instanceof GlassDrawable
                            && ((GlassDrawable) td.getDrawable(1)).isOpticsEnabled());

            View chipReset = (View) field(act, "chipReset");
            assertTrue(chipReset.getBackground() instanceof GlassDrawable);
            assertTrue(((GlassDrawable) chipReset.getBackground()).isOpticsEnabled());
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testImageViewerGlassPillAndInfoDialogUseOpticsGlass() throws Exception {
        Motion.testAnimatorScale = 0f;
        java.io.File f1 = writeSamplePng(ctx, "round11_viewer.png");
        ArrayList<String> paths = new ArrayList<String>();
        paths.add(f1.getAbsolutePath());
        Intent it = new Intent(ctx, ImageViewerActivity.class);
        it.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, paths);
        ActivityController<ImageViewerActivity> mc = Robolectric.buildActivity(ImageViewerActivity.class, it).setup();
        try {
            ImageViewerActivity act = mc.get();
            callVoidOn(ImageViewerActivity.class, act, "showImageInfoDialog", new Class<?>[0], new Object[0]);
            AlertDialog d = (AlertDialog) field(act, "infoDialog");
            assertNotNull(d);
            assertTrue(d.isShowing());
            View decor = d.getWindow().getDecorView();
            List<View> all = new ArrayList<View>();
            collectByClass(decor, View.class, all);
            boolean foundOpticsCard = false;
            for (View v : all) {
                if (v instanceof LinearLayout && v.getBackground() instanceof GlassDrawable
                        && ((GlassDrawable) v.getBackground()).isOpticsEnabled()) {
                    foundOpticsCard = true;
                    break;
                }
            }
            assertTrue("大图详情数据弹窗内的分组小卡应升级为柔光玻璃", foundOpticsCard);
            // 详情弹窗窗口背景必须是四阶光学 GlassDrawable（solidCard）
            List<GlassDrawable> winGlasses = new ArrayList<GlassDrawable>();
            for (View v : all) {
                if (v.getBackground() instanceof GlassDrawable) winGlasses.add((GlassDrawable) v.getBackground());
            }
            assertFalse(winGlasses.isEmpty());
            boolean anyRimHighlight = false;
            for (GlassDrawable gd : winGlasses) {
                if (gd.getRimTopColor() != 0) anyRimHighlight = true;
            }
            assertTrue(anyRimHighlight);
            d.dismiss();
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testStaggerDepthParallaxAndExactCleanLanding() {
        Motion.testAnimatorScale = 1f;
        try {
            LinearLayout group = new LinearLayout(ctx);
            group.setOrientation(LinearLayout.VERTICAL);
            List<View> kids = new ArrayList<View>();
            for (int i = 0; i < 6; i++) {
                View v = new View(ctx);
                group.addView(v, new LinearLayout.LayoutParams(200, 100));
                kids.add(v);
            }
            Motion.staggerChildrenIn(group, 30, 30);
            for (int i = 0; i < kids.size(); i++) {
                View v = kids.get(i);
                assertTrue(v.getAlpha() >= 0.2f && v.getAlpha() < 0.5f);
                assertTrue(v.getTranslationY() > 0f);
            }
            assertTrue("分层景深：后序卡片应有更大的初始上浮距离形成视差层次",
                    kids.get(4).getTranslationY() > kids.get(0).getTranslationY() + 2f);

            for (int i = 0; i < 80; i++) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(40, TimeUnit.MILLISECONDS);
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            for (View v : kids) {
                assertEquals(1f, v.getAlpha(), 0f);
                assertEquals(0f, v.getTranslationY(), 0f);
                assertEquals(1f, v.getScaleX(), 0f);
                assertEquals(1f, v.getScaleY(), 0f);
                assertEquals(0f, v.getRotationX(), 0f);
                assertEquals(0f, v.getRotationY(), 0f);
            }
        } finally {
            Motion.testAnimatorScale = 0f;
        }
    }

    @Test
    public void testRelease20ChangelogEntryPresentAndVersionUpdated() throws Exception {
        Changelog.Entry v24 = findChangelogEntry("2.4");
        Changelog.Entry v20 = findChangelogEntry("2.0");
        Changelog.Entry v101 = findChangelogEntry("1.0.1");
        Changelog.Entry v10 = findChangelogEntry("1.0");
        assertNotNull("2.4 正式版日志必须存在", v24);
        assertNotNull("2.3 正式版日志必须保留", findChangelogEntry("2.3"));
        assertNotNull("2.0 正式版日志必须保留", v20);
        assertEquals("2027-01-01", v24.date);
        assertEquals("2.4 应有 8 条正式版更新", 8, v24.items.length);
        assertEquals("2026-12-27", v20.date);
        assertTrue(v20.items.length >= 18);
        assertNotNull(v101);
        assertNotNull(v10);
        assertEquals("正式版 2.4 发布后日志数组只保留 5 条正式版", 5, Changelog.ALL.length);
        assertEquals("2.4 必须置顶第 1 条", "2.4", Changelog.ALL[0].version);
        assertEquals("2.3 排在第 2 条", "2.3", Changelog.ALL[1].version);
        assertEquals("2.0 排在第 3 条", "2.0", Changelog.ALL[2].version);
        assertEquals("1.0.1 排在第 4 条", "1.0.1", Changelog.ALL[3].version);
        assertEquals("1.0 须排在日志数组末尾", Changelog.ALL.length - 1, java.util.Arrays.asList(Changelog.ALL).indexOf(v10));
        for (Changelog.Entry e : Changelog.ALL) {
            assertFalse("正式版发布后不得残留独立测试版日志条目", e.version.contains("测试版"));
        }

        java.io.File mf = new java.io.File("AndroidManifest.xml");
        if (!mf.isFile()) mf = new java.io.File("../AndroidManifest.xml");
        assertTrue("应能读取工程 AndroidManifest.xml", mf.isFile());
        String xml = new String(java.nio.file.Files.readAllBytes(mf.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(xml.contains("android:versionName=\"2.4\""));
        assertTrue(xml.contains("android:versionCode=\"51\""));
        assertTrue("清单必须注册 WelcomeActivity", xml.contains("android:name=\".WelcomeActivity\""));
    }

    private static int countViewOfType(View v, Class<?> cls) {
        int n = cls.isInstance(v) ? 1 : 0;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += countViewOfType(g.getChildAt(i), cls);
        }
        return n;
    }

    @Test
    public void testRound14Welcome20RendersHeroFeaturesAndLightDarkThemes() throws Exception {
        ThemeMode.set(ctx, ThemeMode.LIGHT);
        ActivityController<WelcomeActivity> c1 = Robolectric.buildActivity(WelcomeActivity.class).setup();
        WelcomeActivity act1 = c1.get();
        View root1 = act1.getWindow().getDecorView();
        assertEquals("欢迎来到 2.4 标题精确匹配", 1, countTextExact(root1, "欢迎来到 2.4"));
        assertNotNull(findByText(root1, "每一次空中相遇，都值得被认真珍藏"));
        assertNotNull(findByText(root1, "2.4 正式版"));
        assertNotNull(findByText(root1, "本次更新亮点"));
        assertNotNull(findByText(root1, "7 项贴心改进"));
        assertNotNull(findByText(root1, "73！愿每一次 CQ 都有回响"));
        View cta = findByText(root1, "开启 2.4 新体验");
        assertNotNull(cta);

        String[] titles = {
                "定性功率不再丢", "思考预算更充裕", "每日检查软件更新", "设置页说明更清爽",
                "自动更新可关闭", "协议升级至 v6", "版本与日志同步"
        };
        for (String s : titles) assertNotNull("欢迎页缺少特性标题：" + s, findByText(root1, s));

        // 7 张特性卡图标 View + 玻璃背景 + 关闭动画时全部处于稳定终态（alpha=1, scale=1, ty=0）
        assertEquals("应有 7 个定制特性图标", 7, countViewOfType(root1, Class.forName("com.laowangbenzun.qslcard.WelcomeActivity$FeatureIconView")));
        assertTrue("至少 1 个 Hero 大徽章插画", countViewOfType(root1, Class.forName("com.laowangbenzun.qslcard.WelcomeActivity$HeroEmblemView")) == 1);
        for (String s : titles) {
            View titleTv = findByText(root1, s);
            View cardView = titleTv;
            while (cardView != null && !(cardView.getBackground() instanceof GlassDrawable)) {
                cardView = (cardView.getParent() instanceof View) ? (View) cardView.getParent() : null;
            }
            assertNotNull("特性卡片背景应为玻璃 GlassDrawable", cardView);
            assertEquals("关闭动画时卡片终态透明度必须为 1", 1f, cardView.getAlpha(), 0.001f);
            assertEquals("关闭动画时卡片终态位移必须为 0", 0f, cardView.getTranslationY(), 0.001f);
        }

        // 点击 CTA 正常关闭
        cta.performClick();
        assertTrue("点击「开启 2.4 新体验」必须关闭欢迎页", act1.isFinishing());
        c1.pause().stop().destroy();

        // 深色模式完整渲染与主题色适配
        ThemeMode.set(ctx, ThemeMode.DARK);
        ActivityController<WelcomeActivity> c2 = Robolectric.buildActivity(WelcomeActivity.class).setup();
        WelcomeActivity act2 = c2.get();
        Palette pd = (Palette) getFieldOn(WelcomeActivity.class, act2, "p");
        assertTrue("设置深色模式后欢迎页 Palette.dark 必须为 true", pd.dark);
        View titleDark = findByText(act2.getWindow().getDecorView(), "欢迎来到 2.4");
        assertNotNull(titleDark);
        assertEquals(1, countTextExact(act2.getWindow().getDecorView(), "73！愿每一次 CQ 都有回响"));
        findByText(act2.getWindow().getDecorView(), "开启 2.4 新体验").performClick();
        assertTrue(act2.isFinishing());
        c2.pause().stop().destroy();
    }

    private static int countTextExact(View v, String s) {
        int n = (v instanceof TextView && s.contentEquals(((TextView) v).getText())) ? 1 : 0;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += countTextExact(g.getChildAt(i), s);
        }
        return n;
    }

    @Test
    public void testRound14Welcome20AutoShowsOnceAndConsentGated() throws Exception {
        android.content.SharedPreferences sp = ctx.getSharedPreferences("app", Context.MODE_PRIVATE);
        Consent.setAgreed(ctx);
        sp.edit().putInt("seen_version", 48).apply();

        ActivityController<MainActivity> c1 = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act1 = c1.get();
        // Robolectric manifest=NONE 默认 versionCode=0 -> 自动调用不弹，避免干扰普通启动
        assertNull(Shadows.shadowOf(act1).peekNextStartedActivityForResult());

        // 模拟从 versionCode 48 升级到 49：首次弹 WelcomeActivity 并立即写已读版本
        Shadows.shadowOf(act1).getNextStartedActivityForResult();
        callVoidOn(MainActivity.class, act1, "maybeShowWelcomeForVersion", new Class<?>[]{int.class}, new Object[]{49});
        org.robolectric.shadows.ShadowActivity.IntentForResult first = Shadows.shadowOf(act1).getNextStartedActivityForResult();
        assertNotNull("48 升级到 49 必须自动启动欢迎页", first);
        assertEquals(WelcomeActivity.class.getName(), first.intent.getComponent().getClassName());
        assertEquals("跳转前必须已写入 seen_version=49 防重复弹", 49, sp.getInt("seen_version", 0));

        // 再次进入 / 旋转重建不再自动弹
        callVoidOn(MainActivity.class, act1, "maybeShowWelcomeForVersion", new Class<?>[]{int.class}, new Object[]{49});
        assertNull("同版本第二次不得重复弹欢迎页", Shadows.shadowOf(act1).peekNextStartedActivityForResult());
        ActivityController<MainActivity> c2 = Robolectric.buildActivity(MainActivity.class).setup();
        assertNull("重建后的 MainActivity 在已读同版本时 onCreate 不得自动弹欢迎页",
                Shadows.shadowOf(c2.get()).peekNextStartedActivityForResult());
        c2.pause().stop().destroy();
        c1.pause().stop().destroy();

        // 未同意协议时绝不弹欢迎页也不更新已读标记
        Consent.revoke(ctx);
        ActivityController<MainActivity> c3 = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act3 = c3.get();
        assertTrue(act3.isFinishing());
        Shadows.shadowOf(act3).getNextStartedActivityForResult(); // 清掉 onCreate 启动的 AgreementActivity
        sp.edit().putInt("seen_version", 48).apply();
        callVoidOn(MainActivity.class, act3, "maybeShowWelcomeForVersion", new Class<?>[]{int.class}, new Object[]{49});
        assertNull("协议未同意时禁止弹欢迎页", Shadows.shadowOf(act3).peekNextStartedActivityForResult());
        assertEquals(48, sp.getInt("seen_version", 0));
        c3.pause().stop().destroy();
        Consent.setAgreed(ctx);
    }

    @Test
    public void testRound14SettingsAndAboutManualWelcomeEntrancesWork() throws Exception {
        ActivityController<MainActivity> c1 = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity act1 = c1.get();
        callVoidOn(MainActivity.class, act1, "selectPage", new Class<?>[]{int.class, boolean.class}, new Object[]{2, false});
        View panel = (View) getFieldOn(MainActivity.class, act1, "settingsPage");
        View bannerBtn = findByText(panel, "探索 2.4 新特性");
        assertNotNull("设置页必须提供「探索 2.4 新特性」入口", bannerBtn);
        Shadows.shadowOf(act1).getNextStartedActivityForResult();
        View clickTarget = bannerBtn;
        while (clickTarget.getParent() instanceof View && !clickTarget.isClickable()) {
            clickTarget = (View) clickTarget.getParent();
        }
        assertTrue(clickTarget.isClickable());
        clickTarget.performClick();
        org.robolectric.shadows.ShadowActivity.IntentForResult ir = Shadows.shadowOf(act1).getNextStartedActivityForResult();
        assertNotNull(ir);
        assertEquals(WelcomeActivity.class.getName(), ir.intent.getComponent().getClassName());
        c1.pause().stop().destroy();

        ActivityController<AboutActivity> c2 = Robolectric.buildActivity(AboutActivity.class).setup();
        AboutActivity act2 = c2.get();
        View b = findByText(act2.getWindow().getDecorView(), "2.4 新特性一览");
        assertNotNull(b);
        assertTrue(b.isClickable());
        b.performClick();
        org.robolectric.shadows.ShadowActivity.IntentForResult ir2 = Shadows.shadowOf(act2).getNextStartedActivityForResult();
        assertNotNull(ir2);
        assertEquals(WelcomeActivity.class.getName(), ir2.intent.getComponent().getClassName());
        assertFalse("从关于页打开欢迎页不应关闭关于页", act2.isFinishing());
        c2.pause().stop().destroy();
    }

    private static void fillValidEditFields(EditCardActivity act, String callsign) throws Exception {
        ((EditText) getFieldOn(EditCardActivity.class, act, "etCallsign")).setText(callsign);
        ((EditText) getFieldOn(EditCardActivity.class, act, "etBand")).setText("20m");
        ((EditText) getFieldOn(EditCardActivity.class, act, "etFreq")).setText("14.270");
        ((EditText) getFieldOn(EditCardActivity.class, act, "etGrid")).setText("OL23");
        ((EditText) getFieldOn(EditCardActivity.class, act, "etMyGrid")).setText("PM04AB");
    }

    @Test
    public void testRound13SaveShowsSuccessToastOnlyOnRealSave() throws Exception {
        // 1) 新建去卡保存成功 -> 恰好 1 条 Toast，文案精确为「保存成功」，SHORT 时长，页面关闭，数据库已写入
        ShadowToast.reset();
        Intent it = new Intent(ctx, EditCardActivity.class);
        it.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        ActivityController<EditCardActivity> c1 = Robolectric.buildActivity(EditCardActivity.class, it).setup();
        EditCardActivity act1 = c1.get();
        fillValidEditFields(act1, "BA6TST");
        ((EditText) getFieldOn(EditCardActivity.class, act1, "etNotes")).setText("第一次保存备注");
        ShadowToast.reset();
        View saveBtn1 = findByText(act1.getWindow().getDecorView(), "保存");
        assertNotNull(saveBtn1);
        saveBtn1.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("新建保存成功必须恰好弹出 1 条 Toast（不多弹不漏弹）", 1, ShadowToast.shownToastCount());
        assertEquals("保存成功", ShadowToast.getTextOfLatestToast());
        assertNotNull(ShadowToast.getLatestToast());
        assertEquals("保存成功提示应为短时长 Toast.LENGTH_SHORT",
                android.widget.Toast.LENGTH_SHORT, ShadowToast.getLatestToast().getDuration());
        assertTrue("保存成功后编辑页应正常 finish 返回上一页", act1.isFinishing());
        long savedId = 0;
        for (QslCard cd : db.all()) {
            if ("BA6TST".equals(cd.callsign)) savedId = cd.id;
        }
        assertTrue("保存成功后数据库中必须查到刚保存的卡片", savedId > 0);
        c1.pause().stop().destroy();

        // 2) 编辑已有卡片保存成功 -> 同样弹出「保存成功」且数据库字段更新
        ShadowToast.reset();
        Intent it2 = new Intent(ctx, EditCardActivity.class);
        it2.putExtra(EditCardActivity.EXTRA_ID, savedId);
        ActivityController<EditCardActivity> c2 = Robolectric.buildActivity(EditCardActivity.class, it2).setup();
        EditCardActivity act2 = c2.get();
        ((EditText) getFieldOn(EditCardActivity.class, act2, "etNotes")).setText("修改后的备注内容");
        ShadowToast.reset();
        findByText(act2.getWindow().getDecorView(), "保存").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, ShadowToast.shownToastCount());
        assertEquals("保存成功", ShadowToast.getTextOfLatestToast());
        assertTrue(act2.isFinishing());
        assertEquals("修改后的备注内容", db.get(savedId).notes);
        c2.pause().stop().destroy();

        // 3) 空呼号 -> 绝不弹「保存成功」，不关闭页面，提示具体原因
        ShadowToast.reset();
        ActivityController<EditCardActivity> c3 = Robolectric.buildActivity(EditCardActivity.class).setup();
        EditCardActivity act3 = c3.get();
        fillValidEditFields(act3, "BG7BAD");
        ((EditText) getFieldOn(EditCardActivity.class, act3, "etCallsign")).setText("   ");
        ShadowToast.reset();
        findByText(act3.getWindow().getDecorView(), "保存").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertFalse("输入校验失败不应关闭页面", act3.isFinishing());
        assertEquals(1, ShadowToast.shownToastCount());
        assertEquals("先填呼号", ShadowToast.getTextOfLatestToast());
        assertFalse("失败时绝不能出现保存成功字样", ShadowToast.getTextOfLatestToast().contains("保存成功"));
        c3.pause().stop().destroy();

        // 4) 非法网格 -> 同样不弹「保存成功」
        ShadowToast.reset();
        ActivityController<EditCardActivity> c4 = Robolectric.buildActivity(EditCardActivity.class).setup();
        EditCardActivity act4 = c4.get();
        fillValidEditFields(act4, "BG7BAD");
        ((EditText) getFieldOn(EditCardActivity.class, act4, "etGrid")).setText("ZZ9ZZ");
        ShadowToast.reset();
        findByText(act4.getWindow().getDecorView(), "保存").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertFalse(act4.isFinishing());
        assertEquals(1, ShadowToast.shownToastCount());
        assertFalse(ShadowToast.getTextOfLatestToast().contains("保存成功"));
        c4.pause().stop().destroy();
    }

    @Test
    public void testRound13PendingImportAndLinkMergeToast() throws Exception {
        // 1) 来卡新建触发自动联动建去卡：只弹 1 条 Toast，以「保存成功」开头并附联动说明，绝不顶掉或连弹
        ShadowToast.reset();
        Intent it = new Intent(ctx, EditCardActivity.class);
        it.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c1 = Robolectric.buildActivity(EditCardActivity.class, it).setup();
        EditCardActivity act1 = c1.get();
        fillValidEditFields(act1, "JA1LNK");
        ShadowToast.reset();
        findByText(act1.getWindow().getDecorView(), "保存").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(act1.isFinishing());
        assertEquals("来卡触发联动时也只允许弹 1 条 Toast，不连弹不顶掉", 1, ShadowToast.shownToastCount());
        String txt = ShadowToast.getTextOfLatestToast();
        assertNotNull(txt);
        assertTrue("来卡联动合并提示也必须明确提示保存成功，实际为：" + txt, txt.startsWith("保存成功"));
        assertTrue("合并提示应附带联动去向说明", txt.contains("已自动新建待寄出去卡") && txt.contains("JA1LNK"));
        boolean foundOut = false;
        for (QslCard cd : db.all()) {
            if (cd.type == 1 && "JA1LNK".equals(cd.callsign)) foundOut = true;
        }
        assertTrue("来卡联动应真实创建对应去卡", foundOut);
        c1.pause().stop().destroy();

        // 2) 照片仍在后台导入时点保存 -> 只提示导入中，不弹保存成功；导入结束自动续存后才弹「保存成功」
        Intent it2 = new Intent(ctx, EditCardActivity.class);
        it2.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        ActivityController<EditCardActivity> c2 = Robolectric.buildActivity(EditCardActivity.class, it2).setup();
        EditCardActivity act2 = c2.get();
        fillValidEditFields(act2, "BG7IMP");
        Field pf = EditCardActivity.class.getDeclaredField("pendingImports");
        pf.setAccessible(true);
        pf.setInt(act2, 1);
        int beforeCount = db.all().size();
        ShadowToast.reset();
        findByText(act2.getWindow().getDecorView(), "保存").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertFalse("照片未导入完成时不得直接 finish", act2.isFinishing());
        assertEquals(1, ShadowToast.shownToastCount());
        assertFalse(ShadowToast.getTextOfLatestToast().contains("保存成功"));
        assertEquals("挂起期间绝不能写入数据库卡片", beforeCount, db.all().size());

        // 模拟后台导入完成自动续存（与 importInto 回调中 pendingImports 归零后调用 save() 一致）
        ShadowToast.reset();
        pf.setInt(act2, 0);
        callVoidOn(EditCardActivity.class, act2, "save", new Class<?>[0], new Object[0]);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue("导入完成续存成功后应正常关闭页面", act2.isFinishing());
        assertEquals(1, ShadowToast.shownToastCount());
        assertEquals("保存成功", ShadowToast.getTextOfLatestToast());
        boolean foundImp = false;
        for (QslCard cd : db.all()) {
            if ("BG7IMP".equals(cd.callsign)) foundImp = true;
        }
        assertTrue(foundImp);
        c2.pause().stop().destroy();
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void testRound12BackdropBlurGaussianMeltAndScreenAlignment() {
        BackdropBlur blur = new BackdropBlur();
        View src = new View(ctx) {
            @Override public void draw(Canvas c) {
                android.graphics.Paint p = new android.graphics.Paint();
                p.setColor(0xFFFF0000);
                c.drawRect(0, 0, 540, 2280, p);
                p.setColor(0xFF0000FF);
                c.drawRect(540, 0, 1080, 2280, p);
            }
        };
        src.layout(0, 0, 1080, 2280);
        blur.capture(src, 0xFFFFFFFF);
        assertTrue("有效尺寸 View 抓取后模糊缓存必须就绪", blur.isReady());
        assertEquals(72, blur.getBitmapWidth());

        // 玻璃横跨红蓝分界线 x=540：内部左端红、右端蓝、正中紫（证明真模糊融色且坐标对位准确）
        View anchor = new View(ctx);
        anchor.layout(400, 100, 680, 300);
        GlassDrawable g = GlassDrawable.soft(ctx, new Palette(ctx), 20);
        g.setBackdrop(blur, anchor);
        g.setColors(0x00000000, 0x00000000);
        g.setRimColors(0, 0);
        g.setBorder(0, 0);

        Bitmap out = Bitmap.createBitmap(1080, 400, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        cv.translate(400, 100);
        g.setBounds(0, 0, 280, 200);
        g.draw(cv);

        int leftPx = out.getPixel(412, 200);
        int midPx = out.getPixel(540, 200);
        int rightPx = out.getPixel(668, 200);
        assertTrue("玻璃左侧远处应保持高纯度红: " + Integer.toHexString(leftPx),
                Color.red(leftPx) > 210 && Color.blue(leftPx) < 60);
        assertTrue("玻璃右侧远处应保持高纯度蓝: " + Integer.toHexString(rightPx),
                Color.blue(rightPx) > 210 && Color.red(rightPx) < 60);
        assertTrue("红蓝分界线处应被真模糊融成紫色（R、B 均高、G 低）: " + Integer.toHexString(midPx),
                Color.red(midPx) > 100 && Color.blue(midPx) > 100 && Color.green(midPx) < 80);

        // 窄带纵向偏移验证：上半红下半绿，采样带 [900..1380] 跨过 y=1140 分界线
        View vsrc = new View(ctx) {
            @Override public void draw(Canvas c) {
                android.graphics.Paint p = new android.graphics.Paint();
                p.setColor(0xFFFF0000);
                c.drawRect(0, 0, 1080, 1140, p);
                p.setColor(0xFF00FF00);
                c.drawRect(0, 1140, 1080, 2280, p);
            }
        };
        vsrc.layout(0, 0, 1080, 2280);
        BackdropBlur bandBlur = new BackdropBlur();
        bandBlur.captureLayers(null, vsrc, 0xFFFFFFFF, 900, 1380);
        assertTrue(bandBlur.isReady());

        View anchor2 = new View(ctx);
        anchor2.layout(200, 1130, 500, 1150);
        GlassDrawable g2 = GlassDrawable.soft(ctx, new Palette(ctx), 12);
        g2.setBackdrop(bandBlur, anchor2);
        g2.setColors(0, 0);
        g2.setRimColors(0, 0);
        g2.setBorder(0, 0);
        Bitmap out2 = Bitmap.createBitmap(600, 20, Bitmap.Config.ARGB_8888);
        Canvas cv2 = new Canvas(out2);
        cv2.translate(200, 0);
        g2.setBounds(0, 0, 300, 20);
        g2.draw(cv2);
        int bandMid = out2.getPixel(250, 10);
        assertTrue("窄带采样在屏幕 y=1140 分界线处应融成黄绿色（R、G 均高），证明 bandTop 偏移对位正确: " + Integer.toHexString(bandMid),
                Color.red(bandMid) > 100 && Color.green(bandMid) > 100);

        // 异常与空 View 安全保护
        BackdropBlur empty = new BackdropBlur();
        empty.capture(new View(ctx), 0xFFFFFFFF);
        assertFalse(empty.isReady());
        empty.captureLayers(null, null, 0xFFFFFFFF);
        assertFalse(empty.isReady());
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void testRound12CleanGlassTranslucentAndNoBottomDarkBand() {
        Palette p = new Palette(ctx);
        // 玻璃膜本身应具备真实透光率（不再 92%~98% 实白），密集卡比悬浮卡稍浓
        assertTrue((p.glassTop >>> 24) >= 140 && (p.glassTop >>> 24) <= 195);
        assertTrue((p.solidTop >>> 24) > (p.glassTop >>> 24) && (p.solidTop >>> 24) < 235);

        Bitmap bmp = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFF3A8DFF); // 纯天蓝底色
        GlassDrawable g = GlassDrawable.soft(ctx, p, 24f);
        cv.save();
        cv.translate(20, 20);
        g.setBounds(0, 0, 560, 360);
        g.draw(cv);
        cv.restore();

        // 底板是纯蓝（R=0x3A），若玻璃是实白贴纸 R 会接近 255 且 B 与底色完全无关；真透光玻璃会同时透出底色蓝分量
        int center = bmp.getPixel(300, 200);
        assertTrue("玻璃必须真实透出底色蓝分量而非纯白贴纸: " + Integer.toHexString(center),
                Color.blue(center) >= 200 && Color.red(center) > 0x70 && Color.red(center) < 0xEE);

        // 底部内侧无灰黑晕染暗带：底部亮度不得低于中心太多，顶部受光柔于或亮于底部
        float centerLum = lum(center);
        float bottomLum = lum(bmp.getPixel(300, 20 + 360 - 12));
        float topLum = lum(bmp.getPixel(300, 20 + 14));
        assertTrue("底部内侧不得出现灰黑暗带（bottomLum=" + bottomLum + ", centerLum=" + centerLum + "）",
                bottomLum >= centerLum - 0.05f);
        assertTrue("天光受光应来自顶部而非底部发光条", topLum >= bottomLum - 0.01f);
    }

    @Test
    public void testRound12DialogBackdropBindingAndMainDockFrostedSetup() throws Exception {
        Motion.testAnimatorScale = 0f;
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            // Dock 模糊绑定与窄带就绪（在完整布局后触发一次刷新）
            FrameLayout rootFrame = (FrameLayout) field(act, "rootFrame");
            rootFrame.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
            rootFrame.layout(0, 0, 1080, 2280);
            callVoidOn(MainActivity.class, act, "performDockBlur", new Class<?>[0], new Object[0]);
            BackdropBlur dockBlur = (BackdropBlur) field(act, "dockBlur");
            assertTrue("主页 Dock BackdropBlur 应成功抓取后方内容并进入就绪态", dockBlur.isReady());

            View dockBar = (View) field(act, "dockBlurBarView");
            assertTrue(dockBar.getBackground() instanceof GlassDrawable);
            GlassDrawable dockGlass = (GlassDrawable) dockBar.getBackground();
            assertSame(dockBlur, dockGlass.getBackdrop());
            assertEquals(p8(act), dockGlass.getFillTop()); // 模糊就绪后自动切到薄 tint

            // 弹窗窗口背景绑定 BackdropBlur 且为圆角 GlassDrawable
            AlertDialog d = Ui.dialog(act).setTitle("毛玻璃").setMessage("弹窗测试")
                    .setPositiveButton("确定", null).show();
            try {
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                android.graphics.drawable.Drawable wbg = null;
                Class<?> wc = d.getWindow().getClass();
                while (wc != null && wbg == null) {
                    try {
                        Field wf = wc.getDeclaredField("mBackgroundDrawable");
                        wf.setAccessible(true);
                        wbg = (android.graphics.drawable.Drawable) wf.get(d.getWindow());
                    } catch (NoSuchFieldException nsf) {
                        wc = wc.getSuperclass();
                    }
                }
                assertTrue(wbg instanceof GlassDrawable);
                GlassDrawable dg = (GlassDrawable) wbg;
                assertNotNull(dg.getBackdrop());
                assertTrue(dg.isOpticsEnabled());
                assertTrue(dg.getCornerRadius() > 0f);
            } finally {
                d.dismiss();
            }

            // 动画开启下高频 requestDockBlur 节流合并不抛异常，销毁后 handler 清空无泄漏
            Motion.testAnimatorScale = 1f;
            for (int i = 0; i < 10; i++) {
                callVoidOn(MainActivity.class, act, "requestDockBlur",
                        new Class<?>[]{boolean.class}, new Object[]{Boolean.FALSE});
            }
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Motion.testAnimatorScale = 0f;
        } finally {
            Motion.testAnimatorScale = 0f;
            mc.pause().stop().destroy();
        }
    }

    private static int p8(MainActivity act) {
        Palette p = new Palette(act);
        return p.dark ? 0x8C1B283F : 0x8CFFFFFF;
    }

    @Test
    public void testRound15AboutRemovesQrzAndUsesNewBuildFooter() throws Exception {
        ActivityController<AboutActivity> c = Robolectric.buildActivity(AboutActivity.class).setup();
        AboutActivity act = c.get();
        View root = act.getWindow().getDecorView();

        assertNull("关于页不得再包含个人 QRZ 网址", findTextContains(root, "qrz.com"));
        assertNull("关于页不得再展示「QRZ 主页」入口", findTextContains(root, "QRZ 主页"));
        assertNull("旧构建说明 DSH Go 必须移除", findTextContains(root, "DSH Go"));

        View built = findByText(root, "使用 DeepSeek V4.1 Flash / Kimi K3.2 Flash 构建");
        assertNotNull("底部灰色构建字必须改为指定的 DeepSeek / Kimi 说明", built);

        assertNotNull("作者呼号 BH6TJU 仍保留", findByText(root, "BH6TJU"));
        assertNotNull("作者邮箱行仍保留", findTextContains(root, "laowangbenzun@qq.com"));
        assertNotNull(findByText(root, "1.0.1"));
        assertNotNull(findByText(root, "1.0"));
        c.pause().stop().destroy();

        assertEquals("正式版发布只保留 5 条正式版日志", 5, Changelog.ALL.length);
        StringBuilder sb24 = new StringBuilder();
        StringBuilder sb23 = new StringBuilder();
        StringBuilder sb = new StringBuilder();
        for (Changelog.Entry e : Changelog.ALL) {
            boolean isFormal = "2.4".equals(e.version) || "2.3".equals(e.version) || "2.0".equals(e.version)
                    || "1.0.1".equals(e.version) || "1.0".equals(e.version);
            assertTrue("仅允许 5 个正式版版本号", isFormal);
            assertFalse("正式版版本号不得含测试版字样: " + e.version, e.version.contains("测试版"));
            for (String it : e.items) {
                assertFalse("正式版日志正文不得夹带测试版条目: " + it, it.contains("测试版"));
                if ("2.4".equals(e.version)) sb24.append(it).append('\n');
                if ("2.3".equals(e.version)) sb23.append(it).append('\n');
                if ("2.0".equals(e.version)) sb.append(it).append('\n');
            }
        }
        String merged24 = sb24.toString();
        String[] keys24 = {
                "软件更新", "GitHub", "每 24 小时", "设置页", "自动检查更新", "检查软件更新", "手动入口",
                "高功率", "备注", "8192", "16384", "32768", "max_tokens", "length", "退回本地规则",
                "感叹号", "启动与输入说明", "协议 v6", "INTERNET 与 RECORD_AUDIO 两项",
                "versionCode 为 51", "ADIF PROGRAMVERSION"
        };
        for (String k : keys24) {
            assertTrue("2.4 合并日志必须覆盖本次更新的关键内容: " + k, merged24.contains(k));
        }
        String merged23 = sb23.toString();
        String[] keys23 = {
                "通联", "AI 语音", "DeepSeek", "动态提示词", "思考强度", "近形呼号", "UVK6", "PTT",
                "语音识别历史", "内嵌键盘", "历史呼号", "MY_RIG", "MY_ANTENNA", "TX_PWR", "默认值",
                "统计", "LoTW", "一言", "多选", "图片目录", "保存到相册", "Pictures/QSL卡片",
                "powered by laowangbenzun", "versionCode 为 50"
        };
        for (String k : keys23) {
            assertTrue("2.3 合并日志必须覆盖各内部迭代的实质更新: " + k, merged23.contains(k));
        }
        String merged = sb.toString();
        String[] keys = {
                "2.0 大版本更新欢迎页", "UTC", "同呼号去卡", "多 QSO 合卡", "extra_qsos.csv",
                "ADIF 3.1", "UTF-16", "gzip", "深色模式", "BackdropBlur", "LIQUID_SPRING",
                "横滑", "键盘", "EXIF", "多选", "草稿", "MD5", "Toast", "QRZ", "清空"
        };
        for (String k : keys) {
            assertTrue("2.0 合并日志必须保持原貌: " + k, merged.contains(k));
        }

        java.io.File mdFile = new java.io.File("CHANGELOG.md");
        if (!mdFile.isFile()) mdFile = new java.io.File("../CHANGELOG.md");
        assertTrue(mdFile.isFile());
        String mdText = new String(java.nio.file.Files.readAllBytes(mdFile.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        assertFalse("正式版 CHANGELOG.md 不得残留独立测试版小节", mdText.contains("## [测试版 "));
        int f24Idx = mdText.indexOf("## [2.4]");
        int f23Idx = mdText.indexOf("## [2.3]");
        int formalIdx = mdText.indexOf("## [2.0]");
        assertTrue(f24Idx >= 0 && f23Idx > f24Idx && formalIdx > f23Idx);
        String formalPart = mdText.substring(f24Idx);
        assertFalse("CHANGELOG.md 正式版小节区域不得夹带测试版日志", formalPart.contains("测试版"));
        assertTrue(mdText.contains("## [2.0]") && mdText.contains("## [1.0.1] -") && mdText.contains("## [1.0] -"));

        java.io.File archFile = new java.io.File("CHANGELOG-TEST.md");
        if (!archFile.isFile()) archFile = new java.io.File("../CHANGELOG-TEST.md");
        assertTrue("测试历史归档文件必须存在", archFile.isFile());
        String arch = new String(java.nio.file.Files.readAllBytes(archFile.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("归档文件完整保留最早、2.0 前最后与 2.3 前内部迭代小节",
                arch.contains("20261226-02") && arch.contains("20261227-13")
                        && arch.contains("序号 17") && arch.contains("序号 31")
                        && arch.contains("序号 32") && arch.contains("序号 34")
                        && arch.contains("测试包 20270101-34"));
    }

    @Test
    public void testRound15AgreementViewOnlyComplianceAndConsentVersion() throws Exception {
        assertTrue("Consent.VERSION 应不低于 4（后续版本递增兼容）", Consent.VERSION >= 4);

        Field f = AgreementActivity.class.getDeclaredField("AGREEMENT");
        f.setAccessible(true);
        String text = (String) f.get(null);
        assertFalse(text.toLowerCase(java.util.Locale.US).contains("qrz"));
        assertTrue(text.contains("最小权限声明") && text.contains("未在系统中声明相机") && text.contains("RECORD_AUDIO"));
        assertTrue(text.contains("崩溃日志本地留存") && text.contains("设置 → 运行日志"));
        assertTrue(text.contains("不共享") || text.contains("共享、转让"));
        assertTrue(text.contains("撤回同意用户协议") && text.contains("用户协议与隐私政策"));
        assertTrue(text.contains("未成年人") && text.contains("除法律法规另有强制性规定外"));
        assertTrue(text.contains("未经作者许可") && text.contains("更新日期：2027年"));
        assertTrue("协议必须说明软件更新检查及 GitHub 接口", text.contains("软件更新检查")
                && text.contains("api.github.com/repos/laowangbenzun/QSL-card-recorder/releases/latest"));
        assertTrue("协议必须说明关闭自动检查后仍可手动检查", text.contains("关闭自动检查（关闭后仍可手动检查）"));
        assertTrue("协议必须保留关闭全部联网功能后的本地说明", text.contains("不启用软件更新检查时"));

        // 首启模式保持双按钮
        ActivityController<AgreementActivity> cFirst = Robolectric.buildActivity(AgreementActivity.class).setup();
        View rf = cFirst.get().getWindow().getDecorView();
        assertNotNull(findByText(rf, "同意并继续"));
        assertNotNull(findByText(rf, "不同意"));
        cFirst.pause().stop().destroy();

        // 未同意状态下纯查阅不会偷偷写入同意，关闭也不写同意
        Consent.revoke(ctx);
        Intent vi = new Intent(ctx, AgreementActivity.class);
        vi.putExtra(AgreementActivity.EXTRA_VIEW_ONLY, true);
        ActivityController<AgreementActivity> cView = Robolectric.buildActivity(AgreementActivity.class, vi).setup();
        AgreementActivity va = cView.get();
        View rv = va.getWindow().getDecorView();
        assertNull("纯查阅模式不得显示「同意并继续」", findByText(rv, "同意并继续"));
        assertNull("纯查阅模式不得显示「不同意」", findByText(rv, "不同意"));
        assertNotNull(findByText(rv, "用户协议与隐私政策"));
        assertFalse("纯查阅不得自动写入同意状态", Consent.hasAgreed(ctx));
        va.finish();
        assertFalse("关闭查阅页也不得改变同意状态", Consent.hasAgreed(ctx));
        cView.pause().stop().destroy();

        // 已同意状态下打开纯查阅同样保持已同意
        Consent.setAgreed(ctx);
        ActivityController<AgreementActivity> cView2 = Robolectric.buildActivity(AgreementActivity.class, vi).setup();
        cView2.get().finish();
        assertTrue("已同意用户在查阅后仍保持已同意", Consent.hasAgreed(ctx));
        cView2.pause().stop().destroy();

        // 设置页入口跳转携带 EXTRA_VIEW_ONLY
        ActivityController<MainActivity> cm = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity ma = cm.get();
        callVoidOn(MainActivity.class, ma, "selectPage", new Class<?>[]{int.class, boolean.class}, new Object[]{2, false});
        View panel = (View) getFieldOn(MainActivity.class, ma, "settingsPage");
        View entry = findByText(panel, "用户协议与隐私政策");
        assertNotNull("设置页必须新增「用户协议与隐私政策」查阅入口", entry);
        Shadows.shadowOf(ma).getNextStartedActivityForResult();
        View clickTarget = entry;
        while (clickTarget.getParent() instanceof View && !clickTarget.isClickable()) {
            clickTarget = (View) clickTarget.getParent();
        }
        assertTrue(clickTarget.isClickable());
        clickTarget.performClick();
        org.robolectric.shadows.ShadowActivity.IntentForResult ir = Shadows.shadowOf(ma).getNextStartedActivityForResult();
        assertNotNull(ir);
        assertEquals(AgreementActivity.class.getName(), ir.intent.getComponent().getClassName());
        assertTrue(ir.intent.getBooleanExtra(AgreementActivity.EXTRA_VIEW_ONLY, false));
        cm.pause().stop().destroy();
        Consent.setAgreed(ctx);
    }

    @Test
    public void testRound15ClearLogsRemovesInternalAndExternalCopies() throws Exception {
        java.io.File internal = new java.io.File(ctx.getFilesDir(), "crash-log.txt");
        java.io.File externalDir = ctx.getExternalFilesDir(null);
        assertNotNull(externalDir);
        java.io.File external = new java.io.File(externalDir, "crash-log.txt");
        externalDir.mkdirs();
        writeTextFile(internal, "internal crash stack");
        writeTextFile(external, "external crash stack");
        assertTrue(internal.exists() && external.exists());

        ActivityController<LogActivity> c = Robolectric.buildActivity(LogActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        View clearBtn = findByText(root, "清空日志");
        assertNotNull(clearBtn);
        clearBtn.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dlg);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertFalse("内部崩溃日志必须被删除", internal.exists());
        assertFalse("外部应用专属目录的崩溃日志也必须同步删除", external.exists());
        c.pause().stop().destroy();

        // 512KB 防膨胀截断保护
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 600 * 1024; i++) big.append('x');
        writeTextFile(internal, big.toString());
        assertTrue(internal.length() > 512L * 1024L);
        QslApp.appendLogCapped(internal, "fresh crash\n");
        assertTrue("超过 512KB 后必须截断重写而不是无限追加", internal.length() < 64L * 1024L);
        String after = new String(java.nio.file.Files.readAllBytes(internal.toPath()), "UTF-8");
        assertTrue(after.contains("已自动截断重写") && after.contains("fresh crash"));
        internal.delete();
    }

    private static void writeTextFile(java.io.File f, String content) throws Exception {
        java.io.FileOutputStream fos = new java.io.FileOutputStream(f, false);
        try {
            fos.write(content.getBytes("UTF-8"));
        } finally {
            fos.close();
        }
    }

    @Test
    public void testRound16AgreementIpClauseAlignedWithGplv3() throws Exception {
        Field f = AgreementActivity.class.getDeclaredField("AGREEMENT");
        f.setAccessible(true);
        String text = (String) f.get(null);
        assertFalse("与 GPLv3 冲突的禁商用表述必须删除", text.contains("不得用于商业售卖"));
        assertTrue(text.contains("五、知识产权与开源许可"));
        assertTrue(text.contains("GNU GPL v3") && text.contains("LICENSE"));
        assertTrue("须明确 GPL 下允许修改与再分发及商业使用", text.contains("再分发") && text.contains("商业使用"));
        assertTrue("须保留软件名称与官方标识防冒名保护", text.contains("官方标识") && text.contains("冒用官方名义"));
        assertTrue("Consent.VERSION 应不低于 4（后续版本递增兼容）", Consent.VERSION >= 4);

        ActivityController<AgreementActivity> c = Robolectric.buildActivity(AgreementActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        assertNotNull(findTextContains(root, "知识产权与开源许可"));
        assertNull(findTextContains(root, "不得用于商业售卖"));
        assertNotNull(findByText(root, "同意并继续"));
        c.pause().stop().destroy();

        Changelog.Entry v20 = findChangelogEntry("2.0");
        assertNotNull("2.0 正式版日志必须存在", v20);
        assertTrue(v20.items.length >= 18);
        assertFalse(v20.items[16].contains("测试版"));
        assertTrue(v20.items[16].contains("GNU GPL v3"));
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void testRound17DockIconsRedrawnDuotoneAndLifecycle() throws Exception {
        Float oldScale = Motion.testAnimatorScale;
        try {
            Motion.testAnimatorScale = 0f;
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity a = c.get();

            // 1. 四枚 Dock 图标存在，且不在会被 alpha=0 隐藏的 navPills 内
            View[] navIcons = (View[]) field(a, "navIcons");
            View[] navPills = (View[]) field(a, "navPills");
            assertEquals(4, navIcons.length);
            for (int i = 0; i < 4; i++) {
                assertNotNull(navIcons[i]);
                assertTrue(navIcons[i].getParent() instanceof android.widget.FrameLayout);
                assertTrue(navIcons[i].getParent() != navPills[i]);
            }

            // 2. 页签切换时 fillProgress 与选中态严格同步（关闭动画立即终态）
            java.lang.reflect.Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            Class<?> icCls = Class.forName("com.laowangbenzun.qslcard.MainActivity$NavIcon");
            Field fillF = icCls.getDeclaredField("fillProgress");
            fillF.setAccessible(true);
            for (int page = 0; page < 4; page++) {
                sel.invoke(a, page, false);
                for (int i = 0; i < 4; i++) {
                    float expected = (i == page) ? 1f : 0f;
                    float actual = fillF.getFloat(navIcons[i]);
                    assertEquals("页 " + page + " 图标 " + i + " 填充进度", expected, actual, 1e-4f);
                }
            }
            c.pause().stop().destroy();

            // 3. 像素级验证：三枚图标非空、饱满（包围盒足够大），且选中态有 Duotone 面性填充差异
            java.lang.reflect.Constructor<?> ctor = icCls.getDeclaredConstructor(android.content.Context.class, int.class, int.class);
            ctor.setAccessible(true);
            java.lang.reflect.Method mCol = icCls.getDeclaredMethod("setIconColor", int.class);
            mCol.setAccessible(true);
            java.lang.reflect.Method mDark = icCls.getDeclaredMethod("setDark", boolean.class);
            mDark.setAccessible(true);
            java.lang.reflect.Method mAct = icCls.getDeclaredMethod("setActiveState", boolean.class, boolean.class);
            mAct.setAccessible(true);

            for (int dark = 0; dark < 2; dark++) {
                int iconColor = dark == 1 ? 0xFF5C9DFF : 0xFF1B66DE;
                for (int kind = 0; kind < 4; kind++) {
                    View v = (View) ctor.newInstance(ctx, kind, iconColor);
                    v.layout(0, 0, 96, 96);
                    mDark.invoke(v, dark == 1);
                    mCol.invoke(v, iconColor);
                    mAct.invoke(v, false, false);

                    android.graphics.Bitmap b0 = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
                    v.draw(new android.graphics.Canvas(b0));
                    int minX = 96, minY = 96, maxX = -1, maxY = -1, opaque0 = 0;
                    for (int y = 0; y < 96; y++) {
                        for (int x = 0; x < 96; x++) {
                            if (android.graphics.Color.alpha(b0.getPixel(x, y)) > 24) {
                                opaque0++;
                                if (x < minX) minX = x;
                                if (x > maxX) maxX = x;
                                if (y < minY) minY = y;
                                if (y > maxY) maxY = y;
                            }
                        }
                    }
                    assertTrue("kind=" + kind + " 图标不可为空白", opaque0 > 500);
                    int bw = maxX - minX + 1;
                    int bh = maxY - minY + 1;
                    assertTrue("kind=" + kind + " 图标宽度须饱满(>=64px)，实际=" + bw, bw >= 64);
                    assertTrue("kind=" + kind + " 图标高度须饱满(>=56px)，实际=" + bh, bh >= 56);

                    mAct.invoke(v, true, false);
                    android.graphics.Bitmap b1 = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
                    v.draw(new android.graphics.Canvas(b1));
                    int diff = 0;
                    for (int y = 0; y < 96; y++) {
                        for (int x = 0; x < 96; x++) {
                            if (b0.getPixel(x, y) != b1.getPixel(x, y)) diff++;
                        }
                    }
                    assertTrue("kind=" + kind + " 选中态必须有显著 Duotone 填充差异，diff=" + diff, diff > 800);
                }
            }

            // 4. 动画开启时切换并 detach，三个 Animator 必须全部取消并置 null（防泄漏）
            Motion.testAnimatorScale = 1f;
            Field caF = icCls.getDeclaredField("colorAnim");
            Field faF = icCls.getDeclaredField("fillAnim");
            Field gaF = icCls.getDeclaredField("gearAnim");
            Field laF = icCls.getDeclaredField("logAnim");
            caF.setAccessible(true);
            faF.setAccessible(true);
            gaF.setAccessible(true);
            laF.setAccessible(true);
            java.lang.reflect.Method detachM = icCls.getDeclaredMethod("onDetachedFromWindow");
            detachM.setAccessible(true);

            for (int kind = 0; kind < 4; kind++) {
                View v = (View) ctor.newInstance(ctx, kind, 0xFF1B66DE);
                mCol.invoke(v, 0xFFD03030);
                mAct.invoke(v, true, true);
                detachM.invoke(v);
                assertNull("detach 后 colorAnim 须回收", caF.get(v));
                assertNull("detach 后 fillAnim 须回收", faF.get(v));
                assertNull("detach 后 gearAnim 须回收", gaF.get(v));
                assertNull("detach 后 logAnim 须回收", laF.get(v));
                // 无动画强制切换立即落回零态
                mAct.invoke(v, false, false);
                assertEquals(0f, fillF.getFloat(v), 1e-4f);
            }

            // 5. 正式版 2.4 发布后：2.4 条目置顶，2.3 条目保留，独立测试版条目全部并入，关于页首卡为 2.4
            Changelog.Entry v24top = Changelog.ALL[0];
            assertEquals("2.4 正式版必须置顶第 1 条", "2.4", v24top.version);
            for (Changelog.Entry e : Changelog.ALL) {
                assertFalse("关于页日志不得再含独立测试版条目", e.version.contains("测试版"));
            }
            int idx24 = java.util.Arrays.asList(Changelog.ALL).indexOf(v24top);
            int idx23 = java.util.Arrays.asList(Changelog.ALL).indexOf(findChangelogEntry("2.3"));
            int idx20 = java.util.Arrays.asList(Changelog.ALL).indexOf(findChangelogEntry("2.0"));
            assertTrue("2.4 正式版日志须排在 2.3 与 2.0 正式版日志之上",
                    idx24 >= 0 && idx23 > idx24 && idx23 < idx20);
            StringBuilder mergedBody = new StringBuilder();
            for (String s : v24top.items) mergedBody.append(s).append('\n');
            assertTrue(mergedBody.toString().contains("软件更新"));
            assertTrue(mergedBody.toString().contains("高功率"));
            assertTrue(mergedBody.toString().contains("协议 v6"));

            // 2.0 正式版日志保持发布原貌（仍为原 18 条，未被改动）
            Changelog.Entry v20 = findChangelogEntry("2.0");
            assertNotNull(v20);
            assertEquals(18, v20.items.length);
            for (String s : v20.items) assertFalse(s.contains("测试版"));

            // 启动真实关于页，验证最顶部第一张日志卡片就是「2.4」，并且保留 2.3 与 2.0
            ActivityController<AboutActivity> aboutC = Robolectric.buildActivity(AboutActivity.class).setup();
            View aboutRoot = aboutC.get().getWindow().getDecorView();
            assertNotNull("关于页必须渲染出 2.4 正式版日志胶囊标题", findByText(aboutRoot, "2.4"));
            assertNotNull("关于页必须同时保留 2.3 正式版日志", findByText(aboutRoot, "2.3"));
            assertNotNull("关于页必须同时保留 2.0 正式版日志", findByText(aboutRoot, "2.0"));
            aboutC.pause().stop().destroy();
        } finally {
            Motion.testAnimatorScale = oldScale;
        }
    }

    @Test
    public void testRound18AllDockIconsHaveDistinctMicroAnimations() throws Exception {
        Float oldScale = Motion.testAnimatorScale;
        try {
            Class<?> icCls = Class.forName("com.laowangbenzun.qslcard.MainActivity$NavIcon");
            java.lang.reflect.Method mDrop = icCls.getDeclaredMethod("cardDropCurve", float.class);
            java.lang.reflect.Method mPulse = icCls.getDeclaredMethod("cardPulseCurve", float.class);
            java.lang.reflect.Method mLaunch = icCls.getDeclaredMethod("planeLaunchCurve", float.class);
            java.lang.reflect.Method mTrail = icCls.getDeclaredMethod("planeTrailCurve", float.class);
            mDrop.setAccessible(true);
            mPulse.setAccessible(true);
            mLaunch.setAccessible(true);
            mTrail.setAccessible(true);

            // 1. 来卡曲线特征：起始抬起 -2.4、播完精确归 0，电波脉冲 0→1→0
            assertEquals(-2.4f, (Float) mDrop.invoke(null, 0f), 1e-4f);
            assertEquals(0f, (Float) mDrop.invoke(null, 1f), 1e-4f);
            assertTrue("下落途中须有一次过冲回弹", (Float) mDrop.invoke(null, 0.29f) > 0.05f);
            assertEquals(0f, (Float) mPulse.invoke(null, 0f), 1e-4f);
            assertTrue((Float) mPulse.invoke(null, 0.5f) > 0.99f);
            assertEquals(0f, (Float) mPulse.invoke(null, 1f), 1e-4f);

            // 2. 去卡曲线特征：0 → 蓄力 -0.55 → 冲刺 +1.0 → 精确归 0，各段连续
            assertEquals(0f, (Float) mLaunch.invoke(null, 0f), 1e-4f);
            assertEquals(-0.55f, (Float) mLaunch.invoke(null, 0.2f), 1e-3f);
            assertEquals(1.0f, (Float) mLaunch.invoke(null, 0.52f), 1e-3f);
            assertEquals(0f, (Float) mLaunch.invoke(null, 1f), 1e-4f);
            assertTrue("纸飞机前冲幅度须远大于旧版 1dp，能清晰看见", 1.0f - (-0.55f) >= 1.5f);
            assertEquals(0f, (Float) mTrail.invoke(null, 0f), 1e-4f);
            assertEquals(0f, (Float) mTrail.invoke(null, 1f), 1e-4f);

            // 3. 动画开启时，三枚图标切入各自页都有独立专属 Animator 启动（不再只有设置有动画）
            Motion.testAnimatorScale = 1f;
            java.lang.reflect.Constructor<?> ctor = icCls.getDeclaredConstructor(android.content.Context.class, int.class, int.class);
            ctor.setAccessible(true);
            java.lang.reflect.Method mAct = icCls.getDeclaredMethod("setActiveState", boolean.class, boolean.class);
            mAct.setAccessible(true);
            Field waveF = icCls.getDeclaredField("waveAnim");
            Field flyF = icCls.getDeclaredField("flyAnim");
            Field gearF = icCls.getDeclaredField("gearAnim");
            Field logF = icCls.getDeclaredField("logAnim");
            Field caF = icCls.getDeclaredField("colorAnim");
            Field faF = icCls.getDeclaredField("fillAnim");
            waveF.setAccessible(true);
            flyF.setAccessible(true);
            gearF.setAccessible(true);
            logF.setAccessible(true);
            caF.setAccessible(true);
            faF.setAccessible(true);
            java.lang.reflect.Method detachM = icCls.getDeclaredMethod("onDetachedFromWindow");
            detachM.setAccessible(true);

            for (int kind = 0; kind < 4; kind++) {
                View v = (View) ctor.newInstance(ctx, kind, 0xFF1B66DE);
                mAct.invoke(v, true, true);
                assertNotNull("kind=" + kind + " 必须启动独立微动画 fillAnim", faF.get(v));
                if (kind == 0) assertNotNull("来卡须启动收卡电波 waveAnim", waveF.get(v));
                if (kind == 1) assertNotNull("去卡须启动飞机发射 flyAnim", flyF.get(v));
                if (kind == 2) assertNotNull("通联须启动电码扫描 logAnim", logF.get(v));
                if (kind == 3) assertNotNull("设置须启动调台 gearAnim", gearF.get(v));

                // 连续快速打断切换（取消选中再激活），不抛异常且动画干净替换
                mAct.invoke(v, false, true);
                mAct.invoke(v, true, true);

                // detach 后全部 Animator 必须全部回收
                detachM.invoke(v);
                assertNull(caF.get(v));
                assertNull(faF.get(v));
                assertNull(gearF.get(v));
                assertNull(waveF.get(v));
                assertNull(flyF.get(v));
                assertNull(logF.get(v));
            }

            // 4. 系统关闭动画时，即使 animate=true 也立即静止归位，绝不触发位移动画
            Motion.testAnimatorScale = 0f;
            Field dropF = icCls.getDeclaredField("cardOffsetY");
            Field pulseF = icCls.getDeclaredField("cardPulseAmt");
            Field flyOffF = icCls.getDeclaredField("flyOffset");
            Field trailF = icCls.getDeclaredField("trailPulseAmt");
            Field angleF = icCls.getDeclaredField("gearAngle");
            dropF.setAccessible(true);
            pulseF.setAccessible(true);
            flyOffF.setAccessible(true);
            trailF.setAccessible(true);
            angleF.setAccessible(true);
            for (int kind = 0; kind < 4; kind++) {
                View v = (View) ctor.newInstance(ctx, kind, 0xFF1B66DE);
                mAct.invoke(v, true, true);
                assertEquals(0f, dropF.getFloat(v), 0f);
                assertEquals(0f, pulseF.getFloat(v), 0f);
                assertEquals(0f, flyOffF.getFloat(v), 0f);
                assertEquals(0f, trailF.getFloat(v), 0f);
                assertEquals(0f, angleF.getFloat(v), 0f);
                assertNull(waveF.get(v));
                assertNull(flyF.get(v));
                assertNull(gearF.get(v));
                assertNull(logF.get(v));
            }

            // 5. 更新日志：正式版 2.4 后 Changelog.ALL 第一条为「2.4」，序号 18 的实质更新仍保留，2.0 仍原样 18 条
            Changelog.Entry e18 = Changelog.ALL[0];
            assertEquals("2.4", e18.version);
            int idx18 = java.util.Arrays.asList(Changelog.ALL).indexOf(e18);
            int idx20b = java.util.Arrays.asList(Changelog.ALL).indexOf(findChangelogEntry("2.0"));
            assertTrue(idx18 == 0 && idx18 < idx20b);
            Changelog.Entry v20 = findChangelogEntry("2.0");
            assertNotNull(v20);
            assertEquals(18, v20.items.length);
        } finally {
            Motion.testAnimatorScale = oldScale;
        }
    }

    private static Changelog.Entry findChangelogEntry(String version) {
        for (Changelog.Entry e : Changelog.ALL) {
            if (version.equals(e.version)) return e;
        }
        return null;
    }

    private QslCard mkStatCard(String call, int type, String band, String mode, long dateMs,
                               boolean sent, boolean done, long sentAt, long updated) {
        QslCard c = new QslCard();
        c.callsign = call;
        c.type = type;
        c.band = band;
        c.mode = mode;
        c.date = dateMs;
        c.sent = sent;
        c.done = done;
        c.sentAt = sentAt;
        c.updated = updated;
        return c;
    }

    private View findViewByDesc(View root, String desc) {
        if (root == null) return null;
        CharSequence cd = root.getContentDescription();
        if (cd != null && desc.contentEquals(cd)) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findViewByDesc(vg.getChildAt(i), desc);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test
    public void testRound19StatsEngineSummaryOverdueNudgeAndBandMatrix() {
        long now = System.currentTimeMillis();
        long day = StatsEngine.DAY_MS;
        List<QslCard> all = new ArrayList<QslCard>();
        all.add(mkStatCard("A1IN", 0, "20m", "SSB", now - 5 * day, false, false, 0, now));
        all.add(mkStatCard("A2IN", 0, "40m", "CW", now - 6 * day, false, false, 0, now));
        QslCard doneC = mkStatCard("DONE1", 1, "20m", "SSB", now - 25 * day, true, true, now - 20 * day, now - 2 * day);
        doneC.contactType = "邮箱";
        doneC.contact = "ham@example.com";
        all.add(doneC);
        all.add(mkStatCard("PEND0", 1, "20m", "SSB", now - 1 * day, false, false, 0, now));
        all.add(mkStatCard("WAIT10", 1, "15m", "FT8", now - 12 * day, true, false, now - 10 * day, now));
        all.add(mkStatCard("WAIT40", 1, "40m", "CW", now - 42 * day, true, false, now - 40 * day, now));
        all.add(mkStatCard("WAIT95", 1, "80m", "CW", now - 97 * day, true, false, now - 95 * day, now));

        StatsEngine.Summary s = StatsEngine.computeSummary(all, null, now);
        assertEquals(2, s.incomingTotal);
        assertEquals(5, s.outgoingTotal);
        assertEquals(1, s.doneCount);
        assertEquals(1, s.pendingSend);
        assertEquals(3, s.pendingReply);
        assertEquals(2, s.overdue30);
        assertEquals(1, s.overdue60);
        assertEquals(1, s.overdue90);
        assertEquals(20.0, s.replyRate, 0.0001);
        assertEquals(18.0, s.avgReplyDays, 0.05);
        assertEquals(7, s.totalCards);
        assertEquals(7L, s.totalQsos);

        List<QslCard> ov = StatsEngine.overdueList(all, 30, now);
        assertEquals(2, ov.size());
        assertEquals("最久未回卡的排在最前", "WAIT95", ov.get(0).callsign);

        assertEquals("ham@example.com", StatsEngine.extractEmail(doneC));
        QslCard wx = mkStatCard("WX1", 1, "20m", "SSB", now, true, false, now, now);
        wx.contactType = "微信";
        wx.contact = "wxid_123";
        assertEquals("", StatsEngine.extractEmail(wx));
        wx.contact = "ham@example.com";
        assertEquals("非邮箱联系方式即使含@也不作为催卡邮箱预填", "", StatsEngine.extractEmail(wx));

        String txt = StatsEngine.buildNudgeText(doneC, "bh6tju");
        assertTrue(txt.contains("DONE1"));
        assertTrue(txt.contains("BH6TJU"));
        assertTrue(txt.contains("QSL"));

        // 近 12 个月趋势：13 个月前的 QSO 不计入窗口
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.add(java.util.Calendar.MONTH, -13);
        long outsideMs = cal.getTimeInMillis();
        List<QslCard> trendCards = new ArrayList<QslCard>();
        trendCards.add(mkStatCard("M_OLD", 0, "20m", "SSB", outsideMs, false, false, 0, now));
        trendCards.add(mkStatCard("M_CUR", 0, "20m", "SSB", now, false, false, 0, now));
        trendCards.add(mkStatCard("M_CUR2", 1, "20m", "SSB", now, true, false, now, now));
        List<StatsEngine.MonthBucket> mb = StatsEngine.monthlyTrend(trendCards, null, now, -1, 12);
        assertEquals(12, mb.size());
        int sumAll = 0;
        for (StatsEngine.MonthBucket b : mb) sumAll += b.count;
        assertEquals("13个月前的通联不应落入近12个月窗口", 2, sumAll);

        // 波段矩阵含合卡附加 QSO 展开与「其他」兜底守恒
        QslCard m1 = mkStatCard("M1", 1, "20M", "ft8", now, true, false, now, now);
        m1.id = 101L;
        QslCard m2 = mkStatCard("M2", 0, "WeirdBand", "MFSK", now, false, false, 0, now);
        m2.id = 102L;
        List<QslCard> mall = new ArrayList<QslCard>();
        mall.add(m1); mall.add(m2);
        QsoItem eq = new QsoItem();
        eq.band = "40m"; eq.mode = "CW";
        java.util.Map<Long, List<QsoItem>> exMap = new java.util.HashMap<Long, List<QsoItem>>();
        List<QsoItem> oneList = new ArrayList<QsoItem>();
        oneList.add(eq);
        exMap.put(Long.valueOf(m1.id), oneList);

        StatsEngine.MatrixResult mx = StatsEngine.bandModeMatrix(mall, exMap, -1);
        assertEquals(3, mx.grandTotal); // 2 主卡 + 1 附加 = 3 次 QSO
        int rowSum = 0, colSum = 0, cellSum = 0;
        for (int v : mx.rowTotals) rowSum += v;
        for (int v : mx.colTotals) colSum += v;
        for (int[] row : mx.cells) for (int v : row) cellSum += v;
        assertEquals(mx.grandTotal, rowSum);
        assertEquals(mx.grandTotal, colSum);
        assertEquals(mx.grandTotal, cellSum);
        // 20M 规范化进 20m 行，FT8 小写归一化进 FT8 列
        int r20 = -1, cFT8 = -1;
        for (int i = 0; i < mx.rowLabels.length; i++) if ("20m".equals(mx.rowLabels[i])) r20 = i;
        for (int i = 0; i < mx.colLabels.length; i++) if ("FT8".equals(mx.colLabels[i])) cFT8 = i;
        assertEquals(1, mx.cells[r20][cFT8]);
    }

    @Test
    public void testRound19MainActivityStatsEntryAndFilterJumpRoundTrip() throws Exception {
        QslCard out1 = mkStatCard("BG9AA", 1, "20m", "FT8", System.currentTimeMillis(), true, false,
                System.currentTimeMillis() - 2L * StatsEngine.DAY_MS, System.currentTimeMillis());
        QslCard out2 = mkStatCard("BG9BB", 1, "40m", "CW", System.currentTimeMillis(), true, false,
                System.currentTimeMillis() - 2L * StatsEngine.DAY_MS, System.currentTimeMillis());
        out1.id = db.insert(out1);
        out2.id = db.insert(out2);

        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity ma = mc.get();
        View entryBtn = findViewByDesc(ma.getWindow().getDecorView(), "统计看板");
        assertNotNull("主页顶栏必须有统计看板入口", entryBtn);
        Shadows.shadowOf(ma).clearNextStartedActivities();
        entryBtn.performClick();
        Intent opened = Shadows.shadowOf(ma).getNextStartedActivity();
        assertNotNull(opened);
        assertEquals(StatsActivity.class.getName(), opened.getComponent().getClassName());

        // 模拟从看板矩阵格点回跳（真实通过 StatsActivity 构造 Intent）
        ActivityController<StatsActivity> sc = Robolectric.buildActivity(StatsActivity.class).setup();
        StatsActivity sa = sc.get();
        Intent jump = sa.buildJumpMainIntent(1, "20m", "FT8", -1);
        ma.handleStatsFilterIntent(jump);
        Shadows.shadowOf(ma.getMainLooper()).idle();

        assertEquals(Integer.valueOf(1), field(ma, "page"));
        assertEquals(Integer.valueOf(1), field(ma, "currentType"));
        assertEquals("20m", field(ma, "fBand"));
        assertEquals("FT8", field(ma, "fMode"));
        assertFalse("筛选 Intent 标记必须被消费，避免旋转屏幕重复覆盖用户筛选", jump.getBooleanExtra("from_stats_filter", false));

        // 已消费后即使 onResume 等生命周期再次触发也不会覆盖（构造残留同一 Intent）
        ma.handleStatsFilterIntent(jump);
        assertEquals("20m", field(ma, "fBand"));
        assertEquals(2, db.count("", 1, "", "", "", -1));

        sc.destroy();
        mc.destroy();
    }

    @Test
    public void testRound19StatsActivityRendersCardsOverdueSegmentsMatrixAndMailIntent() throws Exception {
        long now = System.currentTimeMillis();
        long day = StatsEngine.DAY_MS;
        List<QslCard> all = new ArrayList<QslCard>();
        QslCard overdue = mkStatCard("BG5EE", 1, "20m", "FT8", now - 42 * day, true, false, now - 40 * day, now);
        overdue.contactType = "邮箱";
        overdue.contact = "radio@example.com";
        all.add(overdue);
        all.add(mkStatCard("BH6SHORT", 1, "15m", "SSB", now - 12 * day, true, false, now - 10 * day, now));
        all.add(mkStatCard("BA7DONE", 1, "20m", "CW", now - 30 * day, true, true, now - 28 * day, now - 10 * day));
        all.add(mkStatCard("BD8INC", 0, "20m", "SSB", now - 1 * day, false, false, 0, now));

        ActivityController<StatsActivity> sc = Robolectric.buildActivity(StatsActivity.class).setup();
        StatsActivity sa = sc.get();
        sa.renderWithData(all, new java.util.HashMap<Long, List<QsoItem>>(), false);
        View root = sa.getWindow().getDecorView();

        assertNotNull(findTextContains(root, "回卡健康度"));
        assertNotNull(findTextContains(root, "超期催卡中心"));
        assertNotNull(findTextContains(root, "LoTW / eQSL 离线对账"));
        assertNotNull(findTextContains(root, "通联趋势"));
        assertNotNull(findTextContains(root, "波段 × 模式矩阵"));
        assertNotNull(findTextContains(root, "波段分布占比"));

        // 默认超30天能看到 BG5EE，切到超60天后变为空态，再切回超30天恢复
        assertNotNull(findTextContains(root, "BG5EE"));
        View seg60 = findByText(root, "超 60 天 · 0");
        assertNotNull(seg60);
        seg60.performClick();
        assertNotNull(findTextContains(sa.getWindow().getDecorView(), "本档位暂无超期未回卡的记录"));
        View seg30 = findByText(sa.getWindow().getDecorView(), "超 30 天 · 1");
        assertNotNull(seg30);
        seg30.performClick();
        assertNotNull(findTextContains(sa.getWindow().getDecorView(), "BG5EE"));

        // 邮件 Intent 预填邮箱与主题（ACTION_SENDTO 无需 INTERNET 权限）
        Intent mail = sa.buildNudgeMailIntent(overdue);
        assertEquals(Intent.ACTION_SENDTO, mail.getAction());
        assertTrue(mail.getDataString().startsWith("mailto:"));
        assertTrue(mail.getDataString().contains("radio%40example.com") || mail.getDataString().contains("radio@example.com"));
        assertTrue(String.valueOf(mail.getStringExtra(Intent.EXTRA_TEXT)).contains("BG5EE"));

        // 点矩阵格子（20m 行, FT8 列）跳主页带筛选参数
        int r20 = -1, cFT8 = -1;
        for (int i = 0; i < StatsEngine.DEFAULT_BAND_ROWS.length; i++) {
            if ("20m".equals(StatsEngine.DEFAULT_BAND_ROWS[i])) r20 = i;
        }
        for (int i = 0; i < StatsEngine.DEFAULT_MODE_COLS.length; i++) {
            if ("FT8".equals(StatsEngine.DEFAULT_MODE_COLS[i])) cFT8 = i;
        }
        Shadows.shadowOf(sa).clearNextStartedActivities();
        sa.onMatrixCellClicked(r20, cFT8);
        Intent jumpIt = Shadows.shadowOf(sa).getNextStartedActivity();
        assertNotNull(jumpIt);
        assertTrue(jumpIt.getBooleanExtra("from_stats_filter", false));
        assertEquals("20m", jumpIt.getStringExtra("sf_band"));
        assertEquals("FT8", jumpIt.getStringExtra("sf_mode"));
        assertEquals(1, jumpIt.getIntExtra("sf_type", -1));

        sc.destroy();
    }


private static void layoutMain(MainActivity act) {
        View decor = act.getWindow().getDecorView();
        int dw = dp(ctxStatic(act), 393), dh = dp(ctxStatic(act), 800);
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dh, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, dw, dh);
    }

    private static Context ctxStatic(Activity a) {
        return a;
    }

    private static QsoRecord makeTestQso(String call, String band, String mode, String timeOn) {
        QsoRecord q = new QsoRecord();
        q.callsign = call;
        q.band = band;
        q.mode = mode;
        q.freq = BandPlan.referenceFreqForBand(band);
        q.date = QsoTime.currentUtcDayLocalEpoch();
        q.timeOn = timeOn;
        q.rstSent = "59";
        q.rstRcvd = "59";
        q.grid = "PM96";
        q.myCallsign = "BH6TJU";
        return q;
    }

    @Test
    public void testQsoLogPanelQuickEntryFreqBandRstAndContinuousTyping() throws Exception {
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            assertNotNull(panel);
            assertNotNull(panel.getEntryCardView());

            int startCount = db.countQsos("", "", "");
            assertFalse("空呼号不得保存成功", panel.saveQuickQso());
            assertEquals(startCount, db.countQsos("", "", ""));

            EditText etCall = (EditText) field(panel, "etCall");
            EditText etFreq = (EditText) field(panel, "etFreq");
            EditText etRstSent = (EditText) field(panel, "etRstSent");
            EditText etRstRcvd = (EditText) field(panel, "etRstRcvd");
            EditText etGrid = (EditText) field(panel, "etGrid");
            EditText etQth = (EditText) field(panel, "etQth");

            panel.selectMode("SSB", false);
            etRstSent.setText("");
            etRstRcvd.setText("");
            etCall.setText("bg1xyz");
            etFreq.setText("7.030");
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("输入 7.030MHz 应自动联动波段为 40m", "40m", field(panel, "curBand"));

            // CW 模式下空 RST 自动补 599
            panel.selectMode("CW", false);
            assertEquals("CW", field(panel, "curMode"));
            assertEquals("599", etRstSent.getText().toString());
            assertEquals("599", etRstRcvd.getText().toString());

            // 切到 20m 且原频率不在 20m 时自动填参考频率
            panel.selectBand("20m", true);
            assertEquals("20m", field(panel, "curBand"));
            assertEquals("20m", BandPlan.bandForFreq(etFreq.getText().toString()));

            etGrid.setText("PM96");
            etQth.setText("Wuhan");
            assertTrue("填写完整后极速录入必须成功", panel.saveQuickQso());
            assertEquals(startCount + 1, db.countQsos("", "", ""));

            List<QsoRecord> saved = db.queryQsos("BG1XYZ", "", "", 5, 0);
            assertEquals(1, saved.size());
            assertEquals("BG1XYZ", saved.get(0).callsign);
            assertEquals("CW", saved.get(0).mode);
            assertEquals("PM96", saved.get(0).grid);
            assertEquals("Wuhan", saved.get(0).qth);
            assertTrue(QsoTime.normalize(saved.get(0).timeOn) != null);

            // 录入后呼号与网格清空、光标留在呼号框准备下一通联
            assertEquals(0, etCall.getText().length());
            assertEquals(0, etGrid.getText().length());
            assertTrue("录入完成后焦点应留在呼号框便于连续敲下一台", etCall.hasFocus());
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testQsoLogPanelSearchDebounceNoLockAndOutCardDraftIntent() throws Exception {
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            long idA = db.insertQso(makeTestQso("BH4SCH", "20m", "FT8", "13:00"));
            db.insertQso(makeTestQso("BA2OTH", "40m", "SSB", "13:05"));
            panel.refreshData(false);
            List<QsoRecord> items = (List<QsoRecord>) field(panel, "items");
            assertEquals(2, items.size());

            EditText etSearch = (EditText) field(panel, "etSearch");
            etSearch.setText("BH4SCH");
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
            assertEquals("防抖后列表应过滤为 1 条命中", 1, items.size());

            // 输入法搜索键：只收起键盘并 clearFocus，保留普通过滤、不锁死搜索态
            android.view.inputmethod.EditorInfo info = new android.view.inputmethod.EditorInfo();
            info.actionId = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH;
            etSearch.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
            assertFalse("回车搜索后不得残留输入框焦点", etSearch.hasFocus());
            assertEquals("搜索词保留为普通过滤即可", 1, items.size());

            // 点击生成去卡草稿发出 EditCardActivity Intent，携带完整预填参数与来源 QSO id
            QsoRecord src = db.getQso(idA);
            Shadows.shadowOf(act).clearNextStartedActivities();
            panel.openOutCardDraftFor(src);
            Intent started = Shadows.shadowOf(act).getNextStartedActivity();
            assertNotNull("生成去卡草稿必须发起 Activity Intent", started);
            assertEquals(EditCardActivity.class.getName(), started.getComponent().getClassName());
            assertEquals(1, started.getIntExtra(EditCardActivity.EXTRA_TYPE, -1));
            assertEquals(idA, started.getLongExtra(EditCardActivity.EXTRA_DRAFT_QSO_ID, 0L));
            assertEquals("BH4SCH", started.getStringExtra(EditCardActivity.EXTRA_DRAFT_CALLSIGN));
            assertEquals("20m", started.getStringExtra(EditCardActivity.EXTRA_DRAFT_BAND));
            assertEquals("FT8", started.getStringExtra(EditCardActivity.EXTRA_DRAFT_MODE));
            assertEquals("13:00", started.getStringExtra(EditCardActivity.EXTRA_DRAFT_TIME_ON));
        } finally {
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testEditCardDraftPrefillSaveAutoBindsOutCardId() throws Exception {
        long qsoId = db.insertQso(makeTestQso("BH6LOG1", "20m", "SSB", "06:30"));
        assertTrue(qsoId > 0);
        Intent it = new Intent(ctx, EditCardActivity.class);
        it.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_QSO_ID, qsoId);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_CALLSIGN, "BH6LOG1");
        it.putExtra(EditCardActivity.EXTRA_DRAFT_BAND, "20m");
        it.putExtra(EditCardActivity.EXTRA_DRAFT_FREQ, "14.250");
        it.putExtra(EditCardActivity.EXTRA_DRAFT_TIME_ON, "06:30");
        it.putExtra(EditCardActivity.EXTRA_DRAFT_RST_SENT, "59");
        it.putExtra(EditCardActivity.EXTRA_DRAFT_RST_RCVD, "59");
        it.putExtra(EditCardActivity.EXTRA_DRAFT_GRID, "PM96");

        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, it).setup();
        try {
            EditCardActivity act = c.get();
            assertEquals("草稿呼号必须预填进输入框", "BH6LOG1",
                    ((EditText) field(act, "etCallsign")).getText().toString());
            assertEquals("14.250", ((EditText) field(act, "etFreq")).getText().toString());
            assertEquals("PM96", ((EditText) field(act, "etGrid")).getText().toString());

            View root = act.getWindow().getDecorView();
            View saveBtn = findByText(root, "保存");
            assertNotNull(saveBtn);
            saveBtn.performClick();
            assertTrue("保存成功应关闭编辑页", act.isFinishing());

            QsoRecord after = db.getQso(qsoId);
            assertTrue("保存去卡后必须自动回绑 out_card_id", after.outCardId > 0);
            QslCard boundCard = db.get(after.outCardId);
            assertNotNull(boundCard);
            assertEquals(1, boundCard.type);
            assertEquals("BH6LOG1", boundCard.callsign);
            assertTrue("保存成功须弹 Toast 提示", String.valueOf(ShadowToast.getTextOfLatestToast()).contains("保存成功"));
        } finally {
            c.pause().stop().destroy();
        }
    }

    @Test
    public void testEditCardIncomingSmartMatchFillAndAutoBindInCardId() throws Exception {
        QsoRecord q = makeTestQso("BA4MTC", "20m", "FT8", "14:20");
        q.freq = "14.074";
        q.rstSent = "589";
        q.rstRcvd = "-12";
        q.grid = "OL32";
        q.qth = "Nanjing";
        long qsoId = db.insertQso(q);
        assertTrue(qsoId > 0);

        Intent it = new Intent(ctx, EditCardActivity.class);
        it.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, it).setup();
        try {
            EditCardActivity act = c.get();
            View matchBar = (View) field(act, "logMatchBar");
            assertEquals(View.GONE, matchBar.getVisibility());

            EditText etCall = (EditText) field(act, "etCallsign");
            etCall.setText("BA4MTC");
            act.checkLogbookMatch();
            assertEquals("命中日志后提示条应显示", View.VISIBLE, matchBar.getVisibility());

            act.applyMatchedQsoToForm(q);
            // 确保按已插入的数据库记录 ID 关联
            q.id = qsoId;
            act.applyMatchedQsoToForm(q);
            assertEquals("14.074", ((EditText) field(act, "etFreq")).getText().toString());
            assertEquals("OL32", ((EditText) field(act, "etGrid")).getText().toString());
            assertEquals("-12", ((EditText) field(act, "etRstRcvd")).getText().toString());
            QslCard cardInForm = (QslCard) field(act, "card");
            assertEquals("FT8", cardInForm.mode);
            assertEquals("20m", cardInForm.band);

            View saveBtn = findByText(act.getWindow().getDecorView(), "保存");
            assertNotNull(saveBtn);
            saveBtn.performClick();
            assertTrue(act.isFinishing());

            QsoRecord after = db.getQso(qsoId);
            assertTrue("来卡保存后必须自动绑定 in_card_id", after.inCardId > 0);
            QslCard boundIn = db.get(after.inCardId);
            assertNotNull(boundIn);
            assertEquals(0, boundIn.type);
            assertEquals("BA4MTC", boundIn.callsign);
            assertEquals("FT8", boundIn.mode);
        } finally {
            c.pause().stop().destroy();
        }
    }

    @Test
    public void testMainFourTabIntegrityExcludedEntrySwipeAndAdifExport() throws Exception {
        ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity act = mc.get();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
            layoutMain(act);
            ViewGroup pager = (ViewGroup) field(act, "pagerContent");
            View listPage = (View) field(act, "listPage");
            View settingsPage = (View) field(act, "settingsPage");
            QsoLogPanel logPanel = (QsoLogPanel) field(act, "logPanel");

            TextView[] navLabels = (TextView[]) field(act, "navLabels");
            assertEquals("通联", navLabels[2].getText().toString());
            assertEquals("设置", navLabels[3].getText().toString());

            // 真实点击 Dock 第 3 个标签容器切到通联日志
            FrameLayout[] pills = (FrameLayout[]) field(act, "navPills");
            View item2 = (View) ((View) pills[2].getParent()).getParent();
            item2.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(MainActivity.PAGE_LOG, ((Integer) field(act, "page")).intValue());
            assertEquals(View.VISIBLE, logPanel.getVisibility());
            assertEquals(View.GONE, listPage.getVisibility());
            assertEquals(View.GONE, settingsPage.getVisibility());

            // 非列表页（listPage 为 GONE）时，原主页搜索栏区域不得拦截横滑
            View searchRow = (View) field(act, "searchRow");
            Method touchInside = MainActivity.class.getDeclaredMethod("touchInsideChild", MotionEvent.class, View.class, float.class);
            touchInside.setAccessible(true);
            long tt = android.os.SystemClock.uptimeMillis();
            MotionEvent probe = ev(tt, tt, MotionEvent.ACTION_DOWN, dp(ctx, 180), searchRow.getTop() + searchRow.getHeight() * 0.5f);
            assertEquals("listPage GONE 时 touchInsideChild 必须返回 false",
                    Boolean.FALSE, touchInside.invoke(act, probe, searchRow, (float) dp(ctx, 2)));
            probe.recycle();

            // 从录入卡片区域内左滑：不得触发翻页（录入面板留给光标与文本操作）
            View entryV = logPanel.getEntryCardView();
            float entryCenterY = entryV.getBottom() - dp(ctx, 24);
            if (entryCenterY > dp(ctx, 20)) {
                long te = android.os.SystemClock.uptimeMillis() + 200;
                pager.dispatchTouchEvent(ev(te, te, MotionEvent.ACTION_DOWN, dp(ctx, 330), entryCenterY));
                pager.dispatchTouchEvent(ev(te, te + 40, MotionEvent.ACTION_MOVE, dp(ctx, 180), entryCenterY));
                pager.dispatchTouchEvent(ev(te, te + 80, MotionEvent.ACTION_MOVE, dp(ctx, 40), entryCenterY));
                pager.dispatchTouchEvent(ev(te, te + 120, MotionEvent.ACTION_UP, dp(ctx, 40), entryCenterY));
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
                assertEquals("录入面板内左滑不得误切主页 Tab", MainActivity.PAGE_LOG,
                        ((Integer) field(act, "page")).intValue());
            }

            // 通过面板回调导出当前日志 ADIF 到文件，后台写完后文件可读且为中立 ADIF
            QsoRecord r = makeTestQso("BH6EXPO", "20m", "SSB", "15:00");
            assertTrue(db.insertQso(r) > 0);
            java.io.File outAdi = new java.io.File(ctx.getCacheDir(), "panel_export_test.adi");
            if (outAdi.exists()) outAdi.delete();
            logPanel.performExportAdifTo(android.net.Uri.fromFile(outAdi));
            long deadline = System.currentTimeMillis() + 5000L;
            while (System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                if (outAdi.exists() && outAdi.length() > 50) break;
                Thread.sleep(60);
            }
            assertTrue("日志 ADIF 导出文件必须成功生成", outAdi.exists() && outAdi.length() > 50);
            String txt = new String(java.nio.file.Files.readAllBytes(outAdi.toPath()), java.nio.charset.Charset.forName("UTF-8"));
            String expoCall = "BH6EXPO";
            assertTrue(txt.contains("<CALL:" + expoCall.length() + ">" + expoCall));
            assertTrue(!txt.contains("APP_QSLCR_CARDTYPE"));

            // SAF 发起 Intent 校验
            Method confirmExport = MainActivity.class.getDeclaredMethod("confirmExportQsoAdif");
            confirmExport.setAccessible(true);
            Shadows.shadowOf(act).clearNextStartedActivities();
            confirmExport.invoke(act);
            Intent saf = Shadows.shadowOf(act).getNextStartedActivity();
            assertNotNull(saf);
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, saf.getAction());
            String safTitle = saf.getStringExtra(Intent.EXTRA_TITLE);
            assertTrue("SAF 默认文件名必须以 .adi 结尾", safTitle != null && safTitle.endsWith(".adi"));

            // 用同一请求码模拟系统 SAF 回调 onActivityResult，验证回调真实路由到日志导出并覆盖目标文件
            java.io.File cbFile = new java.io.File(ctx.getCacheDir(), "saf_callback_route.adi");
            java.io.FileWriter fw = new java.io.FileWriter(cbFile);
            fw.write("SENTINEL_OLD_CONTENT");
            fw.close();
            Intent resData = new Intent();
            resData.setData(android.net.Uri.fromFile(cbFile));
            act.onActivityResult(MainActivity.REQ_EXPORT_QSO_ADIF, Activity.RESULT_OK, resData);
            long d2 = System.currentTimeMillis() + 5000L;
            String cbTxt = "";
            while (System.currentTimeMillis() < d2) {
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                if (cbFile.exists()) {
                    cbTxt = new String(java.nio.file.Files.readAllBytes(cbFile.toPath()), java.nio.charset.Charset.forName("UTF-8"));
                    if (cbTxt.contains("<CALL:")) break;
                }
                Thread.sleep(60);
            }
            assertTrue("onActivityResult 的 REQ_EXPORT_QSO_ADIF 必须触发日志 ADIF 导出",
                    cbTxt.contains("<CALL:" + "BH6EXPO".length() + ">BH6EXPO"));

            // 切到设置页（索引 3）验证完整切换闭环
            item2 = (View) ((View) pills[3].getParent()).getParent();
            item2.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS);
            assertEquals(MainActivity.PAGE_SETTINGS, ((Integer) field(act, "page")).intValue());
            assertEquals(View.VISIBLE, settingsPage.getVisibility());
            assertEquals(View.GONE, logPanel.getVisibility());
        } finally {
            mc.pause().stop().destroy();
        }
    }
    @Test
    public void testRound21QsoDefaultsMatchSettingsAndNoReversePollution() throws Exception {
        String ob = Defaults.band(ctx), om = Defaults.mode(ctx), of = Defaults.freq(ctx);
        String oc = Defaults.stationCallsign(ctx), og = Defaults.myGrid(ctx);
        ActivityController<MainActivity> mc = null;
        try {
            Defaults.setBand(ctx, "40m");
            Defaults.setMode(ctx, "CW");
            Defaults.setFreq(ctx, "7.045");
            Defaults.setStationCallsign(ctx, "BH6TJU");
            Defaults.setMyGrid(ctx, "OM89AB");

            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            Method sp = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sp.setAccessible(true);
            sp.invoke(act, MainActivity.PAGE_LOG, false);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            assertNotNull(panel);
            EditText etCall = (EditText) field(panel, "etCall");
            EditText etFreq = (EditText) field(panel, "etFreq");
            EditText etMyCallsign = (EditText) field(panel, "etMyCallsign");
            EditText etMyGrid = (EditText) field(panel, "etMyGrid");
            EditText etRstSent = (EditText) field(panel, "etRstSent");

            assertEquals("QSO 默认波段须与设置一致", "40m", field(panel, "curBand"));
            assertEquals("QSO 默认模式须与设置一致", "CW", field(panel, "curMode"));
            assertEquals("QSO 默认频率须与设置一致", "7.045", etFreq.getText().toString());
            assertEquals("QSO 本方默认呼号须与设置一致", "BH6TJU", etMyCallsign.getText().toString());
            assertEquals("QSO 本方默认网格须与设置一致", "OM89AB", etMyGrid.getText().toString());
            assertEquals("CW 模式空 RST 自动填 599", "599", etRstSent.getText().toString());

            // 面板内临时切换模式与波段 + 保存一笔 QSO，严禁反向污染设置页中的默认值！
            panel.selectMode("FT8", true);
            assertEquals("persist 参数不得改写设置默认模式", "CW", Defaults.mode(ctx));
            panel.selectBand("20m", true);
            assertEquals("切 QSO 波段不得改写设置默认波段", "40m", Defaults.band(ctx));

            etCall.setText("BG4ABC");
            assertTrue("内嵌键盘主键底层保存逻辑可用", panel.saveQuickQso());
            assertEquals("保存 QSO 不得反向修改设置默认波段", "40m", Defaults.band(ctx));
            assertEquals("保存 QSO 不得反向修改设置默认频率", "7.045", Defaults.freq(ctx));
            assertEquals("保存 QSO 不得反向修改设置默认模式", "CW", Defaults.mode(ctx));

            // 干净录入面板下从设置返回：同步最新默认值（含不在六胶囊内的 AM 扩展模式胶囊）
            Defaults.setBand(ctx, "15m");
            Defaults.setMode(ctx, "AM");
            Defaults.setFreq(ctx, "21.200");
            panel.syncDefaultsFromSettingsIfClean();
            assertEquals("15m", field(panel, "curBand"));
            assertEquals("AM", field(panel, "curMode"));
            assertEquals("21.200", etFreq.getText().toString());
            TextView extraChip = (TextView) field(panel, "extraModeChip");
            assertNotNull(extraChip);
            assertEquals(View.VISIBLE, extraChip.getVisibility());
            assertEquals("AM", extraChip.getText().toString());

            // 已输入一半呼号草稿时不被默认值同步覆盖打断
            etCall.setText("BD6XYZ");
            etFreq.setText("21.250");
            Defaults.setBand(ctx, "80m");
            panel.syncDefaultsFromSettingsIfClean();
            assertEquals("正在输入的呼号草稿绝不能被默认值覆盖", "BD6XYZ", etCall.getText().toString());
            assertEquals("正在输入的频率不被默认值覆盖", "21.250", etFreq.getText().toString());
        } finally {
            db.getWritableDatabase().delete("qsos", "callsign=?", new String[]{"BG4ABC"});
            Defaults.setBand(ctx, ob);
            Defaults.setMode(ctx, om);
            Defaults.setFreq(ctx, of);
            Defaults.setStationCallsign(ctx, oc);
            Defaults.setMyGrid(ctx, og);
            if (mc != null) {
                CallsignKeyboardController.detachActivity(mc.get());
                mc.pause().stop().destroy();
            }
        }
    }

    @Test
    public void testRound21SettingsStartupSectionAndPickerDialogs() throws Exception {
        int oldStart = Defaults.startPage(ctx);
        boolean oldKb = Defaults.useInlineCallsignKeyboard(ctx);
        ActivityController<Activity> mc = Robolectric.buildActivity(Activity.class).setup();
        try {
            Activity act = mc.get();
            SettingsPanel sp = new SettingsPanel(act, new Palette(act));
            act.setContentView(sp);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            assertNotNull("默认值分组标题升级为通联与卡片默认值", findByText(sp, "通联与卡片默认值"));
            assertNull("旧分组标题不再单独使用", findByText(sp, "新建卡片的默认值"));
            assertNotNull("新增启动与输入分组", findByText(sp, "启动与输入"));
            View startRowLabel = findByText(sp, "启动时打开的页面");
            assertNotNull("启动页选项行存在", startRowLabel);
            assertNotNull("内嵌键盘设置行存在", findByText(sp, "呼号输入键盘"));

            // 点击「启动时打开的页面」弹出纯净单选（无多余“自定义…”项），选「通联」生效
            Defaults.setStartPage(act, 0);
            View startRow = (View) startRowLabel.getParent();
            assertTrue(startRow.performClick());
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            AlertDialog dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dlg);
            assertTrue(dlg.isShowing());
            android.widget.ListView lv = dlg.getListView();
            assertNotNull(lv);
            assertEquals("启动页单选应严格为 4 个页面选项", 4, lv.getAdapter().getCount());
            View itemView = lv.getAdapter().getView(2, null, lv);
            lv.performItemClick(itemView, 2, lv.getAdapter().getItemId(2));
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(2, Defaults.startPage(act));
            assertNotNull(findByText(sp, "通联"));

            // 键盘模式切换为「系统输入法」（索引 1）写偏好生效
            View kbLabel = findByText(sp, "呼号输入键盘");
            View kbRow = (View) kbLabel.getParent();
            assertTrue(kbRow.performClick());
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            AlertDialog dlg2 = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dlg2);
            android.widget.ListView lv2 = dlg2.getListView();
            assertEquals(2, lv2.getAdapter().getCount());
            View optSys = lv2.getAdapter().getView(1, null, lv2);
            lv2.performItemClick(optSys, 1, lv2.getAdapter().getItemId(1));
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse("选择系统输入法后关闭内嵌键盘默认开关", Defaults.useInlineCallsignKeyboard(ctx));
        } finally {
            Defaults.setStartPage(ctx, oldStart);
            Defaults.setUseInlineCallsignKeyboard(ctx, oldKb);
            mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound21ColdStartUsesConfiguredStartPageAndRestoresSavedPage() throws Exception {
        int oldStart = Defaults.startPage(ctx);
        ActivityController<MainActivity> c1 = null, c2 = null, c3 = null;
        try {
            Intent intent = new Intent(ctx, MainActivity.class);
            // 冷启动默认页面设为「通联」(2)
            Defaults.setStartPage(ctx, 2);
            c1 = Robolectric.buildActivity(MainActivity.class, intent).setup();
            assertEquals("冷启动应直接进入设置指定的通联页", MainActivity.PAGE_LOG,
                    ((Integer) field(c1.get(), "page")).intValue());
            View logPanel = (View) field(c1.get(), "logPanel");
            assertEquals(View.VISIBLE, logPanel.getVisibility());

            // 切到「设置」后模拟配置重建（savedInstanceState 带 main_page）：优先留在原页面，不被启动页偏好拉走
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(c1.get(), MainActivity.PAGE_SETTINGS, false);
            android.os.Bundle state = new android.os.Bundle();
            c1.saveInstanceState(state);
            assertEquals(MainActivity.PAGE_SETTINGS, state.getInt("main_page"));
            c1.pause().stop().destroy();
            c1 = null;

            c2 = Robolectric.buildActivity(MainActivity.class, intent).create(state).start().postCreate(state).resume().visible();
            assertEquals("重建恢复时必须留在 savedInstanceState 记录的页面",
                    MainActivity.PAGE_SETTINGS, ((Integer) field(c2.get(), "page")).intValue());
            c2.pause().stop().destroy();
            c2 = null;

            // 无 savedInstanceState 的新冷启动使用新的启动页设置「去卡」(1)
            Defaults.setStartPage(ctx, 1);
            c3 = Robolectric.buildActivity(MainActivity.class, intent).setup();
            assertEquals(MainActivity.PAGE_OUT, ((Integer) field(c3.get(), "page")).intValue());
        } finally {
            Defaults.setStartPage(ctx, oldStart);
            if (c1 != null) c1.pause().stop().destroy();
            if (c2 != null) c2.pause().stop().destroy();
            if (c3 != null) { CallsignKeyboardController.detachActivity(c3.get()); c3.pause().stop().destroy(); }
        }
    }

    private static View findByContentDesc(View root, String desc) {
        if (root == null) return null;
        Object cd = root.getContentDescription();
        if (cd != null && desc.equals(cd.toString())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findByContentDesc(vg.getChildAt(i), desc);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void clickKbKey(Activity act, String desc) {
        View v = findByContentDesc(act.getWindow().getDecorView(), desc);
        assertNotNull("内嵌键盘按键不存在：" + desc, v);
        assertTrue("内嵌键盘按键应可点击：" + desc, v.performClick());
    }

    @Test
    public void testRound21InlineCallsignKeyboardFullFlowInQsoPanel() throws Exception {
        boolean oldKb = Defaults.useInlineCallsignKeyboard(ctx);
        ActivityController<MainActivity> mc = null;
        try {
            Defaults.setUseInlineCallsignKeyboard(ctx, true);
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            EditText etCall = (EditText) field(panel, "etCall");

            // 聚焦呼号自动弹出内嵌键盘且不抢占焦点
            etCall.requestFocus();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue("呼号框聚焦应自动弹出内嵌呼号键盘", CallsignKeyboardController.isShowing(act));
            assertTrue("键盘按键不可抢焦点，输入框须保持焦点", etCall.hasFocus());

            // 字母、数字与斜杠键输入
            clickKbKey(act, "呼号键-B");
            clickKbKey(act, "呼号键-G");
            clickKbKey(act, "呼号键-6");
            clickKbKey(act, "呼号键-/");
            clickKbKey(act, "呼号键-P");
            assertEquals("BG6/P", etCall.getText().toString());

            // 退格与 /P 一键切换
            clickKbKey(act, "呼号键-退格");
            assertEquals("BG6/", etCall.getText().toString());
            clickKbKey(act, "呼号键-后缀P");
            assertEquals("BG6/P", etCall.getText().toString());
            clickKbKey(act, "呼号键-后缀P");
            assertEquals("BG6", etCall.getText().toString());

            // 光标处插入与选区替换
            etCall.setSelection(0);
            clickKbKey(act, "呼号键-V");
            assertEquals("VBG6", etCall.getText().toString());
            etCall.setSelection(0, 2);
            clickKbKey(act, "呼号键-R");
            assertEquals("RG6", etCall.getText().toString());

            // 清空 + 键盘主键「记录」直接存一笔 QSO，存完清空呼号且焦点与键盘保留可继续敲下一台
            clickKbKey(act, "呼号键-清空");
            assertEquals("", etCall.getText().toString());
            String[] seq = {"B", "D", "6", "T", "J", "U"};
            for (String ch : seq) clickKbKey(act, "呼号键-" + ch);
            assertEquals("BD6TJU", etCall.getText().toString());
            View enterBtn = findByContentDesc(act.getWindow().getDecorView(), "呼号键-主键");
            assertNotNull(enterBtn);
            assertEquals("通联面板主键文案为记录", "记录", ((TextView) enterBtn).getText().toString());
            enterBtn.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            android.database.Cursor c = db.getReadableDatabase().rawQuery(
                    "SELECT COUNT(*) FROM qsos WHERE callsign='BD6TJU'", null);
            try {
                assertTrue(c.moveToFirst());
                assertEquals("内嵌键盘主键须真实保存 QSO 入库", 1, c.getInt(0));
            } finally {
                c.close();
            }
            assertEquals("保存后呼号自动清空便于连续录入", "", etCall.getText().toString());
            assertTrue("保存后焦点仍在呼号框", etCall.hasFocus());
            assertTrue("保存后内嵌键盘保持展开连续敲下一台", CallsignKeyboardController.isShowing(act));

            // 长按连删测试：输入 BG6TJU，按住退格推进时钟连删
            String[] s2 = {"B", "G", "6", "T", "J", "U"};
            for (String ch : s2) clickKbKey(act, "呼号键-" + ch);
            assertEquals("BG6TJU", etCall.getText().toString());
            View bs = findByContentDesc(act.getWindow().getDecorView(), "呼号键-退格");
            assertNotNull(bs);
            long now = android.os.SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, 10f, 0);
            bs.dispatchTouchEvent(down);
            down.recycle();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(650, TimeUnit.MILLISECONDS);
            MotionEvent up = MotionEvent.obtain(now, now + 650, MotionEvent.ACTION_UP, 10f, 10f, 0);
            bs.dispatchTouchEvent(up);
            up.recycle();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue("长按退格须连续删除多个字符，实际剩余：" + etCall.getText().toString(),
                    etCall.getText().length() <= 3);
            // 长按结束后普通点击退格恢复单字符删除（不被 longPressTriggered 卡死）
            etCall.setText("XYZ");
            etCall.setSelection(3);
            clickKbKey(act, "呼号键-退格");
            assertEquals("XY", etCall.getText().toString());

            // 返回键第一次只收内嵌键盘，不退出 Activity
            clickKbKey(act, "呼号键-B");
            assertTrue(CallsignKeyboardController.isShowing(act));
            act.onBackPressed();
            assertFalse("按返回键须优先收起内嵌键盘", CallsignKeyboardController.isShowing(act));
            assertFalse("第一次按返回只收键盘，不直接退出主页面", act.isFinishing());

            // 手动收起后重新点击呼号框可再次弹出；切页自动收起
            etCall.performClick();
            assertTrue("手动收起后再次点击呼号框重新弹出键盘", CallsignKeyboardController.isShowing(act));
            sel.invoke(act, MainActivity.PAGE_SETTINGS, false);
            assertFalse("切换页面时内嵌键盘自动收起", CallsignKeyboardController.isShowing(act));
        } finally {
            db.getWritableDatabase().delete("qsos", "callsign=?", new String[]{"BD6TJU"});
            Defaults.setUseInlineCallsignKeyboard(ctx, oldKb);
            if (mc != null) {
                CallsignKeyboardController.detachActivity(mc.get());
                mc.pause().stop().destroy();
            }
        }
    }

    @Test
    public void testRound21InlineCallsignKeyboardEditCardSwitchAndLifecycle() throws Exception {
        boolean oldKb = Defaults.useInlineCallsignKeyboard(ctx);
        ActivityController<EditCardActivity> mc = null, mc2 = null;
        try {
            Defaults.setUseInlineCallsignKeyboard(ctx, true);
            Intent ei = new Intent(ctx, EditCardActivity.class);
            ei.putExtra(EditCardActivity.EXTRA_TYPE, 0);
            mc = Robolectric.buildActivity(EditCardActivity.class, ei).setup();
            EditCardActivity act = mc.get();
            EditText etCallsign = (EditText) field(act, "etCallsign");
            etCallsign.requestFocus();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue("卡片编辑页对方呼号聚焦弹出内嵌键盘", CallsignKeyboardController.isShowing(act));
            assertEquals("对方呼号主键文案为完成", "完成",
                    ((TextView) findByContentDesc(act.getWindow().getDecorView(), "呼号键-主键")).getText().toString());

            String[] seq = {"K", "G", "5", "F"};
            for (String ch : seq) clickKbKey(act, "呼号键-" + ch);
            assertEquals("KG5F", etCallsign.getText().toString());

            // 主键「完成」收起键盘保留呼号与光标
            clickKbKey(act, "呼号键-主键");
            assertFalse(CallsignKeyboardController.isShowing(act));
            assertEquals("KG5F", etCallsign.getText().toString());
            assertTrue(etCallsign.hasFocus());

            // 重新点击呼号弹出 -> 切系统键盘：键盘收起且本次聚焦不再被内嵌抢回
            etCallsign.performClick();
            assertTrue(CallsignKeyboardController.isShowing(act));
            clickKbKey(act, "呼号键-系统键盘");
            assertFalse(CallsignKeyboardController.isShowing(act));
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse("选择系统键盘后本段聚焦期内不得被内嵌键盘抢回",
                    CallsignKeyboardController.isShowing(act));

            // 切到后台（onPause）键盘必须收起
            mc.pause();
            assertFalse("Activity onPause 时内嵌键盘自动收起", CallsignKeyboardController.isShowing(act));

            // 设置中关闭内嵌键盘：新建编辑页聚焦走系统输入法，不弹内嵌键盘
            Defaults.setUseInlineCallsignKeyboard(ctx, false);
            Intent ei2 = new Intent(ctx, EditCardActivity.class);
            ei2.putExtra(EditCardActivity.EXTRA_TYPE, 0);
            mc2 = Robolectric.buildActivity(EditCardActivity.class, ei2).setup();
            EditText et2 = (EditText) field(mc2.get(), "etCallsign");
            et2.requestFocus();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse("设置中关闭内嵌键盘后呼号聚焦不弹内嵌键盘",
                    CallsignKeyboardController.isShowing(mc2.get()));
        } finally {
            Defaults.setUseInlineCallsignKeyboard(ctx, oldKb);
            if (mc != null) { CallsignKeyboardController.detachActivity(mc.get()); mc.stop().destroy(); }
            if (mc2 != null) { CallsignKeyboardController.detachActivity(mc2.get()); mc2.pause().stop().destroy(); }
        }
    }

    @Test
    public void testRelease23ChangelogTopEntryAndVersionAndPermissionGuard() throws Exception {
        assertNotNull(Changelog.ALL);
        assertEquals("正式版 2.4 只保留 2.4 / 2.3 / 2.0 / 1.0.1 / 1.0 五条正式版日志", 5, Changelog.ALL.length);
        assertEquals("2.4 正式版日志必须置顶在 Changelog.ALL 第一条", "2.4", Changelog.ALL[0].version);
        assertEquals("2027-01-01", Changelog.ALL[0].date);
        assertEquals("2.4 正式版应有 8 条更新", 8, Changelog.ALL[0].items.length);
        StringBuilder body = new StringBuilder();
        for (String it : Changelog.ALL[0].items) {
            assertFalse("正式版 2.4 条目正文不得含测试版字样", it.contains("测试版"));
            body.append(it).append('\n');
        }
        assertTrue(body.toString().contains("软件更新"));
        assertTrue(body.toString().contains("GitHub"));
        assertTrue(body.toString().contains("每 24 小时"));
        assertTrue(body.toString().contains("高功率"));
        assertTrue(body.toString().contains("8192 / 16384"));
        assertTrue(body.toString().contains("翻倍重试"));
        assertTrue(body.toString().contains("感叹号"));
        assertTrue(body.toString().contains("启动与输入说明"));
        assertTrue(body.toString().contains("协议 v6"));
        assertTrue(body.toString().contains("INTERNET 与 RECORD_AUDIO 两项"));
        assertEquals("软件更新检查与协议 v6 已生效，Consent.VERSION 须为 6", 6, Consent.VERSION);
        assertEquals("原 2.3 正式版顺延为第二条", "2.3", Changelog.ALL[1].version);
        assertEquals("2.3 正式版条目数须保持 20 条不变", 20, Changelog.ALL[1].items.length);
        assertEquals("原 2.0 正式版顺延为第三条", "2.0", Changelog.ALL[2].version);
        assertEquals("2.0 正式版条目数须保持原 18 条不变", 18, Changelog.ALL[2].items.length);
        assertEquals("1.0.1 顺延为第四条", "1.0.1", Changelog.ALL[3].version);
        assertEquals("1.0 排在最后一条", "1.0", Changelog.ALL[4].version);

        java.io.File mf = new java.io.File("AndroidManifest.xml");
        if (!mf.isFile()) mf = new java.io.File("../AndroidManifest.xml");
        assertTrue(mf.isFile());
        String xml = new String(java.nio.file.Files.readAllBytes(mf.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("AndroidManifest versionName 须为正式版 2.4", xml.contains("android:versionName=\"2.4\""));
        assertTrue("AndroidManifest versionCode 须为正式版 51", xml.contains("android:versionCode=\"51\""));
        int permTagCount = xml.split("<uses-permission", -1).length - 1;
        assertEquals("Manifest 只能声明用户批准的 INTERNET 与 RECORD_AUDIO 两项权限", 2, permTagCount);
        assertTrue(xml.contains("android:name=" + (char)34 + "android.permission.INTERNET" + (char)34));
        assertTrue(xml.contains("android:name=" + (char)34 + "android.permission.RECORD_AUDIO" + (char)34));
        java.util.List<String> manifestPerms = new ArrayList<String>();
        org.xmlpull.v1.XmlPullParser xpp = android.util.Xml.newPullParser();
        java.io.FileInputStream fis = new java.io.FileInputStream(mf);
        try {
            xpp.setInput(new java.io.InputStreamReader(fis, java.nio.charset.StandardCharsets.UTF_8));
            int ev = xpp.getEventType();
            while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (ev == org.xmlpull.v1.XmlPullParser.START_TAG && "uses-permission".equals(xpp.getName())) {
                    for (int a = 0; a < xpp.getAttributeCount(); a++) {
                        if ("name".equals(xpp.getAttributeName(a))) manifestPerms.add(xpp.getAttributeValue(a));
                    }
                }
                ev = xpp.next();
            }
        } finally {
            fis.close();
        }
        java.util.Set<String> expectedPerms = new java.util.HashSet<String>(java.util.Arrays.asList(
                "android.permission.INTERNET", "android.permission.RECORD_AUDIO"));
        assertEquals("Manifest 解析出的权限集合必须严格等于 INTERNET + RECORD_AUDIO 两项",
                expectedPerms, new java.util.HashSet<String>(manifestPerms));
        assertEquals(2, manifestPerms.size());
    }

    @Test
    public void testRelease23AdifProgramVersionAndAllInternalIterationsArchived() throws Exception {
        String header = Adif.formatHeader();
        assertTrue("ADIF 头 PROGRAMVERSION 必须更新为 2.4", header.contains("<PROGRAMVERSION:3>2.4"));
        assertFalse("ADIF 头不得残留 2.3 PROGRAMVERSION", header.contains("<PROGRAMVERSION:3>2.3"));
        assertFalse("ADIF 头不得残留 2.0 PROGRAMVERSION", header.contains("<PROGRAMVERSION:3>2.0"));

        java.io.File archFile = new java.io.File("CHANGELOG-TEST.md");
        if (!archFile.isFile()) archFile = new java.io.File("../CHANGELOG-TEST.md");
        String arch = new String(java.nio.file.Files.readAllBytes(archFile.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        // 序号 17..34（合并进 2.3 与 2.4 的 18 个日常迭代）的内部构建记录必须全部在归档文件中存在
        for (int n = 17; n <= 34; n++) {
            String tag = "序号 " + n + "）";
            assertTrue("归档文件必须完整保留序号 " + n + " 的构建记录", arch.contains(tag));
        }
        // 合并进 2.4 的序号 32..34 与合并进 2.3 的序号 17..31 对应标题片段全部仍在归档中可查
        assertTrue(arch.contains("## 测试包 20261228-31"));
        assertTrue(arch.contains("## 测试包 20261231-32"));
        assertTrue(arch.contains("## 测试包 20270101-34"));
        assertTrue(arch.contains("powered by laowangbenzun"));
        assertTrue(arch.contains("2026-12-28 合并进 `[2.3]` 正式版") || arch.contains("合并进 `[2.3]` 正式版"));
        assertTrue(arch.contains("2027-01-01 合并进 `[2.4]` 正式版") || arch.contains("合并进 `[2.4]` 正式版"));
    }

    @Test
    public void testRound23KeyboardRaisedPositionAndNoBottomRightEnter() throws Exception {
        boolean oldKb = Defaults.useInlineCallsignKeyboard(ctx);
        ActivityController<MainActivity> mc = null;
        try {
            Defaults.setUseInlineCallsignKeyboard(ctx, true);
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            float density = act.getResources().getDisplayMetrics().density;
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            EditText etCall = (EditText) field(panel, "etCall");
            etCall.setText("");
            etCall.requestFocus();
            etCall.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue(CallsignKeyboardController.isShowing(act));

            View kb = findByContentDesc(act.getWindow().getDecorView(), "内嵌呼号键盘");
            assertNotNull(kb);
            int w = (int) (360 * density);
            kb.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            kb.layout(0, 0, kb.getMeasuredWidth(), kb.getMeasuredHeight());

            View q = findByContentDesc(kb, "呼号键-Q");
            View a = findByContentDesc(kb, "呼号键-A");
            View z = findByContentDesc(kb, "呼号键-Z");
            View one = findByContentDesc(kb, "呼号键-1");
            View bs = findByContentDesc(kb, "呼号键-退格");
            View enter = findByContentDesc(kb, "呼号键-主键");
            View slashP = findByContentDesc(kb, "呼号键-后缀P");
            View sysKb = findByContentDesc(kb, "呼号键-系统键盘");
            View closeKb = findByContentDesc(kb, "呼号键-收起");
            View clearKb = findByContentDesc(kb, "呼号键-清空");
            assertNotNull(q); assertNotNull(a); assertNotNull(z);
            assertNotNull(one); assertNotNull(bs); assertNotNull(enter);
            assertNotNull(slashP); assertNotNull(sysKb); assertNotNull(closeKb); assertNotNull(clearKb);

            int minKeyH = (int) (51 * density);
            assertTrue("字母键高须保持 52dp 级大键标准", q.getHeight() >= minKeyH && z.getHeight() >= minKeyH && bs.getHeight() >= minKeyH);

            int tol = (int) (1.5 * density);
            assertTrue("10 列网格：Q 与数字 1 等宽对齐", Math.abs(q.getWidth() - one.getWidth()) <= tol);
            assertTrue("10 列网格：底排 Z 与 Q 等宽对齐", Math.abs(z.getWidth() - q.getWidth()) <= tol);
            assertTrue("10 列网格：A 与 Q 等宽对齐", Math.abs(a.getWidth() - q.getWidth()) <= tol);

            TextView qTv = (TextView) q;
            float sp = qTv.getTextSize() / act.getResources().getDisplayMetrics().scaledDensity;
            assertTrue("字母字号保持 20sp 清晰辨识度", sp >= 19.5f);

            // 1) 「记录/完成」主键移出右下角：位于键盘顶栏，底部高于第一排字母 Q 的顶边
            int enterBottom = relTopInKb(kb, enter) + enter.getHeight();
            int qTop = relTopInKb(kb, q);
            assertTrue("主键须位于顶栏字母区上方而非右下角（主键底 " + enterBottom + " < Q 顶 " + qTop + "）", enterBottom < qTop);
            assertTrue("主键远离退格键绝不误触", enterBottom < relTopInKb(kb, bs));

            // 2) 字母区被底部功能栏垫高：Z 排底边距离键盘底边 ≥ 85dp
            int zBottom = relTopInKb(kb, z) + z.getHeight();
            int zDistFromBottom = kb.getHeight() - zBottom;
            assertTrue("底部功能栏须把字母区上抬离开屏幕底沿（距底 " + zDistFromBottom + "px，要求 ≥85dp）",
                    zDistFromBottom >= (int) (85 * density));

            // 3) 最底功能栏在字母排下方，全部为零误触工具键
            assertTrue("底部功能栏位于 Z 字母排下方", relTopInKb(kb, sysKb) >= zBottom - tol);
            assertTrue("收起键同样位于字母排下方", relTopInKb(kb, closeKb) >= zBottom - tol);
            assertTrue("清空键位于字母排下方", relTopInKb(kb, clearKb) >= zBottom - tol);

            // 4) 底排左侧大 /P + 居中 7 字母 + 右侧宽退格，右下角只有退格
            assertEquals("后缀 P 键与 Z 同排", relTopInKb(kb, slashP), relTopInKb(kb, z));
            assertTrue("/P 键在 Z 左侧", slashP.getRight() <= z.getLeft() + tol);
            assertEquals("退格与 Z 同排", relTopInKb(kb, bs), relTopInKb(kb, z));
            assertTrue("退格加宽到 1.5 格更易按", bs.getWidth() >= (int) (1.4f * z.getWidth()));

            View sugBar = findByContentDesc(kb, "呼号联想候选条");
            assertNotNull("候选联想容器须存在", sugBar);
            assertEquals("未输入呼号时候选条收起不占空间", View.GONE, sugBar.getVisibility());
        } finally {
            if (mc != null) {
                CallsignKeyboardController.detachActivity(mc.get());
                mc.pause().stop().destroy();
            }
            Defaults.setUseInlineCallsignKeyboard(ctx, oldKb);
        }
    }

    private static int relTopInKb(View kb, View v) {
        int top = v.getTop();
        android.view.ViewParent p = v.getParent();
        while (p instanceof View && p != kb) {
            View pv = (View) p;
            top += pv.getTop();
            p = pv.getParent();
        }
        return top;
    }

    @Test
    public void testRound23KeyboardPressBubbleHighContrastAndReleaseRestore() throws Exception {
        boolean oldKb = Defaults.useInlineCallsignKeyboard(ctx);
        ActivityController<MainActivity> mc = null;
        try {
            Defaults.setUseInlineCallsignKeyboard(ctx, true);
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            float density = act.getResources().getDisplayMetrics().density;
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            EditText etCall = (EditText) field(panel, "etCall");
            etCall.setText("");
            etCall.requestFocus();
            etCall.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue(CallsignKeyboardController.isShowing(act));

            View kb = findByContentDesc(act.getWindow().getDecorView(), "内嵌呼号键盘");
            assertNotNull(kb);
            int w = (int) (360 * density);
            kb.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            kb.layout(0, 0, kb.getMeasuredWidth(), kb.getMeasuredHeight());

            TextView bKey = (TextView) findByContentDesc(kb, "呼号键-B");
            assertNotNull(bKey);
            int origColor = bKey.getCurrentTextColor();
            View bubble = findByContentDesc(kb, "呼号按键气泡");
            assertNotNull("须内置按键大气泡视图", bubble);
            assertEquals("初始无按压时气泡隐藏", View.GONE, bubble.getVisibility());

            long now = android.os.SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 12f, 12f, 0);
            try {
                bKey.dispatchTouchEvent(down);
            } finally {
                down.recycle();
            }

            assertEquals("手指按下瞬间气泡立即显示", View.VISIBLE, bubble.getVisibility());
            assertEquals("气泡显示刚按下的字符 B", "B", field(bubble, "keyLabel"));
            assertEquals("按下键帽文字变为高反差白色", Color.WHITE, bKey.getCurrentTextColor());
            assertEquals("仅按下未抬手不应重复插入字符", "", etCall.getText().toString());

            MotionEvent up = MotionEvent.obtain(now, now + 90, MotionEvent.ACTION_UP, 12f, 12f, 0);
            try {
                bKey.dispatchTouchEvent(up);
            } finally {
                up.recycle();
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("抬手后按键正常插入字符 B", "B", etCall.getText().toString());
            assertEquals("抬手后键帽文字色恢复常态", origColor, bKey.getCurrentTextColor());

            Shadows.shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS);
            assertEquals("松手延时后气泡自动收起无残留", View.GONE, bubble.getVisibility());

            // 底部功能键「清空」按下高反差反馈同样生效
            TextView clearKey = (TextView) findByContentDesc(kb, "呼号键-清空");
            int clearOrig = clearKey.getCurrentTextColor();
            MotionEvent cDown = MotionEvent.obtain(now + 300, now + 300, MotionEvent.ACTION_DOWN, 8f, 8f, 0);
            try {
                clearKey.dispatchTouchEvent(cDown);
            } finally {
                cDown.recycle();
            }
            assertEquals("功能键按下也变高反差白字", Color.WHITE, clearKey.getCurrentTextColor());
            MotionEvent cUp = MotionEvent.obtain(now + 300, now + 380, MotionEvent.ACTION_UP, 8f, 8f, 0);
            try {
                clearKey.dispatchTouchEvent(cUp);
            } finally {
                cUp.recycle();
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("点击清空后输入框被清空", "", etCall.getText().toString());
            assertEquals("清空键松手恢复字色", clearOrig, clearKey.getCurrentTextColor());
        } finally {
            if (mc != null) {
                CallsignKeyboardController.detachActivity(mc.get());
                mc.pause().stop().destroy();
            }
            Defaults.setUseInlineCallsignKeyboard(ctx, oldKb);
        }
    }

    @Test
    public void testRound23QsoBandChipFollowsFrequencyConsistency() throws Exception {
        String ob = Defaults.band(ctx);
        String of = Defaults.freq(ctx);
        ActivityController<MainActivity> mc = null;
        try {
            Defaults.setBand(ctx, "20m");
            Defaults.setFreq(ctx, "438.900");
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            panel.syncDefaultsFromSettings(true);
            EditText etFreq = (EditText) field(panel, "etFreq");
            TextView bandChip = (TextView) field(panel, "bandChip");
            assertEquals("438.900", etFreq.getText().toString());
            assertTrue("默认频率 438.900 须把面板波段胶囊联动校正为 70cm 而非停留在 20m（实测 " + bandChip.getText() + "）",
                    bandChip.getText().toString().contains("70cm"));
            assertEquals("70cm", field(panel, "curBand"));
        } finally {
            Defaults.setBand(ctx, ob);
            Defaults.setFreq(ctx, of);
            if (mc != null) {
                CallsignKeyboardController.detachActivity(mc.get());
                mc.pause().stop().destroy();
            }
        }
    }

    @Test
    public void testRound22KeyboardCallsignSuggestionsSpeedUpInput() throws Exception {
        QslDb db = QslDb.get(ctx);
        db.getWritableDatabase().delete("qsos", "callsign LIKE ?", new String[]{"XQ9%"});
        boolean oldKb = Defaults.useInlineCallsignKeyboard(ctx);
        ActivityController<MainActivity> mc = null;
        try {
            QsoRecord q1 = new QsoRecord();
            q1.callsign = "XQ9KJ"; q1.band = "20m"; q1.mode = "SSB"; q1.freq = "14.270";
            q1.date = QsoTime.currentUtcDayLocalEpoch(); q1.timeOn = "12:30";
            q1.rstSent = "59"; q1.rstRcvd = "59";
            db.insertQso(q1);

            QsoRecord q2 = new QsoRecord();
            q2.callsign = "XQ9KZ"; q2.band = "40m"; q2.mode = "CW"; q2.freq = "7.030";
            q2.date = QsoTime.currentUtcDayLocalEpoch(); q2.timeOn = "11:30";
            q2.rstSent = "599"; q2.rstRcvd = "599";
            db.insertQso(q2);

            Defaults.setUseInlineCallsignKeyboard(ctx, true);
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            EditText etCall = (EditText) field(panel, "etCall");
            etCall.setText("");
            etCall.requestFocus();
            etCall.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue(CallsignKeyboardController.isShowing(act));

            clickKbKey(act, "呼号键-X");
            View sugBar = findByContentDesc(act.getWindow().getDecorView(), "呼号联想候选条");
            assertNotNull(sugBar);
            assertEquals("输入前缀后立即显示历史呼号候选条", View.VISIBLE, sugBar.getVisibility());
            assertNotNull("候选列表包含最近通联 XQ9KJ", findByContentDesc(sugBar, "呼号候选-XQ9KJ"));
            assertNotNull("候选列表包含 XQ9KZ", findByContentDesc(sugBar, "呼号候选-XQ9KZ"));

            clickKbKey(act, "呼号键-Q");
            assertEquals("XQ", etCall.getText().toString());
            clickKbKey(act, "呼号候选-XQ9KJ");
            assertEquals("敲 2 个键点 1 下候选即补全完整呼号", "XQ9KJ", etCall.getText().toString());
            assertEquals("已补全为精确呼号后无其它候选时自动收起候选条", View.GONE, sugBar.getVisibility());
            assertTrue("输入框焦点不被候选点击抢走且键盘保持展开", etCall.isFocused() && CallsignKeyboardController.isShowing(act));

            etCall.setText("XQ9/P");
            etCall.setSelection(etCall.getText().length());
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("带 /P 草稿时同样弹出对应候选", View.VISIBLE, sugBar.getVisibility());
            clickKbKey(act, "呼号候选-XQ9KZ");
            assertEquals("补全候选呼号同时完整保留已敲的 /P 后缀", "XQ9KZ/P", etCall.getText().toString());

            clickKbKey(act, "呼号键-清空");
            assertEquals("", etCall.getText().toString());
            for (String ch : new String[]{"X", "Q", "9", "M", "M", "1"}) {
                clickKbKey(act, "呼号键-" + ch);
            }
            assertEquals("无完整命中时手动连续敲键不受任何自动补全干扰", "XQ9MM1", etCall.getText().toString());
        } finally {
            db.getWritableDatabase().delete("qsos", "callsign LIKE ?", new String[]{"XQ9%"});
            if (mc != null) {
                CallsignKeyboardController.detachActivity(mc.get());
                mc.pause().stop().destroy();
            }
            Defaults.setUseInlineCallsignKeyboard(ctx, oldKb);
        }
    }

    @Test
    public void testRound22QslDbRecentCallsignCandidatesDedupAndOrder() throws Exception {
        QslDb db = QslDb.get(ctx);
        db.getWritableDatabase().delete("qsos", "callsign LIKE ?", new String[]{"XQ8%"});
        try {
            long today = QsoTime.currentUtcDayLocalEpoch();
            QsoRecord older = new QsoRecord();
            older.callsign = "XQ8ONE"; older.band = "20m"; older.mode = "SSB"; older.freq = "14.2";
            older.date = today - 86400000L; older.timeOn = "08:00"; older.rstSent = "59"; older.rstRcvd = "59";
            db.insertQso(older);

            QsoRecord dupSame = new QsoRecord();
            dupSame.callsign = "XQ8ONE"; dupSame.band = "20m"; dupSame.mode = "SSB"; dupSame.freq = "14.2";
            dupSame.date = today; dupSame.timeOn = "09:00"; dupSame.rstSent = "59"; dupSame.rstRcvd = "59";
            db.insertQso(dupSame);

            QsoRecord recent = new QsoRecord();
            recent.callsign = "xq8two"; recent.band = "15m"; recent.mode = "FT8"; recent.freq = "21.074";
            recent.date = today; recent.timeOn = "11:00"; recent.rstSent = "59"; recent.rstRcvd = "59";
            db.insertQso(recent);

            java.util.List<String> list = db.recentCallsignCandidates(500);
            assertNotNull(list);
            int idxTwo = list.indexOf("XQ8TWO");
            int idxOne = list.indexOf("XQ8ONE");
            assertTrue("最近通联的呼号优先返回且统一大写", idxTwo >= 0);
            assertTrue("较早的呼号也在候选列表中", idxOne >= 0);
            assertTrue("更晚通联的 XQ8TWO 排序在 XQ8ONE 之前", idxTwo < idxOne);
            assertEquals("同一呼号多次通联只出现一次（去重）", 1, java.util.Collections.frequency(list, "XQ8ONE"));
        } finally {
            db.getWritableDatabase().delete("qsos", "callsign LIKE ?", new String[]{"XQ8%"});
        }
    }

    // ===================== 第 24 轮：AI 语音速记专项测试 =====================

    @Test
    public void testRound24ParserPhoneticCallsignAndFields() {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";
        h.defaultBand = "20m";

        VoiceQsoResult r1 = VoiceQsoParser.parse("对方呼号 BG4DXC 20米 SSB 信号报告五九 网格 OL23", h);
        assertEquals("BG4DXC", r1.call);
        assertEquals("20m", r1.band);
        assertEquals("SSB", r1.mode);
        assertEquals("59", r1.rstSent);
        assertEquals("59", r1.rstRcvd);
        assertEquals("OL23", r1.grid);
        assertFalse(r1.saveCommand);
        assertFalse(r1.clearCommand);

        VoiceQsoResult r2 = VoiceQsoParser.parse("对方呼号 Bravo Golf Four Delta Xray Charlie 二十米 单边带", h);
        assertEquals("NATO 音标字母解码呼号", "BG4DXC", r2.call);
        assertEquals("中文数字二十米波段必须剥离并识别", "20m", r2.band);
        assertEquals("SSB", r2.mode);

        VoiceQsoResult r3 = VoiceQsoParser.parse("BH6TJU 呼叫 BG4DXC 四十米 CW 599", h);
        assertEquals("双方互报同句时必须剔除本方呼号、锁定对方呼号", "BG4DXC", r3.call);
        assertEquals("40m", r3.band);
        assertEquals("CW", r3.mode);

        VoiceQsoResult r4 = VoiceQsoParser.parse("这里是 BD7ABC 十五米 FT8 点二七 五九", h);
        assertEquals("BD7ABC", r4.call);
        assertEquals("15m", r4.band);
        assertEquals("FT8", r4.mode);
        assertEquals("59", r4.rstSent);
    }

    @Test
    public void testRound24ParserFreqDotLeadingZeroAndCommands() {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";
        h.defaultBand = "20m";

        VoiceQsoResult r1 = VoiceQsoParser.parse("BG4DXC /P 便携 十四点二七零", h);
        assertEquals("BG4DXC/P", r1.call);
        assertEquals("小数点后逐位读出的前导零必须保留", "14.270", r1.freq);
        assertEquals("20m", r1.band);

        VoiceQsoResult r2 = VoiceQsoParser.parse("七十厘米 FM 点三五 五九斜杠五八", h);
        assertEquals("70cm", r2.band);
        assertEquals("438.35", r2.freq);
        assertEquals("FM", r2.mode);
        assertEquals("59", r2.rstSent);
        assertEquals("58", r2.rstRcvd);

        VoiceQsoResult cmdSave = VoiceQsoParser.parse("记录", h);
        assertTrue(cmdSave.saveCommand);
        assertFalse(cmdSave.clearCommand);
        assertFalse(cmdSave.hasNonCommandFields());

        VoiceQsoResult cmdClear = VoiceQsoParser.parse("清空", h);
        assertTrue(cmdClear.clearCommand);
        assertFalse(cmdClear.saveCommand);

        assertTrue(VoiceQsoParser.isPlausibleCallsign("BG4DXC"));
        assertTrue(VoiceQsoParser.isPlausibleCallsign("BG4DXC/P"));
        assertFalse(VoiceQsoParser.isPlausibleCallsign("BG4DXC59"));
        assertEquals(Integer.valueOf(59), Integer.valueOf(VoiceQsoParser.parseChineseNumber("五九")));
        assertEquals(Integer.valueOf(599), Integer.valueOf(VoiceQsoParser.parseChineseNumber("五九九")));
        assertEquals(Integer.valueOf(438), Integer.valueOf(VoiceQsoParser.parseChineseNumber("四百三十八")));
    }

    @Test
    public void testRound24DynamicPromptFollowsCallsignChange() {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";
        String p1 = AiVoiceEngine.buildSystemPrompt(h);
        assertTrue("Prompt 应动态包含当前本方呼号 BH6TJU", p1.contains("BH6TJU"));

        h.ownCallsign = "BG4DXC";
        String p2 = AiVoiceEngine.buildSystemPrompt(h);
        assertTrue("改呼号后 Prompt 必须立即替换为新呼号", p2.contains("BG4DXC"));
        assertFalse("改呼号后 Prompt 绝不能残留写死的旧呼号", p2.contains("BH6TJU"));

        h.ownCallsign = "KD2XYZ";
        String p3 = AiVoiceEngine.buildSystemPrompt(h);
        assertTrue(p3.contains("KD2XYZ") && !p3.contains("BG4DXC"));

        assertEquals("https://api.deepseek.com/v1/chat/completions",
                AiVoiceEngine.normalizeChatUrl("https://api.deepseek.com"));
        assertEquals("https://api.deepseek.com/v1/tools/asr",
                AiVoiceEngine.normalizeAsrUrl("https://api.deepseek.com/"));

        try {
            ctx.getSharedPreferences("voice_qso", 0).edit().clear().commit();
            VoiceQsoSettings.setVoiceMode(ctx, VoiceQsoSettings.MODE_AI_DIRECT);
            VoiceQsoSettings.setBaseUrl(ctx, "https://api.deepseek.com");
            assertEquals(VoiceQsoSettings.MODE_AI_DIRECT, VoiceQsoSettings.effectiveMode(ctx));
            VoiceQsoSettings.setBaseUrl(ctx, "https://api.moonshot.cn/v1");
            assertEquals("自定义非 DeepSeek 地址时自动回退系统听写+AI 文本纠错",
                    VoiceQsoSettings.MODE_SYSTEM_ASR_AI, VoiceQsoSettings.effectiveMode(ctx));
        } finally {
            ctx.getSharedPreferences("voice_qso", 0).edit().clear().commit();
        }
    }

    @Test
    public void testRound24AiTwoStepMultipartHeadersAndSanitize() throws Exception {
        final java.util.List<String> urls = new ArrayList<String>();
        final java.util.List<String> bodies = new ArrayList<String>();
        final java.util.List<String> ctypes = new ArrayList<String>();
        final java.util.List<java.util.Map<String, String>> hdrs = new ArrayList<java.util.Map<String, String>>();

        AiVoiceEngine.HttpTransport fake = new AiVoiceEngine.HttpTransport() {
            public String post(String url, String contentType, byte[] body, java.util.Map<String, String> headers,
                               int connectTimeoutMs, int readTimeoutMs) throws Exception {
                urls.add(url);
                bodies.add(new String(body, java.nio.charset.StandardCharsets.UTF_8));
                ctypes.add(contentType);
                hdrs.add(headers);
                if (url.contains("/tools/asr")) {
                    return "{\"text\":\"BG4DXC 14.270 SSB 信号报告59\"}";
                }
                // 故意让 AI 把本方 BH6TJU 放进 call，同时给出合法备选 BG4DXC 与不合规备选
                return "{\"choices\":[{\"message\":{\"content\":\"{\\\"call\\\":\\\"BH6TJU\\\",\\\"band\\\":\\\"20m\\\",\\\"freq\\\":\\\"14.270\\\",\\\"mode\\\":\\\"LSB\\\",\\\"rstSent\\\":\\\"59\\\",\\\"rstRcvd\\\":\\\"\\\",\\\"grid\\\":\\\"INVALID9\\\",\\\"altCalls\\\":[\\\"BH6TJU\\\",\\\"BG4DXC\\\",\\\"@@@\\\"]}\"}}]}";
            }
        };

        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";
        byte[] wav = new byte[2048];
        java.util.Arrays.fill(wav, (byte) 7);
        VoiceQsoResult r = AiVoiceEngine.recognizeWavWithAi(fake, "https://api.deepseek.com", "sk-test-123",
                "deepseek-flash", wav, h);

        assertEquals(2, urls.size());
        assertEquals("https://api.deepseek.com/v1/tools/asr", urls.get(0));
        assertEquals("https://api.deepseek.com/v1/chat/completions", urls.get(1));
        assertTrue("ASR 应使用 multipart/form-data 上传音频", ctypes.get(0).startsWith("multipart/form-data; boundary="));
        assertTrue(bodies.get(0).contains("name=\"file\"") && bodies.get(0).contains(".wav"));
        assertEquals("Bearer sk-test-123", hdrs.get(0).get("Authorization"));
        assertEquals("Bearer sk-test-123", hdrs.get(1).get("Authorization"));
        assertTrue("请求体须包含 WAV 原始字节", bodies.get(0).length() > wav.length / 2);
        assertTrue("DeepSeek 纠错须关闭思考并强制 JSON", bodies.get(1).contains("\"thinking\"") && bodies.get(1).contains("json_object"));
        assertTrue("发给 AI 的 Prompt 必须包含本次本方呼号", bodies.get(1).contains("BH6TJU"));

        assertEquals("AI 把本方呼号填进 call 时，本地校验网必须拦截并从合法备选提升首选",
                "BG4DXC", r.call);
        assertEquals("LSB 应归一化为 SSB", "SSB", r.mode);
        assertEquals("14.270", r.freq);
        assertEquals("非法网格必须被本地正则过滤为空", "", r.grid);
        assertEquals("BG4DXC", r.call);
        assertFalse(r.altCalls.contains("BH6TJU"));
        assertFalse(r.altCalls.contains("@@@"));
        assertEquals("AI", r.source);
    }

    @Test
    public void testRound24AiErrorsAndLocalFallback() throws Exception {
        AiVoiceEngine.HttpTransport fail401 = new AiVoiceEngine.HttpTransport() {
            public String post(String url, String contentType, byte[] body, java.util.Map<String, String> headers,
                               int c, int r) throws Exception {
                throw new AiVoiceEngine.HttpStatusException(401, "{\"error\":{\"message\":\"Invalid API key\"}}");
            }
        };
        try {
            AiVoiceEngine.transcribeWav(fail401, "https://api.deepseek.com", "bad-key", new byte[100]);
            fail("401 应抛出异常");
        } catch (Exception e) {
            String msg = e.getMessage();
            assertNotNull(msg);
            assertTrue("401 错误应翻译为可理解的 Key 无效提示", msg.contains("401") && msg.contains("API Key"));
        }

        try {
            AiVoiceEngine.transcribeWav(fail401, "https://api.deepseek.com", "bad", new byte[100]);
        } catch (Exception e) {
            // 已验证
        }
        try {
            AiVoiceEngine.HttpTransport f402 = new AiVoiceEngine.HttpTransport() {
                public String post(String u, String ct, byte[] b, java.util.Map<String, String> h, int c, int r) throws Exception {
                    throw new AiVoiceEngine.HttpStatusException(402, "");
                }
            };
            f402.post("x", "x", new byte[0], new java.util.HashMap<String, String>(), 1, 1);
        } catch (Exception e402) {
            assertTrue(AiVoiceEngine.friendlyError(e402, "测试").contains("余额不足"));
        }

        // AI 返回非 JSON 乱码时，自动回退本地规则抢救
        AiVoiceEngine.HttpTransport junk = new AiVoiceEngine.HttpTransport() {
            public String post(String u, String ct, byte[] b, java.util.Map<String, String> h, int c, int r) {
                return "{\"choices\":[{\"message\":{\"content\":\"这不是JSON，只是闲聊哈哈哈\"}}]}";
            }
        };
        VoiceQsoParser.Hints hints = new VoiceQsoParser.Hints();
        hints.ownCallsign = "BH6TJU";
        VoiceQsoResult r = AiVoiceEngine.parseTextWithAi(junk, "https://api.deepseek.com", "sk-x",
                "deepseek-flash", "BG4DXC 20米 SSB 信号报告五九", hints);
        assertEquals("LOCAL", r.source);
        assertEquals("BG4DXC", r.call);
        assertEquals("20m", r.band);

        // 测试连接接口鉴权
        AiVoiceEngine.HttpTransport okConn = new AiVoiceEngine.HttpTransport() {
            public String post(String u, String ct, byte[] b, java.util.Map<String, String> h, int c, int r) {
                return "{\"choices\":[{\"message\":{\"content\":\"正常\"}}]}";
            }
        };
        String msg = AiVoiceEngine.testConnection(okConn, "https://api.deepseek.com", "sk-ok", "deepseek-flash");
        assertTrue(msg.contains("连接成功"));
    }

    @Test
    public void testRound24PanelVoiceApplyChangedOnlyAndNoFocus() throws Exception {
        boolean oldKb = Defaults.useInlineCallsignKeyboard(ctx);
        ctx.getSharedPreferences("voice_qso", 0).edit().clear().commit();
        ActivityController<MainActivity> mc = null;
        try {
            Defaults.setUseInlineCallsignKeyboard(ctx, true);
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            EditText etCall = (EditText) field(panel, "etCall");
            EditText etFreq = (EditText) field(panel, "etFreq");
            EditText etGrid = (EditText) field(panel, "etGrid");
            panel.prepareForVoiceInput();
            etCall.setText("W1OLD");
            etFreq.setText("7.074");
            etGrid.setText("OM23");

            VoiceQsoResult r = new VoiceQsoResult();
            r.call = "BG4DXC";
            r.band = "20m";
            r.freq = "14.270";
            r.mode = "FT8";
            r.rstSent = "59";
            r.rstRcvd = "59";
            r.grid = "OL23";

            java.util.List<String> c1 = panel.applyVoiceResult(r);
            assertTrue(c1.contains("呼号") && c1.contains("频率") && c1.contains("网格"));
            assertEquals("BG4DXC", etCall.getText().toString());
            assertEquals("14.270", etFreq.getText().toString());
            assertEquals("OL23", etGrid.getText().toString());
            assertEquals("20m", field(panel, "curBand"));
            assertFalse("语音填表绝不主动聚焦弹出键盘", etCall.isFocused());
            assertFalse(CallsignKeyboardController.isShowing(act));

            java.util.List<String> c2 = panel.applyVoiceResult(r);
            assertTrue("相同值重复下发不应重复高亮", c2.isEmpty());

            panel.applyVoiceAltCall("BA7XYZ");
            assertEquals("BA7XYZ", etCall.getText().toString());
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(700, java.util.concurrent.TimeUnit.MILLISECONDS);
        } finally {
            Defaults.setUseInlineCallsignKeyboard(ctx, oldKb);
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound24VoiceControllerLocalPipelineAndCommands() throws Exception {
        ctx.getSharedPreferences("voice_qso", 0).edit().clear().commit();
        VoiceQsoSettings.setVolumePttEnabled(ctx, false);
        QslDb db = QslDb.get(ctx);
        db.getWritableDatabase().delete("qsos", "callsign LIKE ?", new String[]{"XQ9%"});
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            EditText etCall = (EditText) field(panel, "etCall");
            VoiceQsoController vc = panel.voiceControllerForTest();
            assertNotNull("通联面板在 Activity 下必须挂载语音控制器", vc);
            assertFalse(vc.isVoiceCardVisible());

            vc.injectTranscriptForTest("对方呼号 BG4DXC 20米 SSB 信号报告五九 网格 OL23", false);
            assertTrue(vc.isVoiceCardVisible());
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(350, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals("BG4DXC", etCall.getText().toString());
            assertEquals("OL23", ((EditText) field(panel, "etGrid")).getText().toString());

            // 清空口令
            vc.injectTranscriptForTest("清空", false);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(350, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals("清空口令应清空当前草稿呼号", 0, etCall.getText().length());

            // 纯「记录」口令：保存当前表单已有呼号且不弹键盘
            etCall.setText("XQ9VOICE");
            etCall.clearFocus();
            vc.injectTranscriptForTest("记录", false);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(900, java.util.concurrent.TimeUnit.MILLISECONDS);
            android.database.Cursor c = db.getReadableDatabase().rawQuery(
                    "SELECT COUNT(*) FROM qsos WHERE callsign = ?", new String[]{"XQ9VOICE"});
            int count = 0;
            try { if (c.moveToFirst()) count = c.getInt(0); } finally { c.close(); }
            assertTrue("纯记录口令应将当前表单已有呼号 XQ9VOICE 入库", count >= 1);
            assertFalse("语音自动保存不应弹出内嵌键盘", CallsignKeyboardController.isShowing(act));

            vc.cancelForHostPauseOrPageLeave();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(200, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(VoiceQsoController.STATE_IDLE, vc.getState());
        } finally {
            db.getWritableDatabase().delete("qsos", "callsign LIKE ?", new String[]{"XQ9%"});
            ctx.getSharedPreferences("voice_qso", 0).edit().clear().commit();
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound24VolumePttKeyRoutingAndDisableSwitch() {
        VoiceQsoSettings.setVolumePttEnabled(ctx, false);
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();

            // 1. 不在通联页（默认来卡页）：音量键必须透传给系统调音量
            android.view.KeyEvent dnVol = new android.view.KeyEvent(1000, 1000, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 0);
            assertFalse("不在通联页严禁拦截音量键", act.onKeyDown(android.view.KeyEvent.KEYCODE_VOLUME_DOWN, dnVol));
            assertFalse(act.onKeyUp(android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
                    new android.view.KeyEvent(1000, 1050, android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 0)));

            // 2. 切到通联页但 PTT 开关关闭：依然透传音量调节
            Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            VoiceQsoSettings.setVolumePttEnabled(ctx, false);
            assertFalse("PTT 开关关闭时严禁拦截音量键",
                    act.onKeyDown(android.view.KeyEvent.KEYCODE_VOLUME_DOWN, dnVol));

            // 3. 开启 PTT 且授予麦克风权限：Down 进入 PTT 录音态并消费 repeat，Up 松手收尾释放
            org.robolectric.Shadows.shadowOf(act).grantPermissions("android.permission.RECORD_AUDIO");
            VoiceQsoSettings.setVolumePttEnabled(ctx, true);
            boolean consumedDown = act.onKeyDown(android.view.KeyEvent.KEYCODE_VOLUME_DOWN, dnVol);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            VoiceQsoController vc = panel.voiceControllerForTest();
            if (consumedDown) {
                assertEquals(VoiceQsoController.STATE_RECORDING_PTT, vc.getState());
                // 长按 repeat 事件不得重复触发或抛异常
                act.onKeyDown(android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
                        new android.view.KeyEvent(1000, 1200, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 3));
                assertTrue(act.onKeyUp(android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
                        new android.view.KeyEvent(1000, 1500, android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 0)));
            }
            vc.cancelForHostPauseOrPageLeave();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(300, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(VoiceQsoController.STATE_IDLE, vc.getState());
            assertEquals(9201, MainActivity.REQ_RECORD_AUDIO);
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            ctx.getSharedPreferences("voice_qso", 0).edit().clear().commit();
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound24SettingsVoiceSectionKeyMaskAndNoBackupLeak() throws Exception {
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            SettingsPanel sp = new SettingsPanel(act, new Palette(act));
            assertNotNull(findByText(sp, "AI 语音速记"));
            assertNotNull(findTextContains(sp, "语音录入模式"));
            assertNotNull(findTextContains(sp, "API Key"));
            assertNotNull(findTextContains(sp, "测试连接"));
            assertNotNull(findTextContains(sp, "音量键 PTT"));
            assertNotNull(findTextContains(sp, "自动保存 QSO"));

            VoiceQsoSettings.setApiKey(ctx, "sk-LowerAbCdEf9988Key");
            assertEquals("API Key 大小写敏感必须原样保存", "sk-LowerAbCdEf9988Key", VoiceQsoSettings.apiKey(ctx));
            String masked = VoiceQsoSettings.maskedKeySummary(ctx);
            assertFalse("脱敏摘要不得暴露完整 Key", masked.contains("LowerAbCdEf9988Key"));
            VoiceQsoSettings.setApiKey(ctx, "");

            // Key 存在独立私有 prefs 中，不写入 defaults，Backup 源码不读 voice_qso
            assertEquals("", ctx.getSharedPreferences("defaults", 0).getString("api_key", ""));
            java.io.File bf = new java.io.File("src/com/laowangbenzun/qslcard/Backup.java");
            if (!bf.isFile()) bf = new java.io.File("../src/com/laowangbenzun/qslcard/Backup.java");
            String bsrc = new String(java.nio.file.Files.readAllBytes(bf.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            assertFalse("Backup 不应读取语音私有配置", bsrc.contains("voice_qso"));
        } finally {
            ctx.getSharedPreferences("voice_qso", 0).edit().clear().commit();
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound24AgreementConsent4AndAboutWording() throws Exception {
        assertTrue("Consent.VERSION 应不低于 4", Consent.VERSION >= 4);
        Field f = AgreementActivity.class.getDeclaredField("AGREEMENT");
        f.setAccessible(true);
        String text = (String) f.get(null);
        assertTrue(text.contains("INTERNET") && text.contains("RECORD_AUDIO"));
        assertTrue("协议必须说明 API Key 不随备份导出", text.contains("不随 ZIP 备份"));
        assertTrue(text.contains("最小权限声明") && text.contains("未在系统中声明相机"));
        assertFalse(text.contains("本软件不联网（系统层面未声明网络权限）"));

        ActivityController<AboutActivity> ac = Robolectric.buildActivity(AboutActivity.class).setup();
        View root = ac.get().getWindow().getDecorView();
        assertNotNull(findTextContains(root, "语音速记可选联网"));
        assertNull(findTextContains(root, "本地存储，不联网"));
        ac.pause().stop().destroy();
    }

    // ===================== 第 25 轮：音量键 PTT 未松手自动停止专项回归测试 =====================

    private static void fieldSet(Object target, String name, Object val) throws Exception {
        java.lang.reflect.Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, val);
    }

    private static Object fieldGet(Object target, String name) throws Exception {
        java.lang.reflect.Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private VoiceQsoController buildSyntheticPttController(Activity act, QsoLogPanel panel) throws Exception {
        VoiceQsoSettings.setVolumePttEnabled(ctx, true);
        VoiceQsoSettings.setAutoStopOnSilence(ctx, true); // 故意开启「静音自动停」，验证 PTT 绝不受它干扰
        java.lang.reflect.Constructor<VoiceQsoController> ctor = VoiceQsoController.class
                .getDeclaredConstructor(QsoLogPanel.class, Activity.class, android.widget.LinearLayout.class,
                        android.view.View.class, android.widget.TextView.class);
        ctor.setAccessible(true);
        android.widget.LinearLayout hostCard = new android.widget.LinearLayout(act);
        android.widget.TextView anchor = new android.widget.TextView(act);
        hostCard.addView(anchor);
        android.widget.TextView mic = new android.widget.TextView(act);
        VoiceQsoController vc = ctor.newInstance(panel, act, hostCard, anchor, mic);
        fieldSet(vc, "state", VoiceQsoController.STATE_RECORDING_PTT);
        fieldSet(vc, "activePttKeyCode", android.view.KeyEvent.KEYCODE_VOLUME_DOWN);
        fieldSet(vc, "pttTriggeredByVolume", true);
        fieldSet(vc, "startTimeMs", android.os.SystemClock.elapsedRealtime());
        return vc;
    }

    @Test
    public void testRound25VoiceAudioRecorderSupportsSeparateMaxDurationAndSilenceFlag() throws Exception {
        VoiceAudioRecorder rTap = new VoiceAudioRecorder(true, VoiceAudioRecorder.MAX_DURATION_MS);
        VoiceAudioRecorder rPtt = new VoiceAudioRecorder(false, VoiceAudioRecorder.PTT_MAX_DURATION_MS);
        assertEquals(Boolean.TRUE, fieldGet(rTap, "autoStopSilence"));
        assertEquals(Boolean.FALSE, fieldGet(rPtt, "autoStopSilence"));
        assertEquals(15000L, ((Long) fieldGet(rTap, "maxDurationMs")).longValue());
        assertEquals(60000L, ((Long) fieldGet(rPtt, "maxDurationMs")).longValue());
        assertEquals(60000L, VoiceAudioRecorder.PTT_MAX_DURATION_MS);

        java.io.File vcSrc = new java.io.File("src/com/laowangbenzun/qslcard/VoiceQsoController.java");
        if (!vcSrc.isFile()) vcSrc = new java.io.File("../src/com/laowangbenzun/qslcard/VoiceQsoController.java");
        assertTrue(vcSrc.isFile());
        String code = new String(java.nio.file.Files.readAllBytes(vcSrc.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("PTT 构造 VoiceAudioRecorder 必须显式禁用静音自动停",
                code.contains("new VoiceAudioRecorder(!ptt && VoiceQsoSettings.autoStopOnSilence(activity)"));
        assertTrue("控制器 onAutoStop 必须对 PTT 非 reachedMax 直接忽略",
                code.contains("if (reachedMax) finishRecording(true);"));
    }

    @Test
    public void testRound25PttSystemSpeechListenerIgnoresEndpointAndAccumulatesSegments() throws Exception {
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            VoiceQsoController vc = buildSyntheticPttController(act, panel);

            java.lang.reflect.Method mBuildListener = VoiceQsoController.class.getDeclaredMethod(
                    "buildSystemRecognitionListener", int.class);
            mBuildListener.setAccessible(true);
            int myGen = (Integer) fieldGet(vc, "generation");
            android.speech.RecognitionListener listener = (android.speech.RecognitionListener) mBuildListener.invoke(vc, myGen);

            listener.onEndOfSpeech();
            assertEquals("系统端点判停 onEndOfSpeech 不得结束 PTT", VoiceQsoController.STATE_RECORDING_PTT, vc.getState());

            android.os.Bundle r1 = new android.os.Bundle();
            java.util.ArrayList<String> l1 = new java.util.ArrayList<String>();
            l1.add("BG4DXC");
            r1.putStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION, l1);
            listener.onResults(r1);
            assertEquals("第一段结算后手指未松必须继续 PTT", VoiceQsoController.STATE_RECORDING_PTT, vc.getState());
            assertTrue(((StringBuilder) fieldGet(vc, "pttTranscriptBuf")).toString().contains("BG4DXC"));

            listener.onError(android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
            assertEquals("空段静音超时 ERROR_SPEECH_TIMEOUT 不得退出 PTT", VoiceQsoController.STATE_RECORDING_PTT, vc.getState());

            android.os.Bundle r2 = new android.os.Bundle();
            java.util.ArrayList<String> l2 = new java.util.ArrayList<String>();
            l2.add("十四点二七零 五九");
            r2.putStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION, l2);
            listener.onResults(r2);
            String combined = ((StringBuilder) fieldGet(vc, "pttTranscriptBuf")).toString();
            assertTrue("多段文字必须完整拼接: " + combined, combined.contains("BG4DXC") && combined.contains("十四点二七零"));

            // 松手前还排着 200ms 的分段续听任务，验证松手能取消待执行重启并立即汇总解析
            vc.finishRecording(true);
            assertFalse("松手后必须结束 PTT 录音态", vc.isPttSessionActive());
            assertEquals("松手后才进入解析处理流程", VoiceQsoController.STATE_PROCESSING, vc.getState());

            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1800, java.util.concurrent.TimeUnit.MILLISECONDS);
            vc.cancelForHostPauseOrPageLeave();
            vc.release();
        } finally {
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound25PttPressCycleLockSwallowsRepeatsUntilRealRelease() throws Exception {
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            VoiceQsoController vc = buildSyntheticPttController(act, panel);

            assertTrue(vc.handleVolumeKeyEvent(true, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 1));
            assertTrue(vc.handleVolumeKeyEvent(true, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 12));
            assertTrue("PTT 期间另一颗音量键也须吞掉防音量面板弹出",
                    vc.handleVolumeKeyEvent(true, android.view.KeyEvent.KEYCODE_VOLUME_UP, 0));
            assertEquals(VoiceQsoController.STATE_RECORDING_PTT, vc.getState());
            assertTrue("非启动键松手不得结束 PTT，但仍吞掉事件防漏给系统",
                    vc.handleVolumeKeyEvent(false, android.view.KeyEvent.KEYCODE_VOLUME_UP, 0));
            assertEquals(VoiceQsoController.STATE_RECORDING_PTT, vc.getState());

            fieldSet(vc, "state", VoiceQsoController.STATE_IDLE);
            fieldSet(vc, "pttOwnedPressCycle", true);
            assertTrue("PTT 提前结束但手未松时 repeat 必须拦截防音量面板弹出",
                    vc.handleVolumeKeyEvent(true, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 2));
            assertTrue(vc.handleVolumeKeyEvent(true, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 8));
            assertEquals("未松手期间严禁自动重新开录", VoiceQsoController.STATE_IDLE, vc.getState());

            assertTrue(vc.handleVolumeKeyEvent(false, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 0));
            assertEquals(Boolean.FALSE, fieldGet(vc, "pttOwnedPressCycle"));
            assertFalse("解除按压锁后普通长按连发可正常交给系统调音量",
                    vc.handleVolumeKeyEvent(true, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 3));

            vc.release();
        } finally {
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound25PttWindowFocusLossAndPermissionPendingSafety() throws Exception {
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            VoiceQsoController vc = buildSyntheticPttController(act, panel);
            fieldSet(vc, "pttOwnedPressCycle", true);

            vc.handleWindowFocusLost();
            assertFalse(vc.isPttSessionActive());
            assertEquals(Boolean.FALSE, fieldGet(vc, "pttOwnedPressCycle"));

            fieldSet(vc, "pendingStartAfterPermission", true);
            fieldSet(vc, "pendingStartWasPtt", true);
            fieldSet(vc, "state", VoiceQsoController.STATE_IDLE);
            vc.onPermissionResult(true);
            assertFalse("权限申请流程结束后严禁在手指可能已松开时自动开启 PTT", vc.isPttSessionActive());
            vc.release();
        } finally {
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound25DispatchKeyEventRoutesPttAndKeepsOtherPagesVolumeNormal() throws Exception {
        VoiceQsoSettings.setVolumePttEnabled(ctx, true);
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();

            android.view.KeyEvent dn = new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN,
                    android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 0);
            assertFalse("非通联页 dispatchKeyEvent 严禁拦截音量键", act.dispatchKeyEvent(dn));

            java.lang.reflect.Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            org.robolectric.Shadows.shadowOf(act).grantPermissions("android.permission.RECORD_AUDIO");
            VoiceQsoSettings.setVolumePttEnabled(ctx, true);

            boolean handledDown = act.dispatchKeyEvent(dn);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            VoiceQsoController vc = panel.voiceControllerForTest();
            assertNotNull(vc);
            if (handledDown && vc.getState() == VoiceQsoController.STATE_RECORDING_PTT) {
                assertTrue(act.dispatchKeyEvent(new android.view.KeyEvent(0, 300, android.view.KeyEvent.ACTION_DOWN,
                        android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 4)));
                assertEquals(VoiceQsoController.STATE_RECORDING_PTT, vc.getState());
                assertTrue(act.dispatchKeyEvent(new android.view.KeyEvent(0, 600, android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_VOLUME_DOWN, 0)));
                assertFalse(vc.isPttSessionActive());
            } else {
                vc.cancelForHostPauseOrPageLeave();
            }
            vc.cancelForHostPauseOrPageLeave();
        } finally {
            if (mc != null) mc.pause().stop().destroy();
        }
    }


    @Test
    public void testRound26NearOwnCallsignMatcherAccuracy() throws Exception {
        assertTrue("BH6TJU 听错一字母成 BH6TGU 必须判为近形本台", VoiceQsoParser.isNearOwnCallsign("BH6TGU", "BH6TJU"));
        assertTrue(VoiceQsoParser.isNearOwnCallsign("bh6tgu", "BH6TJU"));
        assertTrue(VoiceQsoParser.isNearOwnCallsign("BH6TGU/P", "BH6TJU"));
        assertTrue("精确等于本方也视为本台", VoiceQsoParser.isNearOwnCallsign("BH6TJU", "BH6TJU"));
        assertFalse("前缀不同不能判为本台", VoiceQsoParser.isNearOwnCallsign("BG6TGU", "BH6TJU"));
        assertFalse("数字区号不同不能判为本台", VoiceQsoParser.isNearOwnCallsign("BH7TGU", "BH6TJU"));
        assertFalse("普通外地呼号不能误伤", VoiceQsoParser.isNearOwnCallsign("BG4DXC", "BH6TJU"));
        assertFalse("本方未填写时不做任何近形拦截", VoiceQsoParser.isNearOwnCallsign("BH6TGU", ""));
    }

    @Test
    public void testRound26AiSanitizeDemotesNearOwnAndCleansQthAndGear() throws Exception {
        VoiceQsoParser.Hints hints = new VoiceQsoParser.Hints();
        hints.ownCallsign = "BH6TJU";
        String json = "{\"call\":\"BH6TGU\",\"altCalls\":[\"BH6TGU/P\"],\"qth\":\"tenkou uniform\",\"comment\":\"全是用K6\"}";
        VoiceQsoResult r = AiVoiceEngine.parseAndSanitizeContent(json, hints, "c qcqcq this is b h6 tgu 全是用K6 你的信号是五九");
        assertEquals("本方近形错版绝不能自动填入对方呼号主框", "", r.call);
        assertTrue("近形原串应保留在备选供用户核对", r.altCalls.contains("BH6TGU"));
        int bodyCnt = 0;
        for (String a : r.altCalls) if (a.startsWith("BH6TGU")) bodyCnt++;
        assertEquals("同一主体 BH6TGU 与 BH6TGU/P 不应重复占备选坑位", 1, bodyCnt);
        assertEquals("字母解释法乱码 QTH 必须被清空", "", r.qth);
        assertEquals("谐音设备应纠正为标准泉盛 UV-K6 并写入专属设备字段 rig", "泉盛 UV-K6", r.rig);
        assertEquals("设备型号不再混进备注 comment", "", r.comment);
        assertTrue(r.note.contains("相近"));

        // 若另有真实合法对方候选，应正常提取对方，同时近形本台仍可在备选点选
        String json2 = "{\"call\":\"BH6TGU\",\"altCalls\":[\"BG4DXC\"],\"qth\":\"武汉\",\"comment\":\"\"}";
        VoiceQsoResult r2 = AiVoiceEngine.parseAndSanitizeContent(json2, hints, "BH6TGU 全是用K6");
        assertEquals("BG4DXC", r2.call);
        assertTrue(r2.altCalls.contains("BH6TGU"));
        assertEquals("武汉", r2.qth);
        assertEquals("泉盛 UV-K6", r2.rig);
    }

    @Test
    public void testRound26DynamicPromptInjectsOwnAndGearLexiconWithoutHardcodedCall() throws Exception {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BA7XYZ";
        String p1 = AiVoiceEngine.buildSystemPrompt(h);
        assertTrue(p1.contains("BA7XYZ"));
        assertTrue(p1.contains("泉盛 UV-K6"));
        assertTrue(p1.contains("全是用K6"));
        assertTrue(p1.contains("宝锋 UV-5R"));
        assertTrue(p1.contains("UV-K6"));
        assertFalse("动态 Prompt 不得残留写死个人呼号 BH6TJU", p1.contains("BH6TJU"));
        assertFalse(p1.contains("BH6TGU"));

        h.ownCallsign = "BG4DXC";
        String p2 = AiVoiceEngine.buildSystemPrompt(h);
        assertTrue(p2.contains("BG4DXC"));
        assertFalse("换本方呼号后旧呼号必须从 Prompt 消失", p2.contains("BA7XYZ"));
    }

    @Test
    public void testRound26RadioGearLexiconAndLocalParserCorrectsHomophones() throws Exception {
        String norm = RadioGearLexicon.normalizeText("我用的是全是用K6，另一台是宝风UV5R和ft70dr");
        assertTrue(norm, norm.contains("泉盛 UV-K6"));
        assertTrue(norm, norm.contains("宝锋 UV-5R"));
        assertTrue(norm, norm.contains("FT-70DR"));
        assertTrue(RadioGearLexicon.normalizeText("泉盛UV-K6").contains("泉盛 UV-K6"));

        assertTrue(RadioGearLexicon.isExactGearToken("UVK6"));
        assertFalse(RadioGearLexicon.isExactGearToken("FT5ZM"));
        assertFalse("设备型号不得当作呼号", VoiceQsoParser.isPlausibleCallsign("UVK6"));
        assertTrue("稀有 DXCC 呼号 FT5ZM 不能被型号词库误伤", VoiceQsoParser.isPlausibleCallsign("FT5ZM"));
        assertTrue(VoiceQsoParser.isPlausibleCallsign("G4XYZ"));

        VoiceQsoResult lr = VoiceQsoParser.parse("全是用K6，信号五九", new VoiceQsoParser.Hints());
        assertEquals("本地离线解析也应把全是用K6纠正进设备名称 rig", "泉盛 UV-K6", lr.rig);
        assertEquals("K6 等型号残片不能被本地解析当对方呼号", "", lr.call);
    }

    @Test
    public void testRound26ApplyVoiceResultFoldedBadgeAndOwnCallsignBinding() throws Exception {
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            java.lang.reflect.Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");

            VoiceQsoResult r = new VoiceQsoResult();
            r.source = "AI";
            r.qth = "武汉";
            r.comment = "泉盛 UV-K6";
            java.util.List<String> ch = panel.applyVoiceResult(r);
            assertTrue(ch.contains("QTH") && ch.contains("备注"));

            TextView advToggle = (TextView) field(panel, "advToggleBtn");
            View advBox = (View) field(panel, "advBox");
            assertEquals("折叠区被写入时收起态应显示蓝点提示", "详细 •", advToggle.getText().toString());
            assertEquals("不应擅自替用户展开折叠面板", View.GONE, advBox.getVisibility());

            advToggle.performClick();
            assertEquals(View.VISIBLE, advBox.getVisibility());
            assertEquals("展开后提示文案应恢复常规", "收起 ▴", advToggle.getText().toString());
            assertEquals("武汉", ((EditText) field(panel, "etQth")).getText().toString());
            assertEquals("泉盛 UV-K6", ((EditText) field(panel, "etComment")).getText().toString());

            // 面板本方呼号框留空时回退 Defaults.stationCallsign，且提示词随之变化
            Defaults.setStationCallsign(act, "BH6TJU");
            ((EditText) field(panel, "etMyCallsign")).setText("");
            assertEquals("BH6TJU", panel.voiceOwnCallsign());
            Defaults.setStationCallsign(act, "BG5TEST");
            assertEquals("BG5TEST", panel.voiceOwnCallsign());
            Defaults.setStationCallsign(act, "");
        } finally {
            Defaults.setStationCallsign(ctx, "");
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    // ==================== Round 27：提示词展示与语音识别记录 ====================

    @Test
    public void testRound27VoiceHistoryStoreCrudCapAtomicAndNoAudioFiles() throws Exception {
        VoiceHistoryStore.clear(ctx);
        assertEquals(0, VoiceHistoryStore.count(ctx));
        assertTrue(VoiceHistoryStore.list(ctx).isEmpty());

        VoiceQsoResult r = new VoiceQsoResult();
        r.call = "BG4DXC";
        r.band = "20m";
        r.freq = "14.270";
        r.mode = "SSB";
        r.qth = "上海";
        r.source = "AI";
        r.asrTranscript = "CQ CQ BG4DXC 上海";
        r.llmRawOutput = "{\"call\":\"BG4DXC\"}";
        r.systemPromptUsed = "PROMPT-TOKEN-001";
        r.note = "AI 语义纠错完成";

        VoiceHistoryStore.Item it1 = new VoiceHistoryStore.Item();
        it1.timeMs = System.currentTimeMillis();
        it1.costMs = 842L;
        it1.entryMode = "音量键 PTT";
        it1.channel = "AI 原声直传 · AI已纠错";
        it1.status = "AI_OK";
        it1.asrText = r.asrTranscript;
        it1.llmRaw = r.llmRawOutput;
        it1.systemPrompt = r.systemPromptUsed;
        it1.resultJson = r.toJson();
        it1.resultSummary = "BG4DXC · 20m 14.270 · SSB · QTH 上海";
        it1.note = r.note;
        it1.errorMsg = "";
        VoiceHistoryStore.add(ctx, it1);

        VoiceHistoryStore.Item it2 = new VoiceHistoryStore.Item();
        it2.timeMs = System.currentTimeMillis() + 10L;
        it2.entryMode = "点按语音";
        it2.channel = "纯本地离线";
        it2.status = "LOCAL_OK";
        it2.asrText = "第二条本地识别";
        it2.resultSummary = "BH9ABC";
        VoiceHistoryStore.add(ctx, it2);

        List<VoiceHistoryStore.Item> two = VoiceHistoryStore.list(ctx);
        assertEquals(2, two.size());
        assertEquals("最新记录应排在最前", "第二条本地识别", two.get(0).asrText);
        assertEquals("CQ CQ BG4DXC 上海", two.get(1).asrText);
        assertEquals(842L, two.get(1).costMs);
        assertEquals("PROMPT-TOKEN-001", two.get(1).systemPrompt);
        assertEquals("BG4DXC", VoiceQsoResult.fromJson(two.get(1).resultJson).call);

        // 容量上限：再塞 110 条，最多保留最新 100 条
        for (int i = 0; i < 110; i++) {
            VoiceHistoryStore.Item x = new VoiceHistoryStore.Item();
            x.timeMs = System.currentTimeMillis() + 100L + i;
            x.status = "LOCAL_OK";
            x.asrText = "bulk-call-" + i;
            x.resultSummary = "summary-" + i;
            VoiceHistoryStore.add(ctx, x);
        }
        assertEquals(100, VoiceHistoryStore.MAX_ITEMS);
        assertEquals(100, VoiceHistoryStore.count(ctx));
        List<VoiceHistoryStore.Item> capped = VoiceHistoryStore.list(ctx);
        assertEquals(100, capped.size());
        assertEquals("bulk-call-109", capped.get(0).asrText);
        assertEquals("bulk-call-10", capped.get(99).asrText);

        // 确认持久化文件确实在私有目录落盘，且目录内绝不产生任何音频文件
        java.io.File storeFile = new java.io.File(ctx.getFilesDir(), "voice_history_v1.json");
        assertTrue("语音历史 JSON 必须持久化在应用私有目录", storeFile.isFile() && storeFile.length() > 0);
        String diskText = new String(java.nio.file.Files.readAllBytes(storeFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(diskText.contains("bulk-call-109"));
        assertFalse("历史 JSON 绝不能包含 WAV 音频 base64 或大段二进制块", diskText.contains("base64") || diskText.contains("UklGR"));
        assertNoAudioFilesRecursive(ctx.getFilesDir());

        VoiceHistoryStore.clear(ctx);
        assertEquals(0, VoiceHistoryStore.count(ctx));
    }

    private static void assertNoAudioFilesRecursive(java.io.File dir) {
        java.io.File[] files = dir.listFiles();
        if (files == null) return;
        for (java.io.File f : files) {
            if (f.isDirectory()) assertNoAudioFilesRecursive(f);
            else {
                String n = f.getName().toLowerCase(java.util.Locale.US);
                assertFalse("语音历史绝不能把录音音频写入磁盘: " + n,
                        n.endsWith(".wav") || n.endsWith(".pcm") || n.endsWith(".m4a") || n.endsWith(".amr") || n.endsWith(".opus"));
            }
        }
    }

    @Test
    public void testRound27VoiceResultJsonRoundTripAndInvalidSafety() throws Exception {
        VoiceQsoResult r = new VoiceQsoResult();
        r.call = "BG4DXC";
        r.altCalls.add("BG4DXC/P");
        r.altCalls.add("BH6TGU");
        r.band = "20m";
        r.freq = "14.270";
        r.mode = "SSB";
        r.rstSent = "59";
        r.rstRcvd = "58";
        r.grid = "OM89";
        r.qth = "上海";
        r.comment = "泉盛 UV-K6";
        r.source = "AI";
        r.rawText = "原始识别文字";
        r.note = "备注说明";
        r.asrTranscript = "听写原文";
        r.llmRawOutput = "{\"call\":\"BG4DXC\"}";
        r.systemPromptUsed = "SystemPrompt 本方 BA1ABC";

        VoiceQsoResult r2 = VoiceQsoResult.fromJson(r.toJson());
        assertNotNull(r2);
        assertEquals(r.call, r2.call);
        assertEquals(r.altCalls, r2.altCalls);
        assertEquals(r.band, r2.band);
        assertEquals(r.freq, r2.freq);
        assertEquals(r.mode, r2.mode);
        assertEquals(r.rstSent, r2.rstSent);
        assertEquals(r.rstRcvd, r2.rstRcvd);
        assertEquals(r.grid, r2.grid);
        assertEquals(r.qth, r2.qth);
        assertEquals(r.comment, r2.comment);
        assertEquals(r.source, r2.source);
        assertEquals(r.rawText, r2.rawText);
        assertEquals(r.note, r2.note);
        assertEquals(r.asrTranscript, r2.asrTranscript);
        assertEquals(r.llmRawOutput, r2.llmRawOutput);
        assertEquals(r.systemPromptUsed, r2.systemPromptUsed);

        VoiceQsoResult c = r.copy();
        assertEquals(r.asrTranscript, c.asrTranscript);
        assertEquals(r.llmRawOutput, c.llmRawOutput);
        assertEquals(r.systemPromptUsed, c.systemPromptUsed);

        assertNull(VoiceQsoResult.fromJson(null));
        assertNull(VoiceQsoResult.fromJson(""));
        assertNull(VoiceQsoResult.fromJson("not a json {{{"));
    }

    @Test
    public void testRound27ControllerDeliverResultAndErrorPersistHistory() throws Exception {
        VoiceHistoryStore.clear(ctx);
        VoiceQsoSettings.setAutoSaveQso(ctx, false);
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            java.lang.reflect.Method sel = MainActivity.class.getDeclaredMethod("selectPage", int.class, boolean.class);
            sel.setAccessible(true);
            sel.invoke(act, MainActivity.PAGE_LOG, false);
            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            VoiceQsoController vc = panel.voiceControllerForTest();
            assertNotNull(vc);

            int gen = ((Integer) fieldGet(vc, "generation")).intValue();
            java.lang.reflect.Method md = VoiceQsoController.class.getDeclaredMethod("deliverResult", VoiceQsoResult.class, int.class);
            md.setAccessible(true);

            VoiceQsoResult r1 = new VoiceQsoResult();
            r1.call = "BG4DXC";
            r1.band = "20m";
            r1.freq = "14.270";
            r1.mode = "SSB";
            r1.rstSent = "59";
            r1.rstRcvd = "59";
            r1.qth = "上海";
            r1.source = "AI";
            r1.rawText = "CQ CQ BG4DXC";
            r1.asrTranscript = "CQ CQ BG4DXC";
            r1.llmRawOutput = "{\"call\":\"BG4DXC\",\"qth\":\"上海\"}";
            r1.systemPromptUsed = "当次动态 System Prompt 含本方 BA4XYZ";
            md.invoke(vc, r1, gen);

            List<VoiceHistoryStore.Item> l1 = VoiceHistoryStore.list(ctx);
            assertEquals(1, l1.size());
            VoiceHistoryStore.Item rec1 = l1.get(0);
            assertEquals("AI_OK", rec1.status);
            assertEquals("CQ CQ BG4DXC", rec1.asrText);
            assertTrue(rec1.llmRaw.contains("BG4DXC"));
            assertEquals("当次动态 System Prompt 含本方 BA4XYZ", rec1.systemPrompt);
            assertTrue(rec1.resultSummary.contains("BG4DXC") && rec1.resultSummary.contains("上海"));
            assertEquals("BG4DXC", VoiceQsoResult.fromJson(rec1.resultJson).call);
            assertNotNull(rec1.entryMode);
            assertTrue(rec1.channel.length() > 0);

            // CLEAR 口令分支也应记录
            VoiceQsoResult r2 = new VoiceQsoResult();
            r2.clearCommand = true;
            r2.rawText = "清空重录";
            r2.asrTranscript = "清空重录";
            md.invoke(vc, r2, gen);
            List<VoiceHistoryStore.Item> l2 = VoiceHistoryStore.list(ctx);
            assertEquals(2, l2.size());
            assertEquals("CLEAR", l2.get(0).status);

            // 失败分支也应记录错误信息
            java.lang.reflect.Method me = VoiceQsoController.class.getDeclaredMethod("showInlineError", String.class, String.class);
            me.setAccessible(true);
            me.invoke(vc, "语音识别失败", "模拟网络超时错误码 ETIMEDOUT");
            List<VoiceHistoryStore.Item> l3 = VoiceHistoryStore.list(ctx);
            assertEquals(3, l3.size());
            assertEquals("ERROR", l3.get(0).status);
            assertTrue(l3.get(0).errorMsg.contains("模拟网络超时错误码 ETIMEDOUT"));

            vc.cancelForHostPauseOrPageLeave();
            vc.release();
        } finally {
            VoiceHistoryStore.clear(ctx);
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound27SettingsPromptPreviewFollowsOwnCallsignAndDialogOpens() throws Exception {
        String oldOwn = Defaults.stationCallsign(ctx);
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            SettingsPanel sp = (SettingsPanel) field(act, "panel");
            assertNotNull(sp);

            Defaults.setStationCallsign(act, "BA4TEST");
            String p1 = sp.buildVoicePromptForPreview();
            assertTrue("预览提示词必须包含当前设置的本方呼号 BA4TEST", p1.contains("BA4TEST"));
            assertTrue(p1.contains("泉盛 UV-K6"));

            Defaults.setStationCallsign(act, "BH7NEWC");
            String p2 = sp.buildVoicePromptForPreview();
            assertTrue(p2.contains("BH7NEWC"));
            assertFalse("切换本方呼号后预览 Prompt 不得残留旧呼号", p2.contains("BA4TEST"));

            sp.showVoicePromptDialog();
            AlertDialog dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dlg);
            assertTrue(dlg.isShowing());
            assertTrue(String.valueOf(org.robolectric.Shadows.shadowOf(dlg).getTitle()).contains("Prompt"));
            dlg.dismiss();

            // Manifest 必须已注册 VoiceHistoryActivity 且不新增权限
            java.io.File mf = new java.io.File("AndroidManifest.xml");
            if (!mf.isFile()) mf = new java.io.File("../AndroidManifest.xml");
            String xml = new String(java.nio.file.Files.readAllBytes(mf.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(xml.contains("android:name=\".VoiceHistoryActivity\""));
            assertFalse("VoiceHistoryActivity 必须为非导出", xml.contains("android:name=\".VoiceHistoryActivity\"\n            android:exported=\"true\""));
        } finally {
            Defaults.setStationCallsign(ctx, oldOwn);
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound27HistoryActivityRendersExpandsAndShowsPromptDialog() throws Exception {
        VoiceHistoryStore.clear(ctx);
        ActivityController<VoiceHistoryActivity> hc = null;
        try {
            VoiceQsoResult r = new VoiceQsoResult();
            r.call = "BG4DXC";
            r.band = "70cm";
            r.freq = "438.900";
            r.mode = "FM";
            r.qth = "武汉";
            r.comment = "泉盛 UV-K6";
            r.source = "AI";
            r.asrTranscript = "原始语音听写内容 XYZ";
            r.llmRawOutput = "{\"call\":\"BG4DXC\"}";
            r.systemPromptUsed = "当次特殊标记 Prompt TOKEN-8821";

            VoiceHistoryStore.Item it = new VoiceHistoryStore.Item();
            it.timeMs = System.currentTimeMillis();
            it.entryMode = "点按语音";
            it.channel = "AI 原声直传 · AI已纠错";
            it.status = "AI_OK";
            it.asrText = r.asrTranscript;
            it.llmRaw = r.llmRawOutput;
            it.systemPrompt = r.systemPromptUsed;
            it.resultJson = r.toJson();
            it.resultSummary = "BG4DXC · 70cm 438.900";
            VoiceHistoryStore.add(ctx, it);

            hc = Robolectric.buildActivity(VoiceHistoryActivity.class).setup();
            View decor = hc.get().getWindow().getDecorView();
            assertNotNull("记录卡片摘要必须渲染在页面上", findTextContains(decor, "BG4DXC"));
            assertNotNull("展开详情按钮必须存在", findByText(decor, "展开完整对比与操作 ▾"));

            View detailBtn = findByText(decor, "展开完整对比与操作 ▾");
            detailBtn.performClick();
            decor = hc.get().getWindow().getDecorView();
            assertNotNull("展开后必须有一键填入表单按钮", findByText(decor, "一键填入通联表单"));
            assertNotNull("展开后必须有复制诊断记录按钮", findByText(decor, "复制诊断记录"));
            View promptBtn = findByText(decor, "当次提示词");
            assertNotNull("展开后必须能看到「当次提示词」按钮", promptBtn);
            promptBtn.performClick();
            AlertDialog dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dlg);
            assertTrue(dlg.isShowing());
            View dlgDecor = dlg.getWindow().getDecorView();
            assertNotNull("弹出的提示词必须是当次保存的 Prompt",
                    findTextContains(dlgDecor, "TOKEN-8821"));
            dlg.dismiss();

            // 诊断文本包含三段排查信息
            String diag = it.buildDiagnosticText();
            assertTrue(diag.contains("听写") && diag.contains("AI 纠错原始输出") && diag.contains("System Prompt") && diag.contains("结构化结果 JSON"));
            assertTrue(diag.contains("TOKEN-8821") && diag.contains("原始语音听写内容 XYZ"));
        } finally {
            VoiceHistoryStore.clear(ctx);
            if (hc != null) hc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound27FillFromHistoryReplaysFormWithoutSavingOrDuplicatingHistory() throws Exception {
        VoiceHistoryStore.clear(ctx);
        VoiceQsoSettings.setAutoSaveQso(ctx, false);
        ActivityController<MainActivity> mc = null;
        try {
            VoiceHistoryStore.Item seed = new VoiceHistoryStore.Item();
            seed.timeMs = System.currentTimeMillis();
            seed.status = "AI_OK";
            seed.asrText = "预先存在的一条历史";
            seed.resultSummary = "BG7XYZ";
            VoiceHistoryStore.add(ctx, seed);
            int histBefore = VoiceHistoryStore.count(ctx);
            android.database.Cursor cb1 = db.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM card_qsos", null);
            cb1.moveToFirst();
            int qsosBefore = cb1.getInt(0);
            cb1.close();
            android.database.Cursor cb2 = db.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM cards", null);
            cb2.moveToFirst();
            int cardsBefore = cb2.getInt(0);
            cb2.close();

            VoiceQsoResult r = new VoiceQsoResult();
            r.call = "BG7XYZ";
            r.band = "70cm";
            r.freq = "438.900";
            r.mode = "FM";
            r.rstSent = "59";
            r.rstRcvd = "59";
            r.qth = "武汉";
            r.comment = "泉盛 UV-K6";
            r.source = "AI";
            r.asrTranscript = "原始听写文本";

            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            Intent it = new Intent(act, MainActivity.class);
            it.putExtra("from_voice_history", true);
            it.putExtra("voice_result_json", r.toJson());
            act.handleVoiceHistoryFillIntent(it);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            QsoLogPanel panel = (QsoLogPanel) field(act, "logPanel");
            assertEquals("BG7XYZ", ((EditText) field(panel, "etCall")).getText().toString());
            assertEquals("70cm", fieldGet(panel, "curBand"));
            assertTrue(((TextView) field(panel, "bandChip")).getText().toString().contains("70cm"));
            assertEquals("438.900", ((EditText) field(panel, "etFreq")).getText().toString());
            assertEquals("武汉", ((EditText) field(panel, "etQth")).getText().toString());
            assertEquals("泉盛 UV-K6", ((EditText) field(panel, "etComment")).getText().toString());

            VoiceQsoController vc = panel.voiceControllerForTest();
            assertNotNull(vc);
            TextView stTitle = (TextView) field(vc, "statusTitle");
            assertTrue("回填后状态卡应显示历史回填标识: " + stTitle.getText(),
                    stTitle.getText().toString().contains("已从识别记录回填"));

            // 绝不能自动写 QSO 库，也绝不能重复写语音历史
            android.database.Cursor c1 = db.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM card_qsos", null);
            c1.moveToFirst();
            int qsosAfter = c1.getInt(0);
            c1.close();
            android.database.Cursor c2 = db.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM cards", null);
            c2.moveToFirst();
            int cardsAfter = c2.getInt(0);
            c2.close();
            assertEquals("历史回填绝不能自动保存 QSO", qsosBefore, qsosAfter);
            assertEquals(cardsBefore, cardsAfter);
            assertEquals("历史回填绝不能重复新增识别历史记录", histBefore, VoiceHistoryStore.count(ctx));

            vc.cancelForHostPauseOrPageLeave();
        } finally {
            VoiceHistoryStore.clear(ctx);
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    @Test
    public void testRound27PrivacyAgreementNoteAppendedAndConsentUnchanged() throws Exception {
        assertTrue("Consent.VERSION 应不低于 4", Consent.VERSION >= 4);
        java.io.File ag = new java.io.File("src/com/laowangbenzun/qslcard/AgreementActivity.java");
        if (!ag.isFile()) ag = new java.io.File("../src/com/laowangbenzun/qslcard/AgreementActivity.java");
        String src = new String(java.nio.file.Files.readAllBytes(ag.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("协议第 3 条须说明本机保存文字记录", src.contains("最近最多 100 条语音识别的文字听写原文"));
        assertTrue("协议第 3 条须明确不保存原始音频", src.contains("不保存原始音频文件"));
        assertTrue(src.contains("可随时在「设置 → AI 语音速记 → 语音识别记录」中查看、清空"));
        java.io.File mf = new java.io.File("AndroidManifest.xml");
        if (!mf.isFile()) mf = new java.io.File("../AndroidManifest.xml");
        String xml = new String(java.nio.file.Files.readAllBytes(mf.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertFalse("不得新增任何存储权限声明",
                xml.contains("android.permission.WRITE_EXTERNAL_STORAGE") || xml.contains("android.permission.READ_EXTERNAL_STORAGE"));
    }


    // ==================== Round 28：三档思考强度与思考过程记录 ====================

    private static final String MOCK_AI_JSON = "{\\\"call\\\":\\\"BG4DXC\\\",\\\"band\\\":\\\"20m\\\",\\\"freq\\\":\\\"14.270\\\",\\\"mode\\\":\\\"SSB\\\"}";

    @Test
    public void testRound28ThinkingEffortSettingNormalizeAndPersistence() throws Exception {
        String eff0 = VoiceQsoSettings.thinkingEffort(ctx);
        try {
            assertEquals("none", VoiceQsoSettings.THINKING_NONE);
            assertEquals("low", VoiceQsoSettings.THINKING_LOW);
            assertEquals("high", VoiceQsoSettings.THINKING_HIGH);
            assertEquals("none", VoiceQsoSettings.normalizeThinkingEffort(null));
            assertEquals("none", VoiceQsoSettings.normalizeThinkingEffort(""));
            assertEquals("none", VoiceQsoSettings.normalizeThinkingEffort("turbo"));
            assertEquals("low", VoiceQsoSettings.normalizeThinkingEffort(" LOW "));
            assertEquals("high", VoiceQsoSettings.normalizeThinkingEffort("High"));

            VoiceQsoSettings.setThinkingEffort(ctx, "low");
            assertEquals("low", VoiceQsoSettings.thinkingEffort(ctx));
            assertEquals(1, VoiceQsoSettings.thinkingEffortIndex(ctx));

            VoiceQsoSettings.setThinkingEffort(ctx, "high");
            assertEquals("high", VoiceQsoSettings.thinkingEffort(ctx));
            assertEquals(2, VoiceQsoSettings.thinkingEffortIndex(ctx));

            VoiceQsoSettings.setThinkingEffort(ctx, "not-a-mode");
            assertEquals("none", VoiceQsoSettings.thinkingEffort(ctx));
            assertEquals(0, VoiceQsoSettings.thinkingEffortIndex(ctx));
        } finally {
            VoiceQsoSettings.setThinkingEffort(ctx, eff0);
        }
    }

    @Test
    public void testRound28DeepSeekRequestBodyThinkingEffortAndTokenBudget() throws Exception {
        class CapTransport implements AiVoiceEngine.HttpTransport {
            String lastBody = "";
            int lastReadTimeout = 0;
            String reply = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"role\":\"assistant\",\"content\":\""
                    + MOCK_AI_JSON + "\",\"reasoning_content\":\"思考过程：先排除本台呼号，再提取对方 BG4DXC\"}}]}";
            public String post(String u, String ct, byte[] b, java.util.Map<String, String> h, int c, int r) {
                lastBody = new String(b, java.nio.charset.StandardCharsets.UTF_8);
                lastReadTimeout = r;
                return reply;
            }
        }

        VoiceQsoParser.Hints hints = new VoiceQsoParser.Hints();
        hints.ownCallsign = "BH6TJU";

        // 1. 关闭思考（none）：保持原有秒回参数
        CapTransport tNone = new CapTransport();
        VoiceQsoResult rNone = AiVoiceEngine.parseTextWithAi(tNone, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "CQ BG4DXC 14.270 五九", hints, "none");
        org.json.JSONObject reqNone = new org.json.JSONObject(tNone.lastBody);
        assertEquals("disabled", reqNone.getJSONObject("thinking").getString("type"));
        assertFalse(reqNone.has("reasoning_effort"));
        assertEquals(380, reqNone.getInt("max_tokens"));
        assertEquals(0.1, reqNone.getDouble("temperature"), 0.001);
        assertEquals(20000, tNone.lastReadTimeout);
        assertEquals("BG4DXC", rNone.call);
        assertEquals("none 档位不记录思维链", "", rNone.reasoningContent);

        // 2. 低档思考（low）：reasoning_effort=low + max_tokens=8192 + 超时60s + 保存思维链
        CapTransport tLow = new CapTransport();
        VoiceQsoResult rLow = AiVoiceEngine.parseTextWithAi(tLow, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "CQ BG4DXC 14.270 五九", hints, "low");
        org.json.JSONObject reqLow = new org.json.JSONObject(tLow.lastBody);
        assertEquals("enabled", reqLow.getJSONObject("thinking").getString("type"));
        assertEquals("low", reqLow.getString("reasoning_effort"));
        assertEquals(8192, reqLow.getInt("max_tokens"));
        assertFalse("思考模式不应传 temperature", reqLow.has("temperature"));
        assertEquals("json_object", reqLow.getJSONObject("response_format").getString("type"));
        assertEquals(60000, tLow.lastReadTimeout);
        assertEquals("BG4DXC", rLow.call);
        assertEquals("AI", rLow.source);
        assertTrue(rLow.reasoningContent.contains("排除本台呼号"));
        assertTrue(rLow.llmRawOutput.trim().startsWith("{"));
        org.json.JSONObject rawCheck = new org.json.JSONObject(rLow.llmRawOutput);
        assertEquals("BG4DXC", rawCheck.getString("call"));
        assertFalse(rawCheck.has("reasoning_content"));

        // 3. 高档思考（high）
        CapTransport tHigh = new CapTransport();
        VoiceQsoResult rHigh = AiVoiceEngine.parseTextWithAi(tHigh, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "CQ BG4DXC", hints, "high");
        org.json.JSONObject reqHigh = new org.json.JSONObject(tHigh.lastBody);
        assertEquals("enabled", reqHigh.getJSONObject("thinking").getString("type"));
        assertEquals("high", reqHigh.getString("reasoning_effort"));
        assertEquals(16384, reqHigh.getInt("max_tokens"));
        assertEquals(60000, tHigh.lastReadTimeout);
        assertTrue(rHigh.reasoningContent.length() > 0);

        // 4. 非 DeepSeek 接口：绝不注入 thinking / reasoning_effort，保持 temperature 与 max_tokens
        CapTransport tOther = new CapTransport();
        AiVoiceEngine.parseTextWithAi(tOther, "https://api.example.com/v1", "sk-other",
                "some-model", "CQ BG4DXC", hints, "low");
        org.json.JSONObject reqOther = new org.json.JSONObject(tOther.lastBody);
        assertFalse("第三方接口不得注入 thinking", reqOther.has("thinking"));
        assertFalse("第三方接口不得注入 reasoning_effort", reqOther.has("reasoning_effort"));
        assertEquals(380, reqOther.getInt("max_tokens"));
        assertEquals(0.1, reqOther.getDouble("temperature"), 0.001);
        assertEquals(20000, tOther.lastReadTimeout);

        // 5. 原 6 参重载默认关闭思考
        CapTransport tLegacy = new CapTransport();
        AiVoiceEngine.parseTextWithAi(tLegacy, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "CQ BG4DXC", hints);
        org.json.JSONObject reqLegacy = new org.json.JSONObject(tLegacy.lastBody);
        assertEquals("disabled", reqLegacy.getJSONObject("thinking").getString("type"));
        assertFalse(reqLegacy.has("reasoning_effort"));
    }

    @Test
    public void testRound28LengthTruncationFallbackAndTestConnectionIsolation() throws Exception {
        VoiceQsoSettings.setThinkingEffort(ctx, "high");
        try {
            final String[] captured = new String[1];
            AiVoiceEngine.HttpTransport connTransport = new AiVoiceEngine.HttpTransport() {
                public String post(String u, String ct, byte[] b, java.util.Map<String, String> h, int c, int r) {
                    captured[0] = new String(b, java.nio.charset.StandardCharsets.UTF_8);
                    return "{\"choices\":[{\"message\":{\"content\":\"正常\"}}]}";
                }
            };
            String msg = AiVoiceEngine.testConnection(connTransport, "https://api.deepseek.com", "sk-x", "deepseek-flash");
            assertTrue(msg.contains("连接成功"));
            org.json.JSONObject connReq = new org.json.JSONObject(captured[0]);
            assertEquals("测试连接按钮无论全局选哪档思考都必须关闭思考",
                    "disabled", connReq.getJSONObject("thinking").getString("type"));
            assertFalse(connReq.has("reasoning_effort"));

            // 思考超出 max_tokens 导致 content 为空 + finish_reason=length：本地抢救且写明原因、保留思考链
            AiVoiceEngine.HttpTransport lenTransport = new AiVoiceEngine.HttpTransport() {
                public String post(String u, String ct, byte[] b, java.util.Map<String, String> h, int c, int r) {
                    return "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"role\":\"assistant\",\"content\":\"\",\"reasoning_content\":\"正在分析 6 区呼叫前缀...\"}}]}";
                }
            };
            VoiceQsoParser.Hints hints = new VoiceQsoParser.Hints();
            hints.ownCallsign = "BH6TJU";
            VoiceQsoResult r = AiVoiceEngine.parseTextWithAi(lenTransport, "https://api.deepseek.com", "sk-x",
                    "deepseek-flash", "BG4DXC 20米 SSB 五九", hints, "low");
            assertEquals("LOCAL", r.source);
            assertEquals("BG4DXC", r.call);
            assertTrue("截断原因须明确提示思考超预算: " + r.note, r.note.contains("截断") && r.note.contains("思考"));
            assertTrue("被截断前的半截思维链也要留存供排查", r.reasoningContent.contains("6 区呼叫前缀"));
        } finally {
            VoiceQsoSettings.setThinkingEffort(ctx, "none");
        }
    }

    @Test
    public void testRound28SettingsDialogSwitchesThreeEfforts() throws Exception {
        VoiceQsoSettings.setThinkingEffort(ctx, "none");
        ActivityController<MainActivity> mc = null;
        try {
            mc = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity act = mc.get();
            SettingsPanel sp = (SettingsPanel) field(act, "panel");
            assertNotNull(sp);

            TextView rowVal = (TextView) textViewNew(act);
            sp.showThinkingEffortDialog(rowVal);
            AlertDialog dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dlg);
            assertTrue(dlg.isShowing());
            assertTrue(String.valueOf(org.robolectric.Shadows.shadowOf(dlg).getTitle()).contains("思考"));
            android.widget.ListView lv = dlg.getListView();
            assertNotNull(lv);
            assertEquals(3, lv.getCount());
            assertEquals(0, lv.getCheckedItemPosition());

            // 切到低档思考
            lv.getOnItemClickListener().onItemClick(lv, null, 1, 1L);
            assertEquals("low", VoiceQsoSettings.thinkingEffort(ctx));
            assertFalse("点选后弹窗应关闭", dlg.isShowing());
            assertTrue(rowVal.getText().toString().contains("低档思考"));

            // 切到高档思考
            sp.showThinkingEffortDialog(rowVal);
            dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            lv = dlg.getListView();
            assertEquals(2 - 1, lv.getCheckedItemPosition());
            lv.getOnItemClickListener().onItemClick(lv, null, 2, 2L);
            assertEquals("high", VoiceQsoSettings.thinkingEffort(ctx));
            assertTrue(rowVal.getText().toString().contains("高档思考"));

            // 切回关闭思考
            sp.showThinkingEffortDialog(rowVal);
            dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            lv = dlg.getListView();
            assertEquals(2, lv.getCheckedItemPosition());
            lv.getOnItemClickListener().onItemClick(lv, null, 0, 0L);
            assertEquals("none", VoiceQsoSettings.thinkingEffort(ctx));
            assertTrue(rowVal.getText().toString().contains("关闭思考"));
        } finally {
            VoiceQsoSettings.setThinkingEffort(ctx, "none");
            if (mc != null) mc.pause().stop().destroy();
        }
    }

    private static Object textViewNew(Context c) {
        return new TextView(c);
    }

    @Test
    public void testRound28HistoryStoresReasoningBackwardsCompatibleAndRenders() throws Exception {
        VoiceHistoryStore.clear(ctx);
        ActivityController<VoiceHistoryActivity> hc = null;
        try {
            // 向后兼容：旧 JSON 无 reasoningContent / reasoningEffort 字段时读取不报错
            java.lang.reflect.Method fromObj = Class.forName("com.laowangbenzun.qslcard.VoiceHistoryStore$Item")
                    .getDeclaredMethod("fromJsonObject", org.json.JSONObject.class);
            fromObj.setAccessible(true);
            VoiceHistoryStore.Item legacy = (VoiceHistoryStore.Item) fromObj.invoke(null,
                    new org.json.JSONObject("{\"timeMs\":12345,\"status\":\"AI_OK\",\"asrText\":\"旧记录\"}"));
            assertNotNull(legacy);
            assertEquals("", legacy.reasoningContent);
            assertEquals("none", legacy.reasoningEffort);

            VoiceQsoResult r = new VoiceQsoResult();
            r.call = "BG4DXC";
            r.reasoningContent = "思维链完整内容：BH6TJU 是本台，对方是 BG4DXC";
            r.asrTranscript = "CQ BH6TJU 呼叫 BG4DXC";
            VoiceQsoResult r2 = VoiceQsoResult.fromJson(r.toJson());
            assertNotNull(r2);
            assertEquals(r.reasoningContent, r2.reasoningContent);
            assertEquals(r.reasoningContent, r.copy().reasoningContent);

            VoiceHistoryStore.Item it = new VoiceHistoryStore.Item();
            it.timeMs = System.currentTimeMillis();
            it.status = "AI_OK";
            it.asrText = r.asrTranscript;
            it.resultSummary = "BG4DXC";
            it.resultJson = r.toJson();
            it.reasoningContent = r.reasoningContent;
            it.reasoningEffort = "low";
            VoiceHistoryStore.add(ctx, it);

            List<VoiceHistoryStore.Item> loaded = VoiceHistoryStore.list(ctx);
            assertEquals(1, loaded.size());
            assertEquals(r.reasoningContent, loaded.get(0).reasoningContent);
            assertEquals("low", loaded.get(0).reasoningEffort);
            String diag = loaded.get(0).buildDiagnosticText();
            assertTrue(diag.contains("AI 思考过程") && diag.contains("思维链完整内容") && diag.contains("思考档位：low"));

            hc = Robolectric.buildActivity(VoiceHistoryActivity.class).setup();
            View decor = hc.get().getWindow().getDecorView();
            assertNotNull("列表行须标注思考档位 low", findTextContains(decor, "思考:low"));

            // 展开卡片后必须出现思考过程章节与思维链正文
            View toggle = findByText(decor, "展开完整对比与操作 ▾");
            assertNotNull(toggle);
            toggle.performClick();
            decor = hc.get().getWindow().getDecorView();
            assertNotNull("展开后须展示 AI 思考过程标题", findTextContains(decor, "AI 思考过程"));
            assertNotNull("展开后须展示完整思维链内容", findTextContains(decor, "思维链完整内容"));
        } finally {
            VoiceHistoryStore.clear(ctx);
            if (hc != null) hc.pause().stop().destroy();
        }
    }

}
