# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
n=0
def rep(a,b,tag):
    global t,n
    if a in t: t=t.replace(a,b,1); n+=1; print(tag+' ok')
    else: print(tag+' MISS')

# 1) posters: no referer, and a broken poster falls back to a plain card
rep("      var img = document.createElement('img'); img.loading = 'lazy';",
    """      var img = document.createElement('img'); img.loading = 'lazy';
      img.referrerPolicy = 'no-referrer';
      img.addEventListener('error', function(){ c.classList.add('plain'); });""", 'poster')

# 2) focus log so the TV screenshot log shows where the focus is
rep("""  function setFocus(el){
    var prev = document.querySelector('.focus');
    if(prev) prev.classList.remove('focus');
    if(!el) return;
    el.classList.add('focus');""",
    """  function setFocus(el){
    var prev = document.querySelector('.focus');
    if(prev) prev.classList.remove('focus');
    if(!el) return;
    el.classList.add('focus');
    try { log('focus r' + cur.r + ' i' + cur.i + ' ' + (el.textContent || '').replace(/\\s+/g,' ').slice(0, 40)); } catch(e){}""", 'focuslog')

# 3) Down/Up always move: skip empty rows, and when there is nothing below, scroll the next row into view
rep("""  function go(r, i){
    if(mode === 'sheet'){ sheetMove(0, i); return; }
    r = Math.max(0, Math.min(rows.length - 1, r));
    var guard = 0;
    while(rows[r] && rows[r].items.length === 0 && guard++ < rows.length){ r += (r > cur.r ? 1 : -1); }
    if(!rows[r] || rows[r].items.length === 0) return;
    cur.r = r; cur.i = Math.max(0, Math.min(rows[r].items.length - 1, i));
    setFocus(rows[r].items[cur.i].el);
  }""",
    """  function go(r, i){
    if(mode === 'sheet'){ sheetMove(0, i); return; }
    var dir = r > cur.r ? 1 : (r < cur.r ? -1 : 0);
    var start = Math.max(0, Math.min(rows.length - 1, r));
    var found = -1;
    if(rows[start] && rows[start].items.length) found = start;
    if(found < 0 && dir !== 0){
      for(var k = start; k >= 0 && k < rows.length; k += dir){
        if(rows[k] && rows[k].items.length){ found = k; break; }
      }
    }
    if(found < 0){
      // nothing focusable in that direction: at least bring the next row into view so the remote feels alive
      var probe = rows[start];
      if(probe && probe.el){ try { probe.el.scrollIntoView({ block:'nearest' }); } catch(e){} log('go empty r' + start); }
      return;
    }
    var row = rows[found];
    cur.r = found; cur.i = Math.max(0, Math.min(row.items.length - 1, i));
    setFocus(row.items[cur.i].el);
    log('go -> r' + cur.r + ' i' + cur.i);
  }""", 'go')

io.open(p,'w',encoding='utf-8').write(t)
print('patched %d' % n)
if n != 3: sys.exit(1)
