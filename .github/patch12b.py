# -*- coding: utf-8 -*-
import io, sys, re
p = '.github/workflows/tvshot3.yml'
t = io.open(p, encoding='utf-8').read()
n = 0
# 1) five downs -> seven downs before shot-health
old = """            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 2
            adb exec-out screencap -p > shot-health.png
"""
new = """            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 2
            adb exec-out screencap -p > shot-health.png
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 1
            adb shell input keyevent 20
            sleep 2
            adb exec-out screencap -p > shot-qr.png
"""
if old in t:
    t = t.replace(old, new, 1); n += 1
else:
    print('MISS downs block')
if "            shot-health.png\n" in t:
    t = t.replace("            shot-health.png\n", "            shot-health.png\n            shot-qr.png\n", 1); n += 1
else:
    print('MISS files')
io.open(p, 'w', encoding='utf-8').write(t)
print('patched %d' % n)
if n != 2: sys.exit(1)
