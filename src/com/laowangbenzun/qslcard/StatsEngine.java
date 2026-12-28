package com.laowangbenzun.qslcard;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 通联与回卡统计纯计算引擎（不依赖 View、不读写数据库）。
 * 所有方法均为纯函数，入参给全量卡片与合卡附加 QSO 映射即可算出看板指标，方便单元测试与后台线程调用。
 */
public final class StatsEngine {

    public static final long DAY_MS = 24L * 60L * 60L * 1000L;

    /** 矩阵默认行：9 个热门波段 + 「其他」兜底（保证矩阵合计恒等于 QSO 总数，绝不丢数）。 */
    public static final String[] DEFAULT_BAND_ROWS = {
            "80m", "40m", "30m", "20m", "17m", "15m", "10m", "6m", "2m", "其他"
    };
    /** 矩阵默认列：5 个主流模式 + 「其他」兜底（AM/FM/PSK31/空值等自动归入「其他」）。 */
    public static final String[] DEFAULT_MODE_COLS = {
            "SSB", "CW", "FT8", "FT4", "RTTY", "其他"
    };

    private StatsEngine() {
    }

    public static final class Summary {
        public int incomingTotal;   // 来卡张数
        public int outgoingTotal;   // 去卡张数（去卡记录数）
        public int pendingSend;     // 待寄出去卡：!sent && !done
        public int pendingReply;    // 待回卡去卡：sent && !done（与 QslDb status=1 口径完全一致）
        public int doneCount;       // 已回卡去卡：done
        public double replyRate;    // 去卡回卡率百分比 0~100
        public double avgReplyDays; // 平均回卡参考天数（剔除 <0 或 >180 天的异常编辑间隔，无有效样本返回 -1）
        public int overdue30;
        public int overdue60;
        public int overdue90;
        public int totalCards;      // 全部卡片张数
        public long totalQsos;      // 总通联次数（含合卡附加 QSO）
    }

    public static Summary computeSummary(List<QslCard> all, Map<Long, List<QsoItem>> extras, long nowMs) {
        Summary s = new Summary();
        if (all == null) return s;
        s.totalCards = all.size();
        double replyDaysSum = 0;
        int replyDaysN = 0;
        for (QslCard c : all) {
            if (c == null) continue;
            List<QsoItem> exs = extras != null ? extras.get(Long.valueOf(c.id)) : null;
            s.totalQsos += 1L + (exs != null ? exs.size() : 0);
            if (c.type == 0) {
                s.incomingTotal++;
            } else {
                s.outgoingTotal++;
                if (c.done) {
                    s.doneCount++;
                    // 标记回卡时 updated 会刷新为标记时刻；剔除编辑造成的超长/负间隔保证估算有参考意义
                    if (c.sentAt > 0 && c.updated >= c.sentAt) {
                        double days = (c.updated - c.sentAt) / (double) DAY_MS;
                        if (days >= 0 && days <= 180) {
                            replyDaysSum += days;
                            replyDaysN++;
                        }
                    }
                } else if (c.sent) {
                    s.pendingReply++;
                    if (c.sentAt > 0) {
                        long sentBefore30 = nowMs - 30 * DAY_MS;
                        long sentBefore60 = nowMs - 60 * DAY_MS;
                        long sentBefore90 = nowMs - 90 * DAY_MS;
                        if (c.sentAt <= sentBefore30) s.overdue30++;
                        if (c.sentAt <= sentBefore60) s.overdue60++;
                        if (c.sentAt <= sentBefore90) s.overdue90++;
                    }
                } else {
                    s.pendingSend++;
                }
            }
        }
        s.replyRate = s.outgoingTotal > 0 ? (s.doneCount * 100.0 / s.outgoingTotal) : 0.0;
        s.avgReplyDays = replyDaysN > 0 ? (replyDaysSum / replyDaysN) : -1.0;
        return s;
    }

