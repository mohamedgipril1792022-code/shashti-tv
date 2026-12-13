# -*- coding: utf-8 -*-
import io,sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b):
    global t,n
    if a in t:
        t=t.replace(a,b,1); n+=1
    else:
        print('MISS: '+a[:60])

A1="  .about{color:var(--dim); font-size:14px; margin-top:26px}"
B1=A1+u"""
  /* ---------- الشكل المتفرد ---------- */
  #heroWrap{margin:4px 0 6px}
  .hero{position:relative; height:286px; border-radius:22px; overflow:hidden; background:var(--row);
    border:2px solid transparent; transition:transform .18s, border-color .18s}
  .hero img{position:absolute; inset:0; width:100%; height:100%; object-fit:cover; opacity:.92}
  .hero .shade{position:absolute; inset:0;
    background:linear-gradient(270deg, rgba(8,12,18,.95) 0%, rgba(8,12,18,.72) 44%, rgba(8,12,18,.04) 100%)}
  .hero .hi{position:absolute; inset-inline-end:34px; bottom:24px; max-width:58%; z-index:2}
  .hero .k{font-size:14px; letter-spacing:.16em; color:var(--gold); margin-bottom:8px}
  .hero h1{margin:0 0 8px; font-size:36px; line-height:1.15}
  .hero .hm{font-size:16px; color:var(--dim)}
  .hero .ok{margin-top:14px; display:inline-block; background:var(--gold); color:#141a22; font-weight:700;
    padding:8px 20px; border-radius:999px; font-size:16px}
  .hero.focus{border-color:var(--gold); transform:scale(1.012); animation:breathe 3.6s ease-in-out infinite}
  .row h2{position:relative; padding-inline-start:15px}
  .row h2:before{content:''; position:absolute; inset-inline-start:0; top:50%; transform:translateY(-50%);
    width:5px; height:62%; background:var(--gold); border-radius:3px}
  @keyframes breathe{
    0%,100%{ box-shadow:0 0 0 2px var(--gold), 0 0 16px rgba(255,213,79,.18) }
    50%{ box-shadow:0 0 0 2px var(--gold), 0 0 40px rgba(255,213,79,.42) } }
  body:not(.phone) .card.focus{ animation:breathe 3.6s ease-in-out infinite }
  body.light .hero .shade{background:linear-gradient(270deg, rgba(238,242,248,.97) 0%, rgba(238,242,248,.82) 44%, rgba(238,242,248,.04) 100%)}
  body.light .hero .ok{color:#fff}
  body:before{content:''; position:fixed; inset:-20%; z-index:-1; pointer-events:none;
    background:radial-gradient(40% 40% at 20% 12%, rgba(224,6,19,.15), transparent 62%),
               radial-gradient(46% 46% at 84% 82%, rgba(255,213,79,.10), transparent 62%);
    animation:drift 34s ease-in-out infinite alternate}
  @keyframes drift{ from{transform:translate3d(-2%,-1%,0) scale(1)} to{transform:translate3d(3%,2%,0) scale(1.08)} }"""
rep(A1,B1)

A2="  var rows = [], cur = { r:0, i:0 }, mode = 'rows';"
B2=u"""  var rows = [], cur = { r:0, i:0 }, mode = 'rows';
  var HERO = null, heroFilled = false;

  function fillHero(it){
    if(heroFilled || !HERO || !it || !it.p || it.yt || it.ext) return;
    heroFilled = true;
    var h = document.createElement('div');
    h.className = 'hero';
    h.setAttribute('tabindex', '0');
    h.innerHTML = '<img src="' + esc(it.p) + '"><div class="shade"></div>' +
      '<div class="hi"><div class="k">' + u'مختار لك' + '</div><h1>' + esc(it.t) + '</h1>' +
      (it.sub ? '<div class="hm">' + esc(it.sub) + '</div>' : '') +
      '<div class="ok">' + u'▶ شغّل' + '</div></div>';
    h.addEventListener('click', function(){ openItem(it); });
    HERO.el.innerHTML = '';
    HERO.el.appendChild(h);
    HERO.items = [{ el:h, data:it }];
    log('hero ' + it.t);
  }"""
rep(A2,B2)

A3="""    rows = [];
    ROWS_EL.innerHTML = '';
    siteOk();"""
B3=u"""    rows = [];
    ROWS_EL.innerHTML = '';
    heroFilled = false;
    var oldH = document.getElementById('heroWrap');
    if(oldH) oldH.parentNode.removeChild(oldH);
    var hw = document.createElement('div'); hw.id = 'heroWrap';
    ROWS_EL.parentNode.insertBefore(hw, ROWS_EL);
    HERO = { el:hw, strip:hw, items:[], loaded:true };
    rows.push(HERO);
    siteOk();"""
rep(A3,B3)

A4="""    log('row items=' + items.length);"""
B4=u"""    try {
      if(!heroFilled){
        var hi = items.filter(function(x){ return x.p && !x.yt && !x.ext; })[0];
        if(hi) fillHero(hi);
      }
    } catch(e){ log('hero ERR ' + e); }
    log('row items=' + items.length);"""
rep(A4,B4)

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d len %d' % (n, len(t)))
if n != 4: sys.exit(1)
