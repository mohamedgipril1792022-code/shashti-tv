# -*- coding: utf-8 -*-
import io
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
done=[]
def rep(a,b,tag):
    global t
    if a in t:
        t=t.replace(a,b,1); done.append(tag)
    else:
        done.append(tag+':MISS')

rep("background:rgba(4,7,10,.99)", "background:#04070a", 'sheet-dark')
rep("body.light .sheet{ background:rgba(248,250,253,.99); color:var(--ink) }",
    "body.light .sheet{ background:#f8fafd; color:var(--ink) }", 'sheet-light')
rep("  #toast{position:fixed;",
    """  .qrbox{display:flex; align-items:center; gap:18px; margin:6px 0 4px}
  .qrbox img{width:180px; height:180px; background:#fff; padding:8px; border-radius:12px}
  .qrh{color:var(--dim); font-size:15px; line-height:1.5; max-width:420px}
  #toast{position:fixed;""", 'qr-css')
rep("""      '<div class="about">ساجو TV — ' + esc(ver || '') + '</div>';""",
    """      '<div class="sect">عن التطبيق</div>' +
      '<div class="qrbox"><img id="qr" alt="" src="https://api.qrserver.com/v1/create-qr-code/?size=220x220&data=' +
        encodeURIComponent(DL_URL) + '">' +
        '<div class="qrh">امسح الكود بالموبايل عشان تفتح صفحة التحميل</div></div>' +
      '<div class="about">ساجو TV — ' + esc(ver || '') + '</div>';""", 'qr-html')
rep("  var rows = [], cur = { r:0, i:0 }, mode = 'rows';",
    """  var DL_URL = 'https://github.com/mohamedgipril1792022-code/shashti-tv/releases/tag/latest';
  var rows = [], cur = { r:0, i:0 }, mode = 'rows';""", 'dl-url')
io.open(p,'w',encoding='utf-8').write(t)

# tvshot3: 7 downs + qr shot (idempotent by marker)
q='.github/workflows/tvshot3.yml'
try:
    w=io.open(q,encoding='utf-8').read()
    if 'shot-qr.png' not in w:
        anchor = "            adb exec-out screencap -p > shot-health.png\n"
        extra = """            adb shell input keyevent 20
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
        if anchor in w:
            w = w.replace(anchor, anchor + extra, 1)
            w = w.replace("            shot-health.png\n", "            shot-health.png\n            shot-qr.png\n", 1)
            io.open(q,'w',encoding='utf-8').write(w)
            done.append('tvshot-qr')
        else:
            done.append('tvshot-qr:MISS')
    else:
        done.append('tvshot-qr:already')
except Exception as e:
    done.append('tvshot-ERR')
print('|'.join(done))
