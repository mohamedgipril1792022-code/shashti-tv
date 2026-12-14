set -u
O=out
shot(){ adb exec-out screencap -p > $O/$1.png; adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
alive(){ echo "alive@$1: $(adb shell pidof com.shashti.tv | tr -d '\r')"; }
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n com.shashti.tv/.MainActivity
sleep 35; shot a01-home; alive home
# settings: the gear at the top
adb shell input tap 1084 53; sleep 4; shot a02-settings
for i in $(seq 1 14); do k 20 0.4; done; sleep 1; shot a03-settings-bottom
k 4 3; shot a04-after-back; alive back-from-settings
# open the YouTube tile, then back
adb shell input tap 1170 440; sleep 18; shot a05-youtube; alive youtube
k 4 4; shot a06-back-from-yt; alive back-yt
# open عرب سيد tile, then back
adb shell input tap 727 440; sleep 18; shot a07-site; alive site
k 4 4; shot a08-back-from-site; alive back-site
# search
adb shell input tap 640 140; sleep 2; adb shell input text "akwam"; sleep 4; shot a09-search; k 4 2; k 4 2; shot a10-after-search; alive search
# continue-watching row and matches row
for i in 1 2 3 4; do k 20 1; done; shot a11-down4
# go to the box home and back (resume)
k 3 4; adb shell am start -W -n com.shashti.tv/.MainActivity; sleep 8; shot a12-resume; alive resume
# back from the home screen
k 4 3; shot a13-back-home; alive back-home
adb logcat -d > $O/log.txt
grep -E "chromium|Console|Uncaught|FATAL|AndroidRuntime|sajo|shashti|DIAG|V2" $O/log.txt | grep -viE "chatty" | tail -800 > $O/log-short.txt
grep -cE "FATAL EXCEPTION" $O/log.txt || true
grep -E "Uncaught" $O/log.txt | head -20 || true
ls $O
