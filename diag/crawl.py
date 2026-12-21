# picks titles from MySeed sections and writes their watch pages to out/list.json
import urllib.request, re, html, json, sys
UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36'
def get(u):
    try:
        r = urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': UA, 'Accept-Language': 'ar,en;q=0.8'}), timeout=20)
        return r.read().decode('utf8', 'ignore')
    except Exception as e:
        return ''
B = 'https://myseed.sbs'
cats = ['/category/netflix/netflix-movies/', '/category/arabic-movies/', '/category/foreign-movies/', '/category/indian-movies/',
        '/category/netflix/netflix-series/', '/category/turkish-series/', '/category/arabic-series/', '/category/foreign-series/']
per = int(sys.argv[1]) if len(sys.argv) > 1 else 5
out = []
for c in cats:
    s = get(B + c)
    links = [html.unescape(h) for h in re.findall(r'<a[^>]+class="movie__block"[^>]+href="([^"]+)"', s)]
    if not links: links = [html.unescape(h) for h in re.findall(r'href="([^"]+)"[^>]+class="movie__block"', s)]
    n = 0
    for l in links:
        if n >= per: break
        p = get(l)
        m = re.search(r'<a[^>]+class="[^"]*watch__btn[^"]*"[^>]+href="([^"]+)"', p) or re.search(r'href="([^"]+)"[^>]+class="[^"]*watch__btn', p)
        if m:
            out.append(html.unescape(m.group(1))); n += 1
    print('CAT', c, 'len', len(s), 'links', len(links), 'taken', n, 'blocks', s.count('movie__block'))
json.dump(out, open('out/list.json', 'w'))
print('LIST', len(out))
for u in out: print('W', u)
