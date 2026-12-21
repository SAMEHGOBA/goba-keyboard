package com.miftah.keyboard;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * v2.29: what must never leave the phone inside a backup ZIP.
 *
 * The app cannot ask Android which app a clipboard entry came from - the clipboard API does not
 * expose the source package - so nothing here guesses a source. It keeps two things apart:
 * a source check for the cases where a source IS knowable (a content:// authority), and a content
 * check that throws out anything that looks like a credential. When it cannot tell, it throws the
 * entry out rather than guessing.
 */
public class Safe {

    /** Authorities and packages we never export clipboard entries from, when a source is known. */
    private static final String[] BLOCKED_SOURCES = {
            "1password", "onepassword", "agilebits", "keepass", "password", "passwd", "lastpass", "bitwarden", "dashlane", "keepersecurity", "keeper", "nordpass",
            "enpass", "roboform", "keeper", "protonpass", "authenticator", "authy", "microsoft.authenticator",
            "bank", "banking", "wallet", "paypal", "visa", "mastercard", "instapay", "fawry", "meeza",
            "nbe", "banquemisr", "qnb", "cib", "alexbank", "hsbc", "revolut", "wise", "stripe"
    };

    private static final Pattern KEYISH = Pattern.compile(
            "(?i)(api[_-]?key|apikey|secret|client[_-]?secret|token|access[_-]?token|refresh[_-]?token|"
                    + "password|passwd|pwd|bearer|authorization|private[_-]?key|session[_-]?id|otp|pin)\\s*[:=]");
    private static final Pattern JWT = Pattern.compile("^eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}");
    private static final Pattern PEM = Pattern.compile("-----BEGIN [A-Z ]+-----");
    private static final Pattern KNOWN_PREFIX = Pattern.compile(
            "^(sk-|pk_live_|pk_test_|rk_live_|ghp_|gho_|ghs_|github_pat_|glpat-|xox[abps]-|AKIA|ASIA|AIza|ya29\\.|SG\\.|shpat_|npm_|dckr_|eyJ)");
    private static final Pattern URL_TOKEN = Pattern.compile(
            "(?i)[?&](token|key|api_key|apikey|access_token|sig|signature|auth|password)=");
    private static final Pattern IBAN = Pattern.compile("^[A-Z]{2}\\d{2}[A-Z0-9]{10,30}$");
    private static final Pattern CARDISH = Pattern.compile("^[0-9][0-9 -]{12,21}[0-9]$");
    private static final Pattern TOKENISH = Pattern.compile("^[A-Za-z0-9_\\-+/=.]{20,}$");

    /** True when a source is named and it is one we refuse to export from. */
    public static boolean blockedSource(String src) {
        if (src == null || src.trim().isEmpty()) return false;
        String s = src.toLowerCase(Locale.US);
        for (String b : BLOCKED_SOURCES) if (s.contains(b)) return true;
        return false;
    }

    /** True when the text looks like a credential, a key, a card number or a one-time code. */
    public static boolean looksSecret(String text) {
        if (text == null) return true;
        String t = text.trim();
        if (t.isEmpty()) return true;
        if (PEM.matcher(t).find()) return true;
        if (JWT.matcher(t).find()) return true;
        if (KEYISH.matcher(t).find()) return true;
        if (KNOWN_PREFIX.matcher(t).find()) return true;
        if (URL_TOKEN.matcher(t).find()) return true;
        String compact = t.replace(" ", "").replace("-", "");
        if (CARDISH.matcher(t).matches() && luhn(compact)) return true;
        if (IBAN.matcher(compact).matches()) return true;
        if (t.matches("^\\d{4,8}$")) return true;              // one-time codes
        if (TOKENISH.matcher(t).matches() && mixed(t)) return true; // long random-looking strings
        return false;
    }

    private static boolean mixed(String t) {
        boolean upper = false, lower = false, digit = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isUpperCase(c)) upper = true;
            else if (Character.isLowerCase(c)) lower = true;
            else if (Character.isDigit(c)) digit = true;
        }
        if (digit && (upper || lower)) return true;
        // a long run with no spaces at all is treated as a token even without digits
        return t.length() >= 32 && !t.contains(" ");
    }

    private static boolean luhn(String digits) {
        int sum = 0;
        boolean alt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            char c = digits.charAt(i);
            if (!Character.isDigit(c)) return false;
            int d = c - '0';
            if (alt) { d *= 2; if (d > 9) d -= 9; }
            sum += d;
            alt = !alt;
        }
        return digits.length() >= 13 && sum % 10 == 0;
    }
}
