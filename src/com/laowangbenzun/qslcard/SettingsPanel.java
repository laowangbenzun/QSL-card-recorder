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
import android.widget.FrameLayout;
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
    private TextView[] themeSegs;
    private FrameLayout themeSegFrame;
    private LinearLayout themeTabsRow;
    private View themeThumb;
    private boolean themeThumbPlaced;
    private TextView themeNowBadge, themeHint;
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
        setPadding(dp(16), dp(0), dp(16), dp(24));

        addView(buildWelcomeBanner(), new LinearLayout.LayoutParams(-1, -2));

        TextView secTheme = Ui.sectionHeader(a, p, "外观");
        secTheme.setPadding(dp(4), dp(10), 0, dp(8));
        addView(secTheme);
        addView(buildThemeCard(), new LinearLayout.LayoutParams(-1, -2));

        TextView sec = Ui.sectionHeader(a, p, "新建卡片的默认值");
        sec.setPadding(dp(4), dp(10), 0, dp(8));
        addView(sec);

        LinearLayout card = Ui.glassCard(a, p, 24, true);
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
        freqInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        freqInput.setSingleLine(true);
        freqInput.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        freqInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        styleInlineInput(freqInput);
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
        freqRow.setPadding(dp(18), dp(8), dp(14), dp(8));
        freqRow.setMinimumHeight(dp(52));
        freqRow.addView(text("默认频率", 14.5f, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        freqRow.addView(freqInput, new LinearLayout.LayoutParams(dp(118), dp(38)));
        TextView unit = text("MHz", 13, p.sub);
        unit.setPadding(dp(6), 0, 0, 0);
        freqRow.addView(unit);
        card.addView(freqRow);
        card.addView(divider());

        card.addView(editRow("我的默认呼号", "如 BH6TJU", Defaults.stationCallsign(a), new OnTextSave() {
            public void save(String v) {
                Defaults.setStationCallsign(a, v);
            }
        }));
        card.addView(divider());
        card.addView(editRow("我的默认网格", "如 PM04AB", Defaults.myGrid(a), new OnTextSave() {
            public void save(String v) {
                String g = GridLocator.normalize(v);
                Defaults.setMyGrid(a, g != null ? g : v);
            }
        }));

        TextView hint = text("新建卡片时会自动填入这些值，在编辑页里仍可随时改。频率单位 MHz，例如 14.270。",
                13, p.sub);
        hint.setPadding(dp(6), dp(12), dp(6), 0);
        hint.setLineSpacing(dp(3), 1f);
        addView(hint);

        TextView secData = Ui.sectionHeader(a, p, "数据");
        secData.setPadding(dp(4), dp(22), 0, dp(8));
        addView(secData);

        LinearLayout dataCard = Ui.glassCard(a, p, 24, true);
        dataCard.addView(row("导出备份（CSV + 照片）", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        doExport();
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
        // 在自动备份行上方插入 ADIF 导入导出入口，保持自动备份行作为最后一行
        int safetyIndex = dataCard.indexOfChild(safetyDivider);
        if (safetyIndex < 0) safetyIndex = dataCard.getChildCount();
        dataCard.addView(divider(), safetyIndex++);
        dataCard.addView(row("导出 ADIF（.adi 通联日志）", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        pickExportAdif();
                    }
                }), safetyIndex++);
        dataCard.addView(divider(), safetyIndex++);
        dataCard.addView(row("导入 ADIF（.adi 通联日志）", text("", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        pickImportAdif();
                    }
                }), safetyIndex);
        refreshSafetyRow();
        addView(dataCard, new LinearLayout.LayoutParams(-1, -2));

        TextView sec2 = Ui.sectionHeader(a, p, "其他");
        sec2.setPadding(dp(4), dp(22), 0, dp(8));
        addView(sec2);

        LinearLayout card2 = Ui.glassCard(a, p, 24, true);
        card2.addView(row("用户协议与隐私政策", text("可随时查阅", 15, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        Intent it = new Intent(a, AgreementActivity.class);
                        it.putExtra(AgreementActivity.EXTRA_VIEW_ONLY, true);
                        a.startActivity(it);
                        a.overridePendingTransition(R.anim.slide_up_in, R.anim.fade_out);
                    }
                }));
        card2.addView(divider());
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



    private View buildThemeCard() {
        LinearLayout card = Ui.glassCard(a, p, 24, true);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout top = new LinearLayout(a);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text("外观主题", 15, p.text);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setSingleLine(true);
        top.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        themeNowBadge = text("", 12.5f, p.sub);
        themeNowBadge.setSingleLine(true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.leftMargin = dp(8);
        top.addView(themeNowBadge, blp);
        card.addView(top);

        final int[] modes = {ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK};
        String[] labels = {ThemeMode.shortLabel(ThemeMode.SYSTEM),
                ThemeMode.shortLabel(ThemeMode.LIGHT), ThemeMode.shortLabel(ThemeMode.DARK)};
        LinearLayout tabs = new LinearLayout(a);
        tabs.setOrientation(HORIZONTAL);
        tabs.setBackground(null);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        themeSegs = new TextView[modes.length];
        for (int i = 0; i < modes.length; i++) {
            final int m = modes[i];
            TextView t = text(labels[i], 13.5f, p.sub);
            t.setGravity(Gravity.CENTER);
            t.setClickable(true);
            t.setFocusable(true);
            t.setContentDescription("外观模式：" + labels[i]);
            Motion.pressFeedback(t, 0.96f);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    applyThemeMode(m);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            if (i > 0) lp.leftMargin = dp(4);
            tabs.addView(t, lp);
            themeSegs[i] = t;
        }
        themeTabsRow = tabs;
        themeSegFrame = new FrameLayout(a);
        themeSegFrame.setBackground(GlassDrawable.tonal(a, p.field, dp(22)));
        themeThumb = new View(a);
        themeThumb.setClickable(false);
        themeThumb.setFocusable(false);
        GlassDrawable thumbGlass = GlassDrawable.solidCard(a, p, 18);
        thumbGlass.setBorder(p.dark ? 0x2EFFFFFF : 0x2A1B66DE, Math.max(1, dp(0.8f)));
        themeThumb.setBackground(thumbGlass);
        themeSegFrame.addView(themeThumb, new FrameLayout.LayoutParams(dp(40), dp(38)));
        themeSegFrame.addView(tabs, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(-1, -2);
        tabsLp.topMargin = dp(12);
        card.addView(themeSegFrame, tabsLp);

        themeHint = text("", 12.5f, p.sub);
        themeHint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(10);
        card.addView(themeHint, hlp);

        refreshThemeSegments();
        return card;
    }

    private void styleThemeSeg(TextView t, boolean selected) {
        t.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        t.setTextColor(selected ? p.accent : p.sub);
        t.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        t.setElevation(0f);
        t.setSelected(selected);
    }

    void refreshThemeSegments() {
        if (themeSegs == null) return;
        int cur = ThemeMode.get(a);
        int[] modes = {ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK};
        for (int i = 0; i < themeSegs.length; i++) {
            styleThemeSeg(themeSegs[i], modes[i] == cur);
        }
        if (themeThumb != null && themeSegFrame != null && themeTabsRow != null) {
            int selIdx = cur == ThemeMode.LIGHT ? 1 : (cur == ThemeMode.DARK ? 2 : 0);
            Motion.moveGlassSegmentThumb(themeSegFrame, themeTabsRow, themeThumb, themeSegs[selIdx], themeThumbPlaced);
            themeThumbPlaced = true;
        }
        if (themeNowBadge != null) {
            boolean effDark = ThemeMode.isDarkEffective(a, cur);
            themeNowBadge.setText(effDark ? "当前为深色" : "当前为浅色");
        }
        if (themeHint != null) {
            if (cur == ThemeMode.LIGHT) {
                themeHint.setText("固定使用浅色主题，不受系统深色切换影响。");
            } else if (cur == ThemeMode.DARK) {
                themeHint.setText("固定使用深色主题，不受系统浅色切换影响。");
            } else {
                themeHint.setText("跟随系统深色模式（当前系统为"
                        + (ThemeMode.systemIsDark(a) ? "深色" : "浅色") + "模式）。");
            }
        }
    }

    /** 选择外观模式：保存后立即刷新选中态；有效深浅色变化时才平滑重建并停留在原页面。 */
    void applyThemeMode(int mode) {
        int m = ThemeMode.normalize(mode);
        if (m == ThemeMode.get(a)) {
            refreshThemeSegments();
            return;
        }
        boolean needRecreate = ThemeMode.needsRecreate(a, m);
        ThemeMode.set(a, m);
        refreshThemeSegments();
        if (themeSegs != null) {
            int idx = (m == ThemeMode.LIGHT) ? 1 : (m == ThemeMode.DARK ? 2 : 0);
            if (idx >= 0 && idx < themeSegs.length) Motion.confirmPulse(themeSegs[idx]);
        }
        if (needRecreate) {
            // 纯淡入淡出交叉过渡 + 提前把窗口底色刷成目标主题底色，杜绝闪白或缩放跳变。
            a.getWindow().setWindowAnimations(R.style.QslThemeSwitchWindowAnim);
            a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                    ThemeMode.targetWindowBg(a, m)));
            a.recreate();
        }
    }

    private int pendingAdifExportScope = -1;

    private void pickExportAdif() {
        Ui.dialog(a)
                .setTitle("导出 ADIF 选择范围")
                .setItems(new String[]{
                        "全部卡片（来卡 + 去卡）",
                        "仅来卡",
                        "仅去卡"
                }, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        pendingAdifExportScope = (which == 0) ? -1 : (which - 1);
                        confirmExportAdif();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmExportAdif() {
        Ui.dialog(a)
                .setTitle("导出 ADIF 日志")
                .setMessage("将导出为标准 ADIF 3.1 文件（.adi），可导入电脑日志软件（Log4OM、HRD、N1MM 等）。\n\n卡片收/寄状态按纸质卡 CARD 介质写入；未填 UTC 时间的记录会保留并在导出后提示。\n\n下一步选择保存位置。")
                .setPositiveButton("选择位置并导出", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("text/plain");
                        intent.putExtra(Intent.EXTRA_TITLE, AdifIO.suggestFileName());
                        a.startActivityForResult(intent, MainActivity.REQ_EXPORT_ADIF);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private boolean uiAlive() {
        return a != null && !a.isFinishing() && !a.isDestroyed();
    }

    private static void dismissQuietly(AlertDialog d) {
        try {
            if (d != null && d.isShowing()) d.dismiss();
        } catch (Throwable ignored) {
        }
    }

    /** 由 MainActivity.onActivityResult 转进来。 */
    public void exportAdifTo(final Uri uri) {
        final int scope = pendingAdifExportScope;
        final AlertDialog dlg = Ui.dialog(a)
                .setTitle("正在导出 ADIF")
                .setMessage("正在生成通联日志…")
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(new Runnable() {
            public void run() {
                AdifIO.ExportSummary sum = null;
                String err = null;
                try {
                    sum = AdifIO.exportTo(a, uri, scope);
                } catch (Exception e) {
                    err = e.getMessage() != null ? e.getMessage() : e.toString();
                }
                final AdifIO.ExportSummary fSum = sum;
                final String fErr = err;
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        dismissQuietly(dlg);
                        if (!uiAlive()) return;
                        if (fErr == null && fSum != null) {
                            Ui.dialog(a)
                                    .setTitle("导出 ADIF 完成")
                                    .setMessage(fSum.toReportText())
                                    .setPositiveButton("知道了", null)
                                    .show();
                        } else {
                            Toast.makeText(a, "导出 ADIF 失败：" + fErr, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void pickImportAdif() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        a.startActivityForResult(Intent.createChooser(intent, "选择 ADIF 文件 (.adi / .adif)"),
                MainActivity.REQ_IMPORT_ADIF);
    }

    /** 由 MainActivity.onActivityResult 转进来：先解析预览，再让用户选导入策略。 */
    public void importAdifFrom(final Uri uri) {
        final AlertDialog loading = Ui.dialog(a)
                .setTitle("正在读取 ADIF")
                .setMessage("正在解析日志文件…")
                .setCancelable(false)
                .create();
        loading.show();
        new Thread(new Runnable() {
            public void run() {
                final AdifIO.ImportPreview preview = AdifIO.previewFrom(a, uri);
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        dismissQuietly(loading);
                        if (!uiAlive()) return;
                        showImportAdifOptions(preview);
                    }
                });
            }
        }).start();
    }

    void showImportAdifOptions(final AdifIO.ImportPreview preview) {
        if (preview == null || preview.error != null) {
            Ui.dialog(a)
                    .setTitle("无法读取 ADIF")
                    .setMessage("解析失败：" + (preview != null ? preview.error : "未知错误")
                            + "\n\n请选择标准的 .adi / .adif 文本文件（支持 gzip 压缩）。")
                    .setPositiveButton("知道了", null)
                    .show();
            return;
        }
        if (preview.records.isEmpty()) {
            Ui.dialog(a)
                    .setTitle("未找到 ADIF 记录")
                    .setMessage("文件中没有解析到 <…> 格式的 ADIF 字段或 <EOR> 记录。")
                    .setPositiveButton("知道了", null)
                    .show();
            return;
        }

        final android.widget.RadioGroup group = new android.widget.RadioGroup(a);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(dp(20), dp(6), dp(20), 0);

        android.widget.TextView tip = text(preview.summaryHint(), 13, p.text);
        tip.setLineSpacing(dp(3), 1f);
        tip.setPadding(dp(20), dp(4), dp(20), dp(6));
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(VERTICAL);
        box.addView(tip);

        String[] labels = {
                "自动按 QSL 标记（已收到卡→来卡，已寄出/待寄出→去卡，无标记跳过）",
                "全部作为来卡导入",
                "全部作为去卡导入（QSL_SENT=Y 记已寄出，QSL_RCVD=Y 记已回卡，其余待寄出）"
        };
        for (int i = 0; i < labels.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(a);
            rb.setText(labels[i]);
            rb.setTextSize(14);
            rb.setId(i + 1);
            rb.setPadding(0, dp(4), 0, dp(4));
            group.addView(rb);
        }
        group.check(1); // 默认自动按 QSL 标记
        box.addView(group);

        android.widget.TextView note = text("导入只按同一次通联查重并补全空字段：不会按呼号合并、不覆盖已有照片与寄出时间、已回卡不会改回未回卡；也不会因导入日志而自动生成另一方向的卡片。",
                12, p.sub);
        note.setLineSpacing(dp(3), 1f);
        note.setPadding(dp(20), dp(8), dp(20), dp(4));
        box.addView(note);

        final AlertDialog dlg = Ui.dialog(a)
                .setTitle("导入 ADIF")
                .setView(box)
                .setPositiveButton("开始导入", null)
                .setNegativeButton("取消", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface d) {
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        int checked = group.getCheckedRadioButtonId();
                        int mode = AdifIO.MODE_AUTO;
                        if (checked == 2) mode = AdifIO.MODE_ALL_INCOMING;
                        else if (checked == 3) mode = AdifIO.MODE_ALL_OUTGOING;
                        dlg.dismiss();
                        runImportAdif(preview, mode);
                    }
                });
            }
        });
        dlg.show();
    }

    private void runImportAdif(final AdifIO.ImportPreview preview, final int mode) {
        final AlertDialog loading = Ui.dialog(a)
                .setTitle("正在导入 ADIF")
                .setMessage("正在查重并写入卡片库…")
                .setCancelable(false)
                .create();
        loading.show();
        new Thread(new Runnable() {
            public void run() {
                AdifIO.ImportSummary sum = null;
                String err = null;
                try {
                    sum = AdifIO.importRecords(a, preview.records, mode);
                    sum.malformedIgnored = preview.malformed;
                } catch (Exception e) {
                    err = e.getMessage() != null ? e.getMessage() : e.toString();
                }
                final AdifIO.ImportSummary fSum = sum;
                final String fErr = err;
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        dismissQuietly(loading);
                        if (!uiAlive()) return;
                        if (fErr == null && fSum != null) {
                            if (onDataChanged != null) onDataChanged.run();
                            Ui.dialog(a)
                                    .setTitle("ADIF 导入完成")
                                    .setMessage(fSum.toReportText())
                                    .setPositiveButton("知道了", null)
                                    .show();
                        } else {
                            Toast.makeText(a, "导入 ADIF 失败：" + fErr, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void pickImport() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        a.startActivityForResult(Intent.createChooser(intent, "选择备份 zip"), MainActivity.REQ_IMPORT);
    }

    /** 由 MainActivity.onActivityResult 转进来。 */
    public void importFrom(final Uri uri) {
        Ui.dialog(a)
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
        final AlertDialog dlg = Ui.dialog(a)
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
                        dismissQuietly(dlg);
                        if (!uiAlive()) return;
                        if (r != null && r.startsWith("ok:")) {
                            refreshSafetyRow();
                            if (onDataChanged != null) onDataChanged.run();
                            String summary = Backup.getLastRestoreSummary();
                            if (summary == null || summary.isEmpty()) {
                                summary = "已导入 " + r.substring(3) + " 张卡片";
                            }
                            AlertDialog.Builder b = Ui.dialog(a)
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
                        if (!uiAlive()) return;
                        Toast.makeText(a, r != null && r.startsWith("ok:") ? "已导出自动备份"
                                : ("导出失败：" + (r != null && r.length() >= 4 ? r.substring(4) : String.valueOf(r))),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private void doExport() {
        Ui.dialog(a)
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
        final AlertDialog dlg = Ui.dialog(a)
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
                        dismissQuietly(dlg);
                        if (!uiAlive()) return;
                        if (r != null && r.startsWith("ok:")) {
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
        Ui.dialog(a)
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

    private interface OnTextSave {
        void save(String value);
    }

    private View editRow(String label, String hint, String initial, final OnTextSave saver) {
        EditText input = new EditText(a);
        input.setHint(hint);
        input.setText(initial);
        input.setHintTextColor(p.sub);
        input.setTextColor(p.text);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        input.setSingleLine(true);
        input.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        styleInlineInput(input);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a1, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                saver.save(s.toString().trim());
            }
        });
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(8), dp(14), dp(8));
        r.setMinimumHeight(dp(52));
        r.addView(text(label, 14.5f, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(input, new LinearLayout.LayoutParams(dp(156), dp(38)));
        return r;
    }

    /** 设置页顶部「2.0 新特性」玻璃横幅入口：随时重温大版本欢迎页。 */
    private View buildWelcomeBanner() {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(GlassDrawable.soft(a, p, 24));
        Ui.roundClip(card, dp(24), 0f);
        card.setPadding(dp(16), dp(14), dp(14), dp(14));
        card.setClickable(true);

        TextView badge = text("2.0", 15f, 0xFFFFFFFF);
        badge.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        badge.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF3482FF, 0xFF6C5CE7});
        bg.setCornerRadius(dp(15));
        badge.setBackground(bg);
        card.addView(badge, new LinearLayout.LayoutParams(dp(50), dp(50)));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
        clp.leftMargin = dp(14);
        card.addView(col, clp);

        TextView t = text("探索 2.0 新特性", 15.5f, p.text);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        col.addView(t);
        TextView s = text("重温大版本亮点与柔光玻璃焕新", 12f, p.sub);
        s.setPadding(0, dp(4), 0, 0);
        col.addView(s);

        View chev = Ui.chevron(a, p);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(dp(22), dp(22));
        vlp.leftMargin = dp(6);
        card.addView(chev, vlp);

        Motion.pressFeedback(card, 0.98f);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                a.startActivity(new Intent(a, WelcomeActivity.class));
                a.overridePendingTransition(R.anim.hyper_open_in, R.anim.fade_out);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        card.setLayoutParams(lp);
        return card;
    }

    private String versionName() {
        try {
            String v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
            if (v != null && !v.isEmpty()) return v;
        } catch (Exception ignored) {
        }
        return Changelog.ALL[0].version;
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
        Ui.dialog(a)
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
        LinearLayout wrap = new LinearLayout(a);
        wrap.setPadding(dp(22), dp(4), dp(22), dp(4));
        input.setBackground(fieldDrawable(false));
        input.setPadding(dp(14), dp(11), dp(14), dp(11));
        wrap.addView(input, new LinearLayout.LayoutParams(-1, -2));
        Ui.dialog(a)
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = input.getText().toString().trim();
                        if (!v.isEmpty()) onPick.onPick(v.toUpperCase(Locale.US));
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void styleInlineInput(final EditText e) {
        e.setBackground(fieldDrawable(false));
        e.setPadding(dp(10), dp(6), dp(10), dp(6));
        e.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean hasFocus) {
                v.setBackground(fieldDrawable(hasFocus));
            }
        });
    }

    private GlassDrawable fieldDrawable(boolean focused) {
        GlassDrawable g = GlassDrawable.tonal(a, focused ? p.solidTop : p.field, dp(12));
        g.setBorder(focused ? p.fieldFocusStroke : p.fieldStroke, Math.max(1, dp(focused ? 1.3f : 0.8f)));
        return g;
    }

    private LinearLayout row(String label, TextView value, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(14), dp(14), dp(14));
        r.setMinimumHeight(dp(52));
        r.setClickable(true);
        r.setOnClickListener(click);
        r.addView(text(label, 14.5f, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        value.setTextColor(p.sub);
        value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        r.addView(value);
        android.widget.ImageView arrow = Ui.chevron(a, p);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(20), dp(20));
        alp.leftMargin = dp(4);
        r.addView(arrow, alp);
        Motion.pressFeedback(r, 0.985f);
        return r;
    }

    private View divider() {
        View d = new View(a);
        d.setBackgroundColor(p.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.7f)));
        lp.leftMargin = dp(18);
        lp.rightMargin = dp(18);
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
