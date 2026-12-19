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
step years
st "http://10.0.2.2:8000/category/test/#sajorow"; sleep 25; shot y1
grep -E "v2 years" $O/live.txt | tail -2 | cut -c1-260 | sed 's/^/Y1: /'
k 20 1; k 20 1; k 20 1
for r in $(seq 1 4); do keys 21 40; sleep 3; done; sleep 4; shot y2
grep -E "years ahead|lazy " $O/live.txt | tail -6 | cut -c1-300 | sed 's/^/Y2: /'

step eps
st "http://10.0.2.2:8000/#sajoeps"; sleep 22; shot e1
for r in 1 2 3 4 5; do k 20 1; done
grep -E "v2 focus" $O/live.txt | tail -5 | cut -c1-200 | sed 's/^/EPF: /'
k 19 1; grep -E "v2 focus" $O/live.txt | tail -1 | cut -c1-200 | sed 's/^/EPUP: /'
shot e2

step dlall
st "http://10.0.2.2:8000/#sajoeps"; sleep 22; k 21 1; k 21 1; k 21 1
grep -E "v2 focus" $O/live.txt | tail -1 | cut -c1-200 | sed 's/^/DLAF: /'
k 23 50; shot e3
grep -E "dlq|sajo-dl.*(done|fail)|play got" $O/live.txt | tail -10 | cut -c1-220 | sed 's/^/DLALL: /'
kill $MOCK $LOGC 2>/dev/null; ls $O
