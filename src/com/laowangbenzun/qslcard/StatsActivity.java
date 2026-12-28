package com.laowangbenzun.qslcard;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 通联与回卡统计看板（纯本地计算、零联网权限、零第三方图表库）。
 * 数据口径统一由 StatsEngine 纯函数计算，自绘图表与玻璃卡片沿用全站 HyperOS 4 柔光视觉体系。
 */
public class StatsActivity extends BasePage {

    static final int REQ_PICK_ADIF = 7721;

    private static final String[] SEG_LABELS_TREND = {"全部", "来卡", "去卡"};
    private static final int[] SEG_TYPES_TREND = {-1, 0, 1};
    private static final String[] SEG_LABELS_CARD = {"去卡", "来卡"};
    private static final int[] SEG_TYPES_CARD = {1, 0};
    private static final int[] OVERDUE_DAYS_OPTS = {30, 60, 90};
    private static final int[] SHARE_COLORS = {
            0xFF3B82F6, 0xFF06B6D4, 0xFF8B5CF6, 0xFF10B981, 0xFFF59E0B, 0xFF94A3B8
    };

    private Palette p;
    private ScrollView sv;
    private LinearLayout content;
    private FrameLayout loadingBox;
    private boolean destroyed;
    private boolean firstRendered;
    private boolean reconciling;

    // 当前数据缓存
    private List<QslCard> allCards = new ArrayList<QslCard>();
    private Map<Long, List<QsoItem>> extrasMap;
    private StatsEngine.Summary summary;

    // 分段筛选状态
    private int overdueDays = 30;
    private int trendTypeFilter = -1;
    private int matrixTypeFilter = 1;

    // 动态容器与自绘 View 引用（局部刷新用）
    private LinearLayout overviewBox, overdueListBox, trendBox, matrixBox, shareBox;
    private SegmentBar overdueSegRow, trendSegRow, matrixSegRow;
    private TextView trendRangeText, trendSummaryText, matrixHintText;
    private ProgressRingView ringView;
    private TrendChartView trendView;
    private ShareBarView shareBarView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        Ui.applySystemBars(this, p);

