package com.musicpilot.app.core;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** ID3v1, ID3v2.2/2.3/2.4 ונתוני MPEG. */
final class Mp3Tags {
    private Mp3Tags() {}

    static final class Frame {
        String id;
        byte[] data;
        Frame(String id, byte[] d) { this.id = id; data = d; }
    }

    static final class Id3 {
        int ver;
        long end;
        /** יש מסגרות דחוסות או מוצפנות שלא נדע לשמר בכתיבה. */
        boolean odd;
        final List<Frame> frames = new ArrayList<>();
    }

    private static final String[][] V22 = {{"TT2", "TIT2"}, {"TP1", "TPE1"}, {"TP2", "TPE2"}, {"TAL", "TALB"}, {"TRK", "TRCK"},
            {"TYE", "TYER"}, {"TCO", "TCON"}, {"TCM", "TCOM"}, {"TPA", "TPOS"}, {"COM", "COMM"}, {"ULT", "USLT"}, {"TEN", "TENC"}, {"PIC", "APIC"},
            {"TSS", "TSSE"}, {"TCP", "TCMP"}, {"TBP", "TBPM"}, {"TT1", "TIT1"}, {"TT3", "TIT3"}, {"TP3", "TPE3"}, {"TP4", "TPE4"}, {"TXT", "TEXT"},
            {"TLA", "TLAN"}, {"TCR", "TCOP"}, {"TPB", "TPUB"}, {"TS2", "TSO2"}, {"TST", "TSOT"}, {"TSP", "TSOP"}, {"TSA", "TSOA"}, {"TSC", "TSOC"},
            {"TRC", "TSRC"}, {"TXX", "TXXX"}, {"WXX", "WXXX"}, {"UFI", "UFID"}, {"TOR", "TORY"}, {"TOA", "TOPE"}, {"TOT", "TOAL"}, {"TOL", "TOLY"},
            {"TOF", "TOFN"}, {"TLE", "TLEN"}, {"TFT", "TFLT"}, {"TDA", "TDAT"}, {"TIM", "TIME"}, {"TRD", "TRDA"}, {"TMT", "TMED"}, {"TKE", "TKEY"},
            {"TDY", "TDLY"}, {"MCI", "MCDI"}, {"CNT", "PCNT"}, {"POP", "POPM"}, {"GEO", "GEOB"}, {"WAF", "WOAF"}, {"WAR", "WOAR"}, {"WAS", "WOAS"},
            {"WCM", "WCOM"}, {"WCP", "WCOP"}, {"WPB", "WPUB"}};

    /** גישה לבתי התגית. תגית רגילה נקראת מהקובץ במנות קטנות, כדי שתמונה גדולה לא תיקרא לחינם. */
    private static final class Win {
        final RandomAccessFile r;
        final long base;
        final int size;
        final byte[] mem;
        private byte[] buf = new byte[0];
        private int at;

        Win(RandomAccessFile r, long base, int size, byte[] mem) { this.r = r; this.base = base; this.size = size; this.mem = mem; }

        byte[] get(int p, int n) throws IOException {
            if (n < 0 || p < 0 || p + n > size) throw new IOException("frame");
            byte[] o = new byte[n];
            if (mem != null) { System.arraycopy(mem, p, o, 0, n); return o; }
            if (p < at || p + n > at + buf.length) {
                if (n > 1 << 14) return TagIO.at(r, base + p, n);
                buf = TagIO.at(r, base + p, Math.min(1 << 14, size - p));
                at = p;
            }
            System.arraycopy(buf, p - at, o, 0, n);
            return o;
        }
    }

    static Id3 parse(RandomAccessFile r, long base) throws IOException { return parse(r, base, false); }

