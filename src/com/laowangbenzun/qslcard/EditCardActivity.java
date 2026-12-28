package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.DatePicker;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EditCardActivity extends BasePage {

    public static final String EXTRA_ID = "id";
    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_DRAFT_QSO_ID = "draft_qso_id";
    public static final String EXTRA_DRAFT_CALLSIGN = "draft_callsign";
    public static final String EXTRA_DRAFT_BAND = "draft_band";
    public static final String EXTRA_DRAFT_MODE = "draft_mode";
    public static final String EXTRA_DRAFT_SUBMODE = "draft_submode";
    public static final String EXTRA_DRAFT_FREQ = "draft_freq";
    public static final String EXTRA_DRAFT_DATE = "draft_date";
    public static final String EXTRA_DRAFT_TIME_ON = "draft_time_on";
    public static final String EXTRA_DRAFT_RST_SENT = "draft_rst_sent";
    public static final String EXTRA_DRAFT_RST_RCVD = "draft_rst_rcvd";
    public static final String EXTRA_DRAFT_GRID = "draft_grid";
    public static final String EXTRA_DRAFT_QTH = "draft_qth";
    public static final String EXTRA_DRAFT_POWER = "draft_power";
    public static final String EXTRA_DRAFT_RIG = "draft_rig";
    public static final String EXTRA_DRAFT_ANTENNA = "draft_antenna";
    public static final String EXTRA_DRAFT_MY_CALLSIGN = "draft_my_callsign";
    public static final String EXTRA_DRAFT_MY_GRID = "draft_my_grid";
    public static final String EXTRA_DRAFT_NOTES = "draft_notes";
    public static final String[] CATEGORIES = {"OUR QSL", "YOUR QSL", "SWL REPORT", "EYEBALL QSO"};

    private static final String[] CONTACT_TYPES = {"电话", "微信", "QQ", "邮箱", "其他"};
    private static final int REQ_FRONT = 11;
    private static final int REQ_BACK = 12;
    private static final int REQ_CAM_FRONT = 21;
    private static final int REQ_CAM_BACK = 22;

    private Palette p;
    private QslDb db;
    private ThumbLoader thumbs;

    private long cardId;
    private QslCard card = new QslCard();
    private boolean editing;

    private EditText etCallsign, etBand, etFreq, etNotes;
    private TextView etContactType;
    private EditText etContact;
    private TextView etDate, etTimeOn, etMode, etCategory;
    private EditText etRstSent, etRstRcvd, etGrid, etQth, etMyCallsign, etMyGrid, etSubmode, etPower, etRig, etAntenna;
    private final java.util.List<QsoItem> extraQsos = new java.util.ArrayList<QsoItem>();
    private LinearLayout extraQsoListView;
    private View photoCard;
    private LinearLayout statusRow;
    private TextView statusValue;
    private int statusState;
    private String origFrontPath;
    private String origBackPath;
    private final java.util.List<String> sessionImports = java.util.Collections.synchronizedList(new java.util.ArrayList<String>());
    private int pendingImports = 0; // 仅主线程读写：后台照片导入在途计数
    private boolean pendingSaveAfterImport = false;
    private volatile boolean destroyed;
    private volatile boolean changingConfigs;
    private Slot front, back;
    private TextView tabIn, tabOut;
    private FrameLayout typeSegFrame;
    private LinearLayout typeTabsRow;
    private View typeThumb;
    private boolean typeThumbPlaced;
    private Uri pendingCameraUri;
    private AuroraBackdrop aurora;
    private LinearLayout formRoot;
    private long draftQsoId;
    private long matchedQsoId;
    private boolean hasDraftPrefill;
    private LinearLayout logMatchBar;
    private TextView logMatchText;
    private TextView logMatchBtn;
    private java.util.List<QsoRecord> pendingMatchCandidates = new ArrayList<QsoRecord>();
    private final android.os.Handler logMatchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable logMatchRunnable = new Runnable() {
        public void run() {
            checkLogbookMatch();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        db = QslDb.get(this);
        thumbs = new ThumbLoader(this);

        Ui.applySystemBars(this, p);

        cardId = getIntent().getLongExtra(EXTRA_ID, 0);
        if (cardId > 0) {
            QslCard c = db.get(cardId);
            if (c != null) {
                card = c;
                editing = true;
                origFrontPath = c.frontPath;
                origBackPath = c.backPath;
            } else {
                cardId = 0;
            }
        }
        if (!editing) {
            card.type = getIntent().getIntExtra(EXTRA_TYPE, 0);
            if (card.type == 1) card.sent = true;
            card.band = Defaults.band(this);
            card.mode = Defaults.mode(this);
            card.freq = Defaults.freq(this);
            card.myCallsign = Defaults.stationCallsign(this);
            card.myGrid = Defaults.myGrid(this);
            applyDraftExtrasIfAny(getIntent());
        }

        if (editing) {
            extraQsos.addAll(db.getExtraQsos(cardId));
        }
        buildUi();
        if (editing || hasDraftPrefill) fill();
        if (savedInstanceState != null) restoreDraftState(savedInstanceState);
        setupLogMatchWatcher();
        bindEntranceMotion();
    }

    private void bindEntranceMotion() {
        if (formRoot != null) {
            for (int i = 0; i < formRoot.getChildCount(); i++) {
                Motion.staggerIn(formRoot.getChildAt(i), i, 15);
            }
        }
    }

    private void buildUi() {
        FrameLayout rootFrame = new FrameLayout(this);
        aurora = new AuroraBackdrop(this, p);
        rootFrame.addView(aurora, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        rootFrame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(10), dp(16), dp(8));

        FrameLayout backWrap = Ui.backButton(this, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(backWrap, new LinearLayout.LayoutParams(dp(44), dp(44)));

        TextView title = text(editing ? "编辑卡片" : "新卡片", 20, p.text);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        header.addView(title, tlp);

        TextView saveBtn = Ui.primaryButton(this, p, "保存");
        saveBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                save();
            }
        });
        header.addView(saveBtn, new LinearLayout.LayoutParams(-2, dp(40)));
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        sv.setClipToPadding(false);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout form = new LinearLayout(this);
        formRoot = form;
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(4), dp(16), dp(40));
        sv.addView(form, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // ── 卡片 1：类型与照片 ──
        LinearLayout cardType = Ui.glassCard(this, p, 24, true);
        cardType.setPadding(dp(16), dp(16), dp(16), dp(16));
        form.addView(cardType, cardLp(0));

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(null);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabIn = typeTab("来卡");
        tabOut = typeTab("去卡");
        tabs.addView(tabIn, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        t2.leftMargin = dp(4);
        tabs.addView(tabOut, t2);
        typeTabsRow = tabs;
        typeSegFrame = new FrameLayout(this);
        typeSegFrame.setBackground(GlassDrawable.tonal(this, p.field, dp(22)));
        typeThumb = new View(this);
        typeThumb.setClickable(false);
        typeThumb.setFocusable(false);
        GlassDrawable thumbGlass = GlassDrawable.solidCard(this, p, 18);
        thumbGlass.setBorder(p.dark ? 0x2EFFFFFF : 0x2A1B66DE, Math.max(1, dp(0.8f)));
        typeThumb.setBackground(thumbGlass);
        typeSegFrame.addView(typeThumb, new FrameLayout.LayoutParams(dp(40), dp(36)));
        typeSegFrame.addView(tabs, new FrameLayout.LayoutParams(-1, -2));
        cardType.addView(typeSegFrame, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout photoLabelRow = new LinearLayout(this);
        photoLabelRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView pLabel = text("卡片照片", 12.5f, p.sub);
        pLabel.setPadding(dp(2), dp(14), 0, dp(8));
        photoLabelRow.addView(pLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView pHint = text("点击槽位拍照或从相册导入", 11.5f, p.sub);
        pHint.setPadding(0, dp(14), dp(2), dp(8));
        photoLabelRow.addView(pHint);

        LinearLayout photos = new LinearLayout(this);
        photoCard = photos;
        photos.setOrientation(LinearLayout.HORIZONTAL);
        front = newSlot(REQ_FRONT, "正面");
        back = newSlot(REQ_BACK, "背面");
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, dp(136), 1f);
        photos.addView(front.root, flp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(136), 1f);
        blp.leftMargin = dp(10);
        photos.addView(back.root, blp);

        // 将照片标签与照片行包在一个可随来卡/去卡切换显隐的容器里
        LinearLayout photoGroup = new LinearLayout(this);
        photoGroup.setOrientation(LinearLayout.VERTICAL);
        photoGroup.addView(photoLabelRow);
        photoGroup.addView(photos, new LinearLayout.LayoutParams(-1, -2));
        photoCard = photoGroup;
        cardType.addView(photoGroup, new LinearLayout.LayoutParams(-1, -2));

        // ── 卡片 2：核心通联信息 ──
        LinearLayout cardCore = Ui.glassCard(this, p, 24, true);
        cardCore.setPadding(dp(16), dp(16), dp(16), dp(16));
        form.addView(cardCore, cardLp(14));

        etCallsign = field("例如 BA1ABC", false);
        CallsignKeyboardController.bind(this, etCallsign, "完成", null);
        etCallsign.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        android.text.InputFilter[] oldFilters = etCallsign.getFilters();
        android.text.InputFilter[] newFilters = new android.text.InputFilter[oldFilters.length + 1];
        System.arraycopy(oldFilters, 0, newFilters, 0, oldFilters.length);
        newFilters[oldFilters.length] = new android.text.InputFilter.AllCaps();
        etCallsign.setFilters(newFilters);
        addField(cardCore, "对方呼号", etCallsign);
        buildLogMatchBar(cardCore);

        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setPadding(0, dp(12), 0, 0);
        LinearLayout colDate = new LinearLayout(this);
        colDate.setOrientation(LinearLayout.VERTICAL);
        etDate = pickerField();
        etDate.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickDate();
            }
        });
        addField(colDate, "通联日期（UTC）", etDate);
        LinearLayout.LayoutParams cdlp = new LinearLayout.LayoutParams(0, -2, 1f);
        dateRow.addView(colDate, cdlp);

        LinearLayout colTime = new LinearLayout(this);
        colTime.setOrientation(LinearLayout.VERTICAL);
        etTimeOn = pickerField();
        etTimeOn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickTimeOn();
            }
        });
        addField(colTime, "通联时间（UTC）", etTimeOn);
        LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(0, -2, 1f);
        ctlp.leftMargin = dp(10);
        dateRow.addView(colTime, ctlp);
        cardCore.addView(dateRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout two = new LinearLayout(this);
        two.setOrientation(LinearLayout.HORIZONTAL);
        two.setPadding(0, dp(12), 0, 0);
        LinearLayout colBand = new LinearLayout(this);
        colBand.setOrientation(LinearLayout.VERTICAL);
        etBand = field("20m", false);
        addField(colBand, "波段", etBand);
        two.addView(colBand, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout colMode = new LinearLayout(this);
        colMode.setOrientation(LinearLayout.VERTICAL);
        etMode = pickerField();
        etMode.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickMode();
            }
        });
        addField(colMode, "模式", etMode);
        LinearLayout.LayoutParams cmlp = new LinearLayout.LayoutParams(0, -2, 1f);
        cmlp.leftMargin = dp(10);
        two.addView(colMode, cmlp);
        cardCore.addView(two, new LinearLayout.LayoutParams(-1, -2));

        etFreq = field("14.270", false);
        etFreq.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        addField(cardCore, "频率（MHz，自动识别波段）", etFreq);
        bindFieldFocus(etFreq, new Runnable() {
            public void run() {
                syncBandFromFreq();
            }
        });
        bindFieldFocus(etBand, new Runnable() {
            public void run() {
                String b = etBand.getText().toString().trim();
                String f = etFreq.getText().toString().trim();
                String ref = BandPlan.referenceFreqForBand(b);
                if (!ref.isEmpty() && !f.isEmpty() && !BandPlan.isFreqInBand(f, b)) {
                    etFreq.setText(ref);
                }
            }
        });

        // ── 卡片 3：通联参数（选填） ──
        LinearLayout cardQso = Ui.glassCard(this, p, 24, true);
        cardQso.setPadding(dp(16), dp(16), dp(16), dp(16));
        form.addView(cardQso, cardLp(14));

        TextView qsoSec = text("通联参数（选填）", 13, p.sub);
        qsoSec.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        qsoSec.setPadding(0, 0, 0, dp(2));
        cardQso.addView(qsoSec);

        LinearLayout rstRow = new LinearLayout(this);
        rstRow.setOrientation(LinearLayout.HORIZONTAL);
        rstRow.setPadding(0, dp(12), 0, 0);
        LinearLayout colRs = new LinearLayout(this);
        colRs.setOrientation(LinearLayout.VERTICAL);
        etRstSent = field("59 / 599", false);
        addField(colRs, "发出报告 RST", etRstSent);
        rstRow.addView(colRs, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout colRr = new LinearLayout(this);
        colRr.setOrientation(LinearLayout.VERTICAL);
        etRstRcvd = field("59 / -12", false);
        addField(colRr, "收到报告 RST", etRstRcvd);
        LinearLayout.LayoutParams rrlp = new LinearLayout.LayoutParams(0, -2, 1f);
        rrlp.leftMargin = dp(10);
        rstRow.addView(colRr, rrlp);
        cardQso.addView(rstRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout gridRow = new LinearLayout(this);
        gridRow.setOrientation(LinearLayout.HORIZONTAL);
        gridRow.setPadding(0, dp(12), 0, 0);
        LinearLayout colGrid = new LinearLayout(this);
        colGrid.setOrientation(LinearLayout.VERTICAL);
        etGrid = field("如 OL23AB", false);
        etGrid.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addField(colGrid, "对方网格", etGrid);
        gridRow.addView(colGrid, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout colQth = new LinearLayout(this);
        colQth.setOrientation(LinearLayout.VERTICAL);
        etQth = field("城市 / 省份", false);
        addField(colQth, "对方地点 QTH", etQth);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, -2, 1f);
        qlp.leftMargin = dp(10);
        gridRow.addView(colQth, qlp);
        cardQso.addView(gridRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout myRow = new LinearLayout(this);
        myRow.setOrientation(LinearLayout.HORIZONTAL);
        myRow.setPadding(0, dp(12), 0, 0);
        LinearLayout colMc = new LinearLayout(this);
        colMc.setOrientation(LinearLayout.VERTICAL);
        etMyCallsign = field("如 BH6TJU /P", false);
        etMyCallsign.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addField(colMc, "本方呼号", etMyCallsign);
        myRow.addView(colMc, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout colMg = new LinearLayout(this);
        colMg.setOrientation(LinearLayout.VERTICAL);
        etMyGrid = field("如 PM04AB", false);
        etMyGrid.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addField(colMg, "本方网格", etMyGrid);
        LinearLayout.LayoutParams mglp = new LinearLayout.LayoutParams(0, -2, 1f);
        mglp.leftMargin = dp(10);
        myRow.addView(colMg, mglp);
        cardQso.addView(myRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setPadding(0, dp(12), 0, 0);
        LinearLayout colSub = new LinearLayout(this);
        colSub.setOrientation(LinearLayout.VERTICAL);
        etSubmode = field("如 USB / LSB", false);
        etSubmode.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addField(colSub, "子模式", etSubmode);
        subRow.addView(colSub, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout colPwr = new LinearLayout(this);
        colPwr.setOrientation(LinearLayout.VERTICAL);
        etPower = field("如 50", false);
        etPower.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        addField(colPwr, "发射功率（W）", etPower);
        LinearLayout.LayoutParams plp2 = new LinearLayout.LayoutParams(0, -2, 1f);
        plp2.leftMargin = dp(10);
        subRow.addView(colPwr, plp2);
        cardQso.addView(subRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout gearRow = new LinearLayout(this);
        gearRow.setOrientation(LinearLayout.HORIZONTAL);
        gearRow.setPadding(0, dp(10), 0, 0);
        LinearLayout colRig = new LinearLayout(this);
        colRig.setOrientation(LinearLayout.VERTICAL);
        etRig = field("如 泉盛 UV-K6", false);
        addField(colRig, "设备名称", etRig);
        gearRow.addView(colRig, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout colAnt = new LinearLayout(this);
        colAnt.setOrientation(LinearLayout.VERTICAL);
        etAntenna = field("如 八木 / 钻石 SG-7900", false);
        addField(colAnt, "天线名称", etAntenna);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, -2, 1f);
        alp.leftMargin = dp(10);
        gearRow.addView(colAnt, alp);
        cardQso.addView(gearRow, new LinearLayout.LayoutParams(-1, -2));

        // ── 卡片 4：多 QSO 合卡明细 ──
        LinearLayout cardMulti = Ui.glassCard(this, p, 24, true);
        cardMulti.setPadding(dp(16), dp(16), dp(16), dp(16));
        form.addView(cardMulti, cardLp(14));

        TextView multiTitle = text("其它确认的通联（多 QSO 合卡）", 13, p.text);
        multiTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        multiTitle.setPadding(dp(2), 0, dp(2), dp(6));
        cardMulti.addView(multiTitle);
        TextView multiHint = text("上方为第 1 条通联；若本卡还确认其它日期或波段的通联，可在此添加（共用照片与回卡状态）。",
                12, p.sub);
        multiHint.setLineSpacing(dp(3), 1f);
        multiHint.setPadding(dp(2), 0, dp(2), dp(6));
        cardMulti.addView(multiHint);
        extraQsoListView = new LinearLayout(this);
        extraQsoListView.setOrientation(LinearLayout.VERTICAL);
        cardMulti.addView(extraQsoListView, new LinearLayout.LayoutParams(-1, -2));
        renderExtraQsoList();

        TextView addExtraBtn = text("＋ 添加一条通联明细", 14, p.accent);
        addExtraBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        addExtraBtn.setGravity(Gravity.CENTER);
        addExtraBtn.setPadding(dp(12), dp(11), dp(12), dp(11));
        GlassDrawable addBg = GlassDrawable.tonal(this, p.accentSoft, dp(16)).asGlass();
        addBg.setBorder(0x262E7BF6, Math.max(1, dp(0.8f)));
        addExtraBtn.setBackground(addBg);
        Motion.pressFeedback(addExtraBtn, 0.98f);
        addExtraBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showExtraQsoDialog(-1);
            }
        });
        LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(-1, -2);
        ablp.setMargins(dp(2), dp(8), dp(2), dp(2));
        cardMulti.addView(addExtraBtn, ablp);

        // ── 卡片 5：归类、状态与备注 ──
        LinearLayout cardMisc = Ui.glassCard(this, p, 24, true);
        cardMisc.setPadding(dp(16), dp(16), dp(16), dp(16));
        form.addView(cardMisc, cardLp(14));

        etCategory = pickerField();
        etCategory.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickCategory();
            }
        });
        addField(cardMisc, "卡片类别", etCategory);

        etContactType = pickerField();
        etContactType.setHint("点击选择类型");
        etContactType.setHintTextColor(p.sub);
        etContactType.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickContactType();
            }
        });
        addField(cardMisc, "联系方式类型", etContactType);

        etContact = field("微信 / QQ / 电话 / 邮箱…", false);
        addField(cardMisc, "联系方式", etContact);

        statusState = card.done ? 2 : (card.sent ? 1 : 0);
        statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(dp(14), dp(12), dp(14), dp(12));
        statusRow.setMinimumHeight(dp(46));
        statusRow.setBackground(GlassDrawable.tonal(this, p.field, dp(16)));
        statusRow.setClickable(true);
        statusRow.addView(text("回卡状态", 14.5f, p.text),
                new LinearLayout.LayoutParams(0, -2, 1f));
        statusValue = text("", 14.5f, p.accent);
        statusRow.addView(statusValue);
        android.widget.ImageView stArrow = Ui.chevron(this, p);
        LinearLayout.LayoutParams arlp = new LinearLayout.LayoutParams(dp(20), dp(20));
        arlp.leftMargin = dp(4);
        statusRow.addView(stArrow, arlp);
        Motion.pressFeedback(statusRow, 0.98f);
        statusRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickStatus();
            }
        });
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
        stlp.topMargin = dp(14);
        cardMisc.addView(statusRow, stlp);
        showStatus();
        refreshTabs();

        etNotes = field("备注：卡片样式、回卡情况…", true);
        addField(cardMisc, "备注", etNotes);

        if (!editing) {
            if (card.date == 0) card.date = System.currentTimeMillis();
            etBand.setText(card.band);
            etFreq.setText(card.freq);
            if (card.myCallsign != null && !card.myCallsign.isEmpty()) etMyCallsign.setText(card.myCallsign);
            if (card.myGrid != null && !card.myGrid.isEmpty()) etMyGrid.setText(card.myGrid);
        }
        showDate();
        showTimeOn();
        showMode();
        showCategory();

        setContentView(rootFrame);
    }

    private LinearLayout.LayoutParams cardLp(int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topMarginDp);
        return lp;
    }

    private void addField(LinearLayout parent, String label, View field) {
        TextView l = text(label, 12.5f, p.sub);
        int topPad = parent.getChildCount() == 0 ? 0 : dp(13);
        l.setPadding(dp(2), topPad, 0, dp(6));
        parent.addView(l);
        parent.addView(field, new LinearLayout.LayoutParams(-1, -2));
    }

    private TextView pickerField() {
        TextView t = text("", 14.5f, p.text);
        t.setBackground(fieldDrawable(false));
        t.setPadding(dp(14), dp(12), dp(12), dp(12));
        t.setMinHeight(dp(46));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setClickable(true);
        IconDrawable ar = new IconDrawable(IconDrawable.CHEVRON_RIGHT, p.sub);
        ar.setBounds(0, 0, dp(16), dp(16));
        t.setCompoundDrawables(null, null, ar, null);
        t.setCompoundDrawablePadding(dp(6));
        Motion.pressFeedback(t, 0.985f);
        return t;
    }

    private GlassDrawable fieldDrawable(boolean focused) {
        GlassDrawable g = GlassDrawable.tonal(this,
                focused ? p.solidTop : p.field, dp(16));
        g.setBorder(focused ? p.fieldFocusStroke : p.fieldStroke,
                Math.max(1, focused ? dp(1.5f) : dp(1)));
        return g;
    }

    private void bindFieldFocus(final View v, final Runnable onBlur) {
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View view, boolean hasFocus) {
                view.setBackground(fieldDrawable(hasFocus));
                if (hasFocus) {
                    if (view instanceof EditText) ((EditText) view).setTextColor(p.text);
                }
                if (!hasFocus && onBlur != null) onBlur.run();
            }
        });
    }

    private android.widget.FrameLayout padCustomScroll(View v) {
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        int p = dp(16);
        wrap.setPadding(p, dp(4), p, 0);
        wrap.addView(v, new android.widget.FrameLayout.LayoutParams(-1, -2));
        return wrap;
    }

    private LinearLayout paddedDialogInput(EditText input) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(22), dp(4), dp(22), dp(4));
        input.setBackground(fieldDrawable(false));
        input.setPadding(dp(14), dp(11), dp(14), dp(11));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        wrap.addView(input, new LinearLayout.LayoutParams(-1, -2));
        return wrap;
    }

    private void pickDate() {
        Calendar cal = Calendar.getInstance();
        if (card.date > 0) cal.setTimeInMillis(card.date);
        DatePickerDialog dpd = new DatePickerDialog(this, new DatePickerDialog.OnDateSetListener() {
            public void onDateSet(DatePicker view, int year, int month, int day) {
                Calendar c = Calendar.getInstance();
                c.set(year, month, day, 0, 0, 0);
                card.date = c.getTimeInMillis();
                showDate();
            }
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
        dpd.show();
        if (dpd.getWindow() != null) {
            GlassDrawable bg = GlassDrawable.solidCard(this, p, 28);
            dpd.getWindow().setBackgroundDrawable(bg);
            dpd.getWindow().setWindowAnimations(R.style.QslDialogWindowAnim);
        }
    }

    private void pickMode() {
        int sel = -1;
        String[] items = modeItems();
        for (int i = 0; i < Modes.LIST.length; i++) {
            if (Modes.LIST[i].equalsIgnoreCase(card.mode)) {
                sel = i;
                break;
            }
        }
        Ui.dialog(this)
                .setTitle("模式")
                .setSingleChoiceItems(items, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        if (which == items.length - 1) {
                            customMode();
                        } else {
                            card.mode = items[which];
                            showMode();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String[] modeItems() {
        String[] items = new String[Modes.LIST.length + 1];
        System.arraycopy(Modes.LIST, 0, items, 0, Modes.LIST.length);
        items[Modes.LIST.length] = "自定义…";
        return items;
    }

    private void customMode() {
        final EditText input = field("输入模式，如 JS8 / MFSK", false);
        input.setText(card.mode);
        Ui.dialog(this)
                .setTitle("自定义模式")
                .setView(paddedDialogInput(input))
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        card.mode = input.getText().toString().trim().toUpperCase(Locale.US);
                        showMode();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showDate() {
        if (card.date > 0) {
            etDate.setTextColor(p.text);
            etDate.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(card.date)));
        } else {
            etDate.setTextColor(p.sub);
            etDate.setText("选择日期");
        }
    }

    private void showTimeOn() {
        if (etTimeOn == null) return;
        if (card.timeOn != null && !card.timeOn.isEmpty()) {
            etTimeOn.setTextColor(p.text);
            etTimeOn.setText(card.timeOn + " UTC");
        } else {
            etTimeOn.setTextColor(p.sub);
            etTimeOn.setText("未填（选填）");
        }
    }

    private void pickTimeOn() {
        if (card.date <= 0) {
            card.date = System.currentTimeMillis();
            showDate();
        }
        final android.widget.TimePicker tp = new android.widget.TimePicker(this);
        tp.setIs24HourView(Boolean.TRUE);
        String norm = QsoTime.normalize(card.timeOn);
        if (norm == null || norm.isEmpty()) norm = QsoTime.nowUtcHhmm();
        tp.setCurrentHour(Integer.valueOf(Integer.parseInt(norm.substring(0, 2))));
        tp.setCurrentMinute(Integer.valueOf(Integer.parseInt(norm.substring(3, 5))));

        final TextView tip = text("", 13, p.sub);
        tip.setPadding(dp(24), dp(2), dp(24), 0);
        tip.setLineSpacing(dp(3), 1f);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(tp, new LinearLayout.LayoutParams(-1, -2));
        box.addView(tip, new LinearLayout.LayoutParams(-1, -2));

        final AlertDialog dlg = Ui.dialog(this)
                .setTitle("通联时间（UTC，24 小时制）")
                .setView(box)
                .setPositiveButton("确定", null)
                .setNeutralButton("清除时间", null)
                .setNegativeButton("取消", null)
                .create();
        tp.setOnTimeChangedListener(new android.widget.TimePicker.OnTimeChangedListener() {
            public void onTimeChanged(android.widget.TimePicker view, int hourOfDay, int minute) {
                String s = String.format(Locale.US, "%02d:%02d", hourOfDay, minute);
                tip.setText("本地对照：" + QsoTime.localHint(card.date, s) + "\n（国内 UTC+8，注意日期可能跨一天）");
            }
        });
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                String s0 = String.format(Locale.US, "%02d:%02d", tp.getCurrentHour(), tp.getCurrentMinute());
                tip.setText("本地对照：" + QsoTime.localHint(card.date, s0) + "\n（国内 UTC+8，注意日期可能跨一天）");
                dlg.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        card.timeOn = String.format(Locale.US, "%02d:%02d",
                                tp.getCurrentHour(), tp.getCurrentMinute());
                        showTimeOn();
                        dlg.dismiss();
                    }
                });
                dlg.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        card.timeOn = "";
                        showTimeOn();
                        dlg.dismiss();
                    }
                });
            }
        });
        dlg.show();
    }

    /** 根据已输入频率自动修正波段（仅在能识别出波段且与当前不同的情况下调整）。 */
    private void syncBandFromFreq() {
        String b = BandPlan.bandForFreq(etFreq.getText().toString());
        if (!b.isEmpty() && !b.equalsIgnoreCase(etBand.getText().toString().trim())) {
            etBand.setText(b);
        }
    }

    private void showMode() {
        if (card.mode != null && !card.mode.isEmpty()) {
            etMode.setTextColor(p.text);
            etMode.setText(card.mode);
        } else {
            etMode.setTextColor(p.sub);
            etMode.setText("选择模式");
        }
    }

    private void showStatus() {
        if (statusValue == null) return;
        if (statusState == 2) {
            statusValue.setText("已回卡");
            statusValue.setTextColor(p.ok);
        } else if (statusState == 1) {
            statusValue.setText("待回卡");
            statusValue.setTextColor(p.warn);
        } else {
            statusValue.setText("待寄出");
            statusValue.setTextColor(p.accent);
        }
    }

    private void pickStatus() {
        final String[] items = {"待寄出（还没寄出）", "待回卡（已寄出，等对方回卡）", "已回卡（已收到对方的卡）"};
        Ui.dialog(this)
                .setTitle("状态")
                .setSingleChoiceItems(items, statusState, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        statusState = w;
                        showStatus();
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickCategory() {
        int sel = -1;
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (CATEGORIES[i].equalsIgnoreCase(card.category)) {
                sel = i;
                break;
            }
        }
        String[] items = new String[CATEGORIES.length + 2];
        System.arraycopy(CATEGORIES, 0, items, 0, CATEGORIES.length);
        items[CATEGORIES.length] = "自定义…";
        items[CATEGORIES.length + 1] = "不标注";
        final String[] shown = new String[items.length];
        shown[0] = "OUR QSL";
        shown[1] = "YOUR QSL";
        shown[2] = "SWL REPORT（收听报告）";
        shown[3] = "EYEBALL QSO（见面交换）";
        shown[4] = "自定义…";
        shown[5] = "不标注";
        Ui.dialog(this)
                .setTitle("卡片类别")
                .setSingleChoiceItems(shown, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        if (which == shown.length - 1) {
                            card.category = "";
                            showCategory();
                        } else if (which == shown.length - 2) {
                            customCategory();
                        } else {
                            card.category = CATEGORIES[which];
                            showCategory();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void customCategory() {
        final EditText input = field("输入卡片类别", false);
        input.setText(card.category);
        Ui.dialog(this)
                .setTitle("自定义类别")
                .setView(paddedDialogInput(input))
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        card.category = input.getText().toString().trim().toUpperCase(Locale.US);
                        showCategory();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickContactType() {
        int sel = -1;
        for (int i = 0; i < CONTACT_TYPES.length; i++) {
            if (CONTACT_TYPES[i].equals(card.contactType)) sel = i;
        }
        Ui.dialog(this)
                .setTitle("联系方式类型")
                .setSingleChoiceItems(CONTACT_TYPES, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        card.contactType = CONTACT_TYPES[which];
                        showContactType();
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showContactType() {
        if (card.contactType != null && !card.contactType.isEmpty()) {
            etContactType.setTextColor(p.text);
            etContactType.setText(card.contactType);
        } else {
            etContactType.setTextColor(p.sub);
            etContactType.setText("选择类型");
        }
    }

    private void showCategory() {
        if (card.category != null && !card.category.isEmpty()) {
            etCategory.setTextColor(p.text);
            etCategory.setText(card.category);
        } else {
            etCategory.setTextColor(p.sub);
            etCategory.setText("选择类别");
        }
    }

    private EditText field(String hint, boolean multiline) {
        EditText e = new EditText(this);
        e.setId(View.generateViewId());
        e.setHint(hint);
        e.setTextColor(p.text);
        e.setHintTextColor(p.sub);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        e.setBackground(fieldDrawable(false));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setMinHeight(dp(46));
        bindFieldFocus(e, null);
        if (multiline) {
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else {
            e.setSingleLine(true);
            e.setGravity(Gravity.CENTER_VERTICAL);
        }
        return e;
    }

    private TextView typeTab(final String label) {
        final TextView t = text(label, 14.5f, p.sub);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        Motion.pressFeedback(t, 0.96f);
        return t;
    }

    private void refreshTabs() {
        if (card.type != 0 && logMatchBar != null) logMatchBar.setVisibility(View.GONE);
        if (statusRow != null) statusRow.setVisibility(card.type == 1 ? View.VISIBLE : View.GONE);
        if (photoCard != null) photoCard.setVisibility(card.type == 1 ? View.GONE : View.VISIBLE);
        styleTab(tabIn, card.type == 0);
        styleTab(tabOut, card.type == 1);
        if (typeThumb != null && typeSegFrame != null && typeTabsRow != null) {
            Motion.moveGlassSegmentThumb(typeSegFrame, typeTabsRow, typeThumb,
                    card.type == 0 ? tabIn : tabOut, typeThumbPlaced);
            typeThumbPlaced = true;
        }
        tabIn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (card.type != 0) {
                    card.type = 0;
                    refreshTabs();
                    Motion.pop(tabIn);
                    if (photoCard != null) Motion.tabSwitchIn(photoCard, 0f, dp(10));
                }
            }
        });
        tabOut.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (card.type != 1) {
                    card.type = 1;
                    refreshTabs();
                    Motion.pop(tabOut);
                    if (statusRow != null) Motion.tabSwitchIn(statusRow, 0f, dp(10));
                }
            }
        });
    }

    private void styleTab(TextView t, boolean selected) {
        t.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        t.setTextColor(selected ? p.accent : p.sub);
        t.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        t.setElevation(0f);
        t.setSelected(selected);
    }

    private Slot newSlot(final int req, String hint) {
        FrameLayout root = new FrameLayout(this);
        GlassDrawable bg = GlassDrawable.soft(this, p, 18);
        bg.setBorder(p.fieldStroke, Math.max(1, dp(1)));
        root.setBackground(bg);
        Ui.roundClip(root, dp(18), 0f);

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setVisibility(View.GONE);
        root.addView(iv, new FrameLayout.LayoutParams(-1, -1));

        TextView ph = new TextView(this);
        ph.setText(hint);
        ph.setTextColor(p.sub);
        ph.setGravity(Gravity.CENTER);
        ph.setTextSize(13);
        IconDrawable cam = new IconDrawable(IconDrawable.CAMERA, p.accent);
        cam.setBounds(0, 0, dp(26), dp(26));
        ph.setCompoundDrawables(null, cam, null, null);
        ph.setCompoundDrawablePadding(dp(6));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-2, -2);
        plp.gravity = Gravity.CENTER;
        root.addView(ph, plp);

        root.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                choosePhoto(req);
            }
        });
        Motion.pressFeedback(root, 0.97f);
        return new Slot(root, iv, ph, req);
    }

    private void choosePhoto(final int req) {
        String title = req == REQ_FRONT ? "正面照片" : "背面照片";
        Ui.dialog(this)
                .setTitle(title)
                .setItems(new String[]{"拍照", "从相册选择"},
                        new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                if (which == 0) capture(req);
                                else pick(req);
                            }
                        })
                .show();
    }

    private void pick(int req) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "选择图片"), req);
        } catch (Exception e) {
            toast("没有可用的图片选择器");
        }
    }

    private void capture(int req) {
        if (Build.VERSION.SDK_INT < 29) {
            toast("Android 10 以下请用相册选图");
            return;
        }
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "qsl_" + System.currentTimeMillis() + ".jpg");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/QSL");
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) {
                toast("无法创建拍照文件");
                return;
            }
            pendingCameraUri = uri;
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            startActivityForResult(i, req == REQ_FRONT ? REQ_CAM_FRONT : REQ_CAM_BACK);
        } catch (Exception e) {
            toast("打不开相机应用");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQ_CAM_FRONT || requestCode == REQ_CAM_BACK) {
            Uri uri = pendingCameraUri;
            pendingCameraUri = null;
            if (uri == null) return;
            if (resultCode != RESULT_OK) {
                cleanup(uri, true);
                return;
            }
            importInto(requestCode == REQ_CAM_FRONT, uri, true);
            return;
        }

        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode != REQ_FRONT && requestCode != REQ_BACK) return;
        Uri uri = data.getData();
        if (uri == null) return;
        importInto(requestCode == REQ_FRONT, uri, false);
    }

    private void importInto(final boolean isFront, final Uri uri, final boolean deleteAfter) {
        pendingImports++;
        new Thread(new Runnable() {
            public void run() {
                try {
                    final String path = ImageStore.importImage(EditCardActivity.this, uri);
                    synchronized (sessionImports) {
                        sessionImports.add(path);
                    }
                    cleanup(uri, deleteAfter);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            pendingImports = Math.max(0, pendingImports - 1);
                            if (destroyed) {
                                // 旋转/深色模式重建时不删除刚导入的照片（会话所有权已移交新实例或磁盘暂留）
                                if (!changingConfigs) db.deletePhotoIfUnreferenced(path);
                                return;
                            }
                            if (isFront) {
                                card.frontPath = path;
                                show(front, path);
                            } else {
                                card.backPath = path;
                                show(back, path);
                            }
                            Motion.confirmPulse(isFront ? front.root : back.root);
                            if (pendingImports == 0 && pendingSaveAfterImport) {
                                pendingSaveAfterImport = false;
                                save();
                            }
                        }
                    });
                } catch (final Exception e) {
                    cleanup(uri, deleteAfter);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            pendingImports = Math.max(0, pendingImports - 1);
                            pendingSaveAfterImport = false; // 有照片导入失败时不盲目自动保存，交由用户确认
                            if (!destroyed) toast("导入失败：" + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void cleanup(Uri uri, boolean deleteAfter) {
        if (!deleteAfter) return;
        try {
            getContentResolver().delete(uri, null, null);
        } catch (Exception ignored) {
        }
    }

    private void show(Slot slot, String path) {
        slot.ph.setVisibility(View.GONE);
        slot.iv.setVisibility(View.VISIBLE);
        thumbs.load(path, dp(320), slot.iv);
    }

    private void renderExtraQsoList() {
        if (extraQsoListView == null) return;
        extraQsoListView.removeAllViews();
        for (int i = 0; i < extraQsos.size(); i++) {
            final int idx = i;
            LinearLayout rowBox = new LinearLayout(this);
            rowBox.setOrientation(LinearLayout.HORIZONTAL);
            rowBox.setGravity(Gravity.CENTER_VERTICAL);
            GlassDrawable bg = GlassDrawable.tonal(this, p.field, dp(14));
            rowBox.setBackground(bg);
            rowBox.setPadding(dp(12), dp(10), dp(12), dp(10));

            TextView tv = text("第 " + (idx + 2) + " 条：" + extraQsos.get(i).summary(), 13, p.text);
            tv.setLineSpacing(dp(2), 1f);
            rowBox.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView del = text("删除", 13, p.danger);
            del.setPadding(dp(10), dp(5), dp(8), dp(5));
            Motion.pressFeedback(del, 0.92f);
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    extraQsos.remove(idx);
                    renderExtraQsoList();
                }
            });
            rowBox.addView(del);

            rowBox.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showExtraQsoDialog(idx);
                }
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            extraQsoListView.addView(rowBox, lp);
        }
    }

    /** 新增或编辑一条附加通联明细（editIndex < 0 表示新增）。 */
    void showExtraQsoDialog(final int editIndex) {
        final QsoItem src = editIndex >= 0 ? extraQsos.get(editIndex) : null;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(4));

        final EditText etD = field("yyyy-MM-dd", false);
        String initDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(new Date(src != null && src.date > 0 ? src.date : (card.date > 0 ? card.date : System.currentTimeMillis())));
        etD.setText(initDate);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
            row1.setPadding(0, dp(9), 0, 0);
        LinearLayout c1 = new LinearLayout(this); c1.setOrientation(LinearLayout.VERTICAL);
        addField(c1, "通联日期（UTC）", etD);
        row1.addView(c1, new LinearLayout.LayoutParams(0, -2, 1f));
        final EditText etT = field("如 08:30，可空", false);
        etT.setText(src != null ? src.timeOn : "");
        LinearLayout c2 = new LinearLayout(this); c2.setOrientation(LinearLayout.VERTICAL);
        addField(c2, "UTC 时间", etT);
        LinearLayout.LayoutParams c2lp = new LinearLayout.LayoutParams(0, -2, 1f);
        c2lp.leftMargin = dp(10);
        row1.addView(c2, c2lp);
        box.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
            row2.setPadding(0, dp(9), 0, 0);
        final EditText etB = field("如 40m", false);
        etB.setText(src != null ? src.band : (card.band == null ? "" : card.band));
        LinearLayout c3 = new LinearLayout(this); c3.setOrientation(LinearLayout.VERTICAL);
        addField(c3, "波段", etB);
        row2.addView(c3, new LinearLayout.LayoutParams(0, -2, 1f));
        final EditText etF = field("MHz，可空", false);
        etF.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etF.setText(src != null ? src.freq : "");
        LinearLayout c4 = new LinearLayout(this); c4.setOrientation(LinearLayout.VERTICAL);
        addField(c4, "频率（可空）", etF);
        LinearLayout.LayoutParams c4lp = new LinearLayout.LayoutParams(0, -2, 1f);
        c4lp.leftMargin = dp(10);
        row2.addView(c4, c4lp);
        box.addView(row2);

        LinearLayout row3 = new LinearLayout(this);
        row3.setOrientation(LinearLayout.HORIZONTAL);
            row3.setPadding(0, dp(9), 0, 0);
        final EditText etM = field("如 CW / SSB / FT8", false);
        etM.setText(src != null ? src.mode : (card.mode == null ? "" : card.mode));
        etM.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        LinearLayout c5 = new LinearLayout(this); c5.setOrientation(LinearLayout.VERTICAL);
        addField(c5, "模式", etM);
        row3.addView(c5, new LinearLayout.LayoutParams(0, -2, 1f));
        final EditText etSub = field("如 USB，可空", false);
        etSub.setText(src != null ? src.submode : "");
        etSub.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        LinearLayout c6 = new LinearLayout(this); c6.setOrientation(LinearLayout.VERTICAL);
        addField(c6, "子模式（可空）", etSub);
        LinearLayout.LayoutParams c6lp = new LinearLayout.LayoutParams(0, -2, 1f);
        c6lp.leftMargin = dp(10);
        row3.addView(c6, c6lp);
        box.addView(row3);

        LinearLayout row4 = new LinearLayout(this);
        row4.setOrientation(LinearLayout.HORIZONTAL);
            row4.setPadding(0, dp(9), 0, 0);
        final EditText etRs = field("如 599", false);
        etRs.setText(src != null ? src.rstSent : (card.rstSent == null ? "" : card.rstSent));
        LinearLayout c7 = new LinearLayout(this); c7.setOrientation(LinearLayout.VERTICAL);
        addField(c7, "发出 RST", etRs);
        row4.addView(c7, new LinearLayout.LayoutParams(0, -2, 1f));
        final EditText etRr = field("如 -12 或 59", false);
        etRr.setText(src != null ? src.rstRcvd : (card.rstRcvd == null ? "" : card.rstRcvd));
        LinearLayout c8 = new LinearLayout(this); c8.setOrientation(LinearLayout.VERTICAL);
        addField(c8, "收到 RST", etRr);
        LinearLayout.LayoutParams c8lp = new LinearLayout.LayoutParams(0, -2, 1f);
        c8lp.leftMargin = dp(10);
        row4.addView(c8, c8lp);
        box.addView(row4);

        LinearLayout row5 = new LinearLayout(this);
        row5.setOrientation(LinearLayout.HORIZONTAL);
            row5.setPadding(0, dp(9), 0, 0);
        final EditText etG = field("如 OL23AB", false);
        etG.setText(src != null ? src.grid : (card.gridsquare == null ? "" : card.gridsquare));
        LinearLayout c9 = new LinearLayout(this); c9.setOrientation(LinearLayout.VERTICAL);
        addField(c9, "对方网格", etG);
        row5.addView(c9, new LinearLayout.LayoutParams(0, -2, 1f));
        final EditText etP = field("瓦，可空", false);
        etP.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etP.setText(src != null ? src.power : (card.power == null ? "" : card.power));
        LinearLayout c10 = new LinearLayout(this); c10.setOrientation(LinearLayout.VERTICAL);
        addField(c10, "功率 W（可空）", etP);
        LinearLayout.LayoutParams c10lp = new LinearLayout.LayoutParams(0, -2, 1f);
        c10lp.leftMargin = dp(10);
        row5.addView(c10, c10lp);
        box.addView(row5);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);

        final AlertDialog dlg = Ui.dialog(this)
                .setTitle(editIndex >= 0 ? "编辑第 " + (editIndex + 2) + " 条通联" : "添加通联明细")
                .setView(padCustomScroll(sv))
                .setPositiveButton("确定", null)
                .setNegativeButton("取消", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                dlg.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        long dateMs = parseDate(etD.getText().toString());
                        if (dateMs <= 0) {
                            toast("日期格式不对，请按 yyyy-MM-dd 填写，如 2025-12-06");
                            return;
                        }
                        String tNorm = QsoTime.normalize(etT.getText().toString());
                        if (tNorm == null) {
                            toast("UTC 时间格式不对，应为 HH:mm（如 08:30）");
                            return;
                        }
                        String gNorm = GridLocator.normalize(etG.getText().toString());
                        if (gNorm == null) {
                            toast("网格格式不对，应为 4/6/8 位");
                            return;
                        }
                        String pw = etP.getText().toString().trim();
                        if (!pw.isEmpty() && !pw.matches("[0-9]+(\\.[0-9]+)?")) {
                            toast("功率请填数字（瓦）");
                            return;
                        }
                        String freq = etF.getText().toString().trim();
                        String band = BandPlan.normalizeBand(etB.getText().toString().replace(" ", ""));
                        String detected = BandPlan.bandForFreq(freq);
                        if (!detected.isEmpty()) band = detected;

                        QsoItem q = src != null ? src : new QsoItem();
                        q.date = dateMs;
                        q.timeOn = tNorm;
                        q.band = band;
                        q.freq = freq;
                        q.mode = etM.getText().toString().trim().toUpperCase(Locale.US);
                        q.submode = etSub.getText().toString().trim().toUpperCase(Locale.US);
                        q.rstSent = etRs.getText().toString().trim().toUpperCase(Locale.US);
                        q.rstRcvd = etRr.getText().toString().trim().toUpperCase(Locale.US);
                        q.grid = gNorm;
                        q.power = pw;
                        if (editIndex >= 0) extraQsos.set(editIndex, q);
                        else extraQsos.add(q);
                        renderExtraQsoList();
                        dlg.dismiss();
                    }
                });
            }
        });
        dlg.show();
    }

    // ===================== QSO 日志草稿预填与来卡智能匹配 =====================

    private void applyDraftExtrasIfAny(Intent it) {
        if (it == null) return;
        draftQsoId = it.getLongExtra(EXTRA_DRAFT_QSO_ID, 0L);
        boolean any = draftQsoId > 0;
        String v;
        v = it.getStringExtra(EXTRA_DRAFT_CALLSIGN);
        if (v != null && !v.trim().isEmpty()) { card.callsign = v.trim().toUpperCase(Locale.US); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_BAND);
        if (v != null && !v.trim().isEmpty()) { card.band = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_MODE);
        if (v != null && !v.trim().isEmpty()) { card.mode = v.trim().toUpperCase(Locale.US); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_SUBMODE);
        if (v != null && !v.trim().isEmpty()) { card.submode = v.trim().toUpperCase(Locale.US); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_FREQ);
        if (v != null && !v.trim().isEmpty()) { card.freq = v.trim(); any = true; }
        long d = it.getLongExtra(EXTRA_DRAFT_DATE, 0L);
        if (d > 0) { card.date = d; any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_TIME_ON);
        if (v != null && !v.trim().isEmpty()) { card.timeOn = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_RST_SENT);
        if (v != null && !v.trim().isEmpty()) { card.rstSent = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_RST_RCVD);
        if (v != null && !v.trim().isEmpty()) { card.rstRcvd = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_GRID);
        if (v != null && !v.trim().isEmpty()) { card.gridsquare = v.trim().toUpperCase(Locale.US); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_QTH);
        if (v != null && !v.trim().isEmpty()) { card.qth = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_POWER);
        if (v != null && !v.trim().isEmpty()) { card.power = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_RIG);
        if (v != null && !v.trim().isEmpty()) { card.rig = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_ANTENNA);
        if (v != null && !v.trim().isEmpty()) { card.antenna = v.trim(); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_MY_CALLSIGN);
        if (v != null && !v.trim().isEmpty()) { card.myCallsign = v.trim().toUpperCase(Locale.US); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_MY_GRID);
        if (v != null && !v.trim().isEmpty()) { card.myGrid = v.trim().toUpperCase(Locale.US); any = true; }
        v = it.getStringExtra(EXTRA_DRAFT_NOTES);
        if (v != null && !v.trim().isEmpty()) { card.notes = v.trim(); any = true; }
        hasDraftPrefill = any;
    }

    private void buildLogMatchBar(LinearLayout parent) {
        logMatchBar = new LinearLayout(this);
        logMatchBar.setOrientation(LinearLayout.HORIZONTAL);
        logMatchBar.setGravity(Gravity.CENTER_VERTICAL);
        logMatchBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(p.dark ? 0x3A2E6BE6 : 0x183482FF);
        bg.setStroke(Math.max(1, dp(0.8f)), p.dark ? 0x4D3482FF : 0x2E3482FF);
        logMatchBar.setBackground(bg);
        logMatchBar.setVisibility(View.GONE);

        logMatchText = text("", 11.5f, p.accent);
        logMatchText.setMaxLines(2);
        logMatchBar.addView(logMatchText, new LinearLayout.LayoutParams(0, -2, 1f));

        logMatchBtn = text("一键填入", 12f, p.accent);
        logMatchBtn.setTypeface(Typeface.DEFAULT_BOLD);
        logMatchBtn.setPadding(dp(10), dp(4), dp(4), dp(4));
        logMatchBar.addView(logMatchBtn, new LinearLayout.LayoutParams(-2, -2));

        View.OnClickListener pickListener = new View.OnClickListener() {
            public void onClick(View v) {
                if (pendingMatchCandidates.isEmpty()) return;
                if (pendingMatchCandidates.size() == 1) {
                    applyMatchedQsoToForm(pendingMatchCandidates.get(0));
                } else {
                    String[] opts = new String[pendingMatchCandidates.size()];
                    for (int i = 0; i < pendingMatchCandidates.size(); i++) {
                        opts[i] = formatMatchLabel(pendingMatchCandidates.get(i));
                    }
                    Ui.dialog(EditCardActivity.this)
                            .setTitle("选择要填入的通联记录")
                            .setItems(opts, new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface dialog, int which) {
                                    if (which >= 0 && which < pendingMatchCandidates.size()) {
                                        applyMatchedQsoToForm(pendingMatchCandidates.get(which));
                                    }
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                }
            }
        };
        logMatchBar.setOnClickListener(pickListener);
        logMatchBtn.setOnClickListener(pickListener);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        parent.addView(logMatchBar, lp);
    }

    private static String formatMatchLabel(QsoRecord q) {
        StringBuilder sb = new StringBuilder();
        if (q.date > 0) sb.append(new SimpleDateFormat("MM-dd", Locale.US).format(new Date(q.date)));
        if (q.timeOn != null && !q.timeOn.isEmpty()) sb.append(' ').append(q.timeOn).append("Z");
        if (q.band != null && !q.band.isEmpty()) sb.append(" · ").append(q.band);
        if (q.mode != null && !q.mode.isEmpty()) sb.append(' ').append(q.mode);
        if ((q.rstRcvd != null && !q.rstRcvd.isEmpty()) || (q.rstSent != null && !q.rstSent.isEmpty())) {
            sb.append(" · ").append(q.rstSent).append('/').append(q.rstRcvd);
        }
        return sb.toString();
    }

    private void setupLogMatchWatcher() {
        if (etCallsign == null) return;
        etCallsign.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                scheduleLogMatchCheck();
            }
            public void afterTextChanged(android.text.Editable s) { }
        });
        bindFieldFocus(etCallsign, new Runnable() {
            public void run() {
                logMatchHandler.removeCallbacks(logMatchRunnable);
                checkLogbookMatch();
            }
        });
    }

    private void scheduleLogMatchCheck() {
        logMatchHandler.removeCallbacks(logMatchRunnable);
        logMatchHandler.postDelayed(logMatchRunnable, 320);
    }

    void checkLogbookMatch() {
        if (destroyed || logMatchBar == null || etCallsign == null) return;
        if (card.type != 0 || editing || draftQsoId > 0) {
            logMatchBar.setVisibility(View.GONE);
            return;
        }
        String call = etCallsign.getText() != null ? etCallsign.getText().toString().trim() : "";
        if (call.length() < 3) {
            logMatchBar.setVisibility(View.GONE);
            return;
        }
        List<QsoRecord> exact = db.findExactQsoMatches(call, card.date, card.timeOn, etBand.getText().toString());
        if (!exact.isEmpty()) {
            pendingMatchCandidates = exact;
            logMatchText.setText("通联日志已匹配：" + formatMatchLabel(exact.get(0))
                    + (exact.size() > 1 ? "（共 " + exact.size() + " 条）" : ""));
            logMatchBtn.setText(exact.size() > 1 ? "挑选" : "一键填入");
            logMatchBar.setVisibility(View.VISIBLE);
            return;
        }
        List<QsoRecord> recent = db.findRecentQsosByCallsign(call, 5);
        if (!recent.isEmpty()) {
            pendingMatchCandidates = recent;
            logMatchText.setText("日志有该台近期通联（最近 " + formatMatchLabel(recent.get(0)) + "），可核对后填入");
            logMatchBtn.setText("挑选填入");
            logMatchBar.setVisibility(View.VISIBLE);
            return;
        }
        logMatchBar.setVisibility(View.GONE);
    }

    /** 将选中的 QSO 日志参数填入来卡表单（不覆盖空的通话参数来源以外的非空备注与联系方式），保存后自动绑定。 */
    void applyMatchedQsoToForm(QsoRecord m) {
        if (m == null) return;
        matchedQsoId = m.id;
        if (m.band != null && !m.band.isEmpty()) {
            card.band = m.band;
            etBand.setText(card.band);
        }
        if (m.mode != null && !m.mode.isEmpty()) {
            card.mode = m.mode;
            showMode();
        }
        if (m.submode != null && !m.submode.isEmpty()) {
            card.submode = m.submode;
            etSubmode.setText(card.submode);
        }
        if (m.freq != null && !m.freq.isEmpty()) {
            card.freq = m.freq;
            etFreq.setText(card.freq);
        }
        if (m.rstSent != null && !m.rstSent.isEmpty()) {
            card.rstSent = m.rstSent;
            etRstSent.setText(card.rstSent);
        }
        if (m.rstRcvd != null && !m.rstRcvd.isEmpty()) {
            card.rstRcvd = m.rstRcvd;
            etRstRcvd.setText(card.rstRcvd);
        }
        if (m.grid != null && !m.grid.isEmpty()) {
            card.gridsquare = m.grid;
            etGrid.setText(card.gridsquare);
        }
        if (m.qth != null && !m.qth.isEmpty()) {
            card.qth = m.qth;
            etQth.setText(card.qth);
        }
        if (m.power != null && !m.power.isEmpty()) {
            card.power = m.power;
            etPower.setText(card.power);
        }
        if (m.rig != null && !m.rig.isEmpty()) {
            card.rig = m.rig;
            etRig.setText(card.rig);
        }
        if (m.antenna != null && !m.antenna.isEmpty()) {
            card.antenna = m.antenna;
            etAntenna.setText(card.antenna);
        }
        if (m.date > 0) {
            card.date = m.date;
            showDate();
        }
        if (m.timeOn != null && !m.timeOn.isEmpty()) card.timeOn = m.timeOn;
        showTimeOn();
        if (logMatchBar != null) logMatchBar.setVisibility(View.GONE);
        toast("已填入通联参数，保存后自动关联日志");
    }

    private void fill() {
        etCallsign.setText(card.callsign);
        etBand.setText(card.band);
        etFreq.setText(card.freq);
        etRstSent.setText(card.rstSent);
        etRstRcvd.setText(card.rstRcvd);
        etGrid.setText(card.gridsquare);
        etQth.setText(card.qth);
        etMyCallsign.setText(card.myCallsign);
        etMyGrid.setText(card.myGrid);
        etSubmode.setText(card.submode);
        etPower.setText(card.power);
        etRig.setText(card.rig == null ? "" : card.rig);
        etAntenna.setText(card.antenna == null ? "" : card.antenna);
        showTimeOn();
        etNotes.setText(card.notes);
        etContact.setText(card.contact);
        showContactType();
        statusState = card.done ? 2 : (card.sent ? 1 : 0);
        showStatus();
        showDate();
        showMode();
        showCategory();
        refreshTabs();
        if (card.frontPath != null && !card.frontPath.isEmpty()) show(front, card.frontPath);
        if (card.backPath != null && !card.backPath.isEmpty()) show(back, card.backPath);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }

    /**
     * 来卡联动去卡（只针对“同一次通联”，绝不动同呼号其它日期的去卡）：
     * 1) 有同一次通联且未回卡的去卡 -> 仅把这条标为已回卡（保留原寄出时间）。
     * 2) 这次通联已有去卡记录（如已回卡） -> 不重复新建。
     * 3) 全新通联 -> 独立新建一条待寄出去卡，并带全通联字段。
     */
    /** 执行来卡联动并返回联动结果说明（不单独弹 Toast，避免与「保存成功」提示互相顶掉或连弹两条）。 */
    private String linkIncoming(QslCard incoming) {
        QslCard pending = db.findMatchingPendingOutgoing(incoming);
        if (pending != null) {
            db.setDone(pending.id, true);
            return "同次去卡已标为已回卡";
        }
        if (db.existsOutgoingForSameQso(incoming)) {
            return "这次通联的去卡已在列表中，未重复添加";
        }
        QslCard n = new QslCard();
        n.type = 1;
        n.callsign = incoming.callsign;
        n.band = incoming.band;
        n.mode = incoming.mode;
        n.submode = incoming.submode;
        n.freq = incoming.freq;
        n.date = incoming.date;
        n.timeOn = incoming.timeOn;
        n.rstSent = incoming.rstSent;
        n.rstRcvd = incoming.rstRcvd;
        n.gridsquare = incoming.gridsquare;
        n.qth = incoming.qth;
        n.myCallsign = incoming.myCallsign;
        n.myGrid = incoming.myGrid;
        n.power = incoming.power;
        n.rig = incoming.rig;
        n.antenna = incoming.antenna;
        n.category = incoming.category;
        n.sent = false;
        n.done = false;
        n.notes = "由来卡自动创建";
        long newOutId = db.insert(n);
        if (newOutId > 0 && !extraQsos.isEmpty()) {
            db.replaceExtraQsos(newOutId, extraQsos);
        }
        return "已自动新建待寄出去卡：" + incoming.callsign;
    }

    private void save() {
        // 修复：选照片后后台复制未完成即点保存会漏掉照片、并在退出销毁时误删刚导入文件
        if (pendingImports > 0) {
            pendingSaveAfterImport = true;
            toast("照片导入中，完成后将自动保存…");
            return;
        }
        pendingSaveAfterImport = false;
        String callsign = etCallsign.getText().toString().trim().toUpperCase(Locale.US);
        if (callsign.isEmpty()) {
            toast("先填呼号");
            etCallsign.requestFocus();
            return;
        }
        // 用户输完频率直接点保存时，同样完成一次频率 -> 波段自动联动
        syncBandFromFreq();

        String grid = GridLocator.normalize(etGrid.getText().toString());
        if (grid == null) {
            toast("对方网格格式不对，应为 4/6/8 位（如 OL23 或 OL23AB）");
            etGrid.requestFocus();
            return;
        }
        String myGridNorm = GridLocator.normalize(etMyGrid.getText().toString());
        if (myGridNorm == null) {
            toast("本方网格格式不对，应为 4/6/8 位（如 PM04AB）");
            etMyGrid.requestFocus();
            return;
        }
        String power = etPower.getText().toString().trim();
        if (!power.isEmpty() && !power.matches("[0-9]+(\\.[0-9]+)?")) {
            toast("发射功率请填数字（单位瓦），如 50");
            etPower.requestFocus();
            return;
        }

        card.callsign = callsign;
        card.band = etBand.getText().toString().trim();
        card.freq = etFreq.getText().toString().trim();
        card.rstSent = etRstSent.getText().toString().trim().toUpperCase(Locale.US);
        card.rstRcvd = etRstRcvd.getText().toString().trim().toUpperCase(Locale.US);
        card.gridsquare = grid;
        card.qth = etQth.getText().toString().trim();
        card.myCallsign = etMyCallsign.getText().toString().trim().toUpperCase(Locale.US);
        card.myGrid = myGridNorm;
        card.submode = etSubmode.getText().toString().trim().toUpperCase(Locale.US);
        card.power = power;
        card.rig = etRig.getText().toString().trim();
        card.antenna = etAntenna.getText().toString().trim();
        String normTime = QsoTime.normalize(card.timeOn);
        card.timeOn = normTime != null ? normTime : "";
        card.notes = etNotes.getText().toString().trim();
        card.contact = etContact.getText().toString().trim();
        if (card.contact.isEmpty()) card.contactType = "";
        if (card.type == 1) {
            card.sent = statusState >= 1;
            card.done = statusState == 2;
            if (!card.sent) {
                card.sentAt = 0;
            } else if (card.sentAt <= 0) {
                card.sentAt = System.currentTimeMillis();
            }
        }

        boolean isNew = cardId == 0;
        try {
            // 同呼号允许多条独立去卡：新建永不覆盖旧记录，编辑只更新当前 id
            if (isNew) {
                long id = db.insert(card);
                if (id <= 0) {
                    toast("保存失败");
                    return;
                }
                card.id = id;
            } else {
                card.id = cardId;
                db.update(card);
            }
            db.replaceExtraQsos(card.id, extraQsos);
            // 从 QSO 日志生成草稿或匹配日志填入时，保存成功后自动把卡片关联到对应日志记录
            if (draftQsoId > 0) db.bindQsoCard(draftQsoId, card.id, card.type);
            if (matchedQsoId > 0 && matchedQsoId != draftQsoId) db.bindQsoCard(matchedQsoId, card.id, card.type);
        } catch (Exception e) {
            toast("保存失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            return;
        }

        boolean photoAdded = editing && (origFrontPath == null || origFrontPath.isEmpty())
                && card.frontPath != null && !card.frontPath.isEmpty();
        String linkTip = null;
        if (card.type == 0 && (isNew || photoAdded)) {
            linkTip = linkIncoming(card);
        }
        // 保存成功弹出 Toast 提示「保存成功」（在 finish 前弹出，Toast 由窗口管理器托管，关闭编辑页后仍完整展示）
        toast(linkTip != null ? "保存成功（" + linkTip + "）" : "保存成功");
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong("s_card_id", cardId);
        outState.putBoolean("s_editing", editing);
        outState.putInt("s_card_type", card.type);
        outState.putLong("s_card_date", card.date);
        putStr(outState, "s_card_timeon", card.timeOn);
        putStr(outState, "s_card_mode", card.mode);
        putStr(outState, "s_card_cat", card.category);
        putStr(outState, "s_card_ctype", card.contactType);
        outState.putInt("s_status_state", statusState);
        putStr(outState, "s_front_path", card.frontPath);
        putStr(outState, "s_back_path", card.backPath);
        putStr(outState, "s_orig_front", origFrontPath);
        putStr(outState, "s_orig_back", origBackPath);
        if (etCallsign != null) {
            outState.putString("s_callsign", etCallsign.getText().toString());
            outState.putString("s_band", etBand.getText().toString());
            outState.putString("s_freq", etFreq.getText().toString());
            outState.putString("s_notes", etNotes.getText().toString());
            outState.putString("s_contact", etContact.getText().toString());
            outState.putString("s_rst_sent", etRstSent.getText().toString());
            outState.putString("s_rst_rcvd", etRstRcvd.getText().toString());
            outState.putString("s_grid", etGrid.getText().toString());
            outState.putString("s_qth", etQth.getText().toString());
            outState.putString("s_mycall", etMyCallsign.getText().toString());
            outState.putString("s_mygrid", etMyGrid.getText().toString());
            outState.putString("s_submode", etSubmode.getText().toString());
            outState.putString("s_power", etPower.getText().toString());
            outState.putString("s_rig", etRig.getText().toString());
            outState.putString("s_antenna", etAntenna.getText().toString());
        }
        ArrayList<String> extraSer = new ArrayList<String>();
        synchronized (extraQsos) {
            for (QsoItem q : extraQsos) {
                if (q != null) extraSer.add(serializeQso(q));
            }
        }
        outState.putStringArrayList("s_extra_qsos", extraSer);
        synchronized (sessionImports) {
            outState.putStringArrayList("s_session_imports", new ArrayList<String>(sessionImports));
        }
        if (pendingCameraUri != null) {
            outState.putString("s_cam_uri", pendingCameraUri.toString());
        }
    }

    private static void putStr(Bundle b, String k, String v) {
        b.putString(k, v == null ? "" : v);
    }

    private static String safe(String s) { return s == null ? "" : s; }

    /** 用 ASCII 单元分隔符拼接 QSO 字段（用户文本不会含 0x01），逐字段精确往返不丢尾部空串。 */
    static String serializeQso(QsoItem q) {
        StringBuilder sb = new StringBuilder();
        sb.append(q.id).append('\u0001').append(q.cardId).append('\u0001');
        String[] parts = {safe(q.band), safe(q.mode), safe(q.submode), safe(q.freq), String.valueOf(q.date),
                safe(q.timeOn), safe(q.rstSent), safe(q.rstRcvd), safe(q.grid), safe(q.power)};
        for (int i = 0; i < parts.length; i++) {
            sb.append(parts[i].replace("\u0001", " "));
            if (i < parts.length - 1) sb.append('\u0001');
        }
        return sb.toString();
    }

    static QsoItem deserializeQso(String s) {
        if (s == null || s.length() == 0) return null;
        String[] f = s.split("\u0001", -1);
        if (f.length < 12) return null;
        QsoItem q = new QsoItem();
        try { q.id = Long.parseLong(f[0]); } catch (Exception e) { q.id = 0; }
        try { q.cardId = Long.parseLong(f[1]); } catch (Exception e) { q.cardId = 0; }
        q.band = f[2]; q.mode = f[3]; q.submode = f[4]; q.freq = f[5];
        try { q.date = Long.parseLong(f[6]); } catch (Exception e) { q.date = 0; }
        q.timeOn = f[7]; q.rstSent = f[8]; q.rstRcvd = f[9]; q.grid = f[10]; q.power = f[11];
        return q;
    }

    private void restoreDraftState(Bundle b) {
        cardId = b.getLong("s_card_id", cardId);
        card.type = b.getInt("s_card_type", card.type);
        card.date = b.getLong("s_card_date", card.date);
        card.timeOn = b.getString("s_card_timeon", card.timeOn);
        card.mode = b.getString("s_card_mode", card.mode);
        card.category = b.getString("s_card_cat", card.category);
        card.contactType = b.getString("s_card_ctype", card.contactType);
        statusState = b.getInt("s_status_state", statusState);
        origFrontPath = b.containsKey("s_orig_front") ? b.getString("s_orig_front") : origFrontPath;
        origBackPath = b.containsKey("s_orig_back") ? b.getString("s_orig_back") : origBackPath;
        card.frontPath = b.getString("s_front_path", card.frontPath);
        card.backPath = b.getString("s_back_path", card.backPath);

        ArrayList<String> imps = b.getStringArrayList("s_session_imports");
        if (imps != null) {
            synchronized (sessionImports) {
                sessionImports.clear();
                sessionImports.addAll(imps);
            }
        }

        extraQsos.clear();
        ArrayList<String> extraSer = b.getStringArrayList("s_extra_qsos");
        if (extraSer != null) {
            for (String line : extraSer) {
                QsoItem q = deserializeQso(line);
                if (q != null) extraQsos.add(q);
            }
        }
        renderExtraQsoList();

        String cam = b.getString("s_cam_uri");
        pendingCameraUri = (cam != null && cam.length() > 0) ? Uri.parse(cam) : null;

        if (etCallsign != null) {
            etCallsign.setText(b.getString("s_callsign", card.callsign));
            etBand.setText(b.getString("s_band", ""));
            etFreq.setText(b.getString("s_freq", ""));
            etNotes.setText(b.getString("s_notes", ""));
            etContact.setText(b.getString("s_contact", ""));
            etRstSent.setText(b.getString("s_rst_sent", ""));
            etRstRcvd.setText(b.getString("s_rst_rcvd", ""));
            etGrid.setText(b.getString("s_grid", ""));
            etQth.setText(b.getString("s_qth", ""));
            etMyCallsign.setText(b.getString("s_mycall", ""));
            etMyGrid.setText(b.getString("s_mygrid", ""));
            etSubmode.setText(b.getString("s_submode", ""));
            etPower.setText(b.getString("s_power", ""));
            etRig.setText(b.getString("s_rig", ""));
            etAntenna.setText(b.getString("s_antenna", ""));
        }
        showTimeOn();
        showStatus();
        showDate();
        showMode();
        showCategory();
        showContactType();
        refreshTabs();

        if (front != null) applySlotPath(front, card.frontPath);
        if (back != null) applySlotPath(back, card.backPath);
    }

    private void applySlotPath(Slot slot, String path) {
        if (path != null && !path.isEmpty()) {
            show(slot, path);
        } else {
            slot.iv.setImageDrawable(null);
            slot.iv.setVisibility(View.GONE);
            slot.ph.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onBackPressed() {
        if (CallsignKeyboardController.hideIfShowing(this)) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        CallsignKeyboardController.hide(this);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        CallsignKeyboardController.detachActivity(this);
        logMatchHandler.removeCallbacksAndMessages(null);
        destroyed = true;
        changingConfigs = isChangingConfigurations();
        if (thumbs != null) thumbs.shutdown();
        if (changingConfigs) {
            // 配置重建（旋转/系统深色切换/主题重建）：草稿照片与新照片所有权交给 onSaveInstanceState 恢复的新实例
            super.onDestroy();
            return;
        }
        try {
            // 清理本次会话新导入但未入库的照片（保存的会被数据库引用，自动保留）
            java.util.List<String> copy;
            synchronized (sessionImports) {
                copy = new java.util.ArrayList<String>(sessionImports);
            }
            for (String path : copy) db.deletePhotoIfUnreferenced(path);
            // 若替换掉了原照片并保存，旧照片不再被任何记录引用则一并清理；未保存退出则原照片仍被引用而保留
            db.deletePhotoIfUnreferenced(origFrontPath);
            db.deletePhotoIfUnreferenced(origBackPath);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private long parseDate(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setLenient(false);
            return f.parse(s.trim()).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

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

    private static class Slot {
        final FrameLayout root;
        final ImageView iv;
        final TextView ph;
        final int req;

        Slot(FrameLayout root, ImageView iv, TextView ph, int req) {
            this.root = root;
            this.iv = iv;
            this.ph = ph;
            this.req = req;
        }
    }
}
