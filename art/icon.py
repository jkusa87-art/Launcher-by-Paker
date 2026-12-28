#!/usr/bin/env python3
"""Ikona, baner Android TV i banery README z jednego rysunku SVG (rsvg-convert, Pillow)."""
import base64, io, os, subprocess, sys
from PIL import Image
os.chdir(os.path.dirname(os.path.abspath(__file__)) + '/..')
arm = 'art/reka.png'  # znak Paker, ten sam co na ikonie IPTV by Paker
if not os.path.exists(arm): Image.open(sys.argv[1]).convert('RGBA').crop((44, 370, 100, 428)).save(arm)
A = base64.b64encode(open(arm, 'rb').read()).decode()
def tile(x, y, w, hot=False):
    return f'<rect x="{x}" y="{y}" width="{w}" height="46" rx="8" fill="{"#1d5560" if hot else "#16303a"}" stroke="{"#4fd0d8" if hot else "#2f5a66"}" stroke-width="2.5"/>'
T = ''.join(tile(66 + i * 78, 176, 66) for i in range(5)) + ''.join(tile(66 + i * 98, 234, 86, i == 0) for i in range(4)) + ''.join(tile(66 + i * 98, 292, 86, i == 3) for i in range(4)) + ''.join(tile(126 + i * 78, 350, 66) for i in range(4))
house = 'M176,262 L256,192 L336,262 M196,246 V338 H316 V246 M238,338 V294 H274 V338'
def neon(p, w): return ''.join(f'<path d="{p}" fill="none" stroke="{c}" stroke-opacity="{o}" stroke-width="{w*k}" stroke-linecap="round" stroke-linejoin="round" {f}/>' for c, o, k, f in (('#ff7a1a', .55, 2.6, 'filter="url(#g)"'), ('#ff8a2a', 1, 1, ''), ('#ffe0b8', 1, .38, '')))
ICON = f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 512 512"><defs>
<linearGradient id="b" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#5a6672"/><stop offset=".08" stop-color="#2b343d"/><stop offset="1" stop-color="#1b2229"/></linearGradient>
<linearGradient id="s" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#1b2a35"/><stop offset="1" stop-color="#0a1219"/></linearGradient>
<filter id="g" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="9"/></filter></defs>
<path d="M226,420 H286 L294,470 H218 Z" fill="url(#b)"/><rect x="146" y="464" width="220" height="20" rx="9" fill="url(#b)"/>
<rect x="27" y="118" width="458" height="308" rx="24" fill="url(#b)" stroke="#11171d" stroke-width="3"/>
<rect x="46" y="138" width="420" height="266" rx="10" fill="url(#s)" stroke="#ff8a2a" stroke-opacity=".75" stroke-width="2.5"/>
<g>{T}</g><path d="M46,148 a10,10 0 0 1 10,-10 H270 L170,404 H46 Z" fill="#fff" opacity=".05"/>
<rect x="150" y="172" width="212" height="184" rx="30" fill="#0b141b" opacity=".62" filter="url(#g)"/>{neon(house, 13)}
<path d="M27,352 H86 q12,0 18,10 L128,404 H466 V404 V426 H51 a24,24 0 0 1 -24,-24 Z" fill="#232b33"/>
<image xlink:href="data:image/png;base64,{A}" x="42" y="362" width="56" height="58"/>
<rect x="244" y="412" width="24" height="5" rx="2.5" fill="#6fe3ea"/><rect x="438" y="412" width="16" height="5" rx="2.5" fill="#ff8a2a"/></svg>'''
def png(svg, out, w):
    subprocess.run(['rsvg-convert', '--unlimited', '-w', str(w), '-o', out], input=svg.encode(), check=True)
png(ICON, 'art/icon.png', 512)
R = 'android/app/src/main/res'
Image.open('art/icon.png').resize((192, 192), Image.LANCZOS).save(R + '/drawable/ic_launcher.png')
I = base64.b64encode(open('art/icon.png', 'rb').read()).decode()
B = f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 320 180"><rect width="320" height="180" fill="#101722"/>
<image xlink:href="data:image/png;base64,{I}" x="18" y="34" width="104" height="104"/><g font-family="Inter"><text x="134" y="90" font-size="26" font-weight="700" fill="#fff">TV Launcher</text><text x="135" y="114" font-size="16" fill="#f08a24">by Paker</text></g></svg>'''
png(B, R + '/drawable-xhdpi/banner.png', 320)
for l, n, t, f in (('pl', 'Launcher na telewizor', 'lekki ekran główny, tylko na telewizor (wersja testowa)', 'bez reklam · bez konta'), ('en', 'TV Launcher', 'a light home screen, for TVs only (test version)', 'no ads · no account')):
    S = f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 1200 320"><defs><linearGradient id="n" x1="0" x2="1"><stop offset="0" stop-color="#1d1a20"/><stop offset=".5" stop-color="#101a30"/><stop offset="1" stop-color="#18223d"/></linearGradient></defs>
<rect width="1200" height="320" fill="url(#n)"/><rect y="314" width="1200" height="6" fill="#ff6f0f"/><image xlink:href="data:image/png;base64,{I}" x="72" y="50" width="200" height="200"/>
<g font-family="Inter"><text x="332" y="131" font-size="54" font-weight="700" fill="#fff">{n} <tspan font-weight="500" fill="#ff8f35">by Paker</tspan></text><text x="332" y="184" font-size="30" fill="#c9d6e6">{t}</text><text x="332" y="232" font-size="20" fill="#8a99ad">{f} · <tspan font-weight="700" fill="#ffbe85">pakersoft.com</tspan></text></g></svg>'''
    png(S, f'.github/readme/baner-{l}.png', 1200)
# animacja na stronę i do Menedżera: światełko przechodzi po kafelkach, dom lekko pulsuje
import re
tiles = re.findall(r'<rect x="(\d+)" y="(\d+)" width="(\d+)" height="46"', T)
order, frames = [0, 1, 3, 4, 8, 12, 15, 14, 13, 9, 5], []
for n, k in enumerate(order):
    t2 = ''.join(tile(int(x), int(y), int(w), i == k) for i, (x, y, w) in enumerate(tiles))
    o = .35 + .45 * abs(1 - 2 * n / len(order))
    png(ICON.replace(T, t2).replace('stroke-opacity="0.55"', f'stroke-opacity="{o:.2f}"'), '/tmp/k.png', 256)
    frames.append(Image.open('/tmp/k.png').convert('RGBA').copy())
frames[0].save('art/icon-anim.webp', save_all=True, append_images=frames[1:], duration=170, loop=0, quality=80, method=6)
