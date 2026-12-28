package com.laowangbenzun.qslcard;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 语音识别记录列表页：查看 ASR 原文、AI 输出、清洗后结果与失败原因，支持一键回填表单。 */
public class VoiceHistoryActivity extends BasePage {
    private Palette p;
    private LinearLayout listBox;
    private TextView countTitle;
    private final Set<Long> expandedIds = new HashSet<Long>();
    private final SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        Ui.applySystemBars(this, p);

        android.widget.FrameLayout rootFrame = new android.widget.FrameLayout(this);
        AuroraBackdrop aurora = new AuroraBackdrop(this, p);
        rootFrame.addView(aurora, new android.widget.FrameLayout.LayoutParams(-1, -1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(10), dp(16), dp(8));
        header.addView(Ui.backButton(this, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        }), new LinearLayout.LayoutParams(dp(44), dp(44)));

        countTitle = text("语音识别记录", 20, p.text);
        countTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        header.addView(countTitle, tlp);

        TextView clearBtn = Ui.tonalButton(this, p, "清空");
        clearBtn.setTextColor(p.danger);
        clearBtn.setBackground(GlassDrawable.tonal(this, 0x18E5484D, dp(20)).asGlass());
        clearBtn.setPadding(dp(16), 0, dp(16), 0);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { confirmClear(); }
        });
        header.addView(clearBtn, new LinearLayout.LayoutParams(-2, dp(36)));
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(36));
        sv.addView(content, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView tip = text("仅保存本机识别文字与解析结果（不保存原始音频，最多 100 条）。点卡片展开可对比「原声听写 → AI 原始输出 → 清洗后结果」，并支持一键回填或复制诊断。",
                12.5f, p.sub);
        tip.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(-1, -2);
        tipLp.setMargins(dp(4), dp(2), dp(4), dp(10));
        content.addView(tip, tipLp);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(listBox, new LinearLayout.LayoutParams(-1, -2));

        setContentView(rootFrame);
        renderList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (listBox != null) renderList();
    }

    private void renderList() {
        List<VoiceHistoryStore.Item> items = VoiceHistoryStore.list(this);
        listBox.removeAllViews();
        countTitle.setText(items.size() > 0 ? "语音识别记录（" + items.size() + "）" : "语音识别记录");
        if (items.size() == 0) {
            LinearLayout empty = Ui.glassCard(this, p, 22, true);
            empty.setPadding(dp(18), dp(28), dp(18), dp(28));
            TextView et = text("还没有语音识别记录\n\n去「通联」页点右上角「语音」说一段话，或按住音量键说一段话试试。", 13.5f, p.sub);
            et.setGravity(Gravity.CENTER);
            et.setLineSpacing(dp(4), 1f);
            empty.addView(et, new LinearLayout.LayoutParams(-1, -2));
            listBox.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            LinearLayout card = buildItemCard(items.get(i), i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) lp.topMargin = dp(11);
            listBox.addView(card, lp);
        }
    }

    private LinearLayout buildItemCard(final VoiceHistoryStore.Item it, final int index) {
        final long key = it.timeMs;
        final boolean expanded = expandedIds.contains(key);
        LinearLayout card = Ui.glassCard(this, p, 22, true);
        card.setPadding(dp(15), dp(13), dp(15), dp(13));

        // 第一行：时间 + 状态徽章 + 耗时
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        String timeStr = it.timeMs > 0 ? fmt.format(new Date(it.timeMs)) : "--";
        TextView timeTv = text(timeStr, 12.5f, p.sub);
        row1.addView(timeTv, new LinearLayout.LayoutParams(0, -2, 1f));

        String badgeText = badgeLabel(it);
        TextView badge = text(badgeText, 11, badgeColor(it));
        badge.setGravity(Gravity.CENTER);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setCornerRadius(dp(11));
        bbg.setColor(badgeBgColor(it));
        badge.setBackground(bbg);
        badge.setPadding(dp(9), dp(3), dp(9), dp(3));
        row1.addView(badge);

        if (it.costMs > 0) {
            TextView cost = text("  " + String.format(Locale.US, "%.1fs", it.costMs / 1000.0), 11.5f, p.sub);
            row1.addView(cost);
        }
        card.addView(row1);

        // 第二行：模式 + 呼号摘要
        String modeLine = ((it.entryMode != null && it.entryMode.length() > 0) ? it.entryMode + " · " : "")
                + (it.channel != null && it.channel.length() > 0 ? it.channel : "语音识别");
        if (it.reasoningEffort != null && !VoiceQsoSettings.THINKING_NONE.equals(it.reasoningEffort)) {
                modeLine = modeLine + " · 思考:" + it.reasoningEffort;
            }
        TextView mTv = text(modeLine, 12, p.sub);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(6);
        card.addView(mTv, mlp);

        VoiceQsoResult r = it.resultJson.length() > 0 ? VoiceQsoResult.fromJson(it.resultJson) : null;
        String headline = headlineFor(it, r);
        TextView hTv = text(headline, 15f, headlineColor(it, r));
        hTv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        hTv.setMaxLines(2);
        hTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(4);
        card.addView(hTv, hlp);

        String asrPreview = it.asrText != null && it.asrText.trim().length() > 0 ? it.asrText.trim() : "（未获取到听写文字）";
        TextView asrTv = text("听写：" + asrPreview, 12, p.text);
        asrTv.setMaxLines(expanded ? 30 : 2);
        asrTv.setEllipsize(TextUtils.TruncateAt.END);
        asrTv.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(6);
        card.addView(asrTv, alp);

        if (it.errorMsg != null && it.errorMsg.length() > 0) {
            TextView err = text("原因：" + it.errorMsg, 12, p.danger);
            err.setMaxLines(expanded ? 10 : 2);
            err.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
            elp.topMargin = dp(4);
            card.addView(err, elp);
        } else if (it.note != null && it.note.length() > 0) {
            TextView nt = text(it.note, 12, p.accent);
            nt.setMaxLines(expanded ? 10 : 2);
            nt.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
            nlp.topMargin = dp(4);
            card.addView(nt, nlp);
        }

        final long cardKey = it.timeMs;
        TextView toggle = text(expanded ? "收起详情 ▴" : "展开完整对比与操作 ▾", 12, p.accent);
        toggle.setPadding(0, dp(8), 0, dp(2));
        toggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (expandedIds.contains(cardKey)) expandedIds.remove(cardKey);
                else expandedIds.add(cardKey);
                renderList();
            }
        });
        card.addView(toggle);

        if (expanded) {
            View div = new View(this);
            div.setBackgroundColor(p.divider);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.7f)));
            dlp.topMargin = dp(6);
            card.addView(div, dlp);

            boolean hasThink = it.reasoningContent != null && it.reasoningContent.trim().length() > 0;
            boolean hasLlm = it.llmRaw != null && it.llmRaw.length() > 0;
            addSection(card, "① 原声听写 / 系统识别原文", it.asrText.length() > 0 ? it.asrText : "（无）", false);
            int secIdx = 2;
            String[] circle = {"①", "②", "③", "④", "⑤", "⑥"};
            if (hasThink) {
                String effTag = VoiceQsoSettings.THINKING_LOW.equals(it.reasoningEffort) ? "低档 low"
                        : (VoiceQsoSettings.THINKING_HIGH.equals(it.reasoningEffort) ? "高档 high" : "");
                addSection(card, circle[secIdx - 1] + " AI 思考过程" + (effTag.length() > 0 ? "（" + effTag + "）" : ""), it.reasoningContent, false);
                secIdx++;
            }
            if (hasLlm) {
                addSection(card, circle[secIdx - 1] + " AI 纠错原始输出（未清洗前）", it.llmRaw, true);
                secIdx++;
            }
            String finalDesc = buildFinalDetail(r, it);
            addSection(card, circle[secIdx - 1] + " 本地校验清洗后最终结果", finalDesc, false);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
            blp.topMargin = dp(10);

            if (r != null && r.hasNonCommandFields()) {
                TextView fillBtn = Ui.primaryButton(this, p, "一键填入通联表单");
                fillBtn.setGravity(Gravity.CENTER);
                fillBtn.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { fillBackToForm(it); }
                });
                LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(-1, dp(42));
                fillBtn.setLayoutParams(fLp);
                btns.addView(fillBtn);
                TextView fillSub = text("填入后仅回填参数供你核对，不会自动保存 QSO，也不会重复记入识别历史", 11, p.sub);
                fillSub.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams fsLp = new LinearLayout.LayoutParams(-1, -2);
                fsLp.topMargin = dp(4);
                btns.addView(fillSub, fsLp);
            }

            LinearLayout rowBtns = new LinearLayout(this);
            rowBtns.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rbp = new LinearLayout.LayoutParams(-1, dp(38));
            rbp.topMargin = dp(8);

            TextView copyBtn = Ui.tonalButton(this, p, "复制诊断记录");
            copyBtn.setGravity(Gravity.CENTER);
            copyBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { copyText("语音识别诊断记录", it.buildDiagnosticText()); }
            });
            LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(0, -1, 1f);
            cbLp.rightMargin = dp(8);
            rowBtns.addView(copyBtn, cbLp);

            if (it.systemPrompt != null && it.systemPrompt.length() > 0) {
                TextView promptBtn = Ui.tonalButton(this, p, "当次提示词");
                promptBtn.setGravity(Gravity.CENTER);
                promptBtn.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { showPromptDialog(it.systemPrompt); }
                });
                LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(0, -1, 1f);
                rowBtns.addView(promptBtn, pbLp);
            }
            btns.addView(rowBtns, rbp);
            card.addView(btns, blp);
        }

        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (expandedIds.contains(key)) expandedIds.remove(key);
                else expandedIds.add(key);
                renderList();
            }
        });
        return card;
    }

    private String headlineFor(VoiceHistoryStore.Item it, VoiceQsoResult r) {
        if ("ERROR".equals(it.status)) return it.errorMsg != null && it.errorMsg.length() > 0 ? it.errorMsg : "识别未完成";
        if ("CLEAR".equals(it.status)) return "语音口令：清空表单草稿";
        if (it.resultSummary != null && it.resultSummary.length() > 0) return it.resultSummary;
        if (r != null && r.call.length() > 0) return r.call;
        return "未提取到可靠字段";
    }

    private int headlineColor(VoiceHistoryStore.Item it, VoiceQsoResult r) {
        if ("ERROR".equals(it.status)) return p.danger;
        if (r != null && r.call.length() > 0) return p.text;
        return p.warn;
    }

    private String badgeLabel(VoiceHistoryStore.Item it) {
        if ("ERROR".equals(it.status)) return "失败";
        if ("CLEAR".equals(it.status)) return "清空口令";
        if ("SAVE".equals(it.status)) return "记录口令";
        return "AI_OK".equals(it.status) ? "AI 解析" : "本地规则";
    }

    private int badgeColor(VoiceHistoryStore.Item it) {
        if ("ERROR".equals(it.status)) return p.danger;
        return "AI_OK".equals(it.status) ? p.accent : p.ok;
    }

    private int badgeBgColor(VoiceHistoryStore.Item it) {
        if ("ERROR".equals(it.status)) return p.dark ? 0x33E5484D : 0x1AE5484D;
        return p.dark ? 0x333E8CFF : 0x1A3E8CFF;
    }

    private void addSection(LinearLayout parent, String label, String body, boolean mono) {
        TextView l = text(label, 12, p.sub);
        l.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, -2);
        llp.topMargin = dp(10);
        parent.addView(l, llp);

        TextView t = text(body != null ? body : "", 12.5f, p.text);
        if (mono) t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setLineSpacing(dp(3), 1f);
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(p.dark ? 0x33101828 : 0x4DFFFFFF);
        t.setBackground(bg);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(4);
        parent.addView(t, tlp);
    }

    private String buildFinalDetail(VoiceQsoResult r, VoiceHistoryStore.Item it) {
        if (r == null) return it.resultSummary.length() > 0 ? it.resultSummary : "（未产生结构化结果）";
        StringBuilder sb = new StringBuilder();
        sb.append("呼号：").append(r.call.length() > 0 ? r.call : "（空）");
        sb.append("    来源：").append(r.source).append("\n");
        sb.append("波段/频率：").append(r.band.length() > 0 ? r.band : "-").append(" / ")
                .append(r.freq.length() > 0 ? r.freq : "-").append("\n");
        sb.append("模式：").append(r.mode.length() > 0 ? r.mode : "-")
                .append("    RST：").append(r.rstSent.length() > 0 ? r.rstSent : "-").append("/")
                .append(r.rstRcvd.length() > 0 ? r.rstRcvd : "-").append("\n");
        sb.append("网格：").append(r.grid.length() > 0 ? r.grid : "-")
                .append("    QTH：").append(r.qth.length() > 0 ? r.qth : "-").append("\n");
        sb.append("备注：").append(r.comment.length() > 0 ? r.comment : "-");
        if (r.altCalls.size() > 0) sb.append("\n备选呼号：").append(r.altCalls.toString());
        if (r.note != null && r.note.length() > 0) sb.append("\n说明：").append(r.note);
        return sb.toString();
    }

    private void fillBackToForm(VoiceHistoryStore.Item it) {
        if (it == null || it.resultJson.length() == 0) return;
        try {
            Intent fill = new Intent(this, MainActivity.class);
            fill.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            fill.putExtra("from_voice_history", true);
            fill.putExtra("voice_result_json", it.resultJson);
            startActivity(fill);
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "回填失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showPromptDialog(String promptText) {
        TextView tv = text(promptText, 12.5f, p.text);
        tv.setTextIsSelectable(true);
        tv.setLineSpacing(dp(3), 1f);
        tv.setPadding(dp(16), dp(12), dp(16), dp(12));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        final AlertDialog d = Ui.dialog(this)
                .setTitle("当次实际发送的 System Prompt")
                .setView(sv)
                .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int w) {}
                })
                .setNegativeButton("关闭", null)
                .create();
        d.show();
        Ui.styleDialog(d, p);
        // 覆盖 positive 默认关闭行为之外也可接受（关闭后仍可重开）
        android.view.View posBtn = d.getButton(AlertDialog.BUTTON_POSITIVE);
        if (posBtn != null) {
            posBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { copyText("System Prompt", promptText); }
            });
        }
    }

    private void copyText(String label, String textToCopy) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, textToCopy));
            Toast.makeText(this, "已复制到剪贴板，可直接发送给开发者排查", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClear() {
        if (VoiceHistoryStore.count(this) == 0) {
            Toast.makeText(this, "当前没有语音识别记录", Toast.LENGTH_SHORT).show();
            return;
        }
        final AlertDialog d = Ui.dialog(this)
                .setTitle("清空语音识别记录")
                .setMessage("确定清空本机保存的全部语音识别文字记录吗？此操作不影响已保存的通联数据。")
                .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int w) {
                        VoiceHistoryStore.clear(VoiceHistoryActivity.this);
                        expandedIds.clear();
                        renderList();
                        Toast.makeText(VoiceHistoryActivity.this, "语音识别记录已清空", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        d.show();
        Ui.styleDialog(d, p);
    }

    private TextView text(String s, float size, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        v.setTextColor(color);
        return v;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
