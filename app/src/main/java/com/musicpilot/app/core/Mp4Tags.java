package com.musicpilot.app.core;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** תגיות iTunes בקובצי M4A/MP4. */
final class Mp4Tags {
    private Mp4Tags() {}

    static final class Box {
        String type;
        long at, size;
        int head;
    }

    static List<Box> boxes(RandomAccessFile r, long from, long to) throws IOException {
        List<Box> l = new ArrayList<>();
        while (from + 8 <= to) {
            byte[] h = TagIO.at(r, from, 8);
            Box b = new Box();
            b.at = from;
            b.type = TagIO.str(h, 4, 4, "ISO-8859-1");
            b.size = TagIO.be32(h, 0) & 0xFFFFFFFFL;
            b.head = 8;
            if (b.size == 1) {
                byte[] x = TagIO.at(r, from + 8, 8);
                b.size = (TagIO.be32(x, 0) & 0xFFFFFFFFL) << 32 | (TagIO.be32(x, 4) & 0xFFFFFFFFL);
                b.head = 16;
            } else if (b.size == 0) b.size = to - from;
            if (b.size < b.head || from + b.size > to) throw new IOException("box");
            l.add(b);
            from += b.size;
        }
        return l;
    }

    static Box find(List<Box> l, String t) {
        for (Box b : l) if (b.type.equals(t)) return b;
        return null;
    }

    private static final String NAM = "\u00A9nam", ART = "\u00A9ART", ALB = "\u00A9alb", DAY = "\u00A9day", GEN = "\u00A9gen";

    static void read(RandomAccessFile r, Song s, boolean cover) throws IOException {
        List<Box> top = boxes(r, 0, r.length());
        Box moov = find(top, "moov"), mdat = find(top, "mdat");
        if (mdat != null) { s.audio.start = mdat.at + mdat.head; s.audio.end = mdat.at + mdat.size; }
        if (moov == null || moov.size > 64 << 20) return;
        byte[] m = TagIO.at(r, moov.at, (int) moov.size);
        s.audio.codec = "AAC";
        info(m, 8, m.length, s.audio, false);
        int[] il = path(m);
        if (il == null) return;
        Tags g = s.tags;
        for (int p = il[0] + 8; p + 8 <= il[0] + il[1]; ) {
            int n = TagIO.be32(m, p);
            if (n < 8 || p + n > il[0] + il[1]) break;
            String id = TagIO.str(m, p + 4, 4, "ISO-8859-1");
            int d = p + 8;
            if (n >= 24 && TagIO.is(m, d + 4, "data")) {
                int len = Math.min(TagIO.be32(m, d), n - 8) - 16;
                if (id.equals("covr")) {
                    g.hasCover = len > 0;
                    if (cover && len > 0) { g.cover = new byte[len]; System.arraycopy(m, d + 16, g.cover, 0, len); }
                } else if (id.equals("trkn")) {
                    if (len >= 4) { int k = (m[d + 18] & 0xFF) << 8 | (m[d + 19] & 0xFF); if (k > 0) g.track = String.valueOf(k); }
                } else {
                    String v = TagIO.str(m, d + 16, len, "UTF-8");
                    if (id.equals(NAM)) g.title = v;
                    else if (id.equals(ART)) g.artist = v;
                    else if (id.equals("aART")) g.albumArtist = v;
                    else if (id.equals(ALB)) g.album = v;
                    else if (id.equals(DAY)) g.year = v;
                    else if (id.equals(GEN)) g.genre = v;
                }
            }
            p += n;
        }
    }

