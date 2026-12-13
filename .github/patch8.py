# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1
    else: print('MISS: '+a[:70])

# CSS
A1 = "  #toast{position:fixed;"
B1 = """  .hrow{display:flex; align-items:center; justify-content:space-between; gap:14px;
    padding:9px 4px; border-bottom:1px solid rgba(140,160,190,.16); font-size:17px}
  body.light .hrow{border-bottom-color:#e3eaf3}
  .hrow .hn{color:var(--ink)}
  .hrow .hs{color:var(--dim); font-size:15px}
  .hrow .hs b{font-weight:700}
  .hrow .hs b.ok{color:#37c46f}
  .hrow .hs b.bad{color:#ff6b6b}
  #toast{position:fixed;"""
rep(A1,B1)

# healthCheck before settings()
A2 = "  function settings(){"
B2 = """  function healthCheck(){
    var box = document.getElementById('health');
    if(!box) return;
    box.innerHTML = OUR_SITES.map(function(s, i){
      return '<div class="hrow" id="h' + i + '"><span class="hn">' + esc(s[0]) + '</span>' +
             '<span class="hs">…</span></div>';
    }).join('');
    OUR_SITES.forEach(function(s, i){
      var t0 = Date.now();
      raw(s[1]).then(function(h){
        var ms = Date.now() - t0;
        var row = document.getElementById('h' + i);
        if(!row) return;
        var ok = !!(h && h.length > 200);
        row.querySelector('.hs').innerHTML = ok
          ? '<b class="ok">شغال</b> · ' + ms + ' مللي'
          : '<b class="bad">واقف</b> · ' + ms + ' مللي';
      });
    });
    log('health check started');
  }

  function settings(){"""
rep(A2,B2)

# settings HTML section
A3 = "      '<div class=\"sect\">المشغل والتحميل</div>' +"
B3 = """      '<div class="sect">صحة المواقع</div>' +
      '<div class="field"><span>افحص المواقع</span><button class="btn foc" id="hchk">افحص تاني</button></div>' +
      '<div id="health"></div>' +

      '<div class="sect">المشغل والتحميل</div>' +"""
rep(A3,B3)

# wiring
A4 = "    var rl = sheet.querySelector('#reload');"
B4 = """    var hb = sheet.querySelector('#hchk');
    if(hb) hb.addEventListener('click', function(){ healthCheck(); });
    try { healthCheck(); } catch(e){ log('health ERR ' + e); }
    var rl = sheet.querySelector('#reload');"""
rep(A4,B4)

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d len %d uq %d' % (n, len(t), t.count("u'")))
if n!=4: sys.exit(1)
