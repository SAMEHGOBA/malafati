package com.instinct.files;

import android.system.StructStat;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class FileItem {
    public File file;
    public String name;
    public boolean isDir;
    public boolean isLink;
    public long size;
    public long mtime;
    public String perms = "";
    public String target;
    public boolean hidden;

    public static FileItem load(File f) {
        FileItem it = new FileItem();
        it.file = f;
        it.name = f.getName();
        it.hidden = it.name.startsWith(".");
        StructStat st = Perms.lstat(f);
        if (st != null) {
            it.isLink = (st.st_mode & 0xF000) == 0xA000;
            it.isDir = (st.st_mode & 0xF000) == 0x4000;
            it.size = st.st_size;
            it.mtime = st.st_mtime * 1000L;
            it.perms = Perms.modeString(st.st_mode);
        } else {
            it.isDir = f.isDirectory();
            it.size = f.length();
            it.mtime = f.lastModified();
        }
        if (it.isLink) {
            it.target = Perms.linkTarget(f);
            if (it.target != null) {
                File t = new File(it.target);
                if (!t.isAbsolute()) t = new File(f.getParentFile(), it.target);
                it.isDir = t.isDirectory();
            }
        }
        return it;
    }

    public String sizeText() {
        if (isDir) return "مجلد";
        return human(size);
    }

    public String dateText() {
        if (mtime <= 0) return "";
        return new SimpleDateFormat("d MMM yyyy  HH:mm", new Locale("ar")).format(new Date(mtime));
    }

    public static String human(long n) {
        if (n < 1024) return n + " بايت";
        double k = n / 1024.0;
        if (k < 1024) return String.format(Locale.US, "%.0f ك.ب", k);
        double m = k / 1024.0;
        if (m < 1024) return String.format(Locale.US, "%.1f م.ب", m);
        double g = m / 1024.0;
        return String.format(Locale.US, "%.2f ج.ب", g);
    }
}
