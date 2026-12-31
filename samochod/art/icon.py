#!/usr/bin/env python3
"""Ikona, animacja i banery README z jednego rysunku SVG (rsvg-convert, Pillow)."""
import base64, os, subprocess
from PIL import Image
os.chdir(os.path.dirname(os.path.abspath(__file__)) + '/..')
A = base64.b64encode(open('art/reka.png', 'rb').read()).decode()
W = '<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" '
def neon(p, w, o=.55): return ''.join(f'<path d="{p}" fill="none" stroke="{c}" stroke-opacity="{a}" stroke-width="{w*k}" stroke-linecap="round" stroke-linejoin="round" {f}/>' for c, a, k, f in (('#ff7a1a', o, 2.6, 'filter="url(#g)"'), ('#ff8a2a', 1, 1, ''), ('#ffe0b8', 1, .38, '')))
def car(t=.62, o=.55, bars=(34, 60, 44, 72, 38)):
    """Ekran radia: po lewej mapa z trasą i autem, po prawej odtwarzacz. t: miejsce auta na trasie."""
    pts = [(84, 356), (112, 300), (166, 286), (196, 226), (178, 176)]
    seg = t * 4; i = min(3, int(seg)); f = seg - i
    x = pts[i][0] + (pts[i+1][0] - pts[i][0]) * f; y = pts[i][1] + (pts[i+1][1] - pts[i][1]) * f
    eq = ''.join(f'<rect x="{306 + k*28}" y="{360 - h*.62:.0f}" width="16" height="{h*.62:.0f}" rx="4" fill="#4fd0d8"/>' for k, h in enumerate(bars))
    return W + f'''viewBox="0 0 512 512"><defs>
<linearGradient id="b" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#5a6672"/><stop offset=".08" stop-color="#2b343d"/><stop offset="1" stop-color="#1b2229"/></linearGradient>
<linearGradient id="s" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#1b2a35"/><stop offset="1" stop-color="#0a1219"/></linearGradient>
<filter id="g" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="9"/></filter></defs>
<rect x="27" y="104" width="458" height="340" rx="34" fill="url(#b)" stroke="#11171d" stroke-width="3"/>
<rect x="46" y="126" width="420" height="256" rx="14" fill="url(#s)" stroke="#ff8a2a" stroke-opacity=".75" stroke-width="2.5"/>
<rect x="58" y="138" width="190" height="232" rx="10" fill="#16303a"/><g stroke="#2f5a66" stroke-width="7" fill="none"><path d="M58,214 L248,166 M58,318 L248,330 M128,138 L142,370 M218,138 L232,370"/></g>
{neon('M84,356 L112,300 L166,286 L196,226 L178,176', 13, o)}<circle cx="{x:.1f}" cy="{y:.1f}" r="17" fill="#0b141b"/><circle cx="{x:.1f}" cy="{y:.1f}" r="12" fill="#6fe3ea"/>
<rect x="253" y="138" width="6" height="232" rx="3" fill="#ff8a2a"/>
<rect x="264" y="138" width="190" height="232" rx="10" fill="#101c25"/>{neon('M336,176 L390,212 L336,248 Z', 13, o)}{eq}
<circle cx="256" cy="413" r="19" fill="#141b21" stroke="#4a5661" stroke-width="3"/><rect x="254" y="397" width="4" height="11" rx="2" fill="#ff8a2a"/>
<image xlink:href="data:image/png;base64,{A}" x="50" y="386" width="50" height="52"/><rect x="330" y="410" width="28" height="6" rx="3" fill="#6fe3ea"/><rect x="418" y="410" width="22" height="6" rx="3" fill="#ff8a2a"/></svg>'''
def png(svg, out, w): subprocess.run(['rsvg-convert', '--unlimited', '-w', str(w), '-o', out], input=svg.encode(), check=True)
png(car(), 'art/icon.png', 512)
R = 'android/app/src/main/res/drawable/'
# ikona adaptacyjna: rysunek mieści się w bezpiecznym środku 66/108
c = Image.new('RGBA', (432, 432)); i = Image.open('art/icon.png').resize((292, 292), Image.LANCZOS); c.alpha_composite(i, (70, 66)); c.save(R + 'ic_front.png', optimize=True)
I = base64.b64encode(open('art/icon.png', 'rb').read()).decode()
for l, n, t, f in (('pl', 'Launcher do samochodu', 'dwie aplikacje obok siebie jednym dotknięciem', 'radio z Androidem · za darmo · bez konta'), ('en', 'Car Launcher', 'two apps side by side with one tap', 'Android car radios · free · no account')):
    png(W + f'''viewBox="0 0 1200 320"><defs><linearGradient id="n" x1="0" x2="1"><stop offset="0" stop-color="#1d1a20"/><stop offset=".5" stop-color="#101a30"/><stop offset="1" stop-color="#18223d"/></linearGradient></defs>
<rect width="1200" height="320" fill="url(#n)"/><rect y="314" width="1200" height="6" fill="#ff6f0f"/><image xlink:href="data:image/png;base64,{I}" x="72" y="50" width="200" height="200"/>
<g font-family="Inter"><text x="332" y="131" font-size="50" font-weight="700" fill="#fff">{n} <tspan font-weight="500" fill="#ff8f35">by Paker</tspan></text><text x="332" y="184" font-size="30" fill="#c9d6e6">{t}</text><text x="332" y="232" font-size="20" fill="#8a99ad">{f} · <tspan font-weight="700" fill="#ffbe85">pakersoft.com</tspan></text></g></svg>''', f'.github/readme/baner-{l}.png', 1200)
frames = []
B = [(34, 60, 44, 72, 38), (58, 36, 70, 40, 62), (44, 72, 32, 58, 50), (70, 46, 60, 34, 68)]
for n in range(12):
    png(car(n / 11, .35 + .45 * abs(1 - n / 6), B[n % 4]), '/tmp/k.png', 256); frames.append(Image.open('/tmp/k.png').convert('RGBA').copy())
frames[0].save('art/icon-anim.webp', save_all=True, append_images=frames[1:], duration=170, loop=0, quality=80, method=6)
