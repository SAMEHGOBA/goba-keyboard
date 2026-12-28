package com.miftah.keyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v2.39: the only thing the app reads out of a GitHub release: one bare `versionCode: N` line.
 *
 * The rules are deliberately strict, because a wrong answer here either nags the user forever or
 * pushes a build they should not get:
 *   - no such line                      -> nothing at all (no offer, no message)
 *   - a line that is not a plain integer -> nothing at all
 *   - two lines with different numbers   -> nothing at all
 *   - equal or lower than the installed  -> nothing at all
 * Only strictly greater, from exactly one unambiguous number, produces an offer.
 *
 * Pure Java, no Android: the rules are tested off-device.
 */
public final class ReleaseBody {

    /** A line that is only `versionCode:` and a value - nothing before it, nothing after it. */
    private static final Pattern LINE = Pattern.compile("(?m)^[ \\t]*versionCode[ \\t]*:[ \\t]*(\\S+)[ \\t]*$");

    /** A plain decimal integer: digits only. No sign, no spaces, no hex, no "49." */
    private static final Pattern PLAIN_INT = Pattern.compile("^[0-9]{1,9}$");

    /** Every bare versionCode line in the release body, in order. */
    public static List<String> rawValues(String body) {
        List<String> out = new ArrayList<>();
        if (body == null) return out;
        Matcher m = LINE.matcher(body);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    /**
     * The version code the release claims, or null when the body does not say it unambiguously.
     * Null means "say nothing" - never "assume the latest".
     */
    public static Integer parse(String body) {
        List<String> raw = rawValues(body);
        if (raw.isEmpty()) return null;
        Integer value = null;
        for (String s : raw) {
            if (!PLAIN_INT.matcher(s).matches()) return null;       // unparseable: say nothing
            int v = Integer.parseInt(s);
            if (value == null) value = v;
            else if (value != v) return null;                        // two different numbers: say nothing
        }
        return value;
    }

    /** Offer only when the release is strictly newer than what is installed. */
    public static boolean isNewer(Integer releaseCode, int installedCode) {
        return releaseCode != null && releaseCode > installedCode;
    }

    private ReleaseBody() { }
}
