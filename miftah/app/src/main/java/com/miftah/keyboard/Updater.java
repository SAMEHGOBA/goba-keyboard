package com.miftah.keyboard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * v2.39: the only network code in this app, and it does one thing - asks GitHub whether a newer
 * version exists and downloads it if the person says yes.
 *
 * Two hosts, both named in the privacy text: api.github.com for the question, github.com for the
 * file. Nothing about the person is sent: no account, no identifier, no usage data, and nothing
 * they typed. The check runs once per app launch, in the background, and says nothing at all unless
 * there is a strictly newer version with an unambiguous version code.
 *
 * Every failure path returns quietly. A keyboard that shows a network error over someone's writing
 * is worse than a keyboard that misses an update.
 */
public final class Updater {

    public static final String LATEST = "https://api.github.com/repos/SAMEHGOBA/goba-keyboard/releases/latest";
    private static final String UA = "GobaKeyboard";
    private static boolean checkedThisRun = false;

    /** What to offer: the release and the file to fetch. Null means say nothing. */
    public static final class Offer {
        public final String versionName;
        public final int versionCode;
        public final String apkUrl;
        Offer(String n, int c, String u) { versionName = n; versionCode = c; apkUrl = u; }
    }

    public static int installedCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionCode;
        } catch (Throwable t) { return -1; }
    }

    /** Why the last check produced nothing: network, json, nocode, nourl, current. Manual button only. */
    public static volatile String lastProblem = null;

    public static boolean alreadyChecked() { return checkedThisRun; }
    public static void markChecked() { checkedThisRun = true; }

    /**
     * Asks GitHub. Returns null for every "say nothing" case: no network, bad JSON, no versionCode
     * line, an ambiguous number, an equal or lower number, or no usable asset URL.
     */
    public static Offer check(Context c) {
        int installed = installedCode(c);
        if (installed <= 0) return null;
        String json;
        lastProblem = null;
        try {
            json = get(LATEST);
        } catch (Throwable t) {
            lastProblem = "network";
            return null;                                  // offline, DNS, timeout: say nothing
        }
        ReleaseInfo info = ReleaseInfo.parse(json);
        if (info == null) { lastProblem = "json"; return null; }
        Integer code = info.versionCode();
        if (code == null) { lastProblem = "nocode"; return null; }
        if (!ReleaseBody.isNewer(code, installed)) { lastProblem = "current"; return null; }
        if (!info.assetUrlOk()) { lastProblem = "nourl"; return null; }
        return new Offer(info.tag == null ? "v?" : info.tag, code, info.assetUrl);
    }

    /** Downloads the APK into the app's own cache, then hands it to the system installer. */
    public static void downloadAndInstall(final Activity act, final Offer offer, final Runnable onFail) {
        new Thread(() -> {
            File out = null;
            try {
                File dir = new File(act.getCacheDir(), "updates");
                dir.mkdirs();
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) f.delete();
                out = new File(dir, "update-" + offer.versionCode + ".apk");
                HttpURLConnection cn = (HttpURLConnection) new URL(offer.apkUrl).openConnection();
                cn.setConnectTimeout(15000);
                cn.setReadTimeout(30000);
                cn.setRequestProperty("User-Agent", UA);
                cn.setInstanceFollowRedirects(true);
                InputStream in = new BufferedInputStream(cn.getInputStream());
                FileOutputStream fo = new FileOutputStream(out);
                byte[] buf = new byte[32768];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                    total += n;
                    if (total > 120L * 1024 * 1024) throw new IllegalStateException("too big");
                }
                fo.close();
                in.close();
                cn.disconnect();
                final File apk = out;
                act.runOnUiThread(() -> install(act, apk, onFail));
            } catch (Throwable t) {
                if (out != null) out.delete();
                act.runOnUiThread(() -> { if (onFail != null) onFail.run(); });
            }
        }).start();
    }

    private static void install(Activity act, File apk, Runnable onFail) {
        try {
            Uri uri = androidx.core.content.FileProvider.getUriForFile(act, "com.miftah.keyboard.diag", apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            Diag.crumb(act, "update handed to installer");
        } catch (Throwable t) {
            if (onFail != null) onFail.run();
        }
    }

    private static String get(String url) throws Exception {
        HttpURLConnection cn = (HttpURLConnection) new URL(url).openConnection();
        cn.setConnectTimeout(10000);
        cn.setReadTimeout(15000);
        cn.setRequestProperty("User-Agent", UA);
        cn.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            int code = cn.getResponseCode();
            if (code != 200) throw new IllegalStateException("http " + code);
            InputStream in = cn.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > 512 * 1024) throw new IllegalStateException("too big");
            }
            in.close();
            return bo.toString("UTF-8");
        } finally {
            cn.disconnect();
        }
    }

    /** The offer text. Short, and it never pretends the update is required. */
    public static String offerMessage(Offer o) {
        return "فيه نسخة أحدث: " + o.versionName + ".\n"
                + "التطبيق هينزّل الملف من GitHub، وبعدين النظام هو اللي هيسألك تثبّته. "
                + "مفيش أي حاجة تانية بتتبعت.";
    }

    private Updater() { }
}
