package com.laowangbenzun.qslcard;

import org.junit.Test;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.*;

public class QsoToolsTest {

    @Test
    public void testBandForFreqCommonBandsAndBoundaries() {
        assertEquals("20m", BandPlan.bandForFreq("14.270"));
        assertEquals("20m", BandPlan.bandForFreq("14.074"));
        assertEquals("20m", BandPlan.bandForFreq("14.000"));
        assertEquals("20m", BandPlan.bandForFreq("14.350"));
        assertEquals("", BandPlan.bandForFreq("14.351"));
        assertEquals("40m", BandPlan.bandForFreq("7.074"));
        assertEquals("40m", BandPlan.bandForFreq("7.200"));
        assertEquals("", BandPlan.bandForFreq("7.205"));
        assertEquals("80m", BandPlan.bandForFreq("3.750"));
        assertEquals("30m", BandPlan.bandForFreq("10.136"));
        assertEquals("17m", BandPlan.bandForFreq("18.110"));
        assertEquals("15m", BandPlan.bandForFreq("21.074"));
        assertEquals("12m", BandPlan.bandForFreq("24.915"));
        assertEquals("10m", BandPlan.bandForFreq("28.500"));
        assertEquals("6m", BandPlan.bandForFreq("50.313"));
        assertEquals("2m", BandPlan.bandForFreq("145.000"));
        assertEquals("70cm", BandPlan.bandForFreq("438.500"));
        assertEquals("160m", BandPlan.bandForFreq("1.900"));
        assertEquals("", BandPlan.bandForFreq("99.0"));
        assertEquals("", BandPlan.bandForFreq(""));
        assertEquals("", BandPlan.bandForFreq("abc"));
    }

    @Test
    public void testBandReferenceFreqAndInBand() {
        assertEquals("14.270", BandPlan.referenceFreqForBand("20m"));
        assertEquals("7.050", BandPlan.referenceFreqForBand("40M"));
        assertEquals("", BandPlan.referenceFreqForBand("unknown"));
        assertTrue(BandPlan.isFreqInBand("14.270", "20m"));
        assertFalse(BandPlan.isFreqInBand("14.270", "40m"));
        assertTrue("自定义波段不限制", BandPlan.isFreqInBand("27.185", "11m"));
        assertTrue(BandPlan.isFreqInBand("14.270", "20"));
    }

    @Test
    public void testQsoTimeNormalizeAndAdif() {
        assertEquals("08:05", QsoTime.normalize("8:05"));
        assertEquals("08:05", QsoTime.normalize("08:05"));
        assertEquals("23:59", QsoTime.normalize("2359"));
        assertEquals("00:00", QsoTime.normalize("000"));
        assertEquals("", QsoTime.normalize(""));
        assertEquals("", QsoTime.normalize(null));
        assertNull(QsoTime.normalize("24:00"));
        assertNull(QsoTime.normalize("12:60"));
        assertNull(QsoTime.normalize("12:3:45"));
        assertNull(QsoTime.normalize("abc"));
        assertEquals("0805", QsoTime.toAdif("08:05"));
        assertEquals("", QsoTime.toAdif(""));
    }

    @Test
    public void testUtcToLocalCrossDayInChina() throws Exception {
        TimeZone old = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            df.setLenient(false);
            long dec05LocalMidnight = df.parse("2025-12-05").getTime();

            long utcEpoch = QsoTime.toUtcEpoch(dec05LocalMidnight, "16:30");
            assertTrue(utcEpoch > 0);
            SimpleDateFormat uf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            uf.setTimeZone(TimeZone.getTimeZone("UTC"));
            assertEquals("2025-12-05 16:30", uf.format(new Date(utcEpoch)));

            String hint = QsoTime.localHint(dec05LocalMidnight, "16:30");
            assertTrue("UTC 16:30 在北京时间应是 12-06 00:30，实际提示=" + hint,
                    hint.contains("12-06") && hint.contains("00:30"));

            String sameDayHint = QsoTime.localHint(dec05LocalMidnight, "04:00");
            assertEquals("04:00 UTC 对应北京 12:00（同一天）", "12:00", sameDayHint);
        } finally {
            TimeZone.setDefault(old);
        }
    }

    @Test
    public void testGridLocatorNormalizeAndValidation() {
        assertEquals("OL23AB", GridLocator.normalize("ol23ab"));
        assertEquals("OL23", GridLocator.normalize("ol23"));
        assertEquals("OL23AB12", GridLocator.normalize("ol23ab12"));
        assertEquals("", GridLocator.normalize("  "));
        assertNull(GridLocator.normalize("ZZ23"));
        assertNull(GridLocator.normalize("OL2"));
        assertNull(GridLocator.normalize("OL23A"));
        assertNull(GridLocator.normalize("OL23YZ"));
        assertNull(GridLocator.normalize("OL23YZ9"));
    }

@Test
    public void testQsoTimeDayLocalEpochFromUtcHelpers() throws Exception {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
        sdf.setLenient(false);
        long utcLate = sdf.parse("2026-12-27 23:50").getTime();
        long dayLocal1 = QsoTime.dayLocalEpochFromUtcMs(utcLate);
        assertTrue("dayLocal 必须为正 epoch", dayLocal1 > 0);
        assertEquals("用本地零点日期 + 同一 UTC 时分应精确还原同一 UTC epoch",
                utcLate, QsoTime.toUtcEpoch(dayLocal1, "23:50"));

        // 跨 UTC 日界线：23:50Z + 20 分钟 = 次日 00:10Z，本地零点日期应推进到新的一天
        long utcNext = utcLate + 20L * 60L * 1000L;
        long dayLocal2 = QsoTime.dayLocalEpochFromUtcMs(utcNext);
        assertTrue("跨 UTC 日界线后本地零点日期应不同", dayLocal2 != dayLocal1);
        assertEquals(utcNext, QsoTime.toUtcEpoch(dayLocal2, "00:10"));

        long todayLocal = QsoTime.currentUtcDayLocalEpoch();
        long nowUtc = System.currentTimeMillis();
        assertTrue(Math.abs(QsoTime.toUtcEpoch(todayLocal, "12:00") - nowUtc) < 24L * 3600L * 1000L);
    }
}
