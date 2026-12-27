package com.musicpilot.app.core;

import java.util.Arrays;

/**
 * טביעת אצבע של צליל: 32 סיביות לכל 46 אלפיות שנייה, לפי כיוון השינוי של האנרגיה ב-33 פסי תדר (300 עד 2000 הרץ).
 * דחיסה, עוצמה ופורמט כמעט לא משנים אותה; ביצוע אחר של אותו שיר כן.
 */
public final class Fingerprint {
    private static final int RATE = 5512, N = 2048, HOP = 256, BANDS = 33;
    /** החלון הראשון: תחילת השיר. */
    public static final int A_MS = 35000;
    /** החלון השני: דקה אחרי ההתחלה, כדי להבדיל בין שירים או גרסאות שחולקים פתיח. */
    public static final int B_AT_MS = 60000, B_MS = 25000, B_MIN_DURATION = 90000;

    private static final Fft FFT = new Fft(N);
    private static final float[] WIN = Fft.hann(N);
    private static final int[] EDGE = new int[BANDS + 1];
    static {
        for (int i = 0; i <= BANDS; i++) EDGE[i] = (int) Math.round(300 * Math.pow(2000.0 / 300, i / (double) BANDS) * N / RATE);
    }

    private final double ratio;
    private final float[] buf = new float[N];
    private int fill;
    private double acc, left;
    private float[] prev;
    private int[] out = new int[800];
    private int count;
    private final float[] re = new float[N], im = new float[N];
    private boolean started;

    public Fingerprint(int sampleRate) {
        ratio = sampleRate / (double) RATE;
        left = ratio;
    }

    /** דגימות מונו בטווח ‎-1..1. שקט בתחילת השיר מדולג. */
    public void feed(float[] x, int n) {
        for (int i = 0; i < n; i++) {
            float v = x[i];
            if (!started) { if (Math.abs(v) < 0.004f) continue; started = true; }
            if (left > 1) { acc += v; left -= 1; continue; }
            acc += v * left;
            push((float) (acc / ratio));
            acc = v * (1 - left);
            left = ratio - (1 - left);
        }
    }

    private void push(float v) {
        buf[fill++] = v;
        if (fill == N) {
            frame();
            System.arraycopy(buf, HOP, buf, 0, N - HOP);
            fill = N - HOP;
        }
    }

    private void frame() {
        for (int i = 0; i < N; i++) { re[i] = buf[i] * WIN[i]; im[i] = 0; }
        synchronized (FFT) { FFT.run(re, im); }
        float[] e = new float[BANDS];
        for (int b = 0; b < BANDS; b++) {
            float s = 0;
            for (int k = EDGE[b]; k < Math.max(EDGE[b + 1], EDGE[b] + 1); k++) s += re[k] * re[k] + im[k] * im[k];
            e[b] = s;
        }
        if (prev != null) {
            int bits = 0;
            for (int b = 0; b < BANDS - 1; b++) if (e[b] - e[b + 1] - (prev[b] - prev[b + 1]) > 0) bits |= 1 << b;
            if (count == out.length) out = Arrays.copyOf(out, count * 2);
            out[count++] = bits;
        }
        prev = e;
    }

    public int[] result() { return Arrays.copyOf(out, count); }

    /** שיעור הסיביות השונות בהסטה הטובה ביותר (0 זהה, סביב 0.5 אין קשר). 1 אם אין די נתונים. */
    public static float distance(int[] a, int[] b, int maxShift) {
        if (a == null || b == null) return 1;
        float best = 1;
        int need = Math.max(80, Math.min(a.length, b.length) * 6 / 10);
        for (int s = -maxShift; s <= maxShift; s++) {
            int i0 = Math.max(0, s), i1 = Math.min(a.length, b.length + s), n = i1 - i0;
            if (n < need) continue;
            int d = 0, c = 0;
            for (int i = i0; i < i1; i += 5) { d += Integer.bitCount(a[i] ^ b[i - s]); c += 32; }
            if (d > 0.42f * c) continue;
            d = 0;
            for (int i = i0; i < i1; i++) d += Integer.bitCount(a[i] ^ b[i - s]);
            float r = d / (32f * n);
            if (r < best) best = r;
        }
        return best;
    }

    /** כמעט הכול שקט או צליל קבוע: אין לטביעה ערך. */
    public static boolean flat(int[] a) {
        if (a == null || a.length < 80) return true;
        int same = 0;
        for (int i = 1; i < a.length; i++) if (Integer.bitCount(a[i] ^ a[i - 1]) <= 1) same++;
        return same > a.length * 6 / 10;
    }
}
