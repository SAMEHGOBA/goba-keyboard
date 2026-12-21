package com.miftah.keyboard;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Offline emoji search by name (English + Arabic keywords from Unicode CLDR). */
public class EmojiNames {
    private static volatile Map<String, List<String>> idx = null;
    private static volatile boolean loading = false;

    public static void load(final Context c) {
        if (idx != null || loading) return;
        loading = true;
        new Thread(() -> {
            Map<String, List<String>> m = new HashMap<>();
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("emoji_names.txt"), "UTF-8"));
                String line;
                while ((line = r.readLine()) != null) {
                    int t = line.indexOf('\t');
                    if (t < 0) continue;
                    String e = line.substring(0, t);
                    for (String k : line.substring(t + 1).split("\\|")) {
                        if (k.isEmpty()) continue;
                        List<String> l = m.get(k);
                        if (l == null) { l = new ArrayList<>(); m.put(k, l); }
                        if (!l.contains(e)) l.add(e);
                    }
                }
                r.close();
            } catch (Exception ignored) { }
            idx = m; loading = false;
        }).start();
    }

    public static List<String> search(String q, int max) {
        List<String> out = new ArrayList<>();
        Map<String, List<String>> m = idx;
        if (m == null || q == null) return out;
        q = q.toLowerCase().trim();
        if (q.length() < 2) return out;
        List<String> ex = m.get(q);
        if (ex != null) for (String e : ex) { if (!out.contains(e)) out.add(e); if (out.size() >= max) return out; }
        if (q.length() >= 3) {
            for (Map.Entry<String, List<String>> en : m.entrySet()) {
                if (en.getKey().startsWith(q)) for (String e : en.getValue()) { if (!out.contains(e)) out.add(e); if (out.size() >= max) return out; }
            }
        }
        return out;
    }
}
