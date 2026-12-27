package com.musicpilot.app.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.musicpilot.app.R;
import com.musicpilot.app.Storage;

/** הפעלה ראשונה: למה צריך הרשאה, ובקשתה. */
final class WelcomeScreen extends Screen {
    @Override protected void build() {
        LinearLayout c = U.col(a);
        c.setGravity(Gravity.CENTER);
        U.pad(c, 28, 28);
        ImageView i = new ImageView(a);
        i.setImageResource(R.mipmap.ic_launcher);
        c.addView(i, U.lp(U.dp(88), U.dp(88)));
        c.addView(center(U.bold(a, s(R.string.app_name), 28, U.text)), U.gap(U.full(), 0, 16, 0, 0));
        c.addView(center(U.text(a, s(R.string.tagline), 15, U.text2)), U.gap(U.full(), 0, 6, 0, 0));
        c.addView(center(U.text(a, s(R.string.perm_why), 15, U.text)), U.gap(U.full(), 0, 28, 0, 0));
        c.addView(U.button(a, s(R.string.perm_open), 0, new View.OnClickListener() {
            @Override public void onClick(View v) { Storage.ask(a); }
        }), U.gap(U.full(), 0, 22, 0, 0));
        c.addView(center(U.text(a, s(R.string.perm_how), 13, U.text2)), U.gap(U.full(), 0, 12, 0, 0));
        LinearLayout p = U.col(a);
        p.addView(U.scroll(c), rest());
        p.setPadding(0, a.insetTop, 0, a.insetBottom);
        set(p);
    }

    private static TextView center(TextView t) { return U.center(t); }
}
