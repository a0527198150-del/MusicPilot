package com.musicpilot.app.core;

import static org.junit.Assert.*;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;

public class SorterTest {
    SingerIndex ix;
    final File none = new File("/m/none");
    Sorter so;

    @Before public void up() {
        ix = new SingerIndex();
        for (String s : new String[]{"אברהם פריד", "מרדכי בן דוד", "יעקב שוואקי", "ליפא שמלצר", "איציק דדיה", "ישי ריבו", "דודי קאליש", "שלום", "חיים ישראל",
                "שלומי שבת", "משה פלד", "מידד טסה", "בנצי שטיין", "אוהד מושקוביץ", "Eighth Day", "יוסף חיים שוואקי", "דוד ורדיגר"})
            ix.add(new SingerIndex.Singer(s, new File("/m/singers/" + s)));
        so = new Sorter(ix, none, null, true);
    }

    Sorter.Plan p(String file, String artist, String title) {
        Song s = new Song();
        s.file = new File("/m/mess/" + file);
        s.tags.artist = artist;
        s.tags.title = title;
        return so.plan(s);
    }

    void folder(String want, String file, String artist, String title, boolean sure) {
        Sorter.Plan p = p(file, artist, title);
        String d = file + " | " + artist + " -> " + p.kind + " " + (p.chosen == null ? null : p.chosen.name + " " + p.chosen.score);
        assertEquals(d, Sorter.Kind.FOLDER, p.kind);
        assertEquals(d, want, p.chosen.name);
        assertEquals(d, !sure, p.unsure);
    }

    void kind(Sorter.Kind k, String names, String file, String artist, String title) {
        Sorter.Plan p = p(file, artist, title);
        StringBuilder b = new StringBuilder();
        for (Sorter.Pick x : p.picks) b.append(b.length() > 0 ? "|" : "").append(x.name);
        assertEquals(file, k + " " + names, p.kind + " " + b);
    }

    @Test public void oneSingerWithFolder() {
        folder("אברהם פריד", "track01.mp3", "אברהם פריד", "אבא", true);
        folder("אברהם פריד", "אברהם פריד - אבא.mp3", null, null, true);
        folder("אברהם פריד", "אבא - אברהם פריד.mp3", null, null, true);
        folder("אברהם פריד", "אברהם פריד-אבא.mp3", null, null, true);
        folder("אברהם פריד", "01. פריד אברהם – אבא (קליפ רשמי).mp3", null, null, true);
        folder("אברהם פריד", "אברהם_פריד_אבא_www.mp3music.co.il.mp3", null, null, true);
        folder("אברהם פריד", "אבא של אברהם פרייד.mp3", null, null, true);
        folder("אברהם פריד", "x.mp3", "Avraham Fried", "Aba", true);
        folder("אברהם פריד", "Avraham Fried - Aba.mp3", null, null, true);
        folder("יעקב שוואקי", "Yaakov Shwekey - Cry No More [Official Video].mp3", null, null, true);
        folder("מרדכי בן דוד", "Mordechai Ben David - Unity.mp3", null, null, true);
        folder("איציק דדיה", "איציק דדייה - שובי.mp3", "Unknown Artist", null, true);
        folder("ישי ריבו", "ישי ריבו - סיבת הסיבות.mp3", "אמנים שונים", null, true);
        folder("אברהם פריד", "x.mp3", "הזמר אברהם פריד", null, true);
        folder("בנצי שטיין", "בן צי שטיין - שיר.mp3", null, null, true);
        folder("Eighth Day", "8th - ya'alili.mp3", "Eighth Day", null, true);
        folder("דוד ורדיגר", "דוד ורדיגר - שיר.mp3", null, null, true);
        folder("יוסף חיים שוואקי", "יוסף חיים שוואקי - שיר.mp3", null, null, true);
    }

    @Test public void brokenHebrewInTag() throws Exception {
        folder("אברהם פריד", "a.mp3", new String("אברהם פריד".getBytes("windows-1255"), "ISO-8859-1"), null, true);
    }

    @Test public void weakEvidenceIsFlagged() {
        folder("אברהם פריד", "פריד - אבא.mp3", null, null, false);
        folder("שלום", "שלום עליכם.mp3", null, null, false);
    }

