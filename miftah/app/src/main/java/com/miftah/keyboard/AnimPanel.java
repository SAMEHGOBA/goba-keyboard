package com.miftah.keyboard;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Sticker tab: a search box over the offline animation set, one tap sends the sticker. */
public class AnimPanel extends LinearLayout {
    public interface Host { void sendSticker(String id); }

    private final Host host;
    private ThemeDef theme;
    private final float d;
    private final LinearLayout searchRow;
    private final TextView searchBar, searchClear, info;
    private final GridView grid;
    private final List<String> all = new ArrayList<>();
    private final Map<String, List<String>> keys = new LinkedHashMap<>();
    private List<String> shown = new ArrayList<>();
    private String query = "", activeQuery = "";
    private boolean searching = false;

    public AnimPanel(Context c, Host h, ThemeDef t) {
        super(c);
        host = h;
        theme = t;
        d = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        load(c);

        searchRow = new LinearLayout(c);
        searchRow.setOrientation(HORIZONTAL);
        searchBar = new TextView(c);
        searchBar.setTextSize(13);
        searchBar.setSingleLine(true);
        searchBar.setEllipsize(android.text.TextUtils.TruncateAt.END);
        searchBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        searchBar.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
        searchBar.setOnClickListener(v -> beginSearch());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        slp.setMargins((int) (4 * d), (int) (2 * d), (int) (4 * d), (int) (2 * d));
        searchClear = new TextView(c);
        searchClear.setText("✕");
        searchClear.setTextSize(13);
        searchClear.setGravity(Gravity.CENTER);
        searchClear.setOnClickListener(v -> { query = ""; searching = false; applyFilter(); });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams((int) (34 * d), ViewGroup.LayoutParams.MATCH_PARENT);
        clp.setMargins(0, (int) (2 * d), (int) (4 * d), (int) (2 * d));
        searchRow.addView(searchBar, slp);
        searchRow.addView(searchClear, clp);
        addView(searchRow, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (34 * d)));

        info = new TextView(c);
        info.setTextSize(11);
        info.setPadding((int) (16 * d), (int) (1 * d), (int) (16 * d), (int) (1 * d));
        addView(info, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        grid = new GridView(c);
        grid.setVerticalScrollBarEnabled(false);
        grid.setColumnWidth((int) (64 * d));
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setHorizontalSpacing((int) (2 * d));
        grid.setVerticalSpacing((int) (2 * d));
        grid.setAdapter(new Adapter());
        addView(grid, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        applyFilter();
    }

    private void load(Context c) {
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("anim/anim.txt"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                int bar = line.indexOf('|');
                if (bar <= 0) continue;
                String id = line.substring(0, bar).trim();
                if (id.isEmpty()) continue;
                all.add(id);
                List<String> kw = new ArrayList<>();
                for (String w : line.substring(bar + 1).split(",")) {
                    String n = ClipPanel.norm(w).trim();
                    if (!n.isEmpty()) kw.add(n);
                }
                keys.put(id, kw);
            }
            r.close();
        } catch (Throwable ignored) { }
    }

    public void applyTheme(ThemeDef t) {
        theme = t;
        setBackgroundColor(t.bg);
        styleSearch();
        info.setTextColor(t.subtext);
        ((BaseAdapter) grid.getAdapter()).notifyDataSetChanged();
    }

    // ---- search, driven by the keyboard's own keys (an IME window cannot host an EditText) ----
    public boolean isSearching() { return searching; }

    public void beginSearch() { searching = true; applyFilter(); }

    public void exitSearch() {
        if (!searching && query.isEmpty()) return;
        searching = false;
        query = "";
        applyFilter();
    }

    public void searchType(String s) {
        searching = true;
        if (query.length() >= 40) return;
        query = query + s;
        applyFilter();
    }

    public void searchBack() {
        if (!searching) return;
        if (query.isEmpty()) { exitSearch(); return; }
        query = query.substring(0, query.length() - 1);
        applyFilter();
    }

    /** A short word must match a keyword exactly, so «يد» does not drag in «عيد». Longer words match inside. */
    private static boolean hits(List<String> kw, String t) {
        for (String k : kw) {
            if (k.equals(t)) return true;
            if (t.length() >= 3 && k.contains(t)) return true;
        }
        return false;
    }

    private void applyFilter() {
        activeQuery = ClipPanel.norm(query).trim();
        if (activeQuery.isEmpty()) {
            shown = new ArrayList<>(all);
        } else {
            String[] toks = activeQuery.split("\\s+");
            List<String> out = new ArrayList<>();
            for (String id : all) {
                List<String> kw = keys.get(id);
                if (kw == null) continue;
                boolean ok = true;
                for (String t : toks) if (!hits(kw, t)) { ok = false; break; }
                if (ok) out.add(id);
            }
            shown = out;
        }
        ((BaseAdapter) grid.getAdapter()).notifyDataSetChanged();
        grid.setSelection(0);
        styleSearch();
        refreshInfo();
    }

    private void refreshInfo() {
        if (info == null) return;
        info.setTextColor(theme.subtext);
        if (activeQuery.isEmpty()) {
            info.setText(ClipPanel.ar(shown.size()) + " ملصق متحرك، شغّال من غير إنترنت • الرسومات Twemoji (CC-BY 4.0)");
        } else if (shown.isEmpty()) {
            info.setText("مفيش ملصق للكلمة دي. جرّب كلمة تانية زي «حب» أو «مبروك» أو «تمام».");
        } else {
            info.setText(ClipPanel.ar(shown.size()) + " ملصق للكلمة دي • دوس على اللي يعجبك يتبعت");
        }
    }

    private void styleSearch() {
        if (searchBar == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setColor(theme.key);
        g.setCornerRadius(17 * d);
        if (searching) g.setStroke(Math.max(1, (int) (1.5f * d)), theme.accent);
        searchBar.setBackground(g);
        searchBar.setTextColor(query.isEmpty() ? theme.subtext : theme.text);
        searchBar.setText(query.isEmpty() ? "🔎 ابحث عن ملصق: اكتب «حب» أو «تمام»" : query);
        searchClear.setVisibility(query.isEmpty() ? INVISIBLE : VISIBLE);
        searchClear.setTextColor(theme.accent);
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View cv, ViewGroup parent) {
            AnimView v = cv instanceof AnimView ? (AnimView) cv : new AnimView(getContext());
            final String id = shown.get(i);
            v.setSticker(id);
            v.setOnClickListener(x -> host.sendSticker(id));
            return v;
        }
    }
}
