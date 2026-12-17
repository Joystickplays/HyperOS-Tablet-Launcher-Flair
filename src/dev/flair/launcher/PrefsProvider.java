package dev.flair.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import java.util.Map;

/** Serves the settings to the hooked launcher as (key, value) rows. Read-only. */
public class PrefsProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        MatrixCursor c = new MatrixCursor(new String[]{"key", "value"});
        try {
            for (Map.Entry<String, ?> e : getContext().getSharedPreferences(Prefs.FILE, 0).getAll().entrySet())
                c.addRow(new Object[]{e.getKey(), String.valueOf(e.getValue())});
        } catch (IllegalStateException lockedBeforeFirstUnlock) {
            return null; // launcher keeps its current values
        }
        return c;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
