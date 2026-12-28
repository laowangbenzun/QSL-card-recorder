package com.laowangbenzun.qslcard;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 一张实体卡额外确认的一条通联明细（主卡自身的字段即第 1 条通联，本类表示第 2..N 条）。 */
public class QsoItem {
    public long id;
    public long cardId;
    public String band = "";
    public String mode = "";
    public String submode = "";
    public String freq = "";
    public long date;          // 与主表 date 一致：本地零点 epoch
    public String timeOn = ""; // UTC HH:mm
    public String rstSent = "";
    public String rstRcvd = "";
    public String grid = "";
    public String power = "";
    public String rig = ""; public String antenna = "";

    /** 转为临时 QslCard 视图（带呼号），用于复用 QslDb.isSameQso 精确匹配与 ADIF 导出。 */
    public QslCard toViewCard(String callsign) {
        QslCard c = new QslCard();
        c.callsign = callsign == null ? "" : callsign;
        c.band = band == null ? "" : band;
        c.mode = mode == null ? "" : mode;
        c.submode = submode == null ? "" : submode;
        c.freq = freq == null ? "" : freq;
        c.date = date;
        c.timeOn = timeOn == null ? "" : timeOn;
        c.rstSent = rstSent == null ? "" : rstSent;
        c.rstRcvd = rstRcvd == null ? "" : rstRcvd;
        c.gridsquare = grid == null ? "" : grid;
        c.power = power == null ? "" : power;
        c.rig = rig == null ? "" : rig;
        c.antenna = antenna == null ? "" : antenna;
        return c;
    }

    public static QsoItem fromMainCard(QslCard c) {
        QsoItem q = new QsoItem();
        if (c == null) return q;
        q.cardId = c.id;
        q.band = c.band;
        q.mode = c.mode;
        q.submode = c.submode;
        q.freq = c.freq;
        q.date = c.date;
        q.timeOn = c.timeOn;
        q.rstSent = c.rstSent;
        q.rstRcvd = c.rstRcvd;
        q.grid = c.gridsquare;
        q.power = c.power;
        q.rig = c.rig;
        q.antenna = c.antenna;
        return q;
    }

    public QsoItem copy() {
        QsoItem q = new QsoItem();
        q.id = id;
        q.cardId = cardId;
        q.band = band;
        q.mode = mode;
        q.submode = submode;
        q.freq = freq;
        q.date = date;
        q.timeOn = timeOn;
        q.rstSent = rstSent;
        q.rstRcvd = rstRcvd;
        q.grid = grid;
        q.power = power;
        q.rig = rig;
        q.antenna = antenna;
        return q;
    }

    /** 单行摘要：2025-12-05 08:30Z · 40m · CW · 599/599 */
    public String summary() {
        StringBuilder sb = new StringBuilder();
        if (date > 0) {
            sb.append(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(date)));
        }
        if (timeOn != null && !timeOn.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(timeOn).append('Z');
        }
        String bandStr = band == null ? "" : band.trim();
        if (!bandStr.isEmpty()) appendSep(sb).append(bandStr);
        String m = mode == null ? "" : mode.trim();
        String sm = submode == null ? "" : submode.trim();
        if (!m.isEmpty() || !sm.isEmpty()) {
            appendSep(sb);
            sb.append(m);
            if (!sm.isEmpty()) sb.append(" (").append(sm).append(')');
        }
        String rs = rstSent == null ? "" : rstSent.trim();
        String rr = rstRcvd == null ? "" : rstRcvd.trim();
        if (!rs.isEmpty() || !rr.isEmpty()) {
            appendSep(sb);
            sb.append(rs.isEmpty() ? "—" : rs).append('/').append(rr.isEmpty() ? "—" : rr);
        }
        if (grid != null && !grid.trim().isEmpty()) {
            appendSep(sb).append(grid.trim());
        }
        if (sb.length() == 0) sb.append("（未填写参数的通联）");
        return sb.toString();
    }

    private static StringBuilder appendSep(StringBuilder sb) {
        if (sb.length() > 0) sb.append(" · ");
        return sb;
    }
}
