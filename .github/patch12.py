# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1
    else: print('MISS: '+a[:70])

rep("background:rgba(4,7,10,.99)", "background:#04070a")
rep("body.light .sheet{ background:rgba(248,250,253,.99); color:var(--ink) }",
    "body.light .sheet{ background:#f8fafd; color:var(--ink) }")

A3 = "  #toast{position:fixed;"
B3 = """  .qrbox{display:flex; align-items:center; gap:18px; margin:6px 0 4px}
  .qrbox img{width:180px; height:180px; background:#fff; padding:8px; border-radius:12px}
  .qrh{color:var(--dim); font-size:15px; line-height:1.5; max-width:420px}
  #toast{position:fixed;"""
rep(A3,B3)

A4 = """      '<div class="about">ساجو TV — ' + esc(ver || '') + '</div>';"""
B4 = """      '<div class="sect">عن التطبيق</div>' +
      '<div class="qrbox"><img id="qr" alt="" src="https://api.qrserver.com/v1/create-qr-code/?size=220x220&data=' +
        encodeURIComponent(DL_URL) + '">' +
        '<div class="qrh">امسح الكود بالموبايل عشان تفتح صفحة التحميل</div></div>' +
      '<div class="about">ساجو TV — ' + esc(ver || '') + '</div>';"""
rep(A4,B4)

# DL_URL constant near the top of the script
A5 = "  var rows = [], cur = { r:0, i:0 }, mode = 'rows';"
B5 = """  var DL_URL = 'https://github.com/mohamedgipril1792022-code/shashti-tv/releases/tag/latest';
  var rows = [], cur = { r:0, i:0 }, mode = 'rows';"""
rep(A5,B5)

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d len %d uq %d' % (n, len(t), t.count("u'")))
if n!=5: sys.exit(1)
