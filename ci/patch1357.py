# Sajo TV build patches: launcher + YouTube. Committed once so the workflow file stays small.
# usage: python3 ci/patch1357.py apk | pages
import io, sys

STEPS = {}
STEPS['cw1356'] = [
    ("cw1356",
     "function renderNow(){bgN=0;",
     "function renderNow(){bgN=0;try{if(!window.__cwStart&&window.Android&&Android.diag){window.__cwStart=1;"
     "Android.diag('CW start items='+items.size+' cont='+[...items.values()].filter(o=>o.kind==='cont').length+' wl='+((Android.watchList&&Android.watchList())||'').length)}}catch(e){}   /* sajo-cw1356 */"),
]
STEPS['cw1355'] = [
    ("log",
    "  try{if(window.Android&&Android.diag){var _cw='CW n='+allC.length+' shown='+cs.length+' cont0='+[...items.values()].filter(o=>o.kind==='cont').length+' watch='+Object.keys(W).length+' items='+items.size;if(window.__cwLast!==_cw){window.__cwLast=_cw;Android.diag(_cw)}}}catch(e){}   /* sajo-cw1352 */",
    "  try{if(window.Android&&Android.diag){var _w0=Object.keys(W).length,_c0=[...items.values()].filter(o=>o.kind==='cont').length;var _cw='CW src='+(_w0>0?'app':(_c0>0?'local':'none'))+' n='+allC.length+' shown='+cs.length+' app='+_w0+' local='+_c0+' items='+items.size;if(window.__cwLast!==_cw){window.__cwLast=_cw;Android.diag(_cw)}}}catch(e){}   /* sajo-cw1355 */"),
    ("threshold",
    "  keys.forEach(k=>{const w=W[k];if(!(w.d>0)||w.t<120||have.has(k)||gone.indexOf(k)>=0)return;",
    "  keys.forEach(k=>{const w=W[k];if(!(w.d>0)||w.t<10||have.has(k)||gone.indexOf(k)>=0)return;   /* sajo-cw1355: أي مكان وقوف بيتسجل */"),
    ("empty",
    "  if(!cs.length&&qv)cr.innerHTML=noRes;else if(!cs.length)cr.innerHTML='<div class=\"empty\">وانت بتتفرج، دوس «▶ تكملة» واحفظ رابط الحلقة والدقيقة اللي وقفت عندها.</div>';",
    "  if(!cs.length&&qv)cr.innerHTML=noRes;else if(!cs.length)cr.innerHTML='<div class=\"empty\">لسه مفيش حاجة في التكملة — افتح أي حلقة وهيظهر هنا لوحده، أو من منيو البلاطة دوس «➕ أضف للتكملة».</div>';   /* sajo-cw1355 */"),
    ("helper",
    "function tileMenu(kind,s,v){",
    "/* sajo-cw1355: ضيف أي بلاطة للتكملة بإيدك، من غير ما تعتمد على التسجيل التلقائي */\n"
    "function addToCont(u,t,siteId,icon){\n"
    "  try{\n"
    "    if(!u){toast('مفيش رابط');return}\n"
    "    const k=vkey(u),ex=[...items.values()].find(o=>o.kind==='cont'&&vkey(o.url)===k);\n"
    "    if(ex){toast('موجود في التكملة أصلًا');return}\n"
    "    put({id:'c-'+uid(),kind:'cont',title:cleanTitle(t,u),url:u,note:'',siteId:siteId||'',icon:icon||'',lastAt:Date.now(),manual:true});\n"
    "    toast('＋ اتضاف للتكملة');\n"
    "    try{if(window.Android&&Android.diag)Android.diag('CW add '+u)}catch(e){}\n"
    "  }catch(e){toast('مقدرتش أضيفه')}\n"
    "}\n"
    "function tileMenu(kind,s,v){"),
    ("menu-site",
    "    items.push(['✎ تعديل',()=>openSite(s)]);",
    "    items.push(['➕ أضف للتكملة',()=>addToCont(s.url,s.name,s.id,s.icon)]);   /* sajo-cw1355 */\n"
    "    items.push(['✎ تعديل',()=>openSite(s)]);"),
    ("menu-later",
    "    items.push(['🗑 شيله من بعدين',()=>del(s.id)]);",
    "    items.push(['➕ أضف للتكملة',()=>addToCont(s.url,s.title,s.siteId,s.icon)]);   /* sajo-cw1355 */\n"
    "    items.push(['🗑 شيله من بعدين',()=>del(s.id)]);"),
]

STEPS['cw1357'] = [
    ("W-first",
    "  const qv=($('#q').value||'').trim();const gq=$('#gq');",
    "  const qv=($('#q').value||'').trim();const gq=$('#gq');\n"
    "  syncWatch();const W=watchNorm();   /* sajo-cw1357: W قبل صف المتابعة — كان بيقراه قبل ما يتعرّف فيرمي خطأ ويوقف الرسم كله */"),
    ("W-dup",
    "  syncWatch();ytFix();\n  const W=watchNorm();\n",
    "  ytFix();\n"),
    ("render-guard",
    "function render(){const f=focusKey();renderNow();restoreFocus(f)}",
    "function render(){const f=focusKey();try{renderNow()}catch(e){try{if(window.Android&&Android.diag)Android.diag('CW render ERR '+e.message)}catch(_){}}restoreFocus(f)}   /* sajo-cw1357 */"),
]

STEPS['hdr1357'] = [
    ("body",
    "body{min-height:100vh;padding-bottom:40px;padding-top:var(--hdrH,96px)}",
    "body{min-height:0;height:100%;display:flex;flex-direction:column;overflow:hidden;padding-bottom:0;padding-top:0}   /* sajo-hdr1357: الشريط فوق المحتوى في مساره، والمحتوى هو اللي بيتحرك */"),
    ("html",
    "html{scroll-padding-top:var(--hdrH,96px)}",
    "html{height:100%;scroll-padding-top:12px}   /* sajo-hdr1357 */"),
    ("header",
    "header{position:fixed;top:0;left:0;right:0;z-index:50;",
    "header{position:relative;flex:0 0 auto;top:0;left:0;right:0;z-index:50;   /* sajo-hdr1357 */"),
    ("tv-header",
    "html.tvtop header{top:var(--tvtop);left:var(--tvside);right:var(--tvside);",
    "html.tvtop header{margin-top:var(--tvtop);top:auto;left:auto;right:auto;   /* sajo-hdr1357 */"),
    ("tv-body",
    "html.tvtop body{padding-top:calc(var(--hdrH,96px) + var(--tvtop));padding-bottom:var(--tvbot);padding-left:var(--tvside);padding-right:var(--tvside)}",
    "html.tvtop body{padding-top:0;padding-bottom:0;padding-left:var(--tvside);padding-right:var(--tvside)}   /* sajo-hdr1357 */"),
    ("main",
    "main{padding:0 clamp(12px,3vw,40px)}",
    "main{flex:1 1 auto;min-height:0;overflow-y:auto;scroll-padding-top:12px;padding:0 clamp(12px,3vw,40px)}   /* sajo-hdr1357: المحتوى هو اللي بيتحرك تحت الشريط، مش بلاطة تعدّي تحته */"),
    ("search",
    ".search{display:flex;gap:8px;padding:10px clamp(12px,3vw,40px) 0}",
    ".search{flex:0 0 auto;display:flex;gap:8px;padding:10px clamp(12px,3vw,40px) 0}   /* sajo-hdr1357 */"),
    ("status",
    "#status{font-size:13px;color:var(--mut);padding:6px clamp(12px,3vw,40px) 0;min-height:4px}",
    "#status{flex:0 0 auto;font-size:13px;color:var(--mut);padding:6px clamp(12px,3vw,40px) 0;min-height:4px}   /* sajo-hdr1357 */"),
    ("footer",
    "footer{text-align:center;margin-top:30px}",
    "footer{text-align:center;margin-top:30px;flex:0 0 auto}   /* sajo-hdr1357 */"),
    ("no-body-pad",
    "document.documentElement.style.setProperty('--hdrH',v+'px');if(document.body)document.body.style.paddingTop=v+'px';",
    "document.documentElement.style.setProperty('--hdrH',v+'px');   /* sajo-hdr1357: مفيش padding على body — الشريط بقى في مساره */"),
    ("footer-in-main",
    "m();window.addEventListener('resize',m);",
    "/* sajo-hdr1357: الفوتر جوه المحتوى عشان يتحرك معاه ويسيب باقي الشاشة للبلاطات */\n"
    "try{var mm=document.querySelector('main'),ff2=document.querySelector('footer');if(mm&&ff2&&ff2.parentNode!==mm){mm.appendChild(ff2);mm.style.paddingBottom='24px'}}catch(e){}\n"
    "m();window.addEventListener('resize',m);"),
]

STEPS['cw1361'] = [
    ("canon",
    "    const nu=w.t/w.d>=0.97?w.next:w.url,nk=vkey(nu);if(have.has(nk)||gone.indexOf(nk)>=0)return;have.add(nk);",
    "    let nu=w.t/w.d>=0.97?w.next:w.url;   /* sajo-cw1361 */\n"
    "    const _vk=vkey(nu);\n"
    "    if(/youtube|youtu\\.be/i.test(String(nu))&&_vk.indexOf('yt:')!==0)return;   // سجل يوتيوب من غير id مش بلاطة\n"
    "    if(_vk.indexOf('yt:')===0)nu='https://www.youtube.com/watch?v='+_vk.slice(3);\n"
    "    const nk=vkey(nu);if(have.has(nk)||gone.indexOf(nk)>=0)return;have.add(nk);"),
    ("drop-old",
    "  conts.forEach(c=>{const k=vkey(c.url),w=W[k];if(!w)return;let n=null;",
    "  conts.forEach(c=>{const k=vkey(c.url),w=W[k];\n"
    "    if(/youtube|youtu\\.be/i.test(String(c.url))&&k.indexOf('yt:')!==0&&!c.manual){dels.push(c.id);return}   /* sajo-cw1361: بلاطة يوتيوب قديمة من غير id */\n"
    "    if(!w)return;let n=null;"),
]

STEPS['cw1362'] = [
    ("step",
    "    spM.onclick=()=>{try{Android.setScreenPct(Android.screenPct()-1)}catch(e){}setTimeout(spUpd,150)};\n"
    "    spP.onclick=()=>{try{Android.setScreenPct(Android.screenPct()+1)}catch(e){}setTimeout(spUpd,150)};}",
    "    spM.onclick=()=>{try{Android.setScreenPct(Android.screenPct()-5)}catch(e){}setTimeout(spUpd,150)};   /* sajo-cw1362 */\n"
    "    spP.onclick=()=>{try{Android.setScreenPct(Android.screenPct()+5)}catch(e){}setTimeout(spUpd,150)};}"),
    ("label",
    "'<label>مقاس الشاشة (لو التلفزيون بيقص من الأطراف)</label>",
    "'<label>مقاس الشاشة ٧٠٪–١٤٠٪ (لو التلفزيون بيقص من الأطراف)</label>"),
]

STEPS['cw1363'] = [
    ("resume-second",
    "    t.onclick=e=>{if(editMode){e.preventDefault();openCont(c)}else{",
    "    try{if(pw&&pw.t>30&&/youtube\\.com\\/watch/i.test(String(c.url))&&!/[?&]t=/.test(String(c.url))){t.href=c.url+(String(c.url).indexOf('?')>=0?'&':'?')+'t='+Math.floor(pw.t)}}catch(e){}   /* sajo-cw1363: نكمّل من نفس الثانية */\n"
    "    t.onclick=e=>{if(editMode){e.preventDefault();openCont(c)}else{"),
]

STEPS['cw1364'] = [
    ("btn-size",
    "html.tvtop header .hbtn{padding:7px 10px;font-size:clamp(12px,1.05vw,18px);flex:0 1 auto;min-width:0}",
    "html.tvtop header .hbtn{padding:9px 12px;font-size:clamp(20px,2.6vw,26px);line-height:1.15;flex:0 1 auto;min-width:0}   /* sajo-cw1364: أيقونات أكبر */"),
    ("gap",
    "padding:8px clamp(6px,1.1vw,16px);gap:8px;border-radius:14px;overflow:hidden}",
    "padding:8px clamp(6px,1.1vw,16px);gap:clamp(4px,0.9vw,12px);border-radius:14px;overflow:hidden}   /* sajo-cw1364 */"),
    ("logo",
    "html.tvtop header .logo{font-size:clamp(16px,1.5vw,24px);flex:0 1 auto;min-width:0;overflow:hidden;text-overflow:ellipsis}",
    "html.tvtop header .logo{font-size:clamp(18px,1.9vw,26px);flex:0 1 auto;min-width:0;overflow:hidden;text-overflow:ellipsis}   /* sajo-cw1364 */"),
]

STEPS['cw1365'] = [
    ("func",
    "/* sajo-cw1355: ضيف أي بلاطة للتكملة بإيدك",
    "/* sajo-cw1365: صفوف على مقاسه — كمّل حاجة سبتها، الجديد النهاردة، هيعجبك — وتنظيف قديم تلقائي */\n"
    "function smartRows(){\n"
    "  try{\n"
    "    const CUT=Date.now()-30*864e5;\n"
    "    const dead=[...items.values()].filter(o=>(o.kind==='visit'||o.kind==='hist')&&(o.at||o.lastAt||0)<CUT&&!o.keep);\n"
    "    if(dead.length){dead.forEach(o=>items.delete(o.id));saveLocal();try{if(window.Android&&Android.diag)Android.diag('AUTOCLEAN '+dead.length)}catch(e){}}\n"
    "    const m=document.querySelector('main');if(!m)return;\n"
    "    let box=$('#smartRows');\n"
    "    if(!box){box=document.createElement('div');box.id='smartRows';const ft=m.querySelector('footer');if(ft)m.insertBefore(box,ft);else m.appendChild(box)}\n"
    "    box.innerHTML='';\n"
    "    const W=watchNorm();\n"
    "    const seen=new Set([...items.values()].filter(o=>o.kind==='cont'||o.kind==='visit').map(o=>vkey(o.url)));\n"
    "    const rows=[];\n"
    "    const half=[...items.values()].filter(o=>o.kind==='cont').map(c=>{const w=W[vkey(c.url)];const pc=w&&w.d>0?w.t/w.d:0;return {c:c,w:w,pc:pc}})\n"
    "      .filter(x=>x.pc>=0.05&&x.pc<=0.9).sort((a,b)=>((b.w&&b.w.at)||0)-((a.w&&a.w.at)||0)).slice(0,12);\n"
    "    if(half.length)rows.push({id:'half',t:'▶ كمّل حاجة سبتها',items:half.map(x=>({title:x.c.title,url:x.c.url,icon:x.c.icon,sub:'⏱ '+fmtT(x.w.t)+' من '+fmtT(x.w.d),menu:'cont'}))});\n"
    "    const tl=(typeof TR!=='undefined'&&TR&&TR.list?TR.list:[]).filter(x=>x&&x.u&&!seen.has(vkey(x.u)));\n"
    "    const fresh=tl.slice(0,12).map(x=>({title:x.t||hostOf(x.u),url:x.u,icon:x.img||'',sub:x.sn||''}));\n"
    "    if(fresh.length)rows.push({id:'fresh',t:'🆕 الجديد النهاردة',items:fresh});\n"
    "    const mine={};[...items.values()].filter(o=>o.kind==='cont'||o.kind==='visit').forEach(o=>{const h=hostOf(o.url);if(h)mine[h]=(mine[h]||0)+1});\n"
    "    const top=Object.keys(mine).sort((a,b)=>mine[b]-mine[a]).slice(0,2);\n"
    "    const like=tl.filter(x=>top.some(h=>String(x.u).indexOf(h)>=0)).slice(0,12).map(x=>({title:x.t||hostOf(x.u),url:x.u,icon:x.img||'',sub:x.sn||''}));\n"
    "    if(like.length)rows.push({id:'like',t:'✨ هيعجبك',items:like});\n"
    "    rows.forEach(r=>{\n"
    "      const sec=document.createElement('section');sec.className='rb';\n"
    "      const hd=document.createElement('h2');hd.textContent=r.t;sec.appendChild(hd);\n"
    "      const row=document.createElement('div');row.className='row tr';\n"
    "      const df=document.createDocumentFragment();\n"
    "      r.items.forEach(it=>{\n"
    "        const t=tileEl({name:it.title,url:it.url,icon:it.icon||'',sub:it.sub||hostOf(it.url),cap:true,menu:()=>tileMenu(it.menu==='cont'?'cont':'trend',{id:'sr-'+vkey(it.url),kind:'cont',title:it.title,url:it.url,note:'',siteId:'',icon:it.icon||''})});\n"
    "        df.appendChild(t);\n"
    "      });\n"
    "      row.appendChild(df);sec.appendChild(row);box.appendChild(sec);\n"
    "    });\n"
    "  }catch(e){try{if(window.Android&&Android.diag)Android.diag('ROWS ERR '+e.message)}catch(_){}}\n"
    "}\n"
    "/* sajo-cw1355: ضيف أي بلاطة للتكملة بإيدك"),
    ("call",
    "function render(){const f=focusKey();try{renderNow()}catch(e){",
    "function render(){const f=focusKey();try{renderNow();smartRows()}catch(e){"),
    ("later-head",
    "  lh.hidden=lr.hidden=!ls.length;",
    "  lh.hidden=lr.hidden=!ls.length;\n"
    "  try{if(lh&&ls.length){lh.innerHTML='⏳ هتفرج عليه بعدين <small>'+ls.length+'</small> <span class=\"allb\" id=\"lclr\" data-nav role=\"button\" tabindex=\"0\">🧹 امسح الكل</span>';const cl=$('#lclr');if(cl)cl.onclick=ev=>{ev.stopPropagation();confirmBox('تمسح قايمة «بعدين» كلها ('+ls.length+')؟',()=>{ls.forEach(o=>del(o.id));toast('اتمسحت')})}}}catch(e){}   /* sajo-cw1365 */"),
]

