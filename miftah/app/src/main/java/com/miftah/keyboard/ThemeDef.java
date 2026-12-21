package com.miftah.keyboard;

import android.graphics.Color;

public class ThemeDef {
    public final String name;
    public int bg, key, keyPressed, special, text, subtext, accent, accentText, popup;
    /** Copy, so a skin (custom colour, photo) can change a preset without touching the preset itself. */
    public ThemeDef(ThemeDef o) {
        name = o.name;
        bg = o.bg; key = o.key; keyPressed = o.keyPressed; special = o.special;
        text = o.text; subtext = o.subtext; accent = o.accent; accentText = o.accentText; popup = o.popup;
    }
    ThemeDef(String name, String bg, String key, String pressed, String special, String text, String sub, String accent, String accentText, String popup) {
        this.name = name;
        this.bg = Color.parseColor(bg); this.key = Color.parseColor(key);
        this.keyPressed = Color.parseColor(pressed); this.special = Color.parseColor(special);
        this.text = Color.parseColor(text); this.subtext = Color.parseColor(sub);
        this.accent = Color.parseColor(accent); this.accentText = Color.parseColor(accentText);
        this.popup = Color.parseColor(popup);
    }
    public static final ThemeDef[] ALL = new ThemeDef[]{
        new ThemeDef("ليلي", "#1B1F27", "#2C323E", "#4A5468", "#222833", "#ECEFF4", "#9AA4B5", "#2DD4BF", "#04211D", "#3A4254"),
        new ThemeDef("فاتح", "#E9ECF1", "#FFFFFF", "#C9D1DE", "#CDD3DD", "#1D2430", "#6B7686", "#0F766E", "#FFFFFF", "#FFFFFF"),
        new ThemeDef("أسود (AMOLED)", "#000000", "#16181D", "#30343D", "#0C0D10", "#F2F2F2", "#8C919B", "#38BDF8", "#00131C", "#262A33"),
        new ThemeDef("أزرق", "#0F2744", "#1B3B64", "#2D5A94", "#14304F", "#EAF2FF", "#9DB6D8", "#60A5FA", "#06182E", "#2A4C7C"),
        new ThemeDef("أخضر", "#0F2A21", "#1B4636", "#2C6B52", "#143528", "#E8F8F0", "#9CCDB8", "#34D399", "#04201A", "#27594A"),
        new ThemeDef("بنفسجي", "#25173D", "#3A2860", "#56408C", "#2E1F4D", "#F1EAFF", "#B7A6DD", "#C084FC", "#1F0A33", "#4A3777"),
        new ThemeDef("وردي", "#FBE8EF", "#FFFFFF", "#F4BFD2", "#F2CCDA", "#3A1626", "#9A6279", "#DB2777", "#FFFFFF", "#FFFFFF"),
        new ThemeDef("ذهبي", "#241C0C", "#3A2E14", "#5E4A1F", "#2C2310", "#FFF4D6", "#C9B27A", "#FBBF24", "#2B1F00", "#4B3C1A"),
        new ThemeDef("أبيض وأسود", "#000000", "#FFFFFF", "#C9C9C9", "#EDEDED", "#111111", "#555555", "#FFFFFF", "#000000", "#FFFFFF"),
    };
    public static ThemeDef get(int i) { return ALL[Math.max(0, Math.min(ALL.length - 1, i))]; }
}
