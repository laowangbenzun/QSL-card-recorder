package com.laowangbenzun.qslcard;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import java.io.BufferedOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** ADIF 导入导出桥接层：负责 SAF/文件流读写、QSL 状态映射策略与按“同一次 QSO”查重合并。 */
public final class AdifIO {
    /** 自动按 ADIF QSL 标记：QSL_RCVD=Y → 来卡；QSL_SENT=Y/Q → 去卡；无标记跳过。 */
    public static final int MODE_AUTO = 0;
    /** 全部作为来卡导入。 */
    public static final int MODE_ALL_INCOMING = 1;
    /** 全部作为去卡导入（QSL_SENT=Y 记已寄出、QSL_RCVD=Y 记已回卡，其余待寄出）。 */
    public static final int MODE_ALL_OUTGOING = 2;

    private AdifIO() {
    }

    public static final class ExportSummary {
        public int exportedCount;
        public int exportedCards;
        public int missingTimeCount;
        public int missingModeCount;
        public int skippedInvalidCount;
        public String uriString;
        public boolean fromQsoLog;

        public String toReportText() {
            StringBuilder sb = new StringBuilder();
            if (fromQsoLog) {
                sb.append("已导出 ").append(exportedCount).append(" 条 QSO 通联日志为 ADIF 3.1 格式（中立通联记录，可直接上传 LoTW / eQSL）。\n");
            } else {
                sb.append("已导出 ").append(exportedCount).append(" 条 QSO 通联记录（来自 ")
                        .append(exportedCards).append(" 张卡片）为 ADIF 3.1 格式（纸质卡介质标记 CARD）。\n");
            }
            if (missingTimeCount > 0 || missingModeCount > 0) {
                sb.append("\n上传到 LoTW / eQSL 前的提醒：");
                if (missingTimeCount > 0) {
                    sb.append("\n· ").append(missingTimeCount).append(" 条未填 UTC 时间，导出时已省略 TIME_ON（LoTW/eQSL 会要求补齐时间）");
                }
                if (missingModeCount > 0) {
                    sb.append("\n· ").append(missingModeCount).append(" 条未填模式，导出时已省略 MODE");
                }
            }
            if (skippedInvalidCount > 0) {
                sb.append("\n\n已跳过 ").append(skippedInvalidCount).append(" 条缺少呼号或有效日期的记录。");
            }
            return sb.toString();
        }
    }

    public static final class ImportPreview {
        public final List<Map<String, String>> records = new ArrayList<Map<String, String>>();
        public int malformed;
        public int candidateCount;
        public String error;

        public String summaryHint() {
            StringBuilder sb = new StringBuilder();
            sb.append("文件解析出 ").append(records.size()).append(" 条 ADIF 记录，其中约 ").append(candidateCount)
                    .append(" 条包含有效呼号与日期。");
            if (malformed > 0) sb.append("\n另有 ").append(malformed).append(" 条标签残缺记录将被忽略。");
            return sb.toString();
        }
    }

    public static final class ImportSummary {
        public int added;
        public int updated;
        public int skippedDup;
        public int skippedInvalid;
        public int skippedNoQslMark;
        public int malformedIgnored;

        public String toReportText() {
            StringBuilder sb = new StringBuilder();
            sb.append("新增卡片：").append(added).append(" 张\n");
            sb.append("补全/更新已有卡片：").append(updated).append(" 张\n");
            sb.append("完全重复跳过：").append(skippedDup).append(" 条\n");
            if (skippedNoQslMark > 0) {
                sb.append("无 QSL 收/发标记跳过：").append(skippedNoQslMark).append(" 条（自动模式下不导入）\n");
            }
            int inv = skippedInvalid + malformedIgnored;
            if (inv > 0) {
                sb.append("缺少有效呼号/日期或格式残缺跳过：").append(inv).append(" 条\n");
            }
            sb.append("\n说明：只按同一次通联（呼号、兼容波段、同日或 UTC 时间差不超过 30 分钟）去重；已有照片、非空字段与寄出时间均不会被覆盖，已回卡状态不会倒退。");
            return sb.toString();
        }
    }

    public static String suggestFileName() {
        return "qsl-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".adi";
    }

