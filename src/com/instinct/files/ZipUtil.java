package com.instinct.files;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class ZipUtil {

    public interface Progress {
        void tick(String msg);
        boolean cancelled();
    }

    public static void create(List<File> items, File dest, Progress p) throws IOException {
        ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(dest)));
        byte[] buf = new byte[64 * 1024];
        try {
            for (File f : items) {
                if (p != null && p.cancelled()) throw new IOException("cancelled");
                addTo(out, f, f.getName(), buf, p);
            }
        } finally {
            out.close();
        }
    }

    private static void addTo(ZipOutputStream out, File f, String name, byte[] buf, Progress p) throws IOException {
        if (Perms.isLink(f)) {
            String t = Perms.linkTarget(f);
            ZipEntry e = new ZipEntry(name);
            out.putNextEntry(e);
            if (t != null) out.write(t.getBytes("UTF-8"));
            out.closeEntry();
            return;
        }
        if (f.isDirectory()) {
            out.putNextEntry(new ZipEntry(name + "/"));
            out.closeEntry();
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) {
                if (p != null && p.cancelled()) throw new IOException("cancelled");
                addTo(out, k, name + "/" + k.getName(), buf, p);
            }
            return;
        }
        if (p != null) p.tick(f.getName());
        out.putNextEntry(new ZipEntry(name));
        FileInputStream in = new FileInputStream(f);
        try {
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (p != null && p.cancelled()) throw new IOException("cancelled");
            }
        } finally {
            in.close();
        }
        out.closeEntry();
    }

    /** Extracts into destDir, refusing entries that would land outside it. */
    public static void extract(File zip, File destDir, Progress p) throws IOException {
        String root = destDir.getCanonicalPath();
        if (!destDir.exists() && !destDir.mkdirs()) throw new IOException("مش قادر أعمل المجلد");
        long free = destDir.getUsableSpace();
        long wanted = 0;
        ZipFile zf = new ZipFile(zip);
        try {
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.isDirectory()) wanted += Math.max(0, e.getSize());
            }
        } finally {
            zf.close();
        }
        if (wanted > 0 && free > 0 && wanted > free) {
            throw new IOException("المساحة مش كفاية: محتاج " + FileItem.human(wanted) + " وفاضي " + FileItem.human(free));
        }

        byte[] buf = new byte[64 * 1024];
        ZipInputStream in = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)));
        try {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (p != null && p.cancelled()) throw new IOException("cancelled");
                File out = new File(destDir, e.getName());
                String canon = out.getCanonicalPath();
                if (!canon.equals(root) && !canon.startsWith(root + File.separator)) {
                    throw new IOException("ملف مضغوط فيه مسار غريب: " + e.getName());
                }
                if (e.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                if (p != null) p.tick(e.getName());
                FileOutputStream fos = new FileOutputStream(out);
                try {
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                    fos.flush();
                } finally {
                    fos.close();
                }
            }
        } finally {
            in.close();
        }
    }

    public static List<String> listEntries(File zip, int max) {
        List<String> out = new ArrayList<String>();
        try {
            ZipFile zf = new ZipFile(zip);
            try {
                java.util.Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements() && out.size() < max) out.add(en.nextElement().getName());
            } finally {
                zf.close();
            }
        } catch (IOException ignored) { }
        return out;
    }
}
