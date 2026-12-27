package com.musicpilot.app.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** מתכנן תיקוני שמות ותגיות. לא נוגע בקבצים. */
public final class TagFix {
    public static final int ENCODING = 1, CLEAN = 2, FILL = 4, RENAME = 8, UNIFY = 16;
    public static final String[] TEMPLATES = {"{זמר} - {שיר}", "{שיר} - {זמר}", "{שיר}", "{זמר} - {אלבום} - {שיר}", "{מספר} {שיר}"};

    public static final class Options {
        public int does = ENCODING | CLEAN | FILL | RENAME | UNIFY;
        public String template = TEMPLATES[0];
    }

    public static final class Plan {
        public Song song;
        /** הערכים אחרי התיקון, לתצוגה. */
        public Tags after;
        /** רק מה שמשתנה; null אם אין שינוי בתגיות. */
        public Tags change;
        /** שם הקובץ החדש כולל סיומת; null אם לא משתנה. */
        public String name;
        public int why;
        public boolean unsure, selected, tagsLocked;

        public boolean any() { return change != null || name != null; }
    }

    private final Options opt;
    private final SingerIndex index;
    private final Sorter sorter;

    public TagFix(Options o, SingerIndex index, Sorter sorter) { opt = o; this.index = index; this.sorter = sorter; }

    private boolean on(int f) { return (opt.does & f) != 0; }

    private static final Pattern BRACKET = Pattern.compile("[\\(\\[][^\\)\\]]+[\\)\\]]");

    private static boolean noTitle(String s) {
        String n = Text.norm(s);
        return n.length() == 0 || Mojibake.isLost(s) || NameParser.isNumber(n.replace(" ", ""))
                || n.matches("(?:track|audio ?track|רצועה|unknown|ללא שמ|לא ידוע)(?: ?\\d*)?")
                || n.matches("(?:aud|ptt|rec|record|recording|voice|vn|הקלטה|הקלטת קול)[ \\d]*(?:wa ?\\d+)?");
    }

    /** ערך תגית אחרי תיקון קידוד וניקוי; null אם לא נשאר ממנו כלום. */
    private String value(String s, int[] why) {
        if (s == null) return null;
        String r = s;
        if (on(ENCODING)) { r = Mojibake.repair(s); if (!r.equals(s)) why[0] |= ENCODING; }
        if (on(CLEAN)) {
            String c = NameRules.SITE.matcher(r).replaceAll("").trim().length() == 0 ? "" : NameParser.clean(r);
            if (!c.equals(Text.tidy(r))) { why[0] |= CLEAN; r = c; }
        }
        return Text.empty(r) ? null : r;
    }

    public Plan plan(Song s) {
        Plan p = new Plan();
        p.song = s;
        p.tagsLocked = !writable(s);
        int[] why = {0};
        Tags t = s.tags.copy();
        t.title = value(t.title, why);
        t.artist = value(t.artist, why);
        t.albumArtist = value(t.albumArtist, why);
        t.album = value(t.album, why);
        if (on(ENCODING)) { String g = Mojibake.repair(t.genre); if (g != null && !g.equals(t.genre)) { why[0] |= ENCODING; t.genre = g; } }

        String base = s.base(), fixed = on(ENCODING) ? Mojibake.repair(base) : base;
        NameParser.Parsed n = NameParser.parse(fixed);
        int ai = sorter.artistPart(n, s);
        String nameTitle = n.parts.get(0);
        if (ai >= 0) nameTitle = n.parts.size() == 2 ? n.parts.get(1 - ai) : ai == 0 ? n.parts.get(n.parts.size() - 1) : n.parts.get(0);

        if (on(FILL)) {
            if (!NameParser.isArtist(t.artist)) {
                String a = null;
                List<Sorter.Pick> ps = sorter.identify(s);
                List<String> names = new ArrayList<>();
                for (Sorter.Pick x : ps) if (x.score >= 75) names.add(x.singer != null ? x.singer.name : x.name);
                if (!names.isEmpty()) a = Text.join(names, ", ");
                else if (t.artist != null) a = "";
                if (a != null) { t.artist = a.length() == 0 ? null : a; if (a.length() > 0) why[0] |= FILL; }
            }
            if (noTitle(t.title)) {
                if (!noTitle(nameTitle)) { t.title = nameTitle; why[0] |= FILL; }
            } else if (t.artist != null) {
                // שם השיר מכיל גם את הזמר: "אברהם פריד - אבא"
                NameParser.Parsed q = NameParser.parse(t.title);
                if (q.parts.size() == 2) for (int i = 0; i < 2; i++)
                    if (Text.norm(q.parts.get(i)).equals(Text.norm(t.artist)) || hit(q.parts.get(i), t.artist)) {
                        t.title = q.parts.get(1 - i);
                        why[0] |= CLEAN;
                        break;
                    }
            }
            if (t.track == null && n.track != null) { t.track = String.valueOf(Integer.parseInt(n.track)); why[0] |= FILL; }
        }
        if (on(UNIFY) && t.artist != null) {
            List<String> names = new ArrayList<>();
            boolean ch = false;
            for (String x : index.split(t.artist)) {
                SingerIndex.Hit h = index.match(x);
                String y = h != null && h.score >= SingerIndex.SURE ? h.singer.name : x;
                if (!y.equals(x)) ch = true;
                if (!names.contains(y)) names.add(y);
            }
            if (ch) { t.artist = Text.join(names, ", "); why[0] |= UNIFY; }
        }

        String nb = null;
        if (on(RENAME) && !noTitle(t.title)) {
            String title = t.title, ver = NameRules.version(Text.norm(fixed));
            // מילת גרסה שיש רק בשם הקובץ ("ווקאלי") לא הולכת לאיבוד
            if (ver.length() > 0 && NameRules.version(Text.norm(title)).length() == 0) {
                Matcher m = BRACKET.matcher(fixed);
                boolean f = false;
                while (m.find() && !f) if (NameRules.version(Text.norm(m.group())).length() > 0) { title += " " + m.group(); f = true; }
                if (!f) title = null;
            }
            if (title != null) nb = fill(t, title);
            if (n.parts.size() > 1 && !shares(t.title, fixed)) p.unsure = true;
        }
        if (nb == null && (on(CLEAN) || !fixed.equals(base))) nb = on(CLEAN) ? n.track != null && !n.clean.startsWith(n.track) ? n.track + " " + n.clean : n.clean : fixed;
        if (nb != null) {
            nb = Ops.safeName(nb);
            if (nb.length() > 0 && !nb.equals(base)) {
                p.name = nb + s.name().substring(base.length());
                why[0] |= !fixed.equals(base) ? ENCODING : on(RENAME) ? RENAME : CLEAN;
            }
        }
        p.after = t;
        if (!p.tagsLocked) p.change = diff(s.tags, t);
        if (p.change == null && p.name == null) why[0] = 0;
        p.why = why[0];
        p.selected = p.any() && !p.unsure;
        return p;
    }

