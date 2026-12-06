package com.laowangbenzun.qslcard;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class QslDb extends SQLiteOpenHelper {

    private static QslDb inst;

    public static synchronized QslDb get(Context c) {
        if (inst == null) inst = new QslDb(c.getApplicationContext());
        return inst;
    }

    private QslDb(Context c) {
        super(c, "qsl.db", null, 7);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE cards (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "callsign TEXT NOT NULL DEFAULT '', " +
                "band TEXT NOT NULL DEFAULT '', " +
                "mode TEXT NOT NULL DEFAULT '', " +
                "freq TEXT NOT NULL DEFAULT '', " +
                "category TEXT NOT NULL DEFAULT '', " +
                "done INTEGER NOT NULL DEFAULT 0, " +
                "sent INTEGER NOT NULL DEFAULT 0, " +
                "sent_at INTEGER NOT NULL DEFAULT 0, " +
                "date INTEGER NOT NULL DEFAULT 0, " +
                "type INTEGER NOT NULL DEFAULT 0, " +
                "contact_type TEXT NOT NULL DEFAULT '', " +
                "contact TEXT NOT NULL DEFAULT '', " +
                "notes TEXT NOT NULL DEFAULT '', " +
                "front TEXT, back TEXT, " +
                "created INTEGER NOT NULL DEFAULT 0, " +
                "updated INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_callsign ON cards(callsign)");
        db.execSQL("CREATE INDEX idx_date ON cards(date)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE cards ADD COLUMN freq TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE cards ADD COLUMN done INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE cards ADD COLUMN category TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE cards ADD COLUMN sent INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE cards SET sent = 1 WHERE done = 1");
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE cards ADD COLUMN contact_type TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE cards ADD COLUMN contact TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE cards ADD COLUMN sent_at INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE cards SET sent_at = updated WHERE sent = 1 AND sent_at = 0");
        }
    }

    public List<QslCard> page(String q, int type, String band, String mode, String category,
                             int status, int offset, int limit, int sort) {
        List<String> args = new ArrayList<String>();
        String sql = selectWhere(q, type, band, mode, category, status, args);
        sql += sortSql(sort);
        sql += " LIMIT ? OFFSET ?";
        args.add(String.valueOf(limit));
        args.add(String.valueOf(offset));
        Cursor c = getReadableDatabase().rawQuery(sql, args.toArray(new String[0]));
        List<QslCard> out = new ArrayList<QslCard>();
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    public int count(String q, int type, String band, String mode, String category, int status) {
        List<String> args = new ArrayList<String>();
        String sel = selectWhere(q, type, band, mode, category, status, args);
        String sql = "SELECT COUNT(*) " + sel.substring(sel.indexOf(" FROM"));
        Cursor c = getReadableDatabase().rawQuery(sql, args.toArray(new String[0]));
        int n = 0;
        try {
            if (c.moveToFirst()) n = c.getInt(0);
        } finally {
            c.close();
        }
        return n;
    }

    private String selectWhere(String q, int type, String band, String mode, String category,
                               int status, List<String> args) {
        StringBuilder sql = new StringBuilder("SELECT * FROM cards WHERE type = ?");
        args.add(String.valueOf(type));
        if (band != null && !band.isEmpty()) {
            sql.append(" AND band = ?");
            args.add(band);
        }
        if (mode != null && !mode.isEmpty()) {
            sql.append(" AND mode = ?");
            args.add(mode);
        }
        if (category != null && !category.isEmpty()) {
            sql.append(" AND category = ?");
            args.add(category);
        }
        if (type == 1 && status >= 0) {
            if (status == 0) sql.append(" AND sent = 0 AND done = 0");
            else if (status == 1) sql.append(" AND sent = 1 AND done = 0");
            else sql.append(" AND done = 1");
        }
        if (q != null && !q.isEmpty()) {
            sql.append(" AND (callsign LIKE ? OR notes LIKE ? OR category LIKE ?)");
            String like = "%" + q + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        return sql.toString();
    }

    private String sortSql(int sort) {
        if (sort == 1) return " ORDER BY date ASC, id DESC";
        if (sort == 2) return " ORDER BY callsign COLLATE NOCASE ASC, date DESC";
        if (sort == 3) return " ORDER BY updated DESC, id DESC";
        return " ORDER BY date DESC, id DESC";
    }

    public QslCard get(long id) {
        Cursor c = getReadableDatabase().rawQuery("SELECT * FROM cards WHERE id = ?",
                new String[]{String.valueOf(id)});
        try {
            return c.moveToFirst() ? read(c) : null;
        } finally {
            c.close();
        }
    }

    public QslCard findByCall(String callsign, int type) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM cards WHERE callsign = ? AND type = ? ORDER BY id DESC LIMIT 1",
                new String[]{callsign, String.valueOf(type)});
        try {
            return c.moveToFirst() ? read(c) : null;
        } finally {
            c.close();
        }
    }

    public long insert(QslCard card) {
        ContentValues v = values(card);
        v.put("created", System.currentTimeMillis());
        v.put("updated", System.currentTimeMillis());
        return getWritableDatabase().insert("cards", null, v);
    }

    public int update(QslCard card) {
        ContentValues v = values(card);
        v.put("updated", System.currentTimeMillis());
        return getWritableDatabase().update("cards", v, "id = ?",
                new String[]{String.valueOf(card.id)});
    }

    public void setDone(long id, boolean done) {
        ContentValues v = new ContentValues();
        v.put("done", done ? 1 : 0);
        if (done) {
            v.put("sent", 1);
            v.put("sent_at", System.currentTimeMillis());
        }
        getWritableDatabase().update("cards", v, "id = ?", new String[]{String.valueOf(id)});
    }

    public void setState(long id, boolean sent, boolean done) {
        QslCard c = get(id);
        ContentValues v = new ContentValues();
        v.put("sent", sent ? 1 : 0);
        v.put("done", done ? 1 : 0);
        if (sent) {
            v.put("sent_at", c != null && c.sentAt > 0 ? c.sentAt : System.currentTimeMillis());
        } else {
            v.put("sent_at", 0);
        }
        v.put("updated", System.currentTimeMillis());
        getWritableDatabase().update("cards", v, "id = ?", new String[]{String.valueOf(id)});
    }

    public int delete(long id) {
        return getWritableDatabase().delete("cards", "id = ?", new String[]{String.valueOf(id)});
    }

    /** 寄出超过 days 天仍未回卡的去卡数量。 */
    public int overdueCount(int days) {
        long before = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM cards WHERE type = 1 AND done = 0 AND sent = 1 AND sent_at > 0 AND sent_at <= ?",
                new String[]{String.valueOf(before)});
        int n = 0;
        try {
            if (c.moveToFirst()) n = c.getInt(0);
        } finally {
            c.close();
        }
        return n;
    }

    public List<QslCard> all() {
        Cursor c = getReadableDatabase().rawQuery("SELECT * FROM cards ORDER BY id ASC", null);
        List<QslCard> out = new ArrayList<QslCard>();
        try {
            while (c.moveToNext()) out.add(read(c));
        } finally {
            c.close();
        }
        return out;
    }

    /** 取当前类型下实际出现过的非空字段值，用于筛选列表。 */
    public List<String> distinct(String column, int type) {
        List<String> out = new ArrayList<String>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT DISTINCT " + column + " FROM cards WHERE type = ? AND " + column
                        + " <> '' ORDER BY " + column + " COLLATE NOCASE",
                new String[]{String.valueOf(type)});
        try {
            while (c.moveToNext()) out.add(c.getString(0));
        } finally {
            c.close();
        }
        return out;
    }

    /** 合并呼号相同的去卡：保留最早一条，回卡状态取并集，删掉多余行和照片。返回合并条数。 */
    public int dedupeOutgoing() {
        List<QslCard> all = all();
        Map<String, QslCard> keep = new LinkedHashMap<String, QslCard>();
        List<QslCard> dups = new ArrayList<QslCard>();
        List<QslCard> changed = new ArrayList<QslCard>();
        for (int i = 0; i < all.size(); i++) {
            QslCard k = all.get(i);
            if (k.type != 1) continue;
            String key = k.callsign.toUpperCase(java.util.Locale.US);
            QslCard first = keep.get(key);
            if (first == null) {
                keep.put(key, k);
            } else {
                if (k.done) first.done = true;
                if (k.done || k.sent) first.sent = true;
                if ((first.frontPath == null || first.frontPath.isEmpty())
                        && k.frontPath != null && !k.frontPath.isEmpty()) {
                    first.frontPath = k.frontPath;
                }
                if ((first.backPath == null || first.backPath.isEmpty())
                        && k.backPath != null && !k.backPath.isEmpty()) {
                    first.backPath = k.backPath;
                }
                if (!changed.contains(first)) changed.add(first);
                dups.add(k);
            }
        }
        java.util.HashSet<String> keepFiles = new java.util.HashSet<String>();
        for (int i = 0; i < changed.size(); i++) {
            QslCard k = changed.get(i);
            if (k.frontPath != null) keepFiles.add(k.frontPath);
            if (k.backPath != null) keepFiles.add(k.backPath);
        }
        for (int i = 0; i < dups.size(); i++) {
            QslCard d = dups.get(i);
            delete(d.id);
            if (d.frontPath != null && !keepFiles.contains(d.frontPath)) deletePhoto(d.frontPath);
            if (d.backPath != null && !keepFiles.contains(d.backPath)) deletePhoto(d.backPath);
        }
        for (int i = 0; i < changed.size(); i++) update(changed.get(i));
        return dups.size();
    }

    private void deletePhoto(String path) {
        if (path == null || path.isEmpty()) return;
        try {
            File f = new File(path);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }


    /** 覆盖导入：清空表后按原 id 写回。 */
    public void restoreAll(List<QslCard> cards) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("cards", null, null);
            for (int i = 0; i < cards.size(); i++) {
                QslCard k = cards.get(i);
                ContentValues v = values(k);
                v.put("id", k.id);
                v.put("created", k.created);
                v.put("updated", k.updated);
                d.insert("cards", null, v);
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    private ContentValues values(QslCard c) {
        ContentValues v = new ContentValues();
        v.put("callsign", c.callsign);
        v.put("band", c.band);
        v.put("mode", c.mode);
        v.put("freq", c.freq);
        v.put("category", c.category);
        v.put("done", c.done ? 1 : 0);
        v.put("sent", c.sent ? 1 : 0);
        // 寄出时间用于 30 天回卡提醒：任何把 sent 置 1 的写入都补时间，避免编辑后永远不提醒。
        v.put("sent_at", c.sent ? (c.sentAt > 0 ? c.sentAt : System.currentTimeMillis()) : 0);
        v.put("date", c.date);
        v.put("type", c.type);
        v.put("contact_type", c.contactType);
        v.put("contact", c.contact);
        v.put("notes", c.notes);
        v.put("front", c.frontPath);
        v.put("back", c.backPath);
        return v;
    }

    private QslCard read(Cursor c) {
        QslCard card = new QslCard();
        card.id = c.getLong(c.getColumnIndexOrThrow("id"));
        card.callsign = str(c, "callsign");
        card.band = str(c, "band");
        card.mode = str(c, "mode");
        card.freq = str(c, "freq");
        card.category = str(c, "category");
        card.done = c.getInt(c.getColumnIndexOrThrow("done")) == 1;
        card.sent = c.getInt(c.getColumnIndexOrThrow("sent")) == 1;
        card.sentAt = c.getLong(c.getColumnIndexOrThrow("sent_at"));
        card.date = c.getLong(c.getColumnIndexOrThrow("date"));
        card.type = c.getInt(c.getColumnIndexOrThrow("type"));
        card.contactType = str(c, "contact_type");
        card.contact = str(c, "contact");
        card.notes = str(c, "notes");
        card.frontPath = str(c, "front");
        card.backPath = str(c, "back");
        card.created = c.getLong(c.getColumnIndexOrThrow("created"));
        card.updated = c.getLong(c.getColumnIndexOrThrow("updated"));
        return card;
    }

    private String str(Cursor c, String col) {
        int i = c.getColumnIndexOrThrow(col);
        String s = c.isNull(i) ? null : c.getString(i);
        return s == null ? "" : s;
    }
}
