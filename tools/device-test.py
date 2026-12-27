#!/usr/bin/env python3
"""מריץ את ה-APK המוכן על אמולטור ולוחץ על המסך כמו משתמש.
דורש אמולטור מסוג default (כדי שאפשר יהיה לכתוב הגדרות התחלה) ו-ffmpeg.
שימוש: device-test.py <apk> [גרסה קודמת, לבדיקת התקנה מעליה]"""
import math, os, random, re, struct, subprocess, sys, tempfile, time, wave
import xml.etree.ElementTree as ET

APK, PKG = sys.argv[1], "com.musicpilot.app"
SD = "/sdcard/Music"
MARKS = re.compile("[\u2066-\u2069\u200e\u200f]")
bad = []


def adb(*a, check=True):
    r = subprocess.run(["adb", *a], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=120)
    out = r.stdout.decode("utf-8", "replace")
    if check and r.returncode: raise RuntimeError("adb %s: %s" % (a, out))
    return out


def sh(c, check=True): return adb("shell", c, check=check)


def nodes():
    for _ in range(6):
        sh("uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1", check=False)
        x = adb("exec-out", "cat", "/data/local/tmp/ui.xml", check=False)
        sh("rm -f /data/local/tmp/ui.xml", check=False)
        try: root = ET.fromstring(x[x.index("<?xml"):])
        except (ValueError, ET.ParseError): time.sleep(1); continue
        l = []
        for n in root.iter("node"):
            t = MARKS.sub("", n.get("text") or n.get("content-desc") or "")
            b = list(map(int, re.findall(r"-?\d+", n.get("bounds"))))
            if t and b[2] > b[0] and b[3] > b[1]: l.append((t, b))
        return l
    return []


def find(l, t):
    for x in l:
        if x[0] == t: return x
    for x in l:
        if t in x[0]: return x


def see(t, wait=30, scroll=False):
    end = time.time() + wait
    while True:
        l = nodes()
        x = find(l, t)
        if x: return x
        if time.time() > end: raise AssertionError("לא נמצא על המסך: %s\nעל המסך: %s" % (t, " | ".join(a[0] for a in l)))
        if scroll: sh("input swipe 240 560 240 300 300")
        time.sleep(.7)


