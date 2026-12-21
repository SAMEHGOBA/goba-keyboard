package com.miftah.keyboard;

/**
 * v2.36: the two rules the diagnostics report must obey, kept apart from Android so they can be
 * tested off-device: the exact shape of an export/import line, and the scrubbing that removes
 * every path before anything is written.
 */
public class DiagFmt {

    /** A credential shape anywhere in a line, not only at its start (Safe checks whole values). */
    private static final java.util.regex.Pattern SECRET_ANY = java.util.regex.Pattern.compile(
            "(?i)(eyJ[A-Za-z0-9_\\-]{6,}\\.[A-Za-z0-9_\\-]{6,}"
            + "|bearer\\s+\\S{8,}"
            + "|sk-[A-Za-z0-9_\\-]{8,}"
            + "|gh[pous]_[A-Za-z0-9]{8,}"
            + "|AKIA[0-9A-Z]{8,}"
            + "|xox[abps]-[A-Za-z0-9\\-]{6,}"
            + "|-----BEGIN )");

    /** <Date> op=export applied=<N> refused=<N> result=<ok|fail> */
    public static String opLine(String date, String kind, int applied, int refused, boolean ok) {
        return date + " op=" + kind + " applied=" + applied + " refused=" + refused + " result=" + (ok ? "ok" : "fail");
    }

    /** Any path, content://, file:// or android.resource:// becomes &lt;path&gt;. */
    public static String scrub(String s) {
        if (s == null) return "";
        String out = s;
        out = out.replaceAll("(?i)(content|file|android\\.resource|android-app)://[^\\s\"']*", "<path>");
        out = out.replaceAll("[A-Za-z]:\\\\[^\\s\"']*", "<path>");
        out = out.replaceAll("(^|[\\s(=])(/[^\\s\"':]+)+", "$1<path>");
        if (SECRET_ANY.matcher(out).find()) return "<scrubbed>";
        if (out.indexOf('\n') < 0 && Safe.looksSecret(out)) return "<scrubbed>";
        return out;
    }

    /** A key name that looks like a path or a secret is not repeated back. */
    public static String scrubKey(String k) {
        if (k == null) return "<key>";
        if (k.indexOf('/') >= 0 || k.indexOf("://") >= 0 || k.startsWith("file:") || Safe.looksSecret(k)) return "<key>";
        return k;
    }

    /** Keeps the newest whole lines that fit inside the cap. */
    public static String trim(String s, int cap) {
        if (s == null) return "";
        if (s.length() <= cap) return s;
        int cut = s.length() - cap;
        int nl = s.indexOf('\n', cut);
        return nl >= 0 ? s.substring(nl + 1) : "";
    }
}
