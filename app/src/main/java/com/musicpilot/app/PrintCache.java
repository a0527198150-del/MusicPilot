package com.musicpilot.app;

import com.musicpilot.app.core.Song;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** תוצאות הניתוח של כל שיר, כדי שסריקה חוזרת תטפל רק בשירים חדשים. נוסף לקובץ תוך כדי סריקה. */
public final class PrintCache {
    private static final int VERSION = 1;

    static final class Entry { int[] a, b; int cutoff; }

    private final File file;
    private final Map<String, Entry> map = new HashMap<>();
    private DataOutputStream out;

    public PrintCache(File f) { file = f; }

    public void open() throws IOException {
        if (file.exists()) {
            DataInputStream i = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 1 << 16));
            try {
                if (i.readInt() == VERSION) while (true) {
                    String k = i.readUTF();
                    Entry e = new Entry();
                    e.cutoff = i.readInt();
                    e.a = ints(i);
                    e.b = ints(i);
                    map.put(k, e);
                }
            } catch (IOException e) { /* סוף הקובץ, או רשומה אחרונה קטועה */ } finally { i.close(); }
        }
        // כתיבה מחדש מנקה רשומה קטועה, אם הייתה
        File t = new File(file.getPath() + ".new");
        out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(t), 1 << 16));
        out.writeInt(VERSION);
        for (Map.Entry<String, Entry> e : map.entrySet()) write(e.getKey(), e.getValue());
        out.close();
        t.renameTo(file);
        out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file, true), 1 << 14));
    }

    private static int[] ints(DataInputStream i) throws IOException {
        int n = i.readInt();
        if (n < 0 || n > 100000) throw new IOException();
        int[] a = new int[n];
        for (int k = 0; k < n; k++) a[k] = i.readInt();
        return a;
    }

    private void write(String k, Entry e) throws IOException {
        out.writeUTF(k);
        out.writeInt(e.cutoff);
        for (int[] x : new int[][]{e.a, e.b}) { out.writeInt(x.length); for (int v : x) out.writeInt(v); }
    }

    public boolean fill(String key, Song s) {
        Entry e = map.get(key);
        if (e == null) return false;
        s.printA = e.a; s.printB = e.b; s.cutoff = e.cutoff;
        return true;
    }

    public void put(String key, Song s) throws IOException {
        Entry e = new Entry();
        e.a = s.printA == null ? new int[0] : s.printA;
        e.b = s.printB == null ? new int[0] : s.printB;
        e.cutoff = s.cutoff;
        map.put(key, e);
        write(key, e);
    }

    public void close() { if (out != null) try { out.close(); } catch (IOException e) { /* מטמון בלבד */ } }
}
