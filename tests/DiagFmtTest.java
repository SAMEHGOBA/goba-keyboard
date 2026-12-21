import com.miftah.keyboard.DiagFmt;

/**
 * v2.36 test for the diagnostics rules. Runs on a plain JVM: DiagFmt has no Android imports and
 * Diag calls it for the op line, the scrubbing and the trimming.
 */
public class DiagFmtTest {
    static int fails = 0;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) fails++;
    }

    public static void main(String[] a) {
        System.out.println("1) the export/import line, exactly as agreed");
        String ex = DiagFmt.opLine("2026-12-20 11:40:02", "export", 46, 10, true);
        String im = DiagFmt.opLine("2026-12-20 11:41:19", "import", 46, 10, false);
        System.out.println("     " + ex);
        System.out.println("     " + im);
        check("export line shape", ex.equals("2026-12-20 11:40:02 op=export applied=46 refused=10 result=ok"));
        check("import fail line shape", im.equals("2026-12-20 11:41:19 op=import applied=46 refused=10 result=fail"));
        check("matches the agreed pattern", ex.matches("\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d op=export applied=\\d+ refused=\\d+ result=(ok|fail)"));
        check("no file name, no path, no value in the line", !ex.contains("/") && !ex.contains(".") && !ex.contains("json"));

        System.out.println("2) paths never reach the report");
        String[] paths = {
            "/data/user/0/com.miftah.keyboard/files/diag.txt",
            "content://media/external/images/media/42",
            "file:///storage/emulated/0/Download/miftah-settings.json",
            "android.resource://com.miftah.keyboard/drawable/ic",
            "export to /storage/emulated/0/Download/x.json failed",
            "C:\\Users\\sam\\Desktop\\x.json"
        };
        for (String p : paths) {
            String out = DiagFmt.scrub(p);
            System.out.println("     " + p + "  ->  " + out);
            check("no path left in: " + p, !out.contains("/") || out.contains("<path>"));
            check("<path> written for: " + p, out.contains("<path>"));
        }

        System.out.println("3) a line that still looks like a secret is dropped whole");
        String[] secrets = {
            "api_key: sk-abcdef1234567890abcdef",
            "password: hunter2",
            "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abcdefghij"
        };
        for (String s : secrets) {
            String out = DiagFmt.scrub(s);
            System.out.println("     " + s + "  ->  " + out);
            check("scrubbed: " + s, out.equals("<scrubbed>"));
        }

        System.out.println("4) ordinary breadcrumbs pass through untouched");
        for (String ok : new String[]{"service created", "keyboard shown", "lang=ar", "export start", "import start", "secret clip skipped"})
            check("unchanged: " + ok, DiagFmt.scrub(ok).equals(ok));

        System.out.println("5) key names that look like a path or a secret are not repeated");
        check("plain key kept", DiagFmt.scrubKey("theme").equals("theme"));
        check("clipboard key kept as a name", DiagFmt.scrubKey("last_clip_chip").equals("last_clip_chip"));
        check("path-shaped key hidden", DiagFmt.scrubKey("/sdcard/x").equals("<key>"));
        check("uri-shaped key hidden", DiagFmt.scrubKey("content://x/y").equals("<key>"));

        System.out.println("6) caps drop the oldest lines, never cut one in half");
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 500; i++) big.append("2026-12-20 11:00:00 breadcrumb line number ").append(i).append('\n');
        String capped = DiagFmt.trim(big.toString(), 8192);
        System.out.println("     " + big.length() + " bytes -> " + capped.length() + " bytes, " + capped.split("\n").length + " lines");
        check("under the cap", capped.length() <= 8192);
        check("starts on a whole line", capped.startsWith("2026-12-20"));
        check("newest line survives", capped.trim().endsWith("number 499"));
        check("nothing over 16 KB for crumbs", DiagFmt.trim(big.toString(), 16 * 1024).length() <= 16 * 1024);

        System.out.println();
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILURES");
        if (fails != 0) System.exit(1);
    }
}
