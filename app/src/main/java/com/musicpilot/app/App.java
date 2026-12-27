package com.musicpilot.app;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.media.MediaScannerConnection;
import com.musicpilot.app.core.Ops;
import java.io.File;
import java.io.IOException;
import java.util.Locale;

public final class App extends Application {
    private static App me;
    private Ops ops;
    public Prefs prefs;

    public static App get() { return me; }

    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(hebrew(c)); }

    @Override public void onCreate() {
        super.onCreate();
        me = this;
        prefs = new Prefs(this);
    }

    /** הממשק בעברית ומימין לשמאל גם במכשיר שמוגדר באנגלית. */
    public static Context hebrew(Context c) {
        Configuration k = new Configuration(c.getResources().getConfiguration());
        k.setLocale(new Locale("iw", "IL"));
        return c.createConfigurationContext(k);
    }

    /** נפתח רק אחרי שיש הרשאה, כי פתיחה משלימה פעולות שנקטעו. */
    public synchronized Ops ops() throws IOException {
        if (ops == null) {
            ops = new Ops(new File(getFilesDir(), "state"), new Ops.TrashDir() {
                @Override public File forFile(File f) { return new File(Storage.rootOf(App.this, f), "MusicPilot/סל"); }
            });
            for (File r : Storage.roots(this)) ops.adopt(new File(r, "MusicPilot/סל"), new File(r, "Music"));
            ops.listener = new Ops.Listener() {
                @Override public void changed(File gone, File there) {
                    String[] p = gone == null ? new String[]{there.getPath()} : there == null ? new String[]{gone.getPath()} : new String[]{gone.getPath(), there.getPath()};
                    try { MediaScannerConnection.scanFile(App.this, p, null, null); } catch (RuntimeException e) { /* רענון הספרייה אינו חובה */ }
                }
            };
        }
        return ops;
    }
}
