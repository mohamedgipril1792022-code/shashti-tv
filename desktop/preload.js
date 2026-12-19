/* الجسر اللي الصفحة بتكلمه — نفس اسم الدوال اللي في تطبيق الأندرويد.
   اللي مش موجود هنا الصفحة بتتجاهله لوحدها (كل النداءات متغطية بـ window.Android &&). */
const { contextBridge, ipcRenderer } = require('electron');

const sync = (ch, arg) => ipcRenderer.sendSync(ch, arg);
const send = (ch, arg) => ipcRenderer.send(ch, arg);

contextBridge.exposeInMainWorld('Android', {
  /* معلومات النسخة */
  versionName: () => sync('app:version'),
  v: () => 1,
  isTv: () => (window.innerWidth || 1280) >= 820,
  selftest: () => '',

  /* سجل المشاهدة (نفس الشكل اللي الصفحة بتقراه) */
  watchList: () => sync('watch:list'),
  watchGoneList: () => sync('watch:gone'),
  progressKey: (k, pos, dur, extra, title, from) => send('watch:set', { k, pos, dur, title, from }),
  forgetWatch: (json) => sync('watch:forget', json),
  forgetAll: () => sync('watch:forgetAll'),
  fromFor: () => '',

  /* المزامنة */
  syncInfo: () => sync('sync:info'),
  syncStart: () => send('sync:start'),
  syncSignOut: () => send('sync:signout'),
  syncPush: (json) => send('sync:push', json),
  syncPull: () => send('sync:pull'),

  /* روابط خارجية */
  openUrl: (u) => send('open:url', u)
});
