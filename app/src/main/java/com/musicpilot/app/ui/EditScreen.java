package com.musicpilot.app.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.musicpilot.app.R;
import com.musicpilot.app.core.NameParser;
import com.musicpilot.app.core.Ops;
import com.musicpilot.app.core.TagFix;
import com.musicpilot.app.core.TagIO;
import com.musicpilot.app.core.Tags;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

/** עריכה ידנית של שיר, או של כמה שירים יחד. השינוי נרשם בתוכנית ומבוצע יחד עם שאר התיקונים. */
final class EditScreen extends Screen {
    private final List<TagFix.Plan> list;
    private final Runnable then;
    private final EditText[] f = new EditText[7];
    private EditText name;
    private String[] vals;
    /** הערכים המשותפים כשהמסך נפתח; null כשהם שונים בין השירים. */
    private String[] common0;
    private String nameVal;
    /** null לא השתנה, ריק הוסרה. */
    private byte[] cover;

    EditScreen(List<TagFix.Plan> l, Runnable then) { list = l; this.then = then; }

    private boolean many() { return list.size() > 1; }

    private static final int[] NAMES = {R.string.l_title, R.string.l_artist, R.string.l_album, R.string.l_album_artist, R.string.l_track, R.string.l_year, R.string.l_genre};

    private static String[] get(Tags t) { return new String[]{t.title, t.artist, t.album, t.albumArtist, t.track, t.year, t.genre}; }

    /** ערך משותף לכל השירים, או null כשהוא שונה ביניהם. */
    private String common(int i) {
        String v = null;
        for (int k = 0; k < list.size(); k++) {
            String x = get(list.get(k).after)[i];
            if (x == null) x = "";
            if (k > 0 && !x.equals(v)) return null;
            v = x;
        }
        return v;
    }

