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

/** מעבר על תיקייה בכלי הסימון. הסימונים והמקום נשמרים אחרי כל שיר. */
public final class MarkSession {
    /** עוד לא הגענו אליו; עברנו בלי סימון; להשאיר; למחוק. */
    public static final char NEW = 'n', PASSED = 'p', KEEP = 'k', DELETE = 'd';

    private final File log;
    public File dir;
    /** true: מה שעבר בלי סימון נמחק. */
    public boolean deleteMost;
    public final List<File> files = new ArrayList<>();
    private final Map<String, Character> marks = new HashMap<>();
    public int pos;
    private FileOutputStream out;

    public MarkSession(File log) { this.log = log; }

    /** התיקייה והמצב של מעבר שלא הסתיים, או false אם אין כזה. */
    public boolean load() {
        marks.clear();
        dir = null;
        if (!log.exists()) return false;
        String at = null;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new FileInputStream(log), "UTF-8"));
            String h = r.readLine();
            if (h == null || h.length() < 3) return false;
            deleteMost = h.charAt(0) == '1';
            dir = new File(h.substring(2));
            for (String l; (l = r.readLine()) != null; ) {
                if (l.length() < 3) continue;
                if (l.charAt(0) == '@') at = l.substring(2); else marks.put(l.substring(2), l.charAt(0));
            }
        } catch (IOException e) { return false; } finally { TagIO.close(r); }
        last = at;
        return dir != null && !marks.isEmpty();
    }

    private String last;

    public void start(File d, boolean deleteMost, List<File> songs, boolean resume) throws IOException {
        if (!resume) { marks.clear(); last = null; }
        dir = d;
        this.deleteMost = deleteMost;
        files.clear();
        files.addAll(songs);
        pos = 0;
        for (int i = 0; i < files.size(); i++) if (files.get(i).getPath().equals(last)) pos = i;
        rewrite();
    }

    private void rewrite() throws IOException {
        close();
        File t = new File(log.getPath() + ".new");
        log.getParentFile().mkdirs();
        StringBuilder b = new StringBuilder();
        b.append(deleteMost ? '1' : '0').append('\t').append(dir.getPath()).append('\n');
        for (File f : files) { char m = mark(f); if (m != NEW) b.append(m).append('\t').append(f.getPath()).append('\n'); }
        if (last != null) b.append("@\t").append(last).append('\n');
        FileOutputStream o = new FileOutputStream(t);
        try { o.write(b.toString().getBytes("UTF-8")); } finally { o.close(); }
        if (!t.renameTo(log)) throw new IOException("session");
        out = new FileOutputStream(log, true);
    }

    private void line(char c, File f) throws IOException { if (out != null) out.write((c + "\t" + f.getPath() + "\n").getBytes("UTF-8")); }

    public char mark(File f) { Character c = marks.get(f.getPath()); return c == null ? NEW : c; }
    public File now() { return pos < files.size() ? files.get(pos) : null; }
    public boolean atEnd() { return pos >= files.size(); }

    public void set(File f, char m) throws IOException { marks.put(f.getPath(), m); line(m, f); }

    /** מעבר קדימה. שיר בלי סימון נרשם כ"עבר". */
    public void next() throws IOException {
        File f = now();
        if (f == null) return;
        if (mark(f) == NEW) set(f, PASSED);
        pos++;
        here();
    }

    public void prev() throws IOException { if (pos > 0) { pos--; here(); } }

    private void here() throws IOException { File f = now(); last = f == null ? null : f.getPath(); if (f != null) line('@', f); }

    /** שיר שלא הגענו אליו לעולם אינו נמחק. */
    public boolean deletes(File f) { char m = mark(f); return m == DELETE || (deleteMost && m == PASSED); }

    public int reached() { int n = 0; for (File f : files) if (mark(f) != NEW) n++; return n; }

    public List<File> toDelete() { List<File> l = new ArrayList<>(); for (File f : files) if (deletes(f)) l.add(f); return l; }

    public void close() { TagIO.close(out); out = null; }

    public void clear() { close(); log.delete(); marks.clear(); last = null; files.clear(); pos = 0; dir = null; }
}
