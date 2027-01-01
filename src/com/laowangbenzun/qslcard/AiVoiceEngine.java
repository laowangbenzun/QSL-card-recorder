package com.laowangbenzun.qslcard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AI 语音速记双步引擎（DeepSeek ASR 原声听写 + OpenAI 兼容 LLM 语义纠错拆 JSON）。
 *
 * - 网络层通过 HttpTransport 接口隔离，生产使用 DefaultHttpTransport（原生 HttpURLConnection，零第三方库），
 *   单元测试注入内存 FakeTransport 即可离线精确验证请求体、鉴权头、动态 Prompt 与响应清洗；
 * - System Prompt 每次请求实时由 buildSystemPrompt(hints) 构造：本方呼号、当前波段/频率/模式/默认 RST
 *   全部从当前表单现场读取替换，绝不写死；
 * - 本地合法性校验网：AI 返回的呼号必须通过业余呼号形态校验，非法串降级为备选胶囊不污染主输入框；
 *   若主呼号等于本方呼号则二次剔除；频率反推波段保持表单一致；空字段绝不覆盖表单默认值。
 */
public final class AiVoiceEngine {

    /** 关闭思考时只需短 JSON，保持原有小额度与快速返回。 */
    static final int MAX_TOKENS_NO_THINKING = 380;
    /** 思考链与最终 JSON 共享 completion 预算，开启思考必须留足余量，避免 length 截断。 */
    static final int MAX_TOKENS_THINKING_LOW = 8192;
    static final int MAX_TOKENS_THINKING_HIGH = 16384;
    static final int READ_TIMEOUT_NO_THINKING_MS = 20000;
    static final int READ_TIMEOUT_THINKING_MS = 60000;
    /** 思考模式遇到 length 截断时最多再请求一次，并临时把预算翻倍。 */
    private static final int THINKING_MAX_ATTEMPTS = 2;

    public interface HttpTransport {
        String post(String url, String contentType, byte[] body, Map<String, String> headers,
                    int connectTimeoutMs, int readTimeoutMs) throws Exception;
    }

    public static final class HttpStatusException extends Exception {
        public final int statusCode;
        public final String bodySnippet;
        public HttpStatusException(int statusCode, String bodySnippet) {
            super("HTTP " + statusCode);
            this.statusCode = statusCode;
            this.bodySnippet = bodySnippet == null ? "" : bodySnippet;
        }
    }

    /** 基于原生 HttpURLConnection 的生产网络传输实现。 */
    public static final class DefaultHttpTransport implements HttpTransport {
        @Override
        public String post(String url, String contentType, byte[] body, Map<String, String> headers,
                           int connectTimeoutMs, int readTimeoutMs) throws Exception {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setDoInput(true);
                conn.setUseCaches(false);
                conn.setConnectTimeout(connectTimeoutMs);
                conn.setReadTimeout(readTimeoutMs);
                if (body != null) {
                    conn.setFixedLengthStreamingMode(body.length);
                    conn.setRequestProperty("Content-Type", contentType);
                }
                conn.setRequestProperty("Accept", "application/json");
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
                if (body != null && body.length > 0) {
                    OutputStream os = conn.getOutputStream();
                    try {
                        os.write(body);
                        os.flush();
                    } finally {
                        os.close();
                    }
                }
                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String resp = readStreamUtf8(is, 2 * 1024 * 1024);
                if (code < 200 || code >= 300) {
                    throw new HttpStatusException(code, resp);
                }
                return resp;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        private static String readStreamUtf8(InputStream is, int maxBytes) throws Exception {
            if (is == null) return "";
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            int total = 0;
            try {
                while ((n = is.read(buf)) != -1) {
                    total += n;
                    if (total > maxBytes) {
                        bos.write(buf, 0, Math.max(0, buf.length - (total - maxBytes)));
                        break;
                    }
                    bos.write(buf, 0, n);
                }
            } finally {
                is.close();
            }
            return new String(bos.toByteArray(), Charset.forName("UTF-8"));
        }
    }

    private AiVoiceEngine() {
    }

    // ===================== URL 规范化 =====================

    public static String normalizeChatUrl(String baseUrl) {
        String b = baseUrl == null ? "" : baseUrl.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (b.length() == 0) b = VoiceQsoSettings.DEFAULT_BASE_URL;
        if (b.endsWith("/chat/completions")) return b;
        if (b.endsWith("/v1")) return b + "/chat/completions";
        return b + "/v1/chat/completions";
    }

    public static String normalizeAsrUrl(String baseUrl) {
        String b = baseUrl == null ? "" : baseUrl.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (b.length() == 0) b = VoiceQsoSettings.DEFAULT_BASE_URL;
        if (b.endsWith("/tools/asr")) return b;
        if (b.endsWith("/v1")) return b + "/tools/asr";
        return b + "/v1/tools/asr";
    }

    public static boolean isDeepSeekBaseUrl(String baseUrl) {
        if (baseUrl == null) return false;
        String u = baseUrl.toLowerCase(Locale.US);
        return u.contains("deepseek.com") || u.contains("deepseek");
    }

    // ===================== 动态 System Prompt（随呼号与表单上下文实时变化） =====================

