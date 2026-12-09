// Sajo TV — «كمّل من مكانك»: مكان السكرول بيتسجّل لكل صفحة، ويرجع لوحده لما تفتحها تاني.
// Runs on every page, box and phone; it only reads the scroll position and restores it, it changes nothing on the page.
(function scroll() {
  'use strict';
  if (window.__sajoScroll) return;
  if (!(window.Android && window.Android.scrollSave)) {
    scroll.n = (scroll.n || 0) + 1;
    if (scroll.n < 200) setTimeout(scroll, 50);
    return;
  }
  window.__sajoScroll = true;
  var A = window.Android, last = 0, restored = false;

  function y() { return Math.round(window.pageYOffset || document.documentElement.scrollTop || 0); }

  function tryRestore(n) {
    var want = 0;
    try { want = +A.scrollAt() || 0; } catch (e) { return; }
    if (want < 120) { restored = true; return; }
    window.scrollTo(0, want);
    if (Math.abs(y() - want) < 80) {
      restored = true;
      try { A.scrollDone(Math.round(want)); } catch (e) { }
      return;
    }
    if (n < 25) setTimeout(function () { tryRestore(n + 1); }, 400);
  }

  if (document.readyState === 'complete') tryRestore(0);
  else window.addEventListener('load', function () { tryRestore(0); });

  function save() {
    var now = Date.now();
    if (now - last < 1200) return;
    last = now;
    var v = y();
    if (v < 100) return;
    try { A.scrollSave(v); } catch (e) { }
  }
  function saveNow() { try { A.scrollSave(y()); } catch (e) { } }

  window.addEventListener('scroll', save, { passive: true });
  window.addEventListener('pagehide', saveNow);
  document.addEventListener('visibilitychange', function () {
    if (document.visibilityState === 'hidden') saveNow();
  });
})();
