package com.miftah.keyboard;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Emoji / kaomoji / symbols panel. Emoji can be drawn with an imported emoji font. */
public class EmojiPanel extends LinearLayout {
    public interface Host {
        void commit(String s);
        void back();
        void del();
        void sendAsImage(String emoji, Typeface tf);
        void sendSticker(String id);
    }
    private final Host host;
    private ThemeDef theme;
    private Typeface emojiTf;
    private final GridView grid;
    private final LinearLayout tabs;
    private final TextView imgToggle;
    private final Map<String, List<String>> cats = new LinkedHashMap<>();
    private volatile boolean loaded;
    private int curTab = 1;
    private boolean asImage = false;
    private final List<String> tabKeys = new ArrayList<>();
    private List<String> shown = new ArrayList<>();
    private boolean wide = false;
    private final Map<String, List<String>> tones = new java.util.HashMap<>();
    private final float d;
    private AnimPanel animPanel;

    private static final String[] KAOMOJI = {
        "(ᵔᴥᵔ)", "¯\\_(ツ)_/¯", "(╯°□°)╯︵ ┻━┻", "ಠ_ಠ", "(づ｡◕‿‿◕｡)づ", "ʕ•ᴥ•ʔ", "(≧▽≦)", "(T_T)", "(^_^)", "(-_-)",
        "(•‿•)", "( ͡° ͜ʖ ͡°)", "(ノಠ益ಠ)ノ", "✧(｡•̀ᴗ-)✧", "٩(◕‿◕｡)۶", "(｡♥‿♥｡)", "(☞ﾟヮﾟ)☞", "\\(^o^)/", "orz", "(；一_一)",
        "o(≧∇≦o)", "ヽ(´▽`)/", "(＾▽＾)", "(•̀ᴗ•́)و", "(ꈍᴗꈍ)", "( ˘ ³˘)♥", "(ಥ﹏ಥ)", "(¬_¬)", "(눈_눈)", "(•ˋ _ ˊ•)"};
    private static final String[] SYMBOLS = {
        "﷽", "ﷺ", "﴾", "﴿", "۞", "۩", "☪", "✿", "❀", "❁", "❃", "✦", "✧", "★", "☆", "♥", "♡", "❤", "❣", "➤", "➜", "➔",
        "❝", "❞", "꧁", "꧂", "༺", "༻", "❖", "◈", "◆", "◇", "●", "○", "■", "□", "▲", "▼", "◀", "▶", "♪", "♫", "☀", "☁",
        "☂", "☺", "☻", "✓", "✔", "✗", "✘", "✪", "✯", "✰", "☑", "☒", "⚡", "☎", "✉", "✂", "✈", "♛", "♚", "♔", "⚜", "☮",
        "☯", "∞", "‰", "‱", "№", "℃", "℉", "«", "»", "‹", "›", "…", "•", "·", "‣", "⁂", "※", "‼", "⁉", "¡", "¿"};

    public EmojiPanel(Context c, Host h, ThemeDef t) {
        super(c);
        host = h; theme = t;
        d = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        tabs = new LinearLayout(c);
        tabs.setOrientation(HORIZONTAL);
        hs.addView(tabs);
        addView(hs, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (40 * d)));
        grid = new GridView(c);
        grid.setVerticalScrollBarEnabled(false);
        addView(grid, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView abc = btn("ABC", 1.2f);
        abc.setOnClickListener(v -> host.back());
        imgToggle = btn("🖼 كصورة: لا", 2.2f);
        imgToggle.setOnClickListener(v -> {
            asImage = !asImage;
            imgToggle.setText(asImage ? "🖼 كصورة: نعم" : "🖼 كصورة: لا");
        });
        TextView del = btn("⌫", 1f);
        del.setOnClickListener(v -> host.del());
        bar.addView(abc); bar.addView(imgToggle); bar.addView(del);
        addView(bar, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (42 * d)));
        // v2.25: stickers live in their own tab of this panel - no new key on the keyboard
        animPanel = new AnimPanel(c, id -> host.sendSticker(id), t);
        animPanel.setVisibility(GONE);
        addView(animPanel, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        applyTheme(t);
        loadAsync(c);
    }

