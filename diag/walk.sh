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
# tap the version button (its text starts «نسخة») and check the creation date shows
xy=$(python3 -c "
import re,sys
x=open('$O/a02-settings.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'text=\"(نسخة[^\"]*)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]', x):
    a,b,c,d=map(int,m.group(2,3,4,5)); print((a+c)//2,(b+d)//2); break
")
echo "version button at: $xy"
if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2; shot a02b-version-tapped; grep -o 'تاريخ إنشاء النسخة[^"]*' $O/a02b-version-tapped.xml | head -2; fi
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
# ---- the in-app player (self-test card): full screen, hold to seek, Back, OK twice
adb shell am force-stop com.shashti.tv; sleep 2
adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25
adb shell input tap 1160 450; sleep 8; shot b01-detail
adb shell input keyevent 23; sleep 8; shot b02-playing-full
adb logcat -c
adb shell input keyevent --longpress 22; sleep 1; adb shell input keyevent --longpress 22; sleep 2
adb logcat -d | grep -c "act rel 30" | sed 's/^/hold-right seeks: /'
k 4 3; shot b03-after-back; alive back1
adb logcat -c
adb shell input keyevent 23 23; sleep 3; shot b04-ok-twice
adb logcat -d | grep -E "act (toggle|full)" | tail -4
k 4 3; k 4 3; shot b05-closed; alive back2
# ---- continue watching really resumes: our own player
adb logcat -c
adb shell am force-stop com.shashti.tv; sleep 2
adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25
adb shell input tap 1160 450; sleep 8
adb shell input keyevent 23; sleep 4; adb shell input keyevent 23; sleep 2   # play, ~3 s, pause
k 4 2; k 4 3; k 4 4; shot c01-home-with-continue
adb shell input tap 1160 450; sleep 8; shot c02-detail-resume
adb shell input keyevent 23; sleep 5; shot c03-resumed
adb logcat -d | grep -E "sajo-resume" | tail -6 | sed 's/^/OWN: /'
k 4 2; k 4 2; k 4 3
# ---- a site page's own player (the app's test page on its website)
SITE=https://mohamedgipril1792022-code.github.io/shashti-tv/selftest-watch.html
adb logcat -c
adb shell "am start -W -n com.shashti.tv/.MainActivity --es matchUrls '[\"$SITE\"]'"; sleep 15; shot d01-site
adb shell input tap 640 300; sleep 4; shot d02-site-playing
adb logcat -d | grep -E "autofs|sajo-resume" | tail -5 | sed 's/^/SITE1: /'
adb shell input keyevent 23; sleep 2; k 4 3; shot d03-after-back; k 4 4
adb logcat -c
adb shell "am start -W -n com.shashti.tv/.MainActivity --es matchUrls '[\"$SITE\"]'"; sleep 15
adb shell input tap 640 300; sleep 4; shot d04-site-resumed
adb logcat -d | grep -E "sajo-resume|chromium.*sajo" | tail -6 | sed 's/^/SITE2: /'
adb logcat -d > $O/log.txt
grep -E "chromium|Console|Uncaught|FATAL|AndroidRuntime|sajo|shashti|DIAG|V2" $O/log.txt | grep -viE "chatty" | tail -800 > $O/log-short.txt
grep -cE "FATAL EXCEPTION" $O/log.txt || true
grep -E "Uncaught" $O/log.txt | head -20 || true
ls $O
