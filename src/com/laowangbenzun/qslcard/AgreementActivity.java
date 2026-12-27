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

public class AgreementActivity extends BasePage {

    /** Intent extra：true 表示仅从设置页查阅全文，不显示「不同意 / 同意并继续」且不更改同意状态。 */
    public static final String EXTRA_VIEW_ONLY = "view_only";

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

        final boolean viewOnly = getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_VIEW_ONLY, false);

        if (viewOnly) {
            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(12), dp(10), dp(16), dp(4));
            View back = Ui.backButton(this, new View.OnClickListener() {
                public void onClick(View v) {
                    finish();
                    overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                }
            });
            header.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView vtitle = text("用户协议与隐私政策", 19, p.text);
            vtitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, -2, 1f);
            vlp.leftMargin = dp(10);
            header.addView(vtitle, vlp);
            root.addView(header);

            TextView vhint = text("可随时查阅全文 · 本页面不会更改你的同意状态", 13, p.sub);
            vhint.setPadding(dp(22), dp(2), dp(20), dp(12));
            root.addView(vhint);
        } else {
            TextView title = text("用户协议", 26, p.text);
            title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            title.setPadding(dp(22), dp(20), dp(20), dp(4));
            root.addView(title);

            TextView hint = text("请阅读并同意以下条款后使用", 13, p.sub);
            hint.setPadding(dp(22), dp(2), dp(20), dp(12));
            root.addView(hint);
        }

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(16), dp(2), dp(16), dp(14));
        LinearLayout bodyCard = Ui.glassCard(this, p, 24, true);
        TextView body = text(viewOnly ? AGREEMENT_BODY.trim() : AGREEMENT, 13.5f, p.text);
        body.setLineSpacing(dp(5), 1.15f);
        body.setPadding(dp(20), dp(18), dp(20), dp(20));
        bodyCard.addView(body, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(bodyCard, new LinearLayout.LayoutParams(-1, -2));
        sv.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        if (!viewOnly) {
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setPadding(dp(16), dp(10), dp(16), dp(16));
            bar.setGravity(Gravity.CENTER_VERTICAL);

            TextView decline = text("不同意", 15, p.sub);
            decline.setTextColor(p.text);
            decline.setGravity(Gravity.CENTER);
            decline.setPadding(0, dp(12), 0, dp(12));
            GlassDrawable declineBg = GlassDrawable.tonal(this, p.field, dp(24)).asGlass();
            declineBg.setBorder(p.fieldStroke, Math.max(1, Math.round(dp(0.8f))));
            decline.setBackground(declineBg);
            Ui.roundClip(decline, dp(24), 0f);
            Motion.pressFeedback(decline, 0.96f);
            decline.setClickable(true);
            decline.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Ui.dialog(AgreementActivity.this)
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
            agree.setTypeface(Typeface.DEFAULT_BOLD);
            agree.setGravity(Gravity.CENTER);
            agree.setPadding(0, dp(12), 0, dp(12));
            agree.setBackground(GlassDrawable.accent(this, p, 24));
            Ui.roundClip(agree, dp(24), 0f);
            Motion.pressFeedback(agree, 0.96f);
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
            bar.setBackground(GlassDrawable.tonal(this, p.dark ? 0xFF171C26 : 0xFFF4F8FE, 0));
            View topLine = new View(this);
            topLine.setBackgroundColor(p.divider);
            root.addView(topLine, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
            root.addView(bar);

        }

        setContentView(rootFrame);
    }

    private static final String AGREEMENT_BODY =
            "欢迎使用「QSL卡片记录」！在使用本软件前，请仔细阅读以下用户协议与隐私政策。\n\n"
            + "更新日期：2026年12月27日\n\n"
            + "一、服务说明\n"
            + "1. 「QSL卡片记录」是一款专为业余无线电爱好者设计的本地离线卡片管理工具，用于记录、整理和统计通联卡片（QSL Card），支持通联参数录入与 ADIF 日志导入导出、多 QSO 合卡整理与回卡状态跟踪。\n"
            + "2. 本软件按“现状”提供，所有数据均保存在用户本人的设备本地。\n\n"
            + "二、数据与隐私\n"
            + "1. 纯本地存储：本软件不联网（系统层面未声明网络权限）、不上传、不收集任何个人信息或设备标识，未集成任何第三方统计、广告或数据分析 SDK，全部卡片记录与照片仅保存在你的设备内。\n"
            + "2. 零敏感权限声明：本软件未在系统中声明相机、相册读取、存储、位置或通讯录权限。你主动点击拍照或选图时，仅通过系统相机应用拍摄、系统图片/文件选择器选取；照片转存至本软件私有目录保存，拍照产生的公共相册临时文件在导入完成后即行删除，照片不会被上传或提供给第三方。\n"
            + "3. 备份与导出由你掌控：备份压缩包（zip）与 ADIF 日志（adi/adif）的生成、保存位置和分享对象完全由你自行决定；向他人发送备份、日志或卡片照片前，请自行核对是否包含个人呼号、姓名、QTH 地址、联系方式等敏感信息。\n"
            + "4. 数据删除与卸载：你可以随时在应用内删除单条或批量卡片记录（仅清理不再被引用的私有照片，保留仍被其它卡片共享的照片），也可卸载应用清除本地全部卡片数据。卸载或清理数据后记录将无法恢复，请务必先导出备份。\n"
            + "5. 崩溃日志本地留存：软件发生异常退出时，会在本机自动写入崩溃日志（含发生时间、软件版本、手机品牌型号、安卓系统版本与异常堆栈），供你向作者反馈时排查问题。日志只保存在本机（应用私有目录与应用外部专属目录各一份），绝不自动上传；你可在“设置 → 运行日志”中查看、复制或清空（清空将同时删除上述两份日志文件）。\n"
            + "6. 不向第三方提供与系统服务：除你本人主动通过系统分享、发送邮件等方式向他人提供外，本软件不会向任何第三方共享、转让、公开披露或跨境传输你的任何数据。如你启用了手机系统自带的云备份、换机迁移或相册同步功能，相关数据由操作系统按你的系统设置处理，不由本软件控制。\n\n"
            + "三、使用规范\n"
            + "1. 请自觉遵守所在国家/地区的无线电管理法规及业余无线电操作规范。\n"
            + "2. 卡片记录仅供个人业余爱好交流与存档参考，不构成任何官方通联确认或竞赛成绩凭证。\n\n"
            + "四、责任说明（请重点阅读）\n"
            + "1. 【重要提示】除法律法规另有强制性规定外，因设备故障、误操作、误卸载或未备份导致的数据丢失，作者不承担赔偿责任。建议定期通过“设置 - 数据备份与恢复”导出备份。\n"
            + "2. 通过 ADIF 导入外部日志时，请务必提前备份；导入合并的字段结果请以应用内显示为准自行核对。\n\n"
            + "五、知识产权与开源许可\n"
            + "1. 本软件代码、界面设计及相关文档的著作权归作者 BH6TJU 所有，并依据 GNU 通用公共许可证第 3 版（或更高版本，GNU GPL v3+）开源发布，完整许可条款见源码仓库中的 LICENSE 文件。\n"
            + "2. 你可以在遵守 GPL v3 许可证的前提下自由使用、修改与再分发本软件（包括商业使用）。再分发修改后的版本时，请按 GPL v3 要求继续以相同许可证开源并明确注明所做修改。\n"
            + "3. 「QSL卡片记录」软件名称及相关官方标识归作者所有；未经作者许可，在再分发或修改版本中不得冒用官方名义，或以易使他人混淆的方式宣称获得作者官方背书。\n\n"
            + "六、查阅、撤回同意、更新与联系\n"
            + "1. 随时查阅与撤回同意：本用户协议与隐私政策合并展示。你可以随时在“设置 → 其他 → 用户协议与隐私政策”查阅全文，或通过“设置 → 其他 → 撤回同意用户协议”撤回同意；撤回后需重新阅读并同意本协议才能继续使用，已保存的卡片数据不会被删除。\n"
            + "2. 未成年人提示：本软件不收集任何用户个人信息。未成年人请在监护人的指导下阅读本协议、同意并使用本软件。\n"
            + "3. 协议更新：协议内容如有更新，将在应用内同步展示；条款发生变更时将升级已同意版本号，重新征得你的同意后继续使用。\n"
            + "4. 联系作者：BH6TJU，邮箱：laowangbenzun@qq.com（如对本协议或隐私保护有任何疑问、意见或投诉，可通过该邮箱联系）。\n\n";

    private static final String AGREEMENT = AGREEMENT_BODY
            + "点击“同意并继续”即表示你已阅读并同意上述全部条款。";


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
