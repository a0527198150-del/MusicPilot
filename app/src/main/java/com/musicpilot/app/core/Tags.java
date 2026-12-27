package com.musicpilot.app.core;

/** ערכי התגיות. null פירושו "אין"; בכתיבה, מחרוזת ריקה פירושה "למחוק". */
public final class Tags {
    public String title, artist, albumArtist, album, track, year, genre;
    /** הערה מתגית ישנה, רק כדי שלא תאבד כשכותבים תגית חדשה. */
    String comment;
    public boolean hasCover;
    public byte[] cover;

    public Tags copy() {
        Tags t = new Tags();
        t.title = title; t.artist = artist; t.albumArtist = albumArtist; t.album = album;
        t.track = track; t.year = year; t.genre = genre; t.comment = comment; t.hasCover = hasCover; t.cover = cover;
        return t;
    }

    static String nn(String s) { return s == null ? "" : s; }

    public boolean sameText(Tags o) {
        return nn(title).equals(nn(o.title)) && nn(artist).equals(nn(o.artist)) && nn(albumArtist).equals(nn(o.albumArtist))
                && nn(album).equals(nn(o.album)) && nn(track).equals(nn(o.track)) && nn(year).equals(nn(o.year))
                && nn(genre).equals(nn(o.genre));
    }

    static String mime(byte[] b) {
        return b != null && b.length > 3 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' ? "image/png" : "image/jpeg";
    }
}
