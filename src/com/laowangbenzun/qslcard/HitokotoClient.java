package com.laowangbenzun.qslcard;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;

/**
 * 一言（hitokoto.cn）公益语句接口轻量客户端。
 * - 纯 HTTPS GET，无需 Key/签名，不携带任何用户或设备数据；
 * - 原生 HttpURLConnection + org.json，零第三方依赖；
 * - 传输层可注入，便于离线单元测试。
 */
public final class HitokotoClient {

    public static final String ENDPOINT = "https://v1.hitokoto.cn/";
    /** 默认只取诗词(i)、哲学名言(k)、文学(d)，避免动画台词或抖机灵梗句破坏工具气质。 */
    public static final String[] DEFAULT_CATEGORIES = new String[]{"i", "k", "d"};
    public static final int DEFAULT_MIN_LEN = 4;
    public static final int DEFAULT_MAX_LEN = 20;
    public static final int CONNECT_TIMEOUT_MS = 3000;
    public static final int READ_TIMEOUT_MS = 3500;

    public interface Transport {
        String get(String url, int connectTimeoutMs, int readTimeoutMs) throws Exception;
    }

    public static final class HttpException extends Exception {
        public final int statusCode;
        public final String snippet;

        public HttpException(int statusCode, String snippet) {
            super("HTTP " + statusCode);
            this.statusCode = statusCode;
            this.snippet = snippet == null ? "" : snippet;
        }
    }

    /** 生产环境默认 GET 传输实现。 */
    public static final class DefaultTransport implements Transport {
        @Override
        public String get(String url, int connectTimeoutMs, int readTimeoutMs) throws Exception {
            HttpURLConnection conn = null;
            InputStream in = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(connectTimeoutMs);
                conn.setReadTimeout(readTimeoutMs);
                conn.setUseCaches(false);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", "QSLCardRecorder-Android/2.4");
                int code = conn.getResponseCode();
                String enc = conn.getContentEncoding();
                if (code >= 200 && code < 300) {
                    in = conn.getInputStream();
                    if ("gzip".equalsIgnoreCase(enc)) in = new GZIPInputStream(in);
                    return readAll(in);
                }
                in = conn.getErrorStream();
                String snippet = "";
                if (in != null) {
                    try {
                        snippet = readAll(in);
                    } catch (Exception ignored) {
                    }
                }
                throw new HttpException(code, snippet);
            } finally {
                if (in != null) {
                    try { in.close(); } catch (Exception ignored) { }
                }
                if (conn != null) conn.disconnect();
            }
        }

