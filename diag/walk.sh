set -u
O=out
UA="Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
python3 - "$UA" <<'PY' | sed 's/^/CRAWL: /'
import re,sys,urllib.request,html
UA=sys.argv[1]
def get(u,ref='https://krmzi.org/'):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':UA,'Referer':ref}),timeout=20)
        return r.geturl(), r.read().decode('utf8','ignore')
    except Exception as e: return u,'ERR '+str(e)
def links(s): return list(dict.fromkeys(html.unescape(h) for h in re.findall(r'href=["\']([^"\'#]+)["\']',s)))
u,s=get('https://krmzi.org/')
print('HOME qesen' , s.count('qesen'))
for m in re.findall(r'.{0,120}qesen.{0,160}',s)[:5]: print('HQ', m)
eps=[h for h in links(s) if '/episode/' in h][:6]
print('HOMEEPS', len(eps))
for ep in eps[:5]:
    u3,s3=get(ep)
    print('EP', u3[-60:], 'qesen', s3.count('qesen'), 'len', len(s3))
    for m in re.findall(r'.{0,100}qesen.{0,200}',s3)[:4]: print('  Q', m)
    for f in re.findall(r'<iframe[^>]+src=["\']([^"\']+)',s3): print('  IFRAME', f[:150])
    for h in links(s3):
        if re.search(r'watch|مشاهد|/play|server|qesen',h,re.I) and 'oembed' not in h: print('  LINK', h[:200])
for q in ['https://qesen.net/','https://www.qesen.net/']:
    u4,s4=get(q)
    t=re.search(r'<title[^>]*>(.*?)</title>',s4,re.S); print('QS', u4, t.group(1).strip()[:80] if t else '-', 'krmzi', s4.count('krmzi'))
    for m in re.findall(r'.{0,100}(?:krmz|قرمز).{0,100}',s4)[:4]: print('  K', m)
PY
