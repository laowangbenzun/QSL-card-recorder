package com.laowangbenzun.qslcard;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * QSO 通联日志中的一条独立通联记录（事实主体，不依附于卡片）。
 * 一张 QSO 可同时关联一张去卡（outCardId）和一张来卡（inCardId）；
 * 去卡的寄出/回卡状态通过查询时 LEFT JOIN cards 实时带出（outCardSent/outCardDone），
 * 不做冗余存储，保证卡片状态变化后日志徽章永远一致。
 */
public class QsoRecord {
    public long id;
    public String callsign = "";
    public long date;          // 通联 UTC 日期对应的本地零点 epoch（与 cards.date 语义一致）
    public String timeOn = ""; // UTC HH:mm（空 = 未填）
    public String band = "";
    public String mode = "";
    public String submode = "";
    public String freq = "";   // MHz
    public String rstSent = "";
    public String rstRcvd = "";
    public String grid = "";   // 对方网格 GRIDSQUARE
    public String qth = "";    // 对方 QTH
    public String power = "";  // 功率 W（纯数字字符串）
    public String rig = "";    // 设备名称
    public String antenna = ""; // 天线名称
    public String name = "";   // 对方名字 NAME
    public String comment = "";// 备注 COMMENT
    public String myCallsign = "";
    public String myGrid = "";

    public long outCardId;     // 关联去卡 id（0 = 未关联）
    public long inCardId;      // 关联来卡 id（0 = 未关联）
    public boolean lotwRcvd;   // LoTW 电子确认（预留字段，随库持久化）

    public long created;
    public long updated;

    // ---- 查询时由 LEFT JOIN 实时填充的瞬态字段（不落库） ----
    public boolean outCardSent; // 关联去卡已寄出
    public boolean outCardDone; // 关联去卡已收到回卡

    /** 已收到对方寄来的纸质来卡，或去卡已收到回卡（视同纸质回卡确认）。 */
    public boolean hasPaperReply() {
        return inCardId > 0 || outCardDone;
    }

    /** 是否关联了任何卡片（去卡或来卡）。 */
    public boolean hasLinkedCard() {
        return outCardId > 0 || inCardId > 0;
    }

    /** 转为临时 QslCard 视图，复用 QslDb.isSameQso 精确匹配与 ADIF 基础字段生成。 */
    public QslCard toViewCard() {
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
        c.qth = qth == null ? "" : qth;
        c.power = power == null ? "" : power;
        c.rig = rig == null ? "" : rig;
        c.antenna = antenna == null ? "" : antenna;
        c.myCallsign = myCallsign == null ? "" : myCallsign;
        c.myGrid = myGrid == null ? "" : myGrid;
        c.notes = comment == null ? "" : comment;
        c.type = outCardId > 0 ? 1 : 0;
        c.sent = outCardSent;
        c.done = outCardDone;
        return c;
    }

    public static QsoRecord fromCard(QslCard c) {
        QsoRecord q = new QsoRecord();
        if (c == null) return q;
        q.callsign = c.callsign;
        q.date = c.date;
        q.timeOn = c.timeOn;
        q.band = c.band;
        q.mode = c.mode;
        q.submode = c.submode;
        q.freq = c.freq;
        q.rstSent = c.rstSent;
        q.rstRcvd = c.rstRcvd;
        q.grid = c.gridsquare;
        q.qth = c.qth;
        q.power = c.power;
        q.rig = c.rig;
        q.antenna = c.antenna;
        q.rig = c.rig;
        q.antenna = c.antenna;
        q.myCallsign = c.myCallsign;
        q.myGrid = c.myGrid;
        q.comment = c.notes;
        if (c.type == 1) q.outCardId = c.id;
        else q.inCardId = c.id;
        return q;
    }

    public QsoRecord copy() {
        QsoRecord q = new QsoRecord();
        q.id = id;
        q.callsign = callsign;
        q.date = date;
        q.timeOn = timeOn;
        q.band = band;
        q.mode = mode;
        q.submode = submode;
        q.freq = freq;
        q.rstSent = rstSent;
        q.rstRcvd = rstRcvd;
        q.grid = grid;
        q.qth = qth;
        q.power = power;
        q.rig = rig;
        q.antenna = antenna;
        q.name = name;
        q.comment = comment;
        q.myCallsign = myCallsign;
        q.myGrid = myGrid;
        q.outCardId = outCardId;
        q.inCardId = inCardId;
        q.lotwRcvd = lotwRcvd;
        q.created = created;
        q.updated = updated;
        q.outCardSent = outCardSent;
        q.outCardDone = outCardDone;
        return q;
    }

    /** 单行摘要：2026-12-27 14:32Z · 20m FT8 · 59/-12 · OL23AB */
    public String summaryLine() {
        StringBuilder sb = new StringBuilder();
        if (date > 0) sb.append(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(date)));
        if (timeOn != null && timeOn.length() > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(timeOn).append('Z');
        }
        if (band != null && band.length() > 0) sb.append(" · ").append(band);
        if (mode != null && mode.length() > 0) sb.append(' ').append(mode);
        if ((rstSent != null && rstSent.length() > 0) || (rstRcvd != null && rstRcvd.length() > 0)) {
            sb.append(" · ").append(rstSent == null ? "" : rstSent)
                    .append('/').append(rstRcvd == null ? "" : rstRcvd);
        }
        if (grid != null && grid.length() > 0) sb.append(" · ").append(grid);
        return sb.toString();
    }
}
