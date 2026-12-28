package com.laowangbenzun.qslcard;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * 语音识别历史记录本地存储（仅保存文字与结构化结果，绝不保存原始音频文件）。
 *
 * - 持久化在应用私有内部目录 filesDir/voice_history_v1.json，原子写入防半截损坏；
 * - 最多保留最近 100 条，新的在前；1.5 秒内完全相同的报错自动去重；
 * - 不上传、不随 ZIP/ADIF 备份导出，可在设置或记录页一键清空。
 */
public final class VoiceHistoryStore {
    public static final int MAX_ITEMS = 100;
    private static final String FILE_NAME = "voice_history_v1.json";
    private static final Object LOCK = new Object();

    public static final class Item {
        public long timeMs;
        public long costMs;
        public String entryMode = "";   // 点按语音 / 音量键 PTT
        public String channel = "";     // AI 原声直传 / 系统听写+AI纠错 / 本地离线规则 等
        public String status = "";      // AI_OK / LOCAL_OK / CLEAR / SAVE / ERROR
        public String asrText = "";     // ASR 原声听写或系统听写原文
        public String llmRaw = "";      // AI 纠错返回的原始文本（JSON）
        public String systemPrompt = ""; // 当次实际发送的完整 System Prompt
        public String reasoningContent = ""; // 思考模式下的思维链内容（关闭思考时为空）
        public String reasoningEffort = "none"; // 当次思考档位：none / low / high
        public String resultJson = "";  // 清洗后的 VoiceQsoResult 序列化（用于一键回填）
        public String resultSummary = ""; // 列表直接展示的结果摘要
        public String note = "";        // 本地校验/降级说明（如近形本台拦截、AI 失败回退原因）
        public String errorMsg = "";    // 失败时的错误原因

        public JSONObject toJsonObject() {
            JSONObject o = new JSONObject();
            try {
                o.put("timeMs", timeMs);
                o.put("costMs", costMs);
                o.put("entryMode", entryMode != null ? entryMode : "");
                o.put("channel", channel != null ? channel : "");
                o.put("status", status != null ? status : "");
                o.put("asrText", asrText != null ? asrText : "");
                o.put("llmRaw", llmRaw != null ? llmRaw : "");
                o.put("systemPrompt", systemPrompt != null ? systemPrompt : "");
                o.put("reasoningContent", reasoningContent != null ? reasoningContent : "");
                o.put("reasoningEffort", reasoningEffort != null ? reasoningEffort : "none");
                o.put("resultJson", resultJson != null ? resultJson : "");
                o.put("resultSummary", resultSummary != null ? resultSummary : "");
                o.put("note", note != null ? note : "");
                o.put("errorMsg", errorMsg != null ? errorMsg : "");
            } catch (Exception ignored) {}
            return o;
        }

        static Item fromJsonObject(JSONObject o) {
            if (o == null) return null;
            Item it = new Item();
            it.timeMs = o.optLong("timeMs", 0L);
            it.costMs = o.optLong("costMs", 0L);
            it.entryMode = o.optString("entryMode", "");
            it.channel = o.optString("channel", "");
            it.status = o.optString("status", "");
            it.asrText = o.optString("asrText", "");
            it.llmRaw = o.optString("llmRaw", "");
            it.systemPrompt = o.optString("systemPrompt", "");
            it.reasoningContent = o.optString("reasoningContent", "");
            it.reasoningEffort = VoiceQsoSettings.normalizeThinkingEffort(o.optString("reasoningEffort", "none"));
            it.resultJson = o.optString("resultJson", "");
            it.resultSummary = o.optString("resultSummary", "");
            it.note = o.optString("note", "");
            it.errorMsg = o.optString("errorMsg", "");
            return it;
        }

