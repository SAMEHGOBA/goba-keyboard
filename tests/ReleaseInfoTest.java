import com.miftah.keyboard.ReleaseInfo;

/** The decision, on real-shaped GitHub JSON. Plain JVM: no Android in ReleaseInfo/MiniJson/ReleaseBody. */
public class ReleaseInfoTest {
    static int fails = 0;
    static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) fails++;
    }

    static String json(String body, String url) {
        String b = body.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
        return "{\"tag_name\":\"v2.40\",\"name\":\"2.40\",\"body\":\"" + b + "\","
                + "\"assets\":[{\"name\":\"goba-keyboard-2.40.apk\",\"size\":7271866,"
                + "\"browser_download_url\":\"" + url + "\"}]}";
    }

    public static void main(String[] a) {
        String good = "https://github.com/SAMEHGOBA/goba-keyboard/releases/download/v2.40/goba-keyboard-2.40.apk";

        System.out.println("1) a well-formed release with the line");
        check("51 over 50 -> offer", Integer.valueOf(51).equals(
                ReleaseInfo.usable(json("## 2.40\nversionCode: 51\n- fixes", good), 50)));
        check("50 over 50 -> nothing", ReleaseInfo.usable(json("versionCode: 50", good), 50) == null);
        check("49 over 50 -> nothing", ReleaseInfo.usable(json("versionCode: 49", good), 50) == null);

        System.out.println("2) the real v2.38 body, which has no line at all");
        String real238 = "## 2.38\n- أول نسخة على GitHub من السورس.\n\nSHA-256: `12cd2080b7defef0c9a2a40709a4baaf91b867504624f53a21d5dfdca4ae4fde`\nالحجم: 7,264,790 بايت";
        check("no line -> nothing", ReleaseInfo.usable(json(real238, good), 50) == null);

        System.out.println("3) unusable input never throws, never offers");
        check("null json", ReleaseInfo.usable(null, 50) == null);
        check("empty json", ReleaseInfo.usable("", 50) == null);
        check("not json", ReleaseInfo.usable("<html>503</html>", 50) == null);
        check("array instead of object", ReleaseInfo.usable("[1,2,3]", 50) == null);
        check("object without assets", ReleaseInfo.usable("{\"tag_name\":\"v9\",\"body\":\"versionCode: 99\"}", 50) == null);

        System.out.println("4) the asset URL must be https on github");
        check("http refused", ReleaseInfo.usable(json("versionCode: 51", "http://github.com/x.apk"), 50) == null);
        check("other host refused", ReleaseInfo.usable(json("versionCode: 51", "https://evil.example/x.apk"), 50) == null);
        check("objects.githubusercontent allowed", Integer.valueOf(51).equals(
                ReleaseInfo.usable(json("versionCode: 51", "https://objects.githubusercontent.com/x.apk"), 50)));

        System.out.println("5) a non-apk asset is not an update");
        String zipOnly = "{\"tag_name\":\"v2.40\",\"body\":\"versionCode: 51\",\"assets\":[{\"name\":\"source.zip\",\"browser_download_url\":\"" + good + "\"}]}";
        check("zip only -> nothing", ReleaseInfo.usable(zipOnly, 50) == null);

        System.out.println();
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILURES");
        if (fails != 0) System.exit(1);
    }
}
