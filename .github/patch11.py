# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1
    else: print('MISS: '+a[:70])

# helper
A1 = "  function renderMatches(){"
B1 = """  function openInApp(u){
    if(!u || u === '#') return;
    log('open in app ' + u);
    location.href = u;
  }

  function renderMatches(){"""
rep(A1,B1)

# the ysscores card: div instead of a[target=_blank]
A2 = """    var ys = document.createElement('a');
    ys.className = 'mcard';
    ys.href = 'https://www.ysscores.com/ar/home';
    ys.target = '_blank';
    ys.rel = 'noopener';
    ys.setAttribute('tabindex', '0');"""
B2 = """    var ys = document.createElement('div');
    ys.className = 'mcard';
    ys.setAttribute('tabindex', '0');
    ys.addEventListener('click', function(){ openInApp('https://www.ysscores.com/ar/home'); });"""
rep(A2,B2)

A3 = "    MROW.items.push({ el:ys, data:{ u:ys.href, t:'يلا شوت' } });"
B3 = "    MROW.items.push({ el:ys, data:{ u:'https://www.ysscores.com/ar/home', t:'يلا شوت' } });"
rep(A3,B3)

# match cards
A4 = """      var a = document.createElement('a');
      a.className = 'mcard';
      a.href = m.link || '#';
      a.target = '_blank';
      a.rel = 'noopener';
      a.setAttribute('tabindex', '0');"""
B4 = """      var a = document.createElement('div');
      a.className = 'mcard';
      a.setAttribute('tabindex', '0');
      a.addEventListener('click', function(){ openInApp(m.link || 'https://www.ysscores.com/ar/home'); });"""
rep(A4,B4)

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d len %d uq %d' % (n, len(t), t.count("u'")))
if n!=4: sys.exit(1)