    public static String buildSystemPrompt(VoiceQsoParser.Hints h) {
        VoiceQsoParser.Hints x = h != null ? h : new VoiceQsoParser.Hints();
        String own = cleanUpper(x.ownCallsign);
        String ownLine;
        if (own.length() > 0) {
            ownLine = "本方电台呼号（用户自己的呼号，当前表单实时值为「" + own + "」，绝不是对方呼号）：" + own + "。";
        } else {
            ownLine = "本方电台呼号：当前未填写（若句中同时出现多个呼号，取被呼叫或后报的对方电台呼号）。";
        }
        String band = x.defaultBand != null && x.defaultBand.trim().length() > 0 ? x.defaultBand.trim() : "未指定";
        String freq = x.defaultFreq != null && x.defaultFreq.trim().length() > 0 ? x.defaultFreq.trim() : "未指定";
        String mode = x.defaultMode != null && x.defaultMode.trim().length() > 0 ? x.defaultMode.trim() : "SSB";
        String rs = x.defaultRstSent != null && x.defaultRstSent.trim().length() > 0 ? x.defaultRstSent.trim() : "59";
        String rr = x.defaultRstRcvd != null && x.defaultRstRcvd.trim().length() > 0 ? x.defaultRstRcvd.trim() : rs;

        StringBuilder sb = new StringBuilder();
        sb.append("你是业余无线电（Ham Radio）QSO 通联日志录入助手，负责把语音识别转写文本纠正并拆解为结构化 JSON。\n");
        sb.append("【当前表单实时上下文（每次请求以本段为准）】\n");
        sb.append("- ").append(ownLine).append('\n');
        sb.append("- 当前面板波段：").append(band).append("；当前频率：").append(freq).append(" MHz；当前模式：").append(mode).append('\n');
        sb.append("- 当前默认信号报告 RST：").append(rs).append(" / ").append(rr).append('\n');
        sb.append("【解析规则】\n");
        sb.append("1. 呼号纠正：语音识别常把英文 NATO 音标或字母听成中文谐音（如 Bravo→布拉沃/波浪/比，Hotel→酒店/爱尺，Tango→探戈/踢，")
          .append("Juliett→朱丽叶/勾，Uniform→油/优，Quebec→球/丘，Xray→叉/爱克斯，Zulu→祖鲁/泽德/泽，Romeo→啊/阿，Whiskey→达不溜/威士忌）。")
          .append("请结合业余呼号格式（通常 1~2 位字母前缀 + 1 位数字区号 + 1~4 位字母后缀，总长 3~7 位，或 4X1 类数字字母混合前缀，")
          .append("也可带 /P、/M、/QRP、/MM 后缀）纠正为标准大写格式的对方呼号（严禁把上下文中的本方呼号当作对方呼号）。语音听写极易把字母解释法的后缀字母听错 1 个：若候选呼号与【本方呼号】前缀字母与区号数字完全相同、仅末尾字母后缀相差 1 个字母，极可能是本方呼号的听写错版，严禁直接填进对方 call，只可放入 altCalls 供用户手动确认；宁可把 call 留空，也绝不把本方相近呼号填作对方。\n");
        sb.append("   若一句话中出现多个呼号且其中一个是本方呼号").append(own.length() > 0 ? "「" + own + "」" : "（见上文上下文）")
          .append("，务必剔除本方呼号，只取对方呼号（例如格式为『本方呼号 这里是 对方呼号』或英文『本方呼号 DE 对方呼号』时，call 只填对方呼号；英文 \"DE\" 表示“这里是”属于虚词）。\n");
        sb.append("2. 后缀口令：「便携 / 斜杠P」→ 呼号加 /P；「车载 / 移动 / 斜杠M」→ /M；「小功率 / QRP」→ /QRP。注意：只有明确说出「便携」「斜杠P」「portable」时才加 /P，严禁把普通英文单词谐音脑补成 /P 后缀。\n");
        sb.append("3. 频率（单位 MHz）：中文「点」后面必须逐位转数字并保留前导零（如「七点零七四」→ 7.074，不可写成 7.74）；")
          .append("支持整段中文数字（如「十四点二七」→ 14.27、「四百三十八点九」→ 438.9）。若用户只说小数部分（如「点二七」），")
          .append("结合当前波段 ").append(band).append(" 的常见频率整数部分合理补齐。当频率明确落在另一业余波段（如 14.xxx 属于 20m、438.xxx 属于 70cm），band 必须跟随频率保持一致。\n");
        sb.append("4. 波段：「二十米 / 20m」→ 20m，「四十米」→ 40m，「十五米」→ 15m，「十米」→ 10m，「六米」→ 6m，「两米 / 二米」→ 2m，「七十厘米 / 70cm」→ 70cm，「八十米」→ 80m，「幺六零米」→ 160m。\n");
        sb.append("5. 模式归一：单边带/上边带/下边带→SSB；摩尔斯/等幅报→CW；调频→FM；调幅→AM；FT8 / FT八→FT8；FT4→FT4；RTTY→RTTY；以及 PSK31/SSTV/JS8 等标准模式名。未提及模式则返回空字符串。\n");
        sb.append("6. 信号报告 RST：「五九」→ 59，「五九九」→ 599。若用户只报一个信号报告（如「信号 59」），rstSent 与 rstRcvd 均填该值；")
          .append("若明确报一对（如「五九 / 五七」或「59杠59」），分别填 rstSent 和 rstRcvd。用户未提及信号报告时返回空字符串（不要强行填默认值）。\n");
        sb.append("7. 网格定位 Maidenhead（前两位字母限 A–R、后两位数字，如 OL23、PM04AB）填 grid；非严格网格不要填。\n");
        sb.append("8. 控制口令：若用户只是说「清空 / 重来 / 取消」，clearCommand 填 true 且其余字段留空；")
          .append("若用户包含「记录 / 保存 / 入库」口令（如「记录 对方呼号 59」或句尾「帮我记录」），正常提取字段并令 saveCommand=true；")
          .append("若整句只是「记录 / 保存」而无任何呼号参数，仅 saveCommand=true。\n");
        sb.append("9. QTH 与备注严格边界：qth 只填明确地理位置（中文城市/区县地名，或明确英文城市名）；严禁把字母解释法单词（如 uniform、bravo、hotel、tango、tenkou 等）、英文通联虚词（this is / calling / sequence 等）或英文乱码碎片当作 qth 地名，拿不准 qth 一律留空。comment 只填其它通联备注（如天气、便携说明、信号评语等），电台设备型号、天线名称、具体发射功率数值必须分别写入专用字段 rig、antenna、power，严禁混进 comment。若只说「高功率 / 大功率 / 低功率 / 满功率 / 半功率」等定性功率而没有具体瓦数，power 仍填 \"\"，但必须把该定性描述保留在 comment 中，不要丢弃。\n");
        sb.append("10. 电台设备型号谐音纠错（高发错区）：通联中常提到使用的电台品牌型号，原声转写极易听成谐音，务必结合下表纠正为标准品牌型号后写入设备专用字段 rig（不要写进 comment），且绝不把设备型号当成 call、grid、freq、qth 或天线名称：泉盛 UV-K6 / UV-K5（常被错听为「全是用K6」「全是UVK6」「全顺K6」「拳盛K6」「泉盛用K6」等，统一规范写成「泉盛 UV-K6」或「泉盛 UV-K5」）；宝锋 UV-5R / UV-5RH / UV-82 / UV-9R（「宝丰/宝风/保峰」→「宝锋」，「UV五R」→「UV-5R」）；森海克斯 GT-12；特易通 MD-390；欧讯 KG-UV9D；八重洲（错听「八重州」）FT-70DR / FT-60R / FT-3DR / FT-817ND / FT-891；建伍 TH-D74 / TH-K20A；ICOM（错听「艾可慕/爱可慕」）IC-705 / IC-2730 / ID-52A；协谷 G90 / G106 / X6100；德生 PL-330 / PL-680。型号一律大写并使用标准连字符（如 UV-K6、UV-5R、FT-70DR）。\n");
        sb.append("11. 设备名称（rig）、天线名称（antenna）、发射功率（power）提取规则：\n");
        sb.append("   - rig（设备名称）：通联中提到的电台/手台/车台品牌与型号（无论是本方使用还是对方自报），按规则 10 纠偏后写成标准型号（如「泉盛 UV-K6」「宝锋 UV-5R」「八重洲 FT-70DR」「ICOM IC-705」「协谷 G90」）；只说「用手台」「用车台」未提具体型号可留空或填「手台」「车台」，未提及设备一律填 \"\"。\n");
        sb.append("   - antenna（天线名称）：明确提到的天线类型或型号，写成简洁名称（如「八木」「双段车载」「拉杆」「玻璃钢」「吸盘」「钻石 SG-7900」「NL-770H」）；不要带「天线是」等引导词，天线增益（如 5.5dB）不是天线名称；未提及天线填 \"\"。\n");
        sb.append("   - power（发射功率，单位瓦 W）：只填纯数字字符串（如 \"5\"、\"10\"、\"0.5\"、\"25\"、\"100\"），严禁带 W / 瓦 / 瓦特 字样。中文数字瓦数必须换算为阿拉伯数字（五瓦→\"5\"、十瓦→\"10\"、二十五瓦→\"25\"、零点五瓦→\"0.5\"、半瓦→\"0.5\"）。严禁把频率 MHz 或信号报告（59/599）当成功率，未明确说出功率瓦数时一律填 \"\"（说了 QRP 但没说具体瓦数也不编造数值）。若只说了「高功率 / 大功率 / 低功率 / 满功率 / 半功率」等定性功率而没有具体瓦数，power 仍填 \"\"，但必须把该定性描述写入 comment（如「高功率发射」），不要丢弃；「小功率」按规则 2 作为 /QRP 后缀，不编造数值。\n");
        sb.append("12. 防幻觉：拿不准的字段一律返回空字符串 \"\"，不要编造数字或呼号。如果主呼号不是十拿九稳，把 1~3 个最可能的其它候选呼号放进 altCalls 数组供用户一键点选（不含本方及近形本台，不含设备型号）。\n");
        sb.append("【简洁思考】若开启思考，只做必要核对（呼号、设备、天线、功率、备注边界），不要复述整段转写或展开长篇分析，核对完尽快输出最终 JSON。\n");
        sb.append("【输出格式】只输出一个合法 JSON 对象，不要 Markdown 代码块，不要解释文字。固定字段如下：\n");
        sb.append("{\"call\":\"\",\"band\":\"\",\"freq\":\"\",\"mode\":\"\",\"rstSent\":\"\",\"rstRcvd\":\"\",\"grid\":\"\",\"qth\":\"\",\"rig\":\"\",\"antenna\":\"\",\"power\":\"\",\"comment\":\"\",\"clearCommand\":false,\"saveCommand\":false,\"altCalls\":[]}");
        return sb.toString();
    }

