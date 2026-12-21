package com.miftah.keyboard;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Small offline pinyin dictionary (words + characters ranked by frequency). */
public class Pinyin {
    private static volatile TreeMap<String, String[]> map;
    private static boolean loading;

    public static synchronized void preload(final Context c) {
        if (map != null || loading) return;
        loading = true;
        new Thread(() -> {
            TreeMap<String, String[]> m = new TreeMap<>();
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("pinyin.txt"), "UTF-8"));
                String l;
                while ((l = r.readLine()) != null) {
                    int i = l.indexOf(' ');
                    if (i > 0) m.put(l.substring(0, i), l.substring(i + 1).split(" "));
                }
                r.close();
            } catch (Exception ignored) { }
            map = m;
        }).start();
    }
    public static boolean hasPrefix(String code) {
        TreeMap<String, String[]> m = map;
        if (m == null) return false;
        String k = m.ceilingKey(code);
        return k != null && k.startsWith(code);
    }
    public static boolean ready() { return map != null; }

    public static List<String> candidates(String code, int max) {
        List<String> out = new ArrayList<>();
        TreeMap<String, String[]> m = map;
        if (m == null || code.isEmpty()) return out;
        String[] exact = m.get(code);
        if (exact != null) for (String s : exact) if (!out.contains(s)) out.add(s);
        // longer syllable strings that start with what was typed (e.g. "niha" -> 你好)
        int budget = 400;
        List<Map.Entry<String, String[]>> more = new ArrayList<>();
        for (Map.Entry<String, String[]> e : m.subMap(code, true, code + '\uffff', true).entrySet()) {
            if (e.getKey().equals(code)) continue;
            more.add(e);
            if (--budget <= 0) break;
        }
        more.sort((a, b) -> a.getKey().length() - b.getKey().length());
        for (Map.Entry<String, String[]> e : more) {
            for (String s : e.getValue()) { if (!out.contains(s)) out.add(s); break; }
            if (out.size() >= max) break;
        }
        // fall back: shorter prefix (first syllable) so something is always offered
        if (out.isEmpty()) {
            for (int n = code.length() - 1; n >= 1 && out.isEmpty(); n--) {
                String[] e = m.get(code.substring(0, n));
                if (e != null) for (String s : e) out.add(s);
            }
        }
        return out.size() > max ? out.subList(0, max) : out;
    }
    /** Length of the longest typed prefix that has an exact entry (used to commit part of the buffer). */
    public static int exactPrefixLen(String code) {
        TreeMap<String, String[]> m = map;
        if (m == null) return 0;
        for (int n = code.length(); n >= 1; n--) if (m.containsKey(code.substring(0, n))) return n;
        return 0;
    }
}
