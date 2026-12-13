# -*- coding: utf-8 -*-
import io
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
done=[]
old = """      '<div class="sect">صحة المواقع</div>' +
      '<div class="field"><span>افحص المواقع</span><button class="btn foc" id="hchk">افحص تاني</button></div>' +
      '<div id="health"></div>' +"""
new = """      '<div class="sect">صحة المواقع</div>' +
      '<div id="health"></div>' +
      '<div class="field"><span>افحص المواقع</span><button class="btn foc" id="hchk">افحص تاني</button></div>' +"""
if old in t:
    t=t.replace(old,new,1); done.append('swap')
else:
    done.append('swap:MISS')
io.open(p,'w',encoding='utf-8').write(t)
print('|'.join(done))
