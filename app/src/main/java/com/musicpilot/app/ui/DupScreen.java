package com.musicpilot.app.ui;

import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import com.musicpilot.app.Decoder;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.PrintCache;
import com.musicpilot.app.R;
import com.musicpilot.app.Storage;
import com.musicpilot.app.core.Duplicates;
import com.musicpilot.app.core.Quality;
import com.musicpilot.app.core.Song;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** כפילויות. */
final class DupScreen extends Screen {
    List<Duplicates.Group> groups;
    /** ניתוח הצליל; מוחלף בבדיקות, כי שם אין מפענח. */
    interface Analyzer { void analyze(Song s, Decoder.Stop stop) throws IOException; }
    static Analyzer analyzer = new Analyzer() { @Override public void analyze(Song s, Decoder.Stop stop) throws IOException { Decoder.analyze(s, stop); } };

    private int filter, at, top;
    private ListView view;
    private TextView go;
    /** שורות הרשימה: {קבוצה, ‎-1} לכותרת, {קבוצה, שיר} לשיר. */
    private final List<int[]> rows = new ArrayList<>();

    @Override protected void build() { if (groups == null) setup(); else list(); }

    private List<File> dirs() {
        List<File> l = new ArrayList<>();
        String s = prefs.p.getString("dup_dirs", "");
        for (String x : s.split("\n")) if (x.length() > 0 && new File(x).isDirectory()) l.add(new File(x));
        return l;
    }

    private void dirs(List<File> l) {
        StringBuilder b = new StringBuilder();
        for (File f : l) b.append(f.getPath()).append('\n');
        prefs.p.edit().putString("dup_dirs", b.toString()).apply();
        build();
    }

    private void setup() {
        LinearLayout p = page(s(R.string.t_dup)), c = U.col(a);
        c.addView(U.head(a, R.string.h_where));
        LinearLayout k = U.card(a);
        final boolean all = prefs.on("dup_all", true);
        k.addView(scope(true, all, R.string.w_all, R.string.w_all_sub));
        k.addView(U.divider(a));
        k.addView(scope(false, all, R.string.w_some, 0));
        if (!all) {
            final List<File> l = dirs();
            for (final File f : l) {
                k.addView(U.divider(a));
                k.addView(U.item(a, U.iso(Storage.show(a, f)), null, U.iconButton(a, R.drawable.ic_close, R.string.remove, click(new Runnable() { @Override public void run() { l.remove(f); dirs(l); } })), null));
            }
            k.addView(U.divider(a));
            k.addView(U.button(a, s(R.string.add_folder), 3, click(new Runnable() { @Override public void run() {
                a.push(new FolderPicker(s(R.string.add_folder), l.isEmpty() ? prefs.dir(Prefs.SOURCE) : l.get(l.size() - 1), new FolderPicker.Done() { @Override public void picked(File f) { if (!l.contains(f)) l.add(f); dirs(l); } }));
            } })), U.full());
        }
        c.addView(k, U.gap(U.full(), 14, 0, 14, 0));
        c.addView(U.head(a, R.string.h_how));
        c.addView(options(this), U.gap(U.full(), 14, 0, 14, 0));
        c.addView(U.text(a, s(R.string.dup_note), 13, U.text2), U.gap(U.full(), 20, 14, 20, 14));
        p.addView(U.scroll(c), rest());
        View b = U.button(a, s(R.string.scan), 0, click(new Runnable() { @Override public void run() { scan(); } }));
        U.enable(b, all || !dirs().isEmpty());
        bottom(b);
    }

