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

public class AboutActivity extends BasePage {

    private Palette p;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);

        Ui.applySystemBars(this, p);

        android.widget.FrameLayout rootFrame = new android.widget.FrameLayout(this);
        AuroraBackdrop aurora = new AuroraBackdrop(this, p);
        rootFrame.addView(aurora, new android.widget.FrameLayout.LayoutParams(-1, -1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        rootFrame.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(10), dp(16), dp(8));

        View back = Ui.backButton(this, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

        TextView title = text("关于", 20, p.text);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        header.addView(title, tlp);
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(8), dp(18), dp(36));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(rootFrame);

        ImageView badge = new ImageView(this);
        badge.setImageResource(R.drawable.ic_about_logo);
        badge.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Ui.roundClip(badge, dp(22), p.dark ? 0f : dp(2.5f));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(92), dp(92));
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        blp.topMargin = dp(12);
        content.addView(badge, blp);

        TextView name = text("QSL卡片记录", 24, p.text);
        name.setLetterSpacing(0.02f);
        name.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        content.addView(name, new LinearLayout.LayoutParams(-1, -2));

        TextView ver = text("版本 " + versionName() + " \u00b7 语音速记可选联网 · 一言与更新可关闭", 12.5f, p.sub);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(6), 0, dp(16));
        content.addView(ver, new LinearLayout.LayoutParams(-1, -2));

        TextView whatsNewBtn = Ui.primaryButton(this, p, "2.4 新特性一览");
        whatsNewBtn.setTextSize(14.5f);
        whatsNewBtn.setPadding(dp(16), dp(11), dp(16), dp(11));
        whatsNewBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(AboutActivity.this, WelcomeActivity.class));
                overridePendingTransition(R.anim.hyper_open_in, R.anim.fade_out);
            }
        });
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.bottomMargin = dp(16);
        content.addView(whatsNewBtn, nlp);

        LinearLayout descCard = card();
        TextView desc = text("为业余无线电爱好者准备的 QSL 卡片收藏册。"
                + "记录呼号、通联日期、波段、模式和卡片正反面照片，方便日后查找与回卡。"
                + "卡片与通联数据只保存在本机；仅在你主动使用 AI 语音速记或点击测试连接时，才会按所选模式调用第三方语音识别或大模型接口。"
                + "软件更新检查默认开启、最多每天查询一次 GitHub 公开的正式版信息（仅获取版本号、更新说明和下载链接，不携带呼号、日志或设备标识），可在设置中关闭，也可随时手动检查。", 14, p.text);
        desc.setLineSpacing(dp(4), 1f);
        desc.setPadding(dp(16), dp(14), dp(16), dp(14));
        descCard.addView(desc, new LinearLayout.LayoutParams(-1, -2));
        content.addView(descCard, new LinearLayout.LayoutParams(-1, -2));

        TextView authorTitle = text("作者", 13, p.sub);
        authorTitle.setPadding(dp(4), dp(22), 0, dp(8));
        content.addView(authorTitle);

        LinearLayout authorCard = card();
        authorCard.setPadding(dp(16), dp(14), dp(16), dp(10));

        TextView authorName = text("BH6TJU", 18, p.accent);
        authorName.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        authorCard.addView(authorName, new LinearLayout.LayoutParams(-1, -2));

        TextView authorNote = text("业余无线电爱好者", 12, p.sub);
        authorNote.setPadding(0, dp(4), 0, dp(8));
        authorCard.addView(authorNote, new LinearLayout.LayoutParams(-1, -2));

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

        TextView built = text("使用 DeepSeek V4.1 Flash / Kimi K3.2 Flash 构建", 13, p.sub);
        built.setLineSpacing(dp(2), 1.1f);
        built.setPadding(0, dp(10), 0, dp(8));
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

        // 页面底部居中标灰署名（版本小字保持原样，不影响既有合规说明断言）
        TextView poweredBy = text("powered by laowangbenzun", 12f, p.sub);
        poweredBy.setGravity(Gravity.CENTER);
        poweredBy.setAlpha(0.85f);
        poweredBy.setLetterSpacing(0.04f);
        poweredBy.setTag("aboutPoweredBy");
        poweredBy.setPadding(0, dp(26), 0, dp(12));
        content.addView(poweredBy, new LinearLayout.LayoutParams(-1, -2));
    }

    private View entryCard(Changelog.Entry e) {
        LinearLayout c = card();
        c.setPadding(dp(18), dp(16), dp(18), dp(16));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView v = text(e.version, 13.5f, p.accent);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        v.setSingleLine(true);
        v.setBackground(GlassDrawable.tonal(this, p.accentSoft, dp(12)));
        v.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, -2);
        vlp.rightMargin = dp(8);
        row.addView(v, vlp);
        View sp = new View(this);
        row.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView d = text(e.date, 11.5f, p.sub);
        row.addView(d, new LinearLayout.LayoutParams(-2, -2));
        c.addView(row);

        for (String item : e.items) {
            TextView line = text("\u00b7 " + item, 13, p.text);
            line.setPadding(0, dp(8), 0, 0);
            line.setLineSpacing(dp(3), 1.15f);
            c.addView(line);
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
    }


    private TextView textRow(String label, String value) {
        TextView t = text(label + "  " + value, 14, p.text);
        t.setPadding(0, dp(12), 0, dp(12));
        return t;
    }
    private LinearLayout card() {
        return Ui.glassCard(this, p, 24, true);
    }

    private String versionName() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (v != null && !v.isEmpty()) return v;
        } catch (Exception ignored) {
        }
        return Changelog.ALL[0].version;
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
