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
# ---- 1) the «امسح الكل» card at the end of the row
film; tocw 1; shot a1-row; txt a1-row ROW
adb logcat -c; k 21 1; adb logcat -d | grep -E "v2 focus" | tail -1 | sed 's/^/ALLFOCUS: /'
k 23 2; pic a2-ask; k 22 1; adb logcat -d | grep -E "v2 focus" | tail -1 | sed 's/^/YESFOCUS: /'; k 23 3; shot a3-after; txt a3-after AFTERALL
adb logcat -d | grep -E "cw forget|CW forget|cw ask" | tail -4 | sed 's/^/ALLLOG: /'
# ---- 2) the same film played again a little: it stays off the list
film; shot a4-again; txt a4-again AGAIN
adb logcat -d | grep -E "CW |cw " | tail -4 | sed 's/^/AGAINLOG: /'
ls $O