    /** @param light בלי תוכן התמונה, רק הידיעה שהיא קיימת */
    static Id3 parse(RandomAccessFile r, long base, boolean light) throws IOException {
        if (r.length() < base + 10) return null;
        byte[] h = TagIO.at(r, base, 10);
        if (!TagIO.is(h, 0, "ID3") || h[3] < 2 || h[3] > 4) return null;
        Id3 t = new Id3();
        t.ver = h[3];
        int size = TagIO.syncsafe(h, 6);
        t.end = base + 10 + size + ((h[5] & 0x10) != 0 && t.ver == 4 ? 10 : 0);
        if (base + 10 + size > r.length()) throw new IOException("id3 size");
        boolean unsync = (h[5] & 0x80) != 0 && t.ver < 4;
        byte[] mem = unsync ? deUnsync(TagIO.at(r, base + 10, size)) : null;
        Win w = new Win(r, base + 10, unsync ? mem.length : size, mem);
        int p = 0;
        if ((h[5] & 0x40) != 0 && t.ver >= 3 && w.size > 4)
            p = t.ver == 4 ? TagIO.syncsafe(w.get(0, 4), 0) : 4 + TagIO.be32(w.get(0, 4), 0);
        int hl = t.ver == 2 ? 6 : 10;
        while (p >= 0 && p + hl <= w.size) {
            byte[] f = w.get(p, hl);
            if (f[0] == 0) break;
            String id = TagIO.str(f, 0, t.ver == 2 ? 3 : 4, "ISO-8859-1");
            int n;
            if (t.ver == 2) n = TagIO.be24(f, 3);
            else if (t.ver == 3) n = TagIO.be32(f, 4);
            else {
                n = TagIO.syncsafe(f, 4);
                // iTunes ישן כתב ב-2.4 גודל רגיל במקום syncsafe
                int raw = TagIO.be32(f, 4);
                if (raw != n && raw > 0 && !boundary(w, p + 10 + n) && boundary(w, p + 10 + raw)) n = raw;
            }
            if (n < 0 || n > w.size - p - hl) break;
            int from = p + hl;
            p = from + n;
            if (light && (id.equals("APIC") || id.equals("PIC"))) { t.frames.add(new Frame("APIC", new byte[0])); continue; }
            if (light && n > 1 << 16) continue;
            byte[] d = w.get(from, n);
            if (t.ver == 4) {
                int fl = f[9];
                if ((fl & 0x0C) != 0) { t.odd = true; continue; }
                if ((fl & 0x01) != 0 && d.length >= 4) d = cut(d, 4);
                if ((fl & 0x02) != 0) d = deUnsync(d);
                t.frames.add(new Frame(id, d));
            } else if (t.ver == 3) {
                if ((f[9] & 0xC0) != 0) { t.odd = true; continue; }
                if ((f[9] & 0x20) != 0 && d.length > 0) d = cut(d, 1);
                t.frames.add(new Frame(id, d));
            } else for (String[] m : V22) if (m[0].equals(id)) {
                if (id.equals("PIC")) d = pic22(d);
                if (d != null) t.frames.add(new Frame(m[1], d));
            }
        }
        return t;
    }

    private static byte[] cut(byte[] d, int k) {
        byte[] x = new byte[d.length - k];
        System.arraycopy(d, k, x, 0, x.length);
        return x;
    }

