package com.musicpilot.app.ui;

import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import com.musicpilot.app.App;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import com.musicpilot.app.core.Ops;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** הגדרות, מקובצות לפי הכלים. */
final class SettingsScreen extends Screen {
    private android.widget.ScrollView scroll;

    @Override protected void build() {
        int y = scroll == null ? 0 : scroll.getScrollY();
        LinearLayout p = page(s(R.string.settings)), c = U.col(a), k;

        c.addView(U.head(a, R.string.h_folders));
        k = card(c);
        k.addView(folderRow(R.string.f_source, Prefs.SOURCE, rebuild));
        k.addView(U.divider(a));
        k.addView(folderRow(R.string.f_singers, Prefs.SINGERS, rebuild));
        k.addView(U.divider(a));
        k.addView(folderRow(R.string.f_other, Prefs.OTHER, rebuild));

        c.addView(U.head(a, R.string.t_tags));
        c.addView(TagScreen.options(this), U.gap(U.full(), 14, 0, 14, 0));

        c.addView(U.head(a, R.string.t_sort));
        k = card(c);
        k.addView(choice(R.string.o_name_order, 0, "order", 0, new int[]{0, 1}, new int[]{R.string.no_artist_first, R.string.no_title_first}));
        k.addView(U.divider(a));
        k.addView(flag(R.string.o_sub, R.string.o_sub_text, "sub", true));
        k.addView(U.divider(a));
        k.addView(flag(R.string.o_loose, R.string.o_loose_sub, "check_unsure", false));
        k.addView(U.divider(a));
        final int learned = prefs.aliases().size() + prefs.fixes().size();
        k.addView(U.item(a, s(R.string.o_learned), learned == 0 ? s(R.string.o_learned_none) : s(R.string.o_learned_n, learned), U.chevron(a), learned == 0 ? null : click(new Runnable() { @Override public void run() { learned(); } })));

        c.addView(U.head(a, R.string.t_new));
        k = card(c);
        k.addView(choice(R.string.o_threshold, R.string.o_threshold_sub, "threshold", 3, new int[]{1, 2, 3, 4, 5, 7, 10, 15}, null));
        k.addView(U.divider(a));
        final int ig = prefs.ignored().size();
        k.addView(U.item(a, s(R.string.o_ignored), ig == 0 ? s(R.string.o_ignored_none) : s(R.string.o_ignored_n, ig), U.chevron(a), ig == 0 ? null : click(new Runnable() { @Override public void run() { ignored(); } })));

        c.addView(U.head(a, R.string.t_mark));
        k = card(c);
        k.addView(choice(R.string.h_mode, 0, "mark_mode", 0, new int[]{0, 1}, new int[]{R.string.m_del, R.string.m_keep}));
        k.addView(U.divider(a));
        k.addView(MarkScreen.startPoint(this));
        k.addView(U.divider(a));
        k.addView(flag(R.string.o_auto, R.string.o_auto_sub, "mark_auto", true));

        c.addView(U.head(a, R.string.t_dup));
        c.addView(DupScreen.options(this), U.gap(U.full(), 14, 0, 14, 0));
        final File cache = new File(a.getFilesDir(), "prints.bin");
        k = card(c);
        ((LinearLayout.LayoutParams) k.getLayoutParams()).topMargin = U.dp(8);
        k.addView(U.item(a, s(R.string.o_cache), s(R.string.o_cache_sub, U.size(a, cache.length())), null, cache.length() == 0 ? null : click(new Runnable() { @Override public void run() {
            Sheet.confirm(a, s(R.string.o_cache), s(R.string.o_cache_q), s(R.string.clear), false, new Runnable() { @Override public void run() { cache.delete(); build(); } });
        } })));

        c.addView(U.head(a, R.string.trash));
        k = card(c);
        k.addView(choice(R.string.o_trash_days, R.string.o_trash_days_sub, "trash_days", 0, new int[]{0, 7, 30, 90}, new int[]{R.string.never, R.string.d7, R.string.d30, R.string.d90}));
        k.addView(U.divider(a));
        k.addView(U.item(a, s(R.string.trash_open), trash(), U.chevron(a), click(new Runnable() { @Override public void run() { a.push(new TrashScreen()); } })));

        c.addView(U.head(a, R.string.h_look));
        k = card(c);
        k.addView(choice(R.string.o_theme, 0, "theme", 0, new int[]{0, 1, 2}, new int[]{R.string.th_sys, R.string.th_light, R.string.th_dark}));

        c.addView(U.head(a, R.string.h_about));
        k = card(c);
        String v = "";
        try { v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (android.content.pm.PackageManager.NameNotFoundException e) { /* תמיד קיים */ }
        k.addView(U.item(a, s(R.string.app_name), s(R.string.version, U.ltr(String.valueOf(v))), null, null));
        k.addView(U.divider(a));
        k.addView(U.item(a, s(R.string.offline), s(R.string.offline_sub), null, null));
        c.addView(U.space(a, 20));

        scroll = U.scroll(c);
        p.addView(scroll, rest());
        final int to = y;
        scroll.post(new Runnable() { @Override public void run() { scroll.scrollTo(0, to); } });
    }

    private LinearLayout card(LinearLayout c) { LinearLayout k = U.card(a); c.addView(k, U.gap(U.full(), 14, 0, 14, 0)); return k; }

    private View flag(int t, int sub, final String key, boolean def) {
        return U.toggle(a, t, sub, prefs.on(key, def), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { prefs.set(key, on); } });
    }

