package com.musicpilot.app.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;

/** ניקוי שם קובץ ופירוקו לזמרים ולשם שיר. */
public final class NameParser {
    private NameParser() {}

    public static final class Parsed {
        public String clean = "";
        public String track;
        public final List<String> parts = new ArrayList<>();
    }

    public static String stripExt(String name) {
        int d = name.lastIndexOf('.');
        return d > 0 && name.length() - d <= 6 ? name.substring(0, d) : name;
    }

    public static String ext(String name) {
        int d = name.lastIndexOf('.');
        return d > 0 && name.length() - d <= 6 ? name.substring(d + 1).toLowerCase(java.util.Locale.ROOT) : "";
    }

    /** ניקוי כללי לשם קובץ או לתגית: אתרים, קווים תחתונים, תוספות. */
    public static String clean(String s) {
        if (s == null) return null;
        String o = Text.tidy(Mojibake.repair(s));
        String t = o.replace('_', ' ').replace("%20", " ");
        t = NameRules.SITE.matcher(t).replaceAll(" ");
        if (t.indexOf(' ') < 0 && count(t, '.') >= 2) t = t.replace('.', ' ');
        t = NameRules.JUNK_BRACKET.matcher(t).replaceAll(" ");
        t = NameRules.EMPTY_BRACKET.matcher(t).replaceAll(" ");
        String prev;
        do {
            prev = t;
            t = NameRules.COPY_TAIL.matcher(t).replaceAll("");
            t = NameRules.QUALITY_TAIL.matcher(t).replaceAll("");
            t = NameRules.JUNK_TAIL.matcher(t).replaceAll("");
            t = trimPunct(t);
        } while (!t.equals(prev));
        t = Text.tidy(t);
        return t.length() == 0 ? o : t;
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    private static final String EDGE = " -\u2013\u2014|~_,;.";

    static String trimPunct(String s) {
        int a = 0, b = s.length();
        while (a < b && EDGE.indexOf(s.charAt(a)) >= 0) a++;
        while (b > a && EDGE.indexOf(s.charAt(b - 1)) >= 0) b--;
        return s.substring(a, b);
    }

    /** שם קובץ בלי סיומת. */
    public static Parsed parse(String base) {
        Parsed r = new Parsed();
        String t = clean(base);
        Matcher m = NameRules.TRACK_NO.matcher(t);
        if (!m.find()) { m = NameRules.TRACK_NO_ZERO.matcher(t); if (!m.find()) m = null; }
        if (m != null) {
            String rest = trimPunct(t.substring(m.end()));
            if (Text.norm(rest).length() >= 2) { r.track = m.group(1); t = rest; }
        }
        r.clean = t;
        String[] ps = NameRules.PARTS.split(t);
        if (ps.length < 2 && count(t, '-') == 1) {
            // "אברהם פריד-אבא": מקף בלי רווחים, רק אם בשני הצדדים יש מילה של ממש
            String[] q = t.split("-");
            if (q.length == 2 && Text.norm(q[0]).length() >= 3 && Text.norm(q[1]).length() >= 2
                    && (q[0].trim().indexOf(' ') > 0 || q[1].trim().indexOf(' ') > 0)) ps = q;
        }
        for (String x : ps) {
            x = trimPunct(x);
            String n = Text.norm(x);
            if (n.length() == 0) continue;
            if (ps.length > 2 && isNumber(n)) continue;
            r.parts.add(x);
        }
        if (r.parts.isEmpty()) r.parts.add(t);
        return r;
    }

    static boolean isNumber(String s) {
        for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return false;
        return s.length() > 0;
    }

    /** אורחים שמוזכרים בתוך שם השיר. */
    public static List<String> guests(String title) {
        List<String> out = new ArrayList<>();
        if (title == null) return out;
        Matcher m = NameRules.GUEST.matcher(title);
        while (m.find()) out.add(m.group(1).trim());
        if (out.isEmpty()) {
            m = NameRules.GUEST_TAIL.matcher(title);
            if (m.find()) out.add(m.group(1).trim());
        }
        return out;
    }

    private static boolean hasLetter(String s) {
        if (s != null) for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) return true;
        return false;
    }

    public static boolean isArtist(String s) {
        return hasLetter(s) && !NameRules.NOT_ARTIST.matcher(s).find() && !Mojibake.isLost(s);
    }
}
