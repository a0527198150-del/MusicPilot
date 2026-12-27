package com.musicpilot.app.core;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** Ogg Vorbis ו-Opus. */
final class OggTags {
    private OggTags() {}

    private static final class Head {
        final List<byte[]> packets = new ArrayList<>();
        long next;
        int serial, pages;
        boolean opus;
    }

    /** קורא את חבילות הכותרת (3 ב-Vorbis, 2 ב-Opus). */
    private static Head head(RandomAccessFile r) throws IOException {
        Head h = new Head();
        TagIO.Buf cur = new TagIO.Buf();
        long p = 0;
        int need = 3;
        while (h.packets.size() < need) {
            byte[] g = TagIO.at(r, p, 27);
            if (!TagIO.is(g, 0, "OggS")) throw new IOException("ogg");
            int sn = g[26] & 0xFF;
            byte[] seg = TagIO.at(r, p + 27, sn);
            int serial = TagIO.le32(g, 14);
            if (h.pages == 0) h.serial = serial;
            else if (serial != h.serial) throw new IOException("multiplexed");
            h.pages++;
            long q = p + 27 + sn;
            for (int i = 0; i < sn; i++) {
                int n = seg[i] & 0xFF;
                cur.all(TagIO.at(r, q, n));
                q += n;
                if (n < 255) {
                    byte[] k = cur.toByteArray();
                    cur.reset();
                    if (h.packets.isEmpty()) {
                        h.opus = TagIO.is(k, 0, "OpusHead");
                        if (h.opus) need = 2;
                        else if (!TagIO.is(k, 1, "vorbis")) throw new IOException("codec");
                    }
                    if (h.packets.size() == need) throw new IOException("audio in header page");
                    h.packets.add(k);
                }
            }
            p = q;
        }
        if (cur.size() > 0) throw new IOException("audio in header page");
        h.next = p;
        return h;
    }

    static void read(RandomAccessFile r, Song s, boolean cover) throws IOException {
        Head h = head(r);
        Song.AudioInfo a = s.audio;
        byte[] id = h.packets.get(0);
        a.codec = h.opus ? "Opus" : "Vorbis";
        a.channels = h.opus ? id[9] : id[11];
        a.sampleRate = h.opus ? 48000 : TagIO.le32(id, 12);
        a.start = h.next;
        a.end = r.length();
        VorbisComment.parse(h.packets.get(1), h.opus ? 8 : 7).apply(s.tags, cover);
        // אורך: מיקום הדגימה בעמוד האחרון
        int n = (int) Math.min(1 << 16, r.length());
        byte[] b = TagIO.at(r, r.length() - n, n);
        for (int i = n - 27; i >= 0; i--) if (TagIO.is(b, i, "OggS")) {
            long gp = (TagIO.le32(b, i + 10) & 0xFFFFFFFFL) << 32 | (TagIO.le32(b, i + 6) & 0xFFFFFFFFL);
            if (gp > 0 && a.sampleRate > 0) { a.duration = gp * 1000 / a.sampleRate; break; }
        }
    }

    private static final int[] CRC = new int[256];
    static {
        for (int i = 0; i < 256; i++) {
            int c = i << 24;
            for (int j = 0; j < 8; j++) c = (c << 1) ^ (c < 0 ? 0x04C11DB7 : 0);
            CRC[i] = c;
        }
    }

    private static void page(OutputStream o, byte[] g) throws IOException {
        g[22] = g[23] = g[24] = g[25] = 0;
        int c = 0;
        for (byte x : g) c = (c << 8) ^ CRC[(c >>> 24) ^ (x & 0xFF)];
        g[22] = (byte) c; g[23] = (byte) (c >> 8); g[24] = (byte) (c >> 16); g[25] = (byte) (c >> 24);
        o.write(g);
    }

    static void write(RandomAccessFile r, OutputStream o, Tags c) throws IOException {
        Head h = head(r);
        VorbisComment v = VorbisComment.parse(h.packets.get(1), h.opus ? 8 : 7);
        v.update(c, true);
        TagIO.Buf k = new TagIO.Buf();
        if (h.opus) k.str("OpusTags"); else { k.write(3); k.str("vorbis"); }
        k.all(v.bytes());
        if (!h.opus) k.write(1);
        h.packets.set(1, k.toByteArray());

        // עמוד ראשון: חבילת הזיהוי לבדה. אחריו שאר הכותרות ברצף
        int seq = 0;
        seq = emit(o, h.serial, seq, h.packets.subList(0, 1), 2);
        seq = emit(o, h.serial, seq, h.packets.subList(1, h.packets.size()), 0);
        int shift = seq - h.pages;
        long p = h.next, len = r.length();
        while (p + 27 <= len) {
            byte[] g = TagIO.at(r, p, 27);
            if (!TagIO.is(g, 0, "OggS")) throw new IOException("ogg page");
            int sn = g[26] & 0xFF, body = 0;
            for (byte x : TagIO.at(r, p + 27, sn)) body += x & 0xFF;
            int total = 27 + sn + body;
            if (p + total > len) { if (shift == 0) TagIO.copy(r, o, p, len); break; }
            byte[] pg = TagIO.at(r, p, total);
            if (shift != 0 && TagIO.le32(pg, 14) == h.serial) {
                int q = TagIO.le32(pg, 18) + shift;
                pg[18] = (byte) q; pg[19] = (byte) (q >> 8); pg[20] = (byte) (q >> 16); pg[21] = (byte) (q >> 24);
                page(o, pg);
            } else o.write(pg);
            p += total;
        }
    }

    private static int emit(OutputStream o, int serial, int seq, List<byte[]> packets, int flags) throws IOException {
        TagIO.Buf lace = new TagIO.Buf(), data = new TagIO.Buf();
        for (byte[] k : packets) {
            for (int n = k.length; ; n -= 255) { lace.write(Math.min(n, 255)); if (n < 255) break; }
            data.all(k);
        }
        byte[] l = lace.toByteArray(), d = data.toByteArray();
        int li = 0, di = 0;
        boolean cont = false;
        while (li < l.length) {
            int n = Math.min(255, l.length - li), body = 0;
            boolean ends = false;
            for (int i = 0; i < n; i++) { int x = l[li + i] & 0xFF; body += x; if (x < 255) ends = true; }
            TagIO.Buf g = new TagIO.Buf();
            g.str("OggS"); g.write(0); g.write(flags | (cont ? 1 : 0));
            for (int i = 0; i < 8; i++) g.write(ends ? 0 : 0xFF);
            g.le32(serial); g.le32(seq++); g.le32(0); g.write(n);
            g.write(l, li, n);
            g.write(d, di, body);
            page(o, g.toByteArray());
            li += n;
            di += body;
            cont = (l[li - 1] & 0xFF) == 255;
        }
        return seq;
    }
}