STEPS['cw1366'] = [
    ("helper",
    "/* sajo-cw1365: صفوف على مقاسه",
    "/* sajo-cw1366: بحث موحّد — التطبيق هو اللي بيجيب الصفحات (مفيش CORS)، والنتايج في صف واحد */\n"
    "let SEARCHRES=null,SEARCHQ='';\n"
    "window.__sajoF=window.__sajoF||{};\n"
    "window.__sajoFetch=function(id,code,body){try{const f=window.__sajoF[id];if(f){delete window.__sajoF[id];f({code:code,body:body})}}catch(e){}};\n"
    "function fetchPage(url){return new Promise(res=>{try{const id='f'+Math.random().toString(36).slice(2);window.__sajoF[id]=res;Android.httpGet(id,url);setTimeout(()=>{if(window.__sajoF[id]){delete window.__sajoF[id];res({code:0,body:''})}},20000)}catch(e){res({code:0,body:''})}})}\n"
    "function linksFrom(html,base){const out=[];try{const re=/<a[^>]+href=\"([^\"]+)\"[^>]*>([\\s\\S]{0,200}?)<\\/a>/gi;let m,n=0;while((m=re.exec(html))&&n<400){n++;let u=m[1];const t=String(m[2]).replace(/<[^>]*>/g,'').replace(/\\s+/g,' ').trim();if(!t||t.length<8)continue;try{u=new URL(u,base).href}catch(e){continue}if(!/^https?:/.test(u))continue;out.push({u:u,t:t})}}catch(e){}return out}\n"
    "async function runUnifiedSearch(q){\n"
    "  try{\n"
    "    const ss=sites().filter(x=>x.searchUrl&&siteVisible(x));if(!q||!ss.length)return;\n"
    "    SEARCHQ=q;SEARCHRES=[];\n"
    "    const rs=await Promise.all(ss.slice(0,6).map(async s=>{const r=await fetchPage(s.searchUrl.replace('{q}',encodeURIComponent(q)));const h=hostOf(s.url);return linksFrom(r.body||'',s.url).filter(x=>hostOf(x.u)===h).slice(0,4).map(x=>({title:x.t,url:x.u,sub:s.name}))}));\n"
    "    const seen=new Set(),all=[];\n"
    "    rs.forEach(list=>list.forEach(x=>{const k=vkey(x.url);if(seen.has(k))return;seen.add(k);all.push(x)}));\n"
    "    SEARCHRES=all.slice(0,20);\n"
    "    try{if(window.Android&&Android.diag)Android.diag('SEARCH q='+q+' n='+SEARCHRES.length)}catch(e){}\n"
    "    render();\n"
    "  }catch(e){}\n"
    "}\n"
    "/* sajo-cw1365: صفوف على مقاسه"),
    ("row",
    "    const rows=[];\n",
    "    const rows=[];\n"
    "    if(SEARCHRES&&SEARCHRES.length)rows.push({id:'search',t:'🔎 نتائج «'+SEARCHQ+'»',items:SEARCHRES});   /* sajo-cw1366 */\n"),
    ("hook",
    "function openAllSearch(){",
    "function openAllSearch(){try{runUnifiedSearch(($('#q').value||'').trim())}catch(e){}   /* sajo-cw1366 */"),
]

STEPS['cw1367'] = [
    ("css",
    ".search .hbtn{white-space:nowrap}",
    ".search .hbtn{white-space:nowrap}\n"
    ".tile .cap .dsc{display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;font-size:.82em;opacity:.85;margin-top:2px;text-align:center}   /* sajo-cw1367 */"),
    ("imdb",
    "/* sajo-cw1366: بحث موحّد",
    "/* sajo-cw1367: تقييم IMDb + وصف سطرين — من جالب التطبيق، ومحفوظ محليًا */\n"
    "let IMDBC={};try{IMDBC=JSON.parse(localStorage.getItem('sajo-imdb')||'{}')||{}}catch(e){IMDBC={}}\n"
    "function imdbKey(t){try{return (myKey(t)||String(t||'')).toLowerCase()}catch(e){return String(t||'').toLowerCase()}}\n"
    "async function imdbInfo(title){\n"
    "  const k=imdbKey(title);if(!k||IMDBC[k])return IMDBC[k]||null;\n"
    "  try{\n"
    "    const r1=await fetchPage('https://v2.sg.media-imdb.com/suggestion/x/'+encodeURIComponent(k)+'.json');\n"
    "    let id=null;try{const j=JSON.parse(r1.body||'{}');const d=(j.d||[]).filter(x=>x&&x.id&&/^tt\\d+$/.test(x.id));if(d.length)id=d[0].id}catch(e){}\n"
    "    if(!id){IMDBC[k]={};return null}\n"
    "    const r2=await fetchPage('https://www.imdb.com/title/'+id+'/');\n"
    "    const b=String(r2.body||'');\n"
    "    let rt=null,ds='';\n"
    "    const m1=b.match(/\"ratingValue\"\\s*:\\s*\"?([0-9.]+)/);if(m1)rt=parseFloat(m1[1]);\n"
    "    const m2=b.match(/\"description\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){20,400})\"/);if(m2){try{ds=JSON.parse('\"'+m2[1]+'\"')}catch(e){ds=m2[1]}}\n"
    "    IMDBC[k]={r:rt,d:String(ds).slice(0,220)};\n"
    "    try{localStorage.setItem('sajo-imdb',JSON.stringify(IMDBC))}catch(e){}\n"
    "    return IMDBC[k];\n"
    "  }catch(e){return null}\n"
    "}\n"
    "let imdbBusy=false;\n"
    "async function imdbWarm(){\n"
    "  if(imdbBusy)return;imdbBusy=true;\n"
    "  try{\n"
    "    const list=[...items.values()].filter(o=>o.kind==='cont').slice(0,8).map(o=>o.title).filter(t=>t&&!IMDBC[imdbKey(t)]);\n"
    "    let got=0;for(const t of list){const x=await imdbInfo(t);if(x&&(x.r||x.d))got++}\n"
    "    if(got){try{if(window.Android&&Android.diag)Android.diag('IMDB got='+got)}catch(e){}softRender()}\n"
    "  }catch(e){}finally{imdbBusy=false}\n"
    "}\n"
    "/* sajo-cw1366: بحث موحّد"),
    ("tile",
    "    if(c.rate>0)sub='★'+c.rate+' '+sub;",
    "    if(c.rate>0)sub='★'+c.rate+' '+sub;\n"
    "    const im=IMDBC[imdbKey(c.title)];if(im&&im.r)sub='⭐'+im.r+' '+sub;   /* sajo-cw1367 */"),
    ("desc",
    "    if(pct>0&&pct<0.97){const b=document.createElement('div');b.className='pbar';b.innerHTML='<i style=\"width:'+Math.round(pct*100)+'%\"></i>';t.querySelector('.thumb').appendChild(b)}",
    "    if(pct>0&&pct<0.97){const b=document.createElement('div');b.className='pbar';b.innerHTML='<i style=\"width:'+Math.round(pct*100)+'%\"></i>';t.querySelector('.thumb').appendChild(b)}\n"
    "    try{const im2=IMDBC[imdbKey(c.title)];const cap=t.querySelector('.cap');if(cap&&im2&&im2.d){const dd=document.createElement('div');dd.className='dsc';dd.textContent=im2.d;cap.appendChild(dd)}}catch(e){}   /* sajo-cw1367 */"),
    ("warm",
    "function render(){const f=focusKey();try{renderNow();smartRows()}catch(e){",
    "function render(){const f=focusKey();try{renderNow();smartRows();setTimeout(imdbWarm,1200)}catch(e){"),
    ("similar",
    "    items.push(['➕ أضف للتكملة',()=>addToCont(s.url,s.title,s.siteId,s.icon)]);   /* sajo-cw1355 */",
    "    items.push(['👀 شبه ده',()=>{   /* sajo-cw1367 */\n"
    "      try{\n"
    "        const words=new Set(String(s.title||'').toLowerCase().replace(/[^\\p{L}\\p{N} ]/gu,' ').split(/\\s+/).filter(w=>w.length>3));\n"
    "        const sim=(typeof TR!=='undefined'&&TR&&TR.list?TR.list:[]).filter(x=>x&&x.u&&x.u!==s.url).map(x=>{const t=String(x.t||'').toLowerCase();let sc=0;words.forEach(w=>{if(t.indexOf(w)>=0)sc++});return {x:x,sc:sc}}).filter(o=>o.sc>0).sort((a,b)=>b.sc-a.sc).slice(0,8);\n"
    "        if(!sim.length){toast('مفيش حاجة شبهه لسه');return}\n"
    "        openModal('<h3>👀 شبه «'+esc(s.title)+'»</h3><div class=\"row tr\">'+sim.map(o=>'<a class=\"tile\" href=\"'+esc(o.x.u)+'\" data-nav><div class=\"thumb\">'+(o.x.img?'<img src=\"'+esc(o.x.img)+'\" alt=\"\">':'')+'</div><div class=\"cap\"><b>'+esc(o.x.t||'')+'</b><small>'+esc(o.x.sn||'')+'</small></div></a>').join('')+'</div><div class=\"acts\"><button class=\"fbtn\" id=\"cc\" data-nav>إغلاق</button></div>');\n"
    "        $('#cc').onclick=closeModal;\n"
    "      }catch(e){toast('مقدرتش أجيب')}\n"
    "    }]);\n"
    "    items.push(['➕ أضف للتكملة',()=>addToCont(s.url,s.title,s.siteId,s.icon)]);   /* sajo-cw1355 */"),
]

STEPS['cw1368'] = [
    ("mic",
    '<button class="hbtn" id="gall" data-nav hidden>🔎 كل مواقعي</button>',
    '<button class="hbtn" id="gall" data-nav hidden>🔎 كل مواقعي</button><button class="hbtn" id="mic" data-nav aria-label="بحث بالصوت">🎤</button>'),
    ("voice",
    "function openAllSearch(){",
    "window.__sajoVoice=function(t){try{if(!t)return;const q=$('#q');q.value=t;render();setTimeout(function(){try{openAllSearch()}catch(e){}},300);try{if(window.Android&&Android.diag)Android.diag('VOICE '+t)}catch(e){}}catch(e){}};   /* sajo-cw1368 */\n"
    "function openAllSearch(){"),
    ("micbind",
    "$('#bk').onclick=exportData;",
    "try{const mb=$('#mic');if(mb)mb.onclick=()=>{try{Android.voiceSearch()}catch(e){toast('مفيش تعرّف صوت')}}}catch(e){}   /* sajo-cw1368 */\n"
    "$('#bk').onclick=exportData;"),
    ("qr",
    "function exportData(){",
    "function backupQr(){   /* sajo-cw1368 */\n"
    "  try{\n"
    "    const d=backupJson();\n"
    "    if(!d){toast('مفيش حاجة');return}\n"
    "    if(d.length>1700){toast('النسخة أكبر من كود واحد ('+d.length+' حرف) — استخدم «نسخة احتياطية» كملف');return}\n"
    "    const img=Android.qrPng?Android.qrPng(d):'';\n"
    "    if(!img){toast('مقدرتش أعمل الكود');return}\n"
    "    openModal('<h3>📷 نسخة احتياطية — صوّر الكود</h3><div style=\"text-align:center\"><img src=\"'+img+'\" alt=\"QR\" style=\"width:min(70vw,420px);image-rendering:pixelated;background:#fff;padding:8px;border-radius:10px\"></div><div class=\"acts\"><button class=\"fbtn\" id=\"cc\" data-nav>إغلاق</button></div>');\n"
    "    $('#cc').onclick=closeModal;\n"
    "  }catch(e){toast('مقدرتش')}\n"
    "}\n"
    "function exportData(){"),
    ("qrbtn",
    "${window.Android&&Android.screenPct?'<label>",
    "${window.Android&&Android.qrPng?'<button class=\"fbtn\" data-nav id=\"bqq\">📷 نسخة احتياطية كـQR</button>':''}\n"
    "   ${window.Android&&Android.screenPct?'<label>"),
    ("qrbind",
    "$('#bk').onclick=exportData;",
    "try{const qb=$('#bqq');if(qb)qb.onclick=backupQr}catch(e){}   /* sajo-cw1368 */\n"
    "$('#bk').onclick=exportData;"),
]

