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

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("defaults", Context.MODE_PRIVATE);
    }
}
