package com.musicpilot.app.core;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

final class WavTags {
    private WavTags() {}

    static void read(RandomAccessFile r, Song s, boolean cover) throws IOException {
        Song.AudioInfo a = s.audio;
        a.codec = "WAV";
        a.lossless = true;
        long p = 12, len = r.length();
        int rate = 0;
        while (p + 8 <= len) {
            byte[] h = TagIO.at(r, p, 8);
            long n = TagIO.le32(h, 4) & 0xFFFFFFFFL;
            if (p + 8 + n > len) n = len - p - 8;
            if (TagIO.is(h, 0, "fmt ")) {
                byte[] f = TagIO.at(r, p + 8, 16);
                a.channels = TagIO.le16(f, 2);
                a.sampleRate = TagIO.le32(f, 4);
                rate = TagIO.le32(f, 8);
            } else if (TagIO.is(h, 0, "data")) {
                a.start = p + 8;
                a.end = p + 8 + n;
                if (rate > 0) { a.duration = n * 1000 / rate; a.bitrate = rate * 8; }
            } else if (id3(h)) {
                Mp3Tags.Id3 t = Mp3Tags.parse(r, p + 8);
                if (t != null) Mp3Tags.apply(t, s.tags, cover);
            } else if (TagIO.is(h, 0, "LIST") && n < 1 << 20 && n > 4) {
                byte[] b = TagIO.at(r, p + 8, (int) n);
                if (TagIO.is(b, 0, "INFO")) for (int q = 4; q + 8 <= b.length; ) {
                    int k = TagIO.le32(b, q + 4);
                    if (k < 0 || q + 8 + k > b.length) break;
                    String v = TagIO.str(b, q + 8, k, "ISO-8859-1").replace("\u0000", "");
                    byte[] raw = Mojibake.toBytes(v);
                    String u = raw == null ? null : Mojibake.utf8(raw);
                    if (u != null) v = u;
                    if (TagIO.is(b, q, "INAM") && s.tags.title == null) s.tags.title = v;
                    if (TagIO.is(b, q, "IART") && s.tags.artist == null) s.tags.artist = v;
                    if (TagIO.is(b, q, "IPRD") && s.tags.album == null) s.tags.album = v;
                    if (TagIO.is(b, q, "ICRD") && s.tags.year == null) s.tags.year = v;
                    if (TagIO.is(b, q, "IGNR") && s.tags.genre == null) s.tags.genre = v;
                    if ((TagIO.is(b, q, "ITRK") || TagIO.is(b, q, "IPRT")) && s.tags.track == null) s.tags.track = v;
                    if (TagIO.is(b, q, "ICMT")) s.tags.comment = v;
                    q += 8 + k + (k & 1);
                }
            }
            p += 8 + n + (n & 1);
        }
    }

    private static boolean id3(byte[] h) { return TagIO.is(h, 0, "id3 ") || TagIO.is(h, 0, "ID3 "); }

    static void write(RandomAccessFile r, OutputStream o, Tags c) throws IOException {
        Song s = new Song();
        s.file = new java.io.File("x");
        read(r, s, false);
        Tags m = c.copy();
        if (m.title == null) m.title = s.tags.title;
        if (m.artist == null) m.artist = s.tags.artist;
        if (m.album == null) m.album = s.tags.album;
        if (m.year == null) m.year = s.tags.year;
        if (m.genre == null) m.genre = s.tags.genre;
        if (m.track == null) m.track = s.tags.track;
        m.comment = s.tags.comment;
        Mp3Tags.Id3 old = null;
        long p = 12, len = r.length(), keep = 4;
        // סיבוב ראשון: גודל; סיבוב שני: העתקה. רשימת INFO מוסרת כי תוכנה עבר לתגית
        for (int pass = 0; pass < 2; pass++) {
            p = 12;
            if (pass == 1) {
                byte[] tag = Mp3Tags.build(old, m);
                int pad = tag.length & 1;
                o.write(TagIO.utf8("RIFF"));
                TagIO.putLe32(o, (int) (keep + 8 + tag.length + pad));
                o.write(TagIO.utf8("WAVE"));
                while (p + 8 <= len) p = chunk(r, o, p, len);
                o.write(TagIO.utf8("id3 "));
                TagIO.putLe32(o, tag.length);
                o.write(tag);
                if (pad == 1) o.write(0);
                return;
            }
            while (p + 8 <= len) {
                byte[] h = TagIO.at(r, p, 8);
                long n = Math.min(TagIO.le32(h, 4) & 0xFFFFFFFFL, len - p - 8);
                if (id3(h)) old = Mp3Tags.parse(r, p + 8);
                else if (!info(r, h, p)) keep += 8 + n + (n & 1);
                p += 8 + n + (n & 1);
            }
        }
    }

    private static boolean info(RandomAccessFile r, byte[] h, long p) throws IOException {
        return TagIO.is(h, 0, "LIST") && p + 12 <= r.length() && TagIO.is(TagIO.at(r, p + 8, 4), 0, "INFO");
    }

    private static long chunk(RandomAccessFile r, OutputStream o, long p, long len) throws IOException {
        byte[] h = TagIO.at(r, p, 8);
        long n = Math.min(TagIO.le32(h, 4) & 0xFFFFFFFFL, len - p - 8);
        if (!id3(h) && !info(r, h, p)) {
            o.write(h, 0, 4);
            TagIO.putLe32(o, (int) n);
            TagIO.copy(r, o, p + 8, p + 8 + n);
            if ((n & 1) == 1) o.write(0);
        }
        return p + 8 + n + (n & 1);
    }
}
