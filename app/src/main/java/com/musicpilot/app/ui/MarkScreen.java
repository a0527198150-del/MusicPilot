package com.musicpilot.app.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.musicpilot.app.App;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.R;
import com.musicpilot.app.Storage;
import com.musicpilot.app.core.MarkSession;
import com.musicpilot.app.core.Mojibake;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.TagIO;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** סימון ומחיקה: מעבר מהיר שיר אחרי שיר. */
final class MarkScreen extends Screen {
    MarkSession m;
    /** 0 פתיחה, 1 מעבר, 2 רשימה לפני מחיקה. */
    int phase;
    private boolean saved;
    private Card card;
    private TextView where, sum, play;
    private SeekBar seek;
    private TextView time;
    private boolean dragging;
    /** בין שיר לשיר: הקשה או החלקה נוספת לא נספרת לשיר שעוד לא הוצג. */
    private boolean moving;
    private Song song;

    @Override protected void build() {
        if (m == null) { m = new MarkSession(new File(a.getFilesDir(), "state/marks.txt")); saved = m.load() && m.dir.isDirectory(); }
        if (phase == 0) setup(); else if (phase == 1) player(); else review();
    }

    // ---------- פתיחה ----------

    private void setup() {
        if (prefs.dir(Prefs.MARK_DIR) == null && prefs.ok(Prefs.SOURCE)) prefs.dir(Prefs.MARK_DIR, prefs.dir(Prefs.SOURCE));
        LinearLayout p = page(s(R.string.t_mark)), c = U.col(a);
        if (saved) {
            LinearLayout k = U.card(a);
            k.setBackground(U.box(U.tint, 18));
            U.pad(k, 16, 14);
            k.addView(U.bold(a, s(R.string.m_saved), 15, U.onTint));
            k.addView(U.text(a, U.iso(Storage.show(a, m.dir)), 13, U.onTint), U.gap(U.full(), 0, 4, 0, 10));
            k.addView(U.button(a, s(R.string.m_resume), 0, click(new Runnable() { @Override public void run() { start(true); } })), U.full());
            c.addView(k, U.gap(U.full(), 14, 6, 14, 0));
        }
        c.addView(U.head(a, R.string.h_folder));
        LinearLayout k = U.card(a);
        k.addView(folderRow(R.string.f_mark, Prefs.MARK_DIR, rebuild));
        k.addView(U.divider(a));
        k.addView(U.toggle(a, R.string.o_sub, 0, prefs.on("mark_sub", false), new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { prefs.set("mark_sub", on); }
        }));
        c.addView(k, U.gap(U.full(), 14, 0, 14, 0));
        c.addView(U.head(a, R.string.h_mode));
        LinearLayout q = U.card(a);
        q.addView(mode(0, R.string.m_del, R.string.m_del_sub));
        q.addView(U.divider(a));
        q.addView(mode(1, R.string.m_keep, R.string.m_keep_sub));
        c.addView(q, U.gap(U.full(), 14, 0, 14, 0));
        LinearLayout o = U.card(a);
        o.addView(startPoint(this));
        o.addView(U.divider(a));
        o.addView(U.item(a, s(R.string.o_order), s(ORDER[prefs.num("mark_order", 0)]), U.chevron(a), click(new Runnable() { @Override public void run() {
            Sheet h = new Sheet(a, s(R.string.o_order), null);
            for (int i = 0; i < ORDER.length; i++) { final int v = i; h.option(s(ORDER[i]), null, prefs.num("mark_order", 0) == i, new Runnable() { @Override public void run() { prefs.set("mark_order", v); build(); } }); }
            h.show();
        } })));
        c.addView(o, U.gap(U.full(), 14, 14, 14, 14));
        p.addView(U.scroll(c), rest());
        View b = U.button(a, s(saved ? R.string.m_new : R.string.m_start), saved ? 1 : 0, click(new Runnable() { @Override public void run() { start(false); } }));
        U.enable(b, prefs.ok(Prefs.MARK_DIR));
        bottom(b);
    }

    private static final int[] ORDER = {R.string.or_name, R.string.or_new, R.string.or_old, R.string.or_size};
    private static final int[] FROM = {0, 15, 30, 45, 60, -1};

    static View startPoint(final Screen z) {
        final int now = z.prefs.num("mark_from", 30);
        return U.item(z.a, z.s(R.string.o_from), from(z, now), U.chevron(z.a), click(new Runnable() { @Override public void run() {
            Sheet h = new Sheet(z.a, z.s(R.string.o_from), z.s(R.string.o_from_sub));
            for (final int v : FROM) h.option(from(z, v), null, v == now, new Runnable() { @Override public void run() { z.prefs.set("mark_from", v); z.build(); } });
            h.show();
        } }));
    }

    static String from(Screen z, int v) { return v < 0 ? z.s(R.string.from_mid) : v == 0 ? z.s(R.string.from_0) : z.s(R.string.from_n, v); }

    private View mode(final int v, int t, int sub) {
        android.widget.RadioButton r = U.radio(a);
        r.setChecked(prefs.num("mark_mode", 0) == v);
        r.setClickable(false);
        return U.item(a, s(t), s(sub), r, click(new Runnable() { @Override public void run() { prefs.set("mark_mode", v); build(); } }));
    }

    void start(final boolean resume) {
        final File dir = resume ? m.dir : prefs.dir(Prefs.MARK_DIR);
        final boolean del = resume ? m.deleteMost : prefs.num("mark_mode", 0) == 0;
        final int order = prefs.num("mark_order", 0);
        final List<File> l = new ArrayList<>();
        Work.start(new Work.Job() {
            @Override protected void run() throws Exception {
                stage(R.string.w_list, 0);
                l.addAll(Storage.songs(dir, prefs.on("mark_sub", false)));
                final java.util.Map<File, Long> v = new java.util.HashMap<>();
                if (order > 0) for (File f : l) v.put(f, order == 3 ? -f.length() : order == 1 ? -f.lastModified() : f.lastModified());
                Collections.sort(l, new Comparator<File>() {
                    @Override public int compare(File x, File y) {
                        int c = order == 0 ? 0 : v.get(x).compareTo(v.get(y));
                        return c != 0 ? c : x.getPath().compareToIgnoreCase(y.getPath());
                    }
                });
                m.start(dir, del, l, resume);
            }
            @Override protected void done(boolean canceled, Throwable e) {
                if (canceled) return;
                if (e != null) { Sheet.info(a, s(R.string.failed), Moves.why(a, e)); return; }
                if (l.isEmpty()) { m.clear(); saved = false; Sheet.info(a, s(R.string.no_songs), s(R.string.no_songs_sub)); return; }
                phase = m.atEnd() ? 2 : 1;
                song = null;
                build();
                if (phase == 1) load();
                if (!prefs.on("mark_hint", false)) { prefs.set("mark_hint", true); Sheet.info(a, s(R.string.hint_title), s(m.deleteMost ? R.string.hint_del : R.string.hint_keep)); }
            }
        });
    }

    // ---------- מעבר ----------

    private void player() {
        LinearLayout p = page("");
        where = title;
        bar.addView(U.button(a, s(R.string.m_finish), 3, click(new Runnable() { @Override public void run() { finishRun(); } })), U.lp(-2, -2));
        card = new Card();
        p.addView(card, rest());

        LinearLayout t = U.row(a);
        t.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); // סרגל זמן לא מתהפך
        t.setPadding(U.dp(12), 0, U.dp(12), 0);
        play = null;
        final ImageView pl = U.iconButton(a, R.drawable.ic_play, R.string.play, click(new Runnable() { @Override public void run() {
            if (song != null) Preview.toggle(song.file, seek.getProgress() > 0 ? seek.getProgress() : startAt(song));
        } }));
        pl.setBackground(U.press(U.box(U.surface2, 24), 24));
        t.addView(pl);
        seek = new SeekBar(a);
        seek.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(U.accent));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(U.accent));
        seek.setContentDescription(s(R.string.position));
        seek.setMinimumHeight(U.dp(48));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) { if (user) time.setText(clock(v)); }
            @Override public void onStartTrackingTouch(SeekBar b) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar b) { dragging = false; Preview.seek(b.getProgress()); }
        });
        t.addView(seek, new LinearLayout.LayoutParams(0, U.dp(48), 1));
        time = U.text(a, "", 12, U.text2);
        time.setFontFeatureSettings("tnum");
        U.center(time);
        t.addView(time, U.lp(U.dp(76), -2));
        p.addView(t, U.full());

        LinearLayout b = U.row(a);
        U.pad(b, 14, 8);
        b.addView(big(R.drawable.ic_check, R.string.b_keep, U.tint, U.onTint, MarkSession.KEEP), U.gap(U.grow(), 0, 0, 5, 0));
        b.addView(big(R.drawable.ic_trash, R.string.b_del, U.badBg, U.bad, MarkSession.DELETE), U.gap(U.grow(), 5, 0, 0, 0));
        p.addView(b, U.full());
        sum = U.text(a, "", 12.5f, U.text2);
        U.center(sum);
        p.addView(sum, U.gap(U.full(), 14, 0, 14, 10));
        Preview.listener = new Preview.Listener() {
            @Override public void changed() {
                boolean on = Preview.playing();
                pl.setImageResource(on ? R.drawable.ic_pause : R.drawable.ic_play);
                pl.setContentDescription(s(on ? R.string.pause : R.string.play));
                root.removeCallbacks(tick);
                tick.run();
            }
        };
        if (song != null) show();
    }

    private String clock(int ms) { return U.time(ms) + " / " + U.time(song == null ? 0 : song.audio.duration); }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (phase != 1 || seek == null) return;
            if (!dragging && song != null) { seek.setProgress(Preview.at()); time.setText(clock(Preview.at())); }
            if (Preview.playing()) root.postDelayed(this, 300);
        }
    };

    private View big(int icon, int name, int bg, int fg, final char mark) {
        LinearLayout r = U.row(a);
        r.setGravity(Gravity.CENTER);
        r.setMinimumHeight(U.dp(64));
        r.setBackground(U.press(U.box(bg, 20), 20));
        r.addView(U.icon(a, icon, fg), U.lp(U.dp(24), U.dp(24)));
        r.addView(U.bold(a, s(name), 17, fg), U.gap(U.lp(-2, -2), 8, 0, 0, 0));
        r.setOnClickListener(click(new Runnable() { @Override public void run() { decide(mark); } }));
        U.role(r, "android.widget.Button");
        return r;
    }

    private void decide(char mark) {
        if (moving || m.now() == null) return;
        try { m.set(m.now(), mark); } catch (IOException e) { toast(s(R.string.e_io)); return; }
        step(true, mark);
    }

    /** מעבר לשיר הבא או הקודם, עם תנועה קצרה של הכרטיס. */
    void step(final boolean fwd, final char mark) {
        if (moving) return;
        if (!fwd && m.pos == 0) { card.home(); return; }
        moving = !Work.inline;
        try { if (fwd) m.next(); else m.prev(); } catch (IOException e) { toast(s(R.string.e_io)); }
        final Runnable then = new Runnable() {
            @Override public void run() {
                if (m.atEnd()) { moving = false; finishRun(); return; }
                load();
                card.enter(fwd);
                root.postDelayed(new Runnable() { @Override public void run() { moving = false; } }, 150);
            }
        };
        if (Work.inline) then.run(); else card.leave(fwd, then);
    }

    private int startAt(Song s) {
        int v = prefs.num("mark_from", 30);
        long d = s.audio.duration;
        return v < 0 ? (int) (d / 2) : d > 0 && v * 1000L > d * 6 / 10 ? 0 : v * 1000;
    }

    private void load() {
        song = TagIO.read(m.now());
        show();
        if (!Work.inline) {
            if (prefs.on("mark_auto", true)) Preview.play(song.file, startAt(song)); else Preview.stop(); // שהשיר הקודם לא ימשיך מתחת לכרטיס החדש
            File n = m.pos + 1 < m.files.size() ? m.files.get(m.pos + 1) : null;
            Preview.ahead(n, n == null ? 0 : startAt(TagIO.read(n)));
        }
    }

    private void show() {
        where.setText(s(R.string.m_where, m.pos + 1, m.files.size()));
        seek.setMax((int) Math.max(1, song.audio.duration));
        seek.setProgress(0);
        time.setText(clock(0));
        card.show(song, m.mark(song.file));
        int d = m.toDelete().size();
        sum.setText(s(R.string.m_sum, d, m.reached() - d));
    }

    private void finishRun() {
        Preview.stop();
        phase = 2;
        build();
    }

    /** כרטיס השיר, מגיב להחלקה. */
    private final class Card extends FrameLayout {
        final LinearLayout box;
        final ImageView art;
        final TextView name, singer, info, state;
        private float downX, downY;
        private boolean drag;
        private VelocityTracker vt;
        private final int slop = ViewConfiguration.get(a).getScaledTouchSlop();

        Card() {
            super(a);
            box = U.card(a);
            box.setGravity(Gravity.CENTER);
            U.pad(box, 16, 12);
            art = new ImageView(a) {
                @Override protected void onMeasure(int w, int h) {
                    int s = MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(w), Math.min(MeasureSpec.getSize(h), U.dp(280))), MeasureSpec.EXACTLY);
                    super.onMeasure(s, s);
                }
            };
            art.setClipToOutline(true);
            box.addView(art, new LinearLayout.LayoutParams(-1, 0, 1));
            name = U.bold(a, "", 18, U.text);
            U.center(name);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            box.addView(name, U.gap(U.full(), 0, 12, 0, 0));
            singer = U.one(U.text(a, "", 14.5f, U.accent));
            U.center(singer);
            box.addView(singer, U.gap(U.full(), 0, 6, 0, 0));
            info = U.one(U.text(a, "", 12.5f, U.text2));
            U.center(info);
            box.addView(info, U.gap(U.full(), 0, 6, 0, 0));
            state = U.pill(a, "", U.tint, U.onTint);
            box.addView(state, U.gap(U.lp(-2, -2), 0, 10, 0, 0));
            LayoutParams p = new LayoutParams(-1, -1);
            p.setMargins(U.dp(14), U.dp(2), U.dp(14), U.dp(6));
            addView(box, p);
        }

        void show(Song x, char mark) {
            String t = Mojibake.repair(x.tags.title), ar = Mojibake.repair(x.tags.artist);
            name.setText(t == null || Mojibake.isLost(t) ? x.base() : t);
            singer.setText(ar == null ? s(R.string.no_artist) : ar);
            info.setText(U.ltr(x.audio.bitrate / 1000 + "kbps") + " · " + U.size(a, x.size) + " · " + U.iso(x.file.getParentFile().getName()));
            byte[] b = x.tags.hasCover ? TagIO.cover(x.file) : null;
            Bitmap bm = null;
            if (b != null) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(b, 0, b.length, o); o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(o.outWidth, o.outHeight) / U.dp(200)))); o.inJustDecodeBounds = false; bm = BitmapFactory.decodeByteArray(b, 0, b.length, o); }
            art.setBackground(U.box(bm == null ? U.tint : 0, 18));
            if (bm != null) { art.setImageTintList(null); art.setPadding(0, 0, 0, 0); art.setScaleType(ImageView.ScaleType.CENTER_CROP); art.setImageBitmap(bm); }
            else { int q = U.dp(44); art.setPadding(q, q, q, q); art.setScaleType(ImageView.ScaleType.FIT_CENTER); art.setImageResource(R.drawable.ic_note); art.setImageTintList(android.content.res.ColorStateList.valueOf(U.onTint)); }
            boolean k = mark == MarkSession.KEEP, d = mark == MarkSession.DELETE;
            state.setText(s(k ? R.string.st_keep : d ? R.string.st_del : m.deleteMost ? R.string.st_pass_del : R.string.st_pass_keep));
            state.setTextColor(k ? U.onTint : d ? U.bad : U.text2);
            state.setBackground(U.box(k ? U.tint : d ? U.badBg : U.surface2, 9));
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (vt == null) vt = VelocityTracker.obtain();
            vt.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downX = e.getX(); downY = e.getY(); drag = false; return true;
                case MotionEvent.ACTION_MOVE:
                    if (!drag && Math.abs(e.getX() - downX) > slop && Math.abs(e.getX() - downX) > Math.abs(e.getY() - downY)) drag = true;
                    if (drag) { float d = e.getX() - downX; box.setTranslationX(d); box.setRotation(d / getWidth() * 5); }
                    return true;
                case MotionEvent.ACTION_UP:
                    vt.computeCurrentVelocity(1000);
                    float v = vt.getXVelocity(), d = e.getX() - downX;
                    boolean go = drag && (Math.abs(d) > getWidth() * 0.28f || (Math.abs(v) > U.dp(500) && v * d > 0));
                    // בעברית השיר הבא נמצא משמאל, ולכן ההחלקה אליו היא ימינה
                    if (go) MarkScreen.this.step(d > 0, (char) 0); else home();
                    // בלי break: ניקוי משותף
                case MotionEvent.ACTION_CANCEL:
                    if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) home();
                    vt.recycle();
                    vt = null;
                    return true;
                default: return true;
            }
        }

        void home() { box.animate().translationX(0).rotation(0).setDuration(140); }

        void leave(boolean fwd, Runnable then) {
            box.animate().translationX((fwd ? 1 : -1) * getWidth()).rotation(fwd ? 5 : -5).setDuration(110).withEndAction(then);
        }

        void enter(boolean fwd) {
            box.animate().cancel();
            box.setRotation(0);
            box.setTranslationX(fwd ? -getWidth() * 0.25f : getWidth() * 0.25f);
            box.setAlpha(0.2f);
            box.animate().translationX(0).alpha(1).setDuration(120).withEndAction(null);
        }
    }

    // ---------- רשימה לפני מחיקה ----------

    private void review() {
        final List<File> l = new ArrayList<>();
        for (File f : m.files) if (m.mark(f) != MarkSession.NEW) l.add(f);
        Collections.sort(l, new Comparator<File>() { @Override public int compare(File x, File y) { return (m.deletes(x) ? 0 : 1) - (m.deletes(y) ? 0 : 1); } });
        LinearLayout p = page(s(R.string.m_review));
        int left = m.files.size() - l.size();
        TextView t = U.text(a, left > 0 ? s(R.string.m_left, U.songs(a, left)) : s(R.string.m_all_done), 13, U.text2);
        p.addView(t, U.gap(U.full(), 20, 0, 20, 8));
        if (l.isEmpty()) { p.addView(empty(R.drawable.ic_mark, s(R.string.m_none), null, null), rest()); return; }
        ListView v = Rows.list(a);
        final TextView go = U.button(a, "", 2, click(new Runnable() { @Override public void run() { delete(); } }));
        v.setAdapter(new Rows.Adapter() {
            @Override public int getCount() { return l.size(); }
            @Override protected View row(int i, View old) {
                final File f = l.get(i);
                final Rows.SongRow r = old != null ? (Rows.SongRow) old : new Rows.SongRow(a);
                boolean d = m.deletes(f);
                r.a.setText(com.musicpilot.app.core.NameParser.stripExt(f.getName()));
                r.b.setText(s(d ? R.string.st_del : R.string.st_keep));
                r.b.setTextColor(d ? U.bad : U.accent);
                r.c.setText(U.size(a, f.length()));
                r.pill(null, 0, 0);
                View.OnClickListener c = new View.OnClickListener() { @Override public void onClick(View q) {
                    try { m.set(f, m.deletes(f) ? MarkSession.KEEP : MarkSession.DELETE); } catch (IOException e) { toast(s(R.string.e_io)); }
                    notifyDataSetChanged();
                    total(go);
                } };
                r.check(d, true, c);
                r.setOnClickListener(c);
                return r;
            }
        });
        p.addView(v, rest());
        if (left > 0) bottom(go, U.button(a, s(R.string.m_continue), 1, click(new Runnable() { @Override public void run() { again(); } })));
        else bottom(go);
        total(go);
    }

    private void total(TextView go) {
        long z = 0;
        List<File> d = m.toDelete();
        for (File f : d) z += f.length();
        go.setText(d.isEmpty() ? s(R.string.m_nothing) : s(R.string.m_delete, U.songs(a, d.size()), U.size(a, z)));
        U.enable(go, !d.isEmpty());
    }

    private void again() {
        if (m.atEnd()) for (int i = 0; i < m.files.size(); i++) if (m.mark(m.files.get(i)) == MarkSession.NEW) { m.pos = i; break; }
        phase = 1;
        song = null;
        build();
        load();
    }

    private void delete() {
        final List<File> gone = m.toDelete();
        List<Moves.Item> l = new ArrayList<>();
        for (File f : gone) l.add(new Moves.Item(f, null));
        Moves.run(a, "delete", l, new Moves.After() {
            @Override public void done() {
                boolean end = m.reached() == m.files.size();
                // שיר ששוחזר מהסל חוזר בלי סימון, ולא מחכה שוב למחיקה
                try { for (File f : gone) m.set(f, MarkSession.NEW); } catch (IOException e) { /* הסימון בלבד */ }
                if (end) m.clear(); else m.close();
                m = null;
                phase = 0;
                song = null;
                build();
            }
        });
    }

    @Override public boolean back() {
        if (phase == 0) return false;
        if (phase == 2 && m.reached() < m.files.size()) { again(); return true; }
        Preview.stop();
        m.close();
        m = null;
        phase = 0;
        song = null;
        build();
        toast(s(R.string.m_kept));
        return true;
    }

    @Override public void closed() { Preview.listener = null; Preview.stop(); if (m != null) m.close(); }
}
