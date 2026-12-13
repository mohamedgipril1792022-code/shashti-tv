# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1
    else: print('MISS: '+a[:70])

# 1) noteFollowEps
A1 = """    jset('v2follow', f.slice(0, 60));
    return i < 0;
  }"""
B1 = """    jset('v2follow', f.slice(0, 60));
    return i < 0;
  }
  /* شارة «حلقة جديدة»: بنقارن عدد حلقات المسلسل آخر مرة اتفتح فيها */
  function noteFollowEps(u, count){
    if(!u || !count) return;
    var f = follows(), ch = false;
    f.forEach(function(x){
      if(x.u !== u) return;
      if(x.newBadge){ x.newBadge = ''; ch = true; }
      if(x.eps === undefined){ x.eps = count; ch = true; }
      else if(count > x.eps){
        x.newBadge = '+' + (count - x.eps) + ' جديدة';
        x.eps = count; ch = true;
      }
    });
    if(ch) jset('v2follow', f);
  }"""
rep(A1,B1)

# 2) call it in openItem
A2 = "      log('item ' + t + ' watch=' + watch + ' quals=' + ((d && d.quals) || []).join(','));"
B2 = """      log('item ' + t + ' watch=' + watch + ' quals=' + ((d && d.quals) || []).join(','));
      try { if(it.eps && it.eps.length) noteFollowEps(it.u, it.eps.length); } catch(e){ log('followEps ERR ' + e); }"""
rep(A2,B2)

# 3) «بتتابع» first row
A3 = """    var cw = continueItems();
    var r1 = addRow('كمّل اللي بدأته');
    r1.loaded = true;
    fillRow(r1, cw, { empty:'لسه مفيش حاجة بدأتها — أول حاجة تشوفها هتظهر هنا' });


    var fl = follows();
    if(fl.length){
      var rf = addRow('بتتابع');
      rf.loaded = true;
      fillRow(rf, fl.map(function(f){ return { u:f.u, t:f.t, p:f.p, badge:f.newBadge || '' }; }));
    }"""
B3 = """    var fl = follows();
    if(fl.length){
      var rf = addRow('بتتابع');
      rf.loaded = true;
      fillRow(rf, fl.map(function(f){ return { u:f.u, t:f.t, p:f.p, badge:f.newBadge || '' }; }));
    }

    var cw = continueItems();
    var r1 = addRow('كمّل اللي بدأته');
    r1.loaded = true;
    fillRow(r1, cw, { empty:'لسه مفيش حاجة بدأتها — أول حاجة تشوفها هتظهر هنا' });"""
rep(A3,B3)

# 4) opaque sheet
A4 = "background:rgba(4,7,10,.94)"
B4 = "background:rgba(4,7,10,.99)"
rep(A4,B4)

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d len %d uq %d' % (n, len(t), t.count("u'")))
if n!=4: sys.exit(1)
