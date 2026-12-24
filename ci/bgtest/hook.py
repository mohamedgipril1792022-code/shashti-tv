# test only (branch bgplay-test, never in main): opens m.youtube.com, puts one real video with sound on it and logs whether it advances
import sys
p=sys.argv[1]+'/android/app/src/main/java/com/shashti/tv/MainActivity.java'
s=open(p,encoding='utf-8').read()
s=s.replace("versionCode","versionCode")
a="    @Override protected void onResume() {\n        super.onResume();\n"
assert s.count(a)==1
s=s.replace(a,'''    private boolean bgt=false;
    private void bgtLog(){ web.evaluateJavascript("(function(){var v=window.__bgt;return v?('t='+v.currentTime.toFixed(1)+' paused='+v.paused+' fs='+!!document.fullscreenElement):('novideo '+location.href)})()", r->Log.i("BGT",""+r)); ui.postDelayed(this::bgtLog,1000); }
    private void bgtStart(){ if(bgt)return; bgt=true;
        ui.postDelayed(()->web.loadUrl("https://m.youtube.com/"),8000);
        ui.postDelayed(()->{ try{ java.io.InputStream in=getAssets().open("bgt.mp4"); java.io.ByteArrayOutputStream o=new java.io.ByteArrayOutputStream(); byte[] b=new byte[65536]; int n; while((n=in.read(b))>0)o.write(b,0,n);
            String d=android.util.Base64.encodeToString(o.toByteArray(),android.util.Base64.NO_WRAP);
            web.evaluateJavascript("(function(){var x=atob('"+d+"'),u=new Uint8Array(x.length);for(var i=0;i<x.length;i++)u[i]=x.charCodeAt(i);var v=document.createElement('video');v.src=URL.createObjectURL(new Blob([u],{type:'video/mp4'}));v.setAttribute('style','position:fixed;left:0;top:0;width:100vw;height:100vh;z-index:2147483647;background:#222');v.onclick=function(){v.requestFullscreen()};document.documentElement.appendChild(v);window.__bgt=v;document.querySelectorAll('video').forEach(function(q){if(q!==v)q.remove()});v.play().catch(function(e){console.error('BGT '+e)});return location.href})()",r->{Log.i("BGT","injected "+r);bgtLog();});
        }catch(Exception e){Log.i("BGT","ERR "+e);} },30000);
    }
'''+a+"        bgtStart();\n")
open(p,'w',encoding='utf-8').write(s)
g=sys.argv[1]+'/android/app/build.gradle'
t=open(g).read().replace("versionCode 131","versionCode 99999"); open(g,'w').write(t)
