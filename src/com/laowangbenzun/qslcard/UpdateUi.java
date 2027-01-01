package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/** 软件更新提示弹窗与发布页打开逻辑（只负责交互，不发起网络请求）。 */
public final class UpdateUi {

    private UpdateUi() {
    }

    public static void showUpdateAvailable(Activity activity, final UpdateClient.Release release) {
        if (activity == null || release == null || activity.isFinishing()) return;
        final Activity host = activity;
        StringBuilder msg = new StringBuilder();
        String current = UpdateManager.currentVersionName(host);
        if (current.length() > 0) msg.append("当前版本：").append(current).append('\n');
        msg.append("最新版本：").append(release.version).append("\n\n");
        String notes = release.notes == null ? "" : release.notes.trim();
        if (notes.length() == 0) {
            msg.append("新版本已发布，可前往发布页查看更新说明并下载。");
        } else {
            if (notes.length() > 1800) notes = notes.substring(0, 1800) + "\n…（完整说明见发布页）";
            msg.append(notes);
        }

        final String apkUrl = release.apkUrl == null ? "" : release.apkUrl.trim();
        final String pageUrl = release.pageUrl == null ? "" : release.pageUrl.trim();
        AlertDialog.Builder b = Ui.dialog(host)
                .setTitle("发现新版本 " + release.version)
                .setMessage(msg.toString())
                .setNegativeButton("稍后", null);
        if (apkUrl.length() > 0) {
            b.setPositiveButton("下载 APK", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    openUrl(host, apkUrl);
                }
            });
            if (pageUrl.length() > 0 && !pageUrl.equals(apkUrl)) {
                b.setNeutralButton("发布页", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        openUrl(host, pageUrl);
                    }
                });
            }
        } else if (pageUrl.length() > 0) {
            b.setPositiveButton("打开发布页", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    openUrl(host, pageUrl);
                }
            });
        } else {
            b.setPositiveButton("知道了", null);
        }
        b.show();
    }

    /** 只打开 http/https 链接；失败时提示，不让外部 Intent 异常打断界面。 */
    public static boolean openUrl(Activity activity, String url) {
        if (activity == null || url == null) return false;
        String u = url.trim();
        if (!(u.startsWith("https://") || u.startsWith("http://"))) return false;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            activity.startActivity(i);
            return true;
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "没有可打开链接的应用", Toast.LENGTH_SHORT).show();
            return false;
        } catch (Exception e) {
            Toast.makeText(activity, "无法打开下载链接", Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
