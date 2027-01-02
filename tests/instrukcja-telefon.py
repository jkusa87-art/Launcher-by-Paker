#!/usr/bin/env python3
"""Ekrany instrukcji „Jak to działa” z telefonu i samochodu: emulator telefonu (obraz google_apis, bo zmieniamy język Androida), wersja debug.
Użycie: python3 tests/instrukcja-telefon.py pl,en…   Wynik: shots/<język>/p-*.webp i telefon.json (piksele ekranu)."""
import html, io, json, pathlib, re, subprocess, sys, time, urllib.request
from PIL import Image
P = "io.github.jkusa87art.launcher"; RES = pathlib.Path("android/app/src/main/res"); G = "https://github.com/jkusa87-art/"
LOC = dict(pl="pl-PL", en="en-US", de="de-DE", fr="fr-FR", es="es-ES", it="it-IT", pt="pt-BR", nl="nl-NL", cs="cs-CZ", sk="sk-SK", uk="uk-UA", ru="ru-RU", tr="tr-TR", zh="zh-CN")
def adb(*a, raw=False, t=90):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=t); return r.stdout if raw else r.stdout.decode("utf8", "replace")
sh = lambda *a: adb("shell", *a)
def strings(l):
    s = (RES / ("values" if l == "en" else "values-" + l) / "strings.xml").read_text("utf8")
    return {k: html.unescape(v).replace("\\n", "\n").replace("\\'", "'").replace('\\"', '"') for k, v in re.findall(r'<string name="(\w+)">(.*?)</string>', s, re.S)}
def nodes():
    for _ in range(8):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml"); x = adb("exec-out", "cat", "/sdcard/u.xml")
        if "<node" in x: break
        time.sleep(1)
    o = []
    for n in re.findall(r"<node[^>]*>", x):
        g = lambda a: html.unescape((re.search(rf' {a}="([^"]*)"', n) or [0, ""])[1])
        o.append(dict(t=g("text"), d=g("content-desc"), id=g("resource-id"), p=g("package"), b=[int(v) for v in re.findall(r"\d+", g("bounds"))]))
    return o
mid = lambda b: ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
def tap(b): x, y = mid(b); sh("input", "tap", str(x), str(y)); time.sleep(1.2)
def hold(b): x, y = mid(b); sh("input", "swipe", str(x), str(y), str(x), str(y), "1000"); time.sleep(1.2)
def back(): sh("input", "keyevent", "4"); time.sleep(.8)
def language(l):
    sh("setprop", "persist.sys.locale", LOC[l]); sh("stop"); time.sleep(2); sh("setprop", "sys.boot_completed", "0"); sh("start")
    for _ in range(90):
        time.sleep(2)
        if sh("getprop", "sys.boot_completed").strip() == "1": break
    time.sleep(12); sh("input", "keyevent", "82"); sh("wm", "dismiss-keyguard")

