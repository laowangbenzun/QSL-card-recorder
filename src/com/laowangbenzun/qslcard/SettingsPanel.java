package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** 设置页内容，作为首页的底部导航页面之一。 */
public class SettingsPanel extends LinearLayout {

    private final Activity a;
    private final Palette p;
    private final Runnable onDataChanged;
    private TextView bandValue, modeValue;
    private View safetyRow, safetyDivider;

    public SettingsPanel(Activity activity, Palette palette) {
        this(activity, palette, null);
    }

    public SettingsPanel(Activity activity, Palette palette, Runnable onDataChanged) {
        super(activity);
        this.a = activity;
        this.p = palette;
        this.onDataChanged = onDataChanged;
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(4), dp(16), dp(24));

        TextView sec = text("新建卡片的默认值", 13, p.sub);
        sec.setPadding(dp(4), dp(8), 0, dp(8));
        addView(sec);

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.card);
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        addView(card, new LinearLayout.LayoutParams(-1, -2));

        bandValue = text(Defaults.band(a), 15, p.sub);
        card.addView(row("默认波段", bandValue, new View.OnClickListener() {
            public void onClick(View v) {
                pickList("默认波段", Defaults.BANDS, Defaults.band(a), new OnPick() {
                    public void onPick(String value) {
                        Defaults.setBand(a, value);
                        bandValue.setText(value);
                    }
                });
            }
        }));
        card.addView(divider());

        modeValue = text(Defaults.mode(a), 15, p.sub);
        card.addView(row("默认模式", modeValue, new View.OnClickListener() {
            public void onClick(View v) {
                pickList("默认模式", Modes.LIST, Defaults.mode(a), new OnPick() {
                    public void onPick(String value) {
                        Defaults.setMode(a, value);
                        modeValue.setText(value);
                    }
                });
            }
        }));
        card.addView(divider());

        EditText freqInput = new EditText(a);
        freqInput.setHint("如 14.270");
        freqInput.setText(Defaults.freq(a));
        freqInput.setHintTextColor(p.sub);
        freqInput.setTextColor(p.text);
        freqInput.setTextSize(15);
        freqInput.setSingleLine(true);
        freqInput.setGravity(Gravity.END);
        freqInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        freqInput.setBackgroundColor(0x00000000);
        freqInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a1, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                Defaults.setFreq(a, s.toString().trim());
            }
        });
        LinearLayout freqRow = new LinearLayout(a);
        freqRow.setOrientation(HORIZONTAL);
        freqRow.setGravity(Gravity.CENTER_VERTICAL);
        freqRow.setPadding(dp(16), dp(4), dp(16), dp(4));
        freqRow.addView(text("默认频率", 15, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        freqRow.addView(freqInput, new LinearLayout.LayoutParams(dp(110), -2));
        TextView unit = text("MHz", 13, p.sub);
        unit.setPadding(dp(6), 0, 0, 0);
        freqRow.addView(unit);
        card.addView(freqRow);

        TextView hint = text("新建卡片时会自动填入这些值，在编辑页里仍可随时改。频率单位 MHz，例如 14.270。",
                13, p.sub);
        hint.setPadding(dp(4), dp(14), dp(4), 0);
        hint.setLineSpacing(dp(3), 1f);
        addView(hint);

        TextView secData = text("数据", 13, p.sub);
        secData.setPadding(dp(4), dp(22), 0, dp(8));
        addView(secData);

        LinearLayout dataCard = new LinearLayout(a);
        dataCard.setOrientation(VERTICAL);
        GradientDrawable bgData = new GradientDrawable();
        bgData.setColor(p.card);
        bgData.setCornerRadius(dp(16));
        dataCard.setBackground(bgData);
        dataCard.addView(row("导出备份（CSV + 照片）", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        doExport();
                    }
                }));
        dataCard.addView(divider());
        dataCard.addView(row("合并重复的去卡", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        confirmDedupe();
                    }
                }));
        dataCard.addView(divider());
        dataCard.addView(row("导入备份（.zip）", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        pickImport();
                    }
                }));
        safetyDivider = divider();
        dataCard.addView(safetyDivider);
        safetyRow = row("导出上次导入前的自动备份", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        exportSafetyPick();
                    }
                });
        dataCard.addView(safetyRow);
        refreshSafetyRow();
        addView(dataCard, new LinearLayout.LayoutParams(-1, -2));

        TextView sec2 = text("其他", 13, p.sub);
        sec2.setPadding(dp(4), dp(22), 0, dp(8));
        addView(sec2);

        LinearLayout card2 = new LinearLayout(a);
        card2.setOrientation(VERTICAL);
        GradientDrawable bg2 = new GradientDrawable();
        bg2.setColor(p.card);
        bg2.setCornerRadius(dp(16));
        card2.setBackground(bg2);
        card2.addView(row("撤回同意用户协议", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        confirmRevoke();
                    }
                }));
        card2.addView(divider());
        card2.addView(row("运行日志", text("崩溃记录", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        a.startActivity(new Intent(a, LogActivity.class));
                        a.overridePendingTransition(R.anim.slide_up_in, R.anim.fade_out);
                    }
                }));
        card2.addView(divider());
        card2.addView(row("关于 QSL 卡片记录", text(versionName(), 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        a.startActivity(new Intent(a, AboutActivity.class));
                        a.overridePendingTransition(R.anim.slide_up_in, R.anim.fade_out);
                    }
                }));
        addView(card2, new LinearLayout.LayoutParams(-1, -2));
    }



    private void pickImport() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        a.startActivityForResult(Intent.createChooser(intent, "选择备份 zip"), MainActivity.REQ_IMPORT);
    }

    /** 由 MainActivity.onActivityResult 转进来。 */
    public void importFrom(final Uri uri) {
        new AlertDialog.Builder(a)
                .setTitle("导入备份")
                .setMessage("导入前会先自动备份当前数据。随后用这个备份覆盖还原卡片和照片；若导入中途出错，会自动恢复原数据。继续吗？")
                .setPositiveButton("覆盖导入", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        doImport(uri);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void doImport(final Uri uri) {
        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("正在导入")
                .setMessage("还原卡片记录和照片…")
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(new Runnable() {
            public void run() {
                final String r = Backup.restore(a, QslDb.get(a), uri);
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        dlg.dismiss();
                        if (r.startsWith("ok:")) {
                            refreshSafetyRow();
                            if (onDataChanged != null) onDataChanged.run();
                            String summary = Backup.getLastRestoreSummary();
                            if (summary == null || summary.isEmpty()) {
                                summary = "已导入 " + r.substring(3) + " 张卡片";
                            }
                            AlertDialog.Builder b = new AlertDialog.Builder(a)
                                    .setTitle("导入完成")
                                    .setMessage(summary)
                                    .setPositiveButton("知道了", null);
                            if (Backup.hasSafetyBackup(a)) {
                                b.setNeutralButton("导出自动备份", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int w) {
                                        exportSafetyPick();
                                    }
                                });
                            }
                            b.show();
                        } else {
                            Toast.makeText(a, "导入失败：" + r.substring("err:".length()),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }


    private void refreshSafetyRow() {
        int vis = Backup.hasSafetyBackup(a) ? View.VISIBLE : View.GONE;
        if (safetyRow != null) safetyRow.setVisibility(vis);
        if (safetyDivider != null) safetyDivider.setVisibility(vis);
    }

    private void exportSafetyPick() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, "qsl-safety-backup-" + System.currentTimeMillis() + ".zip");
        a.startActivityForResult(intent, MainActivity.REQ_EXPORT_SAFETY);
    }

    public void exportSafetyTo(final Uri uri) {
        new Thread(new Runnable() {
            public void run() {
                final String r = Backup.exportSafetyBackup(a, uri);
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        Toast.makeText(a, r.startsWith("ok:") ? "已导出自动备份" : ("导出失败：" + r.substring("err:".length())),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private void doExport() {
        new AlertDialog.Builder(a)
                .setTitle("导出备份")
                .setMessage("会导出全部卡片记录（CSV 表格）和全部照片，打包成一个 zip。\n\n下一步选择保存位置。")
                .setPositiveButton("选择位置并导出", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_TITLE, Backup.suggestName());
                        a.startActivityForResult(intent, MainActivity.REQ_EXPORT);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 由 MainActivity.onActivityResult 转进来，uri 是用户选的保存位置。 */
    public void exportTo(final Uri uri) {
        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("正在导出")
                .setMessage("正在打包 CSV 和照片…")
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(new Runnable() {
            public void run() {
                final String r = Backup.export(a, QslDb.get(a), uri);
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        dlg.dismiss();
                        if (r.startsWith("ok:")) {
                            Toast.makeText(a, "已导出 " + r.substring(3) + " 张卡片",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(a, "导出失败：" + r.substring("err:".length()),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }


    private void confirmRevoke() {
        new AlertDialog.Builder(a)
                .setTitle("撤回同意用户协议")
                .setMessage("撤回后需要重新阅读并同意用户协议才能继续使用。\n\n卡片数据不会删除。")
                .setPositiveButton("撤回", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Consent.revoke(a);
                        a.startActivity(new Intent(a, AgreementActivity.class));
                        a.overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                        a.finish();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDedupe() {
        new AlertDialog.Builder(a)
                .setTitle("合并重复的去卡")
                .setMessage("会把呼号相同的去卡合成一条，回卡状态取并集。")
                .setPositiveButton("合并", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int n = QslDb.get(a).dedupeOutgoing();
                        Toast.makeText(a, n > 0 ? "已合并 " + n + " 条" : "没有重复的去卡",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String versionName() {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private interface OnPick {
        void onPick(String value);
    }

    private void pickList(final String title, String[] base, String current, final OnPick onPick) {
        final String[] items = new String[base.length + 1];
        System.arraycopy(base, 0, items, 0, base.length);
        items[base.length] = "自定义…";
        int sel = -1;
        for (int i = 0; i < base.length; i++) {
            if (base[i].equalsIgnoreCase(current)) {
                sel = i;
                break;
            }
        }
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setSingleChoiceItems(items, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        if (which == items.length - 1) {
                            custom(title, onPick);
                        } else {
                            onPick.onPick(items[which]);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void custom(String title, final OnPick onPick) {
        final EditText input = new EditText(a);
        input.setTextSize(15);
        input.setSingleLine(true);
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = input.getText().toString().trim();
                        if (!v.isEmpty()) onPick.onPick(v.toUpperCase(Locale.US));
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private LinearLayout row(String label, TextView value, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(14), dp(16), dp(14));
        r.setClickable(true);
        r.setOnClickListener(click);
        r.addView(text(label, 15, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(value);
        TextView arrow = text("\u203a", 18, p.sub);
        arrow.setPadding(dp(6), 0, 0, 0);
        r.addView(arrow);
        return r;
    }

    private View divider() {
        View d = new View(a);
        d.setBackgroundColor(p.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
        lp.leftMargin = dp(16);
        d.setLayoutParams(lp);
        return d;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        return t;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                a.getResources().getDisplayMetrics()));
    }
}