    /** 导出卡片为 ADIF 文件（后台线程调用）。typeFilter: -1 全部，0 仅来卡，1 仅去卡。 */
    public static ExportSummary exportTo(Context ctx, Uri uri, int typeFilter) throws Exception {
        QslDb db = QslDb.get(ctx);
        List<QslCard> all = db.all();
        List<QslCard> list = new ArrayList<QslCard>();
        for (QslCard c : all) {
            if (typeFilter >= 0 && c.type != typeFilter) continue;
            list.add(c);
        }

        String defaultCall = Defaults.stationCallsign(ctx);
        String defaultGrid = Defaults.myGrid(ctx);
        ExportSummary sum = new ExportSummary();
        sum.uriString = uri.toString();

        SimpleDateFormat dayFmt = new SimpleDateFormat("yyyyMMdd", Locale.US);
        Map<Long, List<QsoItem>> extrasMap = db.getAllExtraQsos();
        Writer w = null;
        OutputStream os = openOutput(ctx, uri);
        try {
            w = new OutputStreamWriter(new BufferedOutputStream(os, 8192), Charset.forName("UTF-8"));
            w.write(Adif.formatHeader());
            for (QslCard c : list) {
                List<QsoItem> exs = extrasMap.get(Long.valueOf(c.id));
                int countForCard = 1 + (exs == null ? 0 : exs.size());
                boolean cardWritten = false;
                for (int idx = 0; idx < countForCard; idx++) {
                    QslCard view;
                    if (idx == 0) {
                        view = c;
                    } else {
                        QsoItem q = exs.get(idx - 1);
                        view = q.toViewCard(c.callsign);
                        view.type = c.type;
                        view.sent = c.sent;
                        view.done = c.done;
                        view.sentAt = c.sentAt;
                        view.qth = c.qth;
                        view.myCallsign = c.myCallsign;
                        view.myGrid = c.myGrid;
                        view.notes = c.notes;
                        if (view.power == null || view.power.isEmpty()) view.power = c.power;
                        if (view.rig == null || view.rig.isEmpty()) view.rig = c.rig;
                        if (view.antenna == null || view.antenna.isEmpty()) view.antenna = c.antenna;
                    }
                    if (view.callsign == null || view.callsign.trim().isEmpty()
                            || view.date <= 0 || Adif.parseQsoDate(dayFmt.format(new Date(view.date))) <= 0) {
                        sum.skippedInvalidCount++;
                        continue;
                    }
                    if (QsoTime.toAdif(view.timeOn).isEmpty()) sum.missingTimeCount++;
                    if (view.mode == null || view.mode.trim().isEmpty()) sum.missingModeCount++;
                    w.write(Adif.formatRecord(Adif.toAdifFields(view, defaultCall, defaultGrid)));
                    sum.exportedCount++;
                    cardWritten = true;
                }
                if (cardWritten) sum.exportedCards++;
            }
            w.flush();
        } finally {
            if (w != null) {
                try { w.close(); } catch (Exception ignored) {}
            } else if (os != null) {
                try { os.close(); } catch (Exception ignored) {}
            }
        }
        return sum;
    }

    /** 建议的 QSO 日志 ADIF 文件名。 */
    public static String suggestQsoLogFileName() {
        return "qso-log-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".adi";
    }

