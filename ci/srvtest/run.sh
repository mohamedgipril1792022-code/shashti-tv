P=com.shashti.tv
M='https://myseed.sbs/%d9%85%d8%b3%d9%84%d8%b3%d9%84-the-murder-of-jonbenet-ramsey-s1-eps6/watch/'
W='https://myseed.sbs/%d9%85%d8%b3%d9%84%d8%b3%d9%84-emily-in-paris-s6-eps10/watch/'
A="timeout 25 adb"
$A install -r app.apk; $A shell pm grant $P android.permission.POST_NOTIFICATIONS
go(){ # name url noblock
  $A shell am force-stop $P; sleep 1; $A logcat -c
  $A shell am start -n $P/.MainActivity -e testurl "$2" $3
  for t in 40 40 35; do sleep $t; timeout 15 adb exec-out screencap -p > $1-$t.png; done
  timeout 40 adb logcat -d -s SRV sajo-ad > $1.txt; tail -n 3 $1.txt
}
go phone-block-W "$W" ""
go phone-noblock-W "$W" "-e noblock 1"
go phone-block-M "$M" ""
true
