P=com.shashti.tv
python3 srv.py & sleep 2
adb root; sleep 3; adb wait-for-device
adb shell setprop debug.shashti.tv 1; adb shell getprop debug.shashti.tv
adb shell wm size 1920x1080; adb shell wm density 320
adb install -r app.apk; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
say(){ sleep 1.6; echo "$1 | $(tail -1 film.log)" | tee -a steps.txt; adb exec-out screencap -p > "$C-$2.png"; }
k(){ adb shell input keyevent $1; }
for C in page frame; do
  adb shell am force-stop $P; sleep 1
  U=http://10.0.2.2:8001/player; [ $C = frame ] && U=http://10.0.2.2:8000/site
  echo "=== $C" >> steps.txt; : > film.log
  adb shell am start -W -n $P/.MainActivity -e testurl $U
  for i in $(seq 1 30); do [ -s film.log ] && break; sleep 2; done; sleep 6
  if [ $C = frame ]; then k 23; sleep 6; fi
  say "start" 0
  k 19; say "UP: strip focused on skip" 1
  k 23; say "OK: +85" 2
  k 22; k 23; say "RIGHT OK: 1.25" 3
  k 23; say "OK: 1.5" 4
  k 23; say "OK: 2" 5
  k 23; say "OK: back to 1" 6
  k 20; say "DOWN: strip left" 7
  k 22; say "RIGHT: +30 as before" 8
  k 23; say "OK: pause as before, strip passive" 9
  sleep 5; say "5 s later: strip gone" 10
  k 23; say "OK: plays" 11
  k 82; sleep 2; say "MENU" 12
  k 20; k 20; k 20; k 23; say "third line: strip" 13
  k 4; say "BACK: leaves the strip only" 14
  k 82; sleep 2; k 20; k 23; say "mouse freed" 15
  k 19; say "UP: moves the mouse, no strip" 16
  k 82; sleep 2; k 20; k 20; k 20; k 23; say "menu: strip with the mouse free" 17
  k 23; say "OK: +85" 18
  k 20; say "DOWN: back to the mouse" 19
  k 82; sleep 2; k 20; k 23; sleep 1
done
adb logcat -d | grep -E 'sajo-key.*act|FATAL|AndroidRuntime' | tail -80 > log.txt
cat steps.txt; kill %1; true
