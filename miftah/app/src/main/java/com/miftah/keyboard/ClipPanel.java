package com.miftah.keyboard;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Clipboard history (pinning + drag-to-reorder), text shortcuts and images. */
public class ClipPanel extends LinearLayout {
    public interface Host { void commit(String s); void back(); void commitImage(java.io.File f); void addImages(); }
    private final Host host;
    private ThemeDef theme;
    private final RecyclerView rv;
    private final Adapter adapter;
    private final TextView tabClip, tabSnip, tabImg, layBtn, empty;
    private TextView info;
    private java.util.List<java.io.File> imgs = new ArrayList<>();
    private int tab = 0;
    private List<Store.Clip> clips = new ArrayList<>();
    private List<String[]> snips = new ArrayList<>();
    private final float d;
    private final LinearLayout head;
    private boolean orderDirty = false;
    // v2.24: search inside the clipboard history
    private final LinearLayout searchRow;
    private final TextView searchBar, searchClear;
    private String query = "", activeQuery = "";
    private boolean searching = false;
    private final java.util.HashMap<Long, String> normCache = new java.util.HashMap<>();
    private List<Store.Clip> view = new ArrayList<>();

    public ClipPanel(Context c, Host h, ThemeDef t) {
        super(c);
        host = h; theme = t;
        d = c.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        head = new LinearLayout(c);
        head.setOrientation(HORIZONTAL);
        tabClip = chip("📋 الحافظة", 1.4f);
        tabSnip = chip("⚡ اختصارات", 1.4f);
        tabImg = chip("🖼 صور", 1.1f);
        layBtn = chip("▦", 0.6f);
        TextView clear = chip("🗑", 0.6f);
        TextView back = chip("ABC", 1f);
        tabClip.setOnClickListener(v -> { tab = 0; reload(); });
        tabSnip.setOnClickListener(v -> { tab = 1; reload(); });
        tabImg.setOnClickListener(v -> { tab = 2; reload(); });
        layBtn.setOnClickListener(v -> { Prefs.sp(getContext()).edit().putInt("clip_layout", 1 - Prefs.sp(getContext()).getInt("clip_layout", 0)).apply(); reload(); });
        clear.setOnClickListener(v -> { if (tab == 0) { Store.get(getContext()).clearUnpinned(); reload(); } else if (tab == 2) host.addImages(); });
        back.setOnClickListener(v -> host.back());
        head.addView(tabClip); head.addView(tabSnip); head.addView(tabImg); head.addView(layBtn); head.addView(clear); head.addView(back);
        addView(head, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (42 * d)));
        // v2.24: a search field at the top of the clipboard list. The keyboard types into it,
        // because an IME window cannot host a real EditText.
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
        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams((int) (34 * d), ViewGroup.LayoutParams.MATCH_PARENT);
        clp2.setMargins(0, (int) (2 * d), (int) (4 * d), (int) (2 * d));
        searchRow.addView(searchBar, slp);
        searchRow.addView(searchClear, clp2);
        addView(searchRow, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (34 * d)));
        // v2.21: say in the header when entries are auto-deleted, so a purge is never a surprise
        info = new TextView(c);
        info.setTextSize(11);
        info.setPadding((int) (16 * d), (int) (1 * d), (int) (16 * d), (int) (1 * d));
        addView(info, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rv = new RecyclerView(c);
        rv.setLayoutManager(new GridLayoutManager(c, 1));
        rv.setItemAnimator(null);
        adapter = new Adapter();
        rv.setAdapter(adapter);
        ItemTouchHelper touch = new ItemTouchHelper(new ItemTouchHelper.Callback() {
            @Override public int getMovementFlags(RecyclerView recyclerView, RecyclerView.ViewHolder vh) {
                if (tab != 0 || view.size() < 2 || searching) return 0;
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0);
            }
            @Override public boolean onMove(RecyclerView recyclerView, RecyclerView.ViewHolder a, RecyclerView.ViewHolder b) {
                int from = a.getBindingAdapterPosition(), to = b.getBindingAdapterPosition();
                if (from < 0 || to < 0 || from >= view.size() || to >= view.size()) return false;
                if (from < to) for (int i = from; i < to; i++) Collections.swap(view, i, i + 1);
                else for (int i = from; i > to; i--) Collections.swap(view, i, i - 1);
                adapter.notifyItemMoved(from, to);
                orderDirty = true;
                return true;
            }
            @Override public void onSwiped(RecyclerView.ViewHolder vh, int dir) { }
            @Override public boolean isLongPressDragEnabled() { return tab == 0 && !searching; }
            @Override public boolean isItemViewSwipeEnabled() { return false; }
            @Override public void onSelectedChanged(RecyclerView.ViewHolder vh, int actionState) {
                super.onSelectedChanged(vh, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && orderDirty) { orderDirty = false; persistOrder(); }
            }
            @Override public void clearView(RecyclerView recyclerView, RecyclerView.ViewHolder vh) {
                super.clearView(recyclerView, vh);
                if (orderDirty) { orderDirty = false; persistOrder(); }
            }
        });
        touch.attachToRecyclerView(rv);
        empty = new TextView(c);
        empty.setGravity(Gravity.CENTER);
        empty.setTextSize(13);
        empty.setPadding((int) (16 * d), (int) (20 * d), (int) (16 * d), 0);
        addView(empty, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(rv, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        applyTheme(t);
    }
    private TextView chip(String s, float w) {
        TextView tv = new TextView(getContext());
        tv.setText(s); tv.setGravity(Gravity.CENTER); tv.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w);
        lp.setMargins((int) (3 * d), (int) (3 * d), (int) (3 * d), (int) (3 * d));
        tv.setLayoutParams(lp);
        return tv;
    }
    private void style(TextView tv, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? theme.accent : theme.special); g.setCornerRadius(8 * d);
        tv.setBackground(g);
        tv.setTextColor(on ? theme.accentText : theme.text);
    }
    public void applyTheme(ThemeDef t) {
        theme = t;
        setBackgroundColor(t.bg);
        empty.setTextColor(t.subtext);
        for (int i = 0; i < head.getChildCount(); i++) style((TextView) head.getChildAt(i), false);
        style(tabClip, tab == 0); style(tabSnip, tab == 1); style(tabImg, tab == 2);
        layBtn.setText(Prefs.sp(getContext()).getInt("clip_layout", 0) == 1 ? "☰" : "▦");
        styleSearch();
        adapter.notifyDataSetChanged();
    }
    private void persistOrder() {
        if (tab != 0 || clips.isEmpty()) return;
        List<Long> ids = new ArrayList<>();
        for (Store.Clip k : clips) ids.add(k.id);
        Store.get(getContext()).reorderClips(ids);
    }
    public void reload() {
        Context c = getContext();
        Store.get(c).purge(Prefs.retentionMs(c));
        clips = Store.get(c).clips();
        snips = Prefs.snippets(c);
        applyTheme(theme);
        java.io.File[] fs = new java.io.File(c.getFilesDir(), "clipimg").listFiles();
        imgs = new ArrayList<>();
        if (fs != null) {
            final java.util.Set<String> pins = Prefs.imgPins(c);
            java.util.Arrays.sort(fs, (a, b) -> {
                boolean pa = pins.contains(a.getName()), pb = pins.contains(b.getName());
                if (pa != pb) return pa ? -1 : 1;
                return Long.compare(b.lastModified(), a.lastModified());
            });
            imgs.addAll(java.util.Arrays.asList(fs));
        }
        ((TextView) head.getChildAt(4)).setText(tab == 2 ? "➕" : "🗑");
        if (info != null) refreshInfoLine();
        int n = tab == 0 ? clips.size() : (tab == 1 ? snips.size() : imgs.size());
        empty.setVisibility(n == 0 ? VISIBLE : GONE);
        empty.setText(tab == 2 ? "مفيش صور. دوس ➕ فوق عشان تضيف صور. ثبّت 📌 اللي عايز تحتفظ بيها، والمسح بس من ✕. (الصور بتتبعت بس للتطبيقات اللي بتقبل صور من الكيبورد)" : tab == 0
            ? "الحافظة فاضية. أي حاجة تنسخها هتتحفظ هنا (حسب مدة الاحتفاظ اللي في الإعدادات). دوس 📌 عشان تثبّت حاجة ما تتمسحش، ودوس مطوّلاً على أي عنصر واسحبه عشان تغيّر مكانه."
            : "مفيش اختصارات. ضيفها من تطبيق كيبورد جوبا > اختصارات النص. مثال: اكتب «ت١» وتتحول لرقمك.");
        if (tab != 0) { searching = false; query = ""; }
        applyFilter();
    }

    // ---------- v2.24: search ----------
    /** True while the panel is up on the clipboard tab with the search field open. */
    public boolean isSearching() { return searching && tab == 0; }

    public void beginSearch() {
        if (tab != 0) return;
        searching = true;
        applyFilter();
    }

    public void exitSearch() {
        searching = false;
        query = "";
        if (rv != null && adapter != null) applyFilter();
    }

    /** A character typed on the keyboard goes into the query, not into the editor. */
    public void searchType(String s) {
        if (!searching) searching = true;
        if (query.length() >= 60) return;
        query = query + s;
        applyFilter();
    }

    public void searchBack() {
        if (!searching) return;
        if (query.isEmpty()) { exitSearch(); return; }
        query = query.substring(0, query.length() - 1);
        applyFilter();
    }

    private void applyFilter() {
        activeQuery = norm(query).trim();
        if (activeQuery.isEmpty()) {
            view = clips;
        } else {
            String[] toks = activeQuery.split("\\s+");
            List<Store.Clip> out = new ArrayList<>();
            for (Store.Clip k : clips) {
                String n = normCache.get(k.id);
                if (n == null) {
                    if (normCache.size() > 400) normCache.clear(); // v2.24: bound the cache, keep it warm between opens
                    n = norm(k.text); normCache.put(k.id, n);
                }
                boolean ok = true;
                for (String t : toks) if (!n.contains(t)) { ok = false; break; }
                if (ok) out.add(k);
            }
            view = out;
        }
        ((GridLayoutManager) rv.getLayoutManager()).setSpanCount(perRow());
        adapter.notifyDataSetChanged();
        if (tab == 0) {
            empty.setVisibility(view.isEmpty() ? VISIBLE : GONE);
            if (!activeQuery.isEmpty()) empty.setText("مفيش حاجة منسوخة فيها «" + query + "». جرّب كلمة أقل أو جزء من الكلمة.");
        }
        refreshInfoLine();
        styleSearch();
    }

    private void refreshInfoLine() {
        if (info == null) return;
        info.setVisibility(tab == 0 ? VISIBLE : GONE);
        info.setTextColor(theme.subtext);
        if (tab != 0) return;
        if (!activeQuery.isEmpty()) {
            info.setText(view.isEmpty() ? "🔎 مفيش نتايج" : "🔎 " + ar(view.size()) + " نتيجة من " + ar(clips.size()));
            return;
        }
        long ret = Prefs.retentionMs(getContext());
        if (ret <= 0) info.setText("📋 محفوظ لحد ما تمسحه بنفسك (المثبّت 📌 مش بيتمسح أبدًا)");
        else {
            String t;
            if (ret <= 600000L) t = "١٠ دقايق";
            else if (ret <= 900000L) t = "١٥ دقيقة";
            else if (ret <= 1800000L) t = "٣٠ دقيقة";
            else t = "ساعة";
            info.setText("⏳ المنسوخ غير المثبّت بيتمسح بعد " + t + " (تقدر تزوّدها من الإعدادات)");
        }
    }

    private void styleSearch() {
        if (searchBar == null) return;
        searchRow.setVisibility(tab == 0 ? VISIBLE : GONE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(theme.key);
        g.setCornerRadius(17 * d);
        if (searching) g.setStroke(Math.max(1, (int) (1.5f * d)), theme.accent);
        searchBar.setBackground(g);
        searchBar.setTextColor(query.isEmpty() ? theme.subtext : theme.text);
        searchBar.setText(query.isEmpty() ? "🔎 ابحث في المنسوخ" : query);
        searchClear.setVisibility(query.isEmpty() ? INVISIBLE : VISIBLE);
        searchClear.setTextColor(theme.accent);
    }

    /** Arabic-aware fold: no diacritics, one alef, one yaa, taa marbuta as haa, tatweel gone. */
    static String norm(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if ((cp >= 0x064B && cp <= 0x065F) || cp == 0x0670 || cp == 0x0640) continue;
            if (cp == 'أ' || cp == 'إ' || cp == 'آ' || cp == 'ٱ' || cp == 'ٲ' || cp == 'ٳ') cp = 'ا';
            else if (cp == 'ى' || cp == 'ئ' || cp == 'ی') cp = 'ي';
            else if (cp == 'ة') cp = 'ه';
            else if (cp == 'ؤ') cp = 'و';
            else if (cp == 'ک') cp = 'ك';
            if (Character.isWhitespace(cp)) { b.append(' '); continue; }
            b.appendCodePoint(Character.toLowerCase(cp));
        }
        return b.toString();
    }

    /** Where the first query word starts in the raw text, so a long clip shows the part that matched. */
    private static int matchStart(String raw, String tok) {
        if (raw == null || tok.isEmpty()) return -1;
        StringBuilder b = new StringBuilder(raw.length());
        int[] map = new int[raw.length() + 1];
        for (int i = 0; i < raw.length(); ) {
            int cp = raw.codePointAt(i);
            String n = norm(new String(Character.toChars(cp)));
            for (int j = 0; j < n.length(); j++) { map[b.length()] = i; b.append(n.charAt(j)); }
            i += Character.charCount(cp);
        }
        int at = b.toString().indexOf(tok);
        return at < 0 ? -1 : map[at];
    }

    private String snippet(String raw) {
        if (raw == null) return "";
        if (activeQuery.isEmpty() || raw.length() <= 140) return raw;
        int st = matchStart(raw, activeQuery.split("\\s+")[0]);
        if (st < 0) st = 0;
        int from = Math.max(0, st - 40);
        int to = Math.min(raw.length(), from + 160);
        return (from > 0 ? "… " : "") + raw.substring(from, to) + (to < raw.length() ? " …" : "");
    }

    static String ar(int n) {
        String s = String.valueOf(n);
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) b.append((char) ('٠' + (s.charAt(i) - '0')));
        return b.toString();
    }

    private int perRow() { return tab == 2 ? 3 : (Prefs.sp(getContext()).getInt("clip_layout", 0) == 1 ? 2 : 1); }
    private int itemCount() { return tab == 0 ? view.size() : (tab == 1 ? snips.size() : imgs.size()); }

    private class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout card = new LinearLayout(getContext());
            int m = (int) (6 * d);
            GridLayoutManager.LayoutParams lp = new GridLayoutManager.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(m, m / 2, m, m / 2);
            card.setLayoutParams(lp);
            return new RecyclerView.ViewHolder(card) { };
        }
        @Override public void onBindViewHolder(RecyclerView.ViewHolder vh, int i) {
            fillCard((LinearLayout) vh.itemView, i);
        }
        @Override public int getItemCount() { return itemCount(); }
    }

    private void fillCard(LinearLayout card, int i) {
        card.removeAllViews();
        int per = perRow();
        int pad = (int) (8 * d);
        GradientDrawable g = new GradientDrawable(); g.setColor(theme.key); g.setCornerRadius(9 * d);
        card.setOrientation(per == 1 ? HORIZONTAL : VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(g);
        card.setPadding(pad, pad, pad, pad);
        if (tab == 2) {
            final java.io.File f = imgs.get(i);
            android.widget.FrameLayout fl = new android.widget.FrameLayout(getContext());
            android.widget.ImageView iv = new android.widget.ImageView(getContext());
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            try {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = 4;
                iv.setImageBitmap(android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o));
            } catch (Throwable ignored) { }
            fl.addView(iv, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (84 * d)));
            TextView x = new TextView(getContext());
            x.setText("✕"); x.setTextSize(12); x.setGravity(Gravity.CENTER);
            x.setTextColor(theme.accentText);
            GradientDrawable xg = new GradientDrawable(); xg.setColor(theme.special); xg.setCornerRadius(13 * d);
            x.setBackground(xg);
            android.widget.FrameLayout.LayoutParams xlp = new android.widget.FrameLayout.LayoutParams((int) (26 * d), (int) (26 * d), Gravity.TOP | Gravity.END);
            int xm = (int) (5 * d); xlp.setMargins(xm, xm, xm, xm);
            x.setOnClickListener(v -> {
                if (Prefs.imgPins(getContext()).contains(f.getName())) Prefs.toggleImgPin(getContext(), f.getName());
                f.delete(); reload();
            });
            fl.addView(x, xlp);
            boolean pinned = Prefs.imgPins(getContext()).contains(f.getName());
            TextView pin = new TextView(getContext());
            pin.setText(pinned ? "📌" : "📍"); pin.setTextSize(12); pin.setGravity(Gravity.CENTER);
            GradientDrawable pg = new GradientDrawable(); pg.setColor(pinned ? theme.accent : theme.special); pg.setCornerRadius(13 * d);
            pin.setBackground(pg);
            android.widget.FrameLayout.LayoutParams plp = new android.widget.FrameLayout.LayoutParams((int) (26 * d), (int) (26 * d), Gravity.TOP | Gravity.START);
            plp.setMargins(xm, xm, xm, xm);
            pin.setOnClickListener(v -> { Prefs.toggleImgPin(getContext(), f.getName()); reload(); });
            fl.addView(pin, plp);
            card.addView(fl, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.setOnClickListener(v -> host.commitImage(f));
            card.setOnLongClickListener(null);
            return;
        }
        card.setOnLongClickListener(null);
        TextView tv = new TextView(getContext());
        tv.setTextColor(theme.text); tv.setTextSize(14); tv.setMaxLines(per == 1 ? 3 : 4);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(tv, per == 1 ? new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) : new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (tab == 0) {
            final Store.Clip k = view.get(i);
            tv.setText(activeQuery.isEmpty() ? k.text : snippet(k.text));
            card.setOnClickListener(v -> host.commit(k.text));
            LinearLayout ic = new LinearLayout(getContext());
            if (k.n > 1) { // v2.21: how many times this exact text was copied
                TextView cnt = icon("×" + k.n, false);
                cnt.setTextSize(13);
                ic.addView(cnt);
            }
            TextView pin = icon(k.pinned ? "📌" : "📍", k.pinned);
            pin.setOnClickListener(v -> { Store.get(getContext()).setPinned(k.id, !k.pinned); reload(); });
            TextView del = icon("✕", false);
            del.setOnClickListener(v -> { Store.get(getContext()).deleteClip(k.id); reload(); });
            ic.addView(pin); ic.addView(del);
            card.addView(ic);
        } else {
            final String[] sn = snips.get(i);
            tv.setText(sn[0] + "  ←  " + sn[1]);
            card.setOnClickListener(v -> host.commit(sn[1]));
        }
    }
    private TextView icon(String s, boolean on) {
        TextView t = new TextView(getContext());
        t.setText(s); t.setTextSize(18); t.setGravity(Gravity.CENTER);
        t.setTextColor(on ? theme.accent : theme.subtext);
        t.setPadding((int) (10 * d), (int) (4 * d), (int) (10 * d), (int) (4 * d));
        return t;
    }
}
