package com.musicpilot.app.core;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** מנוע הכפילויות. מקבל שירים שכבר נקראו, ואת הפענוח מבחוץ (באנדרואיד: MediaCodec). */
public final class Duplicates {
    public enum Level { SAME_FILE, SAME_SOUND, MAYBE }

    public static final class Group {
        public final Level level;
        public final List<Song> songs = new ArrayList<>();
        public int keep;
        public boolean[] delete;
        /** בקבוצה שאינה ודאית: הצליל דומה, ולא רק השם. */
        public boolean soundAlike;

        Group(Level l) { level = l; }

        public long freed() {
            long n = 0;
            for (int i = 0; i < songs.size(); i++) if (delete[i]) n += songs.get(i).size;
            return n;
        }
    }

    /** אותה הקלטה בקידודים שונים נמדדה עד 0.11; אותו פלייבק בלי הזמר מ-0.15. */
    public static final float SAME = 0.14f, NEAR = 0.33f;
    private static final int SHIFT = 220;

    private Duplicates() {}

    /** מפתח מטמון שלא תלוי בשם, במיקום או בתגיות. */
    public static String key(Song s) throws IOException {
        long len = s.audio.end - s.audio.start;
        // ב-Ogg שינוי תגית ממספר מחדש את העמודים, ולכן בתי הצליל אינם קבועים
        if (s.audio.codec.equals("Vorbis") || s.audio.codec.equals("Opus")) return Long.toHexString(len) + "-o" + s.audio.duration;
        RandomAccessFile r = new RandomAccessFile(s.file, "r");
        try {
            java.util.zip.CRC32 c = new java.util.zip.CRC32();
            int n = (int) Math.min(4096, len);
            c.update(TagIO.at(r, s.audio.start + (len - n) / 2, n));
            return Long.toHexString(len) + "-" + Long.toHexString(c.getValue());
        } finally { TagIO.close(r); }
    }

    /** תקציר של בתי הצליל בלבד, כך ששינוי תגית לא מסתיר כפילות. */
    public static String hash(Song s) throws IOException {
        RandomAccessFile r = new RandomAccessFile(s.file, "r");
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-1");
            byte[] b = new byte[1 << 16];
            long p = s.audio.start;
            r.seek(p);
            while (p < s.audio.end) {
                int n = r.read(b, 0, (int) Math.min(b.length, s.audio.end - p));
                if (n <= 0) break;
                d.update(b, 0, n);
                p += n;
            }
            StringBuilder h = new StringBuilder();
            for (byte x : d.digest()) h.append(Integer.toHexString(x & 0xFF | 0x100).substring(1));
            return h.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally { TagIO.close(r); }
    }

    /** שירים שגודל הצליל שלהם זהה לשיר אחר, ולכן כדאי לחשב להם תקציר. */
    public static List<Song> needHash(List<Song> all) {
        Map<Long, List<Song>> m = new HashMap<>();
        for (Song s : all) {
            long n = s.audio.end - s.audio.start;
            if (n <= 0) continue;
            List<Song> l = m.get(n);
            if (l == null) m.put(n, l = new ArrayList<>());
            l.add(s);
        }
        List<Song> out = new ArrayList<>();
        for (List<Song> l : m.values()) if (l.size() > 1) out.addAll(l);
        return out;
    }

    /** מרחק בין שתי הקלטות: 0 זהה, 1 אין קשר. */
    static float soundDistance(Song a, Song b) {
        if (Fingerprint.flat(a.printA) || Fingerprint.flat(b.printA)) return 1;
        float x = Fingerprint.distance(a.printA, b.printA, SHIFT);
        if (x > NEAR) return x;
        boolean pa = !Fingerprint.flat(a.printB), pb = !Fingerprint.flat(b.printB);
        if (pa && pb) return Math.max(x, Fingerprint.distance(a.printB, b.printB, SHIFT));
        // בלי חלון שני אפשר להסתמך על הראשון רק כשהאורך כמעט זהה
        return Math.abs(a.audio.duration - b.audio.duration) < 2500 ? x : Math.max(x, SAME + 0.01f);
    }