    private static void info(byte[] m, int from, int to, Song.AudioInfo a, boolean sound) {
        for (int p = from; p + 8 <= to; ) {
            int n = TagIO.be32(m, p);
            if (n < 8 || p + n > to) return;
            String t = TagIO.str(m, p + 4, 4, "ISO-8859-1");
            if (t.equals("trak") || t.equals("mdia") || t.equals("minf") || t.equals("stbl")) info(m, p + 8, p + n, a, sound);
            else if (t.equals("mdhd") && a.duration == 0) {
                boolean v1 = m[p + 8] == 1;
                long ts = TagIO.be32(m, p + (v1 ? 28 : 20)) & 0xFFFFFFFFL;
                long d = v1 ? (TagIO.be32(m, p + 32) & 0xFFFFFFFFL) << 32 | (TagIO.be32(m, p + 36) & 0xFFFFFFFFL) : TagIO.be32(m, p + 24) & 0xFFFFFFFFL;
                if (ts > 0) a.duration = d * 1000 / ts;
            } else if (t.equals("stsd") && n >= 52) {
                String c = TagIO.str(m, p + 20, 4, "ISO-8859-1");
                if (c.equals("mp4a") || c.equals("alac") || c.equals("fLaC") || c.equals("Opus")) {
                    a.lossless = c.equals("alac") || c.equals("fLaC");
                    a.codec = c.equals("alac") ? "ALAC" : c.equals("mp4a") ? "AAC" : c.equals("Opus") ? "Opus" : "FLAC";
                    a.channels = (m[p + 40] & 0xFF) << 8 | (m[p + 41] & 0xFF);
                    a.sampleRate = (m[p + 48] & 0xFF) << 8 | (m[p + 49] & 0xFF);
                }
            }
            p += n;
        }
    }

    /** {מיקום, אורך} של ilst בתוך moov, או null. */
    private static int[] path(byte[] m) {
        int[] u = child(m, 8, m.length, "udta");
        int[] t = u == null ? null : child(m, u[0] + 8, u[0] + u[1], "meta");
        return t == null ? null : child(m, t[0] + metaHead(m, t[0]), t[0] + t[1], "ilst");
    }

    private static int metaHead(byte[] m, int p) { return TagIO.is(m, p + 12, "hdlr") ? 8 : 12; }

    private static int[] child(byte[] m, int from, int to, String t) {
        for (int p = from; p + 8 <= to; ) {
            int n = TagIO.be32(m, p);
            if (n < 8 || p + n > to) return null;
            if (TagIO.is(m, p + 4, t)) return new int[]{p, n};
            p += n;
        }
        return null;
    }

    static boolean canWrite(RandomAccessFile r) throws IOException {
        List<Box> top = boxes(r, 0, r.length());
        Box moov = find(top, "moov");
        return moov != null && moov.head == 8 && moov.size < 32 << 20 && find(top, "moof") == null;
    }

    private static byte[] box(String t, byte[]... parts) {
        int n = 8;
        for (byte[] p : parts) n += p.length;
        TagIO.Buf b = new TagIO.Buf();
        b.i32(n);
        for (int i = 0; i < 4; i++) b.write(t.charAt(i));
        for (byte[] p : parts) b.all(p);
        return b.toByteArray();
    }

    private static byte[] data(int kind, byte[] v) {
        TagIO.Buf b = new TagIO.Buf();
        b.i32(kind); b.i32(0); b.all(v);
        return box("data", b.toByteArray());
    }

    private static byte[] slice(byte[] m, int from, int to) {
        byte[] b = new byte[to - from];
        System.arraycopy(m, from, b, 0, b.length);
        return b;
    }

    /** ילדי הקופסה פרט ל-skip. */
    private static byte[] others(byte[] m, int from, int to, String... skip) {
        TagIO.Buf b = new TagIO.Buf();
        for (int p = from; p + 8 <= to; ) {
            int n = TagIO.be32(m, p);
            if (n < 8 || p + n > to) break;
            boolean s = false;
            for (String x : skip) if (x != null && TagIO.str(m, p + 4, 4, "ISO-8859-1").equals(x)) s = true;
            if (!s) b.write(m, p, n);
            p += n;
        }
        return b.toByteArray();
    }

