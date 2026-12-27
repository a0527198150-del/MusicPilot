package com.musicpilot.app.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** הזמרים שיש להם תיקייה, וכל הדרכים לזהות אותם בתוך טקסט. */
public final class SingerIndex {
    public static final int SURE = 80;

    public static final class Singer {
        public final String name;
        public final File dir;
        final String norm;
        final String[] tok;
        final String[] phon;
        final String glued;

        public Singer(String name, File dir) {
            this.name = name;
            this.dir = dir;
            norm = Text.norm(name);
            tok = Text.tokens(norm);
            phon = new String[tok.length];
            for (int i = 0; i < tok.length; i++) phon[i] = Text.phonetic(tok[i]);
            glued = norm.replace(" ", "");
        }
    }

    public enum How { EXACT, ORDER, ALIAS, SPELLING, TRANSLIT, PARTIAL, INSIDE }

    public static final class Hit {
        public final Singer singer;
        public final int score;
        public final How how;
        final int from, to;

        Hit(Singer s, int score, How how, int from, int to) {
            singer = s; this.score = score; this.how = how; this.from = from; this.to = to;
        }
    }

    public final List<Singer> all = new ArrayList<>();
    private final Map<String, Singer> byNorm = new HashMap<>();
    private final Map<String, Singer> byGlued = new HashMap<>();
    /** כתיב מנורמל -> שם זמר, מתיקונים של המשתמש. */
    private final Map<String, String> alias = new HashMap<>();
    private final Map<String, Hit> cache = new HashMap<>();
    private static final Hit NONE = new Hit(null, 0, How.EXACT, 0, 0);

    public void add(Singer s) {
        if (s.tok.length == 0) return;
        all.add(s);
        if (!byNorm.containsKey(s.norm)) byNorm.put(s.norm, s);
        if (!byGlued.containsKey(s.glued)) byGlued.put(s.glued, s);
        cache.clear();
    }

    public static SingerIndex of(File root, Map<String, String> aliases) {
        SingerIndex x = new SingerIndex();
        File[] l = root == null ? null : root.listFiles();
        if (l != null) for (File f : l) if (f.isDirectory() && !f.isHidden() && !f.getName().startsWith("."))
            x.add(new Singer(f.getName(), f));
        if (aliases != null) x.alias.putAll(aliases);
        return x;
    }

    public void alias(String raw, String singer) { alias.put(Text.norm(raw), singer); cache.clear(); }

    public Singer byName(String name) { return byNorm.get(Text.norm(name)); }

    /** השם שנקבע בתיקון של המשתמש לכתיב הזה, גם אם אין לזמר תיקייה. */
    public String aliasOf(String raw) { return alias.get(Text.norm(raw)); }

    /** התאמה של מחרוזת שהיא שם של זמר אחד. null אם אין. */
    public Hit match(String raw) {
        String n = Text.norm(raw);
        if (n.length() == 0) return null;
        Hit h = cache.get(n);
        if (h == null) { h = match0(n); cache.put(n, h == null ? NONE : h); }
        return h == NONE ? null : h;
    }

    private static final String[] TITLES = {"הזמר", "הרב", "רבי", "ר", "החזן", "חזן", "הילד", "ילד", "dj", "mc", "cantor", "rabbi", "rav", "reb"};

    private Hit match0(String n) {
        String a = alias.get(n);
        if (a != null) {
            Singer s = byName(a);
            return s == null ? null : new Hit(s, 100, How.ALIAS, 0, 0);
        }
        Singer s = byNorm.get(n);
        if (s != null) return new Hit(s, 100, How.EXACT, 0, 0);
        s = byGlued.get(n.replace(" ", ""));
        if (s != null) return new Hit(s, 95, How.SPELLING, 0, 0);
        String[] t = Text.tokens(n);
        int skip = 0;
        while (skip < t.length - 1 && isTitle(t[skip])) skip++;
        if (skip > 0) {
            StringBuilder b = new StringBuilder();
            for (int i = skip; i < t.length; i++) b.append(i > skip ? " " : "").append(t[i]);
            Hit h = match0(b.toString());
            if (h != null) return h;
        }
        Hit best = null;
        boolean tie = false;
        for (Singer c : all) {
            Hit h = compare(c, t);
            if (h == null) continue;
            if (best == null || h.score > best.score) { best = h; tie = false; }
            else if (h.score == best.score) tie = true;
        }
        // שני זמרים שמתאימים באותה מידה: עדיף לומר "לא ודאי" מאשר לנחש
        if (best != null && tie) best = best.score >= SURE ? new Hit(best.singer, SURE - 15, best.how, 0, 0) : null;
        return best;
    }

    private static boolean isTitle(String t) {
        for (String x : TITLES) if (Text.norm(x).equals(t)) return true;
        return false;
    }

