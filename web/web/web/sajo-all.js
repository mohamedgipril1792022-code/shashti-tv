/* sajo-all: كل اللي في التبويب يظهر ككروت، ودوس على اسم التبويب يفتحه في شاشة واحدة.
   بيتحمّل بعد سكربت الصفحة، فبيعدّل الدوال العامة اللي هناك بدل ما يغيّر الملف الكبير. */
(function () {
  try {
    if (typeof MORE_WANT !== 'undefined') { MORE_WANT = 400; MORE_MAX = 30; }
  } catch (e) { }

  function attach(row) {
    try {
      if (!row || row.__allClick || !row.el) return;
      var h = row.el.querySelector('h2');
      if (!h) return;
      row.__allClick = 1;
      h.style.cursor = 'pointer';
      h.addEventListener('click', function () {
        try {
          if (!row.items || !row.items.length) { if (typeof say === 'function') say('لسه بيحمّل ' + (h.textContent || '')); return; }
          var list = row.items.map(function (x) { return x.data; });
          resultsSheet(h.textContent || '', list, list.length + ' في التبويب');
        } catch (e) { log('sajo-all click ERR ' + e); }
      });
    } catch (e) { }
  }

  function wrap() {
    try {
      if (typeof addRow === 'function' && !addRow.__allWrapped) {
        var old = addRow;
        addRow = function () {
          var r = old.apply(this, arguments);
          attach(r);
          return r;
        };
        addRow.__allWrapped = 1;
      }
    } catch (e) { }
  }

  function all() {
    wrap();
    try { if (typeof rows !== 'undefined' && rows.length) rows.forEach(attach); } catch (e) { }
  }

  var n = 0;
  var t = setInterval(function () { all(); if (++n > 240) clearInterval(t); }, 500);
  document.addEventListener('DOMContentLoaded', all);
  window.addEventListener('load', all);
  all();
})();
