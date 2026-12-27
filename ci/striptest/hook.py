p='android/app/src/main/java/com/shashti/tv/MainActivity.java'; s=open(p,encoding='utf-8').read()
a="    @Override protected void onResume() {\n        super.onResume();\n"; assert s.count(a)==1
s=s.replace(a,a+'        web.getSettings().setMixedContentMode(0); ui.postDelayed(()->web.evaluateJavascript("window.__ytT&&__ytT()",null),9000);\n'); open(p,'w',encoding='utf-8').write(s)
p='web/index.html'; s=open(p,encoding='utf-8').read()
s=s.replace("https://www.youtube-nocookie.com/embed/' + id + '?","http://10.0.2.2:8001/player?"); s=s.replace("  window.__sajoYtClose =","  window.__ytT = function(){ ytWhere = function(){ return 3; }; ytPlay('aaaaaaaaaaa','x'); };\n  window.__sajoYtClose =",1); open(p,'w',encoding='utf-8').write(s)
g='android/app/build.gradle'; t=open(g).read().replace("versionCode 131","versionCode 99999"); open(g,'w').write(t)
