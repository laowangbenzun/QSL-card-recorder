package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.DatePicker;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class EditCardActivity extends Activity {

    public static final String EXTRA_ID = "id";
    public static final String EXTRA_TYPE = "type";
    public static final String[] CATEGORIES = {"OUR QSL", "YOUR QSL", "SWL REPORT", "EYEBALL QSO"};

    private static final String[] CONTACT_TYPES = {"电话", "微信", "QQ", "邮箱", "其他"};
    private static final int REQ_FRONT = 11;
    private static final int REQ_BACK = 12;
    private static final int REQ_CAM_FRONT = 21;
    private static final int REQ_CAM_BACK = 22;

    private Palette p;
    private QslDb db;
    private ThumbLoader thumbs;

    private long cardId;
    private QslCard card = new QslCard();
    private boolean editing;

    private EditText etCallsign, etBand, etFreq, etNotes;
    private TextView etContactType;
    private EditText etContact;
    private TextView etDate, etMode, etCategory;
    private View photoCard;
    private LinearLayout statusRow;
    private TextView statusValue;
    private int statusState;
    private String origFrontPath;
    private String origBackPath;
    private final java.util.List<String> sessionImports = java.util.Collections.synchronizedList(new java.util.ArrayList<String>());
    private volatile boolean destroyed;
    private Slot front, back;
    private TextView tabIn, tabOut;
    private Uri pendingCameraUri;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Palette(this);
        db = QslDb.get(this);
        thumbs = new ThumbLoader(this);

        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (p.dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }

        cardId = getIntent().getLongExtra(EXTRA_ID, 0);
        if (cardId > 0) {
            QslCard c = db.get(cardId);
            if (c != null) {
                card = c;
                editing = true;
                origFrontPath = c.frontPath;
                origBackPath = c.backPath;
            } else {
                cardId = 0;
            }
        }
        if (!editing) {
            card.type = getIntent().getIntExtra(EXTRA_TYPE, 0);
            if (card.type == 1) card.sent = true;
            card.band = Defaults.band(this);
            card.mode = Defaults.mode(this);
            card.freq = Defaults.freq(this);
        }

        buildUi();
        if (editing) fill();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(6), dp(16), dp(6));

        TextView backBtn = text("\u2039", 32, p.text);
        backBtn.setPadding(dp(10), 0, dp(10), 0);
        backBtn.setClickable(true);
        backBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(backBtn);

        TextView title = text(editing ? "编辑卡片" : "新卡片", 18, p.text);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(6);
        header.addView(title, tlp);

        TextView saveBtn = text("保存", 16, Palette.ACCENT);
        saveBtn.setTypeface(null, Typeface.BOLD);
        saveBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
        saveBtn.setClickable(true);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                save();
            }
        });
        header.addView(saveBtn);
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(4), dp(16), dp(32));
        sv.addView(form, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout photos = new LinearLayout(this);
        photoCard = photos;
        photos.setOrientation(LinearLayout.HORIZONTAL);
        front = newSlot(REQ_FRONT, "＋ 正面");
        back = newSlot(REQ_BACK, "＋ 背面");
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, dp(132), 1f);
        photos.addView(front.root, flp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(132), 1f);
        blp.leftMargin = dp(10);
        photos.addView(back.root, blp);
        form.addView(photos, new LinearLayout.LayoutParams(-1, -2));

        etCallsign = field("例如 BA1ABC", false);
        etCallsign.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        addField(form, "呼号", etCallsign);

        etDate = pickerField();
        etDate.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickDate();
            }
        });
        addField(form, "通联日期", etDate);

        LinearLayout two = new LinearLayout(this);
        two.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout colBand = new LinearLayout(this);
        colBand.setOrientation(LinearLayout.VERTICAL);
        etBand = field("20m", false);
        addField(colBand, "波段", etBand);
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(0, -2, 1f);
        two.addView(colBand, cblp);

        LinearLayout colMode = new LinearLayout(this);
        colMode.setOrientation(LinearLayout.VERTICAL);
        etMode = pickerField();
        etMode.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickMode();
            }
        });
        addField(colMode, "模式", etMode);
        LinearLayout.LayoutParams cmlp = new LinearLayout.LayoutParams(0, -2, 1f);
        cmlp.leftMargin = dp(10);
        two.addView(colMode, cmlp);
        form.addView(two, new LinearLayout.LayoutParams(-1, -2));

        etFreq = field("14.270", false);
        etFreq.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        addField(form, "频率（MHz）", etFreq);

        TextView typeLabel = text("类型", 12, p.sub);
        typeLabel.setPadding(dp(4), dp(14), 0, dp(6));
        form.addView(typeLabel);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabIn = typeTab("来卡");
        tabOut = typeTab("去卡");
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, dp(42), 1f);
        tabs.addView(tabIn, t1);
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, dp(42), 1f);
        t2.leftMargin = dp(10);
        tabs.addView(tabOut, t2);
        form.addView(tabs, new LinearLayout.LayoutParams(-1, -2));

        etCategory = pickerField();
        etCategory.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickCategory();
            }
        });
        addField(form, "卡片类别", etCategory);

        etContactType = pickerField();
        etContactType.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickContactType();
            }
        });
        addField(form, "联系方式类型", etContactType);

        etContact = field("微信 / QQ / 电话 / 邮箱…", false);
        addField(form, "联系方式", etContact);

        statusState = card.done ? 2 : (card.sent ? 1 : 0);
        statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(dp(16), dp(11), dp(16), dp(11));
        GradientDrawable stBg = new GradientDrawable();
        stBg.setColor(p.field);
        stBg.setCornerRadius(dp(12));
        statusRow.setBackground(stBg);
        statusRow.setClickable(true);
        statusRow.addView(text("状态", 15, p.text),
                new LinearLayout.LayoutParams(0, -2, 1f));
        statusValue = text("", 15, p.sub);
        statusRow.addView(statusValue);
        TextView stArrow = text("›", 18, p.sub);
        stArrow.setPadding(dp(8), 0, 0, 0);
        statusRow.addView(stArrow);
        statusRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickStatus();
            }
        });
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
        stlp.topMargin = dp(10);
        form.addView(statusRow, stlp);
        showStatus();
        refreshTabs();

        etNotes = field("备注：卡片样式、回卡情况…", true);
        addField(form, "备注", etNotes);

        if (!editing) {
            if (card.date == 0) card.date = System.currentTimeMillis();
            etBand.setText(card.band);
            etFreq.setText(card.freq);
        }
        showDate();
        showMode();
        showCategory();

        setContentView(root);
    }

    private void addField(LinearLayout parent, String label, View field) {
        TextView l = text(label, 12, p.sub);
        l.setPadding(dp(4), dp(14), 0, dp(6));
        parent.addView(l);
        parent.addView(field, new LinearLayout.LayoutParams(-1, -2));
    }

    private TextView pickerField() {
        TextView t = text("", 15, p.text);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.field);
        bg.setCornerRadius(dp(12));
        t.setBackground(bg);
        t.setPadding(dp(14), dp(11), dp(14), dp(11));
        t.setClickable(true);
        return t;
    }

    private void pickDate() {
        Calendar cal = Calendar.getInstance();
        if (card.date > 0) cal.setTimeInMillis(card.date);
        new DatePickerDialog(this, new DatePickerDialog.OnDateSetListener() {
            public void onDateSet(DatePicker view, int year, int month, int day) {
                Calendar c = Calendar.getInstance();
                c.set(year, month, day, 0, 0, 0);
                card.date = c.getTimeInMillis();
                showDate();
            }
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickMode() {
        int sel = -1;
        String[] items = modeItems();
        for (int i = 0; i < Modes.LIST.length; i++) {
            if (Modes.LIST[i].equalsIgnoreCase(card.mode)) {
                sel = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("模式")
                .setSingleChoiceItems(items, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        if (which == items.length - 1) {
                            customMode();
                        } else {
                            card.mode = items[which];
                            showMode();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String[] modeItems() {
        String[] items = new String[Modes.LIST.length + 1];
        System.arraycopy(Modes.LIST, 0, items, 0, Modes.LIST.length);
        items[Modes.LIST.length] = "自定义…";
        return items;
    }

    private void customMode() {
        final EditText input = field("输入模式，如 JS8 / MFSK", false);
        input.setText(card.mode);
        new AlertDialog.Builder(this)
                .setTitle("自定义模式")
                .setView(input)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        card.mode = input.getText().toString().trim().toUpperCase(Locale.US);
                        showMode();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showDate() {
        if (card.date > 0) {
            etDate.setTextColor(p.text);
            etDate.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(card.date)));
        } else {
            etDate.setTextColor(p.sub);
            etDate.setText("选择日期");
        }
    }

    private void showMode() {
        if (card.mode != null && !card.mode.isEmpty()) {
            etMode.setTextColor(p.text);
            etMode.setText(card.mode);
        } else {
            etMode.setTextColor(p.sub);
            etMode.setText("选择模式");
        }
    }

    private void showStatus() {
        if (statusValue == null) return;
        if (statusState == 2) {
            statusValue.setText("已回卡");
            statusValue.setTextColor(0xFF34C759);
        } else if (statusState == 1) {
            statusValue.setText("待回卡");
            statusValue.setTextColor(0xFFFF9500);
        } else {
            statusValue.setText("待寄出");
            statusValue.setTextColor(Palette.ACCENT);
        }
    }

    private void pickStatus() {
        final String[] items = {"待寄出（还没寄出）", "待回卡（已寄出，等对方回卡）", "已回卡（已收到对方的卡）"};
        new AlertDialog.Builder(this)
                .setTitle("状态")
                .setSingleChoiceItems(items, statusState, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        statusState = w;
                        showStatus();
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickCategory() {
        int sel = -1;
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (CATEGORIES[i].equalsIgnoreCase(card.category)) {
                sel = i;
                break;
            }
        }
        String[] items = new String[CATEGORIES.length + 2];
        System.arraycopy(CATEGORIES, 0, items, 0, CATEGORIES.length);
        items[CATEGORIES.length] = "自定义…";
        items[CATEGORIES.length + 1] = "不标注";
        final String[] shown = new String[items.length];
        shown[0] = "OUR QSL";
        shown[1] = "YOUR QSL";
        shown[2] = "SWL REPORT（收听报告）";
        shown[3] = "EYEBALL QSO（见面交换）";
        shown[4] = "自定义…";
        shown[5] = "不标注";
        new AlertDialog.Builder(this)
                .setTitle("卡片类别")
                .setSingleChoiceItems(shown, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        if (which == shown.length - 1) {
                            card.category = "";
                            showCategory();
                        } else if (which == shown.length - 2) {
                            customCategory();
                        } else {
                            card.category = CATEGORIES[which];
                            showCategory();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void customCategory() {
        final EditText input = field("输入卡片类别", false);
        input.setText(card.category);
        new AlertDialog.Builder(this)
                .setTitle("自定义类别")
                .setView(input)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        card.category = input.getText().toString().trim().toUpperCase(Locale.US);
                        showCategory();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickContactType() {
        int sel = -1;
        for (int i = 0; i < CONTACT_TYPES.length; i++) {
            if (CONTACT_TYPES[i].equals(card.contactType)) sel = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("联系方式类型")
                .setSingleChoiceItems(CONTACT_TYPES, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        card.contactType = CONTACT_TYPES[which];
                        showContactType();
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showContactType() {
        if (card.contactType != null && !card.contactType.isEmpty()) {
            etContactType.setTextColor(p.text);
            etContactType.setText(card.contactType);
        } else {
            etContactType.setTextColor(p.sub);
            etContactType.setText("选择类型");
        }
    }

    private void showCategory() {
        if (card.category != null && !card.category.isEmpty()) {
            etCategory.setTextColor(p.text);
            etCategory.setText(card.category);
        } else {
            etCategory.setTextColor(p.sub);
            etCategory.setText("选择类别");
        }
    }

    private EditText field(String hint, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(p.text);
        e.setHintTextColor(p.sub);
        e.setTextSize(15);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.field);
        bg.setCornerRadius(dp(12));
        e.setBackground(bg);
        e.setPadding(dp(14), dp(11), dp(14), dp(11));
        if (multiline) {
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else {
            e.setSingleLine(true);
        }
        return e;
    }

    private TextView typeTab(final String label) {
        final TextView t = text(label, 15, p.sub);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        return t;
    }

    private void refreshTabs() {
        if (statusRow != null) statusRow.setVisibility(card.type == 1 ? View.VISIBLE : View.GONE);
        if (photoCard != null) photoCard.setVisibility(card.type == 1 ? View.GONE : View.VISIBLE);
        styleTab(tabIn, card.type == 0);
        styleTab(tabOut, card.type == 1);
        tabIn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                card.type = 0;
                refreshTabs();
            }
        });
        tabOut.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                card.type = 1;
                refreshTabs();
            }
        });
    }

    private void styleTab(TextView t, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(selected ? 0x1F3482FF : p.field);
        t.setBackground(bg);
        t.setTextColor(selected ? Palette.ACCENT : p.sub);
        t.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private Slot newSlot(final int req, String hint) {
        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.field);
        bg.setCornerRadius(dp(16));
        root.setBackground(bg);
        root.setClipToOutline(true);

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setVisibility(View.GONE);
        root.addView(iv, new FrameLayout.LayoutParams(-1, -1));

        TextView ph = new TextView(this);
        ph.setText(hint);
        ph.setTextColor(p.sub);
        ph.setTextSize(13);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-2, -2);
        plp.gravity = Gravity.CENTER;
        root.addView(ph, plp);

        root.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                choosePhoto(req);
            }
        });
        return new Slot(root, iv, ph, req);
    }

    private void choosePhoto(final int req) {
        String title = req == REQ_FRONT ? "正面照片" : "背面照片";
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(new String[]{"拍照", "从相册选择"},
                        new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                if (which == 0) capture(req);
                                else pick(req);
                            }
                        })
                .show();
    }

    private void pick(int req) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "选择图片"), req);
        } catch (Exception e) {
            toast("没有可用的图片选择器");
        }
    }

    private void capture(int req) {
        if (Build.VERSION.SDK_INT < 29) {
            toast("Android 10 以下请用相册选图");
            return;
        }
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "qsl_" + System.currentTimeMillis() + ".jpg");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/QSL");
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) {
                toast("无法创建拍照文件");
                return;
            }
            pendingCameraUri = uri;
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            startActivityForResult(i, req == REQ_FRONT ? REQ_CAM_FRONT : REQ_CAM_BACK);
        } catch (Exception e) {
            toast("打不开相机应用");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQ_CAM_FRONT || requestCode == REQ_CAM_BACK) {
            Uri uri = pendingCameraUri;
            pendingCameraUri = null;
            if (uri == null) return;
            if (resultCode != RESULT_OK) {
                cleanup(uri, true);
                return;
            }
            importInto(requestCode == REQ_CAM_FRONT, uri, true);
            return;
        }

        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode != REQ_FRONT && requestCode != REQ_BACK) return;
        Uri uri = data.getData();
        if (uri == null) return;
        importInto(requestCode == REQ_FRONT, uri, false);
    }

    private void importInto(final boolean isFront, final Uri uri, final boolean deleteAfter) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    final String path = ImageStore.importImage(EditCardActivity.this, uri);
                    sessionImports.add(path);
                    cleanup(uri, deleteAfter);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (destroyed) {
                                db.deletePhotoIfUnreferenced(path);
                                return;
                            }
                            if (isFront) {
                                card.frontPath = path;
                                show(front, path);
                            } else {
                                card.backPath = path;
                                show(back, path);
                            }
                        }
                    });
                } catch (final Exception e) {
                    cleanup(uri, deleteAfter);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            toast("导入失败：" + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void cleanup(Uri uri, boolean deleteAfter) {
        if (!deleteAfter) return;
        try {
            getContentResolver().delete(uri, null, null);
        } catch (Exception ignored) {
        }
    }

    private void show(Slot slot, String path) {
        slot.ph.setVisibility(View.GONE);
        slot.iv.setVisibility(View.VISIBLE);
        thumbs.load(path, dp(320), slot.iv);
    }

    private void fill() {
        etCallsign.setText(card.callsign);
        etBand.setText(card.band);
        etFreq.setText(card.freq);
        etNotes.setText(card.notes);
        etContact.setText(card.contact);
        showContactType();
        statusState = card.done ? 2 : (card.sent ? 1 : 0);
        showStatus();
        showDate();
        showMode();
        showCategory();
        refreshTabs();
        if (card.frontPath != null && !card.frontPath.isEmpty()) show(front, card.frontPath);
        if (card.backPath != null && !card.backPath.isEmpty()) show(back, card.backPath);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }

    private void linkIncoming(QslCard incoming) {
        QslCard out = db.findByCall(incoming.callsign, 1);
        if (out != null) {
            if (!out.done) {
                db.setDone(out.id, true);
                toast("去卡里的 " + incoming.callsign + " 已标为已回卡");
            }
        } else {
            QslCard n = new QslCard();
            n.type = 1;
            n.callsign = incoming.callsign;
            n.band = incoming.band;
            n.mode = incoming.mode;
            n.freq = incoming.freq;
            n.date = incoming.date;
            n.category = incoming.category;
            n.notes = "由来卡自动创建";
            db.insert(n);
            toast("已在去卡里加一条待寄出：" + incoming.callsign);
        }
    }

    private void save() {
        String callsign = etCallsign.getText().toString().trim().toUpperCase(Locale.US);
        if (callsign.isEmpty()) {
            toast("先填呼号");
            etCallsign.requestFocus();
            return;
        }
        card.callsign = callsign;
        card.band = etBand.getText().toString().trim();
        card.freq = etFreq.getText().toString().trim();
        card.notes = etNotes.getText().toString().trim();
        card.contact = etContact.getText().toString().trim();
        if (card.contact.isEmpty()) card.contactType = "";
        if (card.type == 1) {
            card.sent = statusState >= 1;
            card.done = statusState == 2;
        }

        boolean isNew = cardId == 0;
        try {
            if (isNew && card.type == 1) {
                QslCard exist = db.findByCall(card.callsign, 1);
                if (exist != null) {
                    card.id = exist.id;
                    card.created = exist.created;
                    if (card.sent) card.sentAt = exist.sentAt;
                    if (card.frontPath == null || card.frontPath.isEmpty()) card.frontPath = exist.frontPath;
                    if (card.backPath == null || card.backPath.isEmpty()) card.backPath = exist.backPath;
                    db.update(card);
                    toast("去卡里已有 " + card.callsign + "，已更新同一张");
                    finish();
                    return;
                }
            }
            if (isNew) {
                long id = db.insert(card);
                if (id <= 0) {
                    toast("保存失败");
                    return;
                }
            } else {
                db.update(card);
            }
        } catch (Exception e) {
            toast("保存失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            return;
        }

        boolean photoAdded = editing && (origFrontPath == null || origFrontPath.isEmpty())
                && card.frontPath != null && !card.frontPath.isEmpty();
        if (card.type == 0 && (isNew || photoAdded)) {
            linkIncoming(card);
        }
        finish();
    }


    @Override
    protected void onDestroy() {
        destroyed = true;
        try {
            // 清理本次会话新导入但未入库的照片（保存的会被数据库引用，自动保留）
            java.util.List<String> copy = new java.util.ArrayList<String>(sessionImports);
            for (String path : copy) db.deletePhotoIfUnreferenced(path);
            // 若替换掉了原照片并保存，旧照片不再被任何记录引用则一并清理；未保存退出则原照片仍被引用而保留
            db.deletePhotoIfUnreferenced(origFrontPath);
            db.deletePhotoIfUnreferenced(origBackPath);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private long parseDate(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setLenient(false);
            return f.parse(s.trim()).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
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

    private static class Slot {
        final FrameLayout root;
        final ImageView iv;
        final TextView ph;
        final int req;

        Slot(FrameLayout root, ImageView iv, TextView ph, int req) {
            this.root = root;
            this.iv = iv;
            this.ph = ph;
            this.req = req;
        }
    }
}
