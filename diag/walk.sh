set -u
O=out
pic(){ adb exec-out screencap -p > $O/$1.png; echo "pic $1"; }
k(){ adb shell input keyevent $1; sleep ${2:-1}; }
adb install -r app.apk
adb shell wm size 1280x720; adb shell wm density 213
adb shell pm grant com.shashti.tv android.permission.POST_NOTIFICATIONS || true
# ---- our player's control bar (1544)
adb logcat -c
timeout 60 adb shell am start -W -n com.shashti.tv/.MainActivity -e selftest 1; sleep 25
pic o00-home
adb shell input tap 1160 450; sleep 8; pic o01-sheet
k 23 3; pic o02-start-bar
sleep 6; pic o03-bar-gone
k 23 2; pic o04-paused
sleep 6; pic o05-paused-still
k 22 2; pic o06-right
k 23 1; pic o07-playing
sleep 6; pic o08-gone-again
k 19 1; pic o09-up-shows
k 21 1; pic o10-left
adb logcat -d > $O/o-log.txt
grep -E "sajo-key|SajoV2" $O/o-log.txt | grep -E "act|pos|play|osd" | tail -30 | sed 's/^/OSD: /'
grep -iE "Uncaught" $O/o-log.txt | head -5 | sed 's/^/JSERR: /'
ls $O
