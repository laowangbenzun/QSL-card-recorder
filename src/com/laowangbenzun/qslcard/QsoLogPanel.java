package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * QSO 通联日志面板（内嵌为主页第 3 个 Tab，page=2，参与主页左右滑动切换）：
 * - 顶部固定「快速记一笔」玻璃录入卡：频率/波段联动、模式胶囊、RST 智能默认、一键 UTC 当前时间、
 *   键盘回车保存后清空呼号并把焦点留在呼号框续敲下一呼号；高级字段可折叠展开；
 * - 下方列表支持呼号/备注搜索、波段与模式筛选、分页加载、关联确认徽章、编辑与删除；
 * - 每条 QSO 可一键生成去卡草稿（自动回绑 out_card_id），可导出中立 ADIF（供 LoTW / eQSL 上传）。
 */
public class QsoLogPanel extends LinearLayout {

    public interface Host {
        /** 由宿主 Activity 发起 SAF ACTION_CREATE_DOCUMENT 保存 ADIF 文件。 */
        void onRequestExportQsoAdif();
    }

    private static final String[] QUICK_MODES = {"SSB", "CW", "FT8", "FT4", "RTTY", "FM"};
    private static final int PAGE_SIZE = 80;

    private final Palette p;
    private final QslDb db;
    private final Host host;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    // 录入面板控件
    private LinearLayout entryCard;
    private EditText etCall, etFreq, etRstSent, etRstRcvd, etGrid;
    private EditText etQth, etName, etPower, etMyCallsign, etMyGrid, etComment;
    private EditText etRig, etAntenna;
    private TextView bandChip, timeChip, nowBtn, advToggleBtn, rstSlashView;
    private LinearLayout entryHeadRow;
    private TextView voiceMicBtn;
    VoiceQsoController voiceController;
    private LinearLayout advBox;
    private TextView saveBtn;
    private android.animation.ValueAnimator advHeightAnimator;
    private final TextView[] modeChips = new TextView[QUICK_MODES.length];
    private TextView extraModeChip;
    private String curBand = "20m";
    private String curMode = "SSB";
    private long entryDateMs;
    private String entryTimeOn = "";
    private boolean advExpanded = false;
    private boolean syncingBandFreq = false;

    // 搜索与筛选
    private EditText etSearch;
    private TextView filterBandBtn, filterModeBtn, countTv;
    private String searchQuery = "";
    private String filterBand = "";
    private String filterMode = "";
    private final Runnable searchRunnable = new Runnable() {
        public void run() {
            searchQuery = etSearch.getText() != null ? etSearch.getText().toString().trim() : "";
            reloadFirstPage(false);
        }
    };

    // 列表
    private ListView listView;
    private TextView emptyTip;
    private final List<QsoRecord> items = new ArrayList<QsoRecord>();
    private final QsoAdapter adapter = new QsoAdapter();
    private boolean hasMore = true;
    private int totalMatched;

    public QsoLogPanel(Context ctx, Palette p, Host host) {
        super(ctx);
        this.p = p;
        this.db = QslDb.get(ctx);
        this.host = host;
        setOrientation(VERTICAL);
        setBackgroundColor(Color.TRANSPARENT);
        setPadding(0, 0, 0, 0);

        curBand = BandPlan.normalizeBand(Defaults.band(ctx));
        if (curBand.length() == 0) curBand = "20m";
        curMode = Defaults.mode(ctx);
        if (curMode == null || curMode.trim().length() == 0) curMode = "SSB";
        curMode = curMode.trim().toUpperCase(Locale.US);

        entryDateMs = QsoTime.currentUtcDayLocalEpoch();
        entryTimeOn = QsoTime.nowUtcHhmm();

        buildEntryCard(ctx);
        buildFilterRow(ctx);
        buildListArea(ctx);

        syncDefaultsFromSettings(true);
        refreshTimeChip();
        reloadFirstPage(false);

        android.app.Activity hostAct = ctx instanceof android.app.Activity ? (android.app.Activity) ctx : null;
        if (hostAct != null) {
            CallsignKeyboardController.bind(hostAct, etCall, "记录", new Runnable() {
                public void run() {
                    saveQuickQso();
                }
            });
            CallsignKeyboardController.bind(hostAct, etMyCallsign, "完成", null);
        }
    }

    // ===================== 顶部录入面板 =====================

