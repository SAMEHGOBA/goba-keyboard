package com.miftah.keyboard;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * v2.36: a diagnostics report that stays on the phone until the user chooses to send it.
 *
 * It holds no values: settings keys are written as `name : type` only, export and import are
 * written as counts only, and every path, content:// and file:// is replaced with &lt;path&gt;
 * before it reaches a file (the rules themselves live in DiagFmt, which has no Android in it).
 * There is no network code here; the user sends the report from the diagnostics screen through
 * the system share sheet.
 *
 * Three small files, each with a cap that drops the oldest lines once it is passed:
 * diag_ops.txt (8 KB), diag_crumbs.txt (16 KB), diag_crash.txt (8 KB, last crash only).
 * diag.txt is assembled from them when the user asks for the report, and is what gets shared.
 */
public class Diag {
    private static final String OPS = "diag_ops.txt";
    private static final String CRUMBS = "diag_crumbs.txt";
    private static final String CRASH = "diag_crash.txt";
    private static final String REPORT = "diag.txt";
    private static final int CAP_OPS = 8 * 1024;
    private static final int CAP_CRUMBS = 16 * 1024;
    private static final int CAP_CRASH = 8 * 1024;

    private static boolean crashHook = false;

    /**
     * Breadcrumbs are buffered in memory and written in batches: this class is called from the
     * keyboard's own input thread every time the keyboard appears, and a file write there would
     * show up as a stutter. A crash writes straight to disk because the process may not survive.
     */
    private static final StringBuilder pending = new StringBuilder();
    private static final int FLUSH_AT = 2048;

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
    }

    /** One breadcrumb. The event text is always a literal from our own code, never user content. */
    public static synchronized void crumb(Context c, String event) {
        if (c == null || event == null) return;
        pending.append(now()).append(' ').append(DiagFmt.scrub(event)).append('\n');
        if (pending.length() >= FLUSH_AT) flush(c);
    }

    /**
     * A crumb that must survive an abrupt kill (force stop, low-memory kill): it is written at
     * once instead of waiting for the buffer. Used for the rare, important events only, so the
     * keyboard's input thread never pays for a disk write on every appearance.
     */
    public static synchronized void crumbNow(Context c, String event) {
        crumb(c, event);
        flush(c);
    }

    private static synchronized void flush(Context c) {
        if (c == null || pending.length() == 0) return;
        try {
            String next = read(c, CRUMBS, "") + pending;
            write(c, CRUMBS, DiagFmt.trim(next, CAP_CRUMBS));
        } catch (Throwable ignored) { }
        pending.setLength(0);
    }

    /** The export/import line, in exactly the agreed shape. */
    public static synchronized void op(Context c, String kind, int applied, int refused, boolean ok) {
        if (c == null) return;
        flush(c);
        append(c, OPS, CAP_OPS, DiagFmt.opLine(now(), kind, applied, refused, ok));
    }

    /** Keeps the last crash only: type, scrubbed message, a few frames. */
    public static synchronized void crash(Context c, Throwable t) {
        if (c == null || t == null) return;
        flush(c);   // the last breadcrumbs must not die with the process
        StringBuilder sb = new StringBuilder();
        sb.append(now()).append(' ').append(t.getClass().getName());
        String m = t.getMessage();
        if (m != null && !m.trim().isEmpty()) sb.append(": ").append(m.trim());
        StackTraceElement[] st = t.getStackTrace();
        for (int i = 0; i < st.length && i < 8; i++) sb.append("\n  at ").append(st[i].toString());
        write(c, CRASH, DiagFmt.trim(DiagFmt.scrub(sb.toString()), CAP_CRASH));
    }

    public static void installCrashHook(final Context c) {
        if (crashHook) return;
        crashHook = true;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try { crash(c.getApplicationContext(), e); } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    /** Builds diag.txt and returns it. This is the text that gets sent. */
    public static synchronized String report(Context c) {
        flush(c);   // pending breadcrumbs must be on disk before the section below reads them
        StringBuilder sb = new StringBuilder();
        String ver = "?";
        int code = 0;
        try {
            ver = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            code = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Throwable ignored) { }
        sb.append("Goba Keyboard ").append(ver).append(" (versionCode ").append(code).append(")\n");
        sb.append("Android ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT)
          .append(") - ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append(now()).append('\n');

        sb.append("permissions:\n");
        for (String p : new String[]{"android.permission.VIBRATE", "android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}) {
            boolean ok;
            try { ok = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; } catch (Throwable t) { ok = false; }
            sb.append("  ").append(p.substring(p.lastIndexOf('.') + 1)).append('=').append(ok ? "GRANTED" : "DENIED").append('\n');
        }

        sb.append("-- settings keys (name : type, no values) --\n");
        try {
            TreeMap<String, Object> keys = new TreeMap<>();
            for (Map.Entry<String, ?> e : Prefs.sp(c).getAll().entrySet()) keys.put(e.getKey(), e.getValue());
            for (Map.Entry<String, Object> e : keys.entrySet())
                sb.append(DiagFmt.scrubKey(e.getKey())).append(" : ").append(typeOf(e.getValue())).append('\n');
            sb.append("count=").append(keys.size()).append('\n');
        } catch (Throwable t) { sb.append("unreadable\n"); }

        sb.append("-- ops --\n").append(read(c, OPS, "none\n"));
        sb.append("-- last crash --\n").append(read(c, CRASH, "none\n"));
        sb.append("-- breadcrumbs --\n").append(read(c, CRUMBS, "none\n"));

        String text = DiagFmt.scrub(sb.toString());
        write(c, REPORT, text);
        return text;
    }

    public static File reportFile(Context c) {
        report(c);
        return new File(c.getFilesDir(), REPORT);
    }

    public static synchronized void clear(Context c) {
        pending.setLength(0);
        for (String n : new String[]{OPS, CRUMBS, CRASH, REPORT}) {
            try { new File(c.getFilesDir(), n).delete(); } catch (Throwable ignored) { }
        }
    }

    // ---------- storage ----------

    private static void append(Context c, String name, int cap, String line) {
        try {
            String old = read(c, name, "");
            String next = old + line + "\n";
            write(c, name, DiagFmt.trim(next, cap));
        } catch (Throwable ignored) { }
    }

    private static String read(Context c, String name, String dflt) {
        try {
            File f = new File(c.getFilesDir(), name);
            if (!f.exists()) return dflt;
            byte[] b = new byte[(int) Math.min(f.length(), 64 * 1024)];
            FileInputStream in = new FileInputStream(f);
            int n = in.read(b);
            in.close();
            if (n <= 0) return dflt;
            String s = new String(b, 0, n, "UTF-8");
            return s.trim().isEmpty() ? dflt : s;
        } catch (Throwable t) { return dflt; }
    }

    private static void write(Context c, String name, String text) {
        try {
            FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), name));
            o.write(text.getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) { }
    }

    private static String typeOf(Object v) {
        if (v == null) return "null";
        if (v instanceof Boolean) return "Boolean";
        if (v instanceof Integer) return "Integer";
        if (v instanceof Long) return "Long";
        if (v instanceof Float) return "Float";
        if (v instanceof String) return "String";
        if (v instanceof java.util.Set) return "Set";
        return v.getClass().getSimpleName();
    }
}