    /** 超期未回卡去卡清单：与 QslDb.overdueCount 完全同一 SQL 语义（sent && !done && sent_at <= now - days*DAY_MS），按寄出最早在前排序。 */
    public static List<QslCard> overdueList(List<QslCard> all, int minDays, long nowMs) {
        List<QslCard> out = new ArrayList<QslCard>();
        if (all == null || minDays < 0) return out;
        long before = nowMs - minDays * DAY_MS;
        for (QslCard c : all) {
            if (c == null || c.type != 1 || !c.sent || c.done) continue;
            if (c.sentAt > 0 && c.sentAt <= before) out.add(c);
        }
        Collections.sort(out, new Comparator<QslCard>() {
            @Override
            public int compare(QslCard a, QslCard b) {
                if (a.sentAt != b.sentAt) return a.sentAt < b.sentAt ? -1 : 1;
                String ca = a.callsign == null ? "" : a.callsign;
                String cb = b.callsign == null ? "" : b.callsign;
                return ca.compareToIgnoreCase(cb);
            }
        });
        return out;
    }

    public static int daysSinceSent(QslCard c, long nowMs) {
        if (c == null || c.sentAt <= 0) return 0;
        return (int) Math.max(0L, (nowMs - c.sentAt) / DAY_MS);
    }

    /** 提取可用于催卡邮件的邮箱地址：contact 含合法 @ 且 contactType 为邮箱或未标注时返回，否则返回空串。 */
    public static String extractEmail(QslCard c) {
        if (c == null || c.contact == null) return "";
        String v = c.contact.trim();
        int at = v.indexOf('@');
        if (at <= 0 || at != v.lastIndexOf('@') || at >= v.length() - 1) return "";
        if (v.indexOf(' ') >= 0 || v.indexOf('\n') >= 0) return "";
        if (!v.contains(".")) return "";
        String ct = c.contactType == null ? "" : c.contactType.trim();
        if (ct.isEmpty() || ct.contains("邮箱") || ct.toLowerCase(Locale.US).contains("mail")) {
            return v;
        }
        return "";
    }

