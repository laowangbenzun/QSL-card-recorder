package com.laowangbenzun.qslcard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地离线语音 QSO 规则解析器（纯 Java 标准库 + 纯 Java 波段/网格校验，无任何 Android 依赖）。
 * 职责：
 * 1) 离线/未填 Key/云端超时时的本地极速兜底解析；
 * 2) 云端 AI 结果回写前的本地合法性校验网（呼号格式、波段合法性、网格正则）。
 *
 * 设计要点：
 * - char[] 等长掩码：所有已识别的锚点片段（模式/波段/频率/RST/网格/后缀/口令）在原地改写为空格，
 *   保证索引不偏移，杜绝 RST「59」串进频率或呼号数字区；
 * - 中文谐音/NATO 双词表 + 两层束搜索（Beam Search，束宽固定）+ 呼号形态打分；
 * - 本方呼号剔除：与当前本方呼号一致的片段直接淘汰，绝不填进「对方呼号」。
 */
public final class VoiceQsoParser {

    /** 解析上下文提示（每次解析现场从表单读取，不写死）。 */
    // ===================== 设备 / 天线 / 功率 本地规则与清洗（本地与 AI 清洗共用） =====================

    /** 功率匹配：阿拉伯数字或中文数字 + 「瓦 / 瓦特 / W」单位（有明确单位才提取，绝不把频率或信号报告误当功率）。 */
    private static final Pattern P_POWER = Pattern.compile(
            "(?:(?<![A-Z0-9.])(\\d{1,4}(?:\\.\\d+)?)|(?<![A-Z])([零〇一二三四五六七八九十百千万两幺]{1,5}|零点[一二三四五六七八九]|点[一二三四五六七八九]|半))\\s*(瓦特|瓦|W)(?![A-Z0-9])",
            Pattern.CASE_INSENSITIVE);

    /** 定性功率描述（没有具体瓦数）：power 仍填纯数字空串，但描述要写入备注，避免「高功率」等信息丢失。 */
    private static final Pattern P_POWER_QUALITATIVE = Pattern.compile(
            "(?:最大功率|最小功率|中等功率|高功率|大功率|中功率|低功率|满功率|半功率|微功率|全功率)(?:发射|工作|通联)?");

    /** 「天线」在前的语序（如「天线八木」「天线玻璃钢」）：直接提取后面的类型词，区间连同「天线」前缀一并涂白。 */
    private static final Pattern P_ANT_PREFIX_TYPE = Pattern.compile(
            "天线(双段车载|车载双段|车载|双段|八木|拉杆|玻璃钢|基地|吸盘|手台|短波|倒V|正V|端馈|磁环|鱼竿)");

    /** 天线型号特征词（如 钻石 SG-7900、NL-770H、X30），前后非字母数字。 */
    private static final Pattern P_ANT_MODEL = Pattern.compile(
            "(?<![A-Z0-9])((?:钻石|八重洲)?\\s*(?:SG\\s*-?\\s*\\d{3,4}|NL\\s*-?\\s*\\d{3,4}[A-Z]?|X30|X50|X510)(?:\\s*天线)?)(?![A-Z0-9])",
            Pattern.CASE_INSENSITIVE);

    /** 常见天线类型词（强制带「天线」后缀，绝不抢「车载」等 /M 后缀口令）。 */
    private static final Pattern P_ANT_TYPE = Pattern.compile(
            "((?:双段车载|车载双段|车载|双段|八木|拉杆|玻璃钢|基地|吸盘|手台|短波|倒V|正V|端馈|磁环|鱼竿|室内|室外|GP)天线)");

    /** 天线引导词后接名称（如「天线是钻石SG7900」「天线用的是玻璃钢天线」）。 */
    private static final Pattern P_ANT_GUIDE = Pattern.compile(
            "(?:天线(?:名称)?(?:是|为|用的是|用|叫)|用的天线是|配的天线是|配的是天线)\\s*([\\u4e00-\\u9fa5A-Z0-9\\-]{2,14})",
            Pattern.CASE_INSENSITIVE);

    /** 通用「XX天线」短语（后续经 cleanAntennaName 剥掉引导虚词）。 */
    private static final Pattern P_ANT_CN = Pattern.compile("([\\u4e00-\\u9fa5]{2,8}天线)");

    /** 从任意文本本地提取天线名称（已清洗），未提及返回 ""。 */
    static String extractAntennaFromText(String text) {
        if (text == null || text.length() == 0) return "";
        return extractAntennaInNormalized(halfWidthUpper(RadioGearLexicon.normalizeText(text))).name;
    }

    private static final class AntMatch {
        final int start;
        final int end;
        final String name;
        AntMatch(int s, int e, String n) { start = s; end = e; name = n; }
    }

    private static AntMatch extractAntennaInNormalized(String s) {
        if (s == null || s.length() == 0) return new AntMatch(0, 0, "");
        Matcher m1 = P_ANT_GUIDE.matcher(s);
        if (m1.find()) {
            String name = cleanAntennaName(m1.group(1));
            if (name.length() > 0) return new AntMatch(m1.start(), m1.end(), name);
        }
        Matcher m0 = P_ANT_PREFIX_TYPE.matcher(s);
        if (m0.find()) {
            String name = cleanAntennaName(m0.group(1));
            if (name.length() > 0) return new AntMatch(m0.start(), m0.end(), name);
        }
        Matcher m2 = P_ANT_MODEL.matcher(s);
        if (m2.find()) {
            String name = cleanAntennaName(m2.group(1));
            if (name.length() > 0) return new AntMatch(m2.start(), m2.end(), name);
        }
        Matcher m3 = P_ANT_TYPE.matcher(s);
        if (m3.find()) {
            String name = cleanAntennaName(m3.group(1));
            if (name.length() > 0) return new AntMatch(m3.start(), m3.end(), name);
        }
        Matcher m4 = P_ANT_CN.matcher(s);
        while (m4.find()) {
            String name = cleanAntennaName(m4.group(1));
            if (name.length() > 0) return new AntMatch(m4.start(), m4.end(), name);
        }
        return new AntMatch(0, 0, "");
    }

