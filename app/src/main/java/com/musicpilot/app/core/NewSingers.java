package com.musicpilot.app.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** זמרים שהצטברו בתיקייה הייעודית ועדיין אין להם תיקייה משלהם. */
public final class NewSingers {
    private NewSingers() {}

    public static final class Entry {
        /** שם התיקייה המוצע, ניתן לעריכה. */
        public String name;
        public final List<String> spellings = new ArrayList<>();
        public final List<Sorter.Plan> songs = new ArrayList<>();
        /** כבר יש לו תיקייה, רק צריך להעביר. */
        public SingerIndex.Singer singer;
        /** כתיב קרוב של זמר אחר ברשימה; האיחוד מחכה לאישור. */
        public Entry similar;
        public boolean selected;
    }

    public static List<Entry> list(List<Sorter.Plan> plans, Set<String> ignored) {
        List<Entry> all = new ArrayList<>();
        for (Sorter.Plan p : plans) for (Sorter.Pick k : p.picks) {
            if (k.singer != null && k.score < SingerIndex.SURE) continue;
            if (ignored.contains(Text.norm(k.name))) continue;
            Entry e = null;
            for (Entry x : all) if (k.singer != null ? x.singer == k.singer : x.singer == null
                    && Text.norm(x.name).replace(" ", "").equals(Text.norm(k.name).replace(" ", ""))) { e = x; break; }
            if (e == null) {
                e = new Entry();
                e.name = k.name;
                e.singer = k.singer;
                all.add(e);
            }
            if (!e.spellings.contains(k.name)) e.spellings.add(k.name);
            if (!e.songs.contains(p)) e.songs.add(p);
        }
        Collections.sort(all, new Comparator<Entry>() {
            @Override public int compare(Entry a, Entry b) {
                if ((a.singer != null) != (b.singer != null)) return a.singer != null ? -1 : 1;
                return b.songs.size() - a.songs.size();
            }
        });
        for (int i = 0; i < all.size(); i++) for (int j = 0; j < i; j++) {
            Entry a = all.get(i), b = all.get(j);
            if (a.singer == null && b.similar == null && Sorter.sameName(a.name, b.name)) { a.similar = b; break; }
        }
        return all;
    }

    /** מאחד את e לתוך הזמר הדומה לו. */
    public static void merge(List<Entry> all, Entry e) {
        Entry t = e.similar;
        if (t == null) return;
        for (Sorter.Plan p : e.songs) if (!t.songs.contains(p)) t.songs.add(p);
        t.spellings.addAll(e.spellings);
        all.remove(e);
        for (Entry x : all) if (x.similar == e) x.similar = t;
    }
}
