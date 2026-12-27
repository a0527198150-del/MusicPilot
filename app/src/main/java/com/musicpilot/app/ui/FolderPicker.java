package com.musicpilot.app.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.musicpilot.app.R;
import com.musicpilot.app.Storage;
import com.musicpilot.app.core.NameParser;
import com.musicpilot.app.core.Ops;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** בחירת תיקייה, או תמונה כש-images פעיל. */
final class FolderPicker extends Screen {
    interface Done { void picked(File f); }

    private final String label;
    private final Done done;
    private final boolean images;
    private File dir;
    private final List<File> items = new ArrayList<>();

    FolderPicker(String label, File start, Done d) { this(label, start, d, false); }

    FolderPicker(String label, File start, Done d, boolean images) {
        this.label = label;
        done = d;
        this.images = images;
        while (start != null && !start.isDirectory()) start = start.getParentFile();
        dir = start;
    }

    @Override protected void build() {
        final List<File> roots = Storage.roots(a);
        if (dir != null) {
            boolean in = false;
            for (File r : roots) if (dir.equals(r) || dir.getPath().startsWith(r.getPath() + "/")) in = true;
            if (!in) dir = null;
        }
        if (dir == null && roots.size() == 1) dir = roots.get(0);
        page(label);
        if (dir != null && !images) bar.addView(U.iconButton(a, R.drawable.ic_folder_new, R.string.new_folder, click(new Runnable() { @Override public void run() { create(); } })));
        LinearLayout page = (LinearLayout) root.getChildAt(0);
        items.clear();
        if (dir == null) items.addAll(roots);
        else {
            final boolean top = roots.contains(dir);
            android.widget.TextView path = U.text(a, Storage.show(a, dir), 13, U.text2);
            path.setPaddingRelative(U.dp(20), 0, U.dp(20), U.dp(10));
            page.addView(path, U.full());
            if (!top || roots.size() > 1) {
                View up = line(R.drawable.ic_up, s(R.string.up), null, new Runnable() { @Override public void run() { dir = top ? null : dir.getParentFile(); build(); } });
                page.addView(up, U.full());
            }
            File[] l = dir.listFiles();
            int n = 0;
            if (l != null) for (File f : l) if (f.isFile() && com.musicpilot.app.core.TagIO.isAudio(f.getName())) n++;
            if (n > 0 && !images) path.append(" · " + U.songs(a, n));
            if (l != null) for (File f : l) if (!f.getName().startsWith(".") && (f.isDirectory() || (images && isImage(f)))) items.add(f);
            Collections.sort(items, new Comparator<File>() {
                @Override public int compare(File x, File y) {
                    if (x.isDirectory() != y.isDirectory()) return x.isDirectory() ? -1 : 1;
                    return x.getName().compareToIgnoreCase(y.getName());
                }
            });
        }
        final boolean list = dir == null;
        ListView v = Rows.list(a);
        v.setAdapter(new Rows.Adapter() {
            @Override public int getCount() { return items.size(); }
            @Override protected View row(int i, View old) {
                final File f = items.get(i);
                return line(list ? (i == 0 ? R.drawable.ic_phone : R.drawable.ic_card) : f.isDirectory() ? R.drawable.ic_folder : R.drawable.ic_note,
                        list ? Storage.show(a, f) : f.getName(), list ? s(R.string.free, U.size(a, f.getUsableSpace())) : null, new Runnable() {
                    @Override public void run() {
                        if (f.isDirectory()) { dir = f; build(); } else { a.pop(); done.picked(f); }
                    }
                });
            }
        });
        page.addView(v, rest());
        if (dir != null && !images) bottom(U.button(a, s(R.string.choose_this, dir.equals(roots.get(0)) ? s(R.string.phone) : U.iso(dir.getName())), 0, click(new Runnable() {
            @Override public void run() { File d = dir; a.pop(); done.picked(d); }
        })));
    }

    private static boolean isImage(File f) { return Arrays.asList("jpg", "jpeg", "png", "webp").contains(NameParser.ext(f.getName())); }

    private View line(int icon, String name, String sub, Runnable go) {
        LinearLayout r = U.row(a);
        r.setMinimumHeight(U.dp(52));
        U.pad(r, 20, 6);
        r.addView(U.icon(a, icon, U.accent), U.lp(U.dp(24), U.dp(24)));
        LinearLayout t = U.col(a);
        t.addView(U.one(U.text(a, name, 15, U.text)), U.full());
        if (sub != null) t.addView(U.text(a, sub, 12, U.text2), U.gap(U.full(), 0, 3, 0, 0));
        r.addView(t, U.gap(U.grow(), 14, 0, 0, 0));
        r.setBackground(U.press(null, 0));
        r.setOnClickListener(click(go));
        return r;
    }

    private void create() {
        Sheet.input(a, s(R.string.new_folder), null, "", new Sheet.Text() {
            @Override public void text(String n) {
                File f = new File(dir, Ops.safeName(n));
                if (f.isDirectory() || f.mkdirs()) { dir = f; build(); } else toast(s(R.string.e_denied));
            }
        });
    }

    @Override public boolean back() {
        if (dir == null) return false;
        List<File> roots = Storage.roots(a);
        if (roots.contains(dir)) { if (roots.size() == 1) return false; dir = null; } else dir = dir.getParentFile();
        build();
        return true;
    }
}
