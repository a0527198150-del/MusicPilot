package com.musicpilot.app.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * כל שינוי בקבצים עובר כאן. לכל פעולה נרשמת כוונה ביומן לפני הביצוע וסימון אחריו,
 * כך שקריסה באמצע לא מאבדת שיר, וביטול עובד גם אחרי הפעלה מחדש.
 */
public final class Ops {
    public enum Why { EXISTS, NO_SPACE, GONE, DENIED, FORMAT, VERIFY }

    public static final class Failed extends IOException {
        public final Why why;
        Failed(Why w, String m) { super(m); why = w; }
    }

    public static final char MOVE = 'M', TRASH = 'X', TAGS = 'T', DIR = 'D';

    public static final class Op {
        public int id, batch;
        public char type;
        public File src, dst;
        public Tags old;
        /** p ממתין, d בוצע, f נכשל, r ביטול שהתחיל, u בוטל, x נמחק לצמיתות. */
        public char state = 'p';
        public long size;
        /** זהות הצליל, כדי שביטול לא יפגע בשיר אחר שתפס את המקום. */
        String key;
        /** לאן הביטול מחזיר. */
        File back;
    }

    public static final class Batch {
        public int id;
        public long time;
        public String kind = "";
        public final List<Op> ops = new ArrayList<>();

        /** כמה פעולות על שירים עדיין בתוקף ואפשר לבטל. */
        public int live() {
            int n = 0;
            for (Op o : ops) if (o.state == 'd' && o.type != DIR) n++;
            return n;
        }

        public int total() {
            int n = 0;
            for (Op o : ops) if (o.state != 'f' && o.type != DIR) n++;
            return n;
        }
    }

    /** היכן סל המחזור עבור קובץ: באותו אמצעי אחסון, כדי שהמחיקה תהיה מיידית ובלי העתקה. */
    public interface TrashDir { File forFile(File f); }

    /** מודיע על קבצים שהשתנו, לרענון ספריית המוזיקה של המכשיר. */
    public interface Listener { void changed(File gone, File there); }

    static final String TMP = ".mptmp", BAK = ".mpbak";

    private final File log, covers;
    private final TrashDir trash;
    public Listener listener;
    private final Map<Integer, Batch> batches = new java.util.LinkedHashMap<>();
    private final Map<Integer, Op> ops = new HashMap<>();
    private int next = 1;
    private FileOutputStream out;
    /** השורה האחרונה ביומן נקטעה באמצע: הבאה מתחילה בשורה חדשה ולא נדבקת אליה. */
    private boolean torn;

    public Ops(File dir, TrashDir trash) throws IOException {
        dir.mkdirs();
        log = new File(dir, "journal.txt");
        covers = new File(dir, "covers");
        this.trash = trash;
        load();
        compact();
        out = new FileOutputStream(log, true);
        torn = log.length() > 0;
        if (torn) {
            java.io.RandomAccessFile r = new java.io.RandomAccessFile(log, "r");
            try { r.seek(r.length() - 1); torn = r.read() != '\n'; } finally { r.close(); }
        }
        recover();
    }

    // ---------- יומן ----------

