set -u
ADB=$(command -v adb || echo /usr/local/lib/android/sdk/platform-tools/adb); [ -x "$ADB" ] || ADB=/usr/local/lib/android/sdk/platform-tools/adb
A(){ timeout 40 "$ADB" "$@"; }
step(){ echo "STEP $(date +%H:%M:%S) $1"; }
O=out
shot(){ A exec-out screencap -p > $O/$1.png; timeout 20 "$ADB" shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 "$ADB" shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | cut -c1-400 | sed "s/^/$2: /"; echo; }
tapt(){ b=$(grep -o "text=\"$2\"[^>]*bounds=\"[^\"]*\"" $O/$1.xml | head -1 | grep -o 'bounds="[^"]*"' | tr -dc '0-9,[]' | tr '[]' ' ,'); set -- $(echo $b | tr ',' ' '); [ $# -ge 4 ] && { A shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); echo "tap $1 $2 $3 $4"; } || echo "tap: not found"; }
k(){ A shell input keyevent $1; sleep ${2:-1}; }
keys(){ A shell input keyevent $(printf "$1 %.0s" $(seq 1 $2)); }
st(){ A shell am force-stop com.shashti.tv; sleep 1; timeout 60 "$ADB" shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "$1" >/dev/null; }
mem(){ A shell dumpsys meminfo com.shashti.tv | grep -E "TOTAL PSS" | head -1 | sed "s/^/$1: /"; }
python3 diag/mock.py >/dev/null 2>&1 & MOCK=$!; sleep 2; curl -s http://127.0.0.1:8000/category/test/page/2/ | grep -c movie__block | sed 's/^/MOCK: /'
A install -r app.apk
A shell wm size 1280x720; A shell wm density 213
A shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
"$ADB" logcat -v time > $O/live.txt 2>&1 & LOGC=$!
step section
st "http://10.0.2.2:8000/category/test/#sajorow"; sleep 25; shot r1; txt r1 R1; mem MEM0
grep -E "row items|lazy|more " $O/live.txt | tail -3 | cut -c1-200 | sed 's/^/R1LOG: /'
k 20 1; k 20 1; k 20 1
grep -E "focus r" $O/live.txt | tail -1 | cut -c1-160 | sed 's/^/FOC: /'
k 21 1; grep -E "focus r" $O/live.txt | tail -1 | cut -c1-160 | sed 's/^/FOCL: /'
t0=$(date +%s); for r in $(seq 1 25); do keys 21 40; sleep 2; done; t1=$(date +%s)
step "1000 keys in $((t1-t0))s"; sleep 6; shot r2; txt r2 R2; mem MEM1
grep -E "focus r" $O/live.txt | tail -1 | cut -c1-160 | sed 's/^/FOC2: /'
grep -E "lazy" $O/live.txt | head -3 | cut -c1-220 | sed 's/^/LAZY: /'
grep -E "lazy" $O/live.txt | tail -4 | cut -c1-220 | sed 's/^/LAZY: /'
grep -c "lazy .*new=" $O/live.txt | sed 's/^/LAZYPAGES: /'
step tab
st "http://10.0.2.2:8000/category/test/#sajorow"; sleep 25; shot t0; tapt t0 "اختبار التبويب"; sleep 5; shot t1; txt t1 T1
for r in $(seq 1 12); do keys 20 15; sleep 2; done; sleep 5; shot t2; txt t2 T2; mem MEM2
grep -E "lazy|focus r" $O/live.txt | tail -4 | cut -c1-220 | sed 's/^/TLOG: /'
A shell dumpsys activity processes | grep -ic "not responding" | sed "s/^/ANR: /"
grep -E "FATAL|AndroidRuntime: E|lazy ERR" $O/live.txt | head -5 | cut -c1-200 | sed 's/^/ERR: /'
# ---- add a site still works after the merge
step add
st "https://example.org/#sajoadd"; sleep 22; A shell input tap 1145 457; sleep 4; k 4 4; shot a3; grep -o "text=\"[^\"]*example[^\"]*\"" $O/a3.xml | head -2 | sed "s/^/TILE: /"
# ---- downloads: a plain file and an HLS list, then «تحميلاتي» and play from it
step download
st "http://10.0.2.2:8000/v.mp4#sajodl"; sleep 20
grep -E "sajo-dl|dl start|dl d" $O/live.txt | tail -4 | cut -c1-220 | sed 's/^/DL1: /'
st "http://10.0.2.2:8000/hls/index.m3u8#sajodl"; sleep 20
grep -E "sajo-dl|dl start|dl d" $O/live.txt | tail -4 | cut -c1-220 | sed 's/^/DL2: /'
st "https://raw.githubusercontent.com/mohamedgipril1792022-code/shashti-tv/main/web/selftest-watch.html#sajodl"; sleep 40
grep -E "sajo-dl|dl start|dl d|play got" $O/live.txt | tail -5 | cut -c1-220 | sed 's/^/DL3: /'
A shell run-as com.shashti.tv ls -la files/dl 2>&1 | head -12 | sed 's/^/DLDIR: /'
st "https://example.invalid/x#sajodl"; sleep 20; shot d1; txt d1 D1
tapt d1 "⬇ تجربة تحميل ملف"; sleep 3; shot d2; txt d2 D2
k 23 12; shot d3; txt d3 D3
grep -E "play url|playtest|dl |video" $O/live.txt | grep -i "SajoV2" | tail -6 | cut -c1-220 | sed 's/^/DLPLAY: /'
# ---- the box look: smaller cards, the focus frame, typing in search
step tvlook
A shell setprop debug.shashti.tv 1; A shell am force-stop com.shashti.tv; sleep 1; timeout 60 "$ADB" shell am start -W -n com.shashti.tv/.MainActivity >/dev/null; sleep 25
k 20 1; shot v1; txt v1 V1
k 19 1; k 19 1; k 19 1; k 23 3; A shell input text "proxies"; sleep 3; shot v2; txt v2 V2
A shell setprop debug.shashti.tv 0

kill $MOCK $LOGC 2>/dev/null; ls $O
