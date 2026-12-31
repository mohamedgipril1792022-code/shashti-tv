set -u
ADB=$(command -v adb || echo /usr/local/lib/android/sdk/platform-tools/adb); [ -x "$ADB" ] || ADB=/usr/local/lib/android/sdk/platform-tools/adb
A(){ timeout 40 "$ADB" "$@"; }
step(){ echo "STEP $(date +%H:%M:%S) $1"; }
O=out
st(){ A shell am force-stop com.shashti.tv; sleep 1; timeout 60 "$ADB" shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "$1" >/dev/null; }
R=$O/res-$BUILD-$CHUNK.txt; : > $R
case "$CHUNK" in keys*|find*|player) ;; eps*) python3 -c "import json,sys; l=json.load(open('diag/list-eps.json')); h=len(l)//2; json.dump(l[:h] if sys.argv[1]=='epsA' else l[h:], open('out/list.json','w'))" "$CHUNK";; *) python3 -c "import json,sys; l=json.load(open('diag/list.json')); c=int(sys.argv[1]); json.dump(l[c*3:c*3+3], open('out/list.json','w'))" "$CHUNK";; esac
python3 diag/mock.py >/dev/null 2>&1 & MOCK=$!; sleep 2
A install -r app.apk
A shell wm size 1280x720; A shell wm density 213
A logcat -G 16M; A logcat -c
if [ "${CHUNK#keys}" != "$CHUNK" ]; then
step keys
[ -s $O/long.mp4 ] || ffmpeg -loglevel error -f lavfi -i testsrc=size=320x180:rate=10 -t 600 -pix_fmt yuv420p -c:v libx264 -preset ultrafast -g 20 -movflags +faststart $O/long.mp4 && ls -l $O/long.mp4
A shell setprop debug.shashti.tv 1; A logcat -c
st "http://10.0.2.2:8000/long.mp4"; sleep 30
A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-1start.png >/dev/null
K(){ echo "KEY $*"; A shell input keyevent "$@"; sleep 3; }
K 23; A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-2ok.png >/dev/null
K 23; K 22; K 22; K 21
echo "KEY hold 22"; DEV=$(A shell getevent -pl 2>/dev/null | tr -d '\r' | awk '/add device/{d=$4} /KEY_RIGHT/{print d; exit}'); echo "DEV $DEV"
if [ -n "$DEV" ]; then A root >/dev/null 2>&1; sleep 3; A wait-for-device; A shell "getevent -pl $DEV | head -3"; A shell "sendevent $DEV 1 106 1; sendevent $DEV 0 0 0; sleep 2.5; sendevent $DEV 1 106 0; sendevent $DEV 0 0 0" 2>&1 | head -3; else A shell input keyevent --longpress 22; fi; sleep 3
K 19; A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-3up.png >/dev/null
K 21; K 23; K 20
A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/keys.png >/dev/null
A logcat -d -s SajoV2:I sajo-key:I sajo-play:I AndroidRuntime:E ActivityTaskManager:I | grep -vE "sajo-key.* a=1 " | cut -c1-260 | sed 's/^/KEYS: /' | tee -a $R
A logcat -d -b crash | tail -40 | sed 's/^/CRASH: /' | tee -a $R
A shell dumpsys activity exit-info com.shashti.tv | head -40 | sed 's/^/EXIT: /' | tee -a $R
A shell dumpsys meminfo com.shashti.tv | grep -E "TOTAL|Native Heap|Graphics" | sed 's/^/MEM: /' | tee -a $R
rm -f $O/long.mp4; cp $O/keys.png $O/res-$CHUNK-4end.png 2>/dev/null
elif [ "$CHUNK" = player ]; then
step next
A shell setprop debug.shashti.tv 1; A logcat -c
S(){ A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-$1.png >/dev/null; }
K(){ echo "KEY $*"; A shell input keyevent "$@"; sleep 3; }
st "http://10.0.2.2:8000/long.mp4?chip"; sleep 14
K 19; K 21; K 21; K 21; S 3chip; K 23; sleep 2; S 4fill; K 23; K 23; K 20
if [ -f diag/chip-only ]; then sleep 8; timeout 60 "$ADB" logcat -d -s SajoV2:I | grep -E "chip|PWT" | cut -c1-260 | sed 's/^/RES: /' | tee -a $R; kill $MOCK; exit 0; fi
st "http://10.0.2.2:8000/long.mp4#sajonext"; sleep 28; S 1count
sleep 14; S 2ep2
step drop
st "http://10.0.2.2:8000/drop.mp4"; sleep 50; S 5drop; sleep 30; S 6drop
step slow
st "http://10.0.2.2:8000/slow.mp4"; sleep 25; S 7slow; sleep 20; S 8slow
timeout 60 "$ADB" logcat -d -s SajoV2:I sajo-play:I | grep -E "next|NEXT|pwatch|PWT|chip|PKEY|player|playtest|hls" | grep -v "sajo-play: req" | cut -c1-260 | sed 's/^/RES: /' | tee -a $R
timeout 60 "$ADB" logcat -d -s AndroidRuntime:E ActivityManager:I | grep -iE "shashti|FATAL" | cut -c1-260 | sed 's/^/LOG: /' | tee -a $R
A logcat -d -b crash | tail -30 | sed 's/^/CRASH: /' | tee -a $R
elif [ "${CHUNK#find}" != "$CHUNK" ]; then
step find
A shell setprop debug.shashti.tv 1; A logcat -c
if [ "$CHUNK" = findreal ]; then st "https://shiid4u.here/#sajofind"; else st "http://10.0.2.2:8000/cf/#sajofind"; fi
sleep 50; A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-1.png >/dev/null
sleep 15; A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-2.png >/dev/null
timeout 60 "$ADB" logcat -d -s SajoV2:I sajo-find:I | grep -E "FIND|find|rendered|check page" | cut -c1-300 | sed 's/^/RES: /' | tee -a $R
timeout 60 "$ADB" logcat -d -s AndroidRuntime:E ActivityTaskManager:W ActivityManager:I chromium:E | grep -iE "shashti|FATAL|died|Exception|crash" | cut -c1-300 | sed 's/^/LOG: /' | tee -a $R
A logcat -d -b crash | tail -60 | sed 's/^/CRASH: /' | tee -a $R
A shell dumpsys activity exit-info com.shashti.tv | grep -E "reason|description" | head -12 | sed 's/^/EXIT: /' | tee -a $R
elif [ "${CHUNK#eps}" != "$CHUNK" ]; then
step eps
A shell setprop debug.shashti.tv 1; A logcat -c
st "http://10.0.2.2:8000/list.json#sajoepsrun"
for i in $(seq 1 80); do sleep 15
  if timeout 60 "$ADB" logcat -d -s SajoV2:I > $O/live.new 2>/dev/null && [ -s $O/live.new ]; then mv $O/live.new $O/live.txt; fi
  echo "PROG $i $(grep -c 'EPSRUN ' $O/live.txt 2>/dev/null)"; grep -q "EPSRUN done" $O/live.txt 2>/dev/null && break
