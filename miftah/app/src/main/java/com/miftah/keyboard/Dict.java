package com.miftah.keyboard;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Built-in word lists (most frequent words per language) used for completion suggestions. */
public class Dict {
    private static final Map<String, String[]> cache = new HashMap<>();
    private static final java.util.Set<String> loading = new java.util.HashSet<>();

    public static void load(final Context c, final String id) {
        synchronized (cache) {
            if (cache.containsKey(id) || loading.contains(id)) return;
            loading.add(id);
        }
        new Thread(() -> {
            List<String> l = new ArrayList<>();
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("dict/" + id + ".txt"), "UTF-8"));
                String s;
                while ((s = r.readLine()) != null) if (!s.isEmpty()) l.add(s);
                r.close();
            } catch (Exception ignored) { }
            synchronized (cache) { cache.put(id, l.toArray(new String[0])); loading.remove(id); }
        }).start();
    }

    private static String strip(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 0x064B && ch <= 0x065F || ch == 0x0640) continue;
            sb.append(ch);
        }
        return sb.toString();
    }

    public static List<String> prefix(String id, String typed, int max) {
        List<String> out = new ArrayList<>();
        String[] words;
        synchronized (cache) { words = cache.get(id); }
        if (words == null || typed.isEmpty()) return out;
        String p = strip(typed).toLowerCase();
        if (p.isEmpty()) return out;
        boolean cap = Character.isUpperCase(typed.codePointAt(0));
        boolean allCap = typed.length() > 1 && typed.equals(typed.toUpperCase()) && !typed.equals(typed.toLowerCase());
        for (String w : words) {
            if (w.length() > p.length() && w.startsWith(p)) {
                String o = w;
                if (allCap) o = w.toUpperCase();
                else if (cap) o = w.substring(0, 1).toUpperCase() + w.substring(1);
                if (!out.contains(o)) out.add(o);
                if (out.size() >= max) break;
            }
        }
        return out;
    }
}
