package com.instinct.files;

import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStat;

import java.io.File;

/** Turns a unix mode into an ls-style permission string and reads symlink targets. */
public class Perms {

    public static StructStat lstat(File f) {
        try {
            return Os.lstat(f.getAbsolutePath());
        } catch (ErrnoException e) {
            return null;
        }
    }

    public static String typeChar(int mode) {
        int t = mode & 0xF000;
        switch (t) {
            case 0x8000: return "-";
            case 0x4000: return "d";
            case 0xA000: return "l";
            case 0x2000: return "c";
            case 0x6000: return "b";
            case 0x1000: return "p";
            case 0xC000: return "s";
            default: return "?";
        }
    }

    public static String octal(int mode) {
        return Integer.toOctalString(mode & 07777);
    }

    public static String modeString(int mode) {
        StringBuilder b = new StringBuilder();
        b.append(typeChar(mode));
        int[] bits = {(mode >> 6) & 7, (mode >> 3) & 7, mode & 7};
        for (int i = 0; i < 3; i++) {
            b.append((bits[i] & 4) != 0 ? 'r' : '-');
            b.append((bits[i] & 2) != 0 ? 'w' : '-');
            b.append((bits[i] & 1) != 0 ? 'x' : '-');
        }
        return b.toString();
    }

    public static String linkTarget(File f) {
        try {
            return Os.readlink(f.getAbsolutePath());
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean isLink(File f) {
        StructStat st = lstat(f);
        return st != null && (st.st_mode & 0xF000) == 0xA000;
    }

    public static boolean isDirNoFollow(File f) {
        StructStat st = lstat(f);
        if (st == null) return false;
        return (st.st_mode & 0xF000) == 0x4000;
    }
}