        private static String readAll(InputStream in) throws IOException {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
                if (bos.size() > 65536) break; // 防御异常超大响应
            }
            return new String(bos.toByteArray(), "UTF-8");
        }
    }

    /** 一条一言句子。 */
    public static final class HitokotoItem {
        public String text = "";
        public String from = "";
        public String fromWho = "";
        public String uuid = "";
        public String type = "";
        public boolean localFallback;

        /** 人类可读的出处标签（严格处理 null，绝不出现字符串 "null"）。 */
        public String sourceLabel() {
            if (localFallback) {
                return from.length() > 0 ? from : "本地电波寄语";
            }
            String f = from.trim();
            String w = fromWho.trim();
            if (f.length() > 0 && w.length() > 0 && !f.equals(w)) return f + " · " + w;
            if (f.length() > 0) return f;
            if (w.length() > 0) return w;
            return "一言精选语句";
        }

        /** 官方原句详情页链接（官方建议展示一言时可附上来源链接）。 */
        public String pageUrl() {
            if (localFallback) return "";
            String u = uuid.trim();
            return u.length() > 0 ? "https://hitokoto.cn/?uuid=" + u : "";
        }

        public String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("text", text);
                o.put("from", from);
                o.put("from_who", fromWho);
                o.put("uuid", uuid);
                o.put("type", type);
                o.put("local", localFallback);
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        public static HitokotoItem fromJson(String json) {
            if (json == null || json.trim().length() == 0) return null;
            try {
                JSONObject o = new JSONObject(json);
                String t = cleanText(optStringSafe(o, "text"));
                if (t.length() == 0) return null;
                HitokotoItem it = new HitokotoItem();
                it.text = t;
                it.from = optStringSafe(o, "from");
                it.fromWho = optStringSafe(o, "from_who");
                it.uuid = optStringSafe(o, "uuid");
                it.type = optStringSafe(o, "type");
                it.localFallback = o.optBoolean("local", false);
                return it;
            } catch (Exception e) {
                return null;
            }
        }
    }

    private HitokotoClient() {
    }

    /** 构造默认 URL（c=i&c=k&c=d，长度 4~20 字）。 */
    public static String buildUrl() {
        return buildUrl(DEFAULT_CATEGORIES, DEFAULT_MIN_LEN, DEFAULT_MAX_LEN);
    }

    public static String buildUrl(String[] categories, int minLength, int maxLength) {
        int lo = minLength < 1 ? 1 : (minLength > 999 ? 999 : minLength);
        int hi = maxLength < lo + 1 ? lo + 1 : (maxLength > 1000 ? 1000 : maxLength);
        StringBuilder sb = new StringBuilder(ENDPOINT).append("?");
        String[] cats = (categories == null || categories.length == 0) ? DEFAULT_CATEGORIES : categories;
        boolean anyCat = false;
        for (int i = 0; i < cats.length; i++) {
            String c = cats[i] == null ? "" : cats[i].trim();
            if (c.length() == 1 && c.charAt(0) >= 'a' && c.charAt(0) <= 'l') {
                sb.append("c=").append(c).append('&');
                anyCat = true;
            }
        }
        if (!anyCat) sb.append("c=i&c=k&c=d&");
        sb.append("min_length=").append(lo)
          .append("&max_length=").append(hi)
          .append("&encode=json&charset=utf-8");
        return sb.toString();
    }

    /** 执行同步网络拉取；失败抛异常，返回前保证正文非空。 */
    public static HitokotoItem fetch(String url, Transport transport) throws Exception {
        if (transport == null) throw new IOException("transport is null");
        String body = transport.get(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
        HitokotoItem item = parseJson(body);
        if (item == null) throw new IOException("invalid hitokoto payload");
        return item;
    }

    /** 解析一言 JSON；遇到 HTTP 400 错误 JSON（无 hitokoto 字段）、空串或非法 JSON 时返回 null。 */
    public static HitokotoItem parseJson(String body) {
        if (body == null || body.trim().length() == 0) return null;
        try {
            JSONObject o = new JSONObject(body.trim());
            if (o.isNull("hitokoto")) return null;
            String t = cleanText(o.optString("hitokoto", ""));
            if (t.length() == 0) return null;
            // 防御：服务端错误体有时带 status 且无有效 uuid，但若无 hitokoto 已在上面被拦截
            HitokotoItem it = new HitokotoItem();
            it.text = t;
            it.from = optStringSafe(o, "from");
            it.fromWho = optStringSafe(o, "from_who");
            it.uuid = optStringSafe(o, "uuid");
            it.type = optStringSafe(o, "type");
            it.localFallback = false;
            return it;
        } catch (Exception e) {
            return null;
        }
    }

    /** 单行副标题展示：换行折叠为空格、压缩连续空格；超长兜底截断到 40 字。 */
    static String cleanText(String raw) {
        if (raw == null) return "";
        String s = raw.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim();
        while (s.contains("  ")) s = s.replace("  ", " ");
        if (s.length() > 40) s = s.substring(0, 39) + "…";
        return s;
    }

    private static String optStringSafe(JSONObject o, String key) {
        if (o == null || o.isNull(key)) return "";
        String v = o.optString(key, "");
        if (v == null || "null".equals(v)) return "";
        return v.trim();
    }
}
