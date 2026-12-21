package com.miftah.keyboard;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** A keyboard layout read from a plain text file (assets/layouts or imported by the user). */
public class LayoutDef {
    public static class KeyDef {
        public String base, shift;
        public List<String> alts = new ArrayList<>();
    }
    public String lang = "", group = "", id = "", name = "", shortName = "", comma = ",", period = ".";
    public boolean latin = true, pinyin = false, custom = false;
    public String fileName = "";
    /** v2.28: the layout's own Shift level as a symbols strip above the letters (empty = no strip). */
    public String strip = "";
    public List<List<KeyDef>> rows = new ArrayList<>();

    private static java.util.List<String> splitAlts(String a) {
        java.util.List<String> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); ) {
            int cp = a.codePointAt(i);
            out.add(new String(Character.toChars(cp)));
            i += Character.charCount(cp);
        }
        return out;
    }

    public static LayoutDef parse(String text) {
        LayoutDef d = new LayoutDef();
        boolean body = false;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (!body) {
                if (line.equals("---")) { body = true; continue; }
                int i = line.indexOf(':');
                if (i < 0) continue;
                String k = line.substring(0, i).trim(), v = line.substring(i + 1).trim();
                switch (k) {
                    case "id": d.id = v; break;
                    case "name": d.name = v; break;
                    case "group": d.group = v; break;
                    case "short": d.shortName = v; break;
                    case "latin": d.latin = v.equals("true"); break;
                    case "pinyin": d.pinyin = v.equals("true"); break;
                    case "comma": d.comma = v; break;
                    case "period": d.period = v; break;
                    case "strip": d.strip = v; break;
                    default: break;
                }
            } else {
                List<KeyDef> row = new ArrayList<>();
                for (String tok : line.split("\\s+")) {
                    KeyDef k = new KeyDef();
                    int slash = tok.indexOf('/', 1 > tok.length() ? 0 : tok.offsetByCodePoints(0, 1));
                    String base = tok, shift = "", alts = "";
                    if (slash >= 0) {
                        base = tok.substring(0, slash);
                        String rest = tok.substring(slash + 1);
                        // v2.34: "\:" is the only escape in this grammar - it means the shift
                        // character IS a colon, which the ':' separator could not express.
                        // No layout uses a backslash at the start of a shift field, so nothing
                        // that already exists changes meaning.
                        if (rest.startsWith("\\:")) {
                            shift = ":";
                            alts = rest.substring(2);
                            k.base = base; k.shift = shift; k.alts = splitAlts(alts);
                            row.add(k);
                            continue;
                        }
                        int colon = rest.indexOf(':');
                        if (colon >= 0) { shift = rest.substring(0, colon); alts = rest.substring(colon + 1); }
                        else shift = rest;
                    } else {
                        int colon = tok.indexOf(':', tok.offsetByCodePoints(0, 1));
                        if (colon >= 0) { base = tok.substring(0, colon); alts = tok.substring(colon + 1); }
                    }
                    if (base.isEmpty()) continue;
                    k.base = base;
                    k.shift = shift.isEmpty() ? (d.latin ? base.toUpperCase() : base) : shift;
                    for (int i = 0; i < alts.length(); ) {
                        int cp = alts.codePointAt(i);
                        k.alts.add(new String(Character.toChars(cp)));
                        i += Character.charCount(cp);
                    }
                    row.add(k);
                }
                if (!row.isEmpty()) d.rows.add(row);
            }
        }
        if (d.id.isEmpty() || d.rows.isEmpty()) return null;
        if (d.name.isEmpty()) d.name = d.id;
        d.lang = d.id.indexOf('-') > 0 ? d.id.substring(0, d.id.indexOf('-')) : d.id;
        if (d.group.isEmpty()) d.group = d.name;
        if (d.shortName.isEmpty()) d.shortName = d.id.toUpperCase();
        return d;
    }

    private static String readAll(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String l;
        while ((l = r.readLine()) != null) sb.append(l).append('\n');
        r.close();
        return sb.toString();
    }

    public static List<LayoutDef> all(Context c) {
        List<LayoutDef> out = new ArrayList<>();
        try {
            String[] names = c.getAssets().list("layouts");
            if (names != null) for (String n : names) {
                LayoutDef d = parse(readAll(c.getAssets().open("layouts/" + n)));
                if (d != null) { d.fileName = n; out.add(d); }
            }
        } catch (Exception ignored) { }
        File dir = new File(c.getFilesDir(), "layouts");
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) {
            try {
                LayoutDef d = parse(readAll(new java.io.FileInputStream(f)));
                if (d != null) {
                    d.custom = true; d.fileName = f.getName();
                    out.removeIf(x -> x.id.equals(d.id));
                    out.add(d);
                }
            } catch (Exception ignored) { }
        }
        // stable, friendly order
        String[] order = {"ar", "en", "fr", "de", "zh", "es", "it", "pt", "tr", "ru", "fa", "el", "he", "uk", "pl", "nl", "id", "ur"};
        out.sort((a, b) -> {
            int ia = idx(order, a.lang), ib = idx(order, b.lang);
            if (ia != ib) return ia - ib;
            if (ia == 100 && !a.lang.equals(b.lang)) return a.lang.compareTo(b.lang);
            boolean ba = a.id.equals(a.lang), bb = b.id.equals(b.lang);
            if (ba != bb) return ba ? -1 : 1;
            return a.name.compareTo(b.name);
        });
        return out;
    }
    private static int idx(String[] o, String id) {
        for (int i = 0; i < o.length; i++) if (o[i].equals(id)) return i;
        return 100;
    }
    public static List<LayoutDef> variantsOf(Context c, String lang) {
        List<LayoutDef> out = new ArrayList<>();
        for (LayoutDef d : all(c)) if (d.lang.equals(lang)) out.add(d);
        return out;
    }
    /** One entry per enabled language, using the variant picked for it (variant_<lang> pref). */
    public static List<LayoutDef> enabled(Context c) {
        List<LayoutDef> all = all(c), out = new ArrayList<>();
        String csv = "," + Prefs.langs(c) + ",";
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (LayoutDef d : all) {
            if (seen.contains(d.lang)) continue;
            if (!csv.contains("," + d.lang + ",") && !csv.contains("," + d.id + ",")) continue;
            seen.add(d.lang);
            String want = Prefs.sp(c).getString("variant_" + d.lang, d.lang);
            LayoutDef pick = null, base = null;
            for (LayoutDef v : all) if (v.lang.equals(d.lang)) { if (v.id.equals(want)) pick = v; if (base == null) base = v; }
            out.add(pick != null ? pick : base);
        }
        if (out.isEmpty() && !all.isEmpty()) out.add(all.get(0));
        return out;
    }
    public static final String SAMPLE =
        "# مثال لملف لغة. الأسطر اللي بتبدأ بـ # تعليقات.\n" +
        "id: uk\n" +
        "name: Українська\n" +
        "short: UK\n" +
        "latin: false\n" +
        "comma: ,\n" +
        "period: .\n" +
        "---\n" +
        "# كل سطر = صف مفاتيح بالترتيب من الشمال لليمين.\n" +
        "# المفتاح: حرف/حرف_مع_الشيفت:بدائل_الضغط_الطويل\n" +
        "й/Й ц/Ц у/У к/К е/Е н/Н г/Г ш/Ш щ/Щ з/З х/Х ї/Ї\n" +
        "ф/Ф і/І в/В а/А п/П р/Р о/О л/Л д/Д ж/Ж є/Є\n" +
        "я/Я ч/Ч с/С м/М и/И т/Т ь/Ь б/Б ю/Ю ґ/Ґ\n";
}