STEPS['cw1369'] = [
    ("player",
    "function playStream(url,title){",
    "/* sajo-cw1369: مكان الوقوف + تحكم الريموت في المشغل */\n"
    "let POS={};try{POS=JSON.parse(localStorage.getItem('sajo-pos')||'{}')||{}}catch(e){POS={}}\n"
    "function posSave(u,t){try{if(!u||!(t>10))return;POS[u]=Math.floor(t);const k=Object.keys(POS);if(k.length>120)k.slice(0,k.length-120).forEach(x=>delete POS[x]);localStorage.setItem('sajo-pos',JSON.stringify(POS))}catch(e){}}\n"
    "function akDiag(m){try{if(window.Android&&Android.diag)Android.diag(m)}catch(e){}}\n"
    "function playerKeys(e){\n"
    "  if(!plOpen)return;\n"
    "  const v=$('#plyV');if(!v)return;\n"
    "  const k=e.key;\n"
    "  if(k==='ArrowRight'||k==='ArrowLeft'){e.preventDefault();e.stopImmediatePropagation();try{v.currentTime=Math.max(0,Math.min((v.duration||0)-1,v.currentTime+(k==='ArrowRight'?10:-10)))}catch(x){}return}\n"
    "  if(k==='Enter'||k===' '||k==='Select'){e.preventDefault();e.stopImmediatePropagation();try{if(v.paused)v.play();else v.pause()}catch(x){}return}\n"
    "  if(k==='s'||k==='S'){e.preventDefault();e.stopImmediatePropagation();try{const ts=v.textTracks;let on=null;for(let i=0;i<ts.length;i++){if(ts[i].mode==='showing')on=ts[i]}if(on)on.mode='disabled';else if(ts.length)ts[0].mode='showing';toast(on?'الترجمة اتقفلت':'الترجمة اتفتحت')}catch(x){}return}\n"
    "  if(k==='f'||k==='F'){e.preventDefault();e.stopImmediatePropagation();const sp=[1,1.25,1.5,2,0.75];const cur=v.playbackRate||1;let i=0;for(let j=0;j<sp.length;j++){if(Math.abs(sp[j]-cur)<0.01)i=j}v.playbackRate=sp[(i+1)%sp.length];toast('سرعة '+v.playbackRate+'×');return}\n"
    "}\n"
    "try{document.addEventListener('keydown',playerKeys,true)}catch(e){}\n"
    "function playStream(url,title){"),
    ("resume",
    "  v.src=url;const p=v.play();if(p&&p.catch)p.catch(()=>{});",
    "  try{v.onloadedmetadata=()=>{const t=POS[url]||0;if(t>10&&t<(v.duration||0)*0.97){v.currentTime=t;toast('▶ كمّلنا من '+fmtT(t))}}}catch(e){}\n"
    "  try{v.ontimeupdate=()=>{if(!v.__ps||Date.now()-v.__ps>5000){v.__ps=Date.now();posSave(url,v.currentTime)}}}catch(e){}   /* sajo-cw1369 */\n"
    "  v.src=url;const p=v.play();if(p&&p.catch)p.catch(()=>{});"),
    ("ak",
    "/* sajo-cw1369: مكان الوقوف",
    "/* sajo-cw1369: مشغل أكوام — بنجيب صفحة المشاهدة ونسحب منها mp4، وبعدها نشغّله في مشغلنا */\n"
    "async function akPlay(pageUrl,title){\n"
    "  try{\n"
    "    const host=hostOf(pageUrl);if(!/akwam/i.test(String(host))){akDiag('AK PLAY skip not-akwam '+host);return false}\n"
    "    const r1=await fetchPage(pageUrl);\n"
    "    if(!r1.body||r1.body.length<400){akDiag('AK PLAY fail empty-page code='+r1.code);return false}\n"
    "    const links=[];const re=/href=\"([^\"]+)\"/g;let m;\n"
    "    while((m=re.exec(r1.body))&&links.length<14){const u=m[1];if(/watch|play|embed|server/i.test(u)){try{const au=new URL(u,pageUrl).href;if(hostOf(au)===host||/akwam/i.test(String(hostOf(au))))links.push(au)}catch(e){}}}\n"
    "    const seen=new Set();const cand=[pageUrl].concat(links).filter(u=>{if(seen.has(u))return false;seen.add(u);return true}).slice(0,6);\n"
    "    for(const u of cand){\n"
    "      const r=await fetchPage(u);const b=String(r.body||'');if(b.length<200)continue;\n"
    "      let mp4=null,mm=b.match(/\"(https?:\\/\\/[^\"'\\s]+\\.(?:mp4|m3u8)[^\"'\\s]*)\"/i);\n"
    "      if(!mm)mm=b.match(/file\\s*:\\s*[\"']([^\"']+)[\"']/i);\n"
    "      if(!mm)mm=b.match(/src\\s*:\\s*[\"']([^\"']+\\.(?:mp4|m3u8)[^\"']*)[\"']/i);\n"
    "      if(mm)mp4=String(mm[1]).replace(/\\\\\\//g,'/');\n"
    "      if(!mp4)continue;\n"
    "      try{mp4=new URL(mp4,u).href}catch(e){}\n"
    "      playStream(mp4,title||document.title);\n"
    "      akDiag('AK PLAY ok '+String(mp4).slice(0,90));\n"
    "      return true;\n"
    "    }\n"
    "    akDiag('AK PLAY fail no-mp4 in '+cand.length+' pages');\n"
    "    toast('مقدرتش أجيب رابط الفيديو — فتحت الصفحة زي ما هي');\n"
    "    return false;\n"
    "  }catch(e){akDiag('AK PLAY fail '+e.message);return false}\n"
    "}\n"
    "/* sajo-cw1369: مكان الوقوف"),
    ("menu",
    "    items.push(['👀 شبه ده',()=>{   /* sajo-cw1367 */",
    "    if(/akwam/i.test(String(s.url||'')))items.push(['▶ شغّل في مشغل ساجو',()=>{akPlay(s.url,s.title||s.name)}]);   /* sajo-cw1369 */\n"
    "    items.push(['👀 شبه ده',()=>{   /* sajo-cw1367 */"),
]

STEPS['cw1370'] = [
    ("dedupe",
    "var rm=document.getElementById('addRm');if(rm){rm.hidden=false;rm.onclick=openRemoteTab;}",
    "var rm=document.getElementById('addRm');if(rm){rm.remove()}   /* sajo-cw1370: زرار ريموت واحد بس */"),
    ("boot",
    "try{if(window.Android&&Android.isPhone&&Android.isPhone())document.documentElement.classList.add('phone')}catch(e){}",
    "try{if(window.Android&&Android.isPhone&&Android.isPhone())document.documentElement.classList.add('phone')}catch(e){}\n"
    "try{var _ar=document.getElementById('addRm');if(_ar)_ar.remove()}catch(e){}   /* sajo-cw1370 */"),
    ("guard-1",
    "$('#addRm').onclick=openRemote;",
    "var _ar3=$('#addRm');if(_ar3)_ar3.onclick=openRemote;   /* sajo-cw1370 */"),
    ("guard-2",
    "if(document.documentElement.classList.contains('phone'))$('#addRm').hidden=false;",
    "var _ar4=$('#addRm');if(_ar4&&document.documentElement.classList.contains('phone'))_ar4.hidden=false;   /* sajo-cw1370 */"),
]

STEPS['cw1372'] = [
    ("tip",
    "<style>/* sajo-btrend */#trH,#trRow{display:none!important}</style>",
    "<style>/* sajo-cw1372: \u0627\u0633\u0645 \u0627\u0644\u0632\u0631\u0627\u0631 \u0628\u064a\u0628\u0627\u0646 \u0644\u0645\u0627 \u0627\u0644\u062a\u0631\u0643\u064a\u0632 \u064a\u0642\u0641 \u0639\u0644\u064a\u0647 \u2014 \u0644\u064a\u0641\u0644 \u0639\u0627\u064a\u0645 \u0641\u0648\u0642 \u0627\u0644\u0645\u062d\u062a\u0648\u0649\u060c \u0645\u0634 \u0628\u064a\u0632\u0642 \u062d\u0627\u062c\u0629 */\n#sajoTip{position:fixed;left:0;top:0;z-index:2147483000;pointer-events:none;display:none;font:800 clamp(18px,1.7vw,26px)/1.3 Cairo,sans-serif;color:#fff;background:#12100f;border:1px solid rgba(255,255,255,.3);border-radius:12px;padding:7px 15px;box-shadow:0 8px 22px rgba(0,0,0,.65);white-space:nowrap;direction:rtl;text-align:center;opacity:0;transform:translateY(-2px);transition:opacity .12s ease}\n#sajoTip.on{display:block;opacity:1;transform:none}\n</style>\n<script>/* sajo-cw1372: \u0644\u064a\u0641\u0644 \u0627\u0633\u0645 \u0627\u0644\u0632\u0631\u0627\u0631 \u0639\u0646\u062f \u0627\u0644\u062a\u0631\u0643\u064a\u0632 (\u0631\u064a\u0645\u0648\u062a) \u0623\u0648 \u0627\u0644\u0645\u0627\u0648\u0633 */\n(function(){\n  if(window.__sajoTip)return; window.__sajoTip=1;\n  var tip=null;\n  function ensure(){\n    if(tip&&tip.parentNode)return tip;\n    if(!document.body)return null;\n    tip=document.createElement('div'); tip.id='sajoTip'; tip.setAttribute('aria-hidden','true');\n    document.body.appendChild(tip); return tip;\n  }\n  function txt(el){\n    try{\n      var t=el.querySelector('.t');\n      var s=t?String(t.textContent||''):'';\n      s=s.replace(/^\\s+|\\s+$/g,'');\n      if(!s)s=String(el.getAttribute('aria-label')||'').replace(/^\\s+|\\s+$/g,'');\n      if(!s){\n        var raw=String(el.textContent||''), out='';\n        for(var i=0;i<raw.length;i++){var c=raw.charCodeAt(i); if(c>=0x2000)continue; out+=raw.charAt(i);}\n        s=out.replace(/^\\s+|\\s+$/g,'');\n      }\n      return s;\n    }catch(e){return ''}\n  }\n  function hide(){ if(tip)tip.className=''; }\n  function place(el,t){\n    var r=el.getBoundingClientRect(), w=t.offsetWidth, h=t.offsetHeight;\n    var vw=document.documentElement.clientWidth||window.innerWidth||960;\n    var vh=window.innerHeight||540; if(vh<200)vh=540;\n    var left=r.left+(r.width/2)-(w/2);\n    left=Math.max(6,Math.min(left,vw-w-6));\n    var top=r.bottom+12;\n    if(top+h>vh-6){ top=r.top-12-h; if(top<6)top=r.bottom+12; }\n    t.style.left=Math.round(left)+'px'; t.style.top=Math.round(top)+'px';\n  }\n  function show(el){\n    var s=txt(el); if(!s){hide();return}\n    var t=ensure(); if(!t)return;\n    t.textContent=s; t.className='on';\n    place(el,t);\n    var raf=window.requestAnimationFrame||function(f){return setTimeout(f,16)};\n    var again=function(){ if(tip&&tip.className==='on'&&tip.textContent===s) place(el,tip); };\n    raf(again); setTimeout(again,220);\n  }\n  var SEL='header .hbtn,.search .hbtn';\n  function hit(e){\n    var el=e.target; if(!el||el.nodeType!==1)return null;\n    try{return el.closest(SEL)}catch(x){return null}\n  }\n  document.addEventListener('focusin',function(e){var el=hit(e); if(el)show(el); else hide();},true);\n  document.addEventListener('focusout',function(e){var el=hit(e); if(!el||!e.relatedTarget||!el.contains(e.relatedTarget))hide();},true);\n  document.addEventListener('mouseover',function(e){var el=hit(e); if(el)show(el);},true);\n  document.addEventListener('mouseout',function(e){var el=hit(e); if(!el||!e.relatedTarget||!el.contains(e.relatedTarget))hide();},true);\n  document.addEventListener('click',function(){hide()},true);\n  window.addEventListener('scroll',hide,true);\n  window.addEventListener('resize',hide,true);\n  document.addEventListener('keydown',function(e){var k=e.key; if(k==='Escape'||k==='Enter'||k===' '||k==='GoBack')hide();},true);\n})();\n</script>"),
]

