set -u
O=out
shot(){ adb exec-out screencap -p > $O/$1.png; timeout 20 adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
pic(){ adb exec-out screencap -p > $O/$1.png; echo "pic $1"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
# ---- 1) MySeed in our own player (the app catches the stream the site's player asks for)
MS='https://myseed.sbs/%d9%81%d9%8a%d9%84%d9%85-7-%d8%af%d9%88%d8%ac%d8%b2-2026/watch/'
adb logcat -c
timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "'$MS'"
sleep 30; pic m01; sleep 12; pic m02; sleep 6; pic m03
adb logcat -d > $O/m-log.txt
grep -E "sajo-play|SajoV2" $O/m-log.txt | grep -iE "sniff|hls|check|play|proxy|fallback|got|more" | head -90 | sed 's/^/MYSEED: /'
compare -metric RMSE $O/m02.png $O/m03.png null: 2>&1 | sed 's/^/MYSEED motion m02-m03: /' || true
# ---- 2) continue card: watch a little, then a long OK on its card asks to delete it
adb shell am force-stop com.shashti.tv; sleep 2
adb shell pm clear com.shashti.tv >/dev/null; adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25
adb shell input tap 1160 450; sleep 8
adb logcat -c
k 23 4; k 23 2; pic c00-paused
adb logcat -d | grep -E "sajo-key|SajoV2" | grep -E "act|save|play" | tail -6 | sed 's/^/PLAYED: /'
k 4 3; k 4 3; k 4 4; shot c01-home
grep -o 'text="[^"]*"' $O/c01-home.xml | tr '\n' ' ' | sed 's/^/HOME: /'; echo
adb logcat -c
k 20 1; k 20 1; shot c02-focus
adb shell input keyevent --longpress 23; sleep 3; shot c03-long-ok
grep -o 'text="[^"]*"' $O/c03-long-ok.xml | tr '\n' ' ' | sed 's/^/ASK: /'; echo
k 23 2; shot c04-said-no
adb shell input keyevent --longpress 23; sleep 3
k 22 1; pic c05-yes-focused; k 23 3; shot c06-deleted
grep -o 'text="[^"]*"' $O/c06-deleted.xml | tr '\n' ' ' | sed 's/^/AFTER: /'; echo
adb logcat -d | grep -E "sajo-key|SajoV2" | grep -iE "long|cw|forget|ask" | tail -10 | sed 's/^/LONG: /'
# ---- 3) a series row reads more pages (normal home, real site)
adb shell am force-stop com.shashti.tv; sleep 2; adb logcat -c
timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity; sleep 50
for i in 1 2 3 4; do k 20 1; done; sleep 15
adb logcat -d | grep -E "SajoV2" | grep -E "more " | head -20 | sed 's/^/MORE: /'
pic s01-rows
ls $O
