set -u
O=out
UA="Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
shot(){ adb exec-out screencap -p > $O/$1.png; timeout 20 adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | cut -c1-900 | sed "s/^/$2: /"; echo; }
st(){ adb shell am force-stop com.shashti.tv; sleep 1; timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "$1" >/dev/null; }
# ---- probe the sites from the runner
for u in https://krmzi.org/ https://qesen.net/; do curl -sL -A "$UA" -o $O/p.html -w "PROBE $u -> %{url_effective} %{http_code} %{size_download}\n" "$u"; python3 - $O/p.html <<'PY'
import re,sys,html
s=open(sys.argv[1],encoding='utf8',errors='ignore').read()
t=re.search(r'<title[^>]*>(.*?)</title>',s,re.S); print('PTITLE', html.unescape(t.group(1)).strip()[:120] if t else '-')
hs=re.findall(r'href=["\']([^"\']+)["\']',s)
ep=[h for h in hs if re.search(r'episode|%d8%a7%d9%84%d8%ad%d9%84%d9%82%d8%a9|الحلقة|watch|series',h,re.I)]
seen=[]
for h in ep:
    if h not in seen: seen.append(h)
for h in seen[:12]: print('PLINK', h[:200])
PY
done
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
# ---- YouTube inside Sajo
adb logcat -c
st "https://www.youtube.com/watch?v=jNQXAC9IVRw"; sleep 30; shot y1-yt
adb logcat -d | grep -E "yt play|yt app|YT where|playtest|YT " | tail -8 | sed 's/^/YTLOG: /'
# ---- Qirmizi home
HOME_URL=$(curl -sL -A "$UA" -o /dev/null -w '%{url_effective}' https://krmzi.org/)
adb logcat -c; st "$HOME_URL"; sleep 30; shot k1-home; txt k1-home KHOME
adb logcat -d | grep -E "sajo|Sajo|CW|MAINT|PAGE|DONE|ERR" | grep -v KeyboardManager | tail -15 | sed 's/^/KLOG: /'
ls $O