    private static String esc(String s) {
        return s == null ? "\\0" : s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String un(String s) {
        if (s.equals("\\0")) return null;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                c = s.charAt(++i);
                c = c == 't' ? '\t' : c == 'n' ? '\n' : c == 'r' ? '\r' : c;
            }
            b.append(c);
        }
        return b.toString();
    }

    private static String line(Batch b) { return "B\t" + b.id + "\t" + b.time + "\t" + esc(b.kind) + "\n"; }

    private static String line(Op o) {
        StringBuilder b = new StringBuilder();
        b.append(o.type).append('\t').append(o.id).append('\t').append(o.batch).append('\t').append(o.size).append('\t')
                .append(esc(o.src.getPath())).append('\t').append(o.dst == null ? "\\0" : esc(o.dst.getPath()))
                .append('\t').append(esc(o.key));
        if (o.type == TAGS) {
            Tags t = o.old;
            for (String s : new String[]{t.title, t.artist, t.albumArtist, t.album, t.track, t.year, t.genre, t.hasCover ? "1" : "0"})
                b.append('\t').append(esc(s));
        }
        return b.append('\n').toString();
    }

    private void load() throws IOException {
        if (!log.exists()) return;
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(log), "UTF-8"));
        try {
            for (String l; (l = r.readLine()) != null; ) try {
                String[] f = l.split("\t", -1);
                char c = f[0].charAt(0);
                int id = Integer.parseInt(f[1]);
                if (c == 'B') {
                    Batch b = new Batch();
                    b.id = id; b.time = Long.parseLong(f[2]); b.kind = un(f[3]);
                    batches.put(id, b);
                } else if (c == 'S') {
                    Op o = ops.get(id);
                    if (o != null) { o.state = f[2].charAt(0); if (f.length > 3) o.back = new File(un(f[3])); }
                } else {
                    Op o = new Op();
                    o.type = c; o.id = id; o.batch = Integer.parseInt(f[2]); o.size = Long.parseLong(f[3]);
                    o.src = new File(un(f[4]));
                    o.dst = f[5].equals("\\0") ? null : new File(un(f[5]));
                    o.key = un(f[6]);
                    if (c == TAGS) {
                        Tags t = o.old = new Tags();
                        t.title = un(f[7]); t.artist = un(f[8]); t.albumArtist = un(f[9]); t.album = un(f[10]);
                        t.track = un(f[11]); t.year = un(f[12]); t.genre = un(f[13]); t.hasCover = f[14].equals("1");
                    }
                    Batch b = batches.get(o.batch);
                    if (b == null) continue;
                    b.ops.add(o);
                    ops.put(id, o);
                }
                next = Math.max(next, id + 1);
            } catch (RuntimeException e) {
                // שורה קטועה מקריסה: הפעולה שלה עוד לא התחילה
            }
        } finally { TagIO.close(r); }
    }

    /** שומר את 60 הפעולות האחרונות, ואת כל מה שעדיין בסל. */
    private void compact() throws IOException {
        if (ops.size() < 4000) return;
        int drop = batches.size() - 60;
        StringBuilder s = new StringBuilder();
        List<Integer> gone = new ArrayList<>();
        for (Batch b : batches.values()) {
            boolean keep = drop-- <= 0;
            for (Op o : b.ops) if (o.state == 'p' || o.state == 'r' || (o.type == TRASH && o.state == 'd')) keep = true;
            if (!keep) { gone.add(b.id); continue; }
            s.append(line(b));
            for (Op o : b.ops) { s.append(line(o)); if (o.state != 'p') s.append(stateLine(o)); }
        }
        File t = new File(log.getPath() + ".new");
        FileOutputStream f = new FileOutputStream(t);
        try { f.write(s.toString().getBytes("UTF-8")); f.getFD().sync(); } finally { f.close(); }
        if (!t.renameTo(log)) { t.delete(); return; }
        for (int id : gone) {
            for (Op o : batches.remove(id).ops) { ops.remove(o.id); cover(o).delete(); }
        }
    }

    private void append(String s, boolean sync) throws IOException {
        try {
            out.write((torn ? "\n" + s : s).getBytes("UTF-8"));
            torn = false;
            if (sync) out.getFD().sync();
        } catch (IOException e) { torn = true; throw e; }
    }

    private static String stateLine(Op o) {
        return "S\t" + o.id + "\t" + o.state + (o.state == 'r' ? "\t" + esc(o.back.getPath()) : "") + "\n";
    }

    private void state(Op o, char s) throws IOException {
        o.state = s;
        append(stateLine(o), s == 'r');
    }

    /** זהות של שיר שלא תלויה בשם, במיקום או בתגיות. */
    private static String key(File f) {
        try { return Duplicates.key(TagIO.read(f)); } catch (IOException | RuntimeException e) { return "?" + f.length(); }
    }

    private Op start(Batch b, char type, File src, File dst, Tags old) throws IOException {
        Op o = new Op();
        o.id = next++; o.batch = b.id; o.type = type; o.src = src; o.dst = dst; o.old = old; o.size = src.exists() ? src.length() : dst.length();
        if (type != DIR) o.key = key(src.exists() ? src : dst);
        append(line(o), true);
        b.ops.add(o);
        ops.put(o.id, o);
        return o;
    }

    /** השלמת פעולות שנקטעו בקריסה או בהפסקת חשמל. */
    private void recover() throws IOException {
        for (Op o : new ArrayList<>(ops.values())) {
            if (o.state != 'p' && o.state != 'r') continue;
            if (o.type == TAGS) {
                fixSwap(o.src);
                // לא ידוע אם ההחלפה הספיקה: מסמנים כבוצע, והביטול יחזיר את הערכים הישנים בכל מקרה
                if (o.src.getParentFile().isDirectory()) state(o, o.src.exists() ? 'd' : 'f');
            } else if (o.type == DIR) state(o, o.dst != null && o.dst.exists() ? 'd' : 'f');
            else if (o.state == 'p') {
                int r = settle(o.src, o.dst, o.size);
                if (r >= 0) state(o, r == 1 ? 'd' : 'f');
            } else {
                int r = settle(o.dst, o.back, o.size);
                if (r >= 0) state(o, r == 1 ? 'u' : 'd');
            }
        }
    }

    /** איפה השיר אחרי העברה שנקטעה: 1 ביעד, 0 במקור, ‎-1 אי אפשר לדעת (הכרטיס לא מחובר). */
    private static int settle(File from, File to, long size) throws IOException {
        File tmp = new File(to.getParentFile(), "." + to.getName() + TMP), bak = new File(to.getParentFile(), "." + to.getName() + BAK);
        if (from.getPath().equalsIgnoreCase(to.getPath())) {
            // שינוי אותיות גדולות/קטנות: שני השמות הם אותו קובץ, ולכן כאן לא מוחקים דבר
            if (bak.exists() && !to.exists()) bak.renameTo(to);
            return listed(to) ? 1 : from.exists() ? 0 : -1;
        }
        boolean s = from.exists(), d = to.exists();
        if (!s && !d) {
            // המקור כבר הוסר ושינוי השם לא נשמר לדיסק: העותק הזמני הוא השיר עצמו
            if (tmp.exists() && tmp.length() == size && tmp.renameTo(to)) return 1;
            return from.getParentFile().isDirectory() && to.getParentFile().isDirectory() ? 0 : -1;
        }
        tmp.delete();
        if (s && d) {
            // ההעתקה הושלמה אבל המקור לא הוסר. מסירים אותו רק אם התוכן זהה ואלה בוודאות שני קבצים
            return !alias(from, to) && from.length() == to.length() && crc(from) == crc(to) && from.delete() ? 1 : 0;
        }
        return d ? 1 : 0;
    }

    /** שני נתיבים שיכולים להיות אותו קובץ, למשל כתיב יוניקוד שונה של אותו שם. */
    private static boolean alias(File a, File b) throws IOException {
        java.text.Normalizer.Form n = java.text.Normalizer.Form.NFKC;
        return java.text.Normalizer.normalize(a.getPath(), n).equalsIgnoreCase(java.text.Normalizer.normalize(b.getPath(), n))
                || a.getCanonicalPath().equalsIgnoreCase(b.getCanonicalPath());
    }

    private static void fixSwap(File f) {
        new File(f.getParentFile(), "." + f.getName() + TMP).delete();
        File bak = new File(f.getParentFile(), "." + f.getName() + BAK);
        if (bak.exists()) { if (f.exists()) bak.delete(); else bak.renameTo(f); }
    }

    // ---------- פעולות ----------

    public synchronized Batch begin(String kind) throws IOException {
        Batch b = new Batch();
        b.id = next++; b.time = System.currentTimeMillis(); b.kind = kind;
        batches.put(b.id, b);
        append(line(b), false);
        return b;
    }

    public synchronized void move(Batch b, File src, File dst) throws IOException {
        if (src.getPath().equals(dst.getPath())) return;
        checkMove(src, dst);
        Op o = start(b, MOVE, src, dst, null);
        try { transfer(src, dst); } catch (IOException e) { state(o, 'f'); throw e; }
        state(o, 'd');
        if (listener != null) listener.changed(src, dst);
    }

    public synchronized Op trash(Batch b, File src) throws IOException {
        if (!src.exists()) throw new Failed(Why.GONE, src.getName());
        File dir = trash.forFile(src);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Failed(Why.DENIED, dir.getPath());
        File nm = new File(dir, ".nomedia");
        if (!nm.exists()) nm.createNewFile();
        // הסיומת הנוספת מונעת מנגנים להציג שירים שבסל
        File dst;
        do { dst = new File(dir, next + "_" + clip(src.getName(), 180) + ".trash"); if (dst.exists()) next++; } while (dst.exists());
        Op o = start(b, TRASH, src, dst, null);
        try { transfer(src, dst); } catch (IOException e) { state(o, 'f'); throw e; }
        state(o, 'd');
        if (listener != null) listener.changed(src, null);
        return o;
    }

    /** העברה שמחליפה קובץ קיים. הקיים עובר לסל, וחוזר למקומו אם ההעברה נכשלת. */
    public synchronized void replace(Batch b, File src, File dst) throws IOException {
        if (!src.exists()) throw new Failed(Why.GONE, src.getName());
        Op old = trash(b, dst);
        try { move(b, src, dst); } catch (IOException e) { undo(old); throw e; }
    }

    public synchronized void mkdir(Batch b, File dir) throws IOException {
        if (dir.isDirectory()) return;
        Op o = start(b, DIR, dir.getParentFile(), dir, null);
        boolean ok = dir.mkdirs() || dir.isDirectory();
        state(o, ok ? 'd' : 'f');
        if (!ok) throw new Failed(Why.DENIED, dir.getPath());
    }

    /** מעדכן תגיות. הקובץ החדש נבדק (תגיות וצליל) לפני שהוא מחליף את הישן. */
    public synchronized void tags(Batch b, File f, Tags change) throws IOException {
        if (!f.exists()) throw new Failed(Why.GONE, f.getName());
        Song before = TagIO.read(f, change.cover != null);
        // רק מה שמשתנה, כדי שביטול לא ידרוס עריכה מאוחרת של שדה אחר. ריק פירושו "לא היה"
        Tags was = before.tags, old = new Tags();
        if (change.title != null) old.title = Tags.nn(was.title);
        if (change.artist != null) old.artist = Tags.nn(was.artist);
        if (change.albumArtist != null) old.albumArtist = Tags.nn(was.albumArtist);
        if (change.album != null) old.album = Tags.nn(was.album);
        if (change.track != null) old.track = Tags.nn(was.track);
        if (change.year != null) old.year = Tags.nn(was.year);
        if (change.genre != null) old.genre = Tags.nn(was.genre);
        if (change.cover != null) { old.cover = was.cover; old.hasCover = was.cover != null; }
        Op o = start(b, TAGS, f, null, old);
        if (change.cover != null && old.cover != null) {
            covers.mkdirs();
            FileOutputStream c = new FileOutputStream(cover(o));
            try { c.write(old.cover); c.getFD().sync(); } finally { c.close(); }
        }
        try { rewrite(f, before, change); } catch (IOException e) { state(o, 'f'); throw e; }
        // ציון שהתמונה השתנתה, כדי שהביטול יידע למחוק תמונה שנוספה
        if (change.cover != null && old.cover == null) cover(o, true);
        state(o, 'd');
        if (listener != null) listener.changed(null, f);
    }

    private File cover(Op o) { return new File(covers, o.id + ".img"); }

    private void cover(Op o, boolean empty) throws IOException { covers.mkdirs(); cover(o).createNewFile(); }

    private void rewrite(File f, Song before, Tags c) throws IOException {
        File dir = f.getParentFile(), tmp = new File(dir, "." + f.getName() + TMP), bak = new File(dir, "." + f.getName() + BAK);
        if (dir.getUsableSpace() < f.length() + 4L * 1024 * 1024) throw new Failed(Why.NO_SPACE, f.getName());
        if (!TagIO.canWrite(f)) throw new Failed(Why.FORMAT, f.getName());
        long time = f.lastModified();
        try {
            try { TagIO.write(f, tmp, c); }
            catch (Failed e) { throw e; }
            catch (IOException e) { throw new Failed(dir.canWrite() ? Why.FORMAT : Why.DENIED, f.getName()); }
            Song now = TagIO.read(tmp, c.cover != null);
            if (!matches(now.tags, c) || Math.abs(now.audio.duration - before.audio.duration) > 200 || !sameAudio(before, now))
                throw new Failed(Why.VERIFY, f.getName());
            if (!tmp.renameTo(f)) {
                if (!f.renameTo(bak)) throw new Failed(Why.DENIED, f.getName());
                if (!tmp.renameTo(f)) { bak.renameTo(f); throw new Failed(Why.DENIED, f.getName()); }
                bak.delete();
            }
            f.setLastModified(time);
        } finally {
            tmp.delete();
        }
    }

    private static boolean sameAudio(Song a, Song b) throws IOException {
        long n = a.audio.end - a.audio.start;
        // ב-Ogg מספרי העמודים משתנים, ולכן אורך הצליל בלבד
        if (a.audio.codec.equals("Vorbis") || a.audio.codec.equals("Opus")) return n == b.audio.end - b.audio.start;
        return n == b.audio.end - b.audio.start && crc(a.file, a.audio.start, a.audio.end) == crc(b.file, b.audio.start, b.audio.end);
    }

    private static boolean matches(Tags t, Tags c) {
        return eq(t.title, c.title) && eq(t.artist, c.artist) && eq(t.album, c.album) && eq(t.albumArtist, c.albumArtist)
                && (c.cover == null || (c.cover.length > 0) == t.hasCover);
    }

    private static boolean eq(String is, String want) { return want == null || Tags.nn(is).equals(Tags.nn(Text.tidy(want))); }

    private static void checkMove(File src, File dst) throws Failed {
        if (!src.exists()) throw new Failed(Why.GONE, src.getName());
        if (dst.exists() && !sameFile(src, dst)) throw new Failed(Why.EXISTS, dst.getPath());
    }

    /** שינוי של אותיות גדולות וקטנות בלבד, במערכת קבצים שלא מבדילה ביניהן. */
    private static boolean sameFile(File a, File b) {
        return a.getPath().equalsIgnoreCase(b.getPath()) && a.length() == b.length() && !listed(b);
    }

    private static boolean listed(File f) {
        String[] l = f.getParentFile().list();
        if (l != null) for (String s : l) if (s.equals(f.getName())) return true;
        return false;
    }

    /** העברה: שינוי שם באותו אחסון, ואחרת העתקה, אימות ורק אז הסרת המקור. */
    static void transfer(File src, File dst) throws IOException {
        File dir = dst.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Failed(Why.DENIED, dir.getPath());
        if (src.getPath().equalsIgnoreCase(dst.getPath())) {
            File t = new File(dir, "." + dst.getName() + BAK);
            if (!src.renameTo(t)) throw new Failed(Why.DENIED, src.getName());
            if (!t.renameTo(dst)) { t.renameTo(src); throw new Failed(Why.DENIED, src.getName()); }
            return;
        }
        if (dst.exists()) throw new Failed(Why.EXISTS, dst.getPath());
        if (!forceCopy && src.renameTo(dst)) return;
        long len = src.length(), time = src.lastModified();
        if (dir.getUsableSpace() < len + 2L * 1024 * 1024) throw new Failed(Why.NO_SPACE, src.getName());
        File tmp = new File(dir, "." + dst.getName() + TMP);
        CRC32 c = new CRC32();
        boolean ok = false;
        try {
            FileInputStream i = new FileInputStream(src);
            FileOutputStream o;
            try { o = new FileOutputStream(tmp); } catch (IOException e) { i.close(); throw new Failed(Why.DENIED, dir.getPath()); }
            try {
                byte[] b = new byte[1 << 17];
                for (int n; (n = i.read(b)) > 0; ) { o.write(b, 0, n); c.update(b, 0, n); }
                o.getFD().sync();
            } finally { TagIO.close(i); TagIO.close(o); }
            if (tmp.length() != len || crc(tmp) != c.getValue()) throw new Failed(Why.VERIFY, src.getName());
            if (!tmp.renameTo(dst)) throw new Failed(Why.DENIED, dst.getPath());
            ok = true;
        } finally { if (!ok) tmp.delete(); }
        dst.setLastModified(time);
        if (!src.delete()) { dst.delete(); throw new Failed(Why.DENIED, src.getName()); }
    }

    /** לבדיקות: מתנהג כאילו המקור והיעד באחסונים שונים. */
    static boolean forceCopy;

    static long crc(File f) throws IOException { return crc(f, 0, f.length()); }

    static long crc(File f, long from, long to) throws IOException {
        CRC32 c = new CRC32();
        FileInputStream i = new FileInputStream(f);
        try {
            byte[] b = new byte[1 << 17];
            for (long k = from; k > 0; ) { long s = i.skip(k); if (s <= 0) break; k -= s; }
            for (long k = to - from; k > 0; ) { int n = i.read(b, 0, (int) Math.min(b.length, k)); if (n <= 0) break; c.update(b, 0, n); k -= n; }
        } finally { i.close(); }
        return c.getValue();
    }

    // ---------- ביטול וסל ----------

    public synchronized List<Batch> history() {
        List<Batch> l = new ArrayList<>();
        for (Batch b : batches.values()) if (b.total() > 0) l.add(0, b);
        return l;
    }

    public synchronized List<Op> trashed() {
        List<Op> l = new ArrayList<>();
        for (Batch b : batches.values()) for (Op o : b.ops) if (o.type == TRASH && o.state == 'd' && o.dst.exists()) l.add(0, o);
        return l;
    }

    /** מבטל קבוצת פעולות מהסוף להתחלה. מחזיר {הוחזרו, לא הוחזרו}. */
    public int[] undo(Batch b) throws IOException {
        int ok = 0, bad = 0;
        for (int i = b.ops.size() - 1; i >= 0; i--) {
            Op o = b.ops.get(i);
            if (o.state != 'd') continue;
            boolean r = undo(o);
            if (o.type == DIR) continue;
            if (r) ok++; else bad++;
        }
        return new int[]{ok, bad};
    }

    public synchronized boolean undo(Op o) throws IOException {
        try {
            if (o.type == DIR) {
                // רק תיקייה שנשארה ריקה; delete לא מוחק תיקייה עם תוכן
                if (o.dst.delete()) state(o, 'u');
                return true;
            }
            if (o.state != 'd') return false;
            if (o.type == TAGS) {
                File f = current(o);
                if (f == null) return false;
                Tags t = o.old.copy();
                t.cover = null;
                File c = cover(o);
                if (c.exists()) {
                    t.cover = new byte[(int) c.length()];
                    java.io.DataInputStream d = new java.io.DataInputStream(new FileInputStream(c));
                    try { d.readFully(t.cover); } finally { d.close(); }
                }
                rewrite(f, TagIO.read(f), t);
                c.delete();
                state(o, 'u');
                if (listener != null) listener.changed(null, f);
                return true;
            }
            // קובץ אחר שתפס בינתיים את השם לא זז
            if (!o.dst.exists() || !same(o, o.dst)) return false;
            o.back = o.src.exists() && !sameFile(o.dst, o.src) ? free(o.src) : o.src;
            state(o, 'r');
            try { transfer(o.dst, o.back); } catch (IOException e) { state(o, 'd'); throw e; }
            state(o, 'u');
            if (listener != null) listener.changed(o.type == TRASH ? null : o.dst, o.back);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * שירים שנשארו בתיקיית הסל אחרי התקנה מחדש, כשהיומן כבר לא קיים: מוחזרים לרשימת הסל.
     * המיקום המקורי לא ידוע, ולכן שחזור מביא אותם ל-home.
     */
    public synchronized int adopt(File dir, File home) throws IOException {
        File[] l = dir.listFiles();
        if (l == null) return 0;
        java.util.Set<String> known = new java.util.HashSet<>();
        for (Op o : ops.values()) if (o.type == TRASH && (o.state == 'd' || o.state == 'p' || o.state == 'r')) known.add(o.dst.getPath());
        Batch b = null;
        int n = 0;
        for (File f : l) {
            String s = f.getName();
            int u = s.indexOf('_');
            if (!s.endsWith(".trash") || u < 1 || known.contains(f.getPath())) continue;
            // מספר הפעולה הוא תחילת השם: ממשיכים אחריו כדי שלא ייווצר שם כפול
            try { next = Math.max(next, Integer.parseInt(s.substring(0, u)) + 1); } catch (NumberFormatException e) { continue; }
            if (b == null) b = begin("delete");
            Op o = start(b, TRASH, new File(home, s.substring(u + 1, s.length() - 6)), f, null);
            o.size = f.length();
            state(o, 'd');
            n++;
        }
        return n;
    }

    private static boolean same(Op o, File f) { return o.key == null || o.key.equals(key(f)); }

    /** היכן השיר נמצא עכשיו, אחרי העברות מאוחרות יותר; null אם אינו עוד. */
    private File current(Op o) {
        File f = o.src;
        if (f.exists() && same(o, f)) return f;
        for (Batch b : batches.values()) for (Op x : b.ops)
            if (x.id > o.id && x.type == MOVE && x.state == 'd' && x.src.equals(f) && (o.key == null || o.key.equals(x.key))) f = x.dst;
        return f.exists() && same(o, f) ? f : null;
    }

    /** מחיקה לצמיתות מהסל. */
    public synchronized boolean purge(Op o) throws IOException {
        if (o.type != TRASH || o.state != 'd') return false;
        if (o.dst.exists() && !o.dst.delete()) return false;
        state(o, 'x');
        return true;
    }

    public static File free(File f) {
        if (!f.exists()) return f;
        String n = f.getName(), b = NameParser.stripExt(n), e = n.substring(b.length());
        for (int i = 2; ; i++) {
            File x = new File(f.getParentFile(), b + " (" + i + ")" + e);
            if (!x.exists()) return x;
        }
    }

    /** שם קובץ חוקי בכל מערכות הקבצים, כולל כרטיסי FAT. */
    public static String safeName(String s) {
        s = Text.tidy(s);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') b.append('\u05F4');
            else if (c == ':' ) b.append(" -");
            else if ("\\/*?<>|".indexOf(c) >= 0) b.append(' ');
            else b.append(c);
        }
        String r = Text.tidy(b.toString());
        while (r.endsWith(".")) r = r.substring(0, r.length() - 1).trim();
        while (r.startsWith(".")) r = r.substring(1).trim();
        return clip(r, 200);
    }

    /** קיצור לפי בתים ב-UTF-8 (עברית תופסת 2 בתים לאות, והגבול הוא 255). */
    static String clip(String s, int max) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            n += c < 0x80 ? 1 : c < 0x800 ? 2 : Character.isSurrogate(c) ? 2 : 3;
            if (n > max) return s.substring(0, Character.isLowSurrogate(c) ? i - 1 : i).trim();
        }
        return s;
    }
}
