package com.yg.cdrprobe;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Writes the probe log to Download/DSH-Go/CDRProbe.log via MediaStore (no storage permission needed).
 * Also keeps the last 60 KB in memory so each flush rewrites the whole file.
 */
final class FileLog {
    private static final String SP = "cdrprobe_log";
    private static final String KEY_URI = "log_uri";
    private static final String NAME = "CDRProbe.log";
    private static final int MAX = 800000;
    private static final StringBuilder BUF = new StringBuilder();
    private static volatile Context app;

    private FileLog() {}

    static void setApp(Context c) {
        if (c != null) app = c.getApplicationContext();
    }

    static synchronized void add(String tag, String msg) {
        try {
            if (BUF.length() > MAX) BUF.delete(0, BUF.length() - MAX);
            BUF.append(tag).append(' ').append(msg).append('\n');
            flushLocked();
        } catch (Throwable ignored) {}
    }

    private static void flushLocked() {
        Context c = app;
        if (c == null) { c = currentApp(); if (c == null) return; app = c; }
        if (Build.VERSION.SDK_INT < 29) return;
        try {
            ContentResolver cr = c.getContentResolver();
            SharedPreferences sp = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
            Uri uri = null;
            String s = sp.getString(KEY_URI, null);
            if (s != null) { try { uri = Uri.parse(s); } catch (Throwable ignored) {} }
            if (uri == null) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, NAME);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DSH-Go");
                uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) sp.edit().putString(KEY_URI, uri.toString()).apply();
            }
            if (uri == null) return;
            byte[] data = BUF.toString().getBytes(StandardCharsets.UTF_8);
            boolean ok = false;
            try (ParcelFileDescriptor pfd = cr.openFileDescriptor(uri, "rwt");
                 FileOutputStream fos = new FileOutputStream(pfd.getFileDescriptor())) {
                fos.write(data);
                fos.flush();
                ok = true;
            } catch (Throwable ignored) {}
            if (!ok) {
                try (java.io.OutputStream os = cr.openOutputStream(uri, "wt")) {
                    if (os != null) { os.write(data); os.flush(); ok = true; }
                } catch (Throwable ignored) {}
            }
            if (!ok) sp.edit().remove(KEY_URI).apply();
        } catch (Throwable t) {
            try { c.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().remove(KEY_URI).apply(); } catch (Throwable ignored) {}
        }
    }

    private static Context currentApp() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object a = at.getMethod("currentApplication").invoke(null);
            if (a instanceof Context) return (Context) a;
        } catch (Throwable ignored) {}
        return null;
    }
}
