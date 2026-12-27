package com.musicpilot.app.core;

/** מודד מהצליל עצמו עד איזה תדר יש תוכן. קידוד חלש חותך את הגבוהים, והחיתוך נשאר גם אחרי המרה ל-320. */
public final class Spectrum {
    private static final int N = 2048;
    private final Fft fft = new Fft(N);
    private final float[] win = Fft.hann(N), re = new float[N], im = new float[N];
    private final double[] sum = new double[N / 2];
    private final int rate;
    private int fill, skip, frames;

    public Spectrum(int sampleRate) { rate = sampleRate; }

    public void feed(float[] x, int n) {
        for (int i = 0; i < n; i++) {
            if (skip > 0) { skip--; continue; }
            re[fill++] = x[i];
            if (fill < N) continue;
            fill = 0;
            double e = 0;
            for (int k = 0; k < N; k++) { e += re[k] * re[k]; re[k] *= win[k]; im[k] = 0; }
            if (e / N > 1e-5) {
                fft.run(re, im);
                for (int k = 0; k < N / 2; k++) sum[k] += re[k] * re[k] + im[k] * im[k];
                frames++;
            }
            skip = rate / 6;
        }
    }

    /** תדר החיתוך בהרץ; 0 אם אין חיתוך חד (הקלטה מלאה, או כזו שדועכת באופן טבעי). */
    public int cutoff() {
        if (frames < 20) return 0;
        double[] db = new double[N / 2];
        for (int k = 0; k < N / 2; k++) db[k] = 10 * Math.log10(sum[k] / frames + 1e-9);
        double hz = rate / (double) N;
        int w = (int) (700 / hz), gap = (int) (250 / hz), best = 0;
        double top = 14;
        for (int k = (int) (7000 / hz); k + gap + w / 2 < N / 2; k++) {
            double lo = mean(db, k - gap - w, k - gap), hi = mean(db, k + gap, Math.min(N / 2, k + gap + w));
            // מעל החיתוך הכול נמוך עד הסוף
            if (lo - hi > top && mean(db, k + gap, N / 2) < hi + 5) { top = lo - hi; best = k; }
        }
        return (int) (best * hz);
    }

    private static double mean(double[] a, int from, int to) {
        double s = 0;
        for (int i = from; i < to; i++) s += a[i];
        return s / Math.max(1, to - from);
    }
}
