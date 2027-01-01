package com.laowangbenzun.qslcard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.zip.GZIPInputStream;

/**
 * GitHub Releases 更新检查客户端。
 * - 只读取公开的最新正式版信息，不携带用户数据、API Key 或设备标识；
 * - 不下载、不安装 APK，只把发布页与 APK 资产链接交给用户确认；
 * - 传输层可注入，离线单元测试不访问真实网络。
 */
public final class UpdateClient {

    public static final String API_URL =
            "https://api.github.com/repos/laowangbenzun/QSL-card-recorder/releases/latest";
    public static final String RELEASES_PAGE =
            "https://github.com/laowangbenzun/QSL-card-recorder/releases/latest";
    public static final int CONNECT_TIMEOUT_MS = 5000;
    public static final int READ_TIMEOUT_MS = 8000;
    public static final int MAX_BODY_BYTES = 512 * 1024;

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

    /** 生产环境默认 HTTPS GET 传输实现。 */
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
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
                conn.setRequestProperty("User-Agent", "QSLCardRecorder-Android/2.4");
                int code = conn.getResponseCode();
                String enc = conn.getContentEncoding();
                if (code >= 200 && code < 300) {
                    in = conn.getInputStream();
                    if ("gzip".equalsIgnoreCase(enc)) in = new GZIPInputStream(in);
                    return readLimited(in);
                }
                in = conn.getErrorStream();
                String snippet = "";
                if (in != null) {
                    try {
                        snippet = readLimited(in);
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

        private static String readLimited(InputStream in) throws IOException {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
                if (bos.size() > MAX_BODY_BYTES) throw new IOException("release response too large");
            }
            return new String(bos.toByteArray(), "UTF-8");
        }
    }

    /** 一条正式版发布信息。 */
    public static final class Release {
        public String version = "";
        public String tagName = "";
        public String title = "";
        public String notes = "";
        public String pageUrl = "";
        public String apkUrl = "";
        public String apkName = "";
    }

    private UpdateClient() {
    }

    /** 拉取最新正式版；服务端返回不可用或预发布版本时抛异常。 */
    public static Release fetchLatest(Transport transport) throws Exception {
        if (transport == null) throw new IOException("transport is null");
        String body = transport.get(API_URL, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
        Release release = parseLatestRelease(body);
        if (release == null) throw new IOException("invalid release payload");
        return release;
    }

    /** 解析 GitHub latest release JSON；草稿/预发布、无合法 tag 或空正文返回 null。 */
    public static Release parseLatestRelease(String body) {
        if (body == null || body.trim().length() == 0) return null;
        try {
            JSONObject o = new JSONObject(body.trim());
            if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) return null;
            String tag = optStringSafe(o, "tag_name");
            String version = normalizeVersion(tag);
            if (version.length() == 0) return null;

            Release r = new Release();
            r.tagName = tag;
            r.version = version;
            r.title = optStringSafe(o, "name");
            if (r.title.length() == 0) r.title = "版本 " + version;
            String notes = optStringSafe(o, "body");
            if (notes.length() > 12000) notes = notes.substring(0, 11997) + "…";
            r.notes = notes;
            String page = optStringSafe(o, "html_url");
            r.pageUrl = isHttpUrl(page) ? page : RELEASES_PAGE;

            JSONArray assets = o.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    String name = optStringSafe(a, "name");
                    String url = optStringSafe(a, "browser_download_url");
                    if (isHttpUrl(url) && name.toLowerCase(java.util.Locale.US).endsWith(".apk")) {
                        r.apkName = name;
                        r.apkUrl = url;
                        break;
                    }
                }
            }
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    /** 去掉常见的 v/V 前缀，供版本展示与数字比较使用。 */
    public static String normalizeVersion(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.length() > 1 && (s.charAt(0) == 'v' || s.charAt(0) == 'V')) s = s.substring(1).trim();
        return s;
    }

    /** 语义化版本数字比较：2.4 > 2.3.9 > 2.3；缺失段按 0 处理，无法解析视为不更新。 */
    public static boolean isNewer(String currentVersion, String candidateVersion) {
        int[] a = parseNumbers(currentVersion);
        int[] b = parseNumbers(candidateVersion);
        if (a == null || b == null) return false;
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int av = i < a.length ? a[i] : 0;
            int bv = i < b.length ? b[i] : 0;
            if (bv > av) return true;
            if (bv < av) return false;
        }
        return false;
    }

    private static int[] parseNumbers(String raw) {
        String s = normalizeVersion(raw);
        if (s.length() == 0) return null;
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.') digits.append(c);
            else break;
        }
        String[] parts = digits.toString().split("\\.");
        if (parts.length == 0 || parts[0].length() == 0) return null;
        int[] out = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                if (parts[i].length() == 0) return null;
                out[i] = Integer.parseInt(parts[i]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }

    private static boolean isHttpUrl(String value) {
        if (value == null || value.trim().length() == 0) return false;
        try {
            URI uri = new URI(value.trim());
            String scheme = uri.getScheme();
            return ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                    && uri.getHost() != null && uri.getHost().length() > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String optStringSafe(JSONObject o, String key) {
        if (o == null || o.isNull(key)) return "";
        String v = o.optString(key, "");
        if (v == null || "null".equals(v)) return "";
        return v.trim();
    }
}
