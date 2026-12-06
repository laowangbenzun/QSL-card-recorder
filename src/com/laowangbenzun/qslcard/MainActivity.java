package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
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

public class MainActivity extends Activity {

    private static final int PAGE = 60;

    private Palette p;
    public static final int REQ_IMPORT = 9101;
    public static final int REQ_EXPORT = 9102;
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
    private TextView selectCountText;
    private android.widget.HorizontalScrollView filterScroll;
    private TextView btnSelect;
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
        int merged = db.dedupeOutgoing();
        if (merged > 0) {
            Toast.makeText(this, "已合并 " + merged + " 条重复的去卡", Toast.LENGTH_LONG).show();
        }
        thumbs = new ThumbLoader(this);

        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (p.dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(p.bg);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        root.addView(shell, new FrameLayout.LayoutParams(-1, -1));

        // 顶栏
        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.setPadding(dp(16), dp(12), dp(16), dp(6));
        shell.addView(headRow, new LinearLayout.LayoutParams(-1, -2));

        TextView title = text("QSL 卡片记录", 24, p.text);
        title.setTypeface(null, Typeface.BOLD);
        headRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        // 内容区
        FrameLayout content = new FrameLayout(this);
        shell.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        listPage = buildListPage();
        content.addView(listPage, new FrameLayout.LayoutParams(-1, -1));

        emptyView = buildEmpty();
        emptyView.setVisibility(View.GONE);
        content.addView(emptyView, new FrameLayout.LayoutParams(-1, -1));

        settingsPage = new ScrollView(this);
        panel = new SettingsPanel(this, p, new Runnable() {
            public void run() {
                memFirst[0] = 0;
                memFirst[1] = 0;
                reload(0, 0);
            }
        });
        settingsPage.addView(panel, new LinearLayout.LayoutParams(-1, -2));
        settingsPage.setVisibility(View.GONE);
        content.addView(settingsPage, new FrameLayout.LayoutParams(-1, -1));

        // 分隔线 + 底部导航
        View divider = new View(this);
        divider.setBackgroundColor(p.divider);
        shell.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(p.card);
        bar.setPadding(dp(8), dp(6), dp(8), dp(8));
        navLabels = new TextView[3];
        navIcons = new NavIcon[3];
        String[] names = {"来卡", "去卡", "设置"};
        for (int i = 0; i < 3; i++) {
            bar.addView(navItem(names[i], i), new LinearLayout.LayoutParams(0, dp(52), 1f));
        }
        shell.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        // 悬浮按钮
        fab = buildFab();
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(dp(56), dp(56));
        flp.gravity = Gravity.BOTTOM | Gravity.END;
        flp.rightMargin = dp(20);
        flp.bottomMargin = dp(80);
        root.addView(fab, flp);

        loadFilters();
        setContentView(root);
        selectPage(0);
        updateChips();
        maybeRemindOverdue();
        maybeShowWhatsNew();
    }

    private TextView addChip(String label, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(12);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        t.setClickable(true);
        t.setOnClickListener(l);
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
        filterBar.setPadding(0, dp(8), dp(4), 0);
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
        chipReset.setTextColor(Palette.ACCENT);
        hs.addView(filterBar, new LinearLayout.LayoutParams(-2, -2));
        filterScroll = hs;
        return hs;
    }

    private void setChipActive(TextView t, boolean active) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(active ? 0x263482FF : p.field);
        bg.setCornerRadius(dp(14));
        t.setBackground(bg);
        t.setTextColor(active ? Palette.ACCENT : p.sub);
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
        new AlertDialog.Builder(this)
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
        search.setTextSize(15);
        search.setSingleLine(true);
        GradientDrawable searchIdle = new GradientDrawable();
        searchIdle.setColor(p.field);
        searchIdle.setCornerRadius(dp(14));

        GradientDrawable searchFocus = new GradientDrawable();
        searchFocus.setColor(p.card);
        searchFocus.setCornerRadius(dp(14));
        searchFocus.setStroke(dp(1.5f), 0x663482FF);

