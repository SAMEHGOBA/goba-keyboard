package com.miftah.keyboard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;

/** Serves rendered emoji PNGs (cache dir) to the app being typed in, for "send emoji as image". */
public class ImageProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) {
        String n = u.getLastPathSegment();
        return n != null && n.startsWith("an_") ? "image/gif" : "image/png";
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = new File(uri.getLastPathSegment() == null ? "x" : uri.getLastPathSegment()).getName();
        File f;
        if (name.startsWith("an_")) f = new File(new File(getContext().getCacheDir(), "anim"), name.substring(3));
        else if (name.startsWith("ci_")) f = new File(new File(getContext().getFilesDir(), "clipimg"), name);
        else f = new File(new File(getContext().getCacheDir(), "emoji"), name);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
