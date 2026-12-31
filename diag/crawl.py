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
    links = []
    for tag in re.findall(r'<a\b[^>]*>', s):
        if 'movie__block' not in tag: continue
        h = re.search(r'href="([^"]+)"', tag)
        if h and html.unescape(h.group(1)) not in links: links.append(html.unescape(h.group(1)))
    if not links:   # the block may hold the link inside it
        for blk in re.findall(r'class="[^"]*movie__block[^"]*"(.{0,600})', s, re.S):
            h = re.search(r'href="([^"]+)"', blk)
            if h and html.unescape(h.group(1)) not in links: links.append(html.unescape(h.group(1)))
    if not links:
        i = s.find('movie__block'); print('SNIP', c, re.sub(r'\s+', ' ', s[max(0, i - 300):i + 500]))
    n = 0
    for l in links:
        if n >= per: break
        p = get(l)
        m = re.search(r'<a[^>]+class="[^"]*watch__btn[^"]*"[^>]+href="([^"]+)"', p) or re.search(r'href="([^"]+)"[^>]+class="[^"]*watch__btn', p)
        if not m:   # a series page: its first episode, then its watch button
            ep = re.search(r'<a[^>]+href="([^"]+)"[^>]*>[^<]*(?:<[^>]+>[^<]*){0,4}?(?:الحلقة|حلقة)', p)
            if ep:
                p2 = get(html.unescape(ep.group(1)))
                m = re.search(r'<a[^>]+class="[^"]*watch__btn[^"]*"[^>]+href="([^"]+)"', p2) or re.search(r'href="([^"]+)"[^>]+class="[^"]*watch__btn', p2)
                if not m: print('NOEPWATCH', ep.group(1), re.sub(r'\s+', ' ', p2[p2.find('watch'):p2.find('watch') + 300]))
            elif n == 0: print('NOWATCH', l, re.sub(r'\s+', ' ', p[p.find('<main'):p.find('<main') + 600]))
        if m:
            out.append(html.unescape(m.group(1))); n += 1
    print('CAT', c, 'len', len(s), 'links', len(links), 'taken', n, 'blocks', s.count('movie__block'))
json.dump(out, open('out/list.json', 'w'))
print('LIST', len(out))
for u in out: print('W', u)
