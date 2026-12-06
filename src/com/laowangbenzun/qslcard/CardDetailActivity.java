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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 来卡详情页：大图 + 完整信息，右上角可直接进入编辑。 */
public class CardDetailActivity extends Activity {

    public static final String EXTRA_ID = "id";

    private Palette p;
    private QslDb db;
    private ThumbLoader thumbs;
    private long cardId;
    private TextView titleView;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        db = QslDb.get(this);
        thumbs = new ThumbLoader(this);
        cardId = getIntent().getLongExtra(EXTRA_ID, -1);

        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (p.dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(6), dp(16), dp(6));

        TextView back = text("\u2039", 32, p.text);
        back.setPadding(dp(10), 0, dp(10), 0);
        back.setClickable(true);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back);

        titleView = text("卡片详情", 18, p.text);
        titleView.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(6);
        header.addView(titleView, tlp);

        TextView edit = text("编辑", 15, Palette.ACCENT);
        edit.setPadding(dp(10), dp(6), dp(4), dp(6));
        edit.setClickable(true);
        edit.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(CardDetailActivity.this, EditCardActivity.class);
                i.putExtra(EditCardActivity.EXTRA_ID, cardId);
                startActivity(i);
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
            }
        });
        header.addView(edit);
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(4), dp(20), dp(32));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);
        render();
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
        titleView.setText(c.callsign.isEmpty() ? "卡片详情" : c.callsign);
        content.removeAllViews();

        if (p.dark) {
            getWindow().setStatusBarColor(p.bg);
        }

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
        addRow(info, "波段", c.band, true);
        addRow(info, "模式", c.mode, true);
        if (c.freq != null && !c.freq.isEmpty()) {
            addRow(info, "频率", c.freq + " MHz", true);
        }
        if (c.type == 1) {
            addRow(info, "回卡状态", statusLabel(c), true);
        }
        if (c.notes != null && !c.notes.isEmpty()) {
            addRow(info, "备注", c.notes, true);
        }
        content.addView(info, new LinearLayout.LayoutParams(-1, -2));
    }

    private String statusLabel(QslCard c) {
        if (c.done) return "已回卡";
        return c.sent ? "待回卡" : "待寄出";
    }

    private void addPhoto(String path, String label, final java.util.ArrayList<String> all) {
        boolean has = path != null && !path.isEmpty();
        TextView t = text(label, 12, p.sub);
        t.setPadding(dp(4), dp(14), 0, dp(6));
        content.addView(t);

        LinearLayout holder = new LinearLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.field);
        bg.setCornerRadius(dp(16));
        holder.setBackground(bg);
        holder.setClipToOutline(true);

        if (has) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            holder.addView(iv, new LinearLayout.LayoutParams(-1, dp(196)));
            thumbs.load(path, getResources().getDisplayMetrics().widthPixels, iv);

            final int at = all.indexOf(path);
            holder.setClickable(true);
            holder.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i = new Intent(CardDetailActivity.this, ImageViewerActivity.class);
                    i.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, all);
                    i.putExtra(ImageViewerActivity.EXTRA_INDEX, at);
                    startActivity(i);
                }
            });
        } else {
            TextView ph = text("未添加" + label + "照片", 13, p.sub);
            ph.setGravity(Gravity.CENTER);
            holder.addView(ph, new LinearLayout.LayoutParams(-1, dp(120)));
        }
        content.addView(holder, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addRow(LinearLayout parent, String label, String value, boolean divider) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        TextView l = text(label, 13, p.sub);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(84), -2);
        row.addView(l, llp);

        TextView v = text(value == null ? "" : value, 15, p.text);
        v.setLineSpacing(dp(2), 1f);
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));

        if (divider) {
            View line = new View(this);
            line.setBackgroundColor(p.divider);
            parent.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.7f))));
        }
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.card);
        bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        return c;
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
