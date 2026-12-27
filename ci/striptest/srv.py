import http.server,sys,threading,time,os,re
PL='''<body style="margin:0;background:#046"><video id=v src="/f.mp4" autoplay loop style="width:100vw;height:100vh;object-fit:contain"></video><script>
var v=document.getElementById('v');v.play().catch(function(){});v.addEventListener('click',function(){v.paused?v.play():v.pause()});v.addEventListener('dblclick',function(){v.requestFullscreen()});setInterval(function(){new Image().src='/log?t='+v.currentTime.toFixed(1)+'&rate='+v.playbackRate+'&paused='+v.paused+'&x='+Math.random()},500)</script>'''
class H(http.server.BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def do_GET(s):
        u=s.path
        if u.startswith('/log'): open('film.log','a').write('%.1f %s\n'%(time.time(),re.sub('&x=.*','',u[5:]))); s.send_response(204); s.end_headers(); return
        if u.startswith('/f.mp4'):
            d=open('f.mp4','rb').read(); r=re.match(r'bytes=(\d+)-(\d*)',s.headers.get('Range','')); a=0; b=len(d)-1
            if r: a=int(r[1]); b=int(r[2] or b)
            s.send_response(206 if r else 200); s.send_header('Content-Type','video/mp4'); s.send_header('Accept-Ranges','bytes')
            if r: s.send_header('Content-Range','bytes %d-%d/%d'%(a,b,len(d)))
            s.send_header('Content-Length',str(b-a+1)); s.end_headers()
            try: s.wfile.write(d[a:b+1])
            except Exception: pass
            return
        h=PL if u.startswith('/player') else '<body style="margin:0"><iframe allowfullscreen allow="autoplay;fullscreen" src="http://10.0.2.2:8001/player" style="border:0;width:100vw;height:90vh"></iframe>' 
        h='<!doctype html><meta name=viewport content="width=device-width">'+h
        s.send_response(200); s.send_header('Content-Type','text/html'); s.end_headers(); s.wfile.write(h.encode())
for p in (8000,8001): threading.Thread(target=http.server.ThreadingHTTPServer(('0.0.0.0',p),H).serve_forever).start()
