# -*- coding: utf-8 -*-
import io
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
done=[]
def rep(a,b,tag):
    global t
    if a in t: t=t.replace(a,b,1); done.append(tag)
    else: done.append(tag+':MISS')
rep("['عرب سيد', 'https://m.myseed.tv/']", "['عرب سيد', 'https://myseed.tv/']", 'myseed')
rep("['توب سينما', 'https://topcinemaa.tv/']", "['توب سينما', 'https://topcineema.com/']", 'topcinema')
rep("['تكتك سينما', 'https://tuktukcinemas.com/']", "['تكتك سينما', 'https://www.tuktukcinemas.com/']", 'tuktuk')
rep("['برستيج', 'https://brsteej.cfd/home03']", "['برستيج', 'https://prstej.hair/home03']", 'brstej')
io.open(p,'w',encoding='utf-8').write(t)
print('|'.join(done))
