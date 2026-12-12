# v1383: TV-safe posters, language chips in the grid, Netflix-style hold-to-seek. Run after ci/stamp.py.
import io, sys
p = sys.argv[1] if len(sys.argv) > 1 else "web/index.html"
s = io.open(p, encoding="utf-8").read()
if "sajo-cw1383" in s:
    print("cw1383 already present"); raise SystemExit(0)
done = []
def one(name, old, new):
    global s
    if s.count(old) != 1:
        print("SKIP " + name + " (" + str(s.count(old)) + "x)"); return
    s = s.replace(old, new, 1); done.append(name)

one("card",
    "  var src=(im&&im.p)||x.img||'';   /* sajo-cw1381: بوستر IMDb بالاسم الأول، وبعده صورة الموقع */\n  if(src){var i=document.createElement('img');i.src=src;i.alt='';i.dataset.p='1';p.appendChild(i)}\n  else{var l=document.createElement('div');l.className='ltr';l.textContent=String(x.t||'?').trim().charAt(0)||'?';p.appendChild(l)}",
    "  /* sajo-cw1383: بوستر IMDb ← صورة الكارت عند الموقع ← كارت الحرف، والتبديل بيحصل لو الصورة نفسها فشلت */\n  var srcs=[];try{if(im&&im.p)srcs.push(String(im.p));if(x.i)srcs.push(String(x.i));if(x.img)srcs.push(String(x.img))}catch(e){}\n  var l=document.createElement('div');l.className='ltr';l.textContent=String(x.t||'?').trim().charAt(0)||'?';p.appendChild(l);\n  if(srcs.length){\n    var i=document.createElement('img');i.alt='';i.style.display='none';i.dataset.p='1';\n    var kk=0;\n    i.onload=function(){i.style.display='';if(l&&l.parentNode)l.parentNode.removeChild(l);ugPosterLog(x.t,'loaded:'+(kk===0?((im&&im.p)?'imdb':'site'):'fallback'))};\n    i.onerror=function(){kk++;if(kk<srcs.length){i.src=srcs[kk]}else{if(!l.parentNode)p.appendChild(l);if(i.parentNode)i.parentNode.removeChild(i);ugPosterLog(x.t,'none')}};\n    i.src=srcs[0];p.insertBefore(i,p.firstChild);\n  }else{ugPosterLog(x.t,'none')}")

one("helpers",
    "function ugCard(x){",
    "var UGPL=0;\nfunction ugPosterLog(t,how){try{if(UGPL>=10)return;UGPL++;if(window.Android&&Android.diag)Android.diag('GRID poster='+how+' | '+String(t||'').slice(0,40))}catch(e){}}\nfunction ugLang(x){\n  var c=ugCat(x),t=String((x&&x.t)||''),u=String((x&&x.u)||'');\n  if(c==='str')return 'tr';\n  if(/تركي|تركى|turkish|torki/i.test(t+' '+u))return 'tr';\n  if(c==='sar'||c==='mar')return 'ar';\n  if(c==='sfr'||c==='mfr')return 'en';\n  if(/[\\u0600-\\u06FF]/.test(t))return 'ar';\n  return /[A-Za-z]{4}/.test(t)?'en':'ar';\n}\nfunction ugCard(x){")

one("filter",
    "    if(f!=='all'&&ugKind(ugCat(x))!==f)return false;",
    "    if(f!=='all'&&ugKind(ugCat(x))!==f)return false;\n    if(UG.lang!=='all'&&ugLang(x)!==UG.lang)return false;   /* sajo-cw1383 */")

one("langrow",
    "    +'</div><div class=\"ugbody\"></div>';",
    "    +'</div>'\n    +'<div class=\"uglangs\"><span class=\"uglab\">اللغة:</span>'\n      +'<button class=\"uglang on\" data-l=\"all\" data-nav>الكل</button>'\n      +'<button class=\"uglang\" data-l=\"ar\" data-nav>عربي</button>'\n      +'<button class=\"uglang\" data-l=\"en\" data-nav>إنجليزي</button>'\n      +'<button class=\"uglang\" data-l=\"tr\" data-nav>تركي</button></div>'\n    +'<div class=\"ugbody\"></div>';")

one("langbind",
    "  var qi=d.querySelector('#ugQ');",
    "  [].forEach.call(d.querySelectorAll('.uglang'),function(c){\n    c.onclick=function(){\n      UG.lang=c.dataset.l;\n      [].forEach.call(d.querySelectorAll('.uglang'),function(x){x.classList.toggle('on',x===c)});\n      ugRender();\n    };\n  });\n  var qi=d.querySelector('#ugQ');")

one("langcss",
    ".ugmore{padding:18px 0 26px;text-align:center;font:700 17px Cairo,sans-serif;color:#9c8d90}",
    ".ugmore{padding:18px 0 26px;text-align:center;font:700 17px Cairo,sans-serif;color:#9c8d90}\n.uglangs{display:flex;align-items:center;gap:10px;flex:0 0 auto;padding:2px 2px 6px}\n.uglab{font:700 15px Cairo,sans-serif;color:#9c8d90}\n.uglang{font:800 15px Cairo,sans-serif;padding:6px 16px;border-radius:999px;background:#161b19;border:1px solid #2a3a35;color:#cfc3c5}\n.uglang.on{background:#e50914;border-color:#e50914;color:#fff}")

