package com.musicpilot.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import com.musicpilot.app.App;
import com.musicpilot.app.R;

/** מערכת העיצוב: צבעים, מידות ורכיבים. כל המסכים בנויים רק מכאן. */
public final class U {
    private U() {}

    public static int bg, surface, surface2, line, text, text2, accent, onAccent, tint, onTint, warn, warnBg, bad, badBg, onBad;
    public static boolean dark;
    private static float d = 1;

    public static void theme(Context c) {
        d = c.getResources().getDisplayMetrics().density;
        int m = App.get().prefs.num("theme", 0);
        dark = m == 2 || (m == 0 && (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
        if (dark) {
            bg = 0xFF0E151B; surface = 0xFF18222A; surface2 = 0xFF22303A; line = 0xFF2B3A45; text = 0xFFE9EFF3; text2 = 0xFF9DADB9;
            accent = 0xFF6CC7DE; onAccent = 0xFF04222C; tint = 0xFF17394A; onTint = 0xFFBFE7F3; warn = 0xFFFFC36B; warnBg = 0xFF3A2C14;
            bad = 0xFFFF9B8F; badBg = 0xFF43211E; onBad = 0xFF3A0B07;
        } else {
            bg = 0xFFF5F7F9; surface = 0xFFFFFFFF; surface2 = 0xFFEDF1F4; line = 0xFFDFE6EA; text = 0xFF12222D; text2 = 0xFF586A77;
            accent = 0xFF14607E; onAccent = 0xFFFFFFFF; tint = 0xFFDCEDF4; onTint = 0xFF0E4A62; warn = 0xFF8A5200; warnBg = 0xFFFFF0D9;
            bad = 0xFFB3261E; badBg = 0xFFFBE4E1; onBad = 0xFFFFFFFF;
        }
    }

    public static int dp(float v) { return Math.round(v * d); }

    // ---------- רקעים ----------

    public static GradientDrawable box(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    public static GradientDrawable outline(int color, int stroke, float r) {
        GradientDrawable g = box(color, r);
        g.setStroke(dp(1), stroke);
        return g;
    }

    public static Drawable press(Drawable b, float r) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1F0B2B3A), b, box(0xFFFFFFFF, r));
    }

    // ---------- פריסה ----------

    public static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    public static LinearLayout.LayoutParams full() { return lp(-1, -2); }
    public static LinearLayout.LayoutParams grow() { return new LinearLayout.LayoutParams(0, -2, 1); }

    public static LinearLayout.LayoutParams gap(LinearLayout.LayoutParams p, float start, float top, float end, float bottom) {
        p.setMarginStart(dp(start));
        p.setMarginEnd(dp(end));
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        return p;
    }

    public static <T extends View> T pad(T v, float h, float t) { v.setPaddingRelative(dp(h), dp(t), dp(h), dp(t)); return v; }

    public static View space(Context c, float h) { View v = new View(c); v.setLayoutParams(lp(1, dp(h))); return v; }

    public static ScrollView scroll(View v) {
        ScrollView s = new ScrollView(v.getContext());
        s.setFillViewport(true);
        s.setClipToPadding(false);
        s.addView(v, new FrameLayout.LayoutParams(-1, -2));
        return s;
    }

    // ---------- טקסט ----------

