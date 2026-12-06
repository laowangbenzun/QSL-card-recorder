package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Intent;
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

public class AgreementActivity extends Activity {

    private Palette p;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);

        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);

        TextView title = text("用户协议", 20, p.text);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dp(20), dp(18), dp(20), dp(4));
        root.addView(title);

        TextView hint = text("请阅读并同意以下条款后使用", 13, p.sub);
        hint.setPadding(dp(20), 0, dp(20), dp(8));
        root.addView(hint);

        ScrollView sv = new ScrollView(this);
        TextView body = text(AGREEMENT, 13.5f, p.text);
        body.setLineSpacing(dp(5), 1f);
        body.setPadding(dp(20), dp(4), dp(20), dp(24));
        sv.addView(body, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(16), dp(10), dp(16), dp(16));
        bar.setGravity(Gravity.CENTER_VERTICAL);

        TextView decline = text("不同意", 15, p.sub);
        decline.setGravity(Gravity.CENTER);
        decline.setPadding(0, dp(12), 0, dp(12));
        GradientDrawable dbg = new GradientDrawable();
        dbg.setColor(p.field);
        dbg.setCornerRadius(dp(23));
        decline.setBackground(dbg);
        decline.setClickable(true);
        decline.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(AgreementActivity.this)
                        .setTitle("确定不同意吗？")
                        .setMessage("不同意后将无法使用「QSL卡片记录」。你随时可以重新打开应用，阅读并同意本协议。")
                        .setNegativeButton("继续阅读", null)
                        .setPositiveButton("仍不同意", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                                finish();
                            }
                        })
                        .show();
            }
        });

        TextView agree = text("同意并继续", 15, 0xFFFFFFFF);
        agree.setGravity(Gravity.CENTER);
        agree.setPadding(0, dp(12), 0, dp(12));
        GradientDrawable abg = new GradientDrawable();
        abg.setColor(Palette.ACCENT);
        abg.setCornerRadius(dp(23));
        agree.setBackground(abg);
        agree.setClickable(true);
        agree.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Consent.setAgreed(AgreementActivity.this);
                startActivity(new Intent(AgreementActivity.this, MainActivity.class));
                overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                finish();
            }
        });

        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, -2, 1f);
        dlp.rightMargin = dp(10);
        bar.addView(decline, dlp);
        bar.addView(agree, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(bar);

        setContentView(root);
    }

    private static final String AGREEMENT =
            "更新日期：2026年12月6日\n\n"
                    + "一、服务说明\n"
                    + "1. 「QSL卡片记录」是一款本地卡片记录工具，帮助业余无线电爱好者保存 QSL 卡片的呼号、"
                    + "通联日期、波段、模式、卡片类别以及卡片正反面照片。\n"
                    + "2. 本软件面向业余无线电爱好者，供个人记录与整理使用。\n\n"
                    + "二、数据与隐私\n"
                    + "1. 本软件不联网、不上传、不收集任何个人信息，全部数据只保存在你的手机上。\n"
                    + "2. 相机与相册权限仅用于添加卡片照片，照片保存在应用私有目录，不会分享给第三方。\n"
                    + "3. 卸载应用会删除全部记录和照片，且无法恢复，请自行做好备份。\n"
                    + "4. 若你使用系统的备份、换机迁移等功能，相关数据由系统自行处理，与本软件无关。\n\n"
                    + "三、使用规范\n"
                    + "1. 请确保录入内容真实、合法，不侵犯他人著作权、隐私权等合法权益。\n"
                    + "2. 不得利用本软件从事任何违反法律法规或业余无线电管理规定的活动。\n"
                    + "3. 记录内容的准确性由使用者自行核实，开发者不对录入内容负责。\n\n"
                    + "四、责任说明\n"
                    + "1. 软件按现状提供，开发者不对记录内容的完整性、准确性作任何担保。\n"
                    + "2. 因设备损坏、误删除、系统清理、应用卸载或未自行备份造成的数据丢失，"
                    + "开发者不承担赔偿责任。\n"
                    + "3. 因使用本软件产生的通联、寄卡等行为及其费用，由使用者自行承担。\n\n"
                    + "五、知识产权\n"
                    + "本软件的界面设计、程序代码归作者所有。未经营者许可，不得反向工程、"
                    + "二次分发或用于商业用途。\n\n"
                    + "六、协议更新与联系\n"
                    + "1. 协议内容更新后，你需要重新阅读并同意才能继续使用。\n"
                    + "2. 作者：BH6TJU，QRZ：https://www.qrz.com/db/BH6TJU，邮箱：laowangbenzun@qq.com。\n\n"
                    + "点击「同意并继续」即表示你已阅读并接受上述全部条款；点击「不同意」将退出本软件。";

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        return t;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
