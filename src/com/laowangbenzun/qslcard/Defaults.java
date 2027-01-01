package com.laowangbenzun.qslcard;

import android.content.Context;
import android.content.SharedPreferences;

/** 新建卡片时用的默认波段 / 模式 / 频率。 */
public final class Defaults {

    public static final String[] BANDS = {"160m", "80m", "40m", "30m", "20m", "17m",
            "15m", "12m", "10m", "6m", "2m", "70cm"};

    private Defaults() {
    }

    public static String band(Context c) {
        return prefs(c).getString("band", "20m");
    }

    public static void setBand(Context c, String v) {
        prefs(c).edit().putString("band", v).apply();
    }

    public static String mode(Context c) {
        return prefs(c).getString("mode", "SSB");
    }

    public static void setMode(Context c, String v) {
        prefs(c).edit().putString("mode", v).apply();
    }

    public static String freq(Context c) {
        return prefs(c).getString("freq", "");
    }

    public static void setFreq(Context c, String v) {
        prefs(c).edit().putString("freq", v).apply();
    }

    public static String stationCallsign(Context c) {
        return prefs(c).getString("station_callsign", "");
    }

    public static void setStationCallsign(Context c, String v) {
        prefs(c).edit().putString("station_callsign", v == null ? "" : v.trim().toUpperCase(java.util.Locale.US)).apply();
    }

    public static String rig(Context c) { return prefs(c).getString("rig", ""); }
    public static void setRig(Context c, String v) { prefs(c).edit().putString("rig", v == null ? "" : v.trim()).apply(); }

    public static String antenna(Context c) { return prefs(c).getString("antenna", ""); }
    public static void setAntenna(Context c, String v) { prefs(c).edit().putString("antenna", v == null ? "" : v.trim()).apply(); }

    /** 默认发射功率（W，纯数字字符串，如 "10" / "0.5"；空串表示不预设）。 */
    public static String power(Context c) { return prefs(c).getString("power", ""); }
    public static void setPower(Context c, String v) { prefs(c).edit().putString("power", v == null ? "" : v.trim()).apply(); }

    /** 主页一言签名开关：默认开启（开启后每次应用启动拉取一次公开短句，不携带任何用户数据）。 */
    public static boolean hitokotoEnabled(Context c) {
        return prefs(c).getBoolean("hitokoto_enabled", true);
    }

    public static void setHitokotoEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean("hitokoto_enabled", v).apply();
    }

    public static String myGrid(Context c) {
        return prefs(c).getString("my_grid", "");
    }

    public static void setMyGrid(Context c, String v) {
        prefs(c).edit().putString("my_grid", v == null ? "" : v.trim()).apply();
    }

    /** 启动页面标签：与底部 Dock 四个标签顺序严格对应（0 来卡 / 1 去卡 / 2 通联 / 3 设置）。 */
    public static final String[] START_PAGE_LABELS = {"来卡", "去卡", "通联", "设置"};

    public static int startPage(Context c) {
        int v = prefs(c).getInt("start_page", 0);
        return (v >= 0 && v < START_PAGE_LABELS.length) ? v : 0;
    }

    public static void setStartPage(Context c, int page) {
        int v = (page >= 0 && page < START_PAGE_LABELS.length) ? page : 0;
        prefs(c).edit().putInt("start_page", v).apply();
    }

    /** 呼号输入场景是否默认使用内嵌呼号专用键盘（默认开启）。 */
    public static boolean useInlineCallsignKeyboard(Context c) {
        return prefs(c).getBoolean("inline_callsign_kb", true);
    }

    public static void setUseInlineCallsignKeyboard(Context c, boolean v) {
        prefs(c).edit().putBoolean("inline_callsign_kb", v).apply();
    }

    /** 是否每天自动检查软件更新（默认开启；开启后最多每 24 小时联网查询一次 GitHub 正式版）。 */
    public static boolean autoUpdateCheckEnabled(Context c) {
        return prefs(c).getBoolean("auto_update_check", true);
    }

    public static void setAutoUpdateCheckEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean("auto_update_check", v).apply();
    }

    /** 上次检查软件更新的时间（毫秒）；0 表示从未检查过。 */
    public static long lastUpdateCheckMs(Context c) {
        return prefs(c).getLong("last_update_check_ms", 0L);
    }

    public static void setLastUpdateCheckMs(Context c, long v) {
        prefs(c).edit().putLong("last_update_check_ms", v).apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("defaults", Context.MODE_PRIVATE);
    }
}