class Lang:
    def __init__(self, l): self.l, self.T, self.meta = l, strings(l), {}; self.dir = pathlib.Path("shots") / l; self.dir.mkdir(parents=True, exist_ok=True)
    def xml(self, name, body):
        pathlib.Path("p.xml").write_text("<map>" + body + "</map>", "utf8"); adb("push", "p.xml", "/data/local/tmp/p.xml"); sh("chmod", "644", "/data/local/tmp/p.xml")
        sh(f"run-as {P} sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/p.xml shared_prefs/{name}.xml'")
    def start(self, kind, asked=True, extra=""):
        sh("am", "force-stop", P); car = kind == "CAR"
        self.xml("launcher", f'<string name="lang">{self.l}</string><int name="wall" value="4" /><int name="mode" value="{2 if car else 1}" />' + extra)
        self.xml("carlauncher", '<string name="weather">off</string>'); self.xml("device", f'<string name="kind">{kind}</string>' + ('<boolean name="asked" value="true" /><boolean name="welcome" value="true" />' if asked else ""))
        sh("am", "start", "-W", "-n", P + "/.HomeActivity"); time.sleep(6)
    def find(self, *keys, N=None, tail=False):
        for _ in range(4):
            N = N or nodes()
            for k in keys:
                w = self.T.get(k, k).split("%1$")[0].strip(" :："); hit = [n["b"] for n in N if w in (n["t"], n["d"])] or [n["b"] for n in N if n["t"].startswith(w) or n["d"].startswith(w)]
                if hit: return hit[-1 if tail else 0]
            N = None; time.sleep(1)
        raise AssertionError(f"{self.l}: nie widać {keys}: {[n['t'] or n['d'] for n in nodes() if n['t'] or n['d']][:30]}")
    def shot(self, name, *at):
        time.sleep(.6); N = nodes(); im = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", raw=True))).convert("RGB")
        foreign = {n["p"] for n in N} - {P, "com.android.systemui"}
        if P not in {n["p"] for n in N}: raise AssertionError(f"{self.l}/{name}: inny program na ekranie: {foreign}")
        self.meta[name] = dict(size=im.size, box=next((n["b"] for n in N if n["id"] == "android:id/parentPanel"), None), tap=list(at))
        k = 540 / im.width if im.width < im.height else 1280 / im.width
        im.resize((round(im.width * k), round(im.height * k)), Image.LANCZOS).save(self.dir / f"{name}.webp", "WEBP", quality=72, method=6); print(self.l, name, flush=True)
    def phone(self):
        self.start("PHONE", asked=False); self.shot("p-home1", self.find("p_home_set")); tap(self.find("kind")); self.shot("p-home2", self.find("k_phone", tail=True))
        self.start("PHONE"); m = self.find("p_menu"); self.shot("p-menu1", m); tap(m); self.shot("p-menu2"); sh("am", "force-stop", P); sh("am", "start", "-W", "-n", P + "/.HomeActivity"); time.sleep(4)
        s = self.find("search"); self.shot("p-find1", s); tap(s); time.sleep(1.5); sh("input", "text", "paker"); time.sleep(1.5); self.shot("p-find2")
        self.start("PHONE"); tap(self.find("p_menu")); right = self.find("network")[0]; done = 0
        for n in [n for n in nodes() if n["p"] == P and n["t"] and n["b"][2] <= right + 4 and len(n["t"]) > 2][1:14]:  # pierwsza aplikacja, której nie ma na ekranie głównym
            hold(n["b"]); N = nodes(); hit = [x["b"] for x in N if x["t"] == self.T["p_add_home"]]
            if hit and any(x["t"] == self.T["p_add_dock"] for x in N): self.shot("p-add2", hit[0]); back(); self.shot("p-add1", n["b"]); done = 1; break
            if any(x["id"] == "android:id/parentPanel" for x in N): back()
        assert done, self.l + ": żadnej aplikacji do dodania"
        self.start("PHONE"); f = next(n["b"] for n in nodes() if n["d"] == "Paker" or n["t"] == "Paker"); self.shot("p-fold1", f); tap(f); self.shot("p-fold2"); back()
        W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm", "size"))[-1]); y = self.find("p_menu")[1] - 260; empty = [W // 2 - 90, y - 60, W // 2 + 90, y + 60]
        self.shot("p-wid1", empty); hold(empty); self.shot("p-wid2", self.find("p_widget"))
        self.start("PHONE"); g = self.find("launcher_settings"); self.shot("p-look1", g); tap(g); m = self.find("launcher_settings"); self.shot("p-menu-ust", m); tap(m); o = self.find("sk_3"); self.shot("p-look2", o); tap(o); time.sleep(3); self.shot("p-look3"); back(); time.sleep(1); self.shot("p-look4")
        self.start("PHONE"); self.tabs("p-")
    def tabs(self, p):
        """Nowa zakładka: plus, pierwsza aplikacja, druga obok, gotowa."""
        item = lambda i: [n["b"] for n in nodes() if n["id"] == "android:id/text1"][i]
        if p == "p-":  # na wąskim ekranie plus jest za krawędzią: przewijamy pasek
            d = self.find("t_desk"); y = (d[1] + d[3]) // 2
            for _ in range(3): sh("input", "swipe", "950", str(y), "150", str(y), "400"); time.sleep(.6)
        b = self.find("t_add"); self.shot(p + "tab1", b); tap(b); a = item(0); self.shot(p + "tab2", a); tap(a); a = item(1); self.shot(p + "tab3", a); tap(a); time.sleep(2); self.shot(p + "tab4")
    def car(self):
        sh("wm", "size", "1920x720"); sh("wm", "density", "200"); time.sleep(5)
        try:
            self.start("CAR"); a = self.find("c_add"); self.shot("c-add1", a); tap(a); self.shot("c-add2", *[n["b"] for n in nodes() if n["id"] == "android:id/text1"][:1]); tap(next(n["b"] for n in nodes() if n["id"] == "android:id/text1")); self.shot("c-add3", *[n["b"] for n in nodes() if n["id"] == "android:id/text1"][1:2]); back()
            s = next((n["b"] for n in nodes() if " + " in n["d"] and not n["d"].startswith(self.T["tabs"]) and n["b"][1] > 150), None); assert s, self.l + ": nie ma zestawu"
            self.shot("c-set1", s); hold(s); self.shot("c-set2", self.find("c_swap")); back()
            self.shot("c-maps", self.find("c_fuel")); g = self.find("c_settings"); self.shot("c-auto1", g); tap(g); m = self.find("launcher_settings"); self.shot("c-menu-ust", m); tap(m); self.shot("c-auto2", self.find("c_auto"))
            self.start("CAR"); self.tabs("c-")
            self.strip()
        finally: sh("wm", "size", "reset"); sh("wm", "density", "reset"); time.sleep(4)
    def strip(self):
        """Stałe menu przy krawędzi ekranu nad dwiema aplikacjami: druga zakładka i powrót na pulpit."""
        own = dict(pl="Polski", en="English", de="Deutsch", fr="Français", es="Español", it="Italiano", pt="Português", nl="Nederlands", cs="Čeština", sk="Slovenčina", uk="Українська", ru="Русский", tr="Türkçe", zh="中文")[self.l]
        keys = []
        for a in ("iptv", "pakerreader", "qr"):  # pierwsze uruchomienie pyta o język, więc odpowiadamy
            k = sh("cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "io.github.jkusa87art." + a).split()[-1]; p, c = k.split("/"); keys.append(f"{p}/{p + c if c[0] == '.' else c}")
            sh("am", "start", "-n", k); time.sleep(12)
            for _ in range(6):  # strona w programie bywa czytelna dla uiautomatora dopiero po chwili
                N = nodes(); hit = [n["b"] for n in N if own in (n["t"].strip(), n["d"].strip())]
                if hit: tap(hit[0]); time.sleep(3); break
                time.sleep(2)
            for _ in range(4):  # dalsze pytania po wyborze języka: główny przycisk jest ostatni
                N = nodes(); print(self.l, a, [n["t"] or n["d"] for n in N if n["t"] or n["d"]][:25], flush=True); hit = [n["b"] for n in N if (n["t"] or n["d"]).strip() in ("Dalej", "Next", "Weiter", "Suivant", "Siguiente", "Avanti", "Avançar", "Seguinte", "Volgende", "Další", "Ďalej", "Далі", "Далее", "İleri", "Sonraki", "下一步", "继续", "OK")]
                if not hit: break
                tap(hit[-1]); time.sleep(3)
        sh("appops", "set", P, "SYSTEM_ALERT_WINDOW", "allow"); sh("am", "force-stop", P)
        self.xml("carlauncher", f'<string name="weather">off</string><boolean name="guard" value="false" /><string name="tabs">0;{keys[0]}|{keys[1]}&#10;7;{keys[0]}|{keys[2]}</string>'); sh("am", "start", "-W", "-n", P + "/.HomeActivity"); time.sleep(6)
        def frame():
            for _ in range(10):
                m = re.search(r"Window #\d+ Window\{[^}]*Zakładki.*?frame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]", sh("dumpsys", "window", "windows"), re.S)
                if m: return [int(v) for v in m.groups()]
                time.sleep(1)
            raise AssertionError(self.l + ": nie ma menu przy krawędzi")
        tab = next(n["b"] for n in nodes() if n["d"].startswith(self.T["tabs"]) and n["d"] != self.T["tabs"] and " + " in n["d"]); tap(tab); time.sleep(8)
        for name, dy in (("c-strip1", 160), ("c-strip2", 37)):  # odległości przycisków od góry menu przy gęstości 200
            x0, y0, x1, y1 = frame(); b = [x0 + 2, y0 + dy - 30, x1 - 2, y0 + dy + 30]; im = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", raw=True))).convert("RGB")
            self.meta[name] = dict(size=im.size, box=None, tap=[b]); k = 1280 / im.width; im.resize((1280, round(im.height * k)), Image.LANCZOS).save(self.dir / f"{name}.webp", "WEBP", quality=72, method=6); print(self.l, name, flush=True); tap(b); time.sleep(6)
    def run(self): self.phone(); self.car(); (self.dir / "telefon.json").write_text(json.dumps(self.meta))

adb("root"); time.sleep(3); adb("wait-for-device")
for r, f in [("Radio", "Radio"), ("Video", "Video"), ("IPTV", "IPTV"), ("PDF-Reader", "PDFReader"), ("QR", "QR")]:
    urllib.request.urlretrieve(f"{G}{r}-by-Paker/releases/latest/download/{f}-Android.apk", "a.apk"); print(r, adb("install", "-r", "-g", "a.apk", t=300).strip()[-40:], flush=True)
print(adb("install", "-r", "android/app/build/outputs/apk/debug/app-debug.apk", t=300).strip()[-40:]); bad = 0
for c in ("global hide_error_dialogs 1", "system time_12_24 24", "secure show_ime_with_hard_keyboard 0", "system accelerometer_rotation 0"): sh("settings put " + c)
for l in sys.argv[1].split(","):
    language(l); sh("am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS")
    for once in range(2):
        try: Lang(l).run(); break
        except Exception as e: print("BŁĄD", l, repr(e)[:700], flush=True); (pathlib.Path("shots") / f"blad-telefon-{l}-{once}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); bad += once
sys.exit(1 if bad else 0)
