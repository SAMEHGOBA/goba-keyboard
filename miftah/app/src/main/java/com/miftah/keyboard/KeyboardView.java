package com.miftah.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Custom-drawn keyboard: letters, symbols, number row, arrow row, popups, space-bar cursor ruler. */
public class KeyboardView extends View {
    public static final int C_TEXT = 0, C_SHIFT = -1, C_DEL = -2, C_ENTER = -3, C_SYM = -4, C_LANG = -5, C_SPACE = -6,
            C_LEFT = -7, C_RIGHT = -8, C_UP = -9, C_DOWN = -10, C_SELMODE = -11, C_SELALL = -12, C_COPY = -13,
            C_CUT = -14, C_PASTE = -15, C_SYM2 = -16, C_EMOJI = -17, C_MIC = -18, C_NONE = -19, C_EMAIL = -20;

    public interface Listener {
        void onText(String s);
        void onKey(int code);
        void onLangSelect(String id);
        void onCursorMove(int delta);
        void onFeedback(int code);
    }

    static class Key {
        String label = "", shiftLabel = null, text = null, hint = null;
        int code = C_TEXT;
        float weight = 1f;
        boolean repeat, special;
        List<String> alts = new ArrayList<>();
        List<String> altIds = null; // for language key
        float x0, x1, y0, y1;
        int rowType; // 0 letters, 1 number, 2 arrows, 3 bottom
    }
    static class PState {
        Key key; float downX, downY, lastCursorX; boolean longDone, moved, repeating;
        boolean inStrip; // v2.19: finger is actually up in the long-press strip, not still on the key
        int altSel = -1; Runnable longRun, repRun;
    }

    private Listener listener;
    private ThemeDef theme = ThemeDef.get(0);
    private static final Typeface LETTER_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private Typeface typeface = LETTER_MEDIUM;
    // v2.22: Material 3 Expressive press motion
    private float pressScale = 1f;
    private android.animation.ValueAnimator pressAnim;
    private LayoutDef layout;
    private List<LayoutDef> enabledLangs = new ArrayList<>();
    private final List<List<Key>> rows = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Integer, PState> pointers = new HashMap<>();
    private float density;
    private int keyAlpha = 255, keyRadiusDp = 7;
    private boolean photoMode = false;
    private float heightScale = 1f;
    private int cols = 10;          // v2.38: uniform grid width, set in rebuild()
    private float labelScale = 1f;  // v2.38: «حجم الحروف», glyph only
    private boolean numberRow = true, arrowRow = true, arabicDigits = false, previewOn = true;
    private int mode = 0; // 0 letters, 1 symbols1, 2 symbols2
    private int shift = 0; // 0 off, 1 once, 2 caps lock
    private boolean selectMode = false, micOn = false;
    private String enterLabel = "↵";
    // v2.12: the @ key opens a short list of mail suffixes
    static final String[] EMAIL_OPTS = {"@", "@gmail.com", "@hotmail.com", "@yahoo.com"};
    static final String MIC_TOKEN = "\u0000mic"; // stands for the microphone inside the emoji strip
    private Key menuKey;
    private int menuSel = -1;
    private final RectF menuRect = new RectF();
    private long lastShiftTap = 0;
    private PState popupOwner = null;

    public KeyboardView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setListener(Listener l) { listener = l; }
    public void setTheme(ThemeDef t) { theme = t; invalidate(); }
    /** Key opacity, corner radius and whether a photo sits behind the keys (v2.8 skin). */
    public void setSkin(int alphaPct, int radiusDp, boolean photo) {
        keyAlpha = (int) (255f * Math.max(10, Math.min(100, alphaPct)) / 100f);
        keyRadiusDp = Math.max(0, Math.min(26, radiusDp));
        photoMode = photo;
        invalidate();
    }
    public void setTypeface(Typeface t) { typeface = t == null ? LETTER_MEDIUM : t; invalidate(); }
    public void setOptions(float hs, boolean nr, boolean ar, boolean ad, boolean pv) {
        heightScale = hs; numberRow = nr; arrowRow = ar; arabicDigits = ad; previewOn = pv;
        labelScale = Prefs.labelScale(getContext());   // v2.38
        rebuild(); requestLayout();
    }
    public void setLanguages(List<LayoutDef> langs, LayoutDef cur) {
        enabledLangs = langs; layout = cur; mode = 0; rebuild(); invalidate();
    }
    public LayoutDef getLayout() { return layout; }
    public void setShift(int s) { if (shift != s) { shift = s; invalidate(); } }
    public int getShift() { return shift; }
    public void setEnterLabel(String s) { enterLabel = s; invalidate(); }
    public void setMicOn(boolean b) { micOn = b; invalidate(); }
    public boolean isSelectMode() { return selectMode; }
    public void setSelectMode(boolean b) { selectMode = b; invalidate(); }
    public int getMode() { return mode; }
    public void backToLetters() { if (mode != 0) { mode = 0; rebuild(); invalidate(); } }

