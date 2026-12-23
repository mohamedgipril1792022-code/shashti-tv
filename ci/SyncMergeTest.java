package com.shashti.tv;

import org.json.JSONObject;

/** sajo-sync3: javac -cp json.jar SyncMerge.java SyncMergeTest.java && java com.shashti.tv.SyncMergeTest */
public class SyncMergeTest {
    static int n = 0;
    static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); n++; System.out.println("ok  " + m); }
    static JSONObject j(String s) { return new JSONObject(s.replace('\'', '"')); }
    static final long NOW = 1800000000000L;
    static JSONObject both(String a, String b) throws Exception {
        JSONObject x = SyncMerge.merge(j(a), j(b), NOW), y = SyncMerge.merge(j(b), j(a), NOW);
        ok(SyncMerge.same(x, y), "same result from either side");
        ok(SyncMerge.same(SyncMerge.merge(x, j(a), NOW), x) && SyncMerge.same(SyncMerge.merge(j(b), x, NOW), x), "joining again changes nothing");
        return x;
    }
    public static void main(String[] z) throws Exception {
        String T = "" + (NOW - 1000), O = "" + (NOW - 9000);
        JSONObject r = both("{'sites':[{'kind':'site','id':'a','url':'https://a.com','createdAt':5}]}", "{'sites':[{'kind':'site','id':'b','url':'https://b.com','createdAt':6}]}");
        ok(r.getJSONArray("sites").length() == 2, "a site from each device: both stay");
        r = both("{'sites':[],'gone':{'a':9}}", "{'sites':[{'kind':'site','id':'a','url':'https://a.com','createdAt':5}]}");
        ok(r.getJSONArray("sites").length() == 0, "a removed site stays removed");
        r = both("{'sites':[],'gone':{'a':9}}", "{'sites':[{'kind':'site','id':'a','url':'https://a.com','createdAt':5,'upd':12}]}");
        ok(r.getJSONArray("sites").length() == 1, "a site edited after the removal comes back");
        r = both("{'follow':[{'k':'x','t':'x','u':'https://s/3','ep':3,'newEp':5,'at':" + O + "}]}", "{'follow':[{'k':'x','t':'x','u':'https://s/5','ep':5,'at':" + O + "}]}");
        ok(r.getJSONArray("follow").length() == 1 && r.getJSONArray("follow").getJSONObject(0).getInt("ep") == 5 && !r.getJSONArray("follow").getJSONObject(0).has("newEp"), "episode seen on one device is seen on the other");
        r = both("{'follow':[],'fgone':{'x':" + T + "}}", "{'follow':[{'t':'X','u':'x','at':" + O + "}]}");
        ok(r.getJSONArray("follow").length() == 0, "an unfollowed series stays off");
        r = both("{'later':[{'k':'p','u':'https://p','at':" + O + "}]}", "{'later':[],'lgone':{'p':" + T + "}}");
        ok(r.getJSONArray("later").length() == 0, "a removed saved page stays off");
        r = both("{'watch':{'f':{'t':900,'d':5000,'at':" + T + "}}}", "{'watch':{'f':{'t':300.5,'d':5000.0,'at':" + O + ",'img':'i'},'g':{'t':1,'d':9,'at':" + O + "}}}");
        ok(r.getJSONObject("watch").getJSONObject("f").getInt("t") == 900 && r.getJSONObject("watch").getJSONObject("f").getString("img").equals("i") && r.getJSONObject("watch").has("g"), "the latest place in the film wins and the picture is kept");
        r = both("{'watch':{},'watchgone':{'f':{'t':900,'at':" + T + "}}}", "{'watch':{'f':{'t':900,'d':5000,'at':" + O + "}}}");
        ok(!r.getJSONObject("watch").has("f"), "a film taken off the list stays off");
        ok(SyncMerge.same(j("{'at':1,'x':5}"), j("{'x':5.0,'at':2}")), "the time and 5 / 5.0 are no change");
        ok(SyncMerge.merge(new JSONObject(), null, NOW).getJSONArray("sites").length() == 0, "empty cloud, new device");
        System.out.println("ALL " + n + " OK");
    }
}
