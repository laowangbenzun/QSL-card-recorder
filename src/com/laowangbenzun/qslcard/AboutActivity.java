package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

public class AboutActivity extends Activity {

    private Palette p;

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
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back);

        TextView title = text("关于", 18, p.text);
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

        ImageView badge = new ImageView(this);
        badge.setImageResource(R.drawable.ic_about_logo);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(88), dp(88));
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        blp.topMargin = dp(8);
        content.addView(badge, blp);

        TextView name = text("QSL卡片记录", 22, p.text);
        name.setTypeface(null, Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        content.addView(name, new LinearLayout.LayoutParams(-1, -2));

        TextView ver = text("版本 " + versionName() + " \u00b7 本地存储，不联网", 13, p.sub);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(4), 0, dp(20));
        content.addView(ver, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout descCard = card();
        TextView desc = text("为业余无线电爱好者准备的 QSL 卡片收藏册。"
                + "记录呼号、通联日期、波段、模式和卡片正反面照片，方便日后查找与回卡。"
                + "所有数据只保存在本机，不上传任何服务器。", 14, p.text);
        desc.setLineSpacing(dp(4), 1f);
        desc.setPadding(dp(16), dp(14), dp(16), dp(14));
        descCard.addView(desc, new LinearLayout.LayoutParams(-1, -2));
        content.addView(descCard, new LinearLayout.LayoutParams(-1, -2));

        TextView authorTitle = text("作者", 13, p.sub);
        authorTitle.setPadding(dp(4), dp(22), 0, dp(8));
        content.addView(authorTitle);

        LinearLayout authorCard = card();
        authorCard.setPadding(dp(16), dp(14), dp(16), dp(6));

        TextView authorName = text("BH6TJU", 17, p.text);
        authorName.setTypeface(null, Typeface.BOLD);
        authorCard.addView(authorName, new LinearLayout.LayoutParams(-1, -2));

        TextView authorNote = text("业余无线电爱好者", 12, p.sub);
        authorNote.setPadding(0, dp(4), 0, dp(8));
        authorCard.addView(authorNote, new LinearLayout.LayoutParams(-1, -2));

        TextView qrz = linkRow("QRZ 主页", "https://www.qrz.com/db/BH6TJU");
        authorCard.addView(qrz, new LinearLayout.LayoutParams(-1, -2));

        TextView mail = textRow("邮箱", "laowangbenzun@qq.com");
        mail.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:laowangbenzun@qq.com"));
                    startActivity(i);
                } catch (Exception e) {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("邮箱", "laowangbenzun@qq.com"));
                    Toast.makeText(AboutActivity.this, "没有邮件应用，邮箱已复制", Toast.LENGTH_SHORT).show();
                }
            }
        });
        authorCard.addView(mail, new LinearLayout.LayoutParams(-1, -2));

        TextView built = text("使用 DSH Go 构建", 13, p.sub);
        built.setPadding(0, dp(10), 0, dp(10));
        authorCard.addView(built, new LinearLayout.LayoutParams(-1, -2));
        content.addView(authorCard, new LinearLayout.LayoutParams(-1, -2));

        TextView licTitle = text("许可证", 13, p.sub);
        licTitle.setPadding(dp(4), dp(22), 0, dp(8));
        content.addView(licTitle);

        LinearLayout licCard = card();
        TextView lic = text("本程序是开源软件：你可以依据 GNU 通用公共许可证第 3 版（或更高版本）重新发布和修改它。"
                + "本程序不提供任何担保；完整条款见源码仓库中的 LICENSE 文件。", 13, p.text);
        lic.setLineSpacing(dp(3), 1f);
        lic.setPadding(dp(16), dp(14), dp(16), dp(14));
        licCard.addView(lic, new LinearLayout.LayoutParams(-1, -2));
        content.addView(licCard, new LinearLayout.LayoutParams(-1, -2));

        TextView logTitle = text("更新日志", 13, p.sub);
        logTitle.setPadding(dp(4), dp(22), 0, dp(8));
        content.addView(logTitle);

        for (Changelog.Entry e : Changelog.ALL) {
            content.addView(entryCard(e), new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private View entryCard(Changelog.Entry e) {
        LinearLayout c = card();
        c.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView v = text(e.version, 15, p.text);
        v.setTypeface(null, Typeface.BOLD);
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView d = text(e.date, 12, p.sub);
        row.addView(d);
        c.addView(row);

        for (String item : e.items) {
            TextView line = text("\u00b7 " + item, 13, p.sub);
            line.setPadding(0, dp(6), 0, 0);
            line.setLineSpacing(dp(2), 1f);
            c.addView(line);
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
    }


    private TextView linkRow(String label, final String url) {
        TextView t = textRow(label, url.replace("https://", ""));
        t.setTextColor(Palette.ACCENT);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception e) {
                    Toast.makeText(AboutActivity.this, "没有可打开链接的应用", Toast.LENGTH_SHORT).show();
                }
            }
        });
        return t;
    }

    private TextView textRow(String label, String value) {
        TextView t = text(label + "  " + value, 14, p.text);
        t.setPadding(0, dp(12), 0, dp(12));
        return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.card);
        bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        return c;
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return Changelog.ALL[0].version;
        }
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        return t;
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.fade_in, R.anim.slide_down_out);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
