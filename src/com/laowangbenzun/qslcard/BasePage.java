package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/** 统一注入 App 内深色模式偏好的基础页面，并为所有页面提供一致的指尖环境光流跟随。 */
public abstract class BasePage extends Activity {
    private AuroraBackdrop cachedAurora;
    private final int[] auroraLoc = new int[2];

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ThemeMode.wrapContext(newBase));
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        AuroraBackdrop ab = cachedAurora;
        if (ab == null) {
            View root = getWindow() != null ? getWindow().getDecorView() : null;
            ab = findAurora(root);
            cachedAurora = ab;
        }
        if (ab != null) {
            int a = ev.getActionMasked();
            ab.getLocationInWindow(auroraLoc);
            float lx = ev.getX() - auroraLoc[0];
            float ly = ev.getY() - auroraLoc[1];
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
                ab.setTouchLight(lx, ly, true);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                ab.setTouchLight(lx, ly, false);
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private static AuroraBackdrop findAurora(View v) {
        if (v == null) return null;
        if (v instanceof AuroraBackdrop) return (AuroraBackdrop) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                AuroraBackdrop found = findAurora(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }
}
