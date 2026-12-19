/* المزامنة على الديسكتوب: نفس فكرة الأندرويد — كود جهاز من جوجل،
   وبعدها تبديل الـid_token بـFirebase ID token، وبعدها Firestore REST.
   السر مش في جيت: بيتحط وقت البيلد من أسرار الريبو. */
const { dialog, shell, clipboard, Notification, safeStorage } = require('electron');
const CFG = require('./config');

const SCOPE = 'openid email profile';
const TAG = '[sajo-sync]';

let store = null;
let getWin = () => null;
let polling = false;

function enabled() {
  const ok = (v) => typeof v === 'string' && v.length > 0 && v.indexOf('@') < 0;
  return ok(CFG.CLIENT_ID) && ok(CFG.CLIENT_SECRET) && ok(CFG.PROJECT_ID) && ok(CFG.API_KEY);
}

function st() { return store.data.sync; }
function save() { store.save(); }

function setToken(refresh, email, uid) {
  const s = st();
  s.refresh = refresh || s.refresh || '';
  if (email) s.email = email;
  if (uid) s.uid = uid;
  s.at = Date.now();
  save();
}

function getRefresh() {
  const s = st();
  if (!s.refresh) return '';
  try {
    if (safeStorage.isEncryptionAvailable()) {
      const buf = Buffer.from(s.refresh, 'base64');
      return safeStorage.decryptString(buf);
    }
  } catch (e) { console.warn(TAG, 'decrypt', e.message); }
  return s.refresh;
}

function putRefresh(token) {
  const s = st();
  try {
    if (safeStorage.isEncryptionAvailable()) {
      s.refresh = safeStorage.encryptString(token).toString('base64');
    } else {
      s.refresh = token;
    }
  } catch (e) { s.refresh = token; }
  save();
}

function signedIn() { return !!st().refresh; }

function info() {
  return JSON.stringify({
    enabled: enabled(),
    signed: signedIn(),
    email: st().email || '',
    at: st().at || 0,
    msg: st().msg || '',
    err: st().err || ''
  });
}

async function postForm(url, params) {
  const r = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(params).toString()
  });
  return r.json();
}

async function postJson(url, obj) {
  const r = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(obj)
  });
  return r.json();
}

function errText(o) {
  if (o && o.error) {
    if (typeof o.error === 'string') return o.error;
    return (o.error.code ? o.error.code + ' ' : '') + (o.error.message || '');
  }
  return JSON.stringify(o).slice(0, 160);
}

/* ---------- دخول بكود الجهاز ---------- */

async function start() {
  const win = getWin();
  if (!enabled()) {
    await dialog.showMessageBox(win, {
      type: 'info',
      title: 'مزامنة حساب جوجل',
      message: 'المزامنة مش مظبوطة في النسخة دي',
      detail: 'محتاج CLIENT_ID و CLIENT_SECRET و API_KEY وقت البيلد.'
    });
    return;
  }
  if (signedIn()) {
    const r = await dialog.showMessageBox(win, {
      type: 'question',
      title: 'مزامنة حساب جوجل',
      message: 'مربوط بحساب: ' + (st().email || ''),
      buttons: ['زامن دلوقتي', 'إلغاء'],
      defaultId: 0,
      cancelId: 1
    });
    if (r.response === 0) pull(true);
    return;
  }
  if (polling) return;
  polling = true;
  try {
    const d = await postForm('https://oauth2.googleapis.com/device/code', { client_id: CFG.CLIENT_ID, scope: SCOPE });
    if (!d.device_code) {
      polling = false;
      await dialog.showMessageBox(win, { type: 'error', title: 'مزامنة حساب جوجل', message: 'مش قادر أبدأ الدخول', detail: errText(d) });
      return;
    }
    const code = d.user_code;
    const url = d.verification_url || d.verification_uri || 'https://www.google.com/device';
    try { clipboard.writeText(code); } catch (e) { }
    shell.openExternal(url);
    dialog.showMessageBox(win, {
      type: 'info',
      title: 'مزامنة حساب جوجل',
      message: 'الكود: ' + code,
      detail: 'الكود اتنسخ، والمتصفح هيفتح على صفحة جوجل. الصق الكود وسجّل بحساب جوجل، وبعد كده الشاشة هتتزامن لوحدها.',
      buttons: ['تمام']
    });

    const interval = Math.max(5, d.interval || 5);
    const deadline = Date.now() + Math.max(300, d.expires_in || 1800) * 1000;
    let last = 'authorization_pending';
    let netFails = 0;
    while (Date.now() < deadline) {
      await new Promise((r) => setTimeout(r, interval * 1000));
      let t;
      try {
        t = await postForm('https://oauth2.googleapis.com/token', {
          client_id: CFG.CLIENT_ID,
          client_secret: CFG.CLIENT_SECRET,
          device_code: d.device_code,
          grant_type: 'urn:ietf:params:oauth:grant-type:device_code'
        });
        netFails = 0;
      } catch (e) {
        netFails++;
        st().err = friendly(e);
        save();
        if (netFails >= 12) { last = 'network'; break; }
        continue;
      }
      if (t.access_token) {
        await exchange(t);
        polling = false;
        notify('ساجو TV', signedIn() ? 'تم ربط الحساب: ' + (st().email || '') : 'دخلت جوجل بس Firebase رفض');
        if (signedIn()) pull(true);
        return;
      }
      last = t.error || last;
      if (last !== 'authorization_pending' && last !== 'slow_down') {
        st().err = errText(t);
        save();
        break;
      }
      if (last === 'slow_down') await new Promise((r) => setTimeout(r, 5000));
    }
    polling = false;
    if (!signedIn()) {
      const msg = last === 'expired_token' ? 'الكود انتهت صلاحيته، جرّب تاني'
        : last === 'access_denied' ? 'الدخول اترفض'
          : last === 'network' ? 'الشبكة قطعت — جرّب تاني'
            : 'مقدرتش أدخل: ' + (st().err || last);
      await dialog.showMessageBox(win, { type: 'warning', title: 'مزامنة حساب جوجل', message: msg });
    }
  } catch (e) {
    polling = false;
    st().err = friendly(e);
    save();
    await dialog.showMessageBox(win, { type: 'error', title: 'مزامنة حساب جوجل', message: friendly(e) });
  }
}

