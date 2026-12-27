package com.musicpilot.app.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.musicpilot.app.App;
import com.musicpilot.app.R;
import com.musicpilot.app.Storage;
import com.musicpilot.app.core.Ops;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class TrashScreen extends Screen {
    private List<Ops.Op> list = new ArrayList<>();

    @Override protected void build() {
        LinearLayout p = page(s(R.string.trash));
        try { list = App.get().ops().trashed(); } catch (IOException e) { list = new ArrayList<>(); }
        if (list.isEmpty()) { p.addView(empty(R.drawable.ic_trash, s(R.string.trash_empty), s(R.string.trash_empty_sub), null), rest()); return; }
        long z = 0;
        for (Ops.Op o : list) z += o.size;
        ListView v = Rows.list(a);
        v.setAdapter(new Rows.Adapter() {
            @Override public int getCount() { return list.size(); }
            @Override protected View row(int i, View old) {
                final Ops.Op o = list.get(i);
                return U.item(a, U.iso(o.src.getName()), U.size(a, o.size) + " · " + U.iso(Storage.show(a, o.src.getParentFile())),
                        U.button(a, s(R.string.restore), 1, click(new Runnable() { @Override public void run() { each(java.util.Collections.singletonList(o), true); } })), null);
            }
        });
        p.addView(v, rest());
        final long size = z;
        bottom(U.button(a, s(R.string.trash_clear, U.size(a, z)), 2, click(new Runnable() {
            @Override public void run() {
                Sheet.confirm(a, s(R.string.trash_q), s(R.string.trash_q_text, U.songs(a, list.size()), U.size(a, size)), s(R.string.trash_yes), true, new Runnable() {
                    @Override public void run() { each(list, false); }
                });
            }
        })), U.button(a, s(R.string.restore_all), 1, click(new Runnable() { @Override public void run() { each(list, true); } })));
    }

    private void each(final List<Ops.Op> l, final boolean restore) {
        final int[] n = new int[2];
        Work.start(new Work.Job() {
            @Override protected void run() throws Exception {
                stage(restore ? R.string.w_undo : R.string.w_purge, l.size());
                Ops o = App.get().ops();
                for (Ops.Op x : l) { if (stopped()) return; n[(restore ? o.undo(x) : o.purge(x)) ? 0 : 1]++; step(); }
            }
            @Override protected void done(boolean c, Throwable e) {
                String t = s(restore ? R.string.undo_done : R.string.purged, U.songs(a, n[0]));
                if (n[1] > 0 && restore) t += "\n" + s(R.string.undo_bad, U.songs(a, n[1]));
                toast(t);
                build();
            }
        });
    }
}
