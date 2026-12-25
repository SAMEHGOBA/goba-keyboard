package com.miftah.keyboard;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * v2.36: the diagnostics screen. Reached from a row inside the settings, not from its own
 * app-drawer icon: a keyboard with two icons called Goba Keyboard is worse than one screen.
 *
 * It shows exactly the text that goes into diag.txt, so what the user reads is what gets sent.
 */
public class DiagActivity extends Activity {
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
        cAccent = dark ? Color.parseColor("#2DD4BF") : Color.parseColor("#0F766E");
    }

    private int dp(float v) { return (int) (v * d); }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        d = getResources().getDisplayMetrics().density;
        applyTheme();
        setTheme(dark ? R.style.Theme_Goba : R.style.Theme_Goba_Light);
        super.onCreate(b);
        Diag.installCrashHook(getApplicationContext());
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(Color.parseColor("#0F766E"));
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(cBg);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col);
        setContentView(sv);
        render();
    }

    private void render() {
        col.removeAllViews();
        col.setPadding(0, dp(10), 0, dp(24));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView back = text("رجوع", 14, cAccent, true);
        back.setPadding(dp(6), dp(8), dp(14), dp(8));
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        TextView title = text("التشخيص", 19, cText, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(title, tp);
        col.addView(bar);

        TextView note = text("تقرير محلي عن التطبيق والجهاز. مفيهوش نصوصك، ولا اللي نسخته، ولا أي مسار ملف، ولا كلماتك. "
                + "التقرير ده مش بيتبعت لوحده: إنت اللي بتختار تبعته. النت في التطبيق مستخدمة للتحديث بس.", 12.5f, cSub, false);
        note.setPadding(dp(18), dp(2), dp(18), dp(10));
        col.addView(note);

        MaterialButton send = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        send.setText("ابعت التقرير");
        send.setTextSize(15);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(dp(12), dp(6), dp(12), dp(6));
        send.setLayoutParams(sp);
        send.setOnClickListener(v -> send());
        col.addView(send);

        MaterialButton clear = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        clear.setText("امسح السجل");
        clear.setTextSize(15);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.setMargins(dp(12), dp(2), dp(12), dp(6));
        clear.setLayoutParams(cp);
        clear.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle("امسح السجل؟")
                .setMessage("هيمسح سطور التصدير والاستيراد وآخر كراش والخطوات اللي اتسجلت. التقرير اللي هيتولد بعد كده يبدأ من الأول.")
                .setPositiveButton("امسح", (dl, w) -> { Diag.clear(this); render(); toast("اتمسح"); })
                .setNegativeButton("إلغاء", null).show());
        col.addView(clear);

        // v2.37: the buttons come before the report. Fifty-six key lines filled the screen and
        // pushed «ابعت التقرير» below the fold, so the action could not be seen on opening.
        String report = Diag.report(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable(); g.setColor(cCard); g.setCornerRadius(dp(12));
        c.setBackground(g);
        c.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(12), dp(10), dp(12), dp(8));
        c.setLayoutParams(lp);
        TextView body = text(report, 11.5f, cText, false);
        body.setTextDirection(View.TEXT_DIRECTION_LTR);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextIsSelectable(true);
        c.addView(body);
        col.addView(c);
    }

    private void send() {
        try {
            android.net.Uri u = androidx.core.content.FileProvider.getUriForFile(this, "com.miftah.keyboard.diag", Diag.reportFile(this));
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.putExtra(Intent.EXTRA_SUBJECT, "Goba Keyboard diag");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "ابعت التقرير"));
        } catch (Throwable t) {
            toast("مش عارف أجهّز الملف");
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