    @Override protected void build() {
        // בנייה מחדש (סיבוב מסך) לא מוחקת מה שהוקלד
        if (f[0] != null || f[1] != null) { vals = new String[7]; for (int i = 0; i < 7; i++) vals[i] = f[i] == null ? null : f[i].getText().toString(); if (name != null) nameVal = name.getText().toString(); }
        LinearLayout p = page(many() ? s(R.string.edit_n, U.songs(a, list.size())) : s(R.string.edit_song)), c = U.col(a);
        U.pad(c, 18, 6);
        if (common0 == null) { common0 = new String[7]; for (int i = 0; i < 7; i++) common0[i] = common(i); }
        boolean locked = false;
        for (TagFix.Plan x : list) if (x.tagsLocked) locked = true;
        if (!many()) {
            TagFix.Plan x = list.get(0);
            c.addView(U.text(a, U.iso(x.song.name()) + "\n" + info(x), 13, U.text2), U.gap(U.full(), 0, 0, 0, 10));
        } else c.addView(U.text(a, s(R.string.edit_n_sub), 13, U.text2), U.gap(U.full(), 0, 0, 0, 10));
        if (locked) c.addView(U.text(a, s(R.string.locked), 13, U.warn), U.gap(U.full(), 0, 0, 0, 10));
        cover(c);
        for (int i = 0; i < 7; i++) {
            if (many() && (i == 0 || i == 4)) continue; // שם ומספר רצועה שונים לכל שיר
            c.addView(U.text(a, s(NAMES[i]), 13, U.text2), U.gap(U.full(), 4, 8, 4, 5));
            String v = common0[i];
            f[i] = Sheet.field(a, vals != null ? vals[i] : v);
            if (v == null) f[i].setHint(R.string.differs);
            if (i == 4 || i == 5) f[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            c.addView(f[i], U.full());
        }
        if (!many()) {
            c.addView(U.text(a, s(R.string.l_file), 13, U.text2), U.gap(U.full(), 4, 14, 4, 5));
            TagFix.Plan x = list.get(0);
            name = Sheet.field(a, nameVal != null ? nameVal : NameParser.stripExt(x.name != null ? x.name : x.song.name()));
            c.addView(name, U.full());
            c.addView(U.button(a, s(R.string.name_from_tags), 3, click(new Runnable() { @Override public void run() {
                Tags t = new Tags();
                t.artist = f[1].getText().toString().trim(); t.album = f[2].getText().toString().trim(); t.track = f[4].getText().toString().trim();
                String n = new TagFix(prefs.fixOptions(), null, null).fill(t, f[0].getText().toString().trim());
                if (n != null && n.length() > 0) name.setText(Ops.safeName(n)); else toast(s(R.string.name_missing));
            } })), U.lp(-2, -2));
        }
        c.addView(U.space(a, 12));
        p.addView(U.scroll(c), rest());
        bottom(U.button(a, s(R.string.save_edit), 0, click(new Runnable() { @Override public void run() { save(); } })));
    }

    private String info(TagFix.Plan x) {
        return U.ltr(U.time(x.song.audio.duration)) + " · " + U.ltr(x.song.audio.codec + " " + x.song.audio.bitrate / 1000 + "kbps") + " · " + U.size(a, x.song.size);
    }

    private void cover(LinearLayout c) {
        LinearLayout r = U.row(a);
        ImageView i = new ImageView(a);
        i.setBackground(U.box(U.surface2, 12));
        i.setClipToOutline(true);
        byte[] b = cover != null ? cover : many() ? null : list.get(0).change != null && list.get(0).change.cover != null ? list.get(0).change.cover : TagIO.cover(list.get(0).song.file);
        Bitmap m = b == null || b.length == 0 ? null : small(b, 256);
        if (m != null) { i.setImageBitmap(m); i.setScaleType(ImageView.ScaleType.CENTER_CROP); }
        else { i.setImageResource(R.drawable.ic_note); i.setImageTintList(android.content.res.ColorStateList.valueOf(U.text2)); i.setPadding(U.dp(22), U.dp(22), U.dp(22), U.dp(22)); }
        r.addView(i, U.lp(U.dp(80), U.dp(80)));
        LinearLayout t = U.col(a);
        t.addView(U.button(a, s(R.string.cover_pick), 1, click(new Runnable() { @Override public void run() {
            a.push(new FolderPicker(s(R.string.cover_pick), list.get(0).song.file.getParentFile(), new FolderPicker.Done() { @Override public void picked(File x) { load(x); } }, true));
        } })), U.full());
        if (m != null || many()) t.addView(U.button(a, s(R.string.cover_remove), 3, click(new Runnable() { @Override public void run() { cover = new byte[0]; build(); } })), U.full());
        r.addView(t, U.gap(U.grow(), 12, 0, 0, 0));
        c.addView(r, U.full());
    }

    private static Bitmap small(byte[] b, int max) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > max * 2) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(b, 0, b.length, o);
    }

    /** תמונה גדולה מוקטנת ל-800 נקודות, כדי לא לנפח כל שיר. */
    private void load(File x) {
        try {
            java.io.RandomAccessFile r = new java.io.RandomAccessFile(x, "r");
            byte[] b = new byte[(int) Math.min(r.length(), 30 << 20)];
            r.readFully(b);
            r.close();
            Bitmap m = small(b, 800);
            if (m == null) { toast(s(R.string.cover_bad)); return; }
            int k = Math.max(m.getWidth(), m.getHeight());
            if (k > 800) m = Bitmap.createScaledBitmap(m, Math.max(1, m.getWidth() * 800 / k), Math.max(1, m.getHeight() * 800 / k), true);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            m.compress(Bitmap.CompressFormat.JPEG, 88, o);
            cover = o.toByteArray();
            build();
        } catch (java.io.IOException | RuntimeException e) { toast(s(R.string.cover_bad)); }
    }

    private void save() {
        for (TagFix.Plan x : list) {
            String[] v = get(x.after);
            for (int i = 0; i < 7; i++) {
                if (f[i] == null) continue;
                String n = f[i].getText().toString().trim();
                if (common0[i] == null && n.length() == 0) continue; // הושאר "שונה בין השירים"
                v[i] = n.length() == 0 ? null : n;
            }
            Tags t = x.after;
            t.title = v[0]; t.artist = v[1]; t.album = v[2]; t.albumArtist = v[3]; t.track = v[4]; t.year = v[5]; t.genre = v[6];
            if (!x.tagsLocked) {
                byte[] had = x.change == null ? null : x.change.cover;
                x.change = TagFix.diff(x.song.tags, t);
                byte[] k = cover != null ? cover : had;
                if (k != null) { if (x.change == null) x.change = new Tags(); x.change.cover = k; }
            }
            if (name != null) {
                String n = Ops.safeName(name.getText().toString()), base = x.song.base();
                x.name = n.length() == 0 || n.equals(base) ? null : n + x.song.name().substring(base.length());
            }
            x.unsure = false;
            x.selected = x.any();
        }
        a.pop();
        then.run();
    }

}
