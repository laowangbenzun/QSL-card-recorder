package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/** 应用内查看崩溃日志，不再写文件到下载目录。 */
public class LogActivity extends Activity {

    private Palette p;
    private TextView body;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (p.dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(6), dp(16), dp(6));
        TextView back = text("\u2039", 32, p.text);
        back.setPadding(dp(10), 0, dp(10), 0);
        back.setClickable(true);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        header.addView(back);
        TextView title = text("运行日志", 18, p.text);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(6);
        header.addView(title, tlp);
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(36));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        TextView tip = text("闪退时会把堆栈记在这里，方便反馈问题。内容只保存在本机，不会上传。",
                13, p.sub);
        tip.setLineSpacing(dp(3), 1f);
        content.addView(tip, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.card);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        body = text("", 12, p.text);
        body.setTypeface(Typeface.MONOSPACE);
        body.setLineSpacing(dp(2), 1f);
        body.setTextIsSelectable(true);
        card.addView(body, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(14);
        content.addView(card, clp);

        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setPadding(0, dp(14), 0, 0);
        TextView copy = text("复制日志", 13, Palette.ACCENT);
        copy.setPadding(dp(2), dp(8), dp(18), dp(8));
        copy.setClickable(true);
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { copyLog(); }
        });
        tools.addView(copy);
        TextView clear = text("清空日志", 13, p.sub);
        clear.setPadding(dp(2), dp(8), dp(18), dp(8));
        clear.setClickable(true);
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { confirmClear(); }
        });
        tools.addView(clear);
        content.addView(tools, new LinearLayout.LayoutParams(-1, -2));

        refresh();
    }

    private File logFile() {
        return new File(getFilesDir(), "crash-log.txt");
    }

    private void refresh() {
        File f = logFile();
        if (!f.exists() || f.length() == 0) {
            body.setText("还没有崩溃记录。");
            return;
        }
        String s = read(f);
        if (s.length() > 20000) {
            s = "（只显示最后一段）\n" + s.substring(s.length() - 20000);
        }
        body.setText(s);
    }

    private String read(File f) {
        InputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "读取日志失败：" + e;
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) { }
        }
    }

    private void copyLog() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("QSL 运行日志", body.getText().toString()));
        Toast.makeText(this, "日志已复制", Toast.LENGTH_SHORT).show();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("清空运行日志")
                .setMessage("只会删掉这份崩溃记录，卡片数据不受影响。")
                .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        logFile().delete();
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private TextView text(String s, float size, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        v.setTextColor(color);
        return v;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
