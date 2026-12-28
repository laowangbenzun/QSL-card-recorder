package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 内嵌呼号专用键盘（呼号录入场景替代系统软键盘）。
 * 特性：
 * - 聚焦绑定的呼号 EditText 时自动弹出，避免中文输入法联想干扰呼号录入；
 * - 光标处插入 / 选区替换 / 退格，长按连续退格（Handler 完整清理）；
 * - 顶部实时呼号预览、一键 /P 切换、清空、临时切回系统输入法（本段聚焦期内不抢回）、一键收起；
 * - 键盘按键全部 focusable=false，绝不抢占输入框焦点与光标；
 * - 不覆盖 EditText 已有的 OnFocusChangeListener，通过全局焦点监听协调；
 * - 防遮挡自动避让（ScrollView 动态底部留白滚动 / 业务面板平移，收起精确复位）；
 * - 返回键优先收起、切页与切后台自动收起，Activity 销毁彻底解绑。
 */
public final class CallsignKeyboardController {

    private static final int MAX_LEN = 24;
    private static final String DESC_PANEL = "内嵌呼号键盘";
    private static final String DESC_KEY_PREFIX = "呼号键-";
    private static final String DESC_BACKSPACE = "呼号键-退格";
    private static final String DESC_ENTER = "呼号键-主键";
    private static final String DESC_SUGGESTION_BAR = "呼号联想候选条";
    private static final String DESC_SUGGESTION_PREFIX = "呼号候选-";
    private static final float KEY_ROW_HEIGHT_DP = 52f;
    private static final float KEY_BOTTOM_INSET_DP = 30f;
    private static final float KEY_BOTTOM_BAR_HEIGHT_DP = 52f;
    private static final float KEY_BOTTOM_BAR_GAP_DP = 10f;

    private static final Map<Activity, CallsignKeyboardController> INSTANCES =
            new WeakHashMap<Activity, CallsignKeyboardController>();

    private static final class Target {
        final EditText et;
        final String enterLabel;
        final Runnable onEnter;

        Target(EditText et, String enterLabel, Runnable onEnter) {
            this.et = et;
            this.enterLabel = enterLabel == null || enterLabel.length() == 0 ? "完成" : enterLabel;
            this.onEnter = onEnter;
        }
    }

    private final Activity a;
    private final Palette p;
    private final WeakHashMap<EditText, Target> targets = new WeakHashMap<EditText, Target>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Target active;
    private boolean showing;
    private final FrameLayout panel;
    private LinearLayout contentBox;
    private final TextView tvPreview;
    private KeyBubbleView bubble;
    private Runnable bubbleHider;
    private TextView enterBtn;
    private HorizontalScrollView suggestionScroll;
    private LinearLayout suggestionRow;
    private final List<String> knownCallsigns = new ArrayList<String>();
    private ViewTreeObserver.OnGlobalFocusChangeListener focusListener;

    private boolean suppressUntilBlur;
    private EditText suppressTarget;
    private EditText manualHiddenTarget;

    private Runnable deleteStarter;
    private Runnable deleteRepeater;

    private ScrollView paddedScroll;
    private int origScrollBottomPadding;
    private View shiftedView;

    private CallsignKeyboardController(Activity a) {
        this.a = a;
        this.p = new Palette(a);
        FrameLayout frame = buildPanelSkeleton();
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setFocusable(false);
        box.setPadding(dp(5), dp(8), dp(5), dp(KEY_BOTTOM_INSET_DP));
        frame.addView(box, new FrameLayout.LayoutParams(-1, -2));
        this.contentBox = box;
        this.tvPreview = buildTopBar(box);
        buildSuggestionBar(box);
        buildKeyRows(box);

        bubble = new KeyBubbleView(a, p.accent);
        bubble.setContentDescription("呼号按键气泡");
        bubble.setClickable(false);
        bubble.setFocusable(false);
        bubble.setFocusableInTouchMode(false);
        bubble.setVisibility(View.GONE);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(58), dp(66));
        frame.addView(bubble, blp);
        // 允许最上排数字键的气泡完整浮出键盘上边缘而不被裁切
        frame.setClipChildren(false);

