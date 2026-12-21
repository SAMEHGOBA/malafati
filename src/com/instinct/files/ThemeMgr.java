package com.instinct.files;

import android.content.Context;
import android.content.res.Configuration;

public class ThemeMgr {
    public static final int[] ACCENTS = {
            0xFF00897B, 0xFF1E88E5, 0xFF8E24AA, 0xFF43A047,
            0xFFEF6C00, 0xFFD81B60, 0xFF546E7A
    };
    public static final String[] ACCENT_NAMES = {
            "تركوازي", "أزرق", "بنفسجي", "أخضر", "برتقالي", "وردي", "رمادي"
    };

    public static boolean dark(Context c) {
        int m = new Prefs(c).themeMode();
        if (m == 1) return false;
        if (m == 2) return true;
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int accent(Context c) {
        int i = new Prefs(c).accent();
        if (i < 0 || i >= ACCENTS.length) i = 0;
        return ACCENTS[i];
    }

    public static int bg(Context c) { return dark(c) ? 0xFF121316 : 0xFFF7F8FA; }
    public static int surface(Context c) { return dark(c) ? 0xFF1D1F24 : 0xFFFFFFFF; }
    public static int text(Context c) { return dark(c) ? 0xFFECEDEF : 0xFF1A1B1E; }
    public static int hint(Context c) { return dark(c) ? 0xFF9AA0A6 : 0xFF6B7075; }
    public static int divider(Context c) { return dark(c) ? 0xFF2A2D33 : 0xFFE3E6EA; }
    public static int pressed(Context c) { return dark(c) ? 0xFF2A2E36 : 0xFFEFF1F4; }
    public static int accentSoft(Context c) {
        int a = accent(c);
        return (a & 0x00FFFFFF) | (dark(c) ? 0x33000000 : 0x22000000);
    }

    /** Blends two ARGB colours, t = 0 gives a, t = 1 gives b. */
    public static int blend(int a, int b, float t) {
        float it = 1f - t;
        int aa = (int) (((a >> 24) & 0xFF) * it + ((b >> 24) & 0xFF) * t);
        int rr = (int) (((a >> 16) & 0xFF) * it + ((b >> 16) & 0xFF) * t);
        int gg = (int) (((a >> 8) & 0xFF) * it + ((b >> 8) & 0xFF) * t);
        int bb = (int) ((a & 0xFF) * it + (b & 0xFF) * t);
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    /** M3 role: a low-emphasis container tinted by the accent. */
    public static int primaryContainer(Context c) {
        return blend(surface(c), accent(c), dark(c) ? 0.30f : 0.16f);
    }

    /** M3 role: the surface used for cards and bars above the background. */
    public static int surfaceContainer(Context c) {
        return dark(c) ? 0xFF20242A : 0xFFEDEFF3;
    }

    public static int outline(Context c) {
        return dark(c) ? 0xFF3D434C : 0xFFC6CBD3;
    }
}
