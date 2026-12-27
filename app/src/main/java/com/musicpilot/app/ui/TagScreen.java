package com.musicpilot.app.ui;

import android.text.SpannableStringBuilder;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import com.musicpilot.app.core.SingerIndex;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.TagFix;
import com.musicpilot.app.core.Tags;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** תיקון שמות ותגיות. */
final class TagScreen extends Screen {
    List<TagFix.Plan> plans;
    private TagFix fix;
    private List<TagFix.Plan> shown = new ArrayList<>();
    private int filter = 1, at, top;
    private ListView view;
    private android.widget.TextView go;

    @Override protected void build() { if (plans == null) setup(); else list(); }

    private void setup() {
        if (prefs.dir(Prefs.TAG_DIR) == null && prefs.ok(Prefs.SOURCE)) prefs.dir(Prefs.TAG_DIR, prefs.dir(Prefs.SOURCE));
        LinearLayout p = page(s(R.string.t_tags)), c = U.col(a);
        c.addView(U.head(a, R.string.h_folder));
        LinearLayout k = U.card(a);
        k.addView(folderRow(R.string.f_tags, Prefs.TAG_DIR, rebuild));
        k.addView(U.divider(a));
        k.addView(U.toggle(a, R.string.o_sub, 0, prefs.on("tag_sub", true), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { prefs.set("tag_sub", on); }
        }));
        c.addView(k, U.gap(U.full(), 14, 0, 14, 0));
        c.addView(U.head(a, R.string.h_fix));
        c.addView(options(this), U.gap(U.full(), 14, 0, 14, 0));
        c.addView(U.text(a, s(R.string.tag_note), 13, U.text2), U.gap(U.full(), 20, 14, 20, 14));
        p.addView(U.scroll(c), rest());
        View b = U.button(a, s(R.string.scan), 0, click(new Runnable() { @Override public void run() { scan(); } }));
        U.enable(b, prefs.ok(Prefs.TAG_DIR));
        bottom(b);
    }

    private static final int[][] FIX = {{TagFix.ENCODING, R.string.x_enc, R.string.x_enc_sub}, {TagFix.CLEAN, R.string.x_clean, R.string.x_clean_sub},
            {TagFix.FILL, R.string.x_fill, R.string.x_fill_sub}, {TagFix.UNIFY, R.string.x_unify, R.string.x_unify_sub}, {TagFix.RENAME, R.string.x_name, R.string.x_name_sub}};

    /** משותף למסך הזה ולהגדרות. */
    static LinearLayout options(final Screen z) {
        LinearLayout k = U.card(z.a);
        for (final int[] f : FIX) {
            k.addView(U.toggle(z.a, f[1], f[2], (z.prefs.fixOptions().does & f[0]) != 0, new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean on) { int d = z.prefs.fixOptions().does; z.prefs.set("fix_does", on ? d | f[0] : d & ~f[0]); }
            }));
            k.addView(U.divider(z.a));
        }
        k.addView(U.item(z.a, z.s(R.string.template), z.prefs.fixOptions().template, U.chevron(z.a), click(new Runnable() { @Override public void run() { template(z); } })));
        return k;
    }

    private static void template(final Screen z) {
        final String now = z.prefs.fixOptions().template;
        Sheet h = new Sheet(z.a, z.s(R.string.template), z.s(R.string.template_sub));
        for (final String t : TagFix.TEMPLATES) h.option(t, null, t.equals(now), new Runnable() { @Override public void run() { z.prefs.p.edit().putString("template", t).apply(); z.build(); } });
        h.option(z.s(R.string.template_own), null, false, new Runnable() { @Override public void run() {
            Sheet.input(z.a, z.s(R.string.template_own), z.s(R.string.template_own_sub), now, new Sheet.Text() { @Override public void text(String t) {
                if (!t.contains("{שיר}")) { z.toast(z.s(R.string.template_bad)); return; }
                z.prefs.p.edit().putString("template", t).apply();
                z.build();
            } });
        } });
        h.show();
    }

    void scan() {
        final List<TagFix.Plan> out = new ArrayList<>();
        final TagFix[] fx = new TagFix[1];
        Work.start(new Work.Job() {
            @Override protected void run() {
                List<Song> l = Library.read(this, prefs.dir(Prefs.TAG_DIR), prefs.on("tag_sub", true));
                stage(R.string.w_match, l.size());
                SingerIndex x = Library.index();
                fx[0] = new TagFix(prefs.fixOptions(), x, Library.sorter(x));
                for (Song q : l) { if (stopped()) return; out.add(fx[0].plan(q)); step(); }
            }
            @Override protected void done(boolean canceled, Throwable e) {
                if (canceled) return;
                if (e != null) { Sheet.info(a, s(R.string.failed), Moves.why(a, e)); return; }
                fix = fx[0];
                plans = out;
                filter = 1;
                at = top = 0;
                build();
            }
        });
    }

    private static boolean in(TagFix.Plan p, int f) { return f == 0 || (f == 1 ? p.any() && !p.unsure : f == 2 ? p.any() && p.unsure : !p.any()); }

    private void list() {
        LinearLayout p = page(s(R.string.t_tags));
        if (plans.isEmpty()) { p.addView(empty(R.drawable.ic_note, s(R.string.no_songs), s(R.string.no_songs_sub), null), rest()); return; }
        bar.addView(U.iconButton(a, R.drawable.ic_edit, R.string.edit_many, click(new Runnable() { @Override public void run() { many(); } })));
        bar.addView(U.iconButton(a, R.drawable.ic_more, R.string.more, click(new Runnable() { @Override public void run() { menu(); } })));
        int[] n = new int[4], names = {R.string.c_all, R.string.c_fix, R.string.c_check, R.string.c_fine};
        for (TagFix.Plan x : plans) for (int f = 0; f < 4; f++) if (in(x, f)) n[f]++;
        String[] c = new String[4];
        for (int f = 0; f < 4; f++) c[f] = f > 0 && n[f] == 0 ? null : s(names[f]) + " " + n[f];
        if (c[filter] == null) filter = 0;
        p.addView(U.chips(a, c, filter, new U.Pick() { @Override public void pick(int i) { filter = i; at = top = 0; build(); } }), U.full());
        shown = new ArrayList<>();
        for (TagFix.Plan x : plans) if (in(x, filter)) shown.add(x);
        view = Rows.list(a);
        view.setAdapter(new Rows.Adapter() {
            @Override public int getCount() { return shown.size(); }
            @Override protected View row(int i, View old) { return TagScreen.this.row(shown.get(i), old); }
        });
        view.setSelectionFromTop(at, top);
        p.addView(view, rest());
        go = U.button(a, "", 0, click(new Runnable() { @Override public void run() { apply(); } }));
        bottom(go);
        count();
    }

    void refresh() {
        if (view != null && view.getChildCount() > 0) { at = view.getFirstVisiblePosition(); top = view.getChildAt(0).getTop(); }
        build();
    }

    private void count() {
        int k = 0;
        for (TagFix.Plan x : plans) if (x.selected && x.any()) k++;
        go.setText(k == 0 ? s(R.string.nothing_fix) : s(R.string.fix_n, U.songs(a, k)));
        U.enable(go, k > 0);
    }

    /** מה משתנה, במשפט אחד: "זמר: X · שיר: Y". */
    private CharSequence changes(TagFix.Plan p) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        Tags c = p.change;
        if (c != null) {
            add(b, R.string.l_artist, c.artist);
            add(b, R.string.l_title, c.title);
            add(b, R.string.l_album, c.album);
            add(b, R.string.l_track, c.track);
            add(b, R.string.l_year, c.year);
            add(b, R.string.l_genre, c.genre);
            if (c.cover != null) add(b, R.string.l_cover, s(c.cover.length == 0 ? R.string.removed : R.string.changed));
        }
        return b;
    }

    private void add(SpannableStringBuilder b, int name, String v) {
        if (v == null) return;
        if (b.length() > 0) b.append(" · ");
        b.append(s(name)).append(": ").append(v.length() == 0 ? s(R.string.removed) : U.iso(v));
    }

    private View row(final TagFix.Plan p, View old) {
        final Rows.SongRow r = old != null ? (Rows.SongRow) old : new Rows.SongRow(a);
        r.a.setText(p.song.base());
        r.a.setTextColor(p.name != null ? U.text2 : U.text);
        CharSequence c = changes(p);
        if (p.name != null) {
            r.b.setVisibility(View.VISIBLE);
            r.b.setText(com.musicpilot.app.core.NameParser.stripExt(p.name));
            r.b.setTextColor(U.accent);
            r.c.setText(c.length() > 0 ? c : s(R.string.name_only));
        } else {
            r.b.setVisibility(View.VISIBLE);
            r.b.setTextColor(p.any() ? U.accent : U.text2);
            r.b.setText(p.any() ? c : s(R.string.fine));
            r.c.setText(p.any() ? s(R.string.tags_only) : p.song.tags.artist == null ? s(R.string.no_artist) : U.iso(p.song.tags.artist));
        }
        r.pill(p.unsure ? s(R.string.p_check) : (p.why & TagFix.ENCODING) != 0 ? s(R.string.p_enc) : p.tagsLocked ? s(R.string.p_locked) : null, p.unsure ? U.warnBg : U.tint, p.unsure ? U.warn : U.onTint);
        r.check(p.selected, true, new View.OnClickListener() { @Override public void onClick(View v) { p.selected = r.check.isChecked(); count(); } });
        r.setOnClickListener(click(new Runnable() { @Override public void run() {
            List<TagFix.Plan> l = new ArrayList<>();
            l.add(p);
            a.push(new EditScreen(l, back));
        } }));
        return r;
    }

    private final Runnable back = new Runnable() { @Override public void run() { refresh(); } };

    private void many() {
        List<TagFix.Plan> l = new ArrayList<>();
        for (TagFix.Plan x : plans) if (x.selected) l.add(x);
        if (l.size() < 2) { Sheet.info(a, s(R.string.edit_many), s(R.string.edit_many_how)); return; }
        a.push(new EditScreen(l, back));
    }

    private void menu() {
        Sheet h = new Sheet(a, s(R.string.more), null);
        h.option(s(R.string.mark_all), null, false, new Runnable() { @Override public void run() { for (TagFix.Plan p : shown) p.selected = true; refresh(); } });
        h.option(s(R.string.mark_none), null, false, new Runnable() { @Override public void run() { for (TagFix.Plan p : shown) p.selected = false; refresh(); } });
        h.option(s(R.string.change_opts), null, false, new Runnable() { @Override public void run() { plans = null; build(); } });
        h.show();
    }

    private void apply() {
        List<Moves.Item> l = new ArrayList<>();
        for (TagFix.Plan p : plans) {
            if (!p.selected || !p.any()) continue;
            Moves.Item i = new Moves.Item(p.song.file, p.name == null ? null : new File(p.song.file.getParentFile(), p.name));
            i.tags = p.change;
            l.add(i);
        }
        Moves.run(a, "tags", l, new Moves.After() { @Override public void done() { plans = null; build(); scan(); } });
    }

    @Override public boolean back() {
        Preview.stop();
        if (plans == null) return false;
        plans = null;
        build();
        return true;
    }
}
