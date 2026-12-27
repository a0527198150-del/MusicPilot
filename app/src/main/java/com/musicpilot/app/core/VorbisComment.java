package com.musicpilot.app.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** הערות Vorbis, משותף ל-FLAC ול-OGG/Opus. */
final class VorbisComment {
    String vendor = "MusicPilot";
    final List<String> items = new ArrayList<>();

    static VorbisComment parse(byte[] b, int p) {
        VorbisComment v = new VorbisComment();
        int n = TagIO.le32(b, p);
        p += 4;
        if (n < 0 || p + n + 4 > b.length) return v;
        v.vendor = TagIO.str(b, p, n, "UTF-8");
        p += n;
        int k = TagIO.le32(b, p);
        p += 4;
        for (int i = 0; i < k && p + 4 <= b.length; i++) {
            n = TagIO.le32(b, p);
            p += 4;
            if (n < 0 || p + n > b.length) break;
            v.items.add(TagIO.str(b, p, n, "UTF-8"));
            p += n;
        }
        return v;
    }

    private String get(String key) {
        StringBuilder r = new StringBuilder();
        for (String s : items) if (s.length() > key.length() && s.charAt(key.length()) == '=' && s.substring(0, key.length()).equalsIgnoreCase(key)) {
            if (r.length() > 0) r.append(" / ");
            r.append(s, key.length() + 1, s.length());
            if (key.startsWith("METADATA")) break;
        }
        return r.length() == 0 ? null : r.toString();
    }

    void apply(Tags g, boolean cover) {
        g.title = get("TITLE"); g.artist = get("ARTIST"); g.albumArtist = get("ALBUMARTIST"); g.album = get("ALBUM");
        g.track = get("TRACKNUMBER"); g.year = get("DATE"); g.genre = get("GENRE");
        String p = get("METADATA_BLOCK_PICTURE");
        if (p != null) {
            g.hasCover = true;
            if (cover) g.cover = FlacTags.picture(B64.decode(p));
        }
    }

    private void set(String key, String v) {
        if (v == null) return;
        String k = key.toLowerCase(Locale.ROOT) + "=";
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).toLowerCase(Locale.ROOT).startsWith(k)) items.remove(i);
        if (v.length() > 0) items.add(key + "=" + v);
    }

    void update(Tags c, boolean pictureInside) {
        set("TITLE", c.title); set("ARTIST", c.artist); set("ALBUMARTIST", c.albumArtist); set("ALBUM", c.album);
        set("TRACKNUMBER", c.track); set("DATE", c.year); set("GENRE", c.genre);
        if (pictureInside && c.cover != null)
            set("METADATA_BLOCK_PICTURE", c.cover.length == 0 ? "" : B64.encode(FlacTags.pictureBlock(c.cover)));
    }

    byte[] bytes() {
        TagIO.Buf b = new TagIO.Buf();
        byte[] v = TagIO.utf8(vendor);
        b.le32(v.length); b.all(v);
        b.le32(items.size());
        for (String s : items) { byte[] x = TagIO.utf8(s); b.le32(x.length); b.all(x); }
        return b.toByteArray();
    }

    /** android.util.Base64 לא זמין בבדיקות, ו-java.util.Base64 לא קיים לפני אנדרואיד 8. */
    static final class B64 {
        private static final String A = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

        static String encode(byte[] b) {
            StringBuilder s = new StringBuilder(b.length * 4 / 3 + 4);
            for (int i = 0; i < b.length; i += 3) {
                int v = (b[i] & 0xFF) << 16 | (i + 1 < b.length ? (b[i + 1] & 0xFF) << 8 : 0) | (i + 2 < b.length ? b[i + 2] & 0xFF : 0);
                s.append(A.charAt(v >> 18)).append(A.charAt(v >> 12 & 63));
                s.append(i + 1 < b.length ? A.charAt(v >> 6 & 63) : '=').append(i + 2 < b.length ? A.charAt(v & 63) : '=');
            }
            return s.toString();
        }

        static byte[] decode(String s) {
            TagIO.Buf b = new TagIO.Buf();
            int v = 0, n = 0;
            for (int i = 0; i < s.length(); i++) {
                int k = A.indexOf(s.charAt(i));
                if (k < 0) continue;
                v = v << 6 | k;
                n += 6;
                if (n >= 8) { n -= 8; b.write(v >> n); }
            }
            return b.toByteArray();
        }
    }
}
