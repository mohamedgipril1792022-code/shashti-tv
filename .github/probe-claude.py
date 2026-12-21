# test only: how MySeed's watch page switches quality
import urllib.request, re, json, http.cookiejar
UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36'
op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
def get(u, ref=None, rng=None):
    h = {'User-Agent': UA, 'Accept-Language': 'ar,en;q=0.8'}
    if ref: h['Referer'] = ref
    if rng: h['Range'] = rng
    try:
        r = op.open(urllib.request.Request(u, headers=h), timeout=25)
        return r.status, r.geturl(), dict(r.headers), r.read(600000 if not rng else 4096)
    except Exception as e:
        return str(e), u, {}, b''
L = json.load(open('diag/list.json'))
out = open('out/res-page.txt', 'w')
for w in [L[0]]:
    st, fu, hd, b = get(w, w); s = b.decode('utf8', 'ignore')
    out.write('#### WATCH %s %s len %d\n' % (w, st, len(s)))
    seen = []
    for m in re.finditer(r'data-quality|vids\.php|quality|gateway|\.mp4|data-src|data-url|data-link|data-server', s):
        k = m.start()
        if any(abs(k - x) < 500 for x in seen): continue
        seen.append(k)
        out.write('SN %s\n' % re.sub(r'\s+', ' ', s[max(0, k - 400):k + 500]))
        if len(seen) > 14: break
    # the third-party/js files the page loads, for the quality script
    for m in list(re.finditer(r'admin-ajax|wp-json|ajaxurl|qualities__list', s))[:8]:
        out.write('AJ %s\n' % re.sub(r'\s+', ' ', s[max(0, m.start() - 300):m.start() + 400]))
    js = [x for x in re.findall(r'<script[^>]+src="([^"]+)"', s) if 'myseed' in x]
    out.write('JS %s\n' % js)
    for j in js:
        if True:
            st2, fu2, h2, b2 = get(j, w); t = b2.decode('utf8', 'ignore')
            for m in list(re.finditer(r'qualities__list|data-quality|data-qu\b|getServers|admin-ajax|ajaxurl|watch_servers|servers__list', t))[:12]:
                out.write('JSN %s: %s\n' % (j[-60:], re.sub(r'\s+', ' ', t[max(0, m.start() - 300):m.start() + 400])))
out.close(); print(open('out/res-page.txt').read()[:2000])
