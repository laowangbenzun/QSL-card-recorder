package com.laowangbenzun.qslcard;

import android.content.Context;
import android.content.res.Configuration;

/**
 * HyperOS 4「生命感美学 · 柔光玻璃」设计令牌。
 * 保留原有字段名兼容全部业务代码，新增玻璃高光、环境色光池与状态软色板。
 */
public class Palette {
    public static final int ACCENT = 0xFF3482FF;

    public final boolean dark;
    public final int bg, card, text, sub, accent, divider, field, danger;

    /** 柔光玻璃：上缘偏亮（光从高处的环境照进来），下缘带轻微通透色倾向 */
    public final int glassTop, glassBottom;
    /** 高密度信息卡片表面：自动降低透明度保证可读性（感知内容属性、自适应通透度） */
    public final int solidTop, solidBottom;
    /** 玻璃顶部内侧高光与外侧细描边 */
    public final int rimTop, rimSide, glassBorder;
    /** 输入框聚焦描边色 */
    public final int fieldStroke, fieldFocusStroke;
    /** 主色软底（胶囊按钮 / 选中态背景） */
    public final int accentSoft, accentSoftStrong;
    /** 背景环境色光池（玻璃透出环境色） */
    public final int ambientA, ambientB, ambientC, ambientTouch;
    /** 状态语义色及对应的柔光底色 */
    public final int ok, okBg, warn, warnBg, info, infoBg;

    public Palette(Context c) {
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (!dark) {
            bg = 0xFFF3F6FB;
            card = 0xFFFFFFFF;
            glassTop = 0xADFFFFFF;
            glassBottom = 0x9EF2F8FF;
            solidTop = 0xDCFFFFFF;
            solidBottom = 0xD0F2F8FF;
            text = 0xFF141A26;
            sub = 0xFF5F6B80;
            accent = 0xFF1B66DE;
            divider = 0x143A5074;
            field = 0xFFEDF1F8;
            danger = 0xFFE5484D;
            rimTop = 0x40FFFFFF;
            rimSide = 0x14FFFFFF;
            glassBorder = 0x152A4A7A;
            fieldStroke = 0x142E5A9E;
            fieldFocusStroke = 0x7A2E7BF6;
            accentSoft = 0x182E7BF6;
            accentSoftStrong = 0x2B2E7BF6;
            ambientA = 0x5A4892FF;
            ambientB = 0x4A24C4D8;
            ambientC = 0x4C6C6CFF;
            ambientTouch = 0x4E2E7BF6;
            ok = 0xFF137044;
            okBg = 0x2134C759;
            warn = 0xFF9E5A00;
            warnBg = 0x29FF9F0A;
            info = 0xFF1B66DE;
            infoBg = 0x1F2E7BF6;
        } else {
            bg = 0xFF0C0F16;
            card = 0xFF1B1F2A;
            glassTop = 0x9C1B283F;
            glassBottom = 0x8E152034;
            solidTop = 0xCF1B273E;
            solidBottom = 0xC4162136;
            text = 0xFFF2F5FA;
            sub = 0xFF9AA6BC;
            accent = 0xFF4C94FF;
            divider = 0x1AFFFFFF;
            field = 0xFF252A37;
            danger = 0xFFFF6961;
            rimTop = 0x22FFFFFF;
            rimSide = 0x0EFFFFFF;
            glassBorder = 0x22FFFFFF;
            fieldStroke = 0x1AFFFFFF;
            fieldFocusStroke = 0x8A4C94FF;
            accentSoft = 0x264C94FF;
            accentSoftStrong = 0x3D4C94FF;
            ambientA = 0x7A2870FF;
            ambientB = 0x4E18BCD0;
            ambientC = 0x6A3A32E8;
            ambientTouch = 0x5E4C9EFF;
            ok = 0xFF3DDB85;
            okBg = 0x3334C759;
            warn = 0xFFFFB340;
            warnBg = 0x33FF9F0A;
            info = 0xFF5CA6FF;
            infoBg = 0x2E3482FF;
        }
    }
}
