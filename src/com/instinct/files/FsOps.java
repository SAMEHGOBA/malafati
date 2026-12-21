package com.instinct.files;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

public class FsOps {

    public interface Progress {
        void tick(String msg);
        boolean cancelled();
    }

    public static long sizeOf(File f) {
        if (Perms.isLink(f)) return f.length();
        if (f.isFile()) return f.length();
        long total = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) total += sizeOf(k);
        return total;
    }

    public static int countOf(File f) {
        if (Perms.isLink(f)) return 1;
        if (f.isFile()) return 1;
        int n = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) n += countOf(k);
        return n;
    }

    public static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
        for (int i = 2; i < 10000; i++) {
            File c = new File(dir, base + " (" + i + ")" + ext);
            if (!c.exists()) return c;
        }
        return new File(dir, base + "-" + System.currentTimeMillis() + ext);
    }

    public static boolean copyRecursive(File src, File dst, Progress p) {
        try {
            if (Perms.isLink(src) && src.isDirectory()) return true;
            if (src.isDirectory()) {
                if (!dst.exists() && !dst.mkdirs()) return false;
                File[] kids = src.listFiles();
                if (kids == null) return false;
                for (File k : kids) {
                    if (p != null && p.cancelled()) return false;
                    if (!copyRecursive(k, new File(dst, k.getName()), p)) return false;
                }
                return true;
            }
            copyFile(src, dst);
            return dst.length() == src.length();
        } catch (IOException e) {
            return false;
        }
    }

    public static void copyFile(File src, File dst) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        FileInputStream in = new FileInputStream(src);
        FileOutputStream out = new FileOutputStream(dst);
        byte[] buf = new byte[64 * 1024];
        try {
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            out.getFD().sync();
        } finally {
            try { in.close(); } catch (IOException ignored) { }
            try { out.close(); } catch (IOException ignored) { }
        }
    }

    /** Deletes without following symlinks into other trees. */
    public static boolean deleteRecursive(File f) {
        if (Perms.isLink(f)) return f.delete();
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) if (!deleteRecursive(k)) return false;
        }
        return f.delete();
    }

    public static boolean moveTo(File src, File dst) {
        if (src.renameTo(dst)) return true;
        if (!copyRecursive(src, dst, null)) return false;
        if (sizeOf(src) != sizeOf(dst)) return false;
        return deleteRecursive(src);
    }

    /** Last resort for paths the app cannot touch, on a rooted phone. */
    public static boolean rootDelete(File f) {
        if (!RootShell.available()) return false;
        RootShell.exec("rm -rf " + RootShell.q(f.getAbsolutePath()), 20000);
        return !f.exists();
    }

    public static boolean rootMove(File src, File dst) {
        if (!RootShell.available()) return false;
        RootShell.exec("mkdir -p " + RootShell.q(dst.getParentFile().getAbsolutePath()), 15000);
        RootShell.exec("mv " + RootShell.q(src.getAbsolutePath()) + " " + RootShell.q(dst.getAbsolutePath()), 20000);
        return dst.exists() && !src.exists();
    }

    public static boolean rootCopy(File src, File dst) {
        if (!RootShell.available()) return false;
        RootShell.exec("mkdir -p " + RootShell.q(dst.getParentFile().getAbsolutePath()), 15000);
        RootShell.exec("cp -a " + RootShell.q(src.getAbsolutePath()) + " " + RootShell.q(dst.getAbsolutePath()), 60000);
        return dst.exists();
    }
}
