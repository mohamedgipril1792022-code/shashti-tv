package com.shashti.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * sajo-sniff: sites like MySeed build the video in JavaScript (an embed server that hands its player an m3u8),
 * so reading the page's HTML finds nothing. This opens the watch page in a hidden WebView, lets its player start
 * (muted, behind everything), and catches the first real video request (m3u8 / mpd / mp4) together with the
 * headers the player sent with it. Our player then plays that same stream through the local proxy.
 */
final class SajoSniff {

    interface Done { void got(String media, Map<String, String> headers, String why, java.util.List<String> subs); }

    private static SajoSniff cur;

    private final Activity act;
    private final ViewGroup parent;
    private final AdBlock ab;
    private final Done cb;
    private final Handler h = new Handler(Looper.getMainLooper());
    private WebView w;
    private boolean done;
    private boolean loaded;
    private String startHost;
    private String mp4;
    private Map<String, String> mp4Hdr;
    /* sajo-pmenu: subtitle files the site's player asked for, for our player's subtitle menu */
    private final java.util.List<String> subs =
            java.util.Collections.synchronizedList(new java.util.ArrayList<String>());
    /* sajo-sniff2: extensionless candidates already probed, so each is checked once */
    private final java.util.Set<String> probed =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /* runs in every frame of the hidden page: keep it silent, and press "play" for it */
    private static final String AUTO_JS =
        "(function(){try{var P=HTMLMediaElement.prototype,op=P.play;P.play=function(){try{this.muted=true;this.volume=0}catch(e){}return op.apply(this,arguments)};}catch(e){}" +
        "var SEL=['.jw-icon-display','.jw-display-icon-container','.vjs-big-play-button','.plyr__control--overlaid','.fp-play','.play-button','.playbtn','.btn-play','#play','.play','[aria-label=\"Play\"]','[aria-label=\"play\"]','button[title*=\"Play\"]'];" +
        "var n=0;function tick(){n++;try{var vs=document.querySelectorAll('video');for(var i=0;i<vs.length;i++){var v=vs[i];v.muted=true;v.volume=0;if(v.paused&&n%2===0){try{var pr=v.play();if(pr&&pr.catch)pr.catch(function(){})}catch(e){}}}" +
        "if(n<=12){for(var j=0;j<SEL.length;j++){var b=document.querySelector(SEL[j]);if(b){try{b.click()}catch(e){}break}}}" +
        /* sajo-sniff2: an ad layer eats real clicks on these pages; ask the player itself */
        "try{if(window.jwplayer){var jw=jwplayer();if(jw&&jw.play&&jw.getState&&jw.getState()!=='playing')jw.play()}}catch(e){}" +
        "try{if(window.videojs&&videojs.getPlayers){var ps=videojs.getPlayers();for(var pk in ps){if(ps[pk]&&ps[pk].paused&&ps[pk].paused())ps[pk].play()}}}catch(e){}" +
        "if(window.top===window&&(n===5||n===11)&&!document.querySelector('video,iframe[src*=\"/vid/\"],iframe[src*=\"/e/\"],iframe[src*=\"embed\"],iframe[src*=\"player\"]')){var as=document.querySelectorAll('a,button,li,div');for(var k=0;k<as.length&&k<3000;k++){var t=(as[k].textContent||'').trim();if(t.length<30&&/(سيرفر|مشاهدة|شاهد|Server|Watch)/i.test(t)){try{as[k].click()}catch(e){}break}}}" +
        "}catch(e){}if(n<30)setTimeout(tick,700)}setTimeout(tick,600)})()";

    private SajoSniff(Activity act, ViewGroup parent, AdBlock ab, Done cb) {
        this.act = act;
        this.parent = parent;
        this.ab = ab;
        this.cb = cb;
    }

    /** must run on the UI thread */
    static void start(Activity act, ViewGroup parent, AdBlock ab, String url, String ua, long timeoutMs, Done cb) {
        stop();
        SajoSniff s = new SajoSniff(act, parent, ab, cb);
        cur = s;
        s.open(url, ua, timeoutMs);
    }

