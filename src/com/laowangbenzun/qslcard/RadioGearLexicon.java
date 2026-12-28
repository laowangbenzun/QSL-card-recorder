package com.laowangbenzun.qslcard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 业余电台设备品牌型号词库与谐音纠错器（纯 Java，本地与云端 AI 共用）。
 *
 * 职责：
 * 1) 把 ASR 常听错的「品牌谐音 + 型号谐音」纠回标准中文品牌 + 型号写法（如「全是用K6」→「泉盛 UV-K6」）；
 * 2) 统一常见电台型号的大小写与连字符（uvk6 / UV K6 → UV-K6，ft70dr → FT-70DR）；
 * 3) 从文本提取设备型号摘要（供设备名称 rig 兜底），并拦截「设备型号被当成呼号」「乱码英文被当成 QTH 地名」。
 *
 * 安全约束：所有型号匹配均限定前后非英文字母数字边界，绝不误伤 FT5ZM 等稀有 DXCC 呼号或日常用词。
 */
public final class RadioGearLexicon {
    private RadioGearLexicon() {}

    private static final int CI = Pattern.CASE_INSENSITIVE;

    /** 品牌+型号整体谐音替换规则：[regex, replacement]（捕获组仅 $1） */
    private static final String[][] HOMOPHONE_RULES = {
        // 泉盛 UV-K5 / UV-K6：「全是用K6」「全是UVK6」「全顺K6」「拳盛K6」等
        {"(?:泉盛|全盛|全顺|全是用|全是|拳盛|权盛|泉胜)(?:对讲机|手台|电台)?\\s*(?:的)?\\s*(?:用|是)?\\s*(?:UV\\s*-?\\s*)?K\\s*([56])(?:\\s*[（(][58][）)])?(?![0-9A-Za-z])",
            "泉盛 UV-K$1"},
        // 泉盛 UV 系列其它款（若用户只说了数字型号如 泉盛UV-25）
        {"(?:泉盛|全盛)(?:对讲机|手台)?\\s*(?:UV\\s*-?\\s*)([0-9]{2}[A-Za-z]?)(?![0-9A-Za-z])",
            "泉盛 UV-$1"},
        // 宝锋 UV 系列：「宝风UV5R」「宝丰 UV-21」等
        {"(?:宝丰|宝风|保峰|宝锋)(?:对讲机|手台)?\\s*(?:的)?\\s*(?:UV\\s*-?\\s*)([0-9]{1,2}(?:RH|R|H|A|B)?)(?![0-9A-Za-z])",
            "宝锋 UV-$1"},
        // 宝锋 UV-5R 省略 UV 的口语：「宝锋 5R」「宝丰 五R」
        {"(?:宝丰|宝风|保峰|宝锋)\\s*(?:五\\s*[Rr]|[5][Rr])(?:[Hh])?",
            "宝锋 UV-5R"},
        // 宝锋 BF-888S：「宝锋 888S」
        {"(?:宝丰|宝风|保峰|宝锋)\\s*(?:BF\\s*-?\\s*)?888\\s*[Ss](?![0-9A-Za-z])",
            "宝锋 BF-888S"},
        // 森海克斯 GT-12
        {"(?:森海克斯|森海赛斯|森海塞克斯)\\s*(?:GT\\s*-?\\s*)?([0-9]{1,2})(?![0-9A-Za-z])",
            "森海克斯 GT-$1"},
        // 协谷 G90 / G106 与 X6100
        {"(?:协谷|峡谷|谢谷)\\s*(?:短波电台|电台)?\\s*G\\s*-?\\s*([0-9]{2,3})(?![0-9A-Za-z])",
            "协谷 G$1"},
        {"(?:协谷|峡谷|谢谷)\\s*(?:短波电台|电台)?\\s*X\\s*-?\\s*([0-9]{4})(?![0-9A-Za-z])",
            "协谷 X$1"}
    };

    /** 独立品牌错词修正（仅语义唯一或常见错写词） */
    private static final String[][] BRAND_FIXES = {
        {"八重州", "八重洲"},
        {"八重周", "八重洲"},
        {"艾可慕", "ICOM"},
        {"爱可慕", "ICOM"},
        {"艾克慕", "ICOM"},
        {"森海赛斯", "森海克斯"},
        {"森海塞克斯", "森海克斯"},
        {"健伍", "建伍"},
        {"宝丰", "宝锋"},
        {"宝风", "宝锋"}
    };

