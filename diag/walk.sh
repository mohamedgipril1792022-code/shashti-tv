set -u
ADB=$(command -v adb || echo /usr/local/lib/android/sdk/platform-tools/adb); [ -x "$ADB" ] || ADB=/usr/local/lib/android/sdk/platform-tools/adb
A(){ timeout 40 "$ADB" "$@"; }
step(){ echo "STEP $(date +%H:%M:%S) $1"; }
O=out
shot(){ A exec-out screencap -p > $O/$1.png; timeout 20 "$ADB" shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 "$ADB" shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | cut -c1-500 | sed "s/^/$2: /"; echo; }
k(){ A shell input keyevent $1; sleep ${2:-1}; }
st(){ A shell am force-stop com.shashti.tv; sleep 1; timeout 60 "$ADB" shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "$1" >/dev/null; }
adb install -r app.apk
A shell wm size 1280x720; A shell wm density 213
A shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
# ---- add a site from the sheet, then see its tile, then take it off
A logcat -c; st "https://example.org/#sajoadd"; sleep 25
A shell input tap 1145 457; sleep 4; shot a2; txt a2 A2
k 4 4; shot a3; txt a3 A3; grep -o "text=\"[^\"]*example[^\"]*\"" $O/a3.xml | head -2 | sed "s/^/TILE: /"
A logcat -d | grep -E "site add|site sheet|site remove" | tail -5 | cut -c1-250 | sed 's/^/ALOG: /'
step section
( "$ADB" logcat -v time > $O/live.txt 2>&1 & )
# ---- a whole section: أفلام نتفليكس, scroll deep with the remote
A logcat -c; st "https://myseed.tv/category/netflix/netflix-movies/#sajorow"; sleep 30; shot r1; txt r1 R1; A shell dumpsys meminfo com.shashti.tv | grep -E "TOTAL PSS|TOTAL:" | head -1 | sed "s/^/MEM1: /"
A logcat -d | grep -E "row items|more |lazy" | tail -5 | cut -c1-250 | sed 's/^/R1LOG: /'
k 20 1; k 20 1; k 20 1; shot r2; txt r2 R2
A logcat -d | grep -E "focus r" | tail -2 | cut -c1-200 | sed 's/^/FOC: /'
step keys1; t0=$(date +%s)
A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); A shell input keyevent $(printf "21 %.0s" $(seq 1 50))
t1=$(date +%s); echo "KEYS150 $((t1-t0))s"; A logcat -d | grep -E "focus r" | tail -1 | cut -c1-200 | sed "s/^/FOC2: /"
sleep 8; shot r3; txt r3 R3; step keys2; A shell dumpsys activity processes | grep -ic "not responding" | sed "s/^/ANR: /"
A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); sleep 8
A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); A shell input keyevent $(printf "21 %.0s" $(seq 1 50)); sleep 10; shot r4; txt r4 R4
A logcat -d | grep -E "lazy|focus r" | grep -E "lazy|i[0-9]+ " | tail -14 | cut -c1-260 | sed 's/^/LAZY: /'
A shell dumpsys meminfo com.shashti.tv | grep -E "TOTAL PSS|TOTAL:" | head -2 | sed 's/^/MEM: /'
step tab
# ---- the tab's own screen (tap the row name)
k 19 1; k 19 1; k 23 6; shot r5; txt r5 R5
A shell input keyevent $(printf "20 %.0s" $(seq 1 40)); A shell input keyevent $(printf "20 %.0s" $(seq 1 40)); sleep 10; shot r6; txt r6 R6
A logcat -d | grep -E "lazy" | tail -4 | cut -c1-260 | sed 's/^/SHEET: /'
grep -E "SajoV2|chromium|sajo|FATAL|AndroidRuntime|lowmemory|lmkd|Out of memory" $O/live.txt | tail -60 | cut -c1-260 | sed "s/^/LIVE: /"
ls $O
