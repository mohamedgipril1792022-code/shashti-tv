p='android/app/src/main/java/com/shashti/tv/MainActivity.java'
s=open(p,encoding='utf-8').read()
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:60]); s=s.replace(a,b)
r("    @Override protected void onResume() {\n        super.onResume();\n",'''    static boolean SRVOFF=false;
    @Override protected void onResume() {
        super.onResume();
        { String tu=getIntent()==null?null:getIntent().getStringExtra("testurl"); if(tu!=null){ getIntent().removeExtra("testurl"); SRVOFF="1".equals(getIntent().getStringExtra("noblock"));
          if("1".equals(getIntent().getStringExtra("own"))) new Thread(()->{ long t=System.currentTimeMillis(); String[] g=SajoPlay.resolve(tu); Log.i("SRV","OWN "+(System.currentTimeMillis()-t)+"ms "+(g==null?"null "+SajoPlay.lastErr:g[0])); }).start();
          else ui.postDelayed(()->web.loadUrl(tu),22000);} }
''')
r('''                String m = adblock.match(r.getUrl().toString(), page, typeOf(r));
                if (m == null) return null;
''','''                String m = adblock.match(r.getUrl().toString(), page, typeOf(r));
                { String q=r.getUrl().toString(); Log.i("SRV",(m==null?"ok   ":"BLOCK ")+q.substring(0,Math.min(150,q.length()))+(m==null?"":"  RULE "+m)); }
                if (SRVOFF) return null;
                if (m == null) return null;
''')
r('''                if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR)
''','''                { String c=String.valueOf(m.message()); if(m.messageLevel()==android.webkit.ConsoleMessage.MessageLevel.ERROR||c.startsWith("VST")) Log.i("SRV","con "+c.substring(0,Math.min(260,c.length()))+" @"+Uri.parse(String.valueOf(m.sourceId())).getHost()); }
                if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR)
''')
r('''        "(function(){if(window.__sajoSk)return;window.__sajoSk=1;" +
''','''        "(function(){if(window.__sajoSk)return;window.__sajoSk=1;" +
        "setInterval(function(){var v=document.querySelector('video');if(v&&v.paused&&!v.__tp&&v.readyState>=1){v.__tp=1;v.play().then(function(){console.log('VST play ok')},function(e){console.log('VST play no '+e)})}if(v)console.log('VST '+location.host+location.pathname.slice(0,30)+' t='+v.currentTime.toFixed(1)+' d='+v.duration+' p='+v.paused+' rs='+v.readyState+' ns='+v.networkState+' err='+(v.error?v.error.code+' '+v.error.message:'-')+' src='+String(v.currentSrc).slice(0,110))},5000);" +
''')
r('''                if (Build.VERSION.SDK_INT >= 23) { logLine("❌ "''','''                Log.i("SRV","ERR "+e.getErrorCode()+" "+e.getDescription()+" "+r.getUrl());
                if (Build.VERSION.SDK_INT >= 23) { logLine("❌ "''')
open(p,'w',encoding='utf-8').write(s)
g='android/app/build.gradle'; t=open(g).read().replace("versionCode 131","versionCode 99999"); open(g,'w').write(t)
