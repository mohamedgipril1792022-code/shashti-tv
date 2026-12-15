set -u
O=out
shot(){ adb exec-out screencap -p > $O/$1.png; timeout 20 adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
pic(){ adb exec-out screencap -p > $O/$1.png; echo "pic $1"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | sed "s/^/$2: /"; echo; }
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25
# ---- 1) play the test film a little so it lands in continue watching
adb shell input tap 1160 450; sleep 8; k 23 5; k 23 2; adb logcat -d | grep -E "sajo-key: act|progress|cw" | tail -4 | sed "s/^/PLAY: /"; k 4 3; k 4 3; k 4 4
shot h1-home; txt h1-home HOME1
adb logcat -c
for i in 1 2 3; do k 20 1; done
adb logcat -d | grep -E "SajoV2" | grep -iE "focus" | tail -4 | sed 's/^/FOCUS: /'
# ---- 2) Menu on the card asks to delete; say no
adb logcat -c; k 82 3; shot m1-menu; txt m1-menu MENU
adb logcat -d | grep -E "cw ask|long ok" | tail -3 | sed 's/^/MENULOG: /'
k 23 2
# ---- 3) OK held asks too; say no
adb logcat -c
adb shell input keyevent --longpress 23; sleep 3; shot l1-hold; txt l1-hold HOLD
adb logcat -d | grep -E "cw ask|long ok" | tail -4 | sed 's/^/HOLDLOG: /'
k 23 2
# ---- 4) the film's screen has a delete button, and it deletes
adb logcat -c; k 23 6; shot s1-sheet; txt s1-sheet SHEET
for i in 1 2 3 4 5; do k 21 1; done
adb logcat -d | grep -E "SajoV2" | grep -iE "focus" | tail -3 | sed 's/^/SHEETFOCUS: /'
k 23 2; pic s3-ask; k 22 1; k 23 3; shot s4-after; txt s4-after AFTER
adb logcat -d | grep -E "SajoV2|CW forget" | grep -iE "forget|cw ask|focus" | tail -8 | sed 's/^/DEL: /'
ls $O
