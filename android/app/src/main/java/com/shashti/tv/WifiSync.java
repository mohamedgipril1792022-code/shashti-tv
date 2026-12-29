package com.shashti.tv;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * sajo-wifi: the phone's side of the sync over the home Wi-Fi: it talks to the TV's own RemoteServer, no account and no cloud.
 * The TV says who it is (/id) before the phone sends it anything, so a stranger's device that happens to have
 * the same address on another network never gets his lists. No Android code here: ci/WifiSyncTest.java
 */
final class WifiSync {
    private WifiSync() { }

    /** a pairing address, as in the TV's QR code: http://192.168.1.5:8765/?k=123456 */
    private static final Pattern PAIR = Pattern.compile("^http://(\\d{1,3}(?:\\.\\d{1,3}){3}):(\\d{2,5})/\\?k=(\\d{6})$");

    static boolean isPair(String url) { return url != null && PAIR.matcher(url).matches(); }

    static String base(String url) { Matcher m = PAIR.matcher(url); return m.matches() ? "http://" + m.group(1) + ":" + m.group(2) : ""; }

    static String pin(String url) { Matcher m = PAIR.matcher(url); return m.matches() ? m.group(3) : ""; }

    static final class Answer { int code; String body = ""; }

    /** code 0 = nobody answered */
    static Answer http(String url, String body, int connectMs, int readMs) {
        Answer a = new Answer();
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection(Proxy.NO_PROXY);
            h.setConnectTimeout(connectMs); h.setReadTimeout(readMs);
            h.setInstanceFollowRedirects(false);
            h.setUseCaches(false);
            if (body != null) {
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                h.setRequestMethod("POST");
                h.setDoOutput(true);
                h.setFixedLengthStreamingMode(b.length);
                h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                OutputStream o = h.getOutputStream();
                o.write(b); o.close();
            }
            int code = h.getResponseCode();
            InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while (in != null && (n = in.read(buf)) > 0 && out.size() < RemoteServer.MAX_BODY) out.write(buf, 0, n);
            a.body = new String(out.toByteArray(), StandardCharsets.UTF_8);
            a.code = code;
        } catch (Exception e) {
            a.code = 0;
        } finally {
            if (h != null) h.disconnect();
        }
        return a;
    }

    /** the pairing address in a TV's answer to the broadcast: SAJO {"port":8765,"pin":"123456",..}; "" = not a Sajo TV */
    static String answer(String s, String ip) {
        if (s == null || !s.startsWith("SAJO")) return "";
        Matcher port = Pattern.compile("\"port\":(\\d+)").matcher(s), pin = Pattern.compile("\"pin\":\"?(\\d+)").matcher(s);
        String u = "http://" + ip + ":" + (port.find() ? port.group(1) : "8765") + "/?k=" + (pin.find() ? pin.group(1) : "");
        return isPair(u) ? u : "";
    }

    static final String OLD = "old";

    /** the TV's own id; "" = nobody there (or not a Sajo TV); OLD = a Sajo TV from before this feature */
    static String id(String base, int connectMs) {
        Answer a = http(base + "/id", null, connectMs, 2500);
        if (a.code == 200 && a.body.startsWith("sajo:") && a.body.length() > 12) return a.body.trim();
        return a.code == 403 && a.body.contains("الرقم غلط") ? OLD : "";
    }
}
