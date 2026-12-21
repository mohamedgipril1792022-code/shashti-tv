set -u
ADB=$(command -v adb || echo /usr/local/lib/android/sdk/platform-tools/adb); [ -x "$ADB" ] || ADB=/usr/local/lib/android/sdk/platform-tools/adb
A(){ timeout 40 "$ADB" "$@"; }
step(){ echo "STEP $(date +%H:%M:%S) $1"; }
O=out
st(){ A shell am force-stop com.shashti.tv; sleep 1; timeout 60 "$ADB" shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "$1" >/dev/null; }
[ -f diag/list.json ] && cp diag/list.json $O/list.json || python3 diag/crawl.py 6 | sed 's/^/CRAWL: /'
python3 diag/mock.py >/dev/null 2>&1 & MOCK=$!; sleep 2
A install -r app.apk
A shell wm size 1280x720; A shell wm density 213
A logcat -G 16M; A logcat -c
step batch
st "http://10.0.2.2:8000/list.json#sajobatch"
for i in $(seq 1 260); do sleep 12; timeout 15 "$ADB" logcat -d -s SajoV2:I sajo-play:I > $O/live.txt 2>/dev/null || { echo "ADB DEAD at $i"; break; }; m=$(timeout 15 "$ADB" shell dumpsys meminfo com.shashti.tv | grep -E "TOTAL PSS" | head -1 | tr -s " " | cut -c1-40); f=$(timeout 10 "$ADB" shell cat /proc/meminfo | grep MemAvailable | tr -s " "); echo "MEM $i $(grep -c BATCH $O/live.txt) $m $f"; grep -q "BATCH done" $O/live.txt && break; done
grep -E "BATCH" $O/live.txt | cut -c1-300 | sed 's/^/RES: /'
grep -E "sajo-play" $O/live.txt | tail -80 > $O/play.txt
kill $MOCK 2>/dev/null; ls $O
