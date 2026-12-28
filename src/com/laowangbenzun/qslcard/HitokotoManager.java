package com.laowangbenzun.qslcard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 主页一言签名状态协调器：
 * - 每次应用进程启动最多 GET 一次（切页、横滑、旋转重建 Activity 均不重复联网）；
 * - 请求不携带任何用户信息；结果缓存到本机私有 SharedPreferences，断网/超时/限流时静默兜底，绝不弹报错；
 * - 点击副标题只从本地内置句池换一句（纯本地，绝不额外联网）；
 * - 监听者使用弱引用并在主线程回调，防止 Activity 泄漏；
 * - 支持离线测试隔离：未显式注入 mock Transport 时，离线测试 JVM 不会访问公网。
 */
public final class HitokotoManager {

    public interface Listener {
        void onHitokotoUpdated(HitokotoClient.HitokotoItem item);
    }

    private static final Object LOCK = new Object();
    private static final String CACHE_PREFS = "hitokoto_cache";
    private static final String KEY_LAST_JSON = "last_item_json";

    private static boolean sProcessFetchAttempted;
    private static HitokotoClient.HitokotoItem sCurrent;
    private static TransportOverride sTransportForTest;
    private static final List<WeakReference<Listener>> LISTENERS = new ArrayList<WeakReference<Listener>>();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final Random RANDOM = new Random();

    private interface TransportOverride {
        HitokotoClient.Transport get();
    }

    /** 本地兜底句池：全部为 <=20 字的经典名句与电波寄语，断网/限流时也能优雅显示。 */
    private static final String[][] LOCAL_FALLBACKS = new String[][]{
        {"海内存知己，天涯若比邻", "王勃 · 送杜少府之任蜀州"},
        {"海上生明月，天涯共此时", "张九龄 · 望月怀远"},
        {"欲穷千里目，更上一层楼", "王之涣 · 登鹳雀楼"},
        {"会当凌绝顶，一览众山小", "杜甫 · 望岳"},
        {"长风破浪会有时，直挂云帆济沧海", "李白 · 行路难"},
        {"莫愁前路无知己，天下谁人不识君", "高适 · 别董大"},
        {"青山一道同云雨，明月何曾是两乡", "王昌龄 · 送柴侍御"},
        {"不畏浮云遮望眼，自缘身在最高层", "王安石 · 登飞来峰"},
        {"路漫漫其修远兮，吾将上下而求索", "屈原 · 离骚"},
        {"纸上得来终觉浅，绝知此事要躬行", "陆游 · 冬夜读书示子聿"},
        {"73！愿每一声 CQ 都有回响", "本地电波寄语"},
        {"电波穿越山海，热爱终会相逢", "本地电波寄语"}
    };

    private HitokotoManager() {
    }

    /** 在已通过 Consent.hasAgreed 检查的主页 onCreate 末尾调用。 */
    public static void onAppMainActivityStart(final Context ctx) {
        if (ctx == null || !Consent.hasAgreed(ctx)) return;
        final Context app = ctx.getApplicationContext();
        boolean shouldSpawn;
        synchronized (LOCK) {
            if (sProcessFetchAttempted || !Defaults.hitokotoEnabled(app)) {
                shouldSpawn = false;
            } else if (resolveTransportLocked() == null) {
                // 测试离线保护：未注入 mock 时直接保持主页固定副标题，不开线程不打外网
                shouldSpawn = false;
            } else {
                shouldSpawn = true;
            }
        }
        if (!shouldSpawn) return;
        startAsyncWorker(app);
    }