        final android.graphics.drawable.TransitionDrawable searchTd =
                new android.graphics.drawable.TransitionDrawable(
                        new android.graphics.drawable.Drawable[]{searchIdle, searchFocus});
        searchTd.setCrossFadeEnabled(true);
        search.setBackground(searchTd);
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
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
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, -2, 1f));

        cancelBtn = text("取消", 14, Palette.ACCENT);
        cancelBtn.setPadding(dp(12), dp(6), dp(2), dp(6));
        cancelBtn.setVisibility(View.GONE);
        cancelBtn.setClickable(true);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                exitSearch();
            }
        });
        searchRow.addView(cancelBtn, new LinearLayout.LayoutParams(-2, -2));

        btnSelect = text("多选", 13, Palette.ACCENT);
        btnSelect.setPadding(dp(10), dp(6), dp(2), dp(6));
        btnSelect.setClickable(true);
        btnSelect.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selecting = true;
                selectedIds.clear();
                refreshSelectBar();
                adapter.notifyDataSetChanged();
            }
        });
        searchRow.addView(btnSelect, new LinearLayout.LayoutParams(-2, -2));
        pageView.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));
        pageView.addView(buildFilterBar(), new LinearLayout.LayoutParams(-1, -2));

        countText = text("", 12, p.sub);
        countText.setPadding(dp(4), dp(8), 0, 0);
        pageView.addView(countText);

        selectBar = buildSelectBar();
        selectBar.setVisibility(View.GONE);
        pageView.addView(selectBar, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout gridFrame = new FrameLayout(this);
        pageView.addView(gridFrame, new LinearLayout.LayoutParams(-1, 0, 1f));

        adapter = new CardAdapter();
        grid = new GridView(this);
        grid.setNumColumns(2);
        grid.setHorizontalSpacing(dp(10));
        grid.setVerticalSpacing(dp(10));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(10), 0, dp(96));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                QslCard c = adapter.getItem(pos);
                if (selecting) {
                    toggleSelect(c.id);
                } else if (c.type == 1) {
                    showCardActions(c);
                } else {
                    openDetail(c);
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
        NavIcon icon = new NavIcon(this, index, p.sub);
        navIcons[index] = icon;
        v.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = text(label, 11, p.sub);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(3), 0, 0);
        navLabels[index] = t;
        v.addView(t);
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                selectPage(index);
            }
        });
        return v;
    }

    private void selectPage(int index) {
        if (index == page) return;
        int from = page;
        if (page == 0 || page == 1) saveScroll();
        page = index;
        boolean list = index == 0 || index == 1;
        if (list) currentType = index;
        updateChips();
        listPage.setVisibility(list ? View.VISIBLE : View.GONE);
        settingsPage.setVisibility(list ? View.GONE : View.VISIBLE);
        fab.setVisibility(list ? View.VISIBLE : View.GONE);
        emptyView.setVisibility(View.GONE);
        for (int i = 0; i < navLabels.length; i++) {
            boolean active = i == index;
            navLabels[i].setTextColor(active ? Palette.ACCENT : p.sub);
            navLabels[i].setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            navIcons[i].setIconColor(active ? Palette.ACCENT : p.sub);
        }
        if (list) {
            int cols = index == 1 ? 1 : 2;
            if (grid.getNumColumns() != cols) {
                grid.setNumColumns(cols);
                adapter.notifyDataSetChanged();
            }
        }
        animatePage(list ? listPage : settingsPage, list, from, index);
        if (list) reload(0, 0);
    }

    private void animatePage(View incoming, boolean isList, int from, int index) {
        incoming.setVisibility(View.VISIBLE);
        if (firstShow) {
            firstShow = false;
            incoming.setAlpha(1f);
            incoming.setTranslationX(0f);
            incoming.setTranslationY(0f);
            return;
        }
        float startX = 0f;
        float startY = 0f;
        if (isList && (from == 0 || from == 1) && from != index) {
            startX = index > from ? dp(18) : -dp(18);
        } else if (!isList) {
            startY = dp(10);
        }
        incoming.setAlpha(0f);
        incoming.setTranslationX(startX);
        incoming.setTranslationY(startY);
        incoming.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(200).start();
    }

    private void saveScroll() {
        if (grid == null || adapter == null || adapter.getCount() == 0) return;
        memFirst[currentType] = Math.max(0, grid.getFirstVisiblePosition());
    }

    private void exitSearch() {
        if (search == null) return;
        search.setText("");
        search.clearFocus();
        if (cancelBtn != null) cancelBtn.setVisibility(View.GONE);
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        if (search != null && search.hasFocus()) {
            exitSearch();
            return;
        }
        super.onBackPressed();
    }

    private void maybeShowWhatsNew() {
        try {
            int code = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            SharedPreferences sp = getSharedPreferences("app", MODE_PRIVATE);
            int seen = sp.getInt("seen_version", 0);
            if (seen > 0 && code > seen) {
                Changelog.Entry e = Changelog.ALL[0];
                StringBuilder sb = new StringBuilder();
                for (String it : e.items) sb.append("\u00b7 ").append(it).append("\n");
                new AlertDialog.Builder(this)
                        .setTitle("已更新到 " + e.version)
                        .setMessage(sb.toString().trim())
                        .setPositiveButton("知道了", null)
                        .show();
            }
            sp.edit().putInt("seen_version", code).apply();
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
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (db == null || (page != 0 && page != 1)) return;
        saveScroll();
        reload(memFirst[currentType], memTop[currentType]);
    }

    private View buildEmpty() {
        LinearLayout e = new LinearLayout(this);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setGravity(Gravity.CENTER);
        e.setPadding(dp(24), 0, dp(24), dp(60));

        emptyTitle = text("还没有来卡", 17, p.text);
        emptyTitle.setTypeface(null, Typeface.BOLD);
        emptyTitle.setGravity(Gravity.CENTER);
        e.addView(emptyTitle, new LinearLayout.LayoutParams(-1, -2));

        emptySub = text("点右下角 + 记录第一张", 13, p.sub);
        emptySub.setGravity(Gravity.CENTER);
        emptySub.setPadding(0, dp(6), 0, 0);
        e.addView(emptySub, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private void open(Intent i) {
        startActivity(i);
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }

    private View buildFab() {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Palette.ACCENT);
        f.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, bg));
        f.setElevation(dp(6));
        TextView plus = text("+", 30, Color.WHITE);
        plus.setGravity(Gravity.CENTER);
        f.addView(plus, new FrameLayout.LayoutParams(-1, -1));
        f.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, EditCardActivity.class);
                i.putExtra(EditCardActivity.EXTRA_TYPE, currentType);
                open(i);
            }
        });
        return f;
    }

    private void confirmDelete(final QslCard c) {
        String who = c.callsign.isEmpty() ? "这张卡片" : c.callsign + " 的卡片";
        new AlertDialog.Builder(this)
                .setTitle("删除")
                .setMessage("删除" + who + "？照片也会一起删掉。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        db.delete(c.id);
                        if (c.frontPath != null) new File(c.frontPath).delete();
                        if (c.backPath != null) new File(c.backPath).delete();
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
        Intent i = new Intent(this, CardDetailActivity.class);
        i.putExtra(CardDetailActivity.EXTRA_ID, c.id);
        open(i);
    }

    /** 去卡：点一下只弹状态和编辑，不直接进编辑页。 */
    private void showCardActions(final QslCard c) {
        String who = c.callsign.isEmpty() ? "这张卡片" : c.callsign;
        new AlertDialog.Builder(this)
                .setTitle(who + " · " + statusLabel(c))
                .setItems(new String[]{"修改回卡状态", "编辑卡片"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) showStatusPicker(c);
                        else {
                            Intent i = new Intent(MainActivity.this, EditCardActivity.class);
                            i.putExtra(EditCardActivity.EXTRA_ID, c.id);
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
        new AlertDialog.Builder(this)
                .setTitle("回卡状态")
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        db.setState(c.id, which >= 1, which == 2);
                        c.sent = which >= 1;
                        c.done = which == 2;
                        adapter.notifyDataSetChanged();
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
        bar.setPadding(0, dp(6), 0, 0);
        TextView cancel = text("取消", 13, Palette.ACCENT);
        cancel.setPadding(dp(4), dp(4), dp(8), dp(4));
        cancel.setClickable(true);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                exitSelect();
            }
        });
        bar.addView(cancel, new LinearLayout.LayoutParams(-2, -2));
        selectCountText = text("已选 0 张", 13, p.text);
        selectCountText.setGravity(Gravity.CENTER);
        bar.addView(selectCountText, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView act = text("操作 ▾", 13, Palette.ACCENT);
        act.setPadding(dp(8), dp(4), dp(4), dp(4));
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
        adapter.notifyDataSetChanged();
    }

    private void toggleSelect(long id) {
        if (!selectedIds.remove(id)) selectedIds.add(id);
        refreshSelectBar();
        adapter.notifyDataSetChanged();
    }

    private void exitSelect() {
        selecting = false;
        selectedIds.clear();
        refreshSelectBar();
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void refreshSelectBar() {
        if (selectBar == null) return;
        selectBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        if (filterScroll != null) filterScroll.setVisibility(selecting ? View.GONE : View.VISIBLE);
        selectCountText.setText("已选 " + selectedIds.size() + " 张");
        if (btnSelect != null) btnSelect.setVisibility(selecting ? View.GONE : View.VISIBLE);
    }

    private void selectionActions() {
        if (selectedIds.isEmpty()) {
            Toast.makeText(this, "先点卡片选中，再操作", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] items = {"全选", "改类别", "改状态（仅去卡）", "删除选中的卡片"};
        new AlertDialog.Builder(this)
                .setTitle("批量操作")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) selectAll();
                        else if (which == 1) batchCategory();
                        else if (which == 2) batchStatus();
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
        adapter.notifyDataSetChanged();
    }

    private void batchCategory() {
        if (selectedIds.isEmpty()) return;
        final String[] cats = new String[EditCardActivity.CATEGORIES.length + 1];
        System.arraycopy(EditCardActivity.CATEGORIES, 0, cats, 0, EditCardActivity.CATEGORIES.length);
        cats[cats.length - 1] = "不标注";
        new AlertDialog.Builder(this)
                .setTitle("把选中的 " + selectedIds.size() + " 张改为")
                .setItems(cats, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        String cat = which == cats.length - 1 ? "" : cats[which];
                        int n = 0;
                        for (Long id : new java.util.ArrayList<Long>(selectedIds)) {
                            QslCard c = db.get(id.longValue());
                            if (c == null) continue;
                            c.category = cat;
                            if (db.update(c) > 0) n++;
                        }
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
        new AlertDialog.Builder(this)
                .setTitle("把选中的 " + selectedIds.size() + " 张改为")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        int n = 0;
                        for (Long id : new java.util.ArrayList<Long>(selectedIds)) {
                            db.setState(id.longValue(), which >= 1, which == 2);
                            n++;
                        }
                        Toast.makeText(MainActivity.this, "已更新 " + n + " 张", Toast.LENGTH_SHORT).show();
                        exitSelect();
                        reload(0, 0);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void batchDelete() {
        if (selectedIds.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle("删除")
                .setMessage("删除选中的 " + selectedIds.size() + " 张卡片？照片也会一起删掉。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int n = 0;
                        for (Long id : new java.util.ArrayList<Long>(selectedIds)) {
                            QslCard c = db.get(id.longValue());
                            if (c == null) continue;
                            if (db.delete(c.id) > 0) n++;
                            if (c.frontPath != null) new File(c.frontPath).delete();
                            if (c.backPath != null) new File(c.backPath).delete();
                        }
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
            new AlertDialog.Builder(this)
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

    private void reload(final int firstPos, final int topOff) {
        final int gen = ++loadGen;
        loading = true;
        hasMore = true;
        final String q = query;
        final int type = currentType;
        new Thread(new Runnable() {
            public void run() {
                final List<QslCard> first = db.page(q, type, fBand, fMode, fCategory, fStatus, 0, PAGE, fSort);
                final int total = db.count(q, type, fBand, fMode, fCategory, fStatus);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (gen != loadGen) return;
                        if (selecting) exitSelect();
                        adapter.items.clear();
                        adapter.items.addAll(first);
                        adapter.notifyDataSetChanged();
                        loading = false;
                        hasMore = first.size() == PAGE;
                        countText.setText((currentType == 0 ? "来卡 " : "去卡 ") + total + " 张");
                        boolean empty = total == 0;
                        if (empty) {
                            if (!q.isEmpty()) {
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
                        emptyView.setVisibility(empty && (page == 0 || page == 1)
                                ? View.VISIBLE : View.GONE);
                        if (!empty && firstPos > 0 && firstPos < adapter.getCount()) {
                            final int f = firstPos;
                            grid.post(new Runnable() {
                                public void run() {
                                    if (gen == loadGen) grid.setSelection(f);
                                }
                            });
                        }
                    }
                });
            }
        }).start();
    }

    private void loadMore() {
        loading = true;
        final int gen = loadGen;
        final int offset = adapter.items.size();
        final String q = query;
        final int type = currentType;
        new Thread(new Runnable() {
            public void run() {
                final List<QslCard> more = db.page(q, type, fBand, fMode, fCategory, fStatus, offset, PAGE, fSort);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (gen != loadGen) return;
                        adapter.items.addAll(more);
                        adapter.notifyDataSetChanged();
                        loading = false;
                        hasMore = more.size() == PAGE;
                    }
                });
            }
        }).start();
    }

    private class CardAdapter extends BaseAdapter {
        final List<QslCard> items = new ArrayList<QslCard>();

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
                GradientDrawable bgd = new GradientDrawable();
                bgd.setColor(p.card);
                bgd.setCornerRadius(dp(18));
                f.setBackground(bgd);
                f.setClipToOutline(true);
                f.setLayoutParams(new AbsListView.LayoutParams(-1, dp(150)));

                ImageView img = new ImageView(MainActivity.this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackgroundColor(p.field);
                f.addView(img, new FrameLayout.LayoutParams(-1, -1));

                View scrim = new View(MainActivity.this);
                scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[]{0xD9000000, 0x00000000}));
                FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, dp(72));
                slp.gravity = Gravity.BOTTOM;
                f.addView(scrim, slp);

                LinearLayout txt = new LinearLayout(MainActivity.this);
                txt.setOrientation(LinearLayout.VERTICAL);
                FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2);
                tlp.gravity = Gravity.BOTTOM;
                tlp.leftMargin = dp(12);
                tlp.rightMargin = dp(12);
                tlp.bottomMargin = dp(9);
                f.addView(txt, tlp);

                TextView cs = text("", 16, Color.WHITE);
                cs.setTypeface(null, Typeface.BOLD);
                cs.setSingleLine(true);
                txt.addView(cs);

                TextView meta = text("", 11, 0xCCFFFFFF);
                meta.setSingleLine(true);
                meta.setEllipsize(TextUtils.TruncateAt.END);
                meta.setPadding(0, dp(1), 0, 0);
                txt.addView(meta);

                TextView extra = text("", 11, 0xCCFFFFFF);
                extra.setSingleLine(true);
                extra.setEllipsize(TextUtils.TruncateAt.END);
                extra.setPadding(0, dp(2), 0, 0);
                extra.setVisibility(View.GONE);
                txt.addView(extra);

                TextView badge = text("", 11, Color.WHITE);
                badge.setGravity(Gravity.CENTER);
                badge.setSingleLine(true);
                badge.setEllipsize(TextUtils.TruncateAt.END);
                badge.setMaxWidth(dp(112));
                badge.setPadding(dp(7), dp(3), dp(7), dp(3));
                badge.setVisibility(View.GONE);
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2);
                blp.gravity = Gravity.TOP | Gravity.END;
                blp.topMargin = dp(8);
                blp.rightMargin = dp(8);
                f.addView(badge, blp);

                f.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, bgd));
                h = new Holder(img, scrim, txt, cs, meta, extra, badge);
                f.setTag(h);
            } else {
                f = (FrameLayout) convert;
                h = (Holder) f.getTag();
            }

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

            ViewGroup.LayoutParams flp = f.getLayoutParams();
            int wantH = row ? dp(84) : dp(150);
            if (flp == null || flp.height != wantH || flp.width != -1) {
                f.setLayoutParams(new AbsListView.LayoutParams(-1, wantH));
            }

            FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) h.txt.getLayoutParams();
            if (row) {
                tlp.gravity = Gravity.CENTER_VERTICAL;
                tlp.leftMargin = dp(16);
                tlp.rightMargin = dp(96);
                tlp.bottomMargin = 0;
            } else {
                tlp.gravity = Gravity.BOTTOM;
                tlp.leftMargin = dp(12);
                tlp.rightMargin = dp(12);
                tlp.bottomMargin = dp(9);
            }
            h.txt.setLayoutParams(tlp);

            h.callsign.setTextSize(TypedValue.COMPLEX_UNIT_SP, row ? 17 : 16);
            h.callsign.setTextColor(showPhoto ? Color.WHITE : p.text);
            h.meta.setTextColor(showPhoto ? 0xCCFFFFFF : p.sub);
            h.extra.setTextColor(p.sub);
            h.extra.setVisibility(row ? View.VISIBLE : View.GONE);
            h.callsign.setText(c.callsign.isEmpty() ? "未命名" : c.callsign);

            StringBuilder sb = new StringBuilder();
            if (!c.band.isEmpty()) sb.append(c.band);
            if (!c.mode.isEmpty()) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(c.mode);
            }
            if (!c.freq.isEmpty()) {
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
            }
            h.meta.setEllipsize(TextUtils.TruncateAt.END);

            FrameLayout.LayoutParams blp = (FrameLayout.LayoutParams) h.badge.getLayoutParams();
            if (row) {
                blp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
                blp.topMargin = 0;
                blp.rightMargin = dp(14);
            } else {
                blp.gravity = Gravity.TOP | Gravity.END;
                blp.topMargin = dp(8);
                blp.rightMargin = dp(8);
            }
            h.badge.setLayoutParams(blp);

            if (c.type == 1) {
                GradientDrawable bbg = new GradientDrawable();
                bbg.setCornerRadius(dp(9));
                bbg.setColor(c.done ? 0xCC34C759 : (c.sent ? 0xCCFF9500 : 0xCC3482FF));
                h.badge.setBackground(bbg);
                h.badge.setText(c.done ? "已回卡" : (c.sent ? "待回卡" : "待寄出"));
                h.badge.setVisibility(View.VISIBLE);
                h.badge.setClickable(false);
            } else {
                if (!c.category.isEmpty()) {
                    GradientDrawable cbg = new GradientDrawable();
                    cbg.setCornerRadius(dp(9));
                    cbg.setColor(0xB3000000);
                    h.badge.setBackground(cbg);
                    h.badge.setText(c.category);
                    h.badge.setVisibility(View.VISIBLE);
                } else {
                    h.badge.setVisibility(View.GONE);
                }
                h.badge.setOnClickListener(null);
            }

            if (selecting && selectedIds.contains(c.id)) {
                GradientDrawable sbg = new GradientDrawable();
                sbg.setCornerRadius(dp(18));
                sbg.setColor(0x1A3482FF);
                sbg.setStroke(dp(2), Palette.ACCENT);
                f.setBackground(sbg);
            } else {
                GradientDrawable nbg = new GradientDrawable();
                nbg.setColor(p.card);
                nbg.setCornerRadius(dp(18));
                f.setBackground(nbg);
            }

            if (showPhoto) {
                thumbs.load(c.frontPath, dp(320), h.img);
            } else {
                h.img.setTag(null);
                h.img.setImageDrawable(null);
            }
            return f;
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

        NavIcon(Context c, int kind, int color) {
            super(c);
            this.kind = kind;
            this.color = color;
        }

        void setIconColor(int c) {
            color = c;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            float s = Math.min(w, h);
            float cx = w / 2f;
            float cy = h / 2f;
            float r = s * 0.34f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s * 0.078f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(color);
            if (kind == IN) {
                Path t = new Path();
                t.moveTo(cx - r * 1.05f, cy + r * 0.4f);
                t.lineTo(cx - r * 0.6f, cy + r * 1.05f);
                t.lineTo(cx + r * 0.6f, cy + r * 1.05f);
                t.lineTo(cx + r * 1.05f, cy + r * 0.4f);
                cv.drawPath(t, p);
                cv.drawLine(cx, cy - r * 1.2f, cx, cy + r * 0.15f, p);
                cv.drawLine(cx - r * 0.42f, cy - r * 0.28f, cx, cy + r * 0.15f, p);
                cv.drawLine(cx + r * 0.42f, cy - r * 0.28f, cx, cy + r * 0.15f, p);
            } else if (kind == OUT) {
                Path t = new Path();
                t.moveTo(cx - r * 1.1f, cy - r * 0.4f);
                t.lineTo(cx + r * 1.2f, cy - r * 1.1f);
                t.lineTo(cx + r * 0.3f, cy + r * 1.1f);
                t.lineTo(cx - r * 0.35f, cy + r * 0.3f);
                t.close();
                cv.drawPath(t, p);
                cv.drawLine(cx - r * 0.35f, cy + r * 0.3f, cx + r * 1.2f, cy - r * 1.1f, p);
            } else {
                float x0 = cx - r * 1.1f;
                float x1 = cx + r * 1.1f;
                Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
                dot.setStyle(Paint.Style.FILL);
                dot.setColor(color);
                float[] ys = {cy - r * 0.68f, cy, cy + r * 0.68f};
                float[] kx = {cx + r * 0.3f, cx - r * 0.4f, cx + r * 0.55f};
                for (int i = 0; i < 3; i++) {
                    cv.drawLine(x0, ys[i], x1, ys[i], p);
                    cv.drawCircle(kx[i], ys[i], s * 0.072f, dot);
                }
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
