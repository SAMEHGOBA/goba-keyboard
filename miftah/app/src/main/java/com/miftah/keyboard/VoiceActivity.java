package com.miftah.keyboard;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.widget.Toast;
import java.util.ArrayList;

/** Transparent helper: asks for the microphone permission, or opens the system speech dialog. */
public class VoiceActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String mode = getIntent().getStringExtra("mode");
        if ("perm".equals(mode)) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { done(true); return; }
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        } else {
            try {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                String lang = getIntent().getStringExtra("lang");
                if (lang != null) { i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang); i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang); }
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                startActivityForResult(i, 2);
            } catch (Exception e) {
                Toast.makeText(this, "مفيش خدمة تعرّف على الكلام على الجهاز ده", Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }
    private void done(boolean granted) {
        if (granted) KeyboardService.onMicGranted();
        finish();
    }
    @Override public void onRequestPermissionsResult(int rq, String[] p, int[] r) {
        boolean ok = r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED;
        if (!ok) Toast.makeText(this, "من غير إذن الميكروفون الكتابة بالصوت مش هتشتغل. تقدر تسمح من إعدادات التطبيق.", Toast.LENGTH_LONG).show();
        done(ok);
    }
    @Override protected void onActivityResult(int rq, int res, Intent data) {
        super.onActivityResult(rq, res, data);
        if (res == RESULT_OK && data != null) {
            ArrayList<String> l = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (l != null && !l.isEmpty()) KeyboardService.deliverVoice(l.get(0));
        }
        finish();
    }
}