STEPS['cw1374'] = [
    ("css",
    "#followRow .tile .newb{position:absolute;top:8px;left:8px;background:linear-gradient(90deg,#ff3b30,#ff8a00);border-radius:10px;padding:2px 9px;font-size:clamp(11px,1vw,17px);font-weight:900;box-shadow:0 4px 12px rgba(0,0,0,.5)}",
    "#followRow .tile .newb{position:absolute;top:8px;left:8px;background:linear-gradient(90deg,#ff3b30,#ff8a00);border-radius:10px;padding:2px 9px;font-size:clamp(11px,1vw,17px);font-weight:900;box-shadow:0 4px 12px rgba(0,0,0,.5)}\n#followBar{display:flex;align-items:center;gap:8px;margin:10px 6px 2px;background:#1b1213;border:1px solid rgba(255,255,255,.22);border-right:5px solid var(--red);border-radius:14px;padding:8px 10px 8px 12px;box-shadow:0 8px 22px rgba(0,0,0,.45)}\n#followBar a{display:flex;flex-direction:column;text-decoration:none;color:#fff;min-width:0;flex:1}\n#followBar a b{font:800 clamp(14px,1.35vw,20px) Cairo,sans-serif;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}\n#followBar a span{font-size:clamp(11px,1vw,15px);opacity:.8}\n#followBar .fbx{background:transparent;border:0;color:#fff;opacity:.75;font:700 18px Cairo,sans-serif;padding:4px 8px;cursor:pointer;border-radius:10px}\n#followBar .fbx:focus-visible,#followBar a:focus-visible{outline:3px solid var(--red);outline-offset:2px}\n/* sajo-cw1374 */"),
    ("mod",
    "function followEnsure(){",
    "/* sajo-cw1374: \u0641\u062d\u0635 \u0645\u062a\u0627\u0628\u0639\u062a\u064a \u2014 \u062d\u0644\u0642\u0629 \u062c\u062f\u064a\u062f\u0629 \u0645\u0646 \u063a\u064a\u0631 \u0625\u0634\u0639\u0627\u0631\u0627\u062a \u0646\u0638\u0627\u0645\u060c \u062c\u0648\u0647 \u0627\u0644\u062a\u0637\u0628\u064a\u0642 \u0628\u0633 */\nvar __fbBusy=0;\nfunction fbLog(s){try{if(window.Android&&Android.diag)Android.diag(s)}catch(e){}}\nfunction fbAr(s){return String(s||\"\").replace(/[\\u0660-\\u0669]/g,function(d){return String(d.charCodeAt(0)-0x0660)})}\nfunction fbAbs(u,base){try{return new URL(u,base).href}catch(e){return u}}\nfunction fbScan(html,base){\n  var s=String(html||\"\"),n=0,m;\n  if(!s)return {n:0,u:\"\"};\n  var re=/(?:\\u0627\\u0644\\u062d\\u0644\\u0642\\u0629|\\u062d\\u0644\\u0642\\u0629|episode|ep\\.?)\\s*[#:]?\\s*([0-9\\u0660-\\u0669]{1,4})/gi;\n  while((m=re.exec(s))){var v=parseInt(fbAr(m[1]),10)||0;if(v>0&&v<1000&&v>n)n=v}\n  if(!n)return {n:0,u:\"\"};\n  var hrefs=s.match(/href\\s*=\\s*[\"'][^\"']+[\"']/gi)||[],best=\"\",i,u;\n  var tok=new RegExp(\"(^|[^0-9])\"+n+\"([^0-9]|$)\");\n  for(i=0;i<hrefs.length;i++){\n    u=hrefs[i].replace(/^href\\s*=\\s*[\"']/i,\"\").replace(/[\"']$/,\"\");\n    if(!tok.test(u))continue;\n    if(/(episode|\\/watch\\/|\\/series\\/|\\/ep)/i.test(u)){best=u;break}\n    if(!best)best=u;\n  }\n  return {n:n,u:best?fbAbs(best,base):\"\"};\n}\nfunction followCheck(){\n  try{\n    if(__fbBusy)return;\n    var list=[...items.values()].filter(function(x){return x.kind===\"follow\"&&x.url});\n    if(!list.length){fbLog(\"FOLLOW chk=0 new=0\");return}\n    if(!(window.Android&&Android.httpGet)){return}\n    __fbBusy=1;\n    var todo=list.slice(0,6),done=0,newN=0;\n    var fin=function(){if(++done<todo.length)return;__fbBusy=0;fbLog(\"FOLLOW chk=\"+todo.length+\" new=\"+newN);followBar();try{render()}catch(e){}};\n    todo.forEach(function(f){\n      try{\n        fetchPage(f.url).then(function(r){\n          var s=fbScan(r&&r.body,f.url);\n          if(s.n>0){\n            var seen=parseInt(f.seen||\"0\",10)||0,known=Math.max(seen,(f.chk&&f.chk.n)||0);\n            if(s.n>known){f.chk={n:s.n,u:s.u||f.url,at:Date.now()};items.set(f.id,f);saveLocal();newN++}\n          }\n        }).catch(function(){}).then(fin);\n      }catch(e){fin()}\n    });\n  }catch(e){__fbBusy=0}\n}\nfunction followBar(){\n  try{\n    var host=document.getElementById(\"followBar\"),main=document.getElementById(\"main\");\n    var list=[...items.values()].filter(function(x){return x.kind===\"follow\"&&x.chk&&x.chk.n>(parseInt(x.seen||\"0\",10)||0)});\n    if(!list.length||UI.kidsOn){if(host)host.remove();return}\n    var f=list[0];\n    if(!host){host=document.createElement(\"div\");host.id=\"followBar\"}\n    host.innerHTML=\"\";\n    var a=document.createElement(\"a\");a.href=f.chk.u||f.url;a.target=\"_blank\";a.rel=\"noopener\";a.setAttribute(\"data-nav\",\"\");\n    a.innerHTML=\"<b>\"+esc(\"\u062d\u0644\u0642\u0629 \u062c\u062f\u064a\u062f\u0629 \u0645\u0646 \"+(f.t||\"\"))+\"</b><span>\"+esc(\"\u062d\u0644\u0642\u0629 \"+f.chk.n+\" \u2014 \u062f\u0648\u0633 \u062a\u0641\u062a\u062d\u0647\u0627\")+\"</span>\";\n    var ack=function(){try{var r=Object.assign({},f,{seen:String(f.chk.n)});items.set(r.id,r);saveLocal()}catch(e){}};\n    a.onclick=function(){ack();setTimeout(followBar,300)};\n    var x=document.createElement(\"button\");x.className=\"fbx\";x.type=\"button\";x.setAttribute(\"data-nav\",\"\");x.textContent=\"\u2715\";\n    x.onclick=function(){ack();followBar();try{render()}catch(e){}};\n    host.appendChild(a);host.appendChild(x);\n    if(!host.parentNode&&main)main.insertBefore(host,main.firstChild);\n  }catch(e){}\n}\nfunction followBoot(){\n  try{\n    setTimeout(function(){followBar();followCheck()},9000);\n    setInterval(function(){followBar();followCheck()},21600000);\n  }catch(e){}\n}\n" + "function followEnsure(){"),
    ("map",
    "    const rows=fs.map(f=>{\n      const eps=[...items.values()].filter(o=>(o.kind===\"cont\"||o.kind===\"hist\")&&seriesKey(o)===f.k);\n      eps.sort((a,b)=>{const ea=parseInt(epNum(a.title)||\"0\",10)||0,eb=parseInt(epNum(b.title)||\"0\",10)||0;return (eb-ea)||((b.lastAt||b.at||0)-(a.lastAt||a.at||0))});\n      const best=eps[0];if(!best)return null;\n      const be=parseInt(epNum(best.title)||\"0\",10)||0,se=parseInt(f.seen||\"0\",10)||0;\n      return {f:f,best:best,isNew:be>se,ep:be};\n    }).filter(Boolean);\n    rows.sort((a,b)=>((b.isNew?1:0)-(a.isNew?1:0))||((b.best.lastAt||b.best.at||0)-(a.best.lastAt||a.best.at||0)));",
    "    const rows=fs.map(f=>{\n      const eps=[...items.values()].filter(o=>(o.kind===\"cont\"||o.kind===\"hist\")&&seriesKey(o)===f.k);\n      eps.sort((a,b)=>{const ea=parseInt(epNum(a.title)||\"0\",10)||0,eb=parseInt(epNum(b.title)||\"0\",10)||0;return (eb-ea)||((b.lastAt||b.at||0)-(a.lastAt||a.at||0))});\n      const best=eps[0]||null;\n      const se=parseInt(f.seen||\"0\",10)||0;\n      const be=best?(parseInt(epNum(best.title)||\"0\",10)||0):0;\n      const on=(f.chk&&f.chk.n)||0;   /* sajo-cw1374: \u0623\u0639\u0644\u0649 \u062d\u0644\u0642\u0629 \u0644\u0642\u064a\u062a\u0647\u0627 \u0639\u0644\u0649 \u0635\u0641\u062d\u0629 \u0627\u0644\u0645\u0633\u0644\u0633\u0644 */\n      const ep=Math.max(be,on);\n      if(!ep&&!f.url)return null;\n      const u=((on>be&&f.chk&&f.chk.u)?f.chk.u:((best&&best.url)||f.url));\n      return {f:f,best:best,isNew:ep>se,ep:ep,on:on,url:u};\n    }).filter(Boolean);\n    rows.sort((a,b)=>((b.isNew?1:0)-(a.isNew?1:0))||(((b.best&&(b.best.lastAt||b.best.at))||b.f.at||0)-((a.best&&(a.best.lastAt||a.best.at))||a.f.at||0)));"),
    ("loop",
    "    rows.slice(0,20).forEach(r=>{\n      const f=r.f,b=r.best,st=siteById(f.siteId)||siteById(b.siteId);\n      const w=W[vkey(b.url)];let pct=0,sub=st?st.name:hostOf(b.url);\n      if(w&&w.d>0){pct=Math.min(1,w.t/w.d);sub=(pct>=0.97?\"\u2713 \u062e\u0644\u0635\u062a\u0647\u0627\":\"\u23f1 \"+fmtT(w.t)+\" \u0645\u0646 \"+fmtT(w.d))}\n      const nm=seriesName(b.title)+(r.ep?\" \u00b7 \u062d\u0644\u0642\u0629 \"+r.ep:\"\");\n      const t=tileEl({name:nm,url:b.url,icon:b.icon||f.icon||(st&&st.icon)||\"\",sub:sub,cap:true,badge:r.isNew,menu:()=>tileMenu(\"cont\",b)});\n      if(r.isNew){const nb=document.createElement(\"div\");nb.className=\"newb\";nb.textContent=\"\u062c\u062f\u064a\u062f\";t.querySelector(\".thumb\").appendChild(nb)}\n      if(pct>0&&pct<0.97){const pb=document.createElement(\"div\");pb.className=\"pbar\";pb.innerHTML='<i style=\"width:'+Math.round(pct*100)+'%\"></i>';t.querySelector(\".thumb\").appendChild(pb)}\n      t.onclick=()=>{try{const rec=Object.assign({},f,{seen:String(r.ep||f.seen),at:Date.now()});items.set(rec.id,rec);saveLocal()}catch(e){}};\n      ff.appendChild(t);\n    });",
    "    rows.slice(0,20).forEach(r=>{\n      const f=r.f,b=r.best,st=siteById(f.siteId)||siteById(b&&b.siteId);\n      const turl=r.url||(b&&b.url)||f.url;\n      const w=b?W[vkey(b.url)]:null;let pct=0,sub=st?st.name:hostOf(turl);\n      if(w&&w.d>0){pct=Math.min(1,w.t/w.d);sub=(pct>=0.97?\"\u2713 \u062e\u0644\u0635\u062a\u0647\u0627\":\"\u23f1 \"+fmtT(w.t)+\" \u0645\u0646 \"+fmtT(w.d))}\n      const nm=(b?seriesName(b.title):(f.t||hostOf(turl)))+(r.ep?\" \u00b7 \u062d\u0644\u0642\u0629 \"+r.ep:\"\");\n      const t=tileEl({name:nm,url:turl,icon:(b&&b.icon)||f.icon||(st&&st.icon)||\"\",sub:sub,cap:true,badge:r.isNew,menu:()=>{if(b)tileMenu(\"cont\",b)}});\n      if(pct>0&&pct<0.97){const pb=document.createElement(\"div\");pb.className=\"pbar\";pb.innerHTML='<i style=\"width:'+Math.round(pct*100)+'%\"></i>';t.querySelector(\".thumb\").appendChild(pb)}\n      t.onclick=()=>{try{const rec=Object.assign({},f,{seen:String(r.ep||f.seen),at:Date.now()});items.set(rec.id,rec);saveLocal();followBar()}catch(e){}};\n      ff.appendChild(t);\n    });"),
    ("bar-hook",
    "    if(UI.kidsOn){fr.innerHTML=\"\";fr.hidden=true;if(fh)fh.hidden=true}",
    "    if(UI.kidsOn){fr.innerHTML=\"\";fr.hidden=true;if(fh)fh.hidden=true}\n    followBar();   /* sajo-cw1374 */"),
    ("boot",
    "loadLocal();applyRedirects();repairYtTiles();render();focusBoot();",
    "loadLocal();applyRedirects();repairYtTiles();render();focusBoot();followBoot();   /* sajo-cw1374 */"),
]

STEPS['cw1375'] = [
    ("helper",
    "function openRemoteTab(){",
    "/* sajo-cw1375: \u0627\u0644\u062a\u0644\u0641\u0632\u064a\u0648\u0646 \u064a\u0634\u0648\u0641 \u0643\u0648\u062f \u0627\u0644\u0631\u0628\u0637\u060c \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644 \u0628\u0633 \u0647\u0648 \u0627\u0644\u0644\u064a \u064a\u0634\u0648\u0641 \u062e\u0627\u0646\u0629 \u0627\u0644\u0625\u062f\u062e\u0627\u0644 */\nfunction rmIsPhone(){try{return !!(window.Android&&Android.isPhone&&Android.isPhone())}catch(e){return false}}\nfunction rmtOpen(){ if(rmIsPhone()){ try{openRemoteTab()}catch(e){} } else { try{openPair()}catch(e){} } }\nfunction openRemoteTab(){"),
    ("button",
    "if(rb)rb.onclick=openRemoteTab;",
    "if(rb)rb.onclick=rmtOpen;   /* sajo-cw1375 */"),
    ("state",
    "  const r=rmState();\n  let qr='';try{qr=Android.pairQr()||''}catch(e){}",
    "  let qr='';try{qr=Android.pairQr()||''}catch(e){}\n  const r=rmState();   /* sajo-cw1375: \u0628\u0639\u062f \u0645\u0627 \u0627\u0644\u0631\u064a\u0645\u0648\u062a \u064a\u0642\u0648\u0645\u060c \u0639\u0634\u0627\u0646 \u0627\u0644\u0639\u0646\u0648\u0627\u0646 \u0648\u0627\u0644\u0628\u0648\u0631\u062a \u064a\u0637\u0644\u0639\u0648\u0627 \u0635\u062d */"),
    ("pairinfo",
    "    +'<div style=\"font-size:2.6vh;font-weight:800\">\u0635\u0648\u0651\u0631 \u0627\u0644\u0643\u0648\u062f \u062f\u0647 \u0628\u0643\u0627\u0645\u064a\u0631\u0627 \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644</div>'\n    +'<div dir=\"ltr\" style=\"font-size:3.6vh;font-weight:900;letter-spacing:.3em\">'+esc(r.pin||'')+'</div>'\n    +'<div style=\"font-size:1.9vh;opacity:.75\">\u0623\u0648 \u0627\u0643\u062a\u0628 \u0627\u0644\u0631\u0642\u0645 \u062f\u0647 \u0641\u064a \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644 \u2014 \u0627\u0644\u0639\u0646\u0648\u0627\u0646 \u0644\u0644\u0627\u062d\u062a\u064a\u0627\u0637 <b dir=\"ltr\">'+esc(r.ip||'')+':'+r.port+'</b></div>",
    "    +'<div style=\"font-size:2.4vh;font-weight:800\">\u0635\u0648\u0651\u0631 \u0627\u0644\u0643\u0648\u062f \u062f\u0647 \u0628\u0643\u0627\u0645\u064a\u0631\u0627 \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644</div>'\n    +'<div dir=\"ltr\" style=\"font-size:4.6vh;font-weight:900;letter-spacing:.35em\">'+esc(r.pin||'')+'</div>'\n    +'<div style=\"font-size:2vh;opacity:.8\">\u0623\u0648 \u0627\u0643\u062a\u0628 \u0627\u0644\u0631\u0642\u0645 \u062f\u0647 \u0641\u064a \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644</div>'\n    +'<div style=\"font-size:1.9vh;opacity:.85\">\u0627\u0644\u0639\u0646\u0648\u0627\u0646 \u0639\u0644\u0649 \u0627\u0644\u0634\u0628\u0643\u0629: <b dir=\"ltr\">'+esc(r.ip||'\u2014')+':'+esc(String(r.port||8765))+'</b></div>'\n    +'<div style=\"font-size:1.8vh;opacity:.7\">\u23f3 \u0645\u0633\u062a\u0646\u064a \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644 \u064a\u062a\u0635\u0644\u2026</div>"),
]

STEPS['cw1375j'] = [
    ("localIp",
    "    private String localIp() {\n        try {\n            java.util.Enumeration<java.net.NetworkInterface> en = java.net.NetworkInterface.getNetworkInterfaces();\n            while (en != null && en.hasMoreElements()) {\n                java.net.NetworkInterface ni = en.nextElement();\n                if (!ni.isUp() || ni.isLoopback()) continue;\n                java.util.Enumeration<java.net.InetAddress> ad = ni.getInetAddresses();\n                while (ad.hasMoreElements()) {\n                    java.net.InetAddress a = ad.nextElement();\n                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();\n                }\n            }\n        } catch (Exception ignored) { }\n        return \"\";\n    }",
    "    private String localIp() {\n        // sajo-cw1375: \u0639\u0646\u0648\u0627\u0646 \u0627\u0644\u0634\u0628\u0643\u0629 \u0627\u0644\u0645\u062d\u0644\u064a\u0629 \u0627\u0644\u0644\u064a \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644 \u0634\u0627\u064a\u0641\u0647 \u2014 \u0628\u0646\u0633\u064a\u0628 \u0627\u0644\u0648\u0627\u064a \u0641\u0627\u064a/\u0627\u0644\u0625\u064a\u062b\u0631\u0646\u062a \u0648\u0628\u0646\u0637\u0646\u0651\u0634 \u0639\u0644\u0649 VPN \u0648\u0627\u0644\u0628\u064a\u0627\u0646\u0627\u062a\n        try {\n            String fallback = \"\";\n            java.util.Enumeration<java.net.NetworkInterface> en = java.net.NetworkInterface.getNetworkInterfaces();\n            while (en != null && en.hasMoreElements()) {\n                java.net.NetworkInterface ni = en.nextElement();\n                if (!ni.isUp() || ni.isLoopback()) continue;\n                String nm = ni.getName() == null ? \"\" : ni.getName().toLowerCase();\n                if (nm.startsWith(\"tun\") || nm.startsWith(\"ppp\") || nm.startsWith(\"rmnet\") || nm.startsWith(\"dummy\") || nm.startsWith(\"clat\") || nm.startsWith(\"p2p\")) continue;\n                java.util.Enumeration<java.net.InetAddress> ad = ni.getInetAddresses();\n                while (ad.hasMoreElements()) {\n                    java.net.InetAddress a = ad.nextElement();\n                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) {\n                        String ip = a.getHostAddress();\n                        if (nm.startsWith(\"wlan\") || nm.startsWith(\"eth\")) return ip;\n                        if (fallback.isEmpty()) fallback = ip;\n                    }\n                }\n            }\n            if (!fallback.isEmpty()) return fallback;\n        } catch (Exception ignored) { }\n        return \"\";\n    }"),
]

STEPS['cw1376'] = [
    ("rnd",
    "    b2.onclick=function(){var x=pick();if(x)openUrl(x.url)};",
    "/* sajo-cw1376: محتار؟ — فيلم من «الأكثر مشاهدة» على IMDb، وندوّر عليه في مواقعك */\nvar RND_SEEN={},RND_LIST=null,RND_BUSY=0;\nfunction rndLog(s){try{if(window.Android&&Android.diag)Android.diag(s)}catch(e){}}\nfunction rndTitles(html){\n  var out=[],re=/<h3[^>]*class=\"[^\"]*ipc-title__text[^\"]*\"[^>]*>([\\s\\S]{1,140}?)<\\/h3>/gi,m;\n  var s=String(html||\"\");\n  while((m=re.exec(s))){\n    var t=String(m[1]).replace(/<[^>]+>/g,\"\").replace(/^\\s*\\d+\\.\\s*/,\"\").replace(/\\s+/g,\" \").trim();\n    if(!t||t.length<2)continue;\n    var tail=s.slice(m.index,m.index+4000),rm=tail.match(/ipc-rating-star--rating[^>]*>\\s*([0-9.]+)\\s*</);\n    out.push({t:t,r:rm?rm[1]:\"\"});\n    if(out.length>=25)break;\n  }\n  return out;\n}\nfunction rndClose(){try{var w=document.getElementById(\"rndCard\");if(w)w.remove()}catch(e){}}\nfunction rndCard(it,first){\n  rndClose();\n  var w=document.createElement(\"div\");w.id=\"rndCard\";\n  w.style.cssText=\"position:fixed;inset:0;z-index:99999;background:rgba(0,0,0,.78);display:flex;align-items:center;justify-content:center;direction:rtl\";\n  var img=first&&first.icon?first.icon:\"\";\n  w.innerHTML='<div style=\"background:#1c1416;border:1px solid #3a2d30;border-radius:20px;padding:18px;display:flex;gap:18px;align-items:center;max-width:88%\">'\n    +'<div style=\"width:26vh;height:38vh;border-radius:14px;background:'+(img?'url('+img+') center/cover':'#2a1f22')+';flex:0 0 auto\"></div>'\n    +'<div style=\"min-width:0\">'\n    +'<div id=\"rndName\" style=\"font:900 clamp(20px,2.6vh,34px) Cairo,sans-serif;color:#fff;cursor:pointer\">'+esc(it.t)+'</div>'\n    +'<div style=\"font:600 16px Cairo,sans-serif;color:#b9a9ab;margin-top:6px\">'+(it.r?'★ '+esc(it.r)+' على IMDb · ':'')+'موجود على '+esc((first&&first.sub)||\"مواقعك\")+'</div>'\n    +'<div style=\"font:600 15px Cairo,sans-serif;color:#8f8082;margin-top:4px\">دوس على الاسم تشوف كل النتايج</div>'\n    +'<div style=\"display:flex;gap:10px;margin-top:16px\"><button id=\"rndGo\" class=\"fbtn\" data-nav>▶ شغّلها</button><button id=\"rndCh\" class=\"fbtn\" data-nav>🎲 غيّرها</button><button id=\"rndX\" class=\"fbtn\" data-nav>تمام</button></div>'\n    +'</div></div>';\n  document.body.appendChild(w);\n  var openSearch=function(){try{rndClose();var q=document.getElementById(\"q\");if(q){q.value=it.t;q.dispatchEvent(new Event(\"input\"))}runUnifiedSearch(it.t);toast('بيدوّر على «'+it.t+'» في كل مواقعك')}catch(e){}};\n  w.querySelector(\"#rndName\").onclick=openSearch;\n  w.querySelector(\"#rndGo\").onclick=function(){try{rndClose();openUrl(first.url)}catch(e){}};\n  w.querySelector(\"#rndCh\").onclick=function(){try{rndClose();rndPick(0)}catch(e){}};\n  w.querySelector(\"#rndX\").onclick=rndClose;\n  setTimeout(function(){var b=w.querySelector(\"#rndGo\");if(b){try{b.focus()}catch(e){}}},60);\n}\nfunction rndPick(attempt){\n  attempt=attempt||0;\n  if(RND_BUSY)return; RND_BUSY=1;\n  var go=function(list){\n    RND_BUSY=0;\n    if(!list||!list.length){toast(\"مفيش حاجة متاحة دلوقتي\");return}\n    var pool=list.filter(function(x){return !RND_SEEN[x.t]});\n    if(!pool.length){RND_SEEN={};pool=list.slice()}\n    var it=pool[Math.floor(Math.random()*pool.length)];\n    RND_SEEN[it.t]=1;\n    runUnifiedSearch(it.t).then(function(){\n      var n=(SEARCHRES||[]).length;\n      rndLog(\"RND try=\"+(attempt+1)+\" q=\"+it.t+\" n=\"+n);\n      if(n>0){rndCard(it,SEARCHRES[0])}\n      else if(attempt<2){rndPick(attempt+1)}\n      else {toast(\"مفيش حاجة متاحة دلوقتي\")}\n    });\n  };\n  if(RND_LIST)return go(RND_LIST);\n  fetchPage(\"https://www.imdb.com/chart/moviemeter/\").then(function(r){\n    var l=rndTitles(r&&r.body||\"\");\n    if(l.length)RND_LIST=l;\n    rndLog(\"RND imdb=\"+(l?l.length:0));\n    go(l);\n  });\n}\n    b2.onclick=function(){rndPick(0)};   /* sajo-cw1376 */"),
]