    @Test public void severalSingers() {
        kind(Sorter.Kind.CHOOSE, "אברהם פריד|מרדכי בן דוד", "אברהם פריד ומרדכי בן דוד - ביחד.mp3", null, null);
        kind(Sorter.Kind.CHOOSE, "ליפא שמלצר|אברהם פריד", "ליפא שמלצר & אברהם פריד - שיר.mp3", null, null);
        kind(Sorter.Kind.CHOOSE, "ישי ריבו|מידד טסה", "a.mp3", "ישי ריבו, מידד טסה", "שיר");
        kind(Sorter.Kind.CHOOSE, "ישי ריבו|מידד טסה", "a.mp3", "ישי ריבו", "שיר (feat. מידד טסה)");
        kind(Sorter.Kind.CHOOSE, "ישי ריבו|מידד טסה", "ישי ריבו מארח את מידד טסה - שיר.mp3", null, null);
        kind(Sorter.Kind.FOLDER, "קובי ברומר|אברהם פריד", "קובי ברומר ואברהם פריד - שיר.mp3", null, null);
        assertEquals("אברהם פריד", p("קובי ברומר ואברהם פריד - שיר.mp3", null, null).chosen.name);
        assertEquals("ליפא שמלצר", p("ליפא שמלצר & אברהם פריד - שיר.mp3", null, null).chosen.name);
    }

    @Test public void noFolderAndUnknown() {
        kind(Sorter.Kind.NO_FOLDER, "קובי ברומר", "קובי ברומר - שיר.mp3", null, null);
        assertEquals(none, p("קובי ברומר - שיר.mp3", null, null).dest);
        kind(Sorter.Kind.NO_FOLDER, "קובי ברומר", "a.mp3", "קובי ברומר", "שלום עליכם");
        kind(Sorter.Kind.UNKNOWN, "", "AUD-20210403-WA0012.mp3", null, null);
        kind(Sorter.Kind.UNKNOWN, "", "הקלטה 12.mp3", null, null);
        kind(Sorter.Kind.UNKNOWN, "", "track 04.mp3", "Unknown", null);
        assertNull(p("track 04.mp3", null, null).dest);
    }

    @Test public void knownNameInFileBeatsJunkTag() {
        folder("אברהם פריד", "אברהם פריד - אבא.mp3", "פורום נגן", "אבא", true);
    }

    @Test public void corrections() {
        Map<String, String> fix = new HashMap<>();
        Song s = new Song();
        s.file = new File("/m/mess/הקלטה.mp3");
        fix.put(Sorter.fixKey(s), "ישי ריבו");
        so = new Sorter(ix, none, fix, true);
        folder("ישי ריבו", "הקלטה.mp3", null, null, true);
        ix.alias("MBD", "מרדכי בן דוד");
        folder("מרדכי בן דוד", "MBD - Moshiach.mp3", null, null, true);
    }

    @Test public void cleaning() {
        assertEquals("אברהם פריד - אבא", NameParser.clean("אברהם_פריד_-_אבא_(Official_Video)_320kbps"));
        assertEquals("אברהם פריד - אבא", NameParser.clean("אברהם פריד - אבא (1)"));
        assertEquals("אברהם פריד - אבא", NameParser.clean("אברהם פריד - אבא [www.site.co.il]"));
        assertEquals("אבא", NameParser.parse("03 - אבא").clean);
        assertEquals("03", NameParser.parse("03 - אבא").track);
        assertEquals("40 שנה", NameParser.parse("40 שנה").clean);
        assertEquals("אבא (ווקאלי)", NameParser.clean("אבא (ווקאלי)"));
        assertEquals("עם ישראל חי", NameParser.clean("עם ישראל חי"));
    }

    /** 2000 שירים מול 400 תיקיות. נמדד במחשב; מגן מפני האטה גסה. */
    @Test public void speed() {
        String[] first = {"אברהם", "מרדכי", "יעקב", "שמואל", "חיים", "יוסף", "דוד", "שלמה", "אליהו", "נתנאל", "עמירן", "בנימין", "איציק", "קובי", "מוטי", "יניב", "אהרן", "ליפא", "אוהד", "משה"};
        String[] last = {"פריד", "כהן", "לוי", "שטיינמץ", "רזאל", "דביר", "ישראל", "מילר", "גרטנר", "הרשקוביץ", "ברומר", "ויס", "מושקוביץ", "גוטמן", "רוטבליט", "קליין", "פרץ", "אזולאי", "שוורץ", "מנדלבוים"};
        for (String a : first) for (String b : last) ix.add(new SingerIndex.Singer(a + " " + b, new File("/m/singers/x")));
        long t = System.nanoTime();
        for (int i = 0; i < 2000; i++) p("זמר" + i + " אלמוני - שיר יפה מספר " + i + ".mp3", null, null);
        long ms = (System.nanoTime() - t) / 1000000;
        System.out.println("speed " + ms + "ms");
        assertTrue(ms + "ms", ms < 6000);
    }
}