    private float dp(float v) { return v * density; }

    private Key k(String label, int code, float w) {
        Key key = new Key(); key.label = label; key.code = code; key.weight = w; key.special = true; return key;
    }
    private Key tk(String t, float w) {
        Key key = new Key(); key.label = t; key.text = t; key.weight = w; return key;
    }

    private void rebuild() {
        closeMenu();
        rows.clear();
        if (layout == null) return;
        boolean ad = arabicDigits && (layout.lang.equals("ar") || layout.lang.equals("fa") || layout.lang.equals("ur"));
        if (numberRow) {
            List<Key> r = new ArrayList<>();
            String digits = ad ? "١٢٣٤٥٦٧٨٩٠" : "1234567890";
            for (int i = 0; i < 10; i++) r.add(tk(String.valueOf(digits.charAt(i)), 1f));
            for (Key x : r) x.rowType = 1;
            rows.add(r);
        }
        if (mode == 0) {
            int n = layout.rows.size();
            for (int ri = 0; ri < n; ri++) {
                List<Key> r = new ArrayList<>();
                boolean last = ri == n - 1 && n >= 3;

                for (LayoutDef.KeyDef d : layout.rows.get(ri)) {
                    Key key = new Key();
                    key.label = d.base; key.shiftLabel = d.shift; key.text = d.base; key.alts = d.alts;
                    if (layout.latin && !layout.pinyin && d.base.length() == 1 && Prefs.sp(getContext()).getBoolean("symbol_hints", true)) {
                        int at = "qwertyuiopasdfghjklzxcvbnm".indexOf(d.base.charAt(0));
                        if (at >= 0) {
                            key.hint = String.valueOf("~`=\\{}[]<>@#$%&-+()*\"':;!?".charAt(at));
                            key.alts = new ArrayList<>(d.alts);
                            key.alts.remove(key.hint);
                            key.alts.add(0, key.hint); // v2.10: the symbol (@ on a) comes first in the strip
                        }
                    } else if (!layout.latin && !layout.pinyin && d.shift != null && !d.shift.isEmpty()
                            && Prefs.sp(getContext()).getBoolean("symbol_hints", true)) {
                        // v2.32: the Arabic keys get the same corner glyph, from the symbol the
                        // documented Arabic (101) layout gives that key when shifted
                        key.hint = d.shift;
                        key.alts = new ArrayList<>(d.alts);
                        key.alts.remove(key.hint);
                        key.alts.add(0, key.hint);
                    }
                    r.add(key);
                }
                if (last) { Key del = k("⌫", C_DEL, 1f); del.repeat = true; r.add(del); }
                rows.add(r);
            }
            if (layout.rows.size() < 3) { // keep delete reachable on small layouts
                List<Key> r = rows.get(rows.size() - 1);
                Key del = k("⌫", C_DEL, 1f); del.repeat = true; r.add(del);
            }
        } else {
            String[][] p1 = {
                {"@", "#", "$", "%", "&", "-", "+", "(", ")", "/"},
                {"!", "\"", "'", ":", ";", ",", "?", "*", "=", "_"},
                {"؟", "،", "؛", "…", "~", "<", ">", "«", "»"}};
            String[][] p2 = {
                {"~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆"},
                {"£", "€", "¢", "¥", "^", "°", "{", "}", "[", "]"},
                {"\\", "©", "®", "™", "≈", "≠", "±", "§"}};
            if (layout.pinyin && mode == 1) p1[1] = new String[]{"，", "。", "？", "！", "、", "：", "；", "“", "”", "…"};
            String[][] src = mode == 1 ? p1 : p2;
            for (int ri = 0; ri < 3; ri++) {
                List<Key> r = new ArrayList<>();
                if (ri == 2) r.add(k(mode == 1 ? "=\\<" : "1/2", C_SYM2, 1.4f));
                for (String s : src[ri]) r.add(tk(s, 1f));
                if (ri == 2) { Key del = k("⌫", C_DEL, 1.4f); del.repeat = true; r.add(del); }
                rows.add(r);
            }
        }
        // bottom row: no separate language key (v2.7) - the space bar shows the language and switches it
        List<Key> b = new ArrayList<>();
        b.add(k("⇧", C_SHIFT, 1f));   // v2.38: shift moved here from the last letter row
        b.add(k(mode == 0 ? "?123" : "ABC", C_SYM, 1f));
        Key emo = k("😀", C_EMOJI, 0.85f);
        // v2.14: the emoji key's long-press strip holds the microphone plus the punctuation
        emo.alts.add(MIC_TOKEN);
        String[] pa = {layout.period, "?", layout.comma, "!", ":", ";"};
        for (String x : pa) if (!emo.alts.contains(x)) emo.alts.add(x);
        b.add(emo);
        b.add(k("@", C_EMAIL, 0.8f)); // tap = list of @ / @gmail.com / @hotmail.com / @yahoo.com
        Key sp = k("", C_SPACE, 7f); sp.special = false;
        if (enabledLangs.size() > 1) { // long-press the space bar = language list
            sp.altIds = new ArrayList<>();
            for (LayoutDef d : enabledLangs) { sp.alts.add(d.name); sp.altIds.add(d.id); }
        }
        b.add(sp);
        b.add(k(enterLabel, C_ENTER, 1.25f));
        rows.add(b);
        if (arrowRow) {
            // v2.11: the arrow row is arrows only, four big keys across the full width, order ◀ ▲ ▼ ▶
            List<Key> a = new ArrayList<>();
            Key l = k("◀", C_LEFT, 1f), u = k("▲", C_UP, 1f), d = k("▼", C_DOWN, 1f), r2 = k("▶", C_RIGHT, 1f);
            l.repeat = u.repeat = d.repeat = r2.repeat = true;
            // v2.17: left+right side by side, small gap, then up+down side by side
            Key g = new Key(); g.code = C_NONE; g.weight = 0.4f;
            a.add(u); a.add(d); a.add(g); a.add(l); a.add(r2); // v2.18: up/down left, left/right right
            rows.add(a);
        }
        for (int i = 0; i < rows.size(); i++) {
            List<Key> r = rows.get(i);
            int type = i == rows.size() - 1 && arrowRow ? 2 : (i == rows.size() - (arrowRow ? 2 : 1) ? 3 : (numberRow && i == 0 ? 1 : 0));
            for (Key x : r) x.rowType = type;
        }
        // v2.38: one column width for every key. The grid is as wide as the busiest row; the arrow
        // row keeps its own even split, and the space bar spans whatever is left on the bottom row.
        cols = 1;
        int bottomIdx = rows.size() - (arrowRow ? 2 : 1);
        for (int i = 0; i < rows.size(); i++) {
            if (i == bottomIdx || (arrowRow && i == rows.size() - 1)) continue;
            cols = Math.max(cols, rows.get(i).size());
        }
        if (getWidth() > 0) layoutKeys(getWidth());
    }

