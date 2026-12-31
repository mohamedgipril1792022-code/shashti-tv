# test only: Shahid4u's search, as Sajo would read it
import urllib.request, urllib.parse, re, json, html as H
UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36'
def get(u):
    try:
        r = urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': UA, 'Accept-Language': 'ar,en;q=0.8'}), timeout=25)
        return r.status, r.geturl(), r.read().decode('utf8', 'ignore')
    except urllib.error.HTTPError as e:
        return e.code, u, e.read().decode('utf8', 'ignore')
    except Exception as e:
        return str(e), u, ''
out = open('out/res-page.txt', 'w')
st, fu, s = get('https://shiid4u.here/')
out.write('HOME %s %s len=%d title=%s\n' % (st, fu, len(s), (re.search(r'<title>(.*?)</title>', s, re.S) or [0, ''])[1][:80]))
for f in re.findall(r'<form[^>]*>.*?</form>', s, re.S)[:4]:
    out.write('FORM %s\n' % re.sub(r'\s+', ' ', f)[:500])
for q in ['الفرنساوي', 'batman', 'قيامة عثمان', 'ورود وذنوب']:
    for path in ['/?s=', '/search?s=', '/search/', '/?search=']:
        u = 'https://shiid4u.here' + path + urllib.parse.quote(q)
        st, fu, b = get(u)
        links = re.findall(r'<a[^>]+href="(https?://[^"]+)"[^>]*>', b)
        imgs = len(re.findall(r'<img', b))
        out.write('SEARCH %s %s -> %s %s len=%d a=%d img=%d title=%s\n' % (path, q, st, fu[-80:], len(b), len(links), imgs, (re.search(r'<title>(.*?)</title>', b, re.S) or [0, ''])[1][:60]))
        if q == 'الفرنساوي' and len(b) > 1000:
            i = b.find('الفرنساوي', b.find('<body'))
            out.write('  SNIP %s\n' % re.sub(r'\s+', ' ', b[max(0, i - 1200):i + 800]))
out.close(); print(open('out/res-page.txt').read()[:4000])