STEPS['cw1377'] = [
    ("pair",
    "  let qr='';try{qr=Android.pairQr()||''}catch(e){}\n  const r=rmState();   /* sajo-cw1375: بعد ما الريموت يقوم، عشان العنوان والبورت يطلعوا صح */\n  const d=document.createElement('div');\n  d.id='pairScreen';\n  d.style.cssText='position:fixed;inset:0;z-index:99999;background:#0b0f0e;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:1.2vh;padding:2vh 2vw;text-align:center;overflow:hidden';\n  d.innerHTML=(qr?'<img alt=\"QR\" style=\"height:50vh;max-width:50vw;width:auto;background:#fff;padding:1vh;border-radius:14px\" src=\"'+qr+'\">':'<div style=\"font-size:2.4vh;opacity:.85\">مش قادر أعمل الكود — اقفل الريموت وشغّله تاني.</div>')\n    +'<div style=\"font-size:2.4vh;font-weight:800\">صوّر الكود ده بكاميرا الموبايل</div>'\n    +'<div dir=\"ltr\" style=\"font-size:4.6vh;font-weight:900;letter-spacing:.35em\">'+esc(r.pin||'')+'</div>'\n    +'<div style=\"font-size:2vh;opacity:.8\">أو اكتب الرقم ده في الموبايل</div>'\n    +'<div style=\"font-size:1.9vh;opacity:.85\">العنوان على الشبكة: <b dir=\"ltr\">'+esc(r.ip||'—')+':'+esc(String(r.port||8765))+'</b></div>'\n    +'<div style=\"font-size:1.8vh;opacity:.7\">⏳ مستني الموبايل يتصل…</div>'\n    +'<div class=\"acts\" style=\"justify-content:center\"><button id=\"pairClose\" class=\"fbtn\" data-nav style=\"font-size:2.2vh;padding:.6vh 2.4vw\">تمام</button></div>';\n",
    "  let qr='';try{qr=Android.pairQr()||''}catch(e){}\n  let r=rmState();   /* sajo-cw1375: بعد ما الريموت يقوم، عشان العنوان والبورت يطلعوا صح */\n  /* sajo-cw1377: الرقم مستقل عن الكود — بيظهر فوق ولو الـQR فشل أو لسه السيرفر بيقوم */\n  let pin=String(r.pin||'');\n  if(!pin){try{const pu=(window.Android&&Android.pairUrl)?Android.pairUrl():'';const mm=String(pu||'').match(/[?&]k=([0-9]{4,8})/);if(mm)pin=mm[1]}catch(e){}}\n  if(!pin){try{r=rmState();pin=String(r.pin||'')}catch(e){}}\n  if(!pin){try{const mm2=String(qr||'').match(/([0-9]{6})/);if(mm2)pin=mm2[1]}catch(e){}}\n  const rip=String(r.ip||'—'), rport=String(r.port||8765);\n  const d=document.createElement('div');\n  d.id='pairScreen';\n  d.style.cssText='position:fixed;inset:0;z-index:99999;background:#0b0f0e;display:flex;flex-direction:column;align-items:center;justify-content:flex-start;gap:.9vh;padding:1.4vh 2vw;text-align:center;overflow:auto';\n  d.innerHTML=\n     '<div style=\"font-size:1.9vh;font-weight:700;opacity:.7\">اكتب الرقم ده في الموبايل</div>'\n    +'<div id=\"pairPin\" dir=\"ltr\" style=\"font:900 clamp(56px,8vh,104px)/1.05 Cairo,sans-serif;letter-spacing:.16em;color:#fff;background:#161b19;border:2px solid #e50914;border-radius:18px;padding:.35vh 3vw;box-shadow:0 0 0 5px rgba(229,9,20,.14)\">'+esc(pin||'——————')+'</div>'\n    +'<div style=\"display:flex;align-items:center;gap:2.4vw\">'\n      +'<div style=\"font-size:1.85vh;line-height:1.75;opacity:.9;text-align:right\">صوّر الكود بكاميرا الموبايل<br><span style=\"opacity:.85\">أو العنوان: <b dir=\"ltr\">'+esc(rip)+':'+esc(rport)+'</b></span><br><span style=\"opacity:.7\">⏳ مستني الموبايل يتصل…</span></div>'\n      +(qr?'<img alt=\"QR\" style=\"height:33vh;max-height:300px;width:auto;background:#fff;padding:.8vh;border-radius:12px\" src=\"'+qr+'\">':'<div style=\"height:33vh;max-height:300px;width:33vh;max-width:300px;border:2px dashed #3a4a44;border-radius:12px;display:flex;align-items:center;justify-content:center;font-size:1.7vh;opacity:.7;padding:2vh\">الكود مش ظاهر — استخدم الرقم</div>')\n    +'</div>'\n    +'<div class=\"acts\" style=\"justify-content:center;margin-top:.4vh\"><button id=\"pairClose\" class=\"fbtn\" data-nav style=\"font-size:2.2vh;padding:.6vh 2.4vw\">تمام</button></div>';\n"),
]

STEPS['cw1378'] = [
    ("column",
    "  d.innerHTML=\n     '<div style=\"font-size:1.9vh;font-weight:700;opacity:.7\">اكتب الرقم ده في الموبايل</div>'\n    +'<div id=\"pairPin\" dir=\"ltr\" style=\"font:900 clamp(56px,8vh,104px)/1.05 Cairo,sans-serif;letter-spacing:.16em;color:#fff;background:#161b19;border:2px solid #e50914;border-radius:18px;padding:.35vh 3vw;box-shadow:0 0 0 5px rgba(229,9,20,.14)\">'+esc(pin||'——————')+'</div>'\n    +'<div style=\"display:flex;align-items:center;gap:2.4vw\">'\n      +'<div style=\"font-size:1.85vh;line-height:1.75;opacity:.9;text-align:right\">صوّر الكود بكاميرا الموبايل<br><span style=\"opacity:.85\">أو العنوان: <b dir=\"ltr\">'+esc(rip)+':'+esc(rport)+'</b></span><br><span style=\"opacity:.7\">⏳ مستني الموبايل يتصل…</span></div>'\n      +(qr?'<img alt=\"QR\" style=\"height:33vh;max-height:300px;width:auto;background:#fff;padding:.8vh;border-radius:12px\" src=\"'+qr+'\">':'<div style=\"height:33vh;max-height:300px;width:33vh;max-width:300px;border:2px dashed #3a4a44;border-radius:12px;display:flex;align-items:center;justify-content:center;font-size:1.7vh;opacity:.7;padding:2vh\">الكود مش ظاهر — استخدم الرقم</div>')\n    +'</div>'\n    +'<div class=\"acts\" style=\"justify-content:center;margin-top:.4vh\"><button id=\"pairClose\" class=\"fbtn\" data-nav style=\"font-size:2.2vh;padding:.6vh 2.4vw\">تمام</button></div>';\n",
    "  d.innerHTML=\n     '<div style=\"font-size:1.9vh;font-weight:700;opacity:.7\">اكتب الرقم ده في الموبايل</div>'\n    +'<div id=\"pairPin\" dir=\"ltr\" style=\"font:900 clamp(56px,8vh,104px)/1.05 Cairo,sans-serif;letter-spacing:.16em;color:#fff;background:#161b19;border:2px solid #e50914;border-radius:18px;padding:.35vh 3vw;box-shadow:0 0 0 5px rgba(229,9,20,.14)\">'+esc(pin||'——————')+'</div>'\n    +(qr?'<img alt=\"QR\" style=\"height:30vh;max-height:280px;width:auto;background:#fff;padding:.8vh;border-radius:12px;margin:.2vh 0\" src=\"'+qr+'\">':'<div style=\"height:30vh;max-height:280px;width:30vh;max-width:280px;border:2px dashed #3a4a44;border-radius:12px;display:flex;align-items:center;justify-content:center;font-size:1.7vh;opacity:.7;padding:2vh;margin:.2vh 0\">الكود مش ظاهر — استخدم الرقم</div>')\n    +'<div style=\"font-size:1.85vh;line-height:1.7;opacity:.9;text-align:center;max-width:80vw\">صوّر الكود بكاميرا الموبايل<br><span style=\"opacity:.85\">أو العنوان: <b dir=\"ltr\">'+esc(rip)+':'+esc(rport)+'</b></span><br><span style=\"opacity:.7\">⏳ مستني الموبايل يتصل…</span></div>'\n    +'<div class=\"acts\" style=\"justify-content:center;margin-top:.4vh\"><button id=\"pairClose\" class=\"fbtn\" data-nav style=\"font-size:2.2vh;padding:.6vh 2.4vw\">تمام</button></div>';\n"),
]

