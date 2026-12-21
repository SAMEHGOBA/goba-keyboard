package com.miftah.keyboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.view.Gravity;
import java.io.InputStream;

/**
 * Keyboard skin: a preset theme plus the user's own choices - custom colour, photo background,
 * dim and blur for the photo, key opacity, key corner radius. Everything stays on the device.
 */
public class Skin {

    public static boolean hasPhoto(Context c) {
        String u = Prefs.sp(c).getString("photo_uri", "");
        return u != null && !u.isEmpty();
    }
    public static String photoUri(Context c) { return Prefs.sp(c).getString("photo_uri", ""); }
    public static int dim(Context c) { return Math.max(0, Math.min(85, Prefs.sp(c).getInt("photo_dim", 45))); }
    public static int blur(Context c) { return Math.max(0, Math.min(12, Prefs.sp(c).getInt("photo_blur", 0))); }
    public static int keyAlphaPct(Context c) { return Math.max(20, Math.min(100, Prefs.sp(c).getInt("key_alpha", 100))); }
    public static int keyRadiusDp(Context c) { return Math.max(0, Math.min(26, Prefs.sp(c).getInt("key_radius", 12))); }

    /** The theme actually drawn: preset + custom colour, with light text when a photo sits behind the keys. */
    public static ThemeDef effective(Context c) {
        ThemeDef base = ThemeDef.get(Prefs.theme(c));
        ThemeDef t = new ThemeDef(base);
        int col = customColor(c);
        if (col != 0) {
            t.accent = col;
            t.accentText = luminance(col) > 0.55 ? 0xFF101418 : 0xFFFFFFFF;
            t.key = blend(base.key, col, 0.22f);
            t.special = blend(base.special, col, 0.30f);
            t.keyPressed = blend(base.keyPressed, col, 0.30f);
            t.bg = blend(base.bg, col, 0.10f);
            t.popup = blend(base.popup, col, 0.25f);
        }
        if (hasPhoto(c)) {
            if (luminance(t.key) < 0.5) { t.text = 0xFFF4F7FB; t.subtext = 0xFFD3DAE3; }
            else { t.text = 0xFF11161C; t.subtext = 0xFF4A5560; }
        }
        return t;
    }

    public static int customColor(Context c) {
        String s = Prefs.sp(c).getString("custom_color", "");
        if (s == null || s.length() != 7) return 0;
        try { return Color.parseColor(s); } catch (Exception e) { return 0; }
    }

    /** Photo + dim layer for the whole keyboard area. Falls back to a plain colour when there is no photo. */
    public static Drawable background(Context c, int maxW) {
        Bitmap bmp = load(c, photoUri(c), maxW, blur(c));
        if (bmp == null) return new ColorDrawable(effective(c).bg);
        BitmapDrawable bd = new BitmapDrawable(c.getResources(), bmp);
        bd.setGravity(Gravity.FILL);
        int a = (int) (255f * dim(c) / 100f);
        ColorDrawable over = new ColorDrawable(Color.argb(a, 0, 0, 0));
        return new LayerDrawable(new Drawable[]{bd, over});
    }

    private static String cacheKey = "";
    private static Bitmap cacheBmp;

    /** Decoded (and softened) photo, cached so re-showing the keyboard does not decode again. */
    public static synchronized Bitmap load(Context c, String uri, int maxW, int blur) {
        if (uri == null || uri.isEmpty()) return null;
        String key = uri + "|" + blur + "|" + maxW;
        if (key.equals(cacheKey)) return cacheBmp;
        Bitmap bmp = null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(uri))) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (maxW > 0 && o.outWidth / (sample * 2) >= maxW) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(uri))) {
                bmp = BitmapFactory.decodeStream(in, null, o2);
            }
            if (bmp != null && blur > 0) bmp = soften(bmp, blur);
        } catch (Exception e) {
            bmp = null;
        }
        cacheKey = key;
        cacheBmp = bmp;
        return bmp;
    }

    /** Cheap blur: shrink, then scale back up with filtering. Soft, not a heavy gaussian. */
    private static Bitmap soften(Bitmap src, int r) {
        int w = Math.max(1, src.getWidth() / (r + 1));
        int h = Math.max(1, src.getHeight() / (r + 1));
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        Bitmap out = Bitmap.createScaledBitmap(small, src.getWidth(), src.getHeight(), true);
        if (small != src && small != out) small.recycle();
        return out;
    }

    public static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * t), g = (int) (ag + (bg - ag) * t), bl = (int) (ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
    public static double luminance(int col) {
        return (0.2126 * ((col >> 16) & 0xFF) + 0.7152 * ((col >> 8) & 0xFF) + 0.0722 * (col & 0xFF)) / 255.0;
    }
}
