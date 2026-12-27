package com.musicpilot.app.core;

import java.util.regex.Pattern;

/**
 * שימו לב: \\w ו-\\b מתנהגים אחרת עם עברית ב-JVM ובאנדרואיד, ולכן אין להשתמש בהם כאן.
 * כל כללי הניקוי והפיצול של שמות במקום אחד, כדי שיהיה קל לכוון אותם לפי שמות אמיתיים.
 */
public final class NameRules {
    private NameRules() {}

    private static Pattern p(String s) {
        return Pattern.compile(s, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /** כתובות אתרים. */
    public static final Pattern SITE = p(
            "(?:https?://)?www\\.[a-z0-9\\-.]+(?:/\\S*)?|(?:https?://)?[a-z0-9][a-z0-9\\-]{1,40}(?:\\.[a-z0-9\\-]{2,30})?"
            + "\\.(?:com|co\\.il|org\\.il|org|net|info|biz|me|tv|cc|ru|to|in|io|fm|co|il|top|xyz|club|online|site)(?![a-z0-9])(?:/\\S*)?");

    /** מה שמוסיפים לשם קובץ ואינו חלק משם השיר. בתוך סוגריים או בסוף השם. */
    private static final String JUNK_WORDS =
            "official(?: music)?(?: lyrics?)?(?: video| audio| clip)?|music video|lyrics?(?: video)?|audio(?: only)?|"
            + "full (?:song|version)|h[dq]|4k|1080p?|720p?|\\d{2,3} ?kbps?|\\d{2,3}k|mp3|m4a|flac|free download|"
            + "download|new (?:single|song)|"
            + "ה?קליפ ה?רשמי|קליפ|"
            + "אודיו(?: רשמי)?|"
            + "ה?סינגל(?: ה?חדש)?|"
            + "הורדה(?: חינם)?|"
            + "להורדה|איכות גבוהה|"
            + "חדש!*|בלעדי";

    public static final Pattern JUNK_BRACKET = p("[\\(\\[\\{]\\s*(?:" + JUNK_WORDS + ")(?:[\\s|,\\-]+(?:" + JUNK_WORDS + "))*\\s*[\\)\\]\\}]");
    public static final Pattern JUNK_TAIL = p("\\s*[\\-\u2013|]\\s*(?:" + JUNK_WORDS + ")\\s*$");
    public static final Pattern QUALITY_TAIL = p("[\\s_\\-]+(?:\\d{2,3} ?kbps?|h[dq]|official (?:video|audio|music video))\\s*$");
    public static final Pattern EMPTY_BRACKET = p("[\\(\\[\\{]\\s*[\\)\\]\\}]");

    /** "(1)", "- עותק", "copy" שמוסיפה מערכת ההפעלה. */
    public static final Pattern COPY_TAIL = p("(?:\\s*\\(\\d{1,2}\\)|\\s+-?\\s*(?:copy|עותק)(?:\\s*\\(?\\d*\\)?)?)\\s*$");

    /** מספר רצועה בתחילת השם. דורש מפריד, כדי ש"40 שנה" לא ייחתך. */
    public static final Pattern TRACK_NO = p("^\\s*[\\(\\[]?(?:track\\s*|רצועה\\s*)?(\\d{1,3})(?:[\\)\\]]\\s*|\\s*[.\\-\u2013_)]\\s*)(?=\\D)");
    /** "01 שם": בלי מפריד, רק כשיש אפס מוביל. */
    public static final Pattern TRACK_NO_ZERO = p("^\\s*(0\\d{1,2})\\s+(?=\\D)");

    /** מפריד בין זמר לשיר. */
    public static final Pattern PARTS = p("\\s+[\\-\u2010-\u2015|~]+\\s*|\\s*[\u2013\u2014|]\\s*|(?<=\\S)[\\-]\\s+");

    /** מפריד בין זמרים. ו' החיבור מטופלת בנפרד כי היא יכולה להיות תחילת שם. */
    public static final Pattern ARTISTS = p(
            "\\s*[,;/\\\\&+|\u2022\u00D7]\\s*|\\s+(?:feat|ft|featuring|with|and|vs|x|pres|presents)(?![a-z])\\.?\\s*|"
            + "\\s+(?:בהשתתפות|ביחד עם|יחד עם|בשיתוף(?: עם)?|"
            + "בליווי|מארח(?:ים)?(?: את)?|עם|ואת)\\s+");

    /** "(feat. X)" או "(עם X)" בתוך שם השיר. */
    public static final Pattern GUEST = p(
            "[\\(\\[]\\s*(?:feat|ft|featuring|with|עם|בהשתתפות|מארח(?: את)?)(?![a-zא-ת])\\.?\\s*([^\\)\\]]+)[\\)\\]]");
    public static final Pattern GUEST_TAIL = p("\\s+(?:feat|ft|featuring)(?![a-z])\\.?\\s+(.+)$");

    /** ערכים בתגית הזמר שאינם זמר. */
    public static final Pattern NOT_ARTIST = p(
            "^\\s*(?:<?unknown(?: artist)?>?|artist|various(?: artists?)?|va|track ?\\d*|audio ?track.*|no artist|none|null|n/?a|"
            + "אמן לא ידוע|לא ידוע|אמנים שונים|שונות|שונים|"
            + "זמר לא ידוע)\\s*$");

    /** מילים בשם שאומרות שזו לא אותה הקלטה (אחרי נרמול, בלי אותיות סופיות). */
    private static final String[] VERSION = {"live", "remix", "acapella", "capella", "vocal", "karaoke", "instrumental", "playback",
            "acoustic", "cover", "extended", "demo", "ווקאלי", "ווקאלית", "וקאלי", "וקאלית", "אקפלה", "לייב", "חי", "בהופעה", "הופעה",
            "פלייבק", "רמיקס", "קריוקי", "אקוסטי", "אקוסטית", "דמו"};

    /** מילות הגרסה שמופיעות בטקסט מנורמל, ממוינות ומחוברות; ריק אם זו גרסה רגילה. */
    public static String version(String norm) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>();
        for (String t : Text.tokens(norm)) for (String v : VERSION) if (t.equals(v)) set.add(v);
        return set.isEmpty() ? "" : set.toString();
    }
}
