package com.miftah.keyboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends Activity {
    private static final int RQ_LAYOUT = 1, RQ_FONT = 2, RQ_EMOJI = 3, RQ_EXPORT = 4, RQ_IMPORT = 5, RQ_WORDS = 6, RQ_CLIPIMG = 7, RQ_PHOTO = 8, RQ_SNAP = 9, RQ_NOTIF = 10;
    private static final String[][] COLORS = {
        {"تلقائي (لون الثيم)", ""},
        {"تركواز", "#2DD4BF"}, {"أزرق", "#3B82F6"}, {"بنفسجي", "#8B5CF6"}, {"وردي", "#EC4899"},
        {"أحمر", "#EF4444"}, {"برتقالي", "#F97316"}, {"أصفر", "#EAB308"}, {"أخضر", "#22C55E"},
        {"سماوي", "#06B6D4"}, {"بني", "#A16207"}, {"رمادي", "#94A3B8"}, {"أبيض", "#FFFFFF"}};
    private boolean[] exportOpts = {true, false, true, false};
    private static final int TEAL = Color.parseColor("#0F766E");
    private LinearLayout col;
    private float d;
    private boolean dark;
    private int cBg, cCard, cText, cSub, cAccent;

    private void applyTheme() {
        dark = Prefs.sp(this).getBoolean("settings_dark", true);
        cBg = Color.parseColor(dark ? "#0F1216" : "#F1F4F7");
        cCard = Color.parseColor(dark ? "#1B2129" : "#FFFFFF");
        cText = Color.parseColor(dark ? "#E9EEF4" : "#1D2430");
        cSub = Color.parseColor(dark ? "#9BA6B4" : "#6B7686");
        cAccent = dark ? Color.parseColor("#2DD4BF") : TEAL;
    }

    @Override protected void onCreate(Bundle b) {
        d = getResources().getDisplayMetrics().density;
        applyTheme();
        setTheme(dark ? R.style.Theme_Goba : R.style.Theme_Goba_Light);
        super.onCreate(b);
        Diag.installCrashHook(getApplicationContext());
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(TEAL);
        if (getIntent().getBooleanExtra("pick_image", false)) { getIntent().removeExtra("pick_image"); new android.os.Handler().post(this::pickImages); }
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(cBg);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col);
        setContentView(sv);
    }
    @Override protected void onResume() { super.onResume(); applyTheme(); render();
        checkUpdates(false);
        // v2.21: the strip's "اللي اتعلمته" chip opens this screen straight on the learned list
        if (getIntent() != null && getIntent().getBooleanExtra("learned", false)) {
            getIntent().removeExtra("learned");
            col.postDelayed(this::showLearned, 350);
        }
    }

    private int dp(float v) { return (int) (v * d); }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable(); g.setColor(cCard); g.setCornerRadius(dp(12));
        c.setBackground(g);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(12), dp(6), dp(12), dp(6));
        c.setLayoutParams(lp);
        return c;
    }
    private void header(String s) {
        TextView t = text(s, 14, cAccent, true);
        t.setPadding(dp(18), dp(16), dp(18), dp(2));
        col.addView(t);
    }
    private LinearLayout rowCard(String title, String sub, View.OnClickListener l) {
        LinearLayout c = card();
        c.addView(text(title, 16, cText, false));
        if (sub != null && !sub.isEmpty()) {
            TextView s = text(sub, 13, cSub, false);
            s.setPadding(0, dp(3), 0, 0);
            c.addView(s);
        }
        if (l != null) c.setOnClickListener(l);
        col.addView(c);
        return c;
    }
    private void toggle(String title, String sub, final String key, boolean def) {
        LinearLayout c = card();
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(title, 16, cText, false));
        if (sub != null) { TextView s = text(sub, 12, cSub, false); tx.addView(s); }
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialSwitch sw = new MaterialSwitch(this);
        sw.setChecked(Prefs.sp(this).getBoolean(key, def));
        sw.setOnCheckedChangeListener((v, on) -> Prefs.sp(this).edit().putBoolean(key, on).apply());
        r.addView(sw);
        c.addView(r);
        col.addView(c);
    }
    private void darkToggle() {
        LinearLayout c = card();
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text("شاشة الإعدادات سودا", 16, cText, false));
        tx.addView(text("اقفلها لو عايز الإعدادات بيضا. (ثيم الكيبورد نفسه من «الثيم» تحت)", 12, cSub, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialSwitch sw = new MaterialSwitch(this);
        sw.setChecked(dark);
        sw.setOnCheckedChangeListener((v, on) -> {
            Prefs.sp(this).edit().putBoolean("settings_dark", on).apply();
            recreate();
        });
        r.addView(sw);
        c.addView(r);
        col.addView(c);
    }
    private void slider(final String title, final String key, final int min, final int max, int def, final String unit) {
        LinearLayout hc = card();
        int cur = Prefs.sp(this).getInt(key, def);
        final TextView lab = text(title + ": " + cur + unit, 16, cText, false);
        hc.addView(lab);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min); sb.setProgress(cur - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { lab.setText(title + ": " + (p + min) + unit); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { Prefs.sp(SettingsActivity.this).edit().putInt(key, s.getProgress() + min).apply(); }
        });
        sb.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hc.addView(sb);
        col.addView(hc);
    }
    private void note(String s) {
        TextView t = text(s, 12, cSub, false);
        t.setPadding(dp(20), dp(2), dp(20), dp(2));
        col.addView(t);
    }
    private void choose(String title, String[] items, int checked, final java.util.function.IntConsumer cb) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setSingleChoiceItems(items, checked, (dlg, which) -> {
            cb.accept(which); dlg.dismiss(); render();
        }).setNegativeButton("إلغاء", null).show();
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    /** v2.20: see what was learned and delete a word, a number, or everything. */
    private void showLearned() {
        final Store st = Store.get(this);
        final List<String[]> items = st.learned(500);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(430)));
        TextView head = text("محفوظة على التليفون بس، ومش بتتبعت لأي مكان. دوس ✕ عشان تمسح عنصر.", 12, cSub, false);
        head.setPadding(dp(16), dp(10), dp(16), dp(6));
        box.addView(head);
        ScrollView sv = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        if (items.isEmpty()) {
            TextView e = text("لسه مفيش حاجة اتعلمتها.", 15, cSub, false);
            e.setPadding(dp(18), dp(14), dp(18), dp(14));
            list.addView(e);
        }
        for (final String[] it : items) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(18), dp(6), dp(12), dp(6));
            row.addView(text(it[0] + "   (" + it[1] + ")", 16, cText, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView del = text("✕", 18, cAccent, true);
            del.setPadding(dp(16), dp(8), dp(16), dp(8));
            del.setOnClickListener(v -> {
                st.deleteWord(it[0]);
                list.removeView(row);
                toast("اتمسح: " + it[0]);
            });
            row.addView(del);
            list.addView(row);
        }
        sv.addView(list);
        // v2.21: things removed from the suggestion strip can be put back
        final List<String> hid = st.hiddenList();
        if (!hid.isEmpty()) {
            TextView hh = text("مستبعدة من شريط الاقتراحات (" + hid.size() + ")", 13, cAccent, true);
            hh.setPadding(dp(18), dp(16), dp(18), dp(4));
            list.addView(hh);
            for (final String h : hid) {
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(18), dp(6), dp(12), dp(6));
                row.addView(text(h, 16, cText, false),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView back = text("رجّع", 15, cAccent, true);
                back.setPadding(dp(16), dp(8), dp(16), dp(8));
                back.setOnClickListener(v -> {
                    st.unhide(h);
                    list.removeView(row);
                    toast("رجّع: " + h);
                });
                row.addView(back);
                list.addView(row);
            }
        }
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(this)
                .setTitle("الكلمات والأرقام اللي اتعلمها (" + items.size() + ")")
                .setView(box)
                .setPositiveButton("تمام", null);
        if (!items.isEmpty()) b.setNegativeButton("مسح الكل", (d, w) -> new MaterialAlertDialogBuilder(this)
                .setMessage("تمسح كل الكلمات والأرقام اللي اتعلمها؟ المنسوخ والإعدادات مش هيتأثروا.")
                .setPositiveButton("امسح", (d2, w2) -> { st.clearWords(); toast("اتمسح كله"); })
                .setNegativeButton("إلغاء", null).show());
        b.show();
    }

    private boolean imeEnabled() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        for (InputMethodInfo i : imm.getEnabledInputMethodList()) if (i.getPackageName().equals(getPackageName())) return true;
        return false;
    }
    private boolean imeSelected() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return s != null && s.startsWith(getPackageName() + "/");
    }

    private void render() {
        col.removeAllViews();
        // title
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setBackgroundColor(TEAL);
        top.setPadding(dp(20), dp(28), dp(20), dp(18));
        top.addView(text("كيبورد جوبا ⌨", 26, Color.WHITE, true));
        top.addView(text("لوحة مفاتيح عربية بخصوصية كاملة: اللي بتكتبه مش بيخرج من جهازك. النت بتستخدم لحاجة واحدة بس: تشوف لو فيه تحديث.", 13, Color.parseColor("#CFF5EE"), false));
        col.addView(top);

        // enable
        header("١) التشغيل");
        boolean en = imeEnabled(), sel = imeSelected();
        LinearLayout st = rowCard((en ? "✅ " : "⬜ ") + "الخطوة 1: تفعيل كيبورد جوبا", "هيفتح إعدادات لوحات المفاتيح. شغّل زرار «كيبورد جوبا» ووافق على التحذير (ده تحذير عام بيظهر مع أي كيبورد).", v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        rowCard((sel ? "✅ " : "⬜ ") + "الخطوة 2: اختيار كيبورد جوبا كلوحة الكتابة", "هتظهر قايمة، اختار «كيبورد جوبا». (تقدر تغيّرها بأيقونة الكيبورد أسفل الشاشة وقت الكتابة).", v -> {
            if (!imeEnabled()) { toast("فعّل كيبورد جوبا الأول من الخطوة 1"); return; }
            ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker();
        });
        note("المسار اليدوي: الإعدادات > النظام (أو الإدارة العامة) > اللغة والإدخال > لوحة المفاتيح على الشاشة > إدارة لوحات المفاتيح > كيبورد جوبا.");
        LinearLayout tc = card();
        tc.addView(text("جرّب هنا:", 13, cSub, false));
        EditText et = new EditText(this);
        et.setTextColor(cText);
        et.setHintTextColor(cSub);
        et.setHint("اكتب هنا لتجربة الكيبورد");
        et.setMinLines(2);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        tc.addView(et);
        col.addView(tc);

        // languages
        header("٢) اللغات");
        List<LayoutDef> all = LayoutDef.all(this), enabled = LayoutDef.enabled(this);
        StringBuilder names = new StringBuilder();
        for (LayoutDef l : enabled) names.append(l.name).append(" • ");
        rowCard("اللغات المفعّلة", names.toString(), v -> pickLanguages());
        rowCard("شكل الكيبورد لكل لغة (عربي 1 / PC / 2 / 3 / فارسي، AZERTY، Dvorak...)", "اختار اللغة وبعدين الشكل. تصميمي أنا، مش نسخة طبق الأصل من SwiftKey.", v -> pickVariantLang());
        rowCard("إضافة لغة من ملف تخطيط", "اختار ملف .txt بتنسيق بسيط (عرض مثال تحت). اللغة بتتضاف في القايمة.", v -> pick(RQ_LAYOUT));
        rowCard("شكل ملف اللغة (مثال)", "اقرأه لو عايز تكتب لغتك بنفسك", v -> showSample());
        boolean hasCustom = false;
        for (LayoutDef l : all) if (l.custom) hasCustom = true;
        if (hasCustom) rowCard("حذف لغة مضافة", null, v -> deleteCustomLayout());
        note("الصيني (拼): كتابة بينيين مع قاموس صغير بدون إنترنت، بيعرض كلمات وحروف شائعة. مفيش كتابة بخط اليد ولا تخمين جمل كاملة في النسخة دي.");

        // appearance
        header("٣) الشكل والإحساس");
        darkToggle();
        rowCard("الثيم", ThemeDef.get(Prefs.theme(this)).name, v -> {
            String[] n = new String[ThemeDef.ALL.length];
            for (int i = 0; i < n.length; i++) n[i] = ThemeDef.ALL[i].name;
            choose("اختار الثيم", n, Prefs.theme(this), w -> Prefs.sp(this).edit().putInt("theme", w).apply());
        });
        // v2.8 skin: photo background, colours, key shape
        rowCard(Skin.hasPhoto(this) ? "تغيير صورة خلفية الكيبورد" : "صورة خلفية للكيبورد (من الاستوديو)", "اختار صورة من معرض الموبايل تظهر ورا المفاتيح.", v -> pickPhoto());
        if (Skin.hasPhoto(this)) rowCard("شيل صورة الخلفية", null, v -> {
            Prefs.sp(this).edit().remove("photo_uri").apply();
            render();
        });
        slider("تعتيم صورة الخلفية", "photo_dim", 0, 85, 45, "%");
        slider("ضبابية صورة الخلفية", "photo_blur", 0, 12, 0, "");
        slider("شفافية المفاتيح (عشان الصورة تبان)", "key_alpha", 20, 100, 100, "%");
        slider("استدارة المفاتيح (0 = مربع)", "key_radius", 0, 26, 12, "");
        rowCard("شكل المفاتيح", "دائري / وسط / مربع", v -> choose("شكل المفاتيح", new String[]{"دائري", "وسط", "مربع"}, shapeIdx(), w -> {
            int[] r = {18, 7, 1};
            Prefs.sp(this).edit().putInt("key_radius", r[w]).apply();
        }));
        rowCard("لون مخصص", colorLabel(), v -> pickColor());
        note("الصورة واللون والشفافية بيظهروا لما تفتح الكيبورد تاني (اقفل الكيبورد وافتحه بعد ما تظبطهم).");
        slider("ارتفاع الكيبورد (طولي)", "height_pct_p", 50, 170, Prefs.sp(this).getInt("height_pct", 100), "%");
        slider("ارتفاع الكيبورد (أفقي)", "height_pct_l", 50, 170, Prefs.sp(this).getInt("height_pct", 100), "%");
        slider("عرض الكيبورد (طولي)", "width_pct_p", 50, 100, 100, "%");
        slider("عرض الكيبورد (أفقي)", "width_pct_l", 50, 100, 100, "%");
        note("الكيبورد نفسه فيه زرار ↕ في الشريط اللي فوق: بيفتح ضبط سريع للارتفاع والعرض للوضع الحالي (طولي أو أفقي). العرض مش بيزيد عن الشاشة، لو عايز أكبر زوّد الارتفاع.");
        slider("مدة الضغط المطوّل (بالمللي ثانية)", "longpress_ms", 150, 700, 360, " ms");
        slider("قوة الاهتزاز (بالمللي ثانية، صفر = حسب المستوى)", "haptic_ms", 0, 60, 0, " ms");
        toggle("اقتراح إيموجي بالاسم", "اكتب «اليابان» أو «قنبلة» أو «أكل» أو «heart» تظهر إيموجي في شريط الاقتراحات (بدون إنترنت). ضغطة مطوّلة على إيموجي في اللوحة تظهر درجات البشرة.", "emoji_suggest", true);
        toggle("سحب المسافة يغيّر اللغة", "اسحب المسافة يمين أو شمال لتبديل اللغة، وضغطة مطوّلة عليها تفتح قايمة اللغات. لو مقفول: السحب بيحرّك المؤشر (والضغطة المطوّلة بتفضل تفتح اللغات)", "space_lang", true);
        toggle("نقطة بمسافتين", "دوس المسافة مرتين = نقطة ومسافة (للغات اللاتينية والعربي)", "dbl_space", true);
        String[] oh = {"عادي (عرض كامل)", "يد واحدة: على الشمال", "يد واحدة: على اليمين"};
        rowCard("وضع اليد الواحدة", oh[Prefs.oneHand(this)] + "  (وفيه زرار ✋ فوق الكيبورد بيبدّل بسرعة)", v -> choose("وضع اليد الواحدة", oh, Prefs.oneHand(this), w -> Prefs.sp(this).edit().putInt("one_hand", w).apply()));
        toggle("صف الأرقام فوق", "أرقام ١ إلى ٠ دايماً فوق الحروف", "number_row", true);
        toggle("صف الأسهم والتحديد تحت", "◀ ▼ ▲ ▶ بعرض الشاشة تحت المسافة", "arrow_row", true);
        toggle("أرقام عربية (١٢٣) في العربي والفارسي", null, "arabic_digits", false);
        toggle("رموز صغيرة فوق الحروف (اللاتيني)", "@ فوق a و# فوق s وهكذا، تتكتب بضغطة مطوّلة على الحرف. لو للحرف أشكال (é مثلًا) الرمز بيظهر آخر القايمة", "symbol_hints", true);

        // fonts
        header("٤) الخطوط");
        String kf = Prefs.keyFont(this);
        final String[] lp = {"85%", "100%", "115%", "130%"};
        final int[] lv = {85, 100, 115, 130};
        int lcTmp = 1;
        for (int i = 0; i < lv.length; i++) if (lv[i] == Prefs.labelPct(this)) lcTmp = i;
        final int lc = lcTmp;
        rowCard("حجم الحروف", "الحروف تكبر جوه المفتاح، والمفاتيح نفسها متتغيرش. دلوقتي " + Prefs.labelPct(this) + "%",
                v -> choose("حجم الحروف", lp, lc, i -> {
                    Prefs.sp(this).edit().putInt("label_scale", lv[i]).apply();
                    toast("حجم الحروف بقى " + lp[i]);
                }));
        rowCard("خط الكيبورد", fontLabel(kf), v -> pickKeyFont());
        rowCard("استيراد خط (.ttf / .otf)", "الخط بيتنسخ جوه التطبيق ويظهر في حروف الكيبورد.", v -> pick(RQ_FONT));
        if (!FontUtil.imported(this, false).isEmpty()) rowCard("حذف خط مستورد", null, v -> deleteImported(false));
        note("الخط بيغيّر شكل الحروف على الكيبورد نفسه. مش بيغيّر خط التطبيقات التانية (ده مش ممكن من كيبورد).");

        // emoji
        header("٥) الإيموجي");
        String ef = Prefs.emojiFont(this);
        rowCard("طقم الإيموجي", ef.isEmpty() ? "إيموجي النظام" : ef.substring(ef.indexOf(':') + 1), v -> pickEmojiSet());
        rowCard("استيراد طقم إيموجي (ملف خط)", "ملف خط إيموجي عندك (أبل / سامسونج / أي طقم). الملف بتجيبه بنفسك.", v -> pick(RQ_EMOJI));
        if (!FontUtil.imported(this, true).isEmpty()) rowCard("حذف طقم مستورد", null, v -> deleteImported(true));
        note("مهم: الإيموجي المرسل هو حرف يونيكود عادي، فالطرف التاني بيشوفه بشكل نظامه هو. شكل الطقم المستورد بيظهر عندك في لوحة الإيموجي. ولو عايزه يظهر زي ما هو عند الطرف التاني، فعّل «🖼 كصورة» في لوحة الإيموجي (بيتبعت صورة PNG في التطبيقات اللي بتقبل صور من الكيبورد زي واتساب وتليجرام). أندرويد بيعرض خطوط الإيموجي بصيغة CBDT وCOLR فقط. ملفات أبل الأصلية (sbix) مش هتشتغل. وحقوق الخطوط عليك: استخدم ملفات عندك حق استخدامها. التطبيق مش بيجيب أي خط من الإنترنت.");
        note("الملصقات المتحركة: في لوحة الإيموجي أول تاب 🎬 فيه ٤٠ ملصق متحرك شغّال من غير إنترنت. اكتب في خانة البحث كلمة زي «حب» أو «تمام» أو «مبروك» أو «قهوة» وهتلاقي الملصقات اللي ليها علاقة، ودوس على اللي يعجبك يتبعت بدل الكلام. لو التطبيق اللي بتكتب فيه مش بيقبل GIF، بيتبعت أول فريم صورة عادية. الرسومات من Twemoji (CC-BY 4.0).");

        // voice
        header("الكتابة بالصوت 🎤");
        boolean micOk = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        rowCard((micOk ? "✅ " : "⬜ ") + "إذن الميكروفون", micOk ? "مسموح" : "دوس عشان تسمح بالميكروفون (بيتطلب مرة واحدة)", v -> {
            Intent i = new Intent(this, VoiceActivity.class); i.putExtra("mode", "perm"); startActivity(i);
        });
        final String[] vl = {"", "ar-EG", "ar-SA", "en-US", "en-GB", "fr-FR", "de-DE", "es-ES", "it-IT", "pt-BR", "tr-TR", "ru-RU", "fa-IR", "zh-CN"};
        final String[] vn = {"تلقائي (حسب لغة الكيبورد؛ العربي = مصري)", "عربي مصري ar-EG", "عربي سعودي ar-SA", "English US", "English UK", "Français", "Deutsch", "Español", "Italiano", "Português BR", "Türkçe", "Русский", "فارسی", "中文"};
        int vsel = 0;
        for (int i = 0; i < vl.length; i++) if (vl[i].equals(Prefs.voiceLang(this))) vsel = i;
        rowCard("لغة الإملاء", vn[vsel], v -> {
            int cur = 0;
            for (int i = 0; i < vl.length; i++) if (vl[i].equals(Prefs.voiceLang(this))) cur = i;
            choose("لغة الإملاء", vn, cur, w -> Prefs.sp(this).edit().putString("voice_lang", vl[w]).apply());
        });
        String[] vm = {"داخل الكيبورد (بيكتب وانت بتتكلم)", "نافذة جوجل للكلام (أكتر ثباتاً على بعض الأجهزة)"};
        rowCard("طريقة الإملاء", vm[Prefs.voiceMode(this)], v -> choose("طريقة الإملاء", vm, Prefs.voiceMode(this), w -> Prefs.sp(this).edit().putInt("voice_mode", w).apply()));
        toggle("إملاء متواصل", "دوسة على 🎤 تشغّل الاستماع ويفضل يكتب لحد ما تدوس تاني للإيقاف", "voice_cont", true);
        toggle("كتم صوت البيب أثناء الإملاء", "بيكتم صوت الوسائط والإشعارات وقت الإملاء بس ويرجّعهم بعد الإيقاف", "voice_mute_beep", true);
        toggle("تفضيل التعرف بدون إنترنت", "لو حزمة اللغة منزّلة على جهازك. مش مضمون في كل الأجهزة.", "voice_offline", false);
        note("🎤 جنب المسافة. التعرف على الكلام بتعمله خدمة الكلام اللي في تليفونك (غالباً Google) مش كيبورد جوبا، وقد تستخدم الإنترنت حسب الجهاز واللغة. كيبورد جوبا نفسه مابيسجّلش ولا بيخزّن صوتك، والنت اللي عنده مستخدمة للتحديث بس. الجودة والعربي المصري بيعتمدوا على الخدمة دي. وبيتوقف في خانات كلمات السر.");

        // feedback
        header("٦) الاهتزاز والصوت");
        String[] hp = {"بدون", "خفيف", "متوسط", "قوي"};
        rowCard("الاهتزاز عند الضغط", hp[Prefs.haptic(this)], v -> choose("الاهتزاز", hp, Prefs.haptic(this), w -> Prefs.sp(this).edit().putInt("haptic", w).apply()));
        String[] sp = {"بدون صوت", "نقرة", "صوت لوحة المفاتيح"};
        rowCard("صوت الضغط", sp[Prefs.sound(this)], v -> choose("صوت الضغط", sp, Prefs.sound(this), w -> Prefs.sp(this).edit().putInt("sound", w).apply()));
        String[] vols = {"٢٥٪", "٥٠٪", "٧٥٪", "١٠٠٪"};
        int[] vv = {25, 50, 75, 100};
        int vi = 1;
        for (int i = 0; i < vv.length; i++) if (vv[i] == Prefs.soundVol(this)) vi = i;
        rowCard("مستوى الصوت", vols[vi], v -> choose("مستوى الصوت", vols, Prefs.soundVol(this) / 25 - 1 < 0 ? 0 : Math.min(3, Prefs.soundVol(this) / 25 - 1), w -> Prefs.sp(this).edit().putInt("sound_vol", vv[w]).apply()));
        note("لو الصوت مش بيطلع: شغّل «أصوات اللمس» من إعدادات الصوت في التليفون.");

        // clipboard
        header("٧) الحافظة");
        long[] ret = {0L, 600000L, 900000L, 1800000L, 3600000L};
        String[] retN = {"عمره ما يتمسح لوحده", "١٠ دقايق", "١٥ دقيقة", "٣٠ دقيقة", "ساعة"};
        int ri = 0;
        for (int i = 0; i < ret.length; i++) if (ret[i] == Prefs.retentionMs(this)) ri = i;
        rowCard("مدة الاحتفاظ بالمنسوخ (غير المثبّت بيتمسح بعدها)", retN[ri], v -> choose("مدة الاحتفاظ", retN, retIdx(ret), w -> Prefs.sp(this).edit().putLong("retention_ms", ret[w]).apply()));
        rowCard("مسح كل المنسوخ (غير المثبّت)", "المثبّت 📌: " + Store.get(this).pinnedCount() + " (مش بيتمسح غير لما تمسحه بنفسك)", v -> { Store.get(this).clearUnpinned(); toast("اتمسح"); render(); });
        note("الحافظة بتحفظ النصوص بس، وبتشتغل لما كيبورد جوبا يكون كيبوردك الحالي (قيد أندرويد ١٠+). نص الباسوردات المعلّم كحساس بيتجاهل، ومفيش حفظ جوه خانات كلمات السر.");

        header("صور الحافظة");
        rowCard("إضافة صور للحافظة", "اختار صور (واحدة أو أكتر). بتتحفظ جوه التطبيق بس. بتظهر في الحافظة > 🖼 صور، ولما تدوس عليها بتتبعت للتطبيق لو بيقبل صور من الكيبورد.", v -> pickImages());
        toggle("اقتراح المنسوخ فوق الكيبورد", "آخر حاجة نسختها (كلمة أو لينك) بتظهر ٤ ثواني بعد النسخ، دوسة = لصق، واسحبها يمين أو شمال تشيلها من الشريط (بتفضل في الحافظة)", "clip_chip", true);
        toggle("التقاط الصور المنسوخة تلقائيًا", "لو نسخت صورة (من تويتر مثلًا) والكيبورد ظاهر أو بيتفتح، بيحاول يحفظها في تاب الصور. محاولة بأقصى جهد: بتفشل لو التطبيق منع الإذن.", "clip_img_auto", true);
        rowCard("شكل الحافظة", new String[]{"قايمة عمودية", "عمودين جنب بعض"}[Prefs.sp(this).getInt("clip_layout", 0)], v -> choose("شكل الحافظة", new String[]{"قايمة عمودية", "عمودين جنب بعض"}, Prefs.sp(this).getInt("clip_layout", 0), w -> Prefs.sp(this).edit().putInt("clip_layout", w).apply()));
        header("إدارة المنسوخ (تعديل / حذف / تثبيت)");
        rowCard("➕ إضافة نص مثبّت", "نص جاهز يفضل في الحافظة دايماً", v -> editClip(null));
        List<Store.Clip> cl = Store.get(this).clips();
        for (int i = 0; i < cl.size() && i < 60; i++) {
            final Store.Clip kc = cl.get(i);
            String shown = kc.text.length() > 120 ? kc.text.substring(0, 120) + "…" : kc.text;
            rowCard((kc.pinned ? "📌 " : "") + shown, "دوس للتعديل أو الحذف", v -> editClip(kc));
        }
        if (cl.isEmpty()) note("الحافظة فاضية دلوقتي.");

        // snippets
        header("٨) اختصارات النص");
        List<String[]> sn = Prefs.snippets(this);
        rowCard("➕ إضافة اختصار", "اكتب كلمة قصيرة (مثلاً: ايم) ولما تدوس مسافة تتحول لجملة كاملة.", v -> addSnippet());
        for (final String[] s : sn) rowCard(s[0] + "  ←  " + s[1], "دوس للحذف", v -> new MaterialAlertDialogBuilder(this).setMessage("حذف الاختصار «" + s[0] + "»؟").setPositiveButton("حذف", (x, y) -> {
            List<String[]> l = Prefs.snippets(this);
            l.removeIf(q -> q[0].equals(s[0]) && q[1].equals(s[1]));
            Prefs.saveSnippets(this, l); render();
        }).setNegativeButton("إلغاء", null).show());

        // typing
        header("٩) الكتابة");
        toggle("شريط اقتراح الكلمات", "اقتراحات تلقائية: كلماتك + قاموس مدمج للغة الحالية + الكلمة الجاية", "suggest_bar", true);
        toggle("مسافة تلقائية بين الكلمات", "المسافة بين الكلمات بتيجي لوحدها: بعد أي علامة ترقيم (، . ؟ !) بتتحط مسافة لوحدها، ولما تختار كلمة من الاقتراحات بتيجي معاها مسافة، ومفتاح المسافة بيدّي مسافة واحدة بالظبط ومش بينزّل سطر. قفله لو عايز تكتب المسافات بنفسك.", "auto_space", true);
        toggle("حرف كبير تلقائي بأول الجملة", null, "autocap", true);
        toggle("تعلّم كلماتك وأرقامك واقتراحها", "الكلمات والأرقام (زي رقم تليفونك أو رقم البطاقة) بتتحفظ على التليفون بس، وبتتجاهل خانات كلمات السر.", "learn", true);
        rowCard("الكلمات والأرقام اللي اتعلمها", "شوف اللي اتحفظ، وامسح كلمة أو رقم لوحده أو امسح الكل. محفوظ على التليفون بس ومش بيتبعت لأي مكان.", v -> showLearned());
        note("زرار ✨ فوق الكيبورد بيفتح شريط الزخرفة: خطوط يونيكود للإنجليزي، وزخرفة عربية بالتشكيل والمد وفواصل. دوس ✖ عادي للرجوع. تقدر تحوّل نص محدد كمان. لازم تعرف إن النص المزخرف حروف خاصة وممكن تظهر مربعات في بعض التطبيقات، ومش بيتدوّر عليه كنص عادي.");
        note("المسطرة: اسحب صباعك يمين وشمال على المسافة عشان تحرّك المؤشر. وزرار «تحديد»: دوسة عادية بتظلّل كل النص، ودوسة مطوّلة بتخلّي الأسهم والسحب يحدّدوا جزء من النص.");

        header("١٠) نسخ احتياطي واستيراد");
        if (getIntent() != null && getIntent().getBooleanExtra("open_snapshot", false)) {
            getIntent().removeExtra("open_snapshot");
            col.post(() -> { try { snapshotDialog(); } catch (Throwable ignored) { } });
        }
        rowCard("نسخة كاملة (ZIP: التطبيق + الإعدادات + الكلمات)", "ملف واحد فيه التطبيق نفسه، وكل إعداداتك واختصاراتك، والكلمات اللي الكيبورد اتعلمها، وكل اللي نسخته. انت اللي بتختار مكان حفظه. مفيهوش أي كلمة سر أو مفتاح.", v -> snapshotDialog());
        rowCard("تصدير الإعدادات", "ملف JSON فيه كل إعداداتك واختصاراتك (وتختار تضمّن الكلمات المتعلَّمة والمنسوخ المثبّت واللغات المضافة). الخطوط المستوردة مش بتتصدّر.", v -> exportDialog());
        rowCard("استيراد الإعدادات", "اختار ملف تصدير كيبورد جوبا. بيستبدل إعداداتك الحالية ويضيف الكلمات.", v -> pick(RQ_IMPORT));
        rowCard("استيراد كلمات واختصارات من ملف", "ملف نصي (.txt/.csv) أو .zip: كلمة في كل سطر، أو «اختصار ⇥ جملة» بتاب. بيقبل ملف تصدير قاموس جيبورد.", v -> pick(RQ_WORDS));
        rowCard("استيراد من سوفت كي / جيبورد: إيه الممكن؟", "دوس للتفاصيل", v -> new MaterialAlertDialogBuilder(this).setTitle("استيراد من كيبوردات تانية")
            .setMessage("مش ممكن تسحب بياناتك من سوفت كي أو جيبورد مباشرة: التطبيقين بيخزنوا بياناتهم في مكان خاص ومحمي ومفيش تطبيق تاني يقدر يقراه، ومفيش ملف تصدير رسمي من سوفت كي (هو بيعمل مزامنة سحابية بحسابك بس).\n\nاللي ممكن:\n• جيبورد: من إعدادات جيبورد > القاموس > القاموس الشخصي، لو فيه تصدير احفظ الملف واستورده هنا. (مش متأكد إن كل إصدار فيه الخيار ده.)\n• أي كيبورد: اكتب كلماتك واختصاراتك في ملف نصي (كلمة في كل سطر، أو اختصار + تاب + جملة) واستورده.\n• كيبورد جوبا بيتعلم من كتابتك تلقائي، فبعد كام يوم هيعرف كلماتك.")
            .setPositiveButton("تمام", null).show());

        header("عن التطبيق");
        rowCard("التحديثات", "الإصدار الحالي " + verName() + " • دوس عشان تتأكد لو فيه نسخة أحدث", v -> checkUpdates(true));
        rowCard("التشخيص", "تقرير محلي: إصدار التطبيق والجهاز، الأذونات، أسماء الإعدادات وأنواعها من غير قيم، سطور آخر تصدير واستيراد، وآخر كراش. من غير نصوصك ولا مسارات ملفات. تبعته إنت بنفسك لو حصلت مشكلة.", v -> startActivity(new android.content.Intent(this, DiagActivity.class)));
        rowCard("الخصوصية", "النت بتستخدم لحاجة واحدة بس: إن التطبيق يعرف لو فيه نسخة أحدث وينزّلها. الاتصال بيحصل مع api.github.com (السؤال) وgithub.com (تنزيل الملف)، مرة واحدة كل ما تفتح التطبيق، ومش بيتبعت معاه أي حاجة عنك ولا أي حرف من اللي بتكتبه.\n\nكل بياناتك (المنسوخ، الكلمات، الاختصارات) محفوظة جوه التطبيق على جهازك وغير مشفرة، ومش بتتعمل لها نسخة احتياطية سحابية. لو مسحت التطبيق بتضيع.", null);
        rowCard("اللي لسه مش موجود (نسخ جاية)", "الكتابة بالسحب (glide) • تصحيح تلقائي وتوقع الكلمة الجاية بذكاء • ملصقات من مكتبات ضخمة زي تيليجرام (اللي عندنا ٤٠ ملصق متحرك جوه التطبيق) • كتابة صينية بخط اليد • ألوان خلفيات صور • مزامنة بين الأجهزة.", null);
        rowCard("قواميس الاقتراح", "قوائم الكلمات الشائعة مأخوذة من حزمة wordfreq (بيانات CC BY-SA 4.0) والصيني من jieba وpypinyin (MIT).", null);
        rowCard("كيبورد جوبا 2.36", "لم يُجرَّب على جهاز حقيقي قبل التسليم، فلو لقيت مشكلة قولّي.", null);
        rowCard("تطوير Sameh Goba", "facebook.com/samehgoba", v -> {
            try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://facebook.com/samehgoba"))); }
            catch (Throwable t) { toast("مفيش تطبيق على الجهاز يفتح الرابط."); }
        });
        View pad = new View(this);
        col.addView(pad, new LinearLayout.LayoutParams(1, dp(40)));
    }
    private String verName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) { return "?"; }
    }

    /** v2.39: one quiet check per launch, and a louder one when the person asks for it. */
    private void checkUpdates(final boolean manual) {
        if (!manual) {
            if (Updater.alreadyChecked()) return;
            Updater.markChecked();
        }
        new Thread(() -> {
            final Updater.Offer o;
            try { o = Updater.check(this); }
            catch (Throwable t) { return; }   // v2.39: an update check must never take the app down
            runOnUiThread(() -> {
                if (o != null) showUpdateOffer(o);
                else if (manual) {
                    String why = Updater.lastProblem;
                    toast("current".equals(why) ? "إنت على آخر نسخة" : "مش قادر أتأكد من التحديث دلوقتي");
                }
            });
        }).start();
    }

    private void showUpdateOffer(final Updater.Offer o) {
        if (isFinishing()) return;
        new MaterialAlertDialogBuilder(this)
            .setTitle("فيه نسخة أحدث: " + o.versionName)
            .setMessage(Updater.offerMessage(o))
            .setPositiveButton("نزّل وثبّت", (d, w) -> {
                toast("بينزّل التحديث...");
                Updater.downloadAndInstall(this, o, () -> toast("مش عارف أنزّل التحديث دلوقتي"));
            })
            .setNegativeButton("مش دلوقتي", null)
            .show();
    }

    private int retIdx(long[] ret) {
        for (int i = 0; i < ret.length; i++) if (ret[i] == Prefs.retentionMs(this)) return i;
        return 0;
    }

    private String fontLabel(String s) {
        if (s.isEmpty()) return "الافتراضي";
        if (s.startsWith("fam:")) return s.substring(4);
        return s.substring(s.indexOf(':') + 1);
    }

    private List<LayoutDef> baseLangs() {
        List<LayoutDef> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (LayoutDef d : LayoutDef.all(this)) if (seen.add(d.lang)) out.add(d);
        return out;
    }
    private void pickLanguages() {
        final List<LayoutDef> all = baseLangs();
        String csv = "," + Prefs.langs(this) + ",";
        final String[] n = new String[all.size()];
        final boolean[] on = new boolean[all.size()];
        for (int i = 0; i < n.length; i++) {
            LayoutDef d = all.get(i);
            n[i] = d.group + (d.custom ? " (مضافة)" : "");
            on[i] = csv.contains("," + d.lang + ",") || csv.contains("," + d.id + ",");
        }
        new MaterialAlertDialogBuilder(this).setTitle("اللغات المفعّلة")
            .setMultiChoiceItems(n, on, (dlg, which, checked) -> on[which] = checked)
            .setPositiveButton("حفظ", (dlg, w) -> {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < on.length; i++) if (on[i]) { if (sb.length() > 0) sb.append(','); sb.append(all.get(i).lang); }
                if (sb.length() == 0) { toast("لازم لغة واحدة على الأقل"); return; }
                Prefs.sp(this).edit().putString("langs", sb.toString()).apply();
                render();
            }).setNegativeButton("إلغاء", null).show();
    }
    private void pickVariantLang() {
        final List<LayoutDef> en = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (LayoutDef d : LayoutDef.enabled(this)) if (seen.add(d.lang)) en.add(d);
        final String[] n = new String[en.size()];
        for (int i = 0; i < n.length; i++) n[i] = en.get(i).group + "  ←  " + en.get(i).name;
        new MaterialAlertDialogBuilder(this).setTitle("اختار اللغة")
            .setItems(n, (dlg, which) -> pickVariant(en.get(which).lang)).setNegativeButton("إلغاء", null).show();
    }
    private void pickVariant(final String lang) {
        final List<LayoutDef> vs = LayoutDef.variantsOf(this, lang);
        String cur = Prefs.sp(this).getString("variant_" + lang, lang);
        int chk = 0;
        final String[] n = new String[vs.size()];
        for (int i = 0; i < n.length; i++) { n[i] = vs.get(i).name; if (vs.get(i).id.equals(cur)) chk = i; }
        new MaterialAlertDialogBuilder(this).setTitle("شكل الكيبورد").setSingleChoiceItems(n, chk, (dlg, which) -> {
            Prefs.sp(this).edit().putString("variant_" + lang, vs.get(which).id).apply();
            dlg.dismiss(); render();
        }).setNegativeButton("إلغاء", null).show();
    }
    private void showSample() {
        TextView t = new TextView(this);
        t.setText(LayoutDef.SAMPLE);
        t.setTextSize(12);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        t.setPadding(dp(16), dp(12), dp(16), dp(12));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        new MaterialAlertDialogBuilder(this).setTitle("مثال ملف لغة").setView(s).setPositiveButton("تمام", null).show();
    }
    private void deleteCustomLayout() {
        final List<LayoutDef> customs = new ArrayList<>();
        for (LayoutDef l : LayoutDef.all(this)) if (l.custom) customs.add(l);
        String[] n = new String[customs.size()];
        for (int i = 0; i < n.length; i++) n[i] = customs.get(i).name;
        choose("احذف لغة", n, -1, w -> {
            new File(new File(getFilesDir(), "layouts"), customs.get(w).fileName).delete();
        });
    }
    private void pickKeyFont() {
        final List<String> specs = new ArrayList<>(), labels = new ArrayList<>();
        specs.add(""); labels.add("الافتراضي");
        for (String f : FontUtil.SYSTEM_FAMILIES) { specs.add("fam:" + f); labels.add(f); }
        for (String f : FontUtil.imported(this, false)) { specs.add("file:" + f); labels.add("📁 " + f); }
        final List<String> sys = FontUtil.systemFontFiles();
        specs.add("*sys"); labels.add("خطوط النظام الأخرى (" + sys.size() + ")…");
        int cur = specs.indexOf(Prefs.keyFont(this));
        choose("خط الكيبورد", labels.toArray(new String[0]), cur, w -> {
            if (specs.get(w).equals("*sys")) {
                String[] sn = sys.toArray(new String[0]);
                new MaterialAlertDialogBuilder(this).setTitle("خطوط النظام").setItems(sn, (dlg, i) -> {
                    Prefs.sp(this).edit().putString("key_font", "sys:" + sn[i]).apply(); render();
                }).show();
            } else Prefs.sp(this).edit().putString("key_font", specs.get(w)).apply();
        });
    }
    private void pickEmojiSet() {
        final List<String> specs = new ArrayList<>(), labels = new ArrayList<>();
        specs.add(""); labels.add("إيموجي النظام");
        for (String f : FontUtil.imported(this, true)) { specs.add("file:" + f); labels.add("📁 " + f); }
        choose("طقم الإيموجي", labels.toArray(new String[0]), Math.max(0, specs.indexOf(Prefs.emojiFont(this))),
            w -> Prefs.sp(this).edit().putString("emoji_font", specs.get(w)).apply());
    }
    private void deleteImported(final boolean emoji) {
        final List<String> l = FontUtil.imported(this, emoji);
        choose("احذف", l.toArray(new String[0]), -1, w -> {
            new File(emoji ? FontUtil.emojiDir(this) : FontUtil.fontDir(this), l.get(w)).delete();
            if (Prefs.keyFont(this).equals("file:" + l.get(w)) && !emoji) Prefs.sp(this).edit().putString("key_font", "").apply();
            if (Prefs.emojiFont(this).equals("file:" + l.get(w)) && emoji) Prefs.sp(this).edit().putString("emoji_font", "").apply();
        });
    }
    private void addSnippet() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText a = new EditText(this); a.setHint("الاختصار (مثلاً: ايم)");
        final EditText t = new EditText(this); t.setHint("النص الكامل"); t.setMinLines(2);
        t.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        l.addView(a); l.addView(t);
        new MaterialAlertDialogBuilder(this).setTitle("اختصار جديد").setView(l).setPositiveButton("حفظ", (dlg, w) -> {
            String ab = a.getText().toString().trim(), tx = t.getText().toString();
            if (ab.isEmpty() || tx.isEmpty() || ab.contains(" ")) { toast("الاختصار كلمة واحدة من غير مسافات، والنص مش فاضي"); return; }
            List<String[]> list = Prefs.snippets(this);
            list.removeIf(q -> q[0].equals(ab));
            list.add(new String[]{ab, tx});
            Prefs.saveSnippets(this, list);
            render();
        }).setNegativeButton("إلغاء", null).show();
    }

    private void editClip(final Store.Clip k) {
        final EditText t = new EditText(this);
        t.setMinLines(3);
        t.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        if (k != null) t.setText(k.text);
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(this).setTitle(k == null ? "نص مثبّت جديد" : "تعديل المنسوخ").setView(t)
            .setPositiveButton("حفظ", (dlg, w) -> {
                String x = t.getText().toString();
                if (x.trim().isEmpty()) { toast("النص فاضي"); return; }
                if (k == null) Store.get(this).insertPinned(x); else Store.get(this).updateClip(k.id, x);
                render();
            }).setNegativeButton("إلغاء", null);
        if (k != null) {
            b.setNeutralButton("حذف", (dlg, w) -> { Store.get(this).deleteClip(k.id); render(); });
            b.setNegativeButton(k.pinned ? "إلغاء التثبيت" : "تثبيت 📌", (dlg, w) -> { Store.get(this).setPinned(k.id, !k.pinned); render(); });
        }
        b.show();
    }
    /** v2.26: build the ZIP off the UI thread, then let him choose where it goes. */
    private void snapshotDialog() {
        Reminder.startClock(this);
        if (android.os.Build.VERSION.SDK_INT >= 33 && !Reminder.canPost(this)) {
            new MaterialAlertDialogBuilder(this)
                .setTitle("تذكير شهري بالنسخة الاحتياطية")
                .setMessage("عشان أقدر أفكّرك مرة كل شهر إنك تعمل نسخة كاملة، التطبيق محتاج إذن الإشعارات. الإشعار بيطلع من التطبيق نفسه على جهازك، ومفيش سيرفر في الموضوع. لو مش عايز، النسخة الكاملة شغالة عادي وانت اللي هتفتحها بنفسك.")
                .setPositiveButton("اسمح بالإشعارات", (d, w) -> {
                    try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, RQ_NOTIF); }
                    catch (Throwable ignored) { }
                })
                .setNegativeButton("مش دلوقتي", (d, w) -> { })
                .show();
        }
        new MaterialAlertDialogBuilder(this)
            .setTitle("نسخة كاملة")
            .setTitle("اقرا ده قبل ما تعمل النسخة")
            .setMessage("الملف اللي هيتعمل فيه:\n• التطبيق نفسه (تقدر تركّبه تاني)\n• كل إعداداتك واختصاراتك\n• الكلمات اللي الكيبورد اتعلمها\n• جزء من اللي نسخته على الموبايل\n\n"
                + "خد بالك: الملف ده مش مشفّر. أي حد يفتحه يقدر يقرا اللي جواه، فالافضل تخليه معاك في مكان أمين، ومتبعتهوش لحد، ومتحطّهوش في مجلد مشترك أو على الإنترنت.\n\n"
                + "اللي بيتشال لوحده: أي حاجة شكلها كلمة سر أو مفتاح أو كود أو رقم كارت، وأي حاجة اتنسخت من برنامج باسوردات أو بنك لو الموبايل بيقول مصدرها.\n\n"
                + "وفي الخطوة الجاية انت اللي تختار مكان الحفظ.")
            .setPositiveButton("جهّز الملف", (d, w) -> {
                toast("بجهّز الملف، ممكن ياخد لحظة...");
                new Thread(() -> {
                    try {
                        final File f = Snapshot.build(this);
                        runOnUiThread(() -> {
                            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            i.setType("application/zip");
                            i.putExtra(Intent.EXTRA_TITLE, f.getName());
                            try {
                                startActivityForResult(i, RQ_SNAP);
                            } catch (Throwable t) {
                                toast("مفيش تطبيق على الجهاز يختار مكان الحفظ.");
                            }
                        });
                    } catch (final Throwable t) {
                        runOnUiThread(() -> toast("فشل تجهيز النسخة: " + t.getClass().getSimpleName()));
                    }
                }).start();
            })
            .setNegativeButton("إلغاء", null)
            .show();
    }

    private File newestExport() {
        File dir = new File(getCacheDir(), "export");
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        File best = null;
        for (File f : fs) if (best == null || f.lastModified() > best.lastModified()) best = f;
        return best;
    }

    private void exportDialog() {
        final String[] n = {"الكلمات المتعلَّمة", "المنسوخ المثبّت", "اللغات المضافة", "اختصارات النص (حاجة أنا كتبتها)"};
        final boolean[] on = exportOpts.clone();
        new MaterialAlertDialogBuilder(this).setTitle("إيه اللي يتصدّر مع الإعدادات؟")
            .setMessage("بيتصدّر بس اللي تعلّمه من القائمة دي. نصوص الحافظة وصورها ومواعيد التذكير مش بتتصدّر أبدًا.")
            .setMultiChoiceItems(n, on, (dlg, i, c) -> on[i] = c)
            .setPositiveButton("اختار مكان الحفظ", (dlg, w) -> {
                exportOpts = on;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, "miftah-settings.json");
                startActivityForResult(i, RQ_EXPORT);
            }).setNegativeButton("إلغاء", null).show();
        toast("الملف غير مشفّر. احفظه في مكان آمن.");
    }

    private void pickImages() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, RQ_CLIPIMG);
    }
    private void addClipImage(Uri u) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(u)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
            int ss = 1; while (Math.max(o.outWidth, o.outHeight) / ss > 1400) ss *= 2;
            o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = ss;
            android.graphics.Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(u)) { b = android.graphics.BitmapFactory.decodeStream(in, null, o); }
            if (b == null) { toast("الملف ده مش صورة"); return; }
            File dir = new File(getFilesDir(), "clipimg"); dir.mkdirs();
            File[] ex = dir.listFiles();
            if (ex != null && ex.length >= 300) { toast("وصلت للحد الأقصى (٣٠٠ صورة). امسح شوية."); return; }
            try (FileOutputStream fo = new FileOutputStream(new File(dir, "mi_" + System.currentTimeMillis() + ".png"))) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo); }
        } catch (Exception e) { toast("فشل إضافة الصورة"); }
    }
    private int shapeIdx() {
        int r = Skin.keyRadiusDp(this);
        if (r >= 13) return 0;
        if (r <= 3) return 2;
        return 1;
    }
    private String colorLabel() {
        String cur = Prefs.sp(this).getString("custom_color", "");
        for (String[] c : COLORS) if (c[1].equals(cur)) return c[0];
        return cur == null || cur.isEmpty() ? "تلقائي (لون الثيم)" : cur;
    }
    private void pickColor() {
        String cur = Prefs.sp(this).getString("custom_color", "");
        int chk = 0;
        String[] n = new String[COLORS.length];
        for (int i = 0; i < COLORS.length; i++) {
            n[i] = COLORS[i][0];
            if (COLORS[i][1].equals(cur)) chk = i;
        }
        choose("لون الكيبورد", n, chk, w -> Prefs.sp(this).edit().putString("custom_color", COLORS[w][1]).apply());
    }
    private void pickPhoto() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, RQ_PHOTO);
    }
    private void pick(int rq) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, rq);
    }
    @Override protected void onActivityResult(int rq, int res, Intent data) {
        super.onActivityResult(rq, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        if (rq == RQ_PHOTO) {
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) { }
            Prefs.sp(this).edit().putString("photo_uri", u.toString()).apply();
            toast("اتظبطت صورة خلفية الكيبورد. اقفل الكيبورد وافتحه عشان تشوفها.");
            render();
            return;
        }
        if (rq == RQ_CLIPIMG) {
            if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) addClipImage(data.getClipData().getItemAt(k).getUri());
            else addClipImage(u);
            toast("اتضافت الصور. هتلاقيها في الحافظة > 🖼 صور");
            render();
            return;
        }
        if (rq == RQ_SNAP) {
            try {
                File f = newestExport();
                if (f == null) { toast("مفيش ملف جاهز، جرّب تاني."); return; }
                try (java.io.OutputStream os = getContentResolver().openOutputStream(u)) {
                    java.io.FileInputStream in = new java.io.FileInputStream(f);
                    byte[] b = new byte[16384];
                    int n;
                    while ((n = in.read(b)) > 0) os.write(b, 0, n);
                    in.close();
                }
                long mb = Math.max(1, f.length() / (1024 * 1024));
                toast("اتحفظت النسخة الكاملة: " + f.getName() + " (حوالي " + mb + " ميجا)");
            } catch (Exception e) { toast("فشل حفظ النسخة"); }
            return;
        }
        if (rq == RQ_EXPORT) {
            try {
                String json = Backup.export(this, exportOpts[0], exportOpts[1], exportOpts[2], exportOpts[3]);
                try (java.io.OutputStream os = getContentResolver().openOutputStream(u)) { os.write(json.getBytes("UTF-8")); }
                toast("اتصدّر الملف");
            } catch (Exception e) { toast("فشل التصدير"); }
            return;
        }
        if (rq == RQ_IMPORT || rq == RQ_WORDS) {
            try (InputStream in = getContentResolver().openInputStream(u)) {
                String nm = "file.txt";
                try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) { int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0) nm = c.getString(i); }
                } catch (Exception ignored) { }
                String msg;
                if (rq == RQ_IMPORT) {
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); if (bo.size() > 30 * 1024 * 1024) throw new Exception("big"); }
                    msg = Backup.importSettings(this, bo.toString("UTF-8"));
                } else msg = Backup.importWords(this, in, nm);
                toast(msg);
            } catch (Exception e) { toast("الملف مش صالح للاستيراد."); }
            render();
            return;
        }
        String name = "file";
        try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
            if (c != null && c.moveToFirst()) { int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i); }
        } catch (Exception ignored) { }
        name = name.replaceAll("[^\\p{L}\\p{N}._ -]", "_");
        try {
            File dir = rq == RQ_LAYOUT ? new File(getFilesDir(), "layouts") : (rq == RQ_FONT ? FontUtil.fontDir(this) : FontUtil.emojiDir(this));
            dir.mkdirs();
            File out = new File(dir, name);
            try (InputStream in = getContentResolver().openInputStream(u); FileOutputStream fo = new FileOutputStream(out)) {
                byte[] buf = new byte[16384]; int n; long total = 0;
                while ((n = in.read(buf)) > 0) { fo.write(buf, 0, n); total += n; if (total > 60L * 1024 * 1024) throw new Exception("big"); }
            }
            if (rq == RQ_LAYOUT) {
                StringBuilder sb = new StringBuilder();
                try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(out), "UTF-8"))) {
                    String l; while ((l = r.readLine()) != null) sb.append(l).append('\n');
                }
                LayoutDef d2 = LayoutDef.parse(sb.toString());
                if (d2 == null) { out.delete(); toast("الملف مش بتنسيق صحيح. شوف «شكل ملف اللغة»."); return; }
                String csv = Prefs.langs(this);
                if (!("," + csv + ",").contains("," + d2.lang + ",")) Prefs.sp(this).edit().putString("langs", csv + "," + d2.lang).apply();
                toast("اتضافت لغة: " + d2.name);
            } else {
                boolean ok = true;
                try { Typeface.createFromFile(out); } catch (Throwable t) { ok = false; }
                if (!ok) { out.delete(); toast("الملف ده مش خط صالح."); return; }
                if (rq == RQ_FONT) Prefs.sp(this).edit().putString("key_font", "file:" + name).apply();
                else Prefs.sp(this).edit().putString("emoji_font", "file:" + name).apply();
                toast("اتضاف واتفعّل: " + name);
            }
        } catch (Exception e) { toast("فشل استيراد الملف"); }
        render();
    }
}
