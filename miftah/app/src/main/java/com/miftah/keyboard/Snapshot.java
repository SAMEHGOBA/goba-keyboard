package com.miftah.keyboard;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * v2.26: one ZIP that holds everything a person would want back after losing the phone:
 * the app itself, the settings in the format the app can import, and the words he taught it.
 * No keystore and no passwords go in here - the app has neither.
 */
public class Snapshot {

    public static String versionName(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "?" : pi.versionName;
        } catch (Throwable t) { return "?"; }
    }

    /** The name says which app, which version and which day, so ten of these stay tellable apart. */
    public static String fileName(Context c) {
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return "GobaKeyboard-v" + versionName(c) + "-" + date + ".zip";
    }

    public static File build(Context c) throws Exception {
        File dir = new File(c.getCacheDir(), "export");
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 600000L) f.delete();

        File zip = new File(dir, fileName(c));
        ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zip)));
        try {
            File apk = new File(c.getApplicationInfo().sourceDir);
            addFile(z, "app/" + apk.getName(), apk);
            addBytes(z, "settings.json", Backup.export(c, true, true, true, true).getBytes("UTF-8"));
            addBytes(z, "words.txt", wordsText(c).getBytes("UTF-8"));
            addBytes(z, "clips.txt", clipsText(c).getBytes("UTF-8"));
            addFonts(z, c);
            addBytes(z, "README.txt", readme(c).getBytes("UTF-8"));
        } finally {
            z.close();
        }
        return zip;
    }

    private static void addBytes(ZipOutputStream z, String name, byte[] data) throws Exception {
        ZipEntry e = new ZipEntry(name);
        e.setTime(System.currentTimeMillis());
        z.putNextEntry(e);
        z.write(data);
        z.closeEntry();
    }

    private static void addFile(ZipOutputStream z, String name, File f) throws Exception {
        ZipEntry e = new ZipEntry(name);
        e.setTime(f.lastModified());
        z.putNextEntry(e);
        BufferedInputStream in = new BufferedInputStream(new FileInputStream(f));
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) z.write(b, 0, n);
        in.close();
        z.closeEntry();
    }

    /** Imported fonts are his too, so they travel with the snapshot unless they are huge. */
    private static void addFonts(ZipOutputStream z, Context c) {
        try {
            File[] sets = {FontUtil.fontDir(c), FontUtil.emojiDir(c)};
            String[] names = {"fonts/", "emoji-fonts/"};
            long total = 0;
            for (int i = 0; i < sets.length; i++) {
                File[] fs = sets[i] == null ? null : sets[i].listFiles();
                if (fs == null) continue;
                for (File f : fs) {
                    if (!f.isFile() || f.length() == 0) continue;
                    if (total + f.length() > 30L * 1024 * 1024) return;
                    addFile(z, names[i] + f.getName(), f);
                    total += f.length();
                }
            }
        } catch (Throwable ignored) { }
    }

    private static String wordsText(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("# Goba Keyboard - the words it learned from your typing\n");
        b.append("# word<TAB>how many times you used it. Lines starting with # are notes.\n");
        b.append("# learned at ")
                .append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date())).append('\n');
        Store st = Store.get(c);
        List<String[]> ws = st.allWords();
        for (String[] w : ws) b.append(w[0]).append('\t').append(w[1]).append('\n');
        b.append("\n# word pairs it learned (what you typed after what): first<TAB>second<TAB>count\n");
        for (String[] p : st.allPairs(8000)) b.append(p[0]).append('\t').append(p[1]).append('\t').append(p[2]).append('\n');
        List<String> hid = st.hiddenList();
        if (!hid.isEmpty()) {
            b.append("\n# words you removed from the suggestions (they stay out):\n");
            for (String h : hid) b.append(h).append('\n');
        }
        return b.toString();
    }

    private static String clipsText(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("# Goba Keyboard - your clipboard history as the app keeps it\n");
        b.append("# one entry per block, separated by a line of dashes\n");
        b.append("# This file is NOT encrypted. Entries that look like a password, a key, a token, a card\n");
        b.append("# number or a one-time code are left out, and so is anything copied from a password\n");
        b.append("# manager or a banking app when the phone says where it came from.\n\n");
        int kept = 0, skipped = 0;
        StringBuilder body = new StringBuilder();
        for (Store.Clip k : Store.get(c).clips()) {
            if (Safe.blockedSource(k.src) || Safe.looksSecret(k.text)) { skipped++; continue; }
            kept++;
            Store.Clip unusedGuard = k;
            body.append("---- ").append(k.pinned ? "pinned" : "not pinned");
            body.append(", copied ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(k.ts)));
            if (k.n > 1) body.append(", copied ").append(k.n).append(" times");
            body.append(" ----\n").append(k.text).append("\n\n");
        }
        b.append("# entries included: ").append(kept).append(", left out as possibly secret: ").append(skipped).append("\n\n");
        b.append(body);
        return b.toString();
    }

    private static String readme(Context c) {
        String v = versionName(c);
        String when = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        return "Goba Keyboard - full snapshot\n"
                + "=============================\n\n"
                + "App: Goba Keyboard (com.miftah.keyboard), version " + v + "\n"
                + "Made on: " + when + "\n"
                + "Phone: " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + "\n\n"
                + "WHAT IS INSIDE\n"
                + "  app/            the keyboard app itself, ready to install again\n"
                + "  settings.json   every setting, your shortcuts and your pinned clips.\n"
                + "                  The app imports this again from Settings > Backup > import settings.\n"
                + "  words.txt       the words the keyboard learned from your typing, how often you used\n"
                + "                  each one, the word pairs, and the words you removed from suggestions.\n"
                + "  clips.txt       your clipboard history as the app kept it, newest first.\n"
                + "  fonts/          fonts you imported into the keyboard, if any.\n"
                + "  emoji-fonts/    an emoji font you imported, if any.\n\n"
                + "WHAT IS NOT INSIDE, AND WHY\n"
                + "  No passwords and no signing keys: the app has neither, so there is nothing to leak.\n"
                + "  Nothing from outside the app. Your phone's own settings (which keyboard is enabled,\n"
                + "  the system personal dictionary, other apps' data) are not readable by this app, so\n"
                + "  they cannot be copied here.\n"
                + "  There is no keystroke log: the keyboard only keeps the words and pairs above, never\n"
                + "  the sentences you typed.\n\n"
                + "HOW TO USE IT\n"
                + "  Keep this file somewhere safe. To restore the settings on a new phone, install the\n"
                + "  app from app/, open Settings > 10) Backup and import > import settings, and pick\n"
                + "  settings.json from inside this ZIP (unzip it first).\n";
    }
}
