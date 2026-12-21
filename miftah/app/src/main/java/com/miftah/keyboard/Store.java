package com.miftah.keyboard;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Local SQLite: clipboard history and learned words. Private to the app, never uploaded. */
public class Store extends SQLiteOpenHelper {
    public static class Clip { public long id; public String text; public long ts; public boolean pinned; public long ord; public int n = 1; public String src = ""; }
    private static Store inst;
    public static synchronized Store get(Context c) {
        if (inst == null) inst = new Store(c.getApplicationContext());
        return inst;
    }
    private Store(Context c) { super(c, "miftah.db", null, 5); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE clips(id INTEGER PRIMARY KEY AUTOINCREMENT, t TEXT NOT NULL, ts INTEGER NOT NULL, pinned INTEGER NOT NULL DEFAULT 0, ord INTEGER NOT NULL DEFAULT 0, n INTEGER NOT NULL DEFAULT 1, ct INTEGER NOT NULL DEFAULT 0, src TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE TABLE words(w TEXT PRIMARY KEY, freq INTEGER NOT NULL, ts INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE pairs(a TEXT NOT NULL, b TEXT NOT NULL, freq INTEGER NOT NULL, PRIMARY KEY(a,b))");
        db.execSQL("CREATE TABLE hidden(w TEXT PRIMARY KEY, ts INTEGER NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {
        if (o < 2) db.execSQL("CREATE TABLE IF NOT EXISTS pairs(a TEXT NOT NULL, b TEXT NOT NULL, freq INTEGER NOT NULL, PRIMARY KEY(a,b))");
        if (o < 3) {
            db.execSQL("ALTER TABLE clips ADD COLUMN ord INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE clips SET ord = -ts");
        }
        if (o < 4) {
            // v2.21: how many times the same text was copied, and the clipboard's own timestamp so the
            // 1.5s poll does not count one copy again and again
            db.execSQL("ALTER TABLE clips ADD COLUMN n INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE clips ADD COLUMN ct INTEGER NOT NULL DEFAULT 0");
            db.execSQL("CREATE TABLE IF NOT EXISTS hidden(w TEXT PRIMARY KEY, ts INTEGER NOT NULL)");
        }
        if (o < 5) {
            // v2.29: the content authority a clip came from, when Android exposes one, so a backup can
            // refuse entries from a password manager or a banking app instead of guessing
            db.execSQL("ALTER TABLE clips ADD COLUMN src TEXT NOT NULL DEFAULT ''");
        }
    }

    public synchronized void addClip(String text) { addClip(text, 0); }

    /** v2.21: same text copied again keeps ONE row with a repeat count; the same clipboard entry seen
     *  again by the poll (same clipboard timestamp) is not counted twice. */
    public synchronized void addClip(String text, long clipTs) { addClip(text, clipTs, ""); }

    public synchronized void addClip(String text, long clipTs, String src) {
        if (text == null || text.trim().isEmpty() || text.length() > 20000) return;
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        Cursor c = db.rawQuery("SELECT id,ct,n FROM clips WHERE t=?", new String[]{text});
        if (c.moveToFirst()) {
            long id = c.getLong(0), oldCt = c.getLong(1);
            int n = c.getInt(2);
            c.close();
            if (clipTs != 0 && oldCt == clipTs) return; // the same copy, seen again
            ContentValues v = new ContentValues();
            v.put("ts", now); v.put("ord", -now); v.put("n", n + 1); v.put("ct", clipTs);
            db.update("clips", v, "id=?", new String[]{String.valueOf(id)});
        } else {
            c.close();
            ContentValues v = new ContentValues();
            v.put("t", text); v.put("ts", now); v.put("pinned", 0); v.put("ord", -now);
            v.put("n", 1); v.put("ct", clipTs); v.put("src", src == null ? "" : src);
            db.insert("clips", null, v);
        }
    }
    /** retentionMs <= 0 means keep until the user clears it. */
    public synchronized void purge(long retentionMs) {
        if (retentionMs <= 0) return;
        getWritableDatabase().delete("clips", "pinned=0 AND ts<?", new String[]{String.valueOf(System.currentTimeMillis() - retentionMs)});
    }
    public synchronized List<Clip> clips() {
        List<Clip> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,t,ts,pinned,ord,n,src FROM clips ORDER BY pinned DESC, ord ASC LIMIT 300", null);
        while (c.moveToNext()) {
            Clip k = new Clip();
            k.id = c.getLong(0); k.text = c.getString(1); k.ts = c.getLong(2); k.pinned = c.getInt(3) == 1; k.ord = c.getLong(4); k.n = c.getInt(5);
            k.src = c.getString(6) == null ? "" : c.getString(6);
            out.add(k);
        }
        c.close();
        return out;
    }
    public synchronized void setPinned(long id, boolean p) {
        ContentValues v = new ContentValues(); v.put("pinned", p ? 1 : 0);
        getWritableDatabase().update("clips", v, "id=?", new String[]{String.valueOf(id)});
    }
    public synchronized void deleteClip(long id) {
        getWritableDatabase().delete("clips", "id=?", new String[]{String.valueOf(id)});
    }
    public synchronized void updateClip(long id, String text) {
        ContentValues v = new ContentValues(); v.put("t", text);
        getWritableDatabase().update("clips", v, "id=?", new String[]{String.valueOf(id)});
    }
    public synchronized void insertPinned(String text) {
        ContentValues v = new ContentValues();
        long now = System.currentTimeMillis();
        v.put("t", text); v.put("ts", now); v.put("pinned", 1); v.put("ord", -now);
        getWritableDatabase().insert("clips", null, v);
    }
    /** Persist a manual display order (id list as currently shown). Keeps pinned-first grouping. */
    public synchronized void reorderClips(java.util.List<Long> newOrder) {
        List<Clip> cur = clips();
        if (cur.size() != newOrder.size()) return;
        java.util.Set<Long> curIds = new java.util.HashSet<>();
        List<Long> ords = new ArrayList<>();
        for (Clip k : cur) { curIds.add(k.id); ords.add(k.ord); }
        for (Long id : newOrder) if (!curIds.contains(id)) return;
        java.util.Collections.sort(ords);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (int i = 0; i < newOrder.size(); i++) {
                ContentValues v = new ContentValues(); v.put("ord", ords.get(i));
                db.update("clips", v, "id=?", new String[]{String.valueOf(newOrder.get(i))});
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    public synchronized void clearUnpinned() { getWritableDatabase().delete("clips", "pinned=0", null); }
    public synchronized int pinnedCount() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM clips WHERE pinned=1", null);
        int n = c.moveToFirst() ? c.getInt(0) : 0; c.close(); return n;
    }

    public synchronized void learn(String w) {
        if (w == null || w.length() < 2 || w.length() > 64) return;
        if (w.trim().isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        long now = System.currentTimeMillis();
        db.execSQL("UPDATE words SET freq=freq+1, ts=? WHERE w=?", new Object[]{now, w});
        Cursor c = db.rawQuery("SELECT 1 FROM words WHERE w=?", new String[]{w});
        boolean has = c.moveToFirst(); c.close();
        if (!has) { v.put("w", w); v.put("freq", 1); v.put("ts", now); db.insert("words", null, v); }
    }
    public synchronized List<String> suggest(String prefix, int max) {
        List<String> out = new ArrayList<>();
        if (prefix.isEmpty()) return out;
        String esc = prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        Cursor c = getReadableDatabase().rawQuery(
            "SELECT w FROM words WHERE w LIKE ? ESCAPE '\\' AND w<>? ORDER BY freq DESC, ts DESC LIMIT " + max,
            new String[]{esc + "%", prefix});
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }
    public synchronized void clearWords() { getWritableDatabase().delete("words", null, null); getWritableDatabase().delete("pairs", null, null); }

    /** v2.20: what to offer for the text being typed. Frequency first, recency as the tiebreak,
     *  and a bonus for the entry that matches the characters typed so far (and for an exact hit). */
    public synchronized List<String> suggestRanked(String prefix, int max) {
        List<String> out = new ArrayList<>();
        if (prefix == null || prefix.isEmpty() || max <= 0) return out;
        String esc = prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        final List<String> ws = new ArrayList<>();
        final List<Integer> fs = new ArrayList<>();
        final List<Long> ts = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
            "SELECT w,freq,ts FROM words WHERE w LIKE ? ESCAPE '\\' LIMIT 500",
            new String[]{esc + "%"});
        while (c.moveToNext()) { ws.add(c.getString(0)); fs.add(c.getInt(1)); ts.add(c.getLong(2)); }
        c.close();
        int n = ws.size();
        if (n == 0) return out;
        long now = System.currentTimeMillis();
        final long[] score = new long[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            String w = ws.get(i);
            long s = fs.get(i) * 10L;                                  // how often he typed it
            if (w.startsWith(prefix)) s += 30;                         // matches what he is typing now
            if (w.equals(prefix)) s += 50;                             // exactly what he typed
            long ageDays = Math.max(0, (now - ts.get(i)) / 86400000L);
            s += Math.max(0, 20 - Math.min(20, ageDays));              // recency, up to 20 points
            score[i] = s;
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> {
            if (score[a] != score[b]) return Long.compare(score[b], score[a]);
            return Long.compare(ts.get(b), ts.get(a));
        });
        for (int i = 0; i < n && out.size() < max; i++) out.add(ws.get(order[i]));
        return out;
    }

    /** v2.21: stop offering this exact string as a suggestion, and forget it if it was learned. */
    public synchronized void hide(String w) {
        if (w == null || w.trim().isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("w", w); v.put("ts", System.currentTimeMillis());
        db.insertWithOnConflict("hidden", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        deleteWord(w);
    }
    public synchronized java.util.Set<String> hiddenSet() {
        java.util.Set<String> s = new java.util.HashSet<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT w FROM hidden", null);
        while (c.moveToNext()) s.add(c.getString(0));
        c.close();
        return s;
    }
    public synchronized List<String> hiddenList() {
        List<String> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT w FROM hidden ORDER BY ts DESC LIMIT 500", null);
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }
    public synchronized void unhide(String w) {
        if (w == null || w.isEmpty()) return;
        getWritableDatabase().delete("hidden", "w=?", new String[]{w});
    }

    /** Everything learned, for the screen that shows and deletes it. */
    public synchronized List<String[]> learned(int max) {
        List<String[]> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT w,freq,ts FROM words ORDER BY freq DESC, ts DESC LIMIT " + max, null);
        while (c.moveToNext()) out.add(new String[]{c.getString(0), String.valueOf(c.getInt(1)), String.valueOf(c.getLong(2))});
        c.close();
        return out;
    }

    /** Forget one word or number, including the word pairs it took part in. */
    public synchronized void deleteWord(String w) {
        if (w == null || w.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.delete("words", "w=?", new String[]{w});
        db.delete("pairs", "a=? OR b=?", new String[]{w.toLowerCase(), w.toLowerCase()});
    }

    public synchronized void learnBulk(String w, int add) {
        if (w == null || w.length() < 2 || w.length() > 64) return;
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("UPDATE words SET freq=freq+? WHERE w=?", new Object[]{add, w});
        Cursor c = db.rawQuery("SELECT 1 FROM words WHERE w=?", new String[]{w});
        boolean has = c.moveToFirst(); c.close();
        if (!has) { ContentValues v = new ContentValues(); v.put("w", w); v.put("freq", add); v.put("ts", System.currentTimeMillis()); db.insert("words", null, v); }
    }
    public synchronized List<String[]> allWords() {
        List<String[]> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT w,freq FROM words ORDER BY freq DESC LIMIT 20000", null);
        while (c.moveToNext()) out.add(new String[]{c.getString(0), String.valueOf(c.getInt(1))});
        c.close();
        return out;
    }
    public synchronized void learnPair(String a, String b) {
        if (a == null || b == null || a.length() < 1 || b.length() < 2) return;
        a = a.toLowerCase(); b = b.toLowerCase();
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("UPDATE pairs SET freq=freq+1 WHERE a=? AND b=?", new Object[]{a, b});
        Cursor c = db.rawQuery("SELECT 1 FROM pairs WHERE a=? AND b=?", new String[]{a, b});
        boolean has = c.moveToFirst(); c.close();
        if (!has) { ContentValues v = new ContentValues(); v.put("a", a); v.put("b", b); v.put("freq", 1); db.insert("pairs", null, v); }
    }
    /** Bigram-boosted completion: words that followed [a] before and start with [prefix]. */
    public synchronized List<String> suggestAfter(String a, String prefix, int max) {
        List<String> out = new ArrayList<>();
        if (a == null || a.isEmpty() || prefix == null || prefix.isEmpty()) return out;
        String esc = prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        Cursor c = getReadableDatabase().rawQuery(
            "SELECT b FROM pairs WHERE a=? AND b LIKE ? ESCAPE '\\' AND b<>? ORDER BY freq DESC LIMIT " + max,
            new String[]{a.toLowerCase(), esc + "%", prefix});
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }
    /** Most used words, for when there is nothing better to suggest. */
    public synchronized List<String> topWords(int max) {
        List<String> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT w FROM words ORDER BY freq DESC, ts DESC LIMIT " + max, null);
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }
    public synchronized List<String[]> allPairs(int max) {
        List<String[]> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT a,b,freq FROM pairs ORDER BY freq DESC LIMIT " + max, null);
        while (c.moveToNext()) out.add(new String[]{c.getString(0), c.getString(1), String.valueOf(c.getInt(2))});
        c.close();
        return out;
    }
    public synchronized void learnPairBulk(String a, String b, int add) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return;
        a = a.toLowerCase(); b = b.toLowerCase();
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("UPDATE pairs SET freq=freq+? WHERE a=? AND b=?", new Object[]{add, a, b});
        Cursor c = db.rawQuery("SELECT 1 FROM pairs WHERE a=? AND b=?", new String[]{a, b});
        boolean has = c.moveToFirst(); c.close();
        if (!has) { ContentValues v = new ContentValues(); v.put("a", a); v.put("b", b); v.put("freq", add); db.insert("pairs", null, v); }
    }
    public synchronized List<String> nextWords(String a, int max) {
        List<String> out = new ArrayList<>();
        if (a == null || a.isEmpty()) return out;
        Cursor c = getReadableDatabase().rawQuery("SELECT b FROM pairs WHERE a=? ORDER BY freq DESC LIMIT " + max, new String[]{a.toLowerCase()});
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }
}
