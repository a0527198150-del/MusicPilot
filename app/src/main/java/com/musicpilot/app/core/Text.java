package com.musicpilot.app.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** נרמול טקסט, השוואת שמות גמישה ותעתיק עברית/אנגלית. בלי תלות באנדרואיד. */
public final class Text {
    private Text() {}

    public static boolean isHebrew(char c) { return c >= 0x05D0 && c <= 0x05EA; }

    public static boolean hasHebrew(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) if (isHebrew(s.charAt(i))) return true;
        return false;
    }

    public static boolean empty(String s) { return s == null || s.trim().length() == 0; }

    /** הסרת תווי כיווניות ותווי בקרה, כיווץ רווחים. */
    public static String tidy(String s) {
        if (s == null) return null;
        StringBuilder b = new StringBuilder(s.length());
        boolean sp = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == 0xFEFF || (c >= 0x200B && c <= 0x200F) || (c >= 0x202A && c <= 0x202E)
                    || (c >= 0x2066 && c <= 0x2069)) continue;
            if (c <= ' ' || c == 0xA0 || c == 0x7F) { sp = b.length() > 0; continue; }
            if (sp) { b.append(' '); sp = false; }
            b.append(c);
        }
        return b.toString();
    }

    /** צורה להשוואה: בלי ניקוד, גרשיים, אותיות סופיות, רישיות וסימני פיסוק. */
    public static String norm(String s) {
        if (s == null) return "";
        s = Normalizer.normalize(s, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(s.length());
        boolean sp = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'' || c == '"' || c == 0x05F3 || c == 0x05F4 || c == 0x2019 || c == 0x2018
                    || c == 0x201C || c == 0x201D || c == '`' || c == 0xB4) continue;
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (Character.getType(c) == Character.FORMAT) continue;
            switch (c) {
                case 0x05DA: c = 0x05DB; break;
                case 0x05DD: c = 0x05DE; break;
                case 0x05DF: c = 0x05E0; break;
                case 0x05E3: c = 0x05E4; break;
                case 0x05E5: c = 0x05E6; break;
                default:
            }
            if (Character.isLetterOrDigit(c)) {
                if (sp && b.length() > 0) b.append(' ');
                sp = false;
                b.append(c);
            } else sp = true;
        }
        return b.toString();
    }

    public static String[] tokens(String norm) {
        return norm.length() == 0 ? new String[0] : norm.split(" ");
    }

    public static String join(List<String> l, String sep) {
        StringBuilder b = new StringBuilder();
        for (String s : l) { if (b.length() > 0) b.append(sep); b.append(s); }
        return b.toString();
    }

    /** מרחק עריכה (כולל היפוך שתי אותיות סמוכות), נעצר מעל max. */
    public static int distance(String a, String b, int max) {
        int n = a.length(), m = b.length();
        if (Math.abs(n - m) > max) return max + 1;
        int[] pp = new int[m + 1], p = new int[m + 1], c = new int[m + 1];
        for (int j = 0; j <= m; j++) p[j] = j;
        for (int i = 1; i <= n; i++) {
            c[0] = i;
            int best = i;
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(c[j - 1] + 1, p[j] + 1), p[j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1))
                    v = Math.min(v, pp[j - 2] + 1);
                c[j] = v;
                if (v < best) best = v;
            }
            if (best > max) return max + 1;
            int[] t = pp; pp = p; p = c; c = t;
        }
        return p[m];
    }

    /** שלד עיצורים של מילה בעברית: בלי אותיות אהו"י ועי"ן באמצע המילה. */
    static String hebrewSkeleton(String t) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            boolean weak = c == 'א' || c == 'ה' || c == 'ו' || c == 'י' || c == 'ע';
            if (i == 0 || !weak) b.append(c);
        }
        return b.toString();
    }

    /**
     * דמיון בין שתי מילים מנורמלות: 2 = זהה, 1 = כתיב קרוב, 0 = שונה.
     * מילים קצרות מ-4 אותיות חייבות להיות זהות, כדי ש"דוד" לא יזוהה כ"דור".
     */
    public static int similar(String a, String b) {
        if (a.equals(b)) return 2;
        // אות ראשונה שונה היא כמעט תמיד שם אחר (כהן/דהן); זה גם פוסל מהר את רוב ההשוואות
        if (a.length() == 0 || b.length() == 0 || a.charAt(0) != b.charAt(0)) return 0;
        int len = Math.min(a.length(), b.length());
        if (len >= 3 && hasHebrew(a) && hasHebrew(b)) {
            // הבדל של כתיב מלא/חסר בלבד: יעקב/יעקוב, פריד/פרייד, שווקי/שוואקי
            String sa = hebrewSkeleton(a), sb = hebrewSkeleton(b);
            if (sa.length() >= 2 && sa.equals(sb) && distance(a, b, 2) <= 2) return 1;
        }
        if (len < 5) return 0;
        return distance(a, b, len >= 8 ? 2 : 1) <= (len >= 8 ? 2 : 1) ? 1 : 0;
    }

    // ---------- תעתיק ----------

    /** שלד עיצורים אחיד לעברית ולאנגלית. W = ו/v/w (אפשר לדלג), A = תנועה בתחילת מילה. */
    public static String phonetic(String token) {
        return hasHebrew(token) ? phoneticHe(token) : phoneticEn(token);
    }

    private static void add(StringBuilder b, char c) {
        if (b.length() == 0 || b.charAt(b.length() - 1) != c) b.append(c);
    }

    private static String phoneticHe(String t) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            switch (c) {
                case 'א': case 'ע': if (i == 0) b.append('A'); break;
                case 'ה': if (i == 0) b.append('H'); break;
                case 'י': if (i == 0) b.append('Y'); break;
                case 'ו': add(b, 'W'); break;
                case 'ב': add(b, 'B'); break;
                case 'ג': add(b, 'G'); break;
                case 'ד': add(b, 'D'); break;
                case 'ז': case 'צ': add(b, 'Z'); break;
                case 'ח': case 'כ': case 'ק': add(b, 'K'); break;
                case 'ט': case 'ת': add(b, 'T'); break;
                case 'ל': add(b, 'L'); break;
                case 'מ': add(b, 'M'); break;
                case 'נ': add(b, 'N'); break;
                case 'ס': case 'ש': add(b, 'S'); break;
                case 'פ': add(b, 'P'); break;
                case 'ר': add(b, 'R'); break;
                default:
            }
        }
        return b.toString();
    }

    private static String phoneticEn(String t) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            char n = i + 1 < t.length() ? t.charAt(i + 1) : 0;
            switch (c) {
                case 'a': case 'e': case 'i': case 'o': case 'u': if (i == 0) b.append('A'); break;
                case 'y': if (i == 0) b.append('Y'); break;
                case 'h': if (i == 0) b.append('H'); break;
                case 'v': case 'w': add(b, 'W'); break;
                case 'b': add(b, 'B'); break;
                case 'g': case 'j': add(b, 'G'); break;
                case 'd': add(b, 'D'); break;
                case 'z': add(b, 'Z'); break;
                case 's':
                    if (n == 'c' && i + 2 < t.length() && t.charAt(i + 2) == 'h') i += 2;
                    else if (n == 'h') i++;
                    add(b, 'S');
                    break;
                case 'c':
                    if (n == 'h') i++; else if (n == 'k') i++;
                    add(b, 'K');
                    break;
                case 'k': case 'q': if (n == 'h') i++; add(b, 'K'); break;
                case 'x': add(b, 'K'); add(b, 'S'); break;
                case 't':
                    if (n == 'z' || n == 's') { i++; add(b, 'Z'); break; }
                    if (n == 'h') i++;
                    add(b, 'T');
                    break;
                case 'l': add(b, 'L'); break;
                case 'm': add(b, 'M'); break;
                case 'n': add(b, 'N'); break;
                case 'p': if (n == 'h') i++; add(b, 'P'); break;
                case 'f': add(b, 'P'); break;
                case 'r': add(b, 'R'); break;
                default:
            }
        }
        return b.toString();
    }

    public static boolean samePhonetic(String a, String b) {
        return phon(a, 0, b, 0);
    }

    private static boolean phon(String a, int i, String b, int j) {
        if (i == a.length() && j == b.length()) return true;
        if (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            boolean eq = x == y || (x == 'W' && y == 'B') || (x == 'B' && y == 'W');
            if (!eq && i == 0 && j == 0)
                eq = (x == 'A' && (y == 'Y' || y == 'H')) || (y == 'A' && (x == 'Y' || x == 'H'))
                        || (x == 'H' && y == 'K') || (x == 'K' && y == 'H');
            if (eq && phon(a, i + 1, b, j + 1)) return true;
        }
        if (i > 0 && i < a.length() && a.charAt(i) == 'W' && phon(a, i + 1, b, j)) return true;
        return j > 0 && j < b.length() && b.charAt(j) == 'W' && phon(a, i, b, j + 1);
    }
}
