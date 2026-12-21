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
            int n = 0, r;   /* sajo-quals2: one read can bring only a few bytes on a slow server; read until 2 KB */
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            in.close();
            return n > 500;
        } catch (Throwable t) {
            Log.i("sajo-play", "probe ERR " + t + " " + mp4);
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /* sajo-sniff2: newer titles (7 Dogs, الجواهرجي) stream from extensionless file-host
       addresses (d.arabseed.top/<id>, frdl.io/<id>) — no .mp4 in the URL for the regex or
       the sniffer to match, so both missed the film and the site player took over after
       ~10 s. A candidate is now believed only when its first bytes really are video. */
    static boolean probeMedia(String url, java.util.Map<String, String> sess, String referer) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlSafe(url)).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(true);
            applyHeaders(c, url, sess, referer);
            c.setRequestProperty("Range", "bytes=0-2047");
            int code = c.getResponseCode();
            if (code != 200 && code != 206) return false;
            String ct = c.getContentType();
            String low = ct == null ? "" : ct.toLowerCase();
            if (low.startsWith("text/html")) return false;
            InputStream in = c.getInputStream();
            byte[] b = new byte[2048];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            in.close();
            boolean ok = false;
            if (n > 500) {
                String head = new String(b, 0, Math.min(n, 64), "UTF-8");
                if (head.startsWith("#EXTM3U")) ok = true;
                else if (n > 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') ok = true;   /* mp4 */
                else if (n > 4 && (b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45 && (b[2] & 0xFF) == 0xDF && (b[3] & 0xFF) == 0xA3) ok = true;   /* webm/mkv */
                else if (low.startsWith("video/") || low.contains("mpegurl")) ok = true;
                else if (low.startsWith("application/octet-stream") && code == 206) ok = true;
            }
            Log.i("sajo-play", "probeMedia " + ok + " code=" + code + " ct=" + ct + " " + url);
            return ok;
        } catch (Throwable t) {
            Log.i("sajo-play", "probeMedia ERR " + t + " " + url);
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
    /* sajo-pmenu: sidecar subtitles and the other quality files a page offers, kept for the
       player's quality/subtitle menu (the page asks for them through playSubs/playQualities) */
    private static final String SUB_RX = "(https?://[^\"'<>\\s]+\\.(?:vtt|srt)(?:\\?[^\"'<>\\s]*)?)";
    private static final java.util.List<String[]> lastSubs =
            java.util.Collections.synchronizedList(new java.util.ArrayList<String[]>());   /* {url, referer, sessionId} */
    private static final java.util.List<String[]> lastQuals =
            java.util.Collections.synchronizedList(new java.util.ArrayList<String[]>());  /* {url, referer} */

    private static void collectMenu(String html, String referer, String host) {
        if (html == null || html.isEmpty()) return;
        for (String raw : pickAll(html, SUB_RX)) {
            String u = urlSafe(absUrl(raw, host));
            synchronized (lastSubs) {
                boolean seen = false;
                for (String[] s : lastSubs) if (s[0].equals(u)) { seen = true; break; }
                if (!seen && lastSubs.size() < 6) { lastSubs.add(new String[]{u, referer, ""}); Log.i("sajo-play", "sub found " + u); }
            }
        }
        for (String raw : pickAll(html, MP4_RX)) {
            String u = urlSafe(raw);
            synchronized (lastQuals) {
                boolean seen = false;
                for (String[] s : lastQuals) if (s[0].equals(u)) { seen = true; break; }
                if (!seen && lastQuals.size() < 8) lastQuals.add(new String[]{u, referer, String.valueOf(qualityOf(u))});
            }
        }
    }

    private static String subLang(String u) {
        String low = u.toLowerCase();
        if (low.contains("arab") || low.contains("/ar.") || low.contains("_ar") || low.contains("-ar") || low.contains("ara")) return "ar";
        if (low.contains("english") || low.contains("/en.") || low.contains("_en") || low.contains("-en") || low.contains("eng")) return "en";
        return "";
    }

    /** [{u,label,lang}] — subtitle files for the film that is playing, served from the app's own address */
    public static String playSubsJson() {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            synchronized (lastSubs) {
                int n = 0;
                for (String[] s : lastSubs) {
                    String sid = s.length > 2 ? s[2] : "";
                    if (sid == null || sid.isEmpty()) {
                        java.util.Map<String, String> sess = new java.util.HashMap<>();
                        if (s[1] != null && !s[1].isEmpty()) sess.put("Referer", s[1]);
                        synchronized (SESS) { sid = "s" + (++sessSeq); SESS.put(sid, sess); }
                        if (s.length > 2) s[2] = sid;
                    }
                    String lang = subLang(s[0]);
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("u", pageUrl(s[0], sid, false));
                    o.put("lang", lang);
                    o.put("label", "ar".equals(lang) ? "عربي" : "en".equals(lang) ? "English" : "ترجمة " + (++n));
                    a.put(o);
                }
            }
        } catch (Throwable t) { Log.i("sajo-play", "subs json ERR " + t); }
        return a.toString();
    }

    /** [{u,label,h}] — the quality files the page offered, best first, through the local proxy */
    public static String playQualsJson() {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            int port = startProxy();
            java.util.List<String[]> copy;
            synchronized (lastQuals) { copy = new java.util.ArrayList<>(lastQuals); }
            copy.sort((x, y) -> Integer.compare(heightOf(y), heightOf(x)));
            java.util.Set<Integer> seenH = new java.util.HashSet<>();
            for (String[] s : copy) {
                int h = heightOf(s);
                if (h > 0 && !seenH.add(h)) continue;   /* one file per quality */
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("u", "http://127.0.0.1:" + port + "/v?u=" + URLEncoder.encode(s[0], "UTF-8")
                        + "&r=" + URLEncoder.encode(s[1] == null ? "" : s[1], "UTF-8"));
                o.put("h", h);
                o.put("label", h > 0 ? h + "p" : "جودة تانية");
                a.put(o);
                if (a.length() >= 6) break;
            }
        } catch (Throwable t) { Log.i("sajo-play", "quals json ERR " + t); }
        return a.toString();
    }

    private static int heightOf(String[] e) {
        try { if (e.length > 2) { int h = Integer.parseInt(e[2]); if (h > 0) return h; } } catch (Throwable ignored) { }
        return qualityOf(e[0]);
    }

    private static int qualityOf(String u) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(2160|1440|1080|720|576|480|360|240)p?[^0-9]").matcher(u.toLowerCase() + " ");
            if (m.find()) return Integer.parseInt(m.group(1));
        } catch (Throwable ignored) { }
        return 0;
    }

    static boolean isSub(String url) {
        if (url == null) return false;
        String p = url.toLowerCase();
        int q = p.indexOf('?');
        if (q > 0) p = p.substring(0, q);
        return p.endsWith(".vtt") || p.endsWith(".srt");
    }

    /** an .srt file as WebVTT (the only subtitle format a <track> reads) */
    static String toVtt(String body, String url) {
        if (body == null) return "WEBVTT\n\n";
        String b = body.replace("\uFEFF", "").trim();
        if (b.startsWith("WEBVTT")) return b + "\n";
        b = b.replaceAll("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})", "$1.$2");
        return "WEBVTT\n\n" + b + "\n";
    }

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

    /* sajo-sniff2: extensionless file-host links in the page, and the site's /l/<base64>
       wrapped links (the download page wraps d.arabseed.top/<id> that way). Each candidate
       must prove its first bytes are video before it is believed. */
    private static String[] tryCandidates(String html, String referer, String host) {
        java.util.List<String> cands = new java.util.ArrayList<>();
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("/l/([A-Za-z0-9+/=_-]{12,})").matcher(html);
            while (m.find() && cands.size() < 8) {
                try {
                    String dec = new String(android.util.Base64.decode(m.group(1),
                            android.util.Base64.URL_SAFE | android.util.Base64.DEFAULT), "UTF-8").trim();
                    if (dec.startsWith("http") && !cands.contains(dec)) cands.add(dec);
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
        for (String u : pickAll(html, "(https?://(?:[a-z0-9-]+\\.)?(?:arabseed\\.[a-z]+|frdl\\.io)/[^\"'<>\\s]+)")) {
            String v = urlSafe(u);
            if (!cands.contains(v) && cands.size() < 8) cands.add(v);
        }
        for (String u : cands) {
            if (probeMedia(u, null, referer)) {
                Log.i("sajo-play", "resolved candidate " + u);
                return new String[]{u, referer};
            }
            /* a file-host landing page: the direct link may be inside it */
            String h = get(u, referer, 10000, 12000);
            if (!h.isEmpty()) {
                String[] got = tryFiles(pickAll(h, MP4_RX), u, "filehost");
                if (got != null) return got;
            }
        }
        return null;
    }

    private static String[] tryPage(String html, String referer, String host, int depth) {
        if (html == null || html.isEmpty()) return null;
        collectMenu(html, referer, host);   /* sajo-pmenu */
        String[] got = tryFiles(pickAll(html, MP4_RX), referer, depth == 0 ? "page" : ("iframe" + depth));
        if (got != null) return got;
        for (String gw : pickAll(html, GW_RX)) {
            String gwHtml = get(absUrl(gw, host), referer, 15000, 20000);
            if (gwHtml.isEmpty()) { lastErr = "السيرفر مش بترد"; continue; }
            collectMenu(gwHtml, referer, host);   /* sajo-pmenu */
            got = tryFiles(pickAll(gwHtml, MP4_RX), referer, "gateway");
            if (got != null) return got;
            got = tryCandidates(gwHtml, referer, host);   /* sajo-sniff2 */
            if (got != null) return got;
            if (lastErr.isEmpty()) lastErr = "مفيش ملف في السيرفر";
        }
        got = tryCandidates(html, referer, host);   /* sajo-sniff2 */
        if (got != null) return got;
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

    /* sajo-quals: the watch page only carries the default quality (usually 480p) — the
       other qualities are a JS swap inside the page, no links. The download page lists
       every quality as a section («تحميل 1080p» …) with /l/<base64> server links, so the
       qualities for the player's bar are read from there. */
    /* sajo-quals2: MySeed's watch page now switches quality itself: «اضغط هنا لأختيار الجودة»
       posts the film's id and the quality to <site>/get__quality__servers/ and gets back the
       direct server for that quality (/vids.php?t=… -> player-gateway -> the cdn's video.mp4).
       The download page's links lead to file-host pages, not to a file. So each quality the
       watch page lists is asked for the same way, followed to its file, and checked. */
    private static volatile String qualFor = "";   /* the film whose qualities are being gathered */

    private static String postForm(String url, String body, String referer, String origin) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(12000); c.setReadTimeout(15000);
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
            c.setRequestProperty("Referer", referer);
            c.setRequestProperty("Origin", origin);
            OutputStream os = c.getOutputStream(); os.write(body.getBytes("UTF-8")); os.close();
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) { Log.i("sajo-play", "post code=" + code + " " + url); return ""; }
            InputStream in = c.getInputStream(); ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while (bo.size() < 400000 && (n = in.read(b)) > 0) bo.write(b, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } catch (Throwable t) {
            Log.i("sajo-play", "post ERR " + t + " " + url);
            return "";
        } finally { if (c != null) c.disconnect(); }
    }

    private static String rx1(String s, String rx) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(rx).matcher(s);
        return m.find() ? m.group(1) : "";
    }

    static void fetchSiteQualities(String watchUrl) {
        try {
            String host = "https://myseed.sbs";
            try { URL u = new URL(watchUrl); host = u.getProtocol() + "://" + u.getHost(); } catch (Throwable ignored) { }
            String page = get(watchUrl, watchUrl, 12000, 15000);
            if (page.isEmpty() || !watchUrl.equals(qualFor)) return;
            int qs = page.indexOf("qualities__list");
            if (qs < 0) return;
            int qe = page.indexOf("</ul>", qs);
            String block = page.substring(qs, qe > qs ? qe : Math.min(page.length(), qs + 3000));
            String token = rx1(page, "csrf__token['\"]?\\s*:\\s*['\"]([^'\"]+)");
            String pid = rx1(page, "psot_id['\"]?\\s*:\\s*['\"]?(\\d+)");
            if (pid.isEmpty()) pid = rx1(page, "data-post=\"(\\d+)\"");
            String active = rx1(block, "class=\"active\"[^>]*data-quality=\"(\\d+)\"");
            java.util.List<String> qualities = pickAll(block, "data-quality=\"(\\d+)\"");
            Log.i("sajo-play", "site qualities " + qualities + " active=" + active + " pid=" + pid + " tok=" + !token.isEmpty());
            if (token.isEmpty() || pid.isEmpty() || qualities.size() < 2) return;
            /* what already plays is the page's active quality: give its files that height */
            if (!active.isEmpty()) synchronized (lastQuals) {
                for (String[] q : lastQuals) if (heightOf(q) <= 0 && q.length > 2) q[2] = active;
            }
            for (String q : qualities) {
                if (!watchUrl.equals(qualFor)) return;
                if (q.equals(active)) continue;
                String js = postForm(host + "/get__quality__servers/",
                        "post_id=" + URLEncoder.encode(pid, "UTF-8") + "&quality=" + URLEncoder.encode(q, "UTF-8")
                                + "&csrf_token=" + URLEncoder.encode(token, "UTF-8"), watchUrl, host);
                String server = "";
                try { org.json.JSONObject o = new org.json.JSONObject(js); if ("success".equals(o.optString("type"))) server = o.optString("server", ""); } catch (Throwable ignored) { }
                if (server.isEmpty()) { Log.i("sajo-play", "site quality " + q + " none"); continue; }
                String vids = absUrl(server, host);
                String vh = get(vids, watchUrl, 15000, 20000);
                String[] got = null;
                if (!vh.isEmpty()) {
                    for (String gw : pickAll(vh, GW_RX)) {
                        String gwHtml = get(absUrl(gw, host), vids, 15000, 20000);
                        got = tryFiles(pickAll(gwHtml, MP4_RX), vids, "quality" + q);
                        if (got != null) break;
                    }
                    if (got == null) got = tryFiles(pickAll(vh, MP4_RX), vids, "quality" + q);
                }
                if (got == null || !watchUrl.equals(qualFor)) { Log.i("sajo-play", "site quality " + q + " no file"); continue; }
                synchronized (lastQuals) {
                    boolean seen = false;
                    for (String[] e : lastQuals) if (e[0].equals(got[0])) { e[2] = q; seen = true; }
                    if (!seen && lastQuals.size() < 8) lastQuals.add(new String[]{got[0], got[1], q});
                }
                Log.i("sajo-play", "site quality " + q + "p " + got[0]);
            }
        } catch (Throwable t) {
            Log.i("sajo-play", "site qualities ERR " + t);
        }
    }

    static void fetchQualities(String watchUrl) {
        try {
            if (watchUrl == null) return;
            if (watchUrl.toLowerCase().contains("myseed.")) fetchSiteQualities(watchUrl);   /* sajo-quals2 */
            if (!watchUrl.equals(qualFor)) return;
            String low = watchUrl.toLowerCase();
            if (!low.contains("myseed.") && !low.contains("arabseed.")) return;
            String dl = watchUrl.replaceAll("/watch/?$", "/download/");
            if (dl.equals(watchUrl)) return;
            String html = get(dl, watchUrl, 12000, 15000);
            if (html.isEmpty()) return;
            java.util.Map<Integer, String> best = new java.util.TreeMap<>();
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?:تحميل\\s+(2160|1440|1080|720|576|480|360|240)p)|/l/([A-Za-z0-9+/=_-]{12,})")
                    .matcher(html);
            int cur = 0;
            while (m.find()) {
                if (m.group(1) != null) { cur = Integer.parseInt(m.group(1)); continue; }
                if (cur <= 0) continue;
                try {
                    String dec = new String(android.util.Base64.decode(m.group(2),
                            android.util.Base64.URL_SAFE | android.util.Base64.DEFAULT), "UTF-8").trim();
                    if (!dec.startsWith("http")) continue;
                    String have = best.get(cur);
                    /* the direct server first; a file-host landing page only if nothing else */
                    if (have == null || (dec.contains("arabseed.") && !have.contains("arabseed.")))
                        best.put(cur, dec);
                } catch (Throwable ignored) { }
            }
            for (java.util.Map.Entry<Integer, String> e : best.entrySet()) {
                if (!probeMedia(e.getValue(), null, dl)) continue;
                synchronized (lastQuals) {
                    boolean seen = false;
                    for (String[] q : lastQuals) if (q[0].equals(e.getValue())) seen = true;
                    if (!seen && lastQuals.size() < 8)
                        lastQuals.add(new String[]{e.getValue(), dl, String.valueOf(e.getKey())});
                }
                Log.i("sajo-play", "quality " + e.getKey() + "p " + e.getValue());
            }
        } catch (Throwable t) {
            Log.i("sajo-play", "fetchQualities ERR " + t);
        }
    }

    /** returns {mp4, referer} or null, and leaves the reason in lastErr */
    public static String[] resolve(String watchUrl) {
        lastErr = "";
        synchronized (lastSubs) { lastSubs.clear(); }   /* sajo-pmenu: this film's menu only */
        synchronized (lastQuals) { lastQuals.clear(); }
        qualFor = watchUrl == null ? "" : watchUrl;   /* sajo-quals2: a slower lookup for another film adds nothing now */
        if (watchUrl == null || watchUrl.isEmpty()) { lastErr = "الرابط فاضي"; return null; }
        if (watchUrl.toLowerCase().endsWith(".mp4")) return new String[]{urlSafe(watchUrl), watchUrl};   /* sajo-selftest: a direct video file */
        String host = "https://myseed.sbs";   /* sajo-sniff2: the site moved tv -> sbs */
        try { URL u = new URL(watchUrl); host = u.getProtocol() + "://" + u.getHost(); } catch (Throwable ignored) { }
        String page = get(watchUrl, watchUrl, 15000, 20000);
        if (page.isEmpty()) { lastErr = "صفحة الفيلم مش بترد"; Log.i("sajo-play", "FAIL watch " + watchUrl); return null; }
        Log.i("sajo-play", "page mp4=" + pickAll(page, MP4_RX).size() + " iframes=" + pickAll(page, IFRAME_RX).size());
        String[] got = tryPage(page, watchUrl, host, 0);
        if (got != null) {
            /* sajo-quals: fill the bar's quality list in the background, play starts now */
            final String w = watchUrl;
            new Thread(() -> fetchQualities(w)).start();
            return got;
        }
        /* sajo-quals: no playable link on the watch page — the download page's direct
           quality files play just as well; start with the lightest one that is 480p+ */
        fetchQualities(watchUrl);
        synchronized (lastQuals) {
            String[] pick = null;
            for (String[] q : lastQuals) {
                int h = heightOf(q);
                if (h >= 480 && (pick == null || h < heightOf(pick))) pick = q;
            }
            if (pick == null && !lastQuals.isEmpty()) pick = lastQuals.get(0);
            if (pick != null) {
                Log.i("sajo-play", "resolved from download page " + heightOf(pick) + "p");
                return new String[]{pick[0], pick[1]};
            }
        }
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

    /* ---------- sajo-sniff: a stream caught from the site's own player ---------- */

    /** the headers the site's player sent with the stream (Referer, Origin, User-Agent), by a short id in the proxy url */
    private static final java.util.Map<String, java.util.Map<String, String>> SESS =
            java.util.Collections.synchronizedMap(new java.util.HashMap<String, java.util.Map<String, String>>());
    private static int sessSeq = 0;

    private static String hdr(java.util.Map<String, String> m, String k) {
        if (m == null) return null;
        for (java.util.Map.Entry<String, String> e : m.entrySet())
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(k)) return e.getValue();
        return null;
    }

    private static void applyHeaders(HttpURLConnection c, String url, java.util.Map<String, String> sess, String referer) {
        String ua = hdr(sess, "User-Agent");
        c.setRequestProperty("User-Agent", ua != null && !ua.isEmpty() ? ua : UA);
        c.setRequestProperty("Accept", "*/*");
        String ref = hdr(sess, "Referer");
        if (ref == null || ref.isEmpty()) ref = referer;
        if (ref != null && !ref.isEmpty()) c.setRequestProperty("Referer", ref);
        String org = hdr(sess, "Origin");
        if (org != null && !org.isEmpty()) c.setRequestProperty("Origin", org);
        if (sess != null) {
            try {
                String ck = android.webkit.CookieManager.getInstance().getCookie(url);
                if (ck != null && !ck.isEmpty()) c.setRequestProperty("Cookie", ck);
            } catch (Throwable ignored) { }
        }
    }

    /** reads the start of a caught stream with the player's own headers: "" when it answers, else the reason */
    public static String check(String media, java.util.Map<String, String> sess) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlSafe(media)).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(true);
            applyHeaders(c, media, sess, null);
            boolean list = isList(media, null);
            if (!list) c.setRequestProperty("Range", "bytes=0-2047");
            int code = c.getResponseCode();
            Log.i("sajo-play", "check code=" + code + " " + media);
            if (code != 200 && code != 206) return "السيرفر رفض (" + code + ")";
            InputStream in = c.getInputStream();
            byte[] b = new byte[list ? 65536 : 2048];
            int n, tot = 0;
            while (tot < b.length && (n = in.read(b, tot, b.length - tot)) > 0) tot += n;
            in.close();
            String head = new String(b, 0, tot, "UTF-8");
            if (list || head.startsWith("#EXTM3U")) {
                String up = head.toUpperCase();
                if (up.contains("SAMPLE-AES") || up.contains("WIDEVINE") || up.contains("KEYFORMAT=\"COM.")) return "الفيديو محمي";
                if (!head.startsWith("#EXTM3U")) return "الملف مش قايمة فيديو";
                return "";
            }
            return tot > 500 ? "" : "الملف فاضي";
        } catch (Throwable t) {
            Log.i("sajo-play", "check ERR " + t + " " + media);
            return "السيرفر مش بيرد";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** a local url for a stream caught from the page: /m.m3u8?.. for a list (hls), /v?.. for a file */
    public static String playCaptured(String media, java.util.Map<String, String> sess) {
        return playCaptured(media, sess, null);
    }

    /** sajo-pmenu: the same, with the subtitle files the hidden page asked for */
    public static String playCaptured(String media, java.util.Map<String, String> sess, java.util.List<String> subs) {
        int port = startProxy();
        if (port <= 0) return "";
        String id;
        synchronized (SESS) { id = "s" + (++sessSeq); SESS.put(id, sess == null ? new java.util.HashMap<String, String>() : sess); }
        if (subs != null && !subs.isEmpty()) {
            synchronized (lastSubs) {
                for (String u : subs) {
                    boolean seen = false;
                    for (String[] s : lastSubs) if (s[0].equals(u)) { seen = true; break; }
                    if (!seen && lastSubs.size() < 6) lastSubs.add(new String[]{u, "", id});
                }
            }
            Log.i("sajo-play", "subs caught=" + subs.size());
        }
        boolean list = isList(media, null);
        return list ? pageUrl(media, id, true) : localUrl(port, media, id, false);
    }

    private static String localUrl(int port, String media, String sid, boolean list) {
        try {
            return "http://127.0.0.1:" + port + (list ? "/m.m3u8" : "/v") + "?s=" + sid + "&u=" + URLEncoder.encode(media, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    /* a stream list and its pieces are served from the launcher page's own address (the app answers them itself),
       so hls.js reads them as same-site requests with no cross-site or local-network checks in the way */
    static final String HLS_BASE = "https://appassets.androidplatform.net/sajo-hls/";

    private static String pageUrl(String media, String sid, boolean list) {
        try {
            return HLS_BASE + (list ? "m.m3u8" : "v") + "?s=" + sid + "&u=" + URLEncoder.encode(media, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    /** answers /sajo-hls/ requests of the launcher page (called from shouldInterceptRequest, off the UI thread) */
    public static android.webkit.WebResourceResponse intercept(android.net.Uri uri) {
        String u = uri.getQueryParameter("u"), sid = uri.getQueryParameter("s");
        if (u == null || u.isEmpty()) return null;
        if (sid == null) sid = "x";
        java.util.Map<String, String> sess = SESS.get(sid);
        java.util.Map<String, String> rh = new java.util.HashMap<>();
        rh.put("Access-Control-Allow-Origin", "*");
        rh.put("Cache-Control", "no-store");
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlSafe(u)).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(true);
            applyHeaders(c, u, sess, null);
            int code = c.getResponseCode();
            String ct = c.getContentType();
            String path = uri.getPath() == null ? "" : uri.getPath();
            if (code >= 400) {
                Log.i("sajo-play", "hls code=" + code + " " + u);
                c.disconnect();
                return new android.webkit.WebResourceResponse("text/plain", "utf-8", code, "Error", rh, new java.io.ByteArrayInputStream(new byte[0]));
            }
            if (isSub(u)) {   /* sajo-pmenu: a subtitle file, .srt turned into WebVTT for the <track> */
                InputStream lb = c.getInputStream();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] bb = new byte[16384];
                int k;
                while (bo.size() < 4000000 && (k = lb.read(bb)) > 0) bo.write(bb, 0, k);
                lb.close();
                c.disconnect();
                String out = toVtt(bo.toString("UTF-8"), u);
                Log.i("sajo-play", "sub code=" + code + " len=" + out.length() + " " + u);
                return new android.webkit.WebResourceResponse("text/vtt", "utf-8", 200, "OK", rh,
                        new java.io.ByteArrayInputStream(out.getBytes("UTF-8")));
            }
            if (path.endsWith("/m.m3u8") || isList(u, ct)) {
                InputStream lb = c.getInputStream();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] bb = new byte[16384];
                int k;
                while (bo.size() < 4000000 && (k = lb.read(bb)) > 0) bo.write(bb, 0, k);
                lb.close();
                String body = bo.toString("UTF-8");
                String base = c.getURL() != null ? c.getURL().toString() : u;
                c.disconnect();
                String out = body.startsWith("#EXTM3U") ? rewriteList(body, base, sid) : body;
                Log.i("sajo-play", "hls list code=" + code + " lines=" + body.split("\n").length + " " + u);
                return new android.webkit.WebResourceResponse("application/vnd.apple.mpegurl", "utf-8", 200, "OK", rh,
                        new java.io.ByteArrayInputStream(out.getBytes("UTF-8")));
            }
            if (ct == null || ct.isEmpty() || ct.toLowerCase().startsWith("application/octet-stream") || ct.toLowerCase().startsWith("image/")) ct = "video/mp2t";
            int sc = ct.indexOf(';');
            if (sc > 0) ct = ct.substring(0, sc).trim();
            String cl = c.getHeaderField("Content-Length");
            if (cl != null) rh.put("Content-Length", cl);
            if (hlsLogged++ < 3) Log.i("sajo-play", "hls piece code=" + code + " ct=" + ct + " len=" + cl);
            final HttpURLConnection fc = c;
            c = null;
            InputStream body = new java.io.FilterInputStream(fc.getInputStream()) {
                @Override public void close() throws java.io.IOException { try { super.close(); } finally { fc.disconnect(); } }
            };
            return new android.webkit.WebResourceResponse(ct, null, 200, "OK", rh, body);
        } catch (Throwable t) {
            Log.i("sajo-play", "hls ERR " + t + " " + u);
            if (c != null) c.disconnect();
            return new android.webkit.WebResourceResponse("text/plain", "utf-8", 502, "Bad Gateway", rh, new java.io.ByteArrayInputStream(new byte[0]));
        }
    }
    private static int hlsLogged = 0;

    private static boolean isList(String url, String ct) {
        if (ct != null && ct.toLowerCase().contains("mpegurl")) return true;
        if (url == null) return false;
        String p = url.toLowerCase();
        int q = p.indexOf('?');
        if (q > 0) p = p.substring(0, q);
        return p.endsWith(".m3u8") || p.endsWith(".m3u");
    }

    /** every address inside a list goes back through the proxy, made absolute against the list's own address */
    private static String rewriteList(String body, String base, String sid) {
        StringBuilder out = new StringBuilder();
        java.util.regex.Pattern uri = java.util.regex.Pattern.compile("URI=\"([^\"]+)\"");
        for (String line : body.split("\r?\n")) {
            String t = line.trim();
            if (t.isEmpty()) { out.append('\n'); continue; }
            if (t.startsWith("#")) {
                java.util.regex.Matcher m = uri.matcher(t);
                StringBuffer sb = new StringBuffer();
                while (m.find()) {
                    String abs = resolveUrl(base, m.group(1));
                    m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement("URI=\"" + pageUrl(abs, sid, isList(abs, null)) + "\""));
                }
                m.appendTail(sb);
                out.append(sb).append('\n');
            } else {
                String abs = resolveUrl(base, t);
                out.append(pageUrl(abs, sid, isList(abs, null))).append('\n');
            }
        }
        return out.toString();
    }

    private static String resolveUrl(String base, String rel) {
        try { return new URL(new URL(urlSafe(base)), rel.trim()).toString(); }
        catch (Throwable t) { return rel; }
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
            if (first.startsWith("OPTIONS")) {
                write(s.getOutputStream(), "HTTP/1.1 204 No Content\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\nAccess-Control-Allow-Headers: *\r\nContent-Length: 0\r\n\r\n", null);
                return;
            }
            String u = param(path, "u"), r = param(path, "r"), sid = param(path, "s");
            java.util.Map<String, String> sess = sid.isEmpty() ? null : SESS.get(sid);
            if (u.isEmpty()) { write(s.getOutputStream(), "HTTP/1.1 404 Not Found\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: 0\r\n\r\n", null); return; }
            HttpURLConnection c = (HttpURLConnection) new URL(urlSafe(u)).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(true);
            applyHeaders(c, u, sess, r);
            if (!range.isEmpty()) c.setRequestProperty("Range", range);
            int code = c.getResponseCode();
            if (isSub(u) && code < 400) {   /* sajo-pmenu */
                InputStream lb = c.getInputStream();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] bb = new byte[16384];
                int k;
                while (bo.size() < 4000000 && (k = lb.read(bb)) > 0) bo.write(bb, 0, k);
                lb.close();
                c.disconnect();
                byte[] outb = toVtt(bo.toString("UTF-8"), u).getBytes("UTF-8");
                write(s.getOutputStream(), "HTTP/1.1 200 OK\r\nContent-Type: text/vtt; charset=utf-8\r\n"
                        + "Access-Control-Allow-Origin: *\r\nCache-Control: no-store\r\nContent-Length: " + outb.length + "\r\nConnection: close\r\n\r\n", outb);
                return;
            }
            if (path.startsWith("/m.m3u8") || isList(u, c.getContentType())) {
                /* sajo-sniff: a playlist — its addresses are rewritten so every piece comes back through here */
                InputStream lb = code >= 400 ? null : c.getInputStream();
                String body = "";
                if (lb != null) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] bb = new byte[16384];
                    int k;
                    while (bo.size() < 4000000 && (k = lb.read(bb)) > 0) bo.write(bb, 0, k);
                    lb.close();
                    body = bo.toString("UTF-8");
                }
                c.disconnect();
                String base = c.getURL() != null ? c.getURL().toString() : u;
                byte[] outb = (body.startsWith("#EXTM3U") ? rewriteList(body, base, sid.isEmpty() ? "x" : sid) : body).getBytes("UTF-8");
                Log.i("sajo-play", "proxy list code=" + code + " lines=" + body.split("\n").length);
                write(s.getOutputStream(), "HTTP/1.1 " + (code >= 400 ? code + " Error" : "200 OK") + "\r\nContent-Type: application/vnd.apple.mpegurl\r\n"
                        + "Access-Control-Allow-Origin: *\r\nCache-Control: no-store\r\nContent-Length: " + outb.length + "\r\nConnection: close\r\n\r\n", outb);
                return;
            }
            String ct = c.getContentType();   /* sajo-play2: the cdn answers application/octet-stream and <video> refuses it */
            boolean seg = sess != null && !(u.toLowerCase().contains(".mp4") || u.toLowerCase().contains(".webm"));
            if (ct == null || ct.isEmpty() || ct.toLowerCase().startsWith("application/octet-stream")) ct = seg ? "video/mp2t" : "video/mp4";
            if (seg && ct.toLowerCase().startsWith("image/")) ct = "video/mp2t";   /* some hosts dress the pieces up as pictures */
            String cr = c.getHeaderField("Content-Range");
            String cl = c.getHeaderField("Content-Length");
            StringBuilder h = new StringBuilder();
            h.append("HTTP/1.1 ").append(code).append(code == 206 ? " Partial Content" : " OK").append("\r\n");
            h.append("Content-Type: ").append(ct).append("\r\n");
            h.append("Accept-Ranges: bytes\r\n");
            h.append("Access-Control-Allow-Origin: *\r\n");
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

    /* ---------- sajo-dl: downloads kept inside the app, played from it later (files under files/dl) ---------- */
    public interface DlListener { void state(String id, String state, String info); }
    private static volatile boolean dlBusy = false, dlCancel = false;
    private static volatile String dlNowId = "", dlNowTitle = ""; private static volatile int dlNowPct = 0;
    /** sajo-dlstop: what is downloading now ({} when nothing) */
    public static String dlNow() {
        if (!dlBusy) return "{}";
        try { return new org.json.JSONObject().put("id", dlNowId).put("t", dlNowTitle).put("pct", dlNowPct).toString(); } catch (Throwable t) { return "{}"; }
    }
    public static boolean dlStop() { if (!dlBusy) return false; dlCancel = true; return true; }
    private static final class Stopped extends RuntimeException { }
    private static void checkStop() { if (dlCancel) throw new Stopped(); }
    public static File dlDir(android.content.Context c) { File d = new File(c.getFilesDir(), "dl"); if (!d.exists()) d.mkdirs(); return d; }

    /** stream = what our player plays (a /v?.. or /sajo-hls/m.m3u8?.. address, or a plain link); page = its watch page */
    public static boolean downloadStream(final android.content.Context ctx, final String stream, final String page, final String title, final DlListener cb) {
        if (dlBusy) return false;
        dlBusy = true; dlCancel = false;
        final String id = "d" + System.currentTimeMillis();
        dlNowId = id; dlNowTitle = title == null ? "" : title; dlNowPct = 0;
        final DlListener cb0 = cb;
        final DlListener cbx = (i, st, info) -> { if ("prog".equals(st)) { try { dlNowPct = Integer.parseInt(info); } catch (Throwable ignored) { } } cb0.state(i, st, info); };
        new Thread(() -> {
            DlListener cb2 = cbx;
            try {
                String media = stream, sid = null;
                try {
                    android.net.Uri x = android.net.Uri.parse(stream);
                    String qu = x.getQueryParameter("u");
                    if (qu != null && !qu.isEmpty()) { media = qu; sid = x.getQueryParameter("s"); }
                } catch (Throwable ignored) { }
                java.util.Map<String, String> sess = sid == null ? null : SESS.get(sid);
                File dir = dlDir(ctx);
                org.json.JSONObject meta = new org.json.JSONObject();
                meta.put("t", title == null ? "" : title); meta.put("page", page == null ? "" : page); meta.put("at", System.currentTimeMillis());
                if (isList(media, null)) {
                    String r = dlHls(media, sess, page, new File(dir, id), id, cb2);
                    if (!r.isEmpty()) { cb2.state(id, "fail", r); deleteTree(new File(dir, id)); return; }
                    meta.put("hls", true);
                } else {
                    String r = dlFile(media, sess, page, new File(dir, id + ".mp4"), id, cb2);
                    if (!r.isEmpty()) { cb2.state(id, "fail", r); new File(dir, id + ".mp4").delete(); return; }
                    meta.put("hls", false);
                }
                FileOutputStream fo = new FileOutputStream(new File(dir, id + ".json"));
                fo.write(meta.toString().getBytes("UTF-8")); fo.close();
                cb2.state(id, "done", title == null ? "" : title);
            } catch (Stopped st) {
                File dir = dlDir(ctx); deleteTree(new File(dir, id)); new File(dir, id + ".mp4").delete(); new File(dir, id + ".mp4.part").delete();
                Log.i("sajo-dl", "stopped " + id);
                cb2.state(id, "stopped", title == null ? "" : title);
            } catch (Throwable t) {
                Log.i("sajo-dl", "ERR " + t);
                File dir = dlDir(ctx); deleteTree(new File(dir, id)); new File(dir, id + ".mp4.part").delete();
                cb2.state(id, "fail", "حصلت مشكلة وهو بيحمّل");
            } finally { dlBusy = false; dlCancel = false; }
        }).start();
        return true;
    }

    private static HttpURLConnection dlOpen(String u, java.util.Map<String, String> sess, String page) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlSafe(u)).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setInstanceFollowRedirects(true);
        applyHeaders(c, u, sess, page);
        return c;
    }

    private static String dlFile(String u, java.util.Map<String, String> sess, String page, File out, String id, DlListener cb) throws Exception {
        HttpURLConnection c = dlOpen(u, sess, page);
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) { c.disconnect(); Log.i("sajo-dl", "file code=" + code); return "السيرفر رفض التحميل"; }
        long len = c.getContentLengthLong(), tot = 0; int lastPct = -1;
        File part = new File(out.getPath() + ".part");
        InputStream in = c.getInputStream(); FileOutputStream fo = new FileOutputStream(part);
        byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) {
            if (dlCancel) { fo.close(); in.close(); c.disconnect(); part.delete(); throw new Stopped(); }
            fo.write(b, 0, n); tot += n;
            int pct = len > 0 ? (int) (tot * 100 / len) : -1;
            if (pct >= 0 && pct / 10 != lastPct / 10) { lastPct = pct; cb.state(id, "prog", String.valueOf(pct)); }
        }
        fo.close(); in.close(); c.disconnect();
        if (tot < 50000) { part.delete(); return "الملف اللي وصل مش فيديو"; }
        part.renameTo(out);
        Log.i("sajo-dl", "file done bytes=" + tot);
        return "";
    }

    private static String readText(String u, java.util.Map<String, String> sess, String page) throws Exception {
        HttpURLConnection c = dlOpen(u, sess, page);
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) { c.disconnect(); return ""; }
        InputStream in = c.getInputStream(); ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[16384]; int n;
        while (bo.size() < 4000000 && (n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        String base = c.getURL() != null ? c.getURL().toString() : u;
        c.disconnect();
        return base + "\n" + bo.toString("UTF-8");
    }

    /** an HLS list: the best variant, every piece saved, and a local list that points at the saved pieces */
    private static String dlHls(String u, java.util.Map<String, String> sess, String page, File dir, String id, DlListener cb) throws Exception {
        String got = readText(u, sess, page);
        if (got.isEmpty()) return "قايمة الفيديو مش بتفتح";
        String base = got.substring(0, got.indexOf('\n')), body = got.substring(got.indexOf('\n') + 1);
        if (body.contains("#EXT-X-STREAM-INF")) {   /* a master list: the highest bandwidth */
            String best = null; long bw = -1; String[] ls = body.split("\r?\n");
            for (int i = 0; i < ls.length; i++) {
                if (!ls[i].startsWith("#EXT-X-STREAM-INF")) continue;
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("BANDWIDTH=(\\d+)").matcher(ls[i]);
                long b = m.find() ? Long.parseLong(m.group(1)) : 0;
                for (int j = i + 1; j < ls.length; j++) { String t = ls[j].trim(); if (t.isEmpty() || t.startsWith("#")) continue; if (b > bw) { bw = b; best = resolveUrl(base, t); } break; }
            }
            if (best == null) return "قايمة الفيديو فاضية";
            got = readText(best, sess, page);
            if (got.isEmpty()) return "قايمة الفيديو مش بتفتح";
            base = got.substring(0, got.indexOf('\n')); body = got.substring(got.indexOf('\n') + 1);
        }
        if (body.contains("#EXT-X-KEY") && !body.contains("METHOD=NONE")) return "الفيديو ده متشفّر، والتحميل منه مش متاح";
        if (!body.contains("#EXT-X-ENDLIST")) return "ده بث مباشر، مش بيتحمّل";
        dir.mkdirs();
        String[] ls = body.split("\r?\n");
        int total = 0; for (String l : ls) { String t = l.trim(); if (!t.isEmpty() && !t.startsWith("#")) total++; }
        StringBuilder out = new StringBuilder(); int k = 0, lastPct = -1;
        for (String l : ls) {
            String t = l.trim();
            if (t.isEmpty()) continue;
            if (t.startsWith("#EXT-X-MAP")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("URI=\"([^\"]+)\"").matcher(t);
                if (m.find()) { String r = dlPiece(resolveUrl(base, m.group(1)), sess, page, new File(dir, "init.mp4")); if (!r.isEmpty()) return r; t = t.substring(0, m.start(1)) + "init.mp4" + t.substring(m.end(1)); }
                out.append(t).append('\n'); continue;
            }
            if (t.startsWith("#")) { out.append(t).append('\n'); continue; }
            checkStop();
            String name = "p" + k + ".ts";
            String r = null;
            for (int tries = 0; tries < 3; tries++) { r = dlPiece(resolveUrl(base, t), sess, page, new File(dir, name)); if (r.isEmpty()) break; }
            if (!r.isEmpty()) return r;
            out.append(name).append('\n');
            k++;
            int pct = total > 0 ? k * 100 / total : 0;
            if (pct / 5 != lastPct / 5) { lastPct = pct; cb.state(id, "prog", String.valueOf(pct)); }
        }
        FileOutputStream fo = new FileOutputStream(new File(dir, "index.m3u8"));
        fo.write(out.toString().getBytes("UTF-8")); fo.close();
        Log.i("sajo-dl", "hls done pieces=" + k);
        return "";
    }

    private static String dlPiece(String u, java.util.Map<String, String> sess, String page, File out) {
        try {
            HttpURLConnection c = dlOpen(u, sess, page);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) { c.disconnect(); return "السيرفر وقف التحميل في النص"; }
            InputStream in = c.getInputStream(); FileOutputStream fo = new FileOutputStream(out);
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
            fo.close(); in.close(); c.disconnect();
            return "";
        } catch (Throwable t) { return "النت وقف وهو بيحمّل"; }
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteTree(x);
        f.delete();
    }

    /** [{id, t, at, hls, mb}] newest first */
    public static String dlList(android.content.Context ctx) {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            File dir = dlDir(ctx);
            File[] fs = dir.listFiles((d, n) -> n.endsWith(".json"));
            if (fs == null) return "[]";
            java.util.Arrays.sort(fs, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
            for (File f : fs) {
                String id = f.getName().replace(".json", "");
                java.io.FileInputStream in = new java.io.FileInputStream(f); byte[] b = new byte[(int) f.length()]; int r = in.read(b); in.close();
                org.json.JSONObject o = new org.json.JSONObject(new String(b, 0, Math.max(0, r), "UTF-8"));
                File v = o.optBoolean("hls") ? new File(dir, id) : new File(dir, id + ".mp4");
                if (!v.exists()) continue;
                long sz = 0; if (v.isDirectory()) { File[] ps = v.listFiles(); if (ps != null) for (File p : ps) sz += p.length(); } else sz = v.length();
                o.put("id", id); o.put("mb", sz / (1024 * 1024));
                a.put(o);
            }
        } catch (Throwable t) { Log.i("sajo-dl", "list ERR " + t); }
        return a.toString();
    }

    public static boolean dlDelete(android.content.Context ctx, String id) {
        if (id == null || !id.matches("d\\d+")) return false;
        File dir = dlDir(ctx);
        deleteTree(new File(dir, id)); new File(dir, id + ".mp4").delete();
        return new File(dir, id + ".json").delete();
    }

    /** the walk only: does this stream (as our player gets it) really give video bytes? A list is followed to its first piece. */
    public static String probeStream(String stream) {
        try {
            String media = stream, sid = null, ref = null;
            android.net.Uri x = android.net.Uri.parse(stream);
            String qu = x.getQueryParameter("u");
            if (qu != null && !qu.isEmpty()) { media = qu; sid = x.getQueryParameter("s"); ref = x.getQueryParameter("r"); }
            java.util.Map<String, String> sess = sid == null ? null : SESS.get(sid);
            if (!isList(media, null)) return batchBytes(media, sess, ref);
            for (int depth = 0; depth < 3; depth++) {
                String got = readText(media, sess, ref);
                if (got.isEmpty()) return "list-bad";
                String base = got.substring(0, got.indexOf('\n')), body = got.substring(got.indexOf('\n') + 1);
                if (!body.startsWith("#EXTM3U")) return "list-notm3u";
                String first = null;
                for (String l : body.split("\r?\n")) { String t = l.trim(); if (!t.isEmpty() && !t.startsWith("#")) { first = resolveUrl(base, t); break; } }
                if (first == null) return "list-empty";
                if (body.contains("#EXT-X-STREAM-INF")) { media = first; continue; }
                { String r = batchBytes(first, sess, ref); return r.endsWith("-ok") ? "hls-ok" : "hls-piece:" + r; }
            }
            return "list-deep";
        } catch (Throwable t) { return "ERR " + t.getClass().getSimpleName(); }
    }

    /** the walk only: the first 2 KB of a video address, as the player would ask for them */
    private static String batchBytes(String url, java.util.Map<String, String> sess, String ref) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlSafe(url)).openConnection();
            c.setConnectTimeout(10000); c.setReadTimeout(10000); c.setInstanceFollowRedirects(true);
            applyHeaders(c, url, sess, ref);
            c.setRequestProperty("Range", "bytes=0-2047");
            int code = c.getResponseCode();
            if (code != 200 && code != 206) return "code" + code;
            String ct = c.getContentType(); String low = ct == null ? "" : ct.toLowerCase();
            if (low.startsWith("text/html")) return "html";
            InputStream in = c.getInputStream(); byte[] b = new byte[2048]; int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            in.close();
            if (n < 300) return "short" + n;
            boolean mp4 = b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p';
            boolean mkv = (b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45;
            boolean ts = (b[0] & 0xFF) == 0x47;
            if (mp4 || mkv || ts || low.startsWith("video/") || low.contains("octet-stream")) return "file-ok";
            return "notvideo:" + low;
        } catch (Throwable t) { return "ERR " + t.getClass().getSimpleName(); }
        finally { if (c != null) c.disconnect(); }
    }
}