    private static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2), 1);
        // גם טקסט באנגלית מיושר לתחילת השורה, כמו כל השאר
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    public static TextView bold(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(MED);
        return t;
    }

    public static TextView center(TextView t) { t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); return t; }

    public static TextView one(TextView t) { t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); return t; }

    public static TextView head(Context c, int s) {
        TextView t = bold(c, c.getString(s), 13, accent);
        t.setPaddingRelative(dp(20), dp(18), dp(20), dp(8));
        return t;
    }

    public static TextView pill(Context c, CharSequence s, int bg, int fg) {
        TextView t = bold(c, s, 11, fg);
        t.setPaddingRelative(dp(8), dp(3), dp(8), dp(3));
        t.setBackground(box(bg, 9));
        t.setSingleLine();
        return t;
    }

    // ---------- רכיבים ----------

    public static ImageView icon(Context c, int res, int color) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(color));
        i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return i;
    }

    public static ImageView iconButton(Context c, int res, int label, View.OnClickListener l) {
        ImageView i = icon(c, res, text);
        i.setContentDescription(c.getString(label));
        i.setPadding(dp(12), dp(12), dp(12), dp(12));
        i.setMinimumWidth(dp(48));
        i.setMinimumHeight(dp(48));
        i.setBackground(press(null, 24));
        i.setOnClickListener(l);
        i.setLayoutParams(lp(dp(48), dp(48)));
        return i;
    }

    public static FrameLayout iconTile(Context c, int res) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(box(tint, 13));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER);
        f.addView(icon(c, res, onTint), p);
        f.setLayoutParams(lp(dp(44), dp(44)));
        return f;
    }

    /** kind: 0 ראשי, 1 עדין, 2 מחיקה, 3 טקסט בלבד. */
    public static TextView button(Context c, CharSequence s, int kind, View.OnClickListener l) {
        TextView t = bold(c, s, 15, kind == 0 ? onAccent : kind == 1 ? onTint : kind == 2 ? onBad : accent);
        center(t);
        t.setMinHeight(dp(48));
        t.setPaddingRelative(dp(16), dp(8), dp(16), dp(8));
        t.setMaxLines(2);
        t.setBackground(press(kind == 3 ? null : box(kind == 0 ? accent : kind == 1 ? tint : bad, 14), 14));
        t.setOnClickListener(l);
        role(t, "android.widget.Button");
        return t;
    }

    static void role(View v, final String cls) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View h, android.view.accessibility.AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(h, i);
                i.setClassName(cls);
            }
        });
    }

    public static void enable(View v, boolean on) { v.setEnabled(on); v.setAlpha(on ? 1 : 0.4f); }

    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(outline(surface, line, 18));
        l.setClipToOutline(true);
        return l;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(line);
        LinearLayout.LayoutParams p = lp(-1, Math.max(1, dp(0.7f)));
        p.setMarginStart(dp(16));
        v.setLayoutParams(p);
        return v;
    }

    /** שורה של כותרת ותיאור, עם רכיב בסוף. */
    public static LinearLayout item(Context c, CharSequence title, CharSequence sub, View end, View.OnClickListener l) {
        LinearLayout r = row(c);
        pad(r, 16, 10);
        r.setMinimumHeight(dp(56));
        LinearLayout t = col(c);
        t.addView(text(c, title, 15, text), full());
        if (sub != null) t.addView(text(c, sub, 13, text2), gap(full(), 0, 3, 0, 0));
        r.addView(t, grow());
        if (end != null) {
            LinearLayout.LayoutParams p = end.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) end.getLayoutParams() : lp(-2, -2);
            p.setMarginStart(dp(12));
            r.addView(end, p);
        }
        if (l != null) { r.setBackground(press(null, 0)); r.setOnClickListener(l); }
        return r;
    }

    public static ImageView chevron(Context c) {
        ImageView i = icon(c, R.drawable.ic_chevron_rtl, text2);
        i.setLayoutParams(lp(dp(22), dp(22)));
        return i;
    }

    private static ColorStateList checks() {
        return new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, text2});
    }

    public static CheckBox check(Context c) {
        CheckBox b = new CheckBox(c);
        b.setButtonTintList(checks());
        return b;
    }

    public static RadioButton radio(Context c) {
        RadioButton b = new RadioButton(c);
        b.setButtonTintList(checks());
        return b;
    }

    public static LinearLayout toggle(Context c, int title, int sub, boolean on, CompoundButton.OnCheckedChangeListener l) {
        final Switch s = new Switch(c);
        s.setChecked(on);
        s.setOnCheckedChangeListener(l);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            s.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, dark ? 0xFF8C9BA6 : 0xFFFFFFFF}));
            s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, text2}));
        }
        return item(c, c.getString(title), sub == 0 ? null : c.getString(sub), s, new View.OnClickListener() {
            @Override public void onClick(View v) { s.toggle(); }
        });
    }

    public interface Pick { void pick(int i); }

    /** שורת מסננים נגללת. */
    public static HorizontalScrollView chips(Context c, final String[] names, final int sel, final Pick p) {
        LinearLayout r = row(c);
        pad(r, 12, 6);
        for (int i = 0; i < names.length; i++) {
            if (names[i] == null) continue;
            final int k = i;
            boolean on = i == sel;
            TextView t = bold(c, names[i], 13, on ? onAccent : text2);
            center(t);
            t.setMinHeight(dp(36));
            t.setPaddingRelative(dp(14), 0, dp(14), 0);
            t.setBackground(press(on ? box(accent, 18) : outline(surface, line, 18), 18));
            t.setSelected(on);
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { p.pick(k); } });
            role(t, "android.widget.Button");
            r.addView(t, gap(lp(-2, dp(36)), 4, 0, 4, 0));
        }
        HorizontalScrollView h = new HorizontalScrollView(c);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(r, new ViewGroup.LayoutParams(-2, -2));
        return h;
    }

    public static String size(Context c, long b) { return ltr(size0(c, b)); }

    private static String size0(Context c, long b) {
        if (b >= 1L << 30) return c.getString(R.string.gb, b / (double) (1L << 30));
        if (b >= 10L << 20) return c.getString(R.string.mb, String.valueOf(Math.round(b / (double) (1 << 20))));
        if (b >= 1 << 20) return c.getString(R.string.mb, String.format(java.util.Locale.US, "%.1f", b / (double) (1 << 20)));
        return c.getString(R.string.kb, Math.max(b > 0 ? 1 : 0, b >> 10));
    }

    public static String time(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }

    /** מקטע שמוצג תמיד משמאל לימין בתוך עברית (מספרים, נתיבים). */
    public static String ltr(String s) { return "\u2066" + s + "\u2069"; }

    /** טקסט שכיוונו נקבע מתוכו, בלי להשפיע על מה שסביבו. */
    public static String iso(String s) { return "\u2068" + s + "\u2069"; }

    public static String songs(Context c, int n) { return c.getResources().getQuantityString(R.plurals.songs, n, n); }
}
