package com.miftah.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Export / import of settings, and import of word lists and shortcuts from plain text files.
 *
 * v2.35: a settings file carries only the keys Portable names (an allow-list), never the
 * whole preference store. Clipboard text, image files, reminder times and the shortcut
 * list are left out and are refused on import even when an older file still has them.
 */
public class Backup {
    public static String export(Context c, boolean words, boolean clips, boolean layouts, boolean snippets) throws Exception {
        try { return exportInner(c, words, clips, layouts, snippets); }
        catch (Exception e) { Diag.op(c, "export", 0, 0, false); throw e; }
    }

    private static String exportInner(Context c, boolean words, boolean clips, boolean layouts, boolean snippets) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "miftah");
        root.put("version", 2);
        Diag.crumbNow(c, "export start");
        JSONObject prefs = new JSONObject();
        int written = 0, held = 0;
        for (Map.Entry<String, ?> e : Prefs.sp(c).getAll().entrySet()) {
            Object v = e.getValue();
            if (!Portable.exports(e.getKey(), v)) { held++; continue; }
            JSONObject o = new JSONObject();
            if (v instanceof Boolean) { o.put("t", "b"); o.put("v", v); }
            else if (v instanceof Integer) { o.put("t", "i"); o.put("v", v); }
            else if (v instanceof Long) { o.put("t", "l"); o.put("v", v); }
            else if (v instanceof String) { o.put("t", "s"); o.put("v", v); }
            else continue;
            prefs.put(e.getKey(), o);
            written++;
        }
        root.put("prefs", prefs);
        Diag.op(c, "export", written, held, true);
        if (snippets) {
            JSONArray a = new JSONArray();
            for (String[] q : Prefs.snippets(c)) if (q[0] != null && q[1] != null) a.put(new JSONArray().put(q[0]).put(q[1]));
            if (a.length() > 0) root.put("snippets", a);
        }
        if (words) {
            JSONArray a = new JSONArray();
            for (String[] w : Store.get(c).allWords()) a.put(new JSONArray().put(w[0]).put(Integer.parseInt(w[1])));
            root.put("words", a);
            JSONArray pr = new JSONArray();
            for (String[] p : Store.get(c).allPairs(8000)) pr.put(new JSONArray().put(p[0]).put(p[1]).put(Integer.parseInt(p[2])));
            root.put("pairs", pr);
        }
        if (clips) {
            JSONArray a = new JSONArray();
            int skipped = 0;
            for (Store.Clip k : Store.get(c).clips())
                if (k.pinned && !Safe.blockedSource(k.src) && !Safe.looksSecret(k.text)) a.put(k.text);
                else if (k.pinned) skipped++;
            if (skipped > 0) Diag.crumbNow(c, "secret clip skipped");
            root.put("pinned_clips", a);
        }
        if (layouts) {
            JSONObject l = new JSONObject();
            File[] fs = new File(c.getFilesDir(), "layouts").listFiles();
            if (fs != null) for (File f : fs) {
                BufferedReader r = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String s;
                while ((s = r.readLine()) != null) sb.append(s).append('\n');
                r.close();
                l.put(f.getName(), sb.toString());
            }
            root.put("layouts", l);
        }
        return root.toString(2);
    }

    public static String importSettings(Context c, String json) throws Exception {
        try { return importInner(c, json); }
        catch (Exception e) { Diag.op(c, "import", 0, 0, false); throw e; }
    }

    private static String importInner(Context c, String json) throws Exception {
        Diag.crumbNow(c, "import start");
        JSONObject root = new JSONObject(json);
        if (!"miftah".equals(root.optString("app"))) throw new Exception("not a Miftah file");
        int n = 0, w = 0, k = 0, l = 0, refused = 0, added = 0;
        JSONObject prefs = root.optJSONObject("prefs");
        if (prefs != null) {
            SharedPreferences.Editor ed = Prefs.sp(c).edit();
            java.util.Iterator<String> it = prefs.keys();
            while (it.hasNext()) {
                String key = it.next();
                JSONObject o = prefs.getJSONObject(key);
                // refuse anything outside the allow-list, old files included
                if (Portable.classify(key) != Portable.ALLOW) { refused++; continue; }
                switch (o.getString("t")) {
                    case "b": if (!Portable.valueOk(key, o.getBoolean("v"))) { refused++; continue; } ed.putBoolean(key, o.getBoolean("v")); break;
                    case "i": ed.putInt(key, o.getInt("v")); break;
                    case "l": ed.putLong(key, o.getLong("v")); break;
                    case "s": if (!Portable.valueOk(key, o.getString("v"))) { refused++; continue; } ed.putString(key, o.getString("v")); break;
                    default: refused++; continue;
                }
                n++;
            }
            ed.apply();
        }
        // shortcuts only ever arrive in a file the user asked to include them in
        JSONArray snips = root.optJSONArray("snippets");
        if (snips != null) {
            List<String[]> sn = Prefs.snippets(c);
            for (int i = 0; i < snips.length() && i < 5000; i++) {
                JSONArray p = snips.optJSONArray(i);
                if (p == null || p.length() < 2) continue;
                String a = p.optString(0, ""), b = p.optString(1, "");
                if (a.isEmpty() || b.isEmpty()) continue;
                sn.removeIf(q -> q[0].equals(a));
                sn.add(new String[]{a, b}); added++;
            }
            Prefs.saveSnippets(c, sn);
        }
        JSONArray words = root.optJSONArray("words");
        if (words != null) for (int i = 0; i < words.length() && i < 50000; i++) {
            JSONArray p = words.getJSONArray(i);
            Store.get(c).learnBulk(p.getString(0), Math.max(1, p.getInt(1)));
            w++;
        }
        int pc = 0;
        JSONArray pairs = root.optJSONArray("pairs");
        if (pairs != null) for (int i = 0; i < pairs.length() && i < 20000; i++) {
            JSONArray p = pairs.getJSONArray(i);
            Store.get(c).learnPairBulk(p.getString(0), p.getString(1), Math.max(1, p.getInt(2)));
            pc++;
        }
        JSONArray clips = root.optJSONArray("pinned_clips");
        if (clips != null) for (int i = 0; i < clips.length(); i++) {
            Store.get(c).addClip(clips.getString(i));
            for (Store.Clip x : Store.get(c).clips()) if (x.text.equals(clips.getString(i))) Store.get(c).setPinned(x.id, true);
            k++;
        }
        JSONObject lay = root.optJSONObject("layouts");
        if (lay != null) {
            File dir = new File(c.getFilesDir(), "layouts"); dir.mkdirs();
            java.util.Iterator<String> it = lay.keys();
            while (it.hasNext()) {
                String name = new File(it.next()).getName();
                String text = lay.getString(name);
                if (LayoutDef.parse(text) == null) continue;
                FileOutputStream fo = new FileOutputStream(new File(dir, name));
                fo.write(text.getBytes("UTF-8")); fo.close();
                l++;
            }
        }
        Diag.op(c, "import", n, refused, true);
        return "تم: " + n + " إعداد، " + w + " كلمة، " + pc + " زوج كلمات، " + k + " منسوخ مثبّت، " + l + " لغة مضافة"
            + (added > 0 ? "، " + added + " اختصار" : "")
            + (refused > 0 ? " (اتجاهل " + refused + " حقل خاص مش بيتنقل)" : "") + ".";
    }

    /** Plain word list, TSV (shortcut, phrase), CSV, Gboard dictionary.txt, or a .zip containing one. */
    public static String importWords(Context c, InputStream in, String name) throws Exception {
        byte[] data = readAll(in, 20 * 1024 * 1024);
        String lname = name.toLowerCase();
        if (lname.endsWith(".zip") || (data.length > 3 && data[0] == 'P' && data[1] == 'K')) {
            ZipInputStream z = new ZipInputStream(new java.io.ByteArrayInputStream(data));
            ZipEntry e; byte[] found = null;
            while ((e = z.getNextEntry()) != null) {
                String en = e.getName().toLowerCase();
                if (!e.isDirectory() && (en.endsWith(".txt") || en.endsWith(".csv") || en.endsWith(".tsv"))) { found = readAll(z, 20 * 1024 * 1024); break; }
            }
            if (found == null) throw new Exception("no text inside zip");
            data = found;
            if (lname.endsWith(".zip")) lname = "x.txt";
        }
        String text = new String(data, "UTF-8");
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        boolean csv = lname.endsWith(".csv");
        int words = 0, snips = 0, skipped = 0;
        List<String[]> sn = Prefs.snippets(c);
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts;
            if (line.indexOf('\t') >= 0) parts = line.split("\t");
            else if (csv && line.indexOf(',') > 0) parts = line.split(",", 2);
            else parts = new String[]{line};
            if (parts.length >= 2) {
                String a = parts[0].trim(), b = parts[1].trim();
                if (a.isEmpty() || b.isEmpty()) { if (!b.isEmpty() && b.indexOf(' ') < 0) { Store.get(c).learnBulk(b, 3); words++; } else skipped++; continue; }
                if (a.equals(b)) { if (a.indexOf(' ') < 0) { Store.get(c).learnBulk(a, 3); words++; } else skipped++; continue; }
                if (a.indexOf(' ') >= 0) { skipped++; continue; }
                final String fa = a;
                sn.removeIf(q -> q[0].equals(fa));
                sn.add(new String[]{a, b}); snips++;
            } else {
                String[] t = line.split("\\s+");
                if (t.length == 1) { Store.get(c).learnBulk(t[0], 3); words++; }
                else if (t.length == 2 && t[1].matches("\\d+")) { Store.get(c).learnBulk(t[0], Math.min(50, Math.max(1, Integer.parseInt(t[1])))); words++; }
                else skipped++;
            }
            if (words + snips > 60000) break;
        }
        Prefs.saveSnippets(c, sn);
        return "اتضاف " + words + " كلمة و" + snips + " اختصار" + (skipped > 0 ? " (اتجاهل " + skipped + " سطر مش مفهوم)" : "") + ".";
    }

    private static byte[] readAll(InputStream in, int max) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); if (bo.size() > max) throw new Exception("too big"); }
        return bo.toByteArray();
    }
}
