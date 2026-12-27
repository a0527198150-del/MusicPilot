package com.musicpilot.app.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/** קריאה וכתיבה של תגיות. הכתיבה תמיד לקובץ חדש; בתי הצליל מועתקים כמו שהם. */
public final class TagIO {
    private TagIO() {}

    public static final String[] EXT = {"mp3", "m4a", "flac", "ogg", "opus", "oga", "wav", "aac", "wma", "mp4", "m4b", "amr", "3gp", "mka", "ape", "aif", "aiff"};

    public static boolean isAudio(String name) {
        String e = NameParser.ext(name);
        for (String x : EXT) if (x.equals(e)) return !e.equals("mp4") && !e.equals("3gp");
        return false;
    }

    public static Song read(File f) { return read(f, false); }

    /** קורא תגיות ונתונים. קובץ פגום מחזיר שיר עם תגיות ריקות, לא חריגה. */
    public static Song read(File f, boolean cover) {
        Song s = new Song();
        s.file = f;
        s.size = f.length();
        s.modified = f.lastModified();
        s.audio.end = s.size;
        RandomAccessFile r = null;
        try {
            r = new RandomAccessFile(f, "r");
            switch (type(r, f.getName())) {
                case 'M': Mp3Tags.read(r, s, cover); break;
                case '4': Mp4Tags.read(r, s, cover); break;
                case 'F': FlacTags.read(r, s, cover); break;
                case 'O': OggTags.read(r, s, cover); break;
                case 'W': WavTags.read(r, s, cover); break;
                case 'A': AsfTags.read(r, s); break;
                default:
            }
        } catch (IOException | RuntimeException e) {
            // קובץ קטוע או פגום: ממשיכים עם מה שנקרא
        } finally {
            close(r);
        }
        if (s.audio.bitrate == 0 && s.audio.duration > 500)
            s.audio.bitrate = (int) Math.min(Integer.MAX_VALUE, (s.audio.end - s.audio.start) * 8000 / s.audio.duration);
        Tags t = s.tags;
        t.title = nz(t.title); t.artist = nz(t.artist); t.albumArtist = nz(t.albumArtist); t.album = nz(t.album);
        t.track = nz(t.track); t.year = nz(t.year); t.genre = nz(t.genre);
        return s;
    }

    private static String nz(String s) {
        s = Text.tidy(s);
        return s == null || s.length() == 0 ? null : s;
    }

    public static byte[] cover(File f) { return read(f, true).tags.cover; }

    static char type(RandomAccessFile r, String name) throws IOException {
        if (r.length() < 16) return '?';
        byte[] h = at(r, 0, 16);
        if (is(h, 0, "ID3")) {
            // יש קובצי FLAC עם תגית ID3 בתחילתם
            long p = 10 + syncsafe(h, 6);
            if (p + 4 < r.length() && is(at(r, p, 4), 0, "fLaC")) return 'F';
            return 'M';
        }
        if (is(h, 0, "fLaC")) return 'F';
        if (is(h, 0, "OggS")) return 'O';
        if (is(h, 0, "RIFF") && is(h, 8, "WAVE")) return 'W';
        if (is(h, 4, "ftyp")) return '4';
        if ((h[0] & 0xFF) == 0x30 && (h[1] & 0xFF) == 0x26 && (h[2] & 0xFF) == 0xB2) return 'A';
        // MP3 אינו מזוהה לפי חתימה, ודגימות של AIFF או APE יכולות להיראות כמוהו. לכן: סיומת מתאימה או רצף מסגרות מתחילת הקובץ
        String e = NameParser.ext(name);
        boolean named = e.equals("mp3") || e.equals("aac") || e.equals("mpga") || e.equals("mp2") || e.equals("adts");
        for (String x : new String[]{"FORM", "MAC ", "#!AMR", "RF64", "\u001AE\u00DF\u00A3"}) if (is(h, 0, x)) return '?';
        return named || Mp3Tags.audioStart(r) == 0 ? 'M' : '?';
    }

    public static boolean canWrite(File f) {
        RandomAccessFile r = null;
        try {
            r = new RandomAccessFile(f, "r");
            char c = type(r, f.getName());
            if (c == 'M') return Mp3Tags.audioStart(r) >= 0;
            return c == '4' ? Mp4Tags.canWrite(r) : c == 'F' || c == 'O' || c == 'W';
        } catch (IOException | RuntimeException e) {
            return false;
        } finally {
            close(r);
        }
    }

