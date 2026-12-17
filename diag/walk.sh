set -u
O=out
UA="Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
shot(){ adb exec-out screencap -p > $O/$1.png; timeout 20 adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | cut -c1-700 | sed "s/^/$2: /"; echo; }
tapt(){ b=$(grep -o "text=\"$2\"[^>]*bounds=\"[^\"]*\"" $O/$1.xml | head -1 | grep -o 'bounds="[^"]*"' | tr -dc '0-9,[]' | tr '[]' ' ,'); set -- $(echo $b | tr ',' ' '); [ $# -ge 4 ] && { adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); echo "tap $1 $2 $3 $4"; } || echo "tap: not found"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
st(){ adb shell am force-stop com.shashti.tv; sleep 1; timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "$1" >/dev/null; }
top(){ adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -1 | sed "s/^/$1: /"; }
python3 - "$UA" > $O/crawl.txt <<'PY'
import re,sys,urllib.request,html,urllib.parse
UA=sys.argv[1]
def get(u):
    r=urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':UA}),timeout=25); return r.geturl(), r.read().decode('utf8','ignore')
fu,s=get('https://shiid4u.here/')
eps=[urllib.parse.urljoin(fu,html.unescape(h)) for h in re.findall(r'href=["\']([^"\'#]+/episode/[^"\'#]+)["\']',s)]
ep=eps[0]; print('EP',ep)
u2,s2=get(ep)
for h in dict.fromkeys(html.unescape(x) for x in re.findall(r'href=["\']([^"\'#]+)["\']',s2)):
    if re.search(r'watch|play|server|download|مشاهد',h,re.I): print('WL',h[:200])
for m in re.findall(r'<(?:a|button)[^>]*>[^<]{0,30}(?:مشاهد|شاهد|سيرفر)[^<]{0,30}<',s2)[:8]: print('BTN',m[:200])
for f in re.findall(r'<iframe[^>]+src=["\']([^"\']+)',s2): print('IFRAME',f[:200])
for m in re.findall(r'<script(?![^>]*src)[^>]*>(.{0,300})',s2,re.S)[:12]: print('INLINE',re.sub(r'\s+',' ',m)[:240])
open('/tmp/ep.url','w').write(ep)
PY
sed 's/^/CRAWL: /' $O/crawl.txt
EP=$(cat /tmp/ep.url)
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
# ---- add a site from the sheet
adb logcat -c; st "https://example.org/#sajoadd"; sleep 25; shot a1; txt a1 A1
tapt a1 "＋ أضف الموقع"; sleep 3; shot a2; txt a2 A2
k 4 3; shot a3; txt a3 A3
adb logcat -d | grep -E "site add|site sheet|site remove" | tail -5 | cut -c1-250 | sed 's/^/ALOG: /'
# ---- the new site as a tile, on its home, then a click (popunders fire on the first click)
adb logcat -c; st "https://shiid4u.here/#sajosite"; sleep 35; shot s1; txt s1 S1; top TOP1
adb shell input tap 640 420; sleep 10; shot s2; txt s2 S2; top TOP2
adb shell input tap 400 300; sleep 10; shot s3; txt s3 S3; top TOP3
adb logcat -d | grep -E "sajo-ad|BLOCK|popup|POP|behind|NAV|LEARNED" | tail -25 | cut -c1-400 | sed 's/^/SLOG: /'
# ---- an episode page, click the player area twice
adb logcat -c; st "$EP#sajosite"; sleep 35; shot e1; txt e1 E1; top TOPE1
adb shell input tap 640 360; sleep 12; shot e2; txt e2 E2; top TOPE2
adb shell input tap 640 360; sleep 12; shot e3; txt e3 E3; top TOPE3
adb logcat -d | grep -E "sajo-ad|BLOCK|popup|POP|behind|NAV|LEARNED|DONE" | tail -30 | cut -c1-400 | sed 's/^/ELOG: /'
adb logcat -d > $O/elog.txt
ls $O
