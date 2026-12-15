set -u
O=out
shot(){ adb exec-out screencap -p > $O/$1.png; timeout 20 adb shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; timeout 10 adb shell cat /sdcard/d.xml > $O/$1.xml 2>/dev/null; echo "shot $1"; }
pic(){ adb exec-out screencap -p > $O/$1.png; echo "pic $1"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
txt(){ grep -o 'text="[^"]*"' $O/$1.xml | grep -v 'text=""' | tr '\n' ' ' | cut -c1-500 | sed "s/^/$2: /"; echo; }
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25
film(){ adb shell input tap 1160 450; sleep 8; k 23 5; k 23 2; k 4 3; k 4 3; k 4 4; }
tocw(){ adb logcat -c; for i in 1 2 3; do k 20 1; done; adb logcat -d | grep -E "v2 focus" | tail -1 | sed "s/^/FOCUS$1: /"; }
if false; then
# ---- 1) OK held on the card asks; say no
film; tocw 1
adb logcat -c; adb shell input keyevent --longpress 23; sleep 3; shot l1-hold; txt l1-hold HOLD
adb logcat -d | grep -E "cw ask|long ok|SajoV2" | tail -6 | sed 's/^/HOLDLOG: /'
k 23 2
# ---- 2) Menu on the card asks; say yes: the row goes away
adb logcat -c; k 82 3; k 22 1; pic m2-yes; k 23 3; shot m3-after; txt m3-after AFTERMENU
adb logcat -d | grep -E "cw forget|CW forget|cw ask" | tail -4 | sed 's/^/MENULOG: /'
fi
# ---- 3) the film's screen has a delete button that works
film; tocw 2
adb logcat -c; k 23 6; shot s1-sheet; txt s1-sheet SHEET
adb logcat -c; for i in 1 2 3; do k 21 1; done
adb logcat -d | grep -E "v2 focus|sajo-key|sajo-rows" | tail -6 | sed 's/^/SHEETFOCUS: /'
pic s2-focus; k 23 2; pic s3-ask; k 22 1; k 23 3; shot s4-after; txt s4-after AFTERSHEET
adb logcat -d | grep -E "cw forget|CW forget|cw ask" | tail -4 | sed 's/^/SHEETLOG: /'
ls $O
