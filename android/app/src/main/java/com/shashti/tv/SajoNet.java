package com.shashti.tv;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * sajo-fetch1: the launcher's page fetch, in one place.
 * A cold phone needs more than the old 8s/10s budget, so: 20s connect, 25s read, one retry,
 * any 2xx counts as an answer, and every attempt writes one log line with the real code,
 * the byte count and the time it took. Nothing is swallowed silently any more.
 */
public final class SajoNet {

    private SajoNet() { }

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";

    public static String fetch(String url) {
        String html = "";
        if (url == null || url.isEmpty()) return html;
        for (int attempt = 1; attempt <= 2 && html.isEmpty(); attempt++) {
            long t0 = android.os.SystemClock.elapsedRealtime();
            int code = -1;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(25000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
                if (url != null && url.indexOf("youtube.com") >= 0) {
                    c.setRequestProperty("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+000");
                }
                code = c.getResponseCode();
                if (code >= 200 && code < 300) {
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n, tot = 0;
                    while (tot < 1500000 && (n = in.read(b)) > 0) {
                        bo.write(b, 0, n);
                        tot += n;
                    }
                    in.close();
                    html = bo.toString("UTF-8");
                }
            } catch (Exception e) {
                Log.i("sajo-fetch", "ERR " + e + " " + url);
            } finally {
                if (c != null) c.disconnect();
            }
            Log.i("sajo-fetch", "try" + attempt + " code=" + code + " bytes=" + html.length()
                    + " ms=" + (android.os.SystemClock.elapsedRealtime() - t0) + " " + url);
        }
        return html;
    }
}
