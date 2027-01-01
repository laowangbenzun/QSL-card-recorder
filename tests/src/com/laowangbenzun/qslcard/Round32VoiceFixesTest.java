package com.laowangbenzun.qslcard;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** 第 32 号测试包：定性功率保留到备注 + 思考档 token 预算与截断重试。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class Round32VoiceFixesTest {

    private static final String TRUNCATED = "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"role\":\"assistant\",\"content\":\"\",\"reasoning_content\":\"推理到一半\"}}]}";
    private static final String PARTIAL_JSON = "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"call\\\":\\\"BG4DXC\\\"\",\"reasoning_content\":\"推理到一半\"}}]}";
    private static final String OK = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"call\\\":\\\"BG4DXC\\\",\\\"rstSent\\\":\\\"59\\\"}\",\"reasoning_content\":\"核对完成\"}}]}";

    private static class CaptureTransport implements AiVoiceEngine.HttpTransport {
        final List<String> bodies = new ArrayList<String>();
        final List<Integer> timeouts = new ArrayList<Integer>();
        String firstReply;
        String secondReply;
        int calls;

        public String post(String u, String ct, byte[] b, Map<String, String> h, int c, int r) {
            bodies.add(new String(b, StandardCharsets.UTF_8));
            timeouts.add(r);
            calls++;
            return calls == 1 ? firstReply : secondReply;
        }
    }

    @Test
    public void testQualitativePowerIsKeptInCommentLocallyAndByAiSanitize() throws Exception {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";

        // 本地规则：只说「高功率」没有瓦数，power 保持空串，描述进备注
        VoiceQsoResult local = VoiceQsoParser.parse("BH6TJU 这里是 BG4DXC 高功率发射 信号五九", h);
        assertEquals("BG4DXC", local.call);
        assertEquals("高功率不能编造数字", "", local.power);
        assertTrue("高功率描述必须保留到备注: " + local.comment, local.comment.contains("高功率"));
        assertEquals("59", local.rstSent);

        // 具体瓦数 + 定性描述：数值进 power，定性描述进 comment
        VoiceQsoResult both = VoiceQsoParser.parse("BG4DXC 功率十瓦 高功率发射 信号五九", h);
        assertEquals("10", both.power);
        assertTrue("定性描述应保留: " + both.comment, both.comment.contains("高功率"));

        // 「小功率」继续作为 /QRP 后缀，不能额外污染备注
        VoiceQsoResult small = VoiceQsoParser.parse("BG4DXC 小功率 信号五九", h);
        assertEquals("小功率不进入备注", "", small.comment);
        assertTrue("小功率仍走 /QRP 后缀", small.call.contains("/QRP") || small.altCalls.toString().contains("/QRP"));

        // AI 漏填时从原声转写兜底进 comment
        VoiceQsoResult ai = AiVoiceEngine.parseAndSanitizeContent(
                "{\"call\":\"BG4DXC\",\"power\":\"\",\"comment\":\"\",\"rstSent\":\"59\"}", h,
                "BH6TJU 这里是 BG4DXC 高功率发射 信号五九");
        assertEquals("", ai.power);
        assertTrue("AI 清洗后备注须包含高功率: " + ai.comment, ai.comment.contains("高功率"));

        // AI 已把描述写进备注时不重复
        VoiceQsoResult dedup = AiVoiceEngine.parseAndSanitizeContent(
                "{\"call\":\"BG4DXC\",\"power\":\"\",\"comment\":\"高功率发射\"}", h,
                "BH6TJU 这里是 BG4DXC 高功率发射 信号五九");
        assertEquals("高功率发射", dedup.comment);

        // 提示词明确要求：定性功率不编数字、保留到 comment
        String prompt = AiVoiceEngine.buildSystemPrompt(h);
        assertTrue(prompt.contains("定性功率"));
        assertTrue(prompt.contains("高功率"));
        assertTrue(prompt.contains("comment"));
    }

    @Test
    public void testThinkingBudgetsAndRetryAfterLengthTruncation() throws Exception {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";

        // 低档：第一轮 8192 被截断，重试翻倍到 16384 成功
        CaptureTransport low = new CaptureTransport();
        low.firstReply = TRUNCATED;
        low.secondReply = OK;
        VoiceQsoResult lowResult = AiVoiceEngine.parseTextWithAi(low, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "BG4DXC 信号五九", h, "low");
        assertEquals(2, low.bodies.size());
        assertEquals(8192, new JSONObject(low.bodies.get(0)).getInt("max_tokens"));
        assertEquals(16384, new JSONObject(low.bodies.get(1)).getInt("max_tokens"));
        assertEquals(60000, low.timeouts.get(0).intValue());
        assertEquals(60000, low.timeouts.get(1).intValue());
        assertEquals("AI", lowResult.source);
        assertEquals("BG4DXC", lowResult.call);
        assertEquals("核对完成", lowResult.reasoningContent);

        // 高档：第一轮 16384，截断后重试 32768
        CaptureTransport high = new CaptureTransport();
        high.firstReply = TRUNCATED;
        high.secondReply = OK;
        VoiceQsoResult highResult = AiVoiceEngine.parseTextWithAi(high, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "BG4DXC 信号五九", h, "high");
        assertEquals(2, high.bodies.size());
        assertEquals(16384, new JSONObject(high.bodies.get(0)).getInt("max_tokens"));
        assertEquals(32768, new JSONObject(high.bodies.get(1)).getInt("max_tokens"));
        assertEquals("AI", highResult.source);

        // 内容有半截 JSON 但 finish_reason=length：也应重试
        CaptureTransport partial = new CaptureTransport();
        partial.firstReply = PARTIAL_JSON;
        partial.secondReply = OK;
        VoiceQsoResult partialResult = AiVoiceEngine.parseTextWithAi(partial, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "BG4DXC 信号五九", h, "low");
        assertEquals(2, partial.bodies.size());
        assertEquals("AI", partialResult.source);
        assertEquals("BG4DXC", partialResult.call);
    }

    @Test
    public void testThinkingTruncationExhaustsRetryThenFallsBackToLocal() throws Exception {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = "BH6TJU";

        CaptureTransport t = new CaptureTransport();
        t.firstReply = TRUNCATED;
        t.secondReply = TRUNCATED;
        VoiceQsoResult r = AiVoiceEngine.parseTextWithAi(t, "https://api.deepseek.com", "sk-test",
                "deepseek-flash", "BG4DXC 信号五九", h, "low");
        assertEquals("思考档最多重试一次", 2, t.bodies.size());
        assertEquals("LOCAL", r.source);
        assertEquals("BG4DXC", r.call);
        assertTrue("截断原因须提示: " + r.note, r.note.contains("截断") && r.note.contains("思考"));
        assertTrue("之前半截思考链仍要留存: " + r.reasoningContent, r.reasoningContent.contains("推理到一半"));
    }
}
