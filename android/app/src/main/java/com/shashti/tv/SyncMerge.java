package com.shashti.tv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * sajo-sync3: joins two devices' states into one, so neither ever overwrites the other.
 * The result is the same whichever side comes first (or the two devices would keep correcting each other).
 * For every item the newest edit wins; a removal is an edit too, kept as "key -> when".
 * No Android code here, so it can be tested on a computer: ci/SyncMergeTest.java
 */
final class SyncMerge {
    private SyncMerge() { }

    static final long GONE_MS = 60L * 24 * 3600 * 1000;

    static JSONObject merge(JSONObject a, JSONObject b, long now) throws Exception {
        if (a == null) a = new JSONObject();
        if (b == null) b = new JSONObject();
        JSONObject out = new JSONObject();
        for (JSONObject s : new JSONObject[]{a, b})
            for (String k : keys(s)) if (!out.has(k) || canon(s.opt(k)).compareTo(canon(out.opt(k))) > 0) out.put(k, s.opt(k));
        out.put("v", 3);
        out.put("at", now);

        JSONObject gone = newestTimes(a.optJSONObject("gone"), b.optJSONObject("gone"), 0);   /* removed sites are kept for good */
        JSONObject fgone = newestTimes(a.optJSONObject("fgone"), b.optJSONObject("fgone"), now - GONE_MS);
        JSONObject lgone = newestTimes(a.optJSONObject("lgone"), b.optJSONObject("lgone"), now - GONE_MS);
        out.put("gone", gone); out.put("fgone", fgone); out.put("lgone", lgone);
        out.put("sites", list(a.optJSONArray("sites"), b.optJSONArray("sites"), gone, SITE, 0));
        out.put("follow", list(a.optJSONArray("follow"), b.optJSONArray("follow"), fgone, FOLLOW, 60));
        out.put("later", list(a.optJSONArray("later"), b.optJSONArray("later"), lgone, LATER, 40));
        out.put("urls", newestObjects(a.optJSONObject("urls"), b.optJSONObject("urls"), false));

        JSONObject wgone = newestObjects(a.optJSONObject("watchgone"), b.optJSONObject("watchgone"), false);
        for (String k : keys(wgone)) if (at(wgone.optJSONObject(k)) < now - GONE_MS) wgone.remove(k);
        JSONObject watch = newestObjects(a.optJSONObject("watch"), b.optJSONObject("watch"), true);
        for (String k : keys(watch)) {
            JSONObject g = wgone.optJSONObject(k);
            if (g == null) continue;
            if (at(g) >= at(watch.optJSONObject(k))) watch.remove(k); else wgone.remove(k);
        }
        while (watch.length() > 80) {
            String oldest = null;
            for (String k : keys(watch)) if (oldest == null || at(watch.optJSONObject(k)) < at(watch.optJSONObject(oldest))) oldest = k;
            watch.remove(oldest);
        }
        out.put("watch", watch); out.put("watchgone", wgone);
        return out;
    }

    /** the same content? (the time of writing and the order of lists do not count) */
    static boolean same(JSONObject a, JSONObject b) throws Exception {
        JSONObject x = new JSONObject(a.toString()), y = new JSONObject(b.toString());
        x.remove("at"); y.remove("at");
        return canon(x).equals(canon(y));
    }

    private static final int SITE = 0, FOLLOW = 1, LATER = 2;

    private static long at(JSONObject o) { return o == null ? 0 : o.optLong("at", 0); }

    private static long when(JSONObject o, int kind) {
        if (kind != SITE) return at(o);
        long u = o.optLong("upd", 0);
        return u > 0 ? u : o.optLong("createdAt", 0);
    }

    private static String key(JSONObject o, int kind) {
        if (kind == SITE) return o.optString("id").length() > 0 ? o.optString("id") : o.optString("url");
        return o.optString("k").length() > 0 ? o.optString("k") : o.optString("u");
    }

