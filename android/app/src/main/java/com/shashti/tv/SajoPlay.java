package com.shashti.tv;

import android.app.Activity;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;

/**
 * sajo-play1: the site's watch page -> vids.php token -> player-gateway -> cdn mp4 chain, a tiny
 * local proxy that adds the Referer and passes Range through (so a <video> can seek), and a
 * download that walks the same chain again at download time.
 */
public final class SajoPlay {

    private SajoPlay() { }

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";

    private static ServerSocket proxy;
    private static int proxyPort = 0;

    /* ---------- the chain ---------- */

    private static String get(String url, String referer, int connectMs, int readMs) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlSafe(url)).openConnection();
            c.setConnectTimeout(connectMs);
            c.setReadTimeout(readMs);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "*/*");
            c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
            if (referer != null && !referer.isEmpty()) c.setRequestProperty("Referer", referer);
            int code = c.getResponseCode();
            Log.i("sajo-play", "get code=" + code + " " + url);
            if (code < 200 || code >= 300) return "";
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n, tot = 0;
            while (tot < 1500000 && (n = in.read(b)) > 0) { bo.write(b, 0, n); tot += n; }
            in.close();
            return bo.toString("UTF-8");
        } catch (Throwable t) {
            Log.i("sajo-play", "get ERR " + t + " " + url);
            return "";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String pick(String html, String rx) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(rx).matcher(html);
            if (m.find()) return m.group(1).replace("&amp;", "&");
        } catch (Throwable ignored) { }
        return "";
    }

    /** sajo-play3: the reason the last play attempt failed, short and in Arabic for the page. */
    public static volatile String lastErr = "";

    private static java.util.List<String> pickAll(String html, String rx) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(rx).matcher(html);
            while (m.find() && out.size() < 8) {
                String v = m.group(1).replace("&amp;", "&");
                if (!v.isEmpty() && !out.contains(v)) out.add(v);
            }
        } catch (Throwable ignored) { }
        return out;
    }

    /** a quick check that the file really answers with bytes before the page is told about it */
    private static boolean probe(String mp4, String referer) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(mp4).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Referer", referer);
            c.setRequestProperty("Range", "bytes=0-2047");
            int code = c.getResponseCode();
            Log.i("sajo-play", "probe code=" + code + " " + mp4);
            if (code != 200 && code != 206) return false;
            InputStream in = c.getInputStream();
            byte[] b = new byte[2048];
            int n = in.read(b);
            in.close();
            return n > 500;
        } catch (Throwable t) {
            Log.i("sajo-play", "probe ERR " + t + " " + mp4);
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /* sajo-play4: the site now puts the video inside the film page itself, and some file names carry
       spaces (El Kalam Ala Eh Awwel Layla.2026.1080p.mp4). A raw space makes the request fail with 404,
       so every candidate is encoded first, and the iframes are walked one inside the other. */
    private static final String MP4_RX = "(https?://[^\"'<>]+\\.mp4[^\"'<>]*)";
    private static final String GW_RX = "(https?://[^\"'<>\\s]*player-gateway[^\"'<>\\s]*)";
    private static final String IFRAME_RX = "<iframe[^>]+src=\"([^\"]+)\"";

    private static String urlSafe(String u) {
        if (u == null) return "";
        int cut = u.indexOf("#Intent;");
        if (cut > 0) u = u.substring(0, cut);
        return u.trim().replace(" ", "%20").replace("\t", "%20").replace("\n", "").replace("\r", "");
    }

    private static String absUrl(String u, String host) {
        if (u == null) return "";
        u = u.trim();
        if (u.startsWith("//")) return "https:" + u;
        if (u.startsWith("/")) return host + u;
        return u;
    }

    private static String[] tryFiles(java.util.List<String> files, String referer, String label) {
        for (String raw : files) {
            String mp4 = urlSafe(raw);
            if (mp4.isEmpty()) continue;
            if (probe(mp4, referer)) {
                Log.i("sajo-play", "resolved " + label + " " + mp4);
                return new String[]{mp4, referer};
            }
            lastErr = "الملف مش مدعوم";
        }
        return null;
    }

    private static String[] tryPage(String html, String referer, String host, int depth) {
        if (html == null || html.isEmpty()) return null;
        String[] got = tryFiles(pickAll(html, MP4_RX), referer, depth == 0 ? "page" : ("iframe" + depth));
        if (got != null) return got;
        for (String gw : pickAll(html, GW_RX)) {
            String gwHtml = get(absUrl(gw, host), referer, 15000, 20000);
            if (gwHtml.isEmpty()) { lastErr = "السيرفر مش بترد"; continue; }
            got = tryFiles(pickAll(gwHtml, MP4_RX), referer, "gateway");
            if (got != null) return got;
            if (lastErr.isEmpty()) lastErr = "مفيش ملف في السيرفر";
        }
        if (depth < 2) {
            for (String f : pickAll(html, IFRAME_RX)) {
                String u = absUrl(f, host);
                if (u.isEmpty() || u.equals(referer)) continue;
                String h = get(u, referer, 15000, 20000);
                if (h.isEmpty()) { if (lastErr.isEmpty()) lastErr = "سيرفر الفيديو مش بترد"; continue; }
                got = tryPage(h, u, host, depth + 1);
                if (got != null) return got;
            }
        }
        if (depth == 0 && pickAll(html, IFRAME_RX).isEmpty() && lastErr.isEmpty()) lastErr = "مفيش لينك في الصفحة";
        return null;
    }

    /** returns {mp4, referer} or null, and leaves the reason in lastErr */
    public static String[] resolve(String watchUrl) {
        lastErr = "";
        if (watchUrl == null || watchUrl.isEmpty()) { lastErr = "الرابط فاضي"; return null; }
        if (watchUrl.toLowerCase().endsWith(".mp4")) return new String[]{urlSafe(watchUrl), watchUrl};   /* sajo-selftest: a direct video file */
        String host = "https://myseed.tv";
        try { URL u = new URL(watchUrl); host = u.getProtocol() + "://" + u.getHost(); } catch (Throwable ignored) { }
        String page = get(watchUrl, watchUrl, 15000, 20000);
        if (page.isEmpty()) { lastErr = "صفحة الفيلم مش بترد"; Log.i("sajo-play", "FAIL watch " + watchUrl); return null; }
        Log.i("sajo-play", "page mp4=" + pickAll(page, MP4_RX).size() + " iframes=" + pickAll(page, IFRAME_RX).size());
        String[] got = tryPage(page, watchUrl, host, 0);
        if (got != null) return got;
        if (lastErr.isEmpty()) lastErr = "مفيش سيرفر شغال";
        Log.i("sajo-play", "FAIL all " + lastErr + " " + watchUrl);
        return null;
    }

    /** a local url the page can hand to <video>: the proxy adds the Referer and passes Range */
    public static String playUrl(String watchUrl) {
        String[] r = resolve(watchUrl);
        if (r == null) return "";
        int port = startProxy();
        if (port <= 0) return "";
        try {
            return "http://127.0.0.1:" + port + "/v?u=" + URLEncoder.encode(r[0], "UTF-8")
                    + "&r=" + URLEncoder.encode(r[1], "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    /* ---------- the proxy ---------- */

    private static synchronized int startProxy() {
        if (proxy != null && proxyPort > 0) return proxyPort;
        try {
            proxy = new ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"));
            proxyPort = proxy.getLocalPort();
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    while (true) {
                        try {
                            final Socket s = proxy.accept();
                            Thread h = new Thread(new Runnable() {
                                @Override public void run() {
                                    try {
                                        handle(s);
                                    } catch (Throwable ignored) {
                                    } finally {
                                        try { s.close(); } catch (Throwable ignored) { }
                                    }
                                }
                            });
                            h.setDaemon(true);
                            h.start();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
            t.setDaemon(true);
            t.start();
            Log.i("sajo-play", "proxy on " + proxyPort);
            return proxyPort;
        } catch (Throwable t) {
            Log.i("sajo-play", "proxy ERR " + t);
            return 0;
        }
    }

    private static void handle(Socket s) {
        try {
            s.setSoTimeout(8000);
            BufferedInputStream in = new BufferedInputStream(s.getInputStream());
            StringBuilder head = new StringBuilder();
            int ch;
            while ((ch = in.read()) != -1 && head.length() < 8192) {
                head.append((char) ch);
                String hs = head.toString();
                if (hs.endsWith("\r\n\r\n") || hs.endsWith("\n\n")) break;
            }
            String req = head.toString();
            String range = "";
            for (String line : req.split("\r?\n")) {
                if (line.toLowerCase().startsWith("range:")) range = line.substring(6).trim();
            }
            String first = req.split("\r?\n")[0];
            Log.i("sajo-play", "req " + first + " range=" + range);
            String path = first.split(" ").length > 1 ? first.split(" ")[1] : "";
            String u = param(path, "u"), r = param(path, "r");
            if (u.isEmpty()) { write(s.getOutputStream(), "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n", null); return; }
            HttpURLConnection c = (HttpURLConnection) new URL(urlSafe(u)).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "*/*");
            if (!r.isEmpty()) c.setRequestProperty("Referer", r);
            if (!range.isEmpty()) c.setRequestProperty("Range", range);
            int code = c.getResponseCode();
            String ct = c.getContentType();   /* sajo-play2: the cdn answers application/octet-stream and <video> refuses it */
            if (ct == null || ct.isEmpty() || ct.toLowerCase().startsWith("application/octet-stream")) ct = "video/mp4";
            String cr = c.getHeaderField("Content-Range");
            String cl = c.getHeaderField("Content-Length");
            StringBuilder h = new StringBuilder();
            h.append("HTTP/1.1 ").append(code).append(code == 206 ? " Partial Content" : " OK").append("\r\n");
            h.append("Content-Type: ").append(ct).append("\r\n");
            h.append("Accept-Ranges: bytes\r\n");
            if (cr != null) h.append("Content-Range: ").append(cr).append("\r\n");
            if (cl != null) h.append("Content-Length: ").append(cl).append("\r\n");
            h.append("Connection: close\r\n\r\n");
            Log.i("sajo-play", "proxy code=" + code + " range=" + range + " len=" + cl);
            OutputStream out = s.getOutputStream();
            out.write(h.toString().getBytes("UTF-8"));
            InputStream body = c.getInputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = body.read(b)) > 0) out.write(b, 0, n);
            out.flush();
            body.close();
            c.disconnect();
        } catch (Throwable t) {
            Log.i("sajo-play", "proxy ERR " + t);
        }
    }

    private static String param(String path, String key) {
        try {
            int i = path.indexOf(key + "=");
            if (i < 0) return "";
            String v = path.substring(i + key.length() + 1);
            int amp = v.indexOf('&');
            if (amp >= 0) v = v.substring(0, amp);
            return URLDecoder.decode(v, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static void write(OutputStream out, String head, byte[] body) throws Exception {
        out.write(head.getBytes("UTF-8"));
        if (body != null) out.write(body);
        out.flush();
    }

    /* ---------- download ---------- */

    public static void download(final Activity act, final String watchUrl, final String name) {
        new Thread(new Runnable() {
            @Override public void run() {
                String[] r = resolve(watchUrl);
                if (r == null) { Log.i("sajo-play", "download: no link"); return; }
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(urlSafe(r[0])).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(25000);
                    c.setRequestProperty("User-Agent", UA);
                    c.setRequestProperty("Referer", r[1]);
                    int code = c.getResponseCode();
                    if (code < 200 || code >= 300) { Log.i("sajo-play", "download code=" + code); return; }
                    File dir = act.getExternalFilesDir(null);
                    if (dir == null) dir = act.getFilesDir();
                    String safe = (name == null || name.isEmpty()) ? "episode" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
                    if (!safe.toLowerCase().endsWith(".mp4")) safe = safe + ".mp4";
                    File f = new File(dir, safe);
                    InputStream in = c.getInputStream();
                    FileOutputStream fo = new FileOutputStream(f);
                    byte[] b = new byte[32768];
                    long tot = 0, lastLog = 0;
                    int n;
                    while ((n = in.read(b)) > 0) {
                        fo.write(b, 0, n);
                        tot += n;
                        if (tot - lastLog >= 20L * 1024 * 1024) { lastLog = tot; Log.i("sajo-play", "download bytes=" + tot); }
                    }
                    fo.close();
                    in.close();
                    Log.i("sajo-play", "download done bytes=" + tot + " " + f.getAbsolutePath());
                } catch (Throwable t) {
                    Log.i("sajo-play", "download ERR " + t);
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }).start();
    }
}