    /** 通用型号规范化：[前缀, 型号正则(捕获组1为型号主体)] */
    private static final String[][] MODEL_SPECS = {
        {"UV-", "(?<![A-Za-z0-9])UV\\s*-?\\s*(K[56]|5RH|5R|82|9R|21|17)(?![A-Za-z0-9])"},
        {"FT-", "(?<![A-Za-z0-9])FT\\s*-?\\s*(817ND|818ND|857D|70DR|70D|60R|65R|3DR|3D|5DR|2DR|891|991A|710)(?![A-Za-z0-9])"},
        {"IC-", "(?<![A-Za-z0-9])IC\\s*-?\\s*(7300|2730|2300H|705|V86|U86|718|7100|2720)(?![A-Za-z0-9])"},
        {"ID-", "(?<![A-Za-z0-9])ID\\s*-?\\s*(52A|50A|31A)(?![A-Za-z0-9])"},
        {"TH-", "(?<![A-Za-z0-9])TH\\s*-?\\s*(D74|D72|F6A|F7E|K20A|UV88)(?![A-Za-z0-9])"},
        {"VX-", "(?<![A-Za-z0-9])VX\\s*-?\\s*(6R|8DR)(?![A-Za-z0-9])"},
        {"GT-", "(?<![A-Za-z0-9])GT\\s*-?\\s*(12)(?![A-Za-z0-9])"},
        {"MD-", "(?<![A-Za-z0-9])MD\\s*-?\\s*(UV390|UV380|390|380)(?![A-Za-z0-9])"},
        {"KG-", "(?<![A-Za-z0-9])KG\\s*-?\\s*(UV9D|UV8D|805G)(?![A-Za-z0-9])"},
        {"PL-", "(?<![A-Za-z0-9])PL\\s*-?\\s*(990|680|368|330)(?![A-Za-z0-9])"},
        {"BF-", "(?<![A-Za-z0-9])BF\\s*-?\\s*(888S)(?![A-Za-z0-9])"},
        {"G",   "(?<![A-Za-z0-9])G\\s*-?\\s*(90|106)(?![A-Za-z0-9])"},
        {"X",   "(?<![A-Za-z0-9])X\\s*-?\\s*(6100|6200)(?![A-Za-z0-9])"}
    };

    private static final Pattern[] MODEL_PATTERNS = new Pattern[MODEL_SPECS.length];
    static {
        for (int i = 0; i < MODEL_SPECS.length; i++) {
            MODEL_PATTERNS[i] = Pattern.compile(MODEL_SPECS[i][1], CI);
        }
    }

    /** 标准型号标签扫描（用于提取备注设备信息，已含连字符或大写形式） */
    private static final Pattern CANONICAL_MODEL = Pattern.compile(
        "UV-K[56]|UV-5RH|UV-5R|UV-82|UV-9R|UV-21|UV-17" +
        "|FT-(?:817ND|818ND|857D|70DR|70D|60R|65R|3DR|3D|5DR|2DR|891|991A|710)" +
        "|IC-(?:7300|2730|2300H|705|V86|U86|718|7100|2720)" +
        "|ID-(?:52A|50A|31A)|TH-(?:D74|D72|F6A|F7E|K20A|UV88)|VX-(?:6R|8DR)" +
        "|GT-12|MD-(?:UV390|UV380|390|380)|KG-(?:UV9D|UV8D|805G)" +
        "|PL-(?:990|680|368|330)|BF-888S|G(?:90|106)|X(?:6100|6200)"
    );

    /** 词库中所有无连字符形态型号集合（用于拦截「型号被当成呼号」，精确比对不误伤 DX 呼号） */
    private static final java.util.Set<String> EXACT_GEAR_TOKENS = new java.util.HashSet<String>();
    static {
        String[] tokens = {
            "UVK5", "UVK6", "UV5R", "UV5RH", "UV82", "UV9R", "UV21", "UV17",
            "FT817", "FT817ND", "FT818ND", "FT857", "FT857D", "FT70D", "FT70DR", "FT60R", "FT65R",
            "FT3D", "FT3DR", "FT5DR", "FT2DR", "FT891", "FT710",
            "IC705", "IC7300", "IC2730", "IC2300H", "IC718", "IC7100", "IC2720", "ID52A", "ID50A",
            "THD74", "THD72", "THK20A", "THUV88", "GT12", "MD390", "MDUV390", "MD380",
            "KGUV9D", "PL330", "PL680", "PL368", "PL990", "BF888S", "G90", "G106", "X6100", "X6200"
        };
        for (String t : tokens) EXACT_GEAR_TOKENS.add(t);
    }

