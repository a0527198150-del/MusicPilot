package com.musicpilot.app.core;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** החלטה לאיזו תיקייה שייך כל שיר, ולמה. */
public final class Sorter {
    public enum Kind { FOLDER, CHOOSE, NO_FOLDER, UNKNOWN }
    public enum Src { FIX, TAG, NAME, TITLE, MANUAL }

    public static final class Pick {
        public final String name;
        public final SingerIndex.Singer singer;
        public final int score;
        public final Src src;
        public final SingerIndex.How how;
        /** הכתיב כפי שהופיע בקובץ. */
        public final String raw;

        Pick(String name, SingerIndex.Singer s, int score, Src src, SingerIndex.How how, String raw) {
            this.name = name; singer = s; this.score = score; this.src = src; this.how = how; this.raw = raw;
        }
    }

    public static final class Plan {
        public Song song;
        public final List<Pick> picks = new ArrayList<>();
        public Kind kind = Kind.UNKNOWN;
        public File dest;
        public Pick chosen;
        public boolean unsure, selected;
        /** המשתמש כבר הכריע בדיאלוג. */
        public boolean decided;

        public List<Pick> withFolder() {
            List<Pick> l = new ArrayList<>();
            for (Pick p : picks) if (p.singer != null) l.add(p);
            return l;
        }
    }

    private final SingerIndex index;
    private final File noFolder;
    /** תיקון לקובץ מסוים: שם קובץ מנורמל -> זמר. */
    private final Map<String, String> fileFix;
    private final boolean artistFirst;

    public Sorter(SingerIndex index, File noFolder, Map<String, String> fileFix, boolean artistFirst) {
        this.index = index;
        this.noFolder = noFolder;
        this.fileFix = fileFix == null ? new HashMap<String, String>() : fileFix;
        this.artistFirst = artistFirst;
    }

    public static String fixKey(Song s) { return Text.norm(NameParser.clean(s.base())); }

    public Plan plan(Song s) {
        Plan p = new Plan();
        p.song = s;
        p.picks.addAll(identify(s));
        settle(p);
        return p;
    }

    /** יעד לפי הזמרים שזוהו. */
    public void settle(Plan p) {
        List<Pick> f = p.withFolder();
        if (p.picks.isEmpty()) { p.kind = Kind.UNKNOWN; p.dest = null; p.chosen = null; p.selected = false; return; }
        if (f.isEmpty()) {
            p.kind = Kind.NO_FOLDER;
            p.chosen = p.picks.get(0);
            p.dest = noFolder;
        } else {
            p.kind = f.size() > 1 ? Kind.CHOOSE : Kind.FOLDER;
            p.chosen = f.get(0);
            p.dest = p.chosen.singer.dir;
        }
        p.unsure = p.chosen.score < SingerIndex.SURE;
        p.selected = !p.unsure;
    }

    public void choose(Plan p, Pick c) {
        p.chosen = c;
        p.dest = c.singer != null ? c.singer.dir : noFolder;
        if (c.singer == null) p.kind = Kind.NO_FOLDER;
        else if (p.kind != Kind.CHOOSE) p.kind = Kind.FOLDER;
        p.unsure = false;
        p.selected = true;
        p.decided = true;
    }

    public Pick manual(String name) {
        SingerIndex.Singer s = index.byName(name);
        return new Pick(s != null ? s.name : name, s, 100, Src.MANUAL, SingerIndex.How.EXACT, name);
    }

    public List<Pick> identify(Song s) {
        List<Pick> out = new ArrayList<>();
        String fix = fileFix.get(fixKey(s));
        if (fix != null) {
            SingerIndex.Singer g = index.byName(fix);
            out.add(new Pick(g != null ? g.name : fix, g, 100, Src.FIX, SingerIndex.How.ALIAS, fix));
            return out;
        }

        String tagArtist = NameParser.clean(s.tags.artist);
        List<Pick> tag = new ArrayList<>();
        if (NameParser.isArtist(tagArtist)) addNames(tagArtist, Src.TAG, tag);
        for (String g : NameParser.guests(Mojibake.repair(s.tags.title))) addNames(g, Src.TAG, tag);

        NameParser.Parsed n = NameParser.parse(s.base());
        List<Pick> name = new ArrayList<>();
        int ai = artistPart(n, s);
        if (ai >= 0) addNames(n.parts.get(ai), Src.NAME, name);
        for (String g : NameParser.guests(n.clean)) addNames(g, Src.NAME, name);

        // תגית בלי אף זמר מוכר מול שם קובץ עם זמר מוכר: שם הקובץ קובע
        boolean tagKnown = known(tag), nameKnown = known(name);
        if (tagKnown || (!tag.isEmpty() && !nameKnown)) {
            merge(out, tag);
            if (nameKnown) for (Pick p : name) if (p.singer != null && p.score >= SingerIndex.SURE) merge1(out, p);
        } else {
            merge(out, name);
        }
        if (!known(out)) {
            // חיפוש חופשי של שמות התיקיות בתוך הטקסט
            List<Pick> free = new ArrayList<>();
            free(n.clean, Src.NAME, free);
            if (free.isEmpty()) free(Mojibake.repair(s.tags.title), Src.TITLE, free);
            if (free.isEmpty() && NameParser.isArtist(s.tags.albumArtist)) addNames(NameParser.clean(s.tags.albumArtist), Src.TAG, free);
            if (free.isEmpty()) free(Mojibake.repair(s.tags.album), Src.TITLE, free);
            boolean strong = false;
            for (Pick p : free) if (p.singer != null && p.score >= SingerIndex.SURE) strong = true;
            if (out.isEmpty() || strong) { out.clear(); merge(out, free); }
        }
        return out;
    }

