package com.musicpilot.app.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.musicpilot.app.App;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import com.musicpilot.app.Storage;
import com.musicpilot.app.core.Ops;
import java.io.File;
import java.io.IOException;
import java.util.List;

public final class HomeScreen extends Screen {
    private TextView waiting, bin;

    @Override protected void build() {
        LinearLayout p = U.col(a);
        p.setPadding(0, a.insetTop, 0, a.insetBottom);

        LinearLayout h = U.row(a);
        h.setPaddingRelative(U.dp(16), U.dp(10), U.dp(6), U.dp(6));
        ImageView logo = new ImageView(a);
        logo.setImageResource(R.mipmap.ic_launcher);
        h.addView(logo, U.lp(U.dp(46), U.dp(46)));
        LinearLayout t = U.col(a);
        t.addView(U.bold(a, s(R.string.app_name), 21, U.text));
        t.addView(U.text(a, a.getResources().getConfiguration().screenWidthDp < 360 ? s(R.string.tagline).replace(". ", ".\n") : s(R.string.tagline), 12.5f, U.text2), U.gap(U.lp(-2, -2), 0, 3, 0, 0));
        h.addView(t, U.gap(U.grow(), 12, 0, 4, 0));
        h.addView(U.iconButton(a, R.drawable.ic_gear, R.string.settings, click(new Runnable() { @Override public void run() { a.push(new SettingsScreen()); } })));
        p.addView(h, U.full());

        LinearLayout c = U.col(a);
        U.pad(c, 14, 4);
        if (!prefs.ready()) {
            LinearLayout k = U.card(a);
            k.setBackground(U.press(U.box(U.tint, 18), 18));
            U.pad(k, 16, 14);
            k.addView(U.bold(a, s(R.string.setup_title), 15, U.onTint));
            k.addView(U.text(a, s(R.string.setup_text), 13, U.onTint), U.gap(U.full(), 0, 4, 0, 0));
            k.setOnClickListener(click(new Runnable() { @Override public void run() { a.push(new SortScreen()); } }));
            c.addView(k, U.gap(U.full(), 0, 0, 0, 8));
        }
        waiting = null;
        tool(c, R.drawable.ic_tag, R.string.t_tags, R.string.t_tags_sub, new Runnable() { @Override public void run() { a.push(new TagScreen()); } });
        TextView sub = tool(c, R.drawable.ic_sort, R.string.t_sort, R.string.t_sort_sub, new Runnable() { @Override public void run() { a.push(new SortScreen()); } });
        waiting = sub;
        tool(c, R.drawable.ic_singer, R.string.t_new, R.string.t_new_sub, new Runnable() { @Override public void run() { a.push(new NewSingersScreen()); } });
        tool(c, R.drawable.ic_mark, R.string.t_mark, R.string.t_mark_sub, new Runnable() { @Override public void run() { a.push(new MarkScreen()); } });
        tool(c, R.drawable.ic_dup, R.string.t_dup, R.string.t_dup_sub, new Runnable() { @Override public void run() { a.push(new DupScreen()); } });

        LinearLayout r = U.row(a);
        r.addView(small(R.drawable.ic_undo, s(R.string.history), new Runnable() { @Override public void run() { a.push(new HistoryScreen()); } }), U.gap(U.grow(), 0, 0, 4, 0));
        LinearLayout b = small(R.drawable.ic_trash, s(R.string.trash), new Runnable() { @Override public void run() { a.push(new TrashScreen()); } });
        bin = (TextView) b.getChildAt(1);
        r.addView(b, U.gap(U.grow(), 4, 0, 0, 0));
        c.addView(r, U.gap(U.full(), 0, 2, 0, 10));
        p.addView(U.scroll(c), rest());
        set(p);
        counts();
    }

    private TextView tool(LinearLayout to, int icon, int name, int sub, Runnable go) {
        LinearLayout r = U.row(a);
        r.setBackground(U.press(U.outline(U.surface, U.line, 18), 18));
        r.setPaddingRelative(U.dp(12), U.dp(10), U.dp(10), U.dp(10));
        r.setMinimumHeight(U.dp(66));
        r.addView(U.iconTile(a, icon));
        LinearLayout t = U.col(a);
        t.addView(U.bold(a, s(name), 16, U.text), U.full());
        TextView d = U.text(a, s(sub), 13, U.text2);
        t.addView(d, U.gap(U.full(), 0, 3, 0, 0));
        r.addView(t, U.gap(U.grow(), 12, 0, 6, 0));
        r.addView(U.chevron(a));
        r.setOnClickListener(click(go));
        U.role(r, "android.widget.Button");
        to.addView(r, U.gap(U.full(), 0, 0, 0, 8));
        return d;
    }

    private LinearLayout small(int icon, String name, Runnable go) {
        LinearLayout r = U.row(a);
        r.setGravity(Gravity.CENTER);
        r.setMinimumHeight(U.dp(48));
        r.setBackground(U.press(U.box(U.surface2, 14), 14));
        r.addView(U.icon(a, icon, U.text2), U.lp(U.dp(20), U.dp(20)));
        r.addView(U.one(U.bold(a, name, 13.5f, U.text)), U.gap(U.lp(-2, -2), 8, 0, 0, 0));
        r.setOnClickListener(click(go));
        U.role(r, "android.widget.Button");
        return r;
    }

    @Override public void resumed() { build(); }

    private void counts() {
        final File src = prefs.dir(Prefs.SOURCE);
        final boolean ready = prefs.ready(), sub = prefs.sub();
        final TextView w = waiting, b = bin;
        Runnable job = new Runnable() {
            @Override public void run() {
                final int n = ready ? Storage.songs(src, sub).size() : 0;
                long z = 0;
                int k = 0;
                try { for (Ops.Op o : App.get().ops().trashed()) { z += o.size; k++; } } catch (IOException e) { /* הסל יוצג ריק */ }
                final long size = z;
                final int items = k;
                // לא View.post: עד אנדרואיד 6 הוא הולך לאיבוד כשהוא נקרא מתהליכון רקע לפני שהמסך מוצג
                new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                    @Override public void run() {
                        if (n > 0) w.setText(s(R.string.waiting, U.songs(a, n)));
                        if (items > 0) b.setText(s(R.string.trash_n, U.size(a, size)));
                    }
                });
            }
        };
        if (Work.inline) job.run(); else new Thread(job).start();
    }

    /** ריקון אוטומטי של הסל, רק אם המשתמש הפעיל אותו. */
    static void maintenance() {
        final int days = App.get().prefs.num("trash_days", 0);
        if (days <= 0) return;
        Runnable r = new Runnable() {
            @Override public void run() {
                try {
                    Ops o = App.get().ops();
                    long old = System.currentTimeMillis() - days * 86400000L;
                    for (Ops.Batch b : o.history()) if (b.time < old) for (Ops.Op x : b.ops) if (x.type == Ops.TRASH) o.purge(x);
                } catch (IOException e) { /* בפעם הבאה */ }
            }
        };
        if (Work.inline) r.run(); else new Thread(r).start();
    }
}
