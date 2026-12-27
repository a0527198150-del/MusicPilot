package com.musicpilot.app.ui;

import android.view.View;
import android.widget.CheckBox;
import com.musicpilot.app.App;
import com.musicpilot.app.R;
import com.musicpilot.app.core.Ops;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.TagIO;
import com.musicpilot.app.core.Tags;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** ביצוע של שינויים בכמה קבצים: שאלות על שמות כפולים, התקדמות וסיכום עם ביטול. משותף לכל הכלים. */
final class Moves {
    static final class Item {
        final File src;
        /** null: לסל. */
        File dst;
        Tags tags;
        /** הקיים ביעד יועבר לסל לפני ההעברה. */
        boolean replace;
        /** עותקים שאחד מהם חייב להיות קיים לפני שהקובץ הזה עובר לסל. */
        List<Song> guard;
        boolean skip;

        Item(File src, File dst) { this.src = src; this.dst = dst; }
    }

    interface After { void done(); }

    private final MainActivity a;
    private final String kind;
    private final List<Item> items;
    private final After after;
    private final List<Item> clash = new ArrayList<>();
    private final Set<String> taken = new HashSet<>(), replaced = new HashSet<>();

    private Moves(MainActivity a, String kind, List<Item> items, After after) { this.a = a; this.kind = kind; this.items = items; this.after = after; }

    /** @param after נקרא כשהמשתמש סיים עם מסך הסיכום (גם אם ביטל) */
    static void run(MainActivity a, String kind, List<Item> items, After after) {
        Preview.stop();
        Moves m = new Moves(a, kind, items, after);
        for (Item i : items) {
            if (i.dst == null || i.dst.getPath().equalsIgnoreCase(i.src.getPath())) continue;
            if (i.dst.exists() || !m.taken.add(i.dst.getPath().toLowerCase(Locale.ROOT))) m.clash.add(i);
        }
        m.ask(0);
    }

    private File free(File f) {
        String n = f.getName(), b = com.musicpilot.app.core.NameParser.stripExt(n), e = n.substring(b.length());
        for (int k = 2; ; k++) {
            File x = new File(f.getParentFile(), b + " (" + k + ")" + e);
            if (!x.exists() && taken.add(x.getPath().toLowerCase(Locale.ROOT))) return x;
        }
    }

    /** אפשר להחליף קובץ קיים פעם אחת בלבד: אחר כך יושב שם שיר שגם הוא נבחר להעברה. */
    private boolean replaceable(Item i) { return i.dst.exists() && !replaced.contains(i.dst.getPath().toLowerCase(Locale.ROOT)); }

    private void solve(Item i, int how) {
        if (how == 2 && !replaceable(i)) how = 0;
        if (how == 2) replaced.add(i.dst.getPath().toLowerCase(Locale.ROOT));
        if (how == 0) i.dst = free(i.dst);
        else if (how == 1) i.skip = true;
        else i.replace = true;
    }

    private static boolean alive(List<Song> l) {
        for (Song s : l) if (s.file.length() == s.size && s.size > 0) return true;
        return false;
    }

    private String about(File f) {
        Song s = TagIO.read(f);
        return U.ltr(s.audio.bitrate / 1000 + "kbps") + " · " + U.size(a, s.size) + " · " + U.ltr(U.time(s.audio.duration));
    }

    private void ask(final int at) {
        if (at >= clash.size()) { go(); return; }
        final Item i = clash.get(at);
        final boolean real = replaceable(i);
        final Sheet s = new Sheet(a, a.getString(R.string.clash_title), a.getString(R.string.clash_text, U.iso(i.dst.getName()), U.iso(i.dst.getParentFile().getName())));
        if (real) {
            s.body.addView(U.item(a, a.getString(R.string.clash_there), about(i.dst), null, null));
            s.body.addView(U.item(a, a.getString(R.string.clash_new), about(i.src), null, null));
        }
        final CheckBox all = U.check(a);
        all.setText(a.getString(R.string.clash_all, clash.size() - at - 1));
        all.setTextColor(U.text);
        all.setTextSize(14);
        final int[] opts = real ? new int[]{R.string.clash_both, R.string.clash_skip, R.string.clash_replace} : new int[]{R.string.clash_both, R.string.clash_skip};
        for (int k = 0; k < opts.length; k++) {
            final int how = k;
            s.option(a.getString(opts[k]), k == 2 ? a.getString(R.string.clash_replace_sub) : null, false, new Runnable() {
                @Override public void run() {
                    solve(i, how);
                    int n = at + 1;
                    if (all.isChecked()) for (; n < clash.size(); n++) solve(clash.get(n), how);
                    ask(n);
                }
            });
        }
        if (at + 1 < clash.size()) s.body.addView(all, U.gap(U.full(), 16, 6, 16, 0));
        s.button(a.getString(R.string.cancel_all), 1, null).show();
    }

    static String why(MainActivity a, Throwable e) {
        if (e instanceof Ops.Failed) switch (((Ops.Failed) e).why) {
            case EXISTS: return a.getString(R.string.e_exists);
            case NO_SPACE: return a.getString(R.string.e_space);
            case GONE: return a.getString(R.string.e_gone);
            case DENIED: return a.getString(R.string.e_denied);
            case FORMAT: return a.getString(R.string.e_format);
            case VERIFY: return a.getString(R.string.e_verify);
        }
        return a.getString(R.string.e_io);
    }

