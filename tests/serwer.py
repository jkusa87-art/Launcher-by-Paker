#!/usr/bin/env python3
"""Udawane wydanie do próby aktualizacji: serwer.py plik.apk wersja. Odpowiada tak jak GitHub."""
import hashlib, sys
from http.server import BaseHTTPRequestHandler, HTTPServer
apk = open(sys.argv[1], 'rb').read(); v = sys.argv[2]
class H(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == '/releases/latest':
            self.send_response(302); self.send_header('Location', f'http://10.0.2.2:8099/releases/tag/v{v}'); self.send_header('Content-Length', '0'); self.end_headers(); return
        d = {f'/releases/download/v{v}/Launcher-Android.apk': apk, f'/releases/download/v{v}/SHA256SUMS.txt': (hashlib.sha256(apk).hexdigest() + '  Launcher-Android.apk\n').encode()}.get(self.path)
        self.send_response(200 if d else 404); self.send_header('Content-Length', str(len(d or b''))); self.end_headers(); self.wfile.write(d or b'')
HTTPServer(('0.0.0.0', 8099), H).serve_forever()
