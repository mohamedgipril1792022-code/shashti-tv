/* مخزن بسيط على القرص: سجل المشاهدة، المحذوف، وحالة المزامنة. */
const fs = require('fs');
const path = require('path');

class Store {
  constructor(dir) {
    this.file = path.join(dir, 'sajo-state.json');
    this.data = { watch: {}, watchGone: {}, sync: {} };
    try {
      const raw = fs.readFileSync(this.file, 'utf8');
      const o = JSON.parse(raw);
      if (o && typeof o === 'object') {
        this.data.watch = o.watch || {};
        this.data.watchGone = o.watchGone || {};
        this.data.sync = o.sync || {};
      }
    } catch (e) { /* أول تشغيل */ }
  }

  save() {
    try {
      fs.mkdirSync(path.dirname(this.file), { recursive: true });
      fs.writeFileSync(this.file, JSON.stringify(this.data), 'utf8');
    } catch (e) { console.error('store save', e); }
  }
}

module.exports = Store;
