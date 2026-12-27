package com.laowangbenzun.qslcard;

import java.util.Locale;

/** Maidenhead 网格定位（QTH Locator）校验与规范化：4 / 6 / 8 位，统一大写。 */
public final class GridLocator {
    private GridLocator() {
    }

    /** 空输入返回 ""；合法返回大写网格；非法返回 null。 */
    public static String normalize(String input) {
        if (input == null) return "";
        String s = input.trim().toUpperCase(Locale.US);
        if (s.isEmpty()) return "";
        boolean ok = s.matches("[A-R]{2}[0-9]{2}([A-X]{2}([0-9]{2})?)?");
        return ok ? s : null;
    }
}
