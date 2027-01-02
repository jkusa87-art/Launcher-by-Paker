#!/usr/bin/env python3
# stuk.py napis [dlugo] | stuk.py --jest fragment; kilka możliwych napisów rozdziela |
import re,subprocess,sys,time
jest=sys.argv[1]=='--jest'; wants=sys.argv[-1 if jest else 1].split('|'); long=not jest and len(sys.argv)>2
box=lambda n:tuple(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups()))
for _ in range(6):
    subprocess.run('adb shell uiautomator dump /sdcard/u.xml',shell=True,capture_output=True)
    x=subprocess.run('adb exec-out cat /sdcard/u.xml',shell=True,capture_output=True).stdout.decode('utf8','replace')
    N=re.findall(r'<node[^>]*>',x); tabs=[] if any(w.startswith('Zakładki') for w in wants) else [box(n) for n in N if 'content-desc="Zakładki: ' in n]
    for n in N:
        t=re.search(r' text="([^"]*)"',n)[1]; d=re.search(r'content-desc="([^"]*)"',n)[1]
        if jest and any(w in t for w in wants): sys.exit(0)
        if not jest and any(w in (t,d) or (w.endswith('*') and (t.startswith(w[:-1]) or d.startswith(w[:-1]))) for w in wants):
            a,b,c,e=box(n); X,Y=(a+c)//2,(b+e)//2
            if any(p<=X<=r and q<=Y<=u for p,q,r,u in tabs): continue # zakładki powtarzają nazwy kafelków
            subprocess.run(f'adb shell input swipe {X} {Y} {X} {Y} 900' if long else f'adb shell input tap {X} {Y}',shell=True); time.sleep(1); sys.exit(0)
    time.sleep(1)
print('NIE MA:',wants); sys.exit(1)
