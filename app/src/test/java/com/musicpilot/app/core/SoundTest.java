package com.musicpilot.app.core;

import static org.junit.Assert.*;

import java.io.File;
import java.util.Random;
import org.junit.Test;

/** צליל מלאכותי, בלי קבצים. בדיקה מול קידוד אמיתי נמצאת ב-tools/sound-check.sh. */
public class SoundTest {
    /** "שיר": אקורדים אקראיים עם הרמוניות, לפי זרע. */
    static float[] song(int seed, int sec, float noise, int lead) {
        int sr = 11025;
        Random r = new Random(seed), z = new Random(99);
        float[] x = new float[sr * sec + lead];
        double[] f = new double[5], ph = new double[5];
        for (int i = lead; i < x.length; i++) {
            if ((i - lead) % (sr / 3) == 0) for (int k = 0; k < 5; k++) f[k] = 200 * Math.pow(2, r.nextInt(40) / 12.0);
            double v = 0;
            for (int k = 0; k < 5; k++) { ph[k] += 2 * Math.PI * f[k] / sr; v += Math.sin(ph[k]) + 0.4 * Math.sin(2 * ph[k]); }
            x[i] = (float) (v / 12 + noise * (z.nextGaussian()));
        }
        return x;
    }

    static int[] print(float[] x) { Fingerprint f = new Fingerprint(11025); f.feed(x, x.length); return f.result(); }

    @Test public void sameSongSurvivesNoiseVolumeAndDelay() {
        int[] a = print(song(1, 30, 0, 0)), b = print(song(1, 30, 0.02f, 3000)), c = print(song(2, 30, 0, 0));
        assertTrue("" + Fingerprint.distance(a, b, 110), Fingerprint.distance(a, b, 110) < Duplicates.SAME);
        assertTrue("" + Fingerprint.distance(a, c, 110), Fingerprint.distance(a, c, 110) > Duplicates.NEAR);
        assertTrue(Fingerprint.flat(print(new float[11025 * 30])));
    }

    static Song song(String path, int kbps, long dur, int cutoff) {
        Song s = new Song();
        s.file = new File(path);
        s.audio.codec = "MP3"; s.audio.bitrate = kbps * 1000; s.audio.duration = dur; s.cutoff = cutoff;
        s.size = kbps * dur / 8;
        s.audio.end = s.size;
        return s;
    }

    @Test public void keepsBetterCopy() {
        Duplicates.Group g = new Duplicates.Group(Duplicates.Level.SAME_SOUND);
        File sing = new File("/s");
        g.songs.add(song("/a/x.mp3", 128, 200000, 16000));
        g.songs.add(song("/a/y.mp3", 320, 200000, 0));
        Duplicates.rank(g, sing);
        assertEquals(1, g.keep);
        g.songs.clear(); // 320 מנופח מול 128 אמיתי: שווים, ונשמר זה שבתיקיית הזמר
        g.songs.add(song("/a/y.mp3", 320, 200000, 16000));
        g.songs.add(song("/s/k/x.mp3", 128, 200000, 16000));
        assertTrue(Quality.inflated(g.songs.get(0)));
        assertFalse(Quality.inflated(g.songs.get(1)));
        Duplicates.rank(g, sing);
        assertEquals(1, g.keep);
        g.songs.clear(); // קובץ קטוע לא מנצח
        g.songs.add(song("/s/k/y.mp3", 320, 90000, 0));
        g.songs.add(song("/a/x.mp3", 192, 200000, 0));
        Duplicates.rank(g, sing);
        assertEquals(1, g.keep);
    }

    @Test public void nameKeys() {
        Song a = song("/a/אברהם פריד - אבא.mp3", 1, 1, 0), b = song("/a/אבא - אברהם פריד (ווקאלי).mp3", 1, 1, 0), c = song("/b/x.mp3", 1, 1, 0);
        c.tags.artist = "אברהם פריד"; c.tags.title = "אבא (לייב)";
        assertEquals(Duplicates.nameKey(a), Duplicates.nameKey(b));
        assertEquals(Duplicates.nameKey(a), Duplicates.nameKey(c));
        assertNull(Duplicates.nameKey(song("/b/track 1.mp3", 1, 1, 0)));
        assertNotEquals(Duplicates.version(a), Duplicates.version(b));
    }
}