async function exchange(t) {
  const idToken = t.id_token;
  const access = t.access_token;
  const field = idToken ? 'id_token' : 'access_token';
  const value = idToken || access;
  if (!value) { st().err = 'NO_TOKENS'; save(); return; }
  const r = await postJson('https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=' + encodeURIComponent(CFG.API_KEY), {
    postBody: field + '=' + encodeURIComponent(value) + '&providerId=google.com',
    requestUri: 'http://localhost',
    returnSecureToken: true
  });
  if (!r.idToken) {
    st().err = 'IDP_ERR ' + errText(r);
    save();
    console.warn(TAG, st().err);
    return;
  }
  putRefresh(r.refreshToken || '');
  st().fb = r.idToken;
  st().fbAt = Date.now();
  st().uid = r.localId || st().uid || '';
  const email = emailFrom(idToken);
  if (email) st().email = email;
  st().err = '';
  save();
}

function emailFrom(jwt) {
  try {
    const p = String(jwt || '').split('.')[1];
    const o = JSON.parse(Buffer.from(p.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('utf8'));
    return o.email || '';
  } catch (e) { return ''; }
}

async function token() {
  const s = st();
  if (s.fb && Date.now() - (s.fbAt || 0) < 50 * 60 * 1000) return s.fb;
  const rt = getRefresh();
  if (!rt) return null;
  const r = await postForm('https://securetoken.googleapis.com/v1/token?key=' + encodeURIComponent(CFG.API_KEY), {
    grant_type: 'refresh_token',
    refresh_token: rt
  });
  if (!r.id_token) { console.warn(TAG, 'refresh', errText(r)); return null; }
  s.fb = r.id_token;
  s.fbAt = Date.now();
  if (r.refresh_token) putRefresh(r.refresh_token);
  save();
  return r.id_token;
}

function docUrl() {
  const uid = st().uid;
  if (!uid) return null;
  return 'https://firestore.googleapis.com/v1/projects/' + CFG.PROJECT_ID +
    '/databases/(default)/documents/users/' + encodeURIComponent(uid);
}

async function pull(apply) {
  if (!signedIn()) return;
  try {
    const tk = await token();
    const url = docUrl();
    if (!tk || !url) return;
    const r = await fetch(url, { headers: { Authorization: 'Bearer ' + tk } });
    if (r.status !== 200) { st().msg = ''; save(); return; }
    const o = await r.json();
    const state = o && o.fields && o.fields.state && o.fields.state.stringValue;
    if (!state) return;
    st().msg = 'متزامن';
    st().at = Date.now();
    save();
    if (apply) applyToPage(state);
  } catch (e) { console.warn(TAG, 'pull', e.message); }
}

async function push(json) {
  if (!signedIn() || !json) return;
  try {
    const tk = await token();
    const url = docUrl();
    if (!tk || !url) return;
    const body = { fields: { state: { stringValue: json }, at: { integerValue: String(Date.now()) } } };
    const r = await fetch(url + '?updateMask.fieldPaths=state&updateMask.fieldPaths=at', {
      method: 'PATCH',
      headers: { Authorization: 'Bearer ' + tk, 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    if (r.status / 100 !== 2) { st().err = 'PUSH ' + r.status; save(); }
    else { st().at = Date.now(); st().err = ''; save(); }
  } catch (e) { console.warn(TAG, 'push', e.message); }
}

function applyToPage(stateJson) {
  const win = getWin();
  if (!win) return;
  try {
    win.webContents.executeJavaScript(
      'window.__sajoSyncApply&&window.__sajoSyncApply(' + JSON.stringify(stateJson) + ')'
    ).catch(() => { });
  } catch (e) { }
}

function signOut() {
  const s = st();
  delete s.refresh; delete s.fb; delete s.uid; delete s.email; delete s.err; delete s.msg; delete s.at; delete s.fbAt;
  save();
}

function notify(title, body) {
  try { new Notification({ title, body }).show(); } catch (e) { }
}

function friendly(e) {
  const m = String((e && e.message) || e);
  if (/ENOTFOUND|EAI_AGAIN|getaddrinfo/i.test(m)) return 'مش قادر أوصل لسيرفر جوجل — اتأكد من النت';
  if (/timeout|ETIMEDOUT/i.test(m)) return 'سيرفر جوجل مش بيرد — جرّب تاني';
  return 'مشكلة نت: ' + m;
}

function init(opts) {
  store = opts.store;
  getWin = opts.getWin || getWin;
  return { info, start, signOut, push, pull };
}

module.exports = { init, enabled };
