package com.musicpilot.app.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class TextTest {
    @Test public void normalizes() {
        assertEquals("מבד", Text.norm("מב\"ד"));
        assertEquals("שלומ עליכמ", Text.norm("  שָׁלוֹם   עֲלֵיכֶם! "));
        assertEquals("beyonce", Text.norm("Beyoncé"));
    }

    @Test public void spelling() {
        String[][] same = {{"יעקב", "יעקוב"}, {"פריד", "פרייד"}, {"שוואקי", "שוואקי"}, {"שוואקי", "שווקי"}, {"מרדכי", "מורדכי"}, {"שמואל", "שמואלי"}, {"אוהד", "אהד"}};
        for (String[] p : same) assertTrue(p[0] + "~" + p[1], Text.similar(Text.norm(p[0]), Text.norm(p[1])) > 0);
        String[][] diff = {{"דוד", "דור"}, {"כהן", "דהן"}, {"לוי", "לב"}, {"פריד", "פרץ"}, {"מילר", "מיכל"}, {"שמחה", "שמעון"}, {"אברהם", "אפרים"}};
        for (String[] p : diff) assertEquals(p[0] + "!" + p[1], 0, Text.similar(Text.norm(p[0]), Text.norm(p[1])));
    }

    @Test public void transliteration() {
        String[][] same = {{"avraham", "אברהם"}, {"fried", "פריד"}, {"mordechai", "מרדכי"}, {"ben", "בן"}, {"david", "דוד"}, {"yaakov", "יעקב"},
                {"shwekey", "שוואקי"}, {"schmeltzer", "שמלצר"}, {"lipa", "ליפא"}, {"yisroel", "ישראל"}, {"israel", "ישראל"}, {"carlebach", "קרליבך"},
                {"miller", "מילר"}, {"werdyger", "ורדיגר"}, {"chaim", "חיים"}, {"haim", "חיים"}, {"itzik", "איציק"}, {"motty", "מוטי"}, {"steinmetz", "שטיינמץ"}};
        for (String[] p : same) assertTrue(p[0] + " " + Text.phonetic(p[0]) + "/" + Text.phonetic(Text.norm(p[1])),
                Text.samePhonetic(Text.phonetic(p[0]), Text.phonetic(Text.norm(p[1]))));
        assertFalse(Text.samePhonetic(Text.phonetic("fried"), Text.phonetic("פרץ")));
        assertFalse(Text.samePhonetic(Text.phonetic("miller"), Text.phonetic("כהנ")));
    }

    @Test public void mojibake() throws Exception {
        String o = "אברהם פריד - אבא";
        assertEquals(o, Mojibake.repair(new String(o.getBytes("windows-1255"), "ISO-8859-1")));
        assertEquals(o, Mojibake.repair(new String(o.getBytes("windows-1255"), "windows-1252")));
        assertEquals(o, Mojibake.repair(new String(o.getBytes("UTF-8"), "ISO-8859-1")));
        assertEquals("שוואקי", Mojibake.repair(new String(new String("שוואקי".getBytes("UTF-8"), "ISO-8859-1").getBytes("UTF-8"), "ISO-8859-1")));
        for (String s : new String[]{"Beyoncé", "Café del Mar", "Mötley Crüe", "Sigur Rós", "naïve", "שלום", "Hello", "", "Ænima", "Édith Piaf"})
            assertEquals(s, Mojibake.repair(s));
        assertTrue(Mojibake.isLost("????? ????"));
        assertFalse(Mojibake.isLost("מה? למה?"));
    }
}
