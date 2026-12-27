package com.musicpilot.app;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import com.musicpilot.app.core.TagIO;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** הרשאות, אמצעי אחסון וחיפוש קבצים. */
public final class Storage {
    private Storage() {}

    public static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return Build.VERSION.SDK_INT < 23 || c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    public static void ask(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                a.startActivity(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + a.getPackageName())));
            } catch (RuntimeException e) {
                try { a.startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION")); }
                catch (RuntimeException e2) {
                    a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())));
                }
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            a.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
        }
    }

    /** הזיכרון הפנימי, ואחריו כרטיסים. */
    public static List<File> roots(Context c) {
        List<File> l = new ArrayList<>();
        l.add(Environment.getExternalStorageDirectory());
        File[] d = c.getExternalFilesDirs(null);
        if (d != null) for (File f : d) {
            if (f == null) continue;
            int i = f.getPath().indexOf("/Android/");
            if (i < 0) continue;
            File r = new File(f.getPath().substring(0, i));
            if (!l.contains(r)) l.add(r);
        }
        return l;
    }

    public static File rootOf(Context c, File f) {
        for (File r : roots(c)) if (f.getPath().startsWith(r.getPath() + "/")) return r;
        return Environment.getExternalStorageDirectory();
    }

    /** באנדרואיד 10 ומטה אין גישת כתיבה ישירה לכרטיס. */
    public static boolean writable(Context c, File dir) {
        if (Build.VERSION.SDK_INT >= 30) return true;
        return dir.getPath().startsWith(Environment.getExternalStorageDirectory().getPath()) || dir.canWrite();
    }

    public static List<File> songs(File dir, boolean sub) { return songs(dir, sub, false); }

    /** @param media בסריקה של כל האחסון: לדלג על תיקיות שמסומנות כלא-מוזיקה, כמו הודעות קוליות */
    public static List<File> songs(File dir, boolean sub, boolean media) {
        List<File> l = new ArrayList<>();
        collect(dir, sub, media, l, 0);
        return l;
    }

    private static void collect(File dir, boolean sub, boolean media, List<File> out, int depth) {
        File[] l = dir.listFiles();
        if (l == null || depth > 24) return;
        for (File f : l) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (sub && !(n.equals("Android") && depth == 0) && !(media && new File(f, ".nomedia").exists())) collect(f, true, media, out, depth + 1);
            } else if (TagIO.isAudio(n)) out.add(f);
        }
    }

    /** נתיב לתצוגה: "כרטיס / מוזיקה / זמרים". */
    public static String show(Context c, File f) {
        List<File> r = roots(c);
        for (int i = 0; i < r.size(); i++) {
            String p = r.get(i).getPath();
            if (f.getPath().equals(p)) return c.getString(i == 0 ? R.string.phone : R.string.card);
            if (f.getPath().startsWith(p + "/"))
                return (i == 0 ? "" : c.getString(R.string.card) + " / ") + f.getPath().substring(p.length() + 1).replace("/", " / ");
        }
        return f.getPath();
    }
}
