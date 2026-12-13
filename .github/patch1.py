# -*- coding: utf-8 -*-
import io,sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0

A1="  function log(m){ try{ if(window.Android && Android.diag) Android.diag('v2 ' + m); }catch(e){} try{ console.log('v2 ' + m); }catch(e){} }"
B1=A1+u"""
  function say(m){
    var d = document.getElementById('toast');
    if(!d){ d = document.createElement('div'); d.id = 'toast'; document.body.appendChild(d); }
    d.textContent = m; d.classList.add('on');
    clearTimeout(d._t); d._t = setTimeout(function(){ d.classList.remove('on'); }, 2600);
    log('toast ' + m);
  }"""
if A1 in t: t=t.replace(A1,B1,1); n+=1

A2="""      [].slice.call(sheet.querySelectorAll('#eps .btn')).forEach(function(b){
        b.addEventListener('click', function(){ location.href = b.dataset.w; });
      });"""
B2=u"""      [].slice.call(sheet.querySelectorAll('#eps .btn')).forEach(function(b){
        b.addEventListener('click', function(){
          var lbl = b.textContent || '';
          if(!playWatch(b.dataset.w, t + (lbl ? u' · ' + lbl : u''))) say(u'مش قادر أشغّل الحلقة دي دلوقتي');
        });
      });"""
if A2 in t: t=t.replace(A2,B2,1); n+=1

A3="sheet.querySelector('#play').addEventListener('click', function(){ if(!playWatch(watch, t)) location.href = watch; });"
B3=u"sheet.querySelector('#play').addEventListener('click', function(){ if(!playWatch(watch, t)) say(u'مش قادر أشغّل دلوقتي، جرّب تاني'); });"
if A3 in t: t=t.replace(A3,B3,1); n+=1

A4="bar.querySelector('#play2').addEventListener('click', function(){ if(!playWatch(watch, t)) location.href = watch; });"
B4=u"bar.querySelector('#play2').addEventListener('click', function(){ if(!playWatch(watch, t)) say(u'مش قادر أشغّل دلوقتي، جرّب تاني'); });"
if A4 in t: t=t.replace(A4,B4,1); n+=1

A5="  .about{color:var(--dim); font-size:14px; margin-top:26px}"
B5=A5+u"""
  #toast{position:fixed; left:50%; bottom:60px; transform:translate(-50%,20px); background:rgba(20,28,40,.95); color:#fff;
    padding:14px 22px; border-radius:14px; font-size:18px; opacity:0; pointer-events:none; transition:.2s; z-index:99}
  #toast.on{opacity:1; transform:translate(-50%,0)}
  body.light #toast{background:rgba(20,28,40,.92)}"""
if A5 in t: t=t.replace(A5,B5,1); n+=1

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d, len %d' % (n, len(t)))
if n != 5:
    sys.exit(1)
