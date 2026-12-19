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
step acts
st "http://10.0.2.2:8000/#sajoeps"; sleep 40; shot g1
for x in 1 2 3; do k 20 1; grep -E "v2 focus" $O/live.txt | tail -1 | cut -c1-200 | sed "s/^/DOWN$x: /"; done
for x in 1 2 3; do k 19 1; grep -E "v2 focus" $O/live.txt | tail -1 | cut -c1-200 | sed "s/^/UP$x: /"; done

kill $MOCK $LOGC 2>/dev/null; ls $O