    private static Thread startAsyncWorker(final Context app) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                final HitokotoClient.HitokotoItem res = performStartupFetchIfNeeded(app);
                MAIN_HANDLER.post(new Runnable() {
                    @Override
                    public void run() {
                        notifyListenersOnMain(res);
                    }
                });
            }
        }, "hitokoto-startup");
        t.start();
        return t;
    }

    /**
     * 同步执行「本次启动若尚未拉取且开关开启，则拉取一次」核心逻辑（可在测试线程直接调用，返回结果确定）。
     * 返回当前应展示的一言（网络新句、缓存句或本地兜底句）；开关关闭时返回 null。
     */
    public static HitokotoClient.HitokotoItem performStartupFetchIfNeeded(Context ctx) {
        if (ctx == null || !Consent.hasAgreed(ctx)) return null;
        Context app = ctx.getApplicationContext();
        HitokotoClient.Transport tr;
        synchronized (LOCK) {
            if (!Defaults.hitokotoEnabled(app)) return null;
            if (sProcessFetchAttempted) return currentItemLocked(app);
            tr = resolveTransportLocked();
            if (tr == null) return null;
            sProcessFetchAttempted = true;
        }

        HitokotoClient.HitokotoItem fresh = null;
        try {
            fresh = HitokotoClient.fetch(HitokotoClient.buildUrl(), tr);
        } catch (Exception ignored) {
            // 超时、断网、HTTP 400/500、JSON 非法均静默走本地/缓存兜底
        }
        if (fresh != null && fresh.text != null && fresh.text.length() > 0) {
            saveCached(app, fresh);
            synchronized (LOCK) {
                sCurrent = fresh;
            }
            return fresh;
        }

        HitokotoClient.HitokotoItem cur = currentItem(app);
        if (cur != null) return cur;
        HitokotoClient.HitokotoItem fb = randomLocalFallback(null);
        synchronized (LOCK) {
            sCurrent = fb;
        }
        return fb;
    }

    /** 当前会话应展示的一言（内存优先，其次上次持久化缓存；开关关闭返回 null）。 */
    public static HitokotoClient.HitokotoItem currentItem(Context ctx) {
        if (ctx == null) return null;
        synchronized (LOCK) {
            return currentItemLocked(ctx.getApplicationContext());
        }
    }

    private static HitokotoClient.HitokotoItem currentItemLocked(Context app) {
        if (sCurrent != null) return sCurrent;
        HitokotoClient.HitokotoItem cached = loadCached(app);
        if (cached != null) sCurrent = cached;
        return sCurrent;
    }

    /** 点按副标题「换一句本地寄语」：纯本地切换，绝不触发任何网络请求。 */
    public static HitokotoClient.HitokotoItem nextLocalFallback(Context ctx) {
        String avoid = null;
        synchronized (LOCK) {
            if (sCurrent != null) avoid = sCurrent.text;
        }
        HitokotoClient.HitokotoItem fb = randomLocalFallback(avoid);
        synchronized (LOCK) {
            sCurrent = fb;
        }
        return fb;
    }

    private static HitokotoClient.HitokotoItem randomLocalFallback(String avoidText) {
        String[][] pool = LOCAL_FALLBACKS;
        int idx = RANDOM.nextInt(pool.length);
        for (int tries = 0; tries < 5 && pool[idx][0].equals(avoidText); tries++) {
            idx = (idx + 1 + RANDOM.nextInt(pool.length - 1)) % pool.length;
        }
        HitokotoClient.HitokotoItem it = new HitokotoClient.HitokotoItem();
        it.text = pool[idx][0];
        it.from = pool[idx][1];
        it.fromWho = "";
        it.uuid = "";
        it.type = "local";
        it.localFallback = true;
        return it;
    }

    public static void registerListener(Listener l) {
        if (l == null) return;
        synchronized (LISTENERS) {
            for (int i = LISTENERS.size() - 1; i >= 0; i--) {
                WeakReference<Listener> wr = LISTENERS.get(i);
                if (wr.get() == null || wr.get() == l) LISTENERS.remove(i);
            }
            LISTENERS.add(new WeakReference<Listener>(l));
        }
    }

    public static void unregisterListener(Listener l) {
        synchronized (LISTENERS) {
            for (int i = LISTENERS.size() - 1; i >= 0; i--) {
                Listener x = LISTENERS.get(i).get();
                if (x == null || x == l) LISTENERS.remove(i);
            }
        }
    }

    private static void notifyListenersOnMain(final HitokotoClient.HitokotoItem item) {
        if (item == null) return;
        List<Listener> alive = new ArrayList<Listener>();
        synchronized (LISTENERS) {
            for (int i = LISTENERS.size() - 1; i >= 0; i--) {
                Listener x = LISTENERS.get(i).get();
                if (x == null) LISTENERS.remove(i);
                else alive.add(x);
            }
        }
        for (int i = 0; i < alive.size(); i++) {
            alive.get(i).onHitokotoUpdated(item);
        }
    }

    private static HitokotoClient.HitokotoItem loadCached(Context app) {
        try {
            String s = prefs(app).getString(KEY_LAST_JSON, "");
            return HitokotoClient.HitokotoItem.fromJson(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static void saveCached(Context app, HitokotoClient.HitokotoItem item) {
        if (item == null || item.localFallback) return; // 网络缓存只存真实接口句
        try {
            prefs(app).edit().putString(KEY_LAST_JSON, item.toJson()).apply();
        } catch (Exception ignored) {
        }
    }

    private static SharedPreferences prefs(Context app) {
        return app.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
    }

    private static HitokotoClient.Transport resolveTransportLocked() {
        if (sTransportForTest != null) return sTransportForTest.get();
        // 沙箱内 JVM 系统属性可能被 Robolectric 隔离，用测试专用类是否存在来绝对判定运行环境：
        // 正式 APK 的 dex 绝不含 org.robolectric.RuntimeEnvironment，必走真实网络；测试 JVM 未注入 mock 则绝不打公网。
        if (isRobolectricRuntime()) return null;
        return new HitokotoClient.DefaultTransport();
    }

    private static boolean isRobolectricRuntime() {
        try {
            Class.forName("org.robolectric.RuntimeEnvironment");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ---------- 测试专用辅助（包可见，业务代码不调用） ----------

    static void setTransportForTest(final HitokotoClient.Transport t) {
        synchronized (LOCK) {
            sTransportForTest = t == null ? null : new TransportOverride() {
                @Override
                public HitokotoClient.Transport get() {
                    return t;
                }
            };
        }
    }

    /** 仅重置进程内内存状态（保留磁盘缓存），模拟进程重启。 */
    static void resetMemoryForTest() {
        synchronized (LOCK) {
            sProcessFetchAttempted = false;
            sCurrent = null;
        }
    }

    static void resetForTest(Context ctx) {
        resetForTest();
        if (ctx != null) prefs(ctx.getApplicationContext()).edit().clear().commit();
    }

    /** 完整复位（含测试 Transport、监听器），供测试 tearDown 隔离。 */
    static void resetForTest() {
        resetMemoryForTest();
        synchronized (LOCK) {
            sTransportForTest = null;
        }
        synchronized (LISTENERS) {
            LISTENERS.clear();
        }
    }
}