    // ===================== 云端双步调用 =====================

    /** 上传 WAV 到语音识别接口（默认 DeepSeek /v1/tools/asr），返回转写文字。 */
    public static String transcribeWav(HttpTransport transport, String baseUrl, String apiKey,
                                      byte[] wavBytes) throws Exception {
        if (apiKey == null || apiKey.trim().length() == 0) throw new Exception("未填写 API Key");
        String boundary = "----QslVoiceBoundary7d3a9f2c";
        byte[] body = buildWavMultipart(boundary, wavBytes);
        Map<String, String> headers = new LinkedHashMap<String, String>();
        headers.put("Authorization", "Bearer " + apiKey.trim());
        String url = normalizeAsrUrl(baseUrl);
        String resp;
        try {
            resp = transport.post(url, "multipart/form-data; boundary=" + boundary, body, headers, 12000, 25000);
        } catch (Exception e) {
            throw new Exception(friendlyError(e, "语音听写接口调用失败"), e);
        }
        JSONObject json = new JSONObject(resp);
        String text = json.optString("text", "").trim();
        if (text.length() == 0) {
            JSONObject resultObj = json.optJSONObject("result");
            if (resultObj != null) text = resultObj.optString("text", "").trim();
        }
        return text;
    }

    /** 将转写文本交给 LLM 纠错并输出结构化 QSO（内含本地校验网与离线规则兜底）。 */
    public static VoiceQsoResult parseTextWithAi(HttpTransport transport, String baseUrl, String apiKey,
                                                String model, String transcript, VoiceQsoParser.Hints hints)
            throws Exception {
        return parseTextWithAi(transport, baseUrl, apiKey, model, transcript, hints, VoiceQsoSettings.THINKING_NONE);
    }

