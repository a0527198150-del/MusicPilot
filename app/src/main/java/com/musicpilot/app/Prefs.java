package com.musicpilot.app;

import android.content.Context;
import android.content.SharedPreferences;
import com.musicpilot.app.core.TagFix;
import com.musicpilot.app.core.Text;
import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class Prefs {
    public final SharedPreferences p;
    private final SharedPreferences alias, fix;

    Prefs(Context c) {
        p = c.getSharedPreferences("settings", 0);
        alias = c.getSharedPreferences("alias", 0);
        fix = c.getSharedPreferences("fix", 0);
    }

    public static final String SOURCE = "source", SINGERS = "singers", OTHER = "other", MARK_DIR = "mark_dir", TAG_DIR = "tag_dir";

    public File dir(String k) { String s = p.getString(k, null); return s == null ? null : new File(s); }
    public void dir(String k, File f) { p.edit().putString(k, f.getPath()).apply(); }
    public boolean on(String k, boolean d) { return p.getBoolean(k, d); }
    public void set(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    public int num(String k, int d) { return p.getInt(k, d); }
    public void set(String k, int v) { p.edit().putInt(k, v).apply(); }

    public boolean sub() { return on("sub", true); }
    public boolean artistFirst() { return num("order", 0) == 0; }
    public boolean ready() { return ok(SOURCE) && ok(SINGERS) && ok(OTHER); }
    public boolean ok(String k) { File f = dir(k); return f != null && f.isDirectory(); }

    public TagFix.Options fixOptions() {
        TagFix.Options o = new TagFix.Options();
        o.does = num("fix_does", o.does);
        o.template = p.getString("template", o.template);
        return o;
    }

    // ---------- תיקונים שנלמדו ----------

    private static Map<String, String> map(SharedPreferences s) {
        Map<String, String> m = new HashMap<>();
        for (Map.Entry<String, ?> e : s.getAll().entrySet()) m.put(e.getKey(), String.valueOf(e.getValue()));
        return m;
    }

    public Map<String, String> aliases() { return map(alias); }
    public Map<String, String> fixes() { return map(fix); }
    public void alias(String raw, String singer) { alias.edit().putString(Text.norm(raw), singer).apply(); }
    public void fix(String key, String singer) { fix.edit().putString(key, singer).apply(); }
    public void forget(String key) { alias.edit().remove(key).apply(); fix.edit().remove(key).apply(); }
    public void forgetAll() { alias.edit().clear().apply(); fix.edit().clear().apply(); }

    public Set<String> ignored() { return new HashSet<>(p.getStringSet("ignored", new HashSet<String>())); }
    public void ignore(String name, boolean yes) {
        Set<String> s = ignored();
        if (yes) s.add(Text.norm(name)); else s.remove(Text.norm(name));
        p.edit().putStringSet("ignored", s).apply();
    }
}
