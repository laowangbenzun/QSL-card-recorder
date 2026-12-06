package com.laowangbenzun.qslcard;

import android.content.Context;
import android.content.SharedPreferences;

/** 用户协议同意状态。协议内容变更时把 VERSION 加 1，老用户会重新确认。 */
public final class Consent {

    public static final int VERSION = 2;

    private Consent() {
    }

    public static boolean hasAgreed(Context c) {
        return prefs(c).getInt("agreed_version", 0) >= VERSION;
    }

    public static void setAgreed(Context c) {
        prefs(c).edit().putInt("agreed_version", VERSION).apply();
    }

    /** 撤回同意：下次进入会重新弹协议。只清同意状态，不动卡片数据。 */
    public static void revoke(Context c) {
        prefs(c).edit().remove("agreed_version").apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("app", Context.MODE_PRIVATE);
    }
}
