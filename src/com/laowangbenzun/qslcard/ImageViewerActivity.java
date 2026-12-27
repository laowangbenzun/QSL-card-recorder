package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.media.ExifInterface;
import android.app.AlertDialog;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.ArrayList;

/** 全屏看卡面：双指缩放、双击放大，多张时可左右切换。 */
public class ImageViewerActivity extends BasePage {

    public static final String EXTRA_PATHS = "paths";
    public static final String EXTRA_INDEX = "index";

    private ArrayList<String> paths;
    private int index;
    private ZoomImageView image;
    private TextView counter;
    private android.widget.ImageView infoBtn;
    private AlertDialog infoDialog;
    private int decodeGen = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        paths = getIntent().getStringArrayListExtra(EXTRA_PATHS);
        if (paths == null) paths = new ArrayList<String>();
        index = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), Math.max(0, paths.size() - 1)));
        if (savedInstanceState != null && !paths.isEmpty()) {
            index = Math.max(0, Math.min(savedInstanceState.getInt("viewer_index", index), paths.size() - 1));
        }

        getWindow().setStatusBarColor(0xFF07080C);
        getWindow().setNavigationBarColor(0xFF07080C);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            getWindow().getDecorView().setSystemUiVisibility(0);
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF07080C);

        image = new ZoomImageView(this);
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));

        android.widget.ImageView back = iconChip(IconDrawable.BACK);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(44), dp(44));
        blp.leftMargin = dp(16);
        blp.topMargin = dp(16);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        root.addView(back, blp);

        infoBtn = iconChip(IconDrawable.INFO);
        infoBtn.setContentDescription("图片详情");
        infoBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showImageInfoDialog();
            }
        });
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(44), dp(44));
        ilp.gravity = Gravity.TOP | Gravity.END;
        ilp.rightMargin = dp(16);
        ilp.topMargin = dp(16);
        root.addView(infoBtn, ilp);


        counter = chip("", 13);
        counter.setPadding(dp(16), dp(8), dp(16), dp(8));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2);
        clp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        clp.bottomMargin = dp(32);
        root.addView(counter, clp);

        if (paths.size() > 1) {
            image.setOnPhotoSwipeListener(new ZoomImageView.OnPhotoSwipeListener() {
                @Override
                public void onHorizontalFling(int dir) {
                    show(index + dir, dir);
                }
            });
            android.widget.ImageView prev = iconChip(IconDrawable.BACK);
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(44), dp(44));
            plp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            plp.leftMargin = dp(12);
            prev.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    show(index - 1, -1);
                }
            });
            root.addView(prev, plp);

            android.widget.ImageView next = iconChip(IconDrawable.CHEVRON_RIGHT);
            FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(dp(44), dp(44));
            nlp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            nlp.rightMargin = dp(12);
            next.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    show(index + 1, 1);
                }
            });
            root.addView(next, nlp);
        }

        setContentView(root);
        playChromeEntrance(back, infoBtn);
        show(index, 0);
    }

    private void playChromeEntrance(View topLeft, View topRight) {
        if (!Motion.animationsEnabled(this)) {
            Motion.resetVisualState(topLeft);
            Motion.resetVisualState(topRight);
            return;
        }
        animateDropIn(topLeft, 0L);
        animateDropIn(topRight, 40L);
    }

    private void animateDropIn(View v, long delayMs) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(-dp(14));
        v.animate().alpha(1f).translationY(0f).setDuration(300).setStartDelay(delayMs)
                .setInterpolator(Motion.EASE_OUT).start();
    }

    private void show(final int i, final int dir) {
        if (paths.isEmpty()) return;
        final int target = (i % paths.size() + paths.size()) % paths.size();
        index = target;
        final String path = paths.get(target);
        final int myGen = ++decodeGen;
        image.setTag(path);
        new Thread(new Runnable() {
            public void run() {
                Bitmap decoded = null;
                try {
                    decoded = decode(path);
                } catch (Throwable ignored) {
                    decoded = null;
                }
                final Bitmap b = decoded;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (myGen != decodeGen || !path.equals(image.getTag())
                                || isFinishing() || isDestroyed()) {
                            // 过期解码结果立即回收，避免大图内存泄漏堆积
                            if (b != null && !b.isRecycled()) {
                                try { b.recycle(); } catch (Throwable ignored) {}
                            }
                            return;
                        }
                        index = target;
                        if (b == null) {
                            // 读取失败必须清掉上一张残留照片并复位透明度，不能误导用户
                            image.setPhoto(null);
                            Motion.resetVisualState(image);
                            counter.setText("图片读取失败");
                            return;
                        }
                        image.setPhoto(b);
                        counter.setText((index + 1) + " / " + paths.size());
                        image.animate().cancel();
                        counter.animate().cancel();
                        if (!Motion.animationsEnabled(ImageViewerActivity.this)) {
                            Motion.resetVisualState(image);
                            Motion.resetVisualState(counter);
                        } else if (dir != 0) {
                            image.setAlpha(0.2f);
                            image.setTranslationX(dir * dp(56));
                            image.setScaleX(0.96f);
                            image.setScaleY(0.96f);
                            image.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                                    .setDuration(330).setInterpolator(Motion.EASE_OUT).start();
                            counter.setTranslationY(dir * dp(10));
                            counter.setAlpha(0.3f);
                            counter.animate().translationY(0f).alpha(1f)
                                    .setDuration(240).setInterpolator(Motion.EASE_OUT).start();
                        } else {
                            image.setAlpha(0f);
                            image.setTranslationY(dp(12));
                            image.setScaleX(0.96f);
                            image.setScaleY(0.96f);
                            image.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                                    .setDuration(360).setInterpolator(Motion.EASE_OUT).start();
                            counter.setTranslationY(dp(12));
                            counter.setAlpha(0f);
                            counter.animate().translationY(0f).alpha(1f)
                                    .setDuration(320).setStartDelay(80)
                                    .setInterpolator(Motion.EASE_OUT).start();
                        }
                    }
                });
            }
        }).start();
    }

    private Bitmap decode(String path) {
        if (path == null || path.isEmpty()) return null;
        java.io.File file = new java.io.File(path);
        if (!file.isFile() || file.length() <= 0L) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= 2048 && bounds.outHeight / (sample * 2) >= 2048) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeFile(path, opts);
    }

    private TextView chip(String s, float size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(0xFFFFFFFF);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setGravity(Gravity.CENTER);
        t.setBackground(glassPill());
        return t;
    }

    private GlassDrawable glassPill() {
        GlassDrawable g = GlassDrawable.tonal(this, 0x8C202532, dp(24)).asGlass();
        g.setRimColors(0x33FFFFFF, 0x14FFFFFF);
        g.setBorder(0x26FFFFFF, Math.max(1, dp(0.8f)));
        return g;
    }

    private android.widget.ImageView iconChip(int resId) {
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageDrawable(new IconDrawable(resId, 0xFFFFFFFF));
        iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(dp(11), dp(11), dp(11), dp(11));
        iv.setBackground(glassPill());
        Ui.roundClip(iv, dp(24), 0f);
        Motion.pressFeedback(iv, 0.9f);
        return iv;
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
    // ===================== 右上角：图片详细数据面板 =====================

    private void showImageInfoDialog() {
        if (paths == null || paths.isEmpty() || isFinishing() || isDestroyed()) return;
        final Palette pal = new Palette(this);
        int idx = Math.max(0, Math.min(paths.size() - 1, index));
        final String path = paths.get(idx);
        ScrollView sv = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.58f);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        sv.setVerticalScrollBarEnabled(false);
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(dp(22));
        sv.addView(buildInfoContent(pal, path), new ScrollView.LayoutParams(-1, -2));
        String title = paths.size() > 1
                ? ("图片详情  " + (idx + 1) + " / " + paths.size()) : "图片详情";
        infoDialog = Ui.dialog(this)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton("关闭", null)
                .show();
    }

    private LinearLayout buildInfoContent(Palette pal, String path) {
        LinearLayout rootBox = new LinearLayout(this);
        rootBox.setOrientation(LinearLayout.VERTICAL);
        rootBox.setPadding(dp(20), dp(2), dp(20), dp(6));

        // ---- 分组一：图片文件与拍摄参数 ----
        addGroupTitle(rootBox, pal, "图片信息");
        LinearLayout fileCard = infoCard(pal);
        java.io.File f = new java.io.File(path);
        addInfoRow(fileCard, pal, "文件名", f.getName());
        android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        try {
            android.graphics.BitmapFactory.decodeFile(path, opts);
        } catch (Throwable ignored) {
        }
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            double mp = (opts.outWidth * (double) opts.outHeight) / 1000000.0;
            String mpTxt = mp >= 1.0 ? String.format(Locale.US, "（%.1f MP）", mp) : "";
            addInfoRow(fileCard, pal, "图片尺寸", opts.outWidth + " × " + opts.outHeight + " px" + mpTxt);
        } else {
            addInfoRow(fileCard, pal, "图片尺寸", "无法读取尺寸");
        }
        if (f.exists()) {
            addInfoRow(fileCard, pal, "文件大小", formatSize(f.length()));
        }
        String fmt = opts.outMimeType;
        if (fmt != null && fmt.startsWith("image/")) {
            fmt = fmt.substring(6).toUpperCase(Locale.US);
        } else {
            String name = f.getName();
            int dot = name.lastIndexOf('.');
            fmt = dot >= 0 ? name.substring(dot + 1).toUpperCase(Locale.US) : "未知";
        }
        addInfoRow(fileCard, pal, "图片格式", fmt);
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            addInfoRow(fileCard, pal, "画面比例", ratioText(opts.outWidth, opts.outHeight));
        }
        addExifRow(fileCard, pal, path);
        rootBox.addView(fileCard, groupCardLp());

        // ---- 分组二：匹配到的卡片与通联信息 ----
        QslCard matched = null;
        try {
            // 精准 SQL 只取命中行 id（不再把整张表加载进内存遍历），卡库再大也不卡主线程
            QslDb db = QslDb.get(this);
            android.database.Cursor cur = null;
            try {
                cur = db.getReadableDatabase().rawQuery(
                        "SELECT id FROM cards WHERE front = ? OR back = ? LIMIT 1",
                        new String[]{path, path});
                long cid = -1L;
                if (cur.moveToFirst()) cid = cur.getLong(0);
                if (cid >= 0) matched = db.get(cid);
            } finally {
                if (cur != null) cur.close();
            }
        } catch (Throwable ignored) {
        }

        addGroupTitle(rootBox, pal, "关联卡片与通联");
        if (matched != null) {
            LinearLayout cardBox = infoCard(pal);
            String side = (matched.frontPath != null && matched.frontPath.equals(path)) ? "正面" : "背面";
            addInfoRow(cardBox, pal, "照片面", side + "照片");
            addInfoRow(cardBox, pal, "呼号", nvl(matched.callsign).isEmpty() ? "未命名" : matched.callsign);
            String typeLabel = (matched.type == 1 ? "去卡" : "来卡")
                    + (!nvl(matched.category).isEmpty() ? " · " + matched.category : "");
            addInfoRow(cardBox, pal, "卡片类型", typeLabel);
            String bm = joinNonEmpty("  ", nvl(matched.band), modeText(matched));
            if (!bm.isEmpty()) addInfoRow(cardBox, pal, "波段 / 模式", bm);
            if (!nvl(matched.freq).isEmpty()) {
                String fq = matched.freq.trim();
                addInfoRow(cardBox, pal, "频率", fq.toUpperCase(Locale.US).contains("HZ") ? fq : fq + " MHz");
            }
            String timeTxt = formatDate(matched.date)
                    + (!nvl(matched.timeOn).isEmpty() ? "  " + matched.timeOn + " UTC" : "");
            addInfoRow(cardBox, pal, "通联时间", timeTxt);
            if (!nvl(matched.rstSent).isEmpty() || !nvl(matched.rstRcvd).isEmpty()) {
                addInfoRow(cardBox, pal, "信号报告",
                        "发出 " + (nvl(matched.rstSent).isEmpty() ? "-" : matched.rstSent)
                                + "  /  收到 " + (nvl(matched.rstRcvd).isEmpty() ? "-" : matched.rstRcvd));
            }
            String qthTxt = joinNonEmpty("  ", nvl(matched.gridsquare), nvl(matched.qth));
            if (!qthTxt.isEmpty()) addInfoRow(cardBox, pal, "网格 / 地点", qthTxt);
            if (!nvl(matched.power).isEmpty()) {
                String pw = matched.power.trim();
                addInfoRow(cardBox, pal, "发射功率", pw.toUpperCase(Locale.US).contains("W") ? pw : pw + " W");
            }
            if (matched.type == 1) {
                String st = matched.done ? "已回卡" : (matched.sent ? "已寄出 · 待回卡" : "待寄出");
                if (matched.sent && matched.sentAt > 0) st += "（寄出于 " + formatDate(matched.sentAt) + "）";
                addInfoRow(cardBox, pal, "回卡状态", st);
            }
            if (!nvl(matched.notes).isEmpty()) addInfoRow(cardBox, pal, "备注", matched.notes);
            rootBox.addView(cardBox, groupCardLp());
        } else {
            TextView tip = new TextView(this);
            tip.setText("未匹配到本应用内的卡片记录（可能是外部导入路径或非卡片照片），当前仅显示图片文件信息。");
            tip.setTextSize(12.5f);
            tip.setTextColor(pal.sub);
            tip.setLineSpacing(dp(3), 1.15f);
            tip.setPadding(dp(14), dp(12), dp(14), dp(12));
            tip.setBackground(GlassDrawable.tonal(this, pal.field, dp(14)));
            rootBox.addView(tip, groupCardLp());
        }
        return rootBox;
    }

    private void addExifRow(LinearLayout box, Palette pal, String path) {
        try {
            ExifInterface exif = new ExifInterface(path);
            String dt = exif.getAttribute(ExifInterface.TAG_DATETIME);
            String model = exif.getAttribute(ExifInterface.TAG_MODEL);
            String make = exif.getAttribute(ExifInterface.TAG_MAKE);
            String cam = model != null ? model.trim() : "";
            if (make != null && cam.toLowerCase(Locale.US).indexOf(make.trim().toLowerCase(Locale.US)) < 0) {
                cam = make.trim() + (cam.isEmpty() ? "" : " " + cam);
            }
            String line = joinNonEmpty("  ·  ", cam, dt == null ? "" : dt);
            if (!line.isEmpty()) addInfoRow(box, pal, "拍摄信息", line);
        } catch (Throwable ignored) {
        }
    }

    private String modeText(QslCard c) {
        String m = nvl(c.mode);
        String sub = nvl(c.submode);
        if (!sub.isEmpty() && !m.equalsIgnoreCase(sub)) return m.isEmpty() ? sub : m + " (" + sub + ")";
        return m;
    }

    private static String joinNonEmpty(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    private static String nvl(String s) {
        return s == null ? "" : s.trim();
    }

    private String ratioText(int w, int h) {
        int a = w, b = h;
        while (b != 0) { int t = a % b; a = b; b = t; }
        int g = a <= 0 ? 1 : a;
        int rw = w / g, rh = h / g;
        if (rw > 40 || rh > 40) {
            float r = (float) w / (float) h;
            return String.format(Locale.US, "%.2f : 1", r);
        }
        return rw + " : " + rh;
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private static String formatDate(long ms) {
        if (ms <= 0) return "";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms));
    }

    private void addGroupTitle(LinearLayout box, Palette pal, String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(12.5f);
        t.setTextColor(pal.accent);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
        t.setPadding(dp(4), box.getChildCount() == 0 ? 0 : dp(8), 0, dp(8));
        box.addView(t);
    }

    private LinearLayout infoCard(Palette pal) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(3), dp(14), dp(3));
        GlassDrawable infoGlass = GlassDrawable.tonal(this, pal.field, dp(16)).asGlass();
        infoGlass.setBorder(pal.glassBorder, Math.max(1, dp(1)));
        l.setBackground(infoGlass);
        return l;
    }

    private LinearLayout.LayoutParams groupCardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(4);
        return lp;
    }

    private void addInfoRow(LinearLayout box, Palette pal, String key, String val) {
        if (box.getChildCount() > 0) {
            View div = new View(this);
            div.setBackgroundColor(pal.divider);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
            dlp.leftMargin = dp(68);
            box.addView(div, dlp);
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(8), 0, dp(8));
        TextView k = new TextView(this);
        k.setText(key);
        k.setTextSize(12f);
        k.setTextColor(pal.sub);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(dp(68), -2);
        klp.rightMargin = dp(8);
        row.addView(k, klp);
        TextView v = new TextView(this);
        v.setText(val);
        v.setTextSize(13f);
        v.setTextColor(pal.text);
        v.setLineSpacing(dp(2), 1.1f);
        v.setTextIsSelectable(true);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, -2, 1f);
        row.addView(v, vlp);
        box.addView(row);
    }

    @Override
    protected void onSaveInstanceState(android.os.Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("viewer_index", index);
    }

    @Override
    protected void onDestroy() {
        decodeGen++;
        try {
            if (infoDialog != null && infoDialog.isShowing()) infoDialog.dismiss();
        } catch (Throwable ignored) {
        }
        infoDialog = null;
        if (image != null) image.recycleBitmap();
        super.onDestroy();
    }
}