    private static Hit compare(Singer c, String[] t) {
        boolean cross = Text.hasHebrew(c.norm) != hasHeb(t);
        if (c.tok.length == t.length) {
            boolean[] used = new boolean[t.length];
            int exact = 0, near = 0, moved = 0, phon = 0;
            for (int i = 0; i < t.length; i++) {
                int bi = -1, bs = 0;
                for (int j = 0; j < t.length; j++) {
                    if (used[j]) continue;
                    int v = cross ? (Text.samePhonetic(c.phon[j], Text.phonetic(t[i])) && c.phon[j].length() > 1 ? 1 : 0)
                            : Text.similar(c.tok[j], t[i]);
                    if (v > bs || (v == bs && v > 0 && j == i)) { bs = v; bi = j; }
                }
                if (bi < 0) return null;
                used[bi] = true;
                if (cross) phon++;
                else if (bs == 2) exact++;
                else near++;
                if (bi != i) moved++;
            }
            if (phon > 0) {
                int len = 0;
                for (String p : c.phon) len += p.length();
                int sc = t.length > 1 && len >= 5 ? 82 : 60;
                return new Hit(c, sc - (moved > 0 ? 6 : 0), How.TRANSLIT, 0, 0);
            }
            if (near == 0) return new Hit(c, 97, How.ORDER, 0, 0);
            if (t.length == 1) return new Hit(c, 70, How.SPELLING, 0, 0);
            return new Hit(c, (near == 1 ? 88 : 80) - (moved > 0 ? 5 : 0), How.SPELLING, 0, 0);
        }
        // שם משפחה או שם פרטי בלבד, או תוספת שאינה בשם התיקייה
        if (cross) return null;
        String[] small = c.tok.length < t.length ? c.tok : t, big = small == t ? c.tok : t;
        int same = 0;
        for (String x : small) for (String y : big) if (x.equals(y)) { same++; break; }
        if (same < small.length) return null;
        if (small == t && t.length == 1 && t[0].length() < 3) return null;
        if (small.length == 1 && small != t) return new Hit(c, 55, How.PARTIAL, 0, 0);
        return new Hit(c, small.length > 1 ? 85 : 62, How.PARTIAL, 0, 0);
    }

    private static boolean hasHeb(String[] t) {
        for (String x : t) if (Text.hasHebrew(x)) return true;
        return false;
    }

    /**
     * זמרים ששמם מופיע בתוך טקסט חופשי (שם קובץ, שם שיר), לפי סדר ההופעה.
     * שם תיקייה של מילה אחת הוא רמז חלש, כי הוא יכול להיות מילה בשם השיר.
     */
    public List<Hit> findIn(String text) {
        String[] t = Text.tokens(Text.norm(text));
        List<Hit> found = new ArrayList<>();
        if (t.length == 0) return found;
        boolean heb = hasHeb(t);
        String[] ph = null;
        for (Singer c : all) {
            int k = c.tok.length;
            if (k > t.length) continue;
            boolean cross = Text.hasHebrew(c.norm) != heb;
            if (cross && k < 2) continue;
            for (int i = 0; i + k <= t.length; i++) {
                int near = 0;
                boolean ok = true;
                for (int j = 0; j < k && ok; j++) {
                    String w = t[i + j];
                    int v;
                    if (Text.hasHebrew(w) != Text.hasHebrew(c.tok[j])) {
                        if (ph == null) { ph = new String[t.length]; for (int q = 0; q < t.length; q++) ph[q] = Text.phonetic(t[q]); }
                        v = c.phon[j].length() > 1 && Text.samePhonetic(c.phon[j], ph[i + j]) ? 1 : 0;
                    } else {
                        v = k == 1 ? (w.equals(c.tok[0]) ? 2 : 0) : Text.similar(c.tok[j], w);
                        if (v == 0 && j == 0 && k > 1 && w.length() > 3 && prefix(w.charAt(0))
                                && w.substring(1).equals(c.tok[0])) v = 2;
                    }
                    if (v == 0) ok = false;
                    else if (v == 1) near++;
                }
                if (ok) {
                    int score = k == 1 ? (c.tok[0].length() < 3 ? 30 : 58) : near == 0 ? 90 : near < k ? 80 : 68;
                    found.add(new Hit(c, score, How.INSIDE, i, i + k));
                    break;
                }
            }
        }
        // שם קצר שנבלע בשם ארוך יותר אינו זמר נוסף
        for (int i = found.size() - 1; i >= 0; i--) {
            Hit a = found.get(i);
            for (Hit b : found) {
                if (a != b && b.from <= a.from && b.to >= a.to && (b.to - b.from > a.to - a.from
                        || (b.to - b.from == a.to - a.from && b.score > a.score))) { found.remove(i); break; }
            }
        }
        java.util.Collections.sort(found, new java.util.Comparator<Hit>() {
            @Override public int compare(Hit a, Hit b) { return a.from - b.from; }
        });
        return found;
    }

    private static boolean prefix(char c) { return c == 'ו' || c == 'ל' || c == 'ש' || c == 'מ' || c == 'ה' || c == 'ב'; }

    /** פיצול מחרוזת זמרים לרשימה. ו' החיבור מפצלת רק כשברור ששני הצדדים הם שמות. */
    public List<String> split(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        Hit whole = match(raw);
        if (whole != null && whole.score >= 95) { out.add(raw.trim()); return out; }
        for (String p : NameRules.ARTISTS.split(raw)) {
            p = NameParser.trimPunct(p);
            if (Text.norm(p).length() == 0) continue;
            splitVav(p, out);
        }
        return out;
    }

    private void splitVav(String p, List<String> out) {
        Hit h = match(p);
        if (h == null || h.score < 95) {
            for (int i = p.indexOf(" ו"); i > 0; i = p.indexOf(" ו", i + 1)) {
                String l = p.substring(0, i).trim(), r = p.substring(i + 2);
                if (r.startsWith("-")) r = r.substring(1);
                r = r.trim();
                if (r.length() < 2) continue;
                Hit a = match(l), b = match(r), b2 = match("ו" + r);
                boolean known = a != null && a.score >= SURE && (b != null && b.score >= SURE);
                boolean names = Text.tokens(Text.norm(l)).length >= 2 && Text.tokens(Text.norm(r)).length >= 2
                        && (b2 == null || b2.score < SURE) && !(h != null && h.score >= SURE && a == null && b == null);
                if (known || names) {
                    out.add(l);
                    splitVav(r, out);
                    return;
                }
            }
        }
        out.add(p);
    }

    public static Map<String, String> copy(Map<String, String> m) { return new HashMap<>(m); }
    public Collection<String> aliases() { return alias.keySet(); }
}
