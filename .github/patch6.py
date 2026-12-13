# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1
    else: print('MISS: '+a[:60])

A1 = """    HERO.items = [{ el:h, data:it }];
    log('hero ' + it.t);
  }"""
B1 = """    HERO.items = [{ el:h, data:it }];
    if(h && h.classList.contains('focus')) { /* keep focus ring */ }
    log('hero ' + it.t);
  }

  function defaultHero(){
    if(!HERO || heroFilled || HERO.items.length) return;
    var h = document.createElement('div');
    h.className = 'hero heroHome';
    h.setAttribute('tabindex', '0');
    h.innerHTML = '<div class="shade"></div>' +
      '<div class="hi"><div class="k">ساجو TV</div><h1>أفلام ومسلسلات ومباريات</h1>' +
      '<div class="hm">اختار صف من تحت، أو ابحث فوق</div><div class="ok">▶ ابدأ</div></div>';
    h.addEventListener('click', function(){ var q = document.getElementById('q'); if(q) q.focus(); });
    HERO.el.innerHTML = '';
    HERO.el.appendChild(h);
    HERO.items = [{ el:h, data:null }];
    log('hero default');
  }"""
rep(A1,B1)

A2 = """    try { renderMatches(); } catch(e){}
    try { matchRefresh(false); } catch(e){}"""
B2 = A2 + """
    try { defaultHero(); } catch(e){ log('heroDefault ERR ' + e); }"""
rep(A2,B2)

A3 = "  .hero .ok{margin-top:14px;"
B3 = """  .heroHome{background:radial-gradient(120% 140% at 85% 10%, #24304a 0%, #131b28 55%, #0d141d 100%)}
  .heroHome .shade{background:linear-gradient(270deg, rgba(8,12,18,.35) 0%, rgba(8,12,18,.05) 100%)}
  body.light .heroHome{background:radial-gradient(120% 140% at 85% 10%, #dfe8f6 0%, #eef2f8 60%, #ffffff 100%)}
  body.light .heroHome .shade{background:linear-gradient(270deg, rgba(255,255,255,.35) 0%, rgba(255,255,255,.05) 100%)}
  .hero .ok{margin-top:14px;"""
rep(A3,B3)

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d len %d uquote %d' % (n, len(t), t.count("u'")))
if n!=3: sys.exit(1)