    /**
     * 导出 QSO 通联日志为中立 ADIF 3.1（后台线程调用）：
     * - 不带 APP_QSLCR_CARDTYPE 方向私有标记，LoTW / eQSL / 第三方日志软件均可直接识别；
     * - QSL_RCVD / QSL_SENT 按关联纸质卡状态实时带出（已收到来卡或去卡已回卡 → QSL_RCVD=Y），方便直接上传 LoTW。
     */
    public static ExportSummary exportQsosTo(Context ctx, Uri uri, List<QsoRecord> qsos) throws Exception {
        String defaultCall = Defaults.stationCallsign(ctx);
        String defaultGrid = Defaults.myGrid(ctx);
        ExportSummary sum = new ExportSummary();
        sum.uriString = uri.toString();
        sum.fromQsoLog = true;

        SimpleDateFormat dayFmt = new SimpleDateFormat("yyyyMMdd", Locale.US);
        Writer w = null;
        OutputStream os = openOutput(ctx, uri);
        try {
            w = new OutputStreamWriter(new BufferedOutputStream(os, 8192), Charset.forName("UTF-8"));
            w.write(Adif.formatHeader());
            if (qsos != null) {
                for (QsoRecord q : qsos) {
                    if (q == null || q.callsign == null || q.callsign.trim().isEmpty()
                            || q.date <= 0 || Adif.parseQsoDate(dayFmt.format(new Date(q.date))) <= 0) {
                        sum.skippedInvalidCount++;
                        continue;
                    }
                    QslCard view = q.toViewCard();
                    Map<String, String> f = Adif.toAdifFields(view, defaultCall, defaultGrid);
                    if (f.isEmpty()) {
                        sum.skippedInvalidCount++;
                        continue;
                    }
                    // 清除卡片私有方向与模板标记，按 QSO 日志的真实确认状态重写
                    f.remove("APP_QSLCR_CARDTYPE");
                    f.remove("QSL_RCVD");
                    f.remove("QSL_RCVD_VIA");
                    f.remove("QSL_SENT");
                    f.remove("QSL_SENT_VIA");
                    f.remove("QSLSDATE");
                    if (q.lotwRcvd) {
                        f.put("QSL_RCVD", "Y");
                        f.put("QSL_RCVD_VIA", "LOTW");
                    } else if (q.hasPaperReply()) {
                        f.put("QSL_RCVD", "Y");
                        f.put("QSL_RCVD_VIA", "CARD");
                    }
                    if (q.outCardSent) {
                        f.put("QSL_SENT", "Y");
                        f.put("QSL_SENT_VIA", "CARD");
                    }
                    if (q.name != null && q.name.trim().length() > 0) f.put("NAME", q.name.trim());
                    if (q.comment != null && q.comment.trim().length() > 0) f.put("COMMENT", q.comment.trim());

                    if (QsoTime.toAdif(view.timeOn).isEmpty()) sum.missingTimeCount++;
                    if (view.mode == null || view.mode.trim().isEmpty()) sum.missingModeCount++;
                    w.write(Adif.formatRecord(f));
                    sum.exportedCount++;
                }
            }
            w.flush();
        } finally {
            if (w != null) {
                try { w.close(); } catch (Exception ignored) {}
            } else if (os != null) {
                try { os.close(); } catch (Exception ignored) {}
            }
        }
        return sum;
    }

    /** 读取并解析 ADIF 文件（后台线程调用），不写数据库。 */
    public static ImportPreview previewFrom(Context ctx, Uri uri) {
        ImportPreview p = new ImportPreview();
        InputStream in = null;
        try {
            in = openInput(ctx, uri);
            Adif.ParseResult pr = Adif.parse(in);
            p.malformed = pr.malformed;
            for (Map<String, String> r : pr.records) {
                p.records.add(r);
                if (Adif.fromAdifFields(r, "", "", 0) != null) p.candidateCount++;
            }
        } catch (Exception e) {
            p.error = e.getMessage() != null ? e.getMessage() : e.toString();
        } finally {
            if (in != null) {
                try { in.close(); } catch (Exception ignored) {}
            }
        }
        return p;
    }

    /** 在单个事务内执行导入查重与合并（后台线程调用）。 */
    public static ImportSummary importRecords(Context ctx, List<Map<String, String>> records, int mode) {
        QslDb db = QslDb.get(ctx);
        return importRecords(ctx, db, records, mode);
    }

