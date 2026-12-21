package com.miftah.keyboard;

import android.content.Context;
import android.graphics.Typeface;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FontUtil {
    public static final String[] SYSTEM_FAMILIES = {"sans-serif", "sans-serif-medium", "sans-serif-condensed", "serif", "monospace", "casual", "cursive"};

    public static File fontDir(Context c) { File d = new File(c.getFilesDir(), "fonts"); d.mkdirs(); return d; }
    public static File emojiDir(Context c) { File d = new File(c.getFilesDir(), "emojifonts"); d.mkdirs(); return d; }

    /** spec: "" default | "fam:<family>" | "sys:<file in /system/fonts>" | "file:<imported name>" */
    public static Typeface load(Context c, String spec, boolean emoji) {
        try {
            if (spec == null || spec.isEmpty()) return null;
            if (spec.startsWith("fam:")) return Typeface.create(spec.substring(4), Typeface.NORMAL);
            if (spec.startsWith("sys:")) return Typeface.createFromFile(new File("/system/fonts", spec.substring(4)));
            if (spec.startsWith("file:")) {
                File f = new File(emoji ? emojiDir(c) : fontDir(c), spec.substring(5));
                if (f.exists()) return Typeface.createFromFile(f);
            }
        } catch (Throwable ignored) { }
        return null;
    }
    public static List<String> systemFontFiles() {
        List<String> out = new ArrayList<>();
        File[] fs = new File("/system/fonts").listFiles();
        if (fs != null) {
            String[] names = new String[fs.length];
            for (int i = 0; i < fs.length; i++) names[i] = fs[i].getName();
            Arrays.sort(names);
            for (String n : names) {
                String l = n.toLowerCase();
                if ((l.endsWith(".ttf") || l.endsWith(".otf")) && !l.contains("emoji") && !l.contains("symbols")) out.add(n);
            }
        }
        return out;
    }
    public static List<String> imported(Context c, boolean emoji) {
        List<String> out = new ArrayList<>();
        File[] fs = (emoji ? emojiDir(c) : fontDir(c)).listFiles();
        if (fs != null) for (File f : fs) out.add(f.getName());
        java.util.Collections.sort(out);
        return out;
    }
}
