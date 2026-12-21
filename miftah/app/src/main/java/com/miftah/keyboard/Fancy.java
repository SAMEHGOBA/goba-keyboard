package com.miftah.keyboard;

import java.util.HashMap;
import java.util.Map;

/** Decorative text: Unicode "fancy fonts" for Latin, plus Arabic zakhrafa (harakat, tatweel, separators). */
public class Fancy {
    public static final int T_MATH = 0, T_COMBINE = 1, T_AR_HARAKAT = 2, T_AR_TATWEEL = 3, T_AR_BOTH = 4, T_SEP = 5, T_SMALLCAPS = 6, T_MAP_RANGE = 7;

    public static class Style {
        final String name; final int type;
        int up, low, dig; // code point starts, 0 = unchanged
        String mark = "";  // combining mark, or separator string
        Map<Integer, Integer> ex = new HashMap<>();
        Style(String n, int t) { name = n; type = t; }
        public String name() { return name; }
    }
    public static final Style[] STYLES;
    private static final String HARAKAT = "\u064E\u064F\u0650\u0651\u0652\u064B\u064C\u064D";
    private static final String SMALLCAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private static Style math(String n, int up, int low, int dig, int... ex) {
        Style s = new Style(n, T_MATH); s.up = up; s.low = low; s.dig = dig;
        for (int i = 0; i + 1 < ex.length; i += 2) s.ex.put(ex[i], ex[i + 1]);
        return s;
    }
    private static Style comb(String n, String mark) { Style s = new Style(n, T_COMBINE); s.mark = mark; return s; }
    private static Style sep(String n, String sepStr) { Style s = new Style(n, T_SEP); s.mark = sepStr; return s; }

    static {
        STYLES = new Style[]{
            math("عريض", 0x1D400, 0x1D41A, 0x1D7CE),
            math("مائل", 0x1D434, 0x1D44E, 0, 'h', 0x210E),
            math("عريض مائل", 0x1D468, 0x1D482, 0),
            math("خط يد", 0x1D49C, 0x1D4B6, 0, 'B', 0x212C, 'E', 0x2130, 'F', 0x2131, 'H', 0x210B, 'I', 0x2110, 'L', 0x2112, 'M', 0x2133, 'R', 0x211B, 'e', 0x212F, 'g', 0x210A, 'o', 0x2134),
            math("خط يد عريض", 0x1D4D0, 0x1D4EA, 0),
            math("قوطي", 0x1D504, 0x1D51E, 0, 'C', 0x212D, 'H', 0x210C, 'I', 0x2111, 'R', 0x211C, 'Z', 0x2128),
            math("مفرغ", 0x1D538, 0x1D552, 0x1D7D8, 'C', 0x2102, 'H', 0x210D, 'N', 0x2115, 'P', 0x2119, 'Q', 0x211A, 'R', 0x211D, 'Z', 0x2124),
            math("سانس عريض", 0x1D5D4, 0x1D5EE, 0x1D7EC),
            math("سانس مائل", 0x1D608, 0x1D622, 0),
            math("آلة كاتبة", 0x1D670, 0x1D68A, 0x1D7F6),
            math("دوائر", 0x24B6, 0x24D0, 0),
            math("دوائر سوداء", 0x1F150, 0x1F150, 0),
            math("مربعات", 0x1F130, 0x1F130, 0),
            math("مربعات سوداء", 0x1F170, 0x1F170, 0),
            math("عرض كامل", 0xFF21, 0xFF41, 0xFF10),
            math("أقواس", 0x249C, 0x249C, 0),
            smallCaps(),
            comb("خط في النص", "\u0336"),
            comb("خط تحت", "\u0332"),
            comb("خط تحت مزدوج", "\u0333"),
            comb("نقطة فوق", "\u0307"),
            comb("خط مائل", "\u0338"),
            arabic("تشكيل (حركات)", T_AR_HARAKAT),
            arabic("مد (ـ)", T_AR_TATWEEL),
            arabic("تشكيل + مد", T_AR_BOTH),
            sep("فواصل نجوم", " \u2726 "),
            sep("فواصل قلوب", " \u2661 "),
            sep("فواصل زهور", " \u2740 "),
            sep("فواصل ورد ❁", " \u2741 "),
            sep("فواصل نقط", " \u2022 "),
        };
    }
    private static Style smallCaps() { return new Style("كابيتال صغير", T_SMALLCAPS); }
    private static Style arabic(String n, int t) { return new Style(n, t); }