    private static JSONArray list(JSONArray a, JSONArray b, JSONObject gone, final int kind, int max) throws Exception {
        List<JSONObject> all = new ArrayList<>();
        for (JSONArray s : new JSONArray[]{a, b})
            for (int i = 0; s != null && i < s.length(); i++) if (s.optJSONObject(i) != null) all.add(s.optJSONObject(i));
        /* a version before this one writes no "k": its item takes the key of the same name or address */
        Map<String, String> known = new LinkedHashMap<>();
        for (JSONObject o : all) if (o.optString("k").length() > 0) { known.put("t:" + o.optString("t"), o.optString("k")); known.put("u:" + o.optString("u"), o.optString("k")); }
        Map<String, JSONObject> by = new LinkedHashMap<>();
        for (JSONObject o : all) {
            if (kind != SITE && o.optString("k").length() == 0) {
                String k = known.get("u:" + o.optString("u"));
                if (k == null && kind == FOLLOW) k = known.get("t:" + o.optString("t"));
                if (k != null) { o = new JSONObject(o.toString()); o.put("k", k); }
            }
            String k = key(o, kind);
            if (k.length() == 0) continue;
            JSONObject p = by.get(k);
            by.put(k, p == null ? o : kind == FOLLOW ? follow(p, o) : newer(p, o, when(p, kind), when(o, kind)));
        }
        List<JSONObject> out = new ArrayList<>();
        for (Map.Entry<String, JSONObject> e : by.entrySet()) {
            long g = Math.max(gone.optLong(e.getKey(), 0), kind == SITE ? 0 : gone.optLong(e.getValue().optString("u"), 0));
            if (g == 0 || g < when(e.getValue(), kind)) out.add(e.getValue());
        }
        Collections.sort(out, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject x, JSONObject y) {
                long d = when(y, kind) - when(x, kind);
                return d != 0 ? (d > 0 ? 1 : -1) : key(x, kind).compareTo(key(y, kind));
            }
        });
        JSONArray r = new JSONArray();
        for (JSONObject o : out) if (max == 0 || r.length() < max) r.put(o);
        return r;
    }

    /** one series on both devices: the furthest episode seen, and the "new episode" mark only if it is still ahead of it */
    private static JSONObject follow(JSONObject x, JSONObject y) throws Exception {
        long ep = Math.max(x.optLong("ep"), y.optLong("ep"));
        long tx = Math.max(x.optLong("ep"), x.optLong("newEp")), ty = Math.max(y.optLong("ep"), y.optLong("newEp"));
        JSONObject o = new JSONObject(newer(x, y, tx, ty).toString());
        o.put("ep", ep);
        o.put("at", Math.max(at(x), at(y)));
        if (o.optLong("newEp") > ep) o.put("newBadge", "+" + (o.optLong("newEp") - ep) + " جديدة");
        else { o.remove("newEp"); o.remove("newBadge"); }
        return o;
    }

    private static JSONObject newer(JSONObject x, JSONObject y, long tx, long ty) throws Exception {
        return tx != ty ? (tx > ty ? x : y) : canon(x).compareTo(canon(y)) >= 0 ? x : y;
    }

    private static JSONObject newestTimes(JSONObject a, JSONObject b, long oldest) throws Exception {
        JSONObject out = new JSONObject();
        for (JSONObject s : new JSONObject[]{a, b})
            if (s != null) for (String k : keys(s)) { long t = s.optLong(k); if (t > 0 && t >= oldest && t > out.optLong(k)) out.put(k, t); }
        return out;
    }

    private static JSONObject newestObjects(JSONObject a, JSONObject b, boolean fill) throws Exception {
        JSONObject out = new JSONObject();
        for (JSONObject s : new JSONObject[]{a, b}) {
            if (s == null) continue;
            for (String k : keys(s)) {
                JSONObject o = s.optJSONObject(k), p = out.optJSONObject(k);
                if (o == null) continue;
                if (p == null) { out.put(k, o); continue; }
                JSONObject w = newer(p, o, at(p), at(o)), l = w == p ? o : p;
                if (fill) for (String f : keys(l)) if (!w.has(f)) { w = new JSONObject(w.toString()); w.put(f, l.opt(f)); }   /* a picture only one of them has */
                out.put(k, w);
            }
        }
        return out;
    }

    static List<String> keys(JSONObject o) {
        List<String> l = new ArrayList<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) l.add(it.next());
        return l;
    }

    /** one text for the same content, whatever the order of its keys or lists and however a number is written */
    static String canon(Object v) {
        if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v;
            StringBuilder b = new StringBuilder("{");
            for (String k : new TreeSet<>(keys(o))) b.append(JSONObject.quote(k)).append(':').append(canon(o.opt(k))).append(',');
            return b.append('}').toString();
        }
        if (v instanceof JSONArray) {
            List<String> l = new ArrayList<>();
            for (int i = 0; i < ((JSONArray) v).length(); i++) l.add(canon(((JSONArray) v).opt(i)));
            Collections.sort(l);
            return l.toString();
        }
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            return d == Math.rint(d) && Math.abs(d) < 9e15 ? String.valueOf((long) d) : String.valueOf(d);
        }
        return v instanceof String ? JSONObject.quote((String) v) : String.valueOf(v);
    }
}
