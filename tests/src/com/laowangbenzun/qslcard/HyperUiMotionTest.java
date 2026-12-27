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
        assertEquals("设置", navLabels[2].getText().toString());
        FrameLayout[] navPills = (FrameLayout[]) field(a, "navPills");
        assertEquals(3, navPills.length);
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

        selectPage.invoke(a, 2);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        View settingsPage = (View) field(a, "settingsPage");
        assertEquals(View.VISIBLE, settingsPage.getVisibility());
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

        // 第二次左滑：去卡 -> 设置（page=2）
        baseY = safeListSwipeY(filterScroll, pager, ctx);
        long t1 = android.os.SystemClock.uptimeMillis() + 100;
        pager.dispatchTouchEvent(ev(t1, t1, MotionEvent.ACTION_DOWN, x0, baseY));
        pager.dispatchTouchEvent(ev(t1, t1 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 230), baseY));
        pager.dispatchTouchEvent(ev(t1, t1 + 80, MotionEvent.ACTION_MOVE, dp(ctx, 120), baseY));
        pager.dispatchTouchEvent(ev(t1, t1 + 160, MotionEvent.ACTION_UP, x1, baseY));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1500, TimeUnit.MILLISECONDS);
        assertEquals("横滑左滑第二次应从去卡切到设置", 2, ((Integer) field(act, "page")).intValue());
        assertEquals(View.VISIBLE, settingsPage.getVisibility());

        // 右滑两次回到来卡（page=0）
        for (int i = 0; i < 2; i++) {
            baseY = safeListSwipeY(filterScroll, pager, ctx);
            long t2 = android.os.SystemClock.uptimeMillis() + 300 + i * 2000;
            float sx = dp(ctx, 35), ex = dp(ctx, 345);
            pager.dispatchTouchEvent(ev(t2, t2, MotionEvent.ACTION_DOWN, sx, baseY));
            pager.dispatchTouchEvent(ev(t2, t2 + 40, MotionEvent.ACTION_MOVE, dp(ctx, 90), baseY));
            pager.dispatchTouchEvent(ev(t2, t2 + 90, MotionEvent.ACTION_MOVE, dp(ctx, 200), baseY));
            pager.dispatchTouchEvent(ev(t2, t2 + 160, MotionEvent.ACTION_UP, ex, baseY));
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
        assertTrue(text.contains("二、数据与隐私") && text.contains("不联网") && text.contains("第三方统计"));
        assertTrue(text.contains("ADIF") && text.contains("2026年12月27日"));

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
            selectPage.invoke(act, 2);
            assertEquals(2, ((Integer) field(act, "page")).intValue());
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
            selectPage.invoke(a1, 2);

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
            assertEquals(2, state.getInt("main_page"));
            assertEquals(savedScroll, state.getInt("settings_scroll"));
            c1.pause().stop().destroy();
            c1 = null;

            // 模拟切浅色后重建：仍留在设置页并恢复滚动位置
            ThemeMode.set(ctx, ThemeMode.LIGHT);
            c2 = Robolectric.buildActivity(MainActivity.class, intent).create(state).start().postCreate(state).resume().visible();
            MainActivity a2 = c2.get();
            assertEquals(2, ((Integer) field(a2, "page")).intValue());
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
        assertEquals("2.0", Changelog.ALL[0].version);
        assertEquals("2026-12-27", Changelog.ALL[0].date);
        assertTrue(Changelog.ALL[0].items.length >= 7);
        assertEquals("合并后仅保留 2.0 / 1.0.1 / 1.0 三条正式版日志", 3, Changelog.ALL.length);
        assertEquals("1.0.1", Changelog.ALL[1].version);
        assertEquals("1.0", Changelog.ALL[2].version);

        java.io.File mf = new java.io.File("AndroidManifest.xml");
        if (!mf.isFile()) mf = new java.io.File("../AndroidManifest.xml");
        assertTrue("应能读取工程 AndroidManifest.xml", mf.isFile());
        String xml = new String(java.nio.file.Files.readAllBytes(mf.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(xml.contains("android:versionName=\"2.0\""));
        assertTrue(xml.contains("android:versionCode=\"49\""));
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
        assertEquals("欢迎来到 2.0 标题精确匹配", 1, countTextExact(root1, "欢迎来到 2.0"));
        assertNotNull(findByText(root1, "每一次空中相遇，都值得被认真珍藏"));
        assertNotNull(findByText(root1, "2.0 正式版"));
        assertNotNull(findByText(root1, "本次重磅更新"));
        assertNotNull(findByText(root1, "73！愿每一次 CQ 都有回响"));
        View cta = findByText(root1, "开启 2.0 新体验");
        assertNotNull(cta);

        String[] titles = {
                "通联核心字段全面升级", "多 QSO 合卡新玩法", "ADIF 标准日志互通",
                "柔光玻璃 3.0 与灵动回弹", "浅色深色随心切换", "横滑切换与大图详情", "数据安全与贴心守护"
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
        assertTrue("点击「开启 2.0 新体验」必须关闭欢迎页", act1.isFinishing());
        c1.pause().stop().destroy();

        // 深色模式完整渲染与主题色适配
        ThemeMode.set(ctx, ThemeMode.DARK);
        ActivityController<WelcomeActivity> c2 = Robolectric.buildActivity(WelcomeActivity.class).setup();
        WelcomeActivity act2 = c2.get();
        Palette pd = (Palette) getFieldOn(WelcomeActivity.class, act2, "p");
        assertTrue("设置深色模式后欢迎页 Palette.dark 必须为 true", pd.dark);
        View titleDark = findByText(act2.getWindow().getDecorView(), "欢迎来到 2.0");
        assertNotNull(titleDark);
        assertEquals(1, countTextExact(act2.getWindow().getDecorView(), "73！愿每一次 CQ 都有回响"));
        findByText(act2.getWindow().getDecorView(), "开启 2.0 新体验").performClick();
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
        View bannerBtn = findByText(panel, "探索 2.0 新特性");
        assertNotNull("设置页必须提供「探索 2.0 新特性」入口", bannerBtn);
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
        View b = findByText(act2.getWindow().getDecorView(), "2.0 新特性一览");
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

        assertEquals("只保留 2.0 / 1.0.1 / 1.0 三条正式版日志", 3, Changelog.ALL.length);
        StringBuilder sb = new StringBuilder();
        for (Changelog.Entry e : Changelog.ALL) {
            assertFalse("版本号不得含测试版字样: " + e.version, e.version.contains("测试版"));
            for (String it : e.items) {
                assertFalse("正式版日志正文不得再夹带测试版条目: " + it, it.contains("测试版"));
            }
            if ("2.0".equals(e.version)) {
                for (String it : e.items) sb.append(it).append('\n');
            }
        }
        String merged = sb.toString();
        String[] keys = {
                "2.0 大版本更新欢迎页", "UTC", "同呼号去卡", "多 QSO 合卡", "extra_qsos.csv",
                "ADIF 3.1", "UTF-16", "gzip", "深色模式", "BackdropBlur", "LIQUID_SPRING",
                "横滑", "键盘", "EXIF", "多选", "草稿", "MD5", "Toast", "QRZ", "清空"
        };
        for (String k : keys) {
            assertTrue("2.0 合并日志必须覆盖来自各阶段的核心更新: " + k, merged.contains(k));
        }

        java.io.File mdFile = new java.io.File("CHANGELOG.md");
        if (!mdFile.isFile()) mdFile = new java.io.File("../CHANGELOG.md");
        assertTrue(mdFile.isFile());
        String mdText = new String(java.nio.file.Files.readAllBytes(mdFile.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        assertFalse("CHANGELOG.md 中不得再残留测试版日志", mdText.contains("测试版"));
        assertTrue(mdText.contains("## [2.0]") && mdText.contains("## [1.0.1] -") && mdText.contains("## [1.0] -"));

        java.io.File archFile = new java.io.File("CHANGELOG-TEST.md");
        if (!archFile.isFile()) archFile = new java.io.File("../CHANGELOG-TEST.md");
        assertTrue("测试历史归档文件必须存在", archFile.isFile());
        String arch = new String(java.nio.file.Files.readAllBytes(archFile.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue("归档文件完整保留最早与最近测试阶段小节",
                arch.contains("20261226-02") && arch.contains("20261227-13"));
    }

    @Test
    public void testRound15AgreementViewOnlyComplianceAndConsentVersion() throws Exception {
        assertEquals("协议实质条款更新后 Consent.VERSION 必须递增到 3", 3, Consent.VERSION);

        Field f = AgreementActivity.class.getDeclaredField("AGREEMENT");
        f.setAccessible(true);
        String text = (String) f.get(null);
        assertFalse(text.toLowerCase(java.util.Locale.US).contains("qrz"));
        assertTrue(text.contains("零敏感权限声明") && text.contains("未在系统中声明相机"));
        assertTrue(text.contains("崩溃日志本地留存") && text.contains("设置 → 运行日志"));
        assertTrue(text.contains("不共享") || text.contains("共享、转让"));
        assertTrue(text.contains("撤回同意用户协议") && text.contains("用户协议与隐私政策"));
        assertTrue(text.contains("未成年人") && text.contains("除法律法规另有强制性规定外"));
        assertTrue(text.contains("未经作者许可") && text.contains("2026年12月27日"));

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
        assertEquals("协议未对外发布前 Consent.VERSION 保持 3，避免重复重签", 3, Consent.VERSION);

        ActivityController<AgreementActivity> c = Robolectric.buildActivity(AgreementActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        assertNotNull(findTextContains(root, "知识产权与开源许可"));
        assertNull(findTextContains(root, "不得用于商业售卖"));
        assertNotNull(findByText(root, "同意并继续"));
        c.pause().stop().destroy();

        assertEquals("版本号保持 2.0", "2.0", Changelog.ALL[0].version);
        assertEquals(3, Changelog.ALL.length);
        assertFalse(Changelog.ALL[0].items[16].contains("测试版"));
        assertTrue(Changelog.ALL[0].items[16].contains("GNU GPL v3"));
    }
}
