package com.musicpilot.app.ui;

import android.text.format.DateUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.musicpilot.app.App;
import com.musicpilot.app.R;
import com.musicpilot.app.core.Ops;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class HistoryScreen extends Screen {
    interface Undone { void text(String t); }

    private List<Ops.Batch> list = new ArrayList<>();

    @Override protected void build() {
        LinearLayout p = page(s(R.string.history));
        try { list = App.get().ops().history(); } catch (IOException e) { list = new ArrayList<>(); }
        if (list.isEmpty()) { p.addView(empty(R.drawable.ic_undo, s(R.string.history_empty), s(R.string.history_empty_sub), null), rest()); return; }
        ListView v = Rows.list(a);
        v.setAdapter(new Rows.Adapter() {
            @Override public int getCount() { return list.size(); }
            @Override protected View row(int i, View old) {
                final Ops.Batch b = list.get(i);
                int live = b.live();
                String when = DateUtils.formatDateTime(a, b.time, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_ALL);
                View end = live > 0 ? U.button(a, s(R.string.undo), 1, click(new Runnable() { @Override public void run() { ask(b); } }))
                        : U.text(a, s(R.string.undone), 13, U.text2);
                return U.item(a, name(b), when + " · " + U.songs(a, b.total()), end, null);
            }
        });
        p.addView(v, rest());
    }

    private String name(Ops.Batch b) {
        return s(b.kind.equals("sort") ? R.string.t_sort : b.kind.equals("new") ? R.string.t_new : b.kind.equals("tags") ? R.string.t_tags
                : b.kind.equals("dups") ? R.string.t_dup : R.string.t_mark);
    }

    private void ask(final Ops.Batch b) {
        Sheet.confirm(a, s(R.string.undo_q), s(R.string.undo_text, name(b), U.songs(a, b.live())), s(R.string.undo_yes), false, new Runnable() {
            @Override public void run() { undo(a, b, new Undone() { @Override public void text(String t) { toast(t); build(); } }); }
        });
    }

    static void undo(final MainActivity a, final Ops.Batch b, final Undone u) {
        final int[] r = new int[2];
        Work.start(new Work.Job() {
            @Override protected void run() throws Exception {
                stage(R.string.w_undo, 0);
                int[] x = App.get().ops().undo(b);
                r[0] = x[0];
                r[1] = x[1];
            }
            @Override protected void done(boolean canceled, Throwable e) {
                if (e != null) Sheet.info(a, a.getString(R.string.failed), Moves.why(a, e));
                String t = a.getString(R.string.undo_done, U.songs(a, r[0]));
                if (r[1] > 0) t += "\n" + a.getString(R.string.undo_bad, U.songs(a, r[1]));
                u.text(t);
            }
        });
    }
}
