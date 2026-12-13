# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b,tag):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1; print(tag+' ok')
    else: print(tag+' MISS')

RING_A = "  .card.focus{border-color:var(--gold); transform:scale(1.06); z-index:5; box-shadow:0 10px 28px rgba(0,0,0,.55)}"
RING_B = """  .card.focus{border-color:transparent; transform:scale(1.02); z-index:6;
    outline:2px solid #ffcf40; outline-offset:4px;
    box-shadow:0 10px 26px rgba(0,0,0,.5);
    transition:transform .12s ease, box-shadow .12s ease, outline-color .12s ease}
  body.light .card.focus{outline-color:#b8791a; box-shadow:0 10px 22px rgba(15,25,40,.22)}"""
rep(RING_A, RING_B, 'ring')

rep("  body:not(.phone) .card.focus{ animation:breathe 3.6s ease-in-out infinite }\n", "", 'nobreathe')

i = t.find("  function continueItems(){")
j = t.find("  function fmt(s){")
if i > 0 and j > i:
    new = """  function continueItems(){
    var data = watchData(), byKey = {}, poster = {};
    try { allCached().forEach(function(it){ if(it && it.t) poster[it.t] = it.p || ''; }); } catch(e){}
    Object.keys(data).forEach(function(u){
      var o = data[u] || {}, d = +o.d || 0, t = +o.t || 0;
      if(!(d >= 600)) return;
      if(o.contentType === 'music' || o.contentType === 'clip') return;
      var title = (o.title || u);
      var m = title.match(/^(.*?)\\s*(?:الحلقة|حلقة)\\s*([0-9]+|[٠-٩]+)/);
      var series = m ? m[1].trim() : title;
      var ep = m ? m[2] : '';
      var key = m ? ('s:' + series) : ('u:' + u);
      var at = +o.at || 0;
      var prev = byKey[key];
      if(!prev || at > prev.at){
        byKey[key] = { u:u, t:series, p:(o.poster || o.p || poster[series] || poster[title] || ''),
                       ep:ep, at:at, prog: d ? Math.min(1, t / d) : 0,
                       sub: ep ? ('الحلقة ' + ep) : '', resume:(t > 30 ? fmt(t) : '') };
      }
    });
    var items = Object.keys(byKey).map(function(k){ return byKey[k]; });
    items.sort(function(a, b){ return (b.at || 0) - (a.at || 0); });
    return items.slice(0, 20);
  }
"""
    t = t[:i] + new + t[j:]
    n += 1
    print('continue ok')
else:
    print('continue MISS')

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d' % n)
if n != 3: sys.exit(1)