    public static int count() { return STYLES.length; }
    public static boolean isArabicLetter(int cp) { return (cp >= 0x0621 && cp <= 0x064A) || (cp >= 0x0671 && cp <= 0x06D3) || cp == 0x06A9; }

    /** Transform one typed piece (usually a single key press). Position counter makes the harakat vary. */
    public static String apply(int idx, String in, int counter) {
        Style s = STYLES[Math.max(0, Math.min(STYLES.length - 1, idx))];
        StringBuilder sb = new StringBuilder();
        int n = counter;
        for (int i = 0; i < in.length(); ) {
            int cp = in.codePointAt(i); i += Character.charCount(cp);
            String ch = new String(Character.toChars(cp));
            switch (s.type) {
                case T_MATH: sb.append(mapMath(s, cp, ch)); break;
                case T_SMALLCAPS:
                    if (cp >= 'a' && cp <= 'z') sb.append(SMALLCAPS.charAt(cp - 'a'));
                    else if (cp >= 'A' && cp <= 'Z') sb.append(SMALLCAPS.charAt(cp - 'A'));
                    else sb.append(ch);
                    break;
                case T_COMBINE:
                    sb.append(ch);
                    if (!Character.isWhitespace(cp)) sb.append(s.mark);
                    break;
                case T_AR_HARAKAT:
                    sb.append(ch);
                    if (isArabicLetter(cp) && cp != 0x0621) sb.append(HARAKAT.charAt(Math.abs(n++) % 5));
                    break;
                case T_AR_TATWEEL:
                    sb.append(ch);
                    if (isArabicLetter(cp) && cp != 0x0627 && cp != 0x062F && cp != 0x0630 && cp != 0x0631 && cp != 0x0632 && cp != 0x0648) sb.append('\u0640');
                    break;
                case T_AR_BOTH:
                    sb.append(ch);
                    if (isArabicLetter(cp)) {
                        boolean noJoin = cp == 0x0627 || cp == 0x062F || cp == 0x0630 || cp == 0x0631 || cp == 0x0632 || cp == 0x0648;
                        if (cp != 0x0621) sb.append(HARAKAT.charAt(Math.abs(n++) % 5));
                        if (!noJoin) sb.append('\u0640');
                    }
                    break;
                case T_SEP:
                    if (cp == ' ') sb.append(s.mark); else sb.append(ch);
                    break;
                default: sb.append(ch);
            }
        }
        return sb.toString();
    }
    private static String mapMath(Style s, int cp, String ch) {
        Integer e = s.ex.get(cp);
        if (e != null) return new String(Character.toChars(e));
        if (cp >= 'A' && cp <= 'Z' && s.up != 0) return new String(Character.toChars(s.up + cp - 'A'));
        if (cp >= 'a' && cp <= 'z' && s.low != 0) return new String(Character.toChars(s.low + cp - 'a'));
        if (cp >= '0' && cp <= '9' && s.dig != 0) return new String(Character.toChars(s.dig + cp - '0'));
        if (cp >= '1' && cp <= '9' && s.up == 0x24B6) return new String(Character.toChars(0x2460 + cp - '1'));
        if (cp == '0' && s.up == 0x24B6) return "\u24EA";
        return ch;
    }
    public static String preview(int idx) {
        Style s = STYLES[idx];
        if (s.type == T_AR_HARAKAT || s.type == T_AR_TATWEEL || s.type == T_AR_BOTH) return apply(idx, "بسم", 0);
        if (s.type == T_SEP) return apply(idx, "أ ب", 0);
        return apply(idx, "Abc", 0);
    }
}
