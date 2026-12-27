package com.musicpilot.app.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.musicpilot.app.App;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import java.io.File;

/** מסך אחד בתוך הפעילות היחידה. */
public abstract class Screen {
    public MainActivity a;
    public Prefs prefs;
    /** השורש; התוכן מתחלף בתוכו. */
    public FrameLayout root;
    private LinearLayout page;
    protected TextView title;
    protected LinearLayout bar;

    final void attach(MainActivity m) {
        a = m;
        prefs = App.get().prefs;
        root = new FrameLayout(m);
        root.setBackgroundColor(U.bg);
        root.setClickable(true);
        build();
    }

    /** בונה את המסך מחדש לפי המצב הנוכחי. */
    protected abstract void build();

    /** חזרה מתוך המסך; false סוגר אותו. */
    public boolean back() { return false; }
    /** המסך חזר להיות העליון. */
    public void resumed() {}
    public void closed() {}
    public void paused() {}

    protected String s(int id, Object... args) { return a.getString(id, args); }

    protected void set(View v) {
        root.removeAllViews();
        root.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    /** עמוד רגיל: שורת כותרת, תוכן, ואזור תחתון לכפתורים. */
    protected LinearLayout page(CharSequence t) {
        page = U.col(a);
        page.setPadding(0, a.insetTop, 0, a.insetBottom);
        bar = U.row(a);
        bar.setMinimumHeight(U.dp(56));
        bar.setPaddingRelative(U.dp(4), 0, U.dp(4), 0);
        bar.addView(U.iconButton(a, R.drawable.ic_back_rtl, R.string.back, new View.OnClickListener() {
            @Override public void onClick(View v) { a.onBackPressed(); }
        }));
        title = U.one(U.bold(a, t, 19, U.text));
        bar.addView(title, U.gap(U.grow(), 4, 0, 8, 0));
        page.addView(bar, U.full());
        set(page);
        return page;
    }

    protected LinearLayout.LayoutParams rest() { return new LinearLayout.LayoutParams(-1, 0, 1); }

    /** אזור תחתון קבוע. */
    protected LinearLayout bottom(View... v) {
        LinearLayout b = U.row(a);
        b.setBackgroundColor(U.surface);
        U.pad(b, 12, 10);
        for (int i = 0; i < v.length; i++) b.addView(v[i], U.gap(i == 0 ? U.grow() : U.lp(-2, -2), i == 0 ? 0 : 8, 0, 0, 0));
        LinearLayout w = U.col(a);
        View l = U.divider(a);
        ((LinearLayout.LayoutParams) l.getLayoutParams()).setMarginStart(0);
        w.addView(l);
        w.addView(b, U.full());
        page.addView(w, U.full());
        return b;
    }

    protected View empty(int icon, CharSequence head, CharSequence sub, View action) {
        LinearLayout c = U.col(a);
        c.setGravity(Gravity.CENTER);
        U.pad(c, 32, 24);
        c.addView(U.iconTile(a, icon));
        TextView h = U.bold(a, head, 18, U.text);
        U.center(h);
        c.addView(h, U.gap(U.full(), 0, 16, 0, 0));
        if (sub != null) {
            TextView t = U.text(a, sub, 14, U.text2);
            U.center(t);
            c.addView(t, U.gap(U.full(), 0, 8, 0, 0));
        }
        if (action != null) c.addView(action, U.gap(U.lp(-2, -2), 0, 20, 0, 0));
        return U.scroll(c);
    }

    protected void toast(String t) { android.widget.Toast.makeText(a, t, android.widget.Toast.LENGTH_LONG).show(); }

    // ---------- שורת תיקייה ----------

    protected LinearLayout folderRow(final int label, final String key, final Runnable then) {
        File f = prefs.dir(key);
        boolean ok = f != null && f.isDirectory();
        return U.item(a, s(label), ok ? com.musicpilot.app.Storage.show(a, f) : s(f == null ? R.string.folder_none : R.string.folder_gone),
                U.chevron(a), new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.push(new FolderPicker(s(label), prefs.dir(key), new FolderPicker.Done() {
                    @Override public void picked(File d) {
                        prefs.dir(key, d);
                        if (!com.musicpilot.app.Storage.writable(a, d)) Sheet.info(a, s(R.string.sd_title), s(R.string.sd_text));
                        then.run();
                    }
                }));
            }
        });
    }

    protected final Runnable rebuild = new Runnable() { @Override public void run() { build(); } };

    protected static View.OnClickListener click(final Runnable r) {
        return new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } };
    }
}