        FrameLayout rootFrame = new FrameLayout(this);
        rootFrame.addView(new AuroraBackdrop(this, p), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        rootFrame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = Ui.topBar(this, p, "统计看板", buildTopRightChip());
        root.addView(top);

        FrameLayout bodyFrame = new FrameLayout(this);
        root.addView(bodyFrame, new LinearLayout.LayoutParams(-1, 0, 1f));

        sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(36));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));
        bodyFrame.addView(sv, new FrameLayout.LayoutParams(-1, -1));

        loadingBox = new FrameLayout(this);
        TextView loadingTip = text("正在汇总本机通联数据…", 14, p.sub);
        loadingBox.addView(loadingTip, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        bodyFrame.addView(loadingBox, new FrameLayout.LayoutParams(-1, -1));

        setContentView(rootFrame);
        loadDataAsync();
        Motion.bindAmbientTouch(root, (AuroraBackdrop) rootFrame.getChildAt(0));

        if (savedInstanceState == null && getIntent() != null
                && getIntent().getBooleanExtra("auto_pick_adif", false)) {
            getIntent().removeExtra("auto_pick_adif");
            pickAdifFile();
        }
    }

    private View buildTopRightChip() {
        TextView t = new TextView(this);
        t.setText("ADIF 对账");
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        t.setTextColor(p.accent);
        t.setBackground(GlassDrawable.tonal(this, p.accentSoft, dp(16)).asGlass());
        t.setContentDescription("顶部快速对账");
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickAdifFile();
            }
        });
        Motion.pressFeedback(t, 0.94f);
        return t;
    }

    private boolean uiAlive() {
        return !destroyed && !isFinishing() && !isDestroyed();
    }

    private void loadDataAsync() {
        new Thread(new Runnable() {
            public void run() {
                List<QslCard> all;
                Map<Long, List<QsoItem>> extras;
                try {
                    QslDb db = QslDb.get(StatsActivity.this);
                    all = db.all();
                    extras = db.getAllExtraQsos();
                } catch (Exception e) {
                    all = new ArrayList<QslCard>();
                    extras = null;
                }
                final List<QslCard> fAll = all;
                final Map<Long, List<QsoItem>> fExtras = extras;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!uiAlive()) return;
                        boolean first = !firstRendered;
                        renderWithData(fAll, fExtras, first);
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (firstRendered) loadDataAsync();
    }

    /** 同步渲染全部看板模块（包级可见供测试直接注入数据；保留当前滚动位置防止刷新跳动）。 */
    void renderWithData(List<QslCard> all, Map<Long, List<QsoItem>> extras, boolean animateEntrance) {
        if (destroyed) return;
        allCards = all != null ? all : new ArrayList<QslCard>();
        extrasMap = extras;
        summary = StatsEngine.computeSummary(allCards, extrasMap, System.currentTimeMillis());
        if (loadingBox != null) loadingBox.setVisibility(View.GONE);

        final int oldScrollY = firstRendered && sv != null ? sv.getScrollY() : 0;
        content.removeAllViews();

        overviewBox = Ui.glassCard(this, p, 24, true);
        styleCard(overviewBox, 0);
        buildOverviewCard(overviewBox);
        content.addView(overviewBox);

        LinearLayout overdueCard = Ui.glassCard(this, p, 24, true);
        styleCard(overdueCard, 1);
        buildOverdueCard(overdueCard);
        content.addView(overdueCard);

        LinearLayout reconCard = Ui.glassCard(this, p, 24, true);
        styleCard(reconCard, 2);
        buildReconcileCard(reconCard);
        content.addView(reconCard);

        LinearLayout trendCard = Ui.glassCard(this, p, 24, true);
        styleCard(trendCard, 3);
        buildTrendCard(trendCard, !firstRendered);
        content.addView(trendCard);

        LinearLayout matrixCard = Ui.glassCard(this, p, 24, true);
        styleCard(matrixCard, 4);
        buildMatrixCard(matrixCard);
        content.addView(matrixCard);

        LinearLayout shareCard = Ui.glassCard(this, p, 24, true);
        styleCard(shareCard, 5);
        buildShareCard(shareCard, !firstRendered);
        content.addView(shareCard);

        if (animateEntrance) {
            Motion.staggerChildrenIn(content, 40, 45);
        }
        firstRendered = true;
        if (oldScrollY > 0 && sv != null) {
            sv.post(new Runnable() {
                public void run() {
                    if (sv != null) sv.scrollTo(0, oldScrollY);
                }
            });
        }
    }

    private void styleCard(LinearLayout card, int index) {
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        if (index >= 0) card.setTag(Integer.valueOf(index));
    }

    // ==================== 1. 回卡健康度 ====================

    private void buildOverviewCard(LinearLayout card) {
        LinearLayout head = rowHorizontal();
        TextView title = cardTitle("回卡健康度");
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView sub = text(summary.totalQsos + " 次通联 · " + summary.totalCards + " 张卡", 12, p.sub);
        head.addView(sub);
        card.addView(head);

        LinearLayout mid = rowHorizontal();
        mid.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(-1, -2);
        midLp.topMargin = dp(14);
        card.addView(mid, midLp);

        ringView = new ProgressRingView(this, p, summary.replyRate / 100.0);
        ringView.setContentDescription("去卡回卡率进度环");
        mid.addView(ringView, new LinearLayout.LayoutParams(dp(108), dp(108)));

        LinearLayout facts = new LinearLayout(this);
        facts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(0, -2, 1f);
        fLp.leftMargin = dp(18);
        mid.addView(facts, fLp);

        facts.addView(factLine("来卡收到", summary.incomingTotal + " 张", p.text), lpBottom(dp(8)));
        facts.addView(factLine("去卡总数", summary.outgoingTotal + " 张", p.text), lpBottom(dp(8)));
        String avgTxt = summary.avgReplyDays >= 0
                ? String.format(Locale.US, "%.1f 天", summary.avgReplyDays) : "暂无样本";
        facts.addView(factLine("平均回卡周期（估）", avgTxt, p.text));

        LinearLayout statsRow = rowHorizontal();
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(-1, -2);
        sLp.topMargin = dp(16);
        card.addView(statsRow, sLp);

        statsRow.addView(kpiTile("待寄出去卡", summary.pendingSend, p.accent, false,
                new View.OnClickListener() {
                    public void onClick(View v) { jumpToMain(1, "", "", 0); }
                }), tileLp(0));

        statsRow.addView(kpiTile("待回卡", summary.pendingReply, p.accent, false,
                new View.OnClickListener() {
                    public void onClick(View v) { jumpToMain(1, "", "", 1); }
                }), tileLp(1));

        int warnColor = summary.overdue30 > 0 ? 0xFFE06C2B : p.accent;
        statsRow.addView(kpiTile("超 30 天未回", summary.overdue30, warnColor, summary.overdue30 > 0,
                new View.OnClickListener() {
                    public void onClick(View v) {
                        overdueDays = 30;
                        renderOverdueSection();
                        if (overdueListBox != null && sv != null) {
                            int top = overviewBox.getHeight() + dp(64);
                            sv.smoothScrollTo(0, top);
                        }
                    }
                }), tileLp(2));
    }

    private LinearLayout.LayoutParams tileLp(int idx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (idx > 0) lp.leftMargin = dp(8);
        return lp;
    }

    private LinearLayout.LayoutParams lpBottom(int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = margin;
        return lp;
    }

    private View factLine(String label, String val, int valColor) {
        LinearLayout r = rowHorizontal();
        TextView l = text(label, 12.5f, p.sub);
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = text(val, 13.5f, valColor);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        r.addView(v);
        return r;
    }

    private View kpiTile(String label, int count, int accentColor, boolean tintedBg, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int bgColor = tintedBg ? (p.dark ? 0x3B7C3A1E : 0x2EF59E0B) : (p.dark ? 0x24FFFFFF : 0xD9EAF1FE);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(16));
        gd.setStroke(Math.max(1, Motion.dp(this, 0.8f)), tintedBg ? (p.dark ? 0x66D97706 : 0x4DF59E0B)
                : (p.dark ? 0x24FFFFFF : 0x244C8BF5));
        box.setBackground(gd);
        box.setPadding(dp(6), dp(11), dp(6), dp(11));
        TextView num = text(String.valueOf(count), 23, accentColor);
        num.setGravity(Gravity.CENTER);
        num.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        box.addView(num);
        TextView lab = text(label, 11, p.sub);
        lab.setGravity(Gravity.CENTER);
        lab.setSingleLine(true);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.topMargin = dp(3);
        box.addView(lab, llp);
        box.setClickable(true);
        box.setContentDescription(label + count);
        box.setOnClickListener(click);
        Motion.pressFeedback(box, 0.94f);
        return box;
    }

    // ==================== 2. 超期催卡中心 ====================

    private void buildOverdueCard(LinearLayout card) {
        TextView title = cardTitle("超期催卡中心");
        card.addView(title);

        TextView tip = text("已寄出超过对应天数仍未收到回卡的去卡，按寄出最早优先排列。点击条目可复制文案、发邮件或直接标记回卡。", 12, p.sub);
        tip.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(-1, -2);
        tipLp.topMargin = dp(6);
        card.addView(tip, tipLp);

        overdueSegRow = new SegmentBar(this, p);
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(-1, -2);
        segLp.topMargin = dp(14);
        segLp.bottomMargin = dp(12);
        card.addView(overdueSegRow, segLp);

        overdueListBox = new LinearLayout(this);
        overdueListBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(overdueListBox);
        renderOverdueSection();
    }

    private void renderOverdueSection() {
        if (overdueSegRow == null || overdueListBox == null || summary == null) return;
        overdueSegRow.removeAllViews();
        int[] counts = {summary.overdue30, summary.overdue60, summary.overdue90};
        for (int i = 0; i < OVERDUE_DAYS_OPTS.length; i++) {
            final int days = OVERDUE_DAYS_OPTS[i];
            boolean active = days == overdueDays;
            TextView chip = segmentChip("超 " + days + " 天 · " + counts[i], active);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    overdueDays = days;
                    renderOverdueSection();
                    Motion.pop(v);
                }
            });
            overdueSegRow.addItem(chip, i < OVERDUE_DAYS_OPTS.length - 1);
        }

        overdueListBox.removeAllViews();
        final long now = System.currentTimeMillis();
        List<QslCard> list = StatsEngine.overdueList(allCards, overdueDays, now);
        if (list.isEmpty()) {
            TextView empty = text("✓ 太棒了，本档位暂无超期未回卡的记录", 13.5f, 0xFF16A34A);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(8), dp(20), dp(8), dp(18));
            overdueListBox.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }

        int shown = Math.min(list.size(), 20);
        for (int i = 0; i < shown; i++) {
            final QslCard c = list.get(i);
            int daysAgo = StatsEngine.daysSinceSent(c, now);

            LinearLayout item = rowHorizontal();
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), dp(11), dp(10), dp(11));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(p.dark ? 0x22FFFFFF : 0x88F5F7FC);
            bg.setCornerRadius(dp(16));
            item.setBackground(bg);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(-1, -2);
            iLp.bottomMargin = dp(8);
            item.setLayoutParams(iLp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView cs = text(c.callsign == null || c.callsign.isEmpty() ? "未知呼号" : c.callsign, 15, p.text);
            cs.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            info.addView(cs);
            StringBuilder meta = new StringBuilder(StatsEngine.formatDay(c.date));
            if (c.band != null && !c.band.trim().isEmpty()) meta.append(" · ").append(c.band.trim());
            if (c.mode != null && !c.mode.trim().isEmpty()) meta.append(" ").append(c.mode.trim().toUpperCase(Locale.US));
            TextView mt = text(meta.toString(), 11.5f, p.sub);
            mt.setSingleLine(true);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.topMargin = dp(2);
            info.addView(mt, mlp);
            item.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView badge = pillText("寄出 " + daysAgo + " 天", p.dark ? 0xFFFBBF24 : 0xFFB45309,
                    p.dark ? 0x36B45309 : 0x2BF59E0B);
            badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            blp.leftMargin = dp(6);
            blp.rightMargin = dp(8);
            item.addView(badge, blp);

            TextView mailBtn = miniActionBtn("邮件");
            mailBtn.setContentDescription("发邮件催卡 " + c.callsign);
            mailBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sendNudgeMail(c);
                }
            });
            item.addView(mailBtn, new LinearLayout.LayoutParams(dp(46), dp(32)));

            item.setContentDescription("超期条目 " + c.callsign);
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showOverdueItemDialog(c);
                }
            });
            Motion.pressFeedback(item, 0.98f);
            overdueListBox.addView(item, iLp);
        }

        LinearLayout bottomActions = rowHorizontal();
        LinearLayout.LayoutParams baLp = new LinearLayout.LayoutParams(-1, -2);
        baLp.topMargin = dp(4);
        overdueListBox.addView(bottomActions, baLp);

        TextView copyAllBtn = Ui.tonalButton(this, p, "复制全部 " + list.size() + " 条催卡清单");
        copyAllBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        copyAllBtn.setGravity(Gravity.CENTER);
        copyAllBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String body = StatsEngine.buildBatchNudgeText(list,
                        Defaults.stationCallsign(StatsActivity.this), System.currentTimeMillis(), overdueDays);
                copyText("超期催卡清单", body);
                Toast.makeText(StatsActivity.this, "已复制全部 " + list.size() + " 条催卡清单", Toast.LENGTH_SHORT).show();
            }
        });
        bottomActions.addView(copyAllBtn, new LinearLayout.LayoutParams(0, dp(44), 1f));

        if (list.size() > 20) {
            TextView moreTip = text("列表仅显示前 20 条，清单已包含全部超期记录", 11, p.sub);
            moreTip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
            mlp.topMargin = dp(8);
            overdueListBox.addView(moreTip, mlp);
        }
    }

    private TextView miniActionBtn(String label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(p.accent);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(p.dark ? 0x3360A5FA : 0x212563EB);
        gd.setCornerRadius(dp(10));
        t.setBackground(gd);
        Motion.pressFeedback(t, 0.9f);
        return t;
    }

    private TextView pillText(String label, int fg, int bgColor) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t.setTextColor(fg);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(8), dp(4), dp(8), dp(4));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(12));
        t.setBackground(gd);
        return t;
    }

    void showOverdueItemDialog(final QslCard c) {
        if (!uiAlive() || c == null) return;
        String[] items = {"复制本条催卡文案", "发邮件催卡", "打开卡片详情", "标记为已收到回卡"};
        Ui.dialog(this)
                .setTitle(c.callsign + " · 超期回卡跟进")
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which == 0) {
                            copyText("催卡文案", StatsEngine.buildNudgeText(c, Defaults.stationCallsign(StatsActivity.this)));
                            Toast.makeText(StatsActivity.this, "催卡文案已复制", Toast.LENGTH_SHORT).show();
                        } else if (which == 1) {
                            sendNudgeMail(c);
                        } else if (which == 2) {
                            try {
                                Intent it = new Intent(StatsActivity.this, CardDetailActivity.class);
                                it.putExtra(CardDetailActivity.EXTRA_ID, c.id);
                                startActivity(it);
                                overridePendingTransition(R.anim.hyper_open_in, R.anim.fade_out);
                            } catch (Exception e) {
                                Toast.makeText(StatsActivity.this, "无法打开卡片详情", Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 3) {
                            markDoneAsync(c.id);
                        }
                    }
                })
                .show();
    }

    private void markDoneAsync(final long cardId) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    QslDb.get(StatsActivity.this).setDone(cardId, true);
                } catch (Exception ignored) {
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!uiAlive()) return;
                        Toast.makeText(StatsActivity.this, "已标记为收到回卡", Toast.LENGTH_SHORT).show();
                        loadDataAsync();
                    }
                });
            }
        }).start();
    }

    /** 构造催卡邮件 Intent（ACTION_SENDTO 走 mailto:，不申请 INTERNET 权限；单独拆出方便测试字段）。 */
    Intent buildNudgeMailIntent(QslCard c) {
        String email = StatsEngine.extractEmail(c);
        String subject = "QSL Card Inquiry - " + (c != null && c.callsign != null ? c.callsign : "QSO")
                + " (" + (c != null ? StatsEngine.formatDay(c.date) : "") + ")";
        String body = StatsEngine.buildNudgeText(c, Defaults.stationCallsign(this));
        Intent it = new Intent(Intent.ACTION_SENDTO);
        it.setData(Uri.parse("mailto:" + (email.isEmpty() ? "" : Uri.encode(email))));
        it.putExtra(Intent.EXTRA_SUBJECT, subject);
        it.putExtra(Intent.EXTRA_TEXT, body);
        return it;
    }

    void sendNudgeMail(QslCard c) {
        if (!uiAlive() || c == null) return;
        String email = StatsEngine.extractEmail(c);
        String body = StatsEngine.buildNudgeText(c, Defaults.stationCallsign(this));
        Intent it = buildNudgeMailIntent(c);
        try {
            startActivity(it);
            if (email.isEmpty()) {
                Toast.makeText(this, "未记录邮箱，请在邮件中填写收件人（文案已备好）", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            copyText("催卡文案", body);
            Toast.makeText(this, "未找到可用邮件应用，催卡文案已复制到剪贴板", Toast.LENGTH_LONG).show();
        }
    }

    private void copyText(String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
        } catch (Exception ignored) {
        }
    }

    // ==================== 3. LoTW / eQSL 离线对账 ====================

    private void buildReconcileCard(LinearLayout card) {
        TextView title = cardTitle("LoTW / eQSL 离线对账");
        card.addView(title);

        TextView desc = text("导入 LoTW / eQSL 下载的 .adi 文件，只读取已确认（QSL_RCVD=Y）的记录，匹配本机未回卡去卡（含多 QSO 合卡）批量标为已回卡。不新建卡片、不覆盖照片，写库前自动备份。", 12, p.sub);
        desc.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(6);
        card.addView(desc, dlp);

        TextView btn = Ui.primaryButton(this, p, "选择 .adi 文件开始对账");
        btn.setGravity(Gravity.CENTER);
        btn.setContentDescription("选择adi文件开始对账");
        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickAdifFile();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(46));
        blp.topMargin = dp(14);
        card.addView(btn, blp);

        if (Backup.hasReconcileSafetyBackup(this)) {
            TextView undoBtn = Ui.tonalButton(this, p, "从上次对账前快照恢复数据");
            undoBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            undoBtn.setGravity(Gravity.CENTER);
            undoBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    confirmRestoreReconcileBackup();
                }
            });
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-1, dp(44));
            ulp.topMargin = dp(8);
            card.addView(undoBtn, ulp);
        }
    }

    void pickAdifFile() {
        if (!uiAlive() || reconciling) return;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(Intent.createChooser(intent, "选择 ADIF 文件 (.adi / .adif)"), REQ_PICK_ADIF);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件选择器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_ADIF && resultCode == RESULT_OK && data != null && data.getData() != null) {
            startReconcile(data.getData());
        }
    }

    void startReconcile(final Uri uri) {
        if (!uiAlive() || reconciling || uri == null) return;
        reconciling = true;
        final AlertDialog loading = Ui.dialog(this)
                .setTitle("正在离线对账")
                .setMessage("正在自动备份数据并比对 LoTW / eQSL 记录…")
                .setCancelable(false)
                .create();
        loading.show();

        new Thread(new Runnable() {
            public void run() {
                AdifIO.ReconcileSummary rs = null;
                String err = null;
                try {
                    QslDb db = QslDb.get(StatsActivity.this);
                    String bk = Backup.createReconcileSafetyBackup(StatsActivity.this, db);
                    if (bk == null || !bk.startsWith("ok:")) {
                        throw new IllegalStateException("对账前自动备份失败，已取消操作（现有数据未改动）");
                    }
                    AdifIO.ImportPreview pv = AdifIO.previewFrom(StatsActivity.this, uri);
                    if (pv.error != null) {
                        throw new IllegalStateException("无法解析所选文件：" + pv.error);
                    }
                    rs = AdifIO.reconcileConfirmedOutgoing(StatsActivity.this, db, pv.records);
                    rs.malformedIgnored = pv.malformed;
                } catch (Throwable t) {
                    err = t.getMessage() != null ? t.getMessage() : t.toString();
                }
                final AdifIO.ReconcileSummary fRs = rs;
                final String fErr = err;
                runOnUiThread(new Runnable() {
                    public void run() {
                        reconciling = false;
                        try { loading.dismiss(); } catch (Exception ignored) {}
                        if (!uiAlive()) return;
                        if (fErr != null) {
                            Toast.makeText(StatsActivity.this, "对账未完成：" + fErr, Toast.LENGTH_LONG).show();
                            return;
                        }
                        loadDataAsync();
                        AlertDialog.Builder b = Ui.dialog(StatsActivity.this)
                                .setTitle(fRs.matchedUpdated > 0 ? "对账完成" : "对账完成（无新增回卡）")
                                .setMessage(fRs.toReportText())
                                .setPositiveButton("好的", null);
                        if (fRs.matchedUpdated > 0) {
                            b.setNegativeButton("撤销本次对账", new android.content.DialogInterface.OnClickListener() {
                                public void onClick(android.content.DialogInterface d, int w) {
                                    restoreReconcileBackupNow();
                                }
                            });
                        }
                        b.show();
                    }
                });
            }
        }).start();
    }

    private void confirmRestoreReconcileBackup() {
        Ui.dialog(this)
                .setTitle("恢复对账前快照？")
                .setMessage("这会用上次对账前自动保存的安全快照覆盖当前卡片库，撤销上次对账。确定继续吗？")
                .setPositiveButton("恢复", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        restoreReconcileBackupNow();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void restoreReconcileBackupNow() {
        if (!uiAlive()) return;
        final AlertDialog loading = Ui.dialog(this)
                .setTitle("正在恢复快照")
                .setMessage("正在还原对账前的卡片数据…")
                .setCancelable(false)
                .create();
        loading.show();
        new Thread(new Runnable() {
            public void run() {
                String r;
                try {
                    r = Backup.restore(StatsActivity.this, QslDb.get(StatsActivity.this),
                            Uri.fromFile(Backup.getReconcileSafetyFile(StatsActivity.this)));
                } catch (Throwable t) {
                    r = "err:" + t.getMessage();
                }
                final String fR = r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        try { loading.dismiss(); } catch (Exception ignored) {}
                        if (!uiAlive()) return;
                        if (fR != null && fR.startsWith("ok:")) {
                            Toast.makeText(StatsActivity.this, "已恢复对账前数据", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(StatsActivity.this, "恢复失败：" + fR, Toast.LENGTH_LONG).show();
                        }
                        loadDataAsync();
                    }
                });
            }
        }).start();
    }

    // ==================== 4. 近 12 个月趋势（纯自绘） ====================

    private void buildTrendCard(LinearLayout card, boolean animateNow) {
        LinearLayout head = rowHorizontal();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(cardTitle("通联趋势"), new LinearLayout.LayoutParams(0, -2, 1f));
        trendRangeText = text("", 11.5f, p.sub);
        head.addView(trendRangeText);
        card.addView(head);

        trendSegRow = new SegmentBar(this, p);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(12);
        card.addView(trendSegRow, slp);
        renderTrendSegments();

        trendView = new TrendChartView(this, p);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, dp(168));
        vlp.topMargin = dp(8);
        card.addView(trendView, vlp);

        trendSummaryText = text("", 11.5f, p.sub);
        trendSummaryText.setGravity(Gravity.CENTER);
        card.addView(trendSummaryText);
        updateTrendChartData(animateNow);
    }

    private void renderTrendSegments() {
        trendSegRow.removeAllViews();
        for (int i = 0; i < SEG_LABELS_TREND.length; i++) {
            final int type = SEG_TYPES_TREND[i];
            boolean active = type == trendTypeFilter;
            TextView chip = segmentChip(SEG_LABELS_TREND[i], active);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    trendTypeFilter = type;
                    renderTrendSegments();
                    updateTrendChartData(true);
                }
            });
            trendSegRow.addItem(chip, i < SEG_LABELS_TREND.length - 1);
        }
    }

    private void updateTrendChartData(boolean animate) {
        List<StatsEngine.MonthBucket> buckets = StatsEngine.monthlyTrend(
                allCards, extrasMap, System.currentTimeMillis(), trendTypeFilter, 12);
        int total = 0;
        int[] vals = new int[buckets.size()];
        String[] labels = new String[buckets.size()];
        for (int i = 0; i < buckets.size(); i++) {
            vals[i] = buckets.get(i).count;
            labels[i] = buckets.get(i).label;
            total += vals[i];
        }
        trendRangeText.setText(StatsEngine.trendRangeLabel(buckets));
        trendSummaryText.setText("本周期共 " + total + " 次通联 · 月均 " + String.format(Locale.US, "%.1f", total / 12.0) + " 次");
        trendView.setData(vals, labels, animate);
    }

    // ==================== 5. 波段 × 模式热力矩阵（可点格子） ====================

    private void buildMatrixCard(LinearLayout card) {
        LinearLayout head = rowHorizontal();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(cardTitle("波段 × 模式矩阵"), new LinearLayout.LayoutParams(0, -2, 1f));
        matrixSegRow = new SegmentBar(this, p);
        matrixSegRow.setCompact(true);
        LinearLayout.LayoutParams mSegLp = new LinearLayout.LayoutParams(dp(124), -2);
        mSegLp.leftMargin = dp(8);
        head.addView(matrixSegRow, mSegLp);
        card.addView(head);

        matrixHintText = text("按 QSO 次数统计（含合卡多 QSO），点格子跳转主页对应筛选", 11, p.sub);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(6);
        card.addView(matrixHintText, hlp);

        matrixBox = new LinearLayout(this);
        matrixBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(12);
        card.addView(matrixBox, mlp);

        renderMatrixSegments();
        renderMatrixGrid();
    }

    private void renderMatrixSegments() {
        matrixSegRow.removeAllViews();
        for (int i = 0; i < SEG_LABELS_CARD.length; i++) {
            final int type = SEG_TYPES_CARD[i];
            boolean active = type == matrixTypeFilter;
            TextView chip = segmentChip(SEG_LABELS_CARD[i], active);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    matrixTypeFilter = type;
                    renderMatrixSegments();
                    renderMatrixGrid();
                    Motion.pop(v);
                }
            });
            matrixSegRow.addItem(chip, i < SEG_LABELS_CARD.length - 1);
        }
    }

    void renderMatrixGrid() {
        if (matrixBox == null) return;
        matrixBox.removeAllViews();
        StatsEngine.MatrixResult m = StatsEngine.bandModeMatrix(allCards, extrasMap, matrixTypeFilter);

        LinearLayout headerRow = rowHorizontal();
        TextView corner = text("波段", 10.5f, p.sub);
        corner.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(44), dp(28));
        headerRow.addView(corner, clp);
        for (int c = 0; c < m.colLabels.length; c++) {
            TextView h = text(m.colLabels[c], 10.5f, p.sub);
            h.setGravity(Gravity.CENTER);
            h.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(28), 1f);
            lp.leftMargin = dp(2);
            lp.rightMargin = dp(2);
            headerRow.addView(h, lp);
        }
        matrixBox.addView(headerRow);

        for (int r = 0; r < m.rowLabels.length; r++) {
            LinearLayout row = rowHorizontal();
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView rowName = text(m.rowLabels[r], 11, r == m.rowLabels.length - 1 ? p.sub : p.text);
            rowName.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            rowName.setGravity(Gravity.CENTER);
            rowName.setSingleLine(true);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(44), dp(36));
            row.addView(rowName, rlp);

            for (int c = 0; c < m.colLabels.length; c++) {
                final int rowIdx = r;
                final int colIdx = c;
                int cnt = m.cells[r][c];
                TextView cell = new TextView(this);
                cell.setText(cnt == 0 ? "·" : String.valueOf(cnt));
                cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, cnt >= 100 ? 10.5f : 12f);
                cell.setGravity(Gravity.CENTER);
                cell.setSingleLine(true);

                int alpha = 0;
                if (cnt > 0 && m.maxCell > 0) {
                    double t = Math.sqrt(cnt / (double) m.maxCell);
                    alpha = (int) (36 + t * 200); // 36..236
                }
                GradientDrawable gd = new GradientDrawable();
                gd.setCornerRadius(dp(9));
                if (cnt == 0) {
                    gd.setColor(p.dark ? 0x14FFFFFF : 0x3CEDF1F8);
                    cell.setTextColor(p.sub);
                } else {
                    gd.setColor(((alpha & 0xFF) << 24) | (p.accent & 0x00FFFFFF));
                    cell.setTextColor(alpha > 138 ? 0xFFFFFFFF : p.accent);
                    cell.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                }
                cell.setBackground(gd);

                if (cnt > 0) {
                    cell.setClickable(true);
                    cell.setContentDescription("矩阵 " + m.rowLabels[r] + " " + m.colLabels[c] + " " + cnt + "次");
                    cell.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            onMatrixCellClicked(rowIdx, colIdx);
                        }
                    });
                    Motion.pressFeedback(cell, 0.9f);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
                lp.leftMargin = dp(2);
                lp.rightMargin = dp(2);
                lp.topMargin = dp(1);
                lp.bottomMargin = dp(1);
                row.addView(cell, lp);
            }
            matrixBox.addView(row);
        }
    }

    void onMatrixCellClicked(int rowIdx, int colIdx) {
        if (rowIdx < 0 || rowIdx >= StatsEngine.DEFAULT_BAND_ROWS.length
                || colIdx < 0 || colIdx >= StatsEngine.DEFAULT_MODE_COLS.length) return;
        String band = StatsEngine.DEFAULT_BAND_ROWS[rowIdx];
        String mode = StatsEngine.DEFAULT_MODE_COLS[colIdx];
        if ("其他".equals(band)) {
            Toast.makeText(this, "「其他」为汇总波段，请点具体波段格子筛选", Toast.LENGTH_SHORT).show();
            return;
        }
        String modeFilter = "其他".equals(mode) ? "" : mode;
        jumpToMain(matrixTypeFilter, band, modeFilter, -1);
    }

    /** 跳回主页指定 Tab 与筛选条件（CLEAR_TOP 回主页，不堆叠多份主页实例）。 */
    Intent buildJumpMainIntent(int tabType, String band, String mode, int status) {
        Intent it = new Intent(this, MainActivity.class);
        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        it.putExtra("from_stats_filter", true);
        it.putExtra("sf_type", tabType == 0 ? 0 : 1);
        it.putExtra("sf_band", band == null ? "" : band);
        it.putExtra("sf_mode", mode == null ? "" : mode);
        it.putExtra("sf_status", status);
        return it;
    }

    void jumpToMain(int tabType, String band, String mode, int status) {
        if (!uiAlive()) return;
        try {
            startActivity(buildJumpMainIntent(tabType, band, mode, status));
            overridePendingTransition(R.anim.hyper_back_in, R.anim.hyper_back_out);
        } catch (Exception e) {
            Toast.makeText(this, "暂时无法跳转主页", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== 6. 波段占比（纯自绘色条 + 图例） ====================

    private void buildShareCard(LinearLayout card, boolean animateNow) {
        TextView title = cardTitle("波段分布占比（全部通联）");
        card.addView(title);

        shareBarView = new ShareBarView(this, p);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(16));
        blp.topMargin = dp(14);
        blp.bottomMargin = dp(12);
        card.addView(shareBarView, blp);

        LinearLayout legendBox = new LinearLayout(this);
        legendBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(legendBox);

        List<StatsEngine.BandShare> shares = StatsEngine.topBandShares(allCards, extrasMap, -1, 5);
        shareBarView.setShares(shares);
        if (shares.isEmpty()) {
            TextView empty = text("暂无波段统计数据", 12, p.sub);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(8), 0, dp(8));
            legendBox.addView(empty);
            return;
        }
        for (int i = 0; i < shares.size(); i++) {
            final StatsEngine.BandShare s = shares.get(i);
            final int colorIdx = i % SHARE_COLORS.length;
            LinearLayout item = rowHorizontal();
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(4), dp(7), dp(4), dp(7));

            View dot = new View(this);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(SHARE_COLORS[colorIdx]);
            dot.setBackground(gd);
            item.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));

            TextView name = text(s.band, 12.5f, p.text);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1f);
            nlp.leftMargin = dp(10);
            item.addView(name, nlp);

            int pct = (int) Math.round(s.fraction * 100.0);
            TextView val = text(s.count + " 次 · " + pct + "%", 12, p.sub);
            item.addView(val);

            if (!"其他".equals(s.band) && !"未标注".equals(s.band)) {
                item.setClickable(true);
                item.setContentDescription("波段图例 " + s.band);
                item.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        jumpToMain(1, s.band, "", -1);
                    }
                });
                Motion.pressFeedback(item, 0.97f);
            }
            legendBox.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    // ==================== 通用小部件 ====================

    private LinearLayout rowHorizontal() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private TextView cardTitle(String s) {
        TextView t = text(s, 16, p.text);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    private TextView segmentChip(String label, boolean active) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(12));
        if (active) {
            gd.setColor(p.accent);
            t.setTextColor(0xFFFFFFFF);
            t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        } else {
            gd.setColor(0x00000000);
            t.setTextColor(p.sub);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        t.setBackground(gd);
        return t;
    }

    /** HyperOS 风格圆角轨道分段选择器：自带浅轨道槽并强制精确等分每个槽位，彻底避免权重布局偏差。 */
    static class SegmentBar extends LinearLayout {
        private final Palette p;
        private final int gapPx;
        private boolean compact;

        SegmentBar(Context ctx, Palette p) {
            super(ctx);
            this.p = p;
            setOrientation(LinearLayout.HORIZONTAL);
            gapPx = Motion.dp(ctx, 4);
            int pad = Motion.dp(ctx, 4);
            setPadding(pad, pad, pad, pad);
            refreshTrackBg();
        }

        void setCompact(boolean c) {
            compact = c;
            requestLayout();
        }

        private void refreshTrackBg() {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(Motion.dp(getContext(), compact ? 13 : 16));
            gd.setColor(p.dark ? 0x24FFFFFF : 0x150F172A);
            setBackground(gd);
        }

        void addItem(View child, boolean trailingGap) {
            LayoutParams lp = new LayoutParams(child.getLayoutParams() != null
                    ? child.getLayoutParams().width : -2, -2);
            if (trailingGap) lp.rightMargin = gapPx;
            addView(child, lp);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int count = getChildCount();
            int totalW = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                    ? MeasureSpec.getSize(widthMeasureSpec) : 0;
            if (totalW <= 0 || count == 0) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                return;
            }
            int innerH = compact ? Motion.dp(getContext(), 28) : Motion.dp(getContext(), 36);
            int targetH = innerH + getPaddingTop() + getPaddingBottom();
            int availW = totalW - getPaddingLeft() - getPaddingRight();
            for (int i = 0; i < count; i++) {
                View ch = getChildAt(i);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) ch.getLayoutParams();
                availW -= lp.leftMargin + lp.rightMargin;
            }
            int eachW = Math.max(Motion.dp(getContext(), 36), availW / count);
            for (int i = 0; i < count; i++) {
                View ch = getChildAt(i);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) ch.getLayoutParams();
                int wSpec = MeasureSpec.makeMeasureSpec(Math.max(1, eachW - lp.leftMargin - lp.rightMargin), MeasureSpec.EXACTLY);
                int hSpec = MeasureSpec.makeMeasureSpec(innerH, MeasureSpec.EXACTLY);
                ch.measure(wSpec, hSpec);
            }
            setMeasuredDimension(totalW, targetH);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int x = getPaddingLeft();
            int y = getPaddingTop();
            for (int i = 0; i < getChildCount(); i++) {
                View ch = getChildAt(i);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) ch.getLayoutParams();
                x += lp.leftMargin;
                ch.layout(x, y + lp.topMargin, x + ch.getMeasuredWidth(), y + lp.topMargin + ch.getMeasuredHeight());
                x += ch.getMeasuredWidth() + lp.rightMargin;
            }
        }
    }

    private int dp(int v) {
        return Motion.dp(this, v);
    }

    private TextView text(String s, float sizeSp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        return t;
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (ringView != null) ringView.stopAnim();
        if (trendView != null) trendView.stopAnim();
        super.onDestroy();
    }

    // ==================== 自绘组件 1：回卡率柔光进度环 ====================

    static class ProgressRingView extends View {
        private final Palette p;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect = new RectF();
        private float progress;
        private float targetProgress;
        private ValueAnimator anim;

        ProgressRingView(Context ctx, Palette p, double initialRate) {
            super(ctx);
            this.p = p;
            this.targetProgress = (float) Math.max(0.0, Math.min(1.0, initialRate));
            this.progress = targetProgress;
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeCap(Paint.Cap.ROUND);
            trackPaint.setColor(p.dark ? 0x24FFFFFF : 0x1F3B82F6);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeCap(Paint.Cap.ROUND);
            textPaint.setColor(p.text);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            labelPaint.setColor(p.sub);
            labelPaint.setTextAlign(Paint.Align.CENTER);
            if (Motion.animationsEnabled(ctx)) {
                progress = 0f;
                animateTo(targetProgress);
            }
        }

        void animateTo(final float target) {
            stopAnim();
            final float from = progress;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(820);
            anim.setInterpolator(Motion.LIQUID_SPRING);
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator animation) {
                    float t = (Float) animation.getAnimatedValue();
                    progress = from + (target - from) * t;
                    invalidate();
                }
            });
            anim.start();
        }

        void stopAnim() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            stopAnim();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float stroke = dpF(10f);
            trackPaint.setStrokeWidth(stroke);
            ringPaint.setStrokeWidth(stroke);
            float cx = w / 2f;
            float cy = h / 2f;
            float r = Math.min(w, h) / 2f - stroke / 2f - dpF(2f);
            arcRect.set(cx - r, cy - r, cx + r, cy + r);

            canvas.drawArc(arcRect, 0f, 360f, false, trackPaint);
            float clamped = Math.max(0f, Math.min(1.05f, progress));
            if (clamped > 0.002f) {
                LinearGradient lg = new LinearGradient(arcRect.left, arcRect.top, arcRect.right, arcRect.bottom,
                        p.accent, p.dark ? 0xFF22D3EE : 0xFF2563EB, Shader.TileMode.CLAMP);
                ringPaint.setShader(lg);
                canvas.drawArc(arcRect, -90f, clamped * 360f, false, ringPaint);
                ringPaint.setShader(null);
            }
            int pct = Math.round(targetProgress * 100f);
            textPaint.setTextSize(dpF(23f));
            textPaint.setColor(p.text);
            float ty = cy + dpF(5f);
            canvas.drawText(pct + "%", cx, ty, textPaint);
            labelPaint.setTextSize(dpF(10f));
            canvas.drawText("回卡率", cx, cy + dpF(20f), labelPaint);
        }

        private float dpF(float v) {
            return Motion.dp(getContext(), v);
        }
    }

    // ==================== 自绘组件 2：近 12 个月趋势柱状图 ====================

    static class TrendChartView extends View {
        private final Palette p;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint valPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint xPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF barRect = new RectF();

        private int[] targetVals = new int[12];
        private String[] labels = new String[12];
        private float[] shownVals = new float[12];
        private ValueAnimator anim;

        TrendChartView(Context ctx, Palette p) {
            super(ctx);
            this.p = p;
            gridPaint.setColor(p.sub);
            gridPaint.setAlpha(p.dark ? 28 : 38);
            gridPaint.setStrokeWidth(Motion.dp(ctx, 1));
            valPaint.setColor(p.accent);
            valPaint.setTextAlign(Paint.Align.CENTER);
            valPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            xPaint.setColor(p.sub);
            xPaint.setTextAlign(Paint.Align.CENTER);
            emptyPaint.setColor(p.sub);
            emptyPaint.setTextAlign(Paint.Align.CENTER);
        }

        void setData(int[] vals, String[] monthLabels, boolean animate) {
            int n = vals != null ? vals.length : 0;
            targetVals = new int[n];
            labels = new String[n];
            for (int i = 0; i < n; i++) {
                targetVals[i] = Math.max(0, vals[i]);
                labels[i] = monthLabels != null && i < monthLabels.length ? monthLabels[i] : "";
            }
            float[] from = new float[n];
            System.arraycopy(shownVals.length == n ? shownVals : new float[n], 0, from, 0, n);
            stopAnim();
            if (!animate || !Motion.animationsEnabled(getContext())) {
                for (int i = 0; i < n; i++) shownVals[i] = targetVals[i];
                invalidate();
                return;
            }
            shownVals = from;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(560);
            anim.setInterpolator(Motion.LIQUID_SPRING);
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator animation) {
                    float t = (Float) animation.getAnimatedValue();
                    for (int i = 0; i < targetVals.length; i++) {
                        shownVals[i] = Math.max(0f, from[i] + (targetVals[i] - from[i]) * t);
                    }
                    invalidate();
                }
            });
            anim.start();
        }

        void stopAnim() {
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            stopAnim();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            int n = targetVals.length;
            float padL = Motion.dp(getContext(), 10);
            float padR = Motion.dp(getContext(), 10);
            float top = Motion.dp(getContext(), 20);
            float bottom = h - Motion.dp(getContext(), 24);
            float chartH = Math.max(Motion.dp(getContext(), 40), bottom - top);

            int maxVal = 0;
            for (int i = 0; i < n; i++) if (targetVals[i] > maxVal) maxVal = targetVals[i];

            // 三条淡网格参考线
            for (int g = 1; g <= 3; g++) {
                float gy = bottom - chartH * (g / 3f);
                canvas.drawLine(padL, gy, w - padR, gy, gridPaint);
            }
            canvas.drawLine(padL, bottom, w - padR, bottom, gridPaint);

            if (maxVal == 0) {
                emptyPaint.setTextSize(Motion.dp(getContext(), 12f));
                canvas.drawText("近 12 个月暂无通联记录", w / 2f, (top + bottom) / 2f + dp(4), emptyPaint);
            }

            float niceMax = niceMax(maxVal);
            float slotW = (w - padL - padR) / Math.max(1, n);
            float barW = Math.min(slotW * 0.6f, Motion.dp(getContext(), 20));
            valPaint.setTextSize(Motion.dp(getContext(), 9.5f));
            xPaint.setTextSize(Motion.dp(getContext(), 9.5f));

            for (int i = 0; i < n; i++) {
                float cx = padL + slotW * (i + 0.5f);
                float v = i < shownVals.length ? Math.max(0f, shownVals[i]) : 0;
                float bh = (float) (v / niceMax * chartH);
                if (targetVals[i] > 0 && bh < Motion.dp(getContext(), 4)) bh = Motion.dp(getContext(), 4);
                float left = cx - barW / 2f;
                barRect.set(left, bottom - bh, left + barW, bottom);
                int barColor = p.dark ? 0xFF5B9BFF : p.accent;
                int topColor = p.dark ? 0xFF22D3EE : 0xFF38BDF8;
                if (bh > 1f) {
                    barPaint.setShader(new LinearGradient(0, barRect.top, 0, barRect.bottom,
                            topColor, barColor, Shader.TileMode.CLAMP));
                    float radius = barW / 2.4f;
                    canvas.drawRoundRect(barRect, radius, radius, barPaint);
                    barPaint.setShader(null);
                }
                if (targetVals[i] > 0) {
                    canvas.drawText(String.valueOf(Math.round(v)), cx, barRect.top - Motion.dp(getContext(), 5f), valPaint);
                }
                if (i < labels.length) {
                    boolean curMonth = i == n - 1;
                    xPaint.setColor(curMonth ? p.accent : p.sub);
                    xPaint.setTypeface(Typeface.create("sans-serif", curMonth ? Typeface.BOLD : Typeface.NORMAL));
                    canvas.drawText(labels[i], cx, h - Motion.dp(getContext(), 7f), xPaint);
                }
            }
        }

        private static float niceMax(int m) {
            if (m <= 4) return 4;
            if (m <= 10) return 10;
            int step = (int) Math.pow(10, Math.max(1, String.valueOf(m).length() - 2));
            int nice = ((m + step - 1) / step) * step;
            return Math.max(m, nice);
        }

        private int dp(float v) {
            return Motion.dp(getContext(), v);
        }
    }

    // ==================== 自绘组件 3：波段占比色条 ====================

    static class ShareBarView extends View {
        private final Palette p;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private List<StatsEngine.BandShare> shares = new ArrayList<StatsEngine.BandShare>();

        ShareBarView(Context ctx, Palette p) {
            super(ctx);
            this.p = p;
        }

        void setShares(List<StatsEngine.BandShare> s) {
            shares = s != null ? s : new ArrayList<StatsEngine.BandShare>();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            GradientDrawable bg = new GradientDrawable();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.dark ? 0x22FFFFFF : 0x1A94A3B8);
            RectF outer = new RectF(0, 0, w, h);
            canvas.drawRoundRect(outer, h / 2f, h / 2f, paint);

            if (shares.isEmpty()) return;
            clipPath.reset();
            clipPath.addRoundRect(outer, h / 2f, h / 2f, Path.Direction.CW);
            int save = canvas.save();
            canvas.clipPath(clipPath);
            float x = 0;
            for (int i = 0; i < shares.size(); i++) {
                float segW = (float) (shares.get(i).fraction * w);
                paint.setColor(SHARE_COLORS[i % SHARE_COLORS.length]);
                float gap = i < shares.size() - 1 ? Motion.dp(getContext(), 1.5f) : 0f;
                canvas.drawRect(x, 0, x + segW - gap, h, paint);
                x += segW;
            }
            canvas.restoreToCount(save);
        }
    }
}
