#!/usr/bin/env python3
"""Prawdziwe ekrany do instrukcji „Jak to działa”: emulator Android TV, wersja debug z przykładowymi wejściami.
Użycie: python3 tests/instrukcja.py pl,en…   Wynik: shots/<język>/<nazwa>.webp i miejsca.json (piksele 1920×1080)."""
import io, json, pathlib, re, subprocess, sys, time, html
from PIL import Image
P = "io.github.jkusa87art.launcher"; RES = pathlib.Path("android/app/src/main/res")
def sh(*a, raw=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=60); return r.stdout if raw else r.stdout.decode("utf8", "replace")
def key(*k):
    for x in k: sh("shell", "input", "keyevent", "KEYCODE_" + x if not x.isdigit() else x); time.sleep(.35)
def strings(l):
    s = (RES / ("values" if l == "en" else "values-" + l) / "strings.xml").read_text("utf8")
    return {k: html.unescape(v).replace("\\n", "\n").replace("\\'", "'").replace('\\"', '"') for k, v in re.findall(r'<string name="(\w+)">(.*?)</string>', s, re.S)}
def nodes():
    for _ in range(6):
        sh("shell", "rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml"); x = sh("exec-out", "cat", "/sdcard/u.xml")
        if "<node" in x: break
        time.sleep(1)
    out = []
    for n in re.findall(r"<node[^>]*>", x):
        g = lambda a: html.unescape((re.search(rf' {a}="([^"]*)"', n) or [0, ""])[1])
        out.append(dict(t=g("text"), d=g("content-desc"), id=g("resource-id"), f=g("focused") == "true", s=g("selected") == "true", b=[int(v) for v in re.findall(r"\d+", g("bounds"))]))
    return out

