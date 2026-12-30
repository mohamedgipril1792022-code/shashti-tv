// Continue watching uses the media element's duration, not time spent watching.
(function watch(){
  'use strict';
  if(window.__sajoWatch)return;
  if(!(window.Android&&Android.progress)){if((watch.n=(watch.n||0)+1)<200)setTimeout(watch,50);return;}
  window.__sajoWatch=true;
  var A=window.Android,states=new WeakMap(),lastVideo=null;
  function state(v){var src=v.currentSrc||v.src||'',s=states.get(v);if(!s||s.src!==src){s={src:src,last:0,resumed:false};states.set(v,s);}return s;}
  function type(){
    if(!/(^|\.)youtube\.com$/i.test(location.hostname))return '';
    if(location.hostname==='music.youtube.com')return 'music';
    if(/^\/(shorts|clip)\//.test(location.pathname))return 'clip';
    try{
      var p=document.getElementById('movie_player'),r=(p&&p.getPlayerResponse&&p.getPlayerResponse())||window.ytInitialPlayerResponse;
      if(r){var cat=r.microformat&&r.microformat.playerMicroformatRenderer&&r.microformat.playerMicroformatRenderer.category;if(String(cat).toLowerCase()==='music')return 'music';}
    }catch(e){}
    return '';
  }
  // sajo-ytresume: YouTube changes video without loading a page, so its place is kept by the video's own id
  function ytId(){
    if(!/(^|\.)youtube(-nocookie)?\.com$/i.test(location.hostname))return '';
    try{var p=document.getElementById('movie_player'),d=p&&p.getVideoData&&p.getVideoData();if(d&&d.video_id)return d.video_id;}catch(e){}
    var m=location.href.match(/[?&#]v=([A-Za-z0-9_-]{11})/)||location.pathname.match(/\/embed\/([A-Za-z0-9_-]{11})/);return m?m[1]:'';
  }
  function minD(){return /\/selftest/.test(location.pathname)?3:ytId()?120:600;}
  function record(v,force){
    if(/[?&]sajotrl=1/.test(location.search))return;   // a trailer is not something to continue
    if(!v||v.tagName!=='VIDEO'||!Number.isFinite(v.duration)||v.duration<minD()||!Number.isFinite(v.currentTime)||v.currentTime<1)return;
    if(document.querySelector('.ad-showing,.ad-interrupting'))return;
    var s=state(v),now=Date.now(),kind=type(),id=ytId();
    if(!force&&now-s.last<5000&&v.currentTime/v.duration<.97)return;
    s.last=now;lastVideo=v;
    try{
      if(id&&A.progressKey)A.progressKey('https://www.youtube.com/watch?v='+id,v.currentTime,v.duration,kind,String(document.title||'').replace(/\s*-\s*YouTube\s*$/,''),'');
      else if(A.catalogProgress)A.catalogProgress(v.currentTime,v.duration,kind);else if(!kind)A.progress(v.currentTime,v.duration);
    }catch(e){}
  }
  var told=new WeakMap();
  document.addEventListener('playing',function(e){
    var v=e.target;if(!v||v.tagName!=='VIDEO')return;
    // sajo-full: a real video (not a muted preview) started: the app takes it full screen, once per video
    try{if(!v.muted&&(v.duration>=60||v.duration===Infinity||minD()<=3)&&told.get(v)!==(v.currentSrc||v.src)&&A.videoStarted){told.set(v,v.currentSrc||v.src);A.videoStarted();}}catch(x){}
    if(!(v.duration>=minD())||!Number.isFinite(v.duration)||type())return;
    if(document.querySelector('.ad-showing,.ad-interrupting'))return;
    lastVideo=v;var s=state(v);if(s.resumed)return;s.resumed=true;
    try{
      var id=ytId(),t=id&&A.resumeKey?+A.resumeKey('https://www.youtube.com/watch?v='+id):+A.resumeAt();
      // the app only answers a place worth going back to (more than 30 s in, not at the end)
      if(t>0&&v.currentTime<t-Math.min(15,t/2)&&t<v.duration*.97){
        var p=id&&document.getElementById('movie_player');
        if(p&&p.seekTo)p.seekTo(t-3,true);else v.currentTime=t-3;
      }
    }catch(e){}
  },true);
  document.addEventListener('timeupdate',function(e){if(!e.target.paused)record(e.target,false)},true);
  ['pause','ended','seeked'].forEach(function(k){document.addEventListener(k,function(e){record(e.target,true)},true)});
  document.addEventListener('visibilitychange',function(){if(document.hidden)record(lastVideo,true)},true);
  window.addEventListener('pagehide',function(){record(lastVideo,true)},true);
  window.__sajoFlushWatch=function(){record(lastVideo,true)};
  // sajo-maint: a page or a player frame that says it is under maintenance is written in the log with its site
  function maint(){try{var b=document.body;if(!b)return;var t=(b.innerText||'').slice(0,4000);if(/قيد الصيان|تحت الصيان|في صيانة|under maintenance|maintenance mode/i.test(t)&&A.note)A.note('MAINT '+location.hostname+' '+(window.top===window?'page':'frame'));}catch(e){}}
  setTimeout(maint,4000);setTimeout(maint,12000);
})();

// Full screen fills the screen: the app's own fitter insets the video by 1.5% on each side (an overscan guard),
// which shows as a frame around the picture. Every time it places the video we put it back edge to edge.
(function edgeToEdge() {
  'use strict';
  function edge() {
    try {
      var v = document.querySelector('video');
      if (!v || !v.videoWidth) return;
      var s = v.style;
      if (s.position !== 'fixed') return;
      s.setProperty('left', '0px', 'important');
      s.setProperty('top', '0px', 'important');
      s.setProperty('width', '100vw', 'important');
      s.setProperty('height', '100vh', 'important');
      s.setProperty('max-width', 'none', 'important');
      s.setProperty('max-height', 'none', 'important');
      s.setProperty('border', '0', 'important');
      s.setProperty('outline', '0', 'important');
      s.setProperty('margin', '0', 'important');
      s.setProperty('padding', '0', 'important');
      s.setProperty('object-fit', window.__sajoOF || 'contain', 'important');   // sajo-zoom
      s.setProperty('background', '#000', 'important');
    } catch (e) { }
  }
  function wrap() {
    try {
      if (typeof window.__sajoFit !== 'function' || window.__sajoFitWrapped) return;
      var f = window.__sajoFit;
      window.__sajoFitWrapped = 1;
      window.__sajoFit = function () { var r = f.apply(this, arguments); edge(); return r; };
    } catch (e) { }
  }
  wrap();
  setInterval(wrap, 1000);
  setInterval(edge, 1500);
  document.addEventListener('playing', edge, true);
  document.addEventListener('loadedmetadata', edge, true);
})();
