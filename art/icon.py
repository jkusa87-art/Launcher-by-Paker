#!/usr/bin/env python3
"""Ikona, baner Android TV i banery README z jednego rysunku SVG (rsvg-convert, Pillow).
Jasny ekran z domem (telewizor, samochód) i telefon ze znakiem Start; kolory z palety Paker (STANDARD.md)."""
import base64, os, subprocess
from PIL import Image
os.chdir(os.path.dirname(os.path.abspath(__file__)) + '/..')
OR, INK = '#f97316', '#101828'
TILES = [(60, 104), (152, 104), (244, 104), (336, 104), (60, 172), (60, 240), (152, 308), (244, 308), (60, 308)]
COL = ['#bfdbfe', '#fde68a', '#bbf7d0', '#fbcfe8', '#ddd6fe', '#a5f3fc', '#bbf7d0', '#bfdbfe', '#fecaca']
def tile(i, hot): x, y = TILES[i]; return f'<rect x="{x}" y="{y}" width="80" height="56" rx="13" fill="{OR if hot else COL[i]}"/>'
def icon(hot=-1, k=1.0):
    """hot: podświetlony kafelek, k: wielkość domu"""
    t = ''.join(tile(i, i == hot) for i in range(len(TILES)))
    start = ''.join(f'<rect x="{x}" y="{y}" width="33" height="33" rx="8" fill="{c}"/>' for x, y, c in ((368, 262, OR), (409, 262, OR), (368, 303, OR), (409, 303, INK)))
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512"><defs>
<linearGradient id="r" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffffff"/><stop offset="1" stop-color="#cbd5e6"/></linearGradient>
<linearGradient id="s" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff1e4"/><stop offset=".5" stop-color="#f6f7fa"/><stop offset="1" stop-color="#dbe8fa"/></linearGradient>
<linearGradient id="h" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fb923c"/><stop offset="1" stop-color="#ea580c"/></linearGradient>
<filter id="c" x="-30%" y="-30%" width="160%" height="170%"><feDropShadow dx="0" dy="7" stdDeviation="8" flood-color="#1e293b" flood-opacity=".3"/></filter></defs>
<path d="M196,404 H284 L294,458 H186 Z" fill="#b6c2d6"/><rect x="128" y="450" width="224" height="22" rx="11" fill="#94a3bd"/>
<rect x="22" y="66" width="436" height="344" rx="36" fill="url(#r)" stroke="#7c8ca8" stroke-width="5"/>
<rect x="44" y="88" width="392" height="300" rx="20" fill="url(#s)" stroke="#b6c2d6" stroke-width="3"/>{t}
<g transform="translate(240 236) scale({k}) translate(-240 -236)" filter="url(#c)"><path d="M240,142 L146,226 a8,8 0 0 0 5,14 H172 V312 a14,14 0 0 0 14,14 H294 a14,14 0 0 0 14,-14 V240 H329 a8,8 0 0 0 5,-14 Z" fill="url(#h)" stroke="#fff" stroke-width="8" stroke-linejoin="round"/>
<path d="M218,326 V276 a10,10 0 0 1 10,-10 H252 a10,10 0 0 1 10,10 V326 Z" fill="#fff"/></g>
<g filter="url(#c)"><rect x="330" y="176" width="150" height="282" rx="30" fill="{INK}" stroke="#dbe3ef" stroke-width="5"/><rect x="341" y="187" width="128" height="260" rx="21" fill="#fff"/></g><rect x="385" y="198" width="40" height="9" rx="4.5" fill="{INK}"/>{start}
<rect x="360" y="402" width="90" height="26" rx="13" fill="#e1e6ee"/><circle cx="374" cy="415" r="6" fill="{OR}"/></svg>'''
def png(svg, out, w):
    subprocess.run(['rsvg-convert', '--unlimited', '-w', str(w), '-o', out], input=svg.encode(), check=True)
png(icon(), 'art/icon.png', 512)
R = 'android/app/src/main/res'
Image.open('art/icon.png').resize((192, 192), Image.LANCZOS).save(R + '/drawable/ic_launcher.png')
I = base64.b64encode(open('art/icon.png', 'rb').read()).decode()
B = f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 320 180"><rect width="320" height="180" fill="#f6f7fa"/>
<image xlink:href="data:image/png;base64,{I}" x="16" y="32" width="116" height="116"/><g font-family="Inter"><text x="146" y="90" font-size="33" font-weight="700" fill="{INK}">Launcher</text><text x="147" y="116" font-size="18" font-weight="600" fill="#9a3412">by Paker</text></g></svg>'''
png(B, R + '/drawable-xhdpi/banner.png', 320)
for l, t, f in (('pl', 'jeden ekran główny: telefon, telewizor, samochód (wersja testowa)', 'bez konta · sześć motywów'), ('en', 'one home screen: phone, TV and car (test version)', 'no account · six themes')):
    S = f'''<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 1200 320"><defs><linearGradient id="n" x1="0" x2="1" y2=".4"><stop offset="0" stop-color="#ffe4cc"/><stop offset=".5" stop-color="#f6f7fa"/><stop offset="1" stop-color="#d3e3f8"/></linearGradient></defs>
<rect width="1200" height="320" fill="url(#n)"/><rect y="314" width="1200" height="6" fill="{OR}"/><image xlink:href="data:image/png;base64,{I}" x="56" y="40" width="236" height="236"/>
<g font-family="Inter"><text x="332" y="131" font-size="54" font-weight="700" fill="{INK}">Launcher <tspan font-weight="500" fill="#9a3412">by Paker</tspan></text><text x="332" y="184" font-size="26" fill="#4b5870">{t}</text><text x="332" y="232" font-size="20" fill="#4b5870">{f} · <tspan font-weight="700" fill="#9a3412">pakersoft.com</tspan></text></g></svg>'''
    png(S, f'.github/readme/baner-{l}.png', 1200)
# animacja na stronę, do Menedżera i do programu: światełko obiega kafelki, dom lekko rośnie i maleje
order, frames = [0, 1, 2, 3, 7, 6, 8, 5, 4], []
for n, i in enumerate(order):
    png(icon(i, 1 + .05 * abs(1 - 2 * n / len(order))), '/tmp/k.png', 256); frames.append(Image.open('/tmp/k.png').convert('RGBA').copy())
frames[0].save('art/icon-anim.webp', save_all=True, append_images=frames[1:], duration=170, loop=0, quality=84, method=6)