    private void buildEntryCard(final Context ctx) {
        FrameLayout entryOuter = new FrameLayout(ctx);
        entryOuter.setPadding(dp(14), dp(2), dp(14), dp(6));
        entryCard = Ui.glassCard(ctx, p, 22, true);
        entryCard.setPadding(dp(14), dp(12), dp(14), dp(13));
        entryOuter.addView(entryCard, new FrameLayout.LayoutParams(-1, -2));
        addView(entryOuter, new LinearLayout.LayoutParams(-1, -2));

        // 标题行：小信号圆点 + 标题 + 高级字段开关
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(ctx);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(p.accent);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotLp.rightMargin = dp(7);
        head.addView(dot, dotLp);

        TextView title = text("快速记一笔 QSO", 14.5f, p.text, true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        entryHeadRow = head;
        voiceMicBtn = smallPill("语音", true);
        voiceMicBtn.setContentDescription("语音录入按钮");
        voiceMicBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams vmLp = new LinearLayout.LayoutParams(dp(68), dp(28));
        vmLp.rightMargin = dp(6);
        head.addView(voiceMicBtn, vmLp);

        advToggleBtn = smallPill("详细 ▾", false);
        advToggleBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                setAdvExpanded(!advExpanded);
            }
        });
        head.addView(advToggleBtn, new LinearLayout.LayoutParams(-2, dp(28)));
        entryCard.addView(head, new LinearLayout.LayoutParams(-1, -2));

        // 第一行：呼号 + 记录按钮
        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        row1.setPadding(0, dp(10), 0, 0);

        etCall = makeField("对方呼号", false, true);
        etCall.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f);
        etCall.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        etCall.setLetterSpacing(0.04f);
        etCall.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etCall.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(24)});
        etCall.setSingleLine(true);
        etCall.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEND
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                            && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    saveQuickQso();
                    return true;
                }
                return false;
            }
        });
        LinearLayout.LayoutParams callLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        callLp.rightMargin = dp(10);
        row1.addView(etCall, callLp);

        saveBtn = Ui.primaryButton(ctx, p, "记录");
        saveBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f);
        saveBtn.setPadding(dp(20), 0, dp(20), 0);
        saveBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                saveQuickQso();
            }
        });
        row1.addView(saveBtn, new LinearLayout.LayoutParams(dp(86), dp(48)));
        entryCard.addView(row1, new LinearLayout.LayoutParams(-1, -2));

        // 第二行：波段胶囊 + 频率输入 + UTC 时间胶囊 + 当前时间刷新按钮
        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(HORIZONTAL);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        row2.setPadding(0, dp(8), 0, 0);

        bandChip = smallPill(curBand + " ▾", true);
        bandChip.setGravity(Gravity.CENTER);
        bandChip.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                pickQuickBand();
            }
        });
        bandChip.setPadding(dp(4), 0, dp(4), 0);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(56), dp(40));
        bLp.rightMargin = dp(6);
        row2.addView(bandChip, bLp);

        etFreq = makeField("MHz", false, false);
        etFreq.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etFreq.setGravity(Gravity.CENTER);
        etFreq.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { }
            public void afterTextChanged(Editable s) {
                if (syncingBandFreq) return;
                String f = s != null ? s.toString().trim() : "";
                String b = BandPlan.bandForFreq(f);
                if (b != null && b.length() > 0 && !b.equalsIgnoreCase(curBand)) {
                    selectBand(b, false);
                }
            }
        });
        etFreq.setPadding(dp(6), 0, dp(6), 0);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        fLp.rightMargin = dp(6);
        row2.addView(etFreq, fLp);

        timeChip = smallPill("", false);
        timeChip.setGravity(Gravity.CENTER);
        timeChip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10.5f);
        timeChip.setPadding(dp(3), 0, dp(3), 0);
        timeChip.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showEntryTimeDialog();
            }
        });
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(90), dp(40));
        tLp.rightMargin = dp(6);
        row2.addView(timeChip, tLp);

        nowBtn = smallPill("现在", true);
        nowBtn.setGravity(Gravity.CENTER);
        nowBtn.setPadding(dp(3), 0, dp(3), 0);
        nowBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                refreshNowUtc();
                Motion.pop(v);
            }
        });
        row2.addView(nowBtn, new LinearLayout.LayoutParams(dp(42), dp(40)));
        entryCard.addView(row2, new LinearLayout.LayoutParams(-1, -2));

        // 第三行：模式胶囊快捷排
        LinearLayout row3 = new LinearLayout(ctx);
        row3.setOrientation(HORIZONTAL);
        row3.setGravity(Gravity.CENTER_VERTICAL);
        row3.setPadding(0, dp(8), 0, 0);
        for (int i = 0; i < QUICK_MODES.length; i++) {
            final String m = QUICK_MODES[i];
            TextView chip = smallPill(m, false);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
            chip.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    selectMode(m, true);
                }
            });
            modeChips[i] = chip;
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
            if (i < QUICK_MODES.length - 1) mLp.rightMargin = dp(5);
            row3.addView(chip, mLp);
        }
        extraModeChip = smallPill("", true);
        extraModeChip.setGravity(Gravity.CENTER);
        extraModeChip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        extraModeChip.setVisibility(View.GONE);
        extraModeChip.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                pickEntryModeList();
            }
        });
        row3.addView(extraModeChip, new LinearLayout.LayoutParams(0, dp(34), 1f));
        entryCard.addView(row3, new LinearLayout.LayoutParams(-1, -2));

        // 第四行：RST 双向 + 对方 Grid
        LinearLayout row4 = new LinearLayout(ctx);
        row4.setOrientation(HORIZONTAL);
        row4.setGravity(Gravity.CENTER_VERTICAL);
        row4.setPadding(0, dp(8), 0, 0);

        etRstSent = makeField("59", true, false);
        etRstSent.setGravity(Gravity.CENTER);
        etRstSent.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(dp(54), dp(38));
        rsLp.rightMargin = dp(4);
        row4.addView(etRstSent, rsLp);

        rstSlashView = text("/", 13f, p.sub, false);
        rstSlashView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slashLp = new LinearLayout.LayoutParams(dp(14), dp(38));
        slashLp.rightMargin = dp(4);
        row4.addView(rstSlashView, slashLp);

        etRstRcvd = makeField("59", true, false);
        etRstRcvd.setGravity(Gravity.CENTER);
        etRstRcvd.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(dp(54), dp(38));
        rrLp.rightMargin = dp(10);
        row4.addView(etRstRcvd, rrLp);

        etGrid = makeField("Grid 如 OL23", true, false);
        etGrid.setGravity(Gravity.CENTER);
        etGrid.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(8)});
        row4.addView(etGrid, new LinearLayout.LayoutParams(0, dp(38), 1f));
        entryCard.addView(row4, new LinearLayout.LayoutParams(-1, -2));

        // 设备名称、天线名称、发射功率：主表单直接可见，语音一说即可看到填入，连续通联自动沿用
        LinearLayout rowGear = new LinearLayout(ctx);
        rowGear.setOrientation(HORIZONTAL);
        rowGear.setGravity(Gravity.CENTER_VERTICAL);
        rowGear.setPadding(0, dp(6), 0, 0);
        etPower = makeField("如 10", false, false);
        etPower.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etRig = makeField("设备型号", false, false);
        etAntenna = makeField("天线名称", false, false);
        LinearLayout.LayoutParams gLp1 = new LinearLayout.LayoutParams(0, -2, 1f);
        LinearLayout.LayoutParams gLp2 = new LinearLayout.LayoutParams(0, -2, 1f);
        gLp2.leftMargin = dp(6); gLp2.rightMargin = dp(6);
        LinearLayout.LayoutParams gLp3 = new LinearLayout.LayoutParams(0, -2, 1f);
        rowGear.addView(makeAdvCell(ctx, "功率 (W)", etPower), gLp1);
        rowGear.addView(makeAdvCell(ctx, "设备名称", etRig), gLp2);
        rowGear.addView(makeAdvCell(ctx, "天线名称", etAntenna), gLp3);
        entryCard.addView(rowGear, new LinearLayout.LayoutParams(-1, -2));

        applyDefaultRstIfEmpty();

        // 高级字段折叠区
        advBox = new LinearLayout(ctx);
        advBox.setOrientation(VERTICAL);
        advBox.setPadding(0, dp(6), 0, 0);
        advBox.setVisibility(GONE);

        etQth = makeField("如 Tokyo", false, false);
        etName = makeField("如 Taro", false, false);
        etMyCallsign = makeField("默认本台呼号", false, true);
        etMyGrid = makeField("默认网格", false, false);
        etMyGrid.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(8)});
        etComment = makeField("选填备注", false, false);

        addAdvRow(ctx, "对方 QTH", etQth, "对方姓名 NAME", etName);
        addAdvRow(ctx, "本方呼号", etMyCallsign, "本方网格 Grid", etMyGrid);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(-1, -2);
        cLp.topMargin = dp(3); cLp.bottomMargin = dp(3);
        advBox.addView(makeAdvCell(ctx, "备注 COMMENT", etComment), cLp);

        LinearLayout advFooter = new LinearLayout(ctx);
        advFooter.setGravity(Gravity.END);
        advFooter.setPadding(0, dp(6), 0, 0);
        TextView clearBtn = text("清空草稿并重置时间", 12f, p.accent, false);
        clearBtn.setPadding(dp(10), dp(4), dp(4), dp(4));
        Motion.pressFeedback(clearBtn, 0.94f);
        clearBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                clearDraftForNext(true);
                Motion.confirmPulse(etCall);
            }
        });
        advFooter.addView(clearBtn);
        advBox.addView(advFooter, new LinearLayout.LayoutParams(-1, -2));
        entryCard.addView(advBox, new LinearLayout.LayoutParams(-1, -2));

        etMyCallsign.setText(Defaults.stationCallsign(ctx));
        etMyGrid.setText(Defaults.myGrid(ctx));
        etRig.setText(Defaults.rig(ctx));
        etAntenna.setText(Defaults.antenna(ctx));
        etPower.setText(Defaults.power(ctx));
        etFreq.setText(defaultFreqForBand(curBand));

        if (ctx instanceof android.app.Activity) {
            voiceController = new VoiceQsoController(this, (android.app.Activity) ctx,
                    entryCard, entryHeadRow, voiceMicBtn);
        }
    }

    private void addAdvRow(Context ctx, String labelL, View left, String labelR, View right) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, -2, 1f);
        lLp.rightMargin = dp(6);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, -2, 1f);
        rLp.leftMargin = dp(6);
        row.addView(makeAdvCell(ctx, labelL, left), lLp);
        row.addView(makeAdvCell(ctx, labelR, right), rLp);
        advBox.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout makeAdvCell(Context ctx, String label, View fieldView) {
        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(VERTICAL);
        TextView tv = text(label, 11f, p.sub, false);
        tv.setPadding(dp(2), 0, dp(2), dp(4));
        cell.addView(tv, new LinearLayout.LayoutParams(-1, -2));
        cell.addView(fieldView, new LinearLayout.LayoutParams(-1, dp(38)));
        return cell;
    }

    private void setAdvExpanded(boolean expand) {
    advExpanded = expand;
    advToggleBtn.setText(expand ? "收起 ▴" : "详细 ▾");
    advToggleBtn.setTextColor(p.text);
    if (advBox == null) return;
    if (advHeightAnimator != null) {
        android.animation.ValueAnimator old = advHeightAnimator;
        advHeightAnimator = null;
        old.cancel();
    }
    advBox.animate().cancel();
    if (!Motion.animationsEnabled(getContext())) {
        advBox.setAlpha(1f);
        advBox.setTranslationY(0f);
        LinearLayout.LayoutParams lp0 = (LinearLayout.LayoutParams) advBox.getLayoutParams();
        if (lp0 != null) {
            lp0.height = LinearLayout.LayoutParams.WRAP_CONTENT;
            advBox.setLayoutParams(lp0);
        }
        advBox.setVisibility(expand ? VISIBLE : GONE);
        return;
    }
    if (expand) {
        Motion.pop(advToggleBtn);
    } else {
        Motion.animateScale(advToggleBtn, 1f, 180, Motion.EASE_OUT);
    }
    int widthSpec;
    if (advBox.getWidth() > 0) {
        widthSpec = View.MeasureSpec.makeMeasureSpec(advBox.getWidth(), View.MeasureSpec.EXACTLY);
    } else {
        int w = getWidth() - dp(56);
        widthSpec = w > dp(100)
                ? View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
                : View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
    }
    advBox.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
    final int naturalH = Math.max(dp(80), advBox.getMeasuredHeight());
    final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) advBox.getLayoutParams();
    final int startH = (advBox.getVisibility() == VISIBLE && advBox.getHeight() > 0)
            ? advBox.getHeight() : (expand ? 0 : naturalH);
    final int endH = expand ? naturalH : 0;
    if (expand) {
        advBox.setVisibility(VISIBLE);
        lp.height = startH;
        advBox.setLayoutParams(lp);
        advBox.setAlpha(startH <= 0 ? 0f : advBox.getAlpha());
        advBox.setTranslationY(-dp(6));
    }
    android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofInt(startH, endH);
    anim.setDuration(expand ? 280L : 230L);
    anim.setInterpolator(Motion.EMPHASIZED);
    anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
        public void onAnimationUpdate(android.animation.ValueAnimator animation) {
            if (advBox == null) return;
            int h = ((Integer) animation.getAnimatedValue()).intValue();
            LinearLayout.LayoutParams pLp = (LinearLayout.LayoutParams) advBox.getLayoutParams();
            pLp.height = h;
            advBox.setLayoutParams(pLp);
            float frac = naturalH > 0 ? (float) h / (float) naturalH : 1f;
            if (frac < 0f) frac = 0f;
            if (frac > 1f) frac = 1f;
            advBox.setAlpha(expand ? Math.min(1f, frac * 1.4f) : frac);
            advBox.setTranslationY(expand ? (-dp(6) * (1f - frac)) : 0f);
        }
    });
    final boolean animExpand = expand;
    anim.addListener(new android.animation.AnimatorListenerAdapter() {
        private boolean cancelled = false;
        @Override
        public void onAnimationCancel(android.animation.Animator animation) {
            cancelled = true;
        }
        @Override
        public void onAnimationEnd(android.animation.Animator animation) {
            if (cancelled || advHeightAnimator != animation || advBox == null) return;
            advHeightAnimator = null;
            advBox.setAlpha(1f);
            advBox.setTranslationY(0f);
            LinearLayout.LayoutParams pLp = (LinearLayout.LayoutParams) advBox.getLayoutParams();
            pLp.height = LinearLayout.LayoutParams.WRAP_CONTENT;
            advBox.setLayoutParams(pLp);
            advBox.setVisibility(animExpand ? VISIBLE : GONE);
        }
    });
    advHeightAnimator = anim;
    anim.start();
}

    private void pickQuickBand() {
        final List<String> bands = new ArrayList<String>();
        String[] common = {"20m", "40m", "15m", "10m", "80m", "30m", "17m", "12m", "6m", "2m", "70cm", "160m", "60m"};
        for (String b : common) if (!bands.contains(b)) bands.add(b);
        String[] all = Defaults.BANDS;
        for (String b : all) if (!bands.contains(b)) bands.add(b);
        final String[] arr = bands.toArray(new String[bands.size()]);
        AlertDialog dlg = Ui.dialog(getContext())
                .setTitle("选择波段")
                .setItems(arr, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        selectBand(arr[which], true);
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        dlg.show();
    }

    void selectBand(String band, boolean updateFreq) {
        String norm = BandPlan.normalizeBand(band);
        if (norm.length() == 0) norm = "20m";
        curBand = norm;
        bandChip.setText(curBand + " ▾");
        if (updateFreq) {
            String curF = etFreq.getText() != null ? etFreq.getText().toString().trim() : "";
            if (curF.length() == 0 || !BandPlan.isFreqInBand(curF, curBand)) {
                String ref = defaultFreqForBand(curBand);
                if (ref.length() > 0) {
                    syncingBandFreq = true;
                    etFreq.setText(ref);
                    etFreq.setSelection(ref.length());
                    syncingBandFreq = false;
                }
            }
        }
    }

    void selectMode(String mode, boolean persist) {
        // 模式高亮只作用于当前录入草稿，不反向修改设置页的「默认模式」（全局默认值唯一入口在设置页）
        String m = mode == null ? "" : mode.trim().toUpperCase(Locale.US);
        if (m.length() == 0) m = "SSB";
        final String prevModeForAnim = curMode;
        curMode = m;
        boolean inQuick = false;
        for (int i = 0; i < QUICK_MODES.length; i++) {
            boolean sel = QUICK_MODES[i].equalsIgnoreCase(curMode);
            if (sel) inQuick = true;
            TextView chip = modeChips[i];
            chip.setTextColor(sel ? Color.WHITE : p.sub);
            chip.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
            chip.setBackground(chipBg(sel, dp(14)));
        }
        if (extraModeChip != null) {
            extraModeChip.setVisibility(inQuick ? View.GONE : View.VISIBLE);
            if (!inQuick) {
                extraModeChip.setText(curMode);
                extraModeChip.setTextColor(Color.WHITE);
                extraModeChip.setTypeface(null, Typeface.BOLD);
                extraModeChip.setBackground(chipBg(true, dp(14)));
            }
            View lastQuick = modeChips[QUICK_MODES.length - 1];
            android.view.ViewGroup.LayoutParams rawLp = lastQuick.getLayoutParams();
            if (rawLp instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) rawLp;
                int wantRight = inQuick ? 0 : dp(5);
                if (lp.rightMargin != wantRight) {
                    lp.rightMargin = wantRight;
                    lastQuick.setLayoutParams(lp);
                }
            }
        }
        applyDefaultRstIfEmpty();
    
        if (!m.equalsIgnoreCase(prevModeForAnim) && Motion.animationsEnabled(getContext())) {
            View selChip = null;
            for (int i = 0; i < QUICK_MODES.length; i++) {
                if (QUICK_MODES[i].equalsIgnoreCase(curMode)) { selChip = modeChips[i]; break; }
            }
            if (selChip == null && extraModeChip != null && extraModeChip.getVisibility() == VISIBLE) {
                selChip = extraModeChip;
                extraModeChip.setAlpha(0.35f);
                extraModeChip.animate().alpha(1f).setDuration(200).start();
            }
            if (selChip != null) Motion.pop(selChip);
        }
}

    /** 从设置读取全部 5 项默认值（波段/模式/频率/本方呼号/本方网格）同步到录入面板。 */
    void syncDefaultsFromSettings(boolean resetFrequency) {
        Context ctx = getContext();
        String b = BandPlan.normalizeBand(Defaults.band(ctx));
        if (b == null || b.length() == 0) b = "20m";
        curBand = b;
        if (bandChip != null) bandChip.setText(curBand + " ▾");
        selectMode(Defaults.mode(ctx), false);
        if (resetFrequency) {
            String f = Defaults.freq(ctx);
            f = f == null ? "" : f.trim();
            if (f.length() == 0) f = defaultFreqForBand(curBand);
            syncingBandFreq = true;
            etFreq.setText(f);
            etFreq.setSelection(f.length());
            syncingBandFreq = false;
        }
        etMyCallsign.setText(Defaults.stationCallsign(ctx));
        etMyGrid.setText(Defaults.myGrid(ctx));
        if (etRig != null) etRig.setText(Defaults.rig(ctx));
        if (etAntenna != null) etAntenna.setText(Defaults.antenna(ctx));
        if (etPower != null) etPower.setText(Defaults.power(ctx));
        applyDefaultRstIfEmpty();
        syncBandChipWithFrequency();
    }

    /** 当频率明确落在其它业余波段内时联动校正波段胶囊，避免「频率 438.900 配 20m 标签」的不一致。 */
    private void syncBandChipWithFrequency() {
        if (etFreq == null || bandChip == null) return;
        String f = etFreq.getText() != null ? etFreq.getText().toString().trim() : "";
        String detected = BandPlan.bandForFreq(f);
        if (detected != null && detected.length() > 0) {
            String norm = BandPlan.normalizeBand(detected);
            if (norm.length() > 0 && !norm.equalsIgnoreCase(curBand)) {
                curBand = norm;
                bandChip.setText(curBand + " ▾");
            }
        }
    }

    /** 从设置页返回通联标签时：未填呼号的干净录入面板自动对齐最新设置默认值，不打断已输入草稿。 */
    void syncDefaultsFromSettingsIfClean() {
        String call = etCall.getText() != null ? etCall.getText().toString().trim() : "";
        if (call.length() == 0) {
            syncDefaultsFromSettings(true);
        } else {
            if (etMyCallsign.getText().toString().trim().length() == 0) {
                etMyCallsign.setText(Defaults.stationCallsign(getContext()));
            }
            if (etMyGrid.getText().toString().trim().length() == 0) {
                etMyGrid.setText(Defaults.myGrid(getContext()));
            }
        }
    }

    private void pickEntryModeList() {
        int sel = -1;
        for (int i = 0; i < Modes.LIST.length; i++) {
            if (Modes.LIST[i].equalsIgnoreCase(curMode)) { sel = i; break; }
        }
        android.app.AlertDialog dlg = Ui.dialog(getContext())
                .setTitle("选择模式")
                .setSingleChoiceItems(Modes.LIST, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        selectMode(Modes.LIST[which], false);
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        dlg.show();
    }

    private void applyDefaultRstIfEmpty() {
        String def = "CW".equalsIgnoreCase(curMode) ? "599" : "59";
        if (etRstSent != null && etRstSent.getText().toString().trim().length() == 0) {
            etRstSent.setText(def);
        }
        if (etRstRcvd != null && etRstRcvd.getText().toString().trim().length() == 0) {
            etRstRcvd.setText(def);
        }
    }

    private String defaultFreqForBand(String band) {
        Context ctx = getContext();
        String defBand = BandPlan.normalizeBand(Defaults.band(ctx));
        String defFreq = Defaults.freq(ctx);
        defFreq = defFreq == null ? "" : defFreq.trim();
        // 默认波段优先用设置里的默认频率；切到其它波段则补该波段参考频率，避免频率跨段矛盾
        if (defFreq.length() > 0 && band != null && band.equalsIgnoreCase(defBand)) {
            return defFreq;
        }
        String ref = BandPlan.referenceFreqForBand(band);
        if (ref != null && ref.length() > 0) return ref;
        return defFreq;
    }

    void refreshNowUtc() {
        entryDateMs = QsoTime.currentUtcDayLocalEpoch();
        entryTimeOn = QsoTime.nowUtcHhmm();
        refreshTimeChip();
    }

    private void refreshTimeChip() {
        if (timeChip == null) return;
        String day = new SimpleDateFormat("MM-dd", Locale.US).format(new Date(entryDateMs));
        String t = entryTimeOn != null && entryTimeOn.length() > 0 ? entryTimeOn : "--:--";
        timeChip.setText(day + " " + t + "Z");
    }

    private void showEntryTimeDialog() {
        final Context ctx = getContext();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);

        final EditText dInput = makeDialogField("yyyy-MM-dd",
                new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(entryDateMs)));
        dInput.setInputType(InputType.TYPE_CLASS_DATETIME);
        box.addView(dInput, new LinearLayout.LayoutParams(-1, dp(48)));

        final EditText tInput = makeDialogField("UTC 时间 HH:mm", entryTimeOn != null ? entryTimeOn : "");
        tInput.setInputType(InputType.TYPE_CLASS_DATETIME);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-1, dp(48));
        tLp.topMargin = dp(8);
        box.addView(tInput, tLp);

        final AlertDialog dlg = Ui.dialog(ctx)
                .setTitle("通联时间（UTC）")
                .setView(box)
                .setPositiveButton("确定", null)
                .setNegativeButton("取消", null)
                .setNeutralButton("用当前 UTC", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) { }
                })
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface dialog) {
                dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new OnClickListener() {
                    public void onClick(View v) {
                        dInput.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                .format(new Date(QsoTime.currentUtcDayLocalEpoch())));
                        tInput.setText(QsoTime.nowUtcHhmm());
                    }
                });
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new OnClickListener() {
                    public void onClick(View v) {
                        long dMs = parseDayStrict(dInput.getText().toString());
                        if (dMs <= 0) {
                            toast("日期格式应为 yyyy-MM-dd");
                            return;
                        }
                        String nt = QsoTime.normalize(tInput.getText().toString());
                        if (nt == null) {
                            toast("UTC 时间格式应为 HH:mm（00:00–23:59）");
                            return;
                        }
                        entryDateMs = dMs;
                        entryTimeOn = nt;
                        refreshTimeChip();
                        dlg.dismiss();
                    }
                });
            }
        });
        dlg.show();
    }

    /**
     * 极速录入保存：呼号非空即存，成功后 Toast「已记录 QSO」、列表即时刷新、清空呼号与 Grid、
     * 光标留在呼号框并选中/弹出键盘方便直接敲下一呼号；绝不锁死任何“搜索中/录入中”状态。
     */
    boolean saveQuickQso() {
        return saveQuickQso(false);
    }

    /** fromVoice=true 时不主动 requestFocus 弹出键盘，保持语音连续速记视野清爽。 */
    boolean saveQuickQso(boolean fromVoice) {
        String call = etCall.getText() != null ? etCall.getText().toString().trim().toUpperCase(Locale.US) : "";
        if (call.length() == 0) {
            toast("先填对方呼号");
            etCall.requestFocus();
            return false;
        }
        String band = curBand;
        String freq = etFreq.getText() != null ? etFreq.getText().toString().trim() : "";
        String detected = BandPlan.bandForFreq(freq);
        if (detected != null && detected.length() > 0) band = detected;

        String rs = etRstSent.getText().toString().trim();
        String rr = etRstRcvd.getText().toString().trim();
        String gridRaw = etGrid.getText().toString().trim();
        String grid = GridLocator.normalize(gridRaw);
        if (grid == null && gridRaw.length() > 0) {
            // 台边快录不强制拦截网格格式，仅原样大写保存（不丢失用户输入）
            grid = gridRaw.toUpperCase(Locale.US);
        }

        long date = entryDateMs > 0 ? entryDateMs : QsoTime.currentUtcDayLocalEpoch();
        String normT = QsoTime.normalize(entryTimeOn);
        String timeOn = normT != null ? normT : entryTimeOn;

        QsoRecord q = new QsoRecord();
        q.callsign = call;
        q.date = date;
        q.timeOn = timeOn == null ? "" : timeOn;
        q.band = band;
        q.mode = curMode;
        q.freq = freq;
        q.rstSent = rs;
        q.rstRcvd = rr;
        q.grid = grid == null ? "" : grid;
        q.qth = etQth.getText().toString().trim();
        q.name = etName.getText().toString().trim();
        q.power = etPower.getText().toString().trim();
        q.rig = etRig.getText().toString().trim();
        q.antenna = etAntenna.getText().toString().trim();
        String mc = etMyCallsign.getText().toString().trim().toUpperCase(Locale.US);
        q.myCallsign = mc.length() > 0 ? mc : Defaults.stationCallsign(getContext());
        String mg = etMyGrid.getText().toString().trim();
        q.myGrid = mg.length() > 0 ? mg : Defaults.myGrid(getContext());
        q.comment = etComment.getText().toString().trim();

        long id = db.insertQso(q);
        if (id <= 0) {
            toast("保存失败，请重试");
            return false;
        }
        // 保存一笔 QSO 不反向覆盖设置页的「默认波段 / 默认频率」，设置是全局默认值的唯一来源；
        // 连续通联保留当前波段/频率方便同频连敲，下一笔只清空对方信息并把时间推进到现在。

        // 记录完一笔后：同步面板波段胶囊与实际入库波段一致，并清空对方信息继续下一笔
        syncBandChipWithFrequency();
        etCall.setText("");
        etGrid.setText("");
        etQth.setText("");
        etName.setText("");
        etComment.setText("");
        // 设备、天线、功率为连续通联高复用项：保存后保留当前值并记为默认值，下一笔免重填
        Defaults.setRig(getContext(), q.rig);
        Defaults.setAntenna(getContext(), q.antenna);
        Defaults.setPower(getContext(), q.power);
        refreshNowUtc();
        toast("已记录 QSO · " + call);
        if (saveBtn != null) Motion.confirmPulse(saveBtn);
        refreshData(true);
        if (!fromVoice) etCall.requestFocus();
        return true;
    }

    private void clearDraftForNext(boolean clearGrid) {
        etCall.setText("");
        if (clearGrid) etGrid.setText("");
        etQth.setText("");
        etName.setText("");
        etComment.setText("");
        syncDefaultsFromSettings(true);
        refreshNowUtc();
        etCall.requestFocus();
    }

    // ===================== 搜索与筛选行 =====================

    private void buildFilterRow(final Context ctx) {
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.setPadding(dp(14), dp(2), dp(14), dp(6));

        etSearch = makeField("搜索呼号 / 网格", false, true);
        etSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
                    etSearch.clearFocus();
                    return true;
                }
                return false;
            }
        });
        etSearch.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { }
            public void afterTextChanged(Editable s) {
                uiHandler.removeCallbacks(searchRunnable);
                uiHandler.postDelayed(searchRunnable, 240);
            }
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        sLp.rightMargin = dp(7);
        wrap.addView(etSearch, sLp);

        filterBandBtn = smallPill("波段", false);
        filterBandBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                pickFilterBand();
            }
        });
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(dp(62), dp(38));
        fbLp.rightMargin = dp(6);
        wrap.addView(filterBandBtn, fbLp);

        filterModeBtn = smallPill("模式", false);
        filterModeBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                pickFilterMode();
            }
        });
        LinearLayout.LayoutParams fmLp = new LinearLayout.LayoutParams(dp(62), dp(38));
        fmLp.rightMargin = dp(6);
        wrap.addView(filterModeBtn, fmLp);

        TextView exportBtn = smallPill("导出", true);
        exportBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (host != null) host.onRequestExportQsoAdif();
            }
        });
        wrap.addView(exportBtn, new LinearLayout.LayoutParams(dp(56), dp(38)));

        addView(wrap, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout subRow = new LinearLayout(ctx);
        subRow.setGravity(Gravity.CENTER_VERTICAL);
        subRow.setPadding(dp(18), 0, dp(18), dp(6));
        countTv = text("", 11.5f, p.sub, false);
        subRow.addView(countTv, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView resetTv = text("重置筛选", 11.5f, p.accent, false);
        resetTv.setPadding(dp(8), dp(2), 0, dp(2));
        Motion.pressFeedback(resetTv, 0.94f);
        resetTv.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                clearFilters();
                Motion.pop(filterBandBtn);
                Motion.pop(filterModeBtn);
            }
        });
        resetTv.setTag("resetFiltersBtn");
        subRow.addView(resetTv);
        addView(subRow, new LinearLayout.LayoutParams(-1, -2));
    }

    private void refreshFilterChips() {
        boolean bf = filterBand.length() > 0;
        boolean mf = filterMode.length() > 0;
        filterBandBtn.setText(bf ? filterBand : "波段");
        filterModeBtn.setText(mf ? filterMode : "模式");
        styleToggleChip(filterBandBtn, bf);
        styleToggleChip(filterModeBtn, mf);
        String scope = (bf || mf || searchQuery.length() > 0) ? "筛选命中 " : "共 ";
        countTv.setText(scope + totalMatched + " 次通联记录");
        if (countTv.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) countTv.getParent();
            View reset = parent.findViewWithTag("resetFiltersBtn");
            if (reset != null) reset.setVisibility((bf || mf || searchQuery.length() > 0) ? VISIBLE : INVISIBLE);
        }
    }

    private void clearFilters() {
        filterBand = "";
        filterMode = "";
        uiHandler.removeCallbacks(searchRunnable);
        if (etSearch != null) etSearch.setText("");
        searchQuery = "";
        reloadFirstPage(true);
    }

    private void pickFilterBand() {
        List<String> opts = new ArrayList<String>();
        opts.add("全部波段");
        List<String> dbBands = db.distinctQsoBands();
        String[] base = Defaults.BANDS;
        List<String> merged = new ArrayList<String>(dbBands);
        for (String b : base) if (!merged.contains(b)) merged.add(b);
        for (String b : merged) if (!opts.contains(b)) opts.add(b);
        final String[] arr = opts.toArray(new String[opts.size()]);
        Ui.dialog(getContext()).setTitle("按波段筛选")
                .setItems(arr, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        filterBand = which == 0 ? "" : arr[which];
                        reloadFirstPage(true);
                    }
                }).setNegativeButton("取消", null).show();
    }

    private void pickFilterMode() {
        List<String> opts = new ArrayList<String>();
        opts.add("全部模式");
        List<String> dbModes = db.distinctQsoModes();
        for (String m : new String[]{"SSB", "CW", "FT8", "FT4", "RTTY", "FM", "AM", "JS8"}) {
            if (!dbModes.contains(m)) dbModes.add(m);
        }
        for (String m : dbModes) if (!opts.contains(m)) opts.add(m);
        final String[] arr = opts.toArray(new String[opts.size()]);
        Ui.dialog(getContext()).setTitle("按模式筛选")
                .setItems(arr, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        filterMode = which == 0 ? "" : arr[which];
                        reloadFirstPage(true);
                    }
                }).setNegativeButton("取消", null).show();
    }

    // ===================== 日志列表 =====================

    private void buildListArea(Context ctx) {
        FrameLayout listWrap = new FrameLayout(ctx);
        listView = new ListView(ctx);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setClipToPadding(false);
        listView.setPadding(0, 0, 0, dp(104));
        listView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        listView.setAdapter(adapter);
        // 与主页一致的列表卡片按压弹性与微 3D 捏持手感
        Motion.bindGridItemMotion(listView);

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                QsoRecord q = adapter.getItem(position);
                if (q != null) showQsoActionsDialog(q);
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                QsoRecord q = adapter.getItem(position);
                if (q != null) showQsoActionsDialog(q);
                return true;
            }
        });
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView view, int scrollState) { }
            public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                if (hasMore && totalItemCount > 0 && visibleItemCount > 0
                        && firstVisibleItem + visibleItemCount >= totalItemCount - 6) {
                    loadMorePage();
                }
            }
        });
        listWrap.addView(listView, new FrameLayout.LayoutParams(-1, -1));

        emptyTip = text("还没有匹配的通联记录\n在上方输入呼号按回车，即可记下第一声 CQ", 13.5f, p.sub, false);
        emptyTip.setGravity(Gravity.CENTER);
        emptyTip.setPadding(dp(24), dp(28), dp(24), dp(80));
        listWrap.addView(emptyTip, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        addView(listWrap, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    public void refreshData(boolean animate) {
        reloadFirstPage(animate);
    }

    private void reloadFirstPage(boolean animate) {
    totalMatched = db.countQsos(searchQuery, filterBand, filterMode);
    items.clear();
    items.addAll(db.queryQsos(searchQuery, filterBand, filterMode, PAGE_SIZE, 0));
    hasMore = items.size() < totalMatched;
    adapter.notifyDataSetChanged();
    updateEmptyVisibility();
    refreshFilterChips();
    if (animate && Motion.animationsEnabled(getContext())) {
        listView.setAlpha(0.55f);
        listView.animate().alpha(1f).setDuration(200).start();
        if (!items.isEmpty()) {
            listView.post(new Runnable() {
                public void run() {
                    View first = listView.getChildAt(0);
                    if (first != null && Motion.animationsEnabled(getContext())) {
                        first.setAlpha(0f);
                        first.setTranslationY(-dp(16));
                        first.animate().alpha(1f).translationY(0f)
                                .setDuration(300).setInterpolator(Motion.EMPHASIZED).start();
                    }
                }
            });
        }
    }
}

    private void loadMorePage() {
        if (!hasMore) return;
        int next = items.size();
        List<QsoRecord> more = db.queryQsos(searchQuery, filterBand, filterMode, PAGE_SIZE, next);
        if (more.isEmpty()) {
            hasMore = false;
            return;
        }
        items.addAll(more);
        hasMore = items.size() < totalMatched;
        adapter.notifyDataSetChanged();
    }

    private void updateEmptyVisibility() {
    if (emptyTip == null) return;
    boolean show = items.isEmpty();
    boolean wasShown = emptyTip.getVisibility() == VISIBLE;
    emptyTip.animate().cancel();
    emptyTip.setVisibility(show ? VISIBLE : GONE);
    if (show) {
        if (!wasShown && Motion.animationsEnabled(getContext())) {
            emptyTip.setAlpha(0f);
            emptyTip.animate().alpha(1f).setDuration(240).start();
        } else {
            emptyTip.setAlpha(1f);
        }
        emptyTip.setText(searchQuery.length() > 0 || filterBand.length() > 0 || filterMode.length() > 0
                ? "没有符合当前搜索/筛选条件的 QSO\n点右上角「重置筛选」可恢复全部日志"
                : "还没有通联日志\n在上方输入呼号按回车，即可记下第一声 CQ");
    }
}

    public void smoothScrollToTop() {
        if (listView == null) return;
        if (Motion.animationsEnabled(getContext())) listView.smoothScrollToPosition(0);
        else listView.setSelection(0);
    }

    /** 供主页横滑容器判断手势起点是否落在录入面板区域（录入区内横滑留给光标/文本选择，不误切页）。 */
    public View getEntryCardView() {
        if (entryCard == null || !(entryCard.getParent() instanceof View)) return entryCard;
        return (View) entryCard.getParent();
    }

    // ===================== 导出 ADIF（由宿主 SAF 回调） =====================

    public void performExportAdifTo(Uri uri) {
        if (uri == null) return;
        final List<QsoRecord> exportList = db.queryQsos(searchQuery, filterBand, filterMode, 200000, 0);
        final Context appCtx = getContext().getApplicationContext();
        final Context uiCtx = getContext();
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                String report;
                boolean ok = false;
                try {
                    AdifIO.ExportSummary sum = AdifIO.exportQsosTo(appCtx, uri, exportList);
                    report = sum.toReportText() + "\n\n范围：" + (searchQuery.length() > 0 || filterBand.length() > 0
                            || filterMode.length() > 0 ? "当前搜索/筛选条件命中的全部日志。" : "全部 QSO 通联日志。");
                    ok = true;
                } catch (Throwable t) {
                    String msg = t.getMessage();
                    report = "导出 ADIF 失败：" + (msg == null ? t.getClass().getSimpleName() : msg);
                }
                final String textOut = report;
                final boolean okOut = ok;
                h.post(new Runnable() {
                    public void run() {
                        try {
                            Ui.dialog(uiCtx).setTitle(okOut ? "ADIF 导出成功" : "导出失败")
                                    .setMessage(textOut)
                                    .setPositiveButton("好", null)
                                    .show();
                        } catch (Throwable ignored) {
                            toast(textOut);
                        }
                    }
                });
            }
        }, "qso-adif-export").start();
    }

    // ===================== 单条操作与编辑 =====================

    private void showQsoActionsDialog(final QsoRecord q) {
        final List<String> itemsList = new ArrayList<String>();
        if (q.outCardId > 0) itemsList.add("查看关联去卡");
        else itemsList.add("生成去卡草稿（自动填入参数）");
        if (q.inCardId > 0) itemsList.add("查看关联来卡");
        itemsList.add("查看完整通联参数");
        itemsList.add("编辑这条 QSO");
        if (q.outCardId > 0) itemsList.add("解除去卡关联（保留日志）");
        itemsList.add("删除这条 QSO 日志");

        final String[] arr = itemsList.toArray(new String[itemsList.size()]);
        Ui.dialog(getContext())
                .setTitle(q.callsign + " · " + new SimpleDateFormat("MM-dd", Locale.US).format(new Date(q.date))
                        + (q.timeOn != null && q.timeOn.length() > 0 ? " " + q.timeOn + "Z" : ""))
                .setItems(arr, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        String label = arr[which];
                        if ("生成去卡草稿（自动填入参数）".equals(label)) {
                            openOutCardDraftFor(q);
                        } else if ("查看关联去卡".equals(label)) {
                            openCardDetail(q.outCardId);
                        } else if ("查看关联来卡".equals(label)) {
                            openCardDetail(q.inCardId);
                        } else if ("查看完整通联参数".equals(label)) {
                            showQsoDetailDialog(q.id);
                        } else if ("编辑这条 QSO".equals(label)) {
                            showEditQsoDialog(q.id);
                        } else if ("解除去卡关联（保留日志）".equals(label)) {
                            db.bindQsoCard(q.id, 0, 1);
                            toast("已解除去卡关联，日志已保留");
                            refreshData(false);
                        } else if ("删除这条 QSO 日志".equals(label)) {
                            confirmDeleteQso(q);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDeleteQso(final QsoRecord q) {
        Ui.dialog(getContext())
                .setTitle("删除这条 QSO 日志？")
                .setMessage("将删除 " + q.callsign + " 在 " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(q.date))
                        + " 的这次通联日志。已关联的卡片和照片不受影响。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        db.deleteQso(q.id);
                        toast("已删除 QSO 日志");
                        refreshData(false);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 弹出该条通联的完整参数核对页（含设备、天线、功率、QTH、备注与关联卡片状态）。 */
    private void showQsoDetailDialog(long qsoId) {
        QsoRecord q = db.getQso(qsoId);
        if (q == null) { toast("该通联记录已不存在"); refreshData(false); return; }
        List<String> lines = new ArrayList<String>();
        lines.add("对方呼号：" + q.callsign);
        String dateStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(q.date));
        lines.add("通联时间：" + dateStr + (q.timeOn.length() > 0 ? " " + q.timeOn + " UTC" : ""));
        StringBuilder bf = new StringBuilder();
        if (q.band.length() > 0) bf.append(q.band);
        if (q.freq.length() > 0) { if (bf.length() > 0) bf.append(" · "); bf.append(q.freq).append(" MHz"); }
        lines.add("波段/频率：" + (bf.length() > 0 ? bf.toString() : "—"));
        lines.add("模式：" + (q.mode.length() > 0 ? q.mode + (q.submode.length() > 0 ? " (" + q.submode + ")" : "") : "—"));
        lines.add("信号报告 RST：" + (q.rstSent.length() > 0 || q.rstRcvd.length() > 0 ? q.rstSent + " / " + q.rstRcvd : "—"));
        lines.add("对方网格 Grid：" + (q.grid.length() > 0 ? q.grid : "—"));
        lines.add("设备名称：" + (q.rig != null && q.rig.length() > 0 ? q.rig : "—"));
        lines.add("天线名称：" + (q.antenna != null && q.antenna.length() > 0 ? q.antenna : "—"));
        lines.add("发射功率：" + (q.power != null && q.power.length() > 0 ? q.power + " W" : "—"));
        lines.add("对方 QTH：" + (q.qth.length() > 0 ? q.qth : "—"));
        lines.add("对方姓名 NAME：" + (q.name.length() > 0 ? q.name : "—"));
        lines.add("本方呼号：" + (q.myCallsign.length() > 0 ? q.myCallsign : "—"));
        lines.add("本方网格：" + (q.myGrid.length() > 0 ? q.myGrid : "—"));
        lines.add("备注：" + (q.comment.length() > 0 ? q.comment : "—"));
        StringBuilder link = new StringBuilder();
        link.append(q.outCardId > 0 ? "已关联去卡" : "未生成去卡");
        link.append(" · ").append(q.inCardId > 0 ? "已收到来卡" : "未关联来卡");
        if (q.lotwRcvd) link.append(" · LoTW 已确认");
        lines.add("卡片状态：" + link.toString());
        Ui.dialog(getContext())
                .setTitle(q.callsign + " · 通联详情")
                .setItems(lines.toArray(new String[lines.size()]), null)
                .setPositiveButton("知道了", null)
                .show();
    }

    /** 用该 QSO 的参数启动新建去卡草稿（EditCardActivity 保存时会自动回绑 out_card_id）。 */
    void openOutCardDraftFor(QsoRecord q) {
        Intent it = new Intent(getContext(), EditCardActivity.class);
        it.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_QSO_ID, q.id);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_CALLSIGN, q.callsign);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_BAND, q.band);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_MODE, q.mode);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_SUBMODE, q.submode);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_FREQ, q.freq);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_DATE, q.date);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_TIME_ON, q.timeOn);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_RST_SENT, q.rstSent);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_RST_RCVD, q.rstRcvd);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_GRID, q.grid);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_QTH, q.qth);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_POWER, q.power);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_RIG, q.rig);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_ANTENNA, q.antenna);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_MY_CALLSIGN, q.myCallsign);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_MY_GRID, q.myGrid);
        it.putExtra(EditCardActivity.EXTRA_DRAFT_NOTES, q.comment);
        getContext().startActivity(it);
    }

    private void openCardDetail(long cardId) {
        if (cardId <= 0) return;
        Intent it = new Intent(getContext(), CardDetailActivity.class);
        it.putExtra(CardDetailActivity.EXTRA_ID, cardId);
        getContext().startActivity(it);
    }

    private void showEditQsoDialog(final long qsoId) {
        final QsoRecord src = db.getQso(qsoId);
        if (src == null) {
            refreshData(false);
            return;
        }
        final Context ctx = getContext();
        ScrollView sv = new ScrollView(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        box.setPadding(dp(20), dp(6), dp(20), dp(6));
        sv.addView(box, new ScrollView.LayoutParams(-1, -2));

        final EditText inCall = makeDialogField("呼号", src.callsign);
        final EditText inDate = makeDialogField("日期 yyyy-MM-dd",
                new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(src.date)));
        final EditText inTime = makeDialogField("UTC 时间 HH:mm（可空）", src.timeOn);
        final EditText inBand = makeDialogField("波段（如 20m）", src.band);
        final EditText inFreq = makeDialogField("频率 MHz（可空）", src.freq);
        final EditText inMode = makeDialogField("模式（如 FT8 / SSB / CW）", src.mode);
        final EditText inSub = makeDialogField("子模式（如 USB，可空）", src.submode);
        final EditText inRs = makeDialogField("RST 发（如 59）", src.rstSent);
        final EditText inRr = makeDialogField("RST 收（如 -12）", src.rstRcvd);
        final EditText inGrid = makeDialogField("对方 Grid（可空）", src.grid);
        final EditText inQth = makeDialogField("对方 QTH（可空）", src.qth);
        final EditText inName = makeDialogField("对方名字 NAME（可空）", src.name);
        final EditText inPower = makeDialogField("功率 W（纯数字，可空）", src.power);
        final EditText inRig = makeDialogField("设备名称（可空）", src.rig);
        final EditText inAntenna = makeDialogField("天线名称（可空）", src.antenna);
        final EditText inComment = makeDialogField("备注 COMMENT（可空）", src.comment);

        inPower.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText[] all = {inCall, inDate, inTime, inBand, inFreq, inMode, inSub, inRs, inRr,
                inGrid, inQth, inName, inPower, inRig, inAntenna, inComment};
        for (EditText e : all) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46));
            lp.bottomMargin = dp(6);
            box.addView(e, lp);
        }

        final AlertDialog dlg = Ui.dialog(ctx)
                .setTitle("编辑 QSO · " + src.callsign)
                .setView(sv)
                .setPositiveButton("保存", null)
                .setNegativeButton("取消", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface dialog) {
                dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new OnClickListener() {
                    public void onClick(View v) {
                        String call = inCall.getText().toString().trim().toUpperCase(Locale.US);
                        if (call.length() == 0) {
                            toast("呼号不能为空");
                            return;
                        }
                        long dMs = parseDayStrict(inDate.getText().toString());
                        if (dMs <= 0) {
                            toast("日期格式应为 yyyy-MM-dd");
                            return;
                        }
                        String nt = QsoTime.normalize(inTime.getText().toString());
                        if (nt == null) {
                            toast("UTC 时间格式不对（应为 HH:mm 或留空）");
                            return;
                        }
                        String g = inGrid.getText().toString().trim();
                        String ng = GridLocator.normalize(g);
                        if (ng == null && g.length() > 0) ng = g.toUpperCase(Locale.US);

                        src.callsign = call;
                        src.date = dMs;
                        src.timeOn = nt;
                        src.band = inBand.getText().toString().trim();
                        src.freq = inFreq.getText().toString().trim();
                        String m = inMode.getText().toString().trim().toUpperCase(Locale.US);
                        src.mode = m.length() > 0 ? m : src.mode;
                        src.submode = inSub.getText().toString().trim().toUpperCase(Locale.US);
                        src.rstSent = inRs.getText().toString().trim();
                        src.rstRcvd = inRr.getText().toString().trim();
                        src.grid = ng == null ? "" : ng;
                        src.qth = inQth.getText().toString().trim();
                        src.name = inName.getText().toString().trim();
                        src.power = inPower.getText().toString().trim();
                        src.rig = inRig.getText().toString().trim();
                        src.antenna = inAntenna.getText().toString().trim();
                        src.comment = inComment.getText().toString().trim();

                        db.updateQso(src);
                        toast("已更新通联记录");
                        dlg.dismiss();
                        refreshData(false);
                    }
                });
            }
        });
        dlg.show();
    }

    private static long parseDayStrict(String s) {
        if (s == null) return 0L;
        String t = s.trim();
        if (!t.matches("\\d{4}-\\d{2}-\\d{2}")) return 0L;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setLenient(false);
            Date d = f.parse(t);
            return d != null ? d.getTime() : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    // ===================== 列表 Adapter =====================

    private class QsoAdapter extends BaseAdapter {
        public int getCount() { return items.size(); }
        public QsoRecord getItem(int position) {
            return position >= 0 && position < items.size() ? items.get(position) : null;
        }
        public long getItemId(int position) {
            QsoRecord q = getItem(position);
            return q != null ? q.id : position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout outer;
            LinearLayout card;
            TextView tvCall, tvMode, tvSub, tvExtra, tvBand, tvBadge;
            if (convertView == null) {
                Context ctx = getContext();
                outer = new LinearLayout(ctx);
                outer.setOrientation(VERTICAL);
                outer.setPadding(dp(14), 0, dp(14), dp(7));

                card = new LinearLayout(ctx);
                card.setOrientation(HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(13), dp(10), dp(13), dp(10));
                Ui.roundClip(card, dp(17), 0f);
                outer.addView(card, new LinearLayout.LayoutParams(-1, -2));

                LinearLayout left = new LinearLayout(ctx);
                left.setOrientation(VERTICAL);
                card.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

                LinearLayout topLine = new LinearLayout(ctx);
                topLine.setOrientation(HORIZONTAL);
                topLine.setGravity(Gravity.CENTER_VERTICAL);
                left.addView(topLine, new LinearLayout.LayoutParams(-1, -2));

                tvCall = text("", 16.5f, p.text, true);
                topLine.addView(tvCall, new LinearLayout.LayoutParams(-2, -2));

                tvMode = text("", 10.5f, p.accent, true);
                tvMode.setGravity(Gravity.CENTER);
                tvMode.setPadding(dp(7), dp(2), dp(7), dp(2));
                LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(-2, -2);
                mLp.leftMargin = dp(8);
                topLine.addView(tvMode, mLp);

                tvSub = text("", 11.5f, p.sub, false);
                tvSub.setPadding(0, dp(3), 0, 0);
                left.addView(tvSub, new LinearLayout.LayoutParams(-1, -2));

                tvExtra = text("", 11f, p.sub, false);
                left.addView(tvExtra, new LinearLayout.LayoutParams(-1, -2));

                LinearLayout right = new LinearLayout(ctx);
                right.setOrientation(VERTICAL);
                right.setGravity(Gravity.RIGHT);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-2, -2);
                rLp.leftMargin = dp(8);
                card.addView(right, rLp);

                tvBand = text("", 14.5f, p.accent, true);
                tvBand.setGravity(Gravity.RIGHT);
                right.addView(tvBand, new LinearLayout.LayoutParams(-2, -2));

                tvBadge = text("", 10f, p.sub, true);
                tvBadge.setGravity(Gravity.CENTER);
                tvBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(-2, -2);
                bLp.topMargin = dp(5);
                right.addView(tvBadge, bLp);

                outer.setTag(new Object[]{card, tvCall, tvMode, tvSub, tvExtra, tvBand, tvBadge});
            } else {
                outer = (LinearLayout) convertView;
                Object[] tags = (Object[]) outer.getTag();
                card = (LinearLayout) tags[0];
                tvCall = (TextView) tags[1];
                tvMode = (TextView) tags[2];
                tvSub = (TextView) tags[3];
                tvExtra = (TextView) tags[4];
                tvBand = (TextView) tags[5];
                tvBadge = (TextView) tags[6];
            }

            QsoRecord q = getItem(position);
            if (q == null) return outer;

            card.setBackground(itemCardBg());
            tvCall.setText(q.callsign);
            boolean hasMode = q.mode != null && q.mode.trim().length() > 0;
            tvMode.setVisibility(hasMode ? VISIBLE : GONE);
            if (hasMode) {
                tvMode.setText(q.mode);
                tvMode.setBackground(chipBg(false, dp(9)));
            }

            StringBuilder sub = new StringBuilder();
            if (q.date > 0) sub.append(new SimpleDateFormat("MM-dd", Locale.US).format(new Date(q.date)));
            if (q.timeOn != null && q.timeOn.length() > 0) {
                if (sub.length() > 0) sub.append(' ');
                sub.append(q.timeOn).append('Z');
            }
            if ((q.rstSent != null && q.rstSent.length() > 0) || (q.rstRcvd != null && q.rstRcvd.length() > 0)) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append(q.rstSent).append('/').append(q.rstRcvd);
            }
            if (q.freq != null && q.freq.trim().length() > 0) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append(q.freq.trim()).append("MHz");
            }
            tvSub.setText(sub.toString());

            StringBuilder extra = new StringBuilder();
            if (q.grid != null && q.grid.length() > 0) extra.append("Grid ").append(q.grid);
            if (q.name != null && q.name.trim().length() > 0) {
                if (extra.length() > 0) extra.append(" · ");
                extra.append(q.name.trim());
            }
            if (q.qth != null && q.qth.trim().length() > 0) {
                if (extra.length() > 0) extra.append(" · ");
                extra.append(q.qth.trim());
            }
            if (q.rig != null && q.rig.trim().length() > 0) {
                if (extra.length() > 0) extra.append(" · ");
                extra.append(q.rig.trim());
            }
            if (q.antenna != null && q.antenna.trim().length() > 0) {
                if (extra.length() > 0) extra.append(" · ");
                extra.append(q.antenna.trim());
            }
            if (q.power != null && q.power.trim().length() > 0) {
                if (extra.length() > 0) extra.append(" · ");
                extra.append(q.power.trim()).append("W");
            }
            if (q.comment != null && q.comment.trim().length() > 0) {
                if (extra.length() > 0) extra.append(" · ");
                extra.append(q.comment.trim());
            }
            tvExtra.setMaxLines(2);
            tvExtra.setText(extra.toString());
            tvExtra.setVisibility(extra.length() > 0 ? VISIBLE : GONE);

            tvBand.setText(q.band != null && q.band.length() > 0 ? q.band : "—");

            // 状态徽章：纸质回卡/来卡确认（绿） > LoTW 确认（绿） > 已寄去卡（琥珀） > 已建去卡（蓝）
            String badgeText = null;
            int fg = p.sub, bg = p.field;
            if (q.lotwRcvd) {
                badgeText = "✓ LoTW 确认";
                fg = p.ok; bg = p.okBg;
            } else if (q.outCardDone) {
                badgeText = "✓ 已收回卡";
                fg = p.ok; bg = p.okBg;
            } else if (q.inCardId > 0) {
                badgeText = "✓ 已收来卡";
                fg = p.ok; bg = p.okBg;
            } else if (q.outCardSent) {
                badgeText = "已寄去卡";
                fg = p.warn; bg = p.warnBg;
            } else if (q.outCardId > 0) {
                badgeText = "去卡待寄";
                fg = p.info; bg = p.infoBg;
            }
            if (badgeText != null) {
                tvBadge.setVisibility(VISIBLE);
                tvBadge.setText(badgeText);
                tvBadge.setTextColor(fg);
                GradientDrawable bgb = new GradientDrawable();
                bgb.setCornerRadius(dp(9));
                bgb.setColor(bg);
                tvBadge.setBackground(bgb);
            } else {
                tvBadge.setVisibility(GONE);
            }
            return outer;
        }
    }

    // ===================== 语音速记桥接（供 VoiceQsoController / MainActivity 调用） =====================

    @Override
    protected void onDetachedFromWindow() {
        if (voiceController != null) voiceController.release();
        super.onDetachedFromWindow();
    }

    /** 语音会话开始前：收起内嵌/系统键盘并清掉输入框焦点，避免键盘遮挡表单。 */
    void prepareForVoiceInput() {
        android.app.Activity act = getContext() instanceof android.app.Activity
                ? (android.app.Activity) getContext() : null;
        if (act != null) CallsignKeyboardController.hide(act);
        try {
            InputMethodManager imm = (InputMethodManager) getContext()
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && getWindowToken() != null) {
                imm.hideSoftInputFromWindow(getWindowToken(), 0);
            }
        } catch (Throwable ignored) { }
        if (etCall != null) etCall.clearFocus();
        if (etSearch != null) etSearch.clearFocus();
    }

    String voiceOwnCallsign() {
        String s = etMyCallsign != null && etMyCallsign.getText() != null
                ? etMyCallsign.getText().toString().trim().toUpperCase(Locale.US) : "";
        if (s.length() == 0) s = Defaults.stationCallsign(getContext());
        return s != null ? s.trim().toUpperCase(Locale.US) : "";
    }

    VoiceQsoParser.Hints voiceHints() {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = voiceOwnCallsign();
        h.defaultBand = curBand;
        h.defaultFreq = etFreq.getText() != null ? etFreq.getText().toString().trim() : "";
        h.defaultMode = curMode;
        h.defaultRstSent = etRstSent.getText() != null ? etRstSent.getText().toString().trim() : "59";
        h.defaultRstRcvd = etRstRcvd.getText() != null ? etRstRcvd.getText().toString().trim() : h.defaultRstSent;
        return h;
    }

    boolean hasCallDraftForVoice() {
        return etCall.getText() != null && etCall.getText().toString().trim().length() > 0;
    }

    void clearDraftFromVoice() {
        clearDraftForNext(true);
        etCall.clearFocus();
        prepareForVoiceInput();
    }

    void applyVoiceAltCall(String alt) {
        if (alt == null || alt.trim().length() == 0) return;
        etCall.setText(alt.trim().toUpperCase(Locale.US));
        etCall.setSelection(etCall.getText().length());
        flashVoiceField(etCall, true);
    }

    /**
     * 将解析结果填入表单：只更新非空字段、只闪蓝高亮真正发生变化的控件；
     * 频率反推波段保持联动；模式非快捷时走 extraModeChip；绝不覆盖用户未提及的已有值。
     * 返回本次实际改动的字段中文名列表用于状态卡摘要。
     */
    List<String> applyVoiceResult(VoiceQsoResult r) {
        List<String> changed = new ArrayList<String>();
        if (r == null || r.clearCommand) return changed;

        String newCall = r.call != null ? r.call.trim().toUpperCase(Locale.US) : "";
        if (newCall.length() > 0) {
            String old = etCall.getText() != null ? etCall.getText().toString().trim().toUpperCase(Locale.US) : "";
            etCall.setText(newCall);
            etCall.setSelection(etCall.getText().length());
            if (!newCall.equals(old)) {
                flashVoiceField(etCall, true);
                changed.add("呼号");
            }
        }

        // 波段与频率联动：先处理频率（含反推波段），再处理独立波段
        String newFreq = r.freq != null ? r.freq.trim() : "";
        String newBand = r.band != null ? BandPlan.normalizeBand(r.band) : "";
        if (newFreq.length() > 0) {
            String oldF = etFreq.getText() != null ? etFreq.getText().toString().trim() : "";
            syncingBandFreq = true;
            etFreq.setText(newFreq);
            etFreq.setSelection(etFreq.getText().length());
            syncingBandFreq = false;
            syncBandChipWithFrequency();
            if (!newFreq.equals(oldF)) {
                flashVoiceField(etFreq, true);
                changed.add("频率");
            }
            if (newBand.length() > 0 && BandPlan.isFreqInBand(newFreq, newBand)
                    && !newBand.equalsIgnoreCase(curBand)) {
                selectBand(newBand, false);
                flashBandChip();
                changed.add("波段");
            } else if (newBand.length() > 0 && !BandPlan.isFreqInBand(newFreq, newBand)) {
                // 频率不属于 AI 给的 band（如参考频率不一致）时以频率所在真实波段为准
                String bf = BandPlan.bandForFreq(newFreq);
                if (bf.length() > 0) curBand = bf;
                bandChip.setText(curBand + " ▾");
            }
        } else if (newBand.length() > 0) {
            String prevBand = curBand;
            selectBand(newBand, true);
            if (!prevBand.equalsIgnoreCase(newBand)) {
                flashBandChip();
                changed.add("波段");
            }
        }

        String newMode = r.mode != null ? r.mode.trim().toUpperCase(Locale.US) : "";
        if (newMode.length() > 0 && !newMode.equalsIgnoreCase(curMode)) {
            selectMode(newMode, false);
            View activeChip = modeChipForCurrent();
            if (activeChip != null) flashVoiceField(activeChip, false);
            changed.add("模式");
        }

        String rs = r.rstSent != null ? r.rstSent.trim() : "";
        String rr = r.rstRcvd != null ? r.rstRcvd.trim() : "";
        if (rs.length() > 0) {
            String old = etRstSent.getText().toString().trim();
            etRstSent.setText(rs);
            etRstSent.setSelection(rs.length());
            if (!rs.equals(old)) {
                changed.add("发出报告");
                flashVoiceField(etRstSent, true);
            }
        }
        if (rr.length() > 0) {
            String old = etRstRcvd.getText().toString().trim();
            etRstRcvd.setText(rr);
            etRstRcvd.setSelection(rr.length());
            if (!rr.equals(old)) {
                if (!changed.contains("接收报告")) changed.add("接收报告");
                flashVoiceField(etRstRcvd, true);
            }
        }

        String grid = r.grid != null ? r.grid.trim().toUpperCase(Locale.US) : "";
        if (grid.length() > 0) {
            String norm = GridLocator.normalize(grid);
            String toSet = norm != null ? norm : grid;
            String old = etGrid.getText().toString().trim().toUpperCase(Locale.US);
            etGrid.setText(toSet);
            etGrid.setSelection(etGrid.getText().length());
            if (!toSet.equals(old)) {
                flashVoiceField(etGrid, true);
                changed.add("网格");
            }
        }

        boolean qthFilled = false, commentFilled = false;
        if (r.qth != null && r.qth.trim().length() > 0) {
            String old = etQth.getText().toString().trim();
            etQth.setText(r.qth.trim());
            if (!old.equals(r.qth.trim())) {
                changed.add("QTH");
                flashVoiceField(etQth, true);
                qthFilled = true;
            }
        }
        if (r.comment != null && r.comment.trim().length() > 0) {
            String old = etComment.getText().toString().trim();
            etComment.setText(r.comment.trim());
            if (!old.equals(r.comment.trim())) {
                changed.add("备注");
                flashVoiceField(etComment, true);
                commentFilled = true;
            }
        }
        if (r.power != null && r.power.trim().length() > 0) {
            String pw = VoiceQsoParser.normalizePowerString(r.power);
            if (pw.length() > 0) {
                String old = etPower.getText().toString().trim();
                etPower.setText(pw);
                etPower.setSelection(pw.length());
                if (!pw.equals(old)) {
                    changed.add("功率");
                    flashVoiceField(etPower, true);
                }
            }
        }
        if (r.rig != null && r.rig.trim().length() > 0) {
            String rg = r.rig.trim();
            String old = etRig.getText().toString().trim();
            etRig.setText(rg);
            etRig.setSelection(rg.length());
            if (!rg.equals(old)) {
                changed.add("设备");
                flashVoiceField(etRig, true);
            }
        }
        if (r.antenna != null && r.antenna.trim().length() > 0) {
            String ant = r.antenna.trim();
            String old = etAntenna.getText().toString().trim();
            etAntenna.setText(ant);
            etAntenna.setSelection(ant.length());
            if (!ant.equals(old)) {
                changed.add("天线");
                flashVoiceField(etAntenna, true);
            }
        }
        if ((qthFilled || commentFilled) && !advExpanded && advToggleBtn != null) {
            advToggleBtn.setText("详细 •");
            advToggleBtn.setTextColor(p.accent);
        }
        return changed;
    }

    private View modeChipForCurrent() {
        for (int i = 0; i < QUICK_MODES.length; i++) {
            if (QUICK_MODES[i].equalsIgnoreCase(curMode)) return modeChips[i];
        }
        return extraModeChip;
    }

    private void flashBandChip() {
        flashVoiceField(bandChip, false);
    }

    /** 字段落位柔光蓝闪：圆角与尺寸与 fieldBg 完全一致，绝不缩放控件裁切文字；柔光蓝底+主色描边平滑呼吸后恢复。 */
    private void flashVoiceField(final View v, boolean isEditField) {
        if (v == null) return;
        final GradientDrawable glow = new GradientDrawable();
        glow.setCornerRadius(dp(isEditField ? 13 : 14));
        glow.setColor(p.dark ? 0x454A90FF : 0x402E7BF6);
        glow.setStroke(Math.max(2, Math.round(dp(1.5f))), p.accent);
        v.setBackground(glow);
        uiHandler.postDelayed(new Runnable() {
            public void run() {
                restoreFlashView(v, isEditField);
            }
        }, 560);
    }

    private void restoreFlashView(View v, boolean isEditField) {
        if (isEditField) {
            v.setBackground(fieldBg());
        } else if (v == bandChip) {
            bandChip.setText(curBand + " ▾");
            selectBand(curBand, false);
        } else {
            selectMode(curMode, false);
        }
    }

    void cancelVoiceForHostPause() {
        if (voiceController != null) voiceController.cancelForHostPauseOrPageLeave();
    }

    boolean handleVoiceVolumeKey(boolean down, int keyCode, int repeatCount) {
        return voiceController != null
                && voiceController.handleVolumeKeyEvent(down, keyCode, repeatCount);
    }

    boolean isVoicePttActive() {
        return voiceController != null && voiceController.isPttSessionActive();
    }

    void handleVoiceWindowFocusLost() {
        if (voiceController != null) voiceController.handleWindowFocusLost();
    }

    void handleVoicePermissionResult(boolean granted) {
        if (voiceController != null) voiceController.onPermissionResult(granted);
    }

    void destroyVoice() {
        if (voiceController != null) voiceController.release();
    }

    /** 从语音识别历史记录回填参数到表单，并重现状态卡（不自动保存、不重复记历史）。 */
    void applyVoiceResultFromHistory(VoiceQsoResult r) {
        if (r == null) return;
        applyVoiceResult(r);
        if (voiceController != null) voiceController.replayFromHistory(r);
    }

    VoiceQsoController voiceControllerForTest() {
        return voiceController;
    }

    // ===================== 样式辅助 =====================

    private GradientDrawable itemCardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(17));
        g.setColor(p.dark ? 0xC7181D28 : 0xE8FFFFFF);
        g.setStroke(Math.max(1, dp(0.8f)), p.dark ? 0x26FFFFFF : 0xB8DCE5F5);
        return g;
    }

    private GradientDrawable chipBg(boolean selected, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radiusPx);
        if (selected) {
            g.setColor(p.accent);
        } else {
            g.setColor(p.field);
            g.setStroke(Math.max(1, Math.round(dp(0.6f))), p.fieldStroke);
        }
        return g;
    }

    private void styleToggleChip(TextView chip, boolean on) {
        chip.setTextColor(on ? Color.WHITE : (chip.getTag() instanceof Boolean && ((Boolean) chip.getTag()).booleanValue() ? p.accent : p.sub));
        chip.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
        chip.setBackground(chipBg(on, dp(14)));
    }

    private TextView smallPill(String label, boolean accentText) {
        TextView t = text(label, 12.5f, accentText ? p.accent : p.text, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), 0, dp(8), 0);
        t.setSingleLine(true);
        t.setMinWidth(0);
        GradientDrawable bg = chipBg(false, dp(14));
        t.setBackground(bg);
        t.setTag(Boolean.valueOf(accentText));
        if (accentText) t.setTextColor(p.accent);
        Motion.pressFeedback(t, 0.94f);
        return t;
    }

    private EditText makeField(String hint, boolean center, boolean caps) {
        Context ctx = getContext();
        EditText e = new EditText(ctx);
        e.setHint(hint);
        e.setHintTextColor(p.sub);
        e.setTextColor(p.text);
        e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13.5f);
        e.setSingleLine(true);
        e.setPadding(dp(11), 0, dp(11), 0);
        if (center) e.setGravity(Gravity.CENTER);
        else e.setGravity(Gravity.CENTER_VERTICAL);
        if (caps) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        }
        e.setBackground(fieldBg());
        return e;
    }

    private EditText makeDialogField(String hint, String value) {
        EditText e = makeField(hint, false, false);
        e.setText(value == null ? "" : value);
        e.setPadding(dp(12), 0, dp(12), 0);
        return e;
    }

    private GradientDrawable fieldBg() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(13));
        g.setColor(p.field);
        g.setStroke(Math.max(1, Math.round(dp(0.8f))), p.fieldStroke);
        return g;
    }

    private TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    private void toast(String s) {
        Toast.makeText(getContext(), s, Toast.LENGTH_SHORT).show();
    }

    private int dp(float v) {
        return Motion.dp(getContext(), v);
    }
}