    private static final class Sets {
        final int[] p;
        Sets(int n) { p = new int[n]; for (int i = 0; i < n; i++) p[i] = i; }
        int find(int i) { while (p[i] != i) { p[i] = p[p[i]]; i = p[i]; } return i; }
        void join(int a, int b) { p[find(b)] = find(a); }
    }

    public interface Progress { boolean step(int done, int total); }

    /**
     * @param singers תיקיית הזמרים; בין עותקים שווים נשמר זה שבתוכה
     */
    public static List<Group> group(List<Song> all, File singers, boolean maybe, Progress pr) {
        int n = all.size();
        Sets exact = new Sets(n), sound = new Sets(n);
        Map<String, Integer> byHash = new HashMap<>();
        for (int i = 0; i < n; i++) {
            String h = all.get(i).hash;
            if (h == null) continue;
            Integer o = byHash.get(h);
            if (o == null) byHash.put(h, i); else { exact.join(o, i); sound.join(o, i); }
        }

        final List<Song> songs = all;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < n; i++) if (all.get(i).printA != null && exact.find(i) == i) order.add(i);
        Collections.sort(order, new Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) { return Long.compare(songs.get(a).audio.duration, songs.get(b).audio.duration); }
        });
        List<int[]> near = new ArrayList<>();
        for (int x = 0; x < order.size(); x++) {
            if (pr != null && (x & 15) == 0 && !pr.step(x, order.size())) return null;
            int i = order.get(x);
            Song a = all.get(i);
            for (int y = x + 1; y < order.size(); y++) {
                int j = order.get(y);
                Song b = all.get(j);
                if (b.audio.duration - a.audio.duration > 9000) break;
                if (sound.find(i) == sound.find(j)) continue;
                float d = soundDistance(a, b);
                if (d > NEAR) continue;
                boolean otherVersion = !version(a).equals(version(b));
                if (d <= SAME && !otherVersion) sound.join(i, j);
                else near.add(new int[]{i, j});
            }
        }

        List<Group> out = new ArrayList<>();
        Map<Integer, Group> g = new HashMap<>();
        Map<Integer, List<Integer>> byRoot = new HashMap<>();
        for (int i = 0; i < n; i++) {
            int r = sound.find(i);
            List<Integer> l = byRoot.get(r);
            if (l == null) byRoot.put(r, l = new ArrayList<>());
            l.add(i);
        }
        for (Map.Entry<Integer, List<Integer>> e : byRoot.entrySet()) {
            List<Integer> l = e.getValue();
            if (l.size() < 2) continue;
            boolean same = true;
            for (int i : l) if (exact.find(i) != exact.find(l.get(0))) same = false;
            Group q = new Group(same ? Level.SAME_FILE : Level.SAME_SOUND);
            for (int i : l) q.songs.add(all.get(i));
            rank(q, singers);
            out.add(q);
        }
        if (maybe) {
            Sets m = new Sets(n);
            boolean[] alike = new boolean[n];
            for (int[] p : near) { alike[p[0]] = alike[p[1]] = true; m.join(sound.find(p[0]), sound.find(p[1])); }
            Map<String, Integer> names = new HashMap<>();
            for (int i = 0; i < n; i++) {
                String k = nameKey(all.get(i));
                if (k == null) continue;
                Integer o = names.get(k);
                if (o == null) names.put(k, i); else m.join(sound.find(o), sound.find(i));
            }
            Map<Integer, List<Integer>> mr = new HashMap<>();
            for (int i = 0; i < n; i++) {
                int r = m.find(sound.find(i));
                List<Integer> l = mr.get(r);
                if (l == null) mr.put(r, l = new ArrayList<>());
                l.add(i);
            }
            for (List<Integer> l : mr.values()) {
                // קבוצה שכולה כבר הוצגה ברמה ודאית אינה חוזרת כאן
                List<Integer> reps = new ArrayList<>();
                for (int i : l) {
                    boolean dup = false;
                    for (int r : reps) if (sound.find(r) == sound.find(i)) dup = true;
                    if (!dup) reps.add(i);
                }
                if (reps.size() < 2) continue;
                Group q = new Group(Level.MAYBE);
                for (int i : reps) { q.songs.add(all.get(i)); if (alike[i]) q.soundAlike = true; }
                rank(q, singers);
                q.delete = new boolean[q.songs.size()];
                out.add(q);
            }
        }
        Collections.sort(out, new Comparator<Group>() {
            @Override public int compare(Group a, Group b) {
                if (a.level != b.level) return a.level.ordinal() - b.level.ordinal();
                return Long.compare(b.freed(), a.freed());
            }
        });
        return out;
    }

    static String version(Song s) {
        String v = NameRules.version(Text.norm(s.base()));
        return v.length() > 0 ? v : NameRules.version(Text.norm(Mojibake.repair(s.tags.title)));
    }

    /** זמר + שם שיר, בלי מילות גרסה. null כשהשם לא אומר כלום. */
    static String nameKey(Song s) {
        String t = NameParser.clean(s.tags.title), a = NameParser.clean(s.tags.artist);
        if (Text.empty(t) || Mojibake.isLost(t) || !NameParser.isArtist(a)) {
            NameParser.Parsed p = NameParser.parse(s.base());
            if (p.parts.size() < 2) return null;
            // סדר החלקים לא ידוע, ולכן הם ממוינים
            return sorted(p.parts.get(0) + " " + p.parts.get(p.parts.size() - 1));
        }
        String n = Text.norm(strip(t));
        if (n.length() < 2 || NameParser.isNumber(n) || n.startsWith("track ") || n.startsWith("רצועה ") || n.startsWith("הקלטה")) return null;
        return sorted(a + " " + strip(t));
    }

    private static String strip(String t) {
        int i = t.indexOf('(');
        return i > 1 ? t.substring(0, i) : t;
    }

    private static String sorted(String s) {
        String[] t = Text.tokens(Text.norm(strip(s)));
        List<String> l = new ArrayList<>();
        for (String x : t) if (NameRules.version(x).length() == 0) l.add(x);
        if (l.size() < 2) return null;
        Collections.sort(l);
        return Text.join(l, " ");
    }

    static boolean inside(File f, File dir) {
        return dir != null && f.getPath().startsWith(dir.getPath() + File.separator);
    }

    private static int tagScore(Song s) {
        Tags t = s.tags;
        return (Text.empty(t.title) ? 0 : 2) + (Text.empty(t.artist) ? 0 : 2) + (Text.empty(t.album) ? 0 : 1) + (t.hasCover ? 1 : 0)
                - (Mojibake.isBroken(t.title) || Mojibake.isBroken(t.artist) ? 3 : 0);
    }

    /** איזה עותק נשאר: איכות, אחר כך תיקיית זמר, תגיות מלאות, שם נקי. */
    static void rank(Group g, File singers) {
        int k = 0;
        for (int i = 1; i < g.songs.size(); i++) if (better(g.songs.get(i), g.songs.get(k), singers)) k = i;
        g.keep = k;
        g.delete = new boolean[g.songs.size()];
        for (int i = 0; i < g.delete.length; i++) g.delete[i] = i != k;
    }

    private static boolean better(Song a, Song b, File singers) {
        // עותק קטוע (הורדה שנפסקה) לא מנצח בזכות קצב סיביות
        if (Math.abs(a.audio.duration - b.audio.duration) > 4000) return a.audio.duration > b.audio.duration;
        int q = Quality.compare(a, b);
        if (q != 0) return q > 0;
        boolean x = inside(a.file, singers), y = inside(b.file, singers);
        if (x != y) return x;
        int t = tagScore(a) - tagScore(b);
        if (t != 0) return t > 0;
        boolean ca = NameRules.COPY_TAIL.matcher(a.base()).find(), cb = NameRules.COPY_TAIL.matcher(b.base()).find();
        if (ca != cb) return cb;
        return a.modified < b.modified;
    }
}