    private void go() {
        final int[] ok = {0};
        final long[] bytes = {0};
        final Ops.Batch[] b = {null};
        final List<String> bad = new ArrayList<>();
        final int skipped;
        int k = 0;
        for (Item i : items) if (i.skip) k++;
        skipped = k;
        Work.start(new Work.Job() {
            @Override protected void run() throws Exception {
                Ops o = App.get().ops();
                b[0] = o.begin(kind);
                stage(kind.equals("tags") ? R.string.w_tags : kind.equals("delete") || kind.equals("dups") ? R.string.w_trash : R.string.w_move, items.size());
                for (Item i : items) {
                    if (stopped()) break;
                    step();
                    if (i.skip) continue;
                    try {
                        long z = i.src.length();
                        if (i.dst == null && i.tags == null) {
                            if (i.guard != null && !alive(i.guard)) { bad.add(U.iso(i.src.getName()) + "\n" + a.getString(R.string.e_last)); continue; }
                            o.trash(b[0], i.src);
                        }
                        else {
                            if (i.tags != null) o.tags(b[0], i.src, i.tags);
                            if (i.dst != null) {
                                o.mkdir(b[0], i.dst.getParentFile());
                                if (i.replace && i.dst.exists()) o.replace(b[0], i.src, i.dst); else o.move(b[0], i.src, i.dst);
                            }
                        }
                        ok[0]++;
                        bytes[0] += z;
                    } catch (java.io.IOException e) {
                        bad.add(U.iso(i.src.getName()) + "\n" + why(a, e));
                        // אין מקום: גם הבאים ייכשלו
                        if (e instanceof Ops.Failed && ((Ops.Failed) e).why == Ops.Why.NO_SPACE) break;
                    }
                }
            }
            @Override protected void done(boolean canceled, Throwable err) {
                if (err != null) { Sheet.info(a, a.getString(R.string.failed), why(a, err)); return; }
                a.push(new ResultScreen(kind, ok[0], bytes[0], skipped, canceled, bad, b[0], after));
            }
        });
    }

    /** סיכום: מה נעשה, מה לא ולמה, וביטול במקום. */
    static final class ResultScreen extends Screen {
        private final String kind;
        private final int ok, skipped;
        private final long bytes;
        private final boolean canceled;
        private final List<String> bad;
        private final Ops.Batch batch;
        private final After after;
        private String undone;

        ResultScreen(String kind, int ok, long bytes, int skipped, boolean canceled, List<String> bad, Ops.Batch b, After after) {
            this.kind = kind; this.ok = ok; this.bytes = bytes; this.skipped = skipped; this.canceled = canceled; this.bad = bad; batch = b; this.after = after;
        }

        @Override protected void build() {
            boolean del = kind.equals("delete") || kind.equals("dups");
            android.widget.LinearLayout p = page(s(R.string.done_title));
            android.widget.LinearLayout c = U.col(a);
            U.pad(c, 20, 12);
            c.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            android.widget.FrameLayout t = U.iconTile(a, undone != null ? R.drawable.ic_undo : R.drawable.ic_check);
            c.addView(t, U.gap(U.lp(U.dp(64), U.dp(64)), 0, 18, 0, 14));
            c.addView(center(U.bold(a, undone != null ? undone : s(kind.equals("tags") ? R.string.done_tags : del ? R.string.done_trash : R.string.done_move, U.songs(a, ok)), 20, U.text)), U.full());
            if (undone == null && del && ok > 0) c.addView(center(U.text(a, s(R.string.done_trash_sub, U.size(a, bytes)), 14, U.text2)), U.gap(U.full(), 0, 8, 0, 0));
            if (canceled && undone == null) c.addView(center(U.text(a, s(R.string.done_stopped), 14, U.text2)), U.gap(U.full(), 0, 8, 0, 0));
            if (skipped > 0 && undone == null) c.addView(center(U.text(a, s(R.string.done_skipped, U.songs(a, skipped)), 14, U.text2)), U.gap(U.full(), 0, 8, 0, 0));
            if (!bad.isEmpty()) {
                android.widget.LinearLayout k = U.card(a);
                U.pad(k, 16, 14);
                k.addView(U.bold(a, s(R.string.done_bad, U.songs(a, bad.size())), 14, U.bad));
                for (int i = 0; i < Math.min(bad.size(), 60); i++) k.addView(U.text(a, bad.get(i), 13, U.text), U.gap(U.full(), 0, 10, 0, 0));
                c.addView(k, U.gap(U.full(), 0, 20, 0, 0));
            }
            p.addView(U.scroll(c), rest());
            View fin = U.button(a, s(R.string.finish), 0, click(new Runnable() { @Override public void run() { a.onBackPressed(); } }));
            if (undone == null && batch.live() > 0) bottom(fin, U.button(a, s(R.string.undo), 1, click(new Runnable() { @Override public void run() { undo(); } })));
            else bottom(fin);
        }

        private static android.widget.TextView center(android.widget.TextView t) { U.center(t); return t; }

        private void undo() {
            HistoryScreen.undo(a, batch, new HistoryScreen.Undone() {
                @Override public void text(String t) { undone = t; bad.clear(); build(); }
            });
        }

        @Override public boolean back() { a.pop(); after.done(); return true; }
    }
}
