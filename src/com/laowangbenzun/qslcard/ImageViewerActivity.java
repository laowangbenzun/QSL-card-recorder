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

import java.util.ArrayList;

/** 全屏看卡面：双指缩放、双击放大，多张时可左右切换。 */
public class ImageViewerActivity extends Activity {

    public static final String EXTRA_PATHS = "paths";
    public static final String EXTRA_INDEX = "index";

    private ArrayList<String> paths;
    private int index;
    private ZoomImageView image;
    private TextView counter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        paths = getIntent().getStringArrayListExtra(EXTRA_PATHS);
        if (paths == null) paths = new ArrayList<String>();
        index = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), Math.max(0, paths.size() - 1)));

        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            getWindow().getDecorView().setSystemUiVisibility(0);
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        image = new ZoomImageView(this);
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));

        TextView back = chip("\u2039", 30);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(dp(44), dp(44));
        blp.leftMargin = dp(12);
        blp.topMargin = dp(12);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        root.addView(back, blp);


        counter = chip("", 13);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2);
        clp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        clp.bottomMargin = dp(28);
        root.addView(counter, clp);

        if (paths.size() > 1) {
            TextView prev = chip("\u2039", 26);
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(48), dp(64));
            plp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            plp.leftMargin = dp(8);
            prev.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    show(index - 1, -1);
                }
            });
            root.addView(prev, plp);

            TextView next = chip("\u203a", 26);
            FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(dp(48), dp(64));
            nlp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            nlp.rightMargin = dp(8);
            next.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    show(index + 1, 1);
                }
            });
            root.addView(next, nlp);
        }

        setContentView(root);
        show(index, 0);
    }

    private void show(final int i, final int dir) {
        if (paths.isEmpty()) return;
        final int target = (i % paths.size() + paths.size()) % paths.size();
        final String path = paths.get(target);
        image.setTag(path);
        new Thread(new Runnable() {
            public void run() {
                final Bitmap b = decode(path);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!path.equals(image.getTag())) return;
                        index = target;
                        if (b == null) {
                            counter.setText("图片读取失败");
                            return;
                        }
                        image.setPhoto(b);
                        counter.setText((index + 1) + " / " + paths.size());
                        if (dir != 0) {
                            image.setAlpha(0f);
                            image.setTranslationX(dir * dp(56));
                            image.animate().alpha(1f).translationX(0f).setDuration(220).start();
                        } else {
                            image.setAlpha(0f);
                            image.animate().alpha(1f).setDuration(180).start();
                        }
                    }
                });
            }
        }).start();
    }

    private Bitmap decode(String path) {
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
        t.setTypeface(null, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x66000000);
        bg.setCornerRadius(dp(22));
        t.setBackground(bg);
        return t;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
