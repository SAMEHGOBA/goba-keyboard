package com.miftah.keyboard;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.SeekBar;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class KeyboardService extends InputMethodService implements KeyboardView.Listener {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private FrameLayout outer, content;
    private FrameLayout topRow;
    private LinearLayout toolbar, suggestBox, fancyBox;
    private HorizontalScrollView suggestScroll, fancyScroll;
    private KeyboardView kb;
    private EmojiPanel emojiPanel;
    private ClipPanel clipPanel;
    private ThemeDef theme;
    private Typeface keyFont;
    private List<LayoutDef> langs = new ArrayList<>();
    private LayoutDef layout;
    private HorizontalScrollView symStrip; // v2.28
    private LinearLayout symBox;
    private EditorInfo editor;
    private boolean password = false;
    private boolean fancyOn = false;
    private int fancyStyle = 0, fancyCounter = 0;
    private String composing = "";
    private List<String> candidates = new ArrayList<>();
    private List<String> suggestions = new ArrayList<>();
    private ClipboardManager cm;
    private float d;
    private int panel = 0;
    // v2.40: the clipboard panel stays open after a pick, and across the app restarting its
    // input connection (username -> password), until Sam closes it with ABC or by tapping 📋.
    private boolean clipSticky = false;
    private long clipStickyAt = 0;
    private long clipPickAt = 0;
    private String clipStickyPkg = "";
    private TextView clipTool;
    private static final long CLIP_STICKY_MS = 5 * 60 * 1000L;
    private static final long CLIP_PICK_MS = 15 * 1000L;
    private final ClipboardManager.OnPrimaryClipChangedListener clipListener = this::captureClip;

    static KeyboardService INSTANCE;
    private SpeechRecognizer sr;
    private boolean listening = false, stopRequested = false, voiceWanted = false, beepMuted = false;
    private int voiceFails = 0;
    private boolean useGoogleRec = false, triedGoogleRec = false;
    private long startedAt = 0;
    private long lastSpaceMs = 0;
    private void restartVoice(long delay) { if (voiceWanted) ui.postDelayed(() -> { if (voiceWanted && !listening) startVoice(); }, delay); }
    private void muteBeep(boolean mute) {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (mute && !beepMuted && Prefs.sp(this).getBoolean("voice_mute_beep", true)) {
                am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0);
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
                beepMuted = true;
            } else if (!mute && beepMuted) {
                am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0);
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                beepMuted = false;
            }
        } catch (Throwable ignored) { beepMuted = false; }
    }
    private String voicePartial = "";
    private boolean voiceComposing = false;

    @Override public void onCreate() {
        super.onCreate();
        INSTANCE = this;
        Diag.installCrashHook(getApplicationContext());
        Diag.crumbNow(this, "service created");
        cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        try { cm.addPrimaryClipChangedListener(clipListener); } catch (Throwable ignored) { }
        Pinyin.preload(this);
        EmojiNames.load(this);
    }
    @Override public void onDestroy() {
        stopVoice();
        if (INSTANCE == this) INSTANCE = null;
        try { cm.removePrimaryClipChangedListener(clipListener); } catch (Throwable ignored) { }
        super.onDestroy();
    }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    // ---------- view ----------
    @Override public View onCreateInputView() {
        d = getResources().getDisplayMetrics().density;
        theme = ThemeDef.get(Prefs.theme(this));
        outer = new FrameLayout(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        outer.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        addTool("⚙", 19, v -> openSettings());
        addTool("😀", 19, v -> showPanel(1));
        selectBtn = addTool("تحديد", 11, v -> doEdit(android.R.id.selectAll));
        selectBtn.setOnLongClickListener(v -> { kb.setSelectMode(!kb.isSelectMode()); updateSelectBtn(); return true; });
        addTool("نسخ", 11, v -> doEdit(android.R.id.copy));
        addTool("قص", 11, v -> doEdit(android.R.id.cut));
        addTool("لصق", 11, v -> doEdit(android.R.id.paste));
        clipTool = addTool("📋", 19, v -> showPanel(panel == 2 ? 0 : 2)); // v2.40: tap it again to close
        addTool("✨", 19, v -> toggleFancy(true));
        addTool("✋", 19, v -> cycleOneHand());
        addTool("↕", 19, v -> showPanel(3));
        root.addView(toolbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (42 * d)));
        topRow = new FrameLayout(this);
        suggestScroll = new HorizontalScrollView(this);
        suggestScroll.setHorizontalScrollBarEnabled(false);
        suggestBox = new LinearLayout(this);
        suggestBox.setOrientation(LinearLayout.HORIZONTAL);
        suggestScroll.addView(suggestBox);
        topRow.addView(suggestScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fancyScroll = new HorizontalScrollView(this);
        fancyScroll.setHorizontalScrollBarEnabled(false);
        fancyBox = new LinearLayout(this);
        fancyBox.setOrientation(LinearLayout.HORIZONTAL);
        fancyScroll.addView(fancyBox);
        topRow.addView(fancyScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(topRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (38 * d)));
        // v2.28: symbols strip above the letters, built from the layout's own Shift level
        symStrip = new HorizontalScrollView(this);
        symStrip.setHorizontalScrollBarEnabled(false);
        symStrip.setVisibility(View.GONE);
        symBox = new LinearLayout(this);
        symBox.setOrientation(LinearLayout.HORIZONTAL);
        symStrip.addView(symBox);
        root.addView(symStrip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (30 * d)));

        content = new FrameLayout(this);
        kb = new KeyboardView(this);
        kb.setListener(this);
        content.addView(kb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        emojiPanel = new EmojiPanel(this, new EmojiPanel.Host() {
            @Override public void commit(String s) { commitRaw(s); }
            @Override public void back() { showPanel(0); }
            @Override public void del() { sendKey(KeyEvent.KEYCODE_DEL, 0); }
            @Override public void sendAsImage(String e, Typeface tf) { sendEmojiImage(e, tf); }
            @Override public void sendSticker(String id) { sendStickerFile(id); }
        }, theme);
        clipPanel = new ClipPanel(this, new ClipPanel.Host() {
            @Override public void commit(String s) { clipPicked(); commitRaw(s); }
            @Override public void back() { showPanel(0); }
            @Override public void commitImage(File f) { clipPicked(); sendImageFile(f); }
            @Override public void addImages() { openAddImages(); }
        }, theme);
        content.addView(emojiPanel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (250 * d)));
        content.addView(clipPanel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (250 * d)));
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        try { Reminder.arm(this); } catch (Throwable ignored) { } // v2.27: re-arm the monthly reminder
        fancyStyle = Prefs.fancyStyle(this);
        buildFancyChips();
        applyPrefs();
        showPanel(0);
        return outer;
    }

    private TextView selectBtn;
    private TextView addTool(String s, float size, View.OnClickListener l) {
        TextView tv = new TextView(this);
        tv.setText(s); tv.setTextSize(size); tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        toolbar.addView(tv, lp);
        return tv;
    }
    private void updateSelectBtn() {
        if (selectBtn == null) return;
        boolean on = kb.isSelectMode();
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? theme.accent : 0); g.setCornerRadius(8 * d);
        selectBtn.setBackground(g);
        selectBtn.setTextColor(on ? theme.accentText : theme.text);
    }
    private void doEdit(int id) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (id != android.R.id.paste && id != android.R.id.selectAll) { /* copy / cut */ }
        finishComposingRaw();
        ic.performContextMenuAction(id);
        if (id == android.R.id.copy || id == android.R.id.cut) { kb.setSelectMode(false); updateSelectBtn(); ui.postDelayed(this::captureClip, 150); }
        refreshState();
    }

    private void applyPrefs() {
        if (kb == null) return;
        theme = Skin.effective(this);
        d = getResources().getDisplayMetrics().density;
        keyFont = FontUtil.load(this, Prefs.keyFont(this), false);
        kb.setTheme(theme);
        kb.setSkin(Skin.keyAlphaPct(this), Skin.keyRadiusDp(this), Skin.hasPhoto(this));
        kb.setTypeface(keyFont);
        kb.setOptions(Prefs.heightPct(this) / 100f, Prefs.numberRow(this), Prefs.arrowRow(this), Prefs.arabicDigits(this), Prefs.preview(this));
        langs = LayoutDef.enabled(this);
        String cur = Prefs.curLang(this);
        layout = langs.get(0);
        for (LayoutDef l : langs) if (l.id.equals(cur) || l.lang.equals(cur)) layout = l;
        kb.setLanguages(langs, layout);
        buildSymStrip();
        Dict.load(this, layout.lang);
        boolean photo = Skin.hasPhoto(this);
        if (photo) root.setBackground(Skin.background(this, getResources().getDisplayMetrics().widthPixels));
        else root.setBackgroundColor(theme.bg);
        for (int i = 0; i < toolbar.getChildCount(); i++) ((TextView) toolbar.getChildAt(i)).setTextColor(theme.text);
        toolbar.setBackgroundColor(photo ? Color.TRANSPARENT : theme.bg);
        updateSelectBtn();
        topRow.setBackgroundColor(photo ? Color.TRANSPARENT : theme.bg);
        suggestScroll.setBackgroundColor(photo ? Color.TRANSPARENT : theme.bg);
        fancyScroll.setBackgroundColor(photo ? Color.TRANSPARENT : theme.bg);
        emojiPanel.applyTheme(theme);
        emojiPanel.setEmojiTypeface(FontUtil.load(this, Prefs.emojiFont(this), true));
        clipPanel.applyTheme(theme);
        buildFancyChips();
        // one-handed mode + width scale
        int oh = Prefs.oneHand(this);
        applySize();
        outer.setBackgroundColor(oh == 0 ? (photo ? Color.TRANSPARENT : theme.bg) : 0xFF000000 | (theme.bg & 0x00FFFFFF));
        updateTopRow();
    }

    private void applySize() {
        if (root == null) return;
        int oh = Prefs.oneHand(this);
        float frac = Prefs.widthPct(this) / 100f * (oh == 0 ? 1f : 0.80f);
        int sw = getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) root.getLayoutParams();
        if (frac >= 0.999f) { lp.width = ViewGroup.LayoutParams.MATCH_PARENT; lp.gravity = Gravity.NO_GRAVITY; }
        else { lp.width = (int) (sw * frac); lp.gravity = oh == 1 ? Gravity.LEFT : (oh == 2 ? Gravity.RIGHT : Gravity.CENTER_HORIZONTAL); }
        root.setLayoutParams(lp);
        if (kb != null) kb.setOptions(Prefs.heightPct(this) / 100f, Prefs.numberRow(this), Prefs.arrowRow(this), Prefs.arabicDigits(this), Prefs.preview(this));
    }
    private LinearLayout resizePanel;
    private void buildResizePanelIfNeeded() {
        if (resizePanel != null) content.removeView(resizePanel);
        buildResizePanel();
    }
    private void buildResizePanel() {
        resizePanel = new LinearLayout(this);
        resizePanel.setOrientation(LinearLayout.VERTICAL);
        resizePanel.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
        resizePanel.setBackgroundColor(theme.bg);
        final boolean land = Prefs.landscape(this);
        final TextView t1 = new TextView(this), t2 = new TextView(this);
        t1.setTextColor(theme.text); t2.setTextColor(theme.text);
        t1.setTextSize(15); t2.setTextSize(15);
        final SeekBar hs = new SeekBar(this), ws = new SeekBar(this);
        hs.setMax(120); ws.setMax(50);
        hs.setProgress(Prefs.heightPct(this) - 50); ws.setProgress(Prefs.widthPct(this) - 50);
        t1.setText("الارتفاع: " + Prefs.heightPct(this) + "%  (" + (land ? "أفقي" : "طولي") + ")");
        t2.setText("العرض: " + Prefs.widthPct(this) + "%");
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); ws.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hs.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s2, int p, boolean u) { if (!u) return; Prefs.setSize(KeyboardService.this, land, p + 50, null); t1.setText("الارتفاع: " + (p + 50) + "%  (" + (land ? "أفقي" : "طولي") + ")"); applySize(); }
            @Override public void onStartTrackingTouch(SeekBar s2) { }
            @Override public void onStopTrackingTouch(SeekBar s2) { }
        });
        ws.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s2, int p, boolean u) { if (!u) return; Prefs.setSize(KeyboardService.this, land, null, p + 50); t2.setText("العرض: " + (p + 50) + "%"); applySize(); }
            @Override public void onStartTrackingTouch(SeekBar s2) { }
            @Override public void onStopTrackingTouch(SeekBar s2) { }
        });
        LinearLayout btns = new LinearLayout(this);
        TextView reset = chip("↺ الأصلي", false), done = chip("✓ تم", true);
        reset.setOnClickListener(v -> { Prefs.setSize(this, land, 100, 100); hs.setProgress(50); ws.setProgress(50); t1.setText("الارتفاع: 100%  (" + (land ? "أفقي" : "طولي") + ")"); t2.setText("العرض: 100%"); applySize(); });
        done.setOnClickListener(v -> showPanel(0));
        btns.addView(reset); btns.addView(done);
        resizePanel.addView(t1); resizePanel.addView(hs); resizePanel.addView(t2); resizePanel.addView(ws);
        resizePanel.addView(btns, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (46 * d)));
        content.addView(resizePanel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (230 * d)));
    }
    private void cycleOneHand() {
        int o = (Prefs.oneHand(this) + 1) % 3;
        Prefs.sp(this).edit().putInt("one_hand", o).apply();
        applyPrefs();
        Toast.makeText(this, o == 0 ? "الوضع العادي" : (o == 1 ? "وضع اليد الواحدة: شمال" : "وضع اليد الواحدة: يمين"), Toast.LENGTH_SHORT).show();
    }
    private void openSettings() {
        Intent i = new Intent(this, SettingsActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    /** v2.28: one slim scrollable row carrying exactly the symbols of the layout's Shift level. */
    private void buildSymStrip() {
        if (symBox == null) return;
        symBox.removeAllViews();
        if (layout == null || layout.strip == null || layout.strip.trim().isEmpty()) {
            symStrip.setVisibility(View.GONE);
            return;
        }
        String chars = layout.strip.replace(" ", "");
        for (int i = 0; i < chars.length(); ) {
            int cp = chars.codePointAt(i);
            i += Character.charCount(cp);
            final String ch = new String(Character.toChars(cp));
            // a bare Arabic mark draws on a dotted circle; a zero-width joiner in front stops that
            boolean mark = cp >= 0x064B && cp <= 0x065F;
            TextView tv = new TextView(this);
            tv.setText(mark ? "\u200d" + ch : ch);
            tv.setTextSize(17);
            tv.setGravity(Gravity.CENTER);
            tv.setTypeface(Typeface.DEFAULT);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Math.max((int) (34 * d), (int) (tv.getPaint().measureText(ch) + 22 * d)),
                    ViewGroup.LayoutParams.MATCH_PARENT);
            lp.setMargins((int) (2 * d), (int) (2 * d), (int) (2 * d), (int) (2 * d));
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> commitRaw(ch));
            symBox.addView(tv);
        }
        styleSymStrip();
        symStrip.setVisibility(panel == 0 ? View.VISIBLE : View.GONE);
    }

    private void styleSymStrip() {
        if (symBox == null || theme == null) return;
        for (int i = 0; i < symBox.getChildCount(); i++) {
            TextView tv = (TextView) symBox.getChildAt(i);
            tv.setTextColor(theme.text);
            GradientDrawable g = new GradientDrawable();
            g.setColor(theme.key);
            g.setCornerRadius(7 * d);
            tv.setBackground(g);
        }
    }

    /** v2.40: he took something out of the clipboard, so the app may now move focus by itself. */
    private void clipPicked() {
        clipPickAt = System.currentTimeMillis();
        clipStickyAt = clipPickAt;
    }

    private void showPanel(int p) { showPanel(p, false); }

    private void showPanel(int p, boolean restore) {
        panel = p;
        // v2.40: opening the clipboard makes it stick; only he closes it
        if (p == 2) {
            clipSticky = true;
            clipStickyAt = System.currentTimeMillis();
            EditorInfo ei = getCurrentInputEditorInfo();
            clipStickyPkg = ei == null || ei.packageName == null ? "" : ei.packageName;
        } else if (p == 0) {
            clipSticky = false;
        }
        int h = Math.max(kb.getHeight(), (int) (230 * d));
        if (p == 3) buildResizePanelIfNeeded();
        if (p != 0) {
            for (View v : new View[]{emojiPanel, clipPanel}) {
                ViewGroup.LayoutParams lp = v.getLayoutParams(); lp.height = h; v.setLayoutParams(lp);
            }
        }
        kb.setVisibility(p == 0 ? View.VISIBLE : View.INVISIBLE);
        if (symStrip != null) symStrip.setVisibility(p == 0 && symBox != null && symBox.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        emojiPanel.setVisibility(p == 1 ? View.VISIBLE : View.GONE);
        clipPanel.setVisibility(p == 2 ? View.VISIBLE : View.GONE);
        if (clipTool != null) clipTool.setTextColor(p == 2 ? theme.accent : theme.text); // v2.40: shows it is open
        if (resizePanel != null) resizePanel.setVisibility(p == 3 ? View.VISIBLE : View.GONE);
        // v2.24: fresh field each time the panel opens; v2.40: a restore keeps the search and the list as they were
        if (p == 2) { if (!restore) clipPanel.exitSearch(); clipPanel.reload(); }
        else if (clipPanel != null) clipPanel.exitSearch();
        if (p == 1) emojiPanel.refreshRecent();
        if (p != 1 && emojiPanel != null) emojiPanel.exitSearch();
        if (p != 0) { // v2.22: the panel rises in instead of appearing
            View pv = p == 1 ? emojiPanel : (p == 2 ? clipPanel : resizePanel);
            if (pv != null) {
                pv.setTranslationY(h * 0.28f);
                pv.setAlpha(0f);
                pv.animate().translationY(0f).alpha(1f).setDuration(220)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
            }
        }
        if (p != 0) { finishComposingRaw(); }
    }

    // ---------- top row: toolbar / suggestions / fancy ----------
    private void updateTopRow() {
        if (topRow == null) return;
        boolean fancy = fancyOn;
        boolean show = fancy || !candidates.isEmpty() || Prefs.suggestBar(this) || (!lastClipText.isEmpty() && !lastClipText.equals(dismissedClip) && lastClipText.equals(chipClip) && System.currentTimeMillis() < chipUntil && Prefs.sp(this).getBoolean("clip_chip", true));
        topRow.setVisibility(show ? View.VISIBLE : View.GONE);
        fancyScroll.setVisibility(fancy ? View.VISIBLE : View.GONE);
        suggestScroll.setVisibility(fancy ? View.GONE : View.VISIBLE);
        suggestBox.removeAllViews();
        if (pendingRemove != null) { showRemoveBar(); return; }
        if (listening) {
            topRow.setVisibility(View.VISIBLE);
            TextView lc = chip(voicePartial.isEmpty() ? "🎤 اتكلم دلوقتي... (دوس 🎤 تاني للإيقاف)" : "🎤 " + voicePartial, true);
            lc.setOnClickListener(v -> toggleVoice());
            suggestBox.addView(lc);
            return;
        }
        if (candidates.isEmpty() && !password && Prefs.sp(this).getBoolean("clip_chip", true) && !lastClipText.isEmpty()
                && !lastClipText.equals(dismissedClip) && lastClipText.equals(chipClip) && System.currentTimeMillis() < chipUntil) {
            final String ct = lastClipText;
            String shown = ct.replace('\n', ' ').trim();
            if (shown.length() > 28) shown = shown.substring(0, 28) + "…";
            TextView cc = chip("📋 " + shown, true);
            cc.setOnClickListener(v -> { commitRaw(ct); });
            final float[] dx0 = new float[1];
            cc.setOnTouchListener((v, ev) -> {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: dx0[0] = ev.getRawX(); v.getParent().requestDisallowInterceptTouchEvent(true); return false;
                    case MotionEvent.ACTION_MOVE: v.setTranslationX(ev.getRawX() - dx0[0]); return false;
                    case MotionEvent.ACTION_UP: {
                        float dx = ev.getRawX() - dx0[0];
                        v.setTranslationX(0);
                        if (Math.abs(dx) > 50 * d) { dismissedClip = ct; chipUntil = 0; Prefs.sp(this).edit().putString("dismissed_clip", ct).apply(); updateTopRow(); return true; }
                        return false;
                    }
                    case MotionEvent.ACTION_CANCEL: v.setTranslationX(0); return false;
                    default: return false;
                }
            });
            suggestBox.addView(cc);
        }
        List<String> list = !candidates.isEmpty() ? candidates : suggestions;
        for (final String s : list) {
            TextView tv = chip(s, false);
            tv.setTextSize(!candidates.isEmpty() ? 20 : 16);
            final boolean cand = !candidates.isEmpty();
            tv.setOnClickListener(v -> { if (cand) pickCandidate(s); else pickSuggestion(s); });
            // v2.21: press and hold a suggestion to stop offering it
            tv.setOnLongClickListener(v -> { pendingRemove = s; updateTopRow(); return true; });
            suggestBox.addView(tv);
        }
    }

    /** The strip turns into this confirm bar while a suggestion is being removed. */
    private void showRemoveBar() {
        topRow.setVisibility(View.VISIBLE);
        suggestScroll.setVisibility(View.VISIBLE);
        fancyScroll.setVisibility(View.GONE);
        String s = pendingRemove;
        String shown = s.replace('\n', ' ').trim();
        if (shown.length() > 22) shown = shown.substring(0, 22) + "…";
        TextView lab = chip("امسح «" + shown + "» من الاقتراحات؟", false);
        lab.setOnClickListener(v -> { pendingRemove = null; updateTopRow(); });
        TextView yes = chip("امسح ✕", true);
        yes.setOnClickListener(v -> removeSuggestion(s));
        TextView no = chip("إلغاء", false);
        no.setOnClickListener(v -> { pendingRemove = null; updateTopRow(); });
        TextView man = chip("اللي اتعلمته", false);
        man.setOnClickListener(v -> { pendingRemove = null; updateTopRow(); openLearned(); });
        suggestBox.addView(lab); suggestBox.addView(yes); suggestBox.addView(no); suggestBox.addView(man);
    }
    private void removeSuggestion(String s) {
        pendingRemove = null;
        // hides the exact string, so a chip from the built-in list or the next-word list stops appearing too,
        // and drops the learned entry with the same text
        Store.get(this).hide(s);
        suggestions.remove(s);
        updateTopRow();
        refreshState();
        Toast.makeText(this, "مش هيتعرض تاني. ترجّعه من الإعدادات ← ٩) الكتابة ← اللي اتعلمته", Toast.LENGTH_LONG).show();
    }
    private void openLearned() {
        Intent i = new Intent(this, SettingsActivity.class);
        i.putExtra("learned", true);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }
    private TextView chip(String s, boolean on) {
        TextView tv = new TextView(this);
        tv.setText(s); tv.setGravity(Gravity.CENTER); tv.setTextSize(15);
        tv.setSingleLine(true);
        tv.setTextColor(on ? theme.accentText : theme.text);
        tv.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? theme.accent : theme.special); g.setCornerRadius(40 * d); // v2.22: pill chips
        tv.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.setMargins((int) (3 * d), (int) (4 * d), (int) (3 * d), (int) (4 * d));
        tv.setLayoutParams(lp);
        return tv;
    }
    private void buildFancyChips() {
        if (fancyBox == null) return;
        fancyBox.removeAllViews();
        TextView off = chip("✖ عادي", false);
        off.setOnClickListener(v -> toggleFancy(false));
        fancyBox.addView(off);
        TextView conv = chip("⇄ حوّل المحدد", false);
        conv.setOnClickListener(v -> convertSelection());
        fancyBox.addView(conv);
        for (int i = 0; i < Fancy.count(); i++) {
            final int idx = i;
            TextView tv = chip(Fancy.STYLES[i].name() + "  " + Fancy.preview(i), i == fancyStyle);
            tv.setOnClickListener(v -> {
                fancyStyle = idx; fancyCounter = 0;
                Prefs.sp(this).edit().putInt("fancy_style", idx).apply();
                buildFancyChips();
            });
            fancyBox.addView(tv);
        }
    }
    private void toggleFancy(boolean on) {
        fancyOn = on;
        finishComposingRaw();
        if (on && layout != null && layout.pinyin)
            Toast.makeText(this, "الزخرفة مش شغالة مع لوحة الصيني، بدّل اللغة", Toast.LENGTH_SHORT).show();
        updateTopRow();
    }
    private void convertSelection() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence sel = ic.getSelectedText(0);
        if (sel == null || sel.length() == 0) {
            Toast.makeText(this, "حدد النص الأول (دوسة مطوّلة على «تحديد» + الأسهم) وبعدين دوس تحويل", Toast.LENGTH_SHORT).show();
            return;
        }
        ic.commitText(Fancy.apply(fancyStyle, sel.toString(), 0), 1);
    }

    // ---------- lifecycle ----------
    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        Diag.crumb(this, "keyboard shown");
        ui.removeCallbacks(delayedStopVoice);
        editor = info;
        int cls = info.inputType & InputType.TYPE_MASK_CLASS, var = info.inputType & InputType.TYPE_MASK_VARIATION;
        password = (cls == InputType.TYPE_CLASS_TEXT && (var == InputType.TYPE_TEXT_VARIATION_PASSWORD || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
                || (cls == InputType.TYPE_CLASS_NUMBER && var == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
                // v2.20: a field that asks for no personalised learning is treated like a password field
                || (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        applyPrefs();
        composing = ""; candidates = new ArrayList<>(); suggestions = new ArrayList<>();
        kb.setSelectMode(false); updateSelectBtn();
        kb.backToLetters();
        // v2.40: keep the clipboard panel up across an input restart, but only right after a pick,
        // because that is when the app itself jumps to the next field (username -> password).
        // Same app, and only for a few minutes, so it never turns up later in another app,
        // and a field he taps himself later still gets the normal keyboard.
        boolean keepClip = clipSticky && System.currentTimeMillis() - clipStickyAt < CLIP_STICKY_MS
                && System.currentTimeMillis() - clipPickAt < CLIP_PICK_MS
                && clipStickyPkg.equals(info.packageName == null ? "" : info.packageName);
        showPanel(keepClip ? 2 : 0, keepClip);
        kb.setEnterLabel(enterLabelFor(info));
        Store.get(this).purge(Prefs.retentionMs(this));
        if (lastClipText.isEmpty()) { lastClipText = Prefs.sp(this).getString("last_clip_chip", ""); dismissedClip = Prefs.sp(this).getString("dismissed_clip", ""); }
        if (!lastClipText.isEmpty() && !lastClipText.equals(Prefs.sp(this).getString("seen_clip_chip", ""))) {
            Prefs.sp(this).edit().putString("seen_clip_chip", lastClipText).apply();
            chipClip = lastClipText; chipUntil = System.currentTimeMillis() + 4000; ui.postDelayed(this::updateTopRow, 4100);
        }
        ui.removeCallbacks(clipPoll);
        ui.postDelayed(clipPoll, 500);
        updateTopRow();
        refreshState();
    }
    private final Runnable delayedStopVoice = () -> { if (voiceWanted) stopVoice(); };
    @Override public void onFinishInputView(boolean finishingInput) {
        ui.removeCallbacks(clipPoll);
        // v2.20: a number typed and then left without a space is still worth learning
        if (!password) { try { learnWord(getCurrentInputConnection()); } catch (Exception ignored) { } }
        password = false;
        if (voiceWanted) ui.postDelayed(delayedStopVoice, 6000); else stopVoice();
        finishComposingRaw();
        super.onFinishInputView(finishingInput);
    }
    @Override public void onUpdateSelection(int oldSs, int oldSe, int newSs, int newSe, int cs, int ce) {
        super.onUpdateSelection(oldSs, oldSe, newSs, newSe, cs, ce);
        if (!composing.isEmpty() && cs == -1) { composing = ""; candidates = new ArrayList<>(); }
        refreshState();
    }
    /** v2.10: always the plain enter arrow. The key still does whatever the app asks for
     *  (search, send, next...), only the label stays the same so it never looks like a stray icon. */
    private String enterLabelFor(EditorInfo ei) {
        return "↵";
    }

    // ---------- clipboard ----------
    private String lastClipText = "";
    private long lastClipTs = 0;
    private String dismissedClip = "", chipClip = "";
    private String pendingRemove = null;
    // v2.23 auto space: a separator gets its space by itself, and the space bar never doubles it
    // and never breaks the line (v2.22 broke the line here, Sam said no).
    private boolean autoSpacePending = false;
    private static final String AUTO_SPACE_PUNCT = "،.؟?!:;,";
    private long chipUntil = 0;
    private final Runnable clipPoll = new Runnable() { @Override public void run() {
        if (kb == null) return;
        captureClip();
        ui.postDelayed(this, 1500);
    } };
    private void captureClip() {
        try { Store.get(this).purge(Prefs.retentionMs(this)); } catch (Throwable ignored) { }
        if (password && isInputViewShown()) return;
        try {
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            ClipDescription desc = clip.getDescription();
            if (desc != null && desc.getExtras() != null && desc.getExtras().getBoolean("android.content.extra.IS_SENSITIVE", false)) return;
            Uri iu = clip.getItemAt(0).getUri();
            boolean img = false;
            if (desc != null) for (int q = 0; q < desc.getMimeTypeCount(); q++) if (desc.getMimeType(q).startsWith("image/")) img = true;
            if (iu != null && !img) { try { String mt = getContentResolver().getType(iu); img = mt != null && mt.startsWith("image/"); } catch (Throwable ignored) { } }
            if (iu != null && img) { importClipImage(iu); return; }
            long ct = 0;
            if (android.os.Build.VERSION.SDK_INT >= 26 && desc != null) { try { ct = desc.getTimestamp(); } catch (Throwable ignored) { } }
            // v2.21: keep every item of a multi-item clip, not just the first
            String first = null;
            int cnt = Math.min(clip.getItemCount(), 20);
            for (int i = 0; i < cnt; i++) {
                CharSequence t = clip.getItemAt(i).coerceToText(this);
                if (t == null) continue;
                String s2 = t.toString();
                Store.get(this).addClip(s2, ct, iu == null || iu.getAuthority() == null ? "" : iu.getAuthority());
                if (first == null) first = s2;
            }
            if (first != null && !first.equals(lastClipText)) {
                lastClipText = first; lastClipTs = System.currentTimeMillis(); dismissedClip = "";
                Prefs.sp(this).edit().putString("last_clip_chip", first).putString("seen_clip_chip", first).apply();
                chipClip = first; chipUntil = System.currentTimeMillis() + 4000;
                ui.postDelayed(this::updateTopRow, 4100); updateTopRow();
            }
        } catch (Throwable ignored) { }
    }

    private void importClipImage(final Uri iu) {
        if (!Prefs.sp(this).getBoolean("clip_img_auto", true)) return;
        final String key = iu.toString();
        if (key.equals(Prefs.sp(this).getString("last_clip_img", ""))) return;
        Prefs.sp(this).edit().putString("last_clip_img", key).apply();
        final android.content.Context ctx = this;
        new Thread(() -> {
            String err = null;
            try {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (java.io.InputStream in = getContentResolver().openInputStream(iu)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
                int ss = 1; while (Math.max(o.outWidth, o.outHeight) / ss > 1400) ss *= 2;
                o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = ss;
                Bitmap b;
                try (java.io.InputStream in = getContentResolver().openInputStream(iu)) { b = android.graphics.BitmapFactory.decodeStream(in, null, o); }
                if (b == null) err = "الصورة اللي نسختها مش قابلة للقراءة (ممكن التطبيق مش بيسمح بقراءتها)";
                else {
                    File dir = new File(getFilesDir(), "clipimg"); dir.mkdirs();
                    File[] ex = dir.listFiles();
                    if (ex != null) {
                        java.util.Set<String> pins = Prefs.imgPins(ctx);
                        java.util.List<File> pool = new java.util.ArrayList<>();
                        for (File f : ex) if (f.getName().startsWith("ci_") && !pins.contains(f.getName())) pool.add(f);
                        if (pool.size() >= 60) {
                            File old = pool.get(0); for (File f : pool) if (f.lastModified() < old.lastModified()) old = f;
                            old.delete();
                        }
                    }
                    try (FileOutputStream fo = new FileOutputStream(new File(dir, "ci_" + System.currentTimeMillis() + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, fo); }
                }
            } catch (SecurityException e) {
                err = "أندرويد منع الكيبورد من قراءة الصورة المنسوخة (الإذن اتسحب أو التطبيق ما سمحش)";
            } catch (Throwable e) {
                err = "تعذّر حفظ الصورة المنسوخة تلقائيًا. تقدر تضيفها بزرار ➕ في تاب الصور";
            }
            final String m = err == null ? "اتحفظت الصورة في الحافظة > 🖼 صور" : err;
            ui.post(() -> Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show());
        }).start();
    }

    // ---------- feedback ----------
    @Override public void onFeedback(int code) {
        int h = Prefs.haptic(this);
        if (h > 0 || Prefs.hapticMs(this) > 0) {
            try {
                Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                long ms = h == 1 ? 10 : (h == 2 ? 18 : 30);
                if (Prefs.hapticMs(this) > 0) ms = Prefs.hapticMs(this);
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
                else v.vibrate(ms);
            } catch (Throwable ignored) { }
        }
        int s = Prefs.sound(this);
        if (s > 0) {
            try {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                int fx = s == 1 ? AudioManager.FX_KEY_CLICK : AudioManager.FX_KEYPRESS_STANDARD;
                if (s == 2) {
                    if (code == KeyboardView.C_SPACE) fx = AudioManager.FX_KEYPRESS_SPACEBAR;
                    else if (code == KeyboardView.C_DEL) fx = AudioManager.FX_KEYPRESS_DELETE;
                    else if (code == KeyboardView.C_ENTER) fx = AudioManager.FX_KEYPRESS_RETURN;
                }
                am.playSoundEffect(fx, Prefs.soundVol(this) / 100f);
            } catch (Throwable ignored) { }
        }
    }

    // ---------- typing ----------
    private void commitRaw(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        finishComposingRaw();
        ic.commitText(s, 1);
        refreshState();
    }
    private void sendKey(int code, int meta) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        long t = System.currentTimeMillis();
        ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0, meta));
        ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0, meta));
    }
    private boolean autoSpaceOn() { return Prefs.sp(this).getBoolean("auto_space", true); }

    private static boolean isSep(String s) {
        if (s.length() != 1 && s.codePointCount(0, s.length()) != 1) return false;
        int cp = s.codePointAt(0);
        return !(Character.isLetterOrDigit(cp) || Character.getType(cp) == Character.NON_SPACING_MARK);
    }

    @Override public void onText(String s) {
        // v2.24: while the clipboard search field is open, the keys type into it, not into the app
        if (panel == 2 && clipPanel != null && clipPanel.isSearching()) { clipPanel.searchType(s); return; }
        if (panel == 1 && emojiPanel != null && emojiPanel.isSearching()) { emojiPanel.searchType(s); return; }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (layout != null && layout.pinyin && !fancyOn) {
            if (s.length() == 1 && ((s.charAt(0) >= 'a' && s.charAt(0) <= 'z') || (s.charAt(0) >= 'A' && s.charAt(0) <= 'Z'))) {
                composing += s.toLowerCase();
                ic.setComposingText(composing, 1);
                updateCandidates();
                return;
            }
            if (!composing.isEmpty()) pickCandidateAuto();
            ic.commitText(s, 1);
            return;
        }
        if (fancyOn) {
            String out = Fancy.apply(fancyStyle, s, fancyCounter);
            fancyCounter += s.length();
            ic.commitText(out, 1);
            refreshState();
            return;
        }
        if (isSep(s) && !password) { expandSnippet(ic); learnWord(ic); }
        // v2.23: the space that separates words after a separator comes by itself
        boolean spaceAfter = false;
        if (!password && !fancyOn && autoSpaceOn() && s.length() == 1 && AUTO_SPACE_PUNCT.indexOf(s.charAt(0)) >= 0) {
            CharSequence before = ic.getTextBeforeCursor(1, 0);
            spaceAfter = before != null && before.length() == 1 && Character.isLetterOrDigit(before.charAt(0));
        }
        ic.commitText(s, 1);
        autoSpacePending = false;
        if (spaceAfter) { ic.commitText(" ", 1); autoSpacePending = true; }
        refreshState();
    }

    @Override public void onKey(int code) {
        if (panel == 2 && clipPanel != null && clipPanel.isSearching()) {
            if (code == KeyboardView.C_DEL) { clipPanel.searchBack(); return; }
            if (code == KeyboardView.C_SPACE) { clipPanel.searchType(" "); return; }
            if (code == KeyboardView.C_ENTER) { clipPanel.exitSearch(); return; }
        }
        if (panel == 1 && emojiPanel != null && emojiPanel.isSearching()) {
            if (code == KeyboardView.C_DEL) { emojiPanel.searchBack(); return; }
            if (code == KeyboardView.C_SPACE) { emojiPanel.searchType(" "); return; }
            if (code == KeyboardView.C_ENTER) { emojiPanel.exitSearch(); return; }
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int meta = kb.isSelectMode() ? (KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON) : 0;
        switch (code) {
            case KeyboardView.C_DEL:
                // v2.23: one backspace takes the automatic space back
                if (autoSpacePending) {
                    autoSpacePending = false;
                    ic.deleteSurroundingText(1, 0);
                    refreshState();
                    break;
                }
                if (!composing.isEmpty()) {
                    composing = composing.substring(0, composing.length() - 1);
                    if (composing.isEmpty()) { ic.commitText("", 1); candidates = new ArrayList<>(); updateTopRow(); }
                    else { ic.setComposingText(composing, 1); updateCandidates(); }
                } else {
                    sendKey(KeyEvent.KEYCODE_DEL, 0);
                    refreshState();
                }
                break;
            case KeyboardView.C_ENTER: {
                autoSpacePending = false;
                if (!composing.isEmpty()) { finishComposingRaw(); break; }
                if (editor != null) {
                    int action = editor.imeOptions & EditorInfo.IME_MASK_ACTION;
                    if ((editor.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                        ic.performEditorAction(action);
                        break;
                    }
                }
                sendKey(KeyEvent.KEYCODE_ENTER, 0);
                refreshState();
                break;
            }
            case KeyboardView.C_SPACE:
                if (!composing.isEmpty()) { pickCandidateAuto(); lastSpaceMs = System.currentTimeMillis(); break; }
                // v2.23: the space is already there after a separator - do not double it
                if (autoSpacePending) { autoSpacePending = false; lastSpaceMs = 0; refreshState(); break; }
                if (Prefs.dblSpace(this) && !password && !fancyOn && !(layout != null && layout.pinyin) && System.currentTimeMillis() - lastSpaceMs < 450) {
                    CharSequence b2 = ic.getTextBeforeCursor(2, 0);
                    if (b2 != null && b2.length() == 2 && b2.charAt(1) == ' ' && Character.isLetterOrDigit(b2.charAt(0))) {
                        ic.deleteSurroundingText(1, 0);
                        ic.commitText(layout.period + " ", 1);
                        lastSpaceMs = 0;
                        refreshState();
                        break;
                    }
                }
                lastSpaceMs = System.currentTimeMillis();
                if (!password && !fancyOn) { expandSnippet(ic); learnWord(ic); }
                ic.commitText(fancyOn ? Fancy.apply(fancyStyle, " ", 0) : " ", 1);
                autoSpacePending = false;
                refreshState();
                break;
            case KeyboardView.C_LANG: cycleLanguage(); break;
            case KeyboardView.C_EMOJI: showPanel(1); break;
            case KeyboardView.C_MIC: toggleVoice(); break;
            case KeyboardView.C_LEFT: finishComposingRaw(); sendKey(KeyEvent.KEYCODE_DPAD_LEFT, meta); break;
            case KeyboardView.C_RIGHT: finishComposingRaw(); sendKey(KeyEvent.KEYCODE_DPAD_RIGHT, meta); break;
            case KeyboardView.C_UP: finishComposingRaw(); sendKey(KeyEvent.KEYCODE_DPAD_UP, meta); break;
            case KeyboardView.C_DOWN: finishComposingRaw(); sendKey(KeyEvent.KEYCODE_DPAD_DOWN, meta); break;
            case KeyboardView.C_SELALL: finishComposingRaw(); ic.performContextMenuAction(android.R.id.selectAll); break;
            case KeyboardView.C_COPY: ic.performContextMenuAction(android.R.id.copy); kb.setSelectMode(false); ui.postDelayed(this::captureClip, 150); break;
            case KeyboardView.C_CUT: ic.performContextMenuAction(android.R.id.cut); kb.setSelectMode(false); ui.postDelayed(this::captureClip, 150); break;
            case KeyboardView.C_PASTE: finishComposingRaw(); ic.performContextMenuAction(android.R.id.paste); break;
            default: break;
        }
    }

    @Override public void onCursorMove(int delta) {
        finishComposingRaw();
        int meta = kb.isSelectMode() ? (KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON) : 0;
        sendKey(delta > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT, meta);
    }

    @Override public void onLangSelect(String id) {
        for (LayoutDef l : langs) if (l.id.equals(id)) { setLanguage(l); return; }
    }
    private void cycleVariant() {
        List<LayoutDef> vs = LayoutDef.variantsOf(this, layout.lang);
        if (vs.size() < 2) { Toast.makeText(this, "اللغة دي ملهاش أشكال تانية", Toast.LENGTH_SHORT).show(); return; }
        int i = 0;
        for (int k = 0; k < vs.size(); k++) if (vs.get(k).id.equals(layout.id)) i = k;
        LayoutDef nx = vs.get((i + 1) % vs.size());
        Prefs.sp(this).edit().putString("variant_" + layout.lang, nx.id).apply();
        langs = LayoutDef.enabled(this);
        for (LayoutDef l : langs) if (l.lang.equals(nx.lang)) nx = l;
        kb.setLanguages(langs, nx);
        layout = nx;
        Toast.makeText(this, nx.name, Toast.LENGTH_SHORT).show();
        refreshState();
    }
    private void cycleLanguage() {
        if (langs.size() < 2) { Toast.makeText(this, "ضيف لغات من تطبيق كيبورد جوبا > اللغات", Toast.LENGTH_SHORT).show(); return; }
        int i = 0;
        for (int k = 0; k < langs.size(); k++) if (langs.get(k).lang.equals(layout.lang)) i = k;
        setLanguage(langs.get((i + 1) % langs.size()));
    }
    private void setLanguage(LayoutDef l) {
        finishComposingRaw();
        layout = l;
        Prefs.sp(this).edit().putString("cur_lang", l.lang).apply();
        Diag.crumbNow(this, "lang=" + l.lang);
        kb.setLanguages(langs, l);
        Dict.load(this, l.lang);
        kb.setShift(0);
        refreshState();
    }

    // ---------- composing (pinyin) ----------
    private void finishComposingRaw() {
        if (composing.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.finishComposingText();
        composing = ""; candidates = new ArrayList<>();
        updateTopRow();
    }
    private void updateCandidates() {
        candidates = Pinyin.candidates(composing, 30);
        if (candidates.isEmpty() && !Pinyin.ready()) candidates = new ArrayList<>();
        updateTopRow();
        if (suggestScroll != null) suggestScroll.scrollTo(0, 0);
    }
    private void pickCandidateAuto() {
        if (candidates.isEmpty()) { finishComposingRaw(); return; }
        pickCandidate(candidates.get(0));
    }
    private void pickCandidate(String cand) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int consumed = Pinyin.hasPrefix(composing) ? composing.length() : Pinyin.exactPrefixLen(composing);
        if (consumed <= 0) { finishComposingRaw(); return; }
        String rest = composing.substring(consumed);
        ic.commitText(cand, 1);
        composing = rest;
        if (!rest.isEmpty()) { ic.setComposingText(rest, 1); updateCandidates(); }
        else { candidates = new ArrayList<>(); updateTopRow(); }
    }

    // ---------- suggestions / snippets / learning ----------
    private String wordBeforeCursor() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence b = ic.getTextBeforeCursor(40, 0);
        if (b == null) return "";
        int end = b.length(), i = end;
        while (i > 0) {
            int cp = Character.codePointBefore(b, i);
            if (Character.isLetter(cp) || Character.isDigit(cp) || Character.getType(cp) == Character.NON_SPACING_MARK || cp == '\'' || cp == '\u0640') i -= Character.charCount(cp);
            else break;
        }
        return b.subSequence(i, end).toString();
    }
    private void learnWord(InputConnection ic) {
        if (!Prefs.learn(this) || password || (layout != null && layout.pinyin)) return;
        String w = wordBeforeCursor();
        if (w.length() >= 2) {
            Store.get(this).learn(w);
            String prev = prevWord();
            if (!prev.isEmpty()) Store.get(this).learnPair(prev, w);
        }
    }
    /** The word before the one being typed (separated by spaces), or "". */
    private String prevWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence b = ic.getTextBeforeCursor(80, 0);
        if (b == null) return "";
        int i = b.length();
        while (i > 0 && isWordChar(Character.codePointBefore(b, i))) i -= Character.charCount(Character.codePointBefore(b, i));
        int sp = i;
        while (i > 0 && b.charAt(i - 1) == ' ') i--;
        if (i == sp) return ""; // no space between
        int end = i;
        while (i > 0 && isWordChar(Character.codePointBefore(b, i))) i -= Character.charCount(Character.codePointBefore(b, i));
        return b.subSequence(i, end).toString();
    }
    /** Last finished word when the cursor is right after a space. */
    private String lastWordAfterSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence b = ic.getTextBeforeCursor(60, 0);
        if (b == null || b.length() == 0 || b.charAt(b.length() - 1) != ' ') return "";
        int i = b.length();
        while (i > 0 && b.charAt(i - 1) == ' ') i--;
        int end = i;
        while (i > 0 && isWordChar(Character.codePointBefore(b, i))) i -= Character.charCount(Character.codePointBefore(b, i));
        return b.subSequence(i, end).toString();
    }
    private static boolean isWordChar(int cp) {
        return Character.isLetter(cp) || Character.isDigit(cp) || Character.getType(cp) == Character.NON_SPACING_MARK || cp == '\'' || cp == '\u0640';
    }
    /** v2.20: a token made only of digits (Latin or Arabic-Indic), so numbers get their own suggestions. */
    private static boolean isAllDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (!Character.isDigit(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }
    private void expandSnippet(InputConnection ic) {
        CharSequence b = ic.getTextBeforeCursor(60, 0);
        if (b == null || b.length() == 0) return;
        int end = b.length(), i = end;
        while (i > 0 && !Character.isWhitespace(b.charAt(i - 1))) i--;
        String word = b.subSequence(i, end).toString();
        if (word.isEmpty()) return;
        for (String[] s : Prefs.snippets(this)) {
            if (s[0].equals(word)) {
                ic.deleteSurroundingText(word.length(), 0);
                ic.commitText(s[1], 1);
                return;
            }
        }
    }
    private static void addChip(List<String> l, String s) {
        if (s == null || s.isEmpty() || l.size() >= 12) return;
        for (String x : l) if (x.equalsIgnoreCase(s)) return;
        l.add(s);
    }
    /** v2.19: true when the suggestion is emoji only, so it is not learned as a word. */
    private static boolean isEmojiOnly(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0xFE0F || cp == 0x200D || (cp >= 0x1F3FB && cp <= 0x1F3FF)) continue;
            if (cp < 0x2000) return false;
        }
        return true;
    }
    private void pickSuggestion(String s) {
        autoSpacePending = false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        String w = wordBeforeCursor();
        if (!w.isEmpty()) ic.deleteSurroundingText(w.length(), 0);
        else if (Prefs.learn(this) && !password) { String lw = lastWordAfterSpace(); if (!lw.isEmpty()) Store.get(this).learnPair(lw, s); }
        ic.commitText(isAllDigits(s) ? s : s + " ", 1);
        if (Prefs.learn(this) && !password && !isEmojiOnly(s)) Store.get(this).learn(s);
        refreshState();
    }
    private void refreshState() {
        if (kb == null) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        boolean pin = layout != null && layout.pinyin;
        if (!composing.isEmpty()) return;
        // v2.11 suggestions: what followed the previous word first (your own bigrams), then your learned
        // words, then the built-in list, then emoji. When there is nothing to match, your most used words.
        List<String> sg = new ArrayList<>();
        if (!password && !fancyOn && !pin) {
            String w = wordBeforeCursor();
            Store st = Store.get(this);
            boolean learn = Prefs.learn(this);
            if (!w.isEmpty()) {
                String prev = prevWord();
                boolean num = isAllDigits(w);
                // v2.20: what he actually typed comes first - his own words and whole numbers,
                // ranked by how often he used them with the newest as tiebreak
                if (learn) for (String x : st.suggestRanked(w, num ? 5 : 4)) addChip(sg, x);
                // then his own next-word pairs
                if (learn && !prev.isEmpty()) for (String x : st.suggestAfter(prev, w, 4)) addChip(sg, x);
                if (!num) for (String x : Dict.prefix(layout.lang, w, 10)) addChip(sg, x);
                if (Prefs.sp(this).getBoolean("emoji_suggest", true)) {
                    int at = Math.min(2, sg.size());
                    // v2.19: a word-to-emoji map first (اليابان -> flag, قنبلة -> bomb, أكل -> plate),
                    // then the emoji-name index as before
                    for (String em : EmojiHints.suggest(w, 3)) if (!sg.contains(em)) sg.add(at++, em);
                    for (String em : EmojiNames.search(w, 3)) if (!sg.contains(em)) sg.add(at++, em);
                }
                if (sg.isEmpty() && learn) for (String x : st.topWords(6)) addChip(sg, x);
            } else if (learn) {
                String lw = lastWordAfterSpace();
                if (!lw.isEmpty()) for (String x : st.nextWords(lw, 8)) addChip(sg, x);
                for (String x : st.topWords(9)) addChip(sg, x);
            }
            if (sg.size() > 9) sg = new ArrayList<>(sg.subList(0, 9));
            if (!sg.isEmpty()) { // v2.21: anything he removed from the strip stays out
                java.util.Set<String> hid = st.hiddenSet();
                if (!hid.isEmpty()) sg.removeAll(hid);
            }
        }
        if (!sg.equals(suggestions)) { suggestions = sg; updateTopRow(); }
        // auto-capitalisation
        if (Prefs.autoCap(this) && layout != null && layout.latin && !pin && !password && editor != null && kb.getShift() != 2) {
            int caps = ic.getCursorCapsMode(editor.inputType);
            kb.setShift(caps != 0 ? 1 : 0);
        }
    }


    // ---------- voice typing ----------
    static void onMicGranted() {
        if (INSTANCE != null) INSTANCE.voiceFails = 0;
        final KeyboardService k = INSTANCE;
        if (k != null) k.ui.postDelayed(k::startVoice, 300);
    }
    static void deliverVoice(final String text) {
        final KeyboardService k = INSTANCE;
        if (k != null) k.ui.postDelayed(() -> k.commitVoice(text), 500);
    }
    private String voiceTag() {
        String o = Prefs.voiceLang(this);
        if (!o.isEmpty()) return o;
        String id = layout == null ? "ar" : layout.lang;
        switch (id) {
            case "ar": return "ar-EG";
            case "en": return "en-US";
            case "fr": return "fr-FR";
            case "de": return "de-DE";
            case "zh": return "zh-CN";
            case "es": return "es-ES";
            case "it": return "it-IT";
            case "pt": return "pt-BR";
            case "tr": return "tr-TR";
            case "ru": return "ru-RU";
            case "fa": return "fa-IR";
            case "el": return "el-GR";
            case "he": return "he-IL";
            case "uk": return "uk-UA";
            case "pl": return "pl-PL";
            case "nl": return "nl-NL";
            case "id": return "id-ID";
            case "ur": return "ur-PK";
            default: return id;
        }
    }
    private void toggleVoice() {
        if (voiceWanted || listening) { stopVoiceGraceful(); return; }
        voiceFails = 0; triedGoogleRec = false;
        startVoice();
    }
    /** User tapped mic while listening: stop after the current phrase so the final text still lands. */
    private void stopVoiceGraceful() {
        voiceWanted = false; stopRequested = true;
        if (kb != null) kb.setMicOn(false);
        if (sr != null && listening) {
            try {
                sr.stopListening();
                ui.removeCallbacks(stopFailsafe);
                ui.postDelayed(stopFailsafe, 3000);
                Toast.makeText(this, "بوقّف التسجيل...", Toast.LENGTH_SHORT).show();
                return;
            } catch (Throwable ignored) { }
        }
        stopVoice();
    }
    private final Runnable stopFailsafe = () -> { if (!voiceWanted && sr != null) stopVoice(); };
    private void startVoice() {
        if (password) { Toast.makeText(this, "الإملاء الصوتي متوقف في خانات كلمات السر", Toast.LENGTH_SHORT).show(); return; }
        finishComposingRaw();
        voiceComposing = false;
        if (Prefs.voiceMode(this) == 1 || !SpeechRecognizer.isRecognitionAvailable(this)) {
            Intent i = new Intent(this, VoiceActivity.class);
            i.putExtra("mode", "recognize"); i.putExtra("lang", voiceTag());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Intent i = new Intent(this, VoiceActivity.class);
            i.putExtra("mode", "perm");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        }
        try {
            if (sr != null) { sr.destroy(); sr = null; }
            sr = useGoogleRec
                ? SpeechRecognizer.createSpeechRecognizer(this, new android.content.ComponentName("com.google.android.googlequicksearchbox", "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"))
                : SpeechRecognizer.createSpeechRecognizer(this);
            startedAt = System.currentTimeMillis();
            sr.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float v) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onEvent(int t, Bundle b) { }
                @Override public void onPartialResults(Bundle b) {
                    java.util.ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (l != null && !l.isEmpty()) { voicePartial = l.get(0); voiceFails = 0; voiceShowPartial(voicePartial); updateTopRow(); }
                }
                @Override public void onResults(Bundle b) {
                    java.util.ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    boolean again = voiceWanted && Prefs.sp(KeyboardService.this).getBoolean("voice_cont", true);
                    endVoiceSession();
                    if (l != null && !l.isEmpty()) { voiceFails = 0; commitVoice(l.get(0)); }
                    if (again) restartVoice(150); else stopVoice();
                }
                @Override public void onError(int e) {
                    boolean quiet = e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
                    boolean fatal = e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || e == 12 || e == 13;
                    boolean cont = voiceWanted && Prefs.sp(KeyboardService.this).getBoolean("voice_cont", true);
                    String partial = voicePartial;
                    endVoiceSession();
                    if (voiceComposing) {
                        if (!partial.isEmpty()) commitVoice(partial);
                        else { voiceComposing = false; InputConnection ic = getCurrentInputConnection(); if (ic != null) ic.finishComposingText(); }
                    }
                    if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        Intent pi = new Intent(KeyboardService.this, VoiceActivity.class);
                        pi.putExtra("mode", "perm");
                        pi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        try { startActivity(pi); } catch (Throwable ignored) { }
                    }
                    if (!quiet && !fatal && voiceWanted && !triedGoogleRec) {
                        triedGoogleRec = true; useGoogleRec = !useGoogleRec;
                        Toast.makeText(KeyboardService.this, "مشكلة في الإملاء (كود " + e + ")، بجرّب محرك تاني...", Toast.LENGTH_SHORT).show();
                        restartVoice(400); return;
                    }
                    if (!quiet && !fatal && voiceWanted && voiceFails >= 1 && System.currentTimeMillis() - startedAt < 4000) {
                        stopVoice();
                        Toast.makeText(KeyboardService.this, "الإملاء المباشر مش شغال على جهازك (كود " + e + ")، فتحت نافذة جوجل بدله", Toast.LENGTH_LONG).show();
                        Intent fi = new Intent(KeyboardService.this, VoiceActivity.class);
                        fi.putExtra("mode", "recognize"); fi.putExtra("lang", voiceTag());
                        fi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(fi);
                        return;
                    }
                    if (cont && !fatal) {
                        if (!quiet) voiceFails++;
                        if (voiceFails <= 6) { restartVoice(quiet ? 150 : (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT ? 800 : 600)); return; }
                    }
                    stopVoice();
                    String m;
                    switch (e) {
                        case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: m = "ما سمعتش كلام. دوس 🎤 وجرّب تاني"; break;
                        case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: m = "خدمة الكلام محتاجة إنترنت، أو حزمة اللغة مش منزّلة"; break;
                        case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: m = "إذن الميكروفون ناقص. اسمح بيه من الإعدادات"; break;
                        case 12: case 13: m = "اللغة دي مش مدعومة في خدمة الكلام على جهازك. غيّر لغة الإملاء من إعدادات كيبورد جوبا"; break;
                        default: m = "تعذّر الإملاء الصوتي (كود " + e + "). جرّب «نافذة جوجل» من إعدادات كيبورد جوبا"; break;
                    }
                    Toast.makeText(KeyboardService.this, m, Toast.LENGTH_LONG).show();
                }
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            String tag = voiceTag();
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            if (Prefs.voiceOffline(this)) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            stopRequested = false;
            voiceWanted = true;
            muteBeep(true);
            listening = true; voicePartial = "";
            kb.setMicOn(true);
            updateTopRow();
            sr.startListening(i);
        } catch (Throwable t) {
            stopVoice();
            Toast.makeText(this, "تعذّر تشغيل الإملاء الصوتي. جرّب «نافذة جوجل» من إعدادات كيبورد جوبا", Toast.LENGTH_LONG).show();
        }
    }
    private void endVoiceSession() {
        listening = false; voicePartial = "";
        if (kb != null) kb.setMicOn(voiceWanted);
        if (sr != null) { try { sr.destroy(); } catch (Throwable ignored) { } sr = null; }
        updateTopRow();
    }
    private void stopVoice() {
        stopRequested = true; voiceWanted = false;
        ui.removeCallbacks(stopFailsafe);
        if (voiceComposing) {
            String partial = voicePartial;
            if (!partial.isEmpty()) commitVoice(partial);
            else { voiceComposing = false; InputConnection ic = getCurrentInputConnection(); if (ic != null) ic.finishComposingText(); }
        }
        if (sr != null) { try { sr.cancel(); } catch (Throwable ignored) { } }
        endVoiceSession();
        muteBeep(false);
        if (kb != null) kb.setMicOn(false);
        updateTopRow();
    }
    /** Type the in-progress phrase into the field while the user is still speaking. */
    private void voiceShowPartial(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return;
        try {
            if (!voiceComposing) {
                CharSequence before = ic.getTextBeforeCursor(1, 0);
                boolean needSpace = before != null && before.length() == 1 && !Character.isWhitespace(before.charAt(0));
                if (needSpace) ic.commitText(" ", 1);
                voiceComposing = true;
            }
            ic.setComposingText(t, 1);
        } catch (Throwable ignored) { }
    }
    private void commitVoice(String text) {
        InputConnection ic = getCurrentInputConnection();
        boolean had = voiceComposing;
        voiceComposing = false;
        if (ic == null) return;
        if (text == null || text.trim().isEmpty()) { if (had) ic.finishComposingText(); return; }
        String t = text.trim();
        if (fancyOn && !(layout != null && layout.pinyin)) t = Fancy.apply(fancyStyle, t, 0);
        if (had) {
            ic.commitText(t + " ", 1);
        } else {
            CharSequence before = ic.getTextBeforeCursor(1, 0);
            boolean needSpace = before != null && before.length() == 1 && !Character.isWhitespace(before.charAt(0));
            ic.commitText((needSpace ? " " : "") + t + " ", 1);
        }
        refreshState();
    }

    // ---------- emoji as image ----------
    private void openAddImages() {
        Intent i = new Intent(this, SettingsActivity.class);
        i.putExtra("pick_image", true);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }
    private void sendImageFile(File f) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        boolean ok = false;
        try {
            if (Build.VERSION.SDK_INT >= 25) {
                Uri uri = Uri.parse("content://com.miftah.keyboard.emoji/" + f.getName());
                InputContentInfo info = new InputContentInfo(uri, new ClipDescription("image", new String[]{"image/png"}), null);
                ok = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
            }
        } catch (Throwable ignored) { }
        if (!ok) Toast.makeText(this, "التطبيق ده مش بيقبل صور من الكيبورد (مثلاً خانات النص العادية). جرّب واتساب أو تيليجرام أو رسائل.", Toast.LENGTH_LONG).show();
    }
    /** v2.25: send one sticker. The GIF goes first; if the app refuses it, the first frame as PNG. */
    private void sendStickerFile(String id) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        boolean ok = false;
        if (Build.VERSION.SDK_INT >= 25) {
            File gif = stickerGif(id);
            if (gif != null) {
                try {
                    Uri uri = Uri.parse("content://com.miftah.keyboard.emoji/an_" + gif.getName());
                    InputContentInfo info = new InputContentInfo(uri, new ClipDescription("sticker", new String[]{"image/gif"}), null);
                    ok = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                } catch (Throwable ignored) { }
            }
            if (!ok) {
                File png = stickerPng(id);
                if (png != null) {
                    try {
                        Uri uri = Uri.parse("content://com.miftah.keyboard.emoji/" + png.getName());
                        InputContentInfo info = new InputContentInfo(uri, new ClipDescription("sticker", new String[]{"image/png"}), null);
                        ok = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                    } catch (Throwable ignored) { }
                }
            }
        }
        if (!ok) Toast.makeText(this, "التطبيق ده مش بيقبل ملصقات من الكيبورد. جرّب واتساب أو تيليجرام أو رسائل.", Toast.LENGTH_LONG).show();
    }

    private File stickerGif(String id) {
        try {
            File dir = new File(getCacheDir(), "anim");
            dir.mkdirs();
            File f = new File(dir, id + ".gif");
            if (f.length() > 0) return f;
            java.io.InputStream is = getAssets().open("anim/" + id + ".gif");
            java.io.FileOutputStream os = new java.io.FileOutputStream(f);
            byte[] b = new byte[8192];
            int n;
            while ((n = is.read(b)) > 0) os.write(b, 0, n);
            os.close();
            is.close();
            return f;
        } catch (Throwable t) { return null; }
    }

    private File stickerPng(String id) {
        try {
            File dir = new File(getCacheDir(), "emoji");
            dir.mkdirs();
            File f = new File(dir, "st_" + id + ".png");
            if (f.length() > 0) return f;
            android.graphics.Movie m = AnimView.movieFor(this, id);
            if (m == null || m.width() <= 0) return null;
            Bitmap bmp = Bitmap.createBitmap(m.width(), m.height(), Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            m.setTime(0);
            m.draw(cv, 0, 0);
            java.io.FileOutputStream os = new java.io.FileOutputStream(f);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            os.close();
            return f;
        } catch (Throwable t) { return null; }
    }

    private void sendEmojiImage(String emoji, Typeface tf) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        boolean ok = false;
        try {
            if (Build.VERSION.SDK_INT >= 25) {
                int size = 320;
                Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                if (tf != null) p.setTypeface(tf);
                p.setTextSize(size * 0.72f);
                p.setTextAlign(Paint.Align.CENTER);
                c.drawText(emoji, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2f, p);
                File dir = new File(getCacheDir(), "emoji");
                dir.mkdirs();
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 3600000L) f.delete();
                String name = "e" + Integer.toHexString(emoji.hashCode()) + "_" + System.currentTimeMillis() % 100000 + ".png";
                FileOutputStream fo = new FileOutputStream(new File(dir, name));
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fo);
                fo.close();
                Uri uri = Uri.parse("content://com.miftah.keyboard.emoji/" + name);
                InputContentInfo info = new InputContentInfo(uri, new ClipDescription("emoji", new String[]{"image/png"}), null);
                ok = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
            }
        } catch (Throwable ignored) { }
        if (!ok) {
            ic.commitText(emoji, 1);
            Toast.makeText(this, "التطبيق ده مش بيقبل صور من الكيبورد. اتكتب كنص عادي.", Toast.LENGTH_SHORT).show();
        }
    }
}