    private float rowHeight(int type) {
        float base = 50f * heightScale;
        if (type == 1) return dp(base * 0.80f);
        if (type == 2) return dp(base * 0.80f);
        return dp(base);
    }
    private float totalHeight() {
        float h = dp(4);
        for (List<Key> r : rows) h += rowHeight(r.get(0).rowType);
        return h;
    }
    @Override protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), (int) totalHeight());
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { layoutKeys(w); }

    /**
     * v2.38: every key is one column wide, so a 13-key row and a 10-key row no longer give
     * different key sizes. The leftover width on a shorter row is spread as equal gaps, and the
     * space bar takes the columns left over on the bottom row. The arrow row keeps its own even
     * split: four big keys are the point of that row.
     */
    private void layoutKeys(int w) {
        float y = dp(2);
        float side = dp(3);
        float avail = w - 2 * side;
        int n = rows.size();
        int bottomIdx = n - (arrowRow ? 2 : 1);
        float col = cols > 0 ? avail / cols : avail / 10f;
        for (int ri = 0; ri < n; ri++) {
            List<Key> r = rows.get(ri);
            float rh = rowHeight(r.get(0).rowType);
            int cnt = r.size();
            boolean arrows = arrowRow && ri == n - 1;
            float[] widths = new float[cnt];
            float[] gaps = new float[cnt];
            if (arrows) {
                float tw = 0;
                for (Key kk : r) tw += kk.weight;
                for (int i = 0; i < cnt; i++) widths[i] = avail * r.get(i).weight / tw;
            } else if (ri == bottomIdx) {
                int spaceAt = -1;
                for (int i = 0; i < cnt; i++) if (r.get(i).code == C_SPACE) spaceAt = i;
                for (int i = 0; i < cnt; i++) widths[i] = col;
                if (spaceAt >= 0) widths[spaceAt] = col * Math.max(1, cols - (cnt - 1));
            } else {
                for (int i = 0; i < cnt; i++) widths[i] = col;
                float left = avail - col * cnt;
                if (cnt > 1 && left > 0) for (int i = 0; i < cnt - 1; i++) gaps[i] = left / (cnt - 1);
            }
            float x = side;
            for (int i = 0; i < cnt; i++) {
                Key kk = r.get(i);
                kk.x0 = x; kk.x1 = x + widths[i]; kk.y0 = y; kk.y1 = y + rh;
                x += widths[i] + gaps[i];
            }
            y += rh;
        }
    }

    /** v2.32: a corner glyph is for a mark or a punctuation symbol, never for another letter. */
    private static boolean isSymbolish(String v) {
        int cp = v.codePointAt(0);
        if (Character.getType(cp) == Character.NON_SPACING_MARK) return true;
        return !Character.isLetter(cp);
    }

    private String labelOf(Key key) {
        String s;
        if (key.code == C_TEXT && key.shiftLabel != null) s = shift > 0 ? key.shiftLabel : key.label;
        else if (key.code == C_SPACE) s = layout == null ? "" : layout.name;
        else if (key.code == C_SHIFT) s = shift == 2 ? "⇪" : "⇧";
        else if (key.code == C_LANG && layout != null) s = layout.shortName;
        else s = key.label;
        if (!s.isEmpty() && s.length() <= 2 && Character.getType(s.codePointAt(0)) == Character.NON_SPACING_MARK) s = "◌" + s;
        return s;
    }

    @Override protected void onDraw(Canvas c) {
        if (!photoMode) c.drawColor(theme.bg);
        float gap = dp(2.5f);
        for (List<Key> r : rows) {
            for (Key key : r) {
                if (key.code == C_NONE) continue;
                boolean pressed = false;
                for (PState p : pointers.values()) if (p.key == key) pressed = true;
                int fill = pressed ? theme.keyPressed : (key.special ? theme.special : theme.key);
                if (key.code == C_SHIFT && shift > 0) fill = theme.accent;
                if (key.code == C_SELMODE && selectMode) fill = theme.accent;
                if (key.code == C_ENTER) fill = theme.accent;
                if (key.code == C_MIC && micOn) fill = 0xFFE5484D;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(fill);
                paint.setAlpha(keyAlpha);
                rect.set(key.x0 + gap, key.y0 + gap, key.x1 - gap, key.y1 - gap);
                if (pressed && pointers.size() == 1) {
                    // v2.22: the key dips in place, it does not move or resize its slot
                    float cx = rect.centerX(), cy = rect.centerY();
                    float sx = rect.width() * pressScale / 2f, sy = rect.height() * pressScale / 2f;
                    rect.set(cx - sx, cy - sy, cx + sx, cy + sy);
                }
                // shape scale: letters on the medium corner, special keys one step up
                float kr = key.special ? dp(Math.min(28, keyRadiusDp + 4)) : dp(keyRadiusDp);
                c.drawRoundRect(rect, kr, kr, paint);
                String label = labelOf(key);
                if (label.isEmpty()) continue;
                boolean onAccent = fill == theme.accent;
                paint.setColor(onAccent ? theme.accentText : theme.text);
                paint.setTypeface(key.special && key.code != C_SPACE ? Typeface.DEFAULT : typeface);
                float rh = key.y1 - key.y0;
                float size = key.special ? rh * 0.34f : rh * 0.46f;
                if (key.code == C_TEXT && labelScale != 1f) size *= labelScale;   // v2.38: glyph only
                if (key.code == C_SPACE) { size = rh * 0.28f; paint.setColor(theme.subtext); }
                if (key.rowType == 2 && (key.code == C_SELMODE || key.code == C_SELALL || key.code == C_COPY || key.code == C_CUT || key.code == C_PASTE)) size = rh * 0.36f;
                paint.setTextSize(size);
                paint.setTextAlign(Paint.Align.CENTER);
                float maxW = (key.x1 - key.x0) - gap * 4;
                while (paint.measureText(label) > maxW && size > dp(8)) { size -= dp(1); paint.setTextSize(size); }
                float ty = (key.y0 + key.y1) / 2f - (paint.descent() + paint.ascent()) / 2f;
                c.drawText(label, (key.x0 + key.x1) / 2f, ty, paint);
                if (key.hint != null && key.code == C_TEXT) {
                    boolean mark = Character.getType(key.hint.codePointAt(0)) == Character.NON_SPACING_MARK;
                    paint.setTypeface(Typeface.DEFAULT);
                    paint.setTextSize(rh * (mark ? 0.30f : 0.24f));
                    paint.setColor(mark ? theme.text : theme.subtext);
                    paint.setTextAlign(Paint.Align.RIGHT);
                    c.drawText(mark ? "\u200d" + key.hint : key.hint,
                            key.x1 - gap * 2.5f, key.y0 + gap + rh * (mark ? 0.30f : 0.26f), paint);
                } else if (!key.alts.isEmpty() && key.code == C_TEXT && key.alts.size() > 0 && key.shiftLabel != null && !key.alts.get(0).equals(label)) {
                    paint.setTypeface(Typeface.DEFAULT);
                    paint.setTextSize(rh * 0.22f);
                    paint.setColor(theme.subtext);
                    paint.setTextAlign(Paint.Align.RIGHT);
                    String hint = key.alts.get(0);
                    if (Character.getType(hint.codePointAt(0)) == Character.NON_SPACING_MARK) hint = "◌" + hint;
                    c.drawText(hint, key.x1 - gap * 2.5f, key.y0 + gap + rh * 0.24f, paint);
                }
            }
        }
        // v2.19: the key preview bubble is gone - Sam asked for no bubble over the key he presses
        // mail-suffix list (v2.12)
        if (menuKey != null) {
            layoutMenu();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.popup);
            c.drawRoundRect(menuRect, dp(28), dp(28), paint);
            float rowH = (menuRect.bottom - menuRect.top) / EMAIL_OPTS.length;
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < EMAIL_OPTS.length; i++) {
                float ty0 = menuRect.top + i * rowH;
                if (i == menuSel) {
                    paint.setColor(theme.accent);
                    rect.set(menuRect.left + dp(3), ty0 + dp(3), menuRect.right - dp(3), ty0 + rowH - dp(3));
                    c.drawRoundRect(rect, dp(8), dp(8), paint);
                }
                paint.setColor(i == menuSel ? theme.accentText : theme.text);
                paint.setTextSize(rowH * 0.40f);
                c.drawText(EMAIL_OPTS[i], (menuRect.left + menuRect.right) / 2f,
                        ty0 + rowH / 2f - (paint.descent() + paint.ascent()) / 2f, paint);
            }
        }
        // alternatives strip
        if (popupOwner != null && popupOwner.longDone && popupOwner.key != null && !popupOwner.key.alts.isEmpty()) {
            Key key = popupOwner.key;
            int n = key.alts.size();
            float cw = altCellW(key), ch = (key.y1 - key.y0) * 1.1f;
            boolean lang = key.altIds != null;
            float total = cw * n;
            // v2.19: one geometry for the drawing and for the finger, and it never covers the key itself
            stripRect(key, rect);
            float x0 = rect.left, y0 = rect.top;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.popup);
            rect.set(x0, y0, x0 + total, y0 + ch);
            c.drawRoundRect(rect, dp(28), dp(28), paint);
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < n; i++) {
                boolean sel = i == popupOwner.altSel;
                if (sel) {
                    paint.setColor(theme.accent);
                    rect.set(x0 + i * cw + dp(2), y0 + dp(2), x0 + (i + 1) * cw - dp(2), y0 + ch - dp(2));
                    c.drawRoundRect(rect, dp(8), dp(8), paint);
                }
                paint.setColor(sel ? theme.accentText : theme.text);
                paint.setTypeface(typeface);
                float tsize = lang ? ch * 0.28f : ch * 0.5f;
                paint.setTextSize(tsize);
                String t = key.alts.get(i);
                if (MIC_TOKEN.equals(t)) t = "🎤";
                else if (!lang && Character.getType(t.codePointAt(0)) == Character.NON_SPACING_MARK) t = "◌" + t;
                while (paint.measureText(t) > cw - dp(6) && tsize > dp(8)) { tsize -= dp(1); paint.setTextSize(tsize); }
                c.drawText(t, x0 + (i + 0.5f) * cw, y0 + ch / 2 - (paint.descent() + paint.ascent()) / 2, paint);
            }
        }
    }

    /** Width of one cell in the long-press strip; shrinks so the whole list fits the screen. */
    private float altCellW(Key key) {
        int n = Math.max(1, key.alts.size());
        float cw = key.altIds != null ? dp(86) : Math.max(dp(40), key.x1 - key.x0);
        float max = getWidth() - dp(4);
        if (cw * n > max) cw = Math.max(dp(26), max / n);
        return cw;
    }

    /** Where the long-press strip sits: above the key, or under it when there is no room above. */
    private void stripRect(Key key, RectF out) {
        int n = Math.max(1, key.alts.size());
        float cw = altCellW(key), ch = (key.y1 - key.y0) * 1.1f;
        float total = cw * n;
        float x0 = Math.max(0, Math.min(getWidth() - total, (key.x0 + key.x1) / 2f - total / 2));
        float y0 = key.y0 - ch;
        if (y0 < dp(2)) y0 = key.y1;
        out.set(x0, y0, x0 + total, y0 + ch);
    }

    private void openMenu(Key key) { menuKey = key; menuSel = -1; invalidate(); }
    private void closeMenu() { if (menuKey != null) { menuKey = null; menuSel = -1; invalidate(); } }

    private void layoutMenu() {
        if (menuKey == null) return;
        float w = dp(150), rowH = dp(38), h = rowH * EMAIL_OPTS.length;
        float x = (menuKey.x0 + menuKey.x1) / 2f - w / 2f;
        x = Math.max(dp(4), Math.min(getWidth() - w - dp(4), x));
        float y = menuKey.y0 - h - dp(6);
        if (y < 0) y = menuKey.y1 + dp(6);
        menuRect.set(x, y, x + w, y + h);
    }
    private int menuHit(float x, float y) {
        layoutMenu();
        if (!menuRect.contains(x, y)) return -1;
        float rowH = (menuRect.bottom - menuRect.top) / EMAIL_OPTS.length;
        int i = (int) ((y - menuRect.top) / rowH);
        return Math.max(0, Math.min(EMAIL_OPTS.length - 1, i));
    }

    private Key keyAt(float x, float y) {
        // v2.19: the key whose centre is nearest wins, so a touch right on the line between two
        // keys goes to the closer one instead of always to the one drawn first
        for (List<Key> r : rows) {
            if (y < r.get(0).y0 - dp(1) || y > r.get(0).y1 + dp(1)) continue;
            Key best = null; float bd = Float.MAX_VALUE;
            for (Key key : r) {
                if (key.code == C_NONE) continue;
                if (x >= key.x0 && x <= key.x1) {
                    float c = Math.abs(x - (key.x0 + key.x1) / 2f);
                    if (c < bd) { bd = c; best = key; }
                }
            }
            if (best != null) return best;
            for (Key key : r) { // x is off the end of this row: nearest key in it
                if (key.code == C_NONE) continue;
                float d = Math.min(Math.abs(x - key.x0), Math.abs(x - key.x1));
                if (d < bd) { bd = d; best = key; }
            }
            return best;
        }
        // finger slightly above/below every row: nearest row, then the key under x
        float bdy = Float.MAX_VALUE;
        List<Key> near = null;
        for (List<Key> r : rows) {
            float d = Math.min(Math.abs(y - r.get(0).y0), Math.abs(y - r.get(0).y1));
            if (d < bdy) { bdy = d; near = r; }
        }
        Key best = null;
        if (near != null) for (Key key : near) if (key.code != C_NONE && x >= key.x0 && x <= key.x1) best = key;
        return best;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (menuKey != null) { // the mail-suffix list is open: this touch picks from it or closes it
            switch (act) {
                case MotionEvent.ACTION_DOWN:
                    menuSel = menuHit(e.getX(), e.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    menuSel = menuHit(e.getX(), e.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP: {
                    int sel = menuSel;
                    closeMenu();
                    if (sel >= 0 && listener != null) listener.onText(EMAIL_OPTS[sel]);
                    return true;
                }
                default: return true;
            }
        }
        int idx = e.getActionIndex();
        int id = e.getPointerId(idx);
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: down(id, e.getX(idx), e.getY(idx)); break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) move(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: up(id, e.getX(idx), e.getY(idx), false); break;
            case MotionEvent.ACTION_CANCEL:
                for (Integer pid : new ArrayList<>(pointers.keySet())) up(pid, 0, 0, true);
                break;
            default: break;
        }
        return true;
    }

    private void down(int id, float x, float y) {
        final Key key = keyAt(x, y);
        if (key == null || key.code == C_NONE) return;
        final PState p = new PState();
        p.key = key; p.downX = x; p.downY = y; p.lastCursorX = x;
        pointers.put(id, p);
        animatePress(true);
        if (listener != null) listener.onFeedback(key.code);
        if (key.repeat) {
            fire(key);
            p.repeating = true;
            p.repRun = new Runnable() { @Override public void run() {
                if (!pointers.containsValue(p)) return;
                fire(key);
                handler.postDelayed(this, 55);
            } };
            handler.postDelayed(p.repRun, 380);
        } else if (!key.alts.isEmpty()) {
            p.longRun = () -> {
                if (!pointers.containsValue(p)) return;
                p.longDone = true; popupOwner = p;
                // a symbol hint or the microphone can sit at the front of the strip; start on the first
                // plain option so a long press and release never types "@" or starts the mic by accident
                boolean actionFirst = key.hint != null || (!key.alts.isEmpty() && MIC_TOKEN.equals(key.alts.get(0)));
                p.altSel = actionFirst ? Math.max(0, Math.min(1, key.alts.size() - 1)) : 0;
                if (key.altIds != null) {
                    for (int i = 0; i < enabledLangs.size(); i++)
                        if (layout != null && enabledLangs.get(i).id.equals(layout.id)) p.altSel = i;
                }
                invalidate();
            };
            handler.postDelayed(p.longRun, Prefs.longPressMs(getContext()));
        }
        invalidate();
    }

    private void move(int id, float x, float y) {
        PState p = pointers.get(id);
        if (p == null || p.key == null) return;
        Key key = p.key;
        if (p.longDone && popupOwner == p) {
            int n = Math.max(1, key.alts.size());
            stripRect(key, rect);
            float cw = (rect.right - rect.left) / n;
            // v2.19: an alternative only counts when the finger really went up into the strip.
            // Staying on the key keeps the plain letter, which is what typed the wrong letter before.
            p.inStrip = y >= rect.top && y <= rect.bottom;
            int sel = (int) Math.floor((x - rect.left) / cw);
            sel = Math.max(0, Math.min(n - 1, sel));
            if (p.inStrip && sel != p.altSel) { p.altSel = sel; invalidate(); }
            return;
        }
        if (key.code == C_SPACE && Prefs.sp(getContext()).getBoolean("space_lang", true)) {
            if (Math.abs(x - p.downX) > dp(12)) p.moved = true;
            return;
        }
        if (key.code == C_SPACE) {
            float step = dp(13);
            float dx = x - p.lastCursorX;
            if (Math.abs(x - p.downX) > dp(12)) p.moved = true;
            if (p.moved) {
                while (Math.abs(dx) >= step) {
                    int dir = dx > 0 ? 1 : -1;
                    if (listener != null) { listener.onCursorMove(dir); }
                    p.lastCursorX += dir * step;
                    dx = x - p.lastCursorX;
                }
            }
        } else {
            // v2.19: slide to another key only once the finger is clearly inside it (6dp in from its
            // edges). Before this, a 40dp slide was enough to swap the letter for its neighbour.
            if (key.repeat || p.repeating) return;
            Key nk = keyAt(x, y);
            if (nk == null || nk == key) return;
            float m = dp(6);
            boolean inside = x >= nk.x0 + m && x <= nk.x1 - m && y >= nk.y0 && y <= nk.y1;
            if (inside) {
                cancelTimers(p);
                p.key = nk; p.downX = x; p.downY = y; p.longDone = false; p.inStrip = false;
                invalidate();
            }
        }
    }

    /** v2.22: press/release motion on the key itself (M3 expressive: quick in, slower out). */
    private void animatePress(final boolean down) {
        if (pressAnim != null) pressAnim.cancel();
        pressAnim = android.animation.ValueAnimator.ofFloat(pressScale, down ? 0.93f : 1f);
        pressAnim.setDuration(down ? 90 : 170);
        pressAnim.setInterpolator(new android.view.animation.DecelerateInterpolator());
        pressAnim.addUpdateListener(a -> { pressScale = (Float) a.getAnimatedValue(); invalidate(); });
        pressAnim.start();
    }

    private void cancelTimers(PState p) {
        if (p.longRun != null) handler.removeCallbacks(p.longRun);
        if (p.repRun != null) handler.removeCallbacks(p.repRun);
    }

    private void up(int id, float x, float y, boolean cancel) {
        PState p = pointers.remove(id);
        if (p == null) return;
        cancelTimers(p);
        Key key = p.key;
        if (popupOwner == p) popupOwner = null;
        if (!cancel && key != null) {
            if (p.longDone && p.inStrip && p.altSel >= 0 && p.altSel < key.alts.size()) {
                if (key.altIds != null) {
                    String lid = key.altIds.get(p.altSel);
                    if (listener != null && (layout == null || !lid.equals(layout.id))) listener.onLangSelect(lid);
                }
                else if (listener != null) {
                    String alt = key.alts.get(p.altSel);
                    if (MIC_TOKEN.equals(alt)) listener.onKey(C_MIC); else listener.onText(alt);
                    afterLetter();
                }
            } else if (p.longDone) {
                // v2.19: the strip opened but the finger never went up to it, so this was a plain press:
                // type the key itself instead of the first alternative (ا instead of أ, ث instead of ت...)
                if (key.code == C_TEXT || key.code == C_EMOJI || key.code == C_EMAIL) fire(key);
            } else if (key.repeat) {
                // already fired on down
            } else if (key.code == C_SPACE && p.moved) {
                if (Prefs.sp(getContext()).getBoolean("space_lang", true) && enabledLangs.size() > 1 && Math.abs(x - p.downX) > dp(50)) {
                    int cur = 0;
                    for (int i = 0; i < enabledLangs.size(); i++) if (layout != null && enabledLangs.get(i).lang.equals(layout.lang)) cur = i;
                    int n = enabledLangs.size();
                    int nx = x > p.downX ? (cur + 1) % n : (cur + n - 1) % n;
                    if (listener != null) listener.onLangSelect(enabledLangs.get(nx).id);
                }
            } else {
                fire(key);
            }
        }
        if (pointers.isEmpty()) animatePress(false);
        invalidate();
    }

    private void afterLetter() {
        if (shift == 1) { shift = 0; invalidate(); }
    }

    private void fire(Key key) {
        if (listener == null) return;
        switch (key.code) {
            case C_TEXT: {
                String t = (key.shiftLabel != null && shift > 0) ? key.shiftLabel : key.text;
                listener.onText(t);
                afterLetter();
                break;
            }
            case C_SHIFT: {
                long now = System.currentTimeMillis();
                if (shift == 2) shift = 0;
                else if (now - lastShiftTap < 350) shift = 2;
                else shift = shift == 0 ? 1 : 0;
                lastShiftTap = now;
                invalidate();
                break;
            }
            case C_SYM: mode = mode == 0 ? 1 : 0; rebuild(); layoutKeys(getWidth()); invalidate(); break;
            case C_SYM2: mode = mode == 1 ? 2 : 1; rebuild(); layoutKeys(getWidth()); invalidate(); break;
            case C_SELMODE: selectMode = !selectMode; invalidate(); listener.onKey(key.code); break;
            case C_EMAIL: openMenu(key); break;
            default: listener.onKey(key.code);
        }
    }
}
