package com.laowangbenzun.qslcard;

/** 信号报告、UTC 时间与网格等录入辅助，不参与强制拦截。 */
public final class BandPlan {
    private static final String[] BANDS = {
            "160m", "80m", "60m", "40m", "30m", "20m", "17m", "15m", "12m", "10m", "6m", "2m", "70cm"
    };
    private static final double[][] RANGES_MHZ = {
            {1.800, 2.000},       // 160m
            {3.500, 3.900},       // 80m（IARU 三区常用范围）
            {5.3515, 5.3665},     // 60m
            {7.000, 7.200},       // 40m
            {10.100, 10.150},     // 30m
            {14.000, 14.350},     // 20m
            {18.068, 18.168},     // 17m
            {21.000, 21.450},     // 15m
            {24.890, 24.990},     // 12m
            {28.000, 29.700},     // 10m
            {50.000, 54.000},     // 6m
            {144.000, 146.000},   // 2m
            {430.000, 440.000}    // 70cm
    };
    private static final String[] REF_FREQS = {
            "1.900", "3.750", "5.357", "7.050", "10.136", "14.270", "18.120",
            "21.300", "24.950", "28.500", "50.150", "145.000", "438.500"
    };

    private BandPlan() {
    }

    /** 根据 MHz 频率字符串识别波段（如 14.270 -> 20m）；无法识别返回 ""。 */
    public static String bandForFreq(String mhzText) {
        Double mhz = parseMhz(mhzText);
        if (mhz == null || mhz.doubleValue() <= 0) return "";
        double v = mhz.doubleValue();
        for (int i = 0; i < BANDS.length; i++) {
            if (v >= RANGES_MHZ[i][0] && v <= RANGES_MHZ[i][1]) return BANDS[i];
        }
        return "";
    }

    /** 频率是否属于指定波段；未知/自定义波段不做限制，返回 true。 */
    public static boolean isFreqInBand(String mhzText, String band) {
        Double mhz = parseMhz(mhzText);
        if (mhz == null || mhz.doubleValue() <= 0) return false;
        String norm = normalizeBand(band);
        for (int i = 0; i < BANDS.length; i++) {
            if (BANDS[i].equalsIgnoreCase(norm)) {
                double v = mhz.doubleValue();
                return v >= RANGES_MHZ[i][0] && v <= RANGES_MHZ[i][1];
            }
        }
        return true;
    }

    /** 某波段的常用参考频率（MHz 字符串），未知波段返回 ""。 */
    public static String referenceFreqForBand(String band) {
        String norm = normalizeBand(band);
        for (int i = 0; i < BANDS.length; i++) {
            if (BANDS[i].equalsIgnoreCase(norm)) return REF_FREQS[i];
        }
        return "";
    }

    public static String normalizeBand(String band) {
        if (band == null) return "";
        String b = band.trim().toLowerCase(java.util.Locale.US);
        if (b.matches("[0-9]+(\\.[0-9]+)?")) return b + "m";
        return b;
    }

    private static Double parseMhz(String text) {
        if (text == null) return null;
        String s = text.trim().toUpperCase(java.util.Locale.US).replace("MHZ", "").trim();
        if (s.isEmpty()) return null;
        try {
            return Double.valueOf(Double.parseDouble(s));
        } catch (Throwable t) {
            return null;
        }
    }
}