    static LinearLayout options(final Screen z) {
        LinearLayout o = U.card(z.a);
        o.addView(U.toggle(z.a, R.string.o_sound, R.string.o_sound_sub, z.prefs.on("dup_sound", true), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { z.prefs.set("dup_sound", on); } }));
        o.addView(U.divider(z.a));
        o.addView(U.toggle(z.a, R.string.o_maybe, R.string.o_maybe_sub, z.prefs.on("dup_maybe", true), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { z.prefs.set("dup_maybe", on); } }));
        o.addView(U.divider(z.a));
        o.addView(U.toggle(z.a, R.string.o_short, R.string.o_short_sub, z.prefs.on("dup_short", true), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { z.prefs.set("dup_short", on); } }));
        return o;
    }

    private View scope(final boolean v, boolean now, int t, int sub) {
        android.widget.RadioButton r = U.radio(a);
        r.setChecked(v == now);
        r.setClickable(false);
        return U.item(a, s(t), sub == 0 ? null : s(sub), r, click(new Runnable() { @Override public void run() { prefs.set("dup_all", v); build(); } }));
    }

    void scan() {
        final boolean all = prefs.on("dup_all", true), sound = prefs.on("dup_sound", true), maybe = prefs.on("dup_maybe", true), skipShort = prefs.on("dup_short", true);
        final List<File> where = all ? Storage.roots(a) : dirs();
        final List<Duplicates.Group> out = new ArrayList<>();
        final File cacheFile = new File(a.getFilesDir(), "prints.bin");
        Work.start(new Work.Job() {
            @Override protected void run() throws Exception {
                stage(R.string.w_list, 0);
                Set<File> f = new LinkedHashSet<>();
                for (File d : where) f.addAll(Storage.songs(d, true, all));
                List<Song> l = new ArrayList<>();
                for (Song x : Library.read(this, new ArrayList<>(f))) if (x.size > 0 && !(skipShort && x.audio.duration > 0 && x.audio.duration < 30000)) l.add(x);
                if (stopped()) return;
                List<Song> h = Duplicates.needHash(l);
                stage(R.string.w_same, h.size());
                for (Song x : h) { if (stopped()) return; try { x.hash = Duplicates.hash(x); } catch (IOException e) { /* קובץ שלא נקרא לא יושווה */ } step(); }
                if (sound) {
                    stage(R.string.w_sound, l.size());
                    PrintCache c = new PrintCache(cacheFile);
                    c.open();
                    java.util.Map<String, Song> seen = new java.util.HashMap<>();
                    try {
                        for (Song x : l) {
                            if (stopped()) return;
                            try {
                                // עותקים זהים מנותחים פעם אחת
                                Song same = x.hash == null ? null : seen.get(x.hash);
                                String k = Duplicates.key(x);
                                if (same != null) { x.printA = same.printA; x.printB = same.printB; x.cutoff = same.cutoff; }
                                else if (!c.fill(k, x)) {
                                    analyzer.analyze(x, new Decoder.Stop() { @Override public boolean stop() { return stopped(); } });
                                    if (stopped()) return;
                                    // כישלון חד-פעמי של המפענח לא נשמר
                                    if (x.printA != null && x.printA.length > 0) c.put(k, x);
                                }
                                if (x.hash != null) seen.put(x.hash, x);
                            } catch (IOException e) { /* השוואה לפי תוכן ושם בלבד */ }
                            step();
                        }
                    } finally { c.close(); }
                }
                stage(R.string.w_compare, 0);
                List<Duplicates.Group> g = Duplicates.group(l, prefs.dir(Prefs.SINGERS), maybe, new Duplicates.Progress() {
                    @Override public boolean step(int d, int t) { total = t; at(d); return !stopped(); }
                });
                if (g != null) out.addAll(g);
            }
            @Override protected void done(boolean canceled, Throwable e) {
                if (canceled) { toast(s(R.string.dup_stopped)); return; }
                if (e != null) { Sheet.info(a, s(R.string.failed), Moves.why(a, e)); return; }
                groups = out;
                filter = 0;
                at = top = 0;
                build();
            }
        });
    }

    private void list() {
        LinearLayout p = page(s(R.string.t_dup));
        if (groups.isEmpty()) { p.addView(empty(R.drawable.ic_check, s(R.string.dup_none), s(R.string.dup_none_sub), null), rest()); return; }
        int[] n = new int[4], names = {R.string.c_all, R.string.dl_file, R.string.dl_sound, R.string.dl_maybe};
        for (Duplicates.Group g : groups) { n[0]++; n[g.level.ordinal() + 1]++; }
        String[] c = new String[4];
        for (int i = 0; i < 4; i++) c[i] = i > 0 && n[i] == 0 ? null : s(names[i]) + " " + n[i];
        if (c[filter] == null) filter = 0;
        p.addView(U.chips(a, c, filter, new U.Pick() { @Override public void pick(int i) { filter = i; at = top = 0; build(); } }), U.full());
        rows.clear();
        for (int i = 0; i < groups.size(); i++) {
            Duplicates.Group g = groups.get(i);
            if (filter > 0 && g.level.ordinal() + 1 != filter) continue;
            rows.add(new int[]{i, -1});
            for (int k = 0; k < g.songs.size(); k++) rows.add(new int[]{i, k});
        }
        view = Rows.list(a);
        view.setAdapter(new Rows.Adapter() {
            @Override public int getCount() { return rows.size(); }
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int i) { return rows.get(i)[1] < 0 ? 0 : 1; }
            @Override protected View row(int i, View old) {
                int[] r = rows.get(i);
                return r[1] < 0 ? head(groups.get(r[0]), old) : song(groups.get(r[0]), r[1], old, this);
            }
        });
        view.setSelectionFromTop(at, top);
        p.addView(view, rest());
        go = U.button(a, "", 0, click(new Runnable() { @Override public void run() { apply(); } }));
        bottom(go);
        count();
    }

    private View head(Duplicates.Group g, View old) {
        TextView t = old != null ? (TextView) old : U.bold(a, "", 12.5f, U.text2);
        t.setBackgroundColor(U.surface2);
        t.setPaddingRelative(U.dp(18), U.dp(9), U.dp(18), U.dp(9));
        t.setText(g.level == Duplicates.Level.SAME_FILE ? s(R.string.dh_file, g.songs.size()) : g.level == Duplicates.Level.SAME_SOUND ? s(R.string.dh_sound, g.songs.size())
                : s(g.soundAlike ? R.string.dh_alike : R.string.dh_maybe, g.songs.size()));
        return t;
    }

    private View song(final Duplicates.Group g, final int i, View old, final Rows.Adapter ad) {
        final Song x = g.songs.get(i);
        final Rows.SongRow r = old != null ? (Rows.SongRow) old : new Rows.SongRow(a);
        r.a.setText(x.base());
        r.b.setText(U.ltr((x.audio.lossless ? x.audio.codec : x.audio.codec + " " + x.audio.bitrate / 1000 + "kbps")) + " · " + U.size(a, x.size) + " · " + U.ltr(U.time(x.audio.duration)));
        r.b.setTextColor(g.delete[i] ? U.bad : U.text);
        r.c.setText(U.iso(Storage.show(a, x.file.getParentFile())));
        if (Quality.inflated(x)) r.pill(s(R.string.p_inflated), U.warnBg, U.warn);
        else r.pill(g.level != Duplicates.Level.MAYBE && i == g.keep ? s(R.string.p_best) : null, U.tint, U.onTint);
        r.check(g.delete[i], true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = r.check.isChecked();
                g.delete[i] = on;
                boolean left = false;
                for (boolean d : g.delete) if (!d) left = true;
                if (!left) { g.delete[i] = false; toast(s(R.string.dup_keep_one)); }
                ad.notifyDataSetChanged();
                count();
            }
        });
        r.check.setContentDescription(s(R.string.mark_delete));
        r.setOnClickListener(click(new Runnable() { @Override public void run() { open(g, i, ad); } }));
        return r;
    }

    private void open(final Duplicates.Group g, final int i, final Rows.Adapter ad) {
        final Song x = g.songs.get(i);
        String t = s(R.string.i_folder, U.iso(Storage.show(a, x.file.getParentFile())));
        if (x.tags.artist != null) t += "\n" + s(R.string.i_artist, U.iso(com.musicpilot.app.core.Mojibake.repair(x.tags.artist)));
        if (x.cutoff > 0) t += "\n" + s(R.string.i_cut, U.ltr(String.format(java.util.Locale.US, "%.1f kHz", x.cutoff / 1000f)));
        if (Quality.inflated(x)) t += "\n" + s(R.string.i_inflated);
        Sheet h = new Sheet(a, U.iso(x.base()), t);
        final TextView[] b = new TextView[1];
        b[0] = U.button(a, s(Preview.playing(x.file) ? R.string.pause : R.string.play), 1, new View.OnClickListener() {
            @Override public void onClick(View v) { boolean on = Preview.playing(x.file); if (on) Preview.pause(); else Preview.play(x.file, x.audio.duration > 60000 ? 30000 : 0); b[0].setText(s(on ? R.string.play : R.string.pause)); }
        });
        h.body.addView(b[0], U.gap(U.lp(-2, -2), 20, 2, 20, 6));
        h.option(s(R.string.keep_this), s(R.string.keep_this_sub), false, new Runnable() { @Override public void run() {
            for (int k = 0; k < g.delete.length; k++) g.delete[k] = k != i;
            ad.notifyDataSetChanged();
            count();
        } });
        h.option(s(R.string.keep_all), null, false, new Runnable() { @Override public void run() { g.delete = new boolean[g.songs.size()]; ad.notifyDataSetChanged(); count(); } });
        h.onCancel = new Runnable() { @Override public void run() { Preview.stop(); } };
        h.show();
    }

    private void count() {
        int k = 0;
        long z = 0;
        Set<Song> seen = new java.util.HashSet<>();
        for (Duplicates.Group g : groups) for (int i = 0; i < g.delete.length; i++) if (g.delete[i] && seen.add(g.songs.get(i))) { k++; z += g.songs.get(i).size; }
        go.setText(k == 0 ? s(R.string.nothing_marked) : s(R.string.dup_go, U.songs(a, k), U.size(a, z)));
        U.enable(go, k > 0);
    }

    private void apply() {
        Set<File> f = new LinkedHashSet<>();
        for (Duplicates.Group g : groups) for (int i = 0; i < g.delete.length; i++) if (g.delete[i]) f.add(g.songs.get(i).file);
        final List<Moves.Item> l = new ArrayList<>();
        for (File x : f) {
            Moves.Item i = new Moves.Item(x, null);
            for (Duplicates.Group g : groups) {
                boolean in = false;
                List<Song> rest = new ArrayList<>();
                for (Song q : g.songs) if (q.file.equals(x)) in = true; else if (!f.contains(q.file)) rest.add(q);
                // עותק נמחק רק אם העותק שנשאר עדיין קיים
                if (in && !rest.isEmpty() && (i.guard == null || g.level != Duplicates.Level.MAYBE)) i.guard = rest;
            }
            l.add(i);
        }
        // סימון ידני ב"אולי" יכול למחוק גם את העותק האחרון של הקלטה
        int lost = 0;
        for (Duplicates.Group g : groups) {
            boolean left = false;
            for (Song x : g.songs) if (!f.contains(x.file)) left = true;
            if (!left) lost++;
        }
        if (lost > 0) Sheet.confirm(a, s(R.string.dup_lost), s(R.string.dup_lost_text), s(R.string.dup_lost_yes), true, new Runnable() { @Override public void run() { trash(l); } });
        else trash(l);
    }

    private void trash(List<Moves.Item> l) {
        Moves.run(a, "dups", l, new Moves.After() { @Override public void done() { groups = null; build(); scan(); } });
    }

    @Override public boolean back() {
        Preview.stop();
        if (groups == null) return false;
        groups = null;
        build();
        return true;
    }

    @Override public void closed() { Preview.stop(); }
}
