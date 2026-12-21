import com.miftah.keyboard.LayoutDef;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

/**
 * v2.38 test: ذ and ث left the first row of ar-pc, so nothing may be lost.
 *
 * It parses the old layout (2.37) and the new one with the app's own LayoutDef.parse, collects
 * every character reachable as a key, a shift label or a long-press alternative, and requires the
 * new set to contain the old one plus the full Arabic alphabet.
 */
public class LayoutCheck {
    static int fails = 0;
    static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) fails++;
    }

    static final String ALPHABET = "ابتثجحخدذرزسشصضطظعغفقكلمنهوي" + "أإآؤئءةى";

    static Set<String> reachable(File f) throws Exception {
        String text = new String(Files.readAllBytes(Paths.get(f.getPath())), "UTF-8");
        LayoutDef def = LayoutDef.parse(text);
        Set<String> out = new TreeSet<>();
        for (List<LayoutDef.KeyDef> row : def.rows) {
            for (LayoutDef.KeyDef k : row) {
                for (String s : new String[]{k.base, k.shift}) add(out, s);
                if (k.alts != null) for (String alt : k.alts) add(out, alt);
            }
        }
        return out;
    }

    static void add(Set<String> set, String s) {
        if (s == null) return;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            set.add(new String(Character.toChars(cp)));
            i += Character.charCount(cp);
        }
    }

    public static void main(String[] a) throws Exception {
        File neu = new File(a[0]);
        File alt = new File(a[1]);

        Set<String> now = reachable(neu);
        Set<String> before = reachable(alt);

        LayoutDef n = LayoutDef.parse(new String(Files.readAllBytes(Paths.get(neu.getPath())), "UTF-8"));
        check("ar-pc الصف الأول 11 مفتاح", n.rows.get(0).size() == 11);

        List<String> lost = new ArrayList<>();
        for (String c : before) if (!now.contains(c)) lost.add(c);
        check("مفيش حرف ضاع من النسخة القديمة" + (lost.isEmpty() ? "" : " — ضاع: " + String.join(" ", lost)), lost.isEmpty());

        List<String> missing = new ArrayList<>();
        for (char c : ALPHABET.toCharArray()) if (!now.contains(String.valueOf(c))) missing.add(String.valueOf(c));
        check("كل الأبجدية ليها مسار: " + (ALPHABET.length() - missing.size()) + "/" + ALPHABET.length()
                + (missing.isEmpty() ? "" : " — ناقص: " + String.join(" ", missing)), missing.isEmpty());

        boolean dOnDad = false, thOnTaa = false;
        for (List<LayoutDef.KeyDef> row : n.rows) for (LayoutDef.KeyDef k : row) {
            if (k.alts == null) continue;
            if ("د".equals(k.base) && k.alts.contains("ذ")) dOnDad = true;
            if ("ت".equals(k.base) && k.alts.contains("ث")) thOnTaa = true;
        }
        check("ذ على الضغط الطويل بتاع د", dOnDad);
        check("ث على الضغط الطويل بتاع ت", thOnTaa);
        check("ذ و ث مش مفاتيح لوحدهم في الصف الأول",
                !n.rows.get(0).toString().contains("base=ذ") && !n.rows.get(0).toString().contains("base=ث"));

        System.out.println("  characters reachable before: " + before.size() + ", now: " + now.size());
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILURES");
        if (fails != 0) System.exit(1);
    }
}
