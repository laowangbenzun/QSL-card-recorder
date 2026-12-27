package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

/** HyperOS 4 通用视觉组件工厂：柔光玻璃卡片、胶囊按钮、返回圆钮、弹窗与系统栏。 */
public final class Ui {
    private Ui() {}

    public static void applySystemBars(Activity a, Palette p) {
        Window w = a.getWindow();
        w.setStatusBarColor(p.bg);
        w.setNavigationBarColor(p.bg);
        if (Build.VERSION.SDK_INT >= 23) {
            int flags = w.getDecorView().getSystemUiVisibility();
            if (p.dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                if (p.dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    /** 设置圆角轮廓裁剪与柔和投影半径（保证 elevation 阴影跟随圆角）。 */
    public static void roundClip(View v, final float radiusPx, float elevationPx) {
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
        v.setElevation(elevationPx);
    }

    public static LinearLayout glassCard(Context ctx, Palette p, float radiusDp, boolean dense) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(dense ? GlassDrawable.solidCard(ctx, p, radiusDp) : GlassDrawable.soft(ctx, p, radiusDp));
        roundClip(c, Motion.dp(ctx, radiusDp), 0f);
        return c;
    }

    public static TextView primaryButton(Context ctx, Palette p, String label) {
        TextView t = text(ctx, label, 15, Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setBackground(GlassDrawable.accent(ctx, p, 24f));
        t.setPadding(Motion.dp(ctx, 20), Motion.dp(ctx, 10), Motion.dp(ctx, 20), Motion.dp(ctx, 10));
        t.setMinimumHeight(Motion.dp(ctx, 40));
        roundClip(t, Motion.dp(ctx, 24), 0f);
        Motion.pressFeedback(t, 0.94f);
        return t;
    }

    public static TextView tonalButton(Context ctx, Palette p, String label) {
        TextView t = text(ctx, label, 14, p.accent);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        GlassDrawable g = GlassDrawable.tonal(ctx, p.accentSoft, Motion.dp(ctx, 22)).asGlass();
        g.setBorder(p.dark ? 0x2EFFFFFF : 0x242E7BF6, Math.max(1, Math.round(Motion.dp(ctx, 0.8f))));
        t.setBackground(g);
        roundClip(t, Motion.dp(ctx, 22), 0f);
        t.setPadding(Motion.dp(ctx, 18), Motion.dp(ctx, 9), Motion.dp(ctx, 18), Motion.dp(ctx, 9));
        t.setMinimumHeight(Motion.dp(ctx, 38));
        Motion.pressFeedback(t, 0.95f);
        return t;
    }

    /** 圆形柔光玻璃返回按钮（44dp 整块可点）。 */
    public static FrameLayout backButton(final Activity a, View.OnClickListener listener) {
        final Palette p = new Palette(a);
        FrameLayout btn = new FrameLayout(a);
        btn.setBackground(GlassDrawable.soft(a, p, 22));
        roundClip(btn, Motion.dp(a, 22), 0f);
        ImageView iv = new ImageView(a);
        iv.setImageDrawable(new IconDrawable(IconDrawable.BACK, p.text));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        btn.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        btn.setPadding(Motion.dp(a, 1), Motion.dp(a, 1), Motion.dp(a, 1), Motion.dp(a, 1));
        btn.setClickable(true);
        btn.setOnClickListener(listener);
        Motion.pressFeedback(btn, 0.9f);
        return btn;
    }

    /** 顶栏标准组合：返回圆钮 + 标题 + 右侧操作位。 */
    public static LinearLayout topBar(final Activity a, Palette p, String title, View rightView) {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Motion.dp(a, 10), Motion.dp(a, 8), Motion.dp(a, 16), Motion.dp(a, 8));

        View back = backButton(a, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.finish();
            }
        });
        bar.addView(back, new LinearLayout.LayoutParams(Motion.dp(a, 46), Motion.dp(a, 46)));

        TextView t = text(a, title, 20, p.text);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = Motion.dp(a, 6);
        bar.addView(t, tlp);
        if (rightView != null) bar.addView(rightView, new LinearLayout.LayoutParams(-2, -2));
        return bar;
    }

    public static TextView sectionHeader(Context ctx, Palette p, String s) {
        TextView t = text(ctx, s, 13, p.sub);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(Motion.dp(ctx, 6), Motion.dp(ctx, 20), Motion.dp(ctx, 4), Motion.dp(ctx, 8));
        return t;
    }

    public static TextView text(Context ctx, String s, float sizeSp, int color) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        return t;
    }

