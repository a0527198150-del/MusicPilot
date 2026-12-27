package com.musicpilot.app.ui;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.musicpilot.app.R;
import java.util.ArrayList;
import java.util.List;

/** חלון תחתון לבחירות ולאישורים. */
public final class Sheet {
    private static final List<Sheet> open = new ArrayList<>();

    private final MainActivity a;
    private final FrameLayout shade;
    public final LinearLayout body;
    private final LinearLayout box, foot;
    /** נקרא כשנסגר בלי בחירה (חזרה או הקשה מחוץ לחלון). */
    public Runnable onCancel;
    public boolean locked;

    public Sheet(MainActivity a, CharSequence title, CharSequence sub) {
        this.a = a;
        shade = new FrameLayout(a);
        shade.setBackgroundColor(0x99000A12);
        shade.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        shade.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (!locked) cancel(); } });
        box = U.col(a);
        GradientDrawable g = U.box(U.surface, 0);
        float r = U.dp(22);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(g);
        box.setClickable(true);
        box.setPadding(0, U.dp(20), 0, a.insetBottom + U.dp(12));
        TextView t = U.bold(a, title, 18, U.text);
        box.addView(t, U.gap(U.full(), 20, 0, 20, 0));
        if (sub != null) box.addView(U.text(a, sub, 14, U.text2), U.gap(U.full(), 20, 6, 20, 0));
        body = U.col(a);
        ScrollView s = new ScrollView(a);
        s.addView(body);
        box.addView(s, U.gap(new LinearLayout.LayoutParams(-1, -2, 1), 0, 10, 0, 0));
        foot = U.row(a);
        box.addView(foot, U.gap(U.full(), 16, 10, 16, 0));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        p.topMargin = a.insetTop + U.dp(32);
        shade.addView(box, p);
    }

    public Sheet button(CharSequence s, int kind, final Runnable r) {
        foot.addView(U.button(a, s, kind, new View.OnClickListener() {
            @Override public void onClick(View v) { close(); if (r != null) r.run(); }
        }), U.gap(foot.getChildCount() == 0 ? U.grow() : new LinearLayout.LayoutParams(0, -2, 1), foot.getChildCount() == 0 ? 0 : 8, 0, 0, 0));
        return this;
    }

    /** שורה שבחירתה סוגרת את החלון. */
    public Sheet option(CharSequence t, CharSequence sub, boolean on, final Runnable r) {
        View end = null;
        if (on) { end = U.icon(a, R.drawable.ic_check, U.accent); end.setLayoutParams(U.lp(U.dp(22), U.dp(22))); }
        LinearLayout i = U.item(a, t, sub, end, new View.OnClickListener() { @Override public void onClick(View v) { close(); r.run(); } });
        i.setPaddingRelative(U.dp(20), U.dp(10), U.dp(20), U.dp(10));
        body.addView(i, U.full());
        return this;
    }

    public Sheet show() {
        a.hideKeyboard();
        if (foot.getChildCount() == 0) foot.setVisibility(View.GONE);
        open.add(this);
        a.host().addView(shade, new FrameLayout.LayoutParams(-1, -1));
        box.setTranslationY(U.dp(60));
        shade.setAlpha(0);
        shade.animate().alpha(1).setDuration(150);
        box.animate().translationY(0).setDuration(200);
        return this;
    }

    public void close() {
        if (!open.remove(this)) return;
        a.hideKeyboard();
        a.host().removeView(shade);
    }

    private void cancel() { close(); if (onCancel != null) onCancel.run(); }

    static boolean closeTop() {
        if (open.isEmpty()) return false;
        Sheet s = open.get(open.size() - 1);
        if (!s.locked) s.cancel();
        return true;
    }

    static void insets(int bottom) { for (Sheet s : open) s.box.setPadding(0, U.dp(20), 0, bottom + U.dp(12)); }
    public static Sheet top() { return open.isEmpty() ? null : open.get(open.size() - 1); }
    static void clear() { open.clear(); }

    // ---------- קיצורים ----------

    public static void info(MainActivity a, String t, String s) { new Sheet(a, t, s).button(a.getString(R.string.ok), 0, null).show(); }

    public static void confirm(MainActivity a, String t, String s, String yes, boolean danger, Runnable r) {
        new Sheet(a, t, s).button(yes, danger ? 2 : 0, r).button(a.getString(R.string.cancel), 1, null).show();
    }

    public interface Text { void text(String s); }

    public static void input(final MainActivity a, String t, String sub, String val, final Text done) {
        final android.widget.EditText e = field(a, val);
        final Sheet s = new Sheet(a, t, sub);
        s.body.addView(e, U.gap(U.full(), 20, 4, 20, 4));
        s.button(a.getString(R.string.ok), 0, new Runnable() { @Override public void run() { String v = e.getText().toString().trim(); if (v.length() > 0) done.text(v); } });
        s.button(a.getString(R.string.cancel), 1, null).show();
        e.requestFocus();
        e.selectAll();
        e.postDelayed(new Runnable() { @Override public void run() {
            ((android.view.inputmethod.InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE)).showSoftInput(e, 0);
        } }, 220);
    }

    static android.widget.EditText field(MainActivity a, String val) {
        android.widget.EditText e = new android.widget.EditText(a);
        e.setText(val);
        e.setTextSize(16);
        e.setTextColor(U.text);
        e.setHintTextColor(U.text2);
        e.setSingleLine();
        e.setBackground(U.outline(U.surface2, U.line, 12));
        e.setMinHeight(U.dp(48));
        e.setPaddingRelative(U.dp(14), U.dp(8), U.dp(14), U.dp(8));
        return e;
    }
}
