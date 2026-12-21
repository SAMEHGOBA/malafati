package com.instinct.files;

import android.app.Application;
import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Saves the last crash so the app can show it instead of dying silently. */
public class App extends Application {

    public static final String PREFS = "malafati";

    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try { save(App.this, e); } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    public static int versionCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static void save(Context c, Throwable e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        String text = "version: " + versionCode(c) + "\nthread: " + Thread.currentThread().getName() + "\n" + sw.toString();
        try {
            c.getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("lastCrash", text)
                    .putInt("lastCrashVer", versionCode(c))
                    .commit();
        } catch (Throwable ignored) { }
        try {
            File dir = c.getExternalFilesDir(null);
            if (dir != null) {
                if (!dir.exists()) dir.mkdirs();
                FileOutputStream out = new FileOutputStream(new File(dir, "last-crash.txt"));
                out.write(text.getBytes("UTF-8"));
                out.close();
            }
        } catch (Throwable ignored) { }
    }
}
