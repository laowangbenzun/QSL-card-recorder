package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** 来卡详情页：大图 + 完整信息，右上角可直接进入编辑。 */
public class CardDetailActivity extends BasePage {

    public static final String EXTRA_ID = "id";

    private Palette p;
    private QslDb db;
    private ThumbLoader thumbs;
    private long cardId;
    private TextView titleView;
    private LinearLayout content;
    private AuroraBackdrop aurora;
    private LinearLayout bottomBar;
    private ScrollView sv;
    private int detailScrollY;
    private TextView barPrimaryBtn;
    private boolean entrancePlayed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        db = QslDb.get(this);
        thumbs = new ThumbLoader(this);
        cardId = getIntent().getLongExtra(EXTRA_ID, -1);
        Ui.applySystemBars(this, p);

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

        FrameLayout back = Ui.backButton(this, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

        titleView = text("卡片详情", 20, p.text);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        header.addView(titleView, tlp);

        TextView edit = Ui.tonalButton(this, p, "编辑");
        edit.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openEditor();
            }
        });
        header.addView(edit, new LinearLayout.LayoutParams(-2, dp(38)));
        root.addView(header);

        sv = new ScrollView(this);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(40));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackground(GlassDrawable.soft(this, p, 26));
        Ui.roundClip(bottomBar, dp(26), 0f);
        bottomBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(-1, -2);
        bblp.leftMargin = dp(16);
        bblp.rightMargin = dp(16);
        bblp.topMargin = dp(4);
        bblp.bottomMargin = dp(12);
        root.addView(bottomBar, bblp);

        setContentView(rootFrame);
        render();

        // 一镜到底：从被点击卡片的位置展开详情容器（仅在首次创建执行一次，onResume 重绘不会重播）
        if (getIntent().getBooleanExtra("src_has", false)) {
            android.graphics.Rect src = new android.graphics.Rect(
                    getIntent().getIntExtra("src_l", 0),
                    getIntent().getIntExtra("src_t", 0),
                    getIntent().getIntExtra("src_r", 0),
                    getIntent().getIntExtra("src_b", 0));
            Motion.morphFromRect(rootFrame, sv, src);
        }
    }

    @Override
    public void finish() {
        super.finish();
        if (getIntent().getBooleanExtra("src_has", false)) {
            overridePendingTransition(R.anim.hyper_hold, R.anim.hyper_fade_out_quick);
        } else {
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (db != null) render();
    }

    private void render() {
        QslCard c = db.get(cardId);
        if (c == null) {
            finish();
            return;
        }
        final int savedScrollY = entrancePlayed && sv != null ? sv.getScrollY() : 0;
        detailScrollY = savedScrollY;
        titleView.setText(c.callsign.isEmpty() ? "卡片详情" : c.callsign);
        content.removeAllViews();

        getWindow().setStatusBarColor(p.bg);

        addHero(c);

        java.util.ArrayList<String> all = new java.util.ArrayList<String>();
        if (c.frontPath != null && !c.frontPath.isEmpty()) all.add(c.frontPath);
        if (c.backPath != null && !c.backPath.isEmpty()) all.add(c.backPath);
        addPhoto(c.frontPath, "正面", all);
        addPhoto(c.backPath, "背面", all);

        LinearLayout info = card();
        info.setPadding(dp(16), dp(6), dp(16), dp(6));
        addRow(info, "呼号", c.callsign, false);
        addRow(info, "类型", c.type == 1 ? "去卡" : "来卡", true);
        if (c.category != null && !c.category.isEmpty()) {
            addRow(info, "卡片类别", c.category, true);
        }
        if (c.contact != null && !c.contact.isEmpty()) {
            String ct = c.contactType == null || c.contactType.isEmpty() ? "联系方式" : c.contactType;
            addRow(info, ct, c.contact, true);
        }
        String dateStr = c.date > 0
                ? new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(c.date))
                : "\u2014";
        addRow(info, "通联日期", dateStr, true);
        if (c.timeOn != null && !c.timeOn.isEmpty()) {
            addRow(info, "UTC 时间", c.timeOn + " UTC", true);
            String localHint = QsoTime.localHint(c.date, c.timeOn);
            if (!localHint.isEmpty()) {
                addRow(info, "本地时间对照", localHint, true);
            }
        }
        addRow(info, "波段", c.band, true);
        String modeText = c.mode + (c.submode != null && !c.submode.isEmpty() ? " (" + c.submode + ")" : "");
        addRow(info, "模式", modeText, true);
        if (c.freq != null && !c.freq.isEmpty()) {
            addRow(info, "频率", c.freq + " MHz", true);
        }
        if ((c.rstSent != null && !c.rstSent.isEmpty()) || (c.rstRcvd != null && !c.rstRcvd.isEmpty())) {
            String rs = (c.rstSent == null || c.rstSent.isEmpty()) ? "—" : c.rstSent;
            String rr = (c.rstRcvd == null || c.rstRcvd.isEmpty()) ? "—" : c.rstRcvd;
            addRow(info, "信号报告", "发出 " + rs + " / 收到 " + rr, true);
        }
        if (c.gridsquare != null && !c.gridsquare.isEmpty()) {
            addRow(info, "对方网格", c.gridsquare, true);
        }
        if (c.qth != null && !c.qth.isEmpty()) {
            addRow(info, "对方地点", c.qth, true);
        }
        if (c.myCallsign != null && !c.myCallsign.isEmpty()) {
            addRow(info, "本方呼号", c.myCallsign, true);
        }
        if (c.myGrid != null && !c.myGrid.isEmpty()) {
            addRow(info, "本方网格", c.myGrid, true);
        }
        if (c.rig != null && !c.rig.isEmpty()) {
            addRow(info, "设备名称", c.rig, true);
        }
        if (c.antenna != null && !c.antenna.isEmpty()) {
            addRow(info, "天线名称", c.antenna, true);
        }
        if (c.power != null && !c.power.isEmpty()) {
            addRow(info, "发射功率", c.power + " W", true);
        }
        if (c.type == 1) {
            addRow(info, "回卡状态", statusLabel(c), true);
        }
        if (c.notes != null && !c.notes.isEmpty()) {
            addRow(info, "备注", c.notes, true);
        }
        info.setPadding(dp(18), dp(8), dp(18), dp(8));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.topMargin = dp(14);
        content.addView(info, ilp);

        java.util.List<QsoItem> extras = db.getExtraQsos(cardId);
        if (!extras.isEmpty()) {
            LinearLayout qc = card();
            qc.setPadding(dp(18), dp(16), dp(18), dp(16));
            TextView title = text("本卡确认的通联（共 " + (1 + extras.size()) + " 条）", 14.5f, p.text);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            title.setPadding(0, 0, 0, dp(8));
            qc.addView(title);

            java.util.List<QsoItem> allQ = new java.util.ArrayList<QsoItem>();
            allQ.add(QsoItem.fromMainCard(c));
            allQ.addAll(extras);
            for (int i = 0; i < allQ.size(); i++) {
                TextView line = text((i + 1) + ". " + allQ.get(i).summary(), 13, p.text);
                line.setLineSpacing(dp(3), 1f);
                line.setBackground(GlassDrawable.tonal(this, p.field, dp(14)));
                line.setPadding(dp(12), dp(10), dp(12), dp(10));
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
                llp.topMargin = dp(6);
                qc.addView(line, llp);
            }
            if (c.type == 1) {
                TextView note = text("提示：去卡的回卡状态与寄出时间按整张实体卡统一管理；导出 ADIF 时以上每条通联会分别写出。",
                        12, p.sub);
                note.setLineSpacing(dp(3), 1f);
                note.setPadding(0, dp(10), 0, 0);
                qc.addView(note);
            }
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, -2);
            qlp.topMargin = dp(14);
            content.addView(qc, qlp);
        }

        buildBottomBar(c);
        if (!entrancePlayed) {
            entrancePlayed = true;
            if (!getIntent().getBooleanExtra("src_has", false) && Motion.animationsEnabled(this)) {
                Motion.staggerChildrenIn(content, 20L, 44L);
                Motion.bottomBarEntrance(bottomBar, 50L);
            } else {
                ensureDetailStatic();
            }
        } else {
            ensureDetailStatic();
            // 从编辑/大图页返回或切换状态重绘时，恢复之前的详情滚动位置，绝不跳回顶部
            if (detailScrollY > 0 && sv != null) {
                sv.post(new Runnable() {
                    @Override
                    public void run() {
                        if (sv != null) sv.scrollTo(0, detailScrollY);
                    }
                });
            }
        }
    }

    private void ensureDetailStatic() {
        Motion.resetVisualState(bottomBar);
        for (int i = 0; i < content.getChildCount(); i++) {
            Motion.resetVisualState(content.getChildAt(i));
        }
    }

    private void openEditor() {
        Intent i = new Intent(this, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_ID, cardId);
        startActivity(i);
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }

    private void openStatusPicker() {
        QslCard cur = db.get(cardId);
        if (cur == null) return;
        String[] labels = {"待寄出", "待回卡", "已回卡"};
        int checked = cur.done ? 2 : (cur.sent ? 1 : 0);
        Ui.dialog(this)
                .setTitle("回卡状态")
                .setSingleChoiceItems(labels, checked, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        db.setState(cardId, which >= 1, which == 2);
                        render();
                        Motion.confirmPulse(barPrimaryBtn);
                        if (bottomBar != null && bottomBar.getBackground() instanceof GlassDrawable) ((GlassDrawable) bottomBar.getBackground()).pulse();
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void buildBottomBar(final QslCard c) {
        if (bottomBar == null || c == null) return;
        bottomBar.removeAllViews();
        bottomBar.setVisibility(View.VISIBLE);

        if (c.type == 1) {
            TextView change = Ui.tonalButton(this, p, "改状态");
            change.setMinimumHeight(dp(46));
            change.setPadding(dp(18), dp(8), dp(18), dp(8));
            change.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    openStatusPicker();
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(46));
            bottomBar.addView(change, clp);

            final boolean canMarkSent = !c.sent;
            final boolean canMarkDone = c.sent && !c.done;
            String label = canMarkSent ? "标记已寄出" : (canMarkDone ? "标记已回卡" : "编辑卡片");
            TextView primary = Ui.primaryButton(this, p, label);
            primary.setPadding(dp(16), dp(8), dp(16), dp(8));
            primary.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (canMarkSent) {
                        db.setState(cardId, true, false);
                        render();
                        Motion.confirmPulse(barPrimaryBtn);
                        if (bottomBar != null && bottomBar.getBackground() instanceof GlassDrawable) ((GlassDrawable) bottomBar.getBackground()).pulse();
                    } else if (canMarkDone) {
                        db.setState(cardId, true, true);
                        render();
                        Motion.confirmPulse(barPrimaryBtn);
                        if (bottomBar != null && bottomBar.getBackground() instanceof GlassDrawable) ((GlassDrawable) bottomBar.getBackground()).pulse();
                    } else {
                        openEditor();
                    }
                }
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            plp.leftMargin = dp(10);
            bottomBar.addView(primary, plp);
            barPrimaryBtn = primary;
            return;
        }

        final List<String> all = new ArrayList<>();
        if (c.frontPath != null && !c.frontPath.isEmpty()) all.add(c.frontPath);
        if (c.backPath != null && !c.backPath.isEmpty()) all.add(c.backPath);
        boolean hasLeft = !all.isEmpty();
        if (hasLeft) {
            TextView viewBtn = Ui.tonalButton(this, p, "看大图");
            viewBtn.setMinimumHeight(dp(46));
            viewBtn.setPadding(dp(18), dp(8), dp(18), dp(8));
            viewBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent vi = new Intent(CardDetailActivity.this, ImageViewerActivity.class);
                    vi.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, new ArrayList<>(all));
                    vi.putExtra(ImageViewerActivity.EXTRA_INDEX, 0);
                    startActivity(vi);
                    overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                }
            });
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, dp(46));
            bottomBar.addView(viewBtn, vlp);
        }

        TextView editBtn = Ui.primaryButton(this, p, "编辑卡片");
        editBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        editBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openEditor();
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        if (hasLeft) elp.leftMargin = dp(10);
        bottomBar.addView(editBtn, elp);
        barPrimaryBtn = editBtn;
    }

    private void addHero(QslCard c) {
        LinearLayout hero = card();
        hero.setBackground(GlassDrawable.soft(this, p, 26));
        Ui.roundClip(hero, dp(26), 0f);
        if (android.os.Build.VERSION.SDK_INT >= 23 && sv != null) {
            final android.graphics.drawable.Drawable heroBg = hero.getBackground();
            sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                    if (heroBg instanceof GlassDrawable) {
                        float ph = 0.5f - scrollY / Math.max(dp(600f) * 1.2f, 1f) * 0.35f;
                        ph = Math.max(0.05f, Math.min(0.95f, ph));
                        ((GlassDrawable) heroBg).setScrollLightPhase(ph);
                    }
                }
            });
        }
        hero.setPadding(dp(20), dp(18), dp(20), dp(18));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView bigCall = text(c.callsign.isEmpty() ? "未命名" : c.callsign, 28, p.text);
        bigCall.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        bigCall.setLetterSpacing(0.03f);
        topRow.addView(bigCall, new LinearLayout.LayoutParams(0, -2, 1f));

        String pillLabel;
        int pillBg, pillFg;
        if (c.type == 1) {
            pillLabel = statusLabel(c);
            pillBg = c.done ? p.okBg : (c.sent ? p.warnBg : p.infoBg);
            pillFg = c.done ? p.ok : (c.sent ? p.warn : p.info);
        } else if (c.category != null && !c.category.isEmpty()) {
            pillLabel = c.category;
            pillBg = p.accentSoft;
            pillFg = p.accent;
        } else {
            pillLabel = "来卡";
            pillBg = p.accentSoft;
            pillFg = p.accent;
        }
        TextView pill = text(pillLabel, 12, pillFg);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pill.setGravity(Gravity.CENTER);
        pill.setSingleLine(true);
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(pillFg);
        dot.setBounds(0, 0, dp(6), dp(6));
        pill.setCompoundDrawables(dot, null, null, null);
        pill.setCompoundDrawablePadding(dp(5));
        pill.setPadding(dp(11), dp(5), dp(11), dp(5));
        pill.setBackground(GlassDrawable.tonal(this, pillBg, dp(14)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.leftMargin = dp(8);
        topRow.addView(pill, plp);
        hero.addView(topRow);

        StringBuilder sb = new StringBuilder();
        appendSeg(sb, c.band);
        String modeText = c.mode + (c.submode != null && !c.submode.isEmpty() ? " (" + c.submode + ")" : "");
        appendSeg(sb, modeText);
        if (c.freq != null && !c.freq.isEmpty()) appendSeg(sb, c.freq + " MHz");
        if (sb.length() == 0) sb.append(c.type == 1 ? "去卡档案" : "来卡档案");
        TextView sum = text(sb.toString(), 13, p.sub);
        sum.setPadding(0, dp(8), 0, 0);
        hero.addView(sum);

        if (c.date > 0 || (c.timeOn != null && !c.timeOn.isEmpty())) {
            StringBuilder tb = new StringBuilder();
            if (c.date > 0) {
                tb.append(new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                        .format(new java.util.Date(c.date)));
            }
            if (c.timeOn != null && !c.timeOn.isEmpty()) {
                if (tb.length() > 0) tb.append("  ·  ");
                tb.append(c.timeOn).append(" UTC");
            }
            TextView dateLine = text(tb.toString(), 12, p.sub);
            dateLine.setPadding(0, dp(4), 0, 0);
            hero.addView(dateLine);
        }
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.bottomMargin = dp(2);
        content.addView(hero, hlp);
    }

    private void appendSeg(StringBuilder sb, String v) {
        if (v == null || v.trim().isEmpty()) return;
        if (sb.length() > 0) sb.append(" · ");
        sb.append(v.trim());
    }

    private String statusLabel(QslCard c) {
        if (c.done) return "已回卡";
        return c.sent ? "待回卡" : "待寄出";
    }

    private void addPhoto(String path, String label, final java.util.ArrayList<String> all) {
        boolean has = path != null && !path.isEmpty();
        TextView t = text(label + "照片", 12.5f, p.sub);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(4), dp(16), 0, dp(8));
        content.addView(t);

        LinearLayout holder = new LinearLayout(this);
        holder.setGravity(Gravity.CENTER);
        holder.setBackground(GlassDrawable.solidCard(this, p, 22));
        Ui.roundClip(holder, dp(22), 0f);

        if (has) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            holder.addView(iv, new LinearLayout.LayoutParams(-1, dp(210)));
            thumbs.load(path, getResources().getDisplayMetrics().widthPixels, iv);

            final int at = all.indexOf(path);
            holder.setClickable(true);
            holder.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i = new Intent(CardDetailActivity.this, ImageViewerActivity.class);
                    i.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, all);
                    i.putExtra(ImageViewerActivity.EXTRA_INDEX, at);
                    startActivity(i);
                    overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                }
            });
            Motion.pressFeedback(holder, 0.985f);
        } else {
            TextView ph = text("未添加" + label + "照片", 13, p.sub);
            ph.setGravity(Gravity.CENTER);
            IconDrawable cam = new IconDrawable(IconDrawable.CAMERA, p.sub);
            cam.setBounds(0, 0, dp(24), dp(24));
            ph.setCompoundDrawables(null, cam, null, null);
            ph.setCompoundDrawablePadding(dp(6));
            holder.addView(ph, new LinearLayout.LayoutParams(-1, dp(110)));
        }
        content.addView(holder, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addRow(LinearLayout parent, String label, String value, boolean divider) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        TextView l = text(label, 13, p.sub);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(88), -2);
        row.addView(l, llp);

        TextView v = text(value == null ? "" : value, 14.5f, p.text);
        v.setLineSpacing(dp(3), 1.12f);
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));

        if (divider) {
            View line = new View(this);
            line.setBackgroundColor(p.divider);
            parent.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.6f))));
        }
    }

    private LinearLayout card() {
        LinearLayout c = Ui.glassCard(this, p, 24, true);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        return t;
    }

    @Override
    protected void onDestroy() {
        if (thumbs != null) thumbs.shutdown();
        super.onDestroy();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
