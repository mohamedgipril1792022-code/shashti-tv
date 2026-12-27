P=com.shashti.tv; A="timeout 25 adb"
python3 srv.py & sleep 2
$A root; sleep 3; adb wait-for-device; $A shell setprop debug.shashti.tv 1; $A shell wm size 1920x1080; $A shell wm density 320
$A install -r app.apk; : > film.log
say(){ sleep 1.6; echo "$1 | $(tail -1 film.log)" | tee -a steps.txt; $A exec-out screencap -p > "y-$2.png"; }
k(){ $A shell input keyevent $1; }
$A shell am start -n $P/.MainActivity
for i in $(seq 1 30); do [ -s film.log ] && break; sleep 2; done; sleep 6
say start 0; k 22; say "RIGHT +30" 1; k 22; say "RIGHT +30" 2; k 21; say "LEFT -30" 3; k 23; say "OK pause" 4; k 23; say "OK play" 5
$A shell input keyevent --longpress 23; say "OK held: menu" 6; k 4; sleep 1
k 19; say "UP strip" 7; k 22; k 23; say "speed 1.25" 8; k 20; k 82; say "MENU" 9; k 4; sleep 1; k 4; say "BACK" 10; k 4; sleep 2; say "BACK closes" 11
adb logcat -d | grep -E 'FATAL|sajo-key.*act' | tail -40 > log.txt; kill %1; true
