package com.shashti.tv;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * التزامن مع حساب جوجل: دخول بكود جهاز (زي يوتيوب على التلفزيون) + Firestore عبر REST.
 *
 * مفيش أي SDK هنا: OAuth 2.0 device flow + Firestore REST، عشان تشتغل على بوكس تلفزيون
 * من غير خدمات جوجل بلاي.
 *
 * الإعداد (بيتحدد من صاحب الحساب):
 *   1) مشروع في Google Cloud + Firestore (قاعدة (default)).
 *   2) OAuth client من نوع "TVs and Limited Input devices" -> CLIENT_ID و CLIENT_SECRET.
 *   3) PROJECT_ID = معرّف المشروع.
 * لو الثلاثة فاضيين، التزامن مقفول والتطبيق شغال عادي.
 *
 * شكل البيانات في Firestore: users/{uid} = { state: "<json>", at: <ms> }
 */
public class Sync {
    public static final String CLIENT_ID = "@SAJO_CLIENT_ID@";
    public static final String CLIENT_SECRET = "@SAJO_CLIENT_SECRET@";
    public static final String PROJECT_ID = "sajo-tv";
    public static final String API_KEY = "@SAJO_API_KEY@";

    private static final String PREFS = "sync";
    /* كود الجهاز عند جوجل بيقبل نطاقات الهوية بس؛ datastore مرفوض هناك.
       فبندخل بـ openid/email/profile، وبعدها بنبدّل الـid_token بـFirebase ID token
       وده اللي بيقرا ويكتب في Firestore. */
    private static final String SCOPE = "openid email profile";
    private static final String TAG = "sajo-sync";

    public static boolean enabled() {
        // القيم بتتحط وقت البيلد من أسرار الريبو؛ لو لسه placeholders يبقى التزامن مقفول
        return ok(CLIENT_ID) && ok(CLIENT_SECRET) && ok(PROJECT_ID) && ok(API_KEY);
    }

    private static boolean ok(String v) { return v != null && v.length() > 0 && v.indexOf('@') < 0; }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** فيه حساب محفوظ على الجهاز (حتى لو المزامنة موقوفة مؤقتًا). */
    public static boolean hasAccount(Context c) { return prefs(c).getString("fbrt", "").length() > 0; }

    public static boolean paused(Context c) { return prefs(c).getBoolean("paused", false); }

    /** إيقاف المزامنة مؤقتًا مع الاحتفاظ بالحساب — الرجوع بضغطة واحدة بدون كود جديد. */
    public static void pause(Context c) { prefs(c).edit().putBoolean("paused", true).apply(); }

    public static void resume(Context c) { prefs(c).edit().remove("paused").apply(); }

    public static boolean signedIn(Context c) { return !paused(c) && hasAccount(c); }

    public static String email(Context c) { return prefs(c).getString("email", ""); }

    public static void signOut(Context c) {
        prefs(c).edit().remove("paused").apply();
        prefs(c).edit().remove("refresh").remove("access").remove("exp").remove("uid").remove("email")
                .remove("fb").remove("fbrt").remove("fbexp").remove("gid").remove("fberr").apply();
    }

    public interface Cb {
        /** code != null يعني اعرض للمستخدم الكود والرابط؛ ok=true بعد نجاح الدخول أو فشله. */
        void progress(String code, String url, String message);
        void done(boolean ok, String message);
    }

    // ---------------------------------------------------------------- device flow

