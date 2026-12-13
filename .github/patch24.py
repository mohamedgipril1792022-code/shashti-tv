# -*- coding: utf-8 -*-
import io, sys
p='web/index.html'
t=io.open(p,encoding='utf-8').read()

KORA = r"""  /* ---------- كول كورة: مصدر الماتشات ---------- */
  function koraParse(html){
    var out = [], re = /<div class="AY_Match([^"]*)">([\s\S]*?)(?=<div class="AY_Match|$)/g, m;
    while((m = re.exec(html))){
      var st = (m[1] || '').trim(), blk = m[2] || '';
      var names = [], nm, nre = /<div class="TM_Name">([^<]*)<\/div>/g;
      while((nm = nre.exec(blk))) names.push(nm[1].trim());
      if(names.length < 2) continue;
      var logos = [], lm, lre = /data-src='([^']+)'/g;
      while((lm = lre.exec(blk))) logos.push(lm[1]);
      var tm = (blk.match(/class='MT_Time'[^>]*>([^<]*)</) || [])[1] || '';
      var ts = +((blk.match(/data-ts='(\d+)'/) || [])[1] || 0);
      var goals = [], gm, gre = /class="RS-goals">([^<]*)</g;
      while((gm = gre.exec(blk))) goals.push(gm[1]);
      var stat = (blk.match(/class='MT_Stat'>([^<]*)</) || [])[1] || '';
      var link = (blk.match(/<a href="(https:\/\/coolkora\.quest\/match\/[^"]+)"/) || [])[1] || '';
      var lis = [], li, lire = /<li><span>([^<]*)<\/span><\/li>/g;
      while((li = lire.exec(blk))) lis.push(li[1].trim());
      var live = /(^|\s)live(\s|$)/.test(st), done = /(^|\s)finished(\s|$)/.test(st);
      out.push({ id:link, lg:(lis[2] || lis[lis.length-1] || ''), hn:names[0], an:names[1],
        hi:logos[0] || '', ai:logos[1] || '',
        hs:(goals[0] || ''), as:(goals[1] || ''),
        state:(done ? 'post' : (live ? 'in' : 'pre')),
        clock:(live ? stat : ''), when:ts || Date.now(),
        eg:0, link:link, tm:tm });
    }
    return out;
  }

  async function matchRefresh(force){
    if(!force&&Date.now()-MATCH.at<20*60e3&&MATCH.list.length){renderMatches();return}
    var html = '';
    try { html = await get('https://coolkora.quest/home.php'); } catch(e){ log('kora ERR ' + e); }
    var out = html ? koraParse(html) : [];
    log('kora cards=' + out.length);
    if(!out.length){ renderMatches(); return; }
    var now = Date.now();
    var rank = function(m){ return m.state === 'in' ? 0 : (m.state === 'pre' ? 1 : 2); };
    out.sort(function(a,b){ return rank(a) - rank(b) || (a.state === 'post' ? b.when - a.when : a.when - b.when); });
    MATCH = { at:now, list:out.slice(0, 16) };
    try { pushMatchAlerts(out); } catch(e){}
    try { localStorage.setItem(MATCH_K, JSON.stringify(MATCH)); } catch(e){}
    renderMatches();
  }"""

i = t.find('  async function matchRefresh(force){')
if i < 0:
    print('matchRefresh MISS'); sys.exit(1)
j = t.find('\n  }\n', i)
if j < 0:
    print('end MISS'); sys.exit(1)
t = t[:i] + KORA + t[j+4:]
io.open(p,'w',encoding='utf-8').write(t)
print('ok len %d' % len(t))