    /** 带思考强度档位的 AI 纠错入口（thinkingEffort 取 none / low / high；仅 DeepSeek 官方接口注入思考参数）。 */
    public static VoiceQsoResult parseTextWithAi(HttpTransport transport, String baseUrl, String apiKey,
                                                String model, String transcript, VoiceQsoParser.Hints hints,
                                                String thinkingEffort)
            throws Exception {
        if (transcript == null || transcript.trim().length() == 0) {
            VoiceQsoResult empty = new VoiceQsoResult();
            empty.rawText = "";
            empty.source = "AI";
            return empty;
        }
        if (apiKey == null || apiKey.trim().length() == 0) throw new Exception("未填写 API Key");
        String sysPrompt = buildSystemPrompt(hints); // 每次实时构造，随当前本方呼号与表单值变化
        String modelName = (model == null || model.trim().length() == 0)
                ? VoiceQsoSettings.DEFAULT_MODEL : model.trim();

        JSONArray messages = new JSONArray();
        JSONObject mSys = new JSONObject();
        mSys.put("role", "system");
        mSys.put("content", sysPrompt);
        messages.put(mSys);
        JSONObject mUser = new JSONObject();
        mUser.put("role", "user");
        mUser.put("content", "请解析以下语音识别转写文本：\n" + transcript.trim());
        messages.put(mUser);
        String eff = VoiceQsoSettings.normalizeThinkingEffort(thinkingEffort);
        boolean deepSeek = isDeepSeekBaseUrl(baseUrl);
        boolean thinkingOn = deepSeek && !VoiceQsoSettings.THINKING_NONE.equals(eff);
        // 思考链与最终 JSON 共享 completion token 预算：开思考必须留足额度防 length 截断
        int maxTokens = thinkingOn
                ? (VoiceQsoSettings.THINKING_HIGH.equals(eff) ? MAX_TOKENS_THINKING_HIGH : MAX_TOKENS_THINKING_LOW)
                : MAX_TOKENS_NO_THINKING;
        int readTimeout = thinkingOn ? READ_TIMEOUT_THINKING_MS : READ_TIMEOUT_NO_THINKING_MS;
        int maxAttempts = thinkingOn ? THINKING_MAX_ATTEMPTS : 1;

        Map<String, String> headers = new LinkedHashMap<String, String>();
        headers.put("Authorization", "Bearer " + apiKey.trim());
        String url = normalizeChatUrl(baseUrl);
        String llmRawContent = "";
        String reasoningContent = "";
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            JSONObject req = new JSONObject();
            req.put("model", modelName);
            req.put("messages", messages);
            req.put("max_tokens", maxTokens);
            if (!thinkingOn) {
                req.put("temperature", 0.1);
            }
            if (deepSeek) {
                // DeepSeek：关闭思考秒回；低档/高档思考显式指定 reasoning_effort；强制 JSON 对象输出
                JSONObject thinking = new JSONObject();
                thinking.put("type", thinkingOn ? "enabled" : "disabled");
                req.put("thinking", thinking);
                if (thinkingOn) {
                    req.put("reasoning_effort", eff);
                }
                JSONObject rf = new JSONObject();
                rf.put("type", "json_object");
                req.put("response_format", rf);
            }

            String resp;
            try {
                resp = transport.post(url, "application/json; charset=utf-8",
                        req.toString().getBytes(Charset.forName("UTF-8")), headers, 12000, readTimeout);
            } catch (Exception e) {
                if (attempt > 0) {
                    // 截断后的重试网络失败：保留首轮部分输出，退回本地规则，避免整次识别失败
                    VoiceQsoResult local = VoiceQsoParser.parse(transcript, hints);
                    local.rawText = transcript.trim();
                    local.source = "LOCAL";
                    local.note = "AI 输出被截断后重试失败，已用本地规则解析";
                    local.asrTranscript = transcript.trim();
                    local.llmRawOutput = llmRawContent;
                    local.systemPromptUsed = sysPrompt;
                    local.reasoningContent = reasoningContent;
                    return local;
                }
                throw new Exception(friendlyError(e, "AI 纠错接口调用失败"), e);
            }

            llmRawContent = "";
            reasoningContent = "";
            String finishReason = "";
            try {
                ChatMessage cm = parseChatMessage(resp, thinkingOn);
                finishReason = cm.finishReason;
                llmRawContent = cm.content;
                reasoningContent = cm.reasoningContent;
                VoiceQsoResult parsed = parseAndSanitizeContent(cm.content, hints, transcript);
                parsed.rawText = transcript.trim();
                parsed.source = "AI";
                parsed.asrTranscript = transcript.trim();
                parsed.llmRawOutput = llmRawContent;
                parsed.systemPromptUsed = sysPrompt;
                parsed.reasoningContent = reasoningContent;
                boolean truncated = "length".equalsIgnoreCase(finishReason);
                if (truncated && attempt + 1 < maxAttempts) {
                    maxTokens = Math.min(maxTokens * 2, 32768);
                    continue;
                }

                // 若 AI 什么都没解析出来，但本地规则能识别出有效呼号/字段，自动用本地规则补强
                if (!parsed.hasAnyField()) {
                    VoiceQsoResult local = VoiceQsoParser.parse(transcript, hints);
                    if (local.hasAnyField()) {
                        local.rawText = transcript.trim();
                        local.note = truncated
                                ? "AI 输出因长度上限被截断，已结合本地规则兜底解析"
                                : "已结合本地规则兜底解析";
                        local.asrTranscript = transcript.trim();
                        local.llmRawOutput = parsed.llmRawOutput;
                        local.systemPromptUsed = sysPrompt;
                        local.reasoningContent = reasoningContent;
                        return local;
                    }
                }
                if (truncated) {
                    parsed.note = parsed.note.length() == 0
                            ? "AI 输出因长度上限被截断，已保留可解析字段"
                            : parsed.note + "；AI 输出因长度上限被截断，已保留可解析字段";
                }
                return parsed;
            } catch (Exception parseEx) {
                // AI 输出无法解析时本地规则抢救（保留 AI 原始输出、思考过程与提示词供历史诊断查看）
                if (thinkingOn && (reasoningContent == null || reasoningContent.length() == 0)) {
                    reasoningContent = extractReasoningQuietly(resp);
                }
                String pe = parseEx.getMessage();
                boolean truncated = "length".equalsIgnoreCase(finishReason)
                        || (pe != null && pe.contains("截断"));
                if (thinkingOn && truncated && attempt + 1 < maxAttempts) {
                    maxTokens = Math.min(maxTokens * 2, 32768);
                    continue;
                }
                VoiceQsoResult local = VoiceQsoParser.parse(transcript, hints);
                local.rawText = transcript.trim();
                local.source = "LOCAL";
                if (truncated) {
                    local.note = "AI 输出被截断（思考超出 token 预算），已用本地规则解析";
                } else {
                    local.note = "AI 输出格式异常，已用本地规则解析";
                }
                local.asrTranscript = transcript.trim();
                local.llmRawOutput = llmRawContent;
                local.systemPromptUsed = sysPrompt;
                local.reasoningContent = reasoningContent;
                return local;
            }
        }
        // 理论上循环内必定 return，这里保留兜底以满足编译
        VoiceQsoResult local = VoiceQsoParser.parse(transcript, hints);
        local.rawText = transcript.trim();
        local.source = "LOCAL";
        local.note = "AI 纠错未返回可用结果，已用本地规则解析";
        local.asrTranscript = transcript.trim();
        local.llmRawOutput = llmRawContent;
        local.systemPromptUsed = sysPrompt;
        local.reasoningContent = reasoningContent;
        return local;
    }

