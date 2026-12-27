package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/**
 * App 内深色模式偏好：跟随系统（0）/ 浅色模式（1）/ 深色模式（2）。
 * 独立保存在 SharedPreferences「qsl_theme」，通过 BasePage.attachBaseContext 注入 uiMode，
 * 使 Palette、GlassDrawable、values-night 主题与颜色、弹窗主题和系统栏同步一致。
 * Application Context 保持系统原始配置不包装，便于随时读取系统真实的深浅色状态。
 */
public final class ThemeMode {
    public static final int SYSTEM = 0;
    public static final int LIGHT = 1;
    public static final int DARK = 2;

    private static final String PREF = "qsl_theme";
    private static final String KEY_MODE = "mode";

    private ThemeMode() {}

    public static int get(Context c) {
        try {
            int v = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt(KEY_MODE, SYSTEM);
            return normalize(v);
        } catch (Throwable t) {
            return SYSTEM;
        }
    }

    public static void set(Context c, int mode) {
        try {
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putInt(KEY_MODE, normalize(mode)).apply();
        } catch (Throwable ignored) {
        }
    }

    public static int normalize(int mode) {
        return (mode == LIGHT || mode == DARK) ? mode : SYSTEM;
    }

    /** 分段按钮文案：与编辑页分段选择器紧凑风格一致。 */
    public static String shortLabel(int mode) {
        int m = normalize(mode);
        if (m == LIGHT) return "浅色模式";
        if (m == DARK) return "深色模式";
        return "跟随系统";
    }

    /** Application Context 不被包装，这里始终反映系统真实的深色状态。 */
    public static boolean systemIsDark(Context c) {
        Context app = c.getApplicationContext();
        Context src = app != null ? app : c;
        return (src.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static boolean isDarkEffective(Context c, int mode) {
        int m = normalize(mode);
        if (m == DARK) return true;
        if (m == LIGHT) return false;
        return systemIsDark(c);
    }

    public static boolean isCurrentActivityDark(Activity a) {
        return (a.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 切换后的有效深浅色与当前 Activity 有效深浅色不同才需要重建页面。 */
    public static boolean needsRecreate(Activity a, int newMode) {
        return isDarkEffective(a, newMode) != isCurrentActivityDark(a);
    }

    /** 在 Activity.attachBaseContext 中包装 Context：SYSTEM 原样返回以保留系统配置热更新。 */
    public static Context wrapContext(Context base) {
        if (base == null) return null;
        int mode = get(base);
        if (mode == SYSTEM) return base;
        int night = (mode == DARK) ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        return base.createConfigurationContext(cfg);
    }

    /** 计算指定模式下切换后对应的窗口背景色，用于重建过渡时防止闪白/闪黑。 */
    public static int targetWindowBg(Context c, int mode) {
        Context base = (c.getApplicationContext() != null) ? c.getApplicationContext() : c;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        int night = isDarkEffective(base, mode) ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        Context themed = base.createConfigurationContext(cfg);
        return new Palette(themed).bg;
    }
}