        /** 生成一段便于复制给开发者排查的完整诊断文本（不含 API Key）。 */
        public String buildDiagnosticText() {
            StringBuilder sb = new StringBuilder();
            sb.append("【语音识别诊断记录】\n");
            sb.append("时间：").append(timeMs).append("\n");
            sb.append("入口/通道：").append(entryMode).append(" · ").append(channel).append("\n");
            sb.append("状态：").append(status).append("，耗时 ").append(costMs).append(" ms，思考档位：").append(VoiceQsoSettings.normalizeThinkingEffort(reasoningEffort)).append("\n");
            sb.append("原声/系统听写：\n").append(asrText.length() > 0 ? asrText : "（无）").append("\n");
            if (llmRaw.length() > 0) {
                sb.append("AI 纠错原始输出：\n").append(llmRaw).append("\n");
            }
            if (reasoningContent != null && reasoningContent.length() > 0) {
                sb.append("AI 思考过程：\n").append(reasoningContent).append("\n");
            }
            if (systemPrompt != null && systemPrompt.length() > 0) {
                sb.append("当次 System Prompt：\n").append(systemPrompt).append("\n");
            }
            sb.append("本地清洗后摘要：").append(resultSummary.length() > 0 ? resultSummary : "（无）").append("\n");
            if (note.length() > 0) sb.append("处理说明：").append(note).append("\n");
            if (errorMsg.length() > 0) sb.append("错误信息：").append(errorMsg).append("\n");
            if (resultJson.length() > 0) sb.append("结构化结果 JSON：").append(resultJson).append("\n");
            return sb.toString();
        }
    }

    private VoiceHistoryStore() {}

    private static File storeFile(Context c) {
        return new File(c.getApplicationContext().getFilesDir(), FILE_NAME);
    }

    public static List<Item> list(Context c) {
        synchronized (LOCK) {
            return readAll(c);
        }
    }

    public static int count(Context c) {
        synchronized (LOCK) {
            return readAll(c).size();
        }
    }

    public static void add(Context c, Item item) {
        if (item == null) return;
        synchronized (LOCK) {
            List<Item> all = readAll(c);
            if ("ERROR".equals(item.status) && all.size() > 0) {
                Item head = all.get(0);
                if ("ERROR".equals(head.status)
                        && head.errorMsg != null && head.errorMsg.equals(item.errorMsg)
                        && item.timeMs > 0 && Math.abs(item.timeMs - head.timeMs) < 1500L) {
                    return; // 1.5 秒内同一错误重复回调去重
                }
            }
            if (item.timeMs <= 0) item.timeMs = System.currentTimeMillis();
            all.add(0, item);
            while (all.size() > MAX_ITEMS) all.remove(all.size() - 1);
            writeAll(c, all);
        }
    }

    public static void clear(Context c) {
        synchronized (LOCK) {
            writeAll(c, new ArrayList<Item>());
        }
    }

    private static List<Item> readAll(Context c) {
        List<Item> out = new ArrayList<Item>();
        File f = storeFile(c);
        if (!f.isFile() || f.length() == 0) return out;
        InputStreamHolder h = new InputStreamHolder();
        try {
            FileInputStream in = new FileInputStream(f);
            h.in = in;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            String s = new String(bo.toByteArray(), Charset.forName("UTF-8")).trim();
            if (s.length() == 0) return out;
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length() && out.size() < MAX_ITEMS; i++) {
                JSONObject o = arr.optJSONObject(i);
                Item it = Item.fromJsonObject(o);
                if (it != null) out.add(it);
            }
        } catch (Exception ignored) {
        } finally {
            try { if (h.in != null) h.in.close(); } catch (Exception ignored) {}
        }
        return out;
    }

    private static final class InputStreamHolder {
        FileInputStream in;
    }

    private static void writeAll(Context c, List<Item> all) {
        File f = storeFile(c);
        File tmp = new File(f.getParentFile(), FILE_NAME + ".tmp");
        FileOutputStream out = null;
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < all.size() && i < MAX_ITEMS; i++) {
                arr.put(all.get(i).toJsonObject());
            }
            byte[] data = arr.toString().getBytes(Charset.forName("UTF-8"));
            out = new FileOutputStream(tmp, false);
            out.write(data);
            out.flush();
            try { out.getFD().sync(); } catch (Exception ignored) {}
            out.close();
            out = null;
            if (!tmp.renameTo(f)) {
                FileOutputStream fo = null;
                try {
                    fo = new FileOutputStream(f, false);
                    fo.write(data);
                    fo.flush();
                } finally {
                    try { if (fo != null) fo.close(); } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {
        } finally {
            try { if (out != null) out.close(); } catch (Exception ignored) {}
            if (tmp.exists()) {
                try { tmp.delete(); } catch (Exception ignored) {}
            }
        }
    }
}