    public static ImageView chevron(Context ctx, Palette p) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(new IconDrawable(IconDrawable.CHEVRON_RIGHT, p.sub));
        iv.setPadding(Motion.dp(ctx, 3), Motion.dp(ctx, 3), 0, Motion.dp(ctx, 3));
        return iv;
    }

    /** 统一弹窗入口：HyperOS 4 大圆角柔光弹窗 + 胶囊按钮 + 蓝色单选强调色 + 原生窗口弹入动画。 */
    public static AlertDialog.Builder dialog(Context ctx) {
        return new HyperDialogBuilder(ctx, new Palette(ctx));
    }

    public static final class HyperDialogBuilder extends AlertDialog.Builder {
        private final Palette p;
        private boolean popStarted;

        HyperDialogBuilder(Context context, Palette p) {
            super(context, R.style.QslDialogTheme);
            this.p = p;
        }

        @Override
        public AlertDialog create() {
            final AlertDialog d = super.create();
            styleDialog(d, p);
            // AlertDialog 按钮在 show() 内创建、ListView 列表项在窗口 attach 后的布局阶段才创建；
            // 通过 DecorView 附着监听 + 幂等全局布局监听补刷样式，不占用 OnShowListener、不改 OnClickListener。
            if (d.getWindow() != null) {
                final View decor = d.getWindow().getDecorView();
                decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    private android.view.ViewTreeObserver.OnGlobalLayoutListener layoutListener;
                    private android.view.ViewTreeObserver attachedVto;

                    public void onViewAttachedToWindow(View v) {
                        styleDialog(d, p);
                        if (layoutListener == null) {
                            layoutListener = new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                                public void onGlobalLayout() {
                                    styleDialog(d, p);
                                }
                            };
                            attachedVto = decor.getViewTreeObserver();
                            attachedVto.addOnGlobalLayoutListener(layoutListener);
                        }
                    }

                    public void onViewDetachedFromWindow(View v) {
                        if (layoutListener != null) {
                            if (attachedVto != null && attachedVto.isAlive()) {
                                attachedVto.removeOnGlobalLayoutListener(layoutListener);
                            }
                            if (decor.getViewTreeObserver().isAlive()) {
                                decor.getViewTreeObserver().removeOnGlobalLayoutListener(layoutListener);
                            }
                            layoutListener = null;
                            attachedVto = null;
                        }
                    }
                });
            }
            triggerLiquidPop(d);
            return d;
        }

        @Override
        public AlertDialog show() {
            AlertDialog d = create();
            d.show();
            styleDialog(d, p);
            triggerLiquidPop(d);
            return d;
        }

        private void triggerLiquidPop(final AlertDialog d) {
            if (popStarted || d == null || d.getWindow() == null) return;
            final View decor = d.getWindow().getDecorView();
            if (decor.isAttachedToWindow()) {
                popStarted = true;
                decor.post(new Runnable() {
                    @Override public void run() { Motion.dialogLiquidPop(decor); }
                });
            } else {
                decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View v) {
                        if (!popStarted) {
                            popStarted = true;
                            v.post(new Runnable() {
                                @Override public void run() { Motion.dialogLiquidPop(v); }
                            });
                        }
                    }
                    @Override public void onViewDetachedFromWindow(View v) {}
                });
            }
        }
    }

    public static void styleDialog(AlertDialog d, Palette p) {
        Window w = d.getWindow();
        Context ctx = d.getContext();
        final View decor = w != null ? w.getDecorView() : null;
        if (w != null && (decor == null || decor.getTag(R.id.tag_dialog_window_styled) == null)) {
            GlassDrawable bg = GlassDrawable.solidCard(ctx, p, 28);
            // 毛玻璃弹窗采用薄 tint 膜叠在「真模糊后景」上（抓取失败时回退到 solidTop 保证可读）
            bg.setColors(p.solidTop, p.solidBottom);
            bg.setBorder(p.dark ? 0x24FFFFFF : 0x163A5A8C, Math.max(1, Math.round(Motion.dp(ctx, 0.7f))));
            w.setBackgroundDrawable(bg);
            bindDialogBackdrop(d, decor, bg, p);
            w.setWindowAnimations(R.style.QslDialogWindowAnim);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.36f);
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                try {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    android.view.WindowManager.LayoutParams lp = w.getAttributes();
                    lp.getClass().getField("blurBehindRadius").setInt(lp, Math.round(Motion.dp(ctx, 18f)));
                    w.setAttributes(lp);
                } catch (Throwable ignored) {}
            }
            if (decor != null) decor.setTag(R.id.tag_dialog_window_styled, Boolean.TRUE);
        }

        TextView title = findDialogTitle(d, ctx, decor);
        if (title != null && title.getTag(R.id.tag_dialog_styled) == null) {
            title.setTextColor(p.text);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            title.setPadding(Motion.dp(ctx, 22), Motion.dp(ctx, 20), Motion.dp(ctx, 22), Motion.dp(ctx, 8));
            title.setTag(R.id.tag_dialog_styled, Boolean.TRUE);
        }

        int divId = ctx.getResources().getIdentifier("titleDivider", "id", "android");
        View divider = divId != 0 ? d.findViewById(divId) : null;
        if (divider != null && divider.getVisibility() != View.GONE) divider.setVisibility(View.GONE);

        View msg = d.findViewById(android.R.id.message);
        if (msg instanceof TextView && !(msg instanceof Button)
                && msg.getTag(R.id.tag_dialog_styled) == null) {
            TextView m = (TextView) msg;
            m.setTextColor(p.text);
            m.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            m.setLineSpacing(Motion.dp(ctx, 2.5f), 1.18f);
            m.setTag(R.id.tag_dialog_styled, Boolean.TRUE);
        }

        int bpId = ctx.getResources().getIdentifier("buttonPanel", "id", "android");
        View bp = bpId != 0 ? d.findViewById(bpId) : null;
        if (bp != null && bp.getPaddingLeft() != Motion.dp(ctx, 16)) {
            bp.setPadding(Motion.dp(ctx, 16), Motion.dp(ctx, 4), Motion.dp(ctx, 16), Motion.dp(ctx, 16));
        }
        tintDialogButtons(d, p);
        if (decor != null) tintDialogListTexts(decor, p, false);
    }

    /** Android API 21+ 弹窗标题 ID 为 alertTitle（部分 ROM 为 title 或自定义资源 ID），多路兜底查找。 */
    /** 为弹窗窗口玻璃绑定后方 Activity 的模糊背景快照（一次性静态抓取 + 最多 4 次重试，脱离窗口自动停止）。 */
    private static void bindDialogBackdrop(final AlertDialog d, final View decor, final GlassDrawable bg, final Palette p) {
        if (decor == null || d.getWindow() == null || bg.getBackdrop() != null) return;
        final BackdropBlur blur = new BackdropBlur();
        bg.setBackdrop(blur, decor);
        final int[] attempts = {0};
        final Runnable capture = new Runnable() {
            @Override public void run() {
                if (!decor.isAttachedToWindow()) return;
                boolean ok = false;
                try {
                    android.content.Context c = d.getContext();
                    android.app.Activity act = null;
                    while (c instanceof android.content.ContextWrapper) {
                        if (c instanceof android.app.Activity) { act = (android.app.Activity) c; break; }
                        c = ((android.content.ContextWrapper) c).getBaseContext();
                    }
                    if (act != null && act.getWindow() != null && act.getWindow().getDecorView() != null) {
                        View src = act.getWindow().getDecorView();
                        blur.capture(src, p.bg);
                        ok = blur.isReady();
                    }
                } catch (Throwable ignored) {}
                if (ok) {
                    bg.setColors(p.dark ? 0x8A1B273E : 0x88FFFFFF, p.dark ? 0x82142033 : 0x80F2F8FF);
                    bg.invalidateSelf();
                } else if (attempts[0]++ < 4) {
                    decor.postDelayed(this, 120L);
                }
            }
        };
        if (decor.isAttachedToWindow()) decor.post(capture);
        else decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                v.post(capture);
            }
            @Override public void onViewDetachedFromWindow(View v) {}
        });
    }

    private static TextView findDialogTitle(AlertDialog d, Context ctx, View decor) {
        int alertId = ctx.getResources().getIdentifier("alertTitle", "id", "android");
        View t = alertId != 0 ? d.findViewById(alertId) : null;
        if (!(t instanceof TextView)) t = d.findViewById(android.R.id.title);
        if (!(t instanceof TextView) && decor != null) t = findTitleRecursive(decor, ctx);
        return (t instanceof TextView) ? (TextView) t : null;
    }

    private static View findTitleRecursive(View v, Context ctx) {
        if (v instanceof TextView && !(v instanceof Button)) {
            int altId = v.getId();
            if (altId == ctx.getResources().getIdentifier("alertTitle", "id", "android") || altId == android.R.id.title
                    || altId == ctx.getResources().getIdentifier("alertTitle", "id", "android")
                    || v.getClass().getSimpleName().contains("DialogTitle")) {
                return v;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findTitleRecursive(g.getChildAt(i), ctx);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** 单选/多选 CheckedTextView、RadioButton 与 setItems 列表文本统一染为主题正文色（每个视图仅染一次，幂等不触发布局循环）。 */
    private static void tintDialogListTexts(View v, Palette p, boolean insideList) {
        if (v == null) return;
        boolean inList = insideList || v instanceof android.widget.AdapterView;
        if (v instanceof RadioButton || v instanceof CheckedTextView) {
            if (v.getTag(R.id.tag_dialog_styled) == null) {
                ((TextView) v).setTextColor(p.text);
                if (v instanceof RadioButton) {
                    ((RadioButton) v).setButtonTintList(new ColorStateList(
                            new int[][]{
                                    new int[]{android.R.attr.state_checked},
                                    new int[]{-android.R.attr.state_checked}
                            },
                            new int[]{p.accent, p.sub}));
                }
                v.setTag(R.id.tag_dialog_styled, Boolean.TRUE);
            }
        } else if (inList && v instanceof TextView && !(v instanceof Button)
                && !(v instanceof android.widget.EditText)) {
            if (v.getTag(R.id.tag_dialog_styled) == null) {
                ((TextView) v).setTextColor(p.text);
                v.setTag(R.id.tag_dialog_styled, Boolean.TRUE);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                tintDialogListTexts(g.getChildAt(i), p, inList);
            }
        }
    }

    private static void tintDialogButtons(AlertDialog d, Palette p) {
        Context ctx = d.getContext();
        int[] ids = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE};
        for (int i = 0; i < ids.length; i++) {
            Button b = d.getButton(ids[i]);
            if (b == null) continue;
            android.view.ViewParent bpar = b.getParent();
            if (bpar instanceof LinearLayout) {
                LinearLayout lb = (LinearLayout) bpar;
                int targetG = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
                if (lb.getGravity() != targetG) lb.setGravity(targetG);
            }
            if (b.getTag(R.id.tag_dialog_styled) != null) continue;
            boolean positive = ids[i] == AlertDialog.BUTTON_POSITIVE;
            b.setTextColor(positive ? p.accent : p.text);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            b.setTypeface(Typeface.create("sans-serif-medium", positive ? Typeface.BOLD : Typeface.NORMAL));
            b.setBackgroundTintList(null);
            GlassDrawable btnGlass = positive
                    ? GlassDrawable.tonal(ctx, p.accentSoft, Motion.dp(ctx, 20)).asGlass()
                    : GlassDrawable.tonal(ctx, p.field, Motion.dp(ctx, 20));
            if (positive) {
                btnGlass.setBorder(p.dark ? 0x334C94FF : 0x2A2E7BF6, Math.max(1, Math.round(Motion.dp(ctx, 0.8f))));
            }
            b.setBackground(btnGlass);
            b.setMinimumHeight(Motion.dp(ctx, 38));
            b.setMinHeight(Motion.dp(ctx, 38));
            b.setPadding(Motion.dp(ctx, 18), Motion.dp(ctx, 7), Motion.dp(ctx, 18), Motion.dp(ctx, 7));
            android.view.ViewGroup.LayoutParams blp = b.getLayoutParams();
            if (blp instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams mlp = (android.view.ViewGroup.MarginLayoutParams) blp;
                mlp.leftMargin = Motion.dp(ctx, 5);
                mlp.rightMargin = Motion.dp(ctx, 5);
                mlp.topMargin = Motion.dp(ctx, 4);
                b.setLayoutParams(mlp);
            }
            Motion.pressFeedback(b, 0.93f);
            b.setTag(R.id.tag_dialog_styled, Boolean.TRUE);
        }
    }
}
