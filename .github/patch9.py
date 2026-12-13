# -*- coding: utf-8 -*-
import io, sys
p = '.github/workflows/tvshot.yml'
t = io.open(p, encoding='utf-8').read()
n = 0
a1 = "            adb shell input tap 134 67\n"
b1 = "            adb shell input tap 626 68\n"
if a1 in t: t = t.replace(a1, b1, 1); n += 1
else: print('MISS tap')
a2 = "            adb exec-out screencap -p > shot-tv2.png\n"
b2 = a2 + "            adb shell input tap 626 68\n            sleep 3\n            adb exec-out screencap -p > shot-settings.png\n            adb shell input keyevent 20\n            sleep 1\n            adb exec-out screencap -p > shot-settings2.png\n"
if a2 in t: t = t.replace(a2, b2, 1); n += 1
else: print('MISS shot')
a3 = "            shot-tv2.png\n"
b3 = "            shot-tv2.png\n            shot-settings.png\n            shot-settings2.png\n"
if a3 in t: t = t.replace(a3, b3, 1); n += 1
else: print('MISS files')
io.open(p, 'w', encoding='utf-8').write(t)
print('patched %d' % n)
if n != 3: sys.exit(1)
