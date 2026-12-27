package com.musicpilot.app.core;

/** ציון איכות לבחירת העותק ששומרים. */
public final class Quality {
    private Quality() {}

    /** קצב ה-MP3 שתדר חיתוך כזה מתאים לו. */
    static int cap(int cutoff) {
        if (cutoff <= 0) return 2000;
        // נמדד מול LAME: ‏96→15.4k, ‏128→16.7k, ‏160→17.5k, ‏192→18.9k, ‏256→19.5k, ‏320→20.1k
        if (cutoff < 12000) return 64;
        if (cutoff < 16000) return 100;
        if (cutoff < 17100) return 128;
        if (cutoff < 18200) return 160;
        if (cutoff < 19200) return 200;
        if (cutoff < 19850) return 256;
        return 2000;
    }

    private static float factor(String codec) {
        if (codec.equals("AAC")) return 1.3f;
        if (codec.equals("Opus")) return 1.5f;
        if (codec.equals("Vorbis")) return 1.25f;
        return 1;
    }

    /** שווה ערך לקצב MP3. */
    public static int score(Song s) {
        int own = s.audio.lossless ? 1000 : Math.min(400, Math.round(s.audio.bitrate / 1000f * factor(s.audio.codec)));
        return Math.min(own, cap(s.cutoff));
    }

    /** הקובץ מצהיר על איכות גבוהה, אבל הצליל נחתך כמו בקידוד חלש. */
    public static boolean inflated(Song s) {
        int own = s.audio.lossless ? 1000 : Math.round(s.audio.bitrate / 1000f * factor(s.audio.codec));
        return own > cap(s.cutoff) * 1.45f;
    }

    /** חיובי אם a עדיף באופן מורגש, 0 אם שווים. */
    public static int compare(Song a, Song b) {
        int x = score(a), y = score(b);
        if (Math.abs(x - y) <= Math.max(x, y) * 0.12f) return 0;
        return x - y;
    }
}
