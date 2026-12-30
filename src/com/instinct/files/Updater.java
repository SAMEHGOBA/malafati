package com.instinct.files;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the GitHub release for a newer build and hands the APK to the system
 * installer. It stays silent on every failure and only speaks when the release
 * carries exactly one plain "versionCode: N" line that is higher than the
 * installed build.
 */
public class Updater {

    static final String API = "https://api.github.com/repos/SAMEHGOBA/malafati/releases/latest";
    private static final Pattern LINE = Pattern.compile("^\\s*versionCode\\s*:\\s*(\\d{1,9})\\s*$");

    public interface Cb {
        void onUpdate(int versionCode, String apkUrl, String tag);
    }

    /**
     * The versionCode a release body declares, or null when the body does not carry
     * exactly one plain line, or carries lines that disagree, or the number will not
     * parse as a plain integer.
     */
    public static Integer parseVersionCode(String body) {
        if (body == null) return null;
        Integer found = null;
        String[] lines = body.split("\r?\n");
        for (String raw : lines) {
            Matcher m = LINE.matcher(raw);
            if (!m.matches()) continue;
            int v;
            try {
                v = Integer.parseInt(m.group(1));
            } catch (Throwable t) {
                return null;
            }
            if (found == null) found = v;
            else if (found.intValue() != v) return null;
        }
        return found;
    }

    /** Runs on a background thread; calls back on the main thread only for a real update. */
    public static void check(final Context c, final Cb cb) {
        final int installed = App.versionCode(c);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String json = get(API);
                    if (json == null) return;
                    JSONObject o = new JSONObject(json);
                    Integer remote = parseVersionCode(o.optString("body", ""));
                    if (remote == null || remote.intValue() <= installed) return;
                    String apk = null;
                    JSONArray assets = o.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.optJSONObject(i);
                            if (a == null) continue;
                            String name = a.optString("name", "").toLowerCase();
                            if (name.endsWith(".apk")) {
                                String u = a.optString("browser_download_url", "");
                                if (u.startsWith("https://")) { apk = u; break; }
                            }
                        }
                    }
                    if (apk == null) return;
                    final int v = remote.intValue();
                    final String url = apk;
                    final String tag = o.optString("tag_name", "");
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override public void run() {
                            try { cb.onUpdate(v, url, tag); } catch (Throwable ignored) { }
                        }
                    });
                } catch (Throwable ignored) {
                    // silent by design: no network, no JSON, no message
                }
            }
        }).start();
    }

    private static String get(String url) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            con.setRequestProperty("Accept", "application/vnd.github+json");
            con.setRequestProperty("User-Agent", "Malafati-Updater");
            if (con.getResponseCode() != 200) return null;
            InputStream in = con.getInputStream();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            in.close();
            return new String(buf.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            if (con != null) try { con.disconnect(); } catch (Throwable ignored) { }
        }
    }

    /** Downloads the APK, then hands it to the system installer. Never installs silently. */
    public static void install(final Activity a, final String apkUrl, final String label) {
        final ProgressDialog pd = new ProgressDialog(a);
        pd.setMessage("بننزّل التحديث...");
        pd.setCancelable(false);
        try { pd.show(); } catch (Throwable ignored) { }
        new Thread(new Runnable() {
            @Override public void run() {
                File out = null;
                String err = null;
                try {
                    File dir = new File(a.getCacheDir(), "update");
                    if (!dir.exists()) dir.mkdirs();
                    out = new File(dir, "malafati-update.apk");
                    HttpURLConnection con = (HttpURLConnection) new URL(apkUrl).openConnection();
                    con.setConnectTimeout(15000);
                    con.setReadTimeout(30000);
                    con.setRequestProperty("User-Agent", "Malafati-Updater");
                    con.setInstanceFollowRedirects(true);
                    if (con.getResponseCode() != 200) throw new Exception("HTTP " + con.getResponseCode());
                    InputStream in = con.getInputStream();
                    FileOutputStream fos = new FileOutputStream(out);
                    byte[] b = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(b)) > 0) fos.write(b, 0, n);
                    fos.flush();
                    fos.close();
                    in.close();
                    con.disconnect();
                    if (out.length() < 1024) throw new Exception("الملف مش مكتمل");
                } catch (Throwable t) {
                    err = t.getMessage() == null ? t.toString() : t.getMessage();
                }
                final File file = out;
                final String e = err;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        if (e != null || file == null) {
                            android.widget.Toast.makeText(a, "التنزيل فشل" + (e == null ? "" : ": " + e),
                                    android.widget.Toast.LENGTH_LONG).show();
                            return;
                        }
                        try {
                            Uri uri = FileProviderX.uriFor(a, file);
                            Intent i = new Intent(Intent.ACTION_VIEW);
                            i.setDataAndType(uri, "application/vnd.android.package-archive");
                            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                            i.setClipData(android.content.ClipData.newRawUri("update", uri));
                            a.startActivity(i);
                        } catch (Throwable t) {
                            android.widget.Toast.makeText(a, "مقدرتش أفتح المثبّت", android.widget.Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }
}
