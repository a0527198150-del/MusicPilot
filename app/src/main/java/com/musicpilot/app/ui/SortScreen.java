package com.musicpilot.app.ui;

import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import com.musicpilot.app.core.SingerIndex;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.Sorter;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** סידור לזמרים. */
final class SortScreen extends Screen {
    List<Sorter.Plan> plans;
    private SingerIndex index;
    private Sorter sorter;
    private int filter;
    private List<Sorter.Plan> shown = new ArrayList<>();
    private Rows.Adapter adapter;
    private android.widget.TextView go;
    private int at, top;
    private ListView view;

    @Override protected void build() { if (plans == null) setup(); else list(); }

    private void setup() {
        LinearLayout p = page(s(R.string.t_sort)), c = U.col(a);
        c.addView(U.head(a, R.string.h_folders));
        LinearLayout k = U.card(a);
        k.addView(folderRow(R.string.f_source, Prefs.SOURCE, rebuild));
        k.addView(U.divider(a));
        k.addView(folderRow(R.string.f_singers, Prefs.SINGERS, rebuild));
        k.addView(U.divider(a));
        k.addView(folderRow(R.string.f_other, Prefs.OTHER, rebuild));
        c.addView(k, U.gap(U.full(), 14, 0, 14, 0));
        LinearLayout o = U.card(a);
        o.addView(U.toggle(a, R.string.o_sub, R.string.o_sub_text, prefs.sub(), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { prefs.set("sub", on); }
        }));
        c.addView(o, U.gap(U.full(), 14, 12, 14, 0));
        c.addView(U.text(a, s(R.string.sort_note), 13, U.text2), U.gap(U.full(), 20, 14, 20, 14));
        p.addView(U.scroll(c), rest());
        View b = U.button(a, s(R.string.scan), 0, click(new Runnable() { @Override public void run() { scan(); } }));
        U.enable(b, prefs.ready());
        bottom(b);
    }

    void scan() {
        final List<Sorter.Plan> out = new ArrayList<>();
        final SingerIndex[] ix = new SingerIndex[1];
        final Sorter[] so = new Sorter[1];
        final boolean loose = prefs.on("check_unsure", false);
        Work.start(new Work.Job() {
            @Override protected void run() {
                File singers = prefs.dir(Prefs.SINGERS), other = prefs.dir(Prefs.OTHER);
                List<Song> l = Library.read(this, prefs.dir(Prefs.SOURCE), prefs.sub(), singers, other);
                stage(R.string.w_match, l.size());
                ix[0] = Library.index();
                so[0] = Library.sorter(ix[0]);
                for (Song x : l) {
                    if (stopped()) return;
                    Sorter.Plan p = so[0].plan(x);
                    if (loose && p.unsure) p.selected = true;
                    // שיר שכבר נמצא ביעד שלו לא צריך כלום
                    if (p.dest == null || !p.dest.equals(x.file.getParentFile())) out.add(p);
                    step();
                }
            }
            @Override protected void done(boolean canceled, Throwable e) {
                if (canceled) return;
                if (e != null) { Sheet.info(a, s(R.string.failed), Moves.why(a, e)); return; }
                index = ix[0];
                sorter = so[0];
                plans = out;
                filter = 0;
                at = top = 0;
                build();
            }
        });
    }

    private boolean in(Sorter.Plan p, int f) {
        switch (f) {
            case 1: return p.kind == Sorter.Kind.FOLDER && !p.unsure;
            case 2: return p.kind == Sorter.Kind.CHOOSE && !p.decided;
            case 3: return p.unsure && p.kind != Sorter.Kind.UNKNOWN;
            case 4: return p.kind == Sorter.Kind.NO_FOLDER && !p.unsure;
            case 5: return p.kind == Sorter.Kind.UNKNOWN;
            default: return true;
        }
    }

    private void list() {
        LinearLayout p = page(s(R.string.t_sort));
        if (plans.isEmpty()) { p.addView(empty(R.drawable.ic_check, s(R.string.sort_none), s(R.string.sort_none_sub), null), rest()); return; }
        bar.addView(U.iconButton(a, R.drawable.ic_more, R.string.more, click(new Runnable() { @Override public void run() { menu(); } })));
        int[] n = new int[6];
        for (Sorter.Plan x : plans) for (int f = 0; f < 6; f++) if (in(x, f)) n[f]++;
        int[] names = {R.string.c_all, R.string.c_folder, R.string.c_choose, R.string.c_unsure, R.string.c_other, R.string.c_unknown};
        String[] c = new String[6];
        for (int f = 0; f < 6; f++) c[f] = f > 0 && n[f] == 0 ? null : s(names[f]) + " " + n[f];
        if (c[filter] == null) filter = 0;
        p.addView(U.chips(a, c, filter, new U.Pick() { @Override public void pick(int i) { filter = i; at = top = 0; build(); } }), U.full());
        shown = new ArrayList<>();
        for (Sorter.Plan x : plans) if (in(x, filter)) shown.add(x);
        view = Rows.list(a);
        adapter = new Rows.Adapter() {
            @Override public int getCount() { return shown.size(); }
            @Override protected View row(int i, View old) { return SortScreen.this.row(shown.get(i), old); }
        };
        view.setAdapter(adapter);
        view.setSelectionFromTop(at, top);
        p.addView(view, rest());
        go = U.button(a, "", 0, click(new Runnable() { @Override public void run() { apply(); } }));
        bottom(go);
        count();
    }

    private void count() {
        int k = 0;
        for (Sorter.Plan x : plans) if (x.selected && x.dest != null) k++;
        go.setText(k == 0 ? s(R.string.nothing_marked) : s(R.string.move_n, U.songs(a, k)));
        U.enable(go, k > 0);
    }

    private void refresh() {
        if (view != null && view.getChildCount() > 0) { at = view.getFirstVisiblePosition(); top = view.getChildAt(0).getTop(); }
        build();
    }

    String dest(Sorter.Plan p) {
        if (p.dest == null) return s(R.string.d_stay);
        if (p.chosen != null && p.chosen.singer != null) return s(R.string.d_folder, U.iso(p.dest.getName()));
        return s(R.string.d_other, U.iso(p.dest.getName()));
    }

    /** לפי מה זוהה. */
    String why(Sorter.Plan p) {
        if (p.picks.isEmpty()) return s(R.string.y_none);
        Sorter.Pick k = p.chosen;
        String t;
        switch (k.src) {
            case MANUAL: return s(R.string.y_manual);
            case FIX: return s(R.string.y_fix);
            case TAG: t = s(R.string.y_tag); break;
            case TITLE: t = s(R.string.y_title); break;
            default: t = s(R.string.y_name);
        }
        switch (k.how) {
            case SPELLING: t += s(R.string.y_spelling, U.iso(k.raw)); break;
            case TRANSLIT: t += s(R.string.y_translit, U.iso(k.raw)); break;
            case PARTIAL: t += s(R.string.y_partial, U.iso(k.raw)); break;
            case INSIDE: if (k.score < SingerIndex.SURE) t += s(R.string.y_word); break;
            case ALIAS: t += s(R.string.y_alias); break;
            default:
        }
        return t;
    }

    private View row(final Sorter.Plan p, View old) {
        final Rows.SongRow r = old != null ? (Rows.SongRow) old : new Rows.SongRow(a);
        r.a.setText(p.song.base());
        r.b.setText(dest(p));
        r.b.setTextColor(p.dest == null ? U.text2 : U.accent);
        r.c.setText(why(p));
        if (p.kind == Sorter.Kind.CHOOSE && !p.decided) r.pill(s(R.string.p_singers, p.withFolder().size()), U.tint, U.onTint);
        else if (p.kind == Sorter.Kind.UNKNOWN) r.pill(s(R.string.p_unknown), U.surface2, U.text2);
        else r.pill(p.unsure ? s(R.string.p_unsure) : null, U.warnBg, U.warn);
        r.check(p.selected, p.dest != null, new View.OnClickListener() {
            @Override public void onClick(View v) { p.selected = r.check.isChecked(); count(); }
        });
        r.setOnClickListener(click(new Runnable() { @Override public void run() { open(p); } }));
        return r;
    }

    private void menu() {
        Sheet h = new Sheet(a, s(R.string.more), null);
        h.option(s(R.string.mark_all), null, false, new Runnable() { @Override public void run() { mark(true); } });
        h.option(s(R.string.mark_none), null, false, new Runnable() { @Override public void run() { mark(false); } });
        h.option(s(R.string.rescan), null, false, new Runnable() { @Override public void run() { scan(); } });
        h.option(s(R.string.h_folders), null, false, new Runnable() { @Override public void run() { plans = null; build(); } });
        h.show();
    }

    private void mark(boolean on) { for (Sorter.Plan p : shown) p.selected = on && p.dest != null; refresh(); }

    /** פרטי שיר ושינוי יעד. */
    private void open(final Sorter.Plan p) {
        final Song x = p.song;
        StringBuilder b = new StringBuilder();
        if (x.tags.artist != null) b.append(s(R.string.i_artist, U.iso(com.musicpilot.app.core.Mojibake.repair(x.tags.artist)))).append('\n');
        if (x.tags.title != null) b.append(s(R.string.i_title, U.iso(com.musicpilot.app.core.Mojibake.repair(x.tags.title)))).append('\n');
        b.append(why(p));
        Sheet h = new Sheet(a, U.iso(x.base()), b);
        h.body.addView(play(x.file), U.gap(U.lp(-2, -2), 20, 2, 20, 6));
        for (final Sorter.Pick k : p.picks)
            h.option(k.singer != null ? s(R.string.d_folder, U.iso(k.name)) : U.iso(k.name), k.singer == null ? s(R.string.no_own_folder) : null, p.chosen == k, new Runnable() {
                @Override public void run() { sorter.choose(p, k); refresh(); }
            });
        h.option(s(R.string.other_singer), null, false, new Runnable() { @Override public void run() { singer(p); } });
        if (!p.picks.isEmpty() && p.dest != null && p.chosen.singer != null) h.option(s(R.string.to_other), null, false, new Runnable() {
            @Override public void run() { p.dest = prefs.dir(Prefs.OTHER); p.chosen = sorter.manual("\u200B"); p.unsure = false; p.selected = p.decided = true; refresh(); }
        });
        h.option(s(R.string.stay), null, false, new Runnable() { @Override public void run() { p.selected = false; refresh(); } });
        h.onCancel = new Runnable() { @Override public void run() { Preview.stop(); } };
        h.show();
    }

    View play(final File f) {
        final android.widget.TextView[] t = new android.widget.TextView[1];
        t[0] = U.button(a, s(R.string.play), 1, new View.OnClickListener() {
            @Override public void onClick(View v) { boolean on = Preview.playing(f); Preview.toggle(f); t[0].setText(s(on ? R.string.play : R.string.pause)); }
        });
        return t[0];
    }

    private void singer(final Sorter.Plan p) {
        List<String> names = new ArrayList<>();
        for (SingerIndex.Singer x : index.all) names.add(x.name);
        a.push(new SingerPicker(names, new Sheet.Text() { @Override public void text(final String name) { chosen(p, name); } }));
    }

    private void chosen(final Sorter.Plan p, final String name) {
        final Sorter.Pick was = p.picks.size() == 1 ? p.picks.get(0) : null;
        Sorter.Pick k = sorter.manual(name);
        p.picks.clear();
        p.picks.add(k);
        sorter.choose(p, k);
        final String who = k.name;
        if (was != null && was.src != Sorter.Src.MANUAL && was.src != Sorter.Src.FIX && !com.musicpilot.app.core.Text.norm(was.raw).equals(com.musicpilot.app.core.Text.norm(who))) {
            Sheet h = new Sheet(a, s(R.string.learn_q, U.iso(was.raw), U.iso(who)), s(R.string.learn_text));
            h.button(s(R.string.learn_all), 0, new Runnable() {
                @Override public void run() { prefs.alias(was.raw, who); index.alias(was.raw, who); replan(); }
            });
            h.button(s(R.string.learn_one), 1, new Runnable() { @Override public void run() { prefs.fix(Sorter.fixKey(p.song), who); refresh(); } });
            h.show();
        } else prefs.fix(Sorter.fixKey(p.song), who);
        refresh();
    }

    private void replan() {
        for (int i = 0; i < plans.size(); i++) if (!plans.get(i).decided) plans.set(i, sorter.plan(plans.get(i).song));
        refresh();
    }

    // ---------- ביצוע ----------

    private void apply() {
        List<Sorter.Plan> ask = new ArrayList<>();
        for (Sorter.Plan p : plans) if (p.selected && p.kind == Sorter.Kind.CHOOSE && !p.decided) ask.add(p);
        choose(ask, 0);
    }

    /** דיאלוג לשיר שיש לכמה מהזמרים שלו תיקייה; הראשון מסומן. */
    private void choose(final List<Sorter.Plan> ask, final int at) {
        if (at >= ask.size()) { move(); return; }
        final Sorter.Plan p = ask.get(at);
        final Runnable next = new Runnable() { @Override public void run() { choose(ask, at + 1); } };
        Sheet h = new Sheet(a, s(R.string.ch_title), U.iso(p.song.base()) + (ask.size() > 1 ? "\n" + s(R.string.ch_left, at + 1, ask.size()) : ""));
        final List<Sorter.Pick> f = p.withFolder();
        for (int i = 0; i < f.size(); i++) {
            final Sorter.Pick k = f.get(i);
            h.option(s(R.string.d_folder, U.iso(k.name)), i == 0 ? s(R.string.ch_first) : null, i == 0, new Runnable() { @Override public void run() { sorter.choose(p, k); next.run(); } });
        }
        h.option(s(R.string.stay), null, false, new Runnable() { @Override public void run() { p.selected = false; next.run(); } });
        h.button(s(R.string.ch_all_first), 1, new Runnable() {
            @Override public void run() { for (int i = at; i < ask.size(); i++) sorter.choose(ask.get(i), ask.get(i).withFolder().get(0)); move(); }
        });
        h.onCancel = new Runnable() { @Override public void run() { refresh(); } };
        h.show();
    }

    private void move() {
        List<Moves.Item> l = new ArrayList<>();
        for (Sorter.Plan p : plans) if (p.selected && p.dest != null) l.add(new Moves.Item(p.song.file, new File(p.dest, p.song.name())));
        Moves.run(a, "sort", l, new Moves.After() { @Override public void done() { plans = null; build(); scan(); } });
    }

    @Override public boolean back() {
        Preview.stop();
        if (plans == null) return false;
        plans = null;
        build();
        return true;
    }

    @Override public void closed() { Preview.stop(); }
}
