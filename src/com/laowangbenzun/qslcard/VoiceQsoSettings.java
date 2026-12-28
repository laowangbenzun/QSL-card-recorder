package com.laowangbenzun.qslcard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * AI 语音速记配置（独立存放于私有 SharedPreferences「voice_qso」）。
 * 安全约束：API Key 绝不写入代码仓库，也不随 CSV/ZIP 备份或 ADIF 导出外发。
 */
public final class VoiceQsoSettings {

    public static final String DEFAULT_BASE_URL = "https://api.deepseek.com";
    public static final String DEFAULT_MODEL = "deepseek-flash";

    private VoiceQsoSettings() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("voice_qso", Context.MODE_PRIVATE);
    }

    public static String apiKey(Context c) {
        String s = prefs(c).getString("api_key", "");
        return s == null ? "" : s.trim();
    }

    public static void setApiKey(Context c, String v) {
        prefs(c).edit().putString("api_key", v == null ? "" : v.trim()).apply();
    }

    public static String baseUrl(Context c) {
        String s = prefs(c).getString("base_url", DEFAULT_BASE_URL);
        if (s == null || s.trim().length() == 0) return DEFAULT_BASE_URL;
        return s.trim();
    }

    public static void setBaseUrl(Context c, String v) {
        prefs(c).edit().putString("base_url", v == null ? "" : v.trim()).apply();
    }

    public static String model(Context c) {
        String s = prefs(c).getString("model", DEFAULT_MODEL);
        if (s == null || s.trim().length() == 0) return DEFAULT_MODEL;
        return s.trim();
    }

    public static void setModel(Context c, String v) {
        prefs(c).edit().putString("model", v == null ? "" : v.trim()).apply();
    }

    /** 云端 AI 增强总开关（关闭后纯本地规则离线解析）。 */
    public static boolean aiEnabled(Context c) {
        return prefs(c).getBoolean("ai_enabled", true);
    }

    public static void setAiEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean("ai_enabled", v).apply();
    }

    /** 音量键 PTT：在「通联」页按住音量上/下键说话、松手识别（默认开启，可随时关闭）。 */
    public static boolean volumePttEnabled(Context c) {
        return prefs(c).getBoolean("volume_ptt", true);
    }

    public static void setVolumePttEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean("volume_ptt", v).apply();
    }

    /** 点按麦克风时是否检测「人声后静音约 1.1 秒自动结束」（默认开启）。 */
    public static boolean autoStopOnSilence(Context c) {
        return prefs(c).getBoolean("auto_stop_silence", true);
    }

    public static void setAutoStopOnSilence(Context c, boolean v) {
        prefs(c).edit().putBoolean("auto_stop_silence", v).apply();
    }

    /** 识别后自动保存 QSO（默认关闭：先填表单高亮确认，由用户点「记录」入库）。 */
    public static boolean autoSaveQso(Context c) {
        return prefs(c).getBoolean("auto_save_qso", false);
    }

    public static void setAutoSaveQso(Context c, boolean v) {
        prefs(c).edit().putBoolean("auto_save_qso", v).apply();
    }

    // ===================== AI 纠错思考强度（三档，默认关闭思考） =====================
    public static final String THINKING_NONE = "none";
    public static final String THINKING_LOW = "low";
    public static final String THINKING_HIGH = "high";

    public static final String[] THINKING_EFFORT_KEYS = {THINKING_NONE, THINKING_LOW, THINKING_HIGH};
    public static final String[] THINKING_EFFORT_SHORT = {"关闭思考", "低档思考", "高档思考"};
    public static final String[] THINKING_EFFORT_LABELS = {
            "关闭思考（最快 · 约 1~2 秒直接输出）",
            "低档思考（均衡推荐 · 轻量推理先想再答）",
            "高档思考（深度纠错 · 推理最充分但更慢）"
    };
    public static final String[] THINKING_EFFORT_HINTS = {
            "适合节奏快的日常通联：模型直接给结果，不生成思维链，token 消耗最少",
            "适合嘈杂或多人互报语境：让模型先理清谁呼叫谁、谐音设备型号再输出 JSON（约 3~5 秒）",
            "适合极限纠错对照：更长推理链，耗时与 token 消耗更高，一般不建议日常开"
    };

    public static String normalizeThinkingEffort(String v) {
        if (v == null) return THINKING_NONE;
        String s = v.trim().toLowerCase(Locale.US);
        if (THINKING_LOW.equals(s)) return THINKING_LOW;
        if (THINKING_HIGH.equals(s)) return THINKING_HIGH;
        return THINKING_NONE;
    }

    /** 读取思考强度档位：none（默认关闭）/ low（低档思考）/ high（高档思考）。 */
    public static String thinkingEffort(Context c) {
        return normalizeThinkingEffort(prefs(c).getString("thinking_effort", THINKING_NONE));
    }

    public static void setThinkingEffort(Context c, String v) {
        prefs(c).edit().putString("thinking_effort", normalizeThinkingEffort(v)).apply();
    }

    public static int thinkingEffortIndex(Context c) {
        String eff = thinkingEffort(c);
        for (int i = 0; i < THINKING_EFFORT_KEYS.length; i++) {
            if (THINKING_EFFORT_KEYS[i].equals(eff)) return i;
        }
        return 0;
    }

    /** AI 原声双步：自录 WAV 直传 DeepSeek ASR + AI 纠错（非 DeepSeek 接口时自动走系统听写+AI 纠错）。 */
    public static final int MODE_AI_DIRECT = 0;
    /** 系统听写 + AI 纠错：系统语音识别出文字再交配置的 LLM 纠错。 */
    public static final int MODE_SYSTEM_ASR_AI = 1;
    /** 纯本地离线：系统听写文字 + 本地规则谐音解析（不消耗 API 额度、不填 Key 可用）。 */
    public static final int MODE_LOCAL_ONLY = 2;

    public static final String[] VOICE_MODE_LABELS = {
            "AI 原声直传（DeepSeek 双步 · 推荐）",
            "系统听写 + AI 纠错（兼容自定义模型）",
            "纯本地离线（系统听写 + 本地规则 · 免 Key）"
    };

    public static int voiceMode(Context c) {
        int v = prefs(c).getInt("voice_mode", MODE_AI_DIRECT);
        return (v >= MODE_AI_DIRECT && v <= MODE_LOCAL_ONLY) ? v : MODE_AI_DIRECT;
    }

    public static void setVoiceMode(Context c, int v) {
        prefs(c).edit().putInt("voice_mode", (v >= 0 && v <= 2) ? v : MODE_AI_DIRECT).apply();
    }

    /** 实际生效的模式：非 DeepSeek BaseUrl 时云端 ASR 端点不可用，自动按模式 1 走系统听写+LLM。 */
    public static int effectiveMode(Context c) {
        int m = voiceMode(c);
        if (m == MODE_AI_DIRECT && !isDeepSeekProvider(c)) return MODE_SYSTEM_ASR_AI;
        return m;
    }

    /** 是否为 DeepSeek 官方接口（决定是否走 DeepSeek 原声 ASR 与 thinking 关闭参数）。 */
    public static boolean isDeepSeekProvider(Context c) {
        String u = baseUrl(c).toLowerCase(Locale.US);
        return u.contains("deepseek.com") || u.contains("deepseek");
    }

    /** 判断监听触发来源是否为点按麦克风（调试/测试辅助）。 */
    public static String maskedKeySummary(Context c) {
        String k = apiKey(c);
        if (k.length() == 0) return "未填写 Key";
        if (k.length() <= 8) return "已填写（****）";
        return k.substring(0, 3) + "****" + k.substring(k.length() - 4);
    }
}
