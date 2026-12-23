// sajo-zoom: the picture size he picked in the menu (TV only): 0 as it is, 1 half, 2 fills the screen, 3 forced.
// 1 and 2 touch only a film wider than the screen (black bars above and below); a normal picture is never cut.
// 3 is for a film whose black bars are part of the picture itself: nothing can tell, so he asks for it.
(function () {
  'use strict';
  if (window.__sajoZoomOn) return;
  window.__sajoZoomOn = true;
  var VB = !!(window.CSS && CSS.supports && CSS.supports('object-view-box', 'inset(1% 1% 1% 1%)'));
  var done = [];
  function put(v, k, val) {
    if (!v.__sajoZ) { v.__sajoZ = {}; done.push(v); }
    var s = v.style, now = s.getPropertyValue(k);
    if (!(k in v.__sajoZ)) v.__sajoZ[k] = { was: now, pri: s.getPropertyPriority(k) };
    if (v.__sajoZ[k].set === now && s.getPropertyPriority(k) === 'important') return;
    s.setProperty(k, val, 'important');
    v.__sajoZ[k].set = s.getPropertyValue(k);
    v.__sajoZ[k].val = val;
  }
  function drop(v, k) {
    var z = v.__sajoZ && v.__sajoZ[k];
    if (!z) return;
    if (z.was) v.style.setProperty(k, z.was, z.pri); else v.style.removeProperty(k);
    delete v.__sajoZ[k];
  }
  function clear(v) { ['object-fit', 'object-view-box', 'transform'].forEach(function (k) { drop(v, k); }); }
  function change(v, k, val) { if (v.__sajoZ && v.__sajoZ[k] && v.__sajoZ[k].val !== val) drop(v, k); put(v, k, val); }
  function size(v, mode) {
    window.__sajoTr = 0;
    var w = v.offsetWidth, h = v.offsetHeight;
    // only a video that fills its window: a small one in a page stays as it is
    if (!mode || !v.videoWidth || !v.videoHeight || w < innerWidth * 0.9 || h < innerHeight * 0.85) { window.__sajoOF = ''; clear(v); return; }
    var seen = (w / h) / (v.videoWidth / v.videoHeight);     // how much of the picture's width stays when it fills the height
    var x = 0, y = 0;
    if (mode === 3) x = y = 0.253;
    else if (seen < 0.985) x = mode === 2 ? 1 - seen : (1 - seen) / 2;
    if (!x) { window.__sajoOF = ''; clear(v); return; }
    if (mode === 2) { window.__sajoOF = 'cover'; drop(v, 'object-view-box'); drop(v, 'transform'); change(v, 'object-fit', 'cover'); return; }
    window.__sajoOF = '';
    drop(v, 'object-fit');
    if (VB) {
      var a = (x * 50).toFixed(2) + '%', b = (y * 50).toFixed(2) + '%';
      change(v, 'object-view-box', 'inset(' + b + ' ' + a + ' ' + b + ' ' + a + ')');
    } else { window.__sajoTr = 1; change(v, 'transform', 'scale(' + (1 / (1 - x)).toFixed(4) + ')'); }   // a scaled video makes the page look wider: the fitter must not shrink the page for it
  }
  function tick() {
    try {
      var vs = document.getElementsByTagName('video');
      if (!vs.length && !done.length) return;
      var A = window.Android, mode = A && A.zoomMode ? +A.zoomMode() || 0 : 0;
      window.__sajoZm = mode;
      for (var i = 0; i < vs.length; i++) size(vs[i], mode);
      done = done.filter(function (v) { return v.isConnected; });
    } catch (e) { }
  }
  setInterval(tick, 700);
  ['playing', 'loadedmetadata', 'resize'].forEach(function (k) { document.addEventListener(k, tick, true); });
  window.addEventListener('resize', tick);
})();
