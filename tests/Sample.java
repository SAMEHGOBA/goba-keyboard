import com.miftah.keyboard.DiagFmt;
import java.util.*;

/** Prints a diag.txt the way 2.36 builds it, using the real DiagFmt for every line that matters. */
public class Sample {
    public static void main(String[] a) {
        String[] keys = {"arabic_digits:Boolean","arrow_row:Boolean","auto_space:Boolean","autocap:Boolean",
            "backup_reminder_next:Long","backup_reminder_start:Long","clip_chip:Boolean","clip_img_auto:Boolean",
            "clip_img_pins:Set","clip_layout:Integer","cur_lang:String","custom_color:String","dbl_space:Boolean",
            "dismissed_clip:String","emoji_font:String","emoji_suggest:Boolean","fancy_style:Integer","haptic:Boolean",
            "haptic_ms:Integer","height_pct:Integer","height_pct_l:Integer","height_pct_p:Integer","key_alpha:Integer",
            "key_font:String","key_radius:Integer","langs:String","last_clip_chip:String","last_clip_img:String",
            "learn:Boolean","longpress_ms:Integer","number_row:Boolean","one_hand:Boolean","photo_blur:Integer",
            "photo_dim:Integer","photo_uri:String","preview:Boolean","recent_emoji:String","retention_ms:Long",
            "seen_clip_chip:String","settings_dark:Boolean","snippets:String","sound:Boolean","sound_vol:Integer",
            "space_lang:Boolean","suggest_bar:Boolean","symbol_hints:Boolean","theme:Integer","variant_ar:String",
            "voice_cont:Boolean","voice_lang:String","voice_mode:Integer","voice_mute_beep:Boolean",
            "voice_offline:Boolean","width_pct:Integer","width_pct_l:Integer","width_pct_p:Integer"};
        StringBuilder sb = new StringBuilder();
        sb.append("Goba Keyboard 2.37 (versionCode 48)\n");
        sb.append("Android 14 (SDK 34) - samsung SM-A155F\n");
        sb.append("2026-12-20 11:40:02\n");
        sb.append("permissions:\n  VIBRATE=GRANTED\n  RECORD_AUDIO=DENIED\n  POST_NOTIFICATIONS=GRANTED\n");
        sb.append("-- settings keys (name : type, no values) --\n");
        for (String k : keys) sb.append(k.split(":")[0]).append(" : ").append(k.split(":")[1]).append('\n');
        sb.append("count=").append(keys.length).append('\n');
        sb.append("-- ops --\n");
        sb.append(DiagFmt.opLine("2026-12-19 21:12:40", "export", 45, 11, true)).append('\n');
        sb.append(DiagFmt.opLine("2026-12-20 09:03:11", "import", 45, 11, true)).append('\n');
        sb.append(DiagFmt.opLine("2026-12-20 09:04:02", "import", 0, 0, false)).append('\n');
        sb.append("-- last crash --\n");
        sb.append("none\n");
        sb.append("-- breadcrumbs --\n");
        for (String c : new String[]{"service created","keyboard shown","lang=ar","keyboard shown","lang=en","export start","secret clip skipped","import start"})
            sb.append("2026-12-20 11:39:5").append(c.length() % 10).append(' ').append(DiagFmt.scrub(c)).append('\n');
        System.out.print(sb);
    }
}