    /** DeepSeek 一步封装：WAV 转写 + AI 纠错（供生产与测试统一调用）。 */
    public static VoiceQsoResult recognizeWavWithAi(HttpTransport transport, String baseUrl, String apiKey,
                                                   String model, byte[] wavBytes, VoiceQsoParser.Hints hints)
            throws Exception {
        String transcript = transcribeWav(transport, baseUrl, apiKey, wavBytes);
        return parseTextWithAi(transport, baseUrl, apiKey, model, transcript, hints);
    }

    /** 测试 API 连接与鉴权（发送极小对话请求）。返回成功提示文案。 */
    public static String testConnection(HttpTransport transport, String baseUrl, String apiKey, String model)
            throws Exception {
        if (apiKey == null || apiKey.trim().length() == 0) throw new Exception("请先填写 API Key");
        String modelName = (model == null || model.trim().length() == 0)
                ? VoiceQsoSettings.DEFAULT_MODEL : model.trim();
        JSONObject req = new JSONObject();
        req.put("model", modelName);
        JSONArray messages = new JSONArray();
        JSONObject mUser = new JSONObject();
        mUser.put("role", "user");
        mUser.put("content", "请只回复两个字：正常");
        messages.put(mUser);
        req.put("messages", messages);
        req.put("temperature", 0);
        req.put("max_tokens", 12);
        if (isDeepSeekBaseUrl(baseUrl)) {
            JSONObject thinking = new JSONObject();
            thinking.put("type", "disabled");
            req.put("thinking", thinking);
        }
        Map<String, String> headers = new LinkedHashMap<String, String>();
        headers.put("Authorization", "Bearer " + apiKey.trim());
        String resp;
        try {
            resp = transport.post(normalizeChatUrl(baseUrl), "application/json; charset=utf-8",
                    req.toString().getBytes(Charset.forName("UTF-8")), headers, 12000, 20000);
        } catch (Exception e) {
            throw new Exception(friendlyError(e, "连接失败"), e);
        }
        String content = extractMessageContent(resp).trim();
        if (content.length() == 0) throw new Exception("接口已连通，但模型未返回内容，请检查模型名");
        return "连接成功 · " + modelName + " 响应正常";
    }

    // ===================== 响应解析与本地校验清洗 =====================

    /** 模型返回消息三要素：最终 JSON 文本、思考过程（思维链）、结束原因。 */
    static final class ChatMessage {
        final String content;
        final String reasoningContent;
        final String finishReason;
        ChatMessage(String content, String reasoningContent, String finishReason) {
            this.content = content != null ? content : "";
            this.reasoningContent = reasoningContent != null ? reasoningContent : "";
            this.finishReason = finishReason != null ? finishReason : "";
        }
    }

