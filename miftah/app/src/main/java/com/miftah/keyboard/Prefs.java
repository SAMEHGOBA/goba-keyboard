package com.miftah.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** All settings live in app-private SharedPreferences. Nothing leaves the device. */
public class Prefs {
    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("miftah", Context.MODE_PRIVATE);
    }
    public static String langs(Context c) { return sp(c).getString("langs", "ar,en"); }
    public static String curLang(Context c) { return sp(c).getString("cur_lang", "ar"); }
    public static int theme(Context c) { return sp(c).getInt("theme", 0); }
    public static boolean landscape(Context c) { return c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE; }
    public static int heightPct(Context c) { return sp(c).getInt(landscape(c) ? "height_pct_l" : "height_pct_p", sp(c).getInt("height_pct", 100)); }
    public static int widthPct(Context c) { return sp(c).getInt(landscape(c) ? "width_pct_l" : "width_pct_p", 100); }
    public static void setSize(Context c, boolean land, Integer h, Integer w) {
        SharedPreferences.Editor e = sp(c).edit();
        if (h != null) e.putInt(land ? "height_pct_l" : "height_pct_p", h);
        if (w != null) e.putInt(land ? "width_pct_l" : "width_pct_p", w);
        e.apply();
    }
    public static int longPressMs(Context c) { return sp(c).getInt("longpress_ms", 360); }
    /** v2.38: «حجم الحروف» as a percentage of the normal glyph size; the keys never change. */
    public static int labelPct(Context c) { return sp(c).getInt("label_scale", 100); }
    public static float labelScale(Context c) { return Math.max(85, Math.min(130, labelPct(c))) / 100f; }
    public static boolean dblSpace(Context c) { return sp(c).getBoolean("dbl_space", true); }
    public static int hapticMs(Context c) { return sp(c).getInt("haptic_ms", 0); }
    public static int haptic(Context c) { return sp(c).getInt("haptic", 1); }
    public static int sound(Context c) { return sp(c).getInt("sound", 0); }
    public static int soundVol(Context c) { return sp(c).getInt("sound_vol", 50); }
    public static boolean numberRow(Context c) { return sp(c).getBoolean("number_row", true); }
    public static boolean arrowRow(Context c) { return sp(c).getBoolean("arrow_row", true); }
    public static boolean arabicDigits(Context c) { return sp(c).getBoolean("arabic_digits", false); }
    public static boolean preview(Context c) { return sp(c).getBoolean("preview", true); }
    public static boolean autoCap(Context c) { return sp(c).getBoolean("autocap", true); }
    public static boolean suggestBar(Context c) { return sp(c).getBoolean("suggest_bar", true); }
    public static String voiceLang(Context c) { return sp(c).getString("voice_lang", ""); }
    public static int voiceMode(Context c) { return sp(c).getInt("voice_mode", 0); }
    public static boolean voiceCont(Context c) { return sp(c).getBoolean("voice_cont", true); }
    public static boolean voiceOffline(Context c) { return sp(c).getBoolean("voice_offline", false); }
    public static java.util.Set<String> imgPins(Context c) {
        return new java.util.HashSet<>(sp(c).getStringSet("clip_img_pins", new java.util.HashSet<String>()));
    }
    /** Returns the new pinned state. */
    public static boolean toggleImgPin(Context c, String name) {
        java.util.Set<String> s = imgPins(c);
        boolean pinned = !s.contains(name);
        if (pinned) s.add(name); else s.remove(name);
        sp(c).edit().putStringSet("clip_img_pins", s).apply();
        return pinned;
    }
    public static boolean learn(Context c) { return sp(c).getBoolean("learn", true); }
    public static String keyFont(Context c) { return sp(c).getString("key_font", ""); }
    public static String emojiFont(Context c) { return sp(c).getString("emoji_font", ""); }
    public static long retentionMs(Context c) { return Math.max(0L, sp(c).getLong("retention_ms", 0L)); }
    public static int oneHand(Context c) { return sp(c).getInt("one_hand", 0); }
    public static int fancyStyle(Context c) { return sp(c).getInt("fancy_style", 0); }

    public static List<String[]> snippets(Context c) {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("snippets", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new String[]{o.getString("a"), o.getString("t")});
            }
        } catch (Exception ignored) { }
        return out;
    }
    public static void saveSnippets(Context c, List<String[]> l) {
        JSONArray a = new JSONArray();
        try {
            for (String[] s : l) {
                JSONObject o = new JSONObject();
                o.put("a", s[0]);
                o.put("t", s[1]);
                a.put(o);
            }
        } catch (Exception ignored) { }
        sp(c).edit().putString("snippets", a.toString()).apply();
    }
    public static List<String> recents(Context c) {
        List<String> l = new ArrayList<>();
        String s = sp(c).getString("recent_emoji", "");
        if (!s.isEmpty()) for (String x : s.split(" ")) if (!x.isEmpty()) l.add(x);
        return l;
    }
    public static void addRecent(Context c, String e) {
        List<String> l = recents(c);
        l.remove(e);
        l.add(0, e);
        while (l.size() > 40) l.remove(l.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String x : l) sb.append(x).append(' ');
        sp(c).edit().putString("recent_emoji", sb.toString().trim()).apply();
    }
}
