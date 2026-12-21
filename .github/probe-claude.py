# what MySeed's download pages hold now (qualities and their server links), for the player's quality list
import urllib.request, re, json, html, base64, sys
UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36'
def get(u, ref=None):
    h = {'User-Agent': UA, 'Accept-Language': 'ar,en;q=0.8'}
    if ref: h['Referer'] = ref
    try:
        r = urllib.request.urlopen(urllib.request.Request(u, headers=h), timeout=20)
        return r.status, r.geturl(), r.read().decode('utf8', 'ignore')
    except Exception as e:
        return str(e), u, ''
L = json.load(open('diag/list.json'))
pick = [L[0], L[5], L[23], L[30]]
out = open('out/res-page.txt', 'w')
for w in pick:
    d = re.sub(r'/watch/?$', '/download/', w)
    st, fu, s = get(d, w)
    out.write('==== %s %s %s len %d\n' % (d, st, fu, len(s)))
    out.write('count تحميل %d /l/ %d data-quality %d\n' % (s.count('تحميل'), s.count('/l/'), s.count('data-quality')))
    for m in re.finditer(r'(\d{3,4})\s*p', s):
        pass
    out.write('Ps %s\n' % sorted(set(re.findall(r'\b(2160|1440|1080|720|576|480|360|240)p\b', s))))
    i = s.find('تحميل'); 
    body = s[s.find('<main') if '<main' in s else 0:]
    for k in [m.start() for m in re.finditer('1080|720|480', body)][:6]:
        out.write('SNIP %s\n' % re.sub(r'\s+', ' ', body[max(0, k - 250):k + 350]))
    hosts = {}
    for h in re.findall(r'href="([^"]+)"', s):
        h = html.unescape(h); hh = re.sub(r'^https?://([^/]+).*', r'\1', h)
        hosts[hh] = hosts.get(hh, 0) + 1
    out.write('HOSTS %s\n' % json.dumps(hosts, ensure_ascii=False)[:1500])
    for k in [m.start() for m in re.finditer('/l/', s)][:4] + [m.start() for m in re.finditer('data-quality', s)][:3]:
        out.write('LSNIP %s\n' % re.sub(r'\s+', ' ', s[max(0, k - 450):k + 150]))
    for b in re.findall(r'/l/([A-Za-z0-9+/=_-]{12,})', s)[:3]:
        try:
            dec = base64.urlsafe_b64decode(b + '=' * (-len(b) % 4)).decode('utf8', 'ignore')
            for ref in [d, None]:
                try:
                    h = {'User-Agent': UA, 'Range': 'bytes=0-2047'}
                    if ref: h['Referer'] = ref
                    r = urllib.request.urlopen(urllib.request.Request(dec, headers=h), timeout=20)
                    bb = r.read(2048)
                    out.write('FETCH %s ref=%s -> %s %s ct=%s len=%s head=%r\n' % (dec, bool(ref), r.status, r.geturl(), r.headers.get('Content-Type'), r.headers.get('Content-Range') or r.headers.get('Content-Length'), bb[:16]))
                except Exception as e: out.write('FETCH %s ref=%s ERR %s\n' % (dec, bool(ref), e))
        except Exception as e: out.write('DEC? %s\n' % e)
    for b in re.findall(r'/l/([A-Za-z0-9+/=_-]{12,})', s)[:12]:
        try: out.write('L %s\n' % base64.urlsafe_b64decode(b + '=' * (-len(b) % 4)).decode('utf8', 'ignore')[:200])
        except Exception as e: out.write('L? %s\n' % b[:60])
    # the watch page's own quality switch
    st2, fu2, s2 = get(w, w)
    out.write('WATCH qual-words %s\n' % sorted(set(re.findall(r'\b(2160|1440|1080|720|576|480|360|240)p?\b', s2)))[:20])
    for k in [m.start() for m in re.finditer(r'1080|720|quality|جود', s2)][:5]:
        out.write('WSNIP %s\n' % re.sub(r'\s+', ' ', s2[max(0, k - 200):k + 300]))
out.close(); print(open('out/res-page.txt').read()[:3000])