    static void write(RandomAccessFile r, OutputStream o, Tags c) throws IOException {
        if (!canWrite(r)) throw new IOException("mp4 layout");
        List<Box> top = boxes(r, 0, r.length());
        Box mv = find(top, "moov");
        byte[] m = TagIO.at(r, mv.at, (int) mv.size);

        int[] il = path(m);
        TagIO.Buf items = new TagIO.Buf();
        if (il != null) items.all(others(m, il[0] + 8, il[0] + il[1],
                c.title != null ? NAM : null, c.artist != null ? ART : null, c.albumArtist != null ? "aART" : null,
                c.album != null ? ALB : null, c.year != null ? DAY : null, c.genre != null ? GEN : null,
                c.genre != null ? "gnre" : null, c.track != null ? "trkn" : null, c.cover != null ? "covr" : null));
        item(items, NAM, c.title);
        item(items, ART, c.artist);
        item(items, "aART", c.albumArtist);
        item(items, ALB, c.album);
        item(items, DAY, c.year);
        item(items, GEN, c.genre);
        if (!Text.empty(c.track)) {
            int k = 0;
            for (int i = 0; i < c.track.length() && Character.isDigit(c.track.charAt(i)); i++) k = Math.min(9999, k * 10 + Character.digit(c.track.charAt(i), 10));
            if (k > 0) items.all(box("trkn", data(0, new byte[]{0, 0, (byte) (k >> 8), (byte) k, 0, 0, 0, 0})));
        }
        if (c.cover != null && c.cover.length > 0)
            items.all(box("covr", data(Tags.mime(c.cover).equals("image/png") ? 14 : 13, c.cover)));
        byte[] ilst = box("ilst", items.toByteArray());

        int[] u = child(m, 8, m.length, "udta");
        int[] t = u == null ? null : child(m, u[0] + 8, u[0] + u[1], "meta");
        byte[] meta;
        if (t == null) {
            TagIO.Buf h = new TagIO.Buf();
            h.i32(0); h.i32(0); h.str("mdirappl"); h.i32(0); h.i32(0); h.write(0);
            meta = box("meta", new byte[4], box("hdlr", h.toByteArray()), ilst);
        } else {
            int mh = metaHead(m, t[0]);
            meta = box("meta", slice(m, t[0] + 8, t[0] + mh), others(m, t[0] + mh, t[0] + t[1], "ilst", "free"), ilst);
        }
        byte[] udta = box("udta", u == null ? new byte[0] : others(m, u[0] + 8, u[0] + u[1], "meta"), meta);
        byte[] moov = box("moov", others(m, 8, m.length, "udta"), udta);

        // הצליל שאחרי moov זז, ולכן טבלאות המיקומים מתעדכנות
        long delta = moov.length - mv.size;
        if (delta != 0) shift(moov, 8, moov.length, mv.at, delta);
        TagIO.copy(r, o, 0, mv.at);
        o.write(moov);
        TagIO.copy(r, o, mv.at + mv.size, r.length());
    }

    private static void item(TagIO.Buf b, String id, String v) {
        if (v != null && v.length() > 0) b.all(box(id, data(1, TagIO.utf8(v))));
    }

    private static void shift(byte[] m, int from, int to, long after, long delta) throws IOException {
        for (int p = from; p + 8 <= to; ) {
            int n = TagIO.be32(m, p);
            if (n < 8 || p + n > to) throw new IOException("moov");
            String t = TagIO.str(m, p + 4, 4, "ISO-8859-1");
            if (t.equals("trak") || t.equals("mdia") || t.equals("minf") || t.equals("stbl")) shift(m, p + 8, p + n, after, delta);
            else if (t.equals("stco") || t.equals("co64")) {
                int k = TagIO.be32(m, p + 12), w = t.equals("stco") ? 4 : 8;
                if (k < 0 || 16 + (long) k * w > n) throw new IOException("stco");
                for (int i = 0; i < k; i++) {
                    int q = p + 16 + i * w;
                    long v = w == 4 ? TagIO.be32(m, q) & 0xFFFFFFFFL : (TagIO.be32(m, q) & 0xFFFFFFFFL) << 32 | (TagIO.be32(m, q + 4) & 0xFFFFFFFFL);
                    if (v <= after) continue;
                    v += delta;
                    if (w == 4 && v > 0xFFFFFFFFL) throw new IOException("4gb");
                    for (int j = w - 1; j >= 0; j--) { m[q + j] = (byte) v; v >>= 8; }
                }
            }
            p += n;
        }
    }
}
