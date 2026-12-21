package com.miftah.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Plays one sticker GIF from the app's assets. Decoded once per sticker, then reused. */
public class AnimView extends View {
    private static final Map<String, Movie> CACHE = new HashMap<>();
    private Movie movie;
    private String name;
    private long start;

    public AnimView(Context c) {
        super(c);
        start = SystemClock.uptimeMillis();
    }

    public void setSticker(String id) {
        if (id == null || id.equals(name)) return;
        name = id;
        movie = movieFor(getContext(), id);
        start = SystemClock.uptimeMillis();
        invalidate();
    }

    static Movie movieFor(Context c, String id) {
        synchronized (CACHE) {
            if (CACHE.containsKey(id)) return CACHE.get(id);
        }
        Movie m = null;
        try {
            InputStream is = c.getAssets().open("anim/" + id + ".gif");
            m = Movie.decodeStream(is);
            is.close();
        } catch (Throwable ignored) { }
        synchronized (CACHE) {
            if (CACHE.size() > 60) CACHE.clear();
            CACHE.put(id, m);
        }
        return m;
    }

    @Override protected void onDraw(Canvas c) {
        if (movie == null || movie.width() <= 0 || movie.height() <= 0) return;
        int dur = movie.duration();
        if (dur <= 0) dur = 700;
        movie.setTime((int) ((SystemClock.uptimeMillis() - start) % dur));
        float sx = (float) getWidth() / movie.width();
        float sy = (float) getHeight() / movie.height();
        int save = c.save();
        c.scale(sx, sy);
        movie.draw(c, 0, 0);
        c.restoreToCount(save);
        postInvalidateOnAnimation();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
    }
}
