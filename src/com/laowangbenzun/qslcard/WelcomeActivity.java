package com.laowangbenzun.qslcard;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.0 大版本更新欢迎页：取代旧的纯文字更新弹窗。
 * 视觉延续 AuroraBackdrop 极光背景 + 漫射玻璃 3.0 卡片 + 液态弹簧动效；
 * 升级后首次启动自动展示一次，也可从设置页与关于页随时重温。
 */
public class WelcomeActivity extends BasePage {

    private Palette p;
    private final List<ValueAnimator> runningAnims = new ArrayList<ValueAnimator>();
    private boolean closing;

    private static final int KIND_SIGNAL = 0;
    private static final int KIND_STACK = 1;
    private static final int KIND_ADIF = 2;
    private static final int KIND_PRISM = 3;
    private static final int KIND_THEME = 4;
    private static final int KIND_SWIPE = 5;
    private static final int KIND_SHIELD = 6;

    private static final class FeatureSpec {
        final int iconKind;
        final int colorStart;
        final int colorEnd;
        final String tag;
        final int tagColor;
        final int tagBg;
        final String title;
        final String desc;
        final String[] chips;

        FeatureSpec(int iconKind, int colorStart, int colorEnd, String tag, int tagColor, int tagBg,
                    String title, String desc, String[] chips) {
            this.iconKind = iconKind;
            this.colorStart = colorStart;
            this.colorEnd = colorEnd;
            this.tag = tag;
            this.tagColor = tagColor;
            this.tagBg = tagBg;
            this.title = title;
            this.desc = desc;
            this.chips = chips;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        Ui.applySystemBars(this, p);

        FrameLayout rootFrame = new FrameLayout(this);
        AuroraBackdrop aurora = new AuroraBackdrop(this, p);
        rootFrame.addView(aurora, new FrameLayout.LayoutParams(-1, -1));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(64), dp(18), dp(132));
        sv.addView(content, new ScrollView.LayoutParams(-1, -2));
        rootFrame.addView(sv, new FrameLayout.LayoutParams(-1, -1));

        // Hero 区：定制「QSL 卡片叠层 + 2.4」徽章插画
        HeroEmblemView heroEmblem = new HeroEmblemView(this, p);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(148), dp(148));
        elp.gravity = Gravity.CENTER_HORIZONTAL;
        elp.topMargin = dp(4);
        content.addView(heroEmblem, elp);
        animateHeroEmblem(heroEmblem);

        TextView pill = text("2.4 正式版", 12f, p.accent);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pill.setLetterSpacing(0.08f);
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(GlassDrawable.tonal(this, p.accentSoft, dp(13)).asGlass());
        pill.setPadding(dp(13), dp(5), dp(13), dp(5));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        plp.topMargin = dp(4);
        content.addView(pill, plp);

        TextView title = text("欢迎来到 2.4", 33f, p.text);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        title.setLetterSpacing(0.02f);
        title.setGravity(Gravity.CENTER);
        applyTitleGradient(title);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(12);
        content.addView(title, tlp);

        TextView sub1 = text("每一次空中相遇，都值得被认真珍藏", 15.5f, p.sub);
        sub1.setGravity(Gravity.CENTER);
        sub1.setLetterSpacing(0.03f);
        LinearLayout.LayoutParams s1lp = new LinearLayout.LayoutParams(-1, -2);
        s1lp.topMargin = dp(10);
        content.addView(sub1, s1lp);

        TextView sub2 = text("更可靠的语音解析，更可控的联网体验", 12.5f, withAlpha(p.sub, 0xC8));
        sub2.setGravity(Gravity.CENTER);
        sub2.setLetterSpacing(0.02f);
        LinearLayout.LayoutParams s2lp = new LinearLayout.LayoutParams(-1, -2);
        s2lp.topMargin = dp(6);
        content.addView(sub2, s2lp);

        animateViewIn(title, 110L, 480L, 16f, 0f);
        animateViewIn(sub1, 175L, 480L, 14f, 0f);
        animateViewIn(sub2, 225L, 480L, 12f, 0f);
        animateViewIn(pill, 65L, 420L, 8f, 0f);