one("imdbimg",
    "    const b=String(r2.body||'');",
    "    const b=String(r2.body||'');\n    if(!poster){const mi=b.match(/\"image\"\\s*:\\s*\"(https:\\/\\/m\\.media-amazon\\.com[^\"]+)\"/);if(mi)poster=mi[1].replace(/\\\\\\//g,'/')}   /* sajo-cw1383 */")

one("uglang",
    "var UG={open:0,filter:'all',q:'',busy:0};",
    "var UG={open:0,filter:'all',q:'',busy:0,lang:'all'};   /* sajo-cw1383 */")

one("plreset",
    "  var all=ugAll(),q=UG.q.trim().toLowerCase(),f=UG.filter;",
    "  UGPL=0;   /* sajo-cw1383: نبدأ عدّاد اللوج من أول كل رسم */\n  var all=ugAll(),q=UG.q.trim().toLowerCase(),f=UG.filter;")

one("plhold",
    "</body>",
    "\n<script>\n/* sajo-cw1383b: تقديم زي نتفليكس — ضغط مستمر بيحرّك المؤشر وبيتسارع، ومؤشر على الشاشة، والتطبيق عند السيب */\n(function(){\n  if(window.__plHold)return;window.__plHold=1;\n  var box=null,tm=null,active=false,dir=0,base=0,delta=0,t0=0,spd=0;\n  function vid(){var v=document.getElementById('plyV');if(!v)return null;var p=document.getElementById('ply');if(p&&p.hidden)return null;return v}\n  function fmt(s){s=Math.max(0,Math.round(s));var h=Math.floor(s/3600),m=Math.floor((s%3600)/60),x=s%60;return (h?h+':':'')+(h?String(m).padStart(2,'0'):m)+':'+String(x).padStart(2,'0')}\n  function show(){\n    if(!box){box=document.createElement('div');box.id='plSeek';\n      box.style.cssText='position:fixed;left:50%;bottom:11vh;transform:translateX(-50%);z-index:99999;background:rgba(10,10,10,.88);border:1px solid rgba(255,255,255,.2);border-radius:16px;padding:14px 26px;font:900 30px Cairo,sans-serif;color:#fff;direction:ltr;display:flex;align-items:center;gap:14px;box-shadow:0 12px 30px rgba(0,0,0,.6)';\n      document.body.appendChild(box)}\n    var v=vid();if(!v)return;\n    var tgt=Math.max(0,Math.min((v.duration||0)||1e9,base+delta));\n    box.innerHTML='<span style=\"opacity:.85\">'+(dir>0?'⏩':'⏪')+'</span><span>'+fmt(tgt)+'</span><span style=\"font-size:20px;opacity:.75\">'+(delta>=0?'+':'−')+fmt(Math.abs(delta))+'</span>';\n  }\n  function hide(){if(box){box.remove();box=null}}\n  function apply(){var v=vid();if(!v)return;try{v.currentTime=Math.max(0,Math.min((v.duration||0)-0.5,base+delta))}catch(e){}}\n  function stop(){if(tm){clearTimeout(tm);tm=null}}\n  function tick(){\n    var held=Date.now()-t0;\n    spd=Math.min(45,5+Math.floor(held/450)*5);   /* يتسارع كل نص ثانية: 5 ← 45 ثانية في التكة */\n    delta+=dir*spd;\n    show();\n    tm=setTimeout(tick,200);\n  }\n  function start(d){\n    var v=vid();if(!v)return;\n    if(!active){active=true;dir=d;base=v.currentTime||0;delta=0;t0=Date.now();show();tm=setTimeout(tick,320)}\n    else if(dir!==d){dir=d;show()}\n  }\n  function end(){\n    if(!active)return;\n    active=false;stop();\n    if(Date.now()-t0<220){var v=vid();if(v){try{v.currentTime=Math.max(0,Math.min((v.duration||0)-0.5,(v.currentTime||0)+dir*10))}catch(e){}}}   /* دوسة واحدة = ١٠ ثواني */\n    else apply();\n    show();setTimeout(hide,650);\n    try{if(window.Android&&Android.diag)Android.diag('SEEK '+(dir>0?'+':'-')+Math.round(delta)+'s')}catch(e){}\n  }\n  try{\n    var orig=window.playerKeys;\n    if(orig)document.removeEventListener('keydown',orig,true);\n    document.addEventListener('keydown',function(e){\n      var k=e.key;\n      if(k==='ArrowRight'||k==='ArrowLeft'){\n        if(!vid())return orig?orig.call(window,e):undefined;\n        e.preventDefault();e.stopImmediatePropagation();\n        start(k==='ArrowRight'?1:-1);\n        return;\n      }\n      if(active)end();\n      return orig?orig.call(window,e):undefined;\n    },true);\n    document.addEventListener('keyup',function(e){\n      if(e.key==='ArrowRight'||e.key==='ArrowLeft'){if(active){e.preventDefault();e.stopImmediatePropagation();end()}}\n    },true);\n    document.addEventListener('visibilitychange',function(){if(document.hidden&&active){stop();hide();active=false}});\n  }catch(e){}\n})();\n</script>\n</body>")

io.open(p, "w", encoding="utf-8").write(s)
print("cw1383: " + (", ".join(done) if done else "nothing"))
