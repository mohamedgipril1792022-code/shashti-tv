# test only: MySeed's own quality switch (get__quality__servers), followed to the video file
import urllib.request, urllib.parse, re, json, http.cookiejar
UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36'
op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
def get(u, ref=None, rng=None, data=None, extra=None):
    h = {'User-Agent': UA, 'Accept-Language': 'ar,en;q=0.8'}
    if ref: h['Referer'] = ref
    if rng: h['Range'] = rng
    if extra: h.update(extra)
    try:
        r = op.open(urllib.request.Request(u, headers=h, data=data), timeout=25)
        return r.status, r.geturl(), dict(r.headers), r.read(600000 if not rng else 2048)
    except urllib.error.HTTPError as e:
        return e.code, u, dict(e.headers), e.read(3000)
    except Exception as e:
        return str(e), u, {}, b''
L = json.load(open('diag/list.json'))
out = open('out/res-page.txt', 'w')
st, fu, hd, b = get('https://myseed.sbs/wp-content/cache/autoptimize/js/autoptimize_e64f8accdcddee63e76ef37771d8a4f8.js', 'https://myseed.sbs/')
t = b.decode('utf8', 'ignore')
for m in list(re.finditer(r'ajax__url\s*[=(:]|function ajax__url', t))[:3]:
    out.write('AJURL %s\n' % re.sub(r'\s+', ' ', t[max(0, m.start() - 200):m.start() + 400]))
for w in [L[0], L[23]]:
    st, fu, hd, b = get(w, w); s = b.decode('utf8', 'ignore')
    for m in list(re.finditer(r'csrf__token|main__obj|object__info|psot_id', s))[:4]:
        out.write('OBJ %s\n' % re.sub(r'\s+', ' ', s[max(0, m.start() - 100):m.start() + 300]))
    pid = (re.search(r'data-post="(\d+)"', s) or [0, ''])[1]
    tok = (re.search(r'csrf__token["\']?\s*:\s*["\']([^"\']+)', s) or [0, ''])[1]
    out.write('#### %s pid=%s tok=%s\n' % (w, pid, tok[:12]))
    for q in ['720', '1080']:
        for url in ['https://myseed.sbs/get__quality__servers/']:
            data = urllib.parse.urlencode({'post_id': pid, 'quality': q, 'csrf_token': tok}).encode()
            st2, fu2, h2, b2 = get(url, w, data=data, extra={'X-Requested-With': 'XMLHttpRequest', 'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8', 'Origin': 'https://myseed.sbs'})
            body = b2.decode('utf8', 'ignore')
            try: js = json.loads(body)
            except Exception: js = {}
            out.write('Q%s %s -> %s keys=%s server=%s\n' % (q, url, st2, list(js.keys()), js.get('server')))
            links = [js['server']] if js.get('server') else []
            for lk in links[:1]:
                lk = lk if lk.startswith('http') else 'https://myseed.sbs' + lk
                st3, fu3, h3, b3 = get(lk, w); v = b3.decode('utf8', 'ignore')
                gw = re.findall(r'https?://[^"\'\s<>]*player-gateway[^"\'\s<>]*', v) + re.findall(r'https?://[^"\'\s<>]+\.mp4[^"\'\s<>]*', v)
                out.write('  VIDS %s %s gw=%s\n' % (st3, lk[:90], gw[:3]))
                for g in gw[:1]:
                    st4, fu4, h4, b4 = get(g.replace('&amp;', '&'), lk); g4 = b4.decode('utf8', 'ignore')
                    mp = re.findall(r'https?://[^"\'\s<>]+\.mp4[^"\'\s<>]*', g4)
                    out.write('  GW %s mp4=%s\n' % (st4, mp[:2]))
                    for mm in mp[:1]:
                        st5, fu5, h5, b5 = get(mm, g, rng='bytes=0-2047')
                        out.write('  FILE %s ct=%s cr=%s head=%r\n' % (st5, h5.get('Content-Type'), h5.get('Content-Range'), b5[:12]))
            if links: break
out.close(); print(open('out/res-page.txt').read()[:3000])
