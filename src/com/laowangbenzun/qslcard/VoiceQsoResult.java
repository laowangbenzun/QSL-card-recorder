package com.laowangbenzun.qslcard;

import java.util.ArrayList;
import java.util.List;

/** 语音录入解析结果（纯数据类，无 Android 依赖，供本地规则与云端 AI 共用）。 */
public final class VoiceQsoResult {
    public String call = "";
    public String band = "";
    public String freq = "";
    public String mode = "";
    public String rstSent = "";
    public String rstRcvd = "";
    public String grid = "";
    public String qth = "";
    /** 设备名称（电台品牌型号等，如「泉盛 UV-K6」）。 */
    public String rig = "";
    /** 天线名称（如「八木」「钻石 SG-7900」）。 */
    public String antenna = "";
    /** 发射功率 W（纯数字字符串，如 "10"、"0.5"，不带 W/瓦 字样）。 */
    public String power = "";
    public String comment = "";

    /** 用户说出「清空 / 重来」等口令。 */
    public boolean clearCommand;
    /** 用户说出「记录 / 保存 / 入库」口令（识别后可自动入库）。 */
    public boolean saveCommand;

    /** 原始 ASR 转写文本（本地直接输入时与解析源一致）。 */
    public String rawText = "";
    /** "AI" 表示云端大模型解析；"LOCAL" 表示本地离线规则解析。 */
    public String source = "LOCAL";
    /** 附加说明（如「已使用离线规则兜底」「备选呼号供核对」等），展示在语音状态卡上。 */
    public String note = "";

    /** 诊断/历史记录专用元数据（不参与表单填写逻辑）：ASR 原声听写原文、AI 原始输出 JSON、当次发送的 System Prompt。 */
    public String asrTranscript = "";
    public String llmRawOutput = "";
    public String systemPromptUsed = "";
    public String reasoningContent = "";

    /** 备选对方呼号（最多 3 个，不含主呼号）。 */
    public final List<String> altCalls = new ArrayList<String>();

    public VoiceQsoResult copy() {
        VoiceQsoResult r = new VoiceQsoResult();
        r.call = call;
        r.band = band;
        r.freq = freq;
        r.mode = mode;
        r.rstSent = rstSent;
        r.rstRcvd = rstRcvd;
        r.grid = grid;
        r.qth = qth;
        r.rig = rig;
        r.antenna = antenna;
        r.power = power;
        r.comment = comment;
        r.clearCommand = clearCommand;
        r.saveCommand = saveCommand;
        r.rawText = rawText;
        r.source = source;
        r.note = note;
        r.asrTranscript = asrTranscript;
        r.llmRawOutput = llmRawOutput;
        r.systemPromptUsed = systemPromptUsed;
        r.reasoningContent = reasoningContent;
        r.altCalls.addAll(altCalls);
        return r;
    }

    public boolean hasAnyField() {
        return hasNonCommandFields() || clearCommand || saveCommand;
    }

    /** 除清空/保存口令外，是否包含具体通联参数。 */
    public boolean hasNonCommandFields() {
        return call.length() > 0 || band.length() > 0 || freq.length() > 0 || mode.length() > 0
                || rstSent.length() > 0 || rstRcvd.length() > 0 || grid.length() > 0
                || qth.length() > 0 || rig.length() > 0 || antenna.length() > 0 || power.length() > 0 || comment.length() > 0;
    }

    /** 序列化为 JSON 字符串（用于本机语音历史记录与跨页回填）。 */
    public String toJson() {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("call", call);
            o.put("band", band);
            o.put("freq", freq);
            o.put("mode", mode);
            o.put("rstSent", rstSent);
            o.put("rstRcvd", rstRcvd);
            o.put("grid", grid);
            o.put("qth", qth);
            o.put("rig", rig);
            o.put("antenna", antenna);
            o.put("power", power);
            o.put("comment", comment);
            o.put("clearCommand", clearCommand);
            o.put("saveCommand", saveCommand);
            o.put("rawText", rawText);
            o.put("source", source);
            o.put("note", note);
            o.put("asrTranscript", asrTranscript);
            o.put("llmRawOutput", llmRawOutput);
            o.put("systemPromptUsed", systemPromptUsed);
            o.put("reasoningContent", reasoningContent != null ? reasoningContent : "");
            org.json.JSONArray arr = new org.json.JSONArray();
            for (int i = 0; i < altCalls.size(); i++) arr.put(altCalls.get(i));
            o.put("altCalls", arr);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    /** 从 JSON 字符串还原结果；输入无效时返回 null。 */
    public static VoiceQsoResult fromJson(String s) {
        if (s == null || s.trim().length() == 0) return null;
        try {
            org.json.JSONObject o = new org.json.JSONObject(s);
            VoiceQsoResult r = new VoiceQsoResult();
            r.call = o.optString("call", "");
            r.band = o.optString("band", "");
            r.freq = o.optString("freq", "");
            r.mode = o.optString("mode", "");
            r.rstSent = o.optString("rstSent", "");
            r.rstRcvd = o.optString("rstRcvd", "");
            r.grid = o.optString("grid", "");
            r.qth = o.optString("qth", "");
            r.rig = o.optString("rig", "");
            r.antenna = o.optString("antenna", "");
            r.power = o.optString("power", "");
            r.comment = o.optString("comment", "");
            r.clearCommand = o.optBoolean("clearCommand", false);
            r.saveCommand = o.optBoolean("saveCommand", false);
            r.rawText = o.optString("rawText", "");
            r.source = o.optString("source", "LOCAL");
            r.note = o.optString("note", "");
            r.asrTranscript = o.optString("asrTranscript", "");
            r.llmRawOutput = o.optString("llmRawOutput", "");
            r.systemPromptUsed = o.optString("systemPromptUsed", "");
            r.reasoningContent = o.optString("reasoningContent", "");
            org.json.JSONArray arr = o.optJSONArray("altCalls");
            if (arr != null) {
                for (int i = 0; i < arr.length() && r.altCalls.size() < 6; i++) {
                    String v = arr.optString(i, "").trim();
                    if (v.length() > 0) r.altCalls.add(v);
                }
            }
            return r;
        } catch (Exception e) {
            return null;
        }
    }
}
