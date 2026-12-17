set -u
O=out
UA="Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
python3 - "$UA" <<'PY' | sed 's/^/CRAWL: /'
import re,sys,urllib.request,html,urllib.parse
UA=sys.argv[1]
def get(u):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':UA}),timeout=25)
        return r.geturl(), r.status, r.read().decode('utf8','ignore')
    except Exception as e: return u,0,'ERR '+str(e)[:200]
def host(u): return urllib.parse.urlparse(u).hostname or ''
def show(u):
    fu,st,s=get(u)
    t=re.search(r'<title[^>]*>(.*?)</title>',s,re.S)
    print('PAGE',u,'->',fu,st,len(s),'TITLE',html.unescape(t.group(1)).strip()[:90] if t else '-')
    if s.startswith('ERR'): print('  ',s); return fu,s
    hs={}
    for a in re.findall(r'(?:src|href|data-src)=["\'](https?:)?//([^/"\'?#]+)',s): hs[a[1]]=hs.get(a[1],0)+1
    for k,v in sorted(hs.items(),key=lambda x:-x[1])[:40]: print('  HOST',k,v)
    for f in re.findall(r'<script[^>]+src=["\']([^"\']+)',s)[:40]: print('  SCRIPT',f[:160])
    for f in re.findall(r'<iframe[^>]+src=["\']([^"\']+)',s)[:10]: print('  IFRAME',f[:160])
    for m in re.findall(r'(?:window\.open|location\.href\s*=|popunder|pop_under|adsby|googletag|propeller|adsterra|monetag|exoclick|clickadu|hilltop|onclicka|popads)',s,re.I)[:30]: print('  ADWORD',m)
    return fu,s
fu,s=show('https://shiid4u.here/')
links=[h for h in dict.fromkeys(html.unescape(x) for x in re.findall(r'href=["\']([^"\'#]+)["\']',s)) if host(urllib.parse.urljoin(fu,h))==host(fu)]
print('LINKS',len(links)); [print('  L',l[:150]) for l in links[:30]]
cand=[l for l in links if re.search(r'watch|movie|film|episode|series|%d9|/\d',l,re.I)]
for l in cand[:2]: show(urllib.parse.urljoin(fu,l))
PY