    /** 清洗天线名称：剥掉「天线是 / 用的是 / 我的」等前缀与末尾「天线」后缀，统一为简洁名称；无法识别返回 ""。 */
    static String cleanAntennaName(String raw) {
        if (raw == null) return "";
        String t = raw.trim().replaceAll("\\s+", " ");
        String[] prefixes = {"天线是", "天线为", "天线叫", "天线", "用的是", "用的是", "我的", "配的是", "配的", "一根", "一个", "是", "用"};
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 8) {
            changed = false;
            for (int i = 0; i < prefixes.length; i++) {
                String p = prefixes[i];
                if (t.startsWith(p) && t.length() - p.length() >= 2) {
                    t = t.substring(p.length()).trim();
                    changed = true;
                    break;
                }
            }
        }
        if (t.endsWith("天线") && t.length() > 2) {
            t = t.substring(0, t.length() - 2).trim();
        }
        String[] stopWords = {"功率", "信号", "频率", "波段", "网格", "呼号", "备注"};
        for (int i = 0; i < stopWords.length; i++) {
            int pIdx = t.indexOf(stopWords[i]);
            if (pIdx > 0) t = t.substring(0, pIdx).trim();
        }
        t = t.trim();
        if (t.length() == 0) return "";
        if (t.matches("[0-9.]+")) return "";
        String[] invalid = {"这个", "那个", "什么", "天线", "一根", "一个", "我的", "的"};
        for (int i = 0; i < invalid.length; i++) {
            if (invalid[i].equals(t)) return "";
        }
        return t.length() > 40 ? t.substring(0, 40) : t;
    }

    /** 从文本本地提取明确说出的功率瓦数（纯数字字符串），未明确带「瓦/W」单位返回 ""。 */
    static String extractPowerFromText(String text) {
        if (text == null || text.length() == 0) return "";
        String norm = halfWidthUpper(RadioGearLexicon.normalizeText(text));
        Matcher m = P_POWER.matcher(norm);
        while (m.find()) {
            String numPart = m.group(1) != null ? m.group(1) : m.group(2);
            String w = parseWattsToNumberString(numPart);
            if (w.length() > 0) return w;
        }
        return "";
    }

    /** 清洗 AI 返回的功率字段（可能是 "10W"、"10瓦"、"十瓦"、"10" 等），统一转成纯数字字符串；超范围返回 ""。 */
    static String normalizePowerString(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.length() == 0) return "";
        t = t.replaceAll("(?i)瓦特|瓦|W", "").trim();
        return parseWattsToNumberString(t);
    }

    /** 从文本中提取定性功率描述（如「高功率发射」），未提到返回 ""。 */
    static String extractQualitativePowerFromText(String text) {
        if (text == null || text.length() == 0) return "";
        String norm = halfWidthUpper(RadioGearLexicon.normalizeText(text));
        Matcher m = P_POWER_QUALITATIVE.matcher(norm);
        if (m.find()) return m.group();
        return "";
    }

    /** 将定性功率描述追加到备注；备注已有同类描述时不重复，备注为空时直接作为备注。 */
    static String appendQualitativePowerNote(String comment, String phrase) {
        String c = comment == null ? "" : comment.trim();
        String p = phrase == null ? "" : phrase.trim();
        if (p.length() == 0) return c;
        if (extractQualitativePowerFromText(c).length() > 0) return c;
        return c.length() == 0 ? p : c + " " + p;
    }

    /** 把阿拉伯数字字符串或中文数字（含 半/零点X/点X/十点五）解析为 W 数值字符串（范围 0.05~5000W）。 */
    private static String parseWattsToNumberString(String rawNum) {
        if (rawNum == null) return "";
        String s = rawNum.trim();
        if (s.length() == 0) return "";
        double v = -1;
        try {
            if (s.equals("半")) {
                v = 0.5;
            } else if (s.startsWith("零点") || s.startsWith("点")) {
                String frac = s.startsWith("零点") ? s.substring(2) : s.substring(1);
                StringBuilder fb = new StringBuilder("0.");
                for (int i = 0; i < frac.length(); i++) {
                    int d = singleDigit(frac.charAt(i));
                    if (d < 0) return "";
                    fb.append(d);
                }
                v = Double.parseDouble(fb.toString());
            } else if (s.indexOf('点') >= 0) {
                int dot = s.indexOf('点');
                String ip = s.substring(0, dot);
                String fp = s.substring(dot + 1);
                int iv = parseChineseNumber(ip);
                if (iv <= 0) return "";
                StringBuilder fb = new StringBuilder(iv + ".");
                for (int i = 0; i < fp.length(); i++) {
                    int d = singleDigit(fp.charAt(i));
                    if (d < 0) return "";
                    fb.append(d);
                }
                v = Double.parseDouble(fb.toString());
            } else if (s.matches("[0-9]+(\\.[0-9]+)?")) {
                v = Double.parseDouble(s);
            } else {
                v = parseChineseNumber(s);
            }
        } catch (Exception e) {
            return "";
        }
        if (v < 0.05 || v > 5000) return "";
        if (Math.abs(v - Math.round(v)) < 1e-9) return String.valueOf(Math.round(v));
        return java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    public static final class Hints {
        public String ownCallsign = "";
        public String defaultBand = "20m";
        public String defaultFreq = "";
        public String defaultMode = "SSB";
        public String defaultRstSent = "59";
        public String defaultRstRcvd = "59";
    }

    private static final String CN_DIGIT = "零〇一二三四五六七八九幺两壹贰叁肆伍陆柒捌玖洞拐";
    private static final String CN_NUM = "零〇一二三四五六七八九十百千万两幺壹贰叁肆伍陆柒捌玖拾佰" + CN_DIGIT;
    private static final String NUM_ATOM = "(?:\\d{1,3}|[" + CN_NUM + "]{1,4})";

    private static final Pattern P_CLEAR = Pattern.compile("清空|重来|重说|重新来|取消这次|撤销这次");
    private static final Pattern P_SAVE = Pattern.compile("保存|入库|帮我记录|请记录|记录一下|记下来|记录|确认");
    private static final Pattern P_FILLER = Pattern.compile(
            "这里是|我是|这边是|对方呼号|呼号是|对方|呼号|请问|帮我|呼叫|电台|频率|那个|然后|就是|收到|谢谢|你好|哈喽"
                    + "|THISIS|THIS IS|HELLO|COPY THAT|GOOD");

    // 第 1 刀：模式
    private static final Pattern[] P_MODES = {
            Pattern.compile("单边带|上边带|下边带|唉嘶唉嘶逼"), // -> SSB
            Pattern.compile("摩尔斯|莫尔斯|等幅报|电报|手键|西打油"), // -> CW
            Pattern.compile("调频"),                          // -> FM
            Pattern.compile("调幅"),                          // -> AM
            Pattern.compile("(?<![A-Z0-9])FT\\s*8(?![A-Z0-9])|埃夫踢八|FT八"),
            Pattern.compile("(?<![A-Z0-9])FT\\s*4(?![A-Z0-9])|埃夫踢四|FT四"),
            Pattern.compile("(?<![A-Z0-9])SSB(?![A-Z0-9])"),
            Pattern.compile("(?<![A-Z0-9])CW(?![A-Z0-9])"),
            Pattern.compile("(?<![A-Z0-9])RTTY(?![A-Z0-9])|瑞提|热提"),
            Pattern.compile("(?<![A-Z0-9])FM(?![A-Z0-9])"),
            Pattern.compile("(?<![A-Z0-9])AM(?![A-Z0-9])"),
            Pattern.compile("(?<![A-Z0-9])PSK\\s*31(?![A-Z0-9])"),
            Pattern.compile("(?<![A-Z0-9])SSTV(?![A-Z0-9])"),
            Pattern.compile("(?<![A-Z0-9])JS\\s*8(?![A-Z0-9])")
    };
    private static final String[] MODE_VALUES = {
            "SSB", "CW", "FM", "AM", "FT8", "FT4", "SSB", "CW", "RTTY", "FM", "AM", "PSK31", "SSTV", "JS8"
    };
    private static final int[] P_MODE_TARGET = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13};

    // 波段：xxx 米 / 米数 或 厘米（70cm）
    private static final Pattern P_BAND = Pattern.compile(
            "([" + CN_NUM + "]{1,5}|\\d{1,3})\\s*(厘米|米|CM|M|波段)(?![A-Z])");
    // 频率：必须带小数点（避免把「20米」「59」当频率）
    private static final Pattern P_FREQ_ARABIC = Pattern.compile(
            "(?<![A-Z0-9.])(\\d{1,4}\\.\\d{1,4})\\s*(?:MHZ|兆赫|兆|麦)?(?![A-Z0-9.])");
    private static final Pattern P_FREQ_CN = Pattern.compile(
            "([" + CN_NUM + "]+)?点([" + CN_DIGIT + "]{1,4})(?:\\s*(?:兆赫|兆))?");

    // 信号报告
    private static final Pattern P_RST_PAIR = Pattern.compile(
            "(?:" + "信号报告|信号|报告|RST" + ")?\\s*(" + NUM_ATOM + ")\\s*(?:/|斜杠|杠|比给|比|划|拖)\\s*(" + NUM_ATOM + ")");
    private static final Pattern P_RST_LABEL = Pattern.compile(
            "(?:信号报告|信号强度|信号|报告|RST)\\s*(" + NUM_ATOM + ")(?:\\s+(" + NUM_ATOM + "))?");
    private static final Pattern P_RST_BARE_PAIR = Pattern.compile(
            "(?<![A-Z0-9])(\\d{2,3})\\s+(\\d{2,3})(?![A-Z0-9])");

    // 网格：前两位 A-R + 两位数字（可带 2 位子网格）
    private static final Pattern P_GRID = Pattern.compile(
            "(?<![A-Z0-9])([A-R]{2}\\d{2}(?:[A-X]{2})?)(?![A-Z0-9])");

    // 后缀（允许紧跟呼号字母如 BG4DXC/P，故左侧不限制字母；MM 须排在 M 前优先匹配）
    private static final Pattern P_SUFFIX = Pattern.compile(
            "/(MM|QRP|P|M|AM)(?![A-Z0-9])|斜杠\\s*(MM|QRP|P|M)|便携(?:式)?|车载|移动台|小功率");

    // 呼号合法形态校验（不含后缀部分）：前缀字母数字组合 + 1 位区号数字 + 1~4 位后缀字母，总长 3~7
    private static final Pattern P_CALL_BODY = Pattern.compile(
            "(?:[A-Z]{1,2}|[0-9][A-Z]|[A-Z][0-9])[0-9][A-Z]{1,4}|[0-9][A-Z]{1,3}[0-9]?[A-Z]?");

    // 词表
    private static final Map<String, List<Cand>> WORD_MAP = new HashMap<String, List<Cand>>();
    private static final Map<Character, List<Cand>> CHAR_MAP = new HashMap<Character, List<Cand>>();
    private static final Set<String> KNOWN_BANDS = new HashSet<String>(Arrays.asList(
            "160m", "80m", "60m", "40m", "30m", "20m", "17m", "15m", "12m", "10m", "6m", "2m", "70cm"));

    private static final class Cand {
        final String s;
        final double cost;
        Cand(String s, double cost) { this.s = s; this.cost = cost; }
    }

    private static void addWord(String key, String val, double cost) {
        List<Cand> list = WORD_MAP.get(key);
        if (list == null) { list = new ArrayList<Cand>(); WORD_MAP.put(key, list); }
        list.add(new Cand(val, cost));
    }

    private static void addChar(char key, String val, double cost) {
        List<Cand> list = CHAR_MAP.get(Character.valueOf(key));
        if (list == null) { list = new ArrayList<Cand>(); CHAR_MAP.put(Character.valueOf(key), list); }
        for (Cand c : list) if (c.s.equals(val)) return; // 已存在不重复
        list.add(new Cand(val, cost));
        // 按 cost 升序，保持每次取到的都是最可能的候选
        for (int i = list.size() - 1; i > 0; i--) {
            if (list.get(i - 1).cost <= list.get(i).cost) break;
            Cand tmp = list.get(i - 1); list.set(i - 1, list.get(i)); list.set(i, tmp);
        }
    }

    private static void addChars(String chars, String val, double cost) {
        for (int i = 0; i < chars.length(); i++) addChar(chars.charAt(i), val, cost + i * 0.01);
    }

    static {
        // 英文 NATO 全词
        String[] nato = {"ALPHA", "BRAVO", "CHARLIE", "DELTA", "ECHO", "FOXTROT", "GOLF", "HOTEL",
                "INDIA", "JULIETT", "JULIET", "KILO", "LIMA", "MIKE", "NOVEMBER", "OSCAR", "PAPA",
                "QUEBEC", "ROMEO", "SIERRA", "TANGO", "UNIFORM", "VICTOR", "WHISKEY", "XRAY", "YANKEE", "ZULU"};
        String[] natoCodes = {"A", "B", "C", "D", "E", "F", "G", "H",
                "I", "J", "J", "K", "L", "M", "N", "O", "P",
                "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z"};
        for (int i = 0; i < nato.length; i++) addWord(nato[i], natoCodes[i], 0.01);
        String[] enNums = {"ZERO", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "NINER"};
        String enVals = "01234567899";
        for (int i = 0; i < enNums.length; i++) addWord(enNums[i], String.valueOf(enVals.charAt(i)), 0.02);

        // 中文 NATO 音译与常见误听词（多字优先）
        addWord("阿尔法", "A", 0.03); addWord("阿尔发", "A", 0.03); addWord("阿发", "A", 0.05);
        addWord("布拉沃", "B", 0.03); addWord("布拉瓦", "B", 0.03); addWord("布拉伯", "B", 0.05); addWord("布啦沃", "B", 0.05);
        addWord("波浪", "B", 0.28);
        addWord("查理", "C", 0.03); addWord("查理斯", "C", 0.03); addWord("恰里", "C", 0.08);
        addWord("德尔塔", "D", 0.03); addWord("得尔塔", "D", 0.05); addWord("德塔", "D", 0.06);
        addWord("艾可", "E", 0.04); addWord("埃可", "E", 0.05); addWord("爱口", "E", 0.06); addWord("艾口", "E", 0.06);
        addWord("福克斯", "F", 0.04); addWord("狐步", "F", 0.08);
        addWord("高尔夫", "G", 0.03); addWord("高夫", "G", 0.08);
        addWord("爱尺", "H", 0.02); addWord("艾尺", "H", 0.02); addWord("哎尺", "H", 0.03); addWord("爱迟", "H", 0.04);
        addWord("侯特", "H", 0.08); addWord("酒店", "H", 0.15); addWord("侯特儿", "H", 0.12);
        addWord("印度", "I", 0.15); addWord("因地", "I", 0.14);
        addWord("朱丽叶", "J", 0.03); addWord("朱莉叶", "J", 0.03); addWord("茱丽叶", "J", 0.05); addWord("朱利叶", "J", 0.05);
        addWord("基洛", "K", 0.03); addWord("克洛", "K", 0.06);
        addWord("利马", "L", 0.04); addWord("里马", "L", 0.07);
        addWord("迈克", "M", 0.03); addWord("麦克", "M", 0.03); addWord("麦可", "M", 0.05);
        addWord("恩伯", "N", 0.08); addWord("那文伯", "N", 0.06); addWord("努文伯", "N", 0.08);
        addWord("奥斯卡", "O", 0.03); addWord("欧斯卡", "O", 0.06);
        addWord("帕帕", "P", 0.04); addWord("啪啪", "P", 0.09);
        addWord("魁北克", "Q", 0.03); addWord("丘北克", "Q", 0.05);
        addWord("罗密欧", "R", 0.03); addWord("肉密欧", "R", 0.07);
        addWord("塞拉", "S", 0.04); addWord("谢拉", "S", 0.04); addWord("色拉", "S", 0.09);
        addWord("探戈", "T", 0.03); addWord("贪戈", "T", 0.07);
        addWord("优尼佛", "U", 0.08); addWord("尤尼", "U", 0.06);
        addWord("维克多", "V", 0.03); addWord("维克托", "V", 0.03);
        addWord("威士忌", "W", 0.03); addWord("威士基", "W", 0.05);
        addWord("爱克斯", "X", 0.03); addWord("艾克斯", "X", 0.03); addWord("埃克斯", "X", 0.04);
        addWord("扬基", "Y", 0.05); addWord("洋基", "Y", 0.05);
        addWord("祖鲁", "Z", 0.03); addWord("泽德", "Z", 0.02); addWord("贼德", "Z", 0.03);
        addWord("达不溜", "W", 0.03); addWord("大不溜", "W", 0.03); addWord("打不溜", "W", 0.04);
        addWord("达布留", "W", 0.04); addWord("大布留", "W", 0.05);
        addWord("艾姆", "M", 0.03); addWord("爱慕", "M", 0.06); addWord("艾恩", "N", 0.03);
        addWord("艾斯", "S", 0.03); addWord("爱斯", "S", 0.04);
        addWord("艾福", "F", 0.03); addWord("爱抚", "F", 0.04);
        addWord("艾克", "K", 0.05); addWord("艾了", "L", 0.03); addWord("爱了", "L", 0.05);

        // 单字母 A–Z 中文谐音（按使用频率排列）
        addChars("爱诶欸哀埃挨", "A", 0.03);
        addChars("比逼笔闭碧壁币必毕彼鼻贝", "B", 0.03);
        addChars("西希溪吸稀惜熙", "C", 0.03); addChars("细戏洗", "C", 0.07);
        addChars("地弟第迪低滴帝敌底递", "D", 0.03);
        addChars("衣医依伊意易义亿艺翼毅异", "E", 0.04);
        addChars("福夫富付负复弗氟", "F", 0.07);
        addChars("鸡吉几机计极急集基", "G", 0.04); addChars("记", "G", 0.12);
        addChars("尺吃迟池驰", "H", 0.05);
        addChars("挨矮哎", "I", 0.07);
        addChars("勾沟狗构购", "J", 0.01);
        addChars("开凯尅克", "K", 0.05);
        addChars("乐勒了", "L", 0.08);
        addChars("姆母木目牧", "M", 0.06);
        addChars("恩嗯", "N", 0.07);
        addChars("欧哦喔偶", "O", 0.03);
        addChars("皮批劈匹疲啤", "P", 0.04);
        addChars("球秋丘求囚", "Q", 0.02);
        addChars("啊阿儿而耳尔", "R", 0.05);
        addChars("斯死思司丝私", "S", 0.05);
        addChars("踢梯替提体题蹄", "T", 0.02);
        addChars("油优游尤邮幽", "U", 0.01); addChars("有又由", "U", 0.05);
        addChars("微威为围维韦", "V", 0.07);
        addChars("叉", "X", 0.02);
        addChars("歪崴", "Y", 0.02); addChars("外", "Y", 0.09);
        addChars("泽贼资子紫字自", "Z", 0.06);

        // 数字字映射（注意「勾」优先归 J，「爱」优先归 A，同时给低优先级数字/字母备选）
        String[] dKeys = {"零〇洞", "一幺壹", "二两贰", "三叁", "四肆", "五伍", "六陆", "七柒拐", "八捌", "九玖"};
        for (int d = 0; d < 10; d++) {
            for (int k = 0; k < dKeys[d].length(); k++) addChar(dKeys[d].charAt(k), String.valueOf(d), 0.02);
        }
        // 多义字的次优候选（依靠呼号结构打分决胜）
        addChar('爱', "I", 0.14); addChar('爱', "2", 0.24);
        addChar('一', "E", 0.28); addChar('幺', "E", 0.32);
        addChar('二', "R", 0.14); addChar('两', "R", 0.16);
        addChar('四', "S", 0.26);
        addChar('九', "J", 0.26);
        addChar('儿', "R", 0.04);
        addChar('尔', "R", 0.05);
        addChar('比', "B", 0.02);
    }

    private VoiceQsoParser() {
    }

    /**
     * 判断候选呼号是否与「本方呼号」属于同一台（精确相等，或因 ASR 把字母解释法听错一字造成的近形错版）。
     * 规则保守：前缀字母与数字区号必须完全一致，后缀 Levenshtein 距离 ≤ 1 且较长后缀长度 ≥ 3（如 TGU 与 TJU），
     * 或非标准呼号结构下整体长度 ≥ 5 且数字区号序列完全相同、Levenshtein 距离 ≤ 1。
     */
    public static boolean isNearOwnCallsign(String candidate, String ownCallsign) {
        String cb = stripSuffixUpper(candidate).replace(" ", "");
        String ob = stripSuffixUpper(ownCallsign).replace(" ", "");
        if (cb.length() == 0 || ob.length() == 0) return false;
        if (cb.equals(ob)) return true;
        java.util.regex.Matcher mc = java.util.regex.Pattern.compile("^([A-Z]{1,3})([0-9])([A-Z]{1,4})$").matcher(cb);
        java.util.regex.Matcher mo = java.util.regex.Pattern.compile("^([A-Z]{1,3})([0-9])([A-Z]{1,4})$").matcher(ob);
        if (mc.matches() && mo.matches()) {
            if (!mc.group(1).equals(mo.group(1)) || !mc.group(2).equals(mo.group(2))) return false;
            String sa = mc.group(3);
            String sb = mo.group(3);
            if (Math.min(sa.length(), sb.length()) < 2) return false;
            if (Math.max(sa.length(), sb.length()) < 3) return false;
            return levenshtein(sa, sb) <= 1;
        }
        if (cb.length() < 5 || ob.length() < 5) return false;
        StringBuilder da = new StringBuilder(), db = new StringBuilder();
        for (int i = 0; i < cb.length(); i++) if (Character.isDigit(cb.charAt(i))) da.append(cb.charAt(i));
        for (int i = 0; i < ob.length(); i++) if (Character.isDigit(ob.charAt(i))) db.append(ob.charAt(i));
        if (!da.toString().equals(db.toString()) || da.length() == 0) return false;
        return levenshtein(cb, ob) <= 1;
    }

    private static int levenshtein(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1);
                d[i][j] = Math.min(v, d[i - 1][j - 1] + cost);
            }
        }
        return d[a.length()][b.length()];
    }

    /** 判断一段呼号（可含 /P 等后缀）是否符合业余电台呼号基本形态。 */
    public static boolean isPlausibleCallsign(String raw) {
        if (raw == null) return false;
        String s = raw.trim().toUpperCase(Locale.US).replace(" ", "");
        if (s.length() == 0 || s.startsWith("/") || s.endsWith("/")) return false;
        if (RadioGearLexicon.isExactGearToken(s)) return false; // 设备型号（如 UVK6）不当呼号
        String body = s;
        int slash = s.indexOf('/');
        if (slash >= 0) {
            if (s.indexOf('/', slash + 1) >= 0) return false;
            String suf = s.substring(slash + 1);
            if (!suf.matches("[A-Z0-9]{1,4}")) return false;
            body = s.substring(0, slash);
        }
        if (body.length() < 3 || body.length() > 7) return false;
        // 主体必须包含且仅包含 1 个区号数字（业余电台呼号主体通常只有一个数字区号），以字母结尾或有合法字母段
        int digits = 0;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c >= '0' && c <= '9') digits++;
            else if (c < 'A' || c > 'Z') return false;
        }
        if (digits != 1) return false;
        // 末位必须是字母（业余呼号主体以字母后缀结尾）
        char last = body.charAt(body.length() - 1);
        if (last < 'A' || last > 'Z') return false;
        return true;
    }

    private static double callsignShapeScore(String call) {
        if (!isPlausibleCallsign(call)) return 0.0;
        String body = call;
        int slash = call.indexOf('/');
        if (slash >= 0) body = call.substring(0, slash);
        double score = 0.5;
        // 经典结构：1~2 字母前缀 + 数字 + 1~3 字母后缀
        if (body.matches("[A-Z]{1,2}[0-9][A-Z]{1,3}")) score = 1.0;
        else if (body.matches("[A-Z]{1,3}[0-9][A-Z]{1,4}")) score = 0.88;
        else if (body.matches("[0-9][A-Z][0-9][A-Z]{1,4}")) score = 0.86; // 如 4X1 / 3D2 类前缀数字开头
        else score = 0.72;
        int bl = body.length();
        if (bl >= 4 && bl <= 6) score += 0.05;
        if (slash > 0) score += 0.02;
        return Math.min(1.0, score);
    }

    // ===================== 中文数字解析 =====================

    private static int singleDigit(char c) {
        switch (c) {
            case '零': case '〇': case '洞': return 0;
            case '一': case '幺': case '壹': return 1;
            case '二': case '两': case '贰': return 2;
            case '三': case '叁': return 3;
            case '四': case '肆': return 4;
            case '五': case '伍': return 5;
            case '六': case '陆': return 6;
            case '七': case '柒': case '拐': return 7;
            case '八': case '捌': return 8;
            case '九': case '玖': return 9;
            default: return -1;
        }
    }

    /** 支持「十四」「四百三十八」「五九」（59）「五九九」（599）；非法返回 -1。 */
    static int parseChineseNumber(String s) {
        if (s == null || s.length() == 0) return -1;
        String t = s.trim();
        if (t.matches("\\d+")) {
            try { return Integer.parseInt(t); } catch (Exception e) { return -1; }
        }
        if (t.indexOf('十') >= 0 || t.indexOf('拾') >= 0 || t.indexOf('百') >= 0 || t.indexOf('佰') >= 0) {
            int result = 0, cur = 0;
            for (int i = 0; i < t.length(); i++) {
                char c = t.charAt(i);
                int d = singleDigit(c);
                if (d >= 0) { cur = d; continue; }
                if (c == '十' || c == '拾') { result += (cur == 0 ? 1 : cur) * 10; cur = 0; }
                else if (c == '百' || c == '佰') { result += (cur == 0 ? 1 : cur) * 100; cur = 0; }
                else return -1;
            }
            return result + cur;
        }
        int v = 0;
        for (int i = 0; i < t.length(); i++) {
            int d = singleDigit(t.charAt(i));
            if (d < 0) return -1;
            v = v * 10 + d;
            if (v > 99999) return -1;
        }
        return v;
    }

    private static String halfWidthUpper(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\u3000') { sb.append(' '); continue; }
            if (c >= '\uFF01' && c <= '\uFF5E') c = (char) (c - 0xFEE0);
            if (c >= 'a' && c <= 'z') c = (char) (c - 32);
            // 非字母数字/点/斜杠/减号/汉字/英文空格 的杂标点转为空格（等长替换！）
            boolean keep = (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '/' || c == '-' || c == ' ' || (c >= 0x4E00 && c <= 0x9FFF);
            sb.append(keep ? c : ' ');
        }
        return sb.toString();
    }

    private static void blankRange(char[] mask, int start, int end) {
        for (int i = Math.max(0, start); i < end && i < mask.length; i++) mask[i] = ' ';
    }

    private static boolean isPlausibleRst(int v) {
        return (v >= 11 && v <= 59) || (v >= 111 && v <= 599);
    }

    private static String cleanFreqFormat(String f) {
        if (f == null) return "";
        String s = f.trim();
        while (s.startsWith("0") && s.length() > 1 && s.charAt(1) != '.') s = s.substring(1);
        // 去掉末尾多余小数零但保留至少两位小数（如 14.270 保留 14.27 或 14.270 均可；保留原样，只去掉末尾无意义冗余）
        return s;
    }

    private static String decimalPlacesNormalize(String fracStr) {
        // 小数点后逐字转出的数字原样保留（如 074 保留前导零）；去掉尾部多余的零但最多保留 3 位有效小数
        String s = fracStr;
        while (s.length() > 3 && s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.length() > 1 && s.endsWith("0") && s.length() <= 3) {
            // 如 270 -> 27（14.270 与 14.27 等价，保留原样更稳，此处不动）
        }
        return s;
    }

    // ===================== 主入口：本地规则解析 =====================

    public static VoiceQsoResult parse(String raw, Hints hints) {
        VoiceQsoResult r = new VoiceQsoResult();
        r.rawText = raw == null ? "" : raw;
        r.source = "LOCAL";
        if (raw == null || raw.trim().length() == 0) return r;
        Hints h = hints != null ? hints : new Hints();

        String gearNormText = RadioGearLexicon.normalizeText(raw);
        String norm = halfWidthUpper(gearNormText);
        char[] mask = norm.toCharArray();

        // 0. 命令词
        Matcher mc = P_CLEAR.matcher(new String(mask));
        while (mc.find()) { r.clearCommand = true; blankRange(mask, mc.start(), mc.end()); }
        Matcher ms = P_SAVE.matcher(new String(mask));
        while (ms.find()) { r.saveCommand = true; blankRange(mask, ms.start(), ms.end()); }
        if (r.clearCommand) r.saveCommand = false;

        // 1. 模式
        for (int i = 0; i < P_MODES.length; i++) {
            String targetVal = MODE_VALUES[P_MODE_TARGET[i]];
            Matcher m = P_MODES[i].matcher(new String(mask));
            while (m.find()) {
                if (r.mode.length() == 0) r.mode = targetVal;
                blankRange(mask, m.start(), m.end());
            }
        }

        // 2. 波段
        String parsedBand = "";
        Matcher mb = P_BAND.matcher(new String(mask));
        while (mb.find()) {
            String numTxt = mb.group(1);
            String unit = mb.group(2);
            int n = parseChineseNumber(numTxt);
            if (n <= 0) continue;
            String b = "";
            if (unit.equals("厘米") || unit.equalsIgnoreCase("CM")) {
                if (n == 70 || n == 75) b = "70cm";
            } else {
                // 「波段」或「米」
                b = BandPlan.normalizeBand(String.valueOf(n));
            }
            if (KNOWN_BANDS.contains(b)) {
                if (parsedBand.length() == 0) parsedBand = b;
                blankRange(mask, mb.start(), mb.end());
            }
        }
        if (parsedBand.length() > 0) r.band = parsedBand;

        // 3. 频率（阿拉伯小数 or 中文点读）
        String freq = "";
        Matcher mfa = P_FREQ_ARABIC.matcher(new String(mask));
        while (mfa.find()) {
            String f = mfa.group(1);
            double dv = parseDoubleSafe(f);
            String bDet = BandPlan.bandForFreq(f);
            boolean hasUnit = mfa.end(1) < mfa.end() && new String(mask, mfa.end(1), mfa.end() - mfa.end(1)).trim().length() > 0;
            if (dv > 0 && dv < 1000 && (bDet.length() > 0 || hasUnit)) {
                if (freq.length() == 0) freq = cleanFreqFormat(f);
                blankRange(mask, mfa.start(), mfa.end());
            }
        }
        if (freq.length() == 0) {
            Matcher mfc = P_FREQ_CN.matcher(new String(mask));
            while (mfc.find()) {
                String intPart = mfc.group(1);
                String fracPart = mfc.group(2);
                StringBuilder fb = new StringBuilder();
                for (int k = 0; k < fracPart.length(); k++) {
                    int d = singleDigit(fracPart.charAt(k));
                    if (d < 0) break;
                    fb.append(d);
                }
                if (fb.length() == 0) continue;
                String f = null;
                if (intPart != null && intPart.trim().length() > 0) {
                    int iv = parseChineseNumber(intPart);
                    if (iv > 0) f = iv + "." + decimalPlacesNormalize(fb.toString());
                } else {
                    // 省略整数部分（如「点二七」）：用当前已知波段或默认波段参考频率的整数部分补齐
                    String refBand = r.band.length() > 0 ? r.band
                            : (h.defaultBand != null && h.defaultBand.length() > 0 ? h.defaultBand : "20m");
                    String refFreq = BandPlan.referenceFreqForBand(refBand);
                    String intRef = refFreq.length() > 0 ? refFreq.split("\\.")[0] : "14";
                    f = intRef + "." + decimalPlacesNormalize(fb.toString());
                }
                if (f != null) {
                    String bf = BandPlan.bandForFreq(f);
                    int endIdx = Math.min(mask.length, mfc.end() + 3);
                    String txtAfter = endIdx > mfc.end() ? new String(mask, mfc.end(), endIdx - mfc.end()) : "";
                    if (bf.length() > 0 || txtAfter.startsWith("兆")) {
                        if (freq.length() == 0) freq = cleanFreqFormat(f);
                        blankRange(mask, mfc.start(), mfc.end());
                    }
                }
            }
        }
        if (freq.length() > 0) {
            r.freq = freq;
            String bf = BandPlan.bandForFreq(freq);
            if (bf.length() > 0) r.band = bf; // 频率优先反推波段，保持表单频率波段一致
        }

        // 4. RST 信号报告
        Matcher mrp = P_RST_PAIR.matcher(new String(mask));
        while (mrp.find()) {
            int v1 = parseChineseNumber(mrp.group(1));
            int v2 = parseChineseNumber(mrp.group(2));
            if (isPlausibleRst(v1) && isPlausibleRst(v2)) {
                if (r.rstSent.length() == 0) { r.rstSent = String.valueOf(v1); r.rstRcvd = String.valueOf(v2); }
                blankRange(mask, mrp.start(), mrp.end());
            }
        }
        Matcher mrl = P_RST_LABEL.matcher(new String(mask));
        while (mrl.find()) {
            int v1 = parseChineseNumber(mrl.group(1));
            int v2 = mrl.group(2) != null ? parseChineseNumber(mrl.group(2)) : v1;
            if (isPlausibleRst(v1) && isPlausibleRst(v2)) {
                if (r.rstSent.length() == 0) { r.rstSent = String.valueOf(v1); r.rstRcvd = String.valueOf(v2); }
                blankRange(mask, mrl.start(), mrl.end());
            }
        }
        // 独立词裸中文五九（前后空白分隔，避免误伤呼号内字符）
        Matcher mcnBare = Pattern.compile("(^|\\s)五九(?=\\s|$)").matcher(new String(mask));
        while (mcnBare.find()) {
            int vStart = mcnBare.start() + (mcnBare.group(1).length());
            if (r.rstSent.length() == 0) { r.rstSent = "59"; r.rstRcvd = "59"; }
            blankRange(mask, vStart, mcnBare.end());
        }
        if (r.rstSent.length() == 0) {
            Matcher mrb = P_RST_BARE_PAIR.matcher(new String(mask));
            while (mrb.find()) {
                int v1 = parseChineseNumber(mrb.group(1));
                int v2 = parseChineseNumber(mrb.group(2));
                if (v1 <= 59 && v2 <= 59 && v1 >= 11 && v2 >= 11) {
                    r.rstSent = String.valueOf(v1);
                    r.rstRcvd = String.valueOf(v2);
                    blankRange(mask, mrb.start(), mrb.end());
                    break;
                }
            }
        }

        // 5. 网格（先于后缀与呼号剥离）
        Matcher mg = P_GRID.matcher(new String(mask));
        while (mg.find()) {
            String g = GridLocator.normalize(mg.group(1));
            if (g != null && g.length() >= 4) {
                if (r.grid.length() == 0) r.grid = g;
                blankRange(mask, mg.start(), mg.end());
            }
        }

        // 5.5 设备名称（rig）、天线名称（antenna）、发射功率（power）——先提取涂白，避免型号/功率干扰呼号段拼接
        String gearText = RadioGearLexicon.extractGearSummary(gearNormText);
        if (gearText.length() > 0) {
            r.rig = gearText.length() > 40 ? gearText.substring(0, 40) : gearText;
        }
        RadioGearLexicon.maskGearRegions(gearNormText, mask);

        Matcher mpw = P_POWER.matcher(new String(mask));
        while (mpw.find()) {
            String numPart = mpw.group(1) != null ? mpw.group(1) : mpw.group(2);
            String w = parseWattsToNumberString(numPart);
            if (w.length() > 0) {
                boolean sameAsFreq = false;
                try { sameAsFreq = r.freq.length() > 0 && Math.abs(Double.parseDouble(w) - Double.parseDouble(r.freq)) < 1e-6; }
                catch (Exception ignored) { }
                if (!sameAsFreq && r.power.length() == 0) r.power = w;
            }
            blankRange(mask, mpw.start(), mpw.end());
        }
        // 只说「高功率 / 满功率」等定性描述、没有具体瓦数时：power 保持空串，描述放备注，避免丢弃
        String qualitativePower = extractQualitativePowerFromText(norm);
        if (qualitativePower.length() > 0) {
            r.comment = appendQualitativePowerNote(r.comment, qualitativePower);
            Matcher mqp = P_POWER_QUALITATIVE.matcher(new String(mask));
            while (mqp.find()) blankRange(mask, mqp.start(), mqp.end());
        }

        AntMatch am = extractAntennaInNormalized(new String(mask));
        if (am.name.length() > 0) {
            r.antenna = am.name;
            blankRange(mask, am.start, am.end);
        }

        // 6. 后缀
        String suffix = "";
        Matcher msuf = P_SUFFIX.matcher(new String(mask));
        while (msuf.find()) {
            String rawM = msuf.group(0).toUpperCase(Locale.US);
            String s = "";
            if (rawM.indexOf('/') == 0 && msuf.group(1) != null) s = "/" + msuf.group(1);
            else if (msuf.group(2) != null) s = "/" + msuf.group(2);
            else if (rawM.contains("P") || rawM.contains("便")) s = "/P";
            else if (rawM.contains("车") || rawM.contains("移")) s = "/M";
            else if (rawM.contains("QRP") || rawM.contains("小")) s = "/QRP";
            else if (rawM.contains("MM")) s = "/MM";
            if (suffix.length() == 0) suffix = s;
            blankRange(mask, msuf.start(), msuf.end());
        }

        // 7. 虚词/引导语清理（等长掩码）——英文 THIS IS 已经在 halfWidth 中转成空格分隔
        Matcher mf = P_FILLER.matcher(new String(mask));
        while (mf.find()) blankRange(mask, mf.start(), mf.end());
        // 清理英文常用连接虚词单词边界（THIS / IS / DE / CQ / OVER 等单独 token 在分词后跳过）

        // 8. 分词 + 按不可解码词/强分隔词切段，段内束搜索拼接呼号
        String remain = new String(mask).trim();
        List<String> segs = segmentTokens(remain);

        final String ownBody = stripSuffixUpper(h.ownCallsign);
        List<ScoredCall> pool = new ArrayList<ScoredCall>();
        List<String> nearOwnPool = new ArrayList<String>();
        Set<String> seen = new HashSet<String>();

        for (String seg : segs) {
            List<Cand> segCands = decodeSegment(seg);
            for (Cand c : segCands) {
                String cand = c.s;
                if (suffix.length() > 0 && cand.indexOf('/') < 0) cand = cand + suffix;
                String body = stripSuffixUpper(cand);
                if (ownBody.length() > 0 && body.equals(ownBody)) continue; // 精确等于本方呼号：彻底剔除
                if (ownBody.length() > 0 && isNearOwnCallsign(body, ownBody)) {
                    if (!nearOwnPool.contains(body) && nearOwnPool.size() < 3) nearOwnPool.add(body);
                    continue;
                }
                double shape = callsignShapeScore(cand);
                if (shape <= 0) continue;
                double finalScore = shape * 1.2 - c.cost;
                String key = cand;
                if (!seen.add(key)) continue;
                pool.add(new ScoredCall(cand, finalScore, shape));
            }
        }

        final Comparator<ScoredCall> cmp = new Comparator<ScoredCall>() {
            public int compare(ScoredCall a, ScoredCall b) {
                if (a.score > b.score + 1e-6) return -1;
                if (a.score < b.score - 1e-6) return 1;
                return 0;
            }
        };
        java.util.Collections.sort(pool, cmp);

        List<String> good = new ArrayList<String>();
        for (ScoredCall sc : pool) {
            if (sc.shape < 0.5) continue;
            if (!good.contains(sc.call)) good.add(sc.call);
            if (good.size() >= 4) break;
        }
        if (good.size() > 0) {
            r.call = good.get(0);
            for (int i = 1; i < good.size() && r.altCalls.size() < 3; i++) {
                r.altCalls.add(good.get(i));
            }
        }

        for (int i = 0; i < nearOwnPool.size() && r.altCalls.size() < 3; i++) {
            if (!r.altCalls.contains(nearOwnPool.get(i))) r.altCalls.add(nearOwnPool.get(i));
        }
        if (nearOwnPool.size() > 0) {
            r.note = "候选「" + nearOwnPool.get(0) + "」与本方 " + ownBody + " 相近，已放入备选防误填";
        }

        // 默认兜底说明（不强行填默认值进结果，由填表逻辑决定是否用表单当前值）
        return r;
    }

    private static String stripSuffixUpper(String s) {
        if (s == null) return "";
        String t = s.trim().toUpperCase(Locale.US);
        int i = t.indexOf('/');
        return i >= 0 ? t.substring(0, i) : t;
    }

    private static double parseDoubleSafe(String s) {
        try { return Double.parseDouble(s); } catch (Exception e) { return -1; }
    }

    private static final Set<String> SEG_BREAK_WORDS = new HashSet<String>(Arrays.asList(
            "THIS", "IS", "DE", "HELLO", "CQ", "QRZ", "OVER", "OK", "HI", "COPY", "THANKS", "THANK", "TO"));

    private static List<String> segmentTokens(String remain) {
        List<String> segs = new ArrayList<String>();
        if (remain == null || remain.trim().length() == 0) return segs;
        // 被剥离的锚点/口令/虚词留下的 >=2 连续空格是天然停顿或参数边界，先切开防止跨参数串台
        String[] blocks = remain.trim().split("\\s{2,}");
        for (String block : blocks) {
            if (block == null || block.trim().length() == 0) continue;
            String[] toks = block.trim().split("\\s+");
            StringBuilder cur = new StringBuilder();
            for (String t : toks) {
                if (t.length() == 0) continue;
                if (SEG_BREAK_WORDS.contains(t)) {
                    if (cur.length() > 0) { segs.add(cur.toString()); cur.setLength(0); }
                    continue;
                }
                if (cur.length() > 0) cur.append(' ');
                cur.append(t);
            }
            if (cur.length() > 0) segs.add(cur.toString());
        }
        return segs;
    }

    private static final class ScoredCall {
        final String call; final double score; final double shape;
        ScoredCall(String c, double s, double sh) { call = c; score = s; shape = sh; }
    }

    /** 对单个段内 token 序列做束搜索拼接（如 [比尺, 六, 踢, 勾, 油] -> BH6TJU）。 */
    private static List<Cand> decodeSegment(String seg) {
        String[] toks = seg.split("\\s+");
        // 先把各 token 转成候选片段；完全无谐音候选的独立虚词 token 直接丢弃（不切断前后拼接）
        List<List<Cand>> all = new ArrayList<List<Cand>>();
        for (String t : toks) {
            List<Cand> tc = tokenCandidates(t);
            if (tc == null || tc.size() == 0) {
                // 若 token 含字母数字但无法识别（如长英文乱词），视为段落内断开标记
                if (t.matches(".*[A-Z0-9].*") && !t.matches("[A-Z]") && !t.matches("\\d")) {
                    // 长英文单词非 NATO 不强行断（可能是助词英文），中文不可识别则忽略
                    continue;
                }
                continue;
            }
            all.add(tc);
        }
        if (all.size() == 0) return new ArrayList<Cand>();

        List<Cand> beam = new ArrayList<Cand>();
        beam.add(new Cand("", 0));
        for (int i = 0; i < all.size(); i++) {
            List<Cand> next = new ArrayList<Cand>();
            for (Cand prefix : beam) {
                for (Cand c : all.get(i)) {
                    String joined = prefix.s + c.s;
                    if (joined.length() > 14) continue;
                    next.add(new Cand(joined, prefix.cost + c.cost));
                    if (next.size() > 80) break;
                }
                if (next.size() > 80) break;
            }
            // 按累计 cost 排序截断束宽 10
            java.util.Collections.sort(next, new Comparator<Cand>() {
                public int compare(Cand a, Cand b) {
                    if (a.cost < b.cost - 1e-6) return -1;
                    if (a.cost > b.cost + 1e-6) return 1;
                    return 0;
                }
            });
            List<Cand> trimmed = new ArrayList<Cand>();
            Set<String> uniq = new HashSet<String>();
            for (Cand c : next) {
                if (uniq.add(c.s)) {
                    trimmed.add(c);
                    if (trimmed.size() >= 10) break;
                }
            }
            beam = trimmed;
        }
        // 局部保底候选：段内若混有少量未剥离噪声，单 token 或相邻两 token 的干净片段仍可召回
        List<Cand> merged = new ArrayList<Cand>(beam);
        Set<String> have = new HashSet<String>();
        for (Cand c : beam) have.add(c.s);
        for (int i = 0; i < all.size(); i++) {
            String s0 = all.get(i).get(0).s;
            addLocalCand(merged, have, s0, all.get(i).get(0).cost + 0.10);
            if (i + 1 < all.size()) {
                String s1 = all.get(i + 1).get(0).s;
                if (s0.length() + s1.length() <= 8) {
                    addLocalCand(merged, have, s0 + s1, all.get(i).get(0).cost + all.get(i + 1).get(0).cost + 0.10);
                }
            }
        }
        return merged;
    }

    private static void addLocalCand(List<Cand> list, Set<String> have, String s, double cost) {
        if (s == null || s.length() == 0 || have.contains(s)) return;
        have.add(s);
        list.add(new Cand(s, cost));
    }

    /** 单个 token 的候选解码（最多 4 个，带 cost）。 */
    private static List<Cand> tokenCandidates(String token) {
        String t = token.trim().toUpperCase(Locale.US);
        List<Cand> out = new ArrayList<Cand>();
        if (t.length() == 0) return out;

        // 纯 ASCII 字母数字 token
        if (t.matches("[A-Z0-9]+")) {
            if (WORD_MAP.containsKey(t)) {
                for (Cand c : WORD_MAP.get(t)) out.add(c);
            }
            if (t.length() == 1) {
                // 单字母/数字直接就是它自己
                boolean exists = false;
                for (Cand c : out) if (c.s.equals(t)) { exists = true; break; }
                if (!exists) out.add(new Cand(t, 0.0));
            } else if (out.size() == 0 && t.length() <= 6) {
                out.add(new Cand(t, 0.04));
            } else if (t.length() <= 4) {
                // 例如 FT 被识别成单独 FT 又不在词表里，作为低优先原样候选
                out.add(new Cand(t, 0.08));
            }
            return capFour(out);
        }

        // 含中文的 token
        List<Cand> direct = WORD_MAP.get(t);
        if (direct != null) {
            for (Cand c : direct) out.add(new Cand(c.s, c.cost));
        }

        // 整词作为一个中文数字尝试（例如「五九」-> 59）
        int wholeNum = parseChineseNumber(t);
        if (wholeNum >= 10 && wholeNum <= 999) {
            out.add(new Cand(String.valueOf(wholeNum), 0.09));
        }

        // 贪心最长匹配逐段扫描（支持「比尺」-> BH、「艾了六」-> L6 等粘连词）
        List<List<Cand>> slots = new ArrayList<List<Cand>>();
        int i = 0;
        while (i < t.length()) {
            String sub = null;
            List<Cand> hit = null;
            if (i + 3 <= t.length()) {
                String s3 = t.substring(i, i + 3);
                if (WORD_MAP.containsKey(s3)) { sub = s3; hit = WORD_MAP.get(s3); }
            }
            if (sub == null && i + 2 <= t.length()) {
                String s2 = t.substring(i, i + 2);
                if (WORD_MAP.containsKey(s2)) { sub = s2; hit = WORD_MAP.get(s2); }
            }
            if (sub == null) {
                Character ch = Character.valueOf(t.charAt(i));
                if (CHAR_MAP.containsKey(ch)) { hit = CHAR_MAP.get(ch); }
            }
            if (hit != null) {
                List<Cand> slot = new ArrayList<Cand>();
                for (int k = 0; k < hit.size() && slot.size() < 2; k++) slot.add(hit.get(k));
                slots.add(slot);
                // 前进长度：多字词命中走词长，单字走 1
                int step = sub != null ? sub.length() : 1;
                i += step;
            } else {
                // 不认识的字（如语气词/助词）直接跳过不产字符
                i += 1;
            }
        }
        if (slots.size() > 0) {
            List<Cand> comb = new ArrayList<Cand>();
            comb.add(new Cand("", 0));
            for (List<Cand> slot : slots) {
                List<Cand> next = new ArrayList<Cand>();
                for (Cand pre : comb) {
                    for (Cand s : slot) next.add(new Cand(pre.s + s.s, pre.cost + s.cost));
                }
                java.util.Collections.sort(next, new Comparator<Cand>() {
                    public int compare(Cand a, Cand b) {
                        if (a.cost < b.cost - 1e-6) return -1;
                        if (a.cost > b.cost + 1e-6) return 1;
                        return 0;
                    }
                });
                comb = next.subList(0, Math.min(4, next.size()));
            }
            for (Cand c : comb) out.add(new Cand(c.s, c.cost + 0.03));
        }
        return capFour(out);
    }

    private static List<Cand> capFour(List<Cand> in) {
        java.util.Collections.sort(in, new Comparator<Cand>() {
            public int compare(Cand a, Cand b) {
                if (a.cost < b.cost - 1e-6) return -1;
                if (a.cost > b.cost + 1e-6) return 1;
                return 0;
            }
        });
        List<Cand> out = new ArrayList<Cand>();
        Set<String> seen = new HashSet<String>();
        for (Cand c : in) {
            if (seen.add(c.s)) {
                out.add(c);
                if (out.size() >= 4) break;
            }
        }
        return out;
    }
}
