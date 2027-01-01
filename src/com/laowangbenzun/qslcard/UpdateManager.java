package com.laowangbenzun.qslcard;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;

/**
 * 软件更新检查协调器：
 * - 默认开启，每次启动最多每 24 小时自动检查一次（无论成功失败都会记录本次尝试）；
 * - 设置里可关闭自动检查，关闭后仍可手动检查；
 * - 手动检查不受每日一次限制；
 * - 网络请求在后台线程执行，结果回到主线程；离线测试未注入 Transport 时不访问公网。
 */
public final class UpdateManager {

    public static final long AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;

    public enum Status {
        SKIPPED, BUSY, UP_TO_DATE, UPDATE_AVAILABLE, ERROR
    }

    public static final class Result {
        public final Status status;
        public final UpdateClient.Release release;
        public final String message;

        Result(Status status, UpdateClient.Release release, String message) {
            this.status = status;
            this.release = release;
            this.message = message == null ? "" : message;
        }

        public boolean hasUpdate() {
            return status == Status.UPDATE_AVAILABLE && release != null;
        }
    }

    public interface Callback {
        void onResult(Result result);
    }

    private static final Object LOCK = new Object();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static UpdateClient.Transport sTransportForTest;
    private static String sCurrentVersionForTest;
    private static boolean sInFlight;

    private UpdateManager() {
    }

    /** 自动检查：满足同意/开关/24 小时间隔时才联网；同步核心，测试可直接调用。 */
    public static Result performAutoCheckIfDue(Context ctx, long nowMs,
                                               String currentVersion, UpdateClient.Transport transport) {
        if (ctx == null || transport == null) return skipped();
        Context app = ctx.getApplicationContext();
        synchronized (LOCK) {
            if (!Consent.hasAgreed(app) || !Defaults.autoUpdateCheckEnabled(app)) return skipped();
            if (!isDue(Defaults.lastUpdateCheckMs(app), nowMs)) return skipped();
        }
        if (currentVersion == null || currentVersion.trim().length() == 0) return error("无法读取当前版本");
        Defaults.setLastUpdateCheckMs(app, nowMs);
        return performNetworkCheck(currentVersion, transport);
    }

    /** 手动检查：不受自动开关与每日一次限制，但同样只在已同意协议后可用。 */
    public static Result performCheck(Context ctx, String currentVersion, UpdateClient.Transport transport) {
        if (ctx == null || transport == null) return error("当前环境无法检查更新");
        Context app = ctx.getApplicationContext();
        if (!Consent.hasAgreed(app)) return skipped();
        if (currentVersion == null || currentVersion.trim().length() == 0) return error("无法读取当前版本");
        Defaults.setLastUpdateCheckMs(app, System.currentTimeMillis());
        return performNetworkCheck(currentVersion, transport);
    }

    /** 自动检查异步入口：返回是否真的开始了网络请求；不满足条件时静默跳过。 */
    public static boolean requestAutoCheckIfDue(Context ctx, Callback callback) {
        if (ctx == null) return false;
        final Context app = ctx.getApplicationContext();
        final long now = System.currentTimeMillis();
        final String version;
        final UpdateClient.Transport transport;
        synchronized (LOCK) {
            if (!Consent.hasAgreed(app) || !Defaults.autoUpdateCheckEnabled(app)) return false;
            if (!isDue(Defaults.lastUpdateCheckMs(app), now) || sInFlight) return false;
            transport = resolveTransportLocked();
            if (transport == null) return false;
            version = currentVersionName(app);
            if (version.length() == 0) return false;
            sInFlight = true;
            Defaults.setLastUpdateCheckMs(app, now);
        }
        startWorker(version, transport, callback);
        return true;
    }

