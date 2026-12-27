package com.musicpilot.app;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import com.musicpilot.app.core.Fingerprint;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.Spectrum;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/** פענוח שני קטעים מהשיר במפענח של המכשיר, לטביעת אצבע ולמדידת איכות. */
public final class Decoder {
    private Decoder() {}

    public interface Stop { boolean stop(); }

    public static void analyze(Song s, Stop stop) throws IOException {
        int[] cut = new int[1];
        s.printA = run(s, 0, Fingerprint.A_MS, cut, stop);
        s.cutoff = cut[0];
        if (s.audio.duration >= Fingerprint.B_MIN_DURATION) s.printB = run(s, Fingerprint.B_AT_MS, Fingerprint.B_MS, null, stop);
    }

    private static int[] run(Song s, int fromMs, int lenMs, int[] cut, Stop stop) throws IOException {
        MediaExtractor x = new MediaExtractor();
        MediaCodec c = null;
        try {
            x.setDataSource(s.file.getPath());
            MediaFormat f = null;
            for (int i = 0; i < x.getTrackCount() && f == null; i++) {
                MediaFormat t = x.getTrackFormat(i);
                String m = t.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("audio/")) { f = t; x.selectTrack(i); }
            }
            if (f == null) return new int[0];
            c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            c.configure(f, null, null, 0);
            c.start();
            int rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            boolean fl = false, in = true;
            if (fromMs > 0) x.seekTo(fromMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            Fingerprint fp = new Fingerprint(rate);
            Spectrum sp = cut == null ? null : new Spectrum(rate);
            long need = (long) rate * lenMs / 1000, got = 0;
            float[] mono = new float[4096];
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            int idle = 0;
            while (got < need) {
                if (stop.stop()) return null;
                if (in) {
                    int i = c.dequeueInputBuffer(5000);
                    if (i >= 0) {
                        int n = x.readSampleData(c.getInputBuffer(i), 0);
                        if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); in = false; }
                        else { c.queueInputBuffer(i, 0, n, x.getSampleTime(), 0); x.advance(); }
                    }
                }
                int o = c.dequeueOutputBuffer(bi, 5000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat g = c.getOutputFormat();
                    int r = g.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    fl = g.containsKey("pcm-encoding") && g.getInteger("pcm-encoding") == AudioFormat.ENCODING_PCM_FLOAT;
                    if (r != rate) { rate = r; need = (long) rate * lenMs / 1000; fp = new Fingerprint(rate); if (sp != null) sp = new Spectrum(rate); }
                    continue;
                }
                if (o < 0) { if (++idle > 600) break; continue; }
                idle = 0;
                ByteBuffer b = c.getOutputBuffer(o);
                b.position(bi.offset);
                b.limit(bi.offset + bi.size);
                b.order(ByteOrder.nativeOrder());
                int frames = bi.size / (fl ? 4 : 2) / Math.max(1, ch), k = 0;
                ShortBuffer sb = fl ? null : b.asShortBuffer();
                FloatBuffer fb = fl ? b.asFloatBuffer() : null;
                for (int i = 0; i < frames && got < need; i++, got++) {
                    float v = 0;
                    for (int j = 0; j < ch; j++) v += fl ? fb.get() : sb.get() / 32768f;
                    mono[k++] = v / ch;
                    if (k == mono.length) { fp.feed(mono, k); if (sp != null) sp.feed(mono, k); k = 0; }
                }
                if (k > 0) { fp.feed(mono, k); if (sp != null) sp.feed(mono, k); }
                c.releaseOutputBuffer(o, false);
                if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
            if (sp != null) cut[0] = sp.cutoff();
            return fp.result();
        } catch (RuntimeException e) {
            // פורמט שהמכשיר לא מפענח או קובץ פגום: ההשוואה תהיה לפי תוכן ושם בלבד
            return new int[0];
        } finally {
            if (c != null) { try { c.stop(); } catch (RuntimeException e) { /* כבר נעצר */ } c.release(); }
            x.release();
        }
    }
}
