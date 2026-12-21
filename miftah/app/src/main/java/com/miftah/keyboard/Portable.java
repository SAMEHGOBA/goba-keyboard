package com.miftah.keyboard;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * v2.35: what a settings file carries and what it must never carry.
 *
 * Only the keys named in ALLOWED leave the phone. Anything else, including a key added
 * in a future build, stays home until someone names it here on purpose.
 *
 * BLOCKED is the short list of keys that are private or local to the phone: clipboard
 * text, image files, reminder times, and the shortcut list (a separate opt-in).
 * Import refuses them too, because an older settings file may still contain them.
 *
 * This class touches no Android API so the rules can be tested off-device.
 */
public class Portable {
    public static final int UNKNOWN = -1, BLOCK = 0, ALLOW = 1;

    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
        // look
        "theme", "settings_dark", "key_radius", "key_alpha", "custom_color", "fancy_style",
        "label_scale",
        // size and shape
        "one_hand", "height_pct", "height_pct_p", "height_pct_l",
        "width_pct", "width_pct_p", "width_pct_l",
        // keys and rows
        "number_row", "arrow_row", "arabic_digits", "preview", "autocap", "suggest_bar",
        "symbol_hints", "auto_space", "dbl_space", "space_lang", "longpress_ms",
        // feedback
        "haptic", "haptic_ms", "sound", "sound_vol",
        // voice
        "voice_lang", "voice_mode", "voice_cont", "voice_offline", "voice_mute_beep",
        // fonts and languages
        "emoji_suggest", "emoji_font", "key_font", "langs", "cur_lang",
        // learning and the clipboard panel's own look
        "learn", "retention_ms", "clip_layout", "clip_chip", "clip_img_auto",
        "photo_blur", "photo_dim"));

    private static final Set<String> BLOCKED = new HashSet<>(Arrays.asList(
        "snippets",                                             // shortcuts: opt-in only
        "recent_emoji",
        "last_clip_chip", "seen_clip_chip", "dismissed_clip",   // clipboard text
        "last_clip_img", "photo_uri", "clip_img_pins",          // files on this phone
        "backup_reminder_start", "backup_reminder_next"));      // reminder times

    public static int classify(String key) {
        if (key == null) return UNKNOWN;
        if (BLOCKED.contains(key)) return BLOCK;
        if (ALLOWED.contains(key)) return ALLOW;
        if (key.startsWith("variant_")) return ALLOW;  // per-language layout variant
        return UNKNOWN;
    }

    /** A font choice travels only when it names a system font; a file: path stays home. */
    public static boolean valueOk(String key, Object value) {
        if (!"key_font".equals(key) && !"emoji_font".equals(key)) return true;
        return !(value instanceof String) || !((String) value).startsWith("file:");
    }

    public static boolean exports(String key, Object value) {
        return classify(key) == ALLOW && valueOk(key, value);
    }

    public static boolean accepts(String key, Object value) {
        return classify(key) == ALLOW && valueOk(key, value);
    }

    public static int allowedCount() { return ALLOWED.size(); }
    public static int blockedCount() { return BLOCKED.size(); }
    public static boolean isBlocked(String key) { return BLOCKED.contains(key); }
}
