# test only: what MySeed's quality links (d.arabseed.top, frdl) lead to
import urllib.request, re, json, html, base64, http.cookiejar
UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36'
cj = http.cookiejar.CookieJar(); op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def get(u, ref=None, rng=None, data=None):
    h = {'User-Agent': UA, 'Accept-Language': 'ar,en;q=0.8'}
    if ref: h['Referer'] = ref
    if rng: h['Range'] = rng
    try:
        r = op.open(urllib.request.Request(u, headers=h, data=data), timeout=25)
        return r.status, r.geturl(), dict(r.headers), r.read(400000 if not rng else 4096)
    except Exception as e:
        return str(e), u, {}, b''
L = json.load(open('diag/list.json'))
out = open('out/res-page.txt', 'w')
for w in [L[0], L[23]]:
    d = re.sub(r'/watch/?$', '/download/', w)
    st, fu, hd, b = get(d, w); s = b.decode('utf8', 'ignore')
    links = re.findall(r'/l/([A-Za-z0-9+/=_-]{12,})', s)
    for bb in links[:2]:
        dec = base64.urlsafe_b64decode(bb + '=' * (-len(bb) % 4)).decode()
        for ref in [d, 'https://myseed.sbs/']:
            st, fu, hd, body = get(dec, ref)
            out.write('==== %s ref=%s -> %s %s %s\n%s\n' % (dec, ref, st, fu, {k: v for k, v in hd.items() if k.lower() in ('content-type', 'content-length', 'location', 'set-cookie', 'refresh')}, body.decode('utf8', 'ignore')[:3000]))
        # the myseed /l/ redirect itself
        st, fu, hd, body = get('https://myseed.sbs/l/' + bb, d)
        out.write('==== MYSEED-L %s -> %s %s\n%s\n' % (bb[:20], st, fu, body.decode('utf8', 'ignore')[:1500]))
        # any file-looking address inside the landing page, tried with a Range
        for cand in set(re.findall(r'https?://[^"\'<>\s]+', body.decode('utf8', 'ignore')))[:0] if False else []:
            pass
out.close(); print(open('out/res-page.txt').read()[:4000])
