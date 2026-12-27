package com.musicpilot.app.core;

import java.io.File;

/** שיר אחד: הקובץ, התגיות והנתונים הטכניים. */
public final class Song {
    public File file;
    public long size, modified;
    public Tags tags = new Tags();
    public AudioInfo audio = new AudioInfo();

    // נתוני כפילויות, מתמלאים רק כשצריך
    public String hash;
    public int[] printA, printB;
    /** תדר החיתוך שנמדד בצליל עצמו (הרץ), 0 אם לא נמדד. */
    public int cutoff;

    public static final class AudioInfo {
        public String codec = "";
        /** אלפיות שנייה. */
        public long duration;
        /** סיביות לשנייה. */
        public int bitrate;
        public int sampleRate, channels;
        public boolean lossless;
        /** תחום בתי הצליל בקובץ, בלי התגיות. */
        public long start, end;
    }

    public String name() { return file.getName(); }
    public String base() { return NameParser.stripExt(file.getName()); }
}
