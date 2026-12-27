package com.musicpilot.app.core;

import static org.junit.Assert.*;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class OpsTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    File state, music, a, b;

    @Before public void up() throws Exception {
        state = tmp.newFolder("state"); music = tmp.newFolder("music");
        a = new File(music, "a"); b = new File(music, "b");
        a.mkdirs(); b.mkdirs();
        Ops.forceCopy = false;
    }
    @After public void down() { Ops.forceCopy = false; }

    Ops open() throws Exception { return new Ops(state, new Ops.TrashDir() { public File forFile(File f) { return new File(music, ".trash"); } }); }
    static void put(File f, String s) throws Exception { try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes("UTF-8")); } }
    static String get(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), "UTF-8"); }

    @Test public void moveAndUndoAfterRestart() throws Exception {
        for (int mode = 0; mode < 2; mode++) {
            Ops.forceCopy = mode == 1;
            File s = new File(a, "שיר\tעם\\טאב " + mode + ".mp3"), d = new File(b, "x/" + s.getName());
            put(s, "data" + mode);
            s.setLastModified(1500000000000L);
            Ops o = open();
            Ops.Batch t = o.begin("sort");
            o.mkdir(t, d.getParentFile());
            o.move(t, s, d);
            assertFalse(s.exists());
            assertEquals("data" + mode, get(d));
            assertEquals(1500000000000L, d.lastModified());
            o = open();
            assertArrayEquals(new int[]{1, 0}, o.undo(o.history().get(0)));
            assertEquals("data" + mode, get(s));
            assertFalse("התיקייה שנוצרה נמחקה", d.getParentFile().exists());
            assertEquals(0, open().history().get(0).live());
        }
    }

    @Test public void neverOverwrites() throws Exception {
        File s = new File(a, "s.mp3"), d = new File(b, "s.mp3");
        put(s, "new"); put(d, "old");
        for (int mode = 0; mode < 2; mode++) {
            Ops.forceCopy = mode == 1;
            Ops o = open();
            try { o.move(o.begin("sort"), s, d); fail(); } catch (Ops.Failed e) { assertEquals(Ops.Why.EXISTS, e.why); }
            assertEquals("new", get(s)); assertEquals("old", get(d));
        }
        assertEquals("s (2).mp3", Ops.free(d).getName());
    }

    @Test public void undoWhenOldPlaceIsTaken() throws Exception {
        File s = new File(a, "s.mp3"), d = new File(b, "s.mp3");
        put(s, "1");
        Ops o = open();
        Ops.Batch t = o.begin("sort");
        o.move(t, s, d);
        put(s, "2");
        o.undo(t);
        assertEquals("2", get(s));
        assertEquals("1", get(new File(a, "s (2).mp3")));
    }

    @Test public void trashRestorePurge() throws Exception {
        File s = new File(a, "s.mp3"), s2 = new File(a, "t.mp3");
        put(s, "1"); put(s2, "2");
        Ops o = open();
        Ops.Batch t = o.begin("delete");
        o.trash(t, s); o.trash(t, s2);
        assertFalse(s.exists());
        assertTrue(new File(music, ".trash/.nomedia").exists());
        o = open();
        assertEquals(2, o.trashed().size());
        for (Ops.Op x : o.trashed()) if (x.src.equals(s)) assertTrue(o.undo(x)); else assertTrue(o.purge(x));
        assertEquals("1", get(s));
        assertFalse(s2.exists());
        assertEquals(0, open().trashed().size());
        assertArrayEquals(new int[]{0, 0}, o.undo(o.history().get(0)));
    }

    @Test public void trashSurvivesReinstall() throws Exception {
        File s = new File(a, "s.mp3"), t = new File(a, "t.mp3");
        put(s, "1");
        Ops o = open();
        o.trash(o.begin("delete"), s);
        new File(state, "journal.txt").delete(); // הסרה והתקנה מחדש
        o = open();
        assertEquals(0, o.trashed().size());
        assertEquals(1, o.adopt(new File(music, ".trash"), b));
        assertEquals(0, o.adopt(new File(music, ".trash"), b));
        put(t, "2");
        o.trash(o.begin("delete"), t);
        assertEquals(2, o.trashed().size());
        for (Ops.Op x : o.trashed()) assertTrue(o.undo(x));
        assertEquals("1", get(new File(b, "s.mp3")));
        assertEquals("2", get(t));
    }

    /** קריסה בכל נקודה אפשרית: כותבים ביומן כוונה בלי סיום ומשחזרים את מצב הקבצים. */
    @Test public void crashRecovery() throws Exception {
        File s = new File(a, "s.mp3"), d = new File(b, "s.mp3"), part = new File(b, ".s.mp3" + Ops.TMP);
        for (int stage = 0; stage < 4; stage++) {
            s.delete(); d.delete(); part.delete(); new File(state, "journal.txt").delete();
            put(new File(state, "journal.txt"), "B\t1\t5\tsort\nM\t2\t1\t4\t" + s + "\t" + d + "\t\\0\n" + (stage == 3 ? "M\t3\t1\t4\t/קט" : ""));
            if (stage == 0) put(s, "data");                       // לפני שהתחיל
            if (stage == 1) { put(s, "data"); put(part, "da"); }   // באמצע ההעתקה
            if (stage == 2) { put(s, "data"); put(d, "data"); }    // הועתק, המקור לא הוסר
            if (stage == 3) put(d, "data");                        // הועבר, לא סומן
            Ops o = open();
            assertEquals("stage " + stage, 1, (s.exists() ? 1 : 0) + (d.exists() ? 1 : 0));
            assertEquals("data", get(s.exists() ? s : d));
            assertFalse(part.exists());
            if (stage >= 2) { o.undo(o.history().get(0)); assertEquals("data", get(s)); }
        }
    }

    void journal(String more) throws Exception { put(new File(state, "journal.txt"), "B\t1\t5\tsort\n" + more); }
    static String mv(File s, File d, int size) { return "M\t2\t1\t" + size + "\t" + s + "\t" + d + "\t\\0\n"; }

    @Test public void powerCutAfterSourceWasRemoved() throws Exception {
        File s = new File(a, "s.mp3"), d = new File(b, "s.mp3");
        put(new File(b, ".s.mp3" + Ops.TMP), "data");
        journal(mv(s, d, 4));
        open();
        assertEquals("data", get(d));
    }

    @Test public void interruptedCaseRenameNeverDeletes() throws Exception {
        File s = new File(a, "abba.mp3"), d = new File(a, "ABBA.mp3"), bak = new File(a, ".ABBA.mp3" + Ops.BAK);
        put(bak, "data");
        journal(mv(s, d, 4));
        open();
        assertEquals("data", get(d));
        d.delete(); put(s, "data"); put(d, "data"); // כך זה נראה במערכת שלא מבדילה: שניהם "קיימים"
        journal(mv(s, d, 4));
        open();
        assertTrue(s.exists() && d.exists());
    }

    @Test public void interruptedUndo() throws Exception {
        File s = new File(a, "s.mp3"), d = new File(b, "s.mp3");
        put(d, "data"); put(new File(a, ".s.mp3" + Ops.TMP), "da");
        journal(mv(s, d, 4) + "S\t2\td\nS\t2\tr\t" + s + "\n");
        Ops o = open();
        assertFalse(new File(a, ".s.mp3" + Ops.TMP).exists());
        assertEquals(1, o.history().get(0).live());
        o.undo(o.history().get(0));
        assertEquals("data", get(s));
    }

    @Test public void cardNotConnectedKeepsTheQuestionOpen() throws Exception {
        File card = new File(music, "card"), s = new File(card, "s.mp3"), t = new File(card, ".trash/2_s.mp3.trash");
        journal("X\t2\t1\t4\t" + s + "\t" + t + "\t\\0\n");
        assertEquals(0, open().trashed().size());
        t.getParentFile().mkdirs(); put(t, "data");
        assertEquals(1, open().trashed().size());
    }

    @Test public void tornLastLineDoesNotSwallowTheNextBatch() throws Exception {
        journal("M\t2\t1\t4\t/קט");
        File s = new File(a, "s.mp3");
        put(s, "data");
        Ops o = open();
        o.trash(o.begin("delete"), s);
        assertEquals(1, open().trashed().size());
    }

    @Test public void undoDoesNotTouchAnotherSongInTheSamePlace() throws Exception {
        File p = TagIOTest.fixture(tmp, "cbr.mp3"), q = new File(b, "moved.mp3"), other = TagIOTest.fixture(tmp, "vbr24.mp3");
        String was = TagIO.read(p).tags.artist;
        Ops o = open();
        Ops.Batch t = o.begin("tags"), m = o.begin("sort"), t2 = o.begin("tags");
        Tags c = new Tags();
        c.artist = "חדש";
        o.tags(t, p, c);
        o.move(m, p, q);
        c = new Tags();
        c.title = "נערך אחר כך";
        o.tags(t2, q, c);
        assertTrue(other.renameTo(p));
        String keep = TagIO.read(p).tags.artist;
        assertArrayEquals(new int[]{1, 0}, o.undo(t));
        assertEquals("השיר האחר לא נגעו בו", keep, TagIO.read(p).tags.artist);
        assertEquals(was, TagIO.read(q).tags.artist);
        assertEquals("עריכה מאוחרת של שדה אחר נשמרת", "נערך אחר כך", TagIO.read(q).tags.title);
        put(q, "אחר לגמרי");
        assertArrayEquals(new int[]{0, 1}, o.undo(m));
        assertTrue(q.exists());
    }

    @Test public void failedReplaceBringsTheOldOneBack() throws Exception {
        File s = new File(a, "s.mp3"), d = new File(b, "s.mp3");
        put(d, "old");
        Ops o = open();
        try { o.replace(o.begin("sort"), s, d); fail(); } catch (Ops.Failed e) { assertEquals(Ops.Why.GONE, e.why); }
        assertEquals("old", get(d));
        put(s, "new");
        o.replace(o.begin("sort"), s, d);
        assertEquals("new", get(d));
        assertEquals(1, o.trashed().size());
    }

    @Test public void crashWithDifferentFileAtDestinationKeepsBoth() throws Exception {
        File s = new File(a, "s.mp3"), d = new File(b, "s.mp3");
        put(s, "aaaa"); put(d, "bbbb");
        put(new File(state, "journal.txt"), "B\t1\t5\tsort\nM\t2\t1\t4\t" + s + "\t" + d + "\t\\0\n");
        open();
        assertEquals("aaaa", get(s)); assertEquals("bbbb", get(d));
    }

    @Test public void tagsAndRenameUndoTogether() throws Exception {
        for (String n : TagIOTest.WRITABLE) {
            File f = TagIOTest.fixture(tmp, n), g = new File(f.getParentFile(), "חדש " + n);
            Song before = TagIO.read(f);
            Ops o = open();
            Ops.Batch t = o.begin("tags");
            Tags c = new Tags();
            c.artist = "חדש"; c.title = "כותרת"; c.cover = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
            o.tags(t, f, c);
            o.move(t, f, g);
            assertEquals("חדש", TagIO.read(g).tags.artist);
            o = open();
            assertArrayEquals(n, new int[]{2, 0}, o.undo(o.history().get(0)));
            Song after = TagIO.read(f, true);
            assertTrue(n, before.tags.sameText(after.tags));
            assertFalse(n, after.tags.hasCover);
            assertFalse(g.exists());
            for (File x : f.getParentFile().listFiles()) assertFalse(x.getName(), x.getName().endsWith(Ops.TMP) || x.getName().endsWith(Ops.BAK));
        }
    }

    @Test public void unsupportedFormatLeavesFileAlone() throws Exception {
        File f = TagIOTest.fixture(tmp, "a.wma");
        long c = Ops.crc(f);
        Tags t = new Tags();
        t.title = "x";
        Ops o = open();
        try { o.tags(o.begin("tags"), f, t); fail(); } catch (Ops.Failed e) { assertEquals(Ops.Why.FORMAT, e.why); }
        assertEquals(c, Ops.crc(f));
    }

    @Test public void names() {
        assertEquals("מב״ד - שיר מה", Ops.safeName("מב\"ד: שיר/מה?"));
        assertEquals("א", Ops.safeName("..א.. "));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 300; i++) b.append('א');
        assertEquals(100, Ops.safeName(b.toString()).length());
    }
}
