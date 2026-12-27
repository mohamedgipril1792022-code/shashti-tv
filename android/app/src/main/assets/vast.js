/* sajo-vast: ads that play inside a film's own player, before it or in the middle.
   Players ask for them as a VAST/VMAP list, from servers that change every week, so the list itself is what is stopped:
   whatever server it comes from, the player reads "no ads" and starts the film. If one still plays in JW Player, it is ended. */
(function(){
  if(window.__sajoVast || /(^|\.)(youtube(-nocookie)?\.com|google\.com)$/.test(location.hostname)) return;
  window.__sajoVast = 1;
  var EMPTY = '<?xml version="1.0" encoding="UTF-8"?><VAST version="3.0"></VAST>', n = 0;
  function isAds(s){
    return typeof s === 'string' && s.length > 20 && /^\s*(?:<\?xml[^>]*>\s*)?(?:<!--[\s\S]*?-->\s*)*<(?:VAST|vmap:VMAP|VideoAdServingTemplate)[\s>]/i.test(s.slice(0, 1500)) &&
           /<(?:Ad|vmap:AdBreak)[\s>]/i.test(s);
  }
  function hit(){ if(n++ < 3) try { console.log('sajo-vast stopped ' + location.hostname); } catch(e){} }
  function getter(proto, name, fix){
    var d = Object.getOwnPropertyDescriptor(proto, name); if(!d || !d.get || !d.configurable) return;
    var g = d.get;
    d.get = { get(){ return fix(g.call(this)); } }.get;
    try { Object.defineProperty(proto, name, d); } catch(e){}
  }
  var P0 = window.DOMParser && DOMParser.prototype.parseFromString;
  function str(v){ if(isAds(v)){ hit(); return EMPTY; } return v; }
  function doc(v){
    try {
      var r = v && v.nodeType === 9 && v.documentElement;
      if(r && /^(VAST|vmap:VMAP|VideoAdServingTemplate)$/i.test(r.nodeName) && r.firstElementChild){ hit(); return P0.call(new DOMParser(), EMPTY, 'text/xml'); }
    } catch(e){}
    return v;
  }
  try {
    var X = XMLHttpRequest.prototype;
    getter(X, 'responseText', str);
    getter(X, 'responseXML', doc);
    getter(X, 'response', function(v){ return typeof v === 'string' ? str(v) : doc(v); });
  } catch(e){}
  try { var T0 = Response.prototype.text; Response.prototype.text = { text(){ return T0.call(this).then(str); } }.text; } catch(e){}
  try { DOMParser.prototype.parseFromString = { parseFromString(s, t){ return P0.call(this, str(s), t); } }.parseFromString; } catch(e){}

  /* the net under it: JW Player says itself when it is playing an ad */
  setInterval(function(){
    var box = document.querySelector('.jwplayer.jw-flag-ads'); if(!box) return;
    try { var j = window.jwplayer && jwplayer(box.id || undefined); if(j && j.skipAd) j.skipAd(); } catch(e){}
    var s = box.querySelector('.jw-skip.jw-skippable, .jw-skippable'); if(s) try { s.click(); } catch(e){}
    [].forEach.call(box.querySelectorAll('video'), function(v){
      if(v.paused || !(v.duration > 0 && v.duration < 180)) return;   /* never the film itself */
      try { v.muted || (v.muted = true, v.__sajoMute = 1); v.currentTime = Math.max(v.currentTime, v.duration - 0.2); } catch(e){}
    });
    hit();
  }, 500);
  setInterval(function(){   /* the sound comes back with the film */
    if(document.querySelector('.jwplayer.jw-flag-ads')) return;
    [].forEach.call(document.querySelectorAll('video'), function(v){ if(v.__sajoMute){ v.__sajoMute = 0; v.muted = false; } });
  }, 500);
})();