STEPS['cw1379'] = [
    ("css",
    "<style>/* sajo-cw1372",
    "<style>/* sajo-cw1379: الشبكة الموحّدة */\n#uniGrid{position:fixed;inset:0;z-index:99997;background:#0b0f0e;display:flex;flex-direction:column;gap:1.2vh;padding:1.6vh 2vw;overflow:hidden}\n.ugtop{display:flex;align-items:center;gap:1.2vw;flex:0 0 auto}\n.ugchips{display:flex;gap:.8vw}\n.ugchip{font:800 1.8vh Cairo,sans-serif;padding:.9vh 1.8vw;border-radius:999px;background:#1d1416;border:1px solid #3a2124;color:#e9dfe0}\n.ugchip.on{background:#e50914;border-color:#e50914;color:#fff}\n.ugq{flex:1;display:flex;align-items:center;gap:.6vw;background:#1d1416;border:1px solid #3a2124;border-radius:999px;padding:.7vh 1.4vw}\n.ugq input{flex:1;background:transparent;border:0;color:#fff;font:600 1.8vh Cairo,sans-serif;outline:none;min-width:0}\n.ugbody{flex:1 1 auto;overflow:auto;padding-bottom:1vh}\n.uggrid{display:grid;grid-template-columns:repeat(5,1fr);gap:1.4vh 1vw}\n.ugc{position:relative;display:flex;flex-direction:column;gap:.5vh;text-decoration:none;min-width:0;border-radius:16px;padding:0}\n.ugp{position:relative;border-radius:14px;overflow:hidden;height:23vh;background:#241a1c;border:1px solid rgba(255,255,255,.07);box-shadow:0 8px 20px rgba(0,0,0,.45)}\n.ugp img{width:100%;height:100%;object-fit:cover;display:block}\n.ugp .ltr{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;font:900 4.6vh Cairo,sans-serif;color:rgba(255,255,255,.9);background:linear-gradient(160deg,#2a1f22,#1a1315);text-shadow:0 2px 10px rgba(0,0,0,.6)}\n.ugr{position:absolute;top:.7vh;right:.5vw;background:rgba(12,10,10,.84);border:1px solid rgba(255,255,255,.16);border-radius:9px;padding:.15vh .55vw;font:800 1.55vh Cairo,sans-serif;color:#fff}\n.ugr b{color:#f5c518}\n.ugs{position:absolute;bottom:.7vh;left:.5vw;max-width:82%;background:rgba(12,10,10,.82);border:1px solid rgba(255,255,255,.16);border-radius:9px;padding:.1vh .5vw;font:800 1.35vh Cairo,sans-serif;color:#fff;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}\n.ugn{font:700 1.7vh Cairo,sans-serif;color:#e3d8da;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;padding:0 .2vw}\n.ugc:focus,.ugc:focus-visible{outline:none}\n.ugc:focus .ugp,.ugc:focus-visible .ugp{outline:3px solid #e50914;outline-offset:2px;transform:scale(1.03);transition:transform .15s ease}\n.ugc:focus .ugn,.ugc:focus-visible .ugn{color:#fff}\n.ugstate{padding:8vh 2vw;text-align:center;font:700 2.2vh Cairo,sans-serif;color:#9c8d90}</style>\n<style>/* sajo-cw1372"),
    ("js",
    "})();\n</script>\n</body>",
    "})();\n</script>\n<script>\n/* sajo-cw1379: الشبكة الموحّدة — صفحة جوه ساجو، مش بدل البلاطات */\nvar UG={open:0,filter:'all',q:'',busy:0};\nfunction ugCat(x){try{return trCatOf(x)}catch(e){return x&&x.cat||''}}\nfunction ugKind(cat){return (cat==='mar'||cat==='mfr')?'movie':'series'}\nfunction ugSrc(){\n  try{\n    var l=(typeof trEligibleList==='function'?trEligibleList():(TR&&TR.list)||[]);\n    return (l||[]).filter(function(x){return x&&x.u&&x.t});\n  }catch(e){return []}\n}\nfunction ugCard(x){\n  var a=document.createElement('a');\n  a.className='ugc';a.href=x.u;a.target='_blank';a.rel='noopener';a.setAttribute('data-nav','');\n  var cat=ugCat(x),kind=ugKind(cat);\n  var im=(function(){try{return IMDBC[imdbKey(x.t)]||null}catch(e){return null}})();\n  var p=document.createElement('div');p.className='ugp';\n  if(x.img){var i=document.createElement('img');i.src=x.img;i.alt='';p.appendChild(i)}\n  else{var l=document.createElement('div');l.className='ltr';l.textContent=String(x.t||'?').trim().charAt(0)||'?';p.appendChild(l)}\n  var r=document.createElement('div');r.className='ugr';r.innerHTML='<b>★</b> '+esc(im&&im.r?im.r:'—');p.appendChild(r);\n  var s=document.createElement('div');s.className='ugs';s.textContent=x.sn||hostOf(x.u);p.appendChild(s);\n  var n=document.createElement('div');n.className='ugn';n.textContent=x.t;a.appendChild(p);a.appendChild(n);\n  a.dataset.kind=kind;a.dataset.key=imdbKey(x.t);\n  return a;\n}\nfunction ugRender(){\n  var host=document.getElementById('uniGrid');if(!host)return;\n  var body=host.querySelector('.ugbody');if(!body)return;\n  var all=ugSrc(),q=UG.q.trim().toLowerCase(),f=UG.filter;\n  var list=all.filter(function(x){\n    if(f!=='all'&&ugKind(ugCat(x))!==f)return false;\n    if(q&&String(x.t||'').toLowerCase().indexOf(q)<0)return false;\n    return true;\n  });\n  body.innerHTML='';\n  var grid=document.createElement('div');grid.className='uggrid';\n  if(!list.length){\n    var st=document.createElement('div');st.className='ugstate';\n    st.textContent=UG.busy?'بجيب المحتوى من مواقعك…':(q?'مفيش نتايج للكلمة دي':'مفيش حاجة متاحة دلوقتي');\n    body.appendChild(st);\n    if(!UG.busy&&q&&!(SEARCHRES&&SEARCHRES.length&&SEARCHQ===UG.q)){try{runUnifiedSearch(UG.q)}catch(e){}}\n    return;\n  }\n  list.slice(0,60).forEach(function(x){grid.appendChild(ugCard(x))});\n  body.appendChild(grid);\n  var first=grid.querySelector('.ugc');if(first)try{first.focus({preventScroll:true})}catch(e){}\n  ugWarm(list);\n}\nvar ugWarmBusy=0;\nasync function ugWarm(list){\n  if(ugWarmBusy)return;ugWarmBusy=1;\n  try{\n    var need=list.filter(function(x){try{return !IMDBC[imdbKey(x.t)]}catch(e){return false}}).slice(0,10);\n    var got=0;\n    for(var i=0;i<need.length;i++){\n      var im=await imdbInfo(need[i].t);\n      if(im&&im.r)got++;\n      if(got&&(i%3===2))ugPaint();\n    }\n    if(got)ugPaint();\n  }catch(e){}finally{ugWarmBusy=0}\n}\nfunction ugPaint(){\n  try{\n    var host=document.getElementById('uniGrid');if(!host)return;\n    [].forEach.call(host.querySelectorAll('.ugc'),function(a){\n      var im=IMDBC[a.dataset.key];if(!im||!im.r)return;\n      var r=a.querySelector('.ugr');if(r)r.innerHTML='<b>★</b> '+esc(im.r);\n    });\n  }catch(e){}\n}\nfunction ugRefresh(){\n  var host=document.getElementById('uniGrid');if(!host)return;\n  UG.busy=1;ugRender();\n  var done=function(){UG.busy=0;ugRender()};\n  try{\n    if(typeof trRefresh==='function'){\n      Promise.resolve(trRefresh(true)).then(done).catch(done);\n      setTimeout(function(){if(UG.busy)done()},25000);\n    }else done();\n  }catch(e){done()}\n}\nfunction ugClose(){\n  UG.open=0;\n  var host=document.getElementById('uniGrid');if(host)host.remove();\n  try{focusHome()}catch(e){}\n}\nfunction ugOpen(){\n  if(UG.open)return;UG.open=1;\n  var d=document.createElement('div');d.id='uniGrid';\n  d.innerHTML='<div class=\"ugtop\">'\n    +'<button class=\"fbtn\" id=\"ugBack\" data-nav style=\"font-size:1.9vh;padding:.8vh 1.6vw\">✕ رجوع</button>'\n    +'<div class=\"ugchips\"><button class=\"ugchip on\" data-f=\"all\" data-nav>الكل</button><button class=\"ugchip\" data-f=\"movie\" data-nav>أفلام</button><button class=\"ugchip\" data-f=\"series\" data-nav>مسلسلات</button></div>'\n    +'<div class=\"ugq\"><span style=\"opacity:.7\">🔍</span><input id=\"ugQ\" type=\"search\" placeholder=\"دور في كل مواقعك…\" data-nav></div>'\n    +'</div><div class=\"ugbody\"></div>';\n  document.body.appendChild(d);\n  d.querySelector('#ugBack').onclick=ugClose;\n  [].forEach.call(d.querySelectorAll('.ugchip'),function(c){\n    c.onclick=function(){\n      UG.filter=c.dataset.f;\n      [].forEach.call(d.querySelectorAll('.ugchip'),function(x){x.classList.toggle('on',x===c)});\n      ugRender();\n    };\n  });\n  var qi=d.querySelector('#ugQ');\n  var t=null;\n  qi.addEventListener('input',function(){clearTimeout(t);t=setTimeout(function(){UG.q=qi.value||'';ugRender()},280)});\n  var had=ugSrc().length;\n  ugRender();\n  if(!had||Date.now()-(TR&&TR.at||0)>6*3600e3)ugRefresh();\n}\ndocument.addEventListener('keydown',function(e){\n  if(!UG.open)return;\n  var host=document.getElementById('uniGrid');if(!host)return;\n  var k=e.key;\n  if(k==='Escape'||k==='GoBack'||k==='BrowserBack'||k==='Backspace'){e.preventDefault();e.stopPropagation();ugClose();return}\n  if(k!=='ArrowLeft'&&k!=='ArrowRight'&&k!=='ArrowUp'&&k!=='ArrowDown')return;\n  var cards=[].filter.call(host.querySelectorAll('.ugc'),function(c){return c.offsetParent!==null});\n  if(!cards.length)return;\n  e.preventDefault();e.stopPropagation();\n  var i=cards.indexOf(document.activeElement),cols=5;\n  try{var g=host.querySelector('.uggrid');if(g)cols=Math.max(1,getComputedStyle(g).gridTemplateColumns.split(' ').length)}catch(x){}\n  var rtl=getComputedStyle(document.documentElement).direction==='rtl';\n  var step=k==='ArrowDown'?cols:k==='ArrowUp'?-cols:(k==='ArrowLeft'?(rtl?1:-1):(rtl?-1:1));\n  var j=i<0?0:Math.max(0,Math.min(cards.length-1,i+step));\n  try{cards[j].focus({preventScroll:false})}catch(x){}\n},true);\n(function(){\n  var hdr=document.querySelector('header');\n  if(!hdr||document.getElementById('uniBtn'))return;\n  var b=document.createElement('button');\n  b.className='hbtn';b.id='uniBtn';b.setAttribute('data-nav','');b.innerHTML='▦<span class=\"t\"> شبكة</span>';\n  var st=document.getElementById('st');\n  if(st&&st.parentNode===hdr)hdr.insertBefore(b,st);else hdr.appendChild(b);\n  b.onclick=function(){try{ugOpen()}catch(e){toast('مقدرتش أفتح الشبكة')}};\n})();\n</script>\n</body>"),
]

STEPS['cw1380'] = [
    ("big",
    ".uggrid{display:grid;grid-template-columns:repeat(5,1fr);gap:1.4vh 1vw}\n.ugc{position:relative;display:flex;flex-direction:column;gap:.5vh;text-decoration:none;min-width:0;border-radius:16px;padding:0}\n.ugp{position:relative;border-radius:14px;overflow:hidden;height:23vh;background:#241a1c;border:1px solid rgba(255,255,255,.07);box-shadow:0 8px 20px rgba(0,0,0,.45)}\n.ugp img{width:100%;height:100%;object-fit:cover;display:block}\n.ugp .ltr{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;font:900 4.6vh Cairo,sans-serif;color:rgba(255,255,255,.9);background:linear-gradient(160deg,#2a1f22,#1a1315);text-shadow:0 2px 10px rgba(0,0,0,.6)}\n.ugr{position:absolute;top:.7vh;right:.5vw;background:rgba(12,10,10,.84);border:1px solid rgba(255,255,255,.16);border-radius:9px;padding:.15vh .55vw;font:800 1.55vh Cairo,sans-serif;color:#fff}\n.ugr b{color:#f5c518}\n.ugs{position:absolute;bottom:.7vh;left:.5vw;max-width:82%;background:rgba(12,10,10,.82);border:1px solid rgba(255,255,255,.16);border-radius:9px;padding:.1vh .5vw;font:800 1.35vh Cairo,sans-serif;color:#fff;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}\n.ugn{font:700 1.7vh Cairo,sans-serif;color:#e3d8da;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;padding:0 .2vw}\n.ugc:focus,.ugc:focus-visible{outline:none}\n.ugc:focus .ugp,.ugc:focus-visible .ugp{outline:3px solid #e50914;outline-offset:2px;transform:scale(1.03);transition:transform .15s ease}\n.ugc:focus .ugn,.ugc:focus-visible .ugn{color:#fff}\n.ugstate{padding:8vh 2vw;text-align:center;font:700 2.2vh Cairo,sans-serif;color:#9c8d90}",
    ".uggrid{display:grid;grid-template-columns:repeat(4,1fr);gap:14px}\n.ugc{position:relative;display:flex;flex-direction:column;gap:6px;text-decoration:none;min-width:0;border-radius:18px;padding:0}\n.ugp{position:relative;border-radius:16px;overflow:hidden;height:33vh;background:#241a1c;border:1px solid rgba(255,255,255,.07);box-shadow:0 10px 24px rgba(0,0,0,.5)}\n.ugp img{width:100%;height:100%;object-fit:cover;display:block}\n.ugp .ltr{position:absolute;inset:0;display:flex;align-items:center;justify-content:center;font:900 64px Cairo,sans-serif;color:rgba(255,255,255,.92);background:linear-gradient(160deg,#2a1f22,#1a1315);text-shadow:0 2px 12px rgba(0,0,0,.6)}\n.ugr{position:absolute;top:8px;right:8px;background:rgba(12,10,10,.86);border:1px solid rgba(255,255,255,.18);border-radius:10px;padding:3px 9px;font:800 17px Cairo,sans-serif;color:#fff}\n.ugr b{color:#f5c518}\n.ugs{position:absolute;bottom:8px;left:8px;max-width:80%;background:rgba(12,10,10,.84);border:1px solid rgba(255,255,255,.18);border-radius:10px;padding:2px 8px;font:800 14px Cairo,sans-serif;color:#fff;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}\n.ugn{font:800 19px Cairo,sans-serif;color:#e9dee0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;padding:0 3px}\n.ugc:focus,.ugc:focus-visible{outline:none}\n.ugc:focus .ugp,.ugc:focus-visible .ugp{outline:4px solid #e50914;outline-offset:3px;transform:scale(1.04);transition:transform .15s ease}\n.ugc:focus .ugn,.ugc:focus-visible .ugn{color:#fff}\n.ugstate{padding:60px 20px;text-align:center;font:700 22px Cairo,sans-serif;color:#9c8d90}   /* sajo-cw1380 */"),
]

STEPS['cw1381'] = [
    ("guard",
    "  const k=imdbKey(title);if(!k||IMDBC[k])return IMDBC[k]||null;",
    "  const k=imdbKey(title);if(!k)return null;const cc=IMDBC[k];if(cc&&(cc.r||cc.tried))return cc;   /* sajo-cw1381 */"),
    ("sugg",
    "    let id=null;try{const j=JSON.parse(r1.body||'{}');const d=(j.d||[]).filter(x=>x&&x.id&&/^tt\\d+$/.test(x.id));if(d.length)id=d[0].id}catch(e){}\n    if(!id){IMDBC[k]={};return null}",
    "    let id=null,poster='';try{const j=JSON.parse(r1.body||'{}');const d=(j.d||[]).filter(x=>x&&x.id&&/^tt\\d+$/.test(x.id));if(d.length){id=d[0].id;poster=(d[0].i&&d[0].i.imageUrl)||''}}catch(e){}\n    if(poster){IMDBC[k]=Object.assign(IMDBC[k]||{},{p:poster});try{localStorage.setItem('sajo-imdb',JSON.stringify(IMDBC))}catch(e){}}   /* sajo-cw1381 */\n    if(!id){IMDBC[k]=Object.assign(IMDBC[k]||{},{tried:1});return null}"),
    ("save",
    "    IMDBC[k]={r:rt,d:String(ds).slice(0,220)};",
    "    IMDBC[k]={r:rt,d:String(ds).slice(0,220),p:poster||(IMDBC[k]&&IMDBC[k].p)||'',tried:1};   /* sajo-cw1381 */"),
    ("card",
    "  if(x.img){var i=document.createElement('img');i.src=x.img;i.alt='';p.appendChild(i)}\n  else{var l=document.createElement('div');l.className='ltr';l.textContent=String(x.t||'?').trim().charAt(0)||'?';p.appendChild(l)}\n  var r=document.createElement('div');r.className='ugr';r.innerHTML='<b>★</b> '+esc(im&&im.r?im.r:'—');p.appendChild(r);",
    "  var src=(im&&im.p)||x.img||'';   /* sajo-cw1381: بوستر IMDb بالاسم الأول، وبعده صورة الموقع */\n  if(src){var i=document.createElement('img');i.src=src;i.alt='';i.dataset.p='1';p.appendChild(i)}\n  else{var l=document.createElement('div');l.className='ltr';l.textContent=String(x.t||'?').trim().charAt(0)||'?';p.appendChild(l)}\n  var r=document.createElement('div');r.className='ugr';r.innerHTML='<b>★</b> '+esc(im&&im.r?im.r:'…');p.appendChild(r);"),
    ("paint",
    "      var im=IMDBC[a.dataset.key];if(!im||!im.r)return;\n      var r=a.querySelector('.ugr');if(r)r.innerHTML='<b>★</b> '+esc(im.r);",
    "      var im=IMDBC[a.dataset.key];if(!im)return;\n      if(im.r){var r=a.querySelector('.ugr');if(r)r.innerHTML='<b>★</b> '+esc(im.r)}\n      if(im.p){var p=a.querySelector('.ugp');var img=p&&p.querySelector('img');\n        if(p&&!img){var l=p.querySelector('.ltr');if(l)l.remove();img=document.createElement('img');img.dataset.p='1';p.insertBefore(img,p.firstChild)}\n        if(img&&img.getAttribute('src')!==im.p)img.src=im.p}   /* sajo-cw1381 */"),
    ("warm",
    "    var need=list.filter(function(x){try{return !IMDBC[imdbKey(x.t)]}catch(e){return false}}).slice(0,10);\n    var got=0;\n    for(var i=0;i<need.length;i++){\n      var im=await imdbInfo(need[i].t);\n      if(im&&im.r)got++;\n      if(got&&(i%3===2))ugPaint();\n    }",
    "    var need=list.filter(function(x){try{var c=IMDBC[imdbKey(x.t)];return !(c&&(c.r||c.tried))}catch(e){return false}}).slice(0,16);\n    var got=0;\n    for(var i=0;i<need.length;i++){\n      var im=await imdbInfo(need[i].t);\n      if(im&&(im.r||im.p))got++;\n      ugPaint();   /* sajo-cw1381: الكارت بيتحدّث أول بأول بدل ما يستنى الآخر */\n    }"),
]

