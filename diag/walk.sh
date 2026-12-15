set -u
O=out
shot(){ adb exec-out screencap -p > $O/$1.png; timeout 20 adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
pic(){ adb exec-out screencap -p > $O/$1.png; echo "pic $1"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | sed "s/^/$2: /"; echo; }
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
start(){ adb shell am force-stop com.shashti.tv; sleep 2; timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25; }
watch3(){ adb shell input tap 1160 450; sleep 8; k 23 5; k 4 3; k 4 3; k 4 4; }
# ---- 1) play the test film so it lands in continue watching
start; watch3; shot h1-home; txt h1-home HOME1
adb logcat -c
# walk down until a continue card is focused (the page logs where the focus went)
for i in 1 2 3 4; do k 20 1; done
adb logcat -d | grep -E "spatial|SajoV2" | grep -iE "spatial|focus" | tail -6 | sed 's/^/FOCUS: /'
# ---- 2) Menu on the card asks to delete
adb logcat -c; k 82 3; shot m1-menu; txt m1-menu MENU
adb logcat -d | grep -E "cw ask|long ok" | tail -3 | sed 's/^/MENULOG: /'
k 23 2
# ---- 3) OK held with no repeats (down ... up)
adb logcat -c
adb shell input keyevent --duration 900 23 2>&1 | head -2; sleep 3; shot l1-hold; txt l1-hold HOLD
adb logcat -d | grep -E "cw ask|long ok|sajo-key: k=23" | tail -6 | sed 's/^/HOLDLOG: /'
k 23 2
# ---- 4) the film's screen has a delete button
adb logcat -c; k 23 6; shot s1-sheet; txt s1-sheet SHEET
adb logcat -d | grep -E "SajoV2" | grep -E "item|cw open|generic" | tail -4 | sed 's/^/SHEETLOG: /'
ls $O
