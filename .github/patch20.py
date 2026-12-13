# -*- coding: utf-8 -*-
import io, re, sys
q='android/app/src/main/java/com/shashti/tv/MainActivity.java'
m=io.open(q,encoding='utf-8').read()
n=0
NEW = ('    private volatile boolean ytEmbed = false;\n'
       '    private boolean ytBackground() {\n'
       '        if (isTv) return false;\n'
       '        if (ytEmbed) return true;\n'
       '        return pageHost != null && (pageHost.endsWith("youtube.com") || pageHost.equals("youtu.be"));\n'
       '    }')
m2, c = re.subn(r'    private boolean ytBackground\(\) \{[^\n]*\}', NEW, m, count=1)
if c:
    m = m2; n += 1
    print('gate ok')
else:
    print('gate MISS')

BRIDGE = ('        @JavascriptInterface public boolean isTv() { return isTv; }\n'
          '        @JavascriptInterface public void ytKeep(int on) {\n'
          '            ytEmbed = (on == 1);\n'
          '            diag("ytKeep " + on + " paused=" + activityPaused);\n'
          '            if (on != 1 && activityPaused) ui.post(() -> stopKeeping());\n'
          '        }')
anchor = '        @JavascriptInterface public boolean isTv() { return isTv; }'
if anchor in m:
    m = m.replace(anchor, BRIDGE, 1); n += 1
    print('bridge ok')
else:
    print('bridge MISS')
io.open(q,'w',encoding='utf-8').write(m)
print('patched %d' % n)
if n != 2: sys.exit(1)
