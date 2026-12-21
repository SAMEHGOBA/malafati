package com.instinct.files;

import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Recycle bin. Every step fails closed: the original is only removed after the
 * copy inside the bin is verified, and the bin copy is only removed after the
 * restore is verified.
 */
public class Trash {
    public static String lastError;

    public static class Item {
        public File box;
        public File data;
        public String name = "";
        public String original = "";
        public long time;
    }

    public static File dir() {
        return new File(Environment.getExternalStorageDirectory(), ".MalafatiTrash");
    }

    private static String newId() {
        return System.currentTimeMillis() + "-" + (int) (Math.random() * 1000000);
    }

    public static boolean delete(File f) {
        lastError = null;
        if (f == null || !f.exists()) { lastError = "الملف مش موجود"; return false; }
        File d = dir();
        if (!d.exists() && !d.mkdirs()) { lastError = "مقدرتش أجهز سلة المحذوفات"; return false; }
        if (!d.isDirectory() || !d.canWrite()) { lastError = "سلة المحذوفات مش قابلة للكتابة"; return false; }

        String id = newId();
        File box = new File(d, id);
        if (!box.mkdirs()) { lastError = "مقدرتش أعمل مكان في السلة"; return false; }
        File info = new File(d, id + ".info");
        File data = new File(box, f.getName());

        String body = f.getAbsolutePath() + "\n" + System.currentTimeMillis() + "\n" + f.getName();
        if (!writeVerified(info, body)) {
            cleanup(box, info);
            lastError = "مقدرتش أكتب بيانات السلة";
            return false;
        }

        // Fast path: a plain rename moves the entry into the bin, so there is nothing left to delete.
        if (f.renameTo(data)) return true;

        // Slow path: copy, check byte and file counts, then delete the original.
        if (!FsOps.copyRecursive(f, data, null)) {
            cleanup(box, info);
            lastError = "مقدرتش أنقل الملف للسلة";
            return false;
        }
        long a = FsOps.sizeOf(f);
        long b = FsOps.sizeOf(data);
        int ca = FsOps.countOf(f);
        int cb = FsOps.countOf(data);
        if (a != b || ca != cb) {
            cleanup(box, info);
            lastError = "النقل مش مكتمل، الملف زي ما هو";
            return false;
        }

        if (!FsOps.deleteRecursive(f)) {
            if (FsOps.moveTo(data, f)) {
                cleanup(box, info);
                lastError = "مقدرتش أمسح الملف، سايبه زي ما هو";
            } else {
                lastError = "الملف محفوظ في السلة بس مش قادر أمسح الأصل";
            }
            return false;
        }
        return true;
    }

    /** Same as delete(), but the move itself is done by root. */
    public static boolean addViaRoot(File f) {
        lastError = null;
        if (f == null || !f.exists()) { lastError = "\u0627\u0644\u0645\u0644\u0641 \u0645\u0634 \u0645\u0648\u062c\u0648\u062f"; return false; }
        File d = dir();
        if (!d.exists() && !d.mkdirs()) { lastError = "\u0645\u0642\u062f\u0631\u062a\u0634 \u0623\u062c\u0647\u0632 \u0627\u0644\u0633\u0644\u0629"; return false; }
        String id = newId();
        File box = new File(d, id);
        File info = new File(d, id + ".info");
        if (!box.mkdirs()) { lastError = "\u0645\u0642\u062f\u0631\u062a\u0634 \u0623\u0639\u0645\u0644 \u0645\u0643\u0627\u0646 \u0641\u064a \u0627\u0644\u0633\u0644\u0629"; return false; }
        String body = f.getAbsolutePath() + "\n" + System.currentTimeMillis() + "\n" + f.getName();
        if (!writeVerified(info, body)) { cleanup(box, info); lastError = "\u0645\u0642\u062f\u0631\u062a\u0634 \u0623\u0643\u062a\u0628 \u0628\u064a\u0627\u0646\u0627\u062a \u0627\u0644\u0633\u0644\u0629"; return false; }
        File dst = new File(box, f.getName());
        if (!FsOps.rootMove(f, dst)) {
            cleanup(box, info);
            lastError = "Root \u0645\u0642\u062f\u0631\u0634 \u064a\u0646\u0642\u0644 \u0627\u0644\u0645\u0644\u0641";
            return false;
        }
        return true;
    }

    private static boolean writeVerified(File f, String body) {
        try {
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(body.getBytes("UTF-8"));
                out.flush();
                out.getFD().sync();
            } finally {
                out.close();
            }
            String back = readAll(f);
            return body.equals(back);
        } catch (Throwable t) {
            return false;
        }
    }

    private static String readAll(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[(int) f.length()];
                int n = 0;
                while (n < buf.length) {
                    int r = in.read(buf, n, buf.length - n);
                    if (r <= 0) break;
                    n += r;
                }
                return new String(buf, 0, n, "UTF-8");
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private static void cleanup(File box, File info) {
        try { FsOps.deleteRecursive(box); } catch (Throwable ignored) { }
        try { info.delete(); } catch (Throwable ignored) { }
    }

    public static List<Item> list() {
        List<Item> out = new ArrayList<Item>();
        File d = dir();
        File[] files = d.listFiles();
        if (files == null) return out;
        for (File f : files) {
            if (!f.getName().endsWith(".info")) continue;
            Item it = new Item();
            String id = f.getName().substring(0, f.getName().length() - 5);
            it.box = new File(d, id);
            String body = readAll(f);
            if (body != null) {
                String[] lines = body.split("\n");
                if (lines.length >= 3) {
                    it.original = lines[0];
                    it.name = lines[2];
                    try { it.time = Long.parseLong(lines[1].trim()); } catch (Throwable ignored) { }
                }
            }
            if (it.name.isEmpty()) it.name = it.box.getName();
            it.data = new File(it.box, it.name);
            if (!it.box.exists()) continue;
            out.add(it);
        }
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) { return Long.compare(b.time, a.time); }
        });
        return out;
    }

    public static boolean restore(Item it) {
        lastError = null;
        if (it == null || it.data == null) { lastError = "العنصر مش موجود"; return false; }
        if (!it.data.exists()) { lastError = "الملف مش موجود في السلة"; return false; }
        File target = it.original.isEmpty() ? null : new File(it.original);
        if (target == null) { lastError = "مش عارف مكانه الأصلي"; return false; }
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            lastError = "مقدرتش أعمل المجلد الأصلي";
            return false;
        }
        if (target.exists()) target = FsOps.unique(parent, target.getName());

        boolean ok = it.data.renameTo(target);
        if (!ok) {
            ok = FsOps.copyRecursive(it.data, target, null)
                    && FsOps.sizeOf(it.data) == FsOps.sizeOf(target);
        }
        if (!ok) { lastError = "الاستعادة فشلت، الملف لسه في السلة"; return false; }

        FsOps.deleteRecursive(it.data);
        File info = new File(dir(), it.box.getName() + ".info");
        info.delete();
        it.box.delete();
        return true;
    }

    public static void empty() {
        File d = dir();
        File[] files = d.listFiles();
        if (files == null) return;
        for (File f : files) FsOps.deleteRecursive(f);
    }

    /** Deletes items older than the given number of days. Returns how many went. */
    public static int purge(int days) {
        if (days <= 0) return 0;
        long cut = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
        int n = 0;
        for (Item it : list()) {
            if (it.time > 0 && it.time < cut) {
                FsOps.deleteRecursive(it.box);
                new File(dir(), it.box.getName() + ".info").delete();
                n++;
            }
        }
        return n;
    }

    public static long size() {
        return FsOps.sizeOf(dir());
    }
}
