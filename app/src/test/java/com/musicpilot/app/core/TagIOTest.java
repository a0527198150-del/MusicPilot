package com.musicpilot.app.core;

import static org.junit.Assert.*;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.Arrays;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class TagIOTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    static final String[] WRITABLE = {"cbr.mp3", "vbr24.mp3", "bare.mp3", "plain.m4a", "fast.m4a", "lossless.m4a", "a.flac", "a.ogg", "a.opus", "a.wav", "a.aac"};

    static File fixture(TemporaryFolder t, String n) throws Exception {
        File f = new File(t.getRoot(), n);
        try (InputStream i = TagIOTest.class.getResourceAsStream("/audio/" + n); FileOutputStream o = new FileOutputStream(f)) {
            byte[] b = new byte[8192];
            for (int k; (k = i.read(b)) > 0; ) o.write(b, 0, k);
        }
        return f;
    }

    static byte[] audio(File f) throws Exception {
        Song s = TagIO.read(f);
        RandomAccessFile r = new RandomAccessFile(f, "r");
        byte[] b = TagIO.at(r, s.audio.start, (int) (s.audio.end - s.audio.start));
        r.close();
        return b;
    }

    @Test public void readsTagsAndInfo() throws Exception {
        for (String n : new String[]{"cbr.mp3", "vbr24.mp3", "plain.m4a", "fast.m4a", "a.flac", "a.ogg", "a.opus", "a.wma"}) {
            Song s = TagIO.read(fixture(tmp, n));
            assertEquals(n, "שיר לדוגמה", s.tags.title);
            assertEquals(n, "אברהם פריד", s.tags.artist);
        }
        for (String n : new String[]{"cbr.mp3", "vbr24.mp3", "bare.mp3", "plain.m4a", "lossless.m4a", "a.flac", "a.ogg", "a.opus", "a.wav", "a.wma", "a.aac"}) {
            Song s = TagIO.read(fixture(tmp, n));
            assertEquals(n + " duration " + s.audio.duration, 1500, s.audio.duration, 130);
            assertTrue(n + " bitrate " + s.audio.bitrate, s.audio.bitrate > 5000);
            assertTrue(n, s.audio.sampleRate >= 44100);
        }
        assertEquals(128000, TagIO.read(fixture(tmp, "cbr.mp3")).audio.bitrate);
        assertEquals("3", TagIO.read(fixture(tmp, "cbr.mp3")).tags.track.split("/")[0]);
    }

    @Test public void writeKeepsAudioAndOtherFields() throws Exception {
        byte[] img = new byte[30000];
        img[0] = (byte) 0x89; img[1] = 'P'; img[2] = 'N'; img[3] = 'G';
        for (int i = 4; i < img.length; i++) img[i] = (byte) (i * 7);
        for (String n : WRITABLE) {
            File f = fixture(tmp, n), out = new File(tmp.getRoot(), "out_" + n), out2 = new File(tmp.getRoot(), "out2_" + n);
            assertTrue(n, TagIO.canWrite(f));
            Song before = TagIO.read(f);
            byte[] a = audio(f);
            Tags c = new Tags();
            c.artist = "מרדכי בן דוד";
            c.album = "אלבום חדש ולו שם ארוך ".trim();
            c.cover = img;
            TagIO.write(f, out, c);
            Song s = TagIO.read(out, true);
            assertEquals(n, "מרדכי בן דוד", s.tags.artist);
            assertEquals(n, "אלבום חדש ולו שם ארוך", s.tags.album);
            assertEquals(n, before.tags.title, s.tags.title);
            assertArrayEquals(n + " cover", img, s.tags.cover);
            assertEquals(n, before.audio.duration, s.audio.duration, 60);
            if (!n.startsWith("a.o")) assertArrayEquals(n + " audio", a, audio(out));
            // חזרה למצב הקודם
            Tags u = new Tags();
            u.artist = Tags.nn(before.tags.artist);
            u.album = Tags.nn(before.tags.album);
            u.cover = new byte[0];
            TagIO.write(out, out2, u);
            Song z = TagIO.read(out2, true);
            assertTrue(n, before.tags.sameText(z.tags));
            assertFalse(n, z.tags.hasCover);
            if (!n.startsWith("a.o")) assertArrayEquals(n, a, audio(out2));
        }
    }

    @Test public void id3v1IsMergedAndCp1255Repaired() throws Exception {
        File f = fixture(tmp, "bare.mp3");
        try (FileOutputStream o = new FileOutputStream(f, true)) {
            byte[] t = new byte[128];
            t[0] = 'T'; t[1] = 'A'; t[2] = 'G';
            byte[] x = "אברהם פריד".getBytes("windows-1255");
            System.arraycopy(x, 0, t, 33, x.length);
            o.write(t);
        }
        Song s = TagIO.read(f);
        assertEquals("אברהם פריד", Mojibake.repair(s.tags.artist));
        File out = new File(tmp.getRoot(), "o.mp3");
        Tags c = new Tags();
        c.title = "אבא";
        TagIO.write(f, out, c);
        assertEquals("אברהם פריד", Mojibake.repair(TagIO.read(out).tags.artist));
        assertEquals("אבא", TagIO.read(out).tags.title);
    }

    @Test public void damagedFilesNeverThrow() throws Exception {
        for (String n : WRITABLE) {
            byte[] all = java.nio.file.Files.readAllBytes(fixture(tmp, n).toPath());
            java.util.Random rnd = new java.util.Random(5);
            for (int k = 0; k < 60; k++) {
                byte[] b = Arrays.copyOf(all, k % 2 == 0 ? rnd.nextInt(all.length) : all.length);
                for (int j = 0; j < 12 && b.length > 0; j++) b[rnd.nextInt(Math.min(b.length, 3000))] = (byte) rnd.nextInt();
                File f = new File(tmp.getRoot(), "bad." + NameParser.ext(n));
                java.nio.file.Files.write(f.toPath(), b);
                assertNotNull(TagIO.read(f, true));
                TagIO.canWrite(f);
                Tags c = new Tags();
                c.title = "x";
                try { TagIO.write(f, new File(tmp.getRoot(), "w"), c); } catch (java.io.IOException e) { /* סירוב מסודר */ }
            }
        }
    }

    private File withTag(byte[] tag) throws Exception {
        File f = new File(tmp.getRoot(), "t.mp3");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(tag); o.write(java.nio.file.Files.readAllBytes(fixture(tmp, "bare.mp3").toPath())); }
        return f;
    }

    private static byte[] tag(int ver, int flags, byte[] body) {
        TagIO.Buf b = new TagIO.Buf();
        b.str("ID3"); b.write(ver); b.write(0); b.write(flags);
        int n = body.length;
        b.write(n >> 21 & 127); b.write(n >> 14 & 127); b.write(n >> 7 & 127); b.write(n & 127);
        b.all(body);
        return b.toByteArray();
    }

    @Test public void oldId3v22() throws Exception {
        TagIO.Buf b = new TagIO.Buf();
        b.str("TT2"); b.write(0); b.write(0); b.write(5); b.write(0); b.str("Song");
        b.str("TP1"); b.write(0); b.write(0); b.write(7); b.write(0); b.str("Singer");
        b.str("PIC"); b.write(0); b.write(0); b.write(9); b.write(0); b.str("PNG"); b.write(3); b.write(0); b.write(9); b.write(8); b.write(7);
        File f = withTag(tag(2, 0, b.toByteArray()));
        Song s = TagIO.read(f, true);
        assertEquals("Song", s.tags.title);
        assertEquals("Singer", s.tags.artist);
        assertArrayEquals(new byte[]{9, 8, 7}, s.tags.cover);
        Tags c = new Tags();
        c.title = "שיר";
        File o = new File(tmp.getRoot(), "o.mp3");
        TagIO.write(f, o, c);
        s = TagIO.read(o, true);
        assertEquals("Singer", s.tags.artist);
        assertEquals("שיר", s.tags.title);
        assertArrayEquals(new byte[]{9, 8, 7}, s.tags.cover);
    }

    @Test public void unsynchronisedTag() throws Exception {
        // UTF-16 עם BOM: ה-FF שבתחילתו נכתב כ-FF 00
        TagIO.Buf b = new TagIO.Buf();
        b.str("TIT2"); b.i32(5); b.write(0); b.write(0); b.write(1); b.write(0xFF); b.write(0); b.write(0xFE); b.write(0xD0); b.write(5);
        b.str("TPE1"); b.i32(3); b.write(0); b.write(0); b.write(0); b.str("AB");
        Song s = TagIO.read(withTag(tag(3, 0x80, b.toByteArray())));
        assertEquals("א", s.tags.title);
        assertEquals("AB", s.tags.artist);
    }

    @Test public void bigCoverIsSkippedButKnown() throws Exception {
        Tags c = new Tags();
        c.cover = new byte[900000];
        c.cover[0] = (byte) 0xFF;
        File a = new File(tmp.getRoot(), "a.mp3"), b = new File(tmp.getRoot(), "b.mp3");
        TagIO.write(fixture(tmp, "cbr.mp3"), a, c);
        c = new Tags();
        c.albumArtist = "אמן"; // נכתב אחרי התמונה
        TagIO.write(a, b, c);
        Song s = TagIO.read(b);
        assertTrue(s.tags.hasCover);
        assertNull(s.tags.cover);
        assertEquals("אמן", s.tags.albumArtist);
        assertEquals("שיר לדוגמה", s.tags.title);
        assertEquals(128000, s.audio.bitrate);
        assertEquals(900000, TagIO.cover(b).length);
    }

    @Test public void otherContainersAreNotMistakenForMp3() throws Exception {
        java.util.Random r = new java.util.Random(3);
        for (int k = 0; k < 60; k++) {
            TagIO.Buf b = new TagIO.Buf();
            b.str(k % 2 == 0 ? "FORM" : "XXXX"); b.i32(200000); b.str("AIFF");
            byte[] q = new byte[200000];
            for (int i = 0; i < q.length; i += 2) { int v = (int) (r.nextGaussian() * 20); q[i] = (byte) (v >> 8); q[i + 1] = (byte) v; }
            b.all(q);
            File f = new File(tmp.getRoot(), "x.aiff");
            java.nio.file.Files.write(f.toPath(), b.toByteArray());
            assertFalse(TagIO.canWrite(f));
            f = new File(tmp.getRoot(), "x.mp3");
            java.nio.file.Files.write(f.toPath(), b.toByteArray());
            assertFalse("" + k, TagIO.canWrite(f));
        }
    }

    @Test public void oldMetadataIsCarriedOver() throws Exception {
        File f = fixture(tmp, "bare.mp3"), o = new File(tmp.getRoot(), "o.mp3");
        byte[] t = new byte[128];
        System.arraycopy("TAG".getBytes(), 0, t, 0, 3);
        System.arraycopy("Hello".getBytes(), 0, t, 97, 5);
        t[126] = 7; t[127] = 17;
        try (FileOutputStream x = new FileOutputStream(f, true)) { x.write(t); }
        Tags c = new Tags();
        c.title = "שיר";
        TagIO.write(f, o, c);
        Song s = TagIO.read(o);
        assertEquals("7", s.tags.track);
        assertEquals("(17)", s.tags.genre);
        assertTrue(new String(java.nio.file.Files.readAllBytes(o.toPath()), "ISO-8859-1").contains("COMM"));

        File w = fixture(tmp, "a.wav");
        byte[] all = java.nio.file.Files.readAllBytes(w.toPath());
        TagIO.Buf b = new TagIO.Buf();
        b.str("INFO"); b.str("ICRD"); b.le32(4); b.str("1999"); b.str("IGNR"); b.le32(4); b.str("Folk");
        TagIO.Buf n = new TagIO.Buf();
        n.all(all); n.str("LIST"); n.le32(b.size()); n.all(b.toByteArray());
        java.nio.file.Files.write(w.toPath(), n.toByteArray());
        TagIO.write(w, o, c);
        s = TagIO.read(o);
        assertEquals("1999", s.tags.year);
        assertEquals("Folk", s.tags.genre);
        assertEquals("Singer", s.tags.artist);
    }
}
