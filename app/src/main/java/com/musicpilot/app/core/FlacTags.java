package com.musicpilot.app.core;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

final class FlacTags {
    private FlacTags() {}

    private static final class Block { int type, len; long at; }

    private static long base(RandomAccessFile r) throws IOException {
        byte[] h = TagIO.at(r, 0, 10);
        return TagIO.is(h, 0, "ID3") ? 10 + TagIO.syncsafe(h, 6) : 0;
    }

    /** ‎last[0] = תחילת הצליל. */
    private static List<Block> blocks(RandomAccessFile r, long[] last) throws IOException {
        List<Block> l = new ArrayList<>();
        long p = base(r) + 4;
        while (true) {
            byte[] h = TagIO.at(r, p, 4);
            Block b = new Block();
            b.type = h[0] & 0x7F;
            b.len = TagIO.be24(h, 1);
            b.at = p + 4;
            l.add(b);
            p = b.at + b.len;
            if (p > r.length()) throw new IOException("flac");
            if ((h[0] & 0x80) != 0) break;
        }
        last[0] = p;
        return l;
    }

    static void read(RandomAccessFile r, Song s, boolean cover) throws IOException {
        long[] end = new long[1];
        Song.AudioInfo a = s.audio;
        a.codec = "FLAC";
        a.lossless = true;
        boolean pic = false;
        byte[] picData = null;
        for (Block b : blocks(r, end)) {
            if (b.type == 0) {
                byte[] d = TagIO.at(r, b.at, b.len);
                a.sampleRate = (d[10] & 0xFF) << 12 | (d[11] & 0xFF) << 4 | (d[12] & 0xF0) >> 4;
                a.channels = ((d[12] & 0x0E) >> 1) + 1;
                long n = (long) (d[13] & 0x0F) << 32 | (TagIO.be32(d, 14) & 0xFFFFFFFFL);
                if (a.sampleRate > 0) a.duration = n * 1000 / a.sampleRate;
            } else if (b.type == 4) VorbisComment.parse(TagIO.at(r, b.at, b.len), 0).apply(s.tags, false);
            else if (b.type == 6) {
                pic = true;
                if (cover && picData == null) picData = picture(TagIO.at(r, b.at, b.len));
            }
        }
        s.tags.hasCover = pic;
        s.tags.cover = picData;
        a.start = end[0];
        a.end = r.length();
    }

    static byte[] picture(byte[] d) {
        int p = 4;
        p += 4 + TagIO.be32(d, p);
        p += 4 + TagIO.be32(d, p);
        p += 16;
        int n = TagIO.be32(d, p);
        if (n <= 0 || p + 4 + n > d.length) return null;
        byte[] b = new byte[n];
        System.arraycopy(d, p + 4, b, 0, n);
        return b;
    }

    static byte[] pictureBlock(byte[] img) {
        TagIO.Buf b = new TagIO.Buf();
        String m = Tags.mime(img);
        b.i32(3); b.i32(m.length()); b.str(m); b.i32(0);
        b.i32(0); b.i32(0); b.i32(24); b.i32(0);
        b.i32(img.length); b.all(img);
        return b.toByteArray();
    }

    private static void head(OutputStream o, int type, int len, boolean last) throws IOException {
        if (len > 0xFFFFFF) throw new IOException("block size");
        o.write(type | (last ? 0x80 : 0)); o.write(len >> 16); o.write(len >> 8); o.write(len);
    }

    static void write(RandomAccessFile r, OutputStream o, Tags c) throws IOException {
        long[] end = new long[1];
        List<Block> l = blocks(r, end);
        VorbisComment v = new VorbisComment();
        for (Block b : l) if (b.type == 4) { v = VorbisComment.parse(TagIO.at(r, b.at, b.len), 0); break; }
        v.update(c, false);
        o.write(TagIO.utf8("fLaC"));
        for (Block b : l) {
            if (b.type == 4 || b.type == 1 || (b.type == 6 && c.cover != null)) continue;
            head(o, b.type, b.len, false);
            TagIO.copy(r, o, b.at, b.at + b.len);
        }
        byte[] vb = v.bytes();
        head(o, 4, vb.length, false);
        o.write(vb);
        if (c.cover != null && c.cover.length > 0) {
            byte[] p = pictureBlock(c.cover);
            head(o, 6, p.length, false);
            o.write(p);
        }
        head(o, 1, 1024, true);
        o.write(new byte[1024]);
        TagIO.copy(r, o, end[0], r.length());
    }
}