    /** 手动检查异步入口：即使不联网也会在主线程回调结果，便于设置页恢复状态。 */
    public static void requestCheck(Context ctx, final Callback callback) {
        if (ctx == null || callback == null) return;
        final Context app = ctx.getApplicationContext();
        final String version;
        final UpdateClient.Transport transport;
        synchronized (LOCK) {
            if (!Consent.hasAgreed(app)) {
                postResult(callback, skipped());
                return;
            }
            if (sInFlight) {
                postResult(callback, new Result(Status.BUSY, null, "正在检查更新，请稍候"));
                return;
            }
            transport = resolveTransportLocked();
            if (transport == null) {
                postResult(callback, error("当前环境无法检查更新"));
                return;
            }
            version = currentVersionName(app);
            if (version.length() == 0) {
                postResult(callback, error("无法读取当前版本"));
                return;
            }
            sInFlight = true;
            Defaults.setLastUpdateCheckMs(app, System.currentTimeMillis());
        }
        startWorker(version, transport, callback);
    }

    /** 当前应用版本名（来自 manifest / PackageManager）。 */
    public static String currentVersionName(Context ctx) {
        synchronized (LOCK) {
            if (sCurrentVersionForTest != null) return sCurrentVersionForTest;
        }
        if (ctx == null) return "";
        try {
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            String v = info.versionName;
            return v == null ? "" : v.trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static void startWorker(final String currentVersion,
                                    final UpdateClient.Transport transport,
                                    final Callback callback) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                Result result = performNetworkCheck(currentVersion, transport);
                synchronized (LOCK) {
                    sInFlight = false;
                }
                if (callback != null) postResult(callback, result);
            }
        }, "update-check");
        t.setDaemon(true);
        t.start();
    }

    private static void postResult(final Callback callback, final Result result) {
        MAIN_HANDLER.post(new Runnable() {
            @Override
            public void run() {
                callback.onResult(result);
            }
        });
    }

    private static Result performNetworkCheck(String currentVersion, UpdateClient.Transport transport) {
        final UpdateClient.Release latest;
        try {
            latest = UpdateClient.fetchLatest(transport);
        } catch (UpdateClient.HttpException e) {
            if (e.statusCode == 404) return error("暂未找到已发布的正式版本");
            if (e.statusCode == 403 || e.statusCode == 429) return error("更新服务请求过于频繁，请稍后再试");
            return error("检查更新失败（HTTP " + e.statusCode + "）");
        } catch (Exception e) {
            return error("检查更新失败，请检查网络后重试");
        }
        if (latest == null) return error("更新信息无效，请稍后再试");
        if (UpdateClient.isNewer(currentVersion, latest.version)) {
            return new Result(Status.UPDATE_AVAILABLE, latest, "");
        }
        return new Result(Status.UP_TO_DATE, null, "");
    }

    private static boolean isDue(long lastMs, long nowMs) {
        if (lastMs <= 0) return true;
        if (nowMs < lastMs) return true; // 系统时间被调早时补一次，避免永远不再检查
        return nowMs - lastMs >= AUTO_CHECK_INTERVAL_MS;
    }

    private static Result skipped() {
        return new Result(Status.SKIPPED, null, "");
    }

    private static Result error(String message) {
        return new Result(Status.ERROR, null, message);
    }

    private static UpdateClient.Transport resolveTransportLocked() {
        if (sTransportForTest != null) return sTransportForTest;
        if (isRobolectricRuntime()) return null;
        return new UpdateClient.DefaultTransport();
    }

    private static boolean isRobolectricRuntime() {
        try {
            Class.forName("org.robolectric.RuntimeEnvironment");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ---------- 测试专用辅助（包内可见，业务代码不调用） ----------

    static void setTransportForTest(UpdateClient.Transport transport) {
        synchronized (LOCK) {
            sTransportForTest = transport;
        }
    }

    static void setCurrentVersionForTest(String version) {
        synchronized (LOCK) {
            sCurrentVersionForTest = version;
        }
    }

    static void resetForTest() {
        synchronized (LOCK) {
            sTransportForTest = null;
            sCurrentVersionForTest = null;
            sInFlight = false;
        }
    }
}