    public static ImportSummary importRecords(Context ctx, QslDb db, List<Map<String, String>> records, int mode) {
        ImportSummary sum = new ImportSummary();
        if (records == null || records.isEmpty()) return sum;
        String defaultCall = Defaults.stationCallsign(ctx);
        String defaultGrid = Defaults.myGrid(ctx);

        // 按 (type, 呼号大写) 分桶预索引现有卡片，避免 N*M 全表扫描；同批新插入的也放进桶里自动做文件内去重。
        Map<String, List<QslCard>> buckets = new HashMap<String, List<QslCard>>();
        for (QslCard ex : db.all()) {
            String k = bucketKey(ex.type, ex.callsign);
            List<QslCard> list = buckets.get(k);
            if (list == null) {
                list = new ArrayList<QslCard>();
                buckets.put(k, list);
            }
            list.add(ex);
        }

        final Map<Long, List<QsoItem>> allExtras = db.getAllExtraQsos();
        SQLiteDatabase sql = db.getWritableDatabase();
        sql.beginTransaction();
        try {
            for (Map<String, String> rec : records) {
                String qslRcvd = trimUpper(rec.get("QSL_RCVD"));
                String qslSent = trimUpper(rec.get("QSL_SENT"));
                boolean rcvdY = "Y".equals(qslRcvd);
                boolean sentY = "Y".equals(qslSent);
                boolean sentQ = "Q".equals(qslSent);

                String appType = trimUpper(rec.get("APP_QSLCR_CARDTYPE"));
                int targetType;
                if (mode == MODE_ALL_INCOMING) {
                    targetType = 0;
                } else if (mode == MODE_ALL_OUTGOING) {
                    targetType = 1;
                } else {
                    if ("IN".equals(appType)) targetType = 0;
                    else if ("OUT".equals(appType)) targetType = 1;
                    else if (rcvdY) targetType = 0;
                    else if (sentY || sentQ) targetType = 1;
                    else {
                        // 连呼号/日期都不全的统一算无效
                        QslCard probe = Adif.fromAdifFields(rec, defaultCall, defaultGrid, 0);
                        if (probe == null) sum.skippedInvalid++;
                        else sum.skippedNoQslMark++;
                        continue;
                    }
                }

                QslCard c = Adif.fromAdifFields(rec, defaultCall, defaultGrid, targetType);
                if (c == null) {
                    sum.skippedInvalid++;
                    continue;
                }

                if (targetType == 0) {
                    c.sent = false;
                    c.done = false;
                } else if (mode == MODE_ALL_OUTGOING) {
                    c.done = rcvdY;
                    c.sent = sentY || rcvdY;
                } else {
                    // MODE_AUTO 去卡分支：QSL_SENT=Y 已寄出，Q 待寄出；带 QSL_RCVD=Y（如本 App 导出的已回卡去卡）记已回卡
                    c.done = rcvdY;
                    c.sent = sentY || rcvdY;
                }

                if (targetType == 1 && c.sent) {
                    long qslsDate = Adif.parseQsoDate(rec.get("QSLSDATE"));
                    c.sentAt = qslsDate > 0 ? qslsDate : c.date;
                }

                String key = bucketKey(c.type, c.callsign);
                List<QslCard> bucket = buckets.get(key);
                if (bucket == null) {
                    bucket = new ArrayList<QslCard>();
                    buckets.put(key, bucket);
                }

                QslCard matched = null;
                boolean coveredByExtra = false;
                for (QslCard ex : bucket) {
                    if (QslDb.isSameQso(ex, c)) {
                        matched = ex;
                        break;
                    }
                    List<QsoItem> exs = allExtras.get(Long.valueOf(ex.id));
                    if (exs != null) {
                        for (QsoItem q : exs) {
                            if (QslDb.isSameQso(q.toViewCard(ex.callsign), c)) {
                                coveredByExtra = true;
                                break;
                            }
                        }
                    }
                    if (coveredByExtra) break;
                }

                if (matched == null && coveredByExtra) {
                    sum.skippedDup++;
                    continue;
                }

                if (matched == null) {
                    long id = db.insert(c);
                    c.id = id;
                    long now = System.currentTimeMillis();
                    c.created = now;
                    c.updated = now;
                    bucket.add(c);
                    sum.added++;
                } else {
                    if (mergeIntoExisting(matched, c)) {
                        db.update(matched);
                        sum.updated++;
                    } else {
                        sum.skippedDup++;
                    }
                }
            }
            sql.setTransactionSuccessful();
        } finally {
            sql.endTransaction();
        }
        sum.malformedIgnored = 0;
        return sum;
    }

    /** LoTW / eQSL 离线对账结果摘要（仅更新已有去卡回卡状态，绝不新建卡片）。 */
    public static final class ReconcileSummary {
        public int totalRecords;        // ADIF 文件内全部 QSO 记录数（不含残缺行）
        public int confirmedRecords;    // 标记已收到回卡（QSL_RCVD=Y/V）的记录数
        public int matchedUpdated;      // 本次成功新标为已回卡的去卡张数（去重后）
        public int alreadyDone;         // 匹配到去卡但原已是回卡状态，跳过的记录数
        public int unmatched;           // 已确认但未在本机去卡中找到对应通联的记录数
        public int skippedInvalid;      // 缺少有效呼号/日期跳过数
        public int malformedIgnored;    // 解析时被忽略的行数

