P=com.shashti.tv
M='https://myseed.sbs/%d9%85%d8%b3%d9%84%d8%b3%d9%84-the-murder-of-jonbenet-ramsey-s1-eps6/watch/'
W='https://myseed.sbs/%d9%85%d8%b3%d9%84%d8%b3%d9%84-emily-in-paris-s6-eps10/watch/'
adb root; sleep 3; adb wait-for-device; adb install -r app.apk; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell wm size 1920x1080; adb shell wm density 320
go(){ # name tv url extras tap
  adb shell setprop debug.shashti.tv $2; adb shell am force-stop $P; sleep 1; adb logcat -c
  adb shell am start -W -n $P/.MainActivity -e testurl "$3" $4
  if [ "$5" = 1 ]; then sleep 55; adb exec-out screencap -p > $1-a.png; adb shell input keyevent 23; sleep 25; adb exec-out screencap -p > $1-b.png; adb shell input keyevent 23; sleep 45; adb exec-out screencap -p > $1-c.png; else sleep 75; fi
  adb logcat -d -s SRV sajo-play sajo-ad AndroidRuntime | tail -n 700 > $1.txt
}
go own-murder 1 "$M" "-e own 1" 0
go own-emily 1 "$W" "-e own 1" 0
go tv-block 1 "$M" "" 1
go tv-noblock 1 "$M" "-e noblock 1" 1
go phone-block 0 "$W" "" 1
true