def tap(t, wait=30, scroll=False):
    b = see(t, wait, scroll)[1]
    sh("input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    time.sleep(1)


def names(d): return sorted(x for x in sh("ls '%s' | cat" % d, check=False).splitlines() if x and "No such" not in x)


def same(a, b, what):
    if a != b: raise AssertionError("%s: %r במקום %r" % (what, a, b))


def center(b): return "input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)


def version(): return re.search(r"versionName=(\S+)", sh("dumpsys package " + PKG)).group(1)


def step(name, f):
    t = time.time()
    try: f(); print("✓ %s (%.0f שניות)" % (name, time.time() - t), flush=True)
    except Exception as e: bad.append(name); print("✗ %s\n  %s" % (name, e), flush=True)


def launch():
    sh("am force-stop " + PKG)
    sh("am start -W -n %s/.ui.MainActivity" % PKG)
    time.sleep(2)


def tune(path, seed, secs):
    r, rate = random.Random(seed), 22050
    out, phase = [], 0
    for _ in range(int(secs * 4)):
        f = [220 * 2 ** (r.choice([0, 2, 3, 5, 7, 8, 10, 12, 15, 19]) / 12) for _ in range(3)]
        n = rate // 4
        for i in range(n):
            e = math.exp(-3 * i / n)
            v = sum(math.sin(2 * math.pi * q * i / rate) + .4 * math.sin(4 * math.pi * q * i / rate) for q in f)
            out.append(int(3800 * e * v) + (r.randint(-900, 900) if i < 600 else 0))
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes(struct.pack("<%dh" % len(out), *[max(-32767, min(32767, x)) for x in out]))


def ff(src, dst, *a, **tags):
    m = [z for k, v in tags.items() for z in ("-metadata", "%s=%s" % (k, v))]
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", src, *a, *m, dst], check=True)


api = int(sh("getprop ro.build.version.sdk"))
print("אנדרואיד %s, API %d" % (sh("getprop ro.build.version.release").strip(), api))
adb("root"); time.sleep(3); adb("wait-for-device")
if api < 23: sys.exit("הבדיקה מתאימה לאנדרואיד 6 ומעלה")

tmp = tempfile.mkdtemp()
for i in (1, 2): tune("%s/%d.wav" % (tmp, i), i, 96)
M, S, O, D = SD + "/mess", SD + "/singers", SD + "/other", SD + "/dup"
sh("rm -rf %s /sdcard/MusicPilot; mkdir -p %s %s %s '%s/אברהם פריד' '%s/ישי ריבו'" % (SD, M, O, D, S, S))
ff(tmp + "/1.wav", tmp + "/a.mp3", "-t", "20", "-b:a", "128k", artist="Avraham Fried", title="Aba")
ff(tmp + "/1.wav", tmp + "/b.m4a", "-t", "20", "-b:a", "96k", artist="ישי ריבו", title="לב")
ff(tmp + "/2.wav", tmp + "/c.mp3", "-t", "20", "-b:a", "128k")
for a, b in (("a.mp3", "track 1.mp3"), ("b.m4a", "track 2.m4a"), ("c.mp3", "דני כהן - שיר.mp3")): adb("push", tmp + "/" + a, M + "/" + b)
ff(tmp + "/1.wav", tmp + "/hi.flac")
ff(tmp + "/1.wav", tmp + "/mid.m4a", "-b:a", "96k")
ff(tmp + "/1.wav", tmp + "/low.mp3", "-b:a", "64k")
ff(tmp + "/2.wav", tmp + "/else.mp3", "-b:a", "128k")
for a, b in (("hi.flac", "one.flac"), ("mid.m4a", "two.m4a"), ("low.mp3", "three.mp3"), ("else.mp3", "four.mp3")): adb("push", tmp + "/" + a, D + "/" + b)

sh("logcat -c", check=False)
adb("uninstall", PKG, check=False)
print("התקנה נקייה:", adb("install", APK).strip().splitlines()[-1], version())


def welcome():
    launch(); tap("לפתיחת ההרשאה"); time.sleep(2)
    top = " | ".join(a[0] for a in nodes())
    assert "MusicPilot" in top, top
    if api < 30: tap("Allow")  # שני החלונות של אנדרואיד 6 הם חלון אחד לקבוצת האחסון
    else:
        tap("Allow access to manage all files"); sh("input keyevent 4")
    see("נשאר לבחור 3 תיקיות")


def folders():
    """הפעלה ראשונה אמיתית: בחירת שלוש התיקיות במסך, בלי הגדרות מוכנות."""
    tap("נשאר לבחור 3 תיקיות")
    for row, d in (("התיקייה המבולגנת", "mess"), ("תיקיית הזמרים", "singers"), ("לזמרים שאין להם תיקייה", "other")):
        tap(row)
        for _ in range(8):
            see("בחירה: "); l = [t for t, _ in nodes()]
            if d in l: break
            if "Music" in l: tap("Music")
            elif "תיקייה אחת למעלה" in l: tap("תיקייה אחת למעלה")
            else: sh("input swipe 240 600 240 330 400"); time.sleep(1)
        tap(d); tap("בחירה: " + d); see("הסריקה מציגה")
    tap("סריקה"); see("לתיקיית אברהם פריד")
    launch(); see("3 שירים בתיקייה המבולגנת")


def grant():
    # תיקיות התחלה
    sh("am force-stop " + PKG)
    root = "/storage/emulated/0/Music"
    if api < 23: root = sh("echo $EXTERNAL_STORAGE").strip() + "/Music"
    kv = {"source": root + "/mess", "singers": root + "/singers", "other": root + "/other", "mark_dir": root + "/dup", "dup_dirs": root + "/dup"}
    x = '<?xml version="1.0" encoding="utf-8"?>\n<map>' + "".join('<string name="%s">%s</string>' % i for i in kv.items()) + '<boolean name="dup_all" value="false" /></map>'
    f = tmp + "/settings.xml"
    open(f, "w", encoding="utf-8").write(x)
    dir_ = "/data/data/%s" % PKG
    own = sh("ls -ld " + dir_).split()
    own = [w for w in own if re.match(r"u\d+_a\d+$", w)][0]
    sh("mkdir -p %s/shared_prefs" % dir_); adb("push", f, dir_ + "/shared_prefs/settings.xml")
    sh("chown -R %s:%s %s/shared_prefs; chmod 771 %s/shared_prefs; chmod 660 %s/shared_prefs/settings.xml; restorecon -R %s" % (own, own, dir_, dir_, dir_, dir_))
    launch(); see("3 שירים בתיקייה המבולגנת")


def sort():
    launch(); tap("סידור לזמרים"); tap("סריקה")
    see("לתיקיית אברהם פריד"); see("לתיקיית ישי ריבו")
    tap("העברת"); see("3 שירים במקום החדש")
    same(names(S + "/אברהם פריד"), ["track 1.mp3"], "פריד"); same(names(S + "/ישי ריבו"), ["track 2.m4a"], "ריבו")
    same(len(names(O)), 1, "כללית"); same(names(M), [], "מבולגנת")
    tap("החזרה"); see("הוחזר: 3 שירים"); same(len(names(M)), 3, "אחרי החזרה")


def tags():
    launch(); tap("שמות ותגיות"); tap("סריקה"); tap("תיקון 3 שירים"); see("אחרי תיקון")
    n = names(M)
    assert "ישי ריבו - לב.m4a" in n, n
    adb("pull", M + "/ישי ריבו - לב.m4a", tmp + "/t.m4a")
    subprocess.run(["ffmpeg", "-v", "error", "-xerror", "-i", tmp + "/t.m4a", "-f", "null", "-"], check=True)
    tap("החזרה"); see("הוחזר"); assert "track 2.m4a" in names(M), names(M)


def fresh():
    for n in ("א", "ב", "ג"): adb("push", tmp + "/c.mp3", O + "/קובי ברומר - %s.mp3" % n)
    launch(); tap("זמרים חדשים"); tap("סריקה"); see("3 שירים")
    l = nodes()
    if find(l, "לא נבחרו זמרים"):  # תיבת הסימון נושאת את אותו שם כמו השורה, והיא הקטנה ביניהם
        sh(center(min((b for t, b in l if t == "קובי ברומר"), key=lambda b: (b[2] - b[0]) * (b[3] - b[1])))); time.sleep(1)
    tap("פתיחת תיקייה והעברה"); see("3 שירים במקום החדש")
    same(len(names(S + "/קובי ברומר")), 3, "תיקייה חדשה"); same(names(O), [], "כללית")
    tap("החזרה"); see("הוחזר: 3 שירים"); same(len(names(O)), 3, "אחרי החזרה")
    assert "קובי ברומר" not in names(S), "התיקייה החדשה נשארה"
    sh("rm -f %s/*" % O)


def over():
    """מתקין את הגרסה הקודמת, עובד בה, ומתקין מעליה: ההגדרות, ההיסטוריה וההרשאה נשמרות."""
    old = sys.argv[2]
    adb("uninstall", PKG); adb("install", old); a = version()
    launch(); welcome(); folders()
    launch(); tap("סידור לזמרים"); tap("סריקה"); tap("העברת"); see("3 שירים במקום החדש")
    r = adb("install", "-r", APK); assert "Success" in r, r
    print("  %s ומעליה %s" % (a, version())); assert a != version()
    launch(); see("סידור לזמרים")
    assert not find(nodes(), "נשאר לבחור"), "ההגדרות אבדו"
    tap("היסטוריה וביטול"); tap("החזרה"); tap("להחזיר"); see("הוחזר")
    same(len(names(M)), 3, "החזרה של פעולה מהגרסה הקודמת")


def dup():
    launch(); tap("כפילויות"); tap("סריקה", scroll=True)
    see("אותה הקלטה · 3 עותקים", 240)
    assert not find(nodes(), "4 עותקים")
    tap("לסל: 2 שירים"); see("2 שירים בסל")
    same(names(D), ["four.mp3", "one.flac"], "נשארו")
    tap("החזרה"); see("הוחזר: 2 שירים"); same(len(names(D)), 4, "אחרי החזרה")


def playing():
    """האם המערכת מדווחת שהאפליקציה משמיעה עכשיו (מאנדרואיד 8)."""
    if api < 26: return True
    return any("AudioPlaybackConfiguration" in l and "state:started" in l for l in sh("dumpsys audio", check=False).splitlines())


def auto(on):
    """השמעה אוטומטית. בזמן נגינה השעון זז ו-uiautomator לא מצליח לקרוא את המסך, ולכן רוב הבדיקה רצה בלעדיה."""
    sh("am force-stop " + PKG)
    f, l = "/data/data/%s/shared_prefs/settings.xml" % PKG, tmp + "/s.xml"
    own = sh("ls -l " + f).split()
    own = [w for w in own if re.match(r"u\d+_a\d+$", w)][0]
    adb("pull", f, l)
    x = re.sub(r'\s*<boolean name="mark_auto"[^>]*/>', "", open(l, encoding="utf-8").read())
    open(l, "w", encoding="utf-8").write(x.replace("</map>", '<boolean name="mark_auto" value="%s" /></map>' % str(on).lower()))
    adb("push", l, f); sh("chown %s:%s %s; chmod 660 %s; restorecon %s" % (own, own, f, f, f))


def at():
    t = see(" / 1:3")[0].split(" / ")[0].split(":")
    return int(t[0]) * 60 + int(t[1])


def mark():
    auto(False); launch(); tap("סימון ומחיקה"); tap("התחלה", scroll=True); tap("אישור"); see("1 מתוך 4")
    b = see("השמעה")[1]
    play = "input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
    same(at(), 0, "לפני נגינה")
    sh(play); time.sleep(5); on = playing(); sh(play); time.sleep(1)
    t = at()
    assert on and 33 <= t <= 40, "נגינה: %s, אחרי 5 שניות השעון ב-%d" % (on, t)
    assert api < 26 or not playing(), "ההשהיה לא עצרה"
    print("  השמעה של 5 שניות: השעון ב-%d, ואחרי השהיה יש שקט" % t)
    tap("להשאיר"); see("2 מתוך 4")
    sh("input swipe 90 330 420 330 180"); see("3 מתוך 4")
    # השמעה אוטומטית מהשנייה ה-30, אחרי יציאה וחזרה
    auto(True); launch(); tap("סימון ומחיקה"); tap("המשך מהמקום שבו נעצר"); time.sleep(4)
    on = playing(); sh(play); time.sleep(1); see("3 מתוך 4"); t = at()
    assert on and 30 <= t <= 50, "השמעה אוטומטית: %s, השעון ב-%d" % (on, t)
    print("  השמעה אוטומטית מתחילה מאוחר יותר בשיר: השעון ב-%d" % t)
    auto(False); launch(); tap("סימון ומחיקה"); tap("המשך מהמקום שבו נעצר"); see("3 מתוך 4")
    tap("להשאיר"); see("4 מתוך 4"); tap("סיום ומחיקה")
    tap("מחיקת מסומנים: שיר אחד"); see("בסל"); same(len(names(D)), 3, "אחרי מחיקה")
    tap("החזרה"); see("הוחזר"); same(len(names(D)), 4, "אחרי החזרה")


def quiet():
    log = adb("logcat", "-d", check=False)
    i = log.find("FATAL EXCEPTION")
    assert i < 0 or PKG not in log[i:i + 600], log[i:i + 2500]
    assert "ANR in " + PKG not in log, "האפליקציה לא הגיבה"


for n, f in (("פתיחה ראשונה ומתן ההרשאה", welcome), ("בחירת התיקיות במסך", folders), ("הגדרות לבדיקה", grant), ("סידור לזמרים והחזרה", sort), ("שמות ותגיות והחזרה", tags),
             ("זמרים חדשים והחזרה", fresh), ("כפילויות לפי צליל והחזרה", dup), ("סימון, נגינה, החלקה ומחיקה", mark), ("התקנה מעל הגרסה הקודמת", over), ("בלי קריסות", quiet)):
    if f is not over or len(sys.argv) > 2: step(n, f)
print("זיכרון:", " ".join(re.findall(r"TOTAL(?: PSS)?:?\s+(\d+)", sh("dumpsys meminfo " + PKG, check=False))[:1]), "KB")
sys.exit(1 if bad else 0)