        public String toReportText() {
            StringBuilder sb = new StringBuilder();
            sb.append("成功回填回卡：").append(matchedUpdated).append(" 张去卡\n");
            sb.append("已是回卡跳过：").append(alreadyDone).append(" 条\n");
            sb.append("未匹配去卡：").append(unmatched).append(" 条\n");
            if (skippedInvalid > 0 || malformedIgnored > 0) {
                sb.append("格式无效/残缺跳过：").append(skippedInvalid + malformedIgnored).append(" 条\n");
            }
            sb.append("\n本次只更新已有去卡的回卡状态，未新建任何卡片；照片、备注与原始寄出时间均已保留，操作前的自动安全备份已生成。");
            return sb.toString();
        }
    }

    /**
     * LoTW / eQSL .adi 离线对账回填（后台线程调用）。
     * 只认 QSL_RCVD=Y/V 的记录，按与导入去重一致的通联判定（呼号 + 兼容波段 + 同日或 UTC 时间差≤30 分钟，
     * 并覆盖多 QSO 合卡内的附加 QSO）匹配本机 type=1 且未回卡的去卡，单事务批量标为已回卡。
     * 绝不新建卡片、绝不覆盖照片/备注/已有 sentAt，已回卡记录不会倒退或重复计数。
     */
    public static ReconcileSummary reconcileConfirmedOutgoing(Context ctx, QslDb db, List<Map<String, String>> records) {
        ReconcileSummary sum = new ReconcileSummary();
        if (records == null || records.isEmpty()) return sum;
        String defaultCall = Defaults.stationCallsign(ctx);
        String defaultGrid = Defaults.myGrid(ctx);

        Map<String, List<QslCard>> buckets = new HashMap<String, List<QslCard>>();
        for (QslCard ex : db.all()) {
            if (ex.type != 1) continue; // 只针对去卡对账，绝不碰来卡
            String k = bucketKey(1, ex.callsign);
            List<QslCard> list = buckets.get(k);
            if (list == null) {
                list = new ArrayList<QslCard>();
                buckets.put(k, list);
            }
            list.add(ex);
        }
        final Map<Long, List<QsoItem>> allExtras = db.getAllExtraQsos();
        Set<Long> toMarkIds = new LinkedHashSet<Long>();

        for (Map<String, String> rec : records) {
            if (rec == null) continue;
            sum.totalRecords++;
            String qslRcvd = trimUpper(rec.get("QSL_RCVD"));
            if (!"Y".equals(qslRcvd) && !"V".equals(qslRcvd)) continue;
            sum.confirmedRecords++;

            QslCard probe = Adif.fromAdifFields(rec, defaultCall, defaultGrid, 1);
            if (probe == null || probe.callsign == null || probe.callsign.trim().isEmpty()) {
                sum.skippedInvalid++;
                continue;
            }

            List<QslCard> bucket = buckets.get(bucketKey(1, probe.callsign));
            QslCard matchedPending = null;
            boolean matchedAlreadyDone = false;
            if (bucket != null) {
                for (QslCard ex : bucket) {
                    if (matchesQsoOrExtra(ex, probe, allExtras)) {
                        if (!ex.done) {
                            matchedPending = ex;
                            break; // 优先标未回卡的；已回卡的留给后续轮次继续匹配其它卡
                        }
                        matchedAlreadyDone = true;
                    }
                }
            }
            if (matchedPending != null) {
                toMarkIds.add(Long.valueOf(matchedPending.id));
                matchedPending.done = true; // 同步内存状态，同文件后续重复确认计入 alreadyDone 不重复归账
            } else if (matchedAlreadyDone) {
                sum.alreadyDone++;
            } else {
                sum.unmatched++;
            }
        }

        if (!toMarkIds.isEmpty()) {
            sum.matchedUpdated = db.batchSetState(new ArrayList<Long>(toMarkIds), true, true);
        }
        return sum;
    }