    public static String formatDay(long ms) {
        if (ms <= 0) return "未知日期";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms));
    }

    private static String safeUpper(String s, String fallback) {
        String t = s == null ? "" : s.trim().toUpperCase(Locale.US);
        return t.isEmpty() ? fallback : t;
    }

    /** 单张去卡的英文礼貌催卡文案（标准 QSL 书信习惯，含 QSO 五要素与寄出日期、落款本方呼号）。 */
    public static String buildNudgeText(QslCard c, String myCall) {
        if (c == null) return "";
        String call = safeUpper(c.callsign, "friend");
        String band = c.band == null ? "" : c.band.trim();
        String mode = c.mode == null ? "" : c.mode.trim().toUpperCase(Locale.US);
        String time = c.timeOn != null ? c.timeOn.trim() : "";
        String qsoLine = formatDay(c.date);
        if (!time.isEmpty()) qsoLine += " " + time + "z (UTC)";
        String freqLine = "";
        if (band.length() > 0 || mode.length() > 0) {
            StringBuilder b = new StringBuilder();
            if (!band.isEmpty()) b.append(band);
            if (!mode.isEmpty()) b.append(b.length() == 0 ? "" : " ").append(mode);
            freqLine = b.toString();
        }
        String sign = myCall != null && !myCall.trim().isEmpty()
                ? myCall.trim().toUpperCase(Locale.US) : "";

        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(call).append(",\n\n");
        sb.append("Hope you are doing well! Just a friendly note to check if you have received my QSL card for our QSO:\n\n");
        sb.append("• QSO Date/Time: ").append(qsoLine).append('\n');
        if (!freqLine.isEmpty()) sb.append("• Band / Mode: ").append(freqLine).append('\n');
        if (c.sentAt > 0) sb.append("• Card Mailed: ").append(formatDay(c.sentAt)).append('\n');
        sb.append("\nIf it didn't arrive, I'd be very glad to re-send it (bureau or direct). ");
        sb.append("A return card or a LoTW / eQSL confirmation would be much appreciated!\n\n");
        sb.append("Thank you & 73!\n");
        if (!sign.isEmpty()) sb.append("73 de ").append(sign);
        else sb.append("73");
        return sb.toString();
    }

    /** 批量超期催卡汇总文本（适合整封邮件发送或复制保存清单）。 */
    public static String buildBatchNudgeText(List<QslCard> list, String myCall, long nowMs, int minDays) {
        StringBuilder sb = new StringBuilder();
        sb.append("QSL Card Status Inquiry (Over ").append(minDays).append(" days pending reply)\n\n");
        sb.append("Dear friend(s),\n\nHope this message finds you well. I am following up on the following QSO(s) for which my QSL card has been mailed but no return card has been received yet:\n\n");
        int n = list == null ? 0 : list.size();
        for (int i = 0; i < n; i++) {
            QslCard c = list.get(i);
            String band = c.band != null ? c.band.trim() : "";
            String mode = c.mode != null ? c.mode.trim().toUpperCase(Locale.US) : "";
            sb.append(i + 1).append(". ").append(safeUpper(c.callsign, "UNKNOWN"))
                    .append(" | ").append(formatDay(c.date))
                    .append(" | ").append(band).append(band.isEmpty() || mode.isEmpty() ? "" : " ")
                    .append(mode)
                    .append(" | mailed ").append(c.sentAt > 0 ? formatDay(c.sentAt) : "-")
                    .append(" (").append(daysSinceSent(c, nowMs)).append(" days ago)\n");
        }
        sb.append("\nIf convenient, please let me know whether my card has arrived or if you could send a return card / LoTW confirmation. Thank you very much for your time and support!\n\n73");
        if (myCall != null && !myCall.trim().isEmpty()) {
            sb.append(" de ").append(myCall.trim().toUpperCase(Locale.US));
        }
        return sb.toString();
    }

    // ---------------- 近 12 个月趋势 ----------------

    public static final class MonthBucket {
        public final int year;
        public final int monthOfYear; // 1~12
        public final String label;
        public final int count;

        MonthBucket(int year, int monthOfYear, String label, int count) {
            this.year = year;
            this.monthOfYear = monthOfYear;
            this.label = label;
            this.count = count;
        }
    }

    /**
     * 最近 months 个月（含当前月，不足补 0 保持 X 轴连续）的通联次数序列。
     * typeFilter: -1 全部，0 仅来卡，1 仅去卡。合卡按主卡 type 继承并展开附加 QSO 逐条计数。
     */
    public static List<MonthBucket> monthlyTrend(List<QslCard> all, Map<Long, List<QsoItem>> extras,
                                                long nowMs, int typeFilter, int months) {
        int n = months > 0 ? months : 12;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMs);
        int endKey = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH); // month 0-based
        int startKey = endKey - (n - 1);
        int[] counts = new int[n];
        if (all != null) {
            for (QslCard c : all) {
                if (c == null || (typeFilter >= 0 && c.type != typeFilter)) continue;
                accumulateMonth(c.date, startKey, endKey, counts);
                List<QsoItem> exs = extras != null ? extras.get(Long.valueOf(c.id)) : null;
                if (exs != null) {
                    for (QsoItem q : exs) {
                        if (q != null) accumulateMonth(q.date > 0 ? q.date : c.date, startKey, endKey, counts);
                    }
                }
            }
        }
        List<MonthBucket> out = new ArrayList<MonthBucket>();
        for (int i = 0; i < n; i++) {
            int key = startKey + i;
            int y = key / 12;
            int m = (key % 12) + 1; // 1-based
            out.add(new MonthBucket(y, m, m + "月", counts[i]));
        }
        return out;
    }

    private static void accumulateMonth(long dateMs, int startKey, int endKey, int[] counts) {
        if (dateMs <= 0) return;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dateMs);
        int key = c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH);
        if (key >= startKey && key <= endKey) counts[key - startKey]++;
    }

    public static String trendRangeLabel(List<MonthBucket> list) {
        if (list == null || list.isEmpty()) return "";
        MonthBucket a = list.get(0);
        MonthBucket b = list.get(list.size() - 1);
        return String.format(Locale.US, "%04d.%02d – %04d.%02d", a.year, a.monthOfYear, b.year, b.monthOfYear);
    }

    // ---------------- 波段 × 模式热力矩阵 ----------------

    public static final class MatrixResult {
        public final String[] rowLabels = DEFAULT_BAND_ROWS.clone();
        public final String[] colLabels = DEFAULT_MODE_COLS.clone();
        public final int[][] cells = new int[DEFAULT_BAND_ROWS.length][DEFAULT_MODE_COLS.length];
        public final int[] rowTotals = new int[DEFAULT_BAND_ROWS.length];
        public final int[] colTotals = new int[DEFAULT_MODE_COLS.length];
        public int grandTotal;
        public int maxCell;
    }

    /** 波段 × 模式交叉统计（按 QSO 通联次数，展开合卡附加 QSO；typeFilter: -1 全部，0 来卡，1 去卡）。 */
    public static MatrixResult bandModeMatrix(List<QslCard> all, Map<Long, List<QsoItem>> extras, int typeFilter) {
        MatrixResult m = new MatrixResult();
        if (all == null) return m;
        for (QslCard c : all) {
            if (c == null || (typeFilter >= 0 && c.type != typeFilter)) continue;
            accumulateCell(c.band, c.mode, m);
            List<QsoItem> exs = extras != null ? extras.get(Long.valueOf(c.id)) : null;
            if (exs != null) {
                for (QsoItem q : exs) {
                    if (q != null) accumulateCell(q.band != null && !q.band.trim().isEmpty() ? q.band : c.band,
                            q.mode != null && !q.mode.trim().isEmpty() ? q.mode : c.mode, m);
                }
            }
        }
        return m;
    }

    private static void accumulateCell(String rawBand, String rawMode, MatrixResult m) {
        String nb = BandPlan.normalizeBand(rawBand); // "20M"/"20" -> "20m"
        int r = m.rowLabels.length - 1; // 默认其他
        for (int i = 0; i < m.rowLabels.length - 1; i++) {
            if (m.rowLabels[i].equalsIgnoreCase(nb)) {
                r = i;
                break;
            }
        }
        String nm = rawMode == null ? "" : rawMode.trim().toUpperCase(Locale.US);
        int c = m.colLabels.length - 1;
        for (int i = 0; i < m.colLabels.length - 1; i++) {
            if (m.colLabels[i].equals(nm)) {
                c = i;
                break;
            }
        }
        m.cells[r][c]++;
        m.rowTotals[r]++;
        m.colTotals[c]++;
        m.grandTotal++;
        if (m.cells[r][c] > m.maxCell) m.maxCell = m.cells[r][c];
    }

    // ---------------- 波段占比 ----------------

    public static final class BandShare {
        public final String band;
        public final int count;
        public final double fraction; // 0~1

        BandShare(String band, int count, double fraction) {
            this.band = band;
            this.count = count;
            this.fraction = fraction;
        }
    }

    /** 波段 QSO 次数占比 Top N，剩余合并为「其他波段」（占尾部，合计 fraction 恒为 1）。 */
    public static List<BandShare> topBandShares(List<QslCard> all, Map<Long, List<QsoItem>> extras,
                                               int typeFilter, int maxSlices) {
        Map<String, Integer> map = new HashMap<String, Integer>();
        int total = 0;
        if (all != null) {
            for (QslCard c : all) {
                if (c == null || (typeFilter >= 0 && c.type != typeFilter)) continue;
                String b = bandKey(c.band);
                map.put(b, (map.containsKey(b) ? map.get(b) : 0) + 1);
                total++;
                List<QsoItem> exs = extras != null ? extras.get(Long.valueOf(c.id)) : null;
                if (exs != null) {
                    for (QsoItem q : exs) {
                        if (q == null) continue;
                        String qb = bandKey(q.band != null && !q.band.trim().isEmpty() ? q.band : c.band);
                        map.put(qb, (map.containsKey(qb) ? map.get(qb) : 0) + 1);
                        total++;
                    }
                }
            }
        }
        List<Map.Entry<String, Integer>> entries = new ArrayList<Map.Entry<String, Integer>>(map.entrySet());
        Collections.sort(entries, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                if (!a.getValue().equals(b.getValue())) return b.getValue().compareTo(a.getValue());
                return a.getKey().compareTo(b.getKey());
            }
        });
        int limit = maxSlices > 0 ? maxSlices : 5;
        List<BandShare> out = new ArrayList<BandShare>();
        int other = 0;
        for (int i = 0; i < entries.size(); i++) {
            int cnt = entries.get(i).getValue();
            if (i < limit) {
                out.add(new BandShare(entries.get(i).getKey(), cnt, total > 0 ? cnt / (double) total : 0));
            } else {
                other += cnt;
            }
        }
        if (other > 0) {
            out.add(new BandShare("其他", other, total > 0 ? other / (double) total : 0));
        }
        return out;
    }

    private static String bandKey(String raw) {
        String nb = BandPlan.normalizeBand(raw);
        if (nb.isEmpty()) return "未标注";
        return nb;
    }
}
