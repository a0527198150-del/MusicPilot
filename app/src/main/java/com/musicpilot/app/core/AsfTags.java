package com.musicpilot.app.core;

import java.io.IOException;
import java.io.RandomAccessFile;

/** WMA, קריאה בלבד. */
final class AsfTags {
    private AsfTags() {}

    static void read(RandomAccessFile r, Song s) throws IOException {
        s.audio.codec = "WMA";
        byte[] h = TagIO.at(r, 0, 30);
        int n = TagIO.le32(h, 16);
        byte[] b = TagIO.at(r, 0, n);
        s.audio.start = n;
        for (int p = 30; p + 24 <= n; ) {
            int k = TagIO.le32(b, p + 16);
            if (k < 24 || p + k > n) break;
            int id = TagIO.le32(b, p);
            int d = p + 24;
            if (id == 0x75B22633) { // Content Description
                int t = TagIO.le16(b, d), a = TagIO.le16(b, d + 2);
                s.tags.title = str(b, d + 10, t);
                s.tags.artist = str(b, d + 10 + t, a);
            } else if (id == 0x8CABDCA1) { // File Properties
                long dur = (TagIO.le32(b, d + 44) & 0xFFFFFFFFL) << 32 | (TagIO.le32(b, d + 40) & 0xFFFFFFFFL);
                long pre = TagIO.le32(b, d + 56) & 0xFFFFFFFFL;
                s.audio.duration = Math.max(0, dur / 10000 - pre);
                s.audio.bitrate = TagIO.le32(b, d + 76);
            } else if (id == 0xB7DC0791 && k >= 86) { // Stream Properties
                s.audio.channels = TagIO.le16(b, d + 56);
                s.audio.sampleRate = TagIO.le32(b, d + 58);
            } else if (id == 0xD2D0A440) { // Extended Content Description
                int c = TagIO.le16(b, d), q = d + 2;
                for (int i = 0; i < c && q + 6 <= p + k; i++) {
                    int nl = TagIO.le16(b, q);
                    String key = str(b, q + 2, nl);
                    q += 2 + nl;
                    int type = TagIO.le16(b, q), vl = TagIO.le16(b, q + 2);
                    if (type == 0) {
                        String v = str(b, q + 4, vl);
                        if (key.equals("WM/AlbumTitle")) s.tags.album = v;
                        else if (key.equals("WM/AlbumArtist")) s.tags.albumArtist = v;
                        else if (key.equals("WM/TrackNumber")) s.tags.track = v;
                        else if (key.equals("WM/Year")) s.tags.year = v;
                    }
                    q += 4 + vl;
                }
            }
            p += k;
        }
    }

    private static String str(byte[] b, int p, int n) {
        String s = TagIO.str(b, p, n, "UTF-16LE");
        int z = s.indexOf('\u0000');
        return z >= 0 ? s.substring(0, z) : s;
    }
}