    /** يبدأ تسجيل الدخول بكود جهاز. البلوكينج كله في ثريد، والكول باك بيوصل على الـUI. */
    public static void startDevice(final Activity a, final Cb cb) {
        if (!enabled()) { cb.done(false, "التزامن مش مظبوط: محتاج CLIENT_ID و CLIENT_SECRET و PROJECT_ID"); return; }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject r = postForm("https://oauth2.googleapis.com/device/code",
                            "client_id=" + enc(CLIENT_ID) + "&scope=" + enc(SCOPE));
                    final String dev = r.optString("device_code");
                    final String code = r.optString("user_code");
                    final String url = r.optString("verification_url", r.optString("verification_uri", "https://www.google.com/device"));
                    int interval = r.optInt("interval", 5);
                    if (interval < 5) interval = 5;
                    final int wait = interval;
                    ui(a, new Runnable() { @Override public void run() { cb.progress(code, url, null); } });

                    long deadline = System.currentTimeMillis() + Math.max(300L, r.optLong("expires_in", 1800)) * 1000L;
                    String last = "authorization_pending";
                    int netFails = 0;
                    while (System.currentTimeMillis() < deadline) {
                        Thread.sleep(wait * 1000L);
                        JSONObject t;
                        try {
                            t = postFormRaw("https://oauth2.googleapis.com/token",
                                    "client_id=" + enc(CLIENT_ID) + "&client_secret=" + enc(CLIENT_SECRET)
                                            + "&device_code=" + enc(dev) + "&grant_type=" + enc("urn:ietf:params:oauth:grant-type:device_code"));
                            netFails = 0;
                        } catch (Exception ne) {
                            /* النت قطع لحظة؟ نكمل نستنى بدل ما نسيب الشاشة تفشل */
                            netFails++;
                            prefs(a).edit().putString("fberr", friendly(ne)).apply();
                            if (netFails >= 12) throw ne;
                            continue;
                        }
                        if (t.has("access_token")) {
                            store(a, t);
                            final String em = email(a);
                            if (!signedIn(a)) {
                                final String fe = prefs(a).getString("fberr", "Firebase رفض الدخول");
                                ui(a, new Runnable() { @Override public void run() { cb.done(false, "دخلت جوجل بس Firebase رفض: " + fe); } });
                                return;
                            }
                            ui(a, new Runnable() { @Override public void run() { cb.done(true, em.length() > 0 ? em : "اتسجل الدخول"); } });
                            return;
                        }
                        last = t.optString("error", last);
                        if (last.length() > 0 && !"authorization_pending".equals(last) && !"slow_down".equals(last))
                            prefs(a).edit().putString("fberr", "TOKEN_ERR " + errText(t)).apply();
                        if (!"authorization_pending".equals(last) && !"slow_down".equals(last)) break;
                        if ("slow_down".equals(last)) Thread.sleep(5000);
                    }
                    final String msg = "slow_down".equals(last) ? "جرب تاني بعد شوية"
                            : "expired_token".equals(last) ? "الكود انتهت صلاحيته، جرّب تاني"
                            : "access_denied".equals(last) ? "الدخول اترفض"
                            : "مقدرتش أدخل: " + last;
                    ui(a, new Runnable() { @Override public void run() { cb.done(false, msg); } });
                } catch (final Exception e) {
                    final String fm = friendly(e);
                    prefs(a).edit().putString("fberr", fm).apply();
                    ui(a, new Runnable() { @Override public void run() { cb.done(false, fm); } });
                }
            }
        }).start();
    }

    private static void store(Context c, JSONObject t) {
        String access = t.optString("access_token");
        String refresh = t.optString("refresh_token");
        long exp = System.currentTimeMillis() + t.optLong("expires_in", 3600) * 1000L - 60000L;
        String idt = t.optString("id_token");
        String mail = claim(idt, "email");
        SharedPreferences.Editor e = prefs(c).edit().putString("access", access).putLong("exp", exp);
        if (refresh.length() > 0) e.putString("refresh", refresh);
        if (idt.length() > 0) e.putString("gid", idt);
        if (mail.length() > 0) e.putString("email", mail);
        e.apply();
        if (idt.length() > 0) firebase(c, "id_token", idt);
        else if (access.length() > 0) firebase(c, "access_token", access);
        else prefs(c).edit().putString("fberr", "NO_TOKENS").apply();
    }

    /** يبدّل توكن جوجل (id_token أو access_token) بـFirebase ID token اللي Firestore بيفهمه. */
    private static boolean firebase(Context c, String field, String value) {
        try {
            JSONObject body = new JSONObject();
            body.put("postBody", field + "=" + enc(value) + "&providerId=google.com");
            body.put("requestUri", "http://localhost");
            body.put("returnSecureToken", true);
            JSONObject r = postJson("https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=" + enc(API_KEY), body.toString());
            String id = r.optString("idToken");
            if (id.length() == 0) {
                String m = "IDP_ERR " + errText(r);
                prefs(c).edit().putString("fberr", m).apply();
                Log.w(TAG, "firebase " + m);
                return false;
            }
            prefs(c).edit().putString("fb", id)
                    .putString("fbrt", r.optString("refreshToken"))
                    .putString("uid", r.optString("localId"))
                    .putLong("fbexp", System.currentTimeMillis() + 3000000L)
                    .remove("fberr").apply();
            return true;
        } catch (Exception e) {
            prefs(c).edit().putString("fberr", "IDP_NET " + e).apply();
            Log.w(TAG, "firebase " + e);
            return false;
        }
    }

    /** نص الخطأ زي ما السيرفر رجّعه، مختصر: "400 CONFIGURATION_NOT_FOUND". */
    private static String errText(JSONObject r) {
        try {
            JSONObject e = r.optJSONObject("error");
            if (e != null) {
                int code = e.optInt("code", 0);
                String m = e.optString("message", "");
                return (code > 0 ? code + " " : "") + m;
            }
            String s2 = r.optString("error", "");
            if (s2.length() > 0) return s2;
            String t = r.toString();
            return t.length() > 160 ? t.substring(0, 160) : t;
        } catch (Exception x) {
            return "?";
        }
    }

    /** Firebase ID token صالح، ويتجدد لو انتهى. بيرجع null لو مفيش دخول. */
    static String token(Context c) {
        SharedPreferences p = prefs(c);
        String t = p.getString("fb", "");
        if (t.length() > 0 && System.currentTimeMillis() < p.getLong("fbexp", 0)) return t;
        String rt = p.getString("fbrt", "");
        if (rt.length() == 0) { why = "الحساب مش مربوط"; return null; }
        String no;   // what the server said, for the settings row
        boolean dead;
        try {
            JSONObject r = postFormRaw("https://securetoken.googleapis.com/v1/token?key=" + enc(API_KEY),
                    "grant_type=refresh_token&refresh_token=" + enc(rt));
            String id = r.optString("id_token");
            if (id.length() > 0) {
                p.edit().putString("fb", id)
                        .putString("fbrt", r.optString("refresh_token", rt))
                        .putLong("fbexp", System.currentTimeMillis() + 3000000L).apply();
                return id;
            }
            no = errText(r);
            Log.w(TAG, "refresh " + no);
            JSONObject er = r.optJSONObject("error");
            int code = er == null ? 0 : er.optInt("code", 0);
            dead = code >= 400 && code < 500 && code != 429;
        } catch (Exception e) {
            Log.w(TAG, "refresh " + e);
            why = "مفيش نت أو سيرفر جوجل مش بيرد";
            return null;
        }
        /* sajo-sync4: Firebase will not renew its own link: Google's link, kept since the first sign-in, makes a new one, with no new code */
        String g = p.getString("refresh", "");
        if (g.length() > 0) {
            try {
                JSONObject r = postFormRaw("https://oauth2.googleapis.com/token", "client_id=" + enc(CLIENT_ID)
                        + "&client_secret=" + enc(CLIENT_SECRET) + "&refresh_token=" + enc(g) + "&grant_type=refresh_token");
                String idt = r.optString("id_token"), acc = r.optString("access_token");
                if (idt.length() > 0 || acc.length() > 0) {
                    if (idt.length() > 0 ? firebase(c, "id_token", idt) : firebase(c, "access_token", acc)) return p.getString("fb", null);
                    why = "جوجل وافق وFirebase رفض: " + brief(p.getString("fberr", ""));
                    return null;
                }
                no = errText(r) + " / " + no;
                dead = dead && "invalid_grant".equals(r.optString("error"));
                Log.w(TAG, "google refresh " + errText(r));
            } catch (Exception e) {
                Log.w(TAG, "google refresh " + e);
                why = "مفيش نت أو سيرفر جوجل مش بيرد";
                return null;
            }
        }
        why = "جوجل رفض تجديد الدخول: " + brief(no);
        if (dead) {   /* nothing left to renew with: the button must offer a new code, not «كمّل» */
            why = "الربط انتهى، اربط حساب جوجل تاني (" + brief(no) + ")";
            p.edit().remove("fb").remove("fbrt").remove("fbexp").remove("refresh").putString("fberr", why).apply();
        }
        return null;
    }

    private static String brief(String m) { return m == null ? "" : m.length() > 110 ? m.substring(0, 110) + "…" : m; }

    // ---------------------------------------------------------------- firestore

    private static String docUrl(Context c) {
        String uid = prefs(c).getString("uid", "");
        if (uid.length() == 0) return null;
        return "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID
                + "/databases/(default)/documents/users/" + uid;
    }

    /** sajo-sync3: why the last call failed, in words for the settings row. */
    static volatile String why = "";

    /** What the cloud holds now. state is null when nothing was saved yet; stamp lets push refuse to run over a newer copy. */
    static final class Doc { String state; String stamp; }

    /** The cloud's copy, or null when it could not be read (the reason is in why). */
    static Doc pull(Context c) {
        try {
            for (int i = 0; ; i++) {
                String tok = token(c), url = docUrl(c);
                if (tok == null) return null;
                if (url == null) { why = "الحساب ناقص — اربطه تاني"; return null; }
                HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                h.setRequestProperty("Authorization", "Bearer " + tok);
                h.setConnectTimeout(12000); h.setReadTimeout(12000);
                int code = h.getResponseCode();
                if (code == 401 && i == 0) { prefs(c).edit().remove("fbexp").apply(); continue; }
                String body = read(code < 400 ? h.getInputStream() : h.getErrorStream());
                Doc d = new Doc();
                if (code == 404 && !body.contains("database")) return d;   // first device: nothing there yet
                if (code != 200) { httpWhy("pull", code, body); return null; }
                JSONObject o = new JSONObject(body);
                d.stamp = o.optString("updateTime", "");
                JSONObject f = o.optJSONObject("fields"), st = f == null ? null : f.optJSONObject("state");
                if (st != null && st.has("stringValue")) d.state = st.optString("stringValue");
                return d;
            }
        } catch (Exception e) {
            Log.w(TAG, "pull " + e);
            why = "مفيش نت أو سيرفر جوجل مش بيرد";
            return null;
        }
    }

    static final int SAVED = 1, CHANGED = 0, FAILED = -1;

    /** Saves the joined state only if the cloud still holds the copy it was joined with. CHANGED = another device wrote meanwhile: read and join again. */
    static int push(Context c, String json, Doc seen) {
        try {
            String tok = token(c);
            String url = docUrl(c);
            if (tok == null || url == null || json == null) return FAILED;
            JSONObject body = new JSONObject();
            JSONObject fields = new JSONObject();
            fields.put("state", new JSONObject().put("stringValue", json));
            fields.put("at", new JSONObject().put("integerValue", String.valueOf(System.currentTimeMillis())));
            body.put("fields", fields);
            String only = seen.stamp == null ? "&currentDocument.exists=false" : "&currentDocument.updateTime=" + enc(seen.stamp);
            HttpURLConnection h = (HttpURLConnection) new URL(url + "?updateMask.fieldPaths=state&updateMask.fieldPaths=at" + only).openConnection();
            /* HttpURLConnection has PATCH on Android */
            h.setRequestMethod("PATCH");
            h.setDoOutput(true);
            h.setRequestProperty("Authorization", "Bearer " + tok);
            h.setRequestProperty("Content-Type", "application/json");
            h.setConnectTimeout(12000); h.setReadTimeout(12000);
            OutputStream os = h.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.close();
            int code = h.getResponseCode();
            if (code / 100 == 2) return SAVED;
            String err = read(h.getErrorStream());
            if (code == 409 || err.contains("FAILED_PRECONDITION")) return CHANGED;
            httpWhy("push", code, err);
            return FAILED;
        } catch (Exception e) {
            Log.w(TAG, "push " + e);
            why = "مفيش نت أو سيرفر جوجل مش بيرد";
            return FAILED;
        }
    }

    private static void httpWhy(String what, int code, String body) {
        Log.w(TAG, what + " http " + code + " " + (body.length() > 200 ? body.substring(0, 200) : body));
        why = code == 403 ? "السيرفر رافض الحساب ده (403)"
                : code == 429 ? "السيرفر عليه ضغط، هيحاول لوحده"
                : "السيرفر رد بخطأ " + code;
    }

    // ---------------------------------------------------------------- helpers

    /** الحالة محليًا: آخر حاجة معروفة (من السحابة أو من الجهاز) عشان الأوفلاين. */
    public static String local(Context c) { return prefs(c).getString("state", ""); }

    public static void setLocal(Context c, String json) { if (json != null) prefs(c).edit().putString("state", json).apply(); }

    private static JSONObject postForm(String url, String body) throws Exception {
        JSONObject o = postFormRaw(url, body);
        if (o.has("error") && !o.has("access_token")) throw new Exception(o.optString("error"));
        return o;
    }

    /** نفس النداء لكن بيحاول ٣ مرات لو المشكلة شبكة (DNS/مهلة). */
    private static JSONObject postJson(String url, String body) throws Exception {
        Exception lastE = null;
        for (int i = 0; i < 3; i++) {
            try { return postJsonOnce(url, body); }
            catch (Exception e) {
                if (!isNet(e)) throw e;
                lastE = e;
                Thread.sleep(2000);
            }
        }
        throw lastE;
    }

    private static JSONObject postFormRaw(String url, String body) throws Exception {
        Exception lastE = null;
        for (int i = 0; i < 3; i++) {
            try { return postFormRawOnce(url, body); }
            catch (Exception e) {
                if (!isNet(e)) throw e;
                lastE = e;
                Thread.sleep(2000);
            }
        }
        throw lastE;
    }

    private static boolean isNet(Exception e) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException
                || e instanceof java.net.ConnectException) return true;
        String m = String.valueOf(e);
        return m.contains("Unable to resolve host") || m.contains("Connection reset")
                || m.contains("ETIMEDOUT") || m.contains("SSLException") || m.contains("timeout");
    }

    /** رسالة عربية قصيرة بدل نص الإكسبشن. */
    static String friendly(Exception e) {
        String m = String.valueOf(e);
        if (e instanceof java.net.UnknownHostException || m.contains("Unable to resolve host"))
            return "مش قادر أوصل لسيرفر جوجل — اتأكد من النت أو غيّر DNS لـ8.8.8.8";
        if (e instanceof java.net.SocketTimeoutException) return "سيرفر جوجل مش بيرد — جرّب تاني";
        return "مشكلة نت: " + (e.getMessage() == null ? m : e.getMessage());
    }

    private static JSONObject postJsonOnce(String url, String body) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json");
        h.setConnectTimeout(15000); h.setReadTimeout(20000);
        OutputStream os = h.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.close();
        InputStream in = h.getResponseCode() < 400 ? h.getInputStream() : h.getErrorStream();
        String s = read(in);
        try { return new JSONObject(s); } catch (Exception e) { return new JSONObject().put("error", s); }
    }

    private static JSONObject postFormRawOnce(String url, String body) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        h.setConnectTimeout(15000); h.setReadTimeout(20000);
        OutputStream os = h.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.close();
        InputStream in = h.getResponseCode() < 400 ? h.getInputStream() : h.getErrorStream();
        String s = read(in);
        try { return new JSONObject(s); } catch (Exception e) { return new JSONObject().put("error", s); }
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder b = new StringBuilder();
        String l;
        while ((l = r.readLine()) != null) b.append(l);
        r.close();
        return b.toString();
    }

    private static String enc(String s) throws Exception { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); }

    /** قيمة claim من id_token (JWT) من غير تحقق توقيع — للعرض بس، والـuid جاي من جوجل نفسها. */
    private static String claim(String jwt, String key) {
        try {
            if (jwt == null || jwt.length() == 0) return "";
            String[] p = jwt.split("\\.");
            if (p.length < 2) return "";
            byte[] raw = android.util.Base64.decode(p[1], android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING | android.util.Base64.NO_WRAP);
            JSONObject o = new JSONObject(new String(raw, "UTF-8"));
            return o.optString(key, "");
        } catch (Exception e) { return ""; }
    }

    private static void ui(Activity a, Runnable r) { try { a.runOnUiThread(r); } catch (Throwable t) { } }
}