done
sleep 25; A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-film.png >/dev/null
A shell input keyevent 20; sleep 2; A shell input keyevent 20; sleep 2; A shell input keyevent 20; sleep 3; A shell screencap -p /sdcard/k.png; A pull /sdcard/k.png $O/res-$CHUNK-film2.png >/dev/null
timeout 60 "$ADB" logcat -d -s SajoV2:I | grep -E "EPSRUN|cast " | cut -c1-400 | sed 's/^/RES: /' | tee -a $R
else
step batch
st "http://10.0.2.2:8000/list.json#sajobatch"
bad=0; DEAD=0
for i in $(seq 1 40); do sleep 15
  if timeout 60 "$ADB" logcat -d -s SajoV2:I sajo-play:I > $O/live.new 2>/dev/null && [ -s $O/live.new ]; then mv $O/live.new $O/live.txt; bad=0; else bad=$((bad+1)); echo "ADB SLOW at $i ($bad)"; [ $bad -ge 4 ] && { echo "ADB DEAD at $i"; DEAD=1; break; }; continue; fi
  echo "PROG $i $(grep -c 'BATCH ' $O/live.txt) $(grep 'BATCH ' $O/live.txt | tail -1 | cut -c1-200)"; grep -q "BATCH done" $O/live.txt && break
done
grep -E "BATCH" $O/live.txt | cut -c1-300 | sed 's/^/RES: /' | tee -a $R; echo "LIST $(cat $O/list.json)" >> $R
grep -E "sajo-play" $O/live.txt | cut -c1-260 | tail -60 | sed "s/^/PLAY: /" >> $R
fi
kill $MOCK 2>/dev/null; ls $O
case "$CHUNK" in keys*|find*|player) exit 0;; eps*) grep -q "EPSRUN done" $R || exit 1; exit 0;; esac; grep -q "BATCH done" $R || exit 1
