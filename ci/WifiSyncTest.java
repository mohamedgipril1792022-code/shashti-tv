package com.shashti.tv;

import org.json.JSONArray;
import org.json.JSONObject;

/** sajo-wifi: a pretend TV (the real RemoteServer) and a pretend phone (the real WifiSync), on this computer's own loopback only */
public class WifiSyncTest {
    static int n = 0;
    static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); n++; System.out.println("ok  " + m); }
    static JSONObject tv = new JSONObject();
    static String last = "";
    static final RemoteServer.Host HOST = new RemoteServer.Host() {
        public void cmd(String c) { last = c; }
        public void text(String s, RemoteServer.Reply r) { last = s; r.done("ok"); }
        public void open(String u) { last = u; }
        public int step() { return 10; }
        public void step(int s) { }
        public void focusField(RemoteServer.Reply r) { r.done("ok"); }
        public String id() { return "sajo:test-tv-1"; }
        public synchronized String sync(String j) {
            try { tv = SyncMerge.merge(tv, new JSONObject(j), System.currentTimeMillis()); return tv.toString(); } catch (Exception e) { return null; }
        }
    };
    static JSONObject site(String id, String name) {
        return new JSONObject().put("sites", new JSONArray().put(new JSONObject().put("kind", "site").put("id", id).put("name", name).put("url", "https://" + id + ".test").put("createdAt", 5)));
    }

    public static void main(String[] a) throws Exception {
        RemoteServer s = new RemoteServer(HOST, "123456");
        String b = "http://127.0.0.1:" + s.start(), pair = b + "/?k=123456";
        ok(WifiSync.isPair(pair) && WifiSync.base(pair).equals(b) && WifiSync.pin(pair).equals("123456"), "the QR address is read");
        ok(!WifiSync.isPair("https://evil.test/?k=123456") && !WifiSync.isPair("http://evil.test:80/?k=123456") && !WifiSync.isPair("") && !WifiSync.isPair(null), "any other address is refused");
        ok(WifiSync.id(b, 1000).equals("sajo:test-tv-1"), "the TV says who it is without the number");
        ok(WifiSync.id("http://127.0.0.1:9", 500).isEmpty(), "nobody there");
        tv = SyncMerge.merge(site("t", "موقع الشاشة"), null, 1);
        JSONObject phone = SyncMerge.merge(site("p", "موقع الموبايل"), null, 1);
        WifiSync.Answer r = WifiSync.http(b + "/y?k=123456", phone.toString(), 1000, 5000);
        JSONObject got = new JSONObject(r.body);
        ok(r.code == 200 && got.getJSONArray("sites").length() == 2 && r.body.contains("موقع الشاشة") && tv.toString().contains("موقع الموبايل"), "both devices hold both sites, in Arabic");
        ok(SyncMerge.same(SyncMerge.merge(phone, got, 2), tv), "and the same state");
        JSONObject w = new JSONObject();
        for (int i = 0; i < 80; i++) w.put("https://f.test/" + i, new JSONObject().put("t", 900).put("d", 5000).put("at", System.currentTimeMillis()).put("title", new String(new char[4000]).replace('\0', 'ف')));
        r = WifiSync.http(b + "/y?k=123456", new JSONObject().put("watch", w).toString(), 1000, 8000);
        ok(r.code == 200 && new JSONObject(r.body).getJSONObject("watch").length() == 80, "a long watching list");
        ok(WifiSync.http(b + "/y?k=123456", "not json", 1000, 3000).code == 400, "a broken body is refused");
        ok(WifiSync.http(b + "/y?k=123456", null, 1000, 3000).code == 400, "GET is not a sync");
        ok(WifiSync.http(b + "/c?k=123456&c=up", null, 1000, 3000).code == 200 && last.equals("up"), "the remote still works");
        WifiSync.http(b + "/c?k=123456&c=down", "x", 1000, 3000);
        ok(last.equals("up"), "POST does nothing else");
        ok(WifiSync.http(b + "/y?k=000000", phone.toString(), 1000, 3000).code == 403, "a wrong number is refused");
        for (int i = 0; i < 12; i++) WifiSync.http(b + "/y?k=000000", "{}", 1000, 3000);
        ok(WifiSync.http(b + "/y?k=123456", "{}", 1000, 3000).code == 429, "guessing the number is stopped");
        s.stop();
        System.out.println("ALL " + n + " OK");
        System.exit(0);
    }
}
