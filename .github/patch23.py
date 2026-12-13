# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b,tag):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1; print(tag+' ok')
    else: print(tag+' MISS')

# player fallback: if our player cannot resolve the stream, open the site's watch page inside the app (never outside)
rep("sheet.querySelector('#play').addEventListener('click', function(){ if(!playWatch(watch, t)) say('مش قادر أشغّل دلوقتي، جرّب تاني'); });",
    "sheet.querySelector('#play').addEventListener('click', function(){ if(!playWatch(watch, t)){ log('play fallback page ' + watch); say('بفتح الصفحة…'); location.href = watch; } });",
    'play')
rep("bar.querySelector('#play2').addEventListener('click', function(){ if(!playWatch(watch, t)) say('مش قادر أشغّل دلوقتي، جرّب تاني'); });",
    "bar.querySelector('#play2').addEventListener('click', function(){ if(!playWatch(watch, t)){ log('play fallback page ' + watch); say('بفتح الصفحة…'); location.href = watch; } });",
    'play2')
rep("          if(!playWatch(b.dataset.w, t + (lbl ? ' · ' + lbl : ''))) say('مش قادر أشغّل الحلقة دي دلوقتي');",
    "          if(!playWatch(b.dataset.w, t + (lbl ? ' · ' + lbl : ''))){ log('ep fallback page ' + b.dataset.w); say('بفتح الحلقة…'); location.href = b.dataset.w; }",
    'ep')

# follow button: a clear message when it is toggled
rep("""      sheet.querySelector('#fav').addEventListener('click', function(){
        var on = toggleFollow({ u:it.u, t:t, p:poster });
        this.textContent = on ? '★ بتتابعه' : '☆ متابعة';
        this.classList.toggle('on', on);
      });""",
    """      sheet.querySelector('#fav').addEventListener('click', function(){
        var on = toggleFollow({ u:it.u, t:t, p:poster });
        this.textContent = on ? '★ بتتابعه' : '☆ متابعة';
        this.classList.toggle('on', on);
        say(on ? 'تمت الإضافة لبتتابع' : 'شلناه من بتتابع');
      });""",
    'fav')

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d' % n)
if n != 4: sys.exit(1)