    private View choice(final int t, final int sub, final String key, final int def, final int[] vals, final int[] names) {
        final int now = prefs.num(key, def);
        String shown = String.valueOf(now);
        if (names != null) for (int i = 0; i < vals.length; i++) if (vals[i] == now) shown = s(names[i]);
        return U.item(a, s(t), shown, U.chevron(a), click(new Runnable() { @Override public void run() {
            Sheet h = new Sheet(a, s(t), sub == 0 ? null : s(sub));
            for (int i = 0; i < vals.length; i++) {
                final int v = vals[i];
                h.option(names == null ? String.valueOf(v) : s(names[i]), null, v == now, new Runnable() { @Override public void run() { prefs.set(key, v); if (key.equals("theme")) a.restyle(); else build(); } });
            }
            h.show();
        } }));
    }

    private String trash() {
        long z = 0;
        int n = 0;
        try { for (Ops.Op o : App.get().ops().trashed()) { z += o.size; n++; } } catch (IOException e) { /* יוצג ריק */ }
        return n == 0 ? s(R.string.trash_empty) : U.songs(a, n) + " · " + U.size(a, z);
    }

    private void learned() {
        final List<String> l = new ArrayList<>();
        final List<String> keys = new ArrayList<>();
        for (Map<String, String> m : new Map[]{prefs.aliases(), prefs.fixes()}) for (Map.Entry<String, String> e : m.entrySet()) { l.add(U.iso(e.getKey()) + " ← " + U.iso(e.getValue())); keys.add(e.getKey()); }
        Sheet h = new Sheet(a, s(R.string.o_learned), s(R.string.tap_remove));
        for (int i = 0; i < l.size(); i++) { final String k = keys.get(i); h.option(l.get(i), null, false, new Runnable() { @Override public void run() { prefs.forget(k); build(); } }); }
        h.button(s(R.string.close), 0, null).button(s(R.string.clear_all), 1, new Runnable() { @Override public void run() { prefs.forgetAll(); build(); } }).show();
    }

    private void ignored() {
        List<String> l = new ArrayList<>(prefs.ignored());
        Collections.sort(l);
        Sheet h = new Sheet(a, s(R.string.o_ignored), s(R.string.tap_remove));
        for (final String x : l) h.option(U.iso(x), null, false, new Runnable() { @Override public void run() { prefs.ignore(x, false); build(); } });
        h.button(s(R.string.close), 0, null).show();
    }
}