        // 小节标题
        LinearLayout secRow = new LinearLayout(this);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setGravity(Gravity.CENTER_VERTICAL);
        secRow.setPadding(dp(6), 0, dp(6), 0);
        TextView secTitle = text("本次更新亮点", 16.5f, p.text);
        secTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        secRow.addView(secTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView secCount = text("7 项贴心改进", 12f, p.accent);
        secCount.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        secRow.addView(secCount, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(-1, -2);
        srlp.topMargin = dp(30);
        srlp.bottomMargin = dp(4);
        content.addView(secRow, srlp);
        animateViewIn(secRow, 260L, 460L, 12f, 0f);

        FeatureSpec[] specs = buildFeatures();
        for (int i = 0; i < specs.length; i++) {
            View card = buildFeatureCard(specs[i]);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.topMargin = dp(11);
            content.addView(card, clp);
            animateViewIn(card, 300L + i * 58L, 560L, 22f, 0f);
        }

        // 落款：火腿电波彩蛋「73」
        View divider = new View(this);
        divider.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.TRANSPARENT, p.divider, Color.TRANSPARENT}));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(1));
        dlp.leftMargin = dp(28);
        dlp.rightMargin = dp(28);
        dlp.topMargin = dp(32);
        content.addView(divider, dlp);

        TextView bless = text("73！愿每一次 CQ 都有回响", 15f, p.text);
        bless.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        bless.setGravity(Gravity.CENTER);
        bless.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(18);
        content.addView(bless, blp);

        TextView sign = text("QSL卡片记录  ·  BH6TJU", 12f, p.sub);
        sign.setGravity(Gravity.CENTER);
        sign.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
        glp.topMargin = dp(7);
        content.addView(sign, glp);

        // 底部渐隐柔雾遮罩（让滚动内容在按钮后方柔和淡出，不生硬截断）
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{withAlpha(p.bg, 0x00), withAlpha(p.bg, 0xCC), withAlpha(p.bg, 0xF5)}));
        scrim.setClickable(false);
        scrim.setFocusable(false);
        FrameLayout.LayoutParams scLp = new FrameLayout.LayoutParams(-1, dp(118), Gravity.BOTTOM);
        rootFrame.addView(scrim, scLp);

        TextView cta = Ui.primaryButton(this, p, "开启 2.4 新体验");
        cta.setTextSize(16.5f);
        cta.setLetterSpacing(0.06f);
        cta.setPadding(dp(20), dp(12), dp(20), dp(12));
        cta.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeWelcome();
            }
        });
        FrameLayout.LayoutParams ctLp = new FrameLayout.LayoutParams(-1, dp(54), Gravity.BOTTOM);
        ctLp.leftMargin = dp(20);
        ctLp.rightMargin = dp(20);
        ctLp.bottomMargin = dp(24);
        rootFrame.addView(cta, ctLp);
        animateViewIn(cta, 520L, 480L, 18f, 0f);

        // 顶部悬浮玻璃返回按钮（最后加入保证位于最上层可点击）
        FrameLayout topBar = new FrameLayout(this);
        FrameLayout back = new FrameLayout(this);
        back.setBackground(GlassDrawable.solidCard(this, p, 22));
        Ui.roundClip(back, dp(22), 0f);
        back.setClickable(true);
        ImageView backIcon = new ImageView(this);
        backIcon.setImageDrawable(new IconDrawable(IconDrawable.BACK, p.text));
        backIcon.setScaleType(ImageView.ScaleType.FIT_XY);
        back.addView(backIcon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeWelcome();
            }
        });
        Motion.pressFeedback(back, 0.9f);
        FrameLayout.LayoutParams bkLp = new FrameLayout.LayoutParams(dp(44), dp(44));
        bkLp.leftMargin = dp(16);
        bkLp.topMargin = dp(10);
        topBar.addView(back, bkLp);
        rootFrame.addView(topBar, new FrameLayout.LayoutParams(-1, dp(64), Gravity.TOP));

        setContentView(rootFrame);
    }

    private FeatureSpec[] buildFeatures() {
        return new FeatureSpec[]{
                new FeatureSpec(KIND_SIGNAL, 0xFF2B7FFF, 0xFF23B9F2,
                        "语音修复", tagColor(0xFF1E6FF2, 0xFF7DB8FF), p.accentSoft,
                        "定性功率不再丢",
                        "「高功率发射」「100 瓦」等口语功率不再被忽略：明确的数字功率继续写入功率栏，「高功率」等定性描述保留到备注；QRP 不擅自补数字，频率、信号报告也不会被误判成功率。",
                        new String[]{"高功率", "备注保留", "数字功率"}),
                new FeatureSpec(KIND_STACK, 0xFF6D5DF6, 0xFFA855F7,
                        "语音修复", tagColor(0xFF7C3AED, 0xFFB794F6), 0x1F7C3AED,
                        "思考预算更充裕",
                        "思考模式输出预算提升至 8192 / 16384 tokens，关闭思考保持 380；遇到 length 截断自动把预算翻倍重试一次，仍无法完成才退回本地规则并说明原因，减少空白输出与误报解析失败。",
                        new String[]{"思考预算", "自动重试", "本地兜底"}),
                new FeatureSpec(KIND_ADIF, 0xFF0EA5E9, 0xFF2DD4BF,
                        "软件更新", tagColor(0xFF0284C7, 0xFF67E8F9), 0x1A0EA5E9,
                        "每日检查软件更新",
                        "启动后最多每 24 小时查询一次 GitHub 公开的正式版发布信息，只读取版本号、更新说明与下载链接，不携带呼号、日志或设备标识；发现新版本时展示当前/最新版本与 APK、发布页入口，不自动下载或安装。",
                        new String[]{"每 24 小时", "只读发布信息", "不自动安装"}),
                new FeatureSpec(KIND_PRISM, 0xFF4F8CFF, 0xFFB56CFF,
                        "界面打磨", tagColor(0xFF6366F1, 0xFFA5B4FC), 0x1A6366F1,
                        "设置页说明更清爽",
                        "把「一言签名」与「内嵌呼号键盘」下方的大段说明收进开关旁的感叹号按钮，点按弹出「启动与输入说明」查看全文；同时新增独立的「软件更新」分组，设置页更简洁，原有开关逻辑保持不动。",
                        new String[]{"感叹号入口", "弹窗说明", "开关不变"}),
                new FeatureSpec(KIND_THEME, p.dark ? 0xFF64748B : 0xFF475569, p.dark ? 0xFF334155 : 0xFF1E293B,
                        "联网可控", tagColor(0xFF475569, 0xFFCBD5E1), 0x1A64748B,
                        "自动更新可关闭",
                        "「设置 → 软件更新」可以关闭自动检查，关闭后仍可随时手动检查；自动检查失败静默不打扰，手动检查才提示无更新或失败原因；发现新版本点「稍后」不会在同一天反复弹窗。",
                        new String[]{"设置开关", "手动检查", "失败静默"}),
                new FeatureSpec(KIND_SWIPE, 0xFFFF9A3E, 0xFFFB7185,
                        "隐私透明", tagColor(0xFFEA580C, 0xFFFDBA74), 0x1AF97316,
                        "协议升级至 v6",
                        "用户协议与隐私政策升级至协议 v6，补充软件更新检查的联网用途与数据范围：仅访问 GitHub 公开正式版发布接口，不读取或上传呼号、日志与设备标识；系统权限仍严格只有网络与麦克风两项。",
                        new String[]{"协议 v6", "联网用途", "两项权限"}),
                new FeatureSpec(KIND_SHIELD, 0xFF10B981, 0xFF34D399,
                        "正式版", tagColor(0xFF059669, 0xFF6EE7B7), 0x1A10B981,
                        "版本与日志同步",
                        "欢迎页、设置页横幅、关于页入口、关于页日志、ADIF PROGRAMVERSION 与网络 User-Agent 统一升级到 2.4；versionName 2.4 / versionCode 51 与旧正式版共用同一证书，可直接覆盖安装并保留全部数据。",
                        new String[]{"ADIF 2.4", "入口同步", "同一证书"})
        };
    }

    private View buildFeatureCard(FeatureSpec sp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.TOP);
        card.setBackground(GlassDrawable.solidCard(this, p, 26));
        Ui.roundClip(card, dp(26), 0f);
        card.setPadding(dp(17), dp(18), dp(17), dp(18));
        card.setClickable(true);
        Motion.pressFeedback(card, 0.985f);

        FeatureIconView icon = new FeatureIconView(this, sp.colorStart, sp.colorEnd, sp.iconKind);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(52), dp(52));
        ilp.topMargin = dp(1);
        ilp.topMargin = dp(2);
        card.addView(icon, ilp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -2, 1f);
        rlp.leftMargin = dp(14);
        card.addView(right, rlp);

        TextView tag = text(sp.tag, 10.5f, sp.tagColor);
        tag.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tag.setGravity(Gravity.CENTER);
        tag.setBackground(GlassDrawable.tonal(this, sp.tagBg, dp(9)));
        tag.setPadding(dp(8), dp(3), dp(8), dp(3));
        LinearLayout.LayoutParams tglp = new LinearLayout.LayoutParams(-2, -2);
        right.addView(tag, tglp);

        TextView title = text(sp.title, 16.5f, p.text);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(-1, -2);
        tlp2.topMargin = dp(7);
        right.addView(title, tlp2);

        TextView desc = text(sp.desc, 13.5f, bodyTextColor());
        desc.setLineSpacing(dp(4.5f), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(7);
        right.addView(desc, dlp);

        if (sp.chips != null && sp.chips.length > 0) {
            LinearLayout chipRow = new LinearLayout(this);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            int chipBg = p.dark ? 0x2EFFFFFF : 0xFFE3EEFF;
            int chipFg = p.dark ? 0xFFB8D4FF : 0xFF2B66D8;
            for (int i = 0; i < sp.chips.length; i++) {
                TextView chip = text(sp.chips[i], 11f, chipFg);
                chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                chip.setBackground(GlassDrawable.tonal(this, chipBg, dp(8)));
                chip.setPadding(dp(9), dp(4), dp(9), dp(4));
                LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(-2, -2);
                if (i > 0) chlp.leftMargin = dp(7);
                chipRow.addView(chip, chlp);
            }
            LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(-2, -2);
            crlp.topMargin = dp(11);
            right.addView(chipRow, crlp);
        }
        return card;
    }

    private int bodyTextColor() {
        return p.dark ? 0xDDE7EEF9 : 0xE02D394B;
    }

    private int tagColor(int light, int dark) {
        return p.dark ? dark : light;
    }

    private void applyTitleGradient(final TextView title) {
        // TextView 自带绘制原点对齐局部 Shader，直接用文字实测宽度映射蓝->紫->青渐变
        float w = title.getPaint().measureText(title.getText().toString());
        int[] cols = p.dark
                ? new int[]{0xFF6BB0FF, 0xFFA88BFF, 0xFF4CE0F5}
                : new int[]{0xFF2476FF, 0xFF6C5CE7, 0xFF12B8D6};
        title.getPaint().setShader(new LinearGradient(0f, 0f, Math.max(w, 1f), 0f, cols, null, Shader.TileMode.CLAMP));
    }

    private void animateHeroEmblem(final View v) {
        if (!Motion.animationsEnabled(this)) {
            resetIn(v);
            return;
        }
        v.setAlpha(0f);
        v.setScaleX(0.58f);
        v.setScaleY(0.58f);
        v.setRotation(-12f);
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(860L);
        a.setStartDelay(40L);
        a.setInterpolator(Motion.LIQUID_SPRING);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float f = (Float) animation.getAnimatedValue();
                float lin = Math.min(1f, Math.max(0f, animation.getAnimatedFraction() * 2.2f));
                v.setAlpha(lin);
                v.setScaleX(0.58f + (1f - 0.58f) * f);
                v.setScaleY(0.58f + (1f - 0.58f) * f);
                v.setRotation(-12f * (1f - f));
            }
        });
        cleanOnEnd(a, v, false);
        startTracked(a);
    }

    private void animateViewIn(final View v, long delayMs, long durationMs, float fromYDp, float fromScale) {
        if (!Motion.animationsEnabled(this)) {
            resetIn(v);
            return;
        }
        v.setAlpha(0f);
        v.setTranslationY(dp(fromYDp));
        if (fromScale != 0f && fromScale < 1f) {
            v.setScaleX(fromScale);
            v.setScaleY(fromScale);
        }
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(durationMs);
        a.setStartDelay(delayMs);
        a.setInterpolator(Motion.EMPHASIZED);
        final float startY = dp(fromYDp);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float f = (Float) animation.getAnimatedValue();
                v.setAlpha(f);
                v.setTranslationY(startY * (1f - f));
                if (fromScale != 0f && fromScale < 1f) {
                    float s = fromScale + (1f - fromScale) * f;
                    v.setScaleX(s);
                    v.setScaleY(s);
                }
            }
        });
        cleanOnEnd(a, v, fromScale != 0f && fromScale < 1f);
        startTracked(a);
    }

    private void cleanOnEnd(ValueAnimator a, final View v, final boolean resetScale) {
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                runningAnims.remove(animation);
                resetIn(v, resetScale);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                runningAnims.remove(animation);
            }
        });
    }

    private void resetIn(View v) {
        resetIn(v, v.getScaleX() < 1f);
    }

    private void resetIn(View v, boolean resetScale) {
        v.setAlpha(1f);
        v.setTranslationY(0f);
        if (resetScale) {
            v.setScaleX(1f);
            v.setScaleY(1f);
        }
        if (v.getRotation() != 0f) v.setRotation(0f);
    }

    private void startTracked(ValueAnimator a) {
        runningAnims.add(a);
        a.start();
    }

    private void closeWelcome() {
        if (closing) return;
        closing = true;
        finish();
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }

    @Override
    public void onBackPressed() {
        closeWelcome();
    }

    @Override
    public void finish() {
        super.finish();
        if (!closing) {
            overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
        }
    }

    @Override
    protected void onDestroy() {
        for (int i = 0; i < runningAnims.size(); i++) {
            ValueAnimator a = runningAnims.get(i);
            if (a != null) a.cancel();
        }
        runningAnims.clear();
        super.onDestroy();
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private TextView text(String s, float sizeSp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        return t;
    }

    private int dp(float v) {
        return Motion.dp(this, v);
    }

    /** Hero 专属插画：双层 QSL 卡片叠层 + 2.4 主字 + 电波光弧 + 摩斯电码“73”点缀。 */
    private static final class HeroEmblemView extends View {
        private final boolean dark;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final RectF rect = new RectF();

        HeroEmblemView(android.content.Context ctx, Palette palette) {
            super(ctx);
            this.dark = palette.dark;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float s = Math.min(w, h) / 200f;
            canvas.save();
            canvas.translate(w / 2f, h / 2f);
            canvas.scale(s, s);

            // 背后大范围极光晕
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(4f, 8f, 98f,
                    dark ? new int[]{0x805287FF, 0x3846D5FF, 0x00000000} : new int[]{0x5A4A90FF, 0x2638C8FF, 0x00000000},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(4f, 8f, 98f, p);
            p.setShader(null);

            // 后侧卡片（微倾 -11°，磨砂冰蓝）
            canvas.save();
            canvas.rotate(-11f);
            rect.set(-65f, -73f, 65f, 73f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(0f, -73f, 0f, 73f,
                    dark ? 0xE8344772 : 0xE8F4F9FF, dark ? 0xC82A3A5E : 0xD2D4E6FF, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, 21f, 21f, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f);
            p.setColor(dark ? 0x59FFFFFF : 0xD9FFFFFF);
            canvas.drawRoundRect(rect, 21f, 21f, p);
            // 后侧卡片淡淡的电波弧
            p.setColor(dark ? 0x1FFFFFFF : 0x40FFFFFF);
            p.setStrokeWidth(2f);
            p.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawArc(new RectF(-40f, -22f, 40f, 58f), 200f, 140f, false, p);
            canvas.restore();

            // 主卡片（+6° 清爽蓝紫渐变）
            canvas.save();
            canvas.rotate(6f);
            rect.set(-64f, -72f, 64f, 72f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(-64f, -72f, 64f, 72f,
                    new int[]{0xFF1E6BFF, 0xFF4B5BFF, 0xFF12A8E8}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, 22f, 22f, p);
            p.setShader(null);

            // 顶部内漫射柔光（干净无硬线）
            rect.set(-62f, -70f, 62f, -6f);
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(0f, -70f, 0f, -6f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, 20f, 20f, p);
            p.setShader(null);

            // 细腻内折射白边
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.4f);
            p.setColor(0x8CFFFFFF);
            rect.set(-63.1f, -71.1f, 63.1f, 71.1f);
            canvas.drawRoundRect(rect, 21f, 21f, p);

            // 左上 QSL 小胶囊
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x38FFFFFF);
            rect.set(-47f, -55f, -5f, -36f);
            canvas.drawRoundRect(rect, 9.5f, 9.5f, p);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(10.5f);
            p.setLetterSpacing(0.06f);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("QSL", -26f, -41.5f, p);
            p.setLetterSpacing(0f);

            // 右上精致小电波弧
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xB3FFFFFF);
            p.setStrokeWidth(2f);
            canvas.drawArc(new RectF(22f, -54f, 44f, -32f), 190f, 120f, false, p);
            canvas.drawCircle(33f, -43f, 2.2f, p);

            // 中央主字 2.0
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(52f);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            p.setColor(0xFFFFFFFF);
            canvas.drawText("2.4", 0f, 19f, p);

            // 底部摩斯电码 “73”（--... ...--）彩蛋
            drawMorse73(canvas);
            canvas.restore();

            // 右上暖金点缀球
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(62f, -76f, 80f, -58f, 0xFFFFD166, 0xFFFF8A5B, Shader.TileMode.CLAMP));
            canvas.drawCircle(71f, -67f, 10.5f, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f);
            p.setColor(dark ? 0xCCFFFFFF : 0xFFFFFFFF);
            canvas.drawCircle(71f, -67f, 10.5f, p);

            // 左下冰青小圆珠
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF4AD6E8);
            canvas.drawCircle(-75f, 61f, 7.2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.4f);
            p.setColor(0xBFFFFFFF);
            canvas.drawCircle(-75f, 61f, 7.2f, p);

            // 四芒星微光
            drawSparkle(canvas, 83f, -32f, 7.5f, dark ? 0xFFD8E8FF : 0xFF6B8CFF);
            drawSparkle(canvas, -58f, 80f, 5f, dark ? 0xFF9EE8F5 : 0xFF38B6E8);

            canvas.restore();
        }

        private void drawMorse73(Canvas c) {
            // 7 = --...，3 = ...--
            float[] pattern = {7f, 7f, 2.6f, 2.6f, 2.6f, -6f, 2.6f, 2.6f, 2.6f, 7f, 7f};
            float gap = 3.4f;
            float total = 0f;
            for (int i = 0; i < pattern.length; i++) {
                float len = Math.abs(pattern[i]);
                total += len;
                if (i < pattern.length - 1) total += (pattern[i + 1] < 0) ? -pattern[i + 1] : gap;
            }
            float x = -total / 2f;
            float y = 45f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(2.3f);
            p.setColor(0xCFFFFFFF);
            for (int i = 0; i < pattern.length; i++) {
                float len = Math.abs(pattern[i]);
                c.drawLine(x, y, x + len, y, p);
                x += len;
                if (i < pattern.length - 1) {
                    x += (pattern[i + 1] < 0) ? -pattern[i + 1] : gap;
                }
            }
            p.setStrokeCap(Paint.Cap.BUTT);
        }

        private void drawSparkle(Canvas c, float cx, float cy, float r, int color) {
            Path star = new Path();
            star.moveTo(cx, cy - r);
            star.quadTo(cx, cy, cx + r, cy);
            star.quadTo(cx, cy, cx, cy + r);
            star.quadTo(cx, cy, cx - r, cy);
            star.quadTo(cx, cy, cx, cy - r);
            star.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawPath(star, p);
        }
    }

    /** 特性图标圆角方块：丰富主题渐变底 + 顶部柔光 + 统一圆头矢量线性白色图形。 */
    static final class FeatureIconView extends View {
        private final int colorStart;
        private final int colorEnd;
        private final int kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();

        FeatureIconView(android.content.Context ctx, int start, int end, int kind) {
            super(ctx);
            this.colorStart = start;
            this.colorEnd = end;
            this.kind = kind;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float s = w / 100f;
            canvas.save();
            canvas.scale(s, s * (h / w));

            rect.set(1f, 1f, 99f, 99f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(0f, 0f, 100f, 100f, colorStart, colorEnd, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, 28f, 28f, p);

            // 上半部柔光渐隐
            rect.set(3f, 3f, 97f, 58f);
            p.setShader(new LinearGradient(0f, 3f, 0f, 58f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, 25f, 25f, p);
            p.setShader(null);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.4f);
            p.setColor(0x42FFFFFF);
            rect.set(1.7f, 1.7f, 98.3f, 98.3f);
            canvas.drawRoundRect(rect, 27.4f, 27.4f, p);

            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(0xFFFFFFFF);
            p.setStrokeWidth(5.2f);

            switch (kind) {
                case KIND_SIGNAL:
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(50f, 66f, 6f, p);
                    p.setStyle(Paint.Style.STROKE);
                    canvas.drawArc(new RectF(32f, 48f, 68f, 84f), 212f, 116f, false, p);
                    canvas.drawArc(new RectF(18f, 34f, 82f, 98f), 216f, 108f, false, p);
                    canvas.drawLine(30f, 84f, 70f, 84f, p);
                    break;
                case KIND_STACK:
                    p.setColor(0x7AFFFFFF);
                    rect.set(18f, 18f, 66f, 68f);
                    canvas.drawRoundRect(rect, 11f, 11f, p);
                    p.setColor(0xBFFFFFFF);
                    rect.set(25f, 25f, 73f, 75f);
                    canvas.drawRoundRect(rect, 11f, 11f, p);
                    p.setColor(0xFFFFFFFF);
                    p.setStyle(Paint.Style.FILL);
                    rect.set(32f, 32f, 82f, 82f);
                    canvas.drawRoundRect(rect, 12f, 12f, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setColor(colorStart);
                    p.setStrokeWidth(5.5f);
                    path.reset();
                    path.moveTo(44f, 56f);
                    path.lineTo(52f, 64f);
                    path.lineTo(69f, 47f);
                    canvas.drawPath(path, p);
                    break;
                case KIND_ADIF:
                    canvas.drawLine(24f, 37f, 76f, 37f, p);
                    path.reset();
                    path.moveTo(65f, 26f);
                    path.lineTo(76f, 37f);
                    path.lineTo(65f, 48f);
                    canvas.drawPath(path, p);
                    canvas.drawLine(76f, 63f, 24f, 63f, p);
                    path.reset();
                    path.moveTo(35f, 52f);
                    path.lineTo(24f, 63f);
                    path.lineTo(35f, 74f);
                    canvas.drawPath(path, p);
                    break;
                case KIND_PRISM:
                    path.reset();
                    path.moveTo(50f, 20f);
                    path.lineTo(79f, 49f);
                    path.lineTo(50f, 78f);
                    path.lineTo(21f, 49f);
                    path.close();
                    canvas.drawPath(path, p);
                    p.setColor(0x99FFFFFF);
                    path.reset();
                    path.moveTo(50f, 33f);
                    path.lineTo(66f, 49f);
                    path.lineTo(50f, 65f);
                    path.lineTo(34f, 49f);
                    path.close();
                    canvas.drawPath(path, p);
                    p.setColor(0xFFFFFFFF);
                    canvas.drawLine(76f, 22f, 86f, 22f, p);
                    canvas.drawLine(81f, 17f, 81f, 27f, p);
                    break;
                case KIND_THEME:
                    p.setStyle(Paint.Style.STROKE);
                    canvas.drawCircle(50f, 50f, 25f, p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.save();
                    canvas.clipRect(50f, 24f, 77f, 76f);
                    canvas.drawCircle(50f, 50f, 23f, p);
                    canvas.restore();
                    canvas.drawLine(50f, 17f, 50f, 11f, p);
                    canvas.drawLine(73f, 27f, 77f, 23f, p);
                    canvas.drawLine(83f, 50f, 89f, 50f, p);
                    break;
                case KIND_SWIPE:
                    rect.set(24f, 26f, 76f, 78f);
                    canvas.drawRoundRect(rect, 14f, 14f, p);
                    canvas.drawLine(36f, 52f, 64f, 52f, p);
                    path.reset();
                    path.moveTo(57f, 45f);
                    path.lineTo(64f, 52f);
                    path.lineTo(57f, 59f);
                    path.moveTo(43f, 45f);
                    path.lineTo(36f, 52f);
                    path.lineTo(43f, 59f);
                    canvas.drawPath(path, p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(74f, 26f, 9f, p);
                    p.setColor(colorStart);
                    canvas.drawCircle(74f, 26f, 4f, p);
                    break;
                case KIND_SHIELD:
                default:
                    path.reset();
                    path.moveTo(50f, 19f);
                    path.lineTo(77f, 29f);
                    path.lineTo(75f, 53f);
                    path.quadTo(72f, 72f, 50f, 83f);
                    path.quadTo(28f, 72f, 25f, 53f);
                    path.lineTo(23f, 29f);
                    path.close();
                    canvas.drawPath(path, p);
                    p.setColor(colorStart);
                    p.setStrokeWidth(5.4f);
                    path.reset();
                    path.moveTo(38f, 50f);
                    path.lineTo(47f, 59f);
                    path.lineTo(63f, 42f);
                    canvas.drawPath(path, p);
                    break;
            }
            p.setStyle(Paint.Style.FILL);
            canvas.restore();
        }
    }
}