STEPS['cw1382'] = [
    ("render",
    "function ugRender(){\n  var host=document.getElementById('uniGrid');if(!host)return;\n  var body=host.querySelector('.ugbody');if(!body)return;\n  var all=ugSrc(),q=UG.q.trim().toLowerCase(),f=UG.filter;\n  var list=all.filter(function(x){\n    if(f!=='all'&&ugKind(ugCat(x))!==f)return false;\n    if(q&&String(x.t||'').toLowerCase().indexOf(q)<0)return false;\n    return true;\n  });\n  body.innerHTML='';\n  var grid=document.createElement('div');grid.className='uggrid';\n  if(!list.length){\n    var st=document.createElement('div');st.className='ugstate';\n    st.textContent=UG.busy?'بجيب المحتوى من مواقعك…':(q?'مفيش نتايج للكلمة دي':'مفيش حاجة متاحة دلوقتي');\n    body.appendChild(st);\n    if(!UG.busy&&q&&!(SEARCHRES&&SEARCHRES.length&&SEARCHQ===UG.q)){try{runUnifiedSearch(UG.q)}catch(e){}}\n    return;\n  }\n  list.slice(0,60).forEach(function(x){grid.appendChild(ugCard(x))});\n  body.appendChild(grid);\n  var first=grid.querySelector('.ugc');if(first)try{first.focus({preventScroll:true})}catch(e){}\n  ugWarm(list);\n}",
    "function ugRender(keep){\n  var host=document.getElementById('uniGrid');if(!host)return;\n  var body=host.querySelector('.ugbody');if(!body)return;\n  var act=document.activeElement,akey=(act&&act.classList&&act.classList.contains('ugc'))?String(act.getAttribute('href')||''):'';\n  var all=ugAll(),q=UG.q.trim().toLowerCase(),f=UG.filter;\n  var list=all.filter(function(x){\n    if(f!=='all'&&ugKind(ugCat(x))!==f)return false;\n    if(q&&String(x.t||'').toLowerCase().indexOf(q)<0)return false;\n    return true;\n  });\n  body.innerHTML='';\n  var grid=document.createElement('div');grid.className='uggrid';\n  if(!list.length){\n    var st=document.createElement('div');st.className='ugstate';\n    st.textContent=UG.busy?'بجيب المحتوى من مواقعك…':(q?'مفيش نتايج للكلمة دي':'مفيش حاجة متاحة دلوقتي');\n    body.appendChild(st);\n    if(!UG.busy&&q&&!(SEARCHRES&&SEARCHRES.length&&SEARCHQ===UG.q)){try{runUnifiedSearch(UG.q)}catch(e){}}\n    return;\n  }\n  list.slice(0,400).forEach(function(x){grid.appendChild(ugCard(x))});\n  body.appendChild(grid);\n  var el=document.createElement('div');el.className='ugmore';\n  el.textContent=UG.done?'— خلص المحتوى —':(UG.moreBusy?'⏳ بجيب المزيد…':'');\n  body.appendChild(el);\n  var target=null;\n  if(keep&&akey){try{target=grid.querySelector('.ugc[href=\"'+akey.replace(/\"/g,'')+'\"]')}catch(e){}}\n  if(!target)target=grid.querySelector('.ugc');\n  if(target)try{target.focus({preventScroll:true})}catch(e){}\n  ugWarm(list);\n}"),
    ("nav",
    "  var j=i<0?0:Math.max(0,Math.min(cards.length-1,i+step));\n  try{cards[j].focus({preventScroll:false})}catch(x){}",
    "  var j=i<0?0:Math.max(0,Math.min(cards.length-1,i+step));\n  try{cards[j].focus({preventScroll:false})}catch(x){}\n  if(j>=cards.length-4)ugMore();   /* sajo-cw1382: قرّب من آخر المحتوى = هات دفعة جديدة */"),
    ("open",
    "  var had=ugSrc().length;\n  ugRender();\n  if(!had||Date.now()-(TR&&TR.at||0)>6*3600e3)ugRefresh();",
    "  var had=ugSrc().length;\n  ugRender();\n  var sc=d.querySelector('.ugbody');\n  if(sc)sc.addEventListener('scroll',function(){if(sc.scrollTop+sc.clientHeight>=sc.scrollHeight-260)ugMore()});\n  if(!had||Date.now()-(TR&&TR.at||0)>6*3600e3)ugRefresh();\n  setTimeout(function(){if(!UG.moreBusy&&!UG.done&&ugAll().length<24)ugMore()},1200);   /* sajo-cw1382 */"),
    ("css",
    ".ugstate{padding:60px 20px;text-align:center;font:700 22px Cairo,sans-serif;color:#9c8d90}",
    ".ugstate{padding:60px 20px;text-align:center;font:700 22px Cairo,sans-serif;color:#9c8d90}\n.ugmore{padding:18px 0 26px;text-align:center;font:700 17px Cairo,sans-serif;color:#9c8d90}\n.ugmore:empty{padding:0}"),
    ("mod",
    "function ugCard(x){",
    "/* sajo-cw1382: الشبكة بتكمّل لتحت لحد آخر المحتوى — بتجيب صفحات زيادة من كل موقع */\nUG.extra=[];UG.page={};UG.moreBusy=0;UG.done=false;UG.total=0;\nfunction ugAll(){return ugSrc().concat(UG.extra)}\nfunction ugGuessCat(x){\n  var t=String(x.t||''),u=String(x.u||'');\n  var mov=/فيلم|movie|\\/film|\\/movies?\\//i.test(t+' '+u);\n  var foreign=/[A-Za-z]{4}/.test(t);\n  return (mov?'m':'s')+(foreign?'fr':'ar');\n}\nfunction ugPageUrl(base,n,v){\n  var b=String(base||'').replace(/\\/+$/,'')+'/';\n  if(v===0)return b+'page/'+n+'/';\n  if(v===1)return b+'page/'+n;\n  return b+'?page='+n;\n}\nfunction ugLoader(on,done){\n  var host=document.getElementById('uniGrid');if(!host)return;\n  var el=host.querySelector('.ugmore');\n  if(!el){el=document.createElement('div');el.className='ugmore';host.querySelector('.ugbody').appendChild(el)}\n  if(done){el.textContent='— خلص المحتوى —';el.classList.add('end');return}\n  el.classList.toggle('on',!!on);\n  el.textContent=on?'⏳ بجيب المزيد…':'';\n}\nasync function ugMore(){\n  if(UG.moreBusy||UG.done)return;\n  UG.moreBusy=1;ugLoader(true);\n  var added=0,tried=0;\n  try{\n    var ss=(typeof trSources==='function'?trSources():[]).filter(function(s){return s&&s.url&&(typeof siteVisible!=='function'||siteVisible(s))}).slice(0,6);\n    for(var i=0;i<ss.length;i++){\n      var s=ss[i],host=hostOf(s.url),n=(UG.page[s.id]||1)+1,got=0;\n      for(var v=0;v<3&&!got;v++){\n        var r=await fetchPage(ugPageUrl(s.url,n,v));\n        var body=(r&&r.body)||'';\n        if(body.length<400)continue;\n        var links=linksFrom(body,s.url).filter(function(x){return hostOf(x.u)===host&&!/(\\/tag\\/|\\/category\\/|\\/page\\/|\\/search|\\/genre\\/|\\/label\\/)/i.test(x.u)});\n        var have={};ugAll().forEach(function(x){try{have[vkey(x.u)]=1}catch(e){}});\n        links.forEach(function(x){\n          var k;try{k=vkey(x.u)}catch(e){k=x.u}\n          if(have[k])return;have[k]=1;\n          UG.extra.push({u:x.u,t:x.t,sid:s.id,sn:s.name||host,cat:ugGuessCat(x)});\n          got++;added++;\n        });\n      }\n      tried++;\n      if(got)UG.page[s.id]=n;\n      if(tried>=2&&added>=12)break;\n    }\n  }catch(e){}\n  if(!added)UG.done=true;\n  UG.moreBusy=0;\n  ugLoader(false);\n  ugRender(1);\n  if(UG.done)ugLoader(false,true);\n  ugWarm(ugAll().slice(-40));\n  try{if(window.Android&&Android.diag)Android.diag('GRID more +'+added+' total='+ugAll().length)}catch(e){}\n}\nfunction ugCard(x){"),
]

STEPS['cw1373'] = [
    ("menu",
    "    if(/akwam/i.test(String(s.url||'')))items.push(['\u25b6 \u0634\u063a\u0651\u0644 \u0641\u064a \u0645\u0634\u063a\u0644 \u0633\u0627\u062c\u0648',()=>{akPlay(s.url,s.title||s.name)}]);   /* sajo-cw1369 */\n",
    "    /* sajo-cw1373: مشغّل أكوام اتشال من المنيو — الكود لسه موجود بس مفيش مدخل للمستخدم */\n"),
]

STEPS['yt1355'] = [
    ("no-mode-gate-1",
    '            if (isYt(h) && ytm == 1) { diag("YT mode=1 app=no result=web"); return false; }   /* sajo-yt1349 */\n',
    ''),
    ("no-mode-gate-2",
    '            if (isYt(h) && ytm == 1) { diag("APP skipped: mode=1 Sajo player"); return false; }\n',
    ''),
    ("app-first",
    '                    tries.add(Uri.parse("https://www.youtube.com/watch?v=" + vid + (list != null ? "&list=" + list : "") + (ts > 0 ? "&t=" + ts : "")));\n'
    '                    tries.add(Uri.parse("vnd.youtube://" + vid));',
    '                    tries.add(Uri.parse("vnd.youtube://" + vid));   /* sajo-yt1355: التطبيق الأول */\n'
    '                    tries.add(Uri.parse("https://www.youtube.com/watch?v=" + vid + (list != null ? "&list=" + list : "") + (ts > 0 ? "&t=" + ts : "")));'),
    ("resolve",
    '            for (String p : pk) {\n'
    '                for (Uri tu : tries) {\n'
    '                    try {\n'
    '                        Intent i = new Intent(Intent.ACTION_VIEW, tu).setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);\n'
    '                        startActivity(i);\n'
    '                        diag("APP " + p + " " + tu);\n'
    '                        if (isYt(h)) diag("YT mode=" + ytm + " app=yes result=app");   /* sajo-yt1349 */\n'
    '                        return true;\n'
    '                    } catch (Exception ex) { diag("APP-FAIL " + p + " " + tu.getScheme() + " " + ex.getClass().getSimpleName()); }\n'
    '                }\n'
    '            }\n'
    '            if (isYt(h)) diag("YT mode=" + ytm + " app=no result=web");   /* sajo-yt1349 */',
    '            for (String p : pk) {\n'
    '                for (Uri tu : tries) {\n'
    '                    try {\n'
    '                        Intent i = new Intent(Intent.ACTION_VIEW, tu).setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);\n'
    '                        /* sajo-yt1355: مش بنجرب ونستنى استثناء — بنسأل الأول: فيه حد يفتح الرابط ده؟ */\n'
    '                        if (i.resolveActivity(getPackageManager()) == null) { diag("YT try=app none " + p + " " + tu.getScheme()); continue; }\n'
    '                        startActivity(i);\n'
    '                        diag("YT try=app ok " + p + " " + tu.getScheme() + " " + tu);\n'
    '                        return true;\n'
    '                    } catch (Exception ex) { diag("YT try=app fail " + p + " " + tu.getScheme() + " " + ex.getClass().getSimpleName()); }\n'
    '                }\n'
    '            }\n'
    '            if (isYt(h)) diag("YT try=web " + url);'),
    ("no-crash-flag",
    '        if (tvPath && ytTvCrash()) {\n'
    '            if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);\n'
    '            diag("yt light site (tv page killed us before)");\n'
    '            v.loadUrl("https://m.youtube.com/");\n'
    '            return true;\n'
    '        }',
    '        if (tvPath && ytTvCrash()) diag("YT try=web tvcrash=1 (بنجرب صفحة TV برضه)");   /* sajo-yt1355: مفيش عَلَم بيقرر بدالنا */'),
    ("chooser",
    '    private void diag(String l) {',
    '    /* sajo-yt1355: الطريقتين فشلوا — اسأله، واكتب السبب في اللوج */\n'
    '    private void ytChooser(final String url) {\n'
    '        diag("YT try=fail " + url);\n'
    '        try {\n'
    '            new android.app.AlertDialog.Builder(this)\n'
    '                .setTitle("يوتيوب مش عارف يفتح")\n'
    '                .setMessage("جربت تطبيق يوتيوب وجربت صفحة يوتيوب جوه التطبيق. اختار:")\n'
    '                .setPositiveButton("افتح في يوتيوب", (d, w) -> {\n'
    '                    diag("YT chooser=app " + url);\n'
    '                    try {\n'
    '                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);\n'
    '                        startActivity(i);\n'
    '                    } catch (Exception e) { diag("YT chooser app fail " + e.getClass().getSimpleName()); Toast.makeText(MainActivity.this, "مفيش تطبيق يوتيوب", Toast.LENGTH_LONG).show(); }\n'
    '                })\n'
    '                .setNegativeButton("افتح في المتصفح", (d, w) -> { diag("YT chooser=web " + url); web.loadUrl(url); })\n'
    '                .show();\n'
    '        } catch (Exception ignored) { }\n'
    '    }\n'
    '    private void diag(String l) {'),
    ("err-hook",
    '                if (Build.VERSION.SDK_INT >= 23) { logLine("❌ " + e.getDescription() + " ← " + r.getUrl()); if (r.isForMainFrame()) diag("ERR " + e.getErrorCode() + " " + e.getDescription() + " " + r.getUrl()); }',
    '                if (Build.VERSION.SDK_INT >= 23) { logLine("❌ " + e.getDescription() + " ← " + r.getUrl()); if (r.isForMainFrame()) diag("ERR " + e.getErrorCode() + " " + e.getDescription() + " " + r.getUrl()); }\n'
    '                try { if (r.isForMainFrame() && isYt(Uri.parse(r.getUrl().toString()).getHost())) MainActivity.this.ytChooser(r.getUrl().toString()); } catch (Exception ignored) { }   /* sajo-yt1355 */'),
    ("http-hook",
    '                if (r.isForMainFrame()) diag("HTTP " + e.getStatusCode() + " " + r.getUrl());',
    '                if (r.isForMainFrame()) diag("HTTP " + e.getStatusCode() + " " + r.getUrl());\n'
    '                try { if (r.isForMainFrame() && isYt(Uri.parse(r.getUrl().toString()).getHost())) MainActivity.this.ytChooser(r.getUrl().toString()); } catch (Exception ignored) { }   /* sajo-yt1355 */'),
]

STEPS['yt1356'] = [
    ("mode-auto",
    '        diag("onCreate restored=" + (b != null));',
    '        try {\n'
    '            /* sajo-yt1356: الجهاز كان متسجل عليه ytmode=1 (ساجو بس) فالتطبيق المنصّب عمره ما اتجرب */\n'
    '            android.content.SharedPreferences yp0 = getSharedPreferences("adblock", MODE_PRIVATE);\n'
    '            if (!yp0.getBoolean("ytdef2", false)) {\n'
    '                int oldm = yp0.getInt("ytmode", 0);\n'
    '                yp0.edit().putInt("ytmode", 0).putBoolean("ytdef2", true).apply();\n'
    '                diag("YT ytmode=auto (كان " + oldm + ")");\n'
    '            }\n'
    '            diag("CW boot app=" + watchAll().length());\n'
    '        } catch (Exception ignored) { }\n'
    '        diag("onCreate restored=" + (b != null));'),
    ("mobile-no-tv",
    '            if (mv != null && ytTv() && ytAppInstalled()) {\n'
    '                if (!TV_UA.equals(st.getUserAgentString())) st.setUserAgentString(TV_UA);\n'
    '                android.util.Log.i("sajo", "ytRoute mobile->tv v=" + mv);\n'
    '                v.loadUrl("https://www.youtube.com/tv#/watch?v=" + mv);\n'
    '                return true;\n'
    '            }',
    '            if (mv != null && ytTv() && ytAppInstalled()) {\n'
    '                /* sajo-yt1356: مفيش تحويل لـ/tv خلاص — الصفحة الموبايل بتشتغل، وصفحة TV لأ */\n'
    '                if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);\n'
    '                diag("YT try=web m " + mv);\n'
    '                return false;\n'
    '            }'),
    ("web-not-tv",
    '        if ((ytTv() || tvPath) && isYt(host)) {\n'
    '            getSharedPreferences("ytsafe", MODE_PRIVATE).edit().putInt("pending", 1).apply();\n'
    '        }\n'
    '        if ((ytTv() || tvPath) && isYt(host)) {\n'
    '            if (!TV_UA.equals(st.getUserAgentString())) st.setUserAgentString(TV_UA);\n'
    '            String path = Uri.parse(url).getPath();\n'
    '            if (path == null || !path.startsWith("/tv")) {\n'
    '                android.util.Log.i("sajo", "ytRoute -> tv ua=Cobalt from " + url);\n'
    '                String vid = Uri.parse(url).getQueryParameter("v");\n'
    '                v.loadUrl("https://www.youtube.com/tv" + (vid != null ? "#/watch?v=" + vid : "#/"));\n'
    '                return true;\n'
    '            }\n'
    '            return false;\n'
    '        }',
    '        /* sajo-yt1356: صفحة /tv هي اللي مش شغالة على التلفزيون ده — m.youtube بالـUA العادي بدالها */\n'
    '        if (tvPath) {\n'
    '            String vid = Uri.parse(url).getQueryParameter("v");\n'
    '            String target = vid != null ? "https://m.youtube.com/watch?v=" + vid : "https://m.youtube.com/";\n'
    '            if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);\n'
    '            diag("YT try=web m " + target);\n'
    '            v.loadUrl(target);\n'
    '            return true;\n'
    '        }'),
    ("main-intent",
    '            if (isYt(h)) diag("YT try=web " + url);',
    '            for (String p : pk) {\n'
    '                try {\n'
    '                    Intent mi = getPackageManager().getLaunchIntentForPackage(p);\n'
    '                    if (mi == null) { diag("YT try=app none " + p + " main"); continue; }\n'
    '                    mi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);\n'
    '                    startActivity(mi);\n'
    '                    diag("YT try=app ok " + p + " main");\n'
    '                    return true;\n'
    '                } catch (Exception ex) { diag("YT try=app fail " + p + " main " + ex.getClass().getSimpleName()); }\n'
    '            }\n'
    '            if (isYt(h)) diag("YT try=web " + url);'),
    ("key-ring",
    '            if (l.length() > 150) l = l.substring(0, 150);\n'
    '            android.content.SharedPreferences sp = getSharedPreferences("diag", MODE_PRIVATE);',
    '            if (l.length() > 150) l = l.substring(0, 150);\n'
    '            android.content.SharedPreferences sp = getSharedPreferences("diag", MODE_PRIVATE);\n'
    '            /* sajo-yt1356: سطور CW وYT وPERF في حلقة صغيرة لوحدها عشان متتمسحش من اللوج */\n'
    '            if (l.startsWith("CW ") || l.startsWith("YT ") || l.startsWith("PERF ")) {\n'
    '                String kold = sp.getString("k", "");\n'
    '                String[] kl = kold.isEmpty() ? new String[0] : kold.split("\\n");\n'
    '                StringBuilder kb = new StringBuilder();\n'
    '                int kf = Math.max(0, kl.length - 9);\n'
    '                for (int i = kf; i < kl.length; i++) kb.append(kl[i]).append("\\n");\n'
    '                kb.append(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date())).append(\' \').append(l);\n'
    '                sp.edit().putString("k", kb.toString()).apply();\n'
    '            }'),
    ("key-expose",
    '        public String diag() { return getSharedPreferences("diag", MODE_PRIVATE).getString("d", ""); }',
    '        public String diag() { android.content.SharedPreferences sp = getSharedPreferences("diag", MODE_PRIVATE); String k = sp.getString("k", ""); return sp.getString("d", "") + (k.isEmpty() ? "" : "\\n" + k); }   /* sajo-yt1356 */'),
]

