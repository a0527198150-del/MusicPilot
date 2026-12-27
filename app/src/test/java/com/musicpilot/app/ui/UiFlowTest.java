package com.musicpilot.app.ui;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.CompoundButton;
import android.widget.TextView;
import com.musicpilot.app.App;
import com.musicpilot.app.Decoder;
import com.musicpilot.app.Prefs;
import com.musicpilot.app.core.Duplicates;
import com.musicpilot.app.core.Song;
import com.musicpilot.app.core.TagIO;
import com.musicpilot.app.core.Tags;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowEnvironment;

/** מפעיל את האפליקציה האמיתית על מסגרת אנדרואיד, מול קבצים אמיתיים בתיקייה זמנית, ולוחץ על הכפתורים. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "iw-ldrtl-w320dp-h533dp-hdpi", shadows = UiFlowTest.Granted.class)
public class UiFlowTest {
    /** הרשאת הגישה לכל הקבצים ניתנה. */
    @org.robolectric.annotation.Implements(android.os.Environment.class)
    public static class Granted extends ShadowEnvironment {
        @org.robolectric.annotation.Implementation public static boolean isExternalStorageManager() { return true; }
    }

    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    File sd, mess, singers, other;
    ActivityController<MainActivity> c;
    MainActivity a;
    static final String SHOTS = System.getProperty("shots");

    @Before public void up() throws Exception {
        sd = tmp.newFolder("sd");
        mess = dir("Music/סינגלים"); singers = dir("Music/זמרים"); other = dir("Music/שונות");
        for (String s : new String[]{"אברהם פריד", "מרדכי בן דוד", "יעקב שוואקי", "ישי ריבו", "איציק דדיה", "ליפא שמלצר"}) dir("Music/זמרים/" + s);
        ShadowEnvironment.setExternalStorageDirectory(sd.toPath());
        Work.inline = true;
        Prefs p = App.get().prefs;
        p.dir(Prefs.SOURCE, mess); p.dir(Prefs.SINGERS, singers); p.dir(Prefs.OTHER, other);
    }

    @After public void down() { Sheet.clear(); Work.inline = false; if (c != null) c.pause().stop().destroy(); }

    File dir(String n) { File f = new File(sd, n); f.mkdirs(); return f; }

    File song(File d, String name, String artist, String title) throws Exception { return song(d, name, artist, title, "cbr.mp3"); }

    File song(File d, String name, String artist, String title, String fixture) throws Exception {
        File raw = new File(tmp.getRoot(), "raw"), f = new File(d, name);
        try (InputStream i = UiFlowTest.class.getResourceAsStream("/audio/" + fixture); FileOutputStream o = new FileOutputStream(raw)) {
            byte[] b = new byte[8192];
            for (int k; (k = i.read(b)) > 0; ) o.write(b, 0, k);
        }
        Tags t = new Tags();
        t.artist = artist == null ? "" : artist; t.title = title == null ? "" : title; t.album = ""; t.track = "";
        TagIO.write(raw, f, t);
        return f;
    }

    void launch() {
        c = Robolectric.buildActivity(MainActivity.class).setup();
        a = c.get();
        idle();
    }

    void idle() { for (int i = 0; i < 4; i++) shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400)); }

    View root() { Sheet s = Sheet.top(); return s != null ? (View) s.body.getParent().getParent() : a.top().root; }

    static void walk(View v, List<View> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) walk(((ViewGroup) v).getChildAt(i), out);
    }

    static String plain(CharSequence s) { return s == null ? "" : s.toString().replaceAll("[\u2066-\u2069\u200E\u200F]", ""); }

    View find(String text) {
        List<View> l = new ArrayList<>();
        walk(root(), l);
        View part = null;
        for (View v : l) {
            String t = v instanceof TextView ? plain(((TextView) v).getText()) : plain(v.getContentDescription());
            if (t.equals(text)) return v;
            if (part == null && t.contains(text)) part = v;
        }
        return part;
    }

    /** מחפש, וגולל רשימה אם צריך. */
    View seek(String text) {
        View v = find(text);
        if (v != null || Sheet.top() != null) return v;
        List<View> l = new ArrayList<>();
        walk(root(), l);
        for (View x : l) if (x instanceof android.widget.ListView) for (int i = 0; i < ((android.widget.ListView) x).getCount(); i++) {
            ((android.widget.ListView) x).setSelection(i);
            idle();
            if ((v = find(text)) != null) return v;
        }
        return null;
    }

    void tap(String text) {
        View v = seek(text);
        assertNotNull("לא נמצא: " + text + "\n" + texts(), v);
        View k = v;
        while (k != null && !k.isClickable()) k = k.getParent() instanceof View ? (View) k.getParent() : null;
        assertNotNull(text, k);
        assertTrue(text + " כבוי", k.isEnabled());
        k.performClick();
        idle();
    }

    String texts() {
        List<View> l = new ArrayList<>();
        walk(root(), l);
        StringBuilder b = new StringBuilder();
        for (View v : l) if (v instanceof TextView && ((TextView) v).length() > 0) b.append(plain(((TextView) v).getText())).append('\n');
        return b.toString();
    }

    void see(String s) { assertTrue("חסר: " + s + "\n" + texts(), texts().contains(s) || seek(s) != null); }

    void shot(String name) throws Exception {
        if (SHOTS == null) return;
        idle();
        View v = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(SHOTS, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    static int count(File d) { return d.listFiles(new java.io.FileFilter() { public boolean accept(File f) { return f.isFile() && !f.getName().startsWith("."); } }).length; }

    @Test public void home() throws Exception {
        for (int i = 0; i < 37; i++) song(mess, "שיר " + i + ".mp3", null, null);
        launch();
        see("37 שירים בתיקייה המבולגנת");
        shot("home");
        tap("הגדרות");
        see("תיקיית הזמרים");
        shot("settings");
        a.onBackPressed();
        idle();
        App.get().prefs.set("theme", 2);
        a.restyle();
        shot("home-dark");
    }

    void messy() throws Exception {
        song(mess, "אברהם פריד - אבא.mp3", null, null);
        song(mess, "track 7.mp3", "Yaakov Shwekey", "Cry No More");
        song(mess, "ישי ריבו ומרדכי בן דוד - יחד.mp3", null, null);
        song(mess, "קובי ברומר - בקרוב אצלך.mp3", null, null);
        song(mess, "פריד - ניגון.mp3", null, null);
        song(mess, "AUD-20210403-WA0012.mp3", null, null);
        song(mess, "מבד - ירושלים.mp3", null, null);
        song(mess, "02_איציק_דדיה_-_שובי_(Official_Video).mp3", null, null);
    }

    @Test public void sortFlow() throws Exception {
        messy();
        launch();
        tap("סידור לזמרים");
        shot("sort-setup");
        tap("סריקה");
        see("לתיקיית אברהם פריד");
        see("הכול 8");
        shot("sort-list");
        tap("פריד - ניגון");
        shot("sort-sheet");
        tap("לתיקיית אברהם פריד");
        // תיקון ידני שנלמד
        tap("מבד - ירושלים");
        tap("זמר אחר…");
        shot("singer-picker");
        tap("מרדכי בן דוד");
        see("תמיד מבד = מרדכי בן דוד?");
        tap("על כולם");
        assertEquals("מרדכי בן דוד", App.get().prefs.aliases().get("מבד"));
        tap("העברת");
        see("לאיזה זמר להעביר?");
        see("ישי ריבו");
        shot("sort-choose");
        tap("לתיקיית מרדכי בן דוד");
        see("במקום החדש");
        shot("result");
        assertEquals(2, count(new File(singers, "אברהם פריד")));
        assertEquals(2, count(new File(singers, "מרדכי בן דוד")));
        assertEquals(1, count(new File(singers, "יעקב שוואקי")));
        assertEquals(1, count(new File(singers, "איציק דדיה")));
        assertEquals(1, count(other));
        assertEquals(1, count(mess));
        tap("החזרה");
        see("הוחזר: 7 שירים");
        assertEquals(8, count(mess));
        assertEquals(0, count(other));
    }

    @Test public void clashNeverOverwrites() throws Exception {
        File in = song(mess, "אברהם פריד - אבא.mp3", null, "חדש"), there = song(new File(singers, "אברהם פריד"), "אברהם פריד - אבא.mp3", null, "קיים");
        launch();
        tap("סידור לזמרים");
        tap("סריקה");
        tap("העברת");
        see("כבר יש קובץ בשם הזה");
        shot("clash");
        tap("להחליף את הקיים");
        see("במקום החדש");
        assertEquals("חדש", TagIO.read(there).tags.title);
        a.home();
        idle();
        tap("סל");
        see("אברהם פריד - אבא.mp3");
        shot("trash");
        tap("שחזור");
        assertEquals("קיים", TagIO.read(new File(there.getParentFile(), "אברהם פריד - אבא (2).mp3")).tags.title);
        assertFalse(in.exists());
    }

    @Test public void replaceForTwoSongsKeepsBothOfThem() throws Exception {
        song(dir("Music/סינגלים/1"), "אברהם פריד - אבא.mp3", null, "ראשון");
        song(dir("Music/סינגלים/2"), "אברהם פריד - אבא.mp3", null, "שני");
        File there = song(new File(singers, "אברהם פריד"), "אברהם פריד - אבא.mp3", null, "קיים");
        launch();
        tap("סידור לזמרים"); tap("סריקה"); tap("העברת");
        tap("להחליף את הקיים");
        assertFalse(texts().contains("להחליף את הקיים"));
        tap("לשמור את שניהם");
        see("2 שירים במקום החדש");
        assertEquals("ראשון", TagIO.read(there).tags.title);
        assertEquals("שני", TagIO.read(new File(there.getParentFile(), "אברהם פריד - אבא (2).mp3")).tags.title);
        assertEquals(1, App.get().ops().trashed().size());
    }

    @Test public void lastCopyIsNotTrashedWhenTheKeptOneIsGone() throws Exception {
        song(mess, "א.mp3", null, null); song(mess, "ב.mp3", null, null);
        App.get().prefs.set("dup_short", false); App.get().prefs.set("dup_sound", false);
        launch();
        tap("כפילויות"); tap("סריקה");
        see("קובץ זהה · 2 עותקים");
        Duplicates.Group g = ((DupScreen) a.top()).groups.get(0);
        assertTrue(g.songs.get(g.keep).file.delete());
        tap("לסל: שיר אחד");
        see("לא בוצע");
        assertEquals(1, count(mess));
    }

    @Test public void activityRecreatedInTheMiddleOfWork() throws Exception {
        launch();
        Work.inline = false;
        final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        Work.start(new Work.Job() {
            @Override protected void run() throws Exception { l.await(); }
            @Override protected void done(boolean x, Throwable e) { fail("המסך הקודם כבר נסגר"); }
        });
        c.pause().stop().destroy();
        launch();
        l.countDown();
        for (int i = 0; i < 50 && Work.busy(); i++) { Thread.sleep(20); idle(); }
        assertFalse(Work.busy());
        see("סידור לזמרים");
    }

    @Test public void tagFlow() throws Exception {
        messy();
        song(mess, "broken.mp3", new String("ישי ריבו".getBytes("windows-1255"), "ISO-8859-1"), new String("לב".getBytes("windows-1255"), "ISO-8859-1"));
        launch();
        tap("שמות ותגיות");
        shot("tags-setup");
        tap("סריקה");
        shot("tags-list");
        tap("broken");
        see("עריכת שיר");
        shot("tags-edit");
        tap("שמירה לרשימת התיקונים");
        tap("תיקון 8 שירים");
        see("אחרי תיקון");
        Song s = TagIO.read(new File(mess, "ישי ריבו - לב.mp3"));
        assertEquals("ישי ריבו", s.tags.artist);
        assertEquals("אבא", TagIO.read(new File(mess, "אברהם פריד - אבא.mp3")).tags.title);
        assertEquals("יעקב שוואקי", TagIO.read(new File(mess, "יעקב שוואקי - Cry No More.mp3")).tags.artist);
        tap("החזרה");
        assertTrue(new File(mess, "broken.mp3").exists());
        assertNull(TagIO.read(new File(mess, "אברהם פריד - אבא.mp3")).tags.title);
    }

    @Test public void newSingersFlow() throws Exception {
        for (String n : new String[]{"קובי ברומר - א", "קובי ברומר - ב", "קובי ברומר ויניב בן משיח - ג", "קובי בורמר - ד", "יניב בן משיח - ה", "יניב בן משיח - ו", "דני כהן - ז"}) song(other, n + ".mp3", null, null);
        launch();
        tap("זמרים חדשים");
        tap("סריקה");
        see("קובי ברומר");
        App.get().prefs.set("threshold", 1);
        a.top().build();
        idle();
        shot("new-list");
        tap("קובי בורמר");
        shot("new-sheet");
        tap("איחוד עם קובי ברומר");
        List<View> l = new ArrayList<>();
        walk(root(), l);
        int k = 0;
        for (View v : l) if (v instanceof CompoundButton && k++ < 2) v.performClick();
        idle();
        tap("פתיחת 2 תיקיות והעברה");
        see("לאיזה זמר להעביר?");
        tap("לכולם לפי הזמר הראשון");
        see("6 שירים במקום החדש");
        assertEquals(4, count(new File(singers, "קובי ברומר")));
        assertEquals(2, count(new File(singers, "יניב בן משיח")));
        tap("החזרה");
        assertEquals(7, count(other));
        assertFalse(new File(singers, "קובי ברומר").exists());
    }

    @Test public void markFlow() throws Exception {
        for (int i = 1; i <= 6; i++) song(mess, "שיר " + i + ".mp3", "זמר", "שיר מספר " + i);
        launch();
        tap("סימון ומחיקה");
        shot("mark-setup");
        tap("התחלה");
        see("החלקה ימינה עוברת לשיר הבא");
        shot("mark-hint");
        tap("אישור");
        see("1 מתוך 6");
        shot("mark-player");
        tap("להשאיר");                                   // 1 נשאר
        MarkScreen m = (MarkScreen) a.top();
        m.step(true, (char) 0);                           // 2 הוחלק
        m.step(true, (char) 0);                           // 3 הוחלק
        m.step(false, (char) 0);                          // חזרה ל-3
        idle();
        see("3 מתוך 6");
        tap("להשאיר");                                   // 3 נשאר
        tap("למחוק");                                    // 4 למחיקה
        see("5 מתוך 6");
        see("למחיקה 2 · נשארים 2");
        // יציאה וחזרה: הסימונים נשמרו
        a.onBackPressed(); idle();
        a.onBackPressed(); idle();
        tap("סימון ומחיקה");
        see("יש מעבר שלא הסתיים");
        tap("המשך מהמקום שבו נעצר");
        see("5 מתוך 6");
        tap("סיום ומחיקה");
        see("2 שירים שעוד לא הגיע תורם לא יימחקו.");
        shot("mark-review");
        tap("מחיקת מסומנים: 2 שירים");
        see("2 שירים בסל");
        assertEquals(4, count(mess));
        for (int i : new int[]{1, 3, 5, 6}) assertTrue("" + i, new File(mess, "שיר " + i + ".mp3").exists());
        tap("החזרה");
        assertEquals(6, count(mess));
        tap("סיום");
        tap("המשך מהמקום שבו נעצר");
        tap("סיום ומחיקה");
        see("אין שירים למחיקה");
    }

    /** בלי השמעה אוטומטית, וגם אחרי יציאה מהאפליקציה, אין נגן טעון, והכפתור צריך להתחיל אותו. */
    @Test public void playButtonStartsWhenNothingIsLoaded() throws Exception {
        org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider(d -> new org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(90000, 0));
        File one = song(mess, "1.mp3", null, null);
        song(mess, "2.mp3", null, null);
        App.get().prefs.set("mark_auto", false);
        launch();
        tap("סימון ומחיקה"); tap("התחלה"); tap("אישור");
        assertFalse(Preview.playing());
        tap("השמעה");
        assertTrue(Preview.playing(one));
        tap("עצירה");
        assertFalse(Preview.playing());
        tap("השמעה");
        Preview.stop(); // כמו ביציאה מהאפליקציה
        idle();
        tap("השמעה");
        assertTrue(Preview.playing(one));
        Preview.stop();
    }

    @Test public void duplicatesFlow() throws Exception {
        song(mess, "אברהם פריד - אבא.mp3", null, null);
        song(mess, "aba (1).mp3", "אברהם פריד", "אבא");
        song(new File(singers, "אברהם פריד"), "אבא.mp3", "אברהם פריד", "אבא");
        song(mess, "אבא איכותי.flac", "אברהם פריד", "אבא", "a.flac");
        song(mess, "אברהם פריד - אבא (הופעה).m4a", null, null, "plain.m4a");
        App.get().prefs.set("dup_short", false);
        DupScreen.Analyzer old = DupScreen.analyzer;
        DupScreen.analyzer = new DupScreen.Analyzer() {
            @Override public void analyze(Song s, Decoder.Stop stop) { // אותה הקלטה לכולם חוץ מההופעה
                java.util.Random r = new java.util.Random(s.name().contains("הופעה") ? 2 : 1);
                s.printA = new int[700];
                for (int i = 0; i < 700; i++) s.printA[i] = r.nextInt();
            }
        };
        try {
            launch();
            tap("כפילויות");
            shot("dup-setup");
            tap("סריקה");
            see("אותה הקלטה · 4 עותקים");
            see("אולי אותו שיר");
            shot("dup-list");
            List<Duplicates.Group> g = ((DupScreen) a.top()).groups;
            assertEquals("אבא איכותי.flac", g.get(0).songs.get(g.get(0).keep).name());
            tap("לסל: 3 שירים");
            see("3 שירים בסל");
            assertEquals(2, count(mess));
            tap("סיום");
            see("אולי אותו שיר");
        } finally { DupScreen.analyzer = old; }
    }

    @Test public void folderPickerAndHistory() throws Exception {
        messy();
        launch();
        tap("הגדרות");
        tap("התיקייה המבולגנת");
        shot("folders");
        assertTrue(texts().contains("Music / סינגלים"));
        tap("תיקייה אחת למעלה");
        tap("שונות");
        tap("בחירה: שונות");
        assertEquals(other, App.get().prefs.dir(Prefs.SOURCE));
        a.home();
        idle();
        tap("היסטוריה וביטול");
        see("עוד לא בוצעו פעולות");
    }

    @Test public void welcomeWithoutPermission() throws Exception {
        launch();
        a.replace(new WelcomeScreen());
        shot("welcome");
        see("לפתיחת ההרשאה");
    }

    @Test @Config(qualifiers = "iw-ldrtl-w411dp-h850dp-xhdpi") public void bigPhone() throws Exception { messy(); launch(); shot("big-home"); tap("סידור לזמרים"); tap("סריקה"); shot("big-sort"); }

    @Test public void longListIsRecycled() throws Exception {
        RuntimeEnvironment.getApplication();
        for (int i = 0; i < 400; i++) assertTrue(new File(mess, "זמר מספר " + i + " - שיר.mp3").createNewFile());
        launch();
        tap("סידור לזמרים");
        tap("סריקה");
        List<View> l = new ArrayList<>();
        walk(root(), l);
        int rows = 0;
        for (View v : l) { if (v instanceof Rows.SongRow) rows++; if (v instanceof AdapterView) assertEquals(400, ((AdapterView<?>) v).getAdapter().getCount()); }
        assertTrue("" + rows, rows > 3 && rows < 15);
    }
}
