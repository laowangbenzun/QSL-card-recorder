package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends BasePage {

    private static final int PAGE = 60;

    private Palette p;
    public static final int REQ_IMPORT = 9101;
    public static final int REQ_EXPORT = 9102;
    public static final int REQ_EXPORT_SAFETY = 9103;
    public static final int REQ_IMPORT_ADIF = 9104;
    public static final int REQ_EXPORT_ADIF = 9105;
    private QslDb db;
    private SettingsPanel panel;
    private ThumbLoader thumbs;
    private GridView grid;
    private CardAdapter adapter;
    private TextView countText;
    private TextView cancelBtn;
    private View emptyView;
    private TextView emptyTitle, emptySub;
    private EditText search;
    private TextView chipBand, chipMode, chipCategory, chipStatus, chipSort, chipReset;
    private LinearLayout selectBar;
    private FrameLayout rootFrame;
    private SwipePagerFrameLayout pagerContent;
    private LinearLayout mainShell;
    private boolean swipeAnimating;
    private android.animation.ValueAnimator swipeCommitAnim, swipeBounceAnim;
    private final java.util.concurrent.ConcurrentHashMap<String, PageSnapshot> pageCache =
            new java.util.concurrent.ConcurrentHashMap<String, PageSnapshot>();

    private static final class PageSnapshot {
        final List<QslCard> items;
        final int total;
        final java.util.Map<Long, Integer> extraCounts;
        PageSnapshot(List<QslCard> items, int total, java.util.Map<Long, Integer> extraCounts) {
            this.items = items;
            this.total = total;
            this.extraCounts = extraCounts;
        }
    }
    private boolean imeShown;
    private android.view.View imeDecor;
    private android.view.ViewTreeObserver.OnGlobalLayoutListener imeLayoutListener;
    private LinearLayout searchRow;
    private TextView selectCountText;
    private TextView btnSelectAll;
    private IconDrawable searchIcon;
    private IconDrawable searchClearIcon;
    private int lastNavIndex = -1;
    private android.widget.HorizontalScrollView filterScroll;
    private TextView btnSelect;
    private TextView subTitle;
    private final java.util.HashSet<Long> selectedIds = new java.util.HashSet<Long>();
    private boolean selecting;
    private LinearLayout filterBar;
    private String fBand = "", fMode = "", fCategory = "";
    private int fStatus = -1, fSort = 0;
    private static final String[] SORT_LABELS = {"日期 新→旧", "日期 旧→新", "呼号 A→Z", "最近修改"};
    private static final String[] STATUS_LABELS = {"待寄出", "待回卡", "已回卡"};
    private LinearLayout listPage;
    private ScrollView settingsPage;
    private View fab;
    private TextView[] navLabels;
    private NavIcon[] navIcons;
    private FrameLayout[] navPills;
    private AuroraBackdrop aurora;
    private int currentType = 0;   // 0 = 来卡, 1 = 去卡
    private int page = 0;         // 0 来卡, 1 去卡, 2 设置
    private boolean firstShow = true;

    private final int[] memFirst = new int[]{0, 0};
    private final int[] memTop = new int[]{0, 0};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private String query = "";
    private boolean loading;
    private boolean hasMore = true;
    private int loadGen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Consent.hasAgreed(this)) {
            startActivity(new Intent(this, AgreementActivity.class));
            overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
            finish();
            return;
        }
        p = new Palette(this);
        db = QslDb.get(this);
        thumbs = new ThumbLoader(this);

        Ui.applySystemBars(this, p);

        FrameLayout root = new FrameLayout(this);
        rootFrame = root;
        aurora = new AuroraBackdrop(this, p);
        root.addView(aurora, new FrameLayout.LayoutParams(-1, -1));
        // 初始让根容器持有焦点，避免搜索框自动获焦弹起软键盘/常驻取消按钮
        root.setFocusableInTouchMode(true);
        root.requestFocus();

        LinearLayout shell = new LinearLayout(this);
        mainShell = shell;
        shell.setOrientation(LinearLayout.VERTICAL);
        root.addView(shell, new FrameLayout.LayoutParams(-1, -1));

        // 顶栏
        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.setPadding(dp(22), dp(16), dp(20), dp(6));
        shell.addView(headRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("QSL 卡片记录", 27, p.text);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        title.setLetterSpacing(0.01f);
        titleCol.addView(title);
        subTitle = text("记录每一次空中相遇", 12, p.sub);
        subTitle.setPadding(dp(1), dp(2), 0, 0);
        titleCol.addView(subTitle);
        headRow.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        // 内容区
        pagerContent = new SwipePagerFrameLayout(this);
        FrameLayout content = pagerContent;
        shell.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        listPage = buildListPage();
        content.addView(listPage, new FrameLayout.LayoutParams(-1, -1));

        emptyView = buildEmpty();
        emptyView.setVisibility(View.GONE);
        content.addView(emptyView, new FrameLayout.LayoutParams(-1, -1));

        settingsPage = new ScrollView(this);
        panel = new SettingsPanel(this, p, new Runnable() {
            public void run() {
                pageCache.clear();
                memFirst[0] = 0;
                memFirst[1] = 0;
                reload(0, 0);
            }
        });
        settingsPage.addView(panel, new LinearLayout.LayoutParams(-1, -2));
        settingsPage.setVisibility(View.GONE);
        settingsPage.setClipToPadding(false);
        settingsPage.setPadding(0, 0, 0, dp(96));
        content.addView(settingsPage, new FrameLayout.LayoutParams(-1, -1));

        // HyperOS 4 悬浮柔光玻璃胶囊 Dock（悬浮于列表内容之上，环境光可透入）
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        GlassDrawable dockGlass = GlassDrawable.soft(this, p, 31);
        bar.setBackground(dockGlass);
        setupDockBackdropBlur(bar, dockGlass);
        Ui.roundClip(bar, dp(31), p.dark ? 0f : dp(2.5f));
        bar.setPadding(dp(8), dp(4), dp(8), dp(4));
        navLabels = new TextView[3];
        navIcons = new NavIcon[3];
        navPills = new FrameLayout[3];
        String[] names = {"来卡", "去卡", "设置"};
        for (int i = 0; i < 3; i++) {
            bar.addView(navItem(names[i], i), new LinearLayout.LayoutParams(0, dp(54), 1f));
        }
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(-1, dp(62));
        dockLp.gravity = Gravity.BOTTOM;
        dockLp.leftMargin = dp(18);
        dockLp.rightMargin = dp(18);
        dockLp.bottomMargin = dp(14);
        root.addView(bar, dockLp);

        // 悬浮柔光渐变 FAB（圆角方形更贴合 HyperOS 生命感轮廓）
        fab = buildFab();
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(dp(56), dp(56));
        flp.gravity = Gravity.BOTTOM | Gravity.END;
        flp.rightMargin = dp(20);
        flp.bottomMargin = dp(88);
        root.addView(fab, flp);

        loadFilters();
        setContentView(root);
        startImeVisibilityWatch();
        selectPage(0);
        int startPage = savedInstanceState != null ? savedInstanceState.getInt("main_page", 0) : 0;
        if (startPage != 0) selectPage(startPage, false);
        if (savedInstanceState != null) {
            String savedQ = savedInstanceState.getString("main_query", "");
            String savedTxt = savedInstanceState.getString("main_search_text", savedQ);
            query = savedQ != null ? savedQ : "";
            if (search != null && savedTxt != null && !savedTxt.contentEquals(search.getText())) {
                search.setText(savedTxt);
                search.setSelection(search.getText().length());
            }
        }
        final int restoreScrollY = savedInstanceState != null
                ? savedInstanceState.getInt("settings_scroll", 0) : 0;
        if (startPage == 2 && restoreScrollY > 0) {
            settingsPage.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        public void onGlobalLayout() {
                            if (settingsPage.getViewTreeObserver().isAlive()) {
                                settingsPage.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                            }
                            settingsPage.scrollTo(0, restoreScrollY);
                        }
                    });
        }
        refreshNavAppearance(false);
        updateChips();
        maybeRemindOverdue();
        maybeShowWhatsNew();
    }

    private TextView addChip(String label, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(32));
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        t.setClickable(true);
        t.setOnClickListener(l);
        Motion.pressFeedback(t, 0.94f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        filterBar.addView(t, lp);
        return t;
    }

    private android.widget.HorizontalScrollView buildFilterBar() {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        filterBar = new LinearLayout(this);
        filterBar.setOrientation(LinearLayout.HORIZONTAL);
        filterBar.setPadding(0, dp(8), dp(4), dp(4));
        chipBand = addChip("波段", new View.OnClickListener() {
            public void onClick(View v) {
                pickBand();
            }
        });
        chipMode = addChip("模式", new View.OnClickListener() {
            public void onClick(View v) {
                pickMode();
            }
        });
        chipCategory = addChip("类别", new View.OnClickListener() {
            public void onClick(View v) {
                pickCategory();
            }
        });
        chipStatus = addChip("状态", new View.OnClickListener() {
            public void onClick(View v) {
                pickStatusFilter();
            }
        });
        chipSort = addChip(SORT_LABELS[0], new View.OnClickListener() {
            public void onClick(View v) {
                pickSort();
            }
        });
        chipReset = addChip("重置", new View.OnClickListener() {
            public void onClick(View v) {
                fBand = "";
                fMode = "";
                fCategory = "";
                fStatus = -1;
                fSort = 0;
                saveFilters();
                updateChips();
                reload(0, 0);
            }
        });
        chipReset.setTextColor(p.accent);
        chipReset.setBackground(GlassDrawable.tonal(this, p.field, dp(20)).asGlass());
        chipReset.setMinWidth(dp(58));
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.addView(filterBar, new LinearLayout.LayoutParams(-2, -2));
        filterScroll = hs;
        return hs;
    }

    private void setChipActive(TextView t, boolean active) {
        GlassDrawable bg = active
                ? GlassDrawable.tonal(this, p.accentSoft, dp(20)).asGlass()
                : GlassDrawable.tonal(this, p.dark ? 0xB81D222E : 0xD9FFFFFF, dp(20));
        bg.setBorder(active ? ((p.accent & 0x00FFFFFF) | 0x2E000000) : p.fieldStroke, Math.max(1, dp(0.8f)));
        t.setBackground(bg);
        t.setTextColor(active ? p.accent : p.text);
        t.setTypeface(Typeface.create("sans-serif", active ? Typeface.BOLD : Typeface.NORMAL));
    }

    private void updateChips() {
        boolean out = currentType == 1;
        chipStatus.setVisibility(out ? View.VISIBLE : View.GONE);
        chipBand.setText(fBand.isEmpty() ? "波段" : fBand);
        chipMode.setText(fMode.isEmpty() ? "模式" : fMode);
        chipCategory.setText(fCategory.isEmpty() ? "类别" : fCategory);
        chipStatus.setText(fStatus < 0 ? "状态" : STATUS_LABELS[fStatus]);
        chipSort.setText(SORT_LABELS[fSort]);
        setChipActive(chipBand, !fBand.isEmpty());
        setChipActive(chipMode, !fMode.isEmpty());
        setChipActive(chipCategory, !fCategory.isEmpty());
        setChipActive(chipStatus, fStatus >= 0);
        setChipActive(chipSort, fSort != 0);
        boolean any = !fBand.isEmpty() || !fMode.isEmpty() || !fCategory.isEmpty()
                || (out && fStatus >= 0) || fSort != 0;
        chipReset.setVisibility(any ? View.VISIBLE : View.GONE);
    }

    private void pickBand() {
        final java.util.List<String> vals = db.distinct("band", currentType);
        String[] items = new String[vals.size() + 1];
        items[0] = "全部";
        for (int i = 0; i < vals.size(); i++) items[i + 1] = vals.get(i);
        int cur = 0;
        for (int i = 0; i < vals.size(); i++) if (vals.get(i).equals(fBand)) cur = i + 1;
        pick("筛选波段", items, cur, new Pick() {
            public void onPick(int which) {
                fBand = which == 0 ? "" : vals.get(which - 1);
                saveFilters();
                updateChips();
                reload(0, 0);
            }
        });
    }

    private void pickMode() {
        final java.util.List<String> vals = db.distinct("mode", currentType);
        String[] items = new String[vals.size() + 1];
        items[0] = "全部";
        for (int i = 0; i < vals.size(); i++) items[i + 1] = vals.get(i);
        int cur = 0;
        for (int i = 0; i < vals.size(); i++) if (vals.get(i).equals(fMode)) cur = i + 1;
        pick("筛选模式", items, cur, new Pick() {
            public void onPick(int which) {
                fMode = which == 0 ? "" : vals.get(which - 1);
                saveFilters();
                updateChips();
                reload(0, 0);
            }
        });
    }

    private void pickCategory() {
        final java.util.List<String> vals = db.distinct("category", currentType);
        String[] items = new String[vals.size() + 1];
        items[0] = "全部";
        for (int i = 0; i < vals.size(); i++) items[i + 1] = vals.get(i);
        int cur = 0;
        for (int i = 0; i < vals.size(); i++) if (vals.get(i).equals(fCategory)) cur = i + 1;
        pick("筛选类别", items, cur, new Pick() {
            public void onPick(int which) {
                fCategory = which == 0 ? "" : vals.get(which - 1);
                saveFilters();
                updateChips();
                reload(0, 0);
            }
        });
    }

    private void pickStatusFilter() {
        String[] items = new String[STATUS_LABELS.length + 1];
        items[0] = "全部";
        System.arraycopy(STATUS_LABELS, 0, items, 1, STATUS_LABELS.length);
        pick("筛选状态", items, fStatus + 1, new Pick() {
            public void onPick(int which) {
                fStatus = which - 1;
                saveFilters();
                updateChips();
                reload(0, 0);
            }
        });
    }

    private void pickSort() {
        pick("排序", SORT_LABELS, fSort, new Pick() {
            public void onPick(int which) {
                fSort = which;
                saveFilters();
                updateChips();
                reload(0, 0);
            }
        });
    }

    private interface Pick {
        void onPick(int which);
    }

    private void pick(String title, String[] items, int current, final Pick cb) {
        Ui.dialog(this)
                .setTitle(title)
                .setSingleChoiceItems(items, current, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        cb.onPick(which);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void loadFilters() {
        android.content.SharedPreferences sp = getSharedPreferences("app", MODE_PRIVATE);
        fBand = sp.getString("f_band", "");
        fMode = sp.getString("f_mode", "");
        fCategory = sp.getString("f_cat", "");
        fStatus = sp.getInt("f_status", -1);
        fSort = sp.getInt("f_sort", 0);
        if (fStatus < -1 || fStatus > 2) fStatus = -1;
        if (fSort < 0 || fSort > 3) fSort = 0;
    }

    private void saveFilters() {
        getSharedPreferences("app", MODE_PRIVATE).edit()
                .putString("f_band", fBand)
                .putString("f_mode", fMode)
                .putString("f_cat", fCategory)
                .putInt("f_status", fStatus)
                .putInt("f_sort", fSort)
                .apply();
    }

    private LinearLayout buildListPage() {
        LinearLayout pageView = new LinearLayout(this);
        pageView.setOrientation(LinearLayout.VERTICAL);
        pageView.setPadding(dp(16), 0, dp(16), 0);

        search = new EditText(this);
        search.setHint("搜索呼号 / 备注");
        search.setTextColor(p.text);
        search.setHintTextColor(p.sub);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        search.setSingleLine(true);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setMinHeight(dp(46));
        GlassDrawable searchIdle = GlassDrawable.tonal(this,
                p.dark ? 0xB8202532 : 0xD9FFFFFF, dp(23)).asGlass();
        searchIdle.setBorder(p.fieldStroke, Math.max(1, dp(1)));

        GlassDrawable searchFocus = GlassDrawable.tonal(this, p.solidTop, dp(23)).asGlass();
        searchFocus.setBorder(p.fieldFocusStroke, Math.max(1, dp(1.5f)));

        searchIcon = new IconDrawable(IconDrawable.SEARCH, p.sub);
        searchIcon.setBounds(0, 0, dp(18), dp(18));
        searchClearIcon = new IconDrawable(IconDrawable.CLOSE, p.sub);
        searchClearIcon.setBounds(0, 0, dp(16), dp(16));
        search.setCompoundDrawables(searchIcon, null, null, null);
        search.setCompoundDrawablePadding(dp(8));

        final android.graphics.drawable.TransitionDrawable searchTd =
                new android.graphics.drawable.TransitionDrawable(
                        new android.graphics.drawable.Drawable[]{searchIdle, searchFocus});
        searchTd.setCrossFadeEnabled(true);
        search.setBackground(searchTd);
        search.setPadding(dp(14), dp(11), dp(12), dp(12));
        search.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean focused) {
                if (focused) {
                    searchTd.startTransition(180);
                    if (cancelBtn != null) {
                        cancelBtn.setVisibility(View.VISIBLE);
                        cancelBtn.setAlpha(0f);
                        cancelBtn.animate().alpha(1f).setDuration(180).start();
                    }
                } else {
                    searchTd.reverseTransition(180);
                    if (cancelBtn != null) cancelBtn.setVisibility(View.GONE);
                }
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                updateSearchClearIcon();
                if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
                final String q = s.toString().trim();
                pendingSearch = new Runnable() {
                    public void run() {
                        if (!q.equals(query)) {
                            query = q;
                            memFirst[currentType] = 0;
                            memTop[currentType] = 0;
                            reload(0, 0);
                        }
                    }
                };
                handler.postDelayed(pendingSearch, 250);
            }
        });
        searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, -2, 1f));

        cancelBtn = text("取消", 14, p.accent);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setPadding(dp(10), dp(8), dp(4), dp(8));
        Motion.pressFeedback(cancelBtn, 0.94f);
        cancelBtn.setVisibility(View.GONE);
        cancelBtn.setClickable(true);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                exitSearch();
            }
        });
        searchRow.addView(cancelBtn, new LinearLayout.LayoutParams(-2, -2));

        btnSelect = text("多选", 13, p.accent);
        btnSelect.setGravity(Gravity.CENTER);
        GlassDrawable btnSelBg = GlassDrawable.tonal(this, p.accentSoft, dp(18)).asGlass();
        btnSelBg.setBorder(p.dark ? 0x2E4C94FF : 0x222E7BF6, Math.max(1, Math.round(dp(0.8f))));
        btnSelect.setBackground(btnSelBg);
        btnSelect.setPadding(dp(14), dp(8), dp(14), dp(8));
        btnSelect.setMinHeight(dp(36));
        btnSelect.setClickable(true);
        btnSelect.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selecting = true;
                selectedIds.clear();
                refreshSelectBar();
                refreshVisibleSelectionUi(true);
            }
        });
        Motion.pressFeedback(btnSelect, 0.93f);
        LinearLayout.LayoutParams bslp = new LinearLayout.LayoutParams(-2, -2);
        bslp.leftMargin = dp(8);
        searchRow.addView(btnSelect, bslp);
        search.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (searchClearIcon == null || search.getCompoundDrawables()[2] == null) return false;
                if (search.getWidth() <= 0 || e.getX() < search.getWidth() - dp(42)) return false;
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                    clearSearchImmediate();
                    return true;
                }
                return e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN;
            }
        });

        pageView.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));

        selectBar = buildSelectBar();
        selectBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(-1, -2);
        sblp.topMargin = dp(4);
        pageView.addView(selectBar, sblp);

        pageView.addView(buildFilterBar(), new LinearLayout.LayoutParams(-1, -2));

        countText = text("", 12.5f, p.sub);
        countText.setPadding(dp(4), dp(6), 0, dp(2));
        pageView.addView(countText);

        FrameLayout gridFrame = new FrameLayout(this);
        pageView.addView(gridFrame, new LinearLayout.LayoutParams(-1, 0, 1f));

        adapter = new CardAdapter();
        grid = new GridView(this);
        grid.setNumColumns(2);
        grid.setHorizontalSpacing(dp(12));
        grid.setVerticalSpacing(dp(12));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        grid.setPadding(dp(1), dp(10), dp(1), dp(96));
        grid.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        grid.setAdapter(adapter);
        Motion.bindGridItemMotion(grid);
        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                QslCard c = adapter.getItem(pos);
                if (selecting) {
                    toggleSelect(c.id);
                } else if (c.type == 1) {
                    showCardActions(c, v);
                } else {
                    openDetail(c, v);
                }
            }
        });
        grid.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                QslCard c = adapter.getItem(pos);
                if (selecting) toggleSelect(c.id);
                else enterSelect(c.id);
                return true;
            }
        });
        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int state) {
            }

            public void onScroll(AbsListView v, int first, int visible, int total) {
                requestDockBlur(false);
                Motion.driveGlassScrollLight(v);
                if (hasMore && !loading && total > 0 && first + visible >= total - 6) loadMore();
            }
        });
        gridFrame.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        return pageView;
    }

    private LinearLayout navItem(String label, final int index) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setClickable(true);
        // 胶囊底色层与图标层分离：未选中时只隐藏胶囊底，图标常显并随选中态变色
        FrameLayout iconBox = new FrameLayout(this);
        FrameLayout pill = new FrameLayout(this);
        GlassDrawable pillGlass = GlassDrawable.tonal(this, p.accentSoft, dp(15)).asGlass();
        pillGlass.setBorder(p.dark ? 0x364C94FF : 0x2A2E7BF6, Math.max(1, Math.round(dp(0.7f))));
        pill.setBackground(pillGlass);
        pill.setAlpha(0f);
        navPills[index] = pill;
        iconBox.addView(pill, new FrameLayout.LayoutParams(dp(48), dp(28)));

        NavIcon icon = new NavIcon(this, index, p.sub);
        navIcons[index] = icon;
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(22), dp(22));
        ilp.gravity = Gravity.CENTER;
        iconBox.addView(icon, ilp);
        v.addView(iconBox, new LinearLayout.LayoutParams(dp(48), dp(28)));

        TextView t = text(label, 11, p.sub);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(2), 0, 0);
        navLabels[index] = t;
        v.addView(t);
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                selectPage(index);
            }
        });
        Motion.pressFeedback(v, 0.93f);
        return v;
    }

    private View pillTabItem(int idx) {
        if (navPills == null || idx < 0 || idx >= navPills.length || navPills[idx] == null) return null;
        android.view.ViewParent box = navPills[idx].getParent();
        if (!(box instanceof View)) return null;
        android.view.ViewParent item = ((View) box).getParent();
        return item instanceof View ? (View) item : null;
    }

    private void refreshNavAppearance(boolean animate) {
        for (int i = 0; i < navLabels.length; i++) {
            boolean active = i == page;
            int col = active ? p.accent : p.sub;
            navLabels[i].setTextColor(col);
            navLabels[i].setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            navIcons[i].setIconColor(col);
            if (navPills != null && navPills[i] != null && active && animate
                    && Motion.animationsEnabled(this)) {
                Motion.pop(navIcons[i]);
            }
        }

        if (navPills != null && navPills[0] != null) {
            if (!animate || !Motion.animationsEnabled(this)) {
                for (int i = 0; i < navPills.length; i++) {
                    View pill = navPills[i];
                    if (pill == null) continue;
                    cancelPillAnim(pill);
                    pill.animate().setListener(null).cancel();
                    boolean active = i == page;
                    pill.setAlpha(active ? 1f : 0f);
                    pill.setTranslationX(0f);
                    pill.setScaleX(1f);
                    pill.setScaleY(1f);
                }
            } else {
                // 找到当前屏幕上最显眼的旧胶囊（兼容快速连点与横滑松手交接），新胶囊从旧胶囊屏幕原位连续滑出
                int sourceIdx = -1;
                float bestAlpha = 0.05f;
                for (int j = 0; j < navPills.length; j++) {
                    if (j != page && navPills[j] != null && navPills[j].getAlpha() > bestAlpha) {
                        bestAlpha = navPills[j].getAlpha();
                        sourceIdx = j;
                    }
                }
                if (sourceIdx < 0 && lastNavIndex >= 0 && lastNavIndex != page) sourceIdx = lastNavIndex;

                final View activePill = navPills[page];
                cancelPillAnim(activePill);
                activePill.animate().setListener(null).cancel();
                float pw = activePill.getWidth();
                float ph = activePill.getHeight();
                activePill.setPivotX(pw > 0 ? pw / 2f : dp(24));
                activePill.setPivotY(ph > 0 ? ph / 2f : dp(14));
                activePill.setScaleX(1f);
                activePill.setScaleY(1f);

                float startTx = 0f;
                int refIdx = sourceIdx >= 0 ? sourceIdx : lastNavIndex;
                if (sourceIdx >= 0) {
                    View srcItem = pillTabItem(sourceIdx);
                    View dstItem = pillTabItem(page);
                    if (srcItem != null && dstItem != null && srcItem.getParent() == dstItem.getParent()
                            && srcItem.getWidth() > 0 && dstItem.getWidth() > 0) {
                        float srcCenter = srcItem.getLeft() + srcItem.getWidth() * 0.5f
                                + navPills[sourceIdx].getTranslationX();
                        float dstCenter = dstItem.getLeft() + dstItem.getWidth() * 0.5f;
                        startTx = srcCenter - dstCenter;
                    } else {
                        startTx = sourceIdx > page ? dp(36) : -dp(36);
                    }
                } else if (refIdx >= 0 && refIdx != page) {
                    startTx = refIdx > page ? dp(36) : -dp(36);
                }
                if (Math.abs(startTx) < 1f && sourceIdx >= 0 && sourceIdx != page) {
                    startTx = (sourceIdx > page ? 1f : -1f) * Math.max(pw, dp(88));
                }
                animatePillFluidGlide(activePill, startTx);

                for (int j = 0; j < navPills.length; j++) {
                    if (j == page || navPills[j] == null) continue;
                    View oldPill = navPills[j];
                    cancelPillAnim(oldPill);
                    oldPill.animate().setListener(null).cancel();
                    oldPill.setScaleX(1f);
                    oldPill.setScaleY(1f);
                    if (j != sourceIdx && oldPill.getAlpha() <= 0.01f) {
                        oldPill.setAlpha(0f);
                        oldPill.setTranslationX(0f);
                    } else {
                        oldPill.animate().alpha(0f).translationX(0f).scaleX(1f).scaleY(1f)
                                .setDuration(j == sourceIdx ? 190 : 150)
                                .setInterpolator(Motion.EASE_OUT).start();
                    }
                }
            }
        }
        lastNavIndex = page;
    }

    private void cancelPillAnim(View pill) {
        if (pill == null) return;
        Object tag = pill.getTag(R.id.tag_pill_anim);
        if (tag instanceof android.animation.ValueAnimator) {
            ((android.animation.ValueAnimator) tag).cancel();
        }
        pill.setTag(R.id.tag_pill_anim, null);
    }

    /** 超流体 Dock 胶囊滑行：位移走 pagerSettle 磁吸曲线，同时按时间包络做液态拉伸/回弹，0 起 0 止绝不瞬跳。 */
    private void animatePillFluidGlide(final View pill, final float startTx) {
        cancelPillAnim(pill);
        pill.animate().setListener(null).cancel();
        pill.setAlpha(1f);
        pill.setTranslationX(startTx);
        pill.setScaleX(1f);
        pill.setScaleY(1f);
        if (!Motion.animationsEnabled(this)) {
            pill.setTranslationX(0f);
            return;
        }
        float pw = pill.getWidth();
        pill.setPivotX(pw > 0 ? pw * 0.5f : dp(36));
        float ph = pill.getHeight();
        pill.setPivotY(ph > 0 ? ph * 0.5f : dp(15));
        final android.view.animation.Interpolator posCurve = new android.view.animation.Interpolator() {
            final android.animation.TimeInterpolator c = Motion.pagerSettleCurve(0.15f);
            @Override
            public float getInterpolation(float input) {
                return c.getInterpolation(input);
            }
        };
        final android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(370);
        va.setInterpolator(new android.view.animation.LinearInterpolator());
        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                float t = animation.getAnimatedFraction();
                float posT = posCurve.getInterpolation(t);
                pill.setTranslationX(startTx * (1f - posT));
                float st = Motion.fluidStretch(t);
                pill.setScaleX(1f + st);
                pill.setScaleY(1f - st * 0.34f);
                pill.setAlpha(1f);
            }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cleaned = false;
            private void finish(boolean settle) {
                if (cleaned) return;
                cleaned = true;
                if (pill.getTag(R.id.tag_pill_anim) == va) pill.setTag(R.id.tag_pill_anim, null);
                if (settle) {
                    pill.setAlpha(1f);
                    pill.setTranslationX(0f);
                    pill.setScaleX(1f);
                    pill.setScaleY(1f);
                }
            }
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                finish(true);
            }
            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                finish(false);
            }
        });
        pill.setTag(R.id.tag_pill_anim, va);
        va.start();
    }

    private void updateSubTitleForPage(int index, boolean animate) {
        if (subTitle == null) return;
        String want = index == 1 ? "寄出每一份空中约定" : (index == 2 ? "备份数据与个性偏好" : "记录每一次空中相遇");
        if (!want.contentEquals(subTitle.getText())) {
            subTitle.setText(want);
            if (animate && !firstShow && Motion.animationsEnabled(this)) {
                subTitle.animate().cancel();
                subTitle.setAlpha(0.35f);
                subTitle.setTranslationY(dp(5));
                subTitle.animate().alpha(1f).translationY(0f).setDuration(260)
                        .setInterpolator(Motion.EASE_OUT).start();
            } else {
                subTitle.setAlpha(1f);
                subTitle.setTranslationY(0f);
            }
        }
    }

    /** 再点当前已选中的 Dock Tab：平滑滚回列表顶部并给图标一次弹性与胶囊柔光波反馈。 */
    private void handleRetapCurrentTab(int index) {
        if (firstShow) return;
        if (index == 0 || index == 1) {
            if (grid != null && adapter != null && adapter.getCount() > 0) {
                if (Motion.animationsEnabled(this)) grid.smoothScrollToPosition(0);
                else grid.setSelection(0);
            }
        } else if (index == 2 && settingsPage != null) {
            if (Motion.animationsEnabled(this)) settingsPage.smoothScrollTo(0, 0);
            else settingsPage.scrollTo(0, 0);
        }
        if (navIcons != null && index >= 0 && index < navIcons.length) {
            Motion.pop(navIcons[index]);
        }
        if (navPills != null && index >= 0 && index < navPills.length && navPills[index] != null) {
            if (navPills[index].getBackground() instanceof GlassDrawable) {
                ((GlassDrawable) navPills[index].getBackground()).pulse();
            }
        }
    }

    private void selectPage(int index) {
        selectPage(index, true);
    }

    private void selectPage(int index, boolean playTransition) {
        if (index < 0 || index > 2) return;
        if (swipeAnimating && index != page) {
            // 用户横滑途中又点了 Dock：立即取消未完成交接并清理快照，绝不留残影
            cancelSwipeCommitNow();
        }
        updateSubTitleForPage(index, playTransition);
        if (index == page) {
            if (playTransition) handleRetapCurrentTab(index);
            return;
        }
        if (selecting) {
            selecting = false;
            selectedIds.clear();
            refreshSelectBar();
        }
        int from = page;
        if (page == 0 || page == 1) saveScroll();
        page = index;
        boolean list = index == 0 || index == 1;
        if (list) currentType = index;
        updateChips();
        listPage.setVisibility(list ? View.VISIBLE : View.GONE);
        settingsPage.setVisibility(list ? View.GONE : View.VISIBLE);
        fab.setVisibility(list ? View.VISIBLE : View.GONE);
        if (!list) emptyView.setVisibility(View.GONE);
        refreshNavAppearance(true);
        if (list) {
            int cols = index == 1 ? 1 : 2;
            boolean colsChanged = grid.getNumColumns() != cols;
            grid.setNumColumns(cols);
            // 命中邻页预取缓存：同帧写入新数据 + 新列数，杜绝“旧数据按新列数闪排一帧”
            PageSnapshot cached = pageCache.get(pageKey(index, query));
            if (cached != null) {
                applyPageSnapshotUi(cached, memFirst[index], 0);
            } else {
                if (colsChanged || (from == 0 || from == 1)) {
                    adapter.items.clear();
                    adapter.notifyDataSetChanged();
                }
                emptyView.setVisibility(View.GONE);
            }
        }
        if (playTransition) animatePage(list ? listPage : settingsPage, list, from, index);
        if (list) reload(memFirst[index], memTop[index]);
    }

    // ===================== 主页面左右横滑切换 =====================

    private View currentPageSurface() {
        return page == 2 ? settingsPage : listPage;
    }

    /** 手指拖动时 1:1 满透明度跟手（不做 0.90 打折与变灰露底，零粘滞感）。 */
    private void applySwipeTransform(float tx) {
        View s = currentPageSurface();
        s.animate().setListener(null).cancel();
        s.setTranslationX(tx);
        s.setScaleX(1f);
        s.setScaleY(1f);
        s.setAlpha(1f);
        if (emptyView != null && (page == 0 || page == 1)
                && emptyView.getVisibility() == View.VISIBLE) {
            emptyView.animate().setListener(null).cancel();
            emptyView.setTranslationX(tx);
            emptyView.setScaleX(1f);
            emptyView.setScaleY(1f);
            emptyView.setAlpha(1f);
        }
    }

    private void resetSwipeSurfacesStatic() {
        Motion.resetVisualState(listPage);
        Motion.resetVisualState(settingsPage);
        if (emptyView != null) Motion.resetVisualState(emptyView);
    }

    private void updateSwipeDockPill(float effDx, boolean canSwitch) {
        if (navPills == null || navPills[page] == null) return;
        View pill = navPills[page];
        cancelPillAnim(pill);
        pill.animate().setListener(null).cancel();
        pill.setScaleX(1f);
        pill.setScaleY(1f);
        if (!canSwitch) {
            pill.setTranslationX(effDx * 0.12f);
            return;
        }
        int target = effDx < 0 ? page + 1 : page - 1;
        if (target < 0 || target > 2 || navPills[target] == null) {
            pill.setTranslationX(effDx * 0.12f);
            return;
        }
        View curItem = pillTabItem(page);
        View tgtItem = pillTabItem(target);
        float prog = Math.min(1f, Math.abs(effDx) / Math.max(1f, pagerContent.getWidth() * 0.45f));
        if (curItem != null && tgtItem != null && curItem.getParent() == tgtItem.getParent()
                && curItem.getWidth() > 0) {
            float centers = (tgtItem.getLeft() + tgtItem.getWidth() * 0.5f)
                    - (curItem.getLeft() + curItem.getWidth() * 0.5f);
            pill.setTranslationX(prog * centers);
        } else {
            pill.setTranslationX(prog * (target > page ? 1 : -1) * pagerContent.getWidth() * 0.24f);
        }
        // 跟手拖动时按手指位移比例施加轻微液态拉伸，增强胶囊被“捏住拖走”的质感
        float dragStretch = prog * 0.16f;
        pill.setScaleX(1f + dragStretch);
        pill.setScaleY(1f - dragStretch * 0.3f);
    }

    private void cancelSwipeBounce() {
        if (swipeBounceAnim != null) {
            android.animation.ValueAnimator a = swipeBounceAnim;
            swipeBounceAnim = null;
            a.cancel();
        }
    }

    private void cancelSwipeCommitNow() {
        if (swipeCommitAnim != null) {
            android.animation.ValueAnimator a = swipeCommitAnim;
            swipeCommitAnim = null;
            a.cancel();
        }
        swipeAnimating = false;
    }

    /** 松手未达阈值时沿惯性曲线回弹归位：页面与 Dock 胶囊共用一个 ValueAnimator，严格同步。 */
    private void cancelSwipeVisual(boolean animate) {
        cancelSwipeBounce();
        final View cur = currentPageSurface();
        final View empty = ((page == 0 || page == 1) && emptyView != null
                && emptyView.getVisibility() == View.VISIBLE) ? emptyView : null;
        final View pill = (navPills != null && navPills[page] != null) ? navPills[page] : null;

        if (!animate || !Motion.animationsEnabled(this)) {
            resetSwipeSurfacesStatic();
            if (pill != null) {
                pill.animate().setListener(null).cancel();
                pill.setTranslationX(0f);
                pill.setAlpha(1f);
                pill.setScaleX(1f);
                pill.setScaleY(1f);
            }
            return;
        }
        cur.animate().setListener(null).cancel();
        if (empty != null) empty.animate().setListener(null).cancel();
        if (pill != null) pill.animate().setListener(null).cancel();

        final float sCur = cur.getTranslationX();
        final float sEmpty = empty != null ? empty.getTranslationX() : 0f;
        final float sPill = pill != null ? pill.getTranslationX() : 0f;

        android.animation.ValueAnimator bounce = android.animation.ValueAnimator.ofFloat(0f, 1f);
        swipeBounceAnim = bounce;
        bounce.setDuration(340);
        bounce.setInterpolator(Motion.pagerSettleCurve(0.16f));
        bounce.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                float f = ((Float) animation.getAnimatedValue()).floatValue();
                float k = 1f - f;
                cur.setTranslationX(sCur * k);
                cur.setAlpha(1f);
                cur.setScaleX(1f);
                cur.setScaleY(1f);
                if (empty != null) {
                    empty.setTranslationX(sEmpty * k);
                    empty.setAlpha(1f);
                    empty.setScaleX(1f);
                    empty.setScaleY(1f);
                }
                if (pill != null) {
                    pill.setTranslationX(sPill * k);
                    float kScale = pill.getScaleX() + (1f - pill.getScaleX()) * Math.min(1f, f * 1.8f);
                    pill.setScaleX(kScale);
                    pill.setScaleY(1f - (kScale - 1f));
                }
            }
        });
        bounce.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean done = false;
            private void finish(boolean snap) {
                if (done) return;
                done = true;
                if (swipeBounceAnim == bounce) swipeBounceAnim = null;
                if (snap) {
                    cur.setTranslationX(0f);
                    cur.setAlpha(1f);
                    cur.setScaleX(1f);
                    cur.setScaleY(1f);
                    if (empty != null) {
                        empty.setTranslationX(0f);
                        empty.setAlpha(1f);
                        empty.setScaleX(1f);
                        empty.setScaleY(1f);
                    }
                    if (pill != null) pill.setTranslationX(0f);
                }
            }
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                finish(true);
            }
            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                // 被新手势打断时直接停在当时位置，不往回跳
                finish(false);
            }
        });
        bounce.start();
    }

    private void commitSwipePage(final int target) {
        commitSwipePage(target, 0f);
    }

    private Bitmap capturePagerSnapshot(int w, int h) {
        if (w <= 0 || h <= 0 || pagerContent == null) return null;
        float lTx = listPage.getTranslationX();
        float sTx = settingsPage.getTranslationX();
        float eTx = emptyView != null ? emptyView.getTranslationX() : 0f;
        Bitmap bmp = null;
        try {
            // 临时归零位移把当前页面完整合成画到 Bitmap，画完立刻恢复，保证画面 100% 原位不变
            listPage.setTranslationX(0f);
            settingsPage.setTranslationX(0f);
            if (emptyView != null) emptyView.setTranslationX(0f);
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            pagerContent.draw(c);
        } catch (Throwable ignored) {
            if (bmp != null) {
                try { bmp.recycle(); } catch (Throwable t2) {}
            }
            bmp = null;
        } finally {
            listPage.setTranslationX(lTx);
            settingsPage.setTranslationX(sTx);
            if (emptyView != null) emptyView.setTranslationX(eTx);
        }
        return bmp;
    }

    private void commitSwipePage(final int target, final float vx) {
        if (target < 0 || target > 2 || target == page) {
            cancelSwipeVisual(true);
            return;
        }
        cancelSwipeBounce();

        if (!Motion.animationsEnabled(this)) {
            cancelSwipeCommitNow();
            resetSwipeSurfacesStatic();
            firstShow = false;
            selectPage(target, false);
            resetSwipeSurfacesStatic();
            swipeAnimating = false;
            return;
        }

        cancelSwipeCommitNow();

        final int fromPage = page;
        final float dir = target > fromPage ? -1f : 1f; // 去下一页向左滑出 (-1)，回上一页向右滑出 (+1)
        final int w = Math.max(1, pagerContent.getWidth());
        final int h = Math.max(1, pagerContent.getHeight());
        final float startTx = currentPageSurface().getTranslationX();

        // 抓旧页像素快照（含空态），页面与胶囊同时从当前屏幕原位无缝接力滑移
        Bitmap snap = capturePagerSnapshot(w, h);
        final ImageView snapView = new ImageView(this);
        snapView.setScaleType(ImageView.ScaleType.FIT_XY);
        if (snap != null) snapView.setImageBitmap(snap);
        pagerContent.addView(snapView, new FrameLayout.LayoutParams(w, h));
        snapView.setTranslationX(startTx);

        resetSwipeSurfacesStatic();
        emptyView.setVisibility(View.GONE);

        firstShow = false;
        selectPage(target, false); // 同步切换页面状态 + 写入预取缓存数据与正确列数
        swipeAnimating = true;

        final View inSurface = target == 2 ? settingsPage : listPage;
        final float inStart = startTx - dir * w;
        final float outEnd = dir * w;
        final float delta = outEnd - startTx;
        final float velocityWeight = w > 0 ? Math.min(0.28f, Math.abs(vx) / (w * 32f)) : 0.12f;

        inSurface.setTranslationX(inStart);
        inSurface.setAlpha(1f);
        inSurface.setScaleX(1f);
        inSurface.setScaleY(1f);
        if ((target == 0 || target == 1) && emptyView != null
                && emptyView.getVisibility() == View.VISIBLE) {
            emptyView.setTranslationX(inStart);
            emptyView.setAlpha(1f);
            emptyView.setScaleX(1f);
            emptyView.setScaleY(1f);
        }

        final Bitmap fSnap = snap;
        final android.animation.ValueAnimator commit = android.animation.ValueAnimator.ofFloat(0f, 1f);
        swipeCommitAnim = commit;
        commit.setDuration(350);
        commit.setInterpolator(Motion.pagerSettleCurve(velocityWeight));
        commit.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                float f = ((Float) animation.getAnimatedValue()).floatValue();
                snapView.setTranslationX(startTx + delta * f);
                float ix = inStart + delta * f;
                inSurface.setTranslationX(ix);
                inSurface.setAlpha(1f);
                inSurface.setScaleX(1f);
                inSurface.setScaleY(1f);
                if ((target == 0 || target == 1) && emptyView != null
                        && emptyView.getVisibility() == View.VISIBLE) {
                    emptyView.setTranslationX(ix);
                }
            }
        });
        commit.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cleaned = false;
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (cleaned) return;
                cleaned = true;
                if (swipeCommitAnim == commit) swipeCommitAnim = null;
                try {
                    if (snapView.getParent() != null) pagerContent.removeView(snapView);
                    snapView.setImageDrawable(null);
                    if (fSnap != null && !fSnap.isRecycled()) fSnap.recycle();
                } catch (Throwable ignored) {
                }
                resetSwipeSurfacesStatic();
                swipeAnimating = false;
            }
        });
        commit.start();
    }

    private float pagerTopOf(View child) {
        if (child == null) return -100000f;
        float y = 0f;
        View cur = child;
        while (cur != null && cur != pagerContent) {
            y += cur.getTop();
            android.view.ViewParent p = cur.getParent();
            if (!(p instanceof View)) break;
            cur = (View) p;
        }
        return y;
    }

    private boolean touchInsideChild(MotionEvent ev, View child, float extraPad) {
        if (child == null || child.getVisibility() != View.VISIBLE || child.getHeight() <= 0) return false;
        float top = pagerTopOf(child);
        float y = ev.getY();
        return y >= top - extraPad && y <= top + child.getHeight() + extraPad;
    }

    private class SwipePagerFrameLayout extends FrameLayout {
        private float downX, downY;
        private boolean dragging, verticalLocked, excludedStart, gestureActive, childDisallow, takeoverDone;
        private final int touchSlop;
        private int activePointerId = -1;
        private android.view.VelocityTracker vt;

        SwipePagerFrameLayout(android.content.Context context) {
            super(context);
            touchSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        }

        private void resetGesture() {
            dragging = false;
            gestureActive = false;
            verticalLocked = false;
            childDisallow = false;
            takeoverDone = false;
            activePointerId = -1;
            if (vt != null) {
                vt.recycle();
                vt = null;
            }
        }

        private int activeIndex(MotionEvent ev) {
            if (activePointerId == -1) return 0;
            int idx = ev.findPointerIndex(activePointerId);
            return idx >= 0 ? idx : 0;
        }

        private void switchActivePointerAfterUp(MotionEvent ev) {
            int upIdx = ev.getActionIndex();
            if (upIdx < ev.getPointerCount() && ev.getPointerId(upIdx) == activePointerId) {
                int newIdx = upIdx == 0 ? 1 : 0;
                if (newIdx < ev.getPointerCount()) {
                    activePointerId = ev.getPointerId(newIdx);
                    downX = ev.getX(newIdx);
                    downY = ev.getY(newIdx);
                    if (gestureActive && !takeoverDone) {
                        // 正在跟手拖动时切换手指：补偿 downX 使位移不跳变
                        float curTx = currentPageSurface().getTranslationX();
                        downX = ev.getX(newIdx) - curTx;
                    }
                    if (vt != null) {
                        vt.clear();
                        vt.addMovement(ev);
                    }
                }
            }
        }

        @Override
        public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            super.requestDisallowInterceptTouchEvent(disallowIntercept);
            if (disallowIntercept) {
                childDisallow = true;
                if (dragging || gestureActive) {
                    dragging = false;
                    gestureActive = false;
                    cancelSwipeVisual(true);
                }
            }
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                resetGesture();
                activePointerId = ev.getPointerId(0);
                downX = ev.getX();
                downY = ev.getY();
                vt = android.view.VelocityTracker.obtain();
                vt.addMovement(ev);
                // 排除底部悬浮 Dock 区域、搜索栏（含光标拖动）、横向筛选栏与多选栏
                boolean nearBottomDock = ev.getY() > getHeight() - dp(108);
                excludedStart = nearBottomDock
                        || touchInsideChild(ev, searchRow, dp(2))
                        || touchInsideChild(ev, filterScroll, dp(4))
                        || touchInsideChild(ev, selectBar, dp(2));
                return false;
            }
            if (selecting || (search != null && search.hasFocus())
                    || excludedStart || childDisallow || verticalLocked) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) resetGesture();
                return false;
            }
            if (action == MotionEvent.ACTION_POINTER_UP) {
                switchActivePointerAfterUp(ev);
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (ev.getPointerCount() < 1) return false;
                if (vt != null) vt.addMovement(ev);
                int idx = activeIndex(ev);
                float dx = ev.getX(idx) - downX;
                float dy = ev.getY(idx) - downY;
                if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
                    verticalLocked = true;
                    return false;
                }
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    dragging = true;
                    gestureActive = true;
                    return true;
                }
                return false;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                resetGesture();
            }
            return false;
        }

        private boolean canOwnDragNow() {
            return !excludedStart && !childDisallow && !verticalLocked
                    && !selecting && (search == null || !search.hasFocus());
        }

        /** 交接动画途中用户再次滑屏：原地保留当前页面屏幕位移，取消交接并吸附快照层回收，手势无缝续接。 */
        private float interruptCommitForTouch() {
            if (!swipeAnimating) return currentPageSurface().getTranslationX();
            View surf = currentPageSurface();
            float txNow = surf.getTranslationX();
            cancelSwipeCommitNow();
            surf.setTranslationX(txNow);
            surf.setAlpha(1f);
            surf.setScaleX(1f);
            surf.setScaleY(1f);
            if ((page == 0 || page == 1) && emptyView != null
                    && emptyView.getVisibility() == View.VISIBLE) {
                emptyView.setTranslationX(txNow);
            }
            return txNow;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (vt != null && action == MotionEvent.ACTION_MOVE) {
                vt.addMovement(ev);
            }
            if (action == MotionEvent.ACTION_DOWN) {
                downX = ev.getX();
                downY = ev.getY();
                activePointerId = ev.getPointerId(0);
                takeoverDone = false;
                if (vt == null) vt = android.view.VelocityTracker.obtain();
                if (vt != null) vt.addMovement(ev);
                if (canOwnDragNow() && !swipeAnimating) {
                    dragging = true;
                    gestureActive = true;
                    return true;
                }
                dragging = false;
                gestureActive = false;
                // 交接动画途中手指按下：先持有事件不干扰动画，等真的横向滑动超过 slop 再接管
                if (swipeAnimating && canOwnDragNow()) return true;
                return false;
            }

            if (action == MotionEvent.ACTION_POINTER_UP) {
                switchActivePointerAfterUp(ev);
                return true;
            }

            if (action == MotionEvent.ACTION_MOVE) {
                int idx = activeIndex(ev);
                float curX = ev.getX(idx);
                float curY = ev.getY(idx);
                if (gestureActive && !canOwnDragNow()) {
                    gestureActive = false;
                    dragging = false;
                    cancelSwipeVisual(true);
                    return true;
                }
                if (!gestureActive) {
                    float rawDx = curX - downX;
                    float rawDy = curY - downY;
                    if (canOwnDragNow() && Math.abs(rawDx) > touchSlop && Math.abs(rawDx) > Math.abs(rawDy) * 1.25f) {
                        gestureActive = true;
                        dragging = true;
                    } else {
                        return true;
                    }
                }
                cancelSwipeBounce();
                if (swipeAnimating && !takeoverDone) {
                    float txNow = interruptCommitForTouch();
                    downX = curX - txNow;
                    downY = curY;
                    takeoverDone = true;
                    if (vt != null) vt.clear();
                }
                takeoverDone = true;
                float dx = curX - downX;
                boolean canSwitch = (dx < 0 && page < 2) || (dx > 0 && page > 0);
                // 可翻页方向 1:1 零延迟跟手；到边界时 0.26 橡皮筋阻尼
                float effDx = canSwitch ? dx : dx * 0.26f;
                applySwipeTransform(effDx);
                updateSwipeDockPill(effDx, canSwitch);
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean wasActive = gestureActive;
                int idx = activeIndex(ev);
                float dx = ev.getX(idx) - downX;
                float vx = 0f;
                if (wasActive && vt != null) {
                    try {
                        vt.computeCurrentVelocity(1000);
                        vx = vt.getXVelocity();
                    } catch (Throwable ignored) {
                    }
                }
                boolean cancelled = action == MotionEvent.ACTION_CANCEL;
                resetGesture();
                if (!wasActive) return true;
                if (cancelled) {
                    cancelSwipeVisual(true);
                    return true;
                }
                int target = dx < 0 ? page + 1 : page - 1;
                boolean inRange = target >= 0 && target <= 2;
                float w = Math.max(1f, getWidth());
                boolean byDistance = Math.abs(dx) >= w * 0.18f;
                boolean byVelocity = Math.abs(vx) >= dp(950) && (vx < 0) == (dx < 0) && Math.abs(dx) > dp(16);
                if (inRange && (byDistance || byVelocity)) {
                    commitSwipePage(target, vx);
                } else {
                    cancelSwipeVisual(true);
                }
                return true;
            }
            return true;
        }
    }

    private void animatePage(View incoming, boolean isList, int from, int index) {
        incoming.setVisibility(View.VISIBLE);
        incoming.setAlpha(1f);
        if (firstShow || !Motion.animationsEnabled(this)) {
            firstShow = false;
            incoming.animate().setListener(null).cancel();
            Motion.resetVisualState(incoming);
            incoming.setVisibility(View.VISIBLE);
            return;
        }
        incoming.animate().setListener(null).cancel();
        // 来卡 <-> 去卡共用列表容器：由 Dock 胶囊连续滑行 + 同帧缓存数据切换承担过渡，不闪屏；
        // 与设置页互切时做轻量淡入上浮过渡
        boolean crossSettings = (from == 2) != (index == 2);
        if (crossSettings) {
            incoming.setAlpha(0.25f);
            incoming.setTranslationY(dp(12));
            incoming.setTranslationX(0f);
        } else {
            incoming.setAlpha(1f);
            incoming.setTranslationX(0f);
            incoming.setTranslationY(dp(6));
        }
        incoming.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(240)
                .setInterpolator(Motion.EMPHASIZED).start();
    }

    private void saveScroll() {
        if (grid == null || adapter == null || adapter.getCount() == 0) return;
        int first = Math.max(0, grid.getFirstVisiblePosition());
        memFirst[currentType] = first;
        View ch = grid.getChildAt(0);
        if (ch != null) memTop[currentType] = ch.getTop() - grid.getPaddingTop();
    }

    private void updateSearchClearIcon() {
        if (search == null || searchClearIcon == null) return;
        boolean hasText = search.getText() != null && search.getText().length() > 0;
        android.graphics.drawable.Drawable curEnd = search.getCompoundDrawables()[2];
        if (hasText && curEnd != searchClearIcon) {
            search.setCompoundDrawables(searchIcon, null, searchClearIcon, null);
        } else if (!hasText && curEnd != null) {
            search.setCompoundDrawables(searchIcon, null, null, null);
        }
    }

    private void clearSearchImmediate() {
        if (search == null) return;
        search.setText("");
        updateSearchClearIcon();
        if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
        if (!query.isEmpty()) {
            query = "";
            memFirst[currentType] = 0;
            memTop[currentType] = 0;
            reload(0, 0);
        }
    }

    private void exitSearch() {
        // 用户主动点“取消”：清空搜索词、收起键盘并退出搜索输入态
        clearSearchImmediate();
        hideKeyboardOnly();
    }

    /** 只退出键盘与输入焦点，保留已输入的搜索词与过滤结果。 */
    private void hideKeyboardOnly() {
        if (search == null) return;
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        } catch (Exception ignored) {
        }
        if (search.hasFocus()) search.clearFocus();
        if (rootFrame != null) rootFrame.requestFocus();
        if (cancelBtn != null) cancelBtn.setVisibility(View.GONE);
    }

    /** 系统输入法显隐回调：键盘被手势下滑/按键收起时自动退出搜索输入态。 */
    void onImeVisibility(boolean nowVisible) {
        if (nowVisible == imeShown) return;
        boolean wasShown = imeShown;
        imeShown = nowVisible;
        if (wasShown && !nowVisible && search != null && search.hasFocus()) {
            hideKeyboardOnly();
        }
    }

    private void startImeVisibilityWatch() {
        if (imeDecor != null || rootFrame == null || getWindow() == null) return;
        imeDecor = getWindow().getDecorView();
        imeLayoutListener = new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            public void onGlobalLayout() {
                android.graphics.Rect r = new android.graphics.Rect();
                imeDecor.getWindowVisibleDisplayFrame(r);
                int fullH = getResources().getDisplayMetrics().heightPixels;
                int gap = fullH - (r.bottom - r.top);
                boolean visible = fullH > 0 && gap > fullH * 0.16f;
                onImeVisibility(visible);
            }
        };
        imeDecor.getViewTreeObserver().addOnGlobalLayoutListener(imeLayoutListener);
    }

    private final BackdropBlur dockBlur = new BackdropBlur();
    private GlassDrawable dockGlassRef;
    private View dockBlurBarView;
    private long lastDockBlurAt;
    private boolean dockBlurScheduled;

    private void setupDockBackdropBlur(View bar, GlassDrawable glass) {
        dockBlurBarView = bar;
        dockGlassRef = glass;
        glass.setBackdrop(dockBlur, bar);
        bar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                requestDockBlur(false);
            }
        });
        rootFrame.post(new Runnable() {
            @Override public void run() { requestDockBlur(true); }
        });
    }

    private void requestDockBlur(boolean immediate) {
        if (dockBlurBarView == null || mainShell == null || isFinishing()) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (immediate || !Motion.animationsEnabled(this) || now - lastDockBlurAt >= 56L) {
            if (dockBlurScheduled) {
                handler.removeCallbacks(dockBlurRunnable);
                dockBlurScheduled = false;
            }
            lastDockBlurAt = now;
            performDockBlur();
        } else if (!dockBlurScheduled) {
            dockBlurScheduled = true;
            handler.postDelayed(dockBlurRunnable, 56L);
        }
    }

    private final Runnable dockBlurRunnable = new Runnable() {
        @Override public void run() {
            dockBlurScheduled = false;
            lastDockBlurAt = android.os.SystemClock.uptimeMillis();
            performDockBlur();
        }
    };

    private void performDockBlur() {
        if (dockBlurBarView == null || mainShell == null || aurora == null || isFinishing()) return;
        if (android.os.Build.VERSION.SDK_INT >= 17 && isDestroyed()) return;
        int[] barLoc = new int[2];
        BackdropBlur.screenPosOf(dockBlurBarView, barLoc);
        int[] aurLoc = new int[2];
        BackdropBlur.screenPosOf(aurora, aurLoc);
        int barTopInAur = barLoc[1] - aurLoc[1];
        int pad = dp(36);
        int top = barTopInAur - pad;
        int bottom = barTopInAur + dockBlurBarView.getHeight() + pad;
        dockBlur.captureLayers(aurora, mainShell, p.bg, top, bottom);
        if (dockBlur.isReady() && dockGlassRef != null) {
            int wantTop = p.dark ? 0x8C1B283F : 0x8CFFFFFF;
            if (dockGlassRef.getFillTop() != wantTop) {
                dockGlassRef.setColors(wantTop, p.dark ? 0x84152034 : 0x84F2F8FF);
            }
        }
    }

    @Override
    protected void onDestroy() {
        cancelSwipeCommitNow();
        cancelSwipeBounce();
        handler.removeCallbacksAndMessages(null);
        pendingSearch = null;
        if (thumbs != null) thumbs.shutdown();
        if (imeDecor != null && imeLayoutListener != null
                && imeDecor.getViewTreeObserver().isAlive()) {
            imeDecor.getViewTreeObserver().removeOnGlobalLayoutListener(imeLayoutListener);
        }
        imeLayoutListener = null;
        imeDecor = null;
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // 分层返回：搜索框聚焦时第一次返回只收键盘保留搜索词；键盘收起后第二次返回清空搜索过滤；第三次正常退出
        if (search != null && search.hasFocus()) {
            hideKeyboardOnly();
            return;
        }
        if (query != null && !query.isEmpty()) {
            clearSearchImmediate();
            return;
        }
        super.onBackPressed();
    }

    private void maybeShowWhatsNew() {
        int code = 0;
        try {
            code = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception ignored) {
        }
        maybeShowWelcomeForVersion(code);
    }

    /** 2.0 大版本欢迎页：协议已同意且当前版本未展示过时，记录已读后跳转精美视觉欢迎页（取代旧纯文字弹窗）。 */
    void maybeShowWelcomeForVersion(int currentVersionCode) {
        try {
            if (currentVersionCode <= 0 || !Consent.hasAgreed(this)) return;
            SharedPreferences sp = getSharedPreferences("app", MODE_PRIVATE);
            int seen = sp.getInt("seen_version", 0);
            if (seen == currentVersionCode) return;
            sp.edit().putInt("seen_version", currentVersionCode).apply();
            startActivity(new Intent(this, WelcomeActivity.class));
            overridePendingTransition(R.anim.hyper_open_in, R.anim.hyper_hold);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_IMPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null && panel != null) {
            panel.importFrom(data.getData());
        }
        if (requestCode == REQ_EXPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null && panel != null) {
            panel.exportTo(data.getData());
        }
        if (requestCode == REQ_EXPORT_SAFETY && resultCode == RESULT_OK
                && data != null && data.getData() != null && panel != null) {
            panel.exportSafetyTo(data.getData());
        }
        if (requestCode == REQ_IMPORT_ADIF && resultCode == RESULT_OK
                && data != null && data.getData() != null && panel != null) {
            panel.importAdifFrom(data.getData());
        }
        if (requestCode == REQ_EXPORT_ADIF && resultCode == RESULT_OK
                && data != null && data.getData() != null && panel != null) {
            panel.exportAdifTo(data.getData());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("main_page", page);
        outState.putString("main_query", query);
        if (search != null) outState.putString("main_search_text", search.getText().toString());
        if (settingsPage != null) outState.putInt("settings_scroll", settingsPage.getScrollY());
    }

    @Override
    protected void onResume() {
        requestDockBlur(true);
        super.onResume();
        // 从详情/编辑/外部返回时列表数据可能已变化，先清空预取快照缓存，杜绝切 Tab 瞬间闪出旧卡片
        pageCache.clear();
        if (db == null || (page != 0 && page != 1)) return;
        saveScroll();
        reload(memFirst[currentType], memTop[currentType]);
    }

    private View buildEmpty() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(dp(24), 0, dp(24), dp(80));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackground(GlassDrawable.soft(this, p, 28));
        Ui.roundClip(card, dp(28), 0f);
        card.setPadding(dp(24), dp(28), dp(24), dp(28));

        WaveAccentView emblem = new WaveAccentView(this, p, WaveAccentView.KIND_EMBLEM);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(86), dp(86));
        elp.gravity = Gravity.CENTER;
        card.addView(emblem, elp);

        emptyTitle = text("还没有来卡", 17, p.text);
        emptyTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        emptyTitle.setGravity(Gravity.CENTER);
        emptyTitle.setPadding(0, dp(16), 0, 0);
        card.addView(emptyTitle, new LinearLayout.LayoutParams(-1, -2));

        emptySub = text("点右下角 + 记录第一张", 13, p.sub);
        emptySub.setGravity(Gravity.CENTER);
        emptySub.setPadding(0, dp(8), 0, 0);
        card.addView(emptySub, new LinearLayout.LayoutParams(-1, -2));

        outer.addView(card, new LinearLayout.LayoutParams(-1, -2));
        return outer;
    }

    private void open(Intent i) {
        startActivity(i);
        if (i.getBooleanExtra("src_has", false)) {
            // 带源卡片坐标：交由目标页做“一镜到底”几何展开，背景平滑淡入
            overridePendingTransition(R.anim.hyper_fade_soft, R.anim.hyper_hold);
        } else {
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        }
    }

    private void attachSourceRect(Intent i, View src) {
        if (src == null || src.getWidth() <= 0 || src.getHeight() <= 0) return;
        int[] loc = new int[2];
        src.getLocationInWindow(loc);
        i.putExtra("src_has", true);
        i.putExtra("src_l", loc[0]);
        i.putExtra("src_t", loc[1]);
        i.putExtra("src_r", loc[0] + src.getWidth());
        i.putExtra("src_b", loc[1] + src.getHeight());
    }

    private View buildFab() {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(GlassDrawable.accent(this, p, 18));
        Ui.roundClip(f, dp(18), 0f);
        android.widget.ImageView plus = new android.widget.ImageView(this);
        plus.setImageDrawable(new IconDrawable(IconDrawable.ADD, Color.WHITE));
        plus.setPadding(dp(15), dp(15), dp(15), dp(15));
        f.addView(plus, new FrameLayout.LayoutParams(-1, -1));
        f.setClickable(true);
        f.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, EditCardActivity.class);
                i.putExtra(EditCardActivity.EXTRA_TYPE, currentType);
                open(i);
            }
        });
        Motion.pressFeedback(f, 0.9f);
        return f;
    }

    private void confirmDelete(final QslCard c) {
        String who = c.callsign.isEmpty() ? "这张卡片" : c.callsign + " 的卡片";
        Ui.dialog(this)
                .setTitle("删除")
                .setMessage("删除" + who + "？照片也会一起删掉。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        db.delete(c.id);
                        pageCache.clear();
                        saveScroll();
                        reload(memFirst[currentType], memTop[currentType]);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String statusLabel(QslCard c) {
        if (c.done) return "已回卡";
        return c.sent ? "待回卡" : "待寄出";
    }

    private void openDetail(QslCard c) {
        openDetail(c, null);
    }

    private void openDetail(QslCard c, View src) {
        Intent i = new Intent(this, CardDetailActivity.class);
        i.putExtra(CardDetailActivity.EXTRA_ID, c.id);
        attachSourceRect(i, src);
        open(i);
    }

    /** 去卡：点一下只弹状态和编辑，不直接进编辑页。 */
    private void showCardActions(final QslCard c) {
        showCardActions(c, null);
    }

    private void showCardActions(final QslCard c, final View srcView) {
        String who = c.callsign.isEmpty() ? "这张卡片" : c.callsign;
        Ui.dialog(this)
                .setTitle(who + " · " + statusLabel(c))
                .setItems(new String[]{"修改回卡状态", "编辑卡片"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) showStatusPicker(c);
                        else {
                            Intent i = new Intent(MainActivity.this, EditCardActivity.class);
                            i.putExtra(EditCardActivity.EXTRA_ID, c.id);
                            attachSourceRect(i, srcView);
                            open(i);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showStatusPicker(final QslCard c) {
        String[] labels = {"待寄出", "待回卡", "已回卡"};
        int checked = c.done ? 2 : (c.sent ? 1 : 0);
        Ui.dialog(this)
                .setTitle("回卡状态")
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        db.setState(c.id, which >= 1, which == 2);
                        c.sent = which >= 1;
                        c.done = which == 2;
                        pageCache.clear();
                        refreshSingleCardById(c.id);
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private LinearLayout buildSelectBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(GlassDrawable.soft(this, p, 24));
        Ui.roundClip(bar, dp(24), 0f);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        bar.setMinimumHeight(dp(54));

        TextView cancel = text("取消", 13, p.text);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(GlassDrawable.tonal(this, p.field, dp(17)).asGlass());
        cancel.setPadding(dp(13), dp(8), dp(13), dp(8));
        Motion.pressFeedback(cancel, 0.95f);
        cancel.setClickable(true);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                exitSelect();
            }
        });
        bar.addView(cancel, new LinearLayout.LayoutParams(-2, -2));

        selectCountText = text("已选 0 张", 13.5f, p.text);
        selectCountText.setGravity(Gravity.CENTER);
        selectCountText.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(0, -2, 1f);
        mid.leftMargin = dp(6);
        mid.rightMargin = dp(6);
        bar.addView(selectCountText, mid);

        btnSelectAll = text("全选", 13, p.accent);
        btnSelectAll.setGravity(Gravity.CENTER);
        btnSelectAll.setBackground(GlassDrawable.tonal(this, p.accentSoft, dp(17)).asGlass());
        btnSelectAll.setPadding(dp(12), dp(8), dp(12), dp(8));
        Motion.pressFeedback(btnSelectAll, 0.95f);
        btnSelectAll.setClickable(true);
        btnSelectAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selectAll();
            }
        });
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(-2, -2);
        allLp.rightMargin = dp(8);
        bar.addView(btnSelectAll, allLp);

        TextView act = text("操作", 13, 0xFFFFFFFF);
        IconDrawable actArrow = new IconDrawable(IconDrawable.CHEVRON_DOWN, 0xFFFFFFFF);
        actArrow.setBounds(0, 0, dp(15), dp(15));
        act.setCompoundDrawables(null, null, actArrow, null);
        act.setCompoundDrawablePadding(dp(4));
        act.setTypeface(Typeface.DEFAULT_BOLD);
        act.setGravity(Gravity.CENTER);
        act.setBackground(GlassDrawable.accent(this, p, 17));
        Ui.roundClip(act, dp(17), 0f);
        act.setPadding(dp(14), dp(8), dp(10), dp(8));
        Motion.pressFeedback(act, 0.96f);
        act.setClickable(true);
        act.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selectionActions();
            }
        });
        bar.addView(act, new LinearLayout.LayoutParams(-2, -2));
        return bar;
    }

    private void enterSelect(long id) {
        selecting = true;
        selectedIds.clear();
        selectedIds.add(id);
        refreshSelectBar();
        refreshVisibleSelectionUi(true);
    }

    private void toggleSelect(long id) {
        if (!selectedIds.remove(id)) selectedIds.add(id);
        refreshSelectBar();
        refreshVisibleSelectionForId(id, true);
    }

    private void exitSelect() {
        selecting = false;
        selectedIds.clear();
        refreshSelectBar();
        refreshVisibleSelectionUi(false);
    }

    private void refreshVisibleSelectionUi(boolean animate) {
        refreshVisibleSelectionForId(-1L, animate);
    }

    /** 只原地更新屏幕内可见卡片的多选视觉（手绘打勾、描边淡入、文字让位），不再全表 notifyDataSetChanged 重绑照片和背景。 */
    private void refreshVisibleSelectionForId(long targetId, boolean animate) {
        if (grid == null || adapter == null) {
            if (adapter != null) adapter.notifyDataSetChanged();
            return;
        }
        int first = grid.getFirstVisiblePosition();
        int count = grid.getChildCount();
        boolean sawTarget = targetId < 0;
        for (int i = 0; i < count; i++) {
            int pos = first + i;
            if (pos < 0 || pos >= adapter.items.size()) continue;
            QslCard item = adapter.items.get(pos);
            if (targetId >= 0 && item.id != targetId) continue;
            View cv = grid.getChildAt(i);
            if (cv != null && cv.getTag() instanceof Holder) {
                sawTarget = true;
                Holder h = (Holder) cv.getTag();
                applySelectionVisual(h, item, animate);
                if (animate && targetId >= 0 && selectedIds.contains(targetId)) {
                    Motion.pop(cv);
                }
            }
        }
        if (targetId >= 0 && !sawTarget) {
            // 目标项暂不在屏幕内：只更新已选计数，不重排列表
        }
    }

    private void refreshSingleCardById(long cardIdToUpdate) {
        int pos = -1;
        for (int i = 0; i < adapter.items.size(); i++) {
            if (adapter.items.get(i).id == cardIdToUpdate) {
                pos = i;
                break;
            }
        }
        if (pos < 0) {
            // 状态变化后被当前状态筛选排除
            reload(memFirst[currentType], memTop[currentType]);
            return;
        }
        int first = grid.getFirstVisiblePosition();
        boolean rebound = false;
        for (int i = 0; i < grid.getChildCount(); i++) {
            if (first + i == pos) {
                View cv = grid.getChildAt(i);
                adapter.getView(pos, cv, grid);
                if (cv != null) {
                    if (cv.getBackground() instanceof GlassDrawable) {
                        ((GlassDrawable) cv.getBackground()).pulse();
                    }
                    Motion.confirmPulse(cv);
                }
                rebound = true;
                break;
            }
        }
        if (!rebound) adapter.notifyDataSetChanged();
    }

    private void refreshSelectBar() {
        if (selectBar == null) return;
        if (selecting && selectBar.getVisibility() != View.VISIBLE) {
            selectBar.setVisibility(View.VISIBLE);
            Motion.tabSwitchIn(selectBar, 0f, dp(6));
        } else {
            selectBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        }
        if (filterScroll != null) filterScroll.setVisibility(selecting ? View.GONE : View.VISIBLE);
        if (searchRow != null) searchRow.setVisibility(selecting ? View.GONE : View.VISIBLE);
        if (countText != null) countText.setVisibility(selecting ? View.GONE : View.VISIBLE);
        String newCountText = "已选 " + selectedIds.size() + " 张";
        if (!newCountText.contentEquals(selectCountText.getText())) {
            selectCountText.setText(newCountText);
            if (Motion.animationsEnabled(this)) {
                Motion.pop(selectCountText);
            }
        }
        if (btnSelect != null) btnSelect.setVisibility(selecting ? View.GONE : View.VISIBLE);
        if (btnSelectAll != null) {
            boolean allSel = adapter != null && !adapter.items.isEmpty()
                    && selectedIds.size() >= adapter.items.size();
            btnSelectAll.setText(allSel ? "全选 ✓" : "全选");
        }
        if (fab != null) {
            boolean showFab = !selecting && (page == 0 || page == 1);
            fab.setVisibility(showFab ? View.VISIBLE : View.GONE);
        }
    }

    private void selectionActions() {
        if (selectedIds.isEmpty()) {
            Toast.makeText(this, "先点卡片选中，再操作", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] items = {"全选", "合并为合卡（同呼号同方向）", "改类别", "改状态（仅去卡）", "删除选中的卡片"};
        Ui.dialog(this)
                .setTitle("批量操作")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) selectAll();
                        else if (which == 1) batchMergeMultiQso();
                        else if (which == 2) batchCategory();
                        else if (which == 3) batchStatus();
                        else batchDelete();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void selectAll() {
        selectedIds.clear();
        for (int i = 0; i < adapter.items.size(); i++) selectedIds.add(adapter.items.get(i).id);
        refreshSelectBar();
        refreshVisibleSelectionUi(true);
    }

    private void batchCategory() {
        if (selectedIds.isEmpty()) return;
        final String[] cats = new String[EditCardActivity.CATEGORIES.length + 1];
        System.arraycopy(EditCardActivity.CATEGORIES, 0, cats, 0, EditCardActivity.CATEGORIES.length);
        cats[cats.length - 1] = "不标注";
        Ui.dialog(this)
                .setTitle("把选中的 " + selectedIds.size() + " 张改为")
                .setItems(cats, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        String cat = which == cats.length - 1 ? "" : cats[which];
                        int n = db.batchSetCategory(new java.util.ArrayList<Long>(selectedIds), cat);
                        pageCache.clear();
                        Toast.makeText(MainActivity.this, "已更新 " + n + " 张", Toast.LENGTH_SHORT).show();
                        exitSelect();
                        reload(0, 0);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void batchStatus() {
        if (selectedIds.isEmpty()) return;
        if (currentType != 1) {
            Toast.makeText(this, "回卡状态只能改去卡", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] labels = {"待寄出", "待回卡", "已回卡"};
        Ui.dialog(this)
                .setTitle("把选中的 " + selectedIds.size() + " 张改为")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        int n = db.batchSetState(new java.util.ArrayList<Long>(selectedIds), which >= 1, which == 2);
                        pageCache.clear();
                        Toast.makeText(MainActivity.this, "已更新 " + n + " 张", Toast.LENGTH_SHORT).show();
                        exitSelect();
                        reload(0, 0);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void batchMergeMultiQso() {
        if (selectedIds.isEmpty()) {
            Toast.makeText(this, "先点卡片选中至少 2 张，再合并为合卡", Toast.LENGTH_SHORT).show();
            return;
        }
        // 按当前列表顺序排列，排在第一位选中卡片作为主卡
        final java.util.List<QslCard> picked = new java.util.ArrayList<QslCard>();
        for (QslCard c : adapter.items) {
            if (selectedIds.contains(c.id)) picked.add(c);
        }
        if (picked.size() < 2) {
            Toast.makeText(this, "请先选中至少 2 张卡片再合并为合卡", Toast.LENGTH_SHORT).show();
            return;
        }
        final QslCard mainCard = picked.get(0);
        for (int i = 1; i < picked.size(); i++) {
            QslCard o = picked.get(i);
            if (o.type != mainCard.type) {
                Toast.makeText(this, "只能合并同方向的卡片（全部来卡或全部去卡）", Toast.LENGTH_LONG).show();
                return;
            }
            if (!mainCard.callsign.equalsIgnoreCase(o.callsign)) {
                Toast.makeText(this, "只能合并相同呼号的卡片", Toast.LENGTH_LONG).show();
                return;
            }
        }

        Ui.dialog(this)
                .setTitle("合并为一张合卡？")
                .setMessage("将以「" + mainCard.callsign + "」排在最前的这张卡（日期 "
                        + new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(mainCard.date))
                        + "）作为主卡，把另外 " + (picked.size() - 1)
                        + " 张卡片的通联参数并入主卡的「其它确认的通联」列表（自动跳过完全相同的通联），并移除那 "
                        + (picked.size() - 1) + " 条单独卡片记录。\n\n"
                        + "主卡保留自己的照片与正反面图片；若其它卡片带有主卡没有的「不同照片」，为避免丢失照片系统会自动取消本次合并。")
                .setPositiveButton("合并", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        java.util.List<Long> otherIds = new java.util.ArrayList<Long>();
                        for (int i = 1; i < picked.size(); i++) otherIds.add(Long.valueOf(picked.get(i).id));
                        try {
                            db.mergeIntoCard(mainCard.id, otherIds);
                            int total = 1 + db.countExtraQsos(mainCard.id);
                            Toast.makeText(MainActivity.this,
                                    "已合并为一张合卡（含 " + total + " 条通联）", Toast.LENGTH_LONG).show();
                            pageCache.clear();
                            exitSelect();
                            saveScroll();
                            reload(0, 0);
                        } catch (Exception e) {
                            Ui.dialog(MainActivity.this)
                                    .setTitle("未执行合并")
                                    .setMessage(e.getMessage() == null ? "合并失败，数据未改动" : e.getMessage())
                                    .setPositiveButton("知道了", null)
                                    .show();
                            pageCache.clear();
                            exitSelect();
                            reload(0, 0);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void batchDelete() {
        if (selectedIds.isEmpty()) return;
        Ui.dialog(this)
                .setTitle("删除")
                .setMessage("删除选中的 " + selectedIds.size() + " 张卡片？照片也会一起删掉。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int n = db.batchDelete(new java.util.ArrayList<Long>(selectedIds));
                        pageCache.clear();
                        Toast.makeText(MainActivity.this, "已删除 " + n + " 张", Toast.LENGTH_SHORT).show();
                        exitSelect();
                        saveScroll();
                        reload(0, 0);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void maybeRemindOverdue() {
        try {
            final int n = db.overdueCount(30);
            if (n <= 0) return;
            String today = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
                    .format(new java.util.Date());
            android.content.SharedPreferences sp = getSharedPreferences("app", MODE_PRIVATE);
            if (today.equals(sp.getString("overdue_day", ""))) return;
            sp.edit().putString("overdue_day", today).apply();
            Ui.dialog(this)
                    .setTitle("回卡提醒")
                    .setMessage("有 " + n + " 张去卡寄出超过 30 天，还没收到回卡。")
                    .setPositiveButton("去看看", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            if (page != 1) selectPage(1);
                        }
                    })
                    .setNegativeButton("知道了", null)
                    .show();
        } catch (Exception ignored) {
        }
    }

    private String pageKey(int type, String q) {
        return type + "|" + q + "|" + fBand + "|" + fMode + "|" + fCategory + "|" + fStatus + "|" + fSort;
    }

    private PageSnapshot querySnapshotSync(String q, int type, String band, String mode,
                                           String cat, int status, int sort, int limit, int offset) {
        List<QslCard> list = db.page(q, type, band, mode, cat, status, offset, limit, sort);
        int total = offset == 0 ? db.count(q, type, band, mode, cat, status) : 0;
        java.util.Map<Long, Integer> extra = new java.util.HashMap<Long, Integer>();
        for (int i = 0; i < list.size(); i++) {
            QslCard c = list.get(i);
            try {
                extra.put(c.id, db.countExtraQsos(c.id));
            } catch (Throwable ignored) {
                extra.put(c.id, 0);
            }
        }
        return new PageSnapshot(list, total, extra);
    }

    private void applyPageSnapshotUi(PageSnapshot snap, int firstPos, int topOff) {
        int total = snap.total;
        loading = false;
        adapter.extraCounts.clear();
        adapter.extraCounts.putAll(snap.extraCounts);
        adapter.items.clear();
        adapter.items.addAll(snap.items);
        adapter.notifyDataSetChanged();
        hasMore = snap.items.size() == PAGE;
        String wantCount = (currentType == 0 ? "来卡 " : "去卡 ") + total + " 张";
        if (!wantCount.contentEquals(countText.getText())) {
            countText.setText(wantCount);
            if (Motion.animationsEnabled(this) && !firstShow) {
                countText.animate().cancel();
                countText.setAlpha(0.55f);
                countText.setTranslationY(dp(3));
                countText.animate().alpha(1f).translationY(0f).setDuration(220)
                        .setInterpolator(Motion.EASE_OUT).start();
            }
        }
        boolean empty = total == 0;
        if (empty) {
            if (query != null && !query.isEmpty()) {
                emptyTitle.setText("没有找到卡片");
                emptySub.setText("换个呼号或关键词试试");
            } else if (!fBand.isEmpty() || !fMode.isEmpty() || !fCategory.isEmpty()
                    || (currentType == 1 && fStatus >= 0)) {
                emptyTitle.setText("没有符合条件的卡片");
                emptySub.setText("点上面的筛选标签可以重置");
            } else {
                emptyTitle.setText(currentType == 0 ? "还没有来卡" : "还没有去卡");
                emptySub.setText("点右下角 + 记录第一张");
            }
        }
        boolean showEmpty = empty && (page == 0 || page == 1);
        emptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        if (showEmpty) {
            // 横滑交接途中若数据回来，空态与列表保持完全同步位移，不抢跑到 0
            emptyView.setTranslationX(currentPageSurface().getTranslationX());
        }
        // 移除原先每次 reload 都把列表 alpha 拉到 0.84 再淡回的做法（打字搜索时不停变暗闪烁）
        grid.animate().setListener(null).cancel();
        grid.setAlpha(1f);
        if (!empty && firstPos > 0 && firstPos < adapter.getCount()) {
            final int f = firstPos;
            final int off = topOff;
            grid.post(new Runnable() {
                public void run() {
                    if (!isFinishing() && !isDestroyed()) grid.setSelectionFromTop(f, off);
                }
            });
        }
    }

    private void reload(final int firstPos, final int topOff) {
        final int gen = ++loadGen;
        loading = true;
        hasMore = true;
        final String q = query;
        final int type = currentType;
        final String band = fBand, mode = fMode, cat = fCategory;
        final int status = fStatus, sort = fSort;
        final String cacheKey = type + "|" + q + "|" + band + "|" + mode + "|" + cat + "|" + status + "|" + sort;
        final int adjType = type == 0 ? 1 : 0;
        final String adjCacheKey = adjType + "|" + q + "|" + band + "|" + mode + "|" + cat + "|" + status + "|" + sort;

        new Thread(new Runnable() {
            public void run() {
                try {
                    final PageSnapshot snap = querySnapshotSync(q, type, band, mode, cat, status, sort, PAGE, 0);
                    // 同一后台线程顺带预取相邻列表 Tab 首页与合卡数量，切 Tab / 横滑命中即零等待
                    PageSnapshot adjSnap = null;
                    try {
                        adjSnap = querySnapshotSync(q, adjType, band, mode, cat, status, sort, PAGE, 0);
                    } catch (Throwable ignored) {
                    }
                    final PageSnapshot fAdj = adjSnap;
                    if (pageCache.size() > 48) pageCache.clear();
                    pageCache.put(cacheKey, snap);
                    if (fAdj != null) pageCache.put(adjCacheKey, fAdj);

                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (gen != loadGen || isFinishing() || isDestroyed()) return;
                            applyPageSnapshotUi(snap, firstPos, topOff);
                            // 修复：异步刷新完成绝不强行退出用户进行中的多选，仅原地同步可见项勾选态与计数
                            if (selecting) {
                                refreshSelectBar();
                                refreshVisibleSelectionUi(false);
                            }
                        }
                    });
                } catch (final Throwable err) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (gen == loadGen) loading = false; // 异常也必须复位 loading，防列表永久无法加载
                        }
                    });
                }
            }
        }).start();
    }

    private void loadMore() {
        if (loading) return;
        loading = true;
        final int gen = loadGen;
        final int offset = adapter.items.size();
        final String q = query;
        final int type = currentType;
        final String band = fBand, mode = fMode, cat = fCategory;
        final int status = fStatus, sort = fSort;
        new Thread(new Runnable() {
            public void run() {
                try {
                    final List<QslCard> more = db.page(q, type, band, mode, cat, status, offset, PAGE, sort);
                    final java.util.Map<Long, Integer> extra = new java.util.HashMap<Long, Integer>();
                    for (int i = 0; i < more.size(); i++) {
                        QslCard c = more.get(i);
                        try {
                            extra.put(c.id, db.countExtraQsos(c.id));
                        } catch (Throwable ignored) {
                        }
                    }
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (gen != loadGen) return; // 新 reload 接管了 loading 状态，不覆盖
                            loading = false;
                            if (isFinishing() || isDestroyed()) return;
                            adapter.extraCounts.putAll(extra);
                            adapter.items.addAll(more);
                            adapter.notifyDataSetChanged();
                            if (selecting) refreshSelectBar();
                            hasMore = more.size() == PAGE;
                        }
                    });
                } catch (Throwable err) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (gen == loadGen) loading = false;
                        }
                    });
                }
            }
        }).start();
    }

    private class CardAdapter extends BaseAdapter {
        final List<QslCard> items = new ArrayList<QslCard>();
        final java.util.Map<Long, Integer> extraCounts = new java.util.HashMap<Long, Integer>();

        public int getCount() {
            return items.size();
        }

        public QslCard getItem(int pos) {
            return items.get(pos);
        }

        public long getItemId(int pos) {
            return items.get(pos).id;
        }

        public View getView(int pos, View convert, ViewGroup parent) {
            FrameLayout f;
            Holder h;
            if (convert == null) {
                f = new FrameLayout(MainActivity.this);
                Ui.roundClip(f, dp(22), p.dark ? 0f : dp(1.5f));
                f.setLayoutParams(new AbsListView.LayoutParams(-1, dp(158)));

                ImageView img = new ImageView(MainActivity.this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackgroundColor(p.field);
                f.addView(img, new FrameLayout.LayoutParams(-1, -1));

                WaveAccentView wave = new WaveAccentView(MainActivity.this, p, WaveAccentView.KIND_WATERMARK);
                f.addView(wave, new FrameLayout.LayoutParams(-1, -1));

                View scrim = new View(MainActivity.this);
                scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[]{0xF20B111C, 0xCC0B111C, 0x800B111C, 0x330B111C, 0x000B111C}));
                FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, dp(112));
                slp.gravity = Gravity.BOTTOM;
                f.addView(scrim, slp);

                LinearLayout txt = new LinearLayout(MainActivity.this);
                txt.setOrientation(LinearLayout.VERTICAL);
                FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -2);
                tlp.gravity = Gravity.BOTTOM;
                tlp.leftMargin = dp(14);
                tlp.rightMargin = dp(14);
                tlp.bottomMargin = dp(12);
                f.addView(txt, tlp);

                TextView cs = text("", 17, p.text);
                cs.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                cs.setLetterSpacing(0.015f);
                cs.setSingleLine(true);
                txt.addView(cs);

                TextView meta = text("", 11.5f, p.sub);
                meta.setSingleLine(true);
                meta.setEllipsize(TextUtils.TruncateAt.END);
                meta.setPadding(0, dp(2), 0, 0);
                txt.addView(meta);

                TextView extra = text("", 11, p.sub);
                extra.setSingleLine(true);
                extra.setEllipsize(TextUtils.TruncateAt.END);
                extra.setPadding(0, dp(2), 0, 0);
                txt.addView(extra);

                TextView badge = text("", 11, p.accent);
                badge.setGravity(Gravity.CENTER);
                badge.setSingleLine(true);
                badge.setEllipsize(TextUtils.TruncateAt.END);
                badge.setMaxWidth(dp(112));
                badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                badge.setPadding(dp(10), dp(4), dp(10), dp(4));
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2);
                blp.gravity = Gravity.TOP | Gravity.END;
                blp.topMargin = dp(10);
                blp.rightMargin = dp(10);
                f.addView(badge, blp);

                CheckDotView selDot = new CheckDotView(MainActivity.this);
                FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(22), dp(22));
                dlp.gravity = Gravity.TOP | Gravity.START;
                dlp.leftMargin = dp(10);
                dlp.topMargin = dp(10);
                selDot.setVisibility(View.GONE);
                f.addView(selDot, dlp);

                View selFrame = new View(MainActivity.this);
                selFrame.setVisibility(View.GONE);
                f.addView(selFrame, new FrameLayout.LayoutParams(-1, -1));

                View stBar = new View(MainActivity.this);
                stBar.setVisibility(View.GONE);
                FrameLayout.LayoutParams stlp = new FrameLayout.LayoutParams(dp(4), dp(32));
                stlp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
                stlp.leftMargin = dp(12);
                f.addView(stBar, stlp);

                TextView bp = text("", 11, p.accent);
                bp.setGravity(Gravity.CENTER);
                bp.setSingleLine(true);
                bp.setTypeface(Typeface.DEFAULT_BOLD);
                bp.setBackground(GlassDrawable.tonal(MainActivity.this, p.accentSoft, dp(11)));
                bp.setPadding(dp(8), dp(3), dp(8), dp(3));
                bp.setVisibility(View.GONE);
                FrameLayout.LayoutParams bplp = new FrameLayout.LayoutParams(-2, -2);
                bplp.gravity = Gravity.TOP | Gravity.START;
                bplp.leftMargin = dp(12);
                bplp.topMargin = dp(10);
                f.addView(bp, bplp);

                h = new Holder(img, scrim, txt, cs, meta, extra, badge);
                h.wave = wave;
                h.statusBar = stBar;
                h.statusBarBg = new GradientDrawable();
                h.statusBarBg.setCornerRadius(dp(2));
                stBar.setBackground(h.statusBarBg);
                h.bandPill = bp;
                h.selDot = selDot;
                h.selFrame = selFrame;
                h.ringBg = new GradientDrawable();
                h.badgeOkBg = GlassDrawable.tonal(MainActivity.this, p.okBg, dp(14));
                h.badgeWarnBg = GlassDrawable.tonal(MainActivity.this, p.warnBg, dp(14));
                h.badgeInfoBg = GlassDrawable.tonal(MainActivity.this, p.infoBg, dp(14));
                h.badgeCatBg = GlassDrawable.tonal(MainActivity.this, p.accentSoft, dp(14));
                h.badgePhotoCatBg = GlassDrawable.tonal(MainActivity.this, 0x75131824, dp(14));
                h.badgePhotoCatBg.setBorder(0x33FFFFFF, Math.max(1, dp(0.6f)));
                h.rowCardBg = GlassDrawable.solidCard(MainActivity.this, p, 22);
                h.gridCardBg = GlassDrawable.soft(MainActivity.this, p, 22);
                f.setTag(h);
            } else {
                f = (FrameLayout) convert;
                h = (Holder) f.getTag();
            }
            // 不在 bind 阶段硬改 scale/alpha，避免按压/脉冲动画途中被刷新打断抽搐

            if (pos < 0 || pos >= items.size()) {
                if (convert instanceof FrameLayout) return convert;
                FrameLayout blank = new FrameLayout(MainActivity.this);
                blank.setLayoutParams(new AbsListView.LayoutParams(-1, 0));
                return blank;
            }
            final QslCard c = items.get(pos);
            final boolean row = c.type == 1;
            boolean showPhoto = c.type == 0 && c.frontPath != null && !c.frontPath.isEmpty();
            h.img.setVisibility(showPhoto ? View.VISIBLE : View.GONE);
            h.scrim.setVisibility(showPhoto ? View.VISIBLE : View.GONE);
            // 网格卡保持纯净柔光玻璃留白，频段/状态胶囊承担信息锚点，不再叠水印线条
            h.wave.setVisibility(View.GONE);

            ViewGroup.LayoutParams flp = f.getLayoutParams();
            int wantH = row ? dp(86) : dp(158);
            if (flp == null || flp.height != wantH || flp.width != -1) {
                f.setLayoutParams(new AbsListView.LayoutParams(-1, wantH));
            }

            FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) h.txt.getLayoutParams();
            tlp.width = -1;
            if (row) {
                tlp.gravity = Gravity.CENTER_VERTICAL;
                tlp.leftMargin = selecting ? dp(44) : dp(24);
                tlp.rightMargin = dp(104);
                tlp.bottomMargin = 0;
            } else {
                tlp.gravity = Gravity.BOTTOM;
                tlp.leftMargin = dp(14);
                tlp.rightMargin = dp(14);
                tlp.bottomMargin = dp(12);
            }
            h.txt.setLayoutParams(tlp);

            h.callsign.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            h.callsign.setTextColor(showPhoto ? Color.WHITE : p.text);
            h.meta.setTextColor(showPhoto ? 0xD9FFFFFF : p.sub);
            h.extra.setTextColor(showPhoto ? 0xCCFFFFFF : p.sub);
            h.extra.setVisibility((row || !showPhoto) ? View.VISIBLE : View.GONE);
            h.callsign.setText(c.callsign.isEmpty() ? "未命名" : c.callsign);

            StringBuilder sb = new StringBuilder();
            if (!c.band.isEmpty()) sb.append(c.band);
            if (!c.mode.isEmpty()) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(c.mode);
            }
            Integer extraCnt = extraCounts.get(c.id);
            int extraN = extraCnt != null ? extraCnt.intValue() : db.countExtraQsos(c.id);
            // 窄卡空间有限：多 QSO 合卡优先露出“合卡×N”，避免被末尾省略号截掉；时间放在详情页展示
            if (extraN > 0) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("合卡×").append(extraN + 1);
            } else if (!c.freq.isEmpty()) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(c.freq);
            }
            if (sb.length() == 0) sb.append(row ? "未填波段与模式" : (c.type == 1 ? "去卡" : "来卡"));
            h.meta.setText(sb);
            if (row) {
                StringBuilder ex = new StringBuilder(fmtDate(c.date));
                if (!c.category.isEmpty()) ex.append("  ·  ").append(c.category);
                if (!c.notes.isEmpty()) ex.append("  ·  ").append(c.notes);
                h.extra.setText(ex);
            } else if (!showPhoto) {
                StringBuilder ex = new StringBuilder(fmtDate(c.date));
                if (c.qth != null && !c.qth.isEmpty()) ex.append("  ·  ").append(c.qth);
                h.extra.setText(ex);
            }
            h.meta.setEllipsize(TextUtils.TruncateAt.END);

            h.badge.setMinWidth(row ? dp(54) : 0);
            FrameLayout.LayoutParams blp = (FrameLayout.LayoutParams) h.badge.getLayoutParams();
            if (row) {
                blp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
                blp.topMargin = 0;
                blp.rightMargin = dp(12);
            } else {
                blp.gravity = Gravity.TOP | Gravity.END;
                blp.topMargin = dp(10);
                blp.rightMargin = dp(10);
            }
            h.badge.setLayoutParams(blp);

            if (c.type == 1) {
                int tColor = c.done ? p.ok : (c.sent ? p.warn : p.info);
                GlassDrawable bbg = c.done ? h.badgeOkBg : (c.sent ? h.badgeWarnBg : h.badgeInfoBg);
                h.badge.setBackground(bbg);
                h.badge.setTextColor(tColor);
                h.badge.setText(c.done ? "已回卡" : (c.sent ? "待回卡" : "待寄出"));
                h.badge.setVisibility(View.VISIBLE);
                h.badge.setClickable(false);
                h.statusBarBg.setColor(tColor);
            } else {
                if (!c.category.isEmpty()) {
                    h.badge.setBackground(showPhoto ? h.badgePhotoCatBg : h.badgeCatBg);
                    h.badge.setTextColor(showPhoto ? Color.WHITE : p.accent);
                    h.badge.setText(c.category);
                    h.badge.setVisibility(View.VISIBLE);
                } else {
                    h.badge.setVisibility(View.GONE);
                }
                h.badge.setOnClickListener(null);
            }

            // 卡片背景复用 Holder 持有的独立实例：零重复分配，且每张卡的光斑互不串扰
            GlassDrawable wantBg = row ? h.rowCardBg : h.gridCardBg;
            if (f.getBackground() != wantBg) f.setBackground(wantBg);

            applySelectionVisual(h, c, false);

            if (showPhoto) {
                thumbs.load(c.frontPath, dp(320), h.img);
            } else {
                h.img.setTag(null);
                h.img.setImageDrawable(null);
            }
            return f;
        }
    }

    /** 统一计算某张卡在多选/普通态下的勾选圈、描边框、频段胶囊、状态竖条与文字缩进（支持局部无闪烁更新）。 */
        void applySelectionVisual(Holder h, QslCard c, boolean animate) {
            boolean row = c.type == 1;
            boolean showPhoto = !row && c.frontPath != null && !c.frontPath.isEmpty();
            boolean checked = selecting && selectedIds.contains(c.id);

            FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) h.txt.getLayoutParams();
            int wantLeft = row ? (selecting ? dp(44) : dp(24)) : dp(14);
            if (tlp.leftMargin != wantLeft) {
                tlp.leftMargin = wantLeft;
                h.txt.setLayoutParams(tlp);
            }

            if (row) {
                h.statusBar.setVisibility(selecting ? View.GONE : View.VISIBLE);
                h.bandPill.setVisibility(View.GONE);
            } else {
                h.statusBar.setVisibility(View.GONE);
                if (!selecting && !showPhoto && c.band != null && !c.band.isEmpty()) {
                    if (!c.band.contentEquals(h.bandPill.getText())) h.bandPill.setText(c.band);
                    h.bandPill.setVisibility(View.VISIBLE);
                } else {
                    h.bandPill.setVisibility(View.GONE);
                }
            }

            if (selecting) {
                FrameLayout.LayoutParams dlp = (FrameLayout.LayoutParams) h.selDot.getLayoutParams();
                int leftM = row ? dp(12) : dp(10);
                int topM = row ? 0 : dp(10);
                int grav = row ? (Gravity.START | Gravity.CENTER_VERTICAL) : (Gravity.TOP | Gravity.START);
                if (dlp.leftMargin != leftM || dlp.topMargin != topM || dlp.gravity != grav
                        || dlp.width != dp(22) || dlp.height != dp(22)) {
                    dlp.gravity = grav;
                    dlp.leftMargin = leftM;
                    dlp.topMargin = topM;
                    dlp.width = dp(22);
                    dlp.height = dp(22);
                    h.selDot.setLayoutParams(dlp);
                }
                h.selDot.setColors(p.accent, showPhoto ? Color.WHITE : p.sub,
                        showPhoto ? 0x66131824 : 0x80FFFFFF, Color.WHITE);
                h.selDot.setVisibility(View.VISIBLE);
                if (animate) h.selDot.setCheckedAnimated(checked);
                else h.selDot.setCheckedImmediate(checked);
            } else {
                h.selDot.setVisibility(View.GONE);
                h.selDot.setCheckedImmediate(false);
            }

            h.ringBg.setCornerRadius(dp(22));
            h.ringBg.setColor(showPhoto ? 0x263482FF : 0x123482FF);
            h.ringBg.setStroke(Math.max(2, dp(2.2f)), p.accent);
            h.selFrame.setBackground(h.ringBg);
            h.selFrame.animate().cancel();
            if (checked) {
                h.selFrame.setVisibility(View.VISIBLE);
                if (animate) {
                    h.selFrame.setAlpha(0.2f);
                    h.selFrame.animate().alpha(1f).setDuration(200).start();
                } else {
                    h.selFrame.setAlpha(1f);
                }
            } else {
                if (animate && h.selFrame.getVisibility() == View.VISIBLE && Motion.animationsEnabled(MainActivity.this)) {
                    final View frameRef = h.selFrame;
                    h.selFrame.animate().alpha(0f).setDuration(150).withEndAction(new Runnable() {
                        public void run() {
                            frameRef.setVisibility(View.GONE);
                            frameRef.setAlpha(1f);
                        }
                    }).start();
                } else {
                    h.selFrame.setVisibility(View.GONE);
                    h.selFrame.setAlpha(1f);
                }
            }
        }

    private static class Holder {
        final ImageView img;
        final View scrim;
        final LinearLayout txt;
        final TextView callsign;
        final TextView meta;
        final TextView extra;
        final TextView badge;
        TextView bandPill;
        View statusBar;
        GradientDrawable statusBarBg;
        GradientDrawable ringBg;
        GlassDrawable badgeOkBg, badgeWarnBg, badgeInfoBg, badgeCatBg, badgePhotoCatBg;
        GlassDrawable rowCardBg, gridCardBg;
        WaveAccentView wave;
        CheckDotView selDot;
        View selFrame;

        Holder(ImageView img, View scrim, LinearLayout txt, TextView callsign, TextView meta,
               TextView extra, TextView badge) {
            this.img = img;
            this.scrim = scrim;
            this.txt = txt;
            this.callsign = callsign;
            this.meta = meta;
            this.extra = extra;
            this.badge = badge;
        }
    }

    private String fmtDate(long ms) {
        if (ms <= 0) return "无日期";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms));
    }

    private static class NavIcon extends View {
        static final int IN = 0;
        static final int OUT = 1;
        static final int GEAR = 2;
        private final int kind;
        private int color;
        private int targetColor;
        private android.animation.ValueAnimator colorAnim;
        private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        NavIcon(Context c, int kind, int color) {
            super(c);
            this.kind = kind;
            this.color = color;
            this.targetColor = color;
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeCap(Paint.Cap.ROUND);
            strokeP.setStrokeJoin(Paint.Join.ROUND);
            dotP.setStyle(Paint.Style.FILL);
        }

        void setIconColor(int c) {
            if (c == targetColor && (colorAnim == null || !colorAnim.isRunning())) return;
            targetColor = c;
            if (colorAnim != null) {
                colorAnim.cancel();
                colorAnim = null;
            }
            if (!Motion.animationsEnabled(getContext()) || color == c) {
                color = c;
                invalidate();
                return;
            }
            final int from = color;
            colorAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            colorAnim.setDuration(200);
            colorAnim.setInterpolator(Motion.EASE_OUT);
            colorAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                private final android.animation.ArgbEvaluator ae = new android.animation.ArgbEvaluator();
                @Override
                public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                    color = (Integer) ae.evaluate(animation.getAnimatedFraction(), from, targetColor);
                    invalidate();
                }
            });
            colorAnim.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (colorAnim != null) {
                colorAnim.cancel();
                colorAnim = null;
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            float s = Math.min(w, h);
            float cx = w / 2f;
            float cy = h / 2f;
            float r = s * 0.34f;
            strokeP.setStrokeWidth(s * 0.078f);
            strokeP.setColor(color);
            dotP.setColor(color);
            if (kind == IN) {
                path.reset();
                path.moveTo(cx - r * 1.05f, cy + r * 0.4f);
                path.lineTo(cx - r * 0.6f, cy + r * 1.05f);
                path.lineTo(cx + r * 0.6f, cy + r * 1.05f);
                path.lineTo(cx + r * 1.05f, cy + r * 0.4f);
                cv.drawPath(path, strokeP);
                cv.drawLine(cx, cy - r * 1.2f, cx, cy + r * 0.15f, strokeP);
                cv.drawLine(cx - r * 0.42f, cy - r * 0.28f, cx, cy + r * 0.15f, strokeP);
                cv.drawLine(cx + r * 0.42f, cy - r * 0.28f, cx, cy + r * 0.15f, strokeP);
            } else if (kind == OUT) {
                path.reset();
                path.moveTo(cx - r * 1.1f, cy - r * 0.4f);
                path.lineTo(cx + r * 1.2f, cy - r * 1.1f);
                path.lineTo(cx + r * 0.3f, cy + r * 1.1f);
                path.lineTo(cx - r * 0.35f, cy + r * 0.3f);
                path.close();
                cv.drawPath(path, strokeP);
                cv.drawLine(cx - r * 0.35f, cy + r * 0.3f, cx + r * 1.2f, cy - r * 1.1f, strokeP);
            } else {
                float x0 = cx - r * 1.1f;
                float x1 = cx + r * 1.1f;
                cv.drawLine(x0, cy - r * 0.68f, x1, cy - r * 0.68f, strokeP);
                cv.drawLine(x0, cy, x1, cy, strokeP);
                cv.drawLine(x0, cy + r * 0.68f, x1, cy + r * 0.68f, strokeP);
                cv.drawCircle(cx + r * 0.3f, cy - r * 0.68f, s * 0.072f, dotP);
                cv.drawCircle(cx - r * 0.4f, cy, s * 0.072f, dotP);
                cv.drawCircle(cx + r * 0.55f, cy + r * 0.68f, s * 0.072f, dotP);
            }
        }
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
}
