package com.musicpilot.app.ui;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

/** רשימות ממוחזרות: גם אלפי שירים נגללים חלק במכשיר חלש. */
final class Rows {
    private Rows() {}

    static ListView list(Context c) {
        ListView v = new ListView(c);
        v.setDivider(new ColorDrawable(U.line));
        v.setDividerHeight(Math.max(1, U.dp(0.7f)));
        v.setSelector(new ColorDrawable(0));
        v.setClipToPadding(false);
        v.setPadding(0, 0, 0, U.dp(12));
        v.setFastScrollEnabled(true);
        v.setVerticalScrollbarPosition(View.SCROLLBAR_POSITION_LEFT);
        return v;
    }

    abstract static class Adapter extends BaseAdapter {
        protected abstract View row(int i, View old);
        @Override public Object getItem(int i) { return i; }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View old, ViewGroup p) { return row(i, old); }
    }

    /** שורת שיר: תיבת סימון, שלוש שורות טקסט ותווית. */
    static final class SongRow extends LinearLayout {
        final CheckBox check;
        final TextView a, b, c, pill;

        SongRow(Context x) {
            super(x);
            setGravity(android.view.Gravity.CENTER_VERTICAL);
            setPaddingRelative(U.dp(8), U.dp(9), U.dp(16), U.dp(9));
            setMinimumHeight(U.dp(64));
            setBackground(U.press(null, 0));
            check = U.check(x);
            addView(check, U.lp(U.dp(44), U.dp(44)));
            LinearLayout t = U.col(x);
            a = U.one(U.bold(x, "", 14.5f, U.text));
            t.addView(a, U.full());
            b = U.one(U.text(x, "", 13.5f, U.text));
            t.addView(b, U.gap(U.full(), 0, 4, 0, 0));
            LinearLayout r = U.row(x);
            c = U.one(U.text(x, "", 12, U.text2));
            r.addView(c, U.grow());
            pill = U.pill(x, "", U.warnBg, U.warn);
            r.addView(pill, U.gap(U.lp(-2, -2), 6, 0, 0, 0));
            t.addView(r, U.gap(U.full(), 0, 4, 0, 0));
            addView(t, U.gap(U.grow(), 4, 0, 0, 0));
        }

        void pill(String s, int bg, int fg) {
            pill.setVisibility(s == null ? GONE : VISIBLE);
            if (s == null) return;
            pill.setText(s);
            pill.setTextColor(fg);
            pill.setBackground(U.box(bg, 9));
        }

        void check(boolean on, boolean visible, final OnClickListener l) {
            check.setVisibility(visible ? VISIBLE : INVISIBLE);
            check.setChecked(on);
            check.setContentDescription(a.getText());
            check.setOnClickListener(l);
        }
    }
}
