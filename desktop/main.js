/* ساجو TV على ويندوز: نفس web/index.html جوه Chromium، وجسر بنفس اسم Android
   عشان الصفحة تشتغل من غير أي تعديل. */
const { app, BrowserWindow, ipcMain, shell, session, dialog } = require('electron');
const fs = require('fs');
const path = require('path');
const Store = require('./store');
const Sync = require('./sync');
const CFG = require('./config');

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

let win = null;
let store = null;
let syncApi = null;

function createWindow() {
  win = new BrowserWindow({
    width: 1440,
    height: 900,
    minWidth: 800,
    minHeight: 560,
    backgroundColor: '#0b0f14',
    title: 'Sajo TV',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false,
      spellcheck: false
    }
  });

  win.webContents.setUserAgent(UA);
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:/i.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (e, url) => {
    /* أي تنقل بعيد عن الصفحة الرئيسية يفتح في المتصفح */
    if (!url.startsWith('file://')) { e.preventDefault(); shell.openExternal(url); }
  });

  const indexPath = path.join(__dirname, 'web', 'index.html');
  if (!fs.existsSync(indexPath)) {
    dialog.showErrorBox('Sajo TV', 'ملف الواجهة مش موجود في النسخة دي (web/index.html).');
    app.quit();
    return;
  }
  win.loadFile(indexPath);
  win.on('closed', () => { win = null; });
}

async function adblock() {
  try {
    const { ElectronBlocker } = require('@cliqz/adblocker-electron');
    const fetch = require('cross-fetch');
    const blocker = await ElectronBlocker.fromPrebuiltAdsAndTracking(fetch);
    blocker.enableBlockingInSession(session.defaultSession);
    console.log('[adblock] on');
  } catch (e) {
    console.warn('[adblock] skipped:', e.message);
  }
}

function registerIpc() {
  ipcMain.on('app:version', (e) => { e.returnValue = CFG.VERSION || app.getVersion(); });

  ipcMain.on('watch:list', (e) => { e.returnValue = JSON.stringify(store.data.watch || {}); });
  ipcMain.on('watch:gone', (e) => { e.returnValue = JSON.stringify(store.data.watchGone || {}); });
  ipcMain.on('watch:set', (e, o) => {
    if (!o || !o.k) return;
    const w = store.data.watch;
    const prev = w[o.k] || {};
    w[o.k] = Object.assign({}, prev, {
      t: Number(o.pos) || 0,
      d: Number(o.dur) || 0,
      title: o.title || prev.title || '',
      from: o.from || prev.from || '',
      at: Date.now()
    });
    store.save();
  });
  ipcMain.on('watch:forget', (e, json) => {
    let keys = [];
    try { keys = JSON.parse(json || '[]'); } catch (err) { keys = []; }
    if (!Array.isArray(keys)) keys = [keys];
    let n = 0;
    keys.forEach((k) => { if (store.data.watch[k]) { delete store.data.watch[k]; n++; } });
    store.save();
    e.returnValue = n;
  });
  ipcMain.on('watch:forgetAll', (e) => {
    const n = Object.keys(store.data.watch).length;
    store.data.watch = {};
    store.save();
    e.returnValue = n;
  });

  ipcMain.on('sync:info', (e) => { e.returnValue = syncApi.info(); });
  ipcMain.on('sync:start', () => { syncApi.start(); });
  ipcMain.on('sync:signout', () => { syncApi.signOut(); });
  ipcMain.on('sync:push', (e, json) => { syncApi.push(json); });
  ipcMain.on('sync:pull', () => { syncApi.pull(true); });

  ipcMain.on('open:url', (e, url) => { if (/^https?:/i.test(url)) shell.openExternal(url); });
}

app.whenReady().then(() => {
  store = new Store(app.getPath('userData'));
  syncApi = Sync.init({ store, getWin: () => win });
  registerIpc();
  createWindow();
  adblock();
  app.on('activate', () => { if (!win) createWindow(); });
});

app.on('window-all-closed', () => { app.quit(); });