    /** 静默从原始响应 JSON 中尽力提取 reasoning_content（异常时返回空串，绝不抛出）。 */
    static String extractReasoningQuietly(String responseJson) {
        try {
            if (responseJson == null) return "";
            JSONObject root = new JSONObject(responseJson);
            JSONArray choices = root.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return "";
            JSONObject c0 = choices.optJSONObject(0);
            JSONObject msg = c0 != null ? c0.optJSONObject("message") : null;
            String rc = msg != null ? msg.optString("reasoning_content", "") : "";
            if (rc == null || "null".equalsIgnoreCase(rc.trim())) return "";
            return rc.trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    static ChatMessage parseChatMessage(String responseJson, boolean thinkingExpected) throws Exception {
        JSONObject root = new JSONObject(responseJson);
        if (root.has("error") && !root.isNull("error")) {
            Object err = root.opt("error");
            String msg = err instanceof JSONObject ? ((JSONObject) err).optString("message", err.toString()) : String.valueOf(err);
            throw new Exception("AI 服务返回错误：" + msg);
        }
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) throw new Exception("响应缺少 choices");
        JSONObject c0 = choices.optJSONObject(0);
        if (c0 == null) throw new Exception("响应缺少 choice");
        String finishReason = c0.optString("finish_reason", "");
        JSONObject msg = c0.optJSONObject("message");
        if (msg == null) throw new Exception("响应缺少 message");
        String content = msg.optString("content", "");
        String rc = msg.optString("reasoning_content", "");
        if (rc == null || "null".equalsIgnoreCase(rc.trim())) rc = "";
        if (content == null || "null".equalsIgnoreCase(content.trim()) || content.trim().length() == 0) {
            if ("length".equalsIgnoreCase(finishReason)) {
                throw new Exception("模型思考超出 max_tokens 导致输出被截断");
            }
            throw new Exception("模型返回内容为空");
        }
        return new ChatMessage(content.trim(), thinkingExpected ? rc.trim() : "", finishReason);
    }

    static String extractMessageContent(String responseJson) throws Exception {
        JSONObject root = new JSONObject(responseJson);
        if (root.has("error") && !root.isNull("error")) {
            Object err = root.opt("error");
            String msg = err instanceof JSONObject ? ((JSONObject) err).optString("message", err.toString()) : String.valueOf(err);
            throw new Exception("AI 服务返回错误：" + msg);
        }
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) throw new Exception("响应缺少 choices");
        JSONObject msg = choices.optJSONObject(0) != null ? choices.optJSONObject(0).optJSONObject("message") : null;
        if (msg == null) throw new Exception("响应缺少 message");
        String content = msg.optString("content", "");
        if (content == null || content.trim().length() == 0) throw new Exception("模型返回内容为空");
        return content.trim();
    }

    static VoiceQsoResult parseAndSanitizeContent(String content, VoiceQsoParser.Hints hints) throws Exception {
        return parseAndSanitizeContent(content, hints, null);
    }

