package com.instinct.files;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getSharedPreferences("malafati", Context.MODE_PRIVATE);
    }

    public int accent() { return sp.getInt("accent", 0); }
    public void setAccent(int v) { sp.edit().putInt("accent", v).apply(); }

    // 0 = follow system, 1 = light, 2 = dark
    public int themeMode() { return sp.getInt("theme", 0); }
    public void setThemeMode(int v) { sp.edit().putInt("theme", v).apply(); }

    public boolean showHidden() { return sp.getBoolean("hidden", false); }
    public void setShowHidden(boolean v) { sp.edit().putBoolean("hidden", v).apply(); }

    public boolean thumbs() { return sp.getBoolean("thumbs", true); }
    public void setThumbs(boolean v) { sp.edit().putBoolean("thumbs", v).apply(); }

    public boolean useRoot() { return sp.getBoolean("root", true); }
    public void setUseRoot(boolean v) { sp.edit().putBoolean("root", v).apply(); }

    // 0 name up, 1 name down, 2 size big first, 3 newest first, 4 type
    public int sortMode() { return sp.getInt("sort", 0); }
    public void setSortMode(int v) { sp.edit().putInt("sort", v).apply(); }

    // 0 list, 1 grid
    public int viewMode() { return sp.getInt("view", 0); }
    public void setViewMode(int v) { sp.edit().putInt("view", v).apply(); }

    public int autoClean() { return sp.getInt("autoclean", 30); }
    public void setAutoClean(int v) { sp.edit().putInt("autoclean", v).apply(); }

    public String lastPath() { return sp.getString("last", ""); }
    public void setLastPath(String v) { sp.edit().putString("last", v).apply(); }

    public java.util.Set<String> stars() {
        return new java.util.HashSet<String>(sp.getStringSet("stars", new java.util.HashSet<String>()));
    }

    public boolean isStar(String path) { return stars().contains(path); }

    public void toggleStar(String path) {
        java.util.Set<String> s = stars();
        if (s.contains(path)) s.remove(path); else s.add(path);
        sp.edit().putStringSet("stars", s).apply();
    }

    public void setStars(java.util.Collection<String> s) {
        sp.edit().putStringSet("stars", new java.util.HashSet<String>(s)).apply();
    }

    public String lastBackup() { return sp.getString("lastbackup", ""); }
    public void setLastBackup(String v) { sp.edit().putString("lastbackup", v).apply(); }
}