    private static boolean known(List<Pick> l) {
        for (Pick p : l) if (p.singer != null) return true;
        return false;
    }

    private void free(String text, Src src, List<Pick> out) {
        if (Text.empty(text)) return;
        List<SingerIndex.Hit> hits = index.findIn(text);
        for (SingerIndex.Hit h : hits) out.add(new Pick(h.singer.name, h.singer, h.score, src, h.how, h.singer.name));
    }

    private void addNames(String raw, Src src, List<Pick> out) {
        for (String x : index.split(raw)) {
            if (!NameParser.isArtist(x)) continue;
            SingerIndex.Hit h = index.match(x);
            String al = index.aliasOf(x);
            if (h != null) {
                merge1(out, new Pick(h.singer.name, h.singer, h.score, src, h.how, x));
                continue;
            }
            if (al != null) { merge1(out, new Pick(al, null, 100, src, SingerIndex.How.ALIAS, x)); continue; }
            // תוספת סביב שם מוכר: "אברהם פריד ומקהלת הילדים"
            boolean any = false;
            for (SingerIndex.Hit f : index.findIn(x)) if (f.score >= SingerIndex.SURE) {
                merge1(out, new Pick(f.singer.name, f.singer, f.score, src, f.how, x));
                any = true;
            }
            if (!any) merge1(out, new Pick(x, null, src == Src.TAG ? 90 : 82, src, SingerIndex.How.EXACT, x));
        }
    }

    /** איזה חלק משם הקובץ הוא הזמר; ‎-1 אם אין הפרדה בין זמר לשיר. */
    int artistPart(NameParser.Parsed n, Song s) {
        int k = n.parts.size();
        if (k < 2) return -1;
        int best = -1, bs = 0;
        for (int i = 0; i < k; i++) {
            for (String x : index.split(n.parts.get(i))) {
                SingerIndex.Hit h = index.match(x);
                int v = h == null ? 0 : h.score + (i == (artistFirst ? 0 : k - 1) ? 3 : 0);
                if (v > bs) { bs = v; best = i; }
            }
        }
        if (best >= 0 && bs >= SingerIndex.SURE) return best;
        String t = Text.norm(NameParser.clean(s.tags.title)), a = Text.norm(NameParser.clean(s.tags.artist));
        for (int i = 0; i < k; i++) {
            String p = Text.norm(n.parts.get(i));
            if (a.length() > 1 && p.equals(a)) return i;
        }
        for (int i = 0; i < k; i++) {
            String p = Text.norm(n.parts.get(i));
            if (t.length() > 1 && p.equals(t) && k == 2) return 1 - i;
        }
        if (best >= 0) return best;
        return artistFirst ? 0 : k - 1;
    }

    private static void merge(List<Pick> out, List<Pick> in) { for (Pick p : in) merge1(out, p); }

    private static void merge1(List<Pick> out, Pick p) {
        for (int i = 0; i < out.size(); i++) {
            Pick o = out.get(i);
            if (o.singer != null ? o.singer == p.singer : p.singer == null && sameName(o.name, p.name)) {
                if (p.score > o.score) out.set(i, p);
                return;
            }
        }
        out.add(p);
    }

    /** שני כתיבים של אותו זמר שאין לו תיקייה. */
    public static boolean sameName(String a, String b) {
        String[] x = Text.tokens(Text.norm(a)), y = Text.tokens(Text.norm(b));
        if (x.length != y.length) return Text.norm(a).replace(" ", "").equals(Text.norm(b).replace(" ", ""));
        int near = 0;
        for (int i = 0; i < x.length; i++) {
            int v = Text.similar(x[i], y[i]);
            if (v == 0) return false;
            if (v == 1) near++;
        }
        return near == 0 || x.length > 1;
    }
}
