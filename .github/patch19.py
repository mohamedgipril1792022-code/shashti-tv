# -*- coding: utf-8 -*-
import io
done=[]

# --- page: tell the app when our embedded YouTube player is open
p='web/index.html'
t=io.open(p,encoding='utf-8').read()
a1="    log('yt play ' + id + ' ' + t);"
b1="""    try { if(window.Android && Android.ytKeep) Android.ytKeep(1); } catch(e){}
    log('yt play ' + id + ' ' + t);"""
if a1 in t: t=t.replace(a1,b1,1); done.append('js-on')
else: done.append('js-on:MISS')

a2="  function closePlayer(){\n    if(!PL) return;"
b2="""  function closePlayer(){
    try { if(window.Android && Android.ytKeep) Android.ytKeep(0); } catch(e){}
    if(!PL) return;"""
if a2 in t: t=t.replace(a2,b2,1); done.append('js-off')
else: done.append('js-off:MISS')
io.open(p,'w',encoding='utf-8').write(t)

# --- app: background playback also for our own embedded YouTube screen
q='android/app/src/main/java/com/shashti/tv/MainActivity.java'
m=io.open(q,encoding='utf-8').read()
a3="    private boolean ytBackground() { return !isTv && pageHost != null && (pageHost.endsWith(\"youtube.com\") || pageHost.equals(\"youtu.be\")); }"
b3="""    /** the page tells us its own YouTube screen is playing (an iframe on our page, so pageHost is not youtube.com) */
    private volatile boolean ytEmbed = false;
    private boolean ytBackground() {
        if (isTv) return false;
        if (ytEmbed) return true;
        return pageHost != null && (pageHost.endsWith("youtube.com") || pageHost.equals("youtu.be"));
    }"""
if a3 in m: m=m.replace(a3,b3,1); done.append('java-gate')
else: done.append('java-gate:MISS')

a4="        @JavascriptInterface public boolean isTv() { return isTv; }"
b4="""        @JavascriptInterface public boolean isTv() { return isTv; }
        @JavascriptInterface public void ytKeep(int on) {
            ytEmbed = (on == 1);
            diag("ytKeep " + on + " paused=" + activityPaused);
            if (on != 1 && activityPaused) ui.post(() -> stopKeeping());
        }"""
if a4 in m: m=m.replace(a4,b4,1); done.append('java-bridge')
else: done.append('java-bridge:MISS')
io.open(q,'w',encoding='utf-8').write(m)
print('|'.join(done))