    /** must run on the UI thread */
    static void stop() {
        if (cur != null) { cur.finish(null, null, "cancel", false); cur = null; }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void open(String url, String ua, long timeoutMs) {
        try { startHost = Uri.parse(url).getHost(); } catch (Throwable ignored) { }
        w = new WebView(act);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);              // pop-ups go to onCreateWindow, which refuses them
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setLoadsImagesAutomatically(false);
        if (ua != null && !ua.isEmpty()) s.setUserAgentString(ua);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT))
            WebViewCompat.addDocumentStartJavaScript(w, AUTO_JS, Collections.singleton("*"));
        w.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean user, Message m) { return false; }
            @Override public boolean onJsAlert(WebView v, String u, String msg, android.webkit.JsResult r) { r.cancel(); return true; }
            @Override public boolean onJsConfirm(WebView v, String u, String msg, android.webkit.JsResult r) { r.cancel(); return true; }
        });
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean onRenderProcessGone(WebView gv, android.webkit.RenderProcessGoneDetail gd) { try { android.util.Log.i("sajo-play", "hidden page renderer gone"); } catch (Throwable ignored) { } return true; }   /* sajo-gone: a page that falls over must not close Sajo */
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (!r.isForMainFrame() && ab != null && startHost != null) {
                    try {
                        if (ab.match(u, startHost, MainActivity.typeOf(r)) != null)
                            return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                    } catch (Throwable ignored) { }
                }
                seen(u, r.getRequestHeaders());
                return null;
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                if (!loaded) return false;                    // the site's own redirects while it first loads
                String nh = r.getUrl().getHost();
                boolean same = nh != null && startHost != null && FilterEngine.sameSite(startHost, nh);
                if (!same) Log.i("sajo-play", "sniff block nav " + r.getUrl());
                return !same;                                 // an ad that takes the whole page away
            }
            @Override
            public void onPageFinished(WebView v, String u) {
                loaded = true;
                try { String nh = Uri.parse(u).getHost(); if (nh != null) startHost = nh; } catch (Throwable ignored) { }
                Log.i("sajo-play", "sniff page " + u);
            }
        });
        w.setTranslationX(-5000f);
        parent.addView(w, 0, new FrameLayout.LayoutParams(1280, 720));
        Log.i("sajo-play", "sniff open " + url);
        w.loadUrl(url);
        h.postDelayed(() -> {
            if (done) return;
            if (mp4 != null) finish(mp4, mp4Hdr, "mp4", true);
            else finish(null, null, "مفيش فيديو ظهر في الصفحة", true);
        }, timeoutMs);
    }

    private static boolean isAd(String low) {
        return low.contains("/ads/") || low.contains("vast") || low.contains("preroll") || low.contains("advert")
                || low.contains("doubleclick") || low.contains("googlesyndication") || low.contains("/ad/");
    }

    /* called on a network thread for every request of the hidden page */
    private void seen(String u, Map<String, String> hd) {
        if (done || u == null || !u.startsWith("http")) return;
        String low = u.toLowerCase();
        String path = low;
        int q = path.indexOf('?');
        if (q > 0) path = path.substring(0, q);
        if (isAd(low)) return;
        if (path.endsWith(".vtt") || path.endsWith(".srt")) {   /* sajo-pmenu */
            synchronized (subs) { if (!subs.contains(u) && subs.size() < 6) { subs.add(u); Log.i("sajo-play", "sniff sub " + u); } }
            return;
        }
        final Map<String, String> copy = hd == null ? new HashMap<>() : new HashMap<>(hd);
        if (path.endsWith(".m3u8") || path.endsWith(".mpd") || low.contains(".m3u8?") || low.contains("mpegurl")) {
            Log.i("sajo-play", "sniff got stream " + u);
            final String kind = path.endsWith(".mpd") ? "mpd" : "hls";
            h.post(() -> finish(u, copy, kind, true));
        } else if (path.endsWith(".mp4") || path.endsWith(".webm")) {
            if (mp4 == null) {
                Log.i("sajo-play", "sniff saw file " + u);
                mp4 = u;
                mp4Hdr = copy;
                /* a file: give a stream a moment to show up too (some pages play a short clip first) */
                h.postDelayed(() -> { if (!done && mp4 != null) finish(mp4, mp4Hdr, "mp4", true); }, 2500);
            }
        } else {
            /* sajo-sniff2: the film may stream from an extensionless file-host address
               (d.arabseed.top/<id>) — the old extension filter never saw it, the sniff
               timed out and the site player took over. A request that looks like media
               (a Range header, a known file host, a video-ish path) is probed, and only
               believed when its first bytes really are video. */
            boolean statik = path.matches(".*\\.(js|css|png|jpe?g|gif|webp|svg|ico|woff2?|ttf|json|html?|php|xml|txt)$");
            boolean knownHost = low.contains("arabseed.") || low.contains("frdl.io");
            boolean ranged = false;
            for (String k : copy.keySet()) if (k != null && k.equalsIgnoreCase("Range")) ranged = true;
            boolean videoish = path.contains("/vids/") || path.contains("/video") || path.contains("/stream");
            if (!statik && (knownHost || ranged || videoish)
                    && !low.contains("google") && !low.contains("youtube") && !low.contains("facebook")
                    && probed.size() < 10 && probed.add(u)) {
                Log.i("sajo-play", "sniff candidate " + u);
                new Thread(() -> {
                    if (done || mp4 != null) return;
                    if (SajoPlay.probeMedia(u, copy, null)) {
                        Log.i("sajo-play", "sniff candidate is video " + u);
                        h.post(() -> {
                            if (done || mp4 != null) return;
                            mp4 = u;
                            mp4Hdr = copy;
                            h.postDelayed(() -> { if (!done && mp4 != null) finish(mp4, mp4Hdr, "file", true); }, 800);
                        });
                    }
                }).start();
            }
        }
    }

    private void finish(String media, Map<String, String> hd, String why, boolean report) {
        if (done) return;
        done = true;
        h.removeCallbacksAndMessages(null);
        if (cur == this) cur = null;
        final WebView dead = w;
        w = null;
        if (dead != null) {
            try { dead.stopLoading(); } catch (Throwable ignored) { }
            try { parent.removeView(dead); } catch (Throwable ignored) { }
            try { dead.destroy(); } catch (Throwable ignored) { }
        }
        Log.i("sajo-play", "sniff end " + why + " " + (media == null ? "-" : media));
        if (report && cb != null) {
            java.util.List<String> got;
            synchronized (subs) { got = new java.util.ArrayList<>(subs); }
            try { cb.got(media, hd, why, got); } catch (Throwable t) { Log.i("sajo-play", "sniff cb ERR " + t); }
        }
    }
}
