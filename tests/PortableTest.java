import com.miftah.keyboard.Portable;
import java.util.*;

/**
 * v2.35 test for the settings allow-list. Runs on a plain JVM: Portable has no Android
 * imports, and both Backup.export and Backup.importSettings call it on every key.
 *
 * Dummy values only: a made-up clipboard line, a made-up shortcut and a made-up image path.
 */
public class PortableTest {
    static int fails = 0;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) fails++;
    }

    // the dummy things that must never travel
    static final Map<String, Object> DUMMY = new LinkedHashMap<>();
    static {
        DUMMY.put("last_clip_chip", "كلمة سر البنك 1234 dummy");   // clipboard text
        DUMMY.put("seen_clip_chip", "كلمة سر البنك 1234 dummy");
        DUMMY.put("dismissed_clip", "x");
        DUMMY.put("last_clip_img", "/data/user/0/com.miftah.keyboard/files/clip_7.jpg"); // image path
        DUMMY.put("photo_uri", "content://media/external/images/media/42");
        DUMMY.put("clip_img_pins", new HashSet<>(Arrays.asList("clip_7.jpg")));
        DUMMY.put("backup_reminder_start", 1766000000000L);
        DUMMY.put("backup_reminder_next", 1768592000000L);
        DUMMY.put("snippets", "[[\"امتى\",\"امتى السؤال dummy\"]]");  // shortcut
        DUMMY.put("recent_emoji", "😀😀");
        DUMMY.put("key_font", "file:Amiri-Regular.ttf");
        DUMMY.put("emoji_font", "file:Emoji.ttf");
    }

    static final Map<String, Object> REAL = new LinkedHashMap<>();
    static {
        REAL.put("theme", 1);
        REAL.put("settings_dark", true);
        REAL.put("key_radius", 12);
        REAL.put("key_alpha", 90);
        REAL.put("custom_color", "#2DD4BF");
        REAL.put("fancy_style", 2);
        REAL.put("label_scale", 130);
        REAL.put("one_hand", false);
        REAL.put("height_pct", 100);
        REAL.put("height_pct_p", 110);
        REAL.put("height_pct_l", 95);
        REAL.put("width_pct", 100);
        REAL.put("width_pct_p", 100);
        REAL.put("width_pct_l", 100);
        REAL.put("number_row", true);
        REAL.put("arrow_row", true);
        REAL.put("arabic_digits", false);
        REAL.put("preview", true);
        REAL.put("autocap", true);
        REAL.put("suggest_bar", true);
        REAL.put("symbol_hints", true);
        REAL.put("auto_space", true);
        REAL.put("dbl_space", true);
        REAL.put("space_lang", true);
        REAL.put("longpress_ms", 350);
        REAL.put("haptic", true);
        REAL.put("haptic_ms", 18);
        REAL.put("sound", false);
        REAL.put("sound_vol", 40);
        REAL.put("voice_lang", "ar-EG");
        REAL.put("voice_mode", 1);
        REAL.put("voice_cont", true);
        REAL.put("voice_offline", false);
        REAL.put("voice_mute_beep", true);
        REAL.put("emoji_suggest", true);
        REAL.put("emoji_font", "sys:Noto Color Emoji");
        REAL.put("key_font", "sys:Noto Naskh Arabic");
        REAL.put("langs", "ar,en");
        REAL.put("cur_lang", "ar");
        REAL.put("learn", true);
        REAL.put("retention_ms", 86400000L);
        REAL.put("clip_layout", 1);
        REAL.put("clip_chip", true);
        REAL.put("clip_img_auto", true);
        REAL.put("photo_blur", 8);
        REAL.put("photo_dim", 40);
        REAL.put("variant_ar", "1");
    }

    public static void main(String[] a) {
        System.out.println("1) private and local keys are refused both ways");
        for (Map.Entry<String, Object> e : DUMMY.entrySet())
            check(e.getKey() + " exports=false accepts=false",
                !Portable.exports(e.getKey(), e.getValue()) && !Portable.accepts(e.getKey(), e.getValue()));

        System.out.println("2) ordinary settings travel");
        for (Map.Entry<String, Object> e : REAL.entrySet())
            check(e.getKey() + " exports=true accepts=true",
                Portable.exports(e.getKey(), e.getValue()) && Portable.accepts(e.getKey(), e.getValue()));

        System.out.println("3) a key nobody named stays home (future-proofing)");
        check("invented key unknown", Portable.classify("voice_cloud_token") == Portable.UNKNOWN);
        check("invented key not exported", !Portable.exports("voice_cloud_token", "abc"));

        System.out.println("4) simulated export: only allowed keys reach the file");
        StringBuilder file = new StringBuilder("{\"prefs\":{");
        Map<String, Object> store = new LinkedHashMap<>();
        store.putAll(DUMMY);
        store.putAll(REAL);
        int written = 0, held = 0;
        for (Map.Entry<String, Object> e : store.entrySet()) {
            if (!Portable.exports(e.getKey(), e.getValue())) { held++; continue; }
            if (written++ > 0) file.append(',');
            file.append('"').append(e.getKey()).append("\":\"").append(e.getValue()).append('"');
        }
        file.append("}}");
        String json = file.toString();
        System.out.println("     written=" + written + " held=" + held + " bytes=" + json.length());
        for (String k : DUMMY.keySet()) {
            if (k.equals("key_font") || k.equals("emoji_font")) continue; // those keys do travel, only file: values do not
            check("absent from file: " + k, !json.contains("\"" + k + "\""));
        }
        check("dummy clipboard line absent", !json.contains("dummy"));
        check("dummy image path absent", !json.contains("clip_7.jpg") && !json.contains("media/42"));
        check("no file: font path in file", !json.contains("file:"));

        System.out.println("5) simulated import of an OLD file that still carries them");
        int applied = 0, refused = 0;
        for (Map.Entry<String, Object> e : store.entrySet()) {
            if (Portable.classify(e.getKey()) != Portable.ALLOW || !Portable.valueOk(e.getKey(), e.getValue())) { refused++; continue; }
            applied++;
        }
        System.out.println("     applied=" + applied + " refused=" + refused);
        check("old file's private keys refused", refused == held);
        check("nothing private applied", applied == written);

        System.out.println();
        System.out.println(fails == 0 ? "ALL PASS  (allow=" + Portable.allowedCount() + " blocked=" + Portable.blockedCount() + ")" : fails + " FAILURES");
        if (fails != 0) System.exit(1);
    }
}
