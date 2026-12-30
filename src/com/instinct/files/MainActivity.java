package com.instinct.files;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    static final int PAGE_FILES = 0, PAGE_TRASH = 1, PAGE_SETTINGS = 2, PAGE_ABOUT = 3, PAGE_FAV = 4;
    static final int REQ_EXPORT = 41, REQ_IMPORT = 42;

    Prefs prefs;
    FrameLayout root;
    LinearLayout shell;
    LinearLayout drawer;
    View scrim;

    TextView title, sub, pasteChip, fab;
    FrameLayout listArea;
    ListView listView;
    GridView gridView;
    LinearLayout selectionBar;
    LinearLayout contentBox;

    File current;
    final ArrayList<FileItem> items = new ArrayList<FileItem>();
    final LinkedHashSet<File> selected = new LinkedHashSet<File>();
    final ArrayList<File> clip = new ArrayList<File>();
    boolean clipCut = false;
    int page = PAGE_FILES;
    String filter = "";
    boolean drawerOpen = false;

    final StringBuilder TRACE = new StringBuilder();
    void step(String s) { TRACE.append(s).append('\n'); }
    String lastLabel = "";
    boolean styled = false;

    void addSafe(ViewGroup parent, View child, String label) {
        addSafe(parent, child, label, null);
    }

    void addSafe(ViewGroup parent, View child, String label, ViewGroup.LayoutParams p) {
        if (parent == null) { step("parent null at " + label); return; }
        if (child == null) { step("NULL CHILD at " + label); return; }
        lastLabel = label;
        try {
            if (p == null) parent.addView(child); else parent.addView(child, p);
        } catch (Throwable t) {
            step("add failed at " + label + ": " + t);
        }
    }

    Adapter listAdapter, gridAdapter;
    List<Trash.Item> trashItems = new ArrayList<Trash.Item>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Step 1: a plain browser built only from framework basics. This is what the
        // user sees if anything below fails, so the app always opens.
        try {
            step("start");
            prefs = new Prefs(this);
            basicUi(null);
            step("basic ui");
        } catch (Throwable t) {
            step("basic ui failed: " + t);
        }
        // Step 2: the styled UI. If it throws, the plain browser above stays on screen
        // and the reason is shown on it.
        try {
            Window w = getWindow();
            w.setStatusBarColor(ThemeMgr.surface(this));
            w.setNavigationBarColor(ThemeMgr.surface(this));
            if (Build.VERSION.SDK_INT >= 23 && !ThemeMgr.dark(this)) {
                w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
            step("window");
            buildUi();
            setContentView(root);
            styled = true;
            step("ui");
            String last = prefs.lastPath();
            File f = last.isEmpty() ? null : new File(last);
            current = (f != null && f.isDirectory()) ? f : home();
            step("path " + current.getAbsolutePath());
            if (hasAccess()) { attachList(); load(); } else showAccessGate();
            step("ready");
            reportLastCrash();
            checkForUpdate();
        } catch (Throwable t) {
            styled = false;
            fatal(t);
        }
    }

    void fatal(Throwable t) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("\u062d\u0635\u0644 \u062e\u0637\u0623 \u0641\u064a \u0627\u0644\u0634\u0643\u0644 \u0627\u0644\u062c\u062f\u064a\u062f\u060c \u0641\u062a\u062d\u062a \u0648\u0636\u0639 \u0628\u0633\u064a\u0637 \u0634\u063a\u0627\u0644.\n\n");
            sb.append(t.toString()).append("\n");
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < st.length && i < 25; i++) sb.append("  at ").append(st[i]).append('\n');
            Throwable c = t.getCause();
            if (c != null) sb.append("\ncaused by ").append(c.toString()).append('\n');
            sb.append("\nlast view: ").append(lastLabel);
            sb.append("\nsteps:\n").append(TRACE);
            try { App.save(this, t); } catch (Throwable ignored) { }
            final String copyText = sb.toString();
            try {
                android.content.ClipboardManager cm =
                        (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", copyText));
            } catch (Throwable ignored) { }
            basicUi(copyText);
        } catch (Throwable ignored) { }
    }

    /** Minimal file browser that keeps working when the styled UI fails. */
    void basicUi(String report) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(0xFFFFFFFF);

        final TextView head = new TextView(this);
        head.setText(report == null ? "" : report);
        head.setTextSize(8);
        head.setTextColor(0xFFB00020);
        head.setBackgroundColor(0xFFFDECEA);
        head.setPadding(dp(10), dp(10), dp(10), dp(10));
        ScrollView hsc = new ScrollView(this);
        addSafe(hsc, head, "hsc");
        addSafe(col, hsc, "col", new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));

        final TextView pathView = new TextView(this);
        pathView.setTextSize(11);
        pathView.setTextColor(0xFF333333);
        pathView.setPadding(dp(10), dp(8), dp(10), dp(8));
        addSafe(col, pathView, "col");

        final ListView lv = new ListView(this);
        final ArrayList<String> names = new ArrayList<String>();
        final ArrayList<File> targets = new ArrayList<File>();
        final ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, names);
        lv.setAdapter(ad);
        addSafe(col, lv, "col", new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final File[] dir = new File[] { home() };
        final Runnable fill = new Runnable() {
            @Override public void run() {
                names.clear();
                targets.clear();
                pathView.setText(dir[0].getAbsolutePath());
                if (dir[0].getParentFile() != null) {
                    names.add("..");
                    targets.add(dir[0].getParentFile());
                }
                File[] kids = dir[0].listFiles();
                if (kids != null) {
                    java.util.Arrays.sort(kids, new java.util.Comparator<File>() {
                        @Override public int compare(File a, File b) {
                            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                            return a.getName().compareToIgnoreCase(b.getName());
                        }
                    });
                    for (File k : kids) {
                        names.add((k.isDirectory() ? "[ ] " : "      ") + k.getName());
                        targets.add(k);
                    }
                }
                ad.notifyDataSetChanged();
            }
        };
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                try {
                    File f = targets.get(pos);
                    if (f.isDirectory()) { dir[0] = f; fill.run(); }
                    else Opener.open(MainActivity.this, f);
                } catch (Throwable ignored) { }
            }
        });
        fill.run();
        setContentView(col);
    }

    void checkForUpdate() {
        try {
            Updater.check(this, new Updater.Cb() {
                @Override public void onUpdate(final int v, final String url, String tag) {
                    try {
                        if (isFinishing()) return;
                        dlg().setTitle("تحديث " + v)
                                .setMessage("فيه نسخة أحدث من ملفاتي. تحب تنزّلها؟")
                                .setPositiveButton("تحديث", new android.content.DialogInterface.OnClickListener() {
                                    @Override public void onClick(android.content.DialogInterface d, int w) {
                                        Updater.install(MainActivity.this, url, "malafati-" + v);
                                    }
                                })
                                .setNegativeButton("لاحقًا", null)
                                .show();
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    void reportLastCrash() {
        try {
            android.content.SharedPreferences sp = getSharedPreferences(App.PREFS, MODE_PRIVATE);
            String last = sp.getString("lastCrash", "");
            if (last == null || last.isEmpty()) return;
            int ver = sp.getInt("lastCrashVer", -1);
            int now = App.versionCode(this);
            sp.edit().remove("lastCrash").remove("lastCrashVer").commit();
            // A crash saved by an older build is history, not a problem with this one.
            if (ver != now) return;
            final String text = last;
            new AlertDialog.Builder(this)
                    .setTitle("التطبيق وقف المرة اللي فاتت")
                    .setMessage(text.length() > 1200 ? text.substring(0, 1200) : text)
                    .setPositiveButton("انسخ التفاصيل", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            try {
                                android.content.ClipboardManager cm =
                                        (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("crash", text));
                                toast("اتنسخت، ابعتها لنا");
                            } catch (Throwable ignored) { }
                        }
                    })
                    .setNegativeButton("تمام", null)
                    .show();
        } catch (Throwable ignored) { }
    }

    // ---------- basics ----------

    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    File home() { return Environment.getExternalStorageDirectory(); }

    int cText() { return ThemeMgr.text(this); }
    int cHint() { return ThemeMgr.hint(this); }
    int cSurf() { return ThemeMgr.surface(this); }
    int cBg() { return ThemeMgr.bg(this); }
    int cAcc() { return ThemeMgr.accent(this); }
    int cDiv() { return ThemeMgr.divider(this); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    TextView tv(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    GradientDrawable round(int fill, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        return g;
    }

    GradientDrawable roundStroke(int fill, int stroke, int radius) {
        GradientDrawable g = round(fill, radius);
        g.setStroke(dp(1), stroke);
        return g;
    }

    AlertDialog.Builder dlg() {
        int style = ThemeMgr.dark(this) ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
        return new AlertDialog.Builder(new android.view.ContextThemeWrapper(this, style));
    }

    TextView chip(String label, boolean on, View.OnClickListener l) {
        TextView t = tv(label, 13, on ? 0xFFFFFFFF : cText());
        t.setPadding(dp(16), dp(9), dp(16), dp(9));
        t.setBackground(on ? round(cAcc(), 20) : roundStroke(0x00000000, ThemeMgr.outline(this), 20));
        t.setOnClickListener(l);
        return t;
    }

    TextView button(String label, View.OnClickListener l) {
        TextView t = tv(label, 14, 0xFFFFFFFF);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(dp(20), dp(11), dp(20), dp(11));
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(cAcc(), 24));
        t.setOnClickListener(l);
        return t;
    }

    TextView tonalButton(String label, View.OnClickListener l) {
        TextView t = tv(label, 14, cText());
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(dp(20), dp(11), dp(20), dp(11));
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(ThemeMgr.primaryContainer(this), 24));
        t.setOnClickListener(l);
        return t;
    }

    LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }

    // ---------- ui ----------

    void buildUi() {
        // Diagnostic hook: lets a test (or a manual check) force this path to fail
        // and confirm the plain browser takes over instead of the app closing.
        if (getIntent() != null && getIntent().getBooleanExtra("malafati_test_fail_ui", false)) {
            throw new IllegalStateException("forced ui failure (diagnostic)");
        }
        root = new FrameLayout(this);
        root.setBackgroundColor(cBg());

        shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(cBg());
        addSafe(root, shell, "root", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // top bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(ThemeMgr.surfaceContainer(this));
        bar.setPadding(dp(6), dp(10), dp(6), dp(10));
        bar.setElevation(dp(2));

        TextView menu = tv("\u2630", 22, cText());
        menu.setPadding(dp(10), dp(4), dp(10), dp(4));
        menu.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDrawer(!drawerOpen); }
        });
        addSafe(bar, menu, "bar");

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        title = tv("Malafati", 19, cText());
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setSingleLine(true);
        sub = tv("", 11, cHint());
        sub.setSingleLine(true);
        addSafe(titles, title, "titles");
        addSafe(titles, sub, "titles");
        addSafe(bar, titles, "bar", lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView search = tv("\uD83D\uDD0D", 18, cText());
        search.setPadding(dp(10), dp(4), dp(10), dp(4));
        search.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askSearch(); }
        });
        addSafe(bar, search, "bar");

        TextView opts = tv("\u25A6", 20, cText());
        opts.setPadding(dp(10), dp(4), dp(10), dp(4));
        opts.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showViewOptions(); }
        });
        addSafe(bar, opts, "bar");

        TextView more = tv("\u22EE", 20, cText());
        more.setPadding(dp(10), dp(4), dp(10), dp(4));
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showOverflow(); }
        });
        addSafe(bar, more, "bar");

        addSafe(shell, bar, "shell", lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pasteChip = tv("", 13, 0xFFFFFFFF);
        pasteChip.setBackground(round(cAcc(), 10));
        pasteChip.setPadding(dp(12), dp(8), dp(12), dp(8));
        pasteChip.setVisibility(View.GONE);
        LinearLayout pasteRow = new LinearLayout(this);
        pasteRow.setPadding(dp(10), dp(6), dp(10), dp(6));
        addSafe(pasteRow, pasteChip, "pasteRow");
        pasteRow.setBackgroundColor(cBg());
        addSafe(shell, pasteRow, "shell", lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        listArea = new FrameLayout(this);
        listView = new ListView(this);
        listView.setClipToPadding(false);
        listView.setPadding(0, 0, 0, dp(96));
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setBackgroundColor(cBg());
        gridView = new GridView(this);
        gridView.setNumColumns(3);
        gridView.setBackgroundColor(cBg());
        gridView.setClipToPadding(false);
        gridView.setPadding(dp(6), dp(6), dp(6), dp(96));
        addSafe(listArea, listView, "listArea", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addSafe(listArea, gridView, "listArea", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addSafe(shell, listArea, "shell", lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        selectionBar = new LinearLayout(this);
        selectionBar.setOrientation(LinearLayout.HORIZONTAL);
        selectionBar.setBackgroundColor(cSurf());
        selectionBar.setPadding(dp(4), dp(4), dp(4), dp(4));
        selectionBar.setVisibility(View.GONE);
        addSafe(shell, selectionBar, "shell", lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        listAdapter = new Adapter(false);
        gridAdapter = new Adapter(true);
        listView.setAdapter(listAdapter);
        gridView.setAdapter(gridAdapter);

        AdapterView.OnItemClickListener click = new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) { onEntry(pos); }
        };
        AdapterView.OnItemLongClickListener hold = new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                toggleSelect(items.get(pos).file);
                return true;
            }
        };
        listView.setOnItemClickListener(click);
        gridView.setOnItemClickListener(click);
        listView.setOnItemLongClickListener(hold);
        gridView.setOnItemLongClickListener(hold);

        buildDrawer();
        scrim = new View(this);
        addSafe(root, scrim, "root", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scrim.setBackgroundColor(0x88000000);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDrawer(false); }
        });
        addSafe(root, drawer, "root", new FrameLayout.LayoutParams(dp(290), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        drawer.setVisibility(View.GONE);
        drawer.setTranslationX(dp(290));

        fab = tv("\uFF0B  مجلد جديد", 14, 0xFFFFFFFF);
        fab.setTypeface(null, android.graphics.Typeface.BOLD);
        fab.setPadding(dp(20), dp(14), dp(20), dp(14));
        fab.setBackground(round(cAcc(), 20));
        fab.setElevation(dp(6));
        fab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doNewFolder(); }
        });
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        fp.setMargins(0, 0, dp(18), dp(24));
        addSafe(root, fab, "root", fp);

        setContentView(root);
    }

    void buildDrawer() {
        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dg = new GradientDrawable();
        dg.setColor(ThemeMgr.surfaceContainer(this));
        dg.setCornerRadii(new float[]{dp(24), dp(24), 0, 0, 0, 0, dp(24), dp(24)});
        drawer.setBackground(dg);
        drawer.setElevation(dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(16), dp(22), dp(16), dp(14));
        head.setBackgroundColor(cAcc());
        addSafe(head, tv("Malafati", 20, 0xFFFFFFFF), "head");
        TextView space = tv("", 12, 0xE6FFFFFF);
        space.setText("التخزين: " + FileItem.human(home().getUsableSpace()) + " فاضي من " + FileItem.human(home().getTotalSpace()));
        addSafe(head, space, "head");
        addSafe(drawer, head, "drawer", lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView sc = new ScrollView(this);
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setPadding(0, dp(8), 0, dp(16));
        addSafe(sc, nav, "sc");
        addSafe(drawer, sc, "drawer", lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        navRow(nav, "\uD83D\uDCC1", "كل الملفات", home());
        navRow(nav, "\u2B07\uFE0F", "التنزيلات", new File(home(), "Download"));
        navRow(nav, "\uD83D\uDDBC\uFE0F", "الصور", new File(home(), "Pictures"));
        navRow(nav, "\uD83D\uDCF7", "الكاميرا", new File(home(), "DCIM"));
        navRow(nav, "\uD83D\uDCC4", "المستندات", new File(home(), "Documents"));
        navRow(nav, "\uD83C\uDFB5", "الموسيقى", new File(home(), "Music"));
        navRow(nav, "\uD83C\uDFAC", "الأفلام", new File(home(), "Movies"));
        navRow(nav, "\uD83D\uDCBE", "التطبيقات المثبتة", new File("/data/app"));

        navDivider(nav);
        navPage(nav, "\u2B50", "المفضلة", PAGE_FAV);
        navPage(nav, "\uD83D\uDDD1\uFE0F", "سلة المحذوفات", PAGE_TRASH);
        navPage(nav, "\u2699\uFE0F", "الإعدادات", PAGE_SETTINGS);
        navPage(nav, "\u2139\uFE0F", "حول التطبيق", PAGE_ABOUT);
    }

    void navDivider(LinearLayout parent) {
        View v = new View(this);
        v.setBackgroundColor(cDiv());
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        p.topMargin = dp(8);
        p.bottomMargin = dp(8);
        addSafe(parent, v, "parent", p);
    }

    void navRow(LinearLayout parent, String icon, String label, final File dir) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        addSafe(row, tv(icon, 17, cText()), "row");
        TextView t = tv(label, 15, cText());
        t.setPadding(dp(14), 0, 0, 0);
        addSafe(row, t, "row", lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggleDrawer(false);
                page = PAGE_FILES;
                openDir(dir);
            }
        });
        addSafe(parent, row, "parent");
    }

    void navPage(LinearLayout parent, String icon, String label, final int which) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        addSafe(row, tv(icon, 17, cText()), "row");
        TextView t = tv(label, 15, cText());
        t.setPadding(dp(14), 0, 0, 0);
        addSafe(row, t, "row", lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggleDrawer(false);
                showPage(which);
            }
        });
        addSafe(parent, row, "parent");
    }

    void toggleDrawer(boolean open) {
        drawerOpen = open;
        scrim.setVisibility(open ? View.VISIBLE : View.GONE);
        if (open) {
            drawer.setVisibility(View.VISIBLE);
            drawer.setTranslationX(dp(290));
            drawer.animate().translationX(0).setDuration(180).start();
        } else {
            drawer.animate().translationX(dp(290)).setDuration(160).withEndAction(new Runnable() {
                @Override public void run() { if (!drawerOpen) drawer.setVisibility(View.GONE); }
            }).start();
        }
        if (fab != null) fab.setVisibility((!open && page == PAGE_FILES) ? View.VISIBLE : View.GONE);
    }

    // ---------- list ----------

    void attachList() {
        listArea.removeAllViews();
        addSafe(listArea, listView, "listArea", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addSafe(listArea, gridView, "listArea", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        boolean grid = prefs.viewMode() == 1;
        listView.setVisibility(grid ? View.GONE : View.VISIBLE);
        gridView.setVisibility(grid ? View.VISIBLE : View.GONE);
    }

    void openDir(File d) {
        if (d == null || !d.isDirectory()) { toast("المجلد مش موجود"); return; }
        current = d;
        prefs.setLastPath(d.getAbsolutePath());
        filter = "";
        page = PAGE_FILES;
        attachList();
        load();
    }

    void load() {
        if (current == null) current = home();
        items.clear();
        File[] kids = current.listFiles();
        if (kids == null) {
            toast("مش قادر أقرأ المجلد ده. لو محتاجه جرّب تشغّل صلاحيات Root من الإعدادات");
        } else {
            for (File f : kids) {
                String n = f.getName();
                if (!prefs.showHidden() && n.startsWith(".")) continue;
                if (!filter.isEmpty() && !n.toLowerCase(Locale.US).contains(filter)) continue;
                items.add(FileItem.load(f));
            }
        }
        sortItems();
        listAdapter.notifyDataSetChanged();
        gridAdapter.notifyDataSetChanged();
        String name = current.getAbsolutePath().equals(home().getAbsolutePath()) ? "التخزين" : current.getName();
        if (!filter.isEmpty()) name = name + "  (بحث: " + filter + ")";
        title.setText(name);
        sub.setText(items.size() + " عنصر  •  فاضي " + FileItem.human(current.getUsableSpace()));
        selected.clear();
        updateSelectionBar();
    }

    void sortItems() {
        final int mode = prefs.sortMode();
        Collections.sort(items, new Comparator<FileItem>() {
            @Override public int compare(FileItem a, FileItem b) {
                if (a.isDir != b.isDir) return a.isDir ? -1 : 1;
                switch (mode) {
                    case 1: return b.name.compareToIgnoreCase(a.name);
                    case 2: return Long.compare(b.size, a.size);
                    case 3: return Long.compare(b.mtime, a.mtime);
                    case 4: {
                        int c = typeKey(a).compareTo(typeKey(b));
                        return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
                    }
                    default: return a.name.compareToIgnoreCase(b.name);
                }
            }
        });
    }

    String typeKey(FileItem it) {
        String n = it.name.toLowerCase(Locale.US);
        int dot = n.lastIndexOf('.');
        return it.isDir ? "" : (dot > 0 ? n.substring(dot + 1) : "zzz");
    }

    String iconFor(FileItem it) {
        if (it.isLink) return "\uD83D\uDD17";
        if (it.isDir) return "\uD83D\uDCC1";
        String n = it.name.toLowerCase(Locale.US);
        if (Thumbs.isImage(n)) return "\uD83D\uDDBC\uFE0F";
        if (n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".avi") || n.endsWith(".mov")) return "\uD83C\uDFAC";
        if (n.endsWith(".mp3") || n.endsWith(".m4a") || n.endsWith(".wav") || n.endsWith(".ogg")) return "\uD83C\uDFB5";
        if (n.endsWith(".zip") || n.endsWith(".rar") || n.endsWith(".7z") || n.endsWith(".tar") || n.endsWith(".gz")) return "\uD83D\uDDDC\uFE0F";
        if (n.endsWith(".apk")) return "\uD83D\uDCE6";
        if (n.endsWith(".pdf")) return "\uD83D\uDCD5";
        return "\uD83D\uDCC4";
    }

    void onEntry(int pos) {
        if (pos < 0 || pos >= items.size()) return;
        FileItem it = items.get(pos);
        if (!selected.isEmpty()) { toggleSelect(it.file); return; }
        if (it.isDir) { openDir(it.file); return; }
        if (isZip(it.file)) { askExtract(it.file); return; }
        Opener.open(this, it.file);
    }

    boolean isZip(File f) {
        String n = f.getName().toLowerCase(Locale.US);
        return n.endsWith(".zip");
    }

    void toggleSelect(File f) {
        if (selected.contains(f)) selected.remove(f); else selected.add(f);
        listAdapter.notifyDataSetChanged();
        gridAdapter.notifyDataSetChanged();
        updateSelectionBar();
    }

    void updateSelectionBar() {
        selectionBar.removeAllViews();
        if (selected.isEmpty() || page != PAGE_FILES) { selectionBar.setVisibility(View.GONE); return; }
        selectionBar.setVisibility(View.VISIBLE);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView count = tv("محدد " + selected.size(), 13, cHint());
        count.setPadding(dp(10), 0, dp(6), 0);
        addSafe(row, count, "row");
        addSafe(row, miniButton("\u2702\uFE0F", "قص", new View.OnClickListener() { @Override public void onClick(View v) { doCopy(true); } }), "row");
        addSafe(row, miniButton("\u2398", "نسخ", new View.OnClickListener() { @Override public void onClick(View v) { doCopy(false); } }), "row");
        addSafe(row, miniButton("\uD83D\uDDD1\uFE0F", "حذف", new View.OnClickListener() { @Override public void onClick(View v) { doDelete(); } }), "row");
        addSafe(row, miniButton("\u270F\uFE0F", "اسم", new View.OnClickListener() { @Override public void onClick(View v) { doRename(); } }), "row");
        addSafe(row, miniButton("\uD83D\uDCC1", "مجلد", new View.OnClickListener() { @Override public void onClick(View v) { doNewFolderWithSelection(); } }), "row");
        addSafe(row, miniButton("\uD83D\uDDDC\uFE0F", "ZIP", new View.OnClickListener() { @Override public void onClick(View v) { doZip(); } }), "row");
        addSafe(row, miniButton("\u2B50", "نجمة", new View.OnClickListener() { @Override public void onClick(View v) { toggleStars(); } }), "row");
        addSafe(row, miniButton("\uD83D\uDCE4", "مشاركة", new View.OnClickListener() { @Override public void onClick(View v) { doShare(); } }), "row");
        addSafe(row, miniButton("\u2139\uFE0F", "معلومات", new View.OnClickListener() { @Override public void onClick(View v) { doInfo(); } }), "row");
        addSafe(row, miniButton("\u2715", "إلغاء", new View.OnClickListener() { @Override public void onClick(View v) { clearSelection(); } }), "row");
        addSafe(hs, row, "hs");
        addSafe(selectionBar, hs, "selectionBar", lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    void clearSelection() {
        selected.clear();
        listAdapter.notifyDataSetChanged();
        gridAdapter.notifyDataSetChanged();
        updateSelectionBar();
    }

    View miniButton(String icon, String label, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
        TextView i = tv(icon, 17, cText());
        i.setGravity(Gravity.CENTER);
        TextView t = tv(label, 10, cHint());
        t.setGravity(Gravity.CENTER);
        addSafe(b, i, "b");
        addSafe(b, t, "b");
        b.setOnClickListener(l);
        return b;
    }

    // ---------- adapter ----------

    class Adapter extends BaseAdapter {
        final boolean grid;
        Adapter(boolean g) { grid = g; }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View reuse, ViewGroup parent) {
            try {
                return build(pos);
            } catch (Throwable t) {
                TextView v = tv("خطأ في العرض: " + t, 11, 0xFFB00020);
                v.setPadding(dp(10), dp(10), dp(10), dp(10));
                return v;
            }
        }

        View build(int pos) {
            FileItem it = items.get(pos);
            if (grid) {
                LinearLayout cell = new LinearLayout(MainActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(6), dp(10), dp(6), dp(10));
                cell.setBackground(selected.contains(it.file)
                        ? roundStroke(ThemeMgr.accentSoft(MainActivity.this), cAcc(), 18)
                        : round(ThemeMgr.surfaceContainer(MainActivity.this), 18));

                FrameLayout box = new FrameLayout(MainActivity.this);
                TextView emoji = tv(iconFor(it), 30, cText());
                emoji.setGravity(Gravity.CENTER);
                addSafe(box, emoji, "box", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                if (prefs.thumbs() && !it.isDir && Thumbs.isImage(it.name)) {
                    final ImageView iv = new ImageView(MainActivity.this);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    iv.setTag(it.file.getAbsolutePath());
                    addSafe(box, iv, "box", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    Thumbs.load(it.file.getAbsolutePath(), dp(90), new Thumbs.Cb() {
                        @Override public void done(String path, android.graphics.Bitmap bmp) {
                            if (bmp == null) return;
                            if (path.equals(iv.getTag())) iv.setImageBitmap(bmp);
                        }
                    });
                }
                addSafe(cell, box, "cell", lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(84)));
                TextView nm = tv(it.name, 11, cText());
                nm.setMaxLines(2);
                nm.setGravity(Gravity.CENTER);
                nm.setPadding(0, dp(4), 0, 0);
                addSafe(cell, nm, "cell", lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return cell;
            }

            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(11), dp(12), dp(11));
            row.setBackground(round(selected.contains(it.file) ? ThemeMgr.accentSoft(MainActivity.this)
                    : ThemeMgr.surfaceContainer(MainActivity.this), 16));
            FrameLayout holder = new FrameLayout(MainActivity.this);
            holder.setPadding(dp(10), dp(3), dp(10), dp(3));
            addSafe(holder, row, "holder", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            FrameLayout iconBox = new FrameLayout(MainActivity.this);
            TextView emoji = tv(iconFor(it), 20, cText());
            emoji.setGravity(Gravity.CENTER);
            addSafe(iconBox, emoji, "iconBox", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (prefs.thumbs() && !it.isDir && Thumbs.isImage(it.name)) {
                final ImageView iv = new ImageView(MainActivity.this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setTag(it.file.getAbsolutePath());
                addSafe(iconBox, iv, "iconBox", new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                Thumbs.load(it.file.getAbsolutePath(), dp(40), new Thumbs.Cb() {
                    @Override public void done(String path, android.graphics.Bitmap bmp) {
                        if (bmp == null) return;
                        if (path.equals(iv.getTag())) iv.setImageBitmap(bmp);
                    }
                });
            }
            addSafe(row, iconBox, "row", lp(dp(40), dp(40)));

            LinearLayout col = new LinearLayout(MainActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(12), 0, 0, 0);
            TextView nm = tv(it.name, 15, cText());
            nm.setSingleLine(true);
            TextView meta = tv(it.sizeText() + "  •  " + it.dateText() + "  •  " + it.perms, 11, cHint());
            meta.setSingleLine(true);
            addSafe(col, nm, "col");
            addSafe(col, meta, "col");
            if (it.isLink && it.target != null) {
                TextView ln = tv("\u2192 " + it.target, 11, cAcc());
                ln.setSingleLine(true);
                addSafe(col, ln, "col");
            }
            addSafe(row, col, "row", lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (!selected.isEmpty()) {
                TextView mark = tv(selected.contains(it.file) ? "\u2611" : "\u2610", 20, selected.contains(it.file) ? cAcc() : cHint());
                mark.setPadding(dp(8), 0, 0, 0);
                addSafe(row, mark, "row");
            }
            return holder;
        }
    }

    // ---------- actions ----------

    interface Job { void run() throws Exception; }

    void runTask(String label, final Job job, final Runnable after) {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage(label);
        pd.setCancelable(false);
        try { pd.show(); } catch (Throwable ignored) { }
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                try { job.run(); } catch (Throwable t) {
                    err = (t.getMessage() == null || t.getMessage().isEmpty()) ? t.toString() : t.getMessage();
                }
                final String ferr = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        if (ferr != null) toast(ferr);
                        if (after != null) after.run();
                    }
                });
            }
        }).start();
    }

    void updatePasteChip() {
        if (clip.isEmpty()) { pasteChip.setVisibility(View.GONE); return; }
        pasteChip.setVisibility(View.VISIBLE);
        pasteChip.setText((clipCut ? "لصق (نقل) " : "لصق ") + clip.size() + " عنصر هنا");
        pasteChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doPaste(); }
        });
    }

    void doCopy(boolean cut) {
        clip.clear();
        clip.addAll(selected);
        clipCut = cut;
        updatePasteChip();
        clearSelection();
        toast(cut ? "اتحدد للنقل. افتح المجلد واضغط لصق" : "اتنسخ. افتح المجلد واضغط لصق");
    }

    void doPaste() {
        if (clip.isEmpty()) return;
        final File dest = current;
        final List<File> srcs = new ArrayList<File>(clip);
        final boolean cut = clipCut;
        runTask(cut ? "بنقل الملفات..." : "بننسخ الملفات...", new Job() {
            @Override public void run() throws Exception {
                int fail = 0;
                for (File s : srcs) {
                    if (dest.getAbsolutePath().startsWith(s.getAbsolutePath())) {
                        fail++;
                        continue;
                    }
                    File target = FsOps.unique(dest, s.getName());
                    boolean ok = cut ? FsOps.moveTo(s, target) : FsOps.copyRecursive(s, target, null);
                    if (!ok) ok = cut ? FsOps.rootMove(s, target) : FsOps.rootCopy(s, target);
                    if (!ok) fail++;
                }
                if (fail > 0) throw new Exception(fail + " عنصر مش اتنقل. لو المسار محمي جرّب تشغّل Root");
            }
        }, new Runnable() {
            @Override public void run() {
                if (cut) { clip.clear(); clipCut = false; updatePasteChip(); }
                load();
            }
        });
    }

    void doDelete() {
        final List<File> list = new ArrayList<File>(selected);
        if (list.isEmpty()) return;
        dlg()
                .setTitle("حذف " + list.size() + " عنصر؟")
                .setMessage("هيتنقلوا لسلة المحذوفات وتقدر ترجعهم.")
                .setPositiveButton("حذف", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { deleteNow(list); }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    void deleteNow(final List<File> list) {
        runTask("بنحذف...", new Job() {
            @Override public void run() throws Exception {
                int fail = 0;
                String why = null;
                for (File f : list) {
                    boolean ok = Trash.delete(f);
                    if (!ok && prefs.useRoot() && RootShell.available()) ok = Trash.addViaRoot(f);
                    if (!ok) { fail++; why = Trash.lastError; }
                }
                if (fail > 0) throw new Exception(fail + " عنصر مش اتحذف" + (why != null ? ": " + why : ""));
            }
        }, new Runnable() {
            @Override public void run() { clearSelection(); load(); }
        });
    }

    void doRename() {
        if (selected.size() != 1) { toast("اختار ملف واحد بس"); return; }
        final File f = selected.iterator().next();
        prompt("اسم جديد", f.getName(), new NameCb() {
            @Override public void onName(String name) {
                if (name.isEmpty() || name.equals(f.getName())) return;
                File dst = new File(f.getParentFile(), name);
                if (dst.exists()) { toast("الاسم مستخدم"); return; }
                boolean ok = f.renameTo(dst);
                if (!ok && prefs.useRoot()) ok = FsOps.rootMove(f, dst);
                if (!ok) { toast("مقدرتش أغيّر الاسم"); return; }
                clearSelection();
                load();
            }
        });
    }

    void doNewFolder() {
        prompt("اسم المجلد الجديد", "مجلد جديد", new NameCb() {
            @Override public void onName(String name) {
                if (name.isEmpty()) return;
                File dst = FsOps.unique(current, name);
                boolean ok = dst.mkdirs();
                if (!ok && prefs.useRoot()) ok = RootShell.ok("mkdir -p " + RootShell.q(dst.getAbsolutePath()));
                if (!ok) { toast("مقدرتش أعمل المجلد"); return; }
                load();
            }
        });
    }

    void doNewFolderWithSelection() {
        prompt("اسم المجلد الجديد", "مجلد جديد", new NameCb() {
            @Override public void onName(String name) {
                if (name.isEmpty()) return;
                final File dir = FsOps.unique(current, name);
                if (!dir.mkdirs() && !(prefs.useRoot() && RootShell.ok("mkdir -p " + RootShell.q(dir.getAbsolutePath())))) {
                    toast("مقدرتش أعمل المجلد");
                    return;
                }
                final List<File> list = new ArrayList<File>(selected);
                runTask("بننقل للمجلد...", new Job() {
                    @Override public void run() throws Exception {
                        int fail = 0;
                        for (File f : list) {
                            File t = FsOps.unique(dir, f.getName());
                            boolean ok = FsOps.moveTo(f, t);
                            if (!ok) ok = FsOps.rootMove(f, t);
                            if (!ok) fail++;
                        }
                        if (fail > 0) throw new Exception(fail + " عنصر مش اتنقل");
                    }
                }, new Runnable() {
                    @Override public void run() { clearSelection(); load(); }
                });
            }
        });
    }

    void doZip() {
        final List<File> list = new ArrayList<File>(selected);
        if (list.isEmpty()) return;
        String base = list.size() == 1 ? stripExt(list.get(0).getName()) : "أرشيف";
        final File dest = FsOps.unique(current, base + ".zip");
        runTask("بنضغط...", new Job() {
            @Override public void run() throws Exception {
                ZipUtil.create(list, dest, new ZipUtil.Progress() {
                    @Override public void tick(String msg) { }
                    @Override public boolean cancelled() { return false; }
                });
            }
        }, new Runnable() {
            @Override public void run() {
                clearSelection();
                load();
                toast("اتعمل " + dest.getName());
            }
        });
    }

    String stripExt(String n) {
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    void askExtract(final File zip) {
        List<String> preview = ZipUtil.listEntries(zip, 8);
        StringBuilder sb = new StringBuilder("المحتوى:\n");
        for (String s : preview) sb.append("• ").append(s).append('\n');
        dlg()
                .setTitle("استخراج " + zip.getName() + "؟")
                .setMessage(sb.toString().trim())
                .setPositiveButton("استخراج هنا", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { doExtract(zip); }
                })
                .setNeutralButton("فتح في تطبيق", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { Opener.open(MainActivity.this, zip); }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    void doExtract(final File zip) {
        final File dest = FsOps.unique(current, stripExt(zip.getName()));
        runTask("بنفك الضغط...", new Job() {
            @Override public void run() throws Exception {
                ZipUtil.extract(zip, dest, new ZipUtil.Progress() {
                    @Override public void tick(String msg) { }
                    @Override public boolean cancelled() { return false; }
                });
            }
        }, new Runnable() {
            @Override public void run() {
                if (dest.isDirectory()) openDir(dest); else load();
            }
        });
    }

    void doShare() {
        if (selected.size() != 1) { toast("اختار ملف واحد"); return; }
        Opener.share(this, selected.iterator().next());
    }

    void doInfo() {
        if (selected.size() != 1) { toast("اختار ملف واحد"); return; }
        File f = selected.iterator().next();
        FileItem it = FileItem.load(f);
        android.system.StructStat st = Perms.lstat(f);
        StringBuilder sb = new StringBuilder();
        sb.append("المسار: ").append(f.getAbsolutePath()).append("\n\n");
        sb.append("النوع: ").append(it.isDir ? "مجلد" : "ملف");
        if (it.isLink) sb.append(" (رابط رمزي)");
        sb.append("\n");
        sb.append("الحجم: ").append(it.isDir ? "-" : FileItem.human(it.size)).append("\n");
        sb.append("آخر تعديل: ").append(it.dateText()).append("\n");
        sb.append("الصلاحيات: ").append(it.perms).append("  (").append(Perms.octal(st != null ? st.st_mode : 0)).append(")\n");
        if (st != null) sb.append("المالك: uid ").append(st.st_uid).append(" / gid ").append(st.st_gid).append("\n");
        if (it.isLink && it.target != null) sb.append("بيشاور على: ").append(it.target).append("\n");
        dlg()
                .setTitle(it.name)
                .setMessage(sb.toString())
                .setPositiveButton("تمام", null)
                .show();
    }

    interface NameCb { void onName(String name); }

    void prompt(String title, String initial, final NameCb cb) {
        final EditText e = new EditText(this);
        e.setText(initial);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setTextColor(cText());
        e.setSelection(initial.length());
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        addSafe(wrap, e, "wrap");
        dlg()
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton("تم", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { cb.onName(e.getText().toString().trim()); }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    // ---------- pages ----------

    void showPage(int which) {
        page = which;
        clearSelection();
        listArea.removeAllViews();
        fab.setVisibility(which == PAGE_FILES ? View.VISIBLE : View.GONE);
        if (which == PAGE_FILES) {
            attachList();
            load();
        } else if (which == PAGE_FAV) {
            addSafe(listArea, buildFavPage(), "listArea");
        } else if (which == PAGE_TRASH) {
            addSafe(listArea, buildTrashPage(), "listArea");
        } else if (which == PAGE_SETTINGS) {
            addSafe(listArea, buildSettingsPage(), "listArea");
        } else {
            addSafe(listArea, buildAboutPage(), "listArea");
        }
    }

    View buildTrashPage() {
        trashItems = Trash.list();
        ScrollView sc = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), dp(14), dp(14), dp(30));

        addSafe(col, tv(trashItems.size() + " عنصر في السلة  •  " + FileItem.human(Trash.size()), 13, cHint()), "col");

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setPadding(0, dp(12), 0, dp(8));
        TextView empty = button("تفريغ السلة", new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg()
                        .setTitle("تفريغ السلة؟")
                        .setMessage("الملفات هتتمسح نهائي ومش هترجع.")
                        .setPositiveButton("امسح", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) {
                                Trash.empty();
                                showPage(PAGE_TRASH);
                            }
                        })
                        .setNegativeButton("إلغاء", null)
                        .show();
            }
        });
        addSafe(acts, empty, "acts");
        TextView clean = button("مسح الأقدم من " + prefs.autoClean() + " يوم", new View.OnClickListener() {
            @Override public void onClick(View v) {
                int n = Trash.purge(prefs.autoClean());
                toast("اتمسح " + n + " عنصر");
                showPage(PAGE_TRASH);
            }
        });
        LinearLayout.LayoutParams clp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(8);
        addSafe(acts, clean, "acts", clp);
        addSafe(col, acts, "col");

        if (trashItems.isEmpty()) {
            TextView none = tv("السلة فاضية", 14, cHint());
            none.setPadding(0, dp(30), 0, 0);
            none.setGravity(Gravity.CENTER);
            addSafe(col, none, "col");
        }

        for (final Trash.Item it : trashItems) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.setBackground(roundStroke(cSurf(), cDiv(), 12));
            LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.topMargin = dp(8);
            TextView nm = tv(it.name, 14, cText());
            TextView from = tv(it.original, 11, cHint());
            from.setSingleLine(true);
            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setPadding(0, dp(8), 0, 0);
            TextView back = button("استعادة", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (Trash.restore(it)) { toast("رجع مكانه"); showPage(PAGE_TRASH); }
                    else toast(Trash.lastError != null ? Trash.lastError : "مقدرتش أستعيده");
                }
            });
            addSafe(btns, back, "btns");
            TextView kill = button("حذف نهائي", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    FsOps.deleteRecursive(it.data);
                    File info = new File(Trash.dir(), it.box.getName() + ".info");
                    info.delete();
                    it.box.delete();
                    showPage(PAGE_TRASH);
                }
            });
            LinearLayout.LayoutParams klp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            klp.leftMargin = dp(8);
            addSafe(btns, kill, "btns", klp);
            addSafe(card, nm, "card");
            addSafe(card, from, "card");
            addSafe(card, btns, "card");
            addSafe(col, card, "col", cp);
        }
        title.setText("سلة المحذوفات");
        sub.setText(trashItems.size() + " عنصر");
        addSafe(sc, col, "sc");
        return sc;
    }

    View buildSettingsPage() {
        ScrollView sc = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(16), dp(16), dp(30));

        addSafe(col, sectionTitle("المظهر"), "col");
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        modes.setPadding(0, dp(6), 0, dp(6));
        String[] labels = {"تلقائي", "فاتح", "غامق"};
        for (int i = 0; i < labels.length; i++) {
            final int m = i;
            TextView c = chip(labels[i], prefs.themeMode() == i, new View.OnClickListener() {
                @Override public void onClick(View v) { prefs.setThemeMode(m); recreate(); }
            });
            LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = dp(8);
            addSafe(modes, c, "modes", p);
        }
        addSafe(col, modes, "col");

        addSafe(col, sectionTitle("لون التطبيق"), "col");
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setPadding(0, dp(8), 0, dp(8));
        for (int i = 0; i < ThemeMgr.ACCENTS.length; i++) {
            final int idx = i;
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(ThemeMgr.ACCENTS[i]);
            if (prefs.accent() == i) g.setStroke(dp(3), cText());
            dot.setBackground(g);
            LinearLayout.LayoutParams p = lp(dp(34), dp(34));
            p.rightMargin = dp(10);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { prefs.setAccent(idx); recreate(); }
            });
            addSafe(dots, dot, "dots", p);
        }
        addSafe(col, dots, "col");
        addSafe(col, tv("اللون الحالي: " + ThemeMgr.ACCENT_NAMES[Math.max(0, Math.min(ThemeMgr.ACCENT_NAMES.length - 1, prefs.accent()))], 12, cHint()), "col");

        addSafe(col, sectionTitle("العرض"), "col");
        addSafe(col, settingSwitch("إظهار الملفات المخفية", prefs.showHidden(), new ToggleCb() {
            @Override public void onToggle(boolean v) { prefs.setShowHidden(v); load(); }
        }), "col");
        addSafe(col, settingSwitch("صور مصغرة للصور", prefs.thumbs(), new ToggleCb() {
            @Override public void onToggle(boolean v) { prefs.setThumbs(v); Thumbs.clearCache(); load(); }
        }), "col");
        addSafe(col, settingRow("شكل العرض", prefs.viewMode() == 1 ? "شبكة" : "قائمة", new View.OnClickListener() {
            @Override public void onClick(View v) { prefs.setViewMode(prefs.viewMode() == 1 ? 0 : 1); attachList(); showPage(PAGE_SETTINGS); }
        }), "col");
        addSafe(col, settingRow("الترتيب", sortName(), new View.OnClickListener() {
            @Override public void onClick(View v) { sortDialog(); }
        }), "col");

        addSafe(col, sectionTitle("سلة المحذوفات"), "col");
        addSafe(col, settingRow("مسح تلقائي للأقدم من", prefs.autoClean() + " يوم", new View.OnClickListener() {
            @Override public void onClick(View v) { autoCleanDialog(); }
        }), "col");

        addSafe(col, sectionTitle("Root"), "col");
        final TextView rootState = tv("بيفحص...", 13, cHint());
        addSafe(col, rootState, "col");
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok;
                try { ok = RootShell.available(); } catch (Throwable t) { return; }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        rootState.setText(ok ? "متاح ✓ (الجهاز مروّت والتطبيق يقدر يستخدمه)" : "غير متاح (الجهاز مش مروّت أو مش مسموح)");
                        rootState.setTextColor(ok ? cAcc() : cHint());
                    }
                });
            }
        }).start();
        addSafe(col, settingSwitch("استخدام Root في العمليات المحمية", prefs.useRoot(), new ToggleCb() {
            @Override public void onToggle(boolean v) { prefs.setUseRoot(v); }
        }), "col");

        addSafe(col, sectionTitle("نسخة احتياطية للإعدادات"), "col");
        addSafe(col, tv("الملف بيتحفظ في أي مكان تختاره، ولو اخترت Drive بيترفع على درايف حسابك.", 12, cHint()), "col");
        LinearLayout bk = new LinearLayout(this);
        bk.setOrientation(LinearLayout.HORIZONTAL);
        bk.setPadding(0, dp(10), 0, dp(6));
        addSafe(bk, button("تصدير", new View.OnClickListener() {
            @Override public void onClick(View v) { exportSettings(); }
        }), "bk");
        TextView imp = tonalButton("استيراد", new View.OnClickListener() {
            @Override public void onClick(View v) { importSettings(); }
        });
        LinearLayout.LayoutParams ip = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.leftMargin = dp(8);
        addSafe(bk, imp, "bk", ip);
        TextView drv = tonalButton("افتح درايف", new View.OnClickListener() {
            @Override public void onClick(View v) { openDrive(); }
        });
        LinearLayout.LayoutParams dp2 = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp2.leftMargin = dp(8);
        addSafe(bk, drv, "bk", dp2);
        addSafe(col, bk, "col");
        String lastBk = prefs.lastBackup();
        if (!lastBk.isEmpty()) addSafe(col, tv("آخر نسخة: " + lastBk, 12, cHint()), "col");

        addSafe(col, sectionTitle("المساحة"), "col");
        addSafe(col, tv("فاضي: " + FileItem.human(home().getUsableSpace()) + " من " + FileItem.human(home().getTotalSpace()), 13, cHint()), "col");

        title.setText("الإعدادات");
        sub.setText("Malafati 1.9.3");
        addSafe(sc, col, "sc");
        return sc;
    }

    String sortName() {
        String[] n = {"الاسم أ - ي", "الاسم ي - أ", "الأكبر أولاً", "الأحدث أولاً", "النوع"};
        int i = prefs.sortMode();
        return (i >= 0 && i < n.length) ? n[i] : n[0];
    }

    void sortDialog() {
        final String[] n = {"الاسم أ - ي", "الاسم ي - أ", "الأكبر أولاً", "الأحدث أولاً", "النوع"};
        dlg()
                .setTitle("الترتيب")
                .setItems(n, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        prefs.setSortMode(which);
                        if (page == PAGE_SETTINGS) showPage(PAGE_SETTINGS); else load();
                    }
                })
                .show();
    }

    void autoCleanDialog() {
        final int[] days = {7, 15, 30, 60};
        String[] labels = {"7 أيام", "15 يوم", "30 يوم", "60 يوم"};
        dlg()
                .setTitle("مسح تلقائي")
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        prefs.setAutoClean(days[which]);
                        showPage(PAGE_SETTINGS);
                    }
                })
                .show();
    }

    TextView sectionTitle(String s) {
        TextView t = tv(s, 12, cAcc());
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setLetterSpacing(0.06f);
        t.setPadding(0, dp(20), 0, dp(6));
        return t;
    }

    interface ToggleCb { void onToggle(boolean v); }

    View settingSwitch(String label, boolean on, final ToggleCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        TextView t = tv(label, 14, cText());
        addSafe(row, t, "row", lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(on);
        sw.setTextColor(cHint());
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) { cb.onToggle(v); }
        });
        addSafe(row, sw, "row");
        return row;
    }

    View settingRow(String label, String value, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        addSafe(row, tv(label, 14, cText()), "row", lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = tv(value + "  ›", 13, cHint());
        addSafe(row, v, "row");
        row.setOnClickListener(l);
        return row;
    }

    View buildAboutPage() {
        ScrollView sc = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(24), dp(60), dp(24), dp(40));

        TextView logo = tv("\uD83D\uDCC1", 54, cText());
        addSafe(col, logo, "col");
        TextView name = tv("Malafati", 26, cText());
        name.setGravity(Gravity.CENTER);
        addSafe(col, name, "col");
        TextView ver = tv("إصدار 1.9.3", 13, cHint());
        ver.setGravity(Gravity.CENTER);
        addSafe(col, ver, "col");

        TextView credit = tv("تطوير Sameh Goba", 16, cAcc());
        credit.setGravity(Gravity.CENTER);
        credit.setPadding(0, dp(28), 0, dp(8));
        credit.setPaintFlags(credit.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        credit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { Opener.openUrl(MainActivity.this, "https://facebook.com/samehgoba"); }
        });
        addSafe(col, credit, "col");

        title.setText("حول التطبيق");
        sub.setText("Malafati 1.7");
        addSafe(sc, col, "sc");
        return sc;
    }

    // ---------- menus ----------

    void showOverflow() {
        final ArrayList<String> labels = new ArrayList<String>();
        labels.add("مجلد جديد");
        if (!clip.isEmpty()) labels.add("لصق " + clip.size() + " عنصر");
        labels.add(prefs.showHidden() ? "إخفاء الملفات المخفية" : "إظهار الملفات المخفية");
        labels.add("ترتيب");
        labels.add("شكل العرض");
        labels.add("إعادة تحميل");
        labels.add("سلة المحذوفات");
        labels.add("الإعدادات");
        labels.add("حول التطبيق");
        dlg()
                .setTitle("خيارات")
                .setItems(labels.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int i) {
                        String s = labels.get(i);
                        if (s.equals("مجلد جديد")) doNewFolder();
                        else if (s.startsWith("لصق")) doPaste();
                        else if (s.startsWith("إظهار")) { prefs.setShowHidden(true); load(); }
                        else if (s.startsWith("إخفاء")) { prefs.setShowHidden(false); load(); }
                        else if (s.equals("ترتيب")) sortDialog();
                        else if (s.equals("شكل العرض")) showViewOptions();
                        else if (s.equals("إعادة تحميل")) load();
                        else if (s.equals("سلة المحذوفات")) showPage(PAGE_TRASH);
                        else if (s.equals("الإعدادات")) showPage(PAGE_SETTINGS);
                        else showPage(PAGE_ABOUT);
                    }
                })
                .show();
    }

    void showViewOptions() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(10), dp(20), dp(10));

        addSafe(col, tv("الترتيب", 12, cHint()), "col");
        LinearLayout sorts = new LinearLayout(this);
        sorts.setOrientation(LinearLayout.HORIZONTAL);
        sorts.setPadding(0, dp(6), 0, dp(12));
        String[] sn = {"أ-ي", "ي-أ", "الحجم", "التاريخ", "النوع"};
        for (int i = 0; i < sn.length; i++) {
            final int idx = i;
            TextView c = chip(sn[i], prefs.sortMode() == i, new View.OnClickListener() {
                @Override public void onClick(View v) { prefs.setSortMode(idx); sortItems(); refreshLists(); }
            });
            LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = dp(6);
            addSafe(sorts, c, "sorts", p);
        }
        addSafe(col, sorts, "col");

        addSafe(col, tv("شكل العرض", 12, cHint()), "col");
        LinearLayout views = new LinearLayout(this);
        views.setOrientation(LinearLayout.HORIZONTAL);
        views.setPadding(0, dp(6), 0, dp(10));
        TextView listChip = chip("قائمة", prefs.viewMode() == 0, new View.OnClickListener() {
            @Override public void onClick(View v) { prefs.setViewMode(0); attachList(); }
        });
        TextView gridChip = chip("شبكة", prefs.viewMode() == 1, new View.OnClickListener() {
            @Override public void onClick(View v) { prefs.setViewMode(1); attachList(); }
        });
        LinearLayout.LayoutParams p2 = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p2.rightMargin = dp(6);
        addSafe(views, listChip, "views", p2);
        addSafe(views, gridChip, "views");
        addSafe(col, views, "col");

        addSafe(col, settingSwitch("إظهار الملفات المخفية", prefs.showHidden(), new ToggleCb() {
            @Override public void onToggle(boolean v) { prefs.setShowHidden(v); load(); }
        }), "col");
        addSafe(col, settingSwitch("صور مصغرة", prefs.thumbs(), new ToggleCb() {
            @Override public void onToggle(boolean v) { prefs.setThumbs(v); Thumbs.clearCache(); refreshLists(); }
        }), "col");

        dlg().setTitle("خيارات العرض").setView(col).setPositiveButton("تم", null).show();
    }

    void refreshLists() {
        listAdapter.notifyDataSetChanged();
        gridAdapter.notifyDataSetChanged();
    }

    void askSearch() {
        final EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint("اسم الملف");
        e.setText(filter);
        e.setTextColor(cText());
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        addSafe(wrap, e, "wrap");
        dlg()
                .setTitle("بحث في المجلد")
                .setView(wrap)
                .setPositiveButton("بحث", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        filter = e.getText().toString().trim().toLowerCase(Locale.US);
                        if (page != PAGE_FILES) { showPage(PAGE_FILES); } else load();
                    }
                })
                .setNeutralButton("مسح", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { filter = ""; load(); }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    // ---------- permissions / lifecycle ----------

    boolean hasAccess() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    return Environment.isExternalStorageManager();
                } catch (Throwable ignored) { }
            }
            if (Build.VERSION.SDK_INT < 23) return true;
            return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    void askAccess() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } else {
                requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,
                        android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            }
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Throwable t2) {
                toast("افتح إعدادات الموبايل وادّي Malafati صلاحية الملفات");
            }
        }
    }

    void showAccessGate() {
        listArea.removeAllViews();
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(24), dp(70), dp(24), dp(24));
        TextView icon = tv("\uD83D\uDD12", 44, cText());
        icon.setGravity(Gravity.CENTER);
        addSafe(col, icon, "col");
        TextView t = tv("محتاج صلاحية الوصول للملفات", 17, cText());
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, dp(8));
        addSafe(col, t, "col");
        TextView d = tv("من غير الصلاحية دي التطبيق مش هيشوف ملفاتك. اضغط الزر واسمح لـ Malafati بالوصول لكل الملفات.", 13, cHint());
        d.setGravity(Gravity.CENTER);
        addSafe(col, d, "col");
        TextView b = button("فتح الإعدادات", new View.OnClickListener() {
            @Override public void onClick(View v) { askAccess(); }
        });
        b.setPadding(dp(22), dp(12), dp(22), dp(12));
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(20);
        addSafe(col, b, "col", p);
        title.setText("Malafati");
        sub.setText("محتاج صلاحية");
        addSafe(listArea, col, "listArea");
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (hasAccess()) { attachList(); load(); } else showAccessGate();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!styled) return;
        try {
            if (page == PAGE_FILES) {
                if (!hasAccess()) showAccessGate();
                else if (items.isEmpty() && current != null) { attachList(); load(); }
            }
            if (prefs.autoClean() > 0) {
                final int days = prefs.autoClean();
                new Thread(new Runnable() {
                    @Override public void run() {
                        try { Trash.purge(days); } catch (Throwable ignored) { }
                    }
                }).start();
            }
        } catch (Throwable t) {
            toast("حصل خطأ: " + t);
        }
    }

    @Override public void onBackPressed() {
        if (!styled) { super.onBackPressed(); return; }
        if (drawerOpen) { toggleDrawer(false); return; }
        if (!selected.isEmpty()) { clearSelection(); return; }
        if (!filter.isEmpty()) { filter = ""; if (page == PAGE_FILES) load(); else showPage(PAGE_FILES); return; }
        if (page != PAGE_FILES) { showPage(PAGE_FILES); return; }
        File p = current != null ? current.getParentFile() : null;
        if (p != null && !current.getAbsolutePath().equals(home().getAbsolutePath())) { openDir(p); return; }
        finish();
    }

    // ---------- favourites ----------

    void toggleStars() {
        for (File f : selected) prefs.toggleStar(f.getAbsolutePath());
        int n = selected.size();
        clearSelection();
        toast("اتحدّثت المفضلة (" + n + ")");
    }

    View buildFavPage() {
        java.util.Set<String> stars = prefs.stars();
        ScrollView sc = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), dp(14), dp(14), dp(30));
        title.setText("المفضلة");
        sub.setText(stars.size() + " عنصر");
        if (stars.isEmpty()) {
            TextView none = tv("لسه مفيش حاجة في المفضلة. اختار ملف أو مجلد واضغط النجمة", 13, cHint());
            none.setPadding(0, dp(30), 0, 0);
            none.setGravity(Gravity.CENTER);
            addSafe(col, none, "col");
            addSafe(sc, col, "sc");
            return sc;
        }
        java.util.List<String> sorted = new java.util.ArrayList<String>(stars);
        Collections.sort(sorted, String.CASE_INSENSITIVE_ORDER);
        for (final String path : sorted) {
            final File f = new File(path);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(round(ThemeMgr.surfaceContainer(this), 18));
            LinearLayout.LayoutParams cp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.topMargin = dp(8);
            TextView nm = tv(f.getName(), 15, cText());
            nm.setTypeface(null, android.graphics.Typeface.BOLD);
            TextView pth = tv(path, 11, cHint());
            pth.setSingleLine(true);
            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setPadding(0, dp(8), 0, 0);
            addSafe(btns, tonalButton(f.isDirectory() ? "افتح المجلد" : "افتح الملف", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (f.isDirectory()) openDir(f); else Opener.open(MainActivity.this, f);
                }
            }), "btns");
            TextView rm = tonalButton("شيل النجمة", new View.OnClickListener() {
                @Override public void onClick(View v) { prefs.toggleStar(path); showPage(PAGE_FAV); }
            });
            LinearLayout.LayoutParams rp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.leftMargin = dp(8);
            addSafe(btns, rm, "btns", rp);
            addSafe(card, nm, "card");
            addSafe(card, pth, "card");
            addSafe(card, btns, "card");
            if (!f.exists()) addSafe(card, tv("الملف ده مش موجود دلوقتي", 11, 0xFFD84315), "card");
            addSafe(col, card, "col", cp);
        }
        addSafe(sc, col, "sc");
        return sc;
    }

    // ---------- settings backup ----------

    String backupJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            o.put("app", "malafati");
            o.put("version", 1);
            o.put("accent", prefs.accent());
            o.put("theme", prefs.themeMode());
            o.put("hidden", prefs.showHidden());
            o.put("thumbs", prefs.thumbs());
            o.put("root", prefs.useRoot());
            o.put("sort", prefs.sortMode());
            o.put("view", prefs.viewMode());
            o.put("autoclean", prefs.autoClean());
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String p : prefs.stars()) arr.put(p);
            o.put("stars", arr);
        } catch (Throwable ignored) { }
        return o.toString();
    }

    void exportSettings() {
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
            i.putExtra(Intent.EXTRA_TITLE, "malafati-settings-" + day + ".json");
            startActivityForResult(i, REQ_EXPORT);
        } catch (Throwable t) {
            toast("مفيش مدير ملفات يفتح للتصدير");
        }
    }

    void importSettings() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT);
        } catch (Throwable t) {
            toast("مفيش مدير ملفات يفتح للاستيراد");
        }
    }

    void openDrive() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://drive.google.com/drive/my-drive")));
        } catch (Throwable t) {
            toast("مفيش تطبيق أو متصفح يفتح درايف");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_EXPORT) {
            try {
                java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt");
                out.write(backupJson().getBytes("UTF-8"));
                out.flush();
                out.close();
                String when = new java.text.SimpleDateFormat("d MMM yyyy HH:mm", new java.util.Locale("ar")).format(new java.util.Date());
                prefs.setLastBackup(when);
                toast("اتحفظت النسخة");
                if (page == PAGE_SETTINGS) showPage(PAGE_SETTINGS);
            } catch (Throwable t) {
                toast("مقدرتش أكتب الملف");
            }
        } else if (req == REQ_IMPORT) {
            try {
                java.io.InputStream in = getContentResolver().openInputStream(uri);
                java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) buf.write(b, 0, n);
                in.close();
                org.json.JSONObject o = new org.json.JSONObject(new String(buf.toByteArray(), "UTF-8"));
                prefs.setAccent(o.optInt("accent", prefs.accent()));
                prefs.setThemeMode(o.optInt("theme", prefs.themeMode()));
                prefs.setShowHidden(o.optBoolean("hidden", prefs.showHidden()));
                prefs.setThumbs(o.optBoolean("thumbs", prefs.thumbs()));
                prefs.setUseRoot(o.optBoolean("root", prefs.useRoot()));
                prefs.setSortMode(o.optInt("sort", prefs.sortMode()));
                prefs.setViewMode(o.optInt("view", prefs.viewMode()));
                prefs.setAutoClean(o.optInt("autoclean", prefs.autoClean()));
                org.json.JSONArray arr = o.optJSONArray("stars");
                if (arr != null) {
                    java.util.List<String> list = new java.util.ArrayList<String>();
                    for (int i = 0; i < arr.length(); i++) list.add(arr.optString(i));
                    prefs.setStars(list);
                }
                toast("اتطبقت الإعدادات");
                recreate();
            } catch (Throwable t) {
                toast("الملف مش نسخة إعدادات صالحة");
            }
        }
    }
}
