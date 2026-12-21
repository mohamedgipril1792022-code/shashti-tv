set -u
O=out
python3 - <<'PY' | sed 's/^/PROBE: /'
import urllib.request,re,html
UA='Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36'
def get(u):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':UA,'Accept-Language':'ar,en;q=0.8'}),timeout=20)
        return r.geturl(),r.status,r.read().decode('utf8','ignore')
    except urllib.error.HTTPError as e: return u,e.code,e.read().decode('utf8','ignore')[:3000]
    except Exception as e: return u,0,str(e)
for u in ['https://myseed.tv/','https://myseed.sbs/','https://myseed.tv/category/netflix/netflix-movies/','https://myseed.sbs/category/netflix/netflix-movies/']:
    fu,st,s=get(u); t=re.search(r'<title[^>]*>(.*?)</title>',s,re.S)
    print(u,'->',fu,st,len(s),'TITLE',html.unescape(t.group(1)).strip()[:70] if t else '-','blocks',s.count('movie__block'),'cf' if 'Just a moment' in s else '')
PY
ls $O
