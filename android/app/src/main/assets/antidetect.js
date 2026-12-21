// Sajo TV — سكريبت صغير زي اللي uBlock بيستخدمه: أي حاجة في الصفحة بتسأل «فيه مانع إعلانات؟»
// تسمع «لأ»، على التلفزيون والموبايل. مستقل عن stealth.js (ده لسه بيتشغّل على البوكس لما المستخدم يطلبه).
(function () {
  'use strict';
  if (window.__sajoAD) return;
  window.__sajoAD = true;
  var D = Object.defineProperty;
  function put(name, val) {
    try { D(window, name, { configurable: true, get: function () { return val; }, set: function () { } }); }
    catch (e) { try { window[name] = val; } catch (x) { } }
  }

  // ١) الأعلام اللي أدوات الكشف الكلاسيكية بتقراها
  put('canRunAds', true);
  put('canRunAdsAdv', true);
  put('canRunAdsAdvBanner', true);
  put('isAdBlockActive', false);
  put('adBlockDetected', false);

  // ٢) adsbygoogle: موجود، والـ push مبيروحش لحاجة
  var ag = { push: function () { return 0; }, loaded: true };
  try {
    D(window, 'adsbygoogle', {
      configurable: true,
      get: function () { return ag; },
      set: function (v) { try { if (v && typeof v.push === 'function') v.push = function () { return 0; }; } catch (e) { } }
    });
  } catch (e) { try { window.adsbygoogle = ag; } catch (x) { } }

  // ٣) blockAdBlock / fuckAdBlock: نتيجة الفحص دايمًا «مفيش مانع»
  ['blockAdBlock', 'fuckAdBlock', 'sniffAdBlock', 'BlockAdBlock', 'FuckAdBlock'].forEach(function (n) {
    var cur = null;
    try {
      D(window, n, {
        configurable: true,
        get: function () { return cur; },
        set: function (v) {
          cur = v;
          try {
            if (!v || typeof v !== 'object') return;
            v.onDetected = function () { return v; };
            if (typeof v.onNotDetected === 'function') {
              v.onNotDetected = function (fn) { if (typeof fn === 'function') setTimeout(fn, 1); return v; };
            }
            if (typeof v.check === 'function') v.check = function () { return false; };
          } catch (e) { }
        }
      });
    } catch (e) { }
  });

  // ٤) صناديق الطُعم: الصفحة بتحط عنصر اسمه «إعلان» وتقيس مقاسه. القوايم بتخفيها،
  // فالمقاس هيبقى صفر = «فيه مانع». بنخليها ترد بمقاس عادي بدل ما تتشال.
  var RE = /(^|[\s_-])(ad|ads|adbox|adsbox|ad-box|ad_banner|ad-banner|banner_ad|banner-ads?|ad-placement|ad_placement|ad-unit|ad_unit|ad-slot|ad_slot|advert|advertisement|sponsor|sponsored|promo|pub_300x250|ad_300x250|banner)([\s_-]|$)/i;
  function bait(el) {
    try {
      if (!el || el.nodeType !== 1) return false;
      var s = (el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : '');
      return RE.test(s);
    } catch (e) { return false; }
  }
  function fake(proto, name, val) {
    try {
      var d = Object.getOwnPropertyDescriptor(proto, name);
      if (!d || !d.get) return;
      D(proto, name, {
        configurable: true, enumerable: d.enumerable,
        get: function () { var v = d.get.call(this); return (v || !bait(this)) ? v : val; }
      });
    } catch (e) { }
  }
  fake(HTMLElement.prototype, 'offsetHeight', 250);
  fake(HTMLElement.prototype, 'offsetWidth', 300);
  fake(HTMLElement.prototype, 'clientHeight', 250);
  fake(HTMLElement.prototype, 'clientWidth', 300);
  try {
    var op = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'offsetParent');
    if (op && op.get) D(HTMLElement.prototype, 'offsetParent', {
      configurable: true, enumerable: op.enumerable,
      get: function () { var v = op.get.call(this); return (v || !bait(this)) ? v : (document.body || document.documentElement); }
    });
  } catch (e) { }
  try {
    var gb = Element.prototype.getBoundingClientRect;
    Element.prototype.getBoundingClientRect = function () {
      var r = gb.call(this);
      if (bait(this) && (!r.width || !r.height))
        return { x: 0, y: 0, top: 0, left: 0, right: 300, bottom: 250, width: 300, height: 250 };
      return r;
    };
  } catch (e) { }
  try {
    var gc = Element.prototype.getClientRects;
    Element.prototype.getClientRects = function () {
      var r = gc.call(this);
      if ((!r || !r.length) && bait(this)) { var b = this.getBoundingClientRect(); return [b]; }
      return r;
    };
  } catch (e) { }
  try {
    var gcs = window.getComputedStyle;
    window.getComputedStyle = function (el, ps) {
      var st = gcs.call(window, el, ps);
      try {
        if (bait(el)) return new Proxy(st, {
          get: function (t, k) {
            if (k === 'display') return 'block';
            if (k === 'visibility') return 'visible';
            if (k === 'opacity') return '1';
            var v = t[k];
            return typeof v === 'function' ? v.bind(t) : v;
          }
        });
      } catch (e) { }
      return st;
    };
  } catch (e) { }
})();
