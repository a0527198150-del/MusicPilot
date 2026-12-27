package com.musicpilot.app.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import com.musicpilot.app.R;
import com.musicpilot.app.core.Text;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** בחירת זמר מהתיקיות הקיימות, או כתיבת שם חדש. */
final class SingerPicker extends Screen {
    private final List<String> all;
    private final List<String> shown = new ArrayList<>();
    private final Sheet.Text done;
    private String typed = "";

    SingerPicker(List<String> names, Sheet.Text done) { all = new ArrayList<>(names); Collections.sort(all); this.done = done; }

    @Override protected void build() {
        LinearLayout p = page(s(R.string.pick_singer));
        final EditText e = Sheet.field(a, typed);
        e.setHint(R.string.singer_hint);
        p.addView(e, U.gap(U.full(), 14, 2, 14, 8));
        final ListView v = Rows.list(a);
        final Rows.Adapter ad = new Rows.Adapter() {
            @Override public int getCount() { return shown.size() + (extra() ? 1 : 0); }
            @Override protected View row(int i, View old) {
                boolean x = i == shown.size();
                final String n = x ? typed.trim() : shown.get(i);
                return U.item(a, U.iso(n), x ? s(R.string.singer_new) : null, null, click(new Runnable() { @Override public void run() { a.pop(); done.text(n); } }));
            }
        };
        filter();
        v.setAdapter(ad);
        p.addView(v, rest());
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable x) { typed = x.toString(); filter(); ad.notifyDataSetChanged(); }
        });
    }

    private boolean extra() {
        if (Text.norm(typed).length() < 2) return false;
        for (String s : all) if (Text.norm(s).equals(Text.norm(typed))) return false;
        return true;
    }

    private void filter() {
        shown.clear();
        String q = Text.norm(typed);
        for (String s : all) if (Text.norm(s).contains(q)) shown.add(s);
    }
}
