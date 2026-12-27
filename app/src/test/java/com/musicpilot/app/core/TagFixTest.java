package com.musicpilot.app.core;

import static org.junit.Assert.*;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

public class TagFixTest {
    SingerIndex ix;
    Sorter so;
    TagFix.Options op = new TagFix.Options();

    @Before public void up() {
        ix = new SingerIndex();
        for (String s : new String[]{"אברהם פריד", "מרדכי בן דוד", "ישי ריבו"}) ix.add(new SingerIndex.Singer(s, new File("/s/" + s)));
        so = new Sorter(ix, new File("/n"), null, true);
    }

    TagFix.Plan p(String file, String artist, String title, String album) {
        Song s = new Song();
        s.file = new File("/m/" + file);
        s.audio.codec = "MP3";
        s.tags.artist = artist; s.tags.title = title; s.tags.album = album;
        return new TagFix(op, ix, so).plan(s);
    }

    void check(TagFix.Plan p, String name, String artist, String title) {
        assertEquals(name, p.name == null ? p.song.name() : p.name);
        assertEquals(artist, p.after.artist);
        assertEquals(title, p.after.title);
    }

    @Test public void fillsTagsFromName() {
        check(p("אברהם פריד - אבא.mp3", null, null, null), "אברהם פריד - אבא.mp3", "אברהם פריד", "אבא");
        check(p("אבא - אברהם פריד.mp3", null, null, null), "אברהם פריד - אבא.mp3", "אברהם פריד", "אבא");
        check(p("01_אברהם_פרייד_-_אבא_[www.x.co.il].mp3", "www.x.co.il", "Track 1", null), "אברהם פריד - אבא.mp3", "אברהם פריד", "אבא");
    }

    @Test public void fillsNameFromTags() {
        check(p("AUD-0012.mp3", "Avraham Fried", "אבא", null), "אברהם פריד - אבא.mp3", "אברהם פריד", "אבא");
        check(p("x.MP3", "אברהם פריד", "אברהם פריד - אבא", null), "אברהם פריד - אבא.MP3", "אברהם פריד", "אבא");
    }

    @Test public void encoding() throws Exception {
        String a = new String("ישי ריבו".getBytes("windows-1255"), "ISO-8859-1"), t = new String("לב".getBytes("UTF-8"), "ISO-8859-1");
        TagFix.Plan p = p("track.mp3", a, t, null);
        check(p, "ישי ריבו - לב.mp3", "ישי ריבו", "לב");
        assertTrue((p.why & TagFix.ENCODING) != 0);
    }

    @Test public void keepsVersionWordAndSeveralSingers() {
        check(p("אברהם פריד - אבא (ווקאלי).mp3", "אברהם פריד", "אבא", null), "אברהם פריד - אבא (ווקאלי).mp3", "אברהם פריד", "אבא");
        check(p("a.mp3", "אברהם פריד & מרדכי בן דוד", "יחד", null), "אברהם פריד & מרדכי בן דוד - יחד.mp3", "אברהם פריד & מרדכי בן דוד", "יחד");
    }

    @Test public void nothingToDo() {
        TagFix.Plan p = p("אברהם פריד - אבא.mp3", "אברהם פריד", "אבא", "אלבום");
        assertFalse(p.any());
        assertEquals(0, p.why);
        assertFalse(p("הקלטה.mp3", null, "הקלטה", null).any());
        assertFalse(p("AUD-20210403-WA0012.mp3", null, null, null).any());
    }

    @Test public void conflictIsUnsure() {
        TagFix.Plan p = p("אברהם פריד - אבא.mp3", "אברהם פריד", "משהו אחר", null);
        assertTrue(p.unsure);
        assertFalse(p.selected);
    }

    @Test public void newSingers() {
        List<Sorter.Plan> l = new ArrayList<>();
        for (String n : new String[]{"קובי ברומר - א", "קובי ברומר - ב", "קובי ברומר ויניב בן משיח - ג", "קובי בורמר - ד", "ישי ריבו - ה", "דני - ו"}) {
            Song s = new Song();
            s.file = new File("/n/" + n + ".mp3");
            l.add(so.plan(s));
        }
        HashSet<String> ig = new HashSet<>();
        ig.add(Text.norm("דני"));
        List<NewSingers.Entry> e = NewSingers.list(l, ig);
        assertEquals("ישי ריבו", e.get(0).name);
        assertNotNull(e.get(0).singer);
        assertEquals("קובי ברומר", e.get(1).name);
        assertEquals(3, e.get(1).songs.size());
        assertEquals(4, e.size());
        NewSingers.Entry m = null;
        for (NewSingers.Entry x : e) if (x.similar != null) m = x;
        assertEquals("קובי בורמר", m.name);
        NewSingers.merge(e, m);
        assertEquals(4, e.get(1).songs.size());
    }
}
