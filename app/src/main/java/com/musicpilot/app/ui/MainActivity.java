package com.musicpilot.app.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import com.musicpilot.app.App;
import com.musicpilot.app.Storage;
import java.util.ArrayList;
import java.util.List;

public final class MainActivity extends Activity {
    private final List<Screen> stack = new ArrayList<>();
    private FrameLayout host;
    public int insetTop, insetBottom;
    private boolean allowed, stale;

    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(App.hebrew(c)); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        host = new FrameLayout(this);
        host.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        host.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                int t = i.getSystemWindowInsetTop(), m = i.getSystemWindowInsetBottom();
                host.setPadding(i.getSystemWindowInsetLeft(), 0, i.getSystemWindowInsetRight(), 0);
                if (t != insetTop || m != insetBottom) { insetTop = t; insetBottom = m; insets(); }
                return i;
            }
        });
        setContentView(host);
        look();
        Work.attach(this);
        allowed = Storage.allowed(this);
        push(allowed ? new HomeScreen() : new WelcomeScreen());
        if (allowed) HomeScreen.maintenance();
    }

    private void insets() {
        for (Screen s : stack) if (s.root.getChildCount() > 0) s.root.getChildAt(0).setPadding(0, insetTop, 0, insetBottom);
        Sheet.insets(insetBottom);
    }

    private void look() {
        U.theme(this);
        host.setBackgroundColor(U.bg);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (Build.VERSION.SDK_INT >= 23) {
            w.setStatusBarColor(0);
            if (!U.dark) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else w.setStatusBarColor(0xFF0F2B40);
        if (Build.VERSION.SDK_INT >= 26) {
            w.setNavigationBarColor(U.surface);
            if (!U.dark) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(f);
    }

    /** ערכת הנושא או גודל המסך השתנו: כל המסכים נבנים מחדש, בלי לאבד את מצבם. */
    public void restyle() {
        look();
        for (Screen s : stack) { s.root.setBackgroundColor(U.bg); s.build(); }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        // בזמן עבודה המסכים מוסתרים, והבנייה מחדש מחכה לסיומה
        if (Work.busy()) stale = true; else restyle();
    }

    void workEnded() { if (stale) { stale = false; restyle(); } }

    // ---------- ניווט ----------

    public Screen top() { return stack.isEmpty() ? null : stack.get(stack.size() - 1); }

    public void push(Screen s) {
        Screen old = top();
        if (old != null) old.paused();
        hideKeyboard();
        s.attach(this);
        stack.add(s);
        host.addView(s.root, new FrameLayout.LayoutParams(-1, -1));
        if (old != null) {
            final View o = old.root;
            // RTL: מסך חדש נכנס משמאל
            s.root.setTranslationX(-U.dp(40));
            s.root.setAlpha(0);
            s.root.animate().translationX(0).alpha(1).setDuration(170).withEndAction(new Runnable() {
                @Override public void run() { if (top() != null && top().root != o) o.setVisibility(View.GONE); }
            });
        }
    }

    public void pop() {
        if (stack.size() < 2) { finish(); return; }
        final Screen s = stack.remove(stack.size() - 1);
        hideKeyboard();
        s.closed();
        top().root.setVisibility(View.VISIBLE);
        top().resumed();
        s.root.setClickable(false);
        s.root.animate().translationX(-U.dp(40)).alpha(0).setDuration(130).withEndAction(new Runnable() {
            @Override public void run() { host.removeView(s.root); }
        });
    }

    public void home() { while (stack.size() > 1) pop(); }

    public void replace(Screen s) {
        for (Screen x : stack) { x.closed(); host.removeView(x.root); }
        stack.clear();
        push(s);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (Sheet.closeTop()) return;
        if (Work.busy()) { Work.cancel(); return; }
        if (top() != null && top().back()) return;
        pop();
    }

    @Override protected void onResume() {
        super.onResume();
        boolean now = Storage.allowed(this);
        if (now != allowed) {
            allowed = now;
            replace(now ? new HomeScreen() : new WelcomeScreen());
            if (now) HomeScreen.maintenance();
        }
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { onResume(); }

    @Override protected void onPause() {
        super.onPause();
        if (top() != null) top().paused();
    }

    @Override protected void onDestroy() {
        for (Screen s : stack) s.closed();
        Preview.stop();
        Sheet.clear();
        Work.detach(this);
        super.onDestroy();
    }

    public void hideKeyboard() {
        View f = getCurrentFocus();
        if (f == null) return;
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        f.clearFocus();
    }

    public FrameLayout host() { return host; }
}
