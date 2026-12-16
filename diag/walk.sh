set -u
O=out
UA="Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
shot(){ adb exec-out screencap -p > $O/$1.png; timeout 20 adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
pic(){ adb exec-out screencap -p > $O/$1.png; echo "pic $1"; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | cut -c1-900 | sed "s/^/$2: /"; echo; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
st(){ adb shell am force-stop com.shashti.tv; sleep 1; timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "$1" >/dev/null; }
# ---- crawl Qirmizi: series list -> a series -> an episode -> what the episode page links to
python3 - "$UA" > $O/crawl.txt <<'PY'
import re,sys,urllib.request,html
UA=sys.argv[1]
def get(u):
    r=urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':UA,'Referer':'https://krmzi.org/'}),timeout=20)
    return r.geturl(), r.read().decode('utf8','ignore')
def links(s): return list(dict.fromkeys(html.unescape(h) for h in re.findall(r'href=["\']([^"\'#]+)["\']',s)))
u,s=get('https://krmzi.org/series-list/')
ser=[h for h in links(s) if 'krmzi.org/series/' in h or '/series/' in h]
print('SERIES', len(ser), ser[:5])
ep=None
for sr in ser[:4]:
    u2,s2=get(sr)
    eps=[h for h in links(s2) if re.search(r'episode|%d8%a7%d9%84%d8%ad%d9%84%d9%82%d8%a9|الحلقة',h,re.I)]
    print('SERIESPAGE', sr, 'eps', len(eps), eps[:3])
    if eps: ep=eps[0]; break
if ep:
    u3,s3=get(ep)
    t=re.search(r'<title[^>]*>(.*?)</title>',s3,re.S)
    print('EPISODE', u3, 'TITLE', html.unescape(t.group(1)).strip()[:100] if t else '-')
    og=re.search(r'og:image["\'][^>]*content=["\']([^"\']+)',s3); print('OGIMG', og.group(1)[:150] if og else '-')
    for h in links(s3):
        if re.search(r'qesen|watch|مشاهد|player|embed|server',h,re.I): print('EPLINK', h[:200])
    for f in re.findall(r'<iframe[^>]+src=["\']([^"\']+)',s3): print('IFRAME', f[:200])
    for f in re.findall(r'(?:data-(?:src|url|link|embed|watch)|action)=["\']([^"\']+)',s3)[:15]: print('DATA', f[:200])
    for m in re.findall(r'<(?:a|button|form)[^>]*>[^<]{0,40}(?:مشاهد|شاهد)[^<]{0,40}<',s3)[:8]: print('BTN', m[:200])
    open('/tmp/ep.url','w').write(ep)
PY
cat $O/crawl.txt | sed 's/^/CRAWL: /'
EP=$(cat /tmp/ep.url 2>/dev/null || echo https://krmzi.org/)
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
# ---- the player question
adb logcat -c; st "https://krmzi.org/#sajoask"; sleep 30; shot q1-ask; txt q1-ask ASK
adb logcat -d | grep -E "play ask|SajoV2" | tail -3 | sed 's/^/ASKLOG: /'
# ---- a real Qirmizi episode page in the site's player (Down to the second button, OK)
k 22 1; k 23 12; shot k2-ep; txt k2-ep EP
adb logcat -d | grep -E "sajo-cw|play page|MAINT|sajo-key: k=|PAGE|qesen" | tail -12 | sed 's/^/EPLOG: /'
adb logcat -c; st "$EP#sajoask"; sleep 28; k 22 1; k 23 15; shot k3-ep; txt k3-ep EP2
adb logcat -d | grep -E "sajo-cw|play page|MAINT|qesen|onPageFinished|DONE" | tail -14 | sed 's/^/EP2LOG: /'
ls $O