        frame.setVisibility(View.GONE);
        this.panel = frame;
        attachFocusListener();
    }

    // ===================== 对外接口 =====================

    public static void bind(Activity a, EditText et, String enterLabel, Runnable onEnter) {
        if (a == null || et == null) return;
        CallsignKeyboardController c = ensure(a);
        final Target t = new Target(et, enterLabel, onEnter);
        c.targets.put(et, t);
        if (Build.VERSION.SDK_INT >= 21) {
            et.setShowSoftInputOnFocus(!Defaults.useInlineCallsignKeyboard(a));
        }
        et.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                CallsignKeyboardController cur = peek(a);
                if (cur == null || !Defaults.useInlineCallsignKeyboard(a)) return;
                if (cur.suppressUntilBlur && cur.suppressTarget == et) return;
                cur.manualHiddenTarget = null;
                cur.showFor(t);
            }
        });
    }

    public static void unbind(Activity a, EditText et) {
        CallsignKeyboardController c = peek(a);
        if (c == null || et == null) return;
        c.targets.remove(et);
        if (c.active != null && c.active.et == et) c.hide();
    }

    public static void onHostResume(Activity a) {
        CallsignKeyboardController c = peek(a);
        if (c == null) return;
        boolean useInline = Defaults.useInlineCallsignKeyboard(a);
        for (Map.Entry<EditText, Target> e : c.targets.entrySet()) {
            EditText et = e.getKey();
            if (et != null && Build.VERSION.SDK_INT >= 21) {
                et.setShowSoftInputOnFocus(!useInline);
            }
        }
        if (!useInline) {
            if (c.showing) c.hide();
            return;
        }
        if (!c.showing) {
            View f = a.getCurrentFocus();
            if (f instanceof EditText) {
                Target t = c.targets.get((EditText) f);
                if (t != null && !(c.suppressUntilBlur && c.suppressTarget == f)
                        && c.manualHiddenTarget != f && t.et.isShown()) {
                    c.showFor(t);
                }
            }
        }
    }

    public static void hide(Activity a) {
        CallsignKeyboardController c = peek(a);
        if (c != null) c.hide();
    }

    public static boolean hideIfShowing(Activity a) {
        CallsignKeyboardController c = peek(a);
        if (c != null && c.showing) {
            c.manualHiddenTarget = c.active != null ? c.active.et : null;
            c.hide();
            return true;
        }
        return false;
    }

    public static void detachActivity(Activity a) {
        CallsignKeyboardController c = peek(a);
        if (c == null) return;
        c.release();
        synchronized (INSTANCES) {
            INSTANCES.remove(a);
        }
    }

    static boolean isShowing(Activity a) {
        CallsignKeyboardController c = peek(a);
        return c != null && c.showing;
    }

    private static CallsignKeyboardController ensure(Activity a) {
        synchronized (INSTANCES) {
            CallsignKeyboardController c = INSTANCES.get(a);
            if (c == null) {
                c = new CallsignKeyboardController(a);
                INSTANCES.put(a, c);
            }
            return c;
        }
    }

    private static CallsignKeyboardController peek(Activity a) {
        if (a == null) return null;
        synchronized (INSTANCES) {
            return INSTANCES.get(a);
        }
    }

    // ===================== 生命周期与焦点 =====================

    private EditText watchingEt;
    private final android.text.TextWatcher previewWatcher = new android.text.TextWatcher() {
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        public void onTextChanged(CharSequence s, int start, int before, int count) {
            if (showing) refreshPreview();
        }

        public void afterTextChanged(Editable s) {
        }
    };

    private void attachFocusListener() {
        focusListener = new ViewTreeObserver.OnGlobalFocusChangeListener() {
            public void onGlobalFocusChanged(View oldFocus, View newFocus) {
                if (a.isFinishing() || (Build.VERSION.SDK_INT >= 17 && a.isDestroyed())) return;
                if (newFocus instanceof EditText) {
                    Target t = targets.get((EditText) newFocus);
                    if (t != null) {
                        if (!Defaults.useInlineCallsignKeyboard(a)) return;
                        if (suppressUntilBlur && suppressTarget == newFocus) return;
                        if (manualHiddenTarget == newFocus) return;
                        if (t.et.isShown()) showFor(t);
                        return;
                    }
                }
                suppressUntilBlur = false;
                suppressTarget = null;
                manualHiddenTarget = null;
                if (showing) hide();
            }
        };
        a.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(focusListener);
    }

    private void release() {
        if (watchingEt != null) {
            watchingEt.removeTextChangedListener(previewWatcher);
            watchingEt = null;
        }
        showing = false;
        cancelRepeatDelete();
        dismissBubbleImmediately();
        handler.removeCallbacksAndMessages(null);
        restoreHostAdjust();
        View decor = a.getWindow() != null ? a.getWindow().getDecorView() : null;
        if (decor != null) {
            if (focusListener != null && decor.getViewTreeObserver().isAlive()) {
                decor.getViewTreeObserver().removeOnGlobalFocusChangeListener(focusListener);
            }
            if (panel.getParent() == decor) {
                ((ViewGroup) decor).removeView(panel);
            }
        }
        focusListener = null;
        targets.clear();
        active = null;
    }

    private void showFor(Target t) {
        if (a.isFinishing() || (Build.VERSION.SDK_INT >= 17 && a.isDestroyed())) return;
        boolean wasShowing = showing;
        Target prev = active;
        active = t;
        manualHiddenTarget = null;

        if (!wasShowing || prev != t) {
            restoreHostAdjust();
            ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
            if (panel.getParent() != decor) {
                if (panel.getParent() instanceof ViewGroup) {
                    ((ViewGroup) panel.getParent()).removeView(panel);
                }
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
                lp.leftMargin = 0;
                lp.rightMargin = 0;
                // 原生键盘标准做法：磨砂底板通铺到底封住背景与手势热区，靠内部底部大留白抬高键位，
                // 既让底排键落进拇指甜区，又绝不从面板下方缝隙透出半截列表文字
                lp.bottomMargin = 0;
                decor.addView(panel, lp);
            }
            panel.setVisibility(View.VISIBLE);
            if (!wasShowing) {
                panel.animate().cancel();
                panel.setAlpha(0f);
                panel.setTranslationY(dp(90));
                if (Build.VERSION.SDK_INT >= 21) {
                    panel.animate().alpha(1f).translationY(0f).setDuration(230)
                            .setInterpolator(new PathInterpolator(0.2f, 0.9f, 0.25f, 1f)).start();
                } else {
                    panel.animate().alpha(1f).translationY(0f).setDuration(220)
                            .setInterpolator(new DecelerateInterpolator()).start();
                }
            }
        }
        showing = true;
        if (enterBtn != null) enterBtn.setText(active.enterLabel);

        if (t.et != null && t.et.getWindowToken() != null) {
            InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(t.et.getWindowToken(), 0);
        }
        if (watchingEt != t.et) {
            if (watchingEt != null) watchingEt.removeTextChangedListener(previewWatcher);
            watchingEt = t.et;
            if (watchingEt != null) watchingEt.addTextChangedListener(previewWatcher);
        }
        if (!wasShowing || prev != t) {
            reloadCallsignCache();
        }
        refreshPreview();
        adjustHostForTarget();
    }

    private void hide() {
        if (!showing) return;
        showing = false;
        cancelRepeatDelete();
        dismissBubbleImmediately();
        handler.removeCallbacksAndMessages(null);
        restoreHostAdjust();
        panel.animate().cancel();
        panel.setVisibility(View.GONE);
        panel.setTranslationY(0f);
        panel.setAlpha(1f);
    }

    // ===================== 输入编辑核心 =====================

    private void refreshPreview() {
        String s = active != null && active.et != null && active.et.getText() != null
                ? active.et.getText().toString().trim() : "";
        if (s.length() == 0) {
            tvPreview.setText("输入呼号…");
            tvPreview.setTextColor(p.sub);
        } else {
            tvPreview.setText(s.toUpperCase(Locale.US));
            tvPreview.setTextColor(p.accent);
        }
        refreshSuggestions();
    }

    void insertChar(String raw) {
        EditText et = active != null ? active.et : null;
        if (et == null || raw == null || raw.length() == 0) return;
        String s = raw.toUpperCase(Locale.US);
        Editable e = et.getText();
        if (e == null) return;
        int st = et.getSelectionStart();
        int en = et.getSelectionEnd();
        if (st < 0) st = e.length();
        if (en < 0) en = st;
        int from = Math.min(st, en);
        int to = Math.max(st, en);
        int remain = MAX_LEN - (e.length() - (to - from));
        if (remain <= 0) return;
        e.replace(from, to, s.length() > remain ? s.substring(0, remain) : s);
        refreshPreview();
    }

    void deleteBackward() {
        EditText et = active != null ? active.et : null;
        if (et == null) return;
        Editable e = et.getText();
        if (e == null || e.length() == 0) return;
        int st = et.getSelectionStart();
        int en = et.getSelectionEnd();
        if (st < 0) st = e.length();
        if (en < 0) en = st;
        if (st != en) {
            e.delete(Math.min(st, en), Math.max(st, en));
        } else if (st > 0) {
            e.delete(st - 1, st);
        }
        refreshPreview();
    }

    void togglePortableSuffix() {
        EditText et = active != null ? active.et : null;
        if (et == null) return;
        Editable e = et.getText();
        if (e == null) return;
        int len = e.length();
        String cur = e.toString();
        if (cur.endsWith("/P")) {
            e.delete(len - 2, len);
        } else if (cur.endsWith("/")) {
            if (len < MAX_LEN) e.insert(len, "P");
        } else if (len > 0 && len + 2 <= MAX_LEN) {
            e.insert(len, "/P");
        }
        try {
            et.setSelection(et.getText().length());
        } catch (Exception ignored) {
        }
        refreshPreview();
    }

    void clearAll() {
        EditText et = active != null ? active.et : null;
        if (et == null || et.getText() == null) return;
        et.getText().replace(0, et.getText().length(), "");
        refreshPreview();
    }

    private void switchToSystemIme() {
        EditText et = active != null ? active.et : null;
        if (et == null) return;
        suppressUntilBlur = true;
        suppressTarget = et;
        if (Build.VERSION.SDK_INT >= 21) et.setShowSoftInputOnFocus(true);
        hide();
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && et.getWindowToken() != null) {
            imm.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    // ===================== 防遮挡布局避让 =====================

    private void restoreHostAdjust() {
        if (paddedScroll != null) {
            paddedScroll.setPadding(paddedScroll.getPaddingLeft(), paddedScroll.getPaddingTop(),
                    paddedScroll.getPaddingRight(), origScrollBottomPadding);
            paddedScroll = null;
        }
        if (shiftedView != null) {
            shiftedView.animate().cancel();
            shiftedView.setTranslationY(0f);
            shiftedView = null;
        }
    }

    private void adjustHostForTarget() {
        restoreHostAdjust();
        if (!showing || active == null || active.et == null) return;
        View decor = a.getWindow().getDecorView();
        int decorW = decor.getWidth() > 0 ? decor.getWidth()
                : a.getResources().getDisplayMetrics().widthPixels;
        panel.measure(View.MeasureSpec.makeMeasureSpec(decorW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int kbH = panel.getMeasuredHeight();
        if (kbH <= 0) kbH = dp(340);
        int decorH = decor.getHeight() > 0 ? decor.getHeight()
                : a.getResources().getDisplayMetrics().heightPixels;
        int kbTopY = decorH - kbH;

        int[] loc = new int[2];
        active.et.getLocationInWindow(loc);
        int etH = active.et.getHeight() > 0 ? active.et.getHeight() : dp(48);
        int overflow = (loc[1] + etH + dp(48)) - (kbTopY - dp(8));
        if (overflow <= 0) return;

        ScrollView sv = findAncestorScroll(active.et);
        if (sv != null) {
            paddedScroll = sv;
            origScrollBottomPadding = sv.getPaddingBottom();
            sv.setClipToPadding(false);
            sv.setPadding(sv.getPaddingLeft(), sv.getPaddingTop(), sv.getPaddingRight(),
                    origScrollBottomPadding + kbH);
            sv.scrollBy(0, overflow);
        } else {
            View cur = active.et;
            while (cur != null && !(cur instanceof QsoLogPanel) && cur.getParent() instanceof View) {
                cur = (View) cur.getParent();
            }
            if (cur instanceof QsoLogPanel) {
                shiftedView = cur;
                cur.setTranslationY(-overflow);
            }
        }
    }

    private ScrollView findAncestorScroll(View v) {
        View cur = v;
        while (cur != null && cur.getParent() instanceof View) {
            if (cur instanceof ScrollView) return (ScrollView) cur;
            cur = (View) cur.getParent();
        }
        return null;
    }

    // ===================== 视觉构建 =====================

    private FrameLayout buildPanelSkeleton() {
        FrameLayout root = new FrameLayout(a);
        root.setContentDescription(DESC_PANEL);
        root.setFocusable(false);
        // 实色磨砂底板（不透明底，杜绝下方文字透过键盘缝隙干扰阅读）；
        // 质感由大圆角、细腻描边与柔光投影呈现，层次清晰耐看
        GradientDrawable bg = new GradientDrawable();
        // 原生键盘式轮廓：上两角 24dp 圆润过渡，下两角直角通铺屏幕底边，角落也不漏出背景列表
        float r = dp(24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0f, 0f, 0f, 0f});
        bg.setColor(p.dark ? Color.rgb(27, 33, 44) : Color.rgb(235, 239, 247));
        bg.setStroke(Math.max(1, dp(1)), p.dark ? Color.argb(36, 255, 255, 255) : Color.argb(26, 20, 45, 100));
        root.setBackground(bg);
        if (Build.VERSION.SDK_INT >= 21) root.setElevation(dp(12));
        return root;
    }

    private TextView buildTopBar(LinearLayout root) {
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setFocusable(false);

        View dot = new View(a);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(p.accent);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        dotLp.rightMargin = dp(5);
        top.addView(dot, dotLp);

        TextView label = new TextView(a);
        label.setText("呼号");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        label.setTextColor(p.sub);
        top.addView(label, new LinearLayout.LayoutParams(-2, -2));

        final TextView preview = new TextView(a);
        preview.setText("输入呼号…");
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        preview.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        preview.setTextColor(p.sub);
        preview.setSingleLine(true);
        preview.setEllipsize(TextUtils.TruncateAt.END);
        preview.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        prevLp.leftMargin = dp(9);
        prevLp.rightMargin = dp(6);
        top.addView(preview, prevLp);

        // 「记录 / 完成」主键移至键盘顶栏最右侧：远离字母与退格区，彻底杜绝右下角误触保存
        enterBtn = new TextView(a);
        enterBtn.setText("完成");
        enterBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        enterBtn.setTextColor(Color.WHITE);
        enterBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        enterBtn.setGravity(Gravity.CENTER);
        enterBtn.setSingleLine(true);
        enterBtn.setFocusable(false);
        enterBtn.setContentDescription(DESC_ENTER);
        enterBtn.setBackground(charKeyBg(p.accent, 0));
        LinearLayout.LayoutParams enterLp = new LinearLayout.LayoutParams(dp(80), dp(35));
        top.addView(enterBtn, enterLp);
        attachTouchVisual(enterBtn, false, new Runnable() {
            public void run() {
                enterBtn.setBackground(charKeyBg(p.dark ? Color.rgb(72, 135, 255) : Color.rgb(18, 82, 210), 0));
            }
        }, new Runnable() {
            public void run() { enterBtn.setBackground(charKeyBg(p.accent, 0)); }
        }, new Runnable() {
            public void run() { performEnter(); }
        });

        root.addView(top, new LinearLayout.LayoutParams(-1, dp(44)));

        View sep = new View(a);
        sep.setBackgroundColor(p.divider);
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.8f)));
        sepLp.topMargin = dp(3);
        sepLp.bottomMargin = dp(5);
        root.addView(sep, sepLp);
        return preview;
    }

    private GradientDrawable toolBg(boolean pressed) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(pressed ? p.accent : (p.dark ? Color.rgb(44, 54, 70) : Color.rgb(221, 228, 240)));
        if (!pressed) g.setStroke(Math.max(1, dp(1)), p.dark ? Color.argb(24, 255, 255, 255) : Color.argb(20, 20, 45, 100));
        return g;
    }

    // ===================== 历史呼号智能联想（提速核心） =====================

    private void buildSuggestionBar(LinearLayout root) {
        suggestionScroll = new HorizontalScrollView(a);
        suggestionScroll.setHorizontalScrollBarEnabled(false);
        suggestionScroll.setHorizontalFadingEdgeEnabled(true);
        suggestionScroll.setFadingEdgeLength(dp(22));
        suggestionScroll.setFocusable(false);
        suggestionScroll.setFillViewport(false);
        suggestionScroll.setContentDescription(DESC_SUGGESTION_BAR);

        suggestionRow = new LinearLayout(a);
        suggestionRow.setOrientation(LinearLayout.HORIZONTAL);
        suggestionRow.setGravity(Gravity.CENTER_VERTICAL);
        suggestionRow.setFocusable(false);
        suggestionScroll.addView(suggestionRow, new ViewGroup.LayoutParams(-2, -1));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(40));
        lp.bottomMargin = dp(6);
        suggestionScroll.setVisibility(View.GONE);
        root.addView(suggestionScroll, lp);
    }

    private void reloadCallsignCache() {
        knownCallsigns.clear();
        try {
            List<String> list = QslDb.get(a).recentCallsignCandidates(600);
            if (list != null) knownCallsigns.addAll(list);
        } catch (Exception ignored) {
        }
    }

    private static boolean isCallsignHeadChar(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    /**
     * 根据当前主呼号段（第一个斜杠之前的字母数字）匹配历史呼号，最近通联优先；
     * 只在候选可见性变化时重新避让宿主，敲键过程不反复抖动面板高度。
     */
    private void refreshSuggestions() {
        if (suggestionScroll == null || suggestionRow == null) return;
        String raw = "";
        if (active != null && active.et != null && active.et.getText() != null) {
            raw = active.et.getText().toString().toUpperCase(Locale.US).trim();
        }
        int slash = raw.indexOf('/');
        String head = slash >= 0 ? raw.substring(0, slash) : raw;

        List<String> matches = new ArrayList<String>();
        boolean validHead = head.length() >= 1 && head.length() <= MAX_LEN;
        if (validHead) {
            for (int i = 0; i < head.length(); i++) {
                if (!isCallsignHeadChar(head.charAt(i))) {
                    validHead = false;
                    break;
                }
            }
        }
        if (validHead && !knownCallsigns.isEmpty()) {
            for (int i = 0; i < knownCallsigns.size() && matches.size() < 10; i++) {
                String cand = knownCallsigns.get(i);
                if (cand == null || cand.length() == 0) continue;
                if (cand.startsWith(head) && !cand.equals(raw) && !matches.contains(cand)) {
                    matches.add(cand);
                }
            }
        }

        boolean show = !matches.isEmpty();
        boolean visChanged = (suggestionScroll.getVisibility() == View.VISIBLE) != show;
        suggestionRow.removeAllViews();
        if (!show) {
            suggestionScroll.setVisibility(View.GONE);
            if (visChanged && showing) adjustHostForTarget();
            return;
        }

        for (int i = 0; i < matches.size(); i++) {
            final String candidate = matches.get(i);
            final TextView chip = new TextView(a);
            int hl = Math.min(head.length(), candidate.length());
            SpannableString ss = new SpannableString(candidate);
            ss.setSpan(new ForegroundColorSpan(p.text), 0, hl, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new ForegroundColorSpan(p.accent), hl, candidate.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            chip.setText(ss);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setFocusable(false);
            chip.setContentDescription(DESC_SUGGESTION_PREFIX + candidate);
            chip.setPadding(dp(13), 0, dp(13), 0);
            chip.setBackground(suggestionChipBg(false));
            attachTouchVisual(chip, false, new Runnable() {
                public void run() { chip.setBackground(suggestionChipBg(true)); }
            }, new Runnable() {
                public void run() { chip.setBackground(suggestionChipBg(false)); }
            }, new Runnable() {
                public void run() { applySuggestion(candidate); }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(33));
            clp.leftMargin = dp(1);
            clp.rightMargin = dp(6);
            suggestionRow.addView(chip, clp);
        }
        suggestionScroll.setVisibility(View.VISIBLE);
        suggestionScroll.scrollTo(0, 0);
        if (visChanged && showing) adjustHostForTarget();
    }

    private GradientDrawable suggestionChipBg(boolean pressed) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(17));
        g.setColor(pressed ? pressedKeyColor() : slashKeyColor());
        g.setStroke(Math.max(1, dp(1)), pressed ? p.accent
                : (p.dark ? Color.argb(95, 110, 175, 255) : Color.argb(55, 31, 107, 235)));
        return g;
    }

    /** 一键把完整历史呼号填入输入框；若用户已敲了 /P 等后缀且候选不含后缀则自动保留后缀。 */
    void applySuggestion(String candidate) {
        EditText et = active != null ? active.et : null;
        if (et == null || candidate == null || candidate.length() == 0 || et.getText() == null) return;
        String cur = et.getText().toString().toUpperCase(Locale.US);
        String next = candidate;
        int slash = cur.indexOf('/');
        if (slash >= 0 && candidate.indexOf('/') < 0) {
            next = candidate + cur.substring(slash);
        }
        if (next.length() > MAX_LEN) next = next.substring(0, MAX_LEN);
        et.getText().replace(0, et.getText().length(), next);
        try {
            et.setSelection(et.getText().length());
        } catch (Exception ignored) {
        }
        refreshPreview();
        performHaptic(et);
        if (tvPreview != null) {
            tvPreview.animate().cancel();
            tvPreview.setScaleX(1.07f);
            tvPreview.setScaleY(1.07f);
            tvPreview.animate().scaleX(1f).scaleY(1f).setDuration(190)
                    .setInterpolator(new PathInterpolator(0.2f, 0.9f, 0.25f, 1f)).start();
        }
    }

    private void buildKeyRows(LinearLayout root) {
        addKeyRow(root, new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"});
        addKeyRow(root, new String[]{"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"});
        addKeyRow(root, new String[]{"A", "S", "D", "F", "G", "H", "J", "K", "L", "/"});
        addLetterBottomRow(root);
        addBottomFunctionBar(root);
    }

    private void addKeyRow(LinearLayout parent, String[] keys) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(false);
        for (int i = 0; i < keys.length; i++) {
            String k = keys[i];
            boolean slash = "/".equals(k);
            TextView key = buildCharKey(k, slash);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            lp.leftMargin = dp(1.5f);
            lp.rightMargin = dp(1.5f);
            row.addView(key, lp);
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(KEY_ROW_HEIGHT_DP));
        rowLp.bottomMargin = dp(7);
        parent.addView(row, rowLp);
    }

    /** 底排字母：左 1.5 格 /P 后缀键 + 7 枚标准宽字母 + 右 1.5 格宽退格，左右对称总权重 10 对齐上方网格，右下角只有退格绝无保存键。 */
    private void addLetterBottomRow(LinearLayout parent) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(false);
        row.setWeightSum(10f);

        final TextView slashP = new TextView(a);
        slashP.setText("/P");
        slashP.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        slashP.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        slashP.setTextColor(p.accent);
        slashP.setGravity(Gravity.CENTER);
        slashP.setSingleLine(true);
        slashP.setFocusable(false);
        slashP.setContentDescription("呼号键-后缀P");
        slashP.setBackground(charKeyBg(slashKeyColor(), p.accent));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, -1, 1.5f);
        slp.leftMargin = dp(1.5f);
        slp.rightMargin = dp(1.5f);
        row.addView(slashP, slp);
        attachTouchVisual(slashP, false, new Runnable() {
            public void run() {
                slashP.setTextColor(Color.WHITE);
                slashP.setBackground(charKeyBg(p.accent, p.accent));
            }
        }, new Runnable() {
            public void run() {
                slashP.setTextColor(p.accent);
                slashP.setBackground(charKeyBg(slashKeyColor(), p.accent));
            }
        }, new Runnable() {
            public void run() { togglePortableSuffix(); }
        });

        String[] letters = {"Z", "X", "C", "V", "B", "N", "M"};
        for (int i = 0; i < letters.length; i++) {
            TextView key = buildCharKey(letters[i], false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            lp.leftMargin = dp(1.5f);
            lp.rightMargin = dp(1.5f);
            row.addView(key, lp);
        }

        final BackspaceKey backspace = new BackspaceKey(a, p.text);
        backspace.setFocusable(false);
        backspace.setContentDescription(DESC_BACKSPACE);
        backspace.setBackground(charKeyBg(funcKeyColor(), normalKeyStroke()));
        LinearLayout.LayoutParams bsLp = new LinearLayout.LayoutParams(0, -1, 1.5f);
        bsLp.leftMargin = dp(1.5f);
        bsLp.rightMargin = dp(1.5f);
        row.addView(backspace, bsLp);
        attachTouchVisual(backspace, true, new Runnable() {
            public void run() {
                backspace.setIconColor(Color.WHITE);
                backspace.setBackground(charKeyBg(p.accent, p.accent));
            }
        }, new Runnable() {
            public void run() {
                backspace.setIconColor(p.text);
                backspace.setBackground(charKeyBg(funcKeyColor(), normalKeyStroke()));
            }
        }, new Runnable() {
            public void run() { deleteBackward(); }
        });

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(KEY_ROW_HEIGHT_DP));
        rowLp.bottomMargin = dp(KEY_BOTTOM_BAR_GAP_DP);
        parent.addView(row, rowLp);
    }

    /** 最底部功能栏：全部是零误触风险的工具键，同时像原生键盘底排一样把上方字母区整体垫高到舒适高度。 */
    private void addBottomFunctionBar(LinearLayout parent) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(false);
        row.setWeightSum(10f);

        row.addView(buildBottomFuncKey("收起键盘", "呼号键-收起", false, new Runnable() {
            public void run() {
                if (active != null) manualHiddenTarget = active.et;
                hide();
            }
        }), bottomFuncLp(3.1f, 0, 4));
        row.addView(buildBottomFuncKey("清空", "呼号键-清空", false, new Runnable() {
            public void run() { clearAll(); }
        }), bottomFuncLp(2.8f, 4, 4));
        row.addView(buildBottomFuncKey("系统键盘", "呼号键-系统键盘", true, new Runnable() {
            public void run() { switchToSystemIme(); }
        }), bottomFuncLp(4.1f, 4, 0));

        parent.addView(row, new LinearLayout.LayoutParams(-1, dp(KEY_BOTTOM_BAR_HEIGHT_DP)));
    }

    private LinearLayout.LayoutParams bottomFuncLp(float weight, int leftDp, int rightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, weight);
        lp.leftMargin = dp(leftDp);
        lp.rightMargin = dp(rightDp);
        return lp;
    }

    private TextView buildBottomFuncKey(String text, String desc, final boolean accentText, final Runnable action) {
        final TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setFocusable(false);
        t.setContentDescription(desc);
        t.setTextColor(accentText ? p.accent : p.text);
        t.setBackground(toolBg(false));
        attachTouchVisual(t, false, new Runnable() {
            public void run() {
                t.setTextColor(Color.WHITE);
                t.setBackground(toolBg(true));
            }
        }, new Runnable() {
            public void run() {
                t.setTextColor(accentText ? p.accent : p.text);
                t.setBackground(toolBg(false));
            }
        }, action);
        return t;
    }

    private void performEnter() {
        Runnable r = active != null ? active.onEnter : null;
        if (r != null) {
            r.run();
            // 保存新通联后立即刷新历史呼号缓存，下一台即可直接联想刚保存过的前缀
            handler.post(new Runnable() {
                public void run() {
                    reloadCallsignCache();
                    if (showing) refreshSuggestions();
                }
            });
        } else {
            if (active != null) manualHiddenTarget = active.et;
            hide();
        }
    }

    private TextView buildCharKey(String label, boolean slash) {
        final boolean isSlash = slash;
        final TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, slash ? 23f : 20f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setTextColor(slash ? p.accent : p.text);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setFocusable(false);
        t.setContentDescription(DESC_KEY_PREFIX + label);
        t.setBackground(charKeyBg(slash ? slashKeyColor() : normalKeyColor(),
                slash ? p.accent : normalKeyStroke()));
        attachTouchVisual(t, false, new Runnable() {
            public void run() {
                t.setTextColor(Color.WHITE);
                t.setBackground(charKeyBg(p.accent, p.accent));
            }
        }, new Runnable() {
            public void run() {
                t.setTextColor(isSlash ? p.accent : p.text);
                t.setBackground(charKeyBg(isSlash ? slashKeyColor() : normalKeyColor(),
                        isSlash ? p.accent : normalKeyStroke()));
            }
        }, new Runnable() {
            public void run() { insertChar(label); }
        }, label);
        return t;
    }

    private int normalKeyColor() {
        return p.dark ? Color.rgb(49, 58, 74) : Color.WHITE;
    }

    private int funcKeyColor() {
        return p.dark ? Color.rgb(40, 49, 64) : Color.rgb(220, 228, 240);
    }

    private int slashKeyColor() {
        return p.dark ? Color.rgb(34, 58, 97) : Color.rgb(224, 236, 255);
    }

    private int pressedKeyColor() {
        return p.dark ? Color.rgb(45, 70, 115) : Color.rgb(207, 224, 255);
    }

    private int normalKeyStroke() {
        return p.dark ? Color.argb(30, 255, 255, 255) : Color.argb(22, 15, 35, 80);
    }

    private GradientDrawable charKeyBg(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(fill);
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    private void attachTouchVisual(final View key, final boolean longRepeat,
                                   final Runnable onDownVisual, final Runnable onUpVisual,
                                   final Runnable action) {
        attachTouchVisual(key, longRepeat, onDownVisual, onUpVisual, action, null);
    }

    private void attachTouchVisual(final View key, final boolean longRepeat,
                                   final Runnable onDownVisual, final Runnable onUpVisual,
                                   final Runnable action, final String bubbleLabel) {
        key.setClickable(true);
        key.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                performHaptic(v);
                action.run();
            }
        });
        key.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent event) {
                int actionId = event.getActionMasked();
                if (actionId == MotionEvent.ACTION_DOWN) {
                    v.animate().cancel();
                    v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(75)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                    onDownVisual.run();
                    if (bubbleLabel != null) showKeyBubble(v, bubbleLabel);
                    if (longRepeat) {
                        // 退格键按下即删首字符（零延迟），消费事件使后续 UP/CANCEL 留在本监听内：
                        // 不会触发 onClick 导致多删，也不会残留状态吞掉下一次点击；非触摸 performClick 仍由 onClick 删一次。
                        cancelRepeatDelete();
                        performHaptic(v);
                        action.run();
                        deleteRepeater = new Runnable() {
                            public void run() {
                                deleteBackward();
                                handler.postDelayed(this, 45);
                            }
                        };
                        deleteStarter = new Runnable() {
                            public void run() {
                                deleteBackward();
                                handler.postDelayed(deleteRepeater, 45);
                            }
                        };
                        handler.postDelayed(deleteStarter, 380);
                        return true;
                    }
                } else if (actionId == MotionEvent.ACTION_UP || actionId == MotionEvent.ACTION_CANCEL) {
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).setDuration(240)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
                    onUpVisual.run();
                    if (bubbleLabel != null) scheduleHideBubble();
                    if (longRepeat) {
                        cancelRepeatDelete();
                        return true;
                    }
                }
                return false;
            }
        });
    }

    // ===================== 按键大气泡预览（指尖上方强视觉确认） =====================

    private void showKeyBubble(View key, String label) {
        if (bubble == null || key == null) return;
        if (bubbleHider != null) {
            handler.removeCallbacks(bubbleHider);
            bubbleHider = null;
        }
        bubble.setKeyLabel(label);

        int left = key.getLeft();
        int top = key.getTop();
        android.view.ViewParent parent = key.getParent();
        while (parent instanceof View && parent != panel) {
            View pv = (View) parent;
            left += pv.getLeft();
            top += pv.getTop();
            parent = pv.getParent();
        }
        float bw = dp(58);
        float bh = dp(66);
        float panelW = panel.getWidth() > 0 ? panel.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
        float x = left + key.getWidth() / 2f - bw / 2f;
        float minX = dp(2);
        float maxX = Math.max(minX, panelW - bw - dp(2));
        x = Math.max(minX, Math.min(maxX, x));
        float y = top - bh - dp(3);

        bubble.setPivotX(bw / 2f);
        bubble.setPivotY(bh * 0.86f);
        bubble.animate().cancel();
        bubble.setAlpha(1f);
        bubble.setVisibility(View.VISIBLE);
        bubble.setTranslationX(x - bubble.getLeft());
        bubble.setTranslationY(y - bubble.getTop());
        bubble.setScaleX(0.62f);
        bubble.setScaleY(0.62f);
        bubble.animate().scaleX(1f).scaleY(1f).setDuration(125)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.5f)).start();
    }

    private void scheduleHideBubble() {
        if (bubble == null || bubble.getVisibility() != View.VISIBLE) return;
        if (bubbleHider != null) handler.removeCallbacks(bubbleHider);
        bubbleHider = new Runnable() {
            public void run() {
                dismissBubbleImmediately();
            }
        };
        handler.postDelayed(bubbleHider, 105);
    }

    private void dismissBubbleImmediately() {
        if (bubbleHider != null) {
            handler.removeCallbacks(bubbleHider);
            bubbleHider = null;
        }
        if (bubble != null) {
            bubble.animate().cancel();
            bubble.setVisibility(View.GONE);
            bubble.setAlpha(1f);
            bubble.setScaleX(1f);
            bubble.setScaleY(1f);
        }
    }

    private void cancelRepeatDelete() {
        if (deleteStarter != null) {
            handler.removeCallbacks(deleteStarter);
            deleteStarter = null;
        }
        if (deleteRepeater != null) {
            handler.removeCallbacks(deleteRepeater);
            deleteRepeater = null;
        }
    }

    /** 零权限强触感反馈：标准虚拟按键震动 + FLAG_IGNORE_GLOBAL_SETTING 提升在系统关闭触摸振动机型上的可达性，无需 VIBRATE 权限。 */
    private void performHaptic(View v) {
        if (v == null) return;
        try {
            v.setHapticFeedbackEnabled(true);
            boolean ok = v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            if (!ok) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Exception e) {
            try {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Exception ignored) {
            }
        }
    }

    private int dp(float v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 精致矢量退格图标：左尖方框 + 内部 ×。 */
    private static final class BackspaceKey extends View {
        private int color;
        private final Paint paint;

        BackspaceKey(Activity a, int color) {
            super(a);
            this.color = color;
            this.paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }

        void setIconColor(int c) {
            if (this.color != c) {
                this.color = c;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float s = Math.min(h * 0.50f, w * 0.62f);
            float left = (w - s * 1.24f) / 2f;
            float top = (h - s) / 2f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.11f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(color);
            Path path = new Path();
            path.moveTo(left, top + s * 0.5f);
            path.lineTo(left + s * 0.32f, top);
            path.lineTo(left + s * 1.24f, top);
            path.lineTo(left + s * 1.24f, top + s);
            path.lineTo(left + s * 0.32f, top + s);
            path.close();
            canvas.drawPath(path, paint);
            float cx = left + s * 0.76f;
            float cy = top + s * 0.5f;
            float r = s * 0.19f;
            canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint);
            canvas.drawLine(cx - r, cy + r, cx + r, cy - r, paint);
        }
    }

    /** 指尖上方圆角大气泡（带指向尖角、柔和投影、实色主题蓝底与纯白粗体大字），触摸完全穿透不挡键。 */
    private static final class KeyBubbleView extends View {
        private String keyLabel = "";
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;

        KeyBubbleView(Activity a, int accentColor) {
            super(a);
            this.density = getResources().getDisplayMetrics().density;
            bgPaint.setColor(accentColor);
            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setShadowLayer(10f * density, 0f, 4f * density, 0x420A1A3A);
            textPaint.setColor(Color.WHITE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(28f * getResources().getDisplayMetrics().scaledDensity);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void setKeyLabel(String s) {
            keyLabel = s == null ? "" : s;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float margin = 3f * density;
            android.graphics.RectF rect = new android.graphics.RectF(
                    margin, margin, w - margin, h * 0.80f);
            Path outline = new Path();
            float r = 16f * density;
            outline.addRoundRect(rect, r, r, Path.Direction.CW);
            Path tail = new Path();
            float cx = w / 2f;
            float halfBase = 10f * density;
            tail.moveTo(cx - halfBase, rect.bottom - 3f * density);
            tail.lineTo(cx + halfBase, rect.bottom - 3f * density);
            tail.lineTo(cx, h - 2f * density);
            tail.close();
            try {
                outline.op(tail, Path.Op.UNION);
            } catch (Exception ignored) {
                canvas.drawPath(tail, bgPaint);
            }
            canvas.drawPath(outline, bgPaint);
            if (keyLabel.length() > 0) {
                float tx = cx;
                float ty = (rect.top + rect.bottom) / 2f
                        - (textPaint.descent() + textPaint.ascent()) / 2f;
                canvas.drawText(keyLabel, tx, ty, textPaint);
            }
        }
    }
}
