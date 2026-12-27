package com.musicpilot.app.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import com.musicpilot.app.App;
import java.io.File;
import java.io.IOException;

/** נגן אחד לכל האפליקציה: השמעה מקדימה וכלי הסימון. */
public final class Preview {
    private Preview() {}

    public interface Listener { void changed(); }

    private static MediaPlayer now, next;
    private static File file, nextFile;
    private static int nextFrom;
    private static boolean nextReady, preparing, focus;
    static Listener listener;

    private static AudioManager am() { return (AudioManager) App.get().getSystemService(Context.AUDIO_SERVICE); }

    private static final AudioManager.OnAudioFocusChangeListener FOCUS = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int f) { if (f == AudioManager.AUDIOFOCUS_LOSS || f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause(); }
    };

    /** ניתוק אוזניות עוצר, ולא ממשיך ברמקול. */
    private static final BroadcastReceiver NOISY = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); }
    };

    private static MediaPlayer make(File f) throws IOException {
        MediaPlayer m = new MediaPlayer();
        m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        m.setDataSource(f.getPath());
        return m;
    }

    @SuppressWarnings("deprecation")
    private static void focus() {
        if (focus) return;
        focus = true;
        am().requestAudioFocus(FOCUS, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        App.get().registerReceiver(NOISY, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }

    /** @param from נקודת התחלה באלפיות שנייה */
    static void play(final File f, final int from) {
        focus();
        if (now != null) { now.release(); now = null; }
        file = f;
        if (next != null && f.equals(nextFile) && nextReady && nextFrom == from) {
            now = next;
            next = null;
            preparing = false;
            hook(now);
            now.start();
            changed();
            return;
        }
        try {
            final MediaPlayer m = now = make(f);
            preparing = true;
            hook(m);
            m.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    if (now != m) return;
                    preparing = false;
                    if (from > 0 && from < m.getDuration() - 3000) m.seekTo(from);
                    m.start();
                    changed();
                }
            });
            m.prepareAsync();
        } catch (IOException | RuntimeException e) {
            stopNow();
        }
        changed();
    }

    private static void hook(MediaPlayer m) {
        m.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { @Override public void onCompletion(MediaPlayer p) { changed(); } });
        m.setOnErrorListener(new MediaPlayer.OnErrorListener() { @Override public boolean onError(MediaPlayer p, int w, int e) { if (p == now) stopNow(); changed(); return true; } });
    }

    /** מכין את השיר הבא מראש, כדי שהמעבר יהיה מיידי. */
    static void ahead(final File f, final int from) {
        if (next != null) { next.release(); next = null; }
        nextReady = false;
        nextFile = f;
        nextFrom = from;
        if (f == null) return;
        try {
            final MediaPlayer m = next = make(f);
            m.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    if (next != m) return;
                    if (from > 0 && from < m.getDuration() - 3000) {
                        m.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() { @Override public void onSeekComplete(MediaPlayer q) { if (next == m) nextReady = true; } });
                        m.seekTo(from);
                    } else nextReady = true;
                }
            });
            m.setOnErrorListener(new MediaPlayer.OnErrorListener() { @Override public boolean onError(MediaPlayer p, int w, int e) { return true; } });
            m.prepareAsync();
        } catch (IOException | RuntimeException e) {
            if (next != null) next.release();
            next = null;
        }
    }

    static void toggle(File f) { toggle(f, 0); }

    /** @param from מאיפה להתחיל אם השיר עוד לא טעון, למשל אחרי יציאה מהאפליקציה וחזרה */
    static void toggle(File f, int from) { if (f.equals(file) && now != null) toggle(); else play(f, from); }

    static void toggle() {
        if (now == null || preparing) return;
        try { if (now.isPlaying()) now.pause(); else { focus(); now.start(); } } catch (IllegalStateException e) { stopNow(); }
        changed();
    }

    static void pause() { try { if (now != null && !preparing && now.isPlaying()) now.pause(); } catch (IllegalStateException e) { stopNow(); } changed(); }

    static boolean playing() { try { return now != null && !preparing && now.isPlaying(); } catch (IllegalStateException e) { return false; } }
    static boolean playing(File f) { return f.equals(file) && playing(); }
    static int at() { try { return now == null || preparing ? 0 : now.getCurrentPosition(); } catch (IllegalStateException e) { return 0; } }
    static void seek(int ms) { try { if (now != null && !preparing) now.seekTo(ms); } catch (IllegalStateException e) { stopNow(); } }

    private static void stopNow() { if (now != null) now.release(); now = null; preparing = false; }

    @SuppressWarnings("deprecation")
    static void stop() {
        stopNow();
        ahead(null, 0);
        file = null;
        if (focus) {
            focus = false;
            am().abandonAudioFocus(FOCUS);
            try { App.get().unregisterReceiver(NOISY); } catch (IllegalArgumentException e) { /* לא נרשם */ }
        }
        changed();
    }

    private static void changed() { if (listener != null) listener.changed(); }
}