    private static boolean boundary(Win w, int p) throws IOException {
        if (p == w.size) return true;
        if (p < 0 || p + 4 > w.size) return false;
        byte[] b = w.get(p, 4);
        if (b[0] == 0) return true;
        for (int c : b) if (!(c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')) return false;
        return true;
    }

    private static byte[] deUnsync(byte[] b) {
        byte[] o = new byte[b.length];
        int k = 0;
        for (int i = 0; i < b.length; i++) {
            o[k++] = b[i];
            if ((b[i] & 0xFF) == 0xFF && i + 1 < b.length && b[i + 1] == 0) i++;
        }
        byte[] x = new byte[k];
        System.arraycopy(o, 0, x, 0, k);
        return x;
    }

    private static byte[] pic22(byte[] d) {
        if (d.length < 6) return null;
        TagIO.Buf b = new TagIO.Buf();
        b.write(d[0]);
        b.str(d[1] == 'P' ? "image/png" : "image/jpeg");
        b.write(0);
        b.write(d, 4, d.length - 4);
        return b.toByteArray();
    }

    /** טקסט של מסגרת; עברית שנכתבה בקידוד לא נכון חוזרת כמו שהיא, והתיקון נעשה בנפרד. */
    static String text(byte[] d, int from, int len, int enc) {
        String s;
        if (enc == 1) s = TagIO.str(d, from, len, bom(d, from, len) ? "UTF-16" : "UTF-16LE");
        else if (enc == 2) s = TagIO.str(d, from, len, "UTF-16BE");
        else if (enc == 3) s = TagIO.str(d, from, len, "UTF-8");
        else s = TagIO.str(d, from, len, "ISO-8859-1");
        // כמה ערכים מופרדים ב-NUL
        StringBuilder b = new StringBuilder();
        for (String x : s.split("\u0000")) {
            if (x.length() > 0 && x.charAt(0) == 0xFEFF) x = x.substring(1);
            if (x.length() > 0) { if (b.length() > 0) b.append(" / "); b.append(x); }
        }
        return b.toString();
    }

    private static boolean bom(byte[] d, int p, int len) {
        return len >= 2 && ((d[p] & 0xFF) == 0xFF && (d[p + 1] & 0xFF) == 0xFE || (d[p] & 0xFF) == 0xFE && (d[p + 1] & 0xFF) == 0xFF);
    }

    static void apply(Id3 t, Tags g, boolean cover) {
        for (Frame f : t.frames) {
            if (f.id.equals("APIC")) {
                g.hasCover = true;
                if (cover && g.cover == null && f.data.length > 4) g.cover = picture(f.data);
                continue;
            }
            if (f.id.charAt(0) != 'T' || f.data.length < 1) continue;
            String s = text(f.data, 1, f.data.length - 1, f.data[0]);
            if (f.id.equals("TIT2") && g.title == null) g.title = s;
            else if (f.id.equals("TPE1") && g.artist == null) g.artist = s;
            else if (f.id.equals("TPE2") && g.albumArtist == null) g.albumArtist = s;
            else if (f.id.equals("TALB") && g.album == null) g.album = s;
            else if (f.id.equals("TRCK") && g.track == null) g.track = s;
            else if ((f.id.equals("TYER") || f.id.equals("TDRC")) && g.year == null) g.year = s;
            else if (f.id.equals("TCON") && g.genre == null) g.genre = s;
        }
    }

    private static byte[] picture(byte[] d) {
        int p = 1;
        while (p < d.length && d[p] != 0) p++;
        p += 2;
        if (d[0] == 1 || d[0] == 2) {
            while (p + 1 < d.length && (d[p] != 0 || d[p + 1] != 0)) p += 2;
            p += 2;
        } else {
            while (p < d.length && d[p] != 0) p++;
            p++;
        }
        return p < d.length ? cut(d, p) : null;
    }

    static void read(RandomAccessFile r, Song s, boolean cover) throws IOException {
        long start = 0, end = r.length();
        try {
            Id3 t = parse(r, 0, !cover);
            if (t != null) { start = t.end; apply(t, s.tags, cover); }
        } catch (IOException e) { /* תגית פגומה */ }
        if (end - start > 128) {
            byte[] v1 = TagIO.at(r, end - 128, 128);
            if (TagIO.is(v1, 0, "TAG")) {
                end -= 128;
                Tags g = s.tags;
                if (Text.empty(g.title)) g.title = v1(v1, 3, 30);
                if (Text.empty(g.artist)) g.artist = v1(v1, 33, 30);
                if (Text.empty(g.album)) g.album = v1(v1, 63, 30);
                if (Text.empty(g.year)) g.year = v1(v1, 93, 4);
                if (Text.empty(g.track) && v1[125] == 0 && v1[126] != 0) g.track = String.valueOf(v1[126] & 0xFF);
                g.comment = v1(v1, 97, v1[125] == 0 ? 28 : 30);
            }
        }
        s.audio.start = start;
        s.audio.end = end;
        mpeg(r, s.audio);
    }

    private static String v1(byte[] b, int p, int n) {
        int e = p;
        while (e < p + n && b[e] != 0) e++;
        return TagIO.str(b, p, e - p, "ISO-8859-1");
    }

    private static final int[] BR1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    private static final int[] BR2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
    private static final int[] SR = {44100, 48000, 32000};

    /** {אורך מסגרת, קצב, תדר, דגימות למסגרת, ערוצים} או null. שכבה 3 בלבד. */
    private static int[] frame(byte[] b, int p) {
        if (p + 4 > b.length || (b[p] & 0xFF) != 0xFF || (b[p + 1] & 0xE0) != 0xE0) return null;
        int ver = b[p + 1] >> 3 & 3, layer = b[p + 1] >> 1 & 3, bi = b[p + 2] >> 4 & 15, si = b[p + 2] >> 2 & 3;
        if (ver == 1 || layer != 1 || bi == 0 || bi == 15 || si == 3) return null;
        int br = (ver == 3 ? BR1 : BR2)[bi] * 1000, sr = SR[si] >> (ver == 3 ? 0 : ver == 2 ? 1 : 2);
        int spf = ver == 3 ? 1152 : 576;
        return new int[]{spf / 8 * br / sr + (b[p + 2] >> 1 & 1), br, sr, spf, (b[p + 3] >> 6 & 3) == 3 ? 1 : 2, ver};
    }

    private static final int[] ADTS = {96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350};

    /** תחילת המסגרת הראשונה, או ‎-1 אם אין כאן MP3/AAC. */
    static long audioStart(RandomAccessFile r) throws IOException {
        long st = 0;
        Id3 t = parse(r, 0);
        if (t != null) st = t.end;
        int n = (int) Math.min(1 << 16, r.length() - st);
        byte[] b = TagIO.at(r, st, n);
        for (int i = 0; i + 4 < n; i++) {
            if (adts(b, i) > 0) return st + i;
            if (chain(b, i, st + n >= r.length())) return st + i;
        }
        return -1;
    }

    /** ארבע מסגרות רצופות באותו תדר, או עד סוף הקובץ. */
    private static boolean chain(byte[] b, int p, boolean end) {
        int[] first = frame(b, p), f = first;
        for (int k = 0; f != null; k++) {
            if (k == 3) return true;
            p += f[0];
            if (p + 4 > b.length) return end && k > 0;
            f = frame(b, p);
            if (f != null && (f[2] != first[2] || f[5] != first[5])) return false;
            if (f == null) return end && k > 0 && TagIO.is(b, p, "TAG");
        }
        return false;
    }

    /** אורך מסגרת AAC, או 0. */
    private static int adts1(byte[] b, int p) {
        if (p + 7 > b.length || (b[p] & 0xFF) != 0xFF || (b[p + 1] & 0xF6) != 0xF0 || (b[p + 2] >> 2 & 15) > 12) return 0;
        int len = (b[p + 3] & 3) << 11 | (b[p + 4] & 0xFF) << 3 | (b[p + 5] & 0xE0) >> 5;
        return len > 7 ? len : 0;
    }

    /** מסגרת AAC שאחריה עוד שלוש באותו תדר. */
    private static int adts(byte[] b, int p) {
        int len = adts1(b, p), q = p + len, k = 0;
        if (len == 0) return 0;
        for (; k < 3 && q + 7 <= b.length; k++) {
            int n = adts1(b, q);
            if (n == 0 || (b[q + 2] & 0x3C) != (b[p + 2] & 0x3C)) return 0;
            q += n;
        }
        return k == 3 ? len : 0;
    }

    private static void mpeg(RandomAccessFile r, Song.AudioInfo a) throws IOException {
        if (!mpeg(r, a, 1 << 14)) mpeg(r, a, 1 << 17);
    }

    private static boolean mpeg(RandomAccessFile r, Song.AudioInfo a, int window) throws IOException {
        int n = (int) Math.min(window, a.end - a.start);
        if (n < 8) return true;
        byte[] b = TagIO.at(r, a.start, n);
        for (int i = 0; i + 4 < n; i++) {
            if (adts(b, i) > 0) { aac(b, i, a); return true; }
            int[] f = frame(b, i);
            if (f == null) continue;
            int nx = i + f[0];
            if (nx + 4 <= n && frame(b, nx) == null) continue;
            a.codec = "MP3";
            a.sampleRate = f[2];
            a.channels = f[4];
            int side = f[5] == 3 ? (f[4] == 1 ? 17 : 32) : (f[4] == 1 ? 9 : 17);
            int x = i + 4 + side;
            long frames = 0;
            if (x + 12 < n && (TagIO.is(b, x, "Xing") || TagIO.is(b, x, "Info")) && (b[x + 7] & 1) != 0) frames = TagIO.be32(b, x + 8) & 0xFFFFFFFFL;
            else if (i + 54 < n && TagIO.is(b, i + 36, "VBRI")) frames = TagIO.be32(b, i + 50) & 0xFFFFFFFFL;
            long bytes = a.end - a.start - i;
            if (frames > 0) {
                a.duration = frames * f[3] * 1000 / f[2];
                if (a.duration > 0) a.bitrate = (int) (bytes * 8000 / a.duration);
                // קצב קבוע: הערך הנקוב מדויק יותר מהחישוב
                if (TagIO.is(b, x, "Info") && Math.abs(a.bitrate - f[1]) < 6000) a.bitrate = f[1];
            } else {
                // בלי כותרת VBR: דוגמים מסגרות בהמשך כדי לא להיות תלויים בראשונה
                long sum = 0;
                int cnt = 0;
                for (int q = i; q + 4 <= n; ) {
                    int[] g = frame(b, q);
                    if (g == null) break;
                    sum += g[1];
                    cnt++;
                    q += g[0];
                }
                a.bitrate = cnt > 0 ? (int) (sum / cnt) : f[1];
                a.duration = bytes * 8000 / a.bitrate;
            }
            return true;
        }
        return false;
    }

    private static void aac(byte[] b, int i, Song.AudioInfo a) {
        a.codec = "AAC";
        int si = b[i + 2] >> 2 & 15;
        a.sampleRate = si < ADTS.length ? ADTS[si] : 44100;
        a.channels = (b[i + 2] & 1) << 2 | (b[i + 3] & 0xC0) >> 6;
        long bytes = 0;
        int k = 0;
        for (int l; (l = adts(b, i)) > 0; i += l) { bytes += l; k++; }
        if (k > 0) {
            a.bitrate = (int) (bytes * 8 * a.sampleRate / (1024L * k));
            if (a.bitrate > 0) a.duration = (a.end - a.start) * 8000 / a.bitrate;
        }
    }

    // ---------- כתיבה ----------

    private static byte[] textFrame(String s, boolean v4) {
        TagIO.Buf b = new TagIO.Buf();
        if (v4) { b.write(3); b.str(s); return b.toByteArray(); }
        boolean latin = true;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 0x7E) latin = false;
        if (latin) { b.write(0); b.str(s); return b.toByteArray(); }
        b.write(1); b.write(0xFF); b.write(0xFE);
        for (int i = 0; i < s.length(); i++) { b.write(s.charAt(i)); b.write(s.charAt(i) >> 8); }
        return b.toByteArray();
    }

    private static void set(Id3 t, String id, String v) {
        if (v == null) return;
        int at = -1;
        for (int i = t.frames.size() - 1; i >= 0; i--) if (t.frames.get(i).id.equals(id)) { t.frames.remove(i); at = i; }
        if (v.length() > 0) t.frames.add(at < 0 ? t.frames.size() : at, new Frame(id, textFrame(v, t.ver == 4)));
    }

    /** תגית ID3v2 מלאה: המסגרות הקיימות נשמרות, ורק השדות שב-c מתחלפים. */
    static byte[] build(Id3 t, Tags c) {
        if (t == null) t = new Id3();
        if (t.ver != 4) t.ver = 3;
        set(t, "TIT2", c.title);
        set(t, "TPE1", c.artist);
        set(t, "TPE2", c.albumArtist);
        set(t, "TALB", c.album);
        set(t, "TRCK", c.track);
        if (c.year != null) { set(t, "TYER", ""); set(t, "TDRC", ""); set(t, t.ver == 4 ? "TDRC" : "TYER", c.year); }
        set(t, "TCON", c.genre);
        if (!Text.empty(c.comment)) {
            boolean has = false;
            for (Frame f : t.frames) if (f.id.equals("COMM")) has = true;
            if (!has) {
                byte[] x = textFrame(c.comment, t.ver == 4);
                TagIO.Buf b = new TagIO.Buf();
                b.write(x[0]); b.str("und");
                if (x[0] == 1) { b.write(0xFF); b.write(0xFE); b.write(0); }
                b.write(0);
                b.write(x, 1, x.length - 1);
                t.frames.add(new Frame("COMM", b.toByteArray()));
            }
        }
        if (c.cover != null) {
            for (int i = t.frames.size() - 1; i >= 0; i--) if (t.frames.get(i).id.equals("APIC")) t.frames.remove(i);
            if (c.cover.length > 0) {
                TagIO.Buf b = new TagIO.Buf();
                b.write(0); b.str(Tags.mime(c.cover)); b.write(0); b.write(3); b.write(0); b.all(c.cover);
                t.frames.add(new Frame("APIC", b.toByteArray()));
            }
        }
        TagIO.Buf body = new TagIO.Buf();
        for (Frame f : t.frames) {
            if (f.data.length == 0) continue;
            body.str(f.id);
            int n = f.data.length;
            if (t.ver == 4) { body.write(n >> 21 & 0x7F); body.write(n >> 14 & 0x7F); body.write(n >> 7 & 0x7F); body.write(n & 0x7F); }
            else body.i32(n);
            body.write(0); body.write(0);
            body.all(f.data);
        }
        int n = body.size() + 512;
        TagIO.Buf o = new TagIO.Buf();
        o.str("ID3"); o.write(t.ver); o.write(0); o.write(0);
        o.write(n >> 21 & 0x7F); o.write(n >> 14 & 0x7F); o.write(n >> 7 & 0x7F); o.write(n & 0x7F);
        o.all(body.toByteArray());
        o.all(new byte[512]);
        return o.toByteArray();
    }

    static void write(RandomAccessFile r, OutputStream o, Tags c) throws IOException {
        Id3 t = parse(r, 0);
        if (t != null && t.odd) throw new IOException("frames");
        long start = t == null ? 0 : t.end, end = r.length();
        Tags m = c.copy();
        if (end - start > 128 && TagIO.is(TagIO.at(r, end - 128, 3), 0, "TAG")) {
            // ID3v1 מוגבל ל-30 תווים ובלי קידוד מוגדר: תוכנו עובר לתגית החדשה והוא מוסר
            Song old = new Song();
            old.file = new java.io.File("x");
            read(r, old, false);
            if (m.title == null) m.title = old.tags.title;
            if (m.artist == null) m.artist = old.tags.artist;
            if (m.album == null) m.album = old.tags.album;
            if (m.year == null && !Text.empty(old.tags.year)) m.year = old.tags.year;
            if (m.track == null && !Text.empty(old.tags.track)) m.track = old.tags.track;
            int g = TagIO.at(r, end - 1, 1)[0] & 0xFF;
            // מספר הסגנון נשמר בצורה שתקן ID3v2 מגדיר: "(17)"
            if (m.genre == null && Text.empty(old.tags.genre) && g < 192) m.genre = "(" + g + ")";
            m.comment = old.tags.comment;
            end -= 128;
        }
        o.write(build(t, m));
        TagIO.copy(r, o, start, end);
    }
}
