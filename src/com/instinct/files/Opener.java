package com.instinct.files;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

public class Opener {

    public static String mimeOf(File f) {
        String name = f.getName();
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.US) : "";
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if (m != null) return m;
        if (ext.equals("mkv")) return "video/x-matroska";
        if (ext.equals("zip")) return "application/zip";
        if (ext.equals("rar")) return "application/vnd.rar";
        if (ext.equals("apk")) return "application/vnd.android.package-archive";
        if (ext.equals("pdf")) return "application/pdf";
        if (ext.equals("heic") || ext.equals("heif")) return "image/heic";
        return "application/octet-stream";
    }

    /** Images are sent as image/* because some gallery apps only accept that. */
    public static void open(Context ctx, File f) {
        String mime = mimeOf(f);
        if (Thumbs.isImage(f.getName())) mime = "image/*";
        Uri uri = FileProviderX.uriFor(ctx, f);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, mime);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        i.setClipData(ClipData.newRawUri(f.getName(), uri));
        try {
            ctx.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Intent plain = new Intent(Intent.ACTION_VIEW);
            plain.setDataAndType(Uri.fromFile(f), mime);
            plain.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                ctx.startActivity(plain);
            } catch (Throwable t) {
                Toast.makeText(ctx, "مفيش تطبيق يفتح النوع ده", Toast.LENGTH_LONG).show();
            }
        } catch (Throwable t) {
            Toast.makeText(ctx, "مقدرتش أفتح الملف", Toast.LENGTH_LONG).show();
        }
    }

    public static void openUrl(Context ctx, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(ctx, "مفيش متصفح", Toast.LENGTH_LONG).show();
        }
    }

    public static void share(Context ctx, File f) {
        Uri uri = FileProviderX.uriFor(ctx, f);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mimeOf(f));
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(f.getName(), uri));
        try {
            ctx.startActivity(Intent.createChooser(i, "مشاركة"));
        } catch (Throwable t) {
            Toast.makeText(ctx, "مفيش تطبيق للمشاركة", Toast.LENGTH_LONG).show();
        }
    }
}
