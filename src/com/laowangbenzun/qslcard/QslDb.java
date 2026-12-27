package com.laowangbenzun.qslcard;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class QslDb extends SQLiteOpenHelper {

    private static QslDb inst;
    private final Context appCtx;

    public static synchronized QslDb get(Context c) {
        if (inst == null) inst = new QslDb(c.getApplicationContext());
        return inst;
    }

    private QslDb(Context c) {
        super(c, "qsl.db", null, 9);
        appCtx = c.getApplicationContext();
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
                "updated INTEGER NOT NULL DEFAULT 0, " +
                "time_on TEXT NOT NULL DEFAULT '', " +
                "rst_sent TEXT NOT NULL DEFAULT '', " +
                "rst_rcvd TEXT NOT NULL DEFAULT '', " +
                "gridsquare TEXT NOT NULL DEFAULT '', " +
                "qth TEXT NOT NULL DEFAULT '', " +
                "my_callsign TEXT NOT NULL DEFAULT '', " +
                "my_grid TEXT NOT NULL DEFAULT '', " +
                "submode TEXT NOT NULL DEFAULT '', " +
                "power TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_callsign ON cards(callsign)");
        db.execSQL("CREATE INDEX idx_date ON cards(date)");
        createExtraQsoTable(db);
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
        if (oldVersion < 8) {
            // 增量补齐通联字段；老记录 time_on 保持空字符串（未填写），绝不伪造 00:00
            addTextColumnIfMissing(db, "time_on");
            addTextColumnIfMissing(db, "rst_sent");
            addTextColumnIfMissing(db, "rst_rcvd");
            addTextColumnIfMissing(db, "gridsquare");
            addTextColumnIfMissing(db, "qth");
            addTextColumnIfMissing(db, "my_callsign");
            addTextColumnIfMissing(db, "my_grid");
            addTextColumnIfMissing(db, "submode");
            addTextColumnIfMissing(db, "power");
        }
        if (oldVersion < 9) {
            createExtraQsoTable(db);
        }
    }

    private static void createExtraQsoTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS card_qsos (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "card_id INTEGER NOT NULL, " +
                "band TEXT NOT NULL DEFAULT '', " +
                "mode TEXT NOT NULL DEFAULT '', " +
                "submode TEXT NOT NULL DEFAULT '', " +
                "freq TEXT NOT NULL DEFAULT '', " +
                "qso_date INTEGER NOT NULL DEFAULT 0, " +
                "time_on TEXT NOT NULL DEFAULT '', " +
                "rst_sent TEXT NOT NULL DEFAULT '', " +
                "rst_rcvd TEXT NOT NULL DEFAULT '', " +
                "grid TEXT NOT NULL DEFAULT '', " +
                "power TEXT NOT NULL DEFAULT '', " +
                "created INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_card_qsos_card ON card_qsos(card_id)");
    }

    private static ContentValues extraValues(QsoItem q) {
        ContentValues v = new ContentValues();
        v.put("card_id", q.cardId);
        v.put("band", q.band == null ? "" : q.band);
        v.put("mode", q.mode == null ? "" : q.mode);
        v.put("submode", q.submode == null ? "" : q.submode);
        v.put("freq", q.freq == null ? "" : q.freq);
        v.put("qso_date", q.date);
        v.put("time_on", q.timeOn == null ? "" : q.timeOn);
        v.put("rst_sent", q.rstSent == null ? "" : q.rstSent);
        v.put("rst_rcvd", q.rstRcvd == null ? "" : q.rstRcvd);
        v.put("grid", q.grid == null ? "" : q.grid);
        v.put("power", q.power == null ? "" : q.power);
        v.put("created", System.currentTimeMillis());
        return v;
    }

    private static QsoItem readExtra(Cursor c) {
        QsoItem q = new QsoItem();
        q.id = c.getLong(c.getColumnIndexOrThrow("id"));
        q.cardId = c.getLong(c.getColumnIndexOrThrow("card_id"));
        q.band = c.getString(c.getColumnIndexOrThrow("band"));
        q.mode = c.getString(c.getColumnIndexOrThrow("mode"));
        q.submode = c.getString(c.getColumnIndexOrThrow("submode"));
        q.freq = c.getString(c.getColumnIndexOrThrow("freq"));
        q.date = c.getLong(c.getColumnIndexOrThrow("qso_date"));
        q.timeOn = c.getString(c.getColumnIndexOrThrow("time_on"));
        q.rstSent = c.getString(c.getColumnIndexOrThrow("rst_sent"));
        q.rstRcvd = c.getString(c.getColumnIndexOrThrow("rst_rcvd"));
        q.grid = c.getString(c.getColumnIndexOrThrow("grid"));
        q.power = c.getString(c.getColumnIndexOrThrow("power"));
        return q;
    }

    public List<QsoItem> getExtraQsos(long cardId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM card_qsos WHERE card_id = ? ORDER BY id ASC",
                new String[]{String.valueOf(cardId)});
        List<QsoItem> out = new ArrayList<QsoItem>();
        try {
            while (c.moveToNext()) out.add(readExtra(c));
        } finally {
            c.close();
        }
        return out;
    }

    public java.util.Map<Long, List<QsoItem>> getAllExtraQsos() {
        java.util.Map<Long, List<QsoItem>> map = new java.util.HashMap<Long, List<QsoItem>>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM card_qsos ORDER BY card_id ASC, id ASC", null);
        try {
            while (c.moveToNext()) {
                QsoItem q = readExtra(c);
                Long key = Long.valueOf(q.cardId);
                List<QsoItem> list = map.get(key);
                if (list == null) {
                    list = new ArrayList<QsoItem>();
                    map.put(key, list);
                }
                list.add(q);
            }
        } finally {
            c.close();
        }
        return map;
    }

    public int countExtraQsos(long cardId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM card_qsos WHERE card_id = ?",
                new String[]{String.valueOf(cardId)});
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    /** 全量替换某张主卡的附加通联明细（单事务先删后插，绝不留孤儿明细或跨卡污染）。 */
    public void replaceExtraQsos(long cardId, List<QsoItem> items) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("card_qsos", "card_id = ?", new String[]{String.valueOf(cardId)});
            if (items != null) {
                for (QsoItem q : items) {
                    if (q == null) continue;
                    q.cardId = cardId;
                    long r = d.insertOrThrow("card_qsos", null, extraValues(q));
                    if (r <= 0) throw new IllegalStateException("写入通联明细失败");
                }
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    private static void addTextColumnIfMissing(SQLiteDatabase db, String column) {
        Cursor c = db.rawQuery("PRAGMA table_info(cards)", null);
        try {
            while (c.moveToNext()) {
                if (column.equals(c.getString(c.getColumnIndexOrThrow("name")))) return;
            }
        } finally {
            c.close();
        }
        db.execSQL("ALTER TABLE cards ADD COLUMN " + column + " TEXT NOT NULL DEFAULT ''");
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
            sql.append(" AND (band = ? OR id IN (SELECT card_id FROM card_qsos WHERE band = ?))");
            args.add(band);
            args.add(band);
        }
        if (mode != null && !mode.isEmpty()) {
            sql.append(" AND (mode = ? OR id IN (SELECT card_id FROM card_qsos WHERE mode = ?))");
            args.add(mode);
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
            sql.append(" AND (callsign LIKE ? OR notes LIKE ? OR category LIKE ? OR qth LIKE ? OR gridsquare LIKE ?)");
            String like = "%" + q + "%";
            args.add(like);
            args.add(like);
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

    /**
     * 查找与指定卡片属于“同一次通联”且尚未回卡的去卡（供收来卡时联动标记回卡）。
     * 绝不仅凭呼号匹配：必须呼号相同、波段兼容（都非空时需一致），
     * 且双方有 UTC 时间时相差不超过 30 分钟，否则按同一日期判断。
     */
    public QslCard findMatchingPendingOutgoing(QslCard incoming) {
        if (incoming == null || incoming.callsign == null || incoming.callsign.trim().isEmpty()) return null;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM cards WHERE type = 1 AND done = 0 AND UPPER(callsign) = UPPER(?) ORDER BY id DESC",
                new String[]{incoming.callsign.trim()});
        List<QslCard> candidates = new ArrayList<QslCard>();
        try {
            while (c.moveToNext()) candidates.add(read(c));
        } finally {
            c.close();
        }
        for (QslCard cand : candidates) {
            if (isSameQso(incoming, cand)) return cand;
        }
        // 主通联没匹配到时，再查各候选合卡的附加通联明细
        if (!candidates.isEmpty()) {
            java.util.Map<Long, List<QsoItem>> extras = getAllExtraQsos();
            for (QslCard cand : candidates) {
                if (matchesExtra(cand, extras.get(Long.valueOf(cand.id)), incoming)) return cand;
            }
        }
        return null;
    }

    /** 是否已存在与这次通联对应的去卡（含已回卡），防止重复自动建卡。 */
    public boolean existsOutgoingForSameQso(QslCard incoming) {
        if (incoming == null || incoming.callsign == null || incoming.callsign.trim().isEmpty()) return false;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM cards WHERE type = 1 AND UPPER(callsign) = UPPER(?) ORDER BY id DESC",
                new String[]{incoming.callsign.trim()});
        List<QslCard> candidates = new ArrayList<QslCard>();
        try {
            while (c.moveToNext()) candidates.add(read(c));
        } finally {
            c.close();
        }
        for (QslCard cand : candidates) {
            if (isSameQso(incoming, cand)) return true;
        }
        if (!candidates.isEmpty()) {
            java.util.Map<Long, List<QsoItem>> extras = getAllExtraQsos();
            for (QslCard cand : candidates) {
                if (matchesExtra(cand, extras.get(Long.valueOf(cand.id)), incoming)) return true;
            }
        }
        return false;
    }

    private static boolean matchesExtra(QslCard parent, List<QsoItem> extras, QslCard target) {
        if (parent == null || extras == null) return false;
        for (QsoItem q : extras) {
            if (q != null && isSameQso(q.toViewCard(parent.callsign), target)) return true;
        }
        return false;
    }

    /** 判断两条记录是否指向同一次通联（QSO）。 */
    public static boolean isSameQso(QslCard a, QslCard b) {
        if (a == null || b == null) return false;
        String ca = a.callsign == null ? "" : a.callsign.trim();
        String cb = b.callsign == null ? "" : b.callsign.trim();
        if (ca.isEmpty() || !ca.equalsIgnoreCase(cb)) return false;
        String ba = a.band == null ? "" : a.band.trim();
        String bb = b.band == null ? "" : b.band.trim();
        if (!ba.isEmpty() && !bb.isEmpty() && !ba.equalsIgnoreCase(bb)) return false;
        long ta = QsoTime.toUtcEpoch(a.date, a.timeOn);
        long tb = QsoTime.toUtcEpoch(b.date, b.timeOn);
        if (ta > 0 && tb > 0) {
            return Math.abs(ta - tb) <= 30L * 60 * 1000L;
        }
        if (a.date <= 0 || b.date <= 0) return false;
        String da = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(a.date));
        String db = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(b.date));
        return da.equals(db);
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
        QslCard c = get(id);
        if (c == null) return;
        ContentValues v = new ContentValues();
        v.put("done", done ? 1 : 0);
        long now = System.currentTimeMillis();
        if (done) {
            // 已寄出的记录必须保留原始 sentAt（用于统计寄出后多久收到回卡），不覆盖成当前时间
            if (!c.sent) v.put("sent", 1);
            if (c.sentAt <= 0) v.put("sent_at", now);
        }
        v.put("updated", now);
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

    private static String buildInClause(String column, List<Long> chunk) {
        StringBuilder sb = new StringBuilder(column).append(" IN (");
        for (int i = 0; i < chunk.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('?');
        }
        return sb.append(')').toString();
    }

    private static String[] idArgs(List<Long> chunk) {
        String[] a = new String[chunk.size()];
        for (int i = 0; i < chunk.size(); i++) a[i] = String.valueOf(chunk.get(i).longValue());
        return a;
    }

    /** 单事务批量更新卡片状态，与 setState 的 sent_at 语义完全一致（已寄出的保留原 sent_at），杜绝主线程循环查写。 */
    public int batchSetState(List<Long> ids, boolean sent, boolean done) {
        if (ids == null || ids.isEmpty()) return 0;
        SQLiteDatabase d = getWritableDatabase();
        int total = 0;
        long now = System.currentTimeMillis();
        d.beginTransaction();
        try {
            for (int start = 0; start < ids.size(); start += 400) {
                List<Long> chunk = ids.subList(start, Math.min(ids.size(), start + 400));
                String where = buildInClause("id", chunk);
                String[] args = idArgs(chunk);
                ContentValues v = new ContentValues();
                v.put("sent", sent ? 1 : 0);
                v.put("done", done ? 1 : 0);
                v.put("updated", now);
                total += d.update("cards", v, where, args);
                if (sent) {
                    Object[] bind = new Object[args.length + 1];
                    bind[0] = Long.valueOf(now);
                    for (int i = 0; i < args.length; i++) bind[i + 1] = args[i];
                    d.execSQL("UPDATE cards SET sent_at = ? WHERE (sent_at IS NULL OR sent_at <= 0) AND " + where, bind);
                } else {
                    d.execSQL("UPDATE cards SET sent_at = 0 WHERE " + where, idArgsAsObjects(args));
                }
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return total;
    }

    private static Object[] idArgsAsObjects(String[] args) {
        Object[] o = new Object[args.length];
        for (int i = 0; i < args.length; i++) o[i] = args[i];
        return o;
    }

    /** 单事务批量更新卡片类别。 */
    public int batchSetCategory(List<Long> ids, String category) {
        if (ids == null || ids.isEmpty()) return 0;
        SQLiteDatabase d = getWritableDatabase();
        int total = 0;
        long now = System.currentTimeMillis();
        d.beginTransaction();
        try {
            for (int start = 0; start < ids.size(); start += 400) {
                List<Long> chunk = ids.subList(start, Math.min(ids.size(), start + 400));
                ContentValues v = new ContentValues();
                v.put("category", category == null ? "" : category);
                v.put("updated", now);
                total += d.update("cards", v, buildInClause("id", chunk), idArgs(chunk));
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return total;
    }

    /** 单事务批量删除主表与多 QSO 子表记录，事务提交后统一清理不再被引用的照片文件。 */
    public int batchDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return 0;
        java.util.Set<String> photoPaths = new java.util.HashSet<String>();
        for (int start = 0; start < ids.size(); start += 400) {
            List<Long> chunk = ids.subList(start, Math.min(ids.size(), start + 400));
            Cursor c = getReadableDatabase().rawQuery(
                    "SELECT front, back FROM cards WHERE " + buildInClause("id", chunk), idArgs(chunk));
            try {
                while (c.moveToNext()) {
                    String f = c.isNull(0) ? "" : c.getString(0);
                    String b = c.isNull(1) ? "" : c.getString(1);
                    if (f.length() > 0) photoPaths.add(f);
                    if (b.length() > 0) photoPaths.add(b);
                }
            } finally {
                c.close();
            }
        }
        SQLiteDatabase d = getWritableDatabase();
        int total = 0;
        d.beginTransaction();
        try {
            for (int start = 0; start < ids.size(); start += 400) {
                List<Long> chunk = ids.subList(start, Math.min(ids.size(), start + 400));
                String where = buildInClause("id", chunk);
                d.delete("card_qsos", buildInClause("card_id", chunk), idArgs(chunk));
                total += d.delete("cards", where, idArgs(chunk));
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        for (String p : photoPaths) {
            deletePhotoIfUnreferenced(p);
        }
        return total;
    }

    public int delete(long id) {
        QslCard c = get(id);
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        int n;
        try {
            n = d.delete("cards", "id = ?", new String[]{String.valueOf(id)});
            d.delete("card_qsos", "card_id = ?", new String[]{String.valueOf(id)});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        if (n > 0 && c != null) {
            deletePhotoIfUnreferenced(c.frontPath);
            deletePhotoIfUnreferenced(c.backPath);
        }
        return n;
    }

    /** 是否仍有任何卡片记录引用这张照片。 */
    public boolean isPhotoReferenced(String path) {
        if (path == null || path.isEmpty()) return false;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT 1 FROM cards WHERE front = ? OR back = ? LIMIT 1",
                new String[]{path, path});
        try {
            return c.moveToFirst();
        } finally {
            c.close();
        }
    }

    /** 只清理位于应用 cards 目录内、且没有任何卡片记录引用的照片文件。 */
    public void deletePhotoIfUnreferenced(String path) {
        if (path == null || path.isEmpty() || isPhotoReferenced(path)) return;
        try {
            File dir = cardPhotoDir();
            File f = new File(path).getCanonicalFile();
            String base = dir.getCanonicalPath() + File.separator;
            if (f.getPath().startsWith(base)) {
                f.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    private File cardPhotoDir() {
        return new File(appCtx.getFilesDir(), "cards");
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


    /**
     * 覆盖导入：清空表后按原 id 写回。必须在单事务内完成，任一行失败抛异常并整体回滚。
     * 注意：SQLiteDatabase.insert() 失败只返回 -1 不抛异常，这里必须用 insertOrThrow。
     */
    public void restoreAll(List<QslCard> cards) {
        restoreAll(cards, null);
    }

    public void restoreAll(List<QslCard> cards, List<QsoItem> extraItems) {
        if (cards == null || cards.isEmpty()) {
            throw new IllegalArgumentException("备份里没有卡片记录");
        }
        java.util.HashSet<Long> ids = new java.util.HashSet<Long>();
        for (int i = 0; i < cards.size(); i++) {
            Long id = Long.valueOf(cards.get(i).id);
            if (!ids.add(id)) {
                throw new IllegalArgumentException("备份中存在重复的记录 ID: " + id);
            }
        }
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("cards", null, null);
            d.delete("card_qsos", null, null);
            for (int i = 0; i < cards.size(); i++) {
                QslCard k = cards.get(i);
                ContentValues v = values(k);
                v.put("id", k.id);
                v.put("created", k.created);
                v.put("updated", k.updated);
                long r = d.insertOrThrow("cards", null, v);
                if (r <= 0) throw new IllegalStateException("第 " + (i + 1) + " 条记录写入失败");
            }
            if (extraItems != null) {
                for (int i = 0; i < extraItems.size(); i++) {
                    QsoItem q = extraItems.get(i);
                    if (q == null || !ids.contains(Long.valueOf(q.cardId))) continue;
                    d.insertOrThrow("card_qsos", null, extraValues(q));
                }
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    /**
     * 把 otherIds 合并到主卡 keepId：主卡保留自身 id、主通联参数与非空照片；
     * 其它卡的主通联（及它们已有的附加明细）转为附加明细挂到主卡下并去重，再删除其它卡片行。
     * 安全约束（事务内强制，违反抛异常整体回滚）：仅允许同呼号、同方向；绝不丢失任何非空且不重复的照片路径。
     */
    public void mergeIntoCard(long keepId, List<Long> otherIds) {
        SQLiteDatabase d = getWritableDatabase();
        QslCard keep = get(keepId);
        if (keep == null) throw new IllegalArgumentException("主卡不存在");
        if (otherIds == null || otherIds.isEmpty()) return;

        List<QslCard> others = new ArrayList<QslCard>();
        for (Long oid : otherIds) {
            if (oid == null || oid.longValue() == keepId) continue;
            QslCard o = get(oid.longValue());
            if (o == null) continue;
            if (o.type != keep.type) throw new IllegalArgumentException("只能合并同为来卡或同为去卡的记录");
            String ca = keep.callsign == null ? "" : keep.callsign.trim();
            String cb = o.callsign == null ? "" : o.callsign.trim();
            if (!ca.equalsIgnoreCase(cb)) throw new IllegalArgumentException("只能合并相同呼号的卡片");
            others.add(o);
        }
        if (others.isEmpty()) return;

        // 主卡缺照片时借用其它卡的第一张非空照片（借用后照片仍被主卡引用，不会被清理）
        String newFront = nonEmpty(keep.frontPath) ? keep.frontPath : firstNonEmptyFront(others);
        String newBack = nonEmpty(keep.backPath) ? keep.backPath : firstNonEmptyBack(others);

        // 严格照片保护预检：任何其它卡片的照片若合并后不被主卡引用（也不是主卡原有的其它面照片），禁止合并
        for (QslCard o : others) {
            if (nonEmpty(o.frontPath) && !o.frontPath.equals(newFront) && !o.frontPath.equals(newBack)) {
                throw new IllegalArgumentException("选中的卡片含有不同的照片，为避免丢失照片已取消合并。请先把照片集中到一张卡或取消部分选择。");
            }
            if (nonEmpty(o.backPath) && !o.backPath.equals(newFront) && !o.backPath.equals(newBack)) {
                throw new IllegalArgumentException("选中的卡片含有不同的照片，为避免丢失照片已取消合并。请先把照片集中到一张卡或取消部分选择。");
            }
        }

        List<String> orphanCandidatePhotos = new ArrayList<String>();
        List<QsoItem> mergedExtras = new ArrayList<QsoItem>(getExtraQsos(keepId));
        // 去重基准包含主卡通联本身
        List<QslCard> bases = new ArrayList<QslCard>();
        bases.add(keep);
        for (QsoItem q : mergedExtras) bases.add(q.toViewCard(keep.callsign));

        boolean mergedSent = keep.sent, mergedDone = keep.done;
        long earliestSentAt = keep.sentAt;

        d.beginTransaction();
        try {
            for (QslCard o : others) {
                mergedSent = mergedSent || o.sent;
                mergedDone = mergedDone || o.done;
                if (o.sent && o.sentAt > 0 && (earliestSentAt <= 0 || o.sentAt < earliestSentAt)) {
                    earliestSentAt = o.sentAt;
                }
                appendUniqueQso(bases, mergedExtras, QsoItem.fromMainCard(o), keep.callsign);
                List<QsoItem> sub = getExtraQsos(o.id);
                for (QsoItem sq : sub) {
                    appendUniqueQso(bases, mergedExtras, sq, keep.callsign);
                }
                d.delete("cards", "id = ?", new String[]{String.valueOf(o.id)});
                d.delete("card_qsos", "card_id = ?", new String[]{String.valueOf(o.id)});
                if (nonEmpty(o.frontPath)) orphanCandidatePhotos.add(o.frontPath);
                if (nonEmpty(o.backPath)) orphanCandidatePhotos.add(o.backPath);
            }

            keep.frontPath = newFront;
            keep.backPath = newBack;
            if (keep.type == 1) {
                keep.sent = mergedSent || mergedDone;
                keep.done = mergedDone;
                keep.sentAt = keep.sent ? (earliestSentAt > 0 ? earliestSentAt : System.currentTimeMillis()) : 0;
            }
            ContentValues kv = values(keep);
            kv.put("updated", System.currentTimeMillis());
            d.update("cards", kv, "id = ?", new String[]{String.valueOf(keep.id)});

            d.delete("card_qsos", "card_id = ?", new String[]{String.valueOf(keep.id)});
            for (QsoItem q : mergedExtras) {
                q.cardId = keep.id;
                d.insertOrThrow("card_qsos", null, extraValues(q));
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }

        // 事务提交后再按引用计数清理照片：此时所有借用/主卡照片都被 keep 引用，绝不会删错
        for (String pth : orphanCandidatePhotos) {
            deletePhotoIfUnreferenced(pth);
        }
    }

    private static void appendUniqueQso(List<QslCard> bases, List<QsoItem> target, QsoItem q, String call) {
        if (q == null) return;
        QslCard view = q.toViewCard(call);
        for (QslCard base : bases) {
            if (isSameQso(base, view)) return;
        }
        target.add(q.copy());
        bases.add(view);
    }

    private static boolean nonEmpty(String s) {
        return s != null && !s.isEmpty();
    }

    private static String firstNonEmptyFront(List<QslCard> list) {
        for (QslCard c : list) if (nonEmpty(c.frontPath)) return c.frontPath;
        return null;
    }

    private static String firstNonEmptyBack(List<QslCard> list) {
        for (QslCard c : list) if (nonEmpty(c.backPath)) return c.backPath;
        return null;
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
        v.put("time_on", c.timeOn == null ? "" : c.timeOn);
        v.put("rst_sent", c.rstSent == null ? "" : c.rstSent);
        v.put("rst_rcvd", c.rstRcvd == null ? "" : c.rstRcvd);
        v.put("gridsquare", c.gridsquare == null ? "" : c.gridsquare);
        v.put("qth", c.qth == null ? "" : c.qth);
        v.put("my_callsign", c.myCallsign == null ? "" : c.myCallsign);
        v.put("my_grid", c.myGrid == null ? "" : c.myGrid);
        v.put("submode", c.submode == null ? "" : c.submode);
        v.put("power", c.power == null ? "" : c.power);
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
        card.timeOn = str(c, "time_on");
        card.rstSent = str(c, "rst_sent");
        card.rstRcvd = str(c, "rst_rcvd");
        card.gridsquare = str(c, "gridsquare");
        card.qth = str(c, "qth");
        card.myCallsign = str(c, "my_callsign");
        card.myGrid = str(c, "my_grid");
        card.submode = str(c, "submode");
        card.power = str(c, "power");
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
