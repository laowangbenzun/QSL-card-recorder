package com.laowangbenzun.qslcard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.charset.Charset;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * ADIF 3.x 通联日志解析与格式化（纯 Java，无第三方依赖）。
 * 遵循 <字段名:字符长度[:类型]>值<EOR> 物理格式，<EOH> 结束文件头。
 */
public final class Adif {
    public static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    public static final int MAX_FIELD_LEN = 64 * 1024;
    public static final int MAX_RECORDS = 100000;

    private static final Set<String> HEADER_TAGS = new HashSet<String>(Arrays.asList(
            "ADIF_VER", "PROGRAMID", "PROGRAMVERSION", "CREATED_TIMESTAMP", "EOH",
            "USERDEF1", "USERDEF2", "USERDEF3", "USERDEF4", "USERDEF5",
            "APP_QSLCARDRECORDER"));

    private Adif() {
    }

    public static final class ParseResult {
        public final List<Map<String, String>> records = new ArrayList<Map<String, String>>();
        public boolean headerFound;
        public int malformed;
    }

    /** 解析输入流（自动识别 UTF-8/UTF-16 BOM 与 gzip 魔数压缩）。 */
    public static ParseResult parse(InputStream in) throws IOException {
        PushbackInputStream pin = new PushbackInputStream(in, 3);
        byte[] bom = new byte[3];
        int nBom = 0;
        while (nBom < 3) {
            int r = pin.read(bom, nBom, 3 - nBom);
            if (r < 0) break;
            nBom += r;
        }
        if (nBom > 0) pin.unread(bom, 0, nBom);

        InputStream body = pin;
        boolean gzip = nBom >= 2 && (bom[0] & 0xFF) == 0x1F && (bom[1] & 0xFF) == 0x8B;
        if (gzip) body = new GZIPInputStream(pin);

        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int total = 0;
        int r;
        while ((r = body.read(chunk)) != -1) {
            total += r;
            if (total > MAX_FILE_BYTES) throw new IOException("ADIF 文件超过 32MB 大小限制");
            buf.write(chunk, 0, r);
        }

        byte[] bytes = buf.toByteArray();
        String text;
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            text = new String(bytes, 2, bytes.length - 2, Charset.forName("UTF-16LE"));
        } else if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            text = new String(bytes, 2, bytes.length - 2, Charset.forName("UTF-16BE"));
        } else {
            int start = (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                    && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) ? 3 : 0;
            text = new String(bytes, start, bytes.length - start, Charset.forName("UTF-8"));
        }
        return parseText(text);
    }

    public static ParseResult parseText(String s) throws IOException {
        ParseResult res = new ParseResult();
        if (s == null) return res;

        boolean inHeader = true;
        Map<String, String> current = new LinkedHashMap<String, String>();
        boolean broken = false;
        int i = 0;
        int n = s.length();

        while (i < n) {
            int lt = s.indexOf('<', i);
            if (lt < 0) break;
            int gt = s.indexOf('>', lt + 1);
            if (gt < 0) {
                // 文件末尾残缺标签，不算一条完整有效记录
                if (!current.isEmpty() && !broken) res.malformed++;
                broken = true;
                break;
            }
            String tag = s.substring(lt + 1, gt).trim();
            String upper = tag.toUpperCase(Locale.US);
            String name = upper;
            String lenPart = null;
            int colon = tag.indexOf(':');
            if (colon >= 0) {
                name = tag.substring(0, colon).trim().toUpperCase(Locale.US);
                String rest = tag.substring(colon + 1);
                int colon2 = rest.indexOf(':');
                lenPart = (colon2 >= 0 ? rest.substring(0, colon2) : rest).trim();
            }

            if (name.length() == 0) {
                i = gt + 1;
                continue;
            }

            if ("EOH".equals(name)) {
                res.headerFound = true;
                inHeader = false;
                current.clear();
                broken = false;
                // EOH 也可能写成 <EOH:0>，正常推进即可
                int skip = lenPart != null ? parseIntSafe(lenPart) : 0;
                if (skip < 0) skip = 0;
                i = Math.min(n, gt + 1 + skip);
                continue;
            }

            if ("EOR".equals(name)) {
                if (inHeader) {
                    inHeader = false;
                } else if (!current.isEmpty()) {
                    if (broken) {
                        res.malformed++;
                    } else {
                        res.records.add(current);
                        if (res.records.size() > MAX_RECORDS) {
                            throw new IOException("ADIF 记录数超过 " + MAX_RECORDS + " 条上限");
                        }
                    }
                }
                current = new LinkedHashMap<String, String>();
                broken = false;
                i = gt + 1;
                continue;
            }

            // 兼容漏写 <EOH> 的文件：遇到非 header 标签自动进入记录区
            if (inHeader && !HEADER_TAGS.contains(name)) {
                inHeader = false;
            }
            if (inHeader) {
                // 跳过 header 字段内容
                int hlen = lenPart != null ? parseIntSafe(lenPart) : 0;
                if (hlen < 0 || hlen > MAX_FIELD_LEN || gt + 1 + hlen > n) {
                    i = gt + 1;
                } else {
                    i = gt + 1 + hlen;
                }
                continue;
            }

            if (lenPart == null || !lenPart.matches("[0-9]+")) {
                // 无长度标签（非 EOR/EOH）或非法长度：跳过该尖括号，不进入 value
                broken = true;
                res.malformed++;
                i = gt + 1;
                continue;
            }
            int len = parseIntSafe(lenPart);
            if (len < 0 || len > MAX_FIELD_LEN || (long) gt + 1 + len > n) {
                broken = true;
                res.malformed++;
                i = gt + 1;
                continue;
            }
            String value = s.substring(gt + 1, gt + 1 + len);
            current.put(name, cleanValue(value));
            i = gt + 1 + len;
        }

        // 容错：文件末尾漏写最后一个 <EOR> 时保留已读到的有效记录
        if (!inHeader && !current.isEmpty()) {
            if (broken) {
                res.malformed++;
            } else {
                res.records.add(current);
            }
        }
        return res;
    }

    private static int parseIntSafe(String s) {
        try {
            if (s.length() > 9) return Integer.MAX_VALUE;
            return Integer.parseInt(s);
        } catch (Exception e) {
            return -1;
        }
    }

    private static String cleanValue(String v) {
        if (v == null) return "";
        return v.replace('\r', ' ').replace('\n', ' ').trim();
    }

    public static String formatHeader() {
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("ADIF_VER", "3.1.4");
        h.put("PROGRAMID", "QSLCardRecorder");
        h.put("PROGRAMVERSION", "2.3");
        StringBuilder sb = new StringBuilder();
        sb.append("# Generated by QSL Card Recorder\n");
        for (Map.Entry<String, String> e : h.entrySet()) {
            sb.append(formatTag(e.getKey(), e.getValue())).append('\n');
        }
        sb.append("<EOH>\n\n");
        return sb.toString();
    }

    public static String formatTag(String name, String value) {
        String v = cleanValue(value);
        return "<" + name.toUpperCase(Locale.US) + ":" + v.length() + ">" + v;
    }

    public static String formatRecord(Map<String, String> fields) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : fields.entrySet()) {
            String v = e.getValue();
            if (v == null || v.isEmpty()) continue;
            sb.append(formatTag(e.getKey(), v)).append('\n');
        }
        sb.append("<EOR>\n\n");
        return sb.toString();
    }

    /** 把一张卡片导出为 ADIF 字段表（顺序固定便于阅读与对比）。 */
    public static Map<String, String> toAdifFields(QslCard c, String defaultCall, String defaultGrid) {
        Map<String, String> f = new LinkedHashMap<String, String>();
        String call = c.callsign == null ? "" : c.callsign.trim().toUpperCase(Locale.US);
        if (call.isEmpty()) return f;
        f.put("CALL", call);
        f.put("QSO_DATE", new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(c.date)));

        String to = QsoTime.toAdif(c.timeOn);
        if (!to.isEmpty()) f.put("TIME_ON", to);

        String freq = c.freq == null ? "" : c.freq.trim();
        boolean hasFreq = isNumeric(freq);
        if (hasFreq) f.put("FREQ", freq);

        String band = "";
        if (hasFreq) {
            String detected = BandPlan.bandForFreq(freq);
            if (!detected.isEmpty()) band = detected;
        }
        if (band.isEmpty() && c.band != null) {
            band = BandPlan.normalizeBand(c.band.replace(" ", ""));
        }
        if (!band.isEmpty()) f.put("BAND", band);

        String mode = c.mode == null ? "" : c.mode.trim().toUpperCase(Locale.US);
        String sub = c.submode == null ? "" : c.submode.trim().toUpperCase(Locale.US);
        if ("USB".equals(mode) || "LSB".equals(mode)) {
            f.put("MODE", "SSB");
            f.put("SUBMODE", mode);
        } else if (!mode.isEmpty()) {
            f.put("MODE", mode);
            if (!sub.isEmpty() && !sub.equals(mode)) f.put("SUBMODE", sub);
        }

        putIfNotEmpty(f, "RST_SENT", c.rstSent);
        putIfNotEmpty(f, "RST_RCVD", c.rstRcvd);
        if (c.gridsquare != null && !c.gridsquare.trim().isEmpty()) {
            f.put("GRIDSQUARE", c.gridsquare.trim().toUpperCase(Locale.US));
        }
        String myGrid = (c.myGrid != null && !c.myGrid.trim().isEmpty()) ? c.myGrid.trim() : safe(defaultGrid);
        if (!myGrid.isEmpty()) f.put("MY_GRIDSQUARE", myGrid.toUpperCase(Locale.US));

        putIfNotEmpty(f, "QTH", c.qth);
        String myCall = (c.myCallsign != null && !c.myCallsign.trim().isEmpty()) ? c.myCallsign.trim() : safe(defaultCall);
        if (!myCall.isEmpty()) f.put("MY_CALLSIGN", myCall.toUpperCase(Locale.US));
        putIfNotEmpty(f, "TX_PWR", c.power);
        putIfNotEmpty(f, "MY_RIG", c.rig);
        putIfNotEmpty(f, "MY_ANTENNA", c.antenna);

        SimpleDateFormat df = new SimpleDateFormat("yyyyMMdd", Locale.US);
        if (c.type == 0) {
            // 来卡：已收到对方纸质卡片
            f.put("QSL_RCVD", "Y");
            f.put("QSL_RCVD_VIA", "CARD");
            if (c.sent) {
                f.put("QSL_SENT", "Y");
                f.put("QSL_SENT_VIA", "CARD");
                if (c.sentAt > 0) f.put("QSLSDATE", df.format(new Date(c.sentAt)));
            }
        } else {
            // 去卡：区分已寄出(Y)与待寄出(Q)，纸质卡介质 CARD
            f.put("QSL_SENT", c.sent ? "Y" : "Q");
            f.put("QSL_SENT_VIA", "CARD");
            if (c.sent && c.sentAt > 0) f.put("QSLSDATE", df.format(new Date(c.sentAt)));
            if (c.done) {
                f.put("QSL_RCVD", "Y");
                f.put("QSL_RCVD_VIA", "CARD");
            }
        }
        putIfNotEmpty(f, "COMMENT", c.notes);
        // ADIF 规范允许 APP_ 前缀应用私有字段，第三方软件自动忽略；
        // 用于本 App 自身 ADIF 往返时精确区分原记录是来卡(IN)还是去卡(OUT)。
        f.put("APP_QSLCR_CARDTYPE", c.type == 0 ? "IN" : "OUT");
        return f;
    }

    /**
     * 把一条 ADIF 字段映射为卡片（呼号与日期无效时返回 null）。
     * type: 0 来卡 / 1 去卡；去卡 sent/done/sentAt 由导入策略在外层按 QSL_* 标记决定。
     */
    public static QslCard fromAdifFields(Map<String, String> f, String defaultCall, String defaultGrid, int type) {
        String call = f.get("CALL");
        if (call == null || call.trim().isEmpty()) return null;
        long date = parseQsoDate(f.get("QSO_DATE"));
        if (date <= 0) return null;

        QslCard c = new QslCard();
        c.callsign = call.trim().toUpperCase(Locale.US);
        c.date = date;
        c.type = type;

        String tRaw = f.get("TIME_ON");
        if (tRaw != null) {
            String t = tRaw.trim();
            if (t.length() >= 4) t = t.substring(0, 4);
            String norm = QsoTime.normalize(t);
            c.timeOn = (norm != null) ? norm : "";
        }

        String bandRaw = f.get("BAND");
        if (bandRaw != null && !bandRaw.trim().isEmpty()) {
            c.band = BandPlan.normalizeBand(bandRaw.replace(" ", ""));
        }
        String freq = f.get("FREQ");
        if (freq != null && isNumeric(freq.trim())) {
            c.freq = freq.trim();
            if (c.band.isEmpty()) c.band = BandPlan.bandForFreq(c.freq);
        }

        String m = f.get("MODE") != null ? f.get("MODE").trim().toUpperCase(Locale.US) : "";
        String sm = f.get("SUBMODE") != null ? f.get("SUBMODE").trim().toUpperCase(Locale.US) : "";
        if ("USB".equals(m) || "LSB".equals(m)) {
            c.mode = "SSB";
            c.submode = m;
        } else {
            c.mode = m;
            c.submode = (sm.equals(m) ? "" : sm);
        }
        if (c.mode.isEmpty() && ("USB".equals(c.submode) || "LSB".equals(c.submode))) {
            c.mode = "SSB";
        }

        c.rstSent = f.get("RST_SENT") != null ? f.get("RST_SENT").trim() : "";
        c.rstRcvd = f.get("RST_RCVD") != null ? f.get("RST_RCVD").trim() : "";
        c.gridsquare = f.get("GRIDSQUARE") != null ? f.get("GRIDSQUARE").trim().toUpperCase(Locale.US) : "";
        c.qth = f.get("QTH") != null ? f.get("QTH").trim() : "";
        String mc = f.get("MY_CALLSIGN");
        c.myCallsign = (mc != null && !mc.trim().isEmpty()) ? mc.trim().toUpperCase(Locale.US) : safe(defaultCall);
        String mg = f.get("MY_GRIDSQUARE");
        c.myGrid = (mg != null && !mg.trim().isEmpty()) ? mg.trim().toUpperCase(Locale.US) : safe(defaultGrid);

        String tx = f.get("TX_PWR");
        if (tx != null) {
            tx = tx.trim();
            if (isNumeric(tx)) c.power = tx;
        }
        String myRig = f.get("MY_RIG") != null ? f.get("MY_RIG").trim() : (f.get("RIG") != null ? f.get("RIG").trim() : "");
        if (myRig.length() > 0) c.rig = myRig.length() > 60 ? myRig.substring(0, 60) : myRig;
        String myAnt = f.get("MY_ANTENNA") != null ? f.get("MY_ANTENNA").trim() : (f.get("ANTENNA") != null ? f.get("ANTENNA").trim() : "");
        if (myAnt.length() > 0) c.antenna = myAnt.length() > 60 ? myAnt.substring(0, 60) : myAnt;
        c.notes = f.get("COMMENT") != null ? f.get("COMMENT").trim() : "";
        return c;
    }

    /** 解析 yyyyMMdd 为本地零点 epoch（严格校验 8 位与真实日历，范围 1970-01-01..2099-12-31）。 */
    public static long parseQsoDate(String raw) {
        if (raw == null) return 0L;
        String s = raw.trim();
        if (!s.matches("[0-9]{8}")) return 0L;
        int year = Integer.parseInt(s.substring(0, 4));
        if (year < 1970 || year > 2099) return 0L;
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.US);
        f.setLenient(false);
        ParsePosition pos = new ParsePosition(0);
        Date d = f.parse(s, pos);
        if (d == null || pos.getIndex() != s.length()) return 0L;
        return d.getTime();
    }

    private static boolean isNumeric(String s) {
        return s != null && s.matches("[0-9]+(\\.[0-9]+)?");
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static void putIfNotEmpty(Map<String, String> f, String k, String v) {
        if (v != null && !v.trim().isEmpty()) f.put(k, v.trim());
    }
}