    private static boolean matchesQsoOrExtra(QslCard ex, QslCard probe, Map<Long, List<QsoItem>> allExtras) {
        if (QslDb.isSameQso(ex, probe)) return true;
        List<QsoItem> exs = allExtras.get(Long.valueOf(ex.id));
        if (exs != null) {
            for (QsoItem q : exs) {
                if (q != null && QslDb.isSameQso(q.toViewCard(ex.callsign), probe)) return true;
            }
        }
        return false;
    }

    /** 只补空字段、状态只前进不倒退，绝不动照片、id、created 或已有非空内容。 */
    static boolean mergeIntoExisting(QslCard ex, QslCard in) {
        boolean changed = false;
        changed |= fillIfEmpty(ex, in);
        if (in.notes != null && !in.notes.isEmpty()
                && (ex.notes == null || ex.notes.trim().isEmpty())) {
            ex.notes = in.notes;
            changed = true;
        }
        if (in.sent && !ex.sent) {
            ex.sent = true;
            changed = true;
        }
        if (in.done && !ex.done) {
            ex.done = true;
            if (!ex.sent) ex.sent = true;
            changed = true;
        }
        if (ex.sent && (ex.sentAt <= 0) && in.sentAt > 0) {
            ex.sentAt = in.sentAt;
            changed = true;
        }
        if (changed) ex.updated = System.currentTimeMillis();
        return changed;
    }

    private static boolean fillIfEmpty(QslCard ex, QslCard in) {
        boolean ch = false;
        if (empty(ex.timeOn) && !empty(in.timeOn)) { ex.timeOn = in.timeOn; ch = true; }
        if (empty(ex.rstSent) && !empty(in.rstSent)) { ex.rstSent = in.rstSent; ch = true; }
        if (empty(ex.rstRcvd) && !empty(in.rstRcvd)) { ex.rstRcvd = in.rstRcvd; ch = true; }
        if (empty(ex.gridsquare) && !empty(in.gridsquare)) { ex.gridsquare = in.gridsquare; ch = true; }
        if (empty(ex.qth) && !empty(in.qth)) { ex.qth = in.qth; ch = true; }
        if (empty(ex.myCallsign) && !empty(in.myCallsign)) { ex.myCallsign = in.myCallsign; ch = true; }
        if (empty(ex.myGrid) && !empty(in.myGrid)) { ex.myGrid = in.myGrid; ch = true; }
        if (empty(ex.submode) && !empty(in.submode)) { ex.submode = in.submode; ch = true; }
        if (empty(ex.power) && !empty(in.power)) { ex.power = in.power; ch = true; }
        if (empty(ex.band) && !empty(in.band)) { ex.band = in.band; ch = true; }
        if (empty(ex.freq) && !empty(in.freq)) { ex.freq = in.freq; ch = true; }
        if (empty(ex.mode) && !empty(in.mode)) { ex.mode = in.mode; ch = true; }
        return ch;
    }

    private static boolean empty(String s) {
        return s == null || s.isEmpty();
    }

    private static String bucketKey(int type, String call) {
        return type + "|" + (call == null ? "" : call.trim().toUpperCase(Locale.US));
    }

    private static String trimUpper(String s) {
        return s == null ? "" : s.trim().toUpperCase(Locale.US);
    }

    private static InputStream openInput(Context ctx, Uri uri) throws IOException {
        if (uri == null) throw new IOException("未指定文件");
        if ("file".equals(uri.getScheme())) return new FileInputStream(uri.getPath());
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("无法打开所选文件");
        return in;
    }

    private static OutputStream openOutput(Context ctx, Uri uri) throws IOException {
        if (uri == null) throw new IOException("未指定保存位置");
        if ("file".equals(uri.getScheme())) return new FileOutputStream(uri.getPath(), false);
        OutputStream os = null;
        try {
            // "wt" 模式在覆盖已有同名文件时截断旧内容，防止文件尾部残留旧字节
            os = ctx.getContentResolver().openOutputStream(uri, "wt");
        } catch (Exception ignored) {
        }
        if (os == null) {
            try { os = ctx.getContentResolver().openOutputStream(uri, "w"); }
            catch (Exception e) { throw new IOException("无法写入所选位置：" + e.getMessage()); }
        }
        if (os == null) throw new IOException("无法写入所选位置");
        return os;
    }
}