class Lang:
    def __init__(self, l): self.l, self.T, self.meta = l, strings(l), {}; self.dir = pathlib.Path("shots") / l; self.dir.mkdir(parents=True, exist_ok=True)
    def start(self, extra="", asked=True):
        sh("shell", "am", "force-stop", P)
        x = f'<map><string name="lang">{self.l}</string><int name="wall" value="1" /><int name="idle" value="0" />' + ('<boolean name="asked" value="true" />' if asked else "") + extra + "</map>"
        pathlib.Path("p.xml").write_text(x, "utf8"); sh("push", "p.xml", "/data/local/tmp/p.xml"); sh("shell", "chmod 644 /data/local/tmp/p.xml")
        sh("shell", f"run-as {P} sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/p.xml shared_prefs/launcher.xml" + ("" if asked else "; rm -f shared_prefs/device.xml") + "'")
        sh("shell", "am", "start", "-W", "-n", P + "/.HomeActivity", "--ez", "demo", "true"); time.sleep(4)
    def shot(self, name, tap=None):
        """tap: klucz tekstu, „*” = kafelek z ramką, None = bez kliknięcia. W okienku kadrem jest całe okienko."""
        time.sleep(.7); N = nodes(); im = Image.open(io.BytesIO(sh("exec-out", "screencap", "-p", raw=True))).convert("RGB")
        box = next((n["b"] for n in N if n["id"] == "android:id/parentPanel"), None) or (N[0]["b"] if N[0]["b"][2] - N[0]["b"][0] < 1500 else None)
        t = []
        if tap == "*": t = [next(n["b"] for n in N if n["f"])]
        elif tap:
            w = self.T[tap]; hit = [n["b"] for n in N if n["t"].startswith(w)]
            assert hit, f"{self.l}/{name}: nie widać „{w}”: {[n['t'] for n in N if n['t']][:12]}"
            t = [hit[-1]]
        self.meta[name] = dict(box=box, tap=t)
        im.resize((1280, 720), Image.LANCZOS).save(self.dir / f"{name}.webp", "WEBP", quality=72, method=6); print(self.l, name, flush=True)
    def settings(self, name):
        """Otwiera ustawienia i schodzi pilotem do pozycji, której napis zaczyna się od tekstu name (lista z czasem rośnie, więc nie liczymy wierszy)."""
        self.to_settings(3); key("DPAD_CENTER"); time.sleep(1); self.menu(); key("DPAD_CENTER"); time.sleep(1); self.down(name)
    def menu(self):
        """Krótkie menu: schodzi pilotem na wiersz „Ustawienia launchera” (zaznaczony jest cały wiersz, a napis leży w środku)."""
        w = self.T["launcher_settings"]
        for _ in range(8):
            N = nodes(); t = next((n["b"] for n in N if n["t"] == w), None); f = next((n["b"] for n in N if n["f"]), None)
            if t and f and f[0] <= t[0] and f[1] <= t[1] and f[2] >= t[2] and f[3] >= t[3] and f[3] - f[1] < 200: return
            key("DPAD_DOWN")
        raise AssertionError(f"{self.l}: pilot nie dochodzi do „{w}”: {[(n['t'], n['f'], n['b']) for n in N if n['t'] or n['f']][:14]}")
    def down(self, name):
        w = self.T[name]
        for _ in range(40):
            N = nodes()
            if any((n["s"] or n["f"]) and n["t"].startswith(w) for n in N): return
            key("DPAD_DOWN")
        raise AssertionError(f"{self.l}: pilot nie dochodzi do „{w}”: {[(n['t'], n['s'], n['f']) for n in N if n['t']][:14]}")
    def to_settings(self, right): key(*["DPAD_DOWN"] * 5, *["DPAD_RIGHT"] * right)
    def run(self):
        self.start(asked=False); self.shot("home1", "home_default"); key("DPAD_CENTER"); time.sleep(3); key("BACK"); time.sleep(1.5); self.shot("home2", "home_access"); key("BACK")
        self.start(); self.to_settings(4); self.shot("home3", "*")
        self.start(); key("DPAD_DOWN"); self.shot("ord1", "*"); key("MENU"); self.shot("ord2", "hide")
        self.start('<set name="hidden"><string>a/b</string></set><string name="label.a/b">Demo</string>'); self.to_settings(3); self.shot("ord3", "*"); key("DPAD_CENTER"); time.sleep(1); self.menu(); self.shot("menu-ust", "launcher_settings"); key("DPAD_CENTER"); time.sleep(1); self.down("hidden"); self.shot("ord4", "hidden")
        self.start(); key("DPAD_UP"); self.shot("hd1", "*"); key("MENU"); self.shot("hd2", "name"); key("DPAD_DOWN", "DPAD_DOWN", "DPAD_CENTER"); time.sleep(.6); key("DPAD_DOWN"); self.shot("hd3", "n_box"); key("DPAD_CENTER"); time.sleep(1.5); self.shot("hd4", "*")
        self.start(); self.shot("au1", "*"); key("MENU"); time.sleep(.5); key("DPAD_DOWN"); self.shot("au2", "auto_on")
        self.start('<string name="auto">HDMI1</string><string name="autoName">HDMI 1</string>'); self.settings("auto_is"); self.shot("au3", "auto_is")
        self.start(); self.settings("pin_lock"); self.shot("pin1", "pin_lock"); key("DPAD_CENTER"); time.sleep(.8); self.shot("pin2", "pin_set"); key("DPAD_CENTER"); time.sleep(.8)
        if not any(n["t"] == self.T["pin_new"] for n in nodes()): raise AssertionError(self.l + ": nie ma okna nowego PIN-u")
        self.shot("pin3"); key("8", "9", "10", "11"); time.sleep(1.2); key("8", "9", "10", "11"); time.sleep(2)
        key("BACK"); time.sleep(.5); key("MENU"); time.sleep(.8); key("8", "9", "10", "11"); time.sleep(1.2); key("DPAD_DOWN", "DPAD_DOWN"); self.shot("pin4", "lock"); key("DPAD_CENTER"); time.sleep(1.5); self.shot("pin5", "*")
        self.start(); self.settings("wallpaper"); self.shot("wa1", "wallpaper"); key("DPAD_CENTER"); time.sleep(.8); self.shot("wa2"); key("BACK"); time.sleep(.6)
        self.start(); self.settings("idle"); self.shot("wa3", "idle"); key("DPAD_CENTER"); time.sleep(.8); self.shot("wa4", "min_10")
        self.start(); self.settings("backup_save"); self.shot("ko1", "backup_save"); key("DPAD_CENTER"); time.sleep(6)
        self.start(); self.settings("backup_load"); self.shot("ko2", "backup_load"); key("DPAD_CENTER"); time.sleep(1.5); self.shot("ko3", "load"); key("BACK")
        self.start(); key("DPAD_LEFT"); self.shot("tab1", "*"); key(*["DPAD_DOWN"] * 5); self.shot("tab2", "*"); key("DPAD_CENTER"); time.sleep(.8); self.shot("tab3"); key("BACK")
        (self.dir / "miejsca.json").write_text(json.dumps(self.meta))

sh("install", "-r", "android/app/build/outputs/apk/debug/app-debug.apk"); sh("shell", "settings put global hide_error_dialogs 1; settings put system time_12_24 24"); bad = 0
sh("shell", "pm", "grant", P, "android.permission.READ_TV_LISTINGS")
for l in sys.argv[1].split(","):
    for once in range(2):
        try: Lang(l).run(); break
        except Exception as e: print("BŁĄD", l, repr(e)[:500], flush=True); (pathlib.Path("shots") / f"blad-{l}-{once}.png").write_bytes(sh("exec-out", "screencap", "-p", raw=True)); bad += once
sys.exit(1 if bad else 0)
