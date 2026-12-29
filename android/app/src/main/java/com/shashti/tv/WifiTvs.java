package com.shashti.tv;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * sajo-tvs: the TVs this phone syncs with, kept as a JSON list: {k: local number, id: the TV's own id, url: its pairing address,
 * name, at: last sync, msg: what went wrong last, find: not searched for again before}. The phone carries the lists from one to the other,
 * so the TVs need not be on together. A list is never changed in place. No Android code here: ci/WifiTvsTest.java
 */
final class WifiTvs {
    private WifiTvs() { }

    static final int MAX = 6;

    static JSONArray read(String s) {
        try { return s == null || s.isEmpty() ? new JSONArray() : new JSONArray(s); } catch (Exception e) { return new JSONArray(); }
    }

    static JSONObject byKey(JSONArray l, int k) {
        for (int i = 0; i < l.length(); i++) { JSONObject t = l.optJSONObject(i); if (t != null && t.optInt("k") == k) return t; }
        return null;
    }

    /** the TV with this id, or (when either side has no id yet) with this address */
    static JSONObject same(JSONArray l, String id, String url) {
        for (int i = 0; i < l.length(); i++) {
            JSONObject t = l.optJSONObject(i);
            if (t == null) continue;
            String tid = t.optString("id");
            if (!id.isEmpty() && !tid.isEmpty() ? id.equals(tid) : WifiSync.base(url).equals(WifiSync.base(t.optString("url")))) return t;
        }
        return null;
    }

    static String nextName(JSONArray l) {
        for (int n = 1; ; n++) {
            String name = "الشاشة " + (char) ('٠' + n);
            boolean used = false;
            for (int i = 0; i < l.length(); i++) { JSONObject t = l.optJSONObject(i); if (t != null && name.equals(t.optString("name"))) used = true; }
            if (!used) return name;
        }
    }

    /** the list with this TV in it: a TV that is already there only gets its new address. null = the list is full */
    static JSONArray add(JSONArray l, String id, String url) throws Exception {
        JSONObject have = same(l, id, url);
        if (have != null) {
            JSONObject c = new JSONObject().put("url", url).put("msg", "").put("find", 0);
            if (!id.isEmpty()) c.put("id", id);
            return change(l, have.optInt("k"), c);
        }
        if (l.length() >= MAX) return null;
        int k = 1;
        for (int i = 0; i < l.length(); i++) k = Math.max(k, l.getJSONObject(i).optInt("k") + 1);
        JSONArray out = new JSONArray(l.toString());
        out.put(new JSONObject().put("k", k).put("id", id).put("url", url).put("name", nextName(l)).put("at", 0).put("msg", ""));
        return out;
    }

    /** a TV that was removed meanwhile stays removed */
    static JSONArray change(JSONArray l, int k, JSONObject what) throws Exception {
        JSONArray out = new JSONArray();
        for (int i = 0; i < l.length(); i++) {
            JSONObject t = new JSONObject(l.getJSONObject(i).toString());
            if (t.optInt("k") == k) for (java.util.Iterator<String> it = what.keys(); it.hasNext(); ) { String f = it.next(); t.put(f, what.get(f)); }
            out.put(t);
        }
        return out;
    }

    static JSONArray remove(JSONArray l, int k) throws Exception {
        JSONArray out = new JSONArray();
        for (int i = 0; i < l.length(); i++) if (l.getJSONObject(i).optInt("k") != k) out.put(l.getJSONObject(i));
        return out;
    }

    /** for the settings page: without the addresses and their numbers */
    static JSONArray shown(JSONArray l) throws Exception {
        JSONArray out = new JSONArray();
        for (int i = 0; i < l.length(); i++) {
            JSONObject t = l.getJSONObject(i);
            out.put(new JSONObject().put("k", t.optInt("k")).put("name", t.optString("name")).put("at", t.optLong("at")).put("msg", t.optString("msg")));
        }
        return out;
    }
}
