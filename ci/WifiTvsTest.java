package com.shashti.tv;

import org.json.JSONArray;
import org.json.JSONObject;

/** sajo-tvs: two pretend TVs that are never on together, and the phone that carries the lists between them */
public class WifiTvsTest {
    static int n = 0;
    static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); n++; System.out.println("ok  " + m); }
    static final class Tv implements RemoteServer.Host {
        final String id; JSONObject st; RemoteServer s;
        Tv(String id, JSONObject st) { this.id = id; this.st = st; }
        public void cmd(String c) { } public void text(String s, RemoteServer.Reply r) { r.done("ok"); } public void open(String u) { }
        public int step() { return 10; } public void step(int s) { } public void focusField(RemoteServer.Reply r) { r.done("ok"); }
        public String id() { return id; }
        public synchronized String sync(String j) { try { st = SyncMerge.merge(st, new JSONObject(j), System.currentTimeMillis()); return st.toString(); } catch (Exception e) { return null; } }
        String on() throws Exception { s = new RemoteServer(this, "123456"); return "http://127.0.0.1:" + s.start() + "/?k=123456"; }
    }
    static JSONObject phone = new JSONObject();
    static JSONObject state(String site, String film, double t) {
        long now = System.currentTimeMillis();
        return new JSONObject().put("sites", new JSONArray().put(new JSONObject().put("kind", "site").put("id", site).put("name", site).put("url", "https://" + site + ".test").put("createdAt", 5)))
            .put("watch", new JSONObject().put("https://f.test/" + film, new JSONObject().put("t", t).put("d", 5000).put("at", now)));
    }
    static void round(String url) throws Exception {
        WifiSync.Answer a = WifiSync.http(WifiSync.base(url) + "/y?k=" + WifiSync.pin(url), phone.toString(), 1000, 5000);
        ok(a.code == 200, "a round");
        phone = SyncMerge.merge(phone, new JSONObject(a.body), System.currentTimeMillis());
    }
    public static void main(String[] x) throws Exception {
        String A = "http://192.168.1.5:8765/?k=111111", B = "http://192.168.1.6:8765/?k=222222", A2 = "http://192.168.1.9:8765/?k=333333";
        JSONArray l = WifiTvs.add(new JSONArray(), "sajo:a", A);
        l = WifiTvs.add(l, "sajo:b", B);
        ok(l.length() == 2 && l.getJSONObject(0).getString("name").equals("الشاشة ١") && l.getJSONObject(1).getString("name").equals("الشاشة ٢"), "two TVs, each with its name");
        l = WifiTvs.change(l, 1, new JSONObject().put("name", "الصالة").put("at", 7));
        JSONArray m = WifiTvs.add(l, "sajo:a", A2);
        ok(m.length() == 2 && WifiTvs.byKey(m, 1).getString("url").equals(A2) && WifiTvs.byKey(m, 1).getString("name").equals("الصالة"), "the same TV scanned again only gets its new address");
        ok(WifiTvs.add(l, "sajo:c", A).length() == 3, "another TV on an address that was the first one's is another TV");
        ok(WifiTvs.add(WifiTvs.add(new JSONArray(), "", A), "sajo:a", A).length() == 1, "a TV linked by an old version, known now by its id");
        JSONArray r = WifiTvs.remove(l, 1);
        ok(r.length() == 1 && WifiTvs.byKey(r, 1) == null && WifiTvs.change(r, 1, new JSONObject().put("at", 9)).length() == 1, "a removed TV does not come back");
        ok(WifiTvs.add(r, "sajo:d", A).getJSONObject(1).getInt("k") == 3 && WifiTvs.nextName(r).equals("الشاشة ١"), "a new TV gets a free number and name");
        JSONArray f = new JSONArray();
        for (int i = 0; i < WifiTvs.MAX; i++) f = WifiTvs.add(f, "sajo:" + i, "http://10.0.0." + (i + 1) + ":8765/?k=111111");
        ok(WifiTvs.add(f, "sajo:z", A) == null, "a full list says so");
        String sh = WifiTvs.shown(l).toString();
        ok(!sh.contains("111111") && !sh.contains("192.168") && sh.contains("الصالة"), "the page gets no address and no number");
        ok(WifiTvs.read("broken").length() == 0 && WifiTvs.read(null).length() == 0, "a broken list is empty");
        ok(WifiSync.answer("SAJO {\"sajo\":1,\"port\":8765,\"pin\":\"111111\",\"ip\":\"1.1.1.1\"}", "192.168.1.5").equals(A) && WifiSync.answer("hello", "192.168.1.5").isEmpty(), "a TV's answer to the broadcast");

        Tv t1 = new Tv("sajo:1", SyncMerge.merge(state("one", "film1", 1200), null, 1)), t2 = new Tv("sajo:2", SyncMerge.merge(state("two", "film2", 700), null, 1));
        round(t1.on()); t1.s.stop();
        String u2 = t2.on(); round(u2); t2.s.stop();
        ok(t2.st.getJSONArray("sites").length() == 2 && t2.st.getJSONObject("watch").getJSONObject("https://f.test/film1").getDouble("t") == 1200, "the second TV has the first one's site and film, and the first is off");
        ok(WifiSync.id(WifiSync.base(u2), 500).isEmpty(), "a TV that is off");
        round(t1.on()); t1.s.stop();
        ok(SyncMerge.same(t1.st.getJSONObject("watch"), t2.st.getJSONObject("watch")) && t1.st.getJSONArray("sites").length() == 2, "and the first gets the second one's when it is on again");
        System.out.println("ALL " + n + " OK");
        System.exit(0);
    }
}
