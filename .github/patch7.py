# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1
    else: print('MISS: '+a[:60])

rep(".hero{position:relative; height:286px;", ".hero{position:relative; height:240px;")
rep("background:linear-gradient(270deg, rgba(8,12,18,.95) 0%, rgba(8,12,18,.72) 44%, rgba(8,12,18,.04) 100%)",
    "background:linear-gradient(to right, rgba(8,12,18,.95) 0%, rgba(8,12,18,.72) 44%, rgba(8,12,18,.04) 100%)")
rep("body.light .hero .shade{background:linear-gradient(270deg, rgba(238,242,248,.97) 0%, rgba(238,242,248,.82) 44%, rgba(238,242,248,.04) 100%)}",
    "body.light .hero .shade{background:linear-gradient(to right, rgba(238,242,248,.97) 0%, rgba(238,242,248,.82) 44%, rgba(238,242,248,.04) 100%)}")
rep(".hero .hi{position:absolute; inset-inline-end:34px; bottom:24px; max-width:58%; z-index:2}",
    ".hero .hi{position:absolute; inset-inline-end:34px; bottom:22px; max-width:56%; z-index:2; text-shadow:0 2px 10px rgba(0,0,0,.35)}")
rep(".hero h1{margin:0 0 8px; font-size:36px; line-height:1.15}",
    ".hero h1{margin:0 0 8px; font-size:33px; line-height:1.15}")
io.open(p,'w',encoding='utf-8').write(t)
print('patched %d len %d' % (n, len(t)))
if n!=5: sys.exit(1)
