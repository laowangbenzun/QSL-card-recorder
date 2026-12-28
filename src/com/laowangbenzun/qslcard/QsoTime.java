package com.laowangbenzun.qslcard;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** UTC 通联时间工具：存储格式统一为 "HH:mm"，空字符串表示未填写（不伪造 00:00）。 */
public final class QsoTime {
    private QsoTime() {
    }

    /** 规范化 UTC 时间：支持 H:mm、HH:mm、HHmm；空输入返回 ""，非法返回 null。 */
    public static String normalize(String input) {
        if (input == null) return "";
        String s = input.trim();
        if (s.isEmpty()) return "";
        String h, m;
        if (s.indexOf(':') >= 0) {
            String[] parts = s.split(":");
            if (parts.length != 2) return null;
            h = parts[0].trim();
            m = parts[1].trim();
        } else {
            if (s.length() != 3 && s.length() != 4) return null;
            h = s.substring(0, s.length() - 2);
            m = s.substring(s.length() - 2);
        }
        if (!h.matches("[0-9]{1,2}") || !m.matches("[0-9]{1,2}")) return null;
        int hh = Integer.parseInt(h);
        int mm = Integer.parseInt(m);
        if (hh < 0 || hh > 23 || mm < 0 || mm > 59) return null;
        return String.format(Locale.US, "%02d:%02d", hh, mm);
    }

    /** 转成 ADIF TIME_ON 四位格式 HHMM；空或非法返回 ""。 */
    public static String toAdif(String timeOn) {
        String n = normalize(timeOn);
        if (n == null || n.isEmpty()) return "";
        return n.substring(0, 2) + n.substring(3, 5);
    }

    /** 当前 UTC 时间的 HH:mm（用于新建时快速填入“现在”）。 */
    public static String nowUtcHhmm() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    /** 把任意 UTC epoch 毫秒折算为“UTC 年月日对应的本地零点 epoch”（与 date 列存储约定一致）。 */
    public static long dayLocalEpochFromUtcMs(long utcMs) {
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        u.setTimeInMillis(utcMs);
        Calendar local = Calendar.getInstance();
        local.clear();
        local.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
        return local.getTimeInMillis();
    }

    /** 当前 UTC 日期对应的本地零点 epoch。 */
    public static long currentUtcDayLocalEpoch() {
        return dayLocalEpochFromUtcMs(System.currentTimeMillis());
    }

    /**
     * 把“通联日期”（本地零点 epoch，格式化出 yyyy-MM-dd 作为卡片上的 UTC 日期）与 UTC HH:mm
     * 换算为 UTC epoch 毫秒；缺时间或非法返回 0。
     */
    public static long toUtcEpoch(long dateMs, String timeOn) {
        String n = normalize(timeOn);
        if (n == null || n.isEmpty() || dateMs <= 0) return 0L;
        String dateStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(dateMs));
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        f.setLenient(false);
        String full = dateStr + " " + n;
        ParsePosition pos = new ParsePosition(0);
        Date d = f.parse(full, pos);
        return (d != null && pos.getIndex() == full.length()) ? d.getTime() : 0L;
    }

    /** 给用户的本地时间对照提示，例如 "08:30 本地时间" 或 "次日 00:30（本地，与 UTC 跨日）"。 */
    public static String localHint(long dateMs, String timeOn) {
        long utc = toUtcEpoch(dateMs, timeOn);
        if (utc <= 0) return "";
        SimpleDateFormat uf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        uf.setTimeZone(TimeZone.getTimeZone("UTC"));
        String utcDay = uf.format(new Date(utc));
        SimpleDateFormat lf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        String localFull = lf.format(new Date(utc));
        if (localFull.substring(0, 10).equals(utcDay)) {
            return localFull.substring(11);
        }
        String localDate = new SimpleDateFormat("MM-dd", Locale.US).format(new Date(utc));
        return localDate + " " + localFull.substring(11) + "（跨日）";
    }
}
