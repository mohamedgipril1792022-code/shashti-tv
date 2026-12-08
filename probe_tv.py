import subprocess, re, time

P = "com.shashti.tv"
S = "com.google.android.youtube.tv"

def sh(*a):
    return subprocess.run(["adb", "shell"] + list(a), capture_output=True, text=True).stdout

def dump():
    sh("uiautomator", "dump", "/sdcard/u.xml")
    return sh("cat", "/sdcard/u.xml")

def allnodes(x):
    out = []
    for m in re.finditer(r'<node[^>]*>', x):
        tag = m.group(0)
        t = (re.search(r'text="([^"]*)"', tag) or [None, ""])[1]
        c = (re.search(r'class="([^"]*)"', tag) or [None, ""])[1]
        b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', tag)
        if not b:
            continue
        out.append((t, c, tuple(map(int, b.groups()))))
    return out

def norm(b):
    x1, y1, x2, y2 = b
    return (min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))

def edits(x):
    return [norm(b) for (t, c, b) in allnodes(x) if "EditText" in c]

def btn(x, label):
    for (t, c, b) in allnodes(x):
        if t == label and "Button" in c:
            bb = norm(b)
            if bb[2] - bb[0] > 10 and bb[3] - bb[1] > 10:
                return bb
    return None

def labelbox(x, label):
    for (t, c, b) in allnodes(x):
        if t == label:
            return norm(b)
    return None

def find(x, s, top=False):
    hits = [norm(b) for (t, c, b) in allnodes(x) if s in (t or "")]
    if not hits:
        return None
    return sorted(hits, key=lambda b: b[1])[0] if top else hits[0]

