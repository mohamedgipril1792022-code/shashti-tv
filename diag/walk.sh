set -u
O=out
shot(){ adb exec-out screencap -p > $O/$1.png; adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
alive(){ echo "alive@$1: $(adb shell pidof com.shashti.tv | tr -d '\r')"; }
center(){ python3 -c "
import re,sys
x=open('$O/$1.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'(?:text|content-desc)=\"([^\"]*$2[^\"]*)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]', x):
    a,b,c,d=map(int,m.group(2,3,4,5)); print((a+c)//2,(b+d)//2); break
"; }
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n com.shashti.tv/.MainActivity
sleep 35; shot a01-home; alive home
xy=$(center a01-home "بحث بالصوت"); echo "mic at: $xy"
if [ -n "$xy" ]; then adb shell input tap $xy; sleep 3; shot a02-mic; k 4 2; fi
# settings: left/right on a row of buttons
adb shell input tap 1084 53; sleep 4; shot a03-settings
for i in 1 2 3; do k 20 0.5; done; shot a04-settings-down3
k 21 1; shot a05-settings-left; k 22 1; shot a06-settings-right; k 22 1; shot a07-settings-right2
k 4 3; alive back-from-settings
# YouTube tile (no YouTube app on the emulator: it falls back to the page)
adb shell input tap 1170 440; sleep 15; shot a08-youtube; alive youtube
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -2
k 4 4; alive back-yt
# ---- self-test: card -> detail -> OK plays in our own player -> pause, seek shows the time
adb shell am force-stop com.shashti.tv; sleep 2
adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25
adb shell input tap 1160 450; sleep 8; shot b01-detail
adb logcat -c
adb shell input keyevent 23; sleep 12; shot b02-player
adb logcat -d | grep -E "sajo-play|SajoV2" | grep -iE "play|proxy|sniff" | tail -14 | sed 's/^/PLAY: /'
adb logcat -c
adb shell input keyevent 23; sleep 1
adb shell input keyevent 22; sleep 0.4; shot b04-seek-time
adb shell input keyevent 22; sleep 1
adb shell input keyevent --longpress 21; sleep 1; shot b05-seek-time-hold
adb logcat -d | grep -E "sajo-key" | grep -E "act|pos" | tail -10 | sed 's/^/SEEK: /'
k 4 3; k 4 3; k 4 4; shot c01-home-continue; alive home2
# ---- continue card: long OK asks to delete it
adb logcat -c
k 20 1; k 20 1; shot c02-focus
adb shell input keyevent --longpress 23; sleep 3; shot c03-long-ok
adb logcat -d | grep -E "long ok" | tail -3 | sed 's/^/LONG: /'
k 23 2; shot c04-said-no
adb shell input keyevent --longpress 23; sleep 3
k 22 1; shot c05-yes-focused; k 23 3; shot c06-deleted
adb logcat -d | grep -E "long ok" | tail -3 | sed 's/^/LONG2: /'
grep -c "اختبار المشغل" $O/c01-home-continue.xml | sed 's/^/cards before: /'
grep -c "اختبار المشغل" $O/c06-deleted.xml | sed 's/^/cards after: /'
adb logcat -d > $O/log.txt
# ---- MySeed in our own player: the app catches the stream the site's player asks for
MS='https://myseed.sbs/%d9%81%d9%8a%d9%84%d9%85-7-%d8%af%d9%88%d8%ac%d8%b2-2026/watch/'
adb shell am force-stop com.shashti.tv; sleep 2
adb logcat -c
adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1 -e playtest "'$MS'"; sleep 30; shot m01-myseed
sleep 15; shot m02-myseed
sleep 8; shot m03-myseed
adb logcat -d > $O/m-log.txt
grep -E "sajo-play|SajoV2" $O/m-log.txt | grep -iE "sniff|hls|check|play|proxy|fallback|got" | head -80 | sed 's/^/MYSEED: /'
compare -metric RMSE $O/m02-myseed.png $O/m03-myseed.png null: 2>&1 | sed 's/^/MYSEED motion m02-m03: /' || true
grep -E "Uncaught|FATAL|AndroidRuntime|sajo" $O/log.txt | tail -400 > $O/log-short.txt
grep -cE "FATAL EXCEPTION" $O/log.txt || true
grep -E "Uncaught" $O/log.txt | head -20 || true
ls $O
