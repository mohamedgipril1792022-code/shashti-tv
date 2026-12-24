p='android/app/src/main/java/com/shashti/tv/MainActivity.java'
s=open(p,encoding='utf-8').read()
a="    @Override protected void onResume() {\n        super.onResume();\n"; assert s.count(a)==1
s=s.replace(a,a+'        { String tu=getIntent()==null?null:getIntent().getStringExtra("testurl"); if(tu!=null){ getIntent().removeExtra("testurl"); ui.postDelayed(()->web.loadUrl(tu),6000);} }\n')
open(p,'w',encoding='utf-8').write(s)
g='android/app/build.gradle'; t=open(g).read().replace("versionCode 131","versionCode 99999"); open(g,'w').write(t)
