package com.musicpilot.app.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import com.musicpilot.app.App;
import com.musicpilot.app.R;

/** עבודה אחת ברקע עם חלון התקדמות וביטול. */
public final class Work {
    private Work() {}

    public abstract static class Job {
        volatile boolean stop;
        volatile int done, total;
        volatile String stage;
        Throwable error;
        MainActivity owner;

        /** ברקע. */
        protected abstract void run() throws Exception;
        /** במסך, גם אחרי ביטול. */
        protected abstract void done(boolean canceled, Throwable error);

        public boolean stopped() { return stop; }
        public void stage(int res, int total) { stage = App.hebrew(App.get()).getString(res); done = 0; this.total = total; }
        public void step() { done++; }
        public void at(int n) { done = n; }
    }

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static MainActivity act;
    private static Job job;
    private static FrameLayout panel;
    private static TextView stage, count;
    private static ProgressBar bar;
    /** בבדיקות: להריץ באותו חוט. */
    public static boolean inline;

    static void attach(MainActivity a) { act = a; if (job != null) show(); }
    static void detach(MainActivity a) { if (act == a) { act = null; panel = null; } }
    static boolean busy() { return job != null; }
    static void cancel() { if (job != null) { job.stop = true; if (stage != null) stage.setText(R.string.stopping); } }

    public static void start(final Job j) {
        if (job != null) return;
        job = j;
        j.owner = act;
        if (inline) {
            try { j.run(); } catch (Throwable e) { j.error = e; }
            finish(j);
            return;
        }
        show();
        final PowerManager.WakeLock w = ((PowerManager) App.get().getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MusicPilot:work");
        w.setReferenceCounted(false);
        w.acquire(3 * 60 * 60 * 1000L);
        Thread t = new Thread("work") {
            @Override public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT + 2);
                try { j.run(); } catch (Throwable e) { j.error = e; }
                w.release();
                H.post(new Runnable() { @Override public void run() { finish(j); } });
            }
        };
        t.start();
    }

    private static void finish(Job j) {
        job = null;
        H.removeCallbacks(TICK);
        if (panel != null && act != null) { act.host().removeView(panel); act.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
        panel = null;
        if (act != null) act.workEnded();
        // אם המסך שהתחיל נסגר בינתיים, התוצאה רשומה בהיסטוריה
        if (act != null && act == j.owner) j.done(j.stop, j.error);
    }

    private static final Runnable TICK = new Runnable() {
        @Override public void run() {
            Job j = job;
            if (j == null || panel == null) return;
            if (!j.stop && j.stage != null) stage.setText(j.stage);
            bar.setIndeterminate(j.total <= 0);
            if (j.total > 0) { bar.setMax(j.total); bar.setProgress(j.done); count.setText(U.ltr(j.done + " / " + j.total)); } else count.setText(j.done > 0 ? String.valueOf(j.done) : "");
            H.postDelayed(this, 120);
        }
    };

    private static void show() {
        if (act == null) return;
        panel = panel(act);
        act.host().addView(panel, new FrameLayout.LayoutParams(-1, -1));
        act.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        TICK.run();
    }

    static FrameLayout panel(MainActivity a) {
        FrameLayout f = new FrameLayout(a);
        f.setBackgroundColor(U.bg);
        f.setClickable(true);
        LinearLayout c = U.col(a);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        U.pad(c, 32, 0);
        stage = U.bold(a, a.getString(R.string.working), 18, U.text);
        U.center(stage);
        c.addView(stage, U.full());
        bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(U.accent));
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(U.accent));
        c.addView(bar, U.gap(U.full(), 0, 18, 0, 6));
        count = U.text(a, "", 14, U.text2);
        count.setFontFeatureSettings("tnum");
        c.addView(count, U.lp(-2, -2));
        c.addView(U.button(a, a.getString(R.string.stop), 1, new View.OnClickListener() { @Override public void onClick(View v) { cancel(); } }), U.gap(U.lp(U.dp(140), -2), 0, 22, 0, 0));
        f.addView(c, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        return f;
    }
}