    static VoiceQsoResult parseAndSanitizeContent(String content, VoiceQsoParser.Hints hints, String transcript) throws Exception {
        VoiceQsoParser.Hints h = hints != null ? hints : new VoiceQsoParser.Hints();
        String raw = content.trim();
        if (raw.startsWith("```")) {
            raw = raw.replaceFirst("^```[a-zA-Z]*\\s*", "");
            int endFence = raw.lastIndexOf("```");
            if (endFence >= 0) raw = raw.substring(0, endFence);
        }
        int l = raw.indexOf('{');
        int r = raw.lastIndexOf('}');
        if (l < 0 || r <= l) throw new Exception("AI 返回非 JSON 内容");
        JSONObject obj = new JSONObject(raw.substring(l, r + 1));

        VoiceQsoResult out = new VoiceQsoResult();
        out.clearCommand = obj.optBoolean("clearCommand", false);
        out.saveCommand = obj.optBoolean("saveCommand", false) && !out.clearCommand;
        if (out.clearCommand) out.saveCommand = false;

        String ownBody = stripSuffix(cleanUpper(h.ownCallsign));
        List<String> altPool = new ArrayList<String>();
        JSONArray alts = obj.optJSONArray("altCalls");
        if (alts != null) {
            for (int i = 0; i < alts.length() && altPool.size() < 8; i++) {
                String a = sanitizeCallText(alts.optString(i, ""));
                if (a.length() > 0 && !altPool.contains(a)) altPool.add(a);
            }
        }

        String call = sanitizeCallText(optClean(obj, "call"));
        String nearOwnMain = "";
        if (call.length() > 0 && ownBody.length() > 0) {
            String callBody = stripSuffix(call);
            if (callBody.equals(ownBody)) {
                call = ""; // 精确等于本方呼号：彻底剔除
                out.note = "已忽略本方呼号 " + ownBody;
            } else if (VoiceQsoParser.isNearOwnCallsign(callBody, ownBody)) {
                // 近形本台（如本台被听错成相近尾字母）：不直接填对方主框，降级备选供用户核对
                nearOwnMain = callBody;
                call = "";
            }
        }

        // 形似但不合规范的候选不作主呼号
        if (call.length() > 0 && !VoiceQsoParser.isPlausibleCallsign(call)) {
            if (!altPool.contains(call)) altPool.add(call);
            call = "";
        } else if (call.length() > 0) {
            altPool.add(0, call);
        }

        // 若主呼号为空或被过滤，从合法备选里提一个非本方（含非近形本台）的呼号作为首选
        out.call = call;
        if (out.call.length() == 0) {
            for (String a : altPool) {
                if (!VoiceQsoParser.isPlausibleCallsign(a)) continue;
                if (ownBody.length() > 0 && stripSuffix(a).equals(ownBody)) continue;
                if (ownBody.length() > 0 && VoiceQsoParser.isNearOwnCallsign(stripSuffix(a), ownBody)) continue; // 近形本台不自动提主框
                out.call = a;
                break;
            }
        }

        if (nearOwnMain.length() > 0 && !altPool.contains(nearOwnMain)) altPool.add(nearOwnMain);
        // 备选胶囊：先放非近形的真实候选，再补入近形本台供手动确认（按主体去重，且近形本台只放干净主体不挂乱猜后缀）
        java.util.Set<String> usedBody = new java.util.HashSet<String>();
        usedBody.add(stripSuffix(out.call));
        for (int pass = 0; pass < 2 && out.altCalls.size() < 3; pass++) {
            for (String a : altPool) {
                if (out.altCalls.size() >= 3) break;
                if (!VoiceQsoParser.isPlausibleCallsign(a)) continue; // 备选胶囊也只放合法呼号
                String b = stripSuffix(a);
                if (b.equals(ownBody)) continue; // 精确等于本方不放
                boolean near = ownBody.length() > 0 && VoiceQsoParser.isNearOwnCallsign(b, ownBody);
                if ((pass == 0 && near) || (pass == 1 && !near)) continue;
                if (usedBody.contains(b)) continue;
                usedBody.add(b);
                out.altCalls.add(near ? b : a);
            }
        }
        if (nearOwnMain.length() > 0) {
            if (out.altCalls.size() < 3 && !usedBody.contains(nearOwnMain)) out.altCalls.add(nearOwnMain);
            out.note = "「" + nearOwnMain + "」与本方 " + ownBody + " 相近，已放备选防误填";
        }

        if (!out.clearCommand) {
            String band = BandPlan.normalizeBand(optClean(obj, "band"));
            if (band.length() > 0 && BandPlan.referenceFreqForBand(band).length() > 0) out.band = band;

            String freq = optClean(obj, "freq").replaceAll("[^0-9.]", "");
            if (freq.length() > 0 && freq.indexOf('.') >= 0) {
                try {
                    double v = Double.parseDouble(freq);
                    if (v >= 0.1 && v <= 1000) {
                        out.freq = freq;
                        String bf = BandPlan.bandForFreq(freq);
                        if (bf.length() > 0) out.band = bf; // 频率反推波段优先
                    }
                } catch (Exception ignored) {
                }
            }

            String mode = optClean(obj, "mode").toUpperCase(Locale.US).replace(" ", "");
            if (mode.equals("LSB") || mode.equals("USB")) mode = "SSB";
            if (mode.length() > 0) {
                for (int i = 0; i < Modes.LIST.length; i++) {
                    if (Modes.LIST[i].equalsIgnoreCase(mode)) { mode = Modes.LIST[i]; break; }
                }
                out.mode = mode;
            }

            String rs = optClean(obj, "rstSent").replaceAll("[^0-9]", "");
            String rr = optClean(obj, "rstRcvd").replaceAll("[^0-9]", "");
            if (rs.length() > 3) rs = rs.substring(0, 3);
            if (rr.length() > 3) rr = rr.substring(0, 3);
            out.rstSent = rs;
            out.rstRcvd = rr;
            if (out.rstSent.length() > 0 && out.rstRcvd.length() == 0) out.rstRcvd = out.rstSent;
            if (out.rstRcvd.length() > 0 && out.rstSent.length() == 0) out.rstSent = out.rstRcvd;

            String grid = GridLocator.normalize(optClean(obj, "grid"));
            if (grid != null && grid.length() >= 4) out.grid = grid;

            String qthRaw = optClean(obj, "qth");
            if (RadioGearLexicon.isNoisyQth(qthRaw)) qthRaw = ""; // 剔除乱码英文/设备型号当地名的幻觉
            out.qth = RadioGearLexicon.normalizeText(qthRaw);
            if (out.qth.length() > 40) out.qth = out.qth.substring(0, 40);

            // 设备名称 rig：优先 AI 字段，AI 漏填或误写进 comment 时从 comment / 原声转写中提取兜底
            String commentClean = RadioGearLexicon.normalizeText(optClean(obj, "comment"));
            String sourceForGear = (transcript != null && transcript.trim().length() > 0) ? transcript : "";
            String rigClean = RadioGearLexicon.normalizeText(optClean(obj, "rig"));
            String gearFromSrc = RadioGearLexicon.extractGearSummary(sourceForGear);
            String gearFromComment = RadioGearLexicon.extractGearSummary(commentClean);
            if (rigClean.length() == 0) {
                if (gearFromComment.length() > 0) rigClean = gearFromComment;
                else if (gearFromSrc.length() > 0) rigClean = gearFromSrc;
            }
            // 把误写进 comment 的设备型号从备注里剥离，保证型号只进 rig
            String modelForStrip = gearFromComment.length() > 0 ? gearFromComment : rigClean;
            if (modelForStrip.length() > 0 && commentClean.length() > 0) {
                String t1 = commentClean.replace(modelForStrip, " ");
                int sp = modelForStrip.indexOf(' ');
                if (sp > 0) {
                    String modelOnly = modelForStrip.substring(sp + 1);
                    if (modelOnly.length() >= 3) t1 = t1.replace(modelOnly, " ");
                }
                if (gearFromComment.length() > 0) {
                    String rest = t1.replaceAll("[\\s·、，,。\\-]", "");
                    if (rest.length() == 0 || rest.matches("^(?:全是用|全是|全顺|拳盛|用|的|电台|手台)$")) t1 = " ";
                }
                commentClean = t1.replaceAll("[\\s·、，,。]+$", "").replaceAll("^[\\s·、，,。]+", "").replaceAll("\\s{2,}", " ").trim();
            }
            out.rig = rigClean.length() > 40 ? rigClean.substring(0, 40) : rigClean;

            // 天线名称 antenna：AI 字段清洗；漏填时从原声转写 / 备注本地兜底
            String antClean = VoiceQsoParser.cleanAntennaName(optClean(obj, "antenna"));
            if (antClean.length() == 0 && sourceForGear.length() > 0) antClean = VoiceQsoParser.extractAntennaFromText(sourceForGear);
            if (antClean.length() == 0 && commentClean.length() > 0) antClean = VoiceQsoParser.extractAntennaFromText(commentClean);
            out.antenna = antClean.length() > 40 ? antClean.substring(0, 40) : antClean;

            // 发射功率 power：统一剥离 W/瓦 转纯数字字符串并做范围校验；漏填时从原声转写本地兜底（仅限带瓦/W单位）
            String pClean = VoiceQsoParser.normalizePowerString(optClean(obj, "power"));
            if (pClean.length() == 0 && sourceForGear.length() > 0) pClean = VoiceQsoParser.extractPowerFromText(sourceForGear);
            out.power = pClean;
            // 定性功率（如「高功率」）没有具体瓦数：power 保持空串，但把描述补进备注，避免 AI 清洗时丢弃
            String qualitativePower = VoiceQsoParser.extractQualitativePowerFromText(sourceForGear);
            if (qualitativePower.length() == 0) {
                qualitativePower = VoiceQsoParser.extractQualitativePowerFromText(optClean(obj, "power"));
            }
            if (qualitativePower.length() > 0) {
                commentClean = VoiceQsoParser.appendQualitativePowerNote(commentClean, qualitativePower);
            }

            out.comment = commentClean;
            if (out.comment.length() > 60) out.comment = out.comment.substring(0, 60);
        }
        return out;
    }