    private TextView btn(String s, float w) {
        TextView tv = new TextView(getContext());
        tv.setText(s); tv.setGravity(Gravity.CENTER); tv.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w);
        lp.setMargins((int) (3 * d), (int) (3 * d), (int) (3 * d), (int) (3 * d));
        tv.setLayoutParams(lp);
        return tv;
    }

    public void applyTheme(ThemeDef t) {
        theme = t;
        setBackgroundColor(t.bg);
        for (int i = 0; i < getChildCount(); i++) { }
        LinearLayout bar = (LinearLayout) getChildAt(2);
        for (int i = 0; i < bar.getChildCount(); i++) {
            TextView tv = (TextView) bar.getChildAt(i);
            tv.setTextColor(t.text);
            GradientDrawable g = new GradientDrawable(); g.setColor(t.special); g.setCornerRadius(8 * d);
            tv.setBackground(g);
        }
        if (animPanel != null) animPanel.applyTheme(t);
        refreshTabs();
    }
    public void setEmojiTypeface(Typeface tf) { emojiTf = tf; if (grid.getAdapter() != null) ((BaseAdapter) grid.getAdapter()).notifyDataSetChanged(); }

    private void loadAsync(final Context c) {
        new Thread(() -> {
            Map<String, List<String>> m = new LinkedHashMap<>();
            Paint p = new Paint();
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("emoji.txt"), "UTF-8"));
                String line, cur = null;
                while ((line = r.readLine()) != null) {
                    if (line.startsWith("## ")) { cur = line.substring(3); m.put(cur, new ArrayList<>()); }
                    else if (cur != null && !line.isEmpty()) {
                        for (String tok : line.split(" ")) {
                            if (tok.isEmpty()) continue;
                            String[] parts = tok.split("\\|");
                            String e = parts[0];
                            if (!p.hasGlyph(e)) continue;
                            m.get(cur).add(e);
                            if (parts.length > 1) { List<String> tl = new ArrayList<>(); tl.add(e); for (int q = 1; q < parts.length; q++) tl.add(parts[q]); tones.put(e, tl); }
                        }
                    }
                }
                r.close();
            } catch (Exception ignored) { }
            final Map<String, List<String>> fm = m;
            post(() -> {
                cats.clear(); cats.putAll(fm); loaded = true;
                tabKeys.clear();
                tabKeys.add("anim");
                tabKeys.add("recent");
                for (String k : cats.keySet()) tabKeys.add(k);
                tabKeys.add("kao"); tabKeys.add("sym");
                curTab = Prefs.recents(getContext()).isEmpty() ? 2 : 1;
                refreshTabs(); select(curTab);
            });
        }).start();
    }

    private String tabIcon(String key) {
        switch (key) {
            case "anim": return "🎬";
            case "recent": return "🕘";
            case "Smileys & Emotion": return "😀";
            case "People & Body": return "👋";
            case "Animals & Nature": return "🐻";
            case "Food & Drink": return "🍔";
            case "Travel & Places": return "✈";
            case "Activities": return "⚽";
            case "Objects": return "💡";
            case "Symbols": return "❤";
            case "Flags": return "🏁";
            case "kao": return "(^_^)";
            case "sym": return "﷽";
            default: return "•";
        }
    }
    private void refreshTabs() {
        tabs.removeAllViews();
        for (int i = 0; i < tabKeys.size(); i++) {
            final int idx = i;
            TextView tv = new TextView(getContext());
            tv.setText(tabIcon(tabKeys.get(i)));
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(18);
            tv.setTextColor(theme.text);
            tv.setPadding((int) (12 * d), 0, (int) (12 * d), 0);
            if (i == curTab) {
                GradientDrawable g = new GradientDrawable(); g.setColor(theme.keyPressed); g.setCornerRadius(10 * d);
                tv.setBackground(g);
            }
            tv.setOnClickListener(v -> select(idx));
            tabs.addView(tv, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    private void select(int idx) {
        if (idx < 0 || idx >= tabKeys.size()) return;
        curTab = idx;
        String key = tabKeys.get(idx);
        wide = false;
        if (key.equals("recent")) shown = Prefs.recents(getContext());
        else if (key.equals("kao")) { shown = java.util.Arrays.asList(KAOMOJI); wide = true; }
        else if (key.equals("sym")) shown = java.util.Arrays.asList(SYMBOLS);
        else shown = cats.get(key) == null ? new ArrayList<String>() : cats.get(key);
        grid.setColumnWidth((int) ((wide ? 112 : 44) * d));
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setAdapter(new Adapter());
        grid.setSelection(0);
        boolean anim = key.equals("anim");
        if (animPanel != null) animPanel.setVisibility(anim ? VISIBLE : GONE);
        grid.setVisibility(anim ? GONE : VISIBLE);
        refreshTabs();
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View cv, ViewGroup parent) {
            TextView tv = cv instanceof TextView ? (TextView) cv : new TextView(getContext());
            final String e = shown.get(i);
            tv.setText(e);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(wide ? 14 : 24);
            tv.setTextColor(theme.text);
            tv.setSingleLine(true);
            tv.setHeight((int) (44 * d));
            boolean isEmoji = tabKeys.size() > curTab && !tabKeys.get(curTab).equals("kao") && !tabKeys.get(curTab).equals("sym");
            tv.setTypeface(isEmoji && emojiTf != null ? emojiTf : Typeface.DEFAULT);
            tv.setOnLongClickListener(v -> {
                List<String> tl = tones.get(e);
                if (tl == null) return false;
                shown = new ArrayList<>(tl);
                notifyDataSetChanged();
                return true;
            });
            tv.setOnClickListener(v -> {
                Prefs.addRecent(getContext(), e);
                if (asImage && isEmojiStr(e)) host.sendAsImage(e, emojiTf); else host.commit(e);
            });
            return tv;
        }
    }
    private boolean isEmojiStr(String s) {
        int cp = s.codePointAt(0);
        return cp > 0x2000;
    }
    public void refreshRecent() { if (curTab < tabKeys.size() && tabKeys.get(curTab).equals("recent")) select(curTab); }

    // ---- v2.25: sticker tab search, typed with the keyboard's own keys ----
    private boolean animActive() {
        return animPanel != null && animPanel.getVisibility() == VISIBLE
                && curTab < tabKeys.size() && tabKeys.get(curTab).equals("anim");
    }
    public boolean isSearching() { return animActive() && animPanel.isSearching(); }
    public void searchType(String s) { if (animActive()) animPanel.searchType(s); }
    public void searchBack() { if (animActive()) animPanel.searchBack(); }
    public void exitSearch() { if (animPanel != null) animPanel.exitSearch(); }
    public void beginStickerSearch() { if (animActive()) animPanel.beginSearch(); }
}
