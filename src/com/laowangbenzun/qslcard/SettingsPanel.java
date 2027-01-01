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
    private TextView updateValue;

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

        TextView sec = Ui.sectionHeader(a, p, "通联与卡片默认值");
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
        card.addView(divider());
        card.addView(editRow("默认设备名称", "如 泉盛 UV-K6", Defaults.rig(a), new OnTextSave() {
            public void save(String v) {
                Defaults.setRig(a, v);
            }
        }));
        card.addView(divider());
        card.addView(editRow("默认天线名称", "如 八木 / 钻石 SG-7900", Defaults.antenna(a), new OnTextSave() {
            public void save(String v) {
                Defaults.setAntenna(a, v);
            }
        }));
        card.addView(divider());
        card.addView(editRow("默认功率 (W)", "如 10", Defaults.power(a), new OnTextSave() {
            public void save(String v) {
                Defaults.setPower(a, v);
            }
        }, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL));

        TextView hint = text("新建卡片和「通联」记录 QSO 都会使用这组默认值（QSO 频率留空时自动补该波段参考频率）。波段/频率/模式/本方呼号设置是唯一默认来源；通联保存时会把当前填写的设备、天线和功率记为默认设备/天线/功率供下一笔沿用，也可在这里直接修改。频率单位 MHz，例如 14.270。",
                13, p.sub);
        hint.setPadding(dp(6), dp(12), dp(6), 0);
        hint.setLineSpacing(dp(3), 1f);
        addView(hint);

        // 启动与输入：冷启动默认打开页面 + 呼号内嵌专用键盘开关
        {
            TextView secIo = Ui.sectionHeader(a, p, "启动与输入");
            secIo.setPadding(dp(4), dp(22), 0, dp(8));
            addView(secIo);
            LinearLayout ioCard = Ui.glassCard(a, p, 24, true);
            addView(ioCard, new LinearLayout.LayoutParams(-1, -2));

            final TextView startPageValue = text(Defaults.START_PAGE_LABELS[Defaults.startPage(a)], 15, p.sub);
            ioCard.addView(row("启动时打开的页面", startPageValue, new View.OnClickListener() {
                public void onClick(View v) {
                    int cur = Defaults.startPage(a);
                    android.app.AlertDialog dlg = Ui.dialog(a)
                            .setTitle("启动时打开的页面")
                            .setSingleChoiceItems(Defaults.START_PAGE_LABELS, cur, new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int which) {
                                    d.dismiss();
                                    Defaults.setStartPage(a, which);
                                    startPageValue.setText(Defaults.START_PAGE_LABELS[which]);
                                }
                            })
                            .setNegativeButton("取消", null)
                            .create();
                    dlg.show();
                }
            }));

            ioCard.addView(divider());
            ioCard.addView(toggleRow("主页一言签名", Defaults.hitokotoEnabled(a), new OnBoolToggle() {
                public void onToggle(boolean on) {
                    Defaults.setHitokotoEnabled(a, on);
                    if (on && HitokotoManager.currentItem(a) == null) HitokotoManager.nextLocalFallback(a);
                    if (onDataChanged != null) onDataChanged.run();
                }
            }, startupInfoIcon()));

            ioCard.addView(divider());
            final TextView kbModeValue = text(Defaults.useInlineCallsignKeyboard(a) ? "内嵌呼号键盘" : "系统输入法", 15, p.sub);
            ioCard.addView(row("呼号输入键盘", kbModeValue, new View.OnClickListener() {
                public void onClick(View v) {
                    final String[] opts = {"内嵌呼号键盘（推荐）", "系统输入法"};
                    int cur = Defaults.useInlineCallsignKeyboard(a) ? 0 : 1;
                    android.app.AlertDialog dlg = Ui.dialog(a)
                            .setTitle("呼号输入键盘")
                            .setSingleChoiceItems(opts, cur, new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int which) {
                                    d.dismiss();
                                    Defaults.setUseInlineCallsignKeyboard(a, which == 0);
                                    kbModeValue.setText(opts[which]);
                                    CallsignKeyboardController.hide(a);
                                }
                            })
                            .setNegativeButton("取消", null)
                            .create();
                    dlg.show();
                }
            }));

        }

        buildVoiceSettingsSection();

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
                }), safetyIndex++);
        dataCard.addView(divider(), safetyIndex);
        dataCard.addView(row("ADIF 对账回填（仅更新回卡）", text("LoTW / eQSL", 12.5f, p.sub),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        try {
                            Intent it = new Intent(a, StatsActivity.class);
                            it.putExtra("auto_pick_adif", true);
                            a.startActivity(it);
                            a.overridePendingTransition(R.anim.hyper_open_in, R.anim.fade_out);
                        } catch (Exception e) {
                            android.widget.Toast.makeText(a, "暂时无法打开对账页面", android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }
                }), safetyIndex);
        refreshSafetyRow();
        addView(dataCard, new LinearLayout.LayoutParams(-1, -2));

        addUpdateSection();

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

    private void addUpdateSection() {
        TextView secUpdate = Ui.sectionHeader(a, p, "软件更新");
        secUpdate.setPadding(dp(4), dp(22), 0, dp(8));
        addView(secUpdate);

        LinearLayout card = Ui.glassCard(a, p, 24, true);
        updateValue = text(versionName(), 15, p.sub);
        card.addView(row("检查软件更新", updateValue, new View.OnClickListener() {
            public void onClick(View v) {
                checkUpdatesManually();
            }
        }));
        card.addView(divider());
        card.addView(toggleRow("自动检查更新", Defaults.autoUpdateCheckEnabled(a), new OnBoolToggle() {
            public void onToggle(boolean on) {
                Defaults.setAutoUpdateCheckEnabled(a, on);
                Toast.makeText(a, on ? "已开启自动检查更新" : "已关闭自动检查更新，仍可手动检查",
                        Toast.LENGTH_SHORT).show();
            }
        }));
        card.addView(divider());
        TextView hint = text("默认开启，每天最多检查一次，仅查询 GitHub 公开的正式版信息，不携带呼号、通联日志或设备标识。关闭后仍可手动检查。", 12f, p.sub);
        hint.setLineSpacing(dp(2), 1f);
        hint.setPadding(dp(18), dp(10), dp(18), dp(12));
        card.addView(hint);
        addView(card, new LinearLayout.LayoutParams(-1, -2));
    }

    private void checkUpdatesManually() {
        if (updateValue == null) return;
        updateValue.setText("正在检查…");
        UpdateManager.requestCheck(a, new UpdateManager.Callback() {
            public void onResult(UpdateManager.Result result) {
                if (a.isFinishing() || updateValue == null) return;
                if (result.hasUpdate()) {
                    updateValue.setText("发现新版本 " + result.release.version);
                    UpdateUi.showUpdateAvailable(a, result.release);
                    return;
                }
                switch (result.status) {
                    case UP_TO_DATE:
                        updateValue.setText("已是最新版本");
                        Toast.makeText(a, "当前已是最新版本", Toast.LENGTH_SHORT).show();
                        break;
                    case ERROR:
                        updateValue.setText("检查失败，点击重试");
                        if (result.message.length() > 0) {
                            Toast.makeText(a, result.message, Toast.LENGTH_SHORT).show();
                        }
                        break;
                    case SKIPPED:
                        updateValue.setText(versionName());
                        Toast.makeText(a, "同意用户协议后才能检查更新", Toast.LENGTH_SHORT).show();
                        break;
                    case BUSY:
                    default:
                        updateValue.setText(versionName());
                        if (result.message.length() > 0) {
                            Toast.makeText(a, result.message, Toast.LENGTH_SHORT).show();
                        }
                        break;
                }
            }
        });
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


    // ===================== AI 语音速记设置分组 =====================

    private interface OnBoolToggle {
        void onToggle(boolean on);
    }

    private interface OnPlainTextSave {
        void save(String value);
    }

    private void buildVoiceSettingsSection() {
        TextView secVoice = Ui.sectionHeader(a, p, "AI 语音速记");
        secVoice.setPadding(dp(4), dp(22), 0, dp(8));
        addView(secVoice);

        LinearLayout vCard = Ui.glassCard(a, p, 24, true);
        addView(vCard, new LinearLayout.LayoutParams(-1, -2));

        // 1. 语音录入模式三选一
        final String[] shortLabels = {"AI 原声直传（推荐）", "系统听写 + AI 纠错", "纯本地离线（免 Key）"};
        final TextView modeVal = text(shortLabels[VoiceQsoSettings.voiceMode(a)], 15, p.sub);
        // 语音专用本方呼号锚点：与「我的默认呼号」同一存储键，在此直填方便语音纠错与近形本台剔除
        final TextView ownVoiceTip = text("", 12, p.sub);
        ownVoiceTip.setPadding(dp(18), 0, dp(18), dp(8));
        updateOwnVoiceTip(ownVoiceTip);
        vCard.addView(editRow("语音本方呼号", "本台呼号", Defaults.stationCallsign(a), new OnTextSave() {
            public void save(String v) {
                Defaults.setStationCallsign(a, v);
                updateOwnVoiceTip(ownVoiceTip);
            }
        }));
        vCard.addView(ownVoiceTip);
        vCard.addView(divider());
        vCard.addView(row("语音录入模式", modeVal, new View.OnClickListener() {
            public void onClick(View v) {
                final int cur = VoiceQsoSettings.voiceMode(a);
                String[] descItems = {
                        "AI 原声直传（DeepSeek 双步 · 推荐）",
                        "系统听写 + AI 纠错（兼容自定义模型）",
                        "纯本地离线（系统听写 + 本地规则 · 免 Key）"
                };
                android.app.AlertDialog dlg = Ui.dialog(a)
                        .setTitle("语音录入模式")
                        .setSingleChoiceItems(descItems, cur, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int which) {
                                d.dismiss();
                                VoiceQsoSettings.setVoiceMode(a, which);
                                modeVal.setText(shortLabels[which]);
                            }
                        })
                        .setNegativeButton("取消", null)
                        .create();
                dlg.show();
            }
        }));
        vCard.addView(divider());

        // 2. API Key（密码遮罩，大小写敏感，绝不自动大写）
        final EditText keyInput = new EditText(a);
        keyInput.setHint("粘贴 sk-... API Key");
        keyInput.setHintTextColor(p.sub);
        keyInput.setTextColor(p.text);
        keyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        keyInput.setMaxLines(1);
        keyInput.setGravity(Gravity.CENTER_VERTICAL);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyInput.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        keyInput.setText(VoiceQsoSettings.apiKey(a));
        styleInlineInput(keyInput);

        final TextView eyeBtn = text("显示", 12f, p.accent);
        eyeBtn.setGravity(Gravity.CENTER);
        eyeBtn.setBackground(fieldDrawable(false));
        eyeBtn.setTag(Boolean.valueOf(false));
        Motion.pressFeedback(eyeBtn, 0.94f);
        eyeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean shown = (Boolean) eyeBtn.getTag();
                if (!shown) {
                    keyInput.setTransformationMethod(null);
                    eyeBtn.setText("隐藏");
                    eyeBtn.setTag(Boolean.valueOf(true));
                } else {
                    keyInput.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
                    eyeBtn.setText("显示");
                    eyeBtn.setTag(Boolean.valueOf(false));
                }
                keyInput.setSelection(keyInput.getText().length());
            }
        });

        final TextView keySummary = text("", 11.5f, p.sub);
        keyInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b, int c) { }
            public void onTextChanged(CharSequence s, int a1, int b, int c) { }
            public void afterTextChanged(Editable s) {
                VoiceQsoSettings.setApiKey(a, s.toString().trim());
                refreshVoiceKeySummary(keySummary);
            }
        });
        refreshVoiceKeySummary(keySummary);

        LinearLayout keyRow = new LinearLayout(a);
        keyRow.setOrientation(HORIZONTAL);
        keyRow.setGravity(Gravity.CENTER_VERTICAL);
        keyRow.setPadding(dp(18), dp(8), dp(14), dp(8));
        keyRow.setMinimumHeight(dp(52));
        keyRow.addView(text("API Key", 14.5f, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(dp(126), dp(38));
        kLp.rightMargin = dp(6);
        keyRow.addView(keyInput, kLp);
        keyRow.addView(eyeBtn, new LinearLayout.LayoutParams(dp(44), dp(32)));
        vCard.addView(keyRow);
        vCard.addView(divider());

        // 3. 接口地址 Base URL
        final EditText baseInput = plainSettingInput("https://api.deepseek.com", VoiceQsoSettings.baseUrl(a), 11.5f);
        baseInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b, int c) { }
            public void onTextChanged(CharSequence s, int a1, int b, int c) { }
            public void afterTextChanged(Editable s) {
                VoiceQsoSettings.setBaseUrl(a, s.toString().trim());
            }
        });
        vCard.addView(plainInputRow("接口地址", baseInput, dp(202)));
        vCard.addView(divider());

        // 4. 纠错模型 Model
        final EditText modelInput = plainSettingInput("deepseek-flash", VoiceQsoSettings.model(a), 13f);
        modelInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b, int c) { }
            public void onTextChanged(CharSequence s, int a1, int b, int c) { }
            public void afterTextChanged(Editable s) {
                VoiceQsoSettings.setModel(a, s.toString().trim());
            }
        });
        vCard.addView(plainInputRow("纠错模型", modelInput, dp(168)));
        vCard.addView(divider());

        // 5. 测试连接 + 恢复默认
        final TextView testStatus = text("点右侧验证 Key 与接口是否可用", 12f, p.sub);
        testStatus.setMaxLines(2);
        LinearLayout testRow = new LinearLayout(a);
        testRow.setOrientation(HORIZONTAL);
        testRow.setGravity(Gravity.CENTER_VERTICAL);
        testRow.setPadding(dp(18), dp(10), dp(14), dp(10));
        testRow.setMinimumHeight(dp(56));
        testRow.addView(testStatus, new LinearLayout.LayoutParams(0, -2, 1f));

        final TextView resetBtn = smallVoiceBtn("默认", false);
        resetBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                baseInput.setText(VoiceQsoSettings.DEFAULT_BASE_URL);
                baseInput.setSelection(baseInput.getText().length());
                modelInput.setText(VoiceQsoSettings.DEFAULT_MODEL);
                modelInput.setSelection(modelInput.getText().length());
                VoiceQsoSettings.setBaseUrl(a, VoiceQsoSettings.DEFAULT_BASE_URL);
                VoiceQsoSettings.setModel(a, VoiceQsoSettings.DEFAULT_MODEL);
                testStatus.setText("已恢复 DeepSeek 默认接口与模型");
                testStatus.setTextColor(p.sub);
                Toast.makeText(a, "已恢复 DeepSeek 默认配置", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(dp(48), dp(32));
        rbLp.leftMargin = dp(8);
        testRow.addView(resetBtn, rbLp);

        final TextView testBtn = smallVoiceBtn("测试连接", true);
        testBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String k = keyInput.getText() != null ? keyInput.getText().toString().trim() : "";
                final String u = baseInput.getText() != null ? baseInput.getText().toString().trim() : "";
                final String m = modelInput.getText() != null ? modelInput.getText().toString().trim() : "";
                if (k.length() == 0) {
                    testStatus.setText("请先粘贴你的 API Key 再测试连接");
                    testStatus.setTextColor(p.warn);
                    return;
                }
                VoiceQsoSettings.setApiKey(a, k);
                VoiceQsoSettings.setBaseUrl(a, u);
                VoiceQsoSettings.setModel(a, m);
                testBtn.setEnabled(false);
                testBtn.setAlpha(0.6f);
                testBtn.setText("测试中");
                testStatus.setText("正在请求接口验证 Key，请稍候…");
                testStatus.setTextColor(p.accent);
                new Thread(new Runnable() {
                    public void run() {
                        String okMsg = null;
                        String errMsg = null;
                        try {
                            okMsg = AiVoiceEngine.testConnection(
                                    new AiVoiceEngine.DefaultHttpTransport(), u, k, m);
                        } catch (Exception e) {
                            errMsg = e.getMessage() != null ? e.getMessage() : "连接失败";
                        }
                        final String fOk = okMsg;
                        final String fErr = errMsg;
                        a.runOnUiThread(new Runnable() {
                            public void run() {
                                if (!uiAlive()) return;
                                testBtn.setEnabled(true);
                                testBtn.setAlpha(1f);
                                testBtn.setText("测试连接");
                                if (fOk != null) {
                                    testStatus.setText(fOk);
                                    testStatus.setTextColor(p.ok);
                                    Toast.makeText(a, "语音 AI 接口连接成功", Toast.LENGTH_SHORT).show();
                                } else {
                                    String shortErr = fErr != null && fErr.length() > 64
                                            ? fErr.substring(0, 64) + "…" : fErr;
                                    testStatus.setText(shortErr);
                                    testStatus.setTextColor(p.danger);
                                    Toast.makeText(a, fErr, Toast.LENGTH_LONG).show();
                                }
                                refreshVoiceKeySummary(keySummary);
                            }
                        });
                    }
                }).start();
            }
        });
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(dp(82), dp(32));
        tbLp.leftMargin = dp(6);
        testRow.addView(testBtn, tbLp);
        vCard.addView(testRow);
        vCard.addView(divider());

        // 6. 三个功能开关
        vCard.addView(toggleRow("音量键 PTT（按住说话）", VoiceQsoSettings.volumePttEnabled(a),
                new OnBoolToggle() {
                    public void onToggle(boolean on) { VoiceQsoSettings.setVolumePttEnabled(a, on); }
                }));
        vCard.addView(divider());
        vCard.addView(toggleRow("点按录音静音自动结束", VoiceQsoSettings.autoStopOnSilence(a),
                new OnBoolToggle() {
                    public void onToggle(boolean on) { VoiceQsoSettings.setAutoStopOnSilence(a, on); }
                }));
        vCard.addView(divider());
        vCard.addView(toggleRow("识别后自动保存 QSO", VoiceQsoSettings.autoSaveQso(a),
                new OnBoolToggle() {
                    public void onToggle(boolean on) { VoiceQsoSettings.setAutoSaveQso(a, on); }
                }));
        vCard.addView(divider());
        vCard.addView(buildThinkingEffortRow());
        vCard.addView(divider());
        vCard.addView(row("AI 纠错提示词", text("查看全文 ›", 13.5f, p.sub), new View.OnClickListener() {
            public void onClick(View v) { showVoicePromptDialog(); }
        }));
        vCard.addView(divider());
        voiceHistoryCountVal = text("", 13.5f, p.sub);
        refreshVoiceHistoryRowCount();
        vCard.addView(row("语音识别记录", voiceHistoryCountVal, new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    a.startActivity(new android.content.Intent(a, VoiceHistoryActivity.class));
                } catch (Exception e) {
                    android.widget.Toast.makeText(a, "暂时无法打开语音识别记录", android.widget.Toast.LENGTH_SHORT).show();
                }
            }
        }));

        // Key 脱敏摘要小字（不显示完整 Key）
        keySummary.setPadding(dp(6), dp(10), dp(6), 0);
        addView(keySummary);

        TextView vHint = text("使用说明：在「通联」页点录入卡右上角「语音」胶囊即可说话，说完停顿约 1.1 秒自动识别，或点「完成」立即结束；开启音量键 PTT 后，在通联页按住手机音量键说话、松手即识别（此时音量键用作对讲键，临时调音量可在此关闭开关）。\n\n"
                + "AI 原声直传使用 DeepSeek 官方接口（同一 Key 同时支持 ASR 语音识别与 V4.1 Flash 纠错）；切换接口地址为其它 OpenAI 兼容服务（如 Kimi）时，会自动改用系统听写拿文字再交该模型纠错。未填 Key 时自动回退系统听写 + 本地谐音规则。\n\n"
                + "提示词与安全：给 AI 的本方呼号每次实时读取面板「本方呼号」（空则取「我的默认呼号」），自动剔除双方互报中的本方呼号。API Key 仅保存在本机私有配置，不随 ZIP 备份或 ADIF 导出；录音仅在内存中处理、不落盘；语音识别记录只保存本机文字与解析结果（开启思考时一并保存思维链文字），可随时在上方「语音识别记录」查看或清空。开启低档/高档思考仅作用于第二步 AI 纠错，不改变原声听写环节。",
                13, p.sub);
        vHint.setPadding(dp(6), dp(10), dp(6), 0);
        vHint.setLineSpacing(dp(3), 1f);
        addView(vHint);
    }

    private TextView voiceHistoryCountVal;

    private View buildThinkingEffortRow() {
        final TextView val = text(VoiceQsoSettings.THINKING_EFFORT_SHORT[VoiceQsoSettings.thinkingEffortIndex(a)] + " ›", 13.5f, p.sub);
        return row("AI 思考强度", val, new View.OnClickListener() {
            public void onClick(View v) {
                showThinkingEffortDialog(val);
            }
        });
    }

    /** 弹出 AI 思考强度三档选择（默认选中当前档位；选择后立即持久化并刷新行显示）。 */
    void showThinkingEffortDialog(final TextView valueView) {
        final int cur = VoiceQsoSettings.thinkingEffortIndex(a);
        String[] items = new String[3];
        for (int i = 0; i < 3; i++) {
            items[i] = VoiceQsoSettings.THINKING_EFFORT_LABELS[i] + "\n" + VoiceQsoSettings.THINKING_EFFORT_HINTS[i];
        }
        android.app.AlertDialog dlg = Ui.dialog(a)
                .setTitle("AI 思考强度（仅影响 AI 纠错环节）")
                .setSingleChoiceItems(items, cur, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        String eff = VoiceQsoSettings.THINKING_EFFORT_KEYS[which];
                        VoiceQsoSettings.setThinkingEffort(a, eff);
                        if (valueView != null) {
                            valueView.setText(VoiceQsoSettings.THINKING_EFFORT_SHORT[which] + " ›");
                        }
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        dlg.show();
    }

    void showThinkingEffortDialog() {
        showThinkingEffortDialog(null);
    }

    void refreshVoiceHistoryRowCount() {
        if (voiceHistoryCountVal != null) {
            int n = VoiceHistoryStore.count(a);
            voiceHistoryCountVal.setText(n + " 条 ›");
        }
    }

    /** 生成当前设置下预览用的完整 System Prompt（随「语音本方呼号/默认呼号」与默认波段频率实时变化）。 */
    String buildVoicePromptForPreview() {
        VoiceQsoParser.Hints h = new VoiceQsoParser.Hints();
        h.ownCallsign = Defaults.stationCallsign(a);
        String band = Defaults.band(a);
        h.defaultBand = (band != null && band.trim().length() > 0) ? band.trim() : "20m";
        String freq = Defaults.freq(a);
        h.defaultFreq = (freq != null && freq.trim().length() > 0) ? freq.trim() : BandPlan.referenceFreqForBand(h.defaultBand);
        String mode = Defaults.mode(a);
        h.defaultMode = (mode != null && mode.trim().length() > 0) ? mode.trim() : "SSB";
        h.defaultRstSent = "59";
        h.defaultRstRcvd = "59";
        return AiVoiceEngine.buildSystemPrompt(h);
    }

    void showVoicePromptDialog() {
        android.widget.LinearLayout wrap = new android.widget.LinearLayout(a);
        wrap.setOrientation(android.widget.LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(6), dp(20), 0);

        TextView tip = text("提示词每次请求都会实时生成：自动替换上方「本方呼号」为通联表单实时值（含你的语音本方呼号），并代入当前波段、频率、模式与 RST。下方文字支持长按选择复制。", 12, p.sub);
        tip.setLineSpacing(dp(3), 1f);
        wrap.addView(tip);

        final TextView promptTv = text(buildVoicePromptForPreview(), 12.5f, p.text);
        promptTv.setTextIsSelectable(true);
        promptTv.setLineSpacing(dp(4), 1f);
        promptTv.setPadding(0, dp(12), 0, dp(12));

        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(promptTv);
        android.widget.LinearLayout.LayoutParams svp = new android.widget.LinearLayout.LayoutParams(-1, dp(300));
        svp.topMargin = dp(6);
        wrap.addView(sv, svp);

        TextView refreshBtn = Ui.tonalButton(a, p, "重新读取最新本方呼号并刷新预览");
        refreshBtn.setGravity(android.view.Gravity.CENTER);
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                promptTv.setText(buildVoicePromptForPreview());
            }
        });
        android.widget.LinearLayout.LayoutParams rlp = new android.widget.LinearLayout.LayoutParams(-1, dp(38));
        rlp.topMargin = dp(4);
        rlp.bottomMargin = dp(8);
        wrap.addView(refreshBtn, rlp);

        android.app.AlertDialog d = Ui.dialog(a)
                .setTitle("AI 纠错 System Prompt（实时预览）")
                .setView(wrap)
                .setPositiveButton("复制完整提示词", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int w) {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("AI纠错提示词", promptTv.getText().toString()));
                        }
                        android.widget.Toast.makeText(a, "已复制完整 System Prompt", android.widget.Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void refreshVoiceKeySummary(TextView tv) {
        String summary = VoiceQsoSettings.maskedKeySummary(a);
        if (VoiceQsoSettings.apiKey(a).length() > 0) {
            tv.setText("Key 状态：" + summary + "（仅存本机，不随备份导出）");
        } else {
            tv.setText("Key 状态：未填写 · 当前语音将走系统听写 + 本地规则兜底");
        }
    }

    private EditText plainSettingInput(String hint, String initial, float sizeSp) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(initial == null ? "" : initial);
        e.setHintTextColor(p.sub);
        e.setTextColor(p.text);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        e.setMaxLines(1);
        e.setGravity(Gravity.CENTER_VERTICAL);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        styleInlineInput(e);
        return e;
    }

    private LinearLayout plainInputRow(String label, EditText input, int widthPx) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(8), dp(14), dp(8));
        r.setMinimumHeight(dp(52));
        r.addView(text(label, 14.5f, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(input, new LinearLayout.LayoutParams(widthPx, dp(38)));
        return r;
    }

    private TextView smallVoiceBtn(String label, boolean primary) {
        TextView t = text(label, 12f, primary ? 0xFFFFFFFF : p.accent);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(primary ? p.accent : p.accentSoft);
        t.setBackground(g);
        Motion.pressFeedback(t, 0.94f);
        return t;
    }

    private LinearLayout toggleRow(String label, boolean initial, final OnBoolToggle cb) {
        return toggleRow(label, initial, cb, null);
    }

    private LinearLayout toggleRow(String label, boolean initial, final OnBoolToggle cb, View info) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(12), dp(14), dp(12));
        r.setMinimumHeight(dp(52));
        r.addView(text(label, 14.5f, p.text), new LinearLayout.LayoutParams(0, -2, 1f));
        if (info != null) {
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(28), dp(28));
            ip.leftMargin = dp(6);
            ip.rightMargin = dp(4);
            r.addView(info, ip);
        }
        r.addView(makeToggleSwitch(initial, cb), new LinearLayout.LayoutParams(dp(50), dp(30)));
        return r;
    }

    private TextView startupInfoIcon() {
        TextView v = new TextView(a);
        v.setText("!");
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        v.setTextColor(p.accent);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(p.accentSoft);
        bg.setStroke(Math.max(1, dp(1.2f)), p.accent);
        v.setBackground(bg);
        v.setContentDescription("启动与输入说明");
        v.setClickable(true);
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showStartupInputHelp();
            }
        });
        Motion.pressFeedback(v, 0.9f);
        return v;
    }

    private void showStartupInputHelp() {
        Ui.dialog(a)
                .setTitle("启动与输入说明")
                .setMessage("「主页一言签名」默认开启：每次应用启动向公益接口一言（v1.hitokoto.cn）获取一次公开短句（诗词/哲学/文学，≤20 字）显示在主页副标题，不发送任何个人信息；同次运行切页、横滑、点按均不重复联网。点按副标题换本地寄语，长按查看出处与原文链接。关闭开关后恢复默认副标题且不再发起该请求。\n\n内嵌呼号键盘在呼号框聚焦时自动弹出（含 A–Z / 0–9 / 斜杠与一键 /P），不会蹦中文联想；键盘顶部可随时一键切回系统输入法，或在此统一关闭。")
                .setPositiveButton("知道了", null)
                .show();
    }

    private View makeToggleSwitch(boolean initial, final OnBoolToggle cb) {
        final FrameLayout track = new FrameLayout(a);
        final boolean[] onHolder = new boolean[]{initial};
        final GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(15));
        trackBg.setColor(initial ? p.accent : (p.dark ? 0xFF3A4152 : 0xFFD5DCE8));
        track.setBackground(trackBg);

        final View thumb = new View(a);
        GradientDrawable tg = new GradientDrawable();
        tg.setShape(GradientDrawable.OVAL);
        tg.setColor(0xFFFFFFFF);
        thumb.setBackground(tg);
        thumb.setElevation(dp(1.5f));
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER_VERTICAL);
        tlp.leftMargin = dp(3);
        track.addView(thumb, tlp);
        thumb.setTranslationX(initial ? dp(20) : 0f);

        final int offColor = p.dark ? 0xFF3A4152 : 0xFFD5DCE8;
        track.setTag(Integer.valueOf(initial ? p.accent : offColor));
        track.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onHolder[0] = !onHolder[0];
                final boolean nowOn = onHolder[0];
                cb.onToggle(nowOn);
                thumb.animate().translationX(nowOn ? dp(20) : 0f).setDuration(200)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f)).start();
                final int fc = track.getTag() instanceof Integer ? (Integer) track.getTag() : offColor;
                final int toColor = nowOn ? p.accent : offColor;
                track.setTag(Integer.valueOf(toColor));
                android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(180);
                va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                        float f = (Float) animation.getAnimatedValue();
                        int c = (Integer) new android.animation.ArgbEvaluator().evaluate(f, fc, toColor);
                        trackBg.setColor(c);
                    }
                });
                va.start();
            }
        });
        return track;
    }

    private interface OnTextSave {
        void save(String value);
    }

    private void updateOwnVoiceTip(TextView tip) {
        if (tip == null) return;
        String own = Defaults.stationCallsign(a);
        if (own != null && own.trim().length() > 0) {
            tip.setText("当前本方呼号锚点：" + own.trim().toUpperCase() + "（已用于 AI 提示词与本方/近形呼号剔除）");
            tip.setTextColor(p.sub);
        } else {
            tip.setText("未设置本方呼号！上方填入你的本台呼号后，报自己呼号才不会被误填为对方");
            tip.setTextColor(p.warn);
        }
    }

    private View editRow(String label, String hint, String initial, final OnTextSave saver) {
        return editRow(label, hint, initial, saver, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
    }

    private View editRow(String label, String hint, String initial, final OnTextSave saver, int inputType) {
        EditText input = new EditText(a);
        input.setHint(hint);
        input.setText(initial);
        input.setHintTextColor(p.sub);
        input.setTextColor(p.text);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        input.setSingleLine(true);
        input.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        styleInlineInput(input);
        input.setInputType(inputType);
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

    /** 设置页顶部「2.4 新特性」玻璃横幅入口：随时重温大版本欢迎页。 */
    private View buildWelcomeBanner() {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(GlassDrawable.soft(a, p, 24));
        Ui.roundClip(card, dp(24), 0f);
        card.setPadding(dp(16), dp(14), dp(14), dp(14));
        card.setClickable(true);

        TextView badge = text("2.4", 15f, 0xFFFFFFFF);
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

        TextView t = text("探索 2.4 新特性", 15.5f, p.text);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        col.addView(t);
        TextView s = text("语音修复、软件更新与界面焕新", 12f, p.sub);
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
