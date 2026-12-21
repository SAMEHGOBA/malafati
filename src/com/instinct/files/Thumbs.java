package com.instinct.files;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Thumbs {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Cb { void done(String path, Bitmap bmp); }

    public static Bitmap cached(String path) { return CACHE.get(path); }

    public static void load(final String path, final int px, final Cb cb) {
        Bitmap hit = CACHE.get(path);
        if (hit != null) { cb.done(path, hit); return; }
        POOL.execute(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(path, o);
                    int big = Math.max(o.outWidth, o.outHeight);
                    int sample = 1;
                    while (big / sample > px * 2 && sample < 32) sample *= 2;
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = sample;
                    b = BitmapFactory.decodeFile(path, o2);
                    if (b != null) CACHE.put(path, b);
                } catch (Throwable ignored) { }
                final Bitmap fb = b;
                // Views may only be touched on the main thread.
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        try { cb.done(path, fb); } catch (Throwable ignored) { }
                    }
                });
            }
        });
    }

    public static boolean isImage(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")
                || n.endsWith(".bmp") || n.endsWith(".gif") || n.endsWith(".heic") || n.endsWith(".heif");
    }

    public static void clearCache() { CACHE.evictAll(); }

    public static void forget(File f) { CACHE.remove(f.getAbsolutePath()); }
}
