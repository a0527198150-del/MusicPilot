package com.musicpilot.app.ui;

import com.musicpilot.app.App;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import com.musicpilot.app.Storage;
import com.musicpilot.app.core.SingerIndex;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.Sorter;
import com.musicpilot.app.core.TagIO;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** קריאת שירים מהאחסון, מתוך עבודת רקע. */
final class Library {
    private Library() {}

    /** @param skip תיקיות שאין לסרוק בתוך dir (למשל תיקיית הזמרים כשהיא בתוך התיקייה המבולגנת) */
    static List<Song> read(Work.Job j, File dir, boolean sub, File... skip) {
        j.stage(R.string.w_list, 0);
        List<File> f = new ArrayList<>();
        for (File x : Storage.songs(dir, sub)) {
            boolean in = false;
            for (File k : skip) if (k != null && !k.equals(dir) && k.getPath().startsWith(dir.getPath() + "/") && x.getPath().startsWith(k.getPath() + "/")) in = true;
            if (!in) f.add(x);
        }
        java.util.Collections.sort(f, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) { int c = a.getName().compareToIgnoreCase(b.getName()); return c != 0 ? c : a.compareTo(b); }
        });
        return read(j, f);
    }

    static List<Song> read(Work.Job j, List<File> f) {
        j.stage(R.string.w_read, f.size());
        List<Song> l = new ArrayList<>(f.size());
        for (File x : f) { if (j.stopped()) break; l.add(TagIO.read(x)); j.step(); }
        return l;
    }

    static SingerIndex index() {
        Prefs p = App.get().prefs;
        return SingerIndex.of(p.dir(Prefs.SINGERS), p.aliases());
    }

    static Sorter sorter(SingerIndex x) {
        Prefs p = App.get().prefs;
        return new Sorter(x, p.dir(Prefs.OTHER), p.fixes(), p.artistFirst());
    }
}
