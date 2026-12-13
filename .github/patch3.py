# -*- coding: utf-8 -*-
import io,re,sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=t.count("u'")
t=t.replace("u'", "'")
io.open(p,'w',encoding='utf-8').write(t)
print('fixed %d, len %d' % (n, len(t)))
if n == 0: sys.exit(1)