    private boolean hit(String a, String b) {
        SingerIndex.Hit x = index.match(a), y = index.match(b);
        return x != null && y != null && x.singer == y.singer && x.score >= SingerIndex.SURE;
    }

    private static boolean shares(String a, String b) {
        String n = " " + Text.norm(b) + " ";
        for (String x : Text.tokens(Text.norm(a))) if (n.contains(x.length() > 1 ? x : " " + x + " ")) return true;
        return Text.hasHebrew(a) != Text.hasHebrew(b);
    }

    /** שם לפי התבנית, או null כשחסר ערך שהתבנית דורשת. */
    public String fill(Tags t, String title) {
        String r = opt.template;
        if (r.contains("{זמר}") && !NameParser.isArtist(t.artist)) return null;
        if (r.contains("{אלבום}") && Text.empty(t.album)) r = r.replace("{אלבום} - ", "").replace(" - {אלבום}", "").replace("{אלבום}", "");
        String k = t.track == null ? "" : t.track;
        int sl = k.indexOf('/');
        if (sl >= 0) k = k.substring(0, sl);
        if (k.length() == 1) k = "0" + k;
        return NameParser.trimPunct(r.replace("{מספר}", k).replace("{זמר}", Tags.nn(t.artist)).replace("{אלבום}", Tags.nn(t.album)).replace("{שיר}", title));
    }

    /** ההפרש בין תגיות, במבנה שכתיבה מבינה; null אם זהות. */
    public static Tags diff(Tags a, Tags b) {
        Tags c = new Tags();
        boolean any = false;
        if (!Tags.nn(a.title).equals(Tags.nn(b.title))) { c.title = Tags.nn(b.title); any = true; }
        if (!Tags.nn(a.artist).equals(Tags.nn(b.artist))) { c.artist = Tags.nn(b.artist); any = true; }
        if (!Tags.nn(a.albumArtist).equals(Tags.nn(b.albumArtist))) { c.albumArtist = Tags.nn(b.albumArtist); any = true; }
        if (!Tags.nn(a.album).equals(Tags.nn(b.album))) { c.album = Tags.nn(b.album); any = true; }
        if (!Tags.nn(a.track).equals(Tags.nn(b.track))) { c.track = Tags.nn(b.track); any = true; }
        if (!Tags.nn(a.year).equals(Tags.nn(b.year))) { c.year = Tags.nn(b.year); any = true; }
        if (!Tags.nn(a.genre).equals(Tags.nn(b.genre))) { c.genre = Tags.nn(b.genre); any = true; }
        return any ? c : null;
    }

    public static boolean writable(Song s) {
        String c = s.audio.codec;
        return !c.equals("WMA") && (c.length() > 0 || TagIO.canWrite(s.file));
    }
}