def tap(b):
    x1, y1, x2, y2 = norm(b)
    sh("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))

def shot(n):
    with open("shots/" + n, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f)
    print("SHOT " + n)

def texts(x):
    return " | ".join(sorted({(t or "") for (t, c, b) in allnodes(x) if t}))[:1500]

def fg():
    o = subprocess.run(["adb", "shell", "dumpsys", "window", "displays"], capture_output=True, text=True).stdout
    for l in o.splitlines():
        if "mCurrentFocus" in l:
            return l.strip()
    return "?"

def diag():
    print("DIAG " + sh("cat", "/data/data/com.shashti.tv/shared_prefs/diag.xml").replace("\n", " "))

def pkgs():
    print("PKGS " + " ".join(sorted([l.strip() for l in sh("pm", "list", "packages").splitlines() if "youtube" in l.lower()])))

def kb_up():
    o = subprocess.run(["adb", "shell", "dumpsys", "input_method"], capture_output=True, text=True).stdout
    return "mInputShown=true" in o

def hide_kb():
    if kb_up():
        sh("input", "keyevent", "4")
        time.sleep(2)
    print("KB " + str(kb_up()))

def field_under(label, tag, maxy=470):
    for i in range(5):
        x = dump()
        lb = labelbox(x, label)
        print("LABEL " + tag + " " + str(lb))
        if lb is not None and 0 <= lb[1] < maxy:
            best = None
            for b in edits(x):
                if b[1] >= lb[3] - 8:
                    d = b[1] - lb[3]
                    if best is None or d < best[0]:
                        best = (d, b)
            if best is not None and best[1][3] < maxy + 150:
                return best[1]
        if lb is not None and lb[1] < 0:
            sh("input", "swipe", "960", "380", "960", "800", "300")
        else:
            sh("input", "swipe", "960", "800", "960", "380", "300")
        time.sleep(1)
    return None

def home_top():
    for _ in range(3):
        sh("input", "swipe", "960", "400", "960", "900", "250")
        time.sleep(1)

def close_modal():
    x = dump()
    if "\u0625\u0636\u0627\u0641\u0629 \u0645\u0648\u0642\u0639" in texts(x):
        cb = btn(x, "\u0625\u0644\u063a\u0627\u0621")
        print("CLOSEMODAL " + str(cb))
        if cb:
            tap(cb)
            time.sleep(3)

def modal_open():
    return "\u0625\u0636\u0627\u0641\u0629 \u0645\u0648\u0642\u0639" in texts(dump())

def tap_save(tag):
    hide_kb()
    for attempt in range(3):
        for i in range(6):
            x = dump()
            sb = btn(x, "\u062d\u0641\u0638")
            print("SAVETRY " + tag + " " + str(attempt) + "." + str(i) + " " + str(sb))
            if sb:
                if sb[3] > 1010:
                    print("SAVE-EDGE " + tag + " " + str(sb))
                    sh("input", "swipe", "960", "800", "960", "500", "300")
                    time.sleep(2)
                    x2 = dump()
                    sb2 = btn(x2, "\u062d\u0641\u0638")
                    print("SAVE-RETRY " + tag + " " + str(sb2))
                    if sb2:
                        sb = sb2
                tap(sb)
                time.sleep(5)
                break
            sh("input", "swipe", "960", "800", "960", "300", "300")
            time.sleep(2)
        if not modal_open():
            print("MODAL-CLOSED " + tag)
            return True
        print("MODAL-STILL-OPEN " + tag)
    return False

def add_site(name, url, tag):
    home_top()
    x = dump()
    b = btn(x, "\uff0b \u0645\u0648\u0642\u0639") or find(x, "\uff0b", top=True)
    print("ADDBTN " + tag + " " + str(b))
    if not b:
        return False
    tap(b)
    time.sleep(3)
    shot("02-modal-" + tag + ".png")
    nb = field_under("\u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0644\u064a \u064a\u0638\u0647\u0631 \u0639\u0644\u0649 \u0627\u0644\u0623\u064a\u0642\u0648\u0646\u0629", "name-" + tag)
    print("NAMEBOX " + tag + " " + str(nb))
    if not nb:
        print("NO-NAMEBOX " + tag)
        return False
    tap(nb)
    time.sleep(1)
    sh("input", "text", name)
    time.sleep(1)
    ub = field_under("\u0627\u0644\u0631\u0627\u0628\u0637 (URL)", "url-" + tag)
    print("URLBOX " + tag + " " + str(ub))
    if not ub:
        print("NO-URLBOX " + tag)
        return False
    tap(ub)
    time.sleep(1)
    sh("input", "text", url)
    time.sleep(1)
    x = dump()
    shot("03-filled-" + tag + ".png")
    got = [t for (t, c, b) in allnodes(x) if "youtu" in (t or "").lower()]
    print("FIELDS " + tag + " " + str(got))
    if not any(("youtube.com" in g) or ("youtu.be" in g) for g in got):
        print("URL-NOT-PLACED " + tag)
        return False
    if not tap_save(tag):
        print("SAVE-FAILED " + tag)
        close_modal()
        return False
    x = dump()
    print("TEXTS[saved-" + tag + "]: " + texts(x)[:700])
    shot("04-home-" + tag + ".png")
    cb = btn(x, "\u0627\u0644\u0643\u0644") or find(x, "\u0627\u0644\u0643\u0644")
    if cb:
        tap(cb)
        time.sleep(2)
        x = dump()
        shot("04b-all-" + tag + ".png")
    here = [t for (t, c, b) in allnodes(x) if t == name and "EditText" not in c]
    print("TILE-PRESENT " + tag + " " + str(bool(here)))
    return bool(here)

def open_tile(name, tag, wait=10):
    close_modal()
    home_top()
    x = dump()
    b = None
    for (t, c, bb) in allnodes(x):
        if t == name and "EditText" not in c:
            b = norm(bb)
            break
    print("TILE " + tag + " " + str(b))
    if not b:
        return False
    cx = (b[0] + b[2]) // 2
    sh("input", "tap", str(cx), str(max(b[1] - 130, 60)))
    time.sleep(4)
    if "\u0645\u0648\u0627\u0642\u0639\u064a" in texts(dump()):
        print("STILL-HOME " + tag + " -> tap the label")
        tap(b)
        time.sleep(3)
    if "\u0645\u0648\u0627\u0642\u0639\u064a" in texts(dump()):
        print("STILL-HOME2 " + tag + " -> enter key")
        sh("input", "keyevent", "66")
        time.sleep(4)
    sh("input", "keyevent", "66")
    time.sleep(wait)
    print("FG[" + tag + "] " + fg())
    shot("05-" + tag + ".png")
    diag()
    return True

def boot_settle():
    subprocess.run(["adb", "wait-for-device"], capture_output=True)
    for i in range(90):
        if sh("getprop", "sys.boot_completed").strip() == "1":
            break
        time.sleep(2)
    print("BOOT " + sh("getprop", "sys.boot_completed").strip())
    time.sleep(25)
    print("UPTIME " + sh("cat", "/proc/uptime").strip())

HOME_MARKS = ["\uff0b \u0645\u0648\u0642\u0639", "\u0645\u0648\u0627\u0642\u0639\u064a"]

def wait_home(timeout=180):
    t0 = time.time()
    while time.time() - t0 < timeout:
        if any(m in texts(dump()) for m in HOME_MARKS):
            print("HOME-READY " + str(int(time.time() - t0)))
            shot("01-home.png")
            return True
        if P not in fg():
            print("RESTART-APP " + fg())
            sh("am", "start", "-n", P + "/.MainActivity")
        time.sleep(6)
    print("HOME-NOT-READY")
    shot("01-home-fail.png")
    print("TEXTS[home-fail]: " + texts(dump())[:800])
    return False

boot_settle()
sh("am", "force-stop", P)
time.sleep(2)
sh("am", "start", "-n", P + "/.MainActivity")
time.sleep(6)
print("FG[start] " + fg())
wait_home()

def find_tile():
    x = dump()
    for (t, c, bb) in allnodes(x):
        if t and ("\u064a\u0648\u062a\u064a\u0648\u0628" in t or "YouTube" in t) and "EditText" not in c:
            return norm(bb)
    return None

b = None
for i in range(12):
    b = find_tile()
    print("TILE-TRY " + str(i) + " " + str(b))
    if b:
        break
    time.sleep(3)
shot("01-grid.png")
print("TEXTS[grid]: " + texts(dump())[:1200])
print("YT-TILE " + str(b))
if b:
    cx = (b[0] + b[2]) // 2
    sh("input", "tap", str(cx), str(max(b[1] - 130, 60)))
    time.sleep(3)
    print("TEXTS[tap1]: " + texts(dump())[:300])
    tap(b)
    time.sleep(3)
    print("TEXTS[tap2]: " + texts(dump())[:300])
    if "\u0645\u0648\u0627\u0642\u0639\u064a" in texts(dump()):
        print("STILL-HOME -> enter")
        sh("input", "keyevent", "66")
        time.sleep(6)
    time.sleep(8)
    shot("02-yt-open.png")
    print("FG[yt1] " + fg())
    t1 = texts(dump())
    print("TEXTS[yt1]: " + t1[:900])
    opened = ("YouTube" in t1) or ("yt.be" in t1) or ("Get started" in t1)
    print("OPENED " + str(opened))
    if opened:
        sh("input", "keyevent", "20")
        time.sleep(2.5)
        shot("03-yt-down.png")
        print("TEXTS[down]: " + texts(dump())[:400])
        sh("input", "keyevent", "19")
        time.sleep(2.5)
        shot("04-yt-up.png")
        print("TEXTS[up]: " + texts(dump())[:400])
        sh("input", "keyevent", "23")
        time.sleep(8)
        shot("05-yt-ok.png")
        print("FG[ok] " + fg())
        print("TEXTS[ok]: " + texts(dump())[:700])
        sh("input", "keyevent", "4")
        time.sleep(4)
        shot("06-back.png")
        print("FG[back] " + fg())
        print("TEXTS[back]: " + texts(dump())[:600])
print("DONE")