    /**
     * כותב ל-out עותק של src עם התגיות החדשות. שדה null לא משתנה, מחרוזת ריקה מוחקת.
     * cover: null לא משתנה, מערך ריק מוחק.
     */
    public static void write(File src, File out, Tags c) throws IOException {
        RandomAccessFile r = new RandomAccessFile(src, "r");
        FileOutputStream fo = null;
        try {
            fo = new FileOutputStream(out);
            OutputStream o = new java.io.BufferedOutputStream(fo, 1 << 16);
            switch (type(r, src.getName())) {
                case 'M': Mp3Tags.write(r, o, c); break;
                case '4': Mp4Tags.write(r, o, c); break;
                case 'F': FlacTags.write(r, o, c); break;
                case 'O': OggTags.write(r, o, c); break;
                case 'W': WavTags.write(r, o, c); break;
                default: throw new IOException("unsupported");
            }
            o.flush();
            fo.getFD().sync();
        } catch (RuntimeException e) {
            throw new IOException("bad file", e);
        } finally {
            close(r);
            close(fo);
        }
    }

    // ---------- עזרים ----------

    static void close(java.io.Closeable c) { if (c != null) try { c.close(); } catch (IOException e) { /* אין מה לעשות */ } }

    static byte[] at(RandomAccessFile r, long pos, int n) throws IOException {
        if (n < 0 || n > 64 << 20 || pos < 0 || pos + n > r.length()) throw new IOException("range");
        byte[] b = new byte[n];
        r.seek(pos);
        r.readFully(b);
        return b;
    }

    static boolean is(byte[] b, int at, String s) {
        if (at < 0 || at + s.length() > b.length) return false;
        for (int i = 0; i < s.length(); i++) if ((b[at + i] & 0xFF) != s.charAt(i)) return false;
        return true;
    }

    static int syncsafe(byte[] b, int p) {
        return (b[p] & 0x7F) << 21 | (b[p + 1] & 0x7F) << 14 | (b[p + 2] & 0x7F) << 7 | (b[p + 3] & 0x7F);
    }

    static int be32(byte[] b, int p) {
        return (b[p] & 0xFF) << 24 | (b[p + 1] & 0xFF) << 16 | (b[p + 2] & 0xFF) << 8 | (b[p + 3] & 0xFF);
    }

    static int be24(byte[] b, int p) { return (b[p] & 0xFF) << 16 | (b[p + 1] & 0xFF) << 8 | (b[p + 2] & 0xFF); }

    static int le32(byte[] b, int p) {
        return (b[p + 3] & 0xFF) << 24 | (b[p + 2] & 0xFF) << 16 | (b[p + 1] & 0xFF) << 8 | (b[p] & 0xFF);
    }

    static int le16(byte[] b, int p) { return (b[p + 1] & 0xFF) << 8 | (b[p] & 0xFF); }

    static void put32(OutputStream o, int v) throws IOException { o.write(v >> 24); o.write(v >> 16); o.write(v >> 8); o.write(v); }
    static void putLe32(OutputStream o, int v) throws IOException { o.write(v); o.write(v >> 8); o.write(v >> 16); o.write(v >> 24); }

    static void copy(RandomAccessFile r, OutputStream o, long from, long to) throws IOException {
        byte[] b = new byte[1 << 16];
        r.seek(from);
        while (from < to) {
            int n = r.read(b, 0, (int) Math.min(b.length, to - from));
            if (n <= 0) throw new IOException("short");
            o.write(b, 0, n);
            from += n;
        }
    }

    static byte[] utf8(String s) {
        try { return s.getBytes("UTF-8"); } catch (java.io.UnsupportedEncodingException e) { throw new AssertionError(e); }
    }

    static String str(byte[] b, int from, int len, String cs) {
        if (len <= 0) return "";
        try { return new String(b, from, len, cs); } catch (java.io.UnsupportedEncodingException e) { return ""; }
    }

    static final class Buf extends ByteArrayOutputStream {
        void str(String s) { byte[] b = utf8(s); write(b, 0, b.length); }
        void all(byte[] b) { write(b, 0, b.length); }
        void i32(int v) { write(v >> 24); write(v >> 16); write(v >> 8); write(v); }
        void le32(int v) { write(v); write(v >> 8); write(v >> 16); write(v >> 24); }
    }
}
