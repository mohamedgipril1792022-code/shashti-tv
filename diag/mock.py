# A stand-in for a big site section (1000 films, 40 a page) so the walk can scroll a whole section
import http.server, re, struct, zlib
def png(w=60, h=90):
    raw = b''.join(b'\x00' + bytes([200, 60, 60]) * w for _ in range(h))
    def ch(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    return b'\x89PNG\r\n\x1a\n' + ch(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + ch(b'IDAT', zlib.compress(raw)) + ch(b'IEND', b'')
PNG = png()
class H(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        p = self.path
        m2 = re.match(r'^/ep-(\d+)/(watch/)?$', p)
        if m2:
            body = ('<html><head><title>مسلسل تجربة الحلقة %s</title></head><body>' % m2.group(1)) + ('<video src="http://10.0.2.2:8000/v.mp4" autoplay muted playsinline></video>' if m2.group(2) else '<h1>مسلسل تجربة الحلقة %s</h1>' % m2.group(1)) + '</body></html>'
            self.send_response(200); self.send_header('Content-Type', 'text/html; charset=utf-8'); self.end_headers(); self.wfile.write(body.encode()); return
        if p == '/long.mp4':   # a 10-minute film with Range, for the remote-key test
            b = open('out/long.mp4', 'rb').read(); rg = self.headers.get('Range'); st, en = 0, len(b) - 1
            if rg:
                import re as _r; m = _r.match(r'bytes=(\d*)-(\d*)', rg)
                if m and m.group(1): st = int(m.group(1))
                if m and m.group(2): en = min(en, int(m.group(2)))
                self.send_response(206); self.send_header('Content-Range', 'bytes %d-%d/%d' % (st, en, len(b)))
            else: self.send_response(200)
            self.send_header('Content-Type', 'video/mp4'); self.send_header('Accept-Ranges', 'bytes'); self.send_header('Content-Length', str(en - st + 1)); self.end_headers()
            try: self.wfile.write(b[st:en + 1])
            except Exception: pass
            return
        if p == '/v.mp4':
            b = open('web/selftest.mp4', 'rb').read()
            self.send_response(200); self.send_header('Content-Type', 'video/mp4'); self.send_header('Content-Length', str(len(b))); self.end_headers(); self.wfile.write(b); return
        if p == '/hls/index.m3u8':
            body = '#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n' + ''.join('#EXTINF:4.0,\nseg%d.ts\n' % i for i in range(12)) + '#EXT-X-ENDLIST\n'
            self.send_response(200); self.send_header('Content-Type', 'application/vnd.apple.mpegurl'); self.end_headers(); self.wfile.write(body.encode()); return
        if p == '/hls/slow.m3u8':
            body = '#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n' + ''.join('#EXTINF:4.0,\nslow%d.ts\n' % i for i in range(300)) + '#EXT-X-ENDLIST\n'
            self.send_response(200); self.send_header('Content-Type', 'application/vnd.apple.mpegurl'); self.end_headers(); self.wfile.write(body.encode()); return
        if p.startswith('/hls/slow'):
            import time; time.sleep(0.3)
            b = bytes(188 * 600)
            self.send_response(200); self.send_header('Content-Type', 'video/mp2t'); self.end_headers(); self.wfile.write(b); return
        if p.startswith('/hls/seg'):
            b = bytes(188 * 600)
            self.send_response(200); self.send_header('Content-Type', 'video/mp2t'); self.end_headers(); self.wfile.write(b); return
        if p == '/list.json':
            import os
            f = 'out/list.json' if os.path.exists('out/list.json') else 'diag/list.json'
            b = open(f, 'rb').read()
            self.send_response(200); self.send_header('Content-Type', 'application/json'); self.end_headers(); self.wfile.write(b); return
        if p.startswith('/img/'):
            self.send_response(200); self.send_header('Content-Type', 'image/png'); self.end_headers(); self.wfile.write(PNG); return
        m = re.match(r'^/category/test/(?:page/(\d+)/)?$', p)
        if not m: self.send_response(404); self.end_headers(); return
        n = int(m.group(1) or 1)
        if n > 25: self.send_response(404); self.end_headers(); return
        items = ''.join('<a class="movie__block" href="http://10.0.2.2:8000/film-%d/" title="فيلم تجربة %d %s"><img src="http://10.0.2.2:8000/img/%d.png"></a>\n' % (k, k, ('' if k % 9 == 0 else str(2020 + (k * 5) % 7)), k) for k in range((n - 1) * 40 + 1, n * 40 + 1))
        body = ('<html><head><title>قسم تجربة</title></head><body>' + ('<p>padding</p>' * 30) + items + '</body></html>').encode()
        self.send_response(200); self.send_header('Content-Type', 'text/html; charset=utf-8'); self.end_headers(); self.wfile.write(body)
http.server.ThreadingHTTPServer(('0.0.0.0', 8000), H).serve_forever()
