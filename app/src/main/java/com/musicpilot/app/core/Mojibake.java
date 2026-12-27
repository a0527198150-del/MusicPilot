package com.musicpilot.app.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;

/** שחזור עברית שנקראה בקידוד שגוי. מחזיר את המקור אם אין שחזור משכנע. */
public final class Mojibake {
    private Mojibake() {}

    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** 0x80-0x9F ב-windows-1252, לפי הסדר. */
    private static final String CP1252 =
            "\u20AC\u0081\u201A\u0192\u201E\u2026\u2020\u2021\u02C6\u2030\u0160\u2039\u0152\u008D\u017D\u008F"
            + "\u0090\u2018\u2019\u201C\u201D\u2022\u2013\u2014\u02DC\u2122\u0161\u203A\u0153\u009D\u017E\u0178";

    /** בתים שנקראו כ-Latin-1 או כ-windows-1252 חזרה לבתים; null אם יש תו שלא יכול היה להגיע משם. */
    static byte[] toBytes(String s) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x100) o.write(c);
            else {
                int k = CP1252.indexOf(c);
                if (k < 0) return null;
                o.write(0x80 + k);
            }
        }
        return o.toByteArray();
    }

    static String utf8(byte[] b) {
        try {
            return UTF8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /** windows-1255 (אותיות, ניקוד וסימנים נפוצים). */
    static String cp1255(byte[] b) {
        StringBuilder s = new StringBuilder(b.length);
        for (byte x : b) {
            int c = x & 0xFF;
            if (c < 0x80) s.append((char) c);
            else if (c >= 0xE0 && c <= 0xFA) s.append((char) (0x05D0 + c - 0xE0));
            else if (c >= 0xC0 && c <= 0xD3) s.append((char) (0x05B0 + c - 0xC0));
            else if (c == 0xD4) s.append('\u05F0');
            else if (c == 0xD5) s.append('\u05F1');
            else if (c == 0xD6) s.append('\u05F2');
            else if (c == 0xD7) s.append('\u05F3');
            else if (c == 0xD8) s.append('\u05F4');
            else if (c == 0xFD) s.append('\u200E');
            else if (c == 0xFE) s.append('\u200F');
            else if (c < 0xA0) s.append(CP1252.charAt(c - 0x80));
            else if (c < 0xC0) s.append((char) c);
            else return null;
        }
        return s.toString();
    }

    /** קידוד DOS עברי (862): האותיות ב-0x80 עד 0x9A. */
    static String cp862(byte[] b) {
        StringBuilder s = new StringBuilder(b.length);
        for (byte x : b) {
            int c = x & 0xFF;
            if (c < 0x80) s.append((char) c);
            else if (c <= 0x9A) s.append((char) (0x05D0 + c - 0x80));
            else return null;
        }
        return s.toString();
    }

    /** יחס האותיות העבריות מתוך התווים שאינם ASCII. */
    private static float hebrewShare(String s) {
        int he = 0, other = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Text.isHebrew(c) || (c >= 0x05B0 && c <= 0x05F4)) he++;
            else if (c >= 0x80 && c != 0x2013 && c != 0x2014 && c != 0x2019 && c != 0x201D && c != 0x201C
                    && c != 0x200E && c != 0x200F && c != 0xA0) other++;
        }
        return he == 0 ? 0 : (float) he / (he + other);
    }

    /** אותיות לטיניות מוטעמות שבאות ברצף הן סימן לעברית שבורה; במילה צרפתית הן בודדות. */
    private static boolean looksBroken(String s) {
        int run = 0, best = 0, high = 0, ascii = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean h = c >= 0x80 && !Text.isHebrew(c);
            if (h) { high++; run++; if (run > best) best = run; }
            else {
                run = 0;
                if ((c | 32) >= 'a' && (c | 32) <= 'z') ascii++;
            }
        }
        return best >= 2 && (high >= 3 || ascii == 0);
    }

    public static String repair(String s) {
        if (s == null || Text.hasHebrew(s) || !looksBroken(s)) return s;
        byte[] b = toBytes(s);
        if (b == null) return s;
        String u = utf8(b);
        if (u != null && !u.equals(s)) {
            if (Text.hasHebrew(u) && hebrewShare(u) > 0.8f) return Text.tidy(u);
            // עברית שנשברה פעמיים
            String again = looksBroken(u) ? repair(u) : u;
            if (Text.hasHebrew(again)) return again;
        }
        String w = cp1255(b);
        if (w != null && Text.hasHebrew(w) && hebrewShare(w) > 0.8f) return Text.tidy(w);
        String d = cp862(b);
        if (d != null && Text.hasHebrew(d)) return Text.tidy(d);
        return s;
    }

    public static boolean isBroken(String s) {
        if (s == null) return false;
        if (!repair(s).equals(s)) return true;
        return isLost(s);
    }

    /** טקסט שאבד לגמרי ("?????" או תו החלפה) ואי אפשר לשחזר ממנו. */
    public static boolean isLost(String s) {
        if (s == null) return false;
        int q = 0, other = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '?' || c == 0xFFFD) q++;
            else if (c > ' ' && c != '-' && c != '.') other++;
        }
        return q >= 3 && q > other;
    }
}