STEPS['yt1357'] = [
    ("recorder",
    '    private void ytChooser(final String url) {',
    '    /* sajo-yt1357: تسجيل المشاهدة من ناحية التطبيق كل ٥ ثواني — مش معتمد على أي سكربت محقون */\n'
    '    private final android.os.Handler recH = new android.os.Handler(android.os.Looper.getMainLooper());\n'
    '    private final Runnable recTick = new Runnable() {\n'
    '        @Override public void run() {\n'
    '            try {\n'
    '                if (pageUrl != null && !atHome()) {\n'
    '                    web.evaluateJavascript("(function(){var v=document.querySelector(\'video\');if(!v)return \'\';var d=v.duration;if(!isFinite(d)||d<60)return \'\';if(!(v.currentTime>5))return \'\';return Math.round(v.currentTime*1000)+\'|\'+Math.round(d*1000)})()", r -> {\n'
    '                        try {\n'
    '                            if (r == null) return;\n'
    '                            String t = r.replace("\\"", "").trim();\n'
    '                            if (t.isEmpty() || "null".equals(t)) return;\n'
    '                            String[] a = t.split("\\\\|");\n'
    '                            if (a.length != 2) return;\n'
    '                            double tt = Long.parseLong(a[0]) / 1000.0, dd = Long.parseLong(a[1]) / 1000.0;\n'
    '                            if (dd > 60 && tt > 5) saveWatch(pageUrl, tt, dd, pageTitle, null);\n'
    '                        } catch (Exception ignored) { }\n'
    '                    });\n'
    '                }\n'
    '            } catch (Exception ignored) { }\n'
    '            recH.postDelayed(this, 5000);\n'
    '        }\n'
    '    };\n'
    '    private void ytChooser(final String url) {'),
    ("recorder-start",
    '            diag("CW boot app=" + watchAll().length());',
    '            diag("CW boot app=" + watchAll().length());\n'
    '            recH.postDelayed(recTick, 5000);   /* sajo-yt1357 */'),
]

STEPS['yt1359'] = [
    ("no-id",
    '                } else tries.add(Uri.parse(url));',
    '                } else { diag("YT try=app skip no-id " + url); return false; }   /* sajo-yt1359: من غير videoId منفتحش التطبيق — الرئيسية فيها إعلانات */'),
    ("home-none",
    '                    if (mi == null) { diag("YT try=app none " + p + " main"); continue; }',
    '                    if (mi == null) { diag("YT try=app home none " + p); continue; }   /* sajo-yt1359 */'),
    ("home-ok",
    '                    diag("YT try=app ok " + p + " main");',
    '                    diag("YT try=app home ok " + p);   /* sajo-yt1359: آخر حل — شاشة التطبيق الرئيسية */'),
    ("home-fail",
    '                } catch (Exception ex) { diag("YT try=app fail " + p + " main " + ex.getClass().getSimpleName()); }',
    '                } catch (Exception ex) { diag("YT try=app home fail " + p + " " + ex.getClass().getSimpleName()); }   /* sajo-yt1359 */'),
]

STEPS['yt1360'] = [
    ("no-app",
    '            h = h.toLowerCase();\n',
    '            h = h.toLowerCase();\n'
    '            if (isYt(h)) { diag("YTWEB app off " + url); return false; }   /* sajo-yt1360: يوتيوب جوه ساجو بس — مفيش intent للتطبيق */\n'),
    ("mode-web",
    '                yp0.edit().putInt("ytmode", 0).putBoolean("ytdef2", true).apply();\n'
    '                diag("YT ytmode=auto (كان " + oldm + ")");',
    '                yp0.edit().putInt("ytmode", 1).putBoolean("ytdef2", true).apply();\n'
    '                diag("YT ytmode=web (كان " + oldm + ")");   /* sajo-yt1360 */'),
    ("player",
    '    private int ytMode() {',
    '    /* sajo-yt1360: يوتيوب جوه الويب — بنشغّل الفيديو بنفسنا لو الصفحة وقفت على البوستر */\n'
    '    private static final String YT_PLAY_JS =\n'
    '        "(function(){try{"\n'
    '        + "function deep(d,dep){try{var v=d.querySelector(\'video\');if(v)return v;if(dep>5)return null;var a=d.querySelectorAll(\'*\');for(var i=0;i<a.length;i++){var sr=a[i].shadowRoot;if(sr){v=deep(sr,dep+1);if(v)return v}}}catch(e){}return null}"\n'
    '        + "var v=deep(document,0);if(!v)return \'novideo\';"\n'
    '        + "if(!v.paused&&v.currentTime>0.2)return \'playing\';"\n'
    '        + "try{var p=v.play();if(p&&p.catch)p.catch(function(){})}catch(e){}"\n'
    '        + "if(v.paused){var b=document.querySelector(\'.ytp-large-play-button,.ytp-play-button\');if(b){try{b.click()}catch(e){}}}"\n'
    '        + "return v.paused?(\'paused:\'+(v.readyState||0)):\'ok\'"\n'
    '        + "}catch(e){return \'err\'}})()";\n'
    '    private int ytPlayTries = 0;\n'
    '    private void ytWebPlayStart() { ytPlayTries = 0; ytWebPlayTick(); }\n'
    '    private void ytWebPlayTick() {\n'
    '        final int n = ytPlayTries;\n'
    '        try {\n'
    '            web.evaluateJavascript(YT_PLAY_JS, r -> {\n'
    '                String v = r == null ? "" : r.replace("\\"", "");\n'
    '                if (v.startsWith("ok") || v.startsWith("playing")) { diag("YTWEB play ok t=" + n); return; }\n'
    '                if (n >= 4) { diag("YTWEB play no " + v); return; }\n'
    '                ytPlayTries = n + 1;\n'
    '                try { web.postDelayed(MainActivity.this::ytWebPlayTick, 2000); } catch (Exception ignored) { }\n'
    '            });\n'
    '        } catch (Exception ignored) { }\n'
    '    }\n'
    '    private int ytMode() {'),
    ("hook",
    '                diag("DONE " + u + " in " + (pageStartAt == 0 ? 0 : (System.currentTimeMillis() - pageStartAt)) + "ms");',
    '                diag("DONE " + u + " in " + (pageStartAt == 0 ? 0 : (System.currentTimeMillis() - pageStartAt)) + "ms");\n'
    '                try { if (pageHost != null && isYt(pageHost)) MainActivity.this.ytWebPlayStart(); } catch (Exception ignored) { }   /* sajo-yt1360 */'),
]

STEPS['yt1362'] = [
    ("getter",
    '        return v < 85 ? 85 : (v > 100 ? 100 : v);',
    '        return v < 70 ? 70 : (v > 140 ? 140 : v);   /* sajo-yt1362 */'),
    ("setter",
    '    void setScreenPct(int v) {\n'
    '        if (v < 85) v = 85;\n'
    '        if (v > 100) v = 100;',
    '    void setScreenPct(int v) {\n'
    '        v = Math.round(v / 5f) * 5;   /* sajo-yt1362: خطوات ٥٪ من ٧٠ لـ١٤٠ */\n'
    '        if (v < 70) v = 70;\n'
    '        if (v > 140) v = 140;'),
]

STEPS['yt1366'] = [
    ("httpget",
    '        public String watchList() { return watchAll().toString(); }',
    '        public String watchList() { return watchAll().toString(); }\n'
    '        /* sajo-yt1366: جلب صفحة من ناحية التطبيق (مفيش CORS) وردها للصفحة عبر window.__sajoFetch */\n'
    '        @JavascriptInterface\n'
    '        public void httpGet(final String id, final String url) {\n'
    '            final String ua = (baseUA != null && !baseUA.isEmpty()) ? baseUA : "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36";\n'
    '            new Thread(new Runnable() { public void run() {\n'
    '                String body = ""; int code = 0;\n'
    '                try {\n'
    '                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();\n'
    '                    c.setConnectTimeout(8000); c.setReadTimeout(12000);\n'
    '                    c.setRequestProperty("User-Agent", ua);\n'
    '                    c.setRequestProperty("Accept-Language", "ar,en;q=0.8");\n'
    '                    code = c.getResponseCode();\n'
    '                    java.io.InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();\n'
    '                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();\n'
    '                    byte[] buf = new byte[8192]; int n;\n'
    '                    while (is != null && (n = is.read(buf)) > 0 && bo.size() < 400000) bo.write(buf, 0, n);\n'
    '                    body = new String(bo.toByteArray(), "UTF-8");\n'
    '                } catch (Exception e) { body = ""; }\n'
    '                final String b2 = body; final int c2 = code;\n'
    '                runOnUiThread(new Runnable() { public void run() {\n'
    '                    try {\n'
    '                        web.evaluateJavascript("window.__sajoFetch&&window.__sajoFetch(" + org.json.JSONObject.quote(id) + "," + c2 + "," + org.json.JSONObject.quote(b2) + ")", null);\n'
    '                    } catch (Exception ignored) { }\n'
    '                } });\n'
    '            } }).start();\n'
    '        }'),
]

STEPS['yt1368'] = [
    ("const",
    '    private static final int SCAN_REQ = 4711;',
    '    private static final int SCAN_REQ = 4711;\n'
    '    private static final int VOICE_REQ = 4712;   /* sajo-yt1368 */'),
    ("methods",
    '        @JavascriptInterface\n        public void newRemotePin() {',
    '        /* sajo-yt1368: كود QR لأي نص (نسخة احتياطية) */\n'
    '        @JavascriptInterface\n'
    '        public String qrPng(final String text) {\n'
    '            try {\n'
    '                java.util.Map<com.google.zxing.EncodeHintType, Object> hints = new java.util.EnumMap<com.google.zxing.EncodeHintType, Object>(com.google.zxing.EncodeHintType.class);\n'
    '                hints.put(com.google.zxing.EncodeHintType.MARGIN, 1);\n'
    '                com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter()\n'
    '                        .encode(text == null ? "" : text, com.google.zxing.BarcodeFormat.QR_CODE, 620, 620, hints);\n'
    '                android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(620, 620, android.graphics.Bitmap.Config.ARGB_8888);\n'
    '                for (int y = 0; y < 620; y++) for (int x = 0; x < 620; x++)\n'
    '                    bmp.setPixel(x, y, m.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);\n'
    '                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();\n'
    '                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bo);\n'
    '                return "data:image/png;base64," + android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);\n'
    '            } catch (Throwable t) { return ""; }\n'
    '        }\n'
    '        /* sajo-yt1368: بحث بالصوت */\n'
    '        @JavascriptInterface\n'
    '        public void voiceSearch() {\n'
    '            runOnUiThread(new Runnable() { public void run() {\n'
    '                try {\n'
    '                    Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);\n'
    '                    i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);\n'
    '                    i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");\n'
    '                    startActivityForResult(i, VOICE_REQ);\n'
    '                } catch (Exception e) { Toast.makeText(MainActivity.this, "مفيش تعرّف صوت على الجهاز ده", Toast.LENGTH_LONG).show(); }\n'
    '            } });\n'
    '        }\n'
    '        @JavascriptInterface\n        public void newRemotePin() {'),
    ("result",
    '        if (req == SCAN_REQ) {',
    '        if (req == VOICE_REQ) {   /* sajo-yt1368 */\n'
    '            String txt = null;\n'
    '            if (res == RESULT_OK && data != null) {\n'
    '                java.util.ArrayList<String> rr = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);\n'
    '                if (rr != null && !rr.isEmpty()) txt = rr.get(0);\n'
    '            }\n'
    '            final String t2 = txt;\n'
    '            runOnUiThread(new Runnable() { public void run() {\n'
    '                try { web.evaluateJavascript("window.__sajoVoice&&window.__sajoVoice(" + org.json.JSONObject.quote(t2 == null ? "" : t2) + ")", null); } catch (Exception ignored) { }\n'
    '            } });\n'
    '            return;\n'
    '        }\n'
    '        if (req == SCAN_REQ) {'),
]

JAVA = "android/app/src/main/java/com/shashti/tv/MainActivity.java"
WEB = "web/index.html"
PLAN = {
    "apk": [("cw1355", WEB), ("cw1356", WEB), ("cw1357", WEB), ("hdr1357", WEB), ("cw1361", WEB), ("cw1362", WEB), ("cw1363", WEB), ("cw1364", WEB), ("cw1365", WEB), ("cw1366", WEB), ("cw1367", WEB), ("cw1368", WEB), ("cw1369", WEB), ("cw1370", WEB), ("cw1372", WEB), ("cw1373", WEB), ("cw1374", WEB), ("cw1375", WEB), ("cw1376", WEB), ("cw1377", WEB), ("cw1378", WEB), ("cw1379", WEB), ("cw1380", WEB), ("cw1381", WEB), ("cw1382", WEB),
            ("yt1355", JAVA), ("yt1356", JAVA), ("yt1357", JAVA), ("yt1359", JAVA), ("yt1360", JAVA), ("yt1362", JAVA), ("yt1366", JAVA), ("yt1368", JAVA), ("cw1375j", JAVA)],
    "pages": [("cw1355", WEB), ("cw1356", WEB), ("cw1357", WEB), ("hdr1357", WEB), ("cw1361", WEB), ("cw1362", WEB), ("cw1363", WEB), ("cw1364", WEB), ("cw1365", WEB), ("cw1366", WEB), ("cw1367", WEB), ("cw1368", WEB), ("cw1369", WEB), ("cw1370", WEB), ("cw1372", WEB), ("cw1373", WEB), ("cw1374", WEB), ("cw1375", WEB), ("cw1376", WEB), ("cw1377", WEB), ("cw1378", WEB), ("cw1379", WEB), ("cw1380", WEB), ("cw1381", WEB), ("cw1382", WEB)],
}

def apply(step, path):
    s = io.open(path, encoding="utf-8").read()
    done = []
    for name, old, new in STEPS[step]:
        if s.count(old) != 1:
            print("SKIP " + step + "/" + name + " (" + str(s.count(old)) + "x)")
            continue
        s = s.replace(old, new, 1)
        done.append(name)
    io.open(path, "w", encoding="utf-8").write(s)
    print(step + ": " + (", ".join(done) if done else "nothing"))

if __name__ == "__main__":
    which = sys.argv[1] if len(sys.argv) > 1 else "apk"
    for step, path in PLAN[which]:
        apply(step, path)
