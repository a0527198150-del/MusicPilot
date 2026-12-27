package com.musicpilot.app.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.musicpilot.app.App;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import com.musicpilot.app.core.NewSingers;
import com.musicpilot.app.core.Ops;
import com.musicpilot.app.core.SingerIndex;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.Sorter;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** פתיחת תיקיות לזמרים שהצטברו להם שירים בתיקייה הייעודית. */
final class NewSingersScreen extends Screen {
    List<NewSingers.Entry> all;
    private List<NewSingers.Entry> shown = new ArrayList<>();
    private android.widget.TextView go;
    private int at, top;
    private ListView view;

    private int threshold() { return prefs.num("threshold", 3); }

    @Override protected void build() { if (all == null) setup(); else list(); }

    private void setup() {
        LinearLayout p = page(s(R.string.t_new)), c = U.col(a);
        c.addView(U.head(a, R.string.h_folders));
        LinearLayout k = U.card(a);
        k.addView(folderRow(R.string.f_other, Prefs.OTHER, rebuild));
        k.addView(U.divider(a));
        k.addView(folderRow(R.string.f_singers, Prefs.SINGERS, rebuild));
        c.addView(k, U.gap(U.full(), 14, 0, 14, 0));
        c.addView(U.text(a, s(R.string.new_note), 13, U.text2), U.gap(U.full(), 20, 14, 20, 14));
        p.addView(U.scroll(c), rest());
        View b = U.button(a, s(R.string.scan), 0, click(new Runnable() { @Override public void run() { scan(); } }));
        U.enable(b, prefs.ok(Prefs.OTHER) && prefs.ok(Prefs.SINGERS));
        bottom(b);
    }

    void scan() {
        final List<NewSingers.Entry> out = new ArrayList<>();
        Work.start(new Work.Job() {
            @Override protected void run() {
                List<Song> l = Library.read(this, prefs.dir(Prefs.OTHER), true, prefs.dir(Prefs.SINGERS));
                stage(R.string.w_match, l.size());
                Sorter so = Library.sorter(Library.index());
                List<Sorter.Plan> p = new ArrayList<>();
                for (Song x : l) { if (stopped()) return; p.add(so.plan(x)); step(); }
                out.addAll(NewSingers.list(p, prefs.ignored()));
            }
            @Override protected void done(boolean canceled, Throwable e) {
                if (canceled) return;
                if (e != null) { Sheet.info(a, s(R.string.failed), Moves.why(a, e)); return; }
                all = out;
                at = top = 0;
                build();
            }
        });
    }

    private void list() {
        LinearLayout p = page(s(R.string.t_new));
        LinearLayout t = U.row(a);
        U.pad(t, 20, 4);
        t.addView(U.text(a, s(R.string.new_from), 14, U.text), U.grow());
        t.addView(step("−", -1));
        android.widget.TextView n = U.bold(a, String.valueOf(threshold()), 16, U.text);
        U.center(n);
        t.addView(n, U.lp(U.dp(36), -2));
        t.addView(step("+", 1));
        p.addView(t, U.gap(U.full(), 0, 0, 0, 6));
        shown = new ArrayList<>();
        for (NewSingers.Entry e : all) if (e.singer != null || e.songs.size() >= threshold()) shown.add(e);
        if (shown.isEmpty()) { p.addView(empty(R.drawable.ic_singer, s(R.string.new_none), s(all.isEmpty() ? R.string.new_none_sub : R.string.new_none_low), null), rest()); return; }
        view = Rows.list(a);
        view.setAdapter(new Rows.Adapter() {
            @Override public int getCount() { return shown.size(); }
            @Override protected View row(int i, View old) { return NewSingersScreen.this.row(shown.get(i), old); }
        });
        view.setSelectionFromTop(at, top);
        p.addView(view, rest());
        go = U.button(a, "", 0, click(new Runnable() { @Override public void run() { apply(); } }));
        bottom(go);
        count();
    }

    private View step(String t, final int d) {
        android.widget.TextView v = U.button(a, t, 1, click(new Runnable() {
            @Override public void run() { prefs.set("threshold", Math.max(1, Math.min(50, threshold() + d))); at = top = 0; build(); }
        }));
        v.setTextSize(20);
        v.setPadding(0, 0, 0, 0);
        v.setContentDescription(s(d > 0 ? R.string.more_songs : R.string.less_songs));
        v.setLayoutParams(U.lp(U.dp(48), U.dp(44)));
        return v;
    }

    private void refresh() {
        if (view != null && view.getChildCount() > 0) { at = view.getFirstVisiblePosition(); top = view.getChildAt(0).getTop(); }
        build();
    }

    private void count() {
        int k = 0;
        for (NewSingers.Entry e : shown) if (e.selected) k++;
        go.setText(k == 0 ? s(R.string.new_pick) : getQ(R.plurals.open_folders, k));
        U.enable(go, k > 0);
    }

    private String getQ(int id, int n) { return a.getResources().getQuantityString(id, n, n); }

