P=com.shashti.tv; A="timeout 25 adb"
python3 srv.py & sleep 2
$A root; sleep 3; adb wait-for-device; $A shell setprop debug.shashti.tv 1; $A shell wm size 1920x1080; $A shell wm density 320
$A install -r app.apk; : > film.log
say(){ sleep 1.6; echo "$1 | $(tail -1 film.log)" | tee -a steps.txt; $A exec-out screencap -p > "y-$2.png"; }
k(){ $A shell input keyevent $1; }
$A shell am start -n $P/.MainActivity
for i in $(seq 1 30); do [ -s film.log ] && break; sleep 2; done; sleep 6
say start 0; k 22; say "RIGHT +30 (mouse locked)" 1
k 82; sleep 1; k 20; k 23; say "mouse freed" 2
k 22; k 22; say "RIGHT x2: mouse only" 3; k 23; say "OK: click pauses" 4; k 23; say "OK: click plays" 5
for i in $(seq 1 45); do echo "input keyevent 20"; done | timeout 60 adb shell; say "DOWN to the edge" 6
timeout 20 adb shell "input swipe 0 0 0 0 1; input keyevent 82"; say "MENU" 7; k 20; k 20; k 20; k 23; say "strip with the mouse free" 8; k 22; k 23; say "speed" 9; k 20
k 82; sleep 1; k 20; k 23; say "mouse locked again" 10; k 22; say "RIGHT +30" 11; k 4; k 4; say "closed" 12
adb logcat -d | grep -E 'FATAL|sajo-key.*act' | tail -40 > log.txt; kill %1; true
