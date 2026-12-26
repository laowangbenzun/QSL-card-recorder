package com.laowangbenzun.qslcard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
public class ActivitySmokeTest {

    private Context ctx;
    private QslDb db;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        Consent.setAgreed(ctx);
        Field f = QslDb.class.getDeclaredField("inst");
        f.setAccessible(true);
        if (f.get(null) != null) ((QslDb) f.get(null)).close();
        f.set(null, null);
        db = QslDb.get(ctx);
        db.getWritableDatabase().delete("cards", null, null);
        File dir = new File(ctx.getFilesDir(), "cards");
        File[] fs = dir.listFiles();
        if (fs != null) for (File file : fs) file.delete();
    }

    private static View findByText(View root, String text) {
        if (root instanceof TextView && text.contentEquals(((TextView) root).getText())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                View v = findByText(g.getChildAt(i), text);
                if (v != null) return v;
            }
        }
        return null;
    }

    private static void setField(Activity a, String name, String value) throws Exception {
        Field f = a.getClass().getDeclaredField(name);
        f.setAccessible(true);
        ((EditText) f.get(a)).setText(value);
    }

    @Test
    public void testMainActivityStartsNormally() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        assertFalse(c.get().isFinishing());
        c.pause().stop().destroy();
    }

    @Test
    public void testSaveNewIncomingViaUiLinksOutgoing() throws Exception {
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();

        setField(act, "etCallsign", "bg1test");
        setField(act, "etBand", "20m");
        setField(act, "etFreq", "14.270");
        View saveBtn = findByText(act.getWindow().getDecorView(), "保存");
        assertNotNull(saveBtn);
        saveBtn.performClick();
        assertTrue(act.isFinishing());
        c.pause().stop().destroy();

        List<QslCard> all = db.all();
        assertEquals(2, all.size()); // 1 来卡 + 自动联动 1 张去卡
        boolean foundIn = false, foundOut = false;
        for (QslCard k : all) {
            if (k.type == 0 && "BG1TEST".equals(k.callsign)) foundIn = true;
            if (k.type == 1 && "BG1TEST".equals(k.callsign) && !k.sent && !k.done) foundOut = true;
        }
        assertTrue(foundIn);
        assertTrue("新建来卡应自动在去卡生成待寄出记录", foundOut);
    }

    @Test
    public void testUnsavedImportedPhotoIsCleanedOnExit() throws Exception {
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();

        new File(ctx.getFilesDir(), "cards").mkdirs();
        File orphan = new File(new File(ctx.getFilesDir(), "cards"), "orphan-session.jpg");
        FileOutputStream fos = new FileOutputStream(orphan);
        fos.write(1);
        fos.close();

        Field sf = EditCardActivity.class.getDeclaredField("sessionImports");
        sf.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<String> imports = (List<String>) sf.get(c.get());
        imports.add(orphan.getAbsolutePath());

        // 不点保存，直接退出页面
        c.pause().stop().destroy();
        assertFalse("未保存退出的临时照片应在退出时被清理", orphan.exists());
        assertEquals(0, db.all().size());
    }

    @Test
    public void testSavedImportedPhotoSurvivesOnDestroy() throws Exception {
        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 0);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();

        new File(ctx.getFilesDir(), "cards").mkdirs();
        File photo = new File(new File(ctx.getFilesDir(), "cards"), "saved-session.jpg");
        FileOutputStream fos = new FileOutputStream(photo);
        fos.write(2);
        fos.close();

        Field sf = EditCardActivity.class.getDeclaredField("sessionImports");
        sf.setAccessible(true);
        ((List<String>) sf.get(act)).add(photo.getAbsolutePath());
        Field cf = EditCardActivity.class.getDeclaredField("card");
        cf.setAccessible(true);
        ((QslCard) cf.get(act)).frontPath = photo.getAbsolutePath();

        setField(act, "etCallsign", "BA1PH");
        findByText(act.getWindow().getDecorView(), "保存").performClick();
        c.pause().stop().destroy();

        assertTrue("已保存并被数据库引用的照片不能被 onDestroy 清理", photo.exists());
    }

    @Test
    public void testSavingExistingOutgoingByNewFormKeepsSentAt() throws Exception {
        QslCard o = new QslCard();
        o.type = 1;
        o.callsign = "BH6MERGE";
        o.sent = true;
        o.done = false;
        long past = System.currentTimeMillis() - 20L * 86400_000L;
        o.sentAt = past;
        long origId = db.insert(o);
        long storedSentAt = db.get(origId).sentAt;

        Intent i = new Intent(ctx, EditCardActivity.class);
        i.putExtra(EditCardActivity.EXTRA_TYPE, 1);
        ActivityController<EditCardActivity> c = Robolectric.buildActivity(EditCardActivity.class, i).setup();
        EditCardActivity act = c.get();
        setField(act, "etCallsign", "bh6merge");
        findByText(act.getWindow().getDecorView(), "保存").performClick();
        c.pause().stop().destroy();

        assertEquals(1, db.all().size());
        QslCard merged = db.all().get(0);
        assertEquals("BH6MERGE", merged.callsign);
        assertEquals("合并已有去卡时寄出时间不能被重置", storedSentAt, merged.sentAt);
    }
}