    private static String optClean(JSONObject obj, String key) {
        String s = obj.optString(key, "");
        if (s == null || s.equalsIgnoreCase("null")) return "";
        return s.trim();
    }

    private static String sanitizeCallText(String s) {
        if (s == null) return "";
        String t = cleanUpper(s).replace(" ", "");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '/') sb.append(c);
        }
        String r = sb.toString();
        while (r.startsWith("/")) r = r.substring(1);
        while (r.endsWith("/")) r = r.substring(0, r.length() - 1);
        return r;
    }

    private static String stripSuffix(String s) {
        if (s == null) return "";
        int i = s.indexOf('/');
        return i >= 0 ? s.substring(0, i) : s;
    }

    private static String cleanUpper(String s) {
        return s == null ? "" : s.trim().toUpperCase(Locale.US);
    }

    // ===================== Multipart 构造与友好错误 =====================

    static byte[] buildWavMultipart(String boundary, byte[] wavBytes) throws Exception {
        String head = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"qso_voice.wav\"\r\n"
                + "Content-Type: audio/wav\r\n\r\n";
        String tail = "\r\n--" + boundary + "--\r\n";
        byte[] hb = head.getBytes(Charset.forName("UTF-8"));
        byte[] tb = tail.getBytes(Charset.forName("UTF-8"));
        byte[] data = wavBytes != null ? wavBytes : new byte[0];
        ByteArrayOutputStream bos = new ByteArrayOutputStream(hb.length + data.length + tb.length);
        bos.write(hb);
        bos.write(data);
        bos.write(tb);
        return bos.toByteArray();
    }

    /** 把 HTTP 状态码/异常转为普通用户能看懂的中文提示。 */
    public static String friendlyError(Throwable e, String prefix) {
        Throwable cur = e;
        while (cur != null) {
            if (cur instanceof HttpStatusException) {
                HttpStatusException hs = (HttpStatusException) cur;
                String extra = "";
                try {
                    String snip = hs.bodySnippet;
                    if (snip != null && snip.trim().startsWith("{")) {
                        String m = new JSONObject(snip).optJSONObject("error") != null
                                ? new JSONObject(snip).optJSONObject("error").optString("message", "") : "";
                        if (m.length() > 0 && m.length() < 120) extra = "（" + m + "）";
                    }
                } catch (Exception ignored) {
                }
                String msg;
                switch (hs.statusCode) {
                    case 400: msg = "请求参数不被接受（400），请检查模型名是否支持"; break;
                    case 401: msg = "API Key 无效或无权限（401），请检查 Key 是否复制完整"; break;
                    case 402: msg = "账户余额不足（402），请前往服务商平台充值"; break;
                    case 403: msg = "访问被拒绝（403），请检查账户权限或服务开通状态"; break;
                    case 404: msg = "接口地址或模型不存在（404），请检查接口地址与模型名"; break;
                    case 408: msg = "服务器请求超时（408），请稍后重试"; break;
                    case 413: msg = "音频体积超限（413）"; break;
                    case 429: msg = "请求过于频繁或额度受限（429），请稍候片刻"; break;
                    default:
                        if (hs.statusCode >= 500) msg = "服务商服务器繁忙（" + hs.statusCode + "），请稍后重试";
                        else msg = "接口返回错误 HTTP " + hs.statusCode;
                }
                return msg + extra;
            }
            cur = cur.getCause();
        }
        String m = e != null ? e.getMessage() : "";
        if (m == null || m.trim().length() == 0) m = e != null ? e.getClass().getSimpleName() : "未知错误";
        if (m.contains("timeout") || m.contains("timed out") || m.contains("超时")) {
            return "网络连接超时，请检查网络信号（也可切换为本地离线解析）";
        }
        if (m.contains("UnknownHost") || m.contains("Unable to resolve host")) {
            return "无法连接服务器（DNS 解析失败），请检查手机网络";
        }
        return prefix + "：" + m;
    }
}