    /** 纠正品牌型号谐音、统一型号大小写连字符、修正品牌错字，返回规范化文本。 */
    public static String normalizeText(String input) {
        if (input == null || input.length() == 0) return "";
        String s = input;
        for (String[] rule : HOMOPHONE_RULES) {
            s = Pattern.compile(rule[0], CI).matcher(s).replaceAll(quoteReplacement(rule[1]));
        }
        // 型号格式统一（前缀 + 大写型号主体）
        for (int i = 0; i < MODEL_PATTERNS.length; i++) {
            Pattern p = MODEL_PATTERNS[i];
            String prefix = MODEL_SPECS[i][0];
            Matcher m = p.matcher(s);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String rep = prefix + m.group(1).toUpperCase(Locale.US);
                m.appendReplacement(sb, Matcher.quoteReplacement(rep));
            }
            m.appendTail(sb);
            s = sb.toString();
        }
        for (String[] fix : BRAND_FIXES) {
            s = s.replace(fix[0], fix[1]);
        }
        return s;
    }

    private static String quoteReplacement(String repl) {
        // replaceAll 需要保留 $1 分组引用，只对非 $ 部分安全转义；本类 replacement 模板只含普通中文、空格、字母与 $1，无需额外处理
        return repl;
    }

    /**
     * 从文本提取设备型号摘要（规范写法，如「泉盛 UV-K6」或「FT-70DR」），多个用「、」连接，最多 2 个。
     */
    public static String extractGearSummary(String text) {
        if (text == null || text.length() == 0) return "";
        String norm = normalizeText(text);
        Matcher m = CANONICAL_MODEL.matcher(norm);
        List<String> found = new ArrayList<String>();
        while (m.find()) {
            String model = m.group();
            String label = model;
            // 若型号前紧邻中文品牌名，拼成「品牌 型号」（泉盛已在前缀规则拼好，这里识别其它品牌紧邻写法）
            int start = m.start();
            int preFrom = Math.max(0, start - 6);
            String before = norm.substring(preFrom, start).replaceAll("\\s+$", "");
            String[] brands = {"泉盛", "宝锋", "八重洲", "森海克斯", "特易通", "欧讯", "协谷", "德生", "建伍", "ICOM"};
            for (String b : brands) {
                if (before.endsWith(b)) {
                    label = b + " " + model;
                    break;
                }
            }
            if (!found.contains(label)) found.add(label);
            if (found.size() >= 2) break;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < found.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(found.get(i));
        }
        return sb.toString();
    }

    /**
     * 在等长大写半角字符掩码 mask 上把已识别的电台设备型号区间（含紧邻的中文品牌前缀）涂成空格，
     * 防止型号里的字母数字（如 UV / K6 / FT）干扰后续呼号段拼接。text 必须与 mask 下标一一对应且长度一致。
     */
    public static void maskGearRegions(String text, char[] mask) {
        if (text == null || mask == null || text.length() != mask.length) return;
        String norm = normalizeText(text);
        if (norm.length() != mask.length) norm = text; // 长度不一致时退回原文区间匹配，绝不越界
        Matcher m = CANONICAL_MODEL.matcher(norm);
        String[] brands = {"泉盛", "宝锋", "八重洲", "森海克斯", "特易通", "欧讯", "协谷", "德生", "建伍", "ICOM", "ICOM"};
        while (m.find()) {
            int sIdx = m.start();
            int eIdx = m.end();
            if (sIdx > 0 && (Character.isLetterOrDigit(norm.charAt(sIdx - 1)) && norm.charAt(sIdx - 1) < 0x4E00)) continue;
            if (eIdx < norm.length() && (Character.isLetterOrDigit(norm.charAt(eIdx)) && norm.charAt(eIdx) < 0x4E00)) continue;
            String before = norm.substring(Math.max(0, sIdx - 4), sIdx);
            for (int i = 0; i < brands.length; i++) {
                if (before.endsWith(brands[i])) { sIdx -= brands[i].length(); break; }
            }
            for (int i = Math.max(0, sIdx); i < eIdx && i < mask.length; i++) {
                mask[i] = ' ';
            }
        }
    }

    /** 判断字符串是否恰好就是设备型号本身（去空格大写后比对），用于防止设备型号被误判为呼号。 */
    public static boolean isExactGearToken(String raw) {
        if (raw == null) return false;
        String t = raw.toUpperCase(Locale.US).replace(" ", "").replace("-", "");
        return EXACT_GEAR_TOKENS.contains(t);
    }

    /** 判断 AI 给出的 qth 是否混入了设备型号或字母解释法/通联虚词乱码。 */
    public static boolean isNoisyQth(String qth) {
        if (qth == null) return false;
        String t = qth.trim();
        if (t.length() == 0) return false;
        if (CANONICAL_MODEL.matcher(normalizeText(t)).find()) return true;
        String up = t.toUpperCase(Locale.US);
        String[] bad = {
            "THIS", "CALLING", "SEQUENCE", "UNIFORM", "BRAVO", "HOTEL", "TANGO", "JULIET",
            "PRODUCES", "CHARLIE", "DELTA", "QUEBEC", "WHISKEY", "ZULU", "ALFA", "ALPHA",
            "KILO", "SIERRA", "ROMEO", "OSCAR", "NOVEMBER", "MIKE", "LIMA", "PAPA",
            "VICTOR", "XRAY", "YANKEE", "ECHO", "FOXTROT", "GOLF", "INDIA", "TENKOU"
        };
        for (String w : bad) {
            if (up.contains(w)) return true;
        }
        return false;
    }
}
