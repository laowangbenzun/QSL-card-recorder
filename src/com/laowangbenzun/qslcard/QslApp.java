package com.laowangbenzun.qslcard;

import android.app.Application;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 闪退堆栈写到应用内部 crash-log.txt，可在 设置 → 其他 → 运行日志 查看。
 */
public class QslApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    save(e);
                } catch (Throwable ignored) {
                }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    private void save(Throwable e) {
        StringWriter sw = new StringWriter();
        sw.write("===== ");
        sw.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        sw.write(" =====\n");
        sw.write("版本: " + versionName() + " (" + versionCode() + ")\n");
        sw.write("机型: " + Build.MANUFACTURER + " " + Build.MODEL + " / Android " + Build.VERSION.RELEASE + "\n");
        sw.write("线程: " + Thread.currentThread().getName() + "\n\n");
        PrintWriter pw = new PrintWriter(sw);
        e.printStackTrace(pw);
        pw.flush();
        String text = sw.toString();

        try {
            appendLogCapped(new File(getFilesDir(), "crash-log.txt"), text);
        } catch (Throwable ignored) {
        }
        // 外部应用专属目录保留一份方便拷出反馈，「清空日志」会同步删除两份。
        try {
            File dir = getExternalFilesDir(null);
            if (dir != null) {
                appendLogCapped(new File(dir, "crash-log.txt"), text);
            }
        } catch (Throwable ignored) {
        }
    }

    private static final long MAX_LOG_BYTES = 512L * 1024L;

    static void appendLogCapped(File f, String text) throws java.io.IOException {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        byte[] bytes = text.getBytes("UTF-8");
        boolean append = !(f.exists() && f.length() > MAX_LOG_BYTES);
        if (!append) {
            bytes = ("（早期崩溃日志超过 512KB，已自动截断重写）\n" + text).getBytes("UTF-8");
        }
        FileOutputStream fos = new FileOutputStream(f, append);
        try {
            fos.write(bytes);
        } finally {
            fos.close();
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable e) {
            return "?";
        }
    }

    private int versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Throwable e) {
            return 0;
        }
    }
}
