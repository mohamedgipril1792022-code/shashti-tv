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
  function record(v,force){
    if(!v||v.tagName!=='VIDEO'||!Number.isFinite(v.duration)||v.duration<600||!Number.isFinite(v.currentTime)||v.currentTime<1)return;
    var s=state(v),now=Date.now(),kind=type();
    if(!force&&now-s.last<5000&&v.currentTime/v.duration<.97)return;
    s.last=now;lastVideo=v;
    try{if(A.catalogProgress)A.catalogProgress(v.currentTime,v.duration,kind);else if(!kind)A.progress(v.currentTime,v.duration);}catch(e){}
  }
  document.addEventListener('playing',function(e){
    var v=e.target;if(!v||v.tagName!=='VIDEO'||!(v.duration>=600)||!Number.isFinite(v.duration)||type())return;
    lastVideo=v;var s=state(v);if(s.resumed)return;s.resumed=true;
    try{var t=+A.resumeAt();if(t>30&&v.currentTime<5&&t<v.duration*.97)v.currentTime=t-3;}catch(e){}
  },true);
  document.addEventListener('timeupdate',function(e){if(!e.target.paused)record(e.target,false)},true);
  ['pause','ended','seeked'].forEach(function(k){document.addEventListener(k,function(e){record(e.target,true)},true)});
  document.addEventListener('visibilitychange',function(){if(document.hidden)record(lastVideo,true)},true);
  window.addEventListener('pagehide',function(){record(lastVideo,true)},true);
  window.__sajoFlushWatch=function(){record(lastVideo,true)};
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
      s.setProperty('object-fit', 'contain', 'important');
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
