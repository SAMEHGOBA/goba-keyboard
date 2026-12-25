import com.miftah.keyboard.ReleaseBody;

/** The three rules, plus the two that follow from them. Plain JVM. */
public class ReleaseBodyTest {
    static int fails = 0;
    static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) fails++;
    }

    public static void main(String[] a) {
        System.out.println("1) no line, or an unusable line, means say nothing");
        check("empty body -> null", ReleaseBody.parse("") == null);
        check("body without the line -> null", ReleaseBody.parse("## 2.39\n- fixes\n") == null);
        check("null body -> null", ReleaseBody.parse(null) == null);
        check("prose mentioning it -> null", ReleaseBody.parse("we bumped versionCode: 50 today") == null);
        check("non-integer -> null", ReleaseBody.parse("versionCode: 50abc") == null);
        check("signed -> null", ReleaseBody.parse("versionCode: +50") == null);
        check("negative -> null", ReleaseBody.parse("versionCode: -50") == null);
        check("float -> null", ReleaseBody.parse("versionCode: 50.0") == null);
        check("hex -> null", ReleaseBody.parse("versionCode: 0x32") == null);
        check("empty value -> null", ReleaseBody.parse("versionCode:") == null);

        System.out.println("2) one clean line is read");
        check("plain line", Integer.valueOf(50).equals(ReleaseBody.parse("## 2.39\nversionCode: 50\n- fixes")));
        check("with spaces around", Integer.valueOf(50).equals(ReleaseBody.parse("  versionCode :  50  ")));
        check("a markdown list item is not a bare line", ReleaseBody.parse("- versionCode: 50") == null);

        System.out.println("3) two lines with different numbers means say nothing");
        check("50 and 51 -> null", ReleaseBody.parse("versionCode: 50\nversionCode: 51") == null);
        check("50 and 50 -> 50 (same number is not ambiguous)",
                Integer.valueOf(50).equals(ReleaseBody.parse("versionCode: 50\nversionCode: 50")));
        check("one good one bad -> null", ReleaseBody.parse("versionCode: 50\nversionCode: x") == null);

        System.out.println("4) the offer rule");
        check("50 over 49 -> offer", ReleaseBody.isNewer(50, 49));
        check("49 over 49 -> nothing", !ReleaseBody.isNewer(49, 49));
        check("48 over 49 -> nothing", !ReleaseBody.isNewer(48, 49));
        check("null over 49 -> nothing", !ReleaseBody.isNewer(null, 49));

        System.out.println();
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILURES");
        if (fails != 0) System.exit(1);
    }
}
