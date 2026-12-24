set -x
P=com.shashti.tv
one(){ # name apk
  adb uninstall $P >/dev/null 2>&1
  adb install -r $2 || return
  adb shell pm grant $P android.permission.POST_NOTIFICATIONS
  for c in home power fullscreen call; do
    adb shell input keyevent 224; adb shell wm dismiss-keyguard; adb shell am force-stop $P; sleep 2; adb logcat -c
    adb shell am start -W -n $P/.MainActivity
    for i in $(seq 1 40); do adb logcat -d -s BGT | grep -q 'paused=false' && break; sleep 2; done
    sleep 4
    [ $c = fullscreen ] && { adb shell input tap 540 1000; sleep 5; }
    adb exec-out screencap -p > $1-$c.png
    adb shell log -t BGT "=== LEAVE $c"
    case $c in home) adb shell input keyevent 3;; *) adb shell input keyevent 26;; esac
    if [ $c = call ]; then sleep 10; adb emu gsm call 5551234; adb shell log -t BGT "=== RING"; sleep 12; adb emu gsm cancel 5551234; adb shell log -t BGT "=== CALL END"; sleep 12
    else sleep 45; fi
    adb shell dumpsys media_session | grep -A3 sajo | head -8
    adb logcat -d -s BGT > $1-$c.txt
    adb logcat -d | grep -A12 'FATAL EXCEPTION' > $1-$c-crash.txt
  done
}
one old old.apk; one new new.apk
adb shell dumpsys webviewupdate | grep -i current > webview.txt
tail -n 60 old-*.txt new-*.txt webview.txt
true
