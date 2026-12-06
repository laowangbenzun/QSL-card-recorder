package com.laowangbenzun.qslcard;

import android.content.Context;
import android.content.res.Configuration;

public class Palette {
    public static final int ACCENT = 0xFF3482FF;

    public final boolean dark;
    public final int bg, card, text, sub, accent, divider, field, danger;

    public Palette(Context c) {
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF000000 : 0xFFF2F3F5;
        card = dark ? 0xFF1C1C1E : 0xFFFFFFFF;
        text = dark ? 0xFFF5F5F5 : 0xFF191919;
        sub = dark ? 0xFF8E8E93 : 0xFF8A8A8E;
        divider = dark ? 0xFF2C2C2E : 0xFFEDEDED;
        field = dark ? 0xFF2C2C2E : 0xFFF4F5F7;
        danger = 0xFFFF453A;
        accent = ACCENT;
    }
}