    private View row(final NewSingers.Entry e, View old) {
        final Rows.SongRow r = old != null ? (Rows.SongRow) old : new Rows.SongRow(a);
        r.a.setText(U.iso(e.name));
        r.b.setText(U.songs(a, e.songs.size()));
        r.b.setTextColor(U.text2);
        r.c.setText(e.singer != null ? s(R.string.new_has) : e.spellings.size() > 1 ? s(R.string.new_spell, com.musicpilot.app.core.Text.join(e.spellings, ", ")) : e.similar != null ? s(R.string.new_like, U.iso(e.similar.name)) : "");
        r.c.setVisibility(r.c.length() == 0 ? View.GONE : View.VISIBLE);
        r.pill(e.similar != null ? s(R.string.p_merge) : null, U.warnBg, U.warn);
        r.check(e.selected, true, new View.OnClickListener() { @Override public void onClick(View v) { e.selected = r.check.isChecked(); count(); } });
        r.setOnClickListener(click(new Runnable() { @Override public void run() { open(e); } }));
        return r;
    }

    private void open(final NewSingers.Entry e) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(12, e.songs.size()); i++) b.append(i > 0 ? "\n" : "").append("• ").append(U.iso(e.songs.get(i).song.base()));
        if (e.songs.size() > 12) b.append('\n').append(s(R.string.and_more, e.songs.size() - 12));
        Sheet h = new Sheet(a, U.iso(e.name), b);
        if (e.similar != null) h.option(s(R.string.merge_with, U.iso(e.similar.name)), s(R.string.merge_sub), false, new Runnable() { @Override public void run() { NewSingers.merge(all, e); refresh(); } });
        if (e.singer == null) {
            h.option(s(R.string.edit_folder_name), null, false, new Runnable() { @Override public void run() {
                Sheet.input(a, s(R.string.edit_folder_name), null, e.name, new Sheet.Text() { @Override public void text(String n) { e.name = Ops.safeName(n); e.selected = true; refresh(); } });
            } });
            h.option(s(R.string.ignore), s(R.string.ignore_sub), false, new Runnable() { @Override public void run() {
                for (String x : e.spellings) prefs.ignore(x, true);
                all.remove(e);
                refresh();
            } });
        }
        h.button(s(R.string.close), 1, null).show();
    }

    // ---------- ביצוע ----------

    private void apply() {
        // שיר של כמה זמרים שנבחרו מופיע אצל כולם: שואלים לאיזו תיקייה
        Map<Sorter.Plan, List<NewSingers.Entry>> m = new LinkedHashMap<>();
        for (NewSingers.Entry e : shown) if (e.selected) for (Sorter.Plan p : e.songs) {
            List<NewSingers.Entry> l = m.get(p);
            if (l == null) m.put(p, l = new ArrayList<>());
            l.add(e);
        }
        List<Sorter.Plan> ask = new ArrayList<>();
        Map<Sorter.Plan, NewSingers.Entry> to = new LinkedHashMap<>();
        for (Map.Entry<Sorter.Plan, List<NewSingers.Entry>> x : m.entrySet()) {
            List<NewSingers.Entry> l = x.getValue();
            final Sorter.Plan p = x.getKey();
            java.util.Collections.sort(l, new java.util.Comparator<NewSingers.Entry>() {
                @Override public int compare(NewSingers.Entry q, NewSingers.Entry w) { return order(p, q) - order(p, w); }
            });
            to.put(p, l.get(0));
            if (l.size() > 1) ask.add(p);
        }
        choose(ask, 0, m, to);
    }

    private static int order(Sorter.Plan p, NewSingers.Entry e) {
        for (int i = 0; i < p.picks.size(); i++) if (e.spellings.contains(p.picks.get(i).name)) return i;
        return 99;
    }

    private void choose(final List<Sorter.Plan> ask, final int i, final Map<Sorter.Plan, List<NewSingers.Entry>> m, final Map<Sorter.Plan, NewSingers.Entry> to) {
        if (i >= ask.size()) { move(to); return; }
        final Sorter.Plan p = ask.get(i);
        Sheet h = new Sheet(a, s(R.string.ch_title), U.iso(p.song.base()) + (ask.size() > 1 ? "\n" + s(R.string.ch_left, i + 1, ask.size()) : ""));
        boolean first = true;
        for (final NewSingers.Entry e : m.get(p)) {
            h.option(s(R.string.d_folder, U.iso(e.name)), first ? s(R.string.ch_first) : null, first, new Runnable() { @Override public void run() { to.put(p, e); choose(ask, i + 1, m, to); } });
            first = false;
        }
        h.button(s(R.string.ch_all_first), 1, new Runnable() { @Override public void run() { move(to); } });
        h.show();
    }

    private void move(Map<Sorter.Plan, NewSingers.Entry> to) {
        File root = prefs.dir(Prefs.SINGERS);
        List<Moves.Item> l = new ArrayList<>();
        for (Map.Entry<Sorter.Plan, NewSingers.Entry> x : to.entrySet()) {
            NewSingers.Entry e = x.getValue();
            File d = e.singer != null ? e.singer.dir : new File(root, Ops.safeName(e.name));
            // כתיבים שאוחדו או שם שנערך נזכרים, כדי שהסידור הבא יזהה אותם
            for (String n : e.spellings) if (!com.musicpilot.app.core.Text.norm(n).equals(com.musicpilot.app.core.Text.norm(d.getName()))) App.get().prefs.alias(n, d.getName());
            l.add(new Moves.Item(x.getKey().song.file, new File(d, x.getKey().song.name())));
        }
        Moves.run(a, "new", l, new Moves.After() { @Override public void done() { all = null; build(); scan(); } });
    }

    @Override public boolean back() {
        if (all == null) return false;
        all = null;
        build();
        return true;
    }
}
