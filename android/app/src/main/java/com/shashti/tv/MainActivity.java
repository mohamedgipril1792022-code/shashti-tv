package com.shashti.tv;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import androidx.mediarouter.app.MediaRouteChooserDialog;
import androidx.mediarouter.media.MediaRouteSelector;

import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.cast.MediaInfo;
import com.google.android.gms.cast.MediaLoadOptions;
import com.google.android.gms.cast.MediaMetadata;
import com.google.android.gms.cast.framework.CastContext;
import com.google.android.gms.cast.framework.CastOptions;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.OptionsProvider;
import com.google.android.gms.cast.framework.SessionManagerListener;
import com.google.android.gms.cast.framework.SessionProvider;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * Sajo TV: a launcher page plus a TV-friendly browser.
 * Ads are handled only by the public filter lists (EasyList, EasyPrivacy, uBlock filters, Liste AR) through FilterEngine,
 * the same way Brave and uBlock Origin do — nothing on the pages is clicked, closed or edited by guesswork.
 */
public class MainActivity extends Activity {
    private static final String HOME = "https://appassets.androidplatform.net/assets/index.html";
    /** sajo-selftest: the emulator gate starts the app with -e selftest 1; users never set it. */
    private boolean selftestMode = false;
    private static final int FILE_REQ = 41;

    // ---- عدّاد الإعلانات: شريحة صغيرة بتقول كام إعلان اتمنع على الصفحة دي
    private android.widget.TextView adChip;
    private int adChipN = 0;
    private final Runnable hideAdChip = () -> { if (adChip != null) adChip.setVisibility(View.GONE); };

    // ---- إصلاح الصفحة: زوم ونص ونسخة الموقع لكل دومين، وإخفاء عناصر بيحفظها المستخدم
    private static final String FIX_PREFS = "fixes";
    private static final String DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36";
    private static final String MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    private WebView web;
    private FrameLayout root;
    private interface PlayAns { void a(String u, String why); }
    private volatile int playReq = -1;   /* sajo-sniff: the play request the page still waits for */
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private ValueCallback<Uri[]> fileCallback;
    private WebViewAssetLoader assets;
    private AdBlock adblock;
    private CursorView cursor;
    private android.widget.TextView backBtn, homeBtn;
    private android.widget.LinearLayout navBar;
    private volatile String pageHost = null;   // host of the page on screen (null on the launcher)
    private volatile String pageUrl = null;    // its address (continue watching is kept per page)
    private volatile String pageTitle = "";
    private boolean longPressed = false, backLong = false;
    private long ytBackAt = 0;   // last short BACK on the YouTube TV page (a second press leaves for Sajo)
    private volatile boolean okHeld = false, okLongDone = false;
    private long okDownTime = 0;
    private volatile boolean okUp = true;
    private volatile int okAnswer = 0;          // 0 waiting for the page, 1 it asked, 2 not on a card
    private volatile boolean okUpWaiting = false;
    private int okCode = KeyEvent.KEYCODE_DPAD_CENTER;
    private final Runnable longOkRun = () -> {
        if (okLongDone) return;
        okLongDone = true;
        okAnswer = 0;
        web.evaluateJavascript("window.__sajoLongOk?__sajoLongOk():'none'", rv -> {
            android.util.Log.i("sajo-key", "long ok -> " + rv);
            okHeld = rv != null && rv.contains("asked");
            okAnswer = okHeld ? 1 : 2;
            // OK was already let go while the page was answering: off a card it is an ordinary press
            if (okUp && okUpWaiting) { okUpWaiting = false; okFinish(); }
        });
    };
    /** sajo-cwdel3: what OK held down does once it is let go (only after the page has answered) */
    private void okFinish() {
        final long dt = okDownTime; final int okc = okCode;
        if (okAnswer == 2) { web.dispatchKeyEvent(new KeyEvent(dt, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, okc, 0)); web.dispatchKeyEvent(new KeyEvent(dt, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, okc, 0)); }
        okHeld = false; okLongDone = false;
    }
    private long lastPlayerTap = 0, pressStart = 0, lastToast = 0, lastMediaOk = 0, lastOkUp = 0;
    /** sajo-full: the page whose full screen the user left with Back (no automatic full screen there again) */
    private String autoFsOff = null, autoFsDone = null;
    private String pendingAdd = null;
    private long pageStartAt = 0;   // v1333: how long a page takes from start to finish (shows up in the log)
    private WebView bgTab;
    private String bgUrl = null;
    // a site that moved to a new address: remembered so the launcher can update its tile by itself
    private String launchUrl = null;
    private long launchAt = 0;
    private volatile long lastTapAt = 0;   // last real tap on the page (WebView sometimes reports gesture=false for a clicked window.open)
    private volatile String tapPageUrl = null;   // where the page was when that tap landed: the popunder rescue only fires while the page never moved
    private volatile String lastRescueUrl = null;   // the link the rescue last followed: a hijacked link that re-blocks right away is not retried in a tight loop
    private volatile long lastRescueAt = 0;
    private volatile String pendingRescueUrl = null;   // the rescued link still fighting the hijack: retried while the hidden ad finishes
    private volatile int rescueRetries = 0;
    private volatile String lastUnwrap = null;   // loop guard for the ad-link unwrapper
    private volatile int unwrapCount = 0;
    private volatile String unwrapKey = null, unwrapTarget = null, unwrapWrapper = null;
    private volatile long unwrapAt = 0;
    private boolean launchNoted = false;

    // the hiding rules of the lists, applied in every frame (players included) as soon as a document starts
    private static final String CSS_JS =
        "(function go(n){try{if(!window.Android||!Android.css){if((n|0)<200)setTimeout(function(){go((n|0)+1)},25);return}var c=Android.css(location.hostname);if(!c)return;" +
        "var s=document.createElement('style');s.textContent=c;function put(){(document.head||document.documentElement).appendChild(s)}" +
        "if(document.documentElement)put();document.addEventListener('DOMContentLoaded',put)}catch(e){}})()";

    // sajo-antidetect: لو الموقع عرض رسالة «اقفل مانع الإعلانات» — بنقول للمستخدم منين يقفله للموقع ده بس
    private static final String WALL_JS =
        "(function(){try{if(!window.Android||!Android.wallSeen)return;var t=(document.body&&document.body.innerText||'').slice(0,20000);" +
        "var m=/(عطّل|عطل|اوقف|أوقف|اقفل|إقفل)[^\\n]{0,20}مانع|مانع (الإعلانات|الاعلانات)|مففل|إيقاف سيرفرات المشاهدة|سيرفرات المشاهدة مؤقت|adblock|ad blocker|disable[^\\n]{0,15}ad/i.exec(t);" +
        "if(m)Android.wallSeen(String(m[0]).slice(0,40))}catch(e){}})()";
    /** الموقع اللي قال «اقفل المانع» — مرة واحدة للصفحة */
    private volatile String wallHost = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        freshStartOnce();
        snapFreeOnce();
        android.app.UiModeManager um = (android.app.UiModeManager) getSystemService(UI_MODE_SERVICE);
        isTv = (um != null && um.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION)
                || getPackageManager().hasSystemFeature("android.software.leanback")
                || !getPackageManager().hasSystemFeature("android.hardware.touchscreen");
        // الإيموليتور عنده touchscreen، فبنسمح بتشغيل وضع التلفزيون للتجربة: adb shell setprop debug.shashti.tv 1
        if (!isTv) {
            try {
                Class<?> spc = Class.forName("android.os.SystemProperties");
                Object v = spc.getMethod("get", String.class).invoke(null, "debug.shashti.tv");
                if ("1".equals(v)) { isTv = true; android.util.Log.i("sajo-ui", "isTv forced by debug.shashti.tv"); }
            } catch (Throwable ignored) { }
        }
        /* sajo-typebar: on the box the keyboard slid the whole screen up and hid the search box; now the screen stays put
           (the search box is at the top, above the keyboard) and the page shows what is typed in a bar at the top */
        if (isTv) getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
        root = isTv ? new FrameLayout(this) : new KeepFrame(this);   // phone: see KeepFrame
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        // the page must own the view focus: when it doesn't, the first touch/press hands the focus to it and the page
        // jumps to its first button («＋») instead of acting on the tile that was pressed
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setOnTouchListener((tv, ev) -> { if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) { lastTapAt = System.currentTimeMillis(); tapPageUrl = web.getUrl(); if (!tv.hasFocus()) tv.requestFocus(); } return false; });

        // seeded with his approval (Dec 2): fasselhd.com's backend is dead for everyone (its panel API is gone), the working official flow is faselhd.cc — the launcher's applyRedirects moves his «فاصل hd» tile by itself
        try {
            android.content.SharedPreferences rsp = getSharedPreferences("redirects", MODE_PRIVATE);
            org.json.JSONObject rall = new org.json.JSONObject(rsp.getString("m", "{}"));
            if (!rall.has("https://fasselhd.com")) {
                rall.put("https://fasselhd.com", new org.json.JSONObject().put("to", "https://www.faselhd.cc").put("n", 2));
                rsp.edit().putString("m", rall.toString()).apply();
            }
        } catch (Exception ignored) { }
        buildNavButtons();
        cursor = new CursorView(this);
        cursor.setVisibility(View.GONE);
        root.addView(cursor, new FrameLayout.LayoutParams(-1, -1));
        buildAdChip();
        if (!isTv) { buildPhoneMenuButton(); buildZoomBar(); }   // phone only: the box stays exactly as it was
        if (isTv) {
            // letterbox: كل الـroot جوه إطار بمقاس «مقاس الشاشة» في النص — أي قص من التلفزيون يقع على الحواف الفاضية
            android.util.DisplayMetrics dmL = new android.util.DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(dmL);
            stageW = dmL.widthPixels; stageH = dmL.heightPixels;
            stageOuter = new FrameLayout(this);
            stageBox = new FrameLayout(this);
            stageBox.addView(root, new FrameLayout.LayoutParams(-1, -1));
            stageOuter.addView(stageBox);
            applyStage();
            setContentView(stageOuter);
        } else {
            setContentView(root);
        }
        // the page must already hold the view focus when a press lands: asking for it at ACTION_DOWN
        // cancels that very gesture, so the first press only focuses the page and nothing opens
        web.requestFocus();

        assets = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .addPathHandler("/dl/", new WebViewAssetLoader.InternalStoragePathHandler(this, SajoPlay.dlDir(this)))   /* sajo-dl: downloaded films play from here */
                .build();
        adblock = new AdBlock(this);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(isTv);           // phone: pages at the phone's own width (readable text), not zoomed out
        s.setUseWideViewPort(true);
        // pinch with two fingers to zoom in/out (no +/- buttons on screen)
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true);            // new windows go through onCreateWindow
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setAllowContentAccess(true);
        if (Build.VERSION.SDK_INT >= 21) s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= 21) cm.setAcceptThirdPartyCookies(web, true);
        s.setUserAgentString(s.getUserAgentString().replace("; wv", "").replace(" Version/4.0", ""));
        baseUA = s.getUserAgentString();

        // don't announce the app's package in every request (some video hosts refuse in-app browsers)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST))
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(s, Collections.<String>emptySet());

        web.addJavascriptInterface(new SiteBridge(), "Android");
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, CSS_JS, Collections.singleton("*"));
            WebViewCompat.addDocumentStartJavaScript(web, SK_JS, Collections.singleton("*"));
            // sajo-antidetect: أي فحص «فيه مانع إعلانات؟» يسمع «لأ» — على البوكس كمان، مش بس الموبايل
            String adt = asset("antidetect.js");
            if (adt != null) WebViewCompat.addDocumentStartJavaScript(web, adt, Collections.singleton("*"));
            // sajo-vast: ads inside a film's own player (VAST lists), whatever server they come from: box and phone
            String va = getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("on", true) ? asset("vast.js") : null;
            if (va != null) WebViewCompat.addDocumentStartJavaScript(web, va, Collections.singleton("*"));
            String st = fullMode() ? asset("stealth.js") : null;   // box: only after the user says so (see fullMode)
            // continue watching (progress + resume): every page, box and phone
            String wt = asset("watch.js");
            if (wt != null) WebViewCompat.addDocumentStartJavaScript(web, wt, Collections.singleton("*"));
            // كمّل من مكانك: مكان السكرول في كل صفحة (تلفزيون وموبايل)
            String sc = asset("scroll.js");
            if (sc != null) WebViewCompat.addDocumentStartJavaScript(web, sc, Collections.singleton("*"));
            // sajo-zoom: the picture size, inside every player frame (TV only)
            String zm = isTv ? asset("zoom.js") : null;
            if (zm != null) WebViewCompat.addDocumentStartJavaScript(web, zm, Collections.singleton("*"));
            // YouTube's ad blocking alone, on youtube.com only (the box gets it without the rest)
            if (!fullMode()) {
                String yt = asset("yt.js");
                if (yt != null) WebViewCompat.addDocumentStartJavaScript(web, yt, new java.util.HashSet<>(java.util.Arrays.asList("https://www.youtube.com", "https://m.youtube.com", "https://youtube.com", "https://*.youtube.com")));
            }
            if (st != null) WebViewCompat.addDocumentStartJavaScript(web, st, Collections.singleton("*"));
            // phone: pages that forbid zooming are allowed to zoom (two-finger pinch)
            if (!isTv) WebViewCompat.addDocumentStartJavaScript(web,
                "(function(){function fix(){var m=document.querySelectorAll('meta[name=viewport]');for(var i=0;i<m.length;i++){var c=m[i].getAttribute('content')||'';" +
                "var n=c.replace(/user-scalable\\s*=\\s*(no|0)/ig,'user-scalable=yes').replace(/maximum-scale\\s*=\\s*[0-9.]+/ig,'maximum-scale=5');if(n!==c)m[i].setAttribute('content',n)}}" +
                "try{fix();var mo=new MutationObserver(fix);mo.observe(document.documentElement,{childList:true,subtree:true});document.addEventListener('DOMContentLoaded',function(){fix();setTimeout(function(){mo.disconnect()},3000)})}catch(e){}})()",
                Collections.singleton("*"));
        }

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (r.isForMainFrame() && "appassets.androidplatform.net".equals(r.getUrl().getHost()) && "/assets/index.html".equals(r.getUrl().getPath())) {
                    String home = asset("index.html");   // sajo-key: the launcher gets its key here
                    if (home != null) {
                        WebResourceResponse hr = new WebResourceResponse("text/html", "utf-8", new ByteArrayInputStream(home.replace("@@SAJO_KEY@@", homeKey).getBytes(StandardCharsets.UTF_8)));
                        hr.setResponseHeaders(java.util.Collections.singletonMap("Cache-Control", "no-store"));
                        return hr;
                    }
                }
                WebResourceResponse a = assets.shouldInterceptRequest(r.getUrl());
                if (a != null) return a;
                if (r.getUrl().toString().startsWith(SajoPlay.HLS_BASE)) return SajoPlay.intercept(r.getUrl());   /* sajo-sniff */
                String page = pageHost;
                if (page == null || r.isForMainFrame()) return null;
                String m = adblock.match(r.getUrl().toString(), page, typeOf(r));
                if (m == null) return null;
                // a neutered stand-in (empty ad script, empty VAST...) keeps players that expect the ad code working,
                // and an answer that looks successful keeps anti-adblock checks from noticing
                WebResourceResponse rep = fullMode() ? adblock.resource(m) : null;
                if (rep == null && fullMode()) rep = adblock.resource(stubFor(typeOf(r), r.getUrl().toString()));
                if (rep == null) rep = new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                java.util.Map<String, String> hd = new java.util.HashMap<>();
                String origin = r.getRequestHeaders() == null ? null : r.getRequestHeaders().get("Origin");
                hd.put("Access-Control-Allow-Origin", origin != null ? origin : "*");
                if (origin != null) hd.put("Access-Control-Allow-Credentials", "true");
                hd.put("Cache-Control", "no-store");
                rep.setResponseHeaders(hd);
                return rep;
            }
            // pages that change without loading (YouTube, other one-page sites): keep the address/title current
            @Override
            public void doUpdateVisitedHistory(WebView v, String u, boolean reload) {
                if (u != null && pageHost != null && !u.startsWith("https://appassets.androidplatform.net/")) { pageUrl = u; if (v.getTitle() != null) pageTitle = v.getTitle(); }
            }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
                if (Build.VERSION.SDK_INT >= 23) { logLine("❌ " + e.getDescription() + " ← " + r.getUrl()); if (r.isForMainFrame()) diag("ERR " + e.getErrorCode() + " " + e.getDescription() + " " + r.getUrl()); }
                try { if (r.isForMainFrame() && isYt(Uri.parse(r.getUrl().toString()).getHost())) MainActivity.this.ytChooser(r.getUrl().toString()); } catch (Exception ignored) { }   /* sajo-yt1355 */
            }
            @Override
            public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
                logLine("❌ HTTP " + e.getStatusCode() + " ← " + r.getUrl());
                if (r.isForMainFrame()) diag("HTTP " + e.getStatusCode() + " " + r.getUrl());
                try { if (r.isForMainFrame() && isYt(Uri.parse(r.getUrl().toString()).getHost())) MainActivity.this.ytChooser(r.getUrl().toString()); } catch (Exception ignored) { }   /* sajo-yt1355 */
            }
            @Override
            public void onReceivedSslError(WebView v, android.webkit.SslErrorHandler h, android.net.http.SslError e) {
                logLine("❌ شهادة SSL " + e.getPrimaryError() + " ← " + e.getUrl());
                h.cancel();
            }
            @Override
            public void onPageStarted(WebView v, String u, android.graphics.Bitmap f) {
                pageStartAt = System.currentTimeMillis();
                diag("START " + u);
                zoomForced = false;
                try {
                    android.content.SharedPreferences yp = getSharedPreferences("ytsafe", MODE_PRIVATE);
                    if (u == null || u.startsWith("https://appassets.androidplatform.net/")) yp.edit().remove("lasturl").apply();
                    else yp.edit().putString("lasturl", u).apply();
                    if (u != null && u.contains("youtube.com/tv")) yp.edit().putInt("pending", 1).putLong("pendingat", System.currentTimeMillis()).apply(); else yp.edit().putInt("pending", 0).apply();   /* sajo-yt1354 */
                } catch (Exception ignored) { }
                pageHost = (u == null || u.startsWith("https://appassets.androidplatform.net/")) ? null : Uri.parse(u).getHost();
                wallHost = null;
                pageUrl = pageHost == null ? null : u;
                boxes = new float[0][];
                adblock.clearLog();
                if (stretched) setStretched(false);
                applyZoom();
                if (!isTv) { boolean home = pageHost == null; web.getSettings().setSupportZoom(!home); web.getSettings().setBuiltInZoomControls(!home); }
                updatePhoneButton();
                synchronized (pageLog) { pageLog.clear(); }
            }
            @Override
            public void onPageFinished(WebView v, String u) {
            /* sajo-p1348: came from the continue row - try to start the episode by itself, once, without touching any ad */
            if (playOnceAt > 0 && System.currentTimeMillis() - playOnceAt < 25000 && u != null && !u.contains("appassets")) {
                playOnceAt = 0;
                try { v.evaluateJavascript(PO_JS, null); } catch (Exception ignored) { }
            }
                diag("DONE " + u + " in " + (pageStartAt == 0 ? 0 : (System.currentTimeMillis() - pageStartAt)) + "ms");
                if (isSelftest() && u != null && !u.contains("appassets")) { final String du = u; v.postDelayed(() -> android.util.Log.i("sajo-ad", "page " + du + " blocked=" + adblock.count() + " " + adblock.blockedHosts()), 6000); }   /* the walk reads what was blocked */
                try { if (pageHost != null && isYt(pageHost)) MainActivity.this.ytWebPlayStart(); } catch (Exception ignored) { }   /* sajo-yt1360 */
                try { if (u != null && u.contains("youtube.com/tv")) getSharedPreferences("ytsafe", MODE_PRIVATE).edit().putInt("pending", 0).apply(); } catch (Exception ignored) { }
                try {
                    // v1334: the page fits itself, without any key press, and keeps fitting while it settles
                    for (int ft : new int[]{250, 800, 1600, 3000, 5500}) web.postDelayed(MainActivity.this::fitPage, ft);
                } catch (Exception ignored) { }
                if (isTv) v.postDelayed(() -> uiDiag("loaded"), 1500);
                if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) && pageHost != null) { v.evaluateJavascript(CSS_JS, null); v.evaluateJavascript(SK_JS, null); ensureStealth(null);  String wt = asset("watch.js"); if (wt != null) v.evaluateJavascript(wt, null); String adt2 = asset("antidetect.js"); if (adt2 != null) v.evaluateJavascript(adt2, null); }
                if (isTv) v.postDelayed(MainActivity.this::refreshBoxes, 600);
                if (pageHost != null) {   /* sajo-antidetect */
                    v.postDelayed(() -> { try { v.evaluateJavascript(WALL_JS, null); } catch (Exception ignored) { } }, 2500);
                    v.postDelayed(() -> { try { v.evaluateJavascript(WALL_JS, null); } catch (Exception ignored) { } }, 6500);
                }
                if (!v.hasFocus() && customView == null) v.requestFocus();
                if (ytTvPage() && cursor != null) cursor.setVisibility(View.GONE);   // no mouse arrow over the YouTube TV page
                if (pageHost != null) noteRedirect(u);
                if (unwrapTarget != null && unwrapWrapper != null && System.currentTimeMillis() - unwrapAt < 12000) {
                    // the unwrapped page bounced to the site's front page: it needs its own gate (cimanow). Remember, and go through the gate
                    try {
                        Uri tu = Uri.parse(unwrapTarget), cu = Uri.parse(u);
                        String cp = cu.getPath() == null ? "" : cu.getPath(), tp = tu.getPath() == null ? "" : tu.getPath();
                        if (cu.getHost() != null && cu.getHost().equals(tu.getHost()) && (cp.isEmpty() || cp.equals("/")) && tp.length() > 1) {
                            getSharedPreferences("adlearn", MODE_PRIVATE).edit().putInt(unwrapKey + "|bad", 1).apply();
                            diag("UNWRAP-BOUNCE " + unwrapKey);
                            String w = unwrapWrapper; unwrapTarget = null; unwrapWrapper = null;
                            v.loadUrl(w);
                        } else if (!u.equals(unwrapTarget) || System.currentTimeMillis() - unwrapAt > 6000) { unwrapTarget = null; }
                    } catch (Exception ignored) { }
                }
                showAdChip();   // كام إعلان اتمنع على الصفحة دي
                if (pageHost != null) { pageUrl = u; pageTitle = v.getTitle() == null ? "" : v.getTitle(); rescueRetries = 0; pendingRescueUrl = null; }   // the remote's box map: TV only
                if (pageHost != null) { final String mu = u; v.postDelayed(() -> readMeta(v, mu), 1500); }   // sajo-cwtitle
                updatePhoneButton();
                if (pendingAdd != null && atHome()) {
                    final String js = pendingAdd;
                    pendingAdd = null;
                    v.postDelayed(() -> v.evaluateJavascript(js, null), 300);
                }
            }
            @Override
            public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
                diag("RENDERER GONE crash=" + d.didCrash());
                Toast.makeText(MainActivity.this, "⚠ الموقع وقّع المتصفح — برجّعك للرئيسية", Toast.LENGTH_LONG).show();
                finish(); startActivity(getIntent());
                return true;
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String sc = r.getUrl().getScheme();
                if (r.hasGesture()) lastTapAt = System.currentTimeMillis();
                if (r.isForMainFrame()) diag("OVERRIDE " + r.getUrl() + " g=" + r.hasGesture());
                if (r.isForMainFrame() && pageHost == null && tryYoutubeApp(r.getUrl().toString())) return true;
                // frames built from about:/data:/blob: (many players) must load; only app links (intent://, market://) on the page itself stop
                if (sc == null || sc.equals("about") || sc.equals("data") || sc.equals("blob") || sc.equals("javascript")) return false;
                if (!"http".equals(sc) && !"https".equals(sc)) { logLine("⛔ رابط تطبيق: " + r.getUrl()); return r.isForMainFrame() || r.hasGesture(); }
                // box: YouTube opens in its TV interface (made for the remote, full-screen video)
                if (r.isForMainFrame()) trackLaunch(r);
                if (r.isForMainFrame()) applyFixUA(r.getUrl().toString());
                if (r.isForMainFrame() && pageHost != null && !isYt(pageHost)
                        && isYt(Uri.parse(r.getUrl().toString()).getHost())) {
                    diag("BLOCK yt hijack <- " + pageHost + " " + r.getUrl());
                    return true;
                }
                if (r.isForMainFrame() && ytRoute(v, r.getUrl().toString())) return true;
                // a page that jumps to a listed ad page (a popup-ad listed in the filter lists)
                if (pageHost != null && r.isForMainFrame() && adblock.shouldBlock(r.getUrl().toString(), pageHost, FilterEngine.POPUP)) {
                    // the hijack link often carries the real page inside it (sayyarh.com/late1501?url=<base64 of the
                    // krmzy episode URL, seen on his diag log): unwrap it and go straight there, no ad, no toast
                    String un = unwrapAdLink(r.getUrl().toString());
                    if (un != null) {
                        long un2 = System.currentTimeMillis();
                        unwrapCount = (un.equals(lastUnwrap) && un2 - unwrapAt < 5000) ? unwrapCount + 1 : 0;
                        lastUnwrap = un; unwrapAt = un2;
                        String cur0 = web.getUrl();
                        if (unwrapCount <= 2 && (cur0 == null || !cur0.equals(un))) { diag("UNWRAP " + un); web.loadUrl(un); return true; }
                    }
                    // a hard block alone starves the hijack: krmzy holds the episode link (server redirect) until the ad
                    // loads once, so every retry is hijacked again and the page never moves. Let the ad finish hidden,
                    // follow the tapped link, and keep retrying the link while the hidden ad completes.
                    park(r.getUrl().toString(), true);
                    long now = System.currentTimeMillis();
                    if (pendingRescueUrl != null && now - lastRescueAt < 8000) {
                        // the rescue itself is still being hijacked: the hidden ad has not finished yet
                        if (rescueRetries < 3) {
                            rescueRetries++;
                            final String ru = pendingRescueUrl;
                            web.postDelayed(() -> {
                                String cur2 = web.getUrl();
                                if (pageHost != null && !atHome() && (cur2 == null || !cur2.equals(ru))) { lastRescueAt = System.currentTimeMillis(); web.loadUrl(ru); }
                            }, 3500);
                        } else { pendingRescueUrl = null; rescueRetries = 0; blockedToast("صفحة", r.getUrl().toString()); }
                    } else {
                        rescueRetries = 0;
                        rescueTap(r.getUrl().toString());
                    }
                    return true;
                }
                // a jump to another site after a tap (popunder ads ride the first tap): keep this page, open it behind like a popup.
                // silent redirects (a site that moved to a new domain) still go through — noteRedirect tracks those moves
                if (pageHost != null && r.isForMainFrame()) {
                    String host = r.getUrl().getHost();
                    if (host != null && !FilterEngine.sameSite(pageHost, host) && getSharedPreferences("adlearn", MODE_PRIVATE).contains(pageHost + ">" + host + "|bad")) return false;   // a gate this site needs
                    if (host != null) for (String k : getSharedPreferences("adlearn", MODE_PRIVATE).getAll().keySet()) if (k.endsWith(">" + pageHost + "|bad")) return false;   // leaving the gate: on to the site
                    if (host != null && !FilterEngine.sameSite(pageHost, host) && learnedUnwrap(r.getUrl().toString(), host, r.hasGesture())) return true;
                    boolean siteMove = (Build.VERSION.SDK_INT >= 24 && r.isRedirect())
                            || (!r.hasGesture() && System.currentTimeMillis() - launchAt < 8000);
                    if (host != null && !siteMove && !FilterEngine.sameSite(pageHost, host) && !navAllowed(host)) {
                        newWindow(r.getUrl().toString(), r.hasGesture());
                        return true;
                    }
                }
                return false;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView v, String t) { if (pageHost != null && t != null) pageTitle = t; }
            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage m) {
                if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR)
                    logLine("⚠ " + m.message() + " (" + Uri.parse(String.valueOf(m.sourceId())).getHost() + ")");
                return true;
            }
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (customView != null) { cb.onCustomViewHidden(); return; }
                customView = view; customCallback = cb;
                root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                web.setVisibility(View.GONE);
                view.requestFocus();
                // the mouse stays on top of the full-screen player and jumps between its buttons
                if (isTv) { cursor.setVisibility(View.VISIBLE); cursor.bringToFront(); }
                else {
                    // phone: turn to landscape and hide the bars while the video is full screen
                    setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
                updatePhoneButton();
                if (mediaBar != null) mediaBar.bringToFront();
                setStretched(true);
                autoCloseAds();
            }
            @Override
            public void onHideCustomView() { exitFullscreen(); }

            @Override
            public boolean onCreateWindow(WebView view, boolean dialog, boolean gesture, Message msg) {
                WebView tmp = new WebView(MainActivity.this);
                final boolean[] done = {false};
                tmp.setWebViewClient(new WebViewClient() {
                    @Override public boolean onRenderProcessGone(WebView gv, android.webkit.RenderProcessGoneDetail gd) { try { android.util.Log.i("sajo-play", "hidden page renderer gone"); } catch (Throwable ignored) { } return true; }   /* sajo-gone: a page that falls over must not close Sajo */
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView t, WebResourceRequest r) {
                        if (!done[0]) { done[0] = true; newWindow(r.getUrl().toString(), gesture); }
                        return true;
                    }
                    @Override
                    public void onPageStarted(WebView t, String u, android.graphics.Bitmap f) {
                        if (!done[0] && u != null && u.startsWith("http")) { done[0] = true; t.stopLoading(); newWindow(u, gesture); }
                    }
                });
                ((WebView.WebViewTransport) msg.obj).setWebView(tmp);
                msg.sendToTarget();
                return true;
            }

            /* sajo-maint: a box a page pops up (alert) goes in the log with its site; a "the site is under
               maintenance" box is not left on screen: one short line says which server said it */
            @Override
            public boolean onJsAlert(WebView v, String url, String msg, android.webkit.JsResult res) {
                String h = "";
                try { h = Uri.parse(url).getHost(); } catch (Exception ignored) { }
                diag("ALERT " + h + " " + msg);
                if (isMaint(msg)) {
                    res.confirm();
                    final String hh = h == null ? "" : h;
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "السيرفر ده (" + hh + ") بيقول إنه في صيانة — جرّب سيرفر تاني", Toast.LENGTH_LONG).show());
                    return true;
                }
                return false;
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try { startActivityForResult(p.createIntent(), FILE_REQ); }
                catch (Exception e) { fileCallback = null; Toast.makeText(MainActivity.this, "مفيش مدير ملفات على الجهاز", Toast.LENGTH_LONG).show(); return false; }
                return true;
            }
        });

        try {
            /* sajo-yt1356: الجهاز كان متسجل عليه ytmode=1 (ساجو بس) فالتطبيق المنصّب عمره ما اتجرب */
            android.content.SharedPreferences yp0 = getSharedPreferences("adblock", MODE_PRIVATE);
            if (!yp0.getBoolean("ytdef2", false)) {
                int oldm = yp0.getInt("ytmode", 0);
                yp0.edit().putInt("ytmode", 1).putBoolean("ytdef2", true).apply();
                diag("YT ytmode=web (كان " + oldm + ")");   /* sajo-yt1360 */
            }
            /* sajo-ytsajo: he wants YouTube inside Sajo again, without the ads of YouTube's own app (set once) */
            if (!yp0.getBoolean("ytdef3", false)) {
                yp0.edit().putInt("ytmode", 3).putBoolean("ytdef3", true).apply();
                diag("YT ytmode=sajo (first run of 1547)");
            }
            diag("CW boot app=" + watchAll().length());
            recH.postDelayed(recTick, 5000);   /* sajo-yt1357 */
        } catch (Exception ignored) { }
        diag("onCreate restored=" + (b != null));
        if (b != null) { web.restoreState(b); }
        else {
            android.content.SharedPreferences yp = getSharedPreferences("ytsafe", MODE_PRIVATE);
            String lastNow = yp.getString("lasturl", ""); boolean wasTv = lastNow != null && lastNow.contains("youtube.com/tv"); long pendAt = yp.getLong("pendingat", 0L); boolean pendFresh = pendAt > 0 && System.currentTimeMillis() - pendAt < 180000L; if (yp.getInt("pending", 0) == 1 && wasTv && pendFresh) {   /* sajo-yt1354 */
                yp.edit().putInt("pending", 0).putInt("tvcrash", 1).putLong("tvcrashat", System.currentTimeMillis()).apply();   /* sajo-yt1354 */
                diag("YT tv page killed the app -> lighter site");
                Toast.makeText(this, "\u0635\u0641\u062d\u0629 \u064a\u0648\u062a\u064a\u0648\u0628 TV \u0628\u062a\u0646\u0647\u0651\u062c \u0627\u0644\u062c\u0647\u0627\u0632 \u062f\u0647 \u2014 \u0641\u062a\u062d\u062a \u0627\u0644\u0646\u0633\u062e\u0629 \u0627\u0644\u0623\u062e\u0641", Toast.LENGTH_LONG).show();
                web.loadUrl("https://m.youtube.com/");
            } else {
                if (yp.getInt("pending", 0) == 1) yp.edit().putInt("pending", 0).apply();   /* sajo-yt1354: the app just took a while, not a crash */
                String last = yp.getString("lasturl", "");
                boolean lastOk = last != null && last.startsWith("http") && !isYt(Uri.parse(last).getHost());
                if (lastOk) { diag("restore last " + last); web.loadUrl(last); }
                else { diag("restore skipped -> home"); web.loadUrl(HOME); }
            }
        }
        try {   // v1332: a redirect record pointing at YouTube poisoned the «أكوام» tile — drop them once
            android.content.SharedPreferences rp = getSharedPreferences("redirects", MODE_PRIVATE);
            if (!rp.getBoolean("ytclean1", false)) {
                org.json.JSONObject all = new org.json.JSONObject(rp.getString("m", "{}"));
                java.util.ArrayList<String> kill = new java.util.ArrayList<>();
                java.util.Iterator<String> it = all.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    org.json.JSONObject e = all.optJSONObject(k);
                    String th = e == null ? null : Uri.parse(e.optString("to", "")).getHost();
                    if (th != null && isYt(th)) kill.add(k);
                }
                for (String k : kill) all.remove(k);
                rp.edit().putString("m", all.toString()).putBoolean("ytclean1", true).apply();
                if (!kill.isEmpty()) diag("yt redirects purged " + kill.size());
            }
        } catch (Exception ignored) { }
        getSharedPreferences("upd", MODE_PRIVATE).edit().putLong("last", 0).apply();
        try { web.postDelayed(MainActivity.this::fetchMissingPosters, 3500); } catch (Exception ignored) { }
        try { web.postDelayed(MainActivity.this::dumpYtPackages, 1500); } catch (Exception ignored) { }
        web.postDelayed(() -> Updater.check(this, false), 4000);
    }

    /** v186: smart TVs that came up with the arrows jumping tile to tile get the free mouse once (the box already has it off, so it does not change).
     *  Still switchable from the site menu afterwards. */
    private void snapFreeOnce() {
        android.content.SharedPreferences p = getSharedPreferences("adblock", MODE_PRIVATE);
        if (p.getBoolean("snapfree186", false)) return;
        p.edit().putBoolean("snapfree186", true).putBoolean("snap", false).apply();
    }

    /** Version 55 starts the ad blocking from scratch: forget every per-site setting from earlier versions. */
    private void freshStartOnce() {
        android.content.SharedPreferences p = getSharedPreferences("adblock", MODE_PRIVATE);
        if (p.getBoolean("fresh55", false)) return;
        boolean snap = p.getBoolean("snap", true);
        p.edit().clear().putBoolean("snap", snap).putBoolean("fresh55", true).apply();
        new File(getFilesDir(), "hosts.txt").delete();
    }

    /** Resource type for the filter rules (WebView does not tell it, so it is worked out from the request). */
    static int typeOf(WebResourceRequest r) {
        Map<String, String> h = r.getRequestHeaders();
        String accept = h == null ? null : h.get("Accept");
        if (accept != null && accept.contains("text/html")) return FilterEngine.SUBDOCUMENT;
        String path = r.getUrl().getPath();
        path = path == null ? "" : path.toLowerCase();
        if (path.endsWith(".js") || path.endsWith(".mjs")) return FilterEngine.SCRIPT;
        if (path.endsWith(".css")) return FilterEngine.STYLESHEET;
        if (path.matches(".*\\.(png|jpe?g|gif|webp|svg|ico|bmp|avif)$")) return FilterEngine.IMAGE;
        if (path.matches(".*\\.(woff2?|ttf|otf|eot)$")) return FilterEngine.FONT;
        if (path.matches(".*\\.(mp4|m3u8|ts|webm|mp3|m4a|m4s|mpd|aac)$")) return FilterEngine.MEDIA;
        if (accept != null) {
            if (accept.startsWith("image/")) return FilterEngine.IMAGE;
            if (accept.startsWith("text/css")) return FilterEngine.STYLESHEET;
        }
        if (h != null && "XMLHttpRequest".equals(h.get("X-Requested-With"))) return FilterEngine.XHR;
        return FilterEngine.OTHER;
    }

    /** A new window (target=_blank / window.open). */
    private void newWindow(String url, boolean gesture) {
        if (atHome() && tryYoutubeApp(url)) return;
        diag("NEWWINDOW " + url + " g=" + gesture + " home=" + atHome());
        // يوتيوب من نافذة جديدة لازم يعدّي على نفس تبديل الـUA والتحويل لـ/tv، مش تحميل مباشر
        if (isYt(Uri.parse(url).getHost()) && ytRoute(web, url)) { diag("NEWWINDOW-YT " + url); return; }
        if (atHome()) { web.loadUrl(url); return; }                                 // tiles of the launcher
        String host = Uri.parse(url).getHost();
        if (host != null && pageHost != null && !FilterEngine.sameSite(pageHost, host) && learnedUnwrap(url, host, gesture)) return;
        if (adblock.shouldBlock(url, pageHost, FilterEngine.POPUP)) { blockedToast("قائمة", url); rescueTap(null); return; }  // listed popup ad
        // WebView sometimes reports gesture=false for a window.open fired inside a real tap handler
        // (krmzy opens the episode like that while the ad takes the page); a tap in the last 3s counts as a click
        if (!gesture && System.currentTimeMillis() - lastTapAt > 3000) { blockedToast("بدون-ضغطة", url); return; }   // opened without a click
        // only on ysscores.com (match site): a clicked new-window link opens in front; YouTube goes to the chosen player
        if (pageHost != null && pageHost.toLowerCase().endsWith("ysscores.com")) {
            if (isYt(host) && tryYoutubeApp(url)) return;
            web.loadUrl(url); return;
        }
        if (FilterEngine.sameSite(pageHost, host) || navAllowed(host)) { web.loadUrl(url); return; }   // same site or a known chain/player domain: open here
        // another site after a click: keep the page you are on, open it quietly behind (Menu can show it)
        park(url, false);
    }

    /** Loads a page in the hidden background tab. quiet=true is for blocked ad pages that must load once so the
        hijack releases: it is not added to the Menu list and never replaces a real parked page. */
    private void park(String url, boolean quiet) {
        if (quiet && bgUrl != null) return;
        if (!quiet) bgUrl = url;
        if (bgTab == null) {
            bgTab = new WebView(this);
            WebSettings bs = bgTab.getSettings();
            bs.setJavaScriptEnabled(true);
            bs.setDomStorageEnabled(true);
            bs.setMediaPlaybackRequiresUserGesture(true);
            bs.setSupportMultipleWindows(true);
            bgTab.setWebChromeClient(new WebChromeClient());
            bgTab.setWebViewClient(new WebViewClient() {
                @Override public boolean onRenderProcessGone(WebView gv, android.webkit.RenderProcessGoneDetail gd) { try { android.util.Log.i("sajo-play", "hidden page renderer gone"); } catch (Throwable ignored) { } return true; }   /* sajo-gone: a page that falls over must not close Sajo */
                @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                    String sc = r.getUrl().getScheme();
                    return !"http".equals(sc) && !"https".equals(sc);
                }
                @Override public void onPageStarted(WebView v, String u, android.graphics.Bitmap f) {
                    // a parked page that finds its way back to the site on screen (link redirectors like /loadon/?link=...)
                    // comes to the front instead of staying hidden
                    if (u != null && u.startsWith("http") && pageHost != null) {
                        String h = Uri.parse(u).getHost();
                        if (h != null && FilterEngine.sameSite(pageHost, h) && !u.equals(web.getUrl())) {
                            v.stopLoading();
                            bgUrl = null;
                            web.loadUrl(u);
                        }
                    }
                }
            });
            bgTab.setAlpha(0f);
            root.addView(bgTab, 0, new FrameLayout.LayoutParams(1, 1));
        }
        bgTab.loadUrl(url);
        if (!quiet) { String host = Uri.parse(url).getHost(); toast("📑 خلفية: " + (host != null ? host : url)); }
    }

    /** Ad links that carry the real page as a parameter: sayyarh.com/late1501?url=<base64 of the krmzy URL>.
        Returns the real same-site page, or null when the link carries nothing usable (a normal block then applies). */
    /** the learning ad guard: a link that carries the real same-site page inside it (a wrapper the filter lists do not know)
        is unwrapped, and its host is remembered as a hijacker: next time the page jumps to it, the tap is rescued without waiting.
        Only a proven wrapper is learned, so an ordinary link to another site is never taken for an ad. */
    private boolean learnedUnwrap(String url, String host, boolean gesture) {
        try {
            android.content.SharedPreferences lp = getSharedPreferences("adlearn", MODE_PRIVATE);
            String key = pageHost + ">" + host;
            if (lp.contains(key + "|bad")) return false;   // this wrapper is a gate the site needs (cimanow): let it run
            String un = unwrapAdLink(url);
            if (un != null) {
                long t = System.currentTimeMillis();
                unwrapCount = (un.equals(lastUnwrap) && t - unwrapAt < 5000) ? unwrapCount + 1 : 0;
                lastUnwrap = un; unwrapAt = t;
                String cur = web.getUrl();
                if (unwrapCount > 2 || (cur != null && cur.equals(un))) return false;
                if (!lp.contains(key)) { lp.edit().putInt(key, 1).apply(); diag("LEARNED " + key); }
                else lp.edit().putInt(key, lp.getInt(key, 1) + 1).apply();
                diag("UNWRAP " + un);
                unwrapKey = key; unwrapTarget = un; unwrapWrapper = url;
                // some sites only open the page when it comes from their own gate: say where we came from
                java.util.HashMap<String, String> hd = new java.util.HashMap<>();
                hd.put("Referer", "https://" + host + "/");
                web.loadUrl(un, hd);
                return true;
            }
            if (lp.contains(key) && gesture) {   // a host that wrapped before and now gives nothing to unwrap: block it and let the tap through
                diag("LEARNED-BLOCK " + key);
                blockedToast("متعلَّمة", url);
                rescueTap(url);
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private String unwrapAdLink(String url) {
        try {
            Uri uri = Uri.parse(url);
            for (String p : new String[]{"url", "u", "to", "target", "redirect", "redir", "link", "dest"}) {
                String v = uri.getQueryParameter(p);
                if (v == null || v.isEmpty()) continue;
                String cand = v.trim();
                if (!cand.startsWith("http")) {
                    try {
                        String b = cand.replace('-', '+').replace('_', '/').replace(' ', '+');
                        while (b.length() % 4 != 0) b += "=";
                        cand = new String(android.util.Base64.decode(b, android.util.Base64.DEFAULT), "UTF-8").trim();
                    } catch (Exception e) { continue; }
                }
                if (!cand.startsWith("http")) continue;
                String h = Uri.parse(cand).getHost();
                if (h != null && pageHost != null && FilterEngine.sameSite(pageHost, h) && !adblock.shouldBlock(cand, pageHost, FilterEngine.POPUP)) return cand;
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** popunder arm: the tap fires an ad (blocked above) and the site swallows the real navigation.
        The injected click recorder (SK_JS) remembers the tapped link: follow it ourselves while the page never moved.
        blockedUrl is the ad blocked from the page itself (its failures keep the diagnostic toast); null from the popup path. */
    private void rescueTap(final String blockedUrl) {
        if (pageHost == null || atHome()) return;
        if (System.currentTimeMillis() - lastTapAt > 4000) { if (blockedUrl != null) blockedToast("صفحة", blockedUrl); return; }
        web.evaluateJavascript("(function(){try{var t=window.__sajoTap;return (t&&Date.now()-t.t<4000)?t.u:''}catch(e){return ''}})()", val -> {
            String u = val == null ? "" : val.trim();
            if (u.length() >= 2 && u.charAt(0) == '"' && u.charAt(u.length() - 1) == '"') u = u.substring(1, u.length() - 1);
            if (u.isEmpty() || u.equals("null")) { if (blockedUrl != null) blockedToast("صفحة", blockedUrl); return; }
            String cur = web.getUrl();
            if (cur != null && tapPageUrl != null && !cur.equals(tapPageUrl)) { if (blockedUrl != null) blockedToast("صفحة", blockedUrl); return; }   // the page already moved on its own
            if (u.equals(cur)) { if (blockedUrl != null) blockedToast("صفحة", blockedUrl); return; }
            Uri pu = Uri.parse(u);
            String h = pu.getHost(), sch = pu.getScheme();
            if (h == null || sch == null || !(sch.equals("http") || sch.equals("https"))) { if (blockedUrl != null) blockedToast("صفحة", blockedUrl); return; }
            if (adblock.shouldBlock(u, pageHost, FilterEngine.POPUP)) { if (blockedUrl != null) blockedToast("صفحة", blockedUrl); return; }   // the tapped link itself is the ad
            if (u.equals(lastRescueUrl) && System.currentTimeMillis() - lastRescueAt < 3000) return;   // already in flight: the pending-retry machinery above handles it
            if (FilterEngine.sameSite(pageHost, h) || navAllowed(h)) {
                lastRescueUrl = u; lastRescueAt = System.currentTimeMillis(); pendingRescueUrl = u;
                toast("🛡 قفلت إعلان، بفتح اللينك");
                diag("RESCUE " + u);
                web.loadUrl(u);
            } else if (blockedUrl != null) blockedToast("صفحة", blockedUrl);
        });
    }

    private void blockedToast() { blockedToast("؟", null); }
    // diagnostic: says which rule fired and for which host, so a single tap report tells us the exact path
    private void blockedToast(String why, String url) {
        String h = null;
        try { h = url != null ? Uri.parse(url).getHost() : null; } catch (Exception ignored) { }
        toast("🛡 اتمنع إعلان [" + why + "]" + (h != null ? ": " + h : ""));
    }

    private void toast(String t) {
        long now = System.currentTimeMillis();
        if (now - lastToast < 3500) return;
        lastToast = now;
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ on-screen buttons

    /** Phone or TV: the phone gets touch (no pointer), a ⋮ button for the site menu, and turns for full-screen video. */
    private boolean isTv = true;
    private android.widget.TextView phoneMenu;

    private void buildPhoneMenuButton() {
        float d = getResources().getDisplayMetrics().density;
        phoneMenu = new android.widget.TextView(this);
        phoneMenu.setText("⋮");
        phoneMenu.setTextColor(0xFFFFFFFF);
        phoneMenu.setTextSize(24);
        phoneMenu.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0xB3000000);
        bg.setStroke((int) (1.5f * d), 0x66FFFFFF);
        phoneMenu.setBackground(bg);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (46 * d), (int) (46 * d), android.view.Gravity.BOTTOM | android.view.Gravity.LEFT);
        lp.setMargins((int) (14 * d), 0, 0, (int) (18 * d));
        phoneMenu.setOnClickListener(v -> showSiteMenu());
        phoneMenu.setVisibility(View.GONE);
        root.addView(phoneMenu, lp);
    }

    private void updatePhoneButton() {
        boolean onSite = !atHome() && customView == null;
        if (phoneMenu != null) phoneMenu.setVisibility(onSite ? View.VISIBLE : View.GONE);
        if (zoomBar != null) zoomBar.setVisibility(onSite && !stretched ? View.VISIBLE : View.GONE);
        liftPhoneButtons();
        if (cursor != null && cursor.getVisibility() == View.VISIBLE) cursor.bringToFront();
    }

    /** sajo-ytphone: YouTube keeps its own tabs at the bottom: our buttons stand above them (unless he moved them himself) */
    private void liftPhoneButtons() {
        if (isTv || phoneMenu == null || zoomBar == null) return;
        float d = getResources().getDisplayMetrics().density;
        int up = ytHost() && getSharedPreferences("adblock", MODE_PRIVATE).getFloat("zby", 0) == 0 ? 56 : 0;
        FrameLayout.LayoutParams a = (FrameLayout.LayoutParams) phoneMenu.getLayoutParams(), b = (FrameLayout.LayoutParams) zoomBar.getLayoutParams();
        if (a.bottomMargin == (int) ((18 + up) * d)) return;
        a.bottomMargin = (int) ((18 + up) * d); b.bottomMargin = (int) ((26 + up) * d);
        phoneMenu.setLayoutParams(a); zoomBar.setLayoutParams(b);
    }

    // ---- A− / A+ at the top of every site: text size, remembered per site
    private android.widget.LinearLayout zoomBar;
    private android.widget.TextView zoomMinus, zoomPlus;

    private android.widget.TextView zoomButton(String t) {
        float d = getResources().getDisplayMetrics().density;
        android.widget.TextView b = new android.widget.TextView(this);
        b.setText(t);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(isTv ? 18 : 16);
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xB3000000); bg.setCornerRadius(12 * d); bg.setStroke((int) (1.5f * d), 0x66FFFFFF);
        b.setBackground(bg);
        b.setPadding((int) (12 * d), (int) (4 * d), (int) (12 * d), (int) (4 * d));
        return b;
    }

    private void buildZoomBar() {
        float d = getResources().getDisplayMetrics().density;
        zoomBar = new android.widget.LinearLayout(this);
        zoomMinus = zoomButton("A−");
        zoomPlus = zoomButton("A+");
        zoomBar.addView(zoomMinus);
        android.widget.LinearLayout.LayoutParams g = new android.widget.LinearLayout.LayoutParams(-2, -2);
        g.setMargins((int) (8 * d), 0, 0, 0);
        zoomBar.addView(zoomPlus, g);
        zoomMinus.setOnClickListener(v -> zoomText(-10));
        zoomPlus.setOnClickListener(v -> zoomText(10));
        zoomBar.setAlpha(0.85f);
        // bottom, next to the ⋮ button: the top is where sites keep their own search/menu buttons
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM | android.view.Gravity.LEFT);
        lp.setMargins((int) (70 * d), 0, 0, (int) (26 * d));
        zoomBar.setVisibility(View.GONE);
        root.addView(zoomBar, lp);
        // drag the A−/A+ bar anywhere with a finger; the place is remembered
        android.content.SharedPreferences zp = getSharedPreferences("adblock", MODE_PRIVATE);
        // ⋮ and A−/A+ move together, as one group
        final View[] group = phoneMenu != null ? new View[]{zoomBar, phoneMenu} : new View[]{zoomBar};
        for (View gv : group) { gv.setTranslationX(zp.getFloat("zbx", 0)); gv.setTranslationY(zp.getFloat("zby", 0)); }
        View.OnTouchListener drag = new View.OnTouchListener() {
            float sx, sy, tx, ty; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); tx = zoomBar.getTranslationX(); ty = zoomBar.getTranslationY(); moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (!moved && Math.hypot(dx, dy) > 10 * d) moved = true;
                        if (moved) {
                            // keep the whole group on the screen
                            float minX = -1e9f, maxX = 1e9f, minY = -1e9f, maxY = 1e9f;
                            for (View gv : group) {
                                minX = Math.max(minX, -gv.getLeft()); maxX = Math.min(maxX, root.getWidth() - gv.getRight());
                                minY = Math.max(minY, -gv.getTop()); maxY = Math.min(maxY, root.getHeight() - gv.getBottom());
                            }
                            float nx = Math.max(minX, Math.min(maxX, tx + dx)), ny = Math.max(minY, Math.min(maxY, ty + dy));
                            for (View gv : group) { gv.setTranslationX(nx); gv.setTranslationY(ny); }
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        if (moved) zp.edit().putFloat("zbx", zoomBar.getTranslationX()).putFloat("zby", zoomBar.getTranslationY()).apply();
                        else v.performClick();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }
                return false;
            }
        };
        zoomMinus.setOnTouchListener(drag);
        zoomPlus.setOnTouchListener(drag);
        if (phoneMenu != null) phoneMenu.setOnTouchListener(drag);
    }

    private String zoomKey() { return "tz_" + (pageHost == null ? "" : FilterEngine.base(pageHost)); }

    private void zoomText(int delta) {
        if (pageHost == null) return;
        android.content.SharedPreferences p = getSharedPreferences("adblock", MODE_PRIVATE);
        int z = Math.max(50, Math.min(250, p.getInt(zoomKey(), 100) + delta));
        p.edit().putInt(zoomKey(), z).apply();
        web.getSettings().setTextZoom(z);
        Toast.makeText(this, "حجم الكلام " + z + "٪", Toast.LENGTH_SHORT).show();
    }

    private void applyZoom() {
        // حجم الكلام لكل دومين — على التلفزيون كمان؛ ١٠٠٪ يعني زي ما هو (مفيش تغيير على أي موقع متظبط قبل كده)
        web.getSettings().setTextZoom(pageHost == null ? 100 : getSharedPreferences("adblock", MODE_PRIVATE).getInt(zoomKey(), 100));
    }

    private void buildNavButtons() {
        navBar = new android.widget.LinearLayout(this);
        navBar.setOrientation(android.widget.LinearLayout.VERTICAL);
        backBtn = navButton("⬅", 0xCCE50914);
        homeBtn = navButton("🏠", 0xCC333333);
        navBar.addView(backBtn);
        android.widget.LinearLayout.LayoutParams gap = new android.widget.LinearLayout.LayoutParams(-2, -2);
        gap.setMargins(0, (int) (14 * getResources().getDisplayMetrics().density), 0, 0);
        navBar.addView(homeBtn, gap);
        navBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2);
        bl.gravity = android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.LEFT;
        bl.setMargins((int) (30 * getResources().getDisplayMetrics().density), 0, 0, 0);
        root.addView(navBar, bl);
        backBtn.setOnClickListener(v -> goBackPage());
        homeBtn.setOnClickListener(v -> web.loadUrl(HOME));
    }

    private android.widget.TextView navButton(String text, int color) {
        android.widget.TextView b = new android.widget.TextView(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(22);
        b.setGravity(android.view.Gravity.CENTER);
        int sz = (int) (52 * getResources().getDisplayMetrics().density);
        b.setWidth(sz); b.setHeight(sz);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(color); bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setStroke((int) (2 * getResources().getDisplayMetrics().density), 0xAAFFFFFF);
        b.setBackground(bg);
        return b;
    }

    private boolean onButton(View b) { return onButton(b, 14); }
    private boolean onButton(View b, int padDp) {
        int[] p = new int[2], q = new int[2];
        b.getLocationOnScreen(p); root.getLocationOnScreen(q);
        float x = p[0] - q[0], y = p[1] - q[1], pad = padDp * getResources().getDisplayMetrics().density;
        return cursor.x >= x - pad && cursor.x <= x + b.getWidth() + pad && cursor.y >= y - pad && cursor.y <= y + b.getHeight() + pad;
    }
    private int repeat = 0;

    private void exitFullscreen() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        web.setVisibility(View.VISIBLE);
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        if (!isTv) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
        updatePhoneButton();
        web.evaluateJavascript("(function(){var f=window.__shFs;if(!f)return;f.el.setAttribute('style',f.st);(f.anc||[]).forEach(function(z){if(z[1]==null)z[0].removeAttribute('style');else z[0].setAttribute('style',z[1])});document.documentElement.style.overflow='';if(document.body)document.body.style.overflow='';window.__shFs=null})()", null);
        setStretched(false);
    }

    /** sajo-upd: the update check tells the launcher how it ended (the arrows stop turning) */
    void pageCall(final String js) { runOnUiThread(() -> { try { if (atHome()) web.evaluateJavascript(js, null); } catch (Exception ignored) { } }); }

    private boolean atHome() {
        String u = web.getUrl();
        return u == null || u.startsWith("https://appassets.androidplatform.net/");
    }

    private void goBackPage() {
        if (web.canGoBack()) web.goBack(); else web.loadUrl(HOME);
    }

    // ------------------------------------------------------------------ remote control

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_UP
                || code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            android.util.Log.i("sajo-key", "k=" + code + " a=" + e.getAction() + " rc=" + e.getRepeatCount() + " cv=" + (customView != null) + " pm=" + playerMode() + " tv=" + isTv + " st=" + stretched + " home=" + atHome());
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && isTv
                && (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_RIGHT
                    || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_CENTER)) {
            final int fc = code;
            if (web != null) web.postDelayed(() -> uiDiag("key" + fc), 900);
        }
        /* sajo-media: on a youtube watch page the remote drives the video itself */
        if (!mouseFree() && ytHost() && (ytWatchPage() || ytTvPage() || customView != null || playerMode())
                && e.getAction() == KeyEvent.ACTION_DOWN
                && (e.getRepeatCount() == 0 || code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_LEFT)) {
            int ym = -1;
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) ym = 0;
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) ym = 1;
            else if (code == KeyEvent.KEYCODE_DPAD_LEFT) ym = 2;
            if (ym >= 0) {
                /* sajo-hold: an arrow held down keeps jumping 30 s (every third repeat of the key) */
                if (e.getRepeatCount() > 0 && e.getRepeatCount() % 3 != 0) { cursor.setVisibility(View.GONE); return true; }
                if (ym == 0) { ytMediaCmd("toggle", 0, code); showMediaBar(L_TOGGLE); }
                else if (ym == 1) { ytMediaCmd("rel", 30, code); showMediaBar(L_FWD); }
                else { ytMediaCmd("rel", -30, code); showMediaBar(L_BACK); }
                cursor.setVisibility(View.GONE);
                return true;
            }
        }
        if (ytTvPage() && customView == null && code != KeyEvent.KEYCODE_MENU && code != KeyEvent.KEYCODE_GUIDE) {
            // YouTube TV: the remote drives it exactly like the YouTube app on a TV box (no mouse)
            if (cursor.getVisibility() == View.VISIBLE) cursor.setVisibility(View.GONE);
            stopGlide();
            if (code == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() >= 6 && !backLong) {
                    backLong = true; web.loadUrl(HOME); Toast.makeText(this, "🏠 الرئيسية", Toast.LENGTH_SHORT).show();
                } else if (e.getAction() == KeyEvent.ACTION_UP) {
                    if (!backLong) ytBack();   // closes what the page has open, else returns to Sajo
                    backLong = false;
                }
                else if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) backLong = false;
                return true;
            }
            if (!web.hasFocus()) web.requestFocus();
            boolean handled = web.dispatchKeyEvent(e);
            // some boxes hand the key to the page but the page's own key handler never runs: repeat it as a DOM event
            if (!handled && e.getAction() == KeyEvent.ACTION_DOWN) ytJsKey(code);
            return handled;
        }
        if (stripKey(e, code)) return true;   /* sajo-strip */
        if (code == KeyEvent.KEYCODE_BACK) {   // short = back, held = home
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) backLong = false;
                else if (!backLong && e.getRepeatCount() >= 6) {
                    backLong = true;
                    exitFullscreen();
                    if (!atHome()) { web.loadUrl(HOME); Toast.makeText(this, "🏠 الرئيسية", Toast.LENGTH_SHORT).show(); }
                }
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                if (!backLong && !cancelAutoNext()) onBack();   // Back during the auto-next countdown cancels it
                backLong = false;
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_GUIDE) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                if (ytIn()) { if (isTv) showYtInMenu(); }
                else if (atHome() && pagePlayer) web.evaluateJavascript("window.__sajoPmenu&&__sajoPmenu()", null);   /* sajo-pmenu */
                else if (atHome()) web.evaluateJavascript("window.tileMenuFocused&&tileMenuFocused()", null);
                else showSiteMenu();
            }
            return true;
        }
        /* sajo-pmenu: the quality/subtitle/speed panel takes OK and the arrows while it is open */
        if (pmenuOpen && atHome()) {
            if (e.getAction() == KeyEvent.ACTION_DOWN
                    && (e.getRepeatCount() == 0 || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) ytJsKey(code);
            return true;
        }
        /* sajo-bar2: Up put the remote on the bar's chips (quality / subtitles / speed): there left/right walk the
           chips, OK changes the one in focus and Down leaves. Before, the video kept these keys (seek, pause). */
        if (osdChipFocus >= 0 && atHome() && pagePlayer
                && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_DOWN
                    || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) ytJsKey(code);
            return true;
        }
        // فول سكرين: الريموت يشتغل على الفيديو نفسه — OK إيقاف/تشغيل، يمين +٣٠ ثانية، شمال −٣٠ ثانية، والماوس مستخبي
        boolean mediaPad = customView != null || playerMode();
        boolean noTouch = !getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN);
        if (mediaPad && !(mouseFree() && filmOn()) && (isTv || noTouch || isSelftest())) {
            /* sajo-mouse: over a site's film OK acts when it is let go; held, it opens the film's menu.
               A timer judges the hold: many remotes send no repeats. */
            if (filmOn() && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    if (e.getRepeatCount() == 0) { filmOk = true; root.removeCallbacks(filmHold); root.postDelayed(filmHold, 650); }
                } else if (e.getAction() == KeyEvent.ACTION_UP) {
                    root.removeCallbacks(filmHold);
                    if (filmOk) { filmOk = false; filmToggle(code); askStrip(false); }
                }
                cursor.setVisibility(View.GONE);
                return true;
            }
            int act = -1;
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) act = 0;
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) act = 1;
            else if (code == KeyEvent.KEYCODE_DPAD_LEFT) act = 2;
            if (act >= 0) {
                int rc = e.getRepeatCount();
                if (e.getAction() == KeyEvent.ACTION_DOWN && (rc == 0 || (act != 0 && rc % 3 == 0))) {
                    /* sajo-osd: our own player draws its own control bar, so the small line stays off there */
                    boolean ourOsd = customView == null && atHome() && pagePlayer && !ytEmbed;
                    if (act == 0) {
                        if (ytHost()) ytMediaCmd("toggle", 0, code); else seekAct("toggle", 0);
                        if (!ourOsd) showMediaBar(L_TOGGLE);
                        /* sajo-full: OK twice quickly on our own player (Back took it out of full screen): full screen again.
                           The two presses pause and play again, so play/pause stays as it was. */
                        long nowOk = SystemClock.uptimeMillis();
                        if (customView == null && atHome() && nowOk - lastMediaOk < 450) { seekAct("full", 0); lastMediaOk = 0; }
                        else if (customView == null && !atHome() && nowOk - lastMediaOk < 450) { refit(); lastMediaOk = 0; }
                        else lastMediaOk = nowOk;
                    }
                    else if (act == 1) { if (ytHost()) ytMediaCmd("rel", 30, code); else seekAct("rel", 30); if (!ourOsd) showMediaBar(L_FWD); }
                    else { if (ytHost()) ytMediaCmd("rel", -30, code); else seekAct("rel", -30); if (!ourOsd) showMediaBar(L_BACK); }
                    if (filmOn()) askStrip(false);
                }
                cursor.setVisibility(View.GONE);
                return true;
            }
        }
        boolean pointer = !atHome() || (ytIn() && mouseFree());   /* sajo-ytin: the mouse works over that video too */
        cursor.setVisibility(pointer && isTv ? View.VISIBLE : View.GONE);
        navBar.setVisibility(View.GONE);   // the side ⬅/🏠 buttons are off (Back and Menu do it)
        if (!pointer) {
            // the launcher speaks D-pad directly: on some boxes the first press is spent giving the page
            // the view focus and dies in the framework — hand the key straight to the page instead
            if (!web.hasFocus()) web.requestFocus();
            /* sajo-cwdel: on the launcher OK acts when it is let go; held down, it asks the page first
               (a continue-watching card offers to take itself off the list) */
            if ((isTv || isSelftest()) && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    if (e.getRepeatCount() == 0) {
                        okHeld = false; okLongDone = false; okDownTime = e.getDownTime(); okUp = false; okUpWaiting = false; okAnswer = 0;
                        /* sajo-cwdel2: many remotes send no repeats while OK is held, so a timer judges the hold too */
                        web.removeCallbacks(longOkRun);
                        web.postDelayed(longOkRun, 420);
                    }
                    else if (!okLongDone && e.getEventTime() - e.getDownTime() >= 380) longOkRun.run();
                    return true;
                }
                if (e.getAction() == KeyEvent.ACTION_UP) {
                    okUp = true;
                    web.removeCallbacks(longOkRun);
                    final long dt = okDownTime; final int okc = code;
                    // a remote that sends the press late: the time between down and up still tells a hold
                    if (!okLongDone && okDownTime != 0 && e.getEventTime() - okDownTime >= 420) longOkRun.run();
                    if (okLongDone) {
                        // not on a card: the long press is an ordinary press after all; on a card it asked, and
                        // letting go must not press the question's button (sajo-cwdel3: wait for the page's answer)
                        okCode = okc;
                        if (okAnswer == 0) okUpWaiting = true; else okFinish();
                        return true;
                    }
                    web.dispatchKeyEvent(new KeyEvent(dt, e.getEventTime(), KeyEvent.ACTION_DOWN, code, 0));
                    web.dispatchKeyEvent(e);
                    return true;
                }
            }
            // sajo-rows: the page is a full D-pad app. The WebView took UP/DOWN as page scrolling before the
            // page's own handler saw them, so on the TV the focus never left the first row. Those two go to
            // the page as DOM key events; left/right/OK keep the native path that already worked.
            if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)
                    && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                android.util.Log.i("sajo-rows", "js " + code);
                ytJsKey(code);
                return true;
            }
            return web.dispatchKeyEvent(e) || super.dispatchKeyEvent(e);
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (e.getAction() != KeyEvent.ACTION_DOWN) { stopGlide(); hoverAtCursorNow(); return true; }
                lastKeyAt = SystemClock.uptimeMillis();
                if (e.getRepeatCount() == 0) pressStart = SystemClock.uptimeMillis();
                // one press jumps to the next box (link/button) or nudges the mouse; holding the arrow = the mouse
                // glides smoothly and picks up speed (like a browser's mouse), frame by frame instead of jumping
                // full screen: the mouse is locked and jumps from button to button of the player
                boolean haveFs; synchronized (fsBoxes) { haveFs = !fsBoxes.isEmpty(); }
                // full screen: a press jumps to the player's next button (or nudges the mouse if none is there); holding glides freely
                if (ytIn() && e.getRepeatCount() == 0) { freeMove(code, 0); return true; }
                if (stretched && !mouseFree() && haveFs && e.getRepeatCount() == 0) { snapFs(code); return true; }
                if (e.getRepeatCount() == 0) { if (snapMode() && !stretched) snapTo(code); else freeMove(code, 0); }
                else if (glideKey != code) startGlide(code);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    if (e.getRepeatCount() == 0) {
                        longPressed = false;
                        if (isTv) { root.removeCallbacks(okHold); root.postDelayed(okHold, 700); }   /* sajo-mouse: some remotes send no repeats */
                    }
                    else if (!isTv && !longPressed && e.getRepeatCount() >= 8) { longPressed = true; showSiteMenu(); }
                } else if (e.getAction() == KeyEvent.ACTION_UP) {
                    root.removeCallbacks(okHold);
                    if (!longPressed) {
                        long nowUp = SystemClock.uptimeMillis();
                        if (nowUp - lastOkUp < 450 && customView == null && !stretched && !ytIn()) { lastOkUp = 0; refit(); }
                        else lastOkUp = nowUp;
                        tapAtCursor();
                    }
                    longPressed = false;
                }
                return true;
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN:
                if (e.getAction() == KeyEvent.ACTION_DOWN) scrollPage(root.getHeight() * 0.8f);
                return true;
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_CHANNEL_UP:
                if (e.getAction() == KeyEvent.ACTION_DOWN) scrollPage(-root.getHeight() * 0.8f);
                return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // never touches a video or a player frame (allowfullscreen / embed), and only things laid over the page
    private static final String BACK_JS = "(function(){if(window.__sajoCloseAd){if(__sajoCloseAd())return 'ad';var n=0;for(var i=0;i<frames.length;i++){try{frames[i].postMessage({sajoCloseAd:1},'*');n++}catch(e){}}if(n)return 'ask';var f=window.__shFs;if(f){f.el.setAttribute('style',f.st);(f.anc||[]).forEach(function(z){if(z[1]==null)z[0].removeAttribute('style');else z[0].setAttribute('style',z[1])});if(document.body)document.body.style.overflow='';window.__shFs=null;document.documentElement.style.overflow='';return 'fs'}return ''}var vw=innerWidth,vh=innerHeight,va=vw*vh,fs=document.fullscreenElement||document.webkitFullscreenElement;function isPlayer(e){if(e.tagName==='VIDEO'||e.querySelector('video'))return true;var fr=e.tagName==='IFRAME'?[e]:e.querySelectorAll('iframe');for(var i=0;i<fr.length;i++){var x=fr[i];if(x.hasAttribute('allowfullscreen')||x.hasAttribute('webkitallowfullscreen')||/fullscreen/i.test(x.getAttribute('allow')||'')||/embed|player|video|stream/i.test(x.src||''))return true}return false}function cands(e){var l=[];for(var n=e;n&&n!==document.body&&n!==document.documentElement;n=n.parentElement){var st=getComputedStyle(n),p=st.position;if(p!=='fixed'&&!(p==='absolute'&&(parseInt(st.zIndex)||0)>=1000))continue;var r=n.getBoundingClientRect();var a=Math.max(0,Math.min(r.right,vw)-Math.max(r.left,0))*Math.max(0,Math.min(r.bottom,vh)-Math.max(r.top,0));if(a<va*0.04)continue;if(r.top<=4&&r.height<vh*0.2&&r.width>vw*0.8)continue;l.unshift(n)}return l}var pts=[[.5,.5],[.3,.45],[.7,.45],[.5,.75],[.3,.7],[.7,.7],[.5,.92],[.5,.3]];for(var i=0;i<pts.length;i++){var x=vw*pts[i][0],y=vh*pts[i][1];var st=document.elementsFromPoint?document.elementsFromPoint(x,y):[document.elementFromPoint(x,y)];var top=st[0];if(!top)continue;var l=cands(top);for(var j=0;j<l.length;j++){var c=l[j];if(fs&&(c.contains(fs)||fs.contains(c)))continue;if(isPlayer(c))continue;c.remove();document.documentElement.style.overflow='';if(document.body)document.body.style.overflow='';return 'ad'}}return ''})()";

    private volatile boolean adClosedInFrame = false;

    // best icon the page offers (apple-touch-icon / largest icon), else a 256px favicon by Google
    private static final String ICON_JS = "(function(){var best='',bs=-1,ls=document.querySelectorAll('link[rel~=icon],link[rel*=apple-touch-icon],link[rel=\"shortcut icon\"]');" +
        "for(var i=0;i<ls.length;i++){var l=ls[i],h=l.href;if(!h)continue;var sz=16,m=/(\\d+)x(\\d+)/.exec(l.getAttribute('sizes')||'');if(m)sz=+m[1];if(/apple-touch/i.test(l.rel))sz=Math.max(sz,180);if(/\\.svg/i.test(h))sz=Math.max(sz,150);if(sz>bs){bs=sz;best=h}}" +
        "if(bs<96)best='https://www.google.com/s2/favicons?domain='+location.hostname+'&sz=256';return best})()";

    /** v1340: two things the box still showed - YouTube drew its own header/search bar over the picture, and the
     *  picture itself ran into the TV edges (overscan cut it). So: on a YouTube page, while a video is really
     *  playing, hide that page chrome (its known header/search/logo elements, plus any wide bar hugging the top
     *  or any small badge in a corner - never anything that contains the video, never our own elements), and it
     *  comes back by itself when there is no video. The video is stretched with contain inside a 4% safety margin
     *  on every side, so nothing of the frame sits in the overscan. MutationObserver re-checks class/style changes
     *  too, so chrome YouTube brings back a second later is hidden again. */
    private static final String FIT_JS = "(function(){try{if(!window.__sajoFit){window.__sajoFit=function(){try{if(!window.__sajoChrome)window.__sajoChrome=function(v,w,h){try{var hn='';try{hn=location.hostname||''}catch(e){}var yt=(hn.indexOf('youtube')>=0||hn.indexOf('youtu.be')>=0);var pl=(v&&v.videoWidth&&(!v.paused||v.currentTime>0.5));if(!yt||!pl){if(window.__sajoChN){try{window.__sajoChRest()}catch(e){}}return 0}var t=Date.now();if(window.__sajoChT&&t-window.__sajoChT<1000)return window.__sajoChN||0;window.__sajoChT=t;var SEL='ytlr-header,ytlr-app-header,ytlr-tabs,ytlr-search-bar,ytlr-voice-search,ytlr-logo,ytlr-navigation-bar,ytd-masthead,#masthead-container,tp-yt-app-header,ytd-topbar-logo-renderer,ytd-topbar-menu-button-renderer,.ytp-chrome-top,.ytp-gradient-top,.ytp-youtube-button,a.ytp-watermark,.ytp-title';var rs=[document],i,j,n=0;try{var aa=document.querySelectorAll('*');for(i=0;i<aa.length&&i<5000;i++){if(aa[i].shadowRoot)rs.push(aa[i].shadowRoot)}}catch(e){}function own(el){try{if(el.hasAttribute&&el.hasAttribute('data-sajo'))return 1;if((el.id||'').indexOf('sajo')>=0)return 1;var c=el.className;if(c&&c.indexOf&&c.indexOf('sajo')>=0)return 1}catch(e){}return 0}function hide(el){try{if(!el||el===document.body||el===document.documentElement)return 0;if(own(el))return 0;if(el.__sajoH!==undefined&&el.__sajoH!==null)return 1;if(el.contains&&v&&el.contains(v))return 0;if(el.querySelector&&el.querySelector('video'))return 0;var st=window.getComputedStyle(el);if(st&&st.visibility==='hidden')return 1;el.__sajoH=el.getAttribute('style')||'';el.style.setProperty('visibility','hidden','important');el.style.setProperty('opacity','0','important');el.style.setProperty('pointer-events','none','important');return 1}catch(e){}return 0}for(i=0;i<rs.length;i++){try{var m=rs[i].querySelectorAll(SEL);for(j=0;j<m.length;j++)n+=hide(m[j])}catch(e){}}var nd=[];for(i=0;i<rs.length;i++){try{var q=rs[i].querySelectorAll('*');for(j=0;j<q.length&&nd.length<3000;j++)nd.push(q[j])}catch(e){}}for(i=0;i<nd.length;i++){var el=nd[i];if(el.__sajoH!==undefined&&el.__sajoH!==null){n++;continue}try{if(own(el))continue;if(el===v||(el.contains&&el.contains(v)))continue;if(el.querySelector&&el.querySelector('video'))continue;var r=el.getBoundingClientRect();if(!r||r.width<8||r.height<8)continue;var tp=r.top<0?0:r.top;var bar=(tp<h*0.16&&r.height<h*0.30&&r.width>w*0.5);var cor=(r.width<w*0.3&&r.height<h*0.2&&r.top<h*0.18&&(r.left>w*0.6||r.right<w*0.4));if(bar||cor)n+=hide(el)}catch(e){}}window.__sajoChN=n;return n}catch(e){return 0}};if(!window.__sajoChRest)window.__sajoChRest=function(){var rs=[document],i,j;try{var aa=document.querySelectorAll('*');for(i=0;i<aa.length&&i<5000;i++){if(aa[i].shadowRoot)rs.push(aa[i].shadowRoot)}}catch(e){}for(i=0;i<rs.length;i++){try{var q=rs[i].querySelectorAll('*');for(j=0;j<q.length;j++){var el=q[j];var sv=el.__sajoH;if(sv===undefined||sv===null)continue;try{if(sv)el.setAttribute('style',sv);else el.removeAttribute('style')}catch(e){}el.__sajoH=null}}catch(e){}}window.__sajoChN=0};var de=document.documentElement,w=window.innerWidth||0,h=window.innerHeight||0,s=de.scrollWidth||0,z=1,ov=0;if(w>0&&s>w+2&&!window.__sajoTr){z=w/s;ov=1;de.style.zoom=z.toFixed(4)}else if(de.style.zoom)de.style.zoom='';function deep(d,depth){try{var v=d.querySelector('video');if(v)return v;if(depth>4)return null;var all=d.querySelectorAll('*');for(var i=0;i<all.length;i++){var sr=all[i].shadowRoot;if(sr){v=deep(sr,depth+1);if(v)return v}}}catch(e){}return null}function vid(){var v=deep(document,0);if(v)return v;try{var f=document.querySelectorAll('iframe');for(var i=0;i<f.length;i++){try{var d2=f[i].contentDocument;if(d2){var v2=deep(d2,0);if(v2)return v2}}catch(e){}}}catch(e){}return null}var v=vid(),vw=0,vh=0,act='none',tag='';if(v&&v.videoWidth){tag=v.tagName;var r=v.getBoundingClientRect();vw=Math.round(r.width);vh=Math.round(r.height);if(ov){if(window.__sajoVS){try{v.setAttribute('style',window.__sajoVS)}catch(e){}window.__sajoVS=null}}else{var out=!window.__sajoZm&&(r.left<-2||r.top<-2||r.right>w+2||r.bottom>h+2);if(!window.__sajoNoFit&&vw>0&&((vw<w*0.98||vh<h*0.98)||out)){if(window.__sajoVS==null)window.__sajoVS=v.getAttribute('style')||'';window.__sajoVV=v;v.style.setProperty('position','fixed','important');v.style.setProperty('left','0px','important');v.style.setProperty('top','0px','important');v.style.setProperty('width','100vw','important');v.style.setProperty('height','100vh','important');v.style.setProperty('max-width','none','important');v.style.setProperty('max-height','none','important');v.style.setProperty('object-fit',window.__sajoOF||'contain','important');v.style.setProperty('border','0','important');v.style.setProperty('outline','0','important');v.style.setProperty('margin','0','important');v.style.setProperty('padding','0','important');v.style.setProperty('background','#000','important');v.style.setProperty('z-index','2147483000','important');act='stretch';var r2=v.getBoundingClientRect();vw=Math.round(r2.width);vh=Math.round(r2.height)}}}var ch=0;try{ch=window.__sajoChrome(v,w,h)}catch(e){}return JSON.stringify({w:w,h:h,s:s,z:z,ov:ov,v:v?1:0,vw:vw,vh:vh,act:act,ch:ch})}catch(e){return '{}'}};document.addEventListener('loadedmetadata',function(e){try{if(e.target&&e.target.tagName==='VIDEO')window.__sajoFit()}catch(x){}},true);document.addEventListener('playing',function(e){try{if(e.target&&e.target.tagName==='VIDEO')window.__sajoFit()}catch(x){}},true);try{var mo=new MutationObserver(function(){var t=Date.now();if(window.__sajoFitT&&t-window.__sajoFitT<800)return;window.__sajoFitT=t;window.__sajoFit()});mo.observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['class','style','hidden']})}catch(x){}window.addEventListener('resize',window.__sajoFit);window.addEventListener('orientationchange',window.__sajoFit);var n=0,iv=setInterval(function(){n++;try{window.__sajoFit()}catch(x){}if(n>45)clearInterval(iv)},2000);var n2=0,iv2=setInterval(function(){n2++;try{window.__sajoFit()}catch(x){}if(n2>1200)clearInterval(iv2)},5000)}return window.__sajoFit()}catch(e){return '{}'}})()";

    /* sajo-diag1352: سطر tvfit بيتكتب بس لما الأرقام تتغيّر، عشان باقي السطور متتمسحش من اللوج */
    private String lastFit = null;
    private void fitPage() {
        /* sajo-ytphone: made for the TV. On the phone YouTube's home plays silent previews, and this took one for a film:
           the search bar was hidden and the preview left its card black */
        if (!isTv && ytHost()) return;
        try { web.evaluateJavascript(FIT_JS, v -> { if (v != null && !v.equals(lastFit)) { lastFit = v; diag("tvfit " + v); } }); } catch (Exception ignored) { }
    }

    // ------------------------------------------------ v1336: a poster for the old records too
    /** old continue-watching records have no picture: fetch their page in the background (10 per launch, once every 3 days each) */
    private void fetchMissingPosters() {
        try {
            org.json.JSONObject all = watchAll();
            java.util.ArrayList<String> todo = new java.util.ArrayList<>();
            long now = System.currentTimeMillis();
            java.util.Iterator<String> it = all.keys();
            while (it.hasNext()) {
                String k = it.next();
                org.json.JSONObject o = all.optJSONObject(k);
                if (o == null || !o.optString("img", "").isEmpty()) continue;
                if (now - o.optLong("imgTry", 0) < 3L * 86400000L) continue;      // tried lately: leave it alone
                String h = Uri.parse(k).getHost();
                if (h == null || isYt(h)) continue;                                // YouTube cards get their picture from the video id
                todo.add(k);
                if (todo.size() >= 10) break;
            }
            if (todo.isEmpty()) return;
            diag("poster sweep " + todo.size());
            final java.util.concurrent.atomic.AtomicInteger left = new java.util.concurrent.atomic.AtomicInteger(todo.size());
            for (final String u : todo) {
                Thread t = new Thread(() -> {
                    String got = null;
                    try { got = ogImage(u); } catch (Exception ignored) { }
                    final String img = got;
                    runOnUiThread(() -> {
                        markImgTry(u);
                        if (img != null) saveWatchImg(u, img);
                        if (left.decrementAndGet() == 0) { diag("poster sweep done"); refreshLauncher(); }
                    });
                });
                t.setDaemon(true);
                t.start();
            }
        } catch (Exception ignored) { }
    }

    /** the page's own og:image / twitter:image, read from the plain HTML (no WebView, no video opened) */
    private String ogImage(String url) {
        java.net.HttpURLConnection c = null;
        try {
            c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(true);
            try { c.setRequestProperty("User-Agent", web.getSettings().getUserAgentString()); } catch (Exception ignored) { }
            int code = c.getResponseCode();
            if (code < 200 || code >= 400) return null;
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); total += n; if (total > 220000) break; }
            in.close();
            String h = new String(bo.toByteArray(), "UTF-8");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "<meta[^>]+(?:property|name)=[\"'](?:og:image|twitter:image)[\"'][^>]*>",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(h);
            while (m.find()) {
                java.util.regex.Matcher cm = java.util.regex.Pattern.compile("content=[\"']([^\"']+)[\"']").matcher(m.group());
                if (!cm.find()) continue;
                String u = cm.group(1).trim();
                if (u.startsWith("//")) u = "https:" + u;
                if (u.startsWith("http")) return u;
            }
        } catch (Exception ignored) {
        } finally { try { if (c != null) c.disconnect(); } catch (Exception ignored) { } }
        return null;
    }

    private synchronized void markImgTry(String url) {
        try {
            org.json.JSONObject all = watchAll();
            org.json.JSONObject o = all.optJSONObject(url);
            if (o == null) return;
            o.put("imgTry", System.currentTimeMillis());
            all.put(url, o);
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", all.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** the launcher is showing: redraw it so the new pictures land on the cards */
    private void refreshLauncher() {
        try {
            if (atHome()) web.evaluateJavascript("try{if(typeof syncWatch==='function')syncWatch();if(typeof render==='function')render()}catch(e){}", null);
        } catch (Exception ignored) { }
    }

    /** v1339: what can this app see at all - the package list, the total count, and what answers a YouTube link */
    private void dumpYtPackages() {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            java.util.List<android.content.pm.ApplicationInfo> apps = pm.getInstalledApplications(0);
            StringBuilder sb = new StringBuilder("PKGS total=" + apps.size() + " yt:");
            int n = 0;
            for (android.content.pm.ApplicationInfo ai : apps) {
                String pn = ai.packageName == null ? "" : ai.packageName.toLowerCase();
                if (pn.contains("youtube") || pn.contains("smarttube") || pn.contains("vanced") || pn.contains("tube")) {
                    sb.append(" ").append(ai.packageName);
                    n++;
                }
            }
            if (n == 0) sb.append(" none");
            diag(sb.toString());
            Intent iv = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/"));
            android.content.pm.ResolveInfo ri = pm.resolveActivity(iv, 0);
            diag("RESOLVE https " + (ri == null || ri.activityInfo == null ? "none" : ri.activityInfo.packageName));
            java.util.List<android.content.pm.ResolveInfo> q = pm.queryIntentActivities(iv, 0);
            StringBuilder qb = new StringBuilder("QUERY n=" + q.size());
            for (int i = 0; i < q.size() && i < 6; i++) qb.append(" ").append(q.get(i).activityInfo.packageName);
            diag(qb.toString());
            Intent tv = new Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube://dQw4w9WgXcQ"));
            android.content.pm.ResolveInfo r2 = pm.resolveActivity(tv, 0);
            diag("RESOLVE vnd " + (r2 == null || r2.activityInfo == null ? "none" : r2.activityInfo.packageName));
        } catch (Exception e) { diag("PKGS err " + e.getClass().getSimpleName()); }
    }

    // ---- continue watching: where each episode page was left, and its next episode
    /** v1333: the picture for a continue-watching card: the page og:image, else the video own poster */
    /* sajo-cwtitle: a page's own line like «نتمنى لك مشاهدة ممتعة» or «الموقع قيد الصيانة» is not the film's name */
    private static final java.util.regex.Pattern GENERIC_TITLE = java.util.regex.Pattern.compile(
        "مشاهد[ةه] ممتع|نتمنى ل|قيد الصيان|عذرا|عذراً|جار[يى]? التحميل|يرجى الانتظار|برجاء الانتظار|maintenance|loading|please wait|just a moment|attention required|not found|404|redirect",
        java.util.regex.Pattern.CASE_INSENSITIVE);
    static boolean genericTitle(String t, String host) {
        if (t == null) return true;
        String x = t.replaceAll("[\\p{So}\\p{Cn}\\x{2764}\\x{FE0F}]", "").trim();
        if (x.length() < 2) return true;
        if (GENERIC_TITLE.matcher(x).find()) return true;
        String h = host == null ? "" : host.replaceFirst("^www\\.", "").toLowerCase(java.util.Locale.ROOT);
        String lx = x.toLowerCase(java.util.Locale.ROOT);
        return !h.isEmpty() && (lx.equals(h) || lx.equals(h.replaceFirst("\\.[a-z]+$", "")));
    }
    /** the page's best name and picture: og/twitter tags, h1, h2, the title; og:image, the video's picture, a tall picture */
    private static final String META_JS = "(function(){try{function g(s){var m=document.querySelector(s);return m?((m.getAttribute('content')||m.textContent||'')+'').replace(/\\s+/g,' ').trim():''}"
        + "var ts=[g('meta[property=\"og:title\"]'),g('meta[name=\"twitter:title\"]'),g('h1'),g('h2'),document.title||''];"
        + "var img=g('meta[property=\"og:image\"]')||g('meta[name=\"twitter:image\"]');"
        + "if(!img){var v=document.querySelector('video[poster]');img=(v&&v.poster)||''}"
        + "if(!img){var b=null,ba=0,is=document.images;for(var i=0;i<is.length&&i<300;i++){var x=is[i],w=x.naturalWidth,h=x.naturalHeight;if(w>=150&&h>=200&&h>=w*1.2&&w*h>ba){ba=w*h;b=x}}if(b)img=b.currentSrc||b.src||''}"
        + "if(img.indexOf('//')===0)img=location.protocol+img;if(!/^https?:/i.test(img))img='';"
        + "return JSON.stringify({t:ts,img:img,u:location.href})}catch(e){return ''}})()";
    /** host -> {url, title, picture} of the last page there that had a real name (the episode page before its player page) */
    private final java.util.HashMap<String, String[]> hostMeta = new java.util.HashMap<>();
    private volatile String[] curMeta = null;   // {url, title, picture} of the page on screen
    private void readMeta(WebView v, String url) {
        if (v == null || url == null || pageHost == null || url.startsWith("https://appassets.androidplatform.net/")) return;
        v.evaluateJavascript(META_JS, r -> {
            try {
                if (r == null || r.equals("null") || r.length() < 4) return;
                org.json.JSONObject o = new org.json.JSONObject((String) new org.json.JSONTokener(r).nextValue());
                String host = Uri.parse(url).getHost(), title = "";
                org.json.JSONArray ts = o.optJSONArray("t");
                for (int i = 0; ts != null && i < ts.length(); i++) { String c = ts.optString(i, "").trim(); if (!genericTitle(c, host)) { title = c; break; } }
                String img = o.optString("img", "");
                String[] m = new String[]{ url, title, img };
                curMeta = m;
                if (!title.isEmpty() && host != null) {
                    synchronized (hostMeta) { hostMeta.put(host, m); }
                    lastGood = new String[]{ url, title, img, host, String.valueOf(System.currentTimeMillis()) };
                }
                android.util.Log.i("sajo-cw", "meta " + host + " t=" + title + " img=" + (img.isEmpty() ? "-" : "yes"));
            } catch (Exception ignored) { }
        });
    }
    /** sajo-qesen: the last page with a real name on any site (the episode page before a player page on another
        site, like krmzi.org -> qesen.net, whose own page only says «نتمنى لك مشاهدة ممتعة») */
    private volatile String[] lastGood = null;   // {url, title, picture, host, when}
    private String[] lastGoodFor(String url) {
        String[] g = lastGood;
        if (g == null || url == null) return null;
        String host = Uri.parse(url).getHost();
        if (host == null || FilterEngine.sameSite(host, g[3])) return null;
        try { if (System.currentTimeMillis() - Long.parseLong(g[4]) > 45L * 60 * 1000) return null; } catch (Exception e) { return null; }
        return g;
    }
    /** where a player page was opened from (the page that opens it properly; the player page alone says «قيد الصيانة») */
    private String fromPage(String url) {
        String host = url == null ? null : Uri.parse(url).getHost();
        if (host == null) return null;
        String[] c = curMeta;
        boolean ownName = !genericTitle(pageTitle, host) || (c != null && normKey(url).equals(normKey(c[0])) && !c[1].isEmpty());
        if (ownName) return null;
        String[] g = lastGoodFor(url);
        if (g == null) return null;
        try { getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("via:" + host.toLowerCase().replaceFirst("^www\\.", ""), g[0]).apply(); } catch (Exception ignored) { }
        return g[0];
    }
    /** the name to keep for this page: its own when it is a real one, else the last real one on the same site */
    private String goodTitle(String url) {
        String host = url == null ? null : Uri.parse(url).getHost();
        if (!genericTitle(pageTitle, host)) return pageTitle;
        String[] c = curMeta;
        if (c != null && url != null && normKey(url).equals(normKey(c[0])) && !c[1].isEmpty()) return c[1];
        String[] h; synchronized (hostMeta) { h = host == null ? null : hostMeta.get(host); }
        if (h != null && !h[1].isEmpty()) return h[1];
        String[] g = lastGoodFor(url);
        return g != null && !g[1].isEmpty() ? g[1] : null;
    }
    private String fallbackImg(String url) {
        String host = url == null ? null : Uri.parse(url).getHost();
        String[] c = curMeta;
        if (c != null && url != null && normKey(url).equals(normKey(c[0])) && !c[2].isEmpty()) return c[2];
        String[] h; synchronized (hostMeta) { h = host == null ? null : hostMeta.get(host); }
        if (h != null && !h[2].isEmpty()) return h[2];
        String[] g = lastGoodFor(url);
        return g != null && !g[2].isEmpty() ? g[2] : null;
    }

    private static final String POSTER_JS = "(function(){try{var ms=document.getElementsByTagName('meta'),u='',i,p;"
        + "for(i=0;i<ms.length;i++){p=(ms[i].getAttribute('property')||ms[i].getAttribute('name')||'');"
        + "if(p==='og:image'||p==='twitter:image'){u=ms[i].content||ms[i].getAttribute('content')||'';break}}"
        + "if(!u){var v=document.querySelector('video[poster]');u=(v&&v.poster)||''}"
        + "if(u.indexOf('//')===0)u=location.protocol+u;"
        + "return /^https?:/i.test(u)?u:''}catch(e){return ''}})()";
    private static final String NEXT_JS = "(function(){var re=/(الحلق[هة]\\s*(ال)?(تالي[هة]|القادم[هة])|التالي[هة]?|next\\s*(episode|ep)?|الحلقة\\s*الجاية)/i,a=document.querySelectorAll('a[href]'),here=location.href.split('#')[0];" +
        "for(var i=0;i<a.length;i++){var t=(a[i].innerText||a[i].title||a[i].getAttribute('aria-label')||'').trim();if(t.length>40||!re.test(t))continue;var h=a[i].href.split('#')[0];if(h&&h!==here&&/^https?:/.test(h))return h}return ''})()";

    /** sajo-cw2: one continue-watching key per video (web/index.html normKey is the same rule):
     *  YouTube by its video id; other pages without #…, the trailing slash and a trailing /watch, then one slash. */
    static String normKey(String u) {
        if (u == null) return null;
        try {
            String h = Uri.parse(u).getHost();
            if (isYt(h == null ? "" : h.toLowerCase())) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&#]v=([A-Za-z0-9_-]{11})").matcher(u);
                if (!m.find()) m = java.util.regex.Pattern.compile("(?:youtu\\.be|/embed|/live|/v)/([A-Za-z0-9_-]{11})").matcher(u);
                else m.reset();
                if (m.find()) return "https://www.youtube.com/watch?v=" + m.group(1);
                return u;
            }
            int i = u.indexOf('#'); if (i >= 0) u = u.substring(0, i);
            if (u.indexOf('?') >= 0) return u;
            while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
            if (u.endsWith("/watch")) u = u.substring(0, u.length() - 6);
            while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
            String path = u.replaceFirst("^https?://[^/]*", "");
            if (path.matches(".*/[^/]*\\.[A-Za-z0-9]{2,5}")) return u;   // a file (.html, .mp4) keeps its name
            return u + "/";
        } catch (Exception e) { return u; }
    }
    /** YouTube videos count from 2 minutes, everything else from 10 */
    static double minDur(String key) {
        if (key != null && (key.contains("/web/selftest") || key.contains("/selftest-watch"))) return 3;   // the emulator gate's short test video
        return key != null && key.startsWith("https://www.youtube.com/watch") ? 120 : 600;
    }

    private org.json.JSONObject watchAll() {
        try { return new org.json.JSONObject(getSharedPreferences("adblock", MODE_PRIVATE).getString("watch", "{}")); }
        catch (Exception e) { return new org.json.JSONObject(); }
    }
    /** sajo-cwgone: what he took off continue watching: key -> {t: where it was, at: when} (kept 60 days) */
    private org.json.JSONObject watchGone() {
        try { return new org.json.JSONObject(getSharedPreferences("adblock", MODE_PRIVATE).getString("watchgone", "{}")); }
        catch (Exception e) { return new org.json.JSONObject(); }
    }
    private void putGone(org.json.JSONObject gone) {
        try {
            long old = System.currentTimeMillis() - 60L * 24 * 3600 * 1000;
            java.util.ArrayList<String> drop = new java.util.ArrayList<>();
            java.util.Iterator<String> it = gone.keys();
            while (it.hasNext()) { String k = it.next(); org.json.JSONObject g = gone.optJSONObject(k); if (g == null || g.optLong("at") < old) drop.add(k); }
            for (String k : drop) gone.remove(k);
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watchgone", gone.toString()).commit();
        } catch (Exception ignored) { }
    }
    private static void goneAdd(org.json.JSONObject gone, String k, double t) {
        if (k == null || k.isEmpty()) return;
        try {
            org.json.JSONObject g = gone.optJSONObject(k);
            double t0 = g == null ? 0 : g.optDouble("t", 0);
            gone.put(k, new org.json.JSONObject().put("t", Math.max(t, t0)).put("at", System.currentTimeMillis()));
        } catch (Exception ignored) { }
    }

    private synchronized void saveWatch(String url, double t, double d, String title, String next) {
        saveWatch(url, t, d, title, next, "");
    }
    private synchronized void saveWatch(String url, double t, double d, String title, String next, String kind) {
        url = normKey(url);
        if (url == null || !Double.isFinite(t) || !Double.isFinite(d) || d < minDur(url) || t < 1) return;
        try {
            org.json.JSONObject all = watchAll();
            org.json.JSONObject o = all.optJSONObject(url);
            /* sajo-cwgone: a video he took off the list stays off, unless he really watches on (2 minutes past where it was) */
            if (o == null) {
                org.json.JSONObject gone = watchGone();
                org.json.JSONObject g = gone.optJSONObject(url);
                if (g != null) {
                    if (t <= g.optDouble("t", 0) + 120) return;
                    gone.remove(url); putGone(gone);
                }
            }
            /* sajo-cw5: a minute's peek does not crowd the list: a video joins it after 5 minutes (one already there keeps updating) */
            if (o == null && t < (minDur(url) <= 3 ? 1 : 300)) return;
            if (o == null) o = new org.json.JSONObject();
            o.put("t", t); o.put("d", d); o.put("at", System.currentTimeMillis());
            if ("music".equals(kind) || "clip".equals(kind)) o.put("contentType", kind);
            if (title != null && !title.isEmpty() && (!genericTitle(title, Uri.parse(url).getHost()) || o.optString("title", "").isEmpty())) o.put("title", title);
            if (next != null && !next.isEmpty()) o.put("next", next);
            all.put(url, o);
            trimWatch(all);
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", all.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** sajo-qesen: the page a player page was opened from: the card opens that page (kept once) */
    private synchronized void saveWatchFrom(String url, String from) {
        try {
            org.json.JSONObject all = watchAll();
            org.json.JSONObject o = all.optJSONObject(url);
            if (o == null || from == null || !from.startsWith("http") || from.equals(o.optString("from", ""))) return;
            o.put("from", from);
            all.put(url, o);
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", all.toString()).apply();
            android.util.Log.i("sajo-cw", "from " + url + " <- " + from);
        } catch (Exception ignored) { }
    }
    /** v1333: the poster that goes with a continue-watching record (kept once, it rarely changes) */
    private synchronized void saveWatchImg(String url, String img) {
        url = normKey(url);
        try {
            org.json.JSONObject all = watchAll();
            org.json.JSONObject o = all.optJSONObject(url);
            if (o == null || img == null || !img.startsWith("http")) return;
            if (img.equals(o.optString("img", ""))) return;
            o.put("img", img);
            all.put(url, o);
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", all.toString()).apply();
            diag("poster " + img);
        } catch (Exception ignored) { }
    }

    // keep the latest 80 pages
    private static void trimWatch(org.json.JSONObject all) {
        try {
            while (all.length() > 80) {
                String oldest = null; long oa = Long.MAX_VALUE;
                java.util.Iterator<String> it = all.keys();
                while (it.hasNext()) { String k = it.next(); org.json.JSONObject w = all.optJSONObject(k); long a = w == null ? 0 : w.optLong("at"); if (a < oa) { oa = a; oldest = k; } }
                if (oldest == null) break;
                all.remove(oldest);
            }
        } catch (Exception ignored) { }
    }

    /** progress from another device (the launcher sends the cloud records that are newer than ours): newest wins */
    private synchronized void mergeWatch(String json) {
        try {
            org.json.JSONObject in = new org.json.JSONObject(json), all = watchAll();
            boolean changed = false;
            java.util.Iterator<String> it = in.keys();
            while (it.hasNext()) {
                String url = it.next();
                org.json.JSONObject n = in.optJSONObject(url);
                if (n == null || !(n.optDouble("d") > 0)) continue;
                org.json.JSONObject o = all.optJSONObject(url);
                if (o != null && o.optLong("at") >= n.optLong("at")) continue;   // ours is newer or the same: keep it
                o = new org.json.JSONObject();
                o.put("t", n.optDouble("t")); o.put("d", n.optDouble("d")); o.put("at", n.optLong("at"));
                String title = n.optString("title"), next = n.optString("next");
                if (!title.isEmpty()) o.put("title", title);
                if (!next.isEmpty()) o.put("next", next);
                for (String k : new String[]{"img", "from", "contentType"}) if (!n.optString(k).isEmpty()) o.put(k, n.optString(k));   // sajo-backup
                all.put(url, o);
                changed = true;
            }
            if (!changed) return;
            trimWatch(all);
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", all.toString()).apply();
        } catch (Exception ignored) { }
    }

    /* sajo-full: Back on a video the app stretched over the page: put it back in its place and keep it there */
    private static final String UNFIT_JS = "(function(){var v=window.__sajoVV;if(window.__sajoVS==null||!v)return '';try{v.setAttribute('style',window.__sajoVS)}catch(e){}window.__sajoVS=null;window.__sajoNoFit=1;try{window.__sajoChRest&&__sajoChRest()}catch(e){}return 'unfit'})()";
    private static final String REFIT_JS = "(function(){window.__sajoNoFit=0;try{return window.__sajoFit?__sajoFit():''}catch(e){return ''}})()";
    private static final String UNSTRETCH_JS = "(function(){var f=window.__shFs;if(!f)return '';f.el.setAttribute('style',f.st);(f.anc||[]).forEach(function(z){if(z[1]==null)z[0].removeAttribute('style');else z[0].setAttribute('style',z[1])});document.documentElement.style.overflow='';if(document.body)document.body.style.overflow='';window.__shFs=null;return 'fs'})()";
    private static final String ASK_FRAMES_JS = "(function(){var c=window.__sajoCloseAd&&__sajoCloseAd();for(var i=0;i<frames.length;i++){try{frames[i].postMessage({sajoCloseAd:1},'*')}catch(e){}}return c?'ad':''})()";

    /** Ads that pop up when the video goes full screen: looked for right away, and again a little later. */
    private void autoCloseAds() {
        for (int t : new int[]{700, 1800, 3500}) web.postDelayed(() -> ensureStealth(() -> web.evaluateJavascript(ASK_FRAMES_JS, null)), t);
    }
    private Toast mediaToast;
    private boolean stretched = false;
    /** صفحة المشغل نفسها بقت فول سكرين (زر الفول سكرين بتاعها أو __shFs) — بيتحدث من الجافاسكريبت */
    private boolean fsPage = false;
    /** إحنا في وضع المشاهدة: إما اللاعب مكبّر بتاعنا أو الصفحة نفسها في فول سكرين */
    private volatile boolean pagePlayer = false;   /* sajo-media: a player is open in the page */
    private volatile boolean pmenuOpen = false;    /* sajo-pmenu: quality/subtitle/speed panel is open */
    /** sajo-selftest: true only when the emulator gate started the app with -e selftest 1. */
    private boolean isSelftest() {
        Intent in = getIntent();
        if (in != null && "1".equals(in.getStringExtra("selftest"))) return true;
        return selftestMode;
    }

    private boolean playerMode() { return stretched || fsPage || pagePlayer; }
    static boolean isMaint(String m) {
        if (m == null) return false;
        String l = m.toLowerCase(java.util.Locale.ROOT);
        return m.contains("صيانة") || m.contains("صيانه") || l.contains("maintenance");
    }
    private android.widget.TextView mediaBar;
    private final Runnable hideBar = () -> { if (mediaBar != null) mediaBar.setVisibility(View.GONE); };

    private void setStretched(boolean on) {
        stretched = on;
        cursor.ring = null;
        updatePhoneButton();
        if (on) cursor.bringToFront();
        root.removeCallbacks(fsBoxRefresher);
        if (on) { synchronized (fsBoxes) { fsBoxes.clear(); } root.postDelayed(fsBoxRefresher, 400); }
        if (!on) web.evaluateJavascript("window.__sajoFsClear&&__sajoFsClear()", null);
        boolean pointer = !atHome();
        cursor.setVisibility(pointer && isTv && (!on || mouseFree()) ? View.VISIBLE : View.GONE);   // فول سكرين: الماوس مستخبي، ويرجع لما نخرج
        navBar.setVisibility(View.GONE);   // the side ⬅/🏠 buttons are off (Back and Menu do it)
        if (!on) hideBar.run();
    }

    /** Our own control strip over the video: what the remote does + the time. */
    /** v1344: tell the launcher this address is not answering, so the site leaves the lists for a while and
     *  comes back on its own when it answers again. Nothing is shown to the user. */
    private void reportSiteFail(String u) {
        try {
            if (u == null || u.length() == 0 || u.startsWith("https://appassets.androidplatform.net/")) return;
            String q = u.replace("\\", "\\\\").replace("'", "");
            web.evaluateJavascript("window.sajoFail&&window.sajoFail('" + q + "')", null);
        } catch (Exception ignored) { }
    }

    /* sajo-osd: plain words, no emoji, so the line reads the same way on every box */
    static final String L_TOGGLE = "تشغيل / إيقاف", L_FWD = "قدّام ٣٠ ثانية", L_BACK = "رجوع ٣٠ ثانية";
    private String mediaLabel = "";
    private long mediaLabelAt = 0;
    static String clock(double s) {
        if (!Double.isFinite(s) || s < 0) s = 0;
        long x = (long) Math.floor(s), h = x / 3600, m = (x % 3600) / 60, sec = x % 60;
        return h > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec) : String.format(java.util.Locale.US, "%d:%02d", m, sec);
    }
    private void showSeekTime(double t, double d) {
        if (SystemClock.uptimeMillis() - mediaLabelAt > 3000 || mediaLabel.isEmpty()) return;
        if (!Double.isFinite(t) || t < 0) return;
        String pos = clock(t) + (Double.isFinite(d) && d > 0 ? " / " + clock(d) : "");
        android.util.Log.i("sajo-key", "pos " + pos);
        showMediaBar(mediaLabel + "     \u202A" + pos + "\u202C", false);
    }
    private void showMediaBar(String text) { showMediaBar(text, true); }

    /* sajo-osd: our player's control bar is drawn by the app over the page, because on some WebViews a video that
       fills the screen hides anything the page draws on top of it. Title on top, a pause sign in the middle while
       paused, and at the bottom the last action, the progress bar and elapsed / total time. Any key shows it; it hides
       by itself after 4 s while the film plays and stays while it is paused. */
    private FrameLayout osdView;
    private android.widget.TextView osdTitle, osdMsg, osdCur, osdDur;
    /* sajo-bar: quality / subtitles / speed chips inside the player's own bar */
    private final android.widget.TextView[] osdChips = new android.widget.TextView[4];   /* sajo-fit: quality, subtitles, speed, picture */
    private int osdChipFocus = -1;
    /* sajo-find2: a page read for the launcher goes back to it through the same callback as fetchPage */
    private void deliverPage(String id, String html) {
        final String js = "window.__pageCb&&window.__pageCb(" + org.json.JSONObject.quote(id) + "," + org.json.JSONObject.quote(html == null ? "" : html) + ")";
        runOnUiThread(() -> { if (pageUrl == null) web.evaluateJavascript(js, null); });
    }
    private OsdBar osdBar;
    private View osdPause;
    private final Runnable osdHide = () -> { if (osdView != null) { osdView.setVisibility(View.GONE); if (osdMsg != null) osdMsg.setText(""); } };

    static final class OsdBar extends View {
        float f = 0, b = 0;
        final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        OsdBar(android.content.Context c) { super(c); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2f, th = h * 0.36f, y0 = (h - th) / 2f, x0 = r, x1 = w - r, span = Math.max(1, x1 - x0);
            p.setColor(0x40FFFFFF); c.drawRoundRect(new android.graphics.RectF(x0, y0, x1, y0 + th), th / 2, th / 2, p);
            p.setColor(0x59FFFFFF); c.drawRoundRect(new android.graphics.RectF(x0, y0, x0 + span * b, y0 + th), th / 2, th / 2, p);
            p.setColor(0xFFE00613); c.drawRoundRect(new android.graphics.RectF(x0, y0, x0 + span * f, y0 + th), th / 2, th / 2, p);
            p.setColor(0x73E00613); c.drawCircle(x0 + span * f, h / 2f, r, p);
            p.setColor(0xFFFFFFFF); c.drawCircle(x0 + span * f, h / 2f, r * 0.62f, p);
        }
    }
    static final class OsdPause extends View {
        final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        OsdPause(android.content.Context c) { super(c); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setStyle(android.graphics.Paint.Style.FILL); p.setColor(0x8C000000); c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2 - 2, p);
            p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(0x59FFFFFF); c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2 - 2, p);
            p.setStyle(android.graphics.Paint.Style.FILL); p.setColor(0xFFFFFFFF);
            float bw = w * 0.12f, bh = h * 0.42f, gap = w * 0.09f, top = (h - bh) / 2;
            c.drawRoundRect(new android.graphics.RectF(w / 2 - gap - bw, top, w / 2 - gap, top + bh), 4, 4, p);
            c.drawRoundRect(new android.graphics.RectF(w / 2 + gap, top, w / 2 + gap + bw, top + bh), 4, 4, p);
        }
    }

    private android.widget.TextView osdText(float sp, boolean bold) {
        android.widget.TextView t = new android.widget.TextView(this);
        t.setTextColor(0xFFFFFFFF); t.setTextSize(sp);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setShadowLayer(6, 0, 2, 0xFF000000);
        return t;
    }

    private void osdBuild() {
        if (osdView != null) return;
        float d = getResources().getDisplayMetrics().density;
        osdView = new FrameLayout(this);
        osdView.setFocusable(false); osdView.setClickable(false);
        // top: the title, right-aligned
        osdTitle = osdText(22, true);
        osdTitle.setTextDirection(View.TEXT_DIRECTION_RTL);
        osdTitle.setGravity(android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL);
        osdTitle.setSingleLine(true); osdTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        osdTitle.setPadding((int) (36 * d), (int) (20 * d), (int) (36 * d), (int) (44 * d));
        osdTitle.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xC7000000, 0x00000000}));
        osdView.addView(osdTitle, new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP));
        // middle: the pause sign
        osdPause = new OsdPause(this);
        osdView.addView(osdPause, new FrameLayout.LayoutParams((int) (96 * d), (int) (96 * d), android.view.Gravity.CENTER));
        // bottom: what was just done, the bar, the times
        android.widget.LinearLayout bot = new android.widget.LinearLayout(this);
        bot.setOrientation(android.widget.LinearLayout.VERTICAL);
        bot.setPadding((int) (36 * d), (int) (48 * d), (int) (36 * d), (int) (20 * d));
        bot.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xD9000000}));
        /* sajo-bar: the chips row, right-to-left like the rest of the bar; a tap steps the value */
        android.widget.LinearLayout chips = new android.widget.LinearLayout(this);
        chips.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        chips.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        chips.setGravity(android.view.Gravity.CENTER);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            android.widget.TextView c = osdText(16, true);
            c.setSingleLine(true);
            c.setPadding((int) (18 * d), (int) (7 * d), (int) (18 * d), (int) (7 * d));
            c.setOnClickListener(v -> web.evaluateJavascript("window.__sajoChip&&__sajoChip(" + idx + ")", null));
            android.widget.LinearLayout.LayoutParams clp = new android.widget.LinearLayout.LayoutParams(-2, -2);
            clp.leftMargin = (int) (6 * d); clp.rightMargin = (int) (6 * d);
            chips.addView(c, clp);
            osdChips[i] = c;
        }
        /* the space under the chips belongs to the row: as the chips' own bottom margin it pushed them up, and their top edge was cut */
        chips.setBaselineAligned(false);
        android.widget.LinearLayout.LayoutParams rlp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        rlp.bottomMargin = (int) (10 * d);
        bot.addView(chips, rlp);
        osdMsg = osdText(18, true);
        osdMsg.setTextDirection(View.TEXT_DIRECTION_RTL);
        osdMsg.setGravity(android.view.Gravity.CENTER);
        bot.addView(osdMsg, new android.widget.LinearLayout.LayoutParams(-1, -2));
        osdBar = new OsdBar(this);
        android.widget.LinearLayout.LayoutParams blp = new android.widget.LinearLayout.LayoutParams(-1, (int) (18 * d));
        blp.topMargin = (int) (8 * d);
        bot.addView(osdBar, blp);
        android.widget.LinearLayout times = new android.widget.LinearLayout(this);
        times.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        times.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        osdCur = osdText(17, false); osdDur = osdText(17, false);
        osdDur.setGravity(android.view.Gravity.RIGHT);
        times.addView(osdCur, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        times.addView(osdDur, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        bot.addView(times, new android.widget.LinearLayout.LayoutParams(-1, -2));
        osdView.addView(bot, new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM));
        osdView.setVisibility(View.GONE);
        root.addView(osdView, new FrameLayout.LayoutParams(-1, -1));
    }

    /** mode 1 = show (and restart the hide timer), 2 = refresh only while shown, 0 = hide. A null msg keeps the line. */
    private void osdSet(String title, double t, double dur, double buf, boolean paused, String msg, int mode) {
        if (mode == 0) { root.removeCallbacks(osdHide); osdHide.run(); return; }
        if (mode == 2 && (osdView == null || osdView.getVisibility() != View.VISIBLE)) return;
        osdBuild();
        boolean okd = Double.isFinite(dur) && dur > 0;
        if (title != null) osdTitle.setText(title);
        if (msg != null) osdMsg.setText(msg);
        osdCur.setText(clock(Double.isFinite(t) ? t : 0));
        osdDur.setText(okd ? clock(dur) : "--:--");
        osdBar.f = okd ? (float) Math.max(0, Math.min(1, t / dur)) : 0;
        osdBar.b = okd && Double.isFinite(buf) ? (float) Math.max(0, Math.min(1, buf / dur)) : 0;
        osdBar.invalidate();
        osdPause.setVisibility(paused ? View.VISIBLE : View.GONE);
        if (mode == 1) {
            if (mediaBar != null) mediaBar.setVisibility(View.GONE);
            osdView.setVisibility(View.VISIBLE);
            osdView.bringToFront();
            root.removeCallbacks(osdHide);
            if (!paused && osdChipFocus < 0) root.postDelayed(osdHide, 4000);   /* sajo-bar: the bar stays while its chips have the remote */
        } else if (paused || osdChipFocus >= 0) root.removeCallbacks(osdHide);
    }
    private void showMediaBar(String text, boolean fresh) {
        if (fresh) { mediaLabel = text; mediaLabelAt = SystemClock.uptimeMillis(); }
        if (mediaBar == null) {
            float d = getResources().getDisplayMetrics().density;
            mediaBar = new android.widget.TextView(this);
            mediaBar.setTextColor(0xFFFFFFFF);
            mediaBar.setTextSize(19);
            mediaBar.setGravity(android.view.Gravity.CENTER);
            /* sajo-osd: an Arabic line (the time inside stays left-to-right), at the top of the screen,
               away from the subtitles and the site's own control bar at the bottom */
            mediaBar.setTextDirection(View.TEXT_DIRECTION_RTL);
            mediaBar.setPadding((int) (24 * d), (int) (12 * d), (int) (24 * d), (int) (12 * d));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(0xCC000000); bg.setCornerRadius(18 * d); bg.setStroke((int) (2 * d), 0x66FFFFFF);
            mediaBar.setBackground(bg);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
            lp.topMargin = (int) (28 * d);
            root.addView(mediaBar, lp);
        }
        mediaBar.setText(text);
        mediaBar.setVisibility(View.VISIBLE);
        mediaBar.bringToFront();
        root.removeCallbacks(hideBar);
        root.postDelayed(hideBar, 2500);
    }

    private void media(String cmd, int d) {
        ensureStealth(() -> media2(cmd, d));
    }

    private void media2(String cmd, int d) {
        web.evaluateJavascript("window.__sajoMedia&&__sajoMedia('" + cmd + "'," + d + ")", null);
    }

    private static String hms(double t) {
        int s = (int) Math.max(0, t), h = s / 3600, m = s / 60 % 60;
        return h > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s % 60) : String.format(java.util.Locale.US, "%d:%02d", m, s % 60);
    }

    private String stealthSrc;
    /** Our page helpers (Back closes ads, 🧹, video controls) — injected now if the page doesn't have them yet
     *  (old WebViews can't add them at page start). */
    /** The page helpers (stealth.js: YouTube, continue watching, Back for ads in players, 🧹, the guard...) and the
     *  replacement resources. They never reached the box before (the assets folder wasn't in the repo), so the box
     *  gets them only when the user turns them on; the phone has them. */
    private boolean fullMode() { return !isTv || getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("boxfull", false); }

    private void ensureStealth(Runnable then) {
        if (!fullMode()) { if (then != null) then.run(); return; }
        web.evaluateJavascript("!!window.__sajoMedia", v -> {
            if (!"true".equals(v)) {
                if (stealthSrc == null) stealthSrc = asset("stealth.js");
                if (stealthSrc != null) web.evaluateJavascript(stealthSrc, null);
            }
            if (then != null) then.run();
        });
    }

    private void zapAtCursor() {
        ensureStealth(this::zapAtCursor2);
    }

    private void zapAtCursor2() {
        float d = getResources().getDisplayMetrics().density;
        if (cursor.x < 0) { Toast.makeText(this, "حرّك الماوس على الإعلان الأول", Toast.LENGTH_SHORT).show(); return; }
        zapReplied = false;
        web.evaluateJavascript("window.__sajoZap?__sajoZap(" + Math.round(cursor.x / d) + "," + Math.round(cursor.y / d) + "):'none'",
            v -> {
                if (v != null && (v.contains("ok") || v.contains("video"))) { zapReplied = true; zapResult(v); }
                // nothing found right under the pointer (or the frame didn't answer): look for any ad over the video
                else web.postDelayed(() -> { if (!zapReplied) zapFallback(); }, v != null && v.contains("frame") ? 600 : 0);
            });
    }

    private volatile boolean zapReplied = false;
    private final java.util.List<String> probeLines = new java.util.ArrayList<>();

    private void probeAtCursor() {
        float d = getResources().getDisplayMetrics().density;
        synchronized (probeLines) { probeLines.clear(); }
        final int x = Math.round(Math.max(0, cursor.x) / d), y = Math.round(Math.max(0, cursor.y) / d);
        ensureStealth(() -> web.evaluateJavascript("window.__sajoProbe&&__sajoProbe(" + x + "," + y + ")", null));
        web.postDelayed(() -> {
            StringBuilder b = new StringBuilder("الماوس: " + x + "," + y + "\n\n");
            synchronized (probeLines) { for (String l : probeLines) b.append(l).append("\n\n"); }
            new android.app.AlertDialog.Builder(this).setTitle("🔬 اللي تحت الماوس").setMessage(b.toString()).setPositiveButton("تمام", null).show();
        }, 1200);
    }

    private void zapFallback() {
        adClosedInFrame = false;
        web.evaluateJavascript(ASK_FRAMES_JS, v -> web.postDelayed(() -> {
            boolean ok = adClosedInFrame || (v != null && v.contains("ad"));
            Toast.makeText(this, ok ? "🧹 اتشال" : "مفيش إعلان لقيته — جرّب تحط الماوس على الإعلان نفسه", Toast.LENGTH_SHORT).show();
        }, 400));
    }

    private void zapResult(String v) {
        runOnUiThread(() -> Toast.makeText(this,
            v.contains("ok") ? "🧹 اتشال" : v.contains("video") ? "ده الفيديو نفسه — مش هلمسه" : "مفيش حاجة تحت الماوس أشيلها",
            Toast.LENGTH_SHORT).show());
    }

    /** sajo-full: a video the app stretched over the page goes back to its place first, then the page goes back */
    private void unfitOrBack() {
        final boolean was = stretched;
        web.evaluateJavascript(UNFIT_JS, r -> {
            if (r != null && r.contains("unfit")) {
                autoFsOff = pageUrl;
                if (stretched) setStretched(false);
                Toast.makeText(this, "اضغط OK مرتين عشان يكبر تاني", Toast.LENGTH_SHORT).show();
            }
            else if (was) setStretched(false);
            else goBackPage();
        });
    }
    /** sajo-full: OK twice on a page whose video Back put back in its place: stretched over the screen again */
    private void refit() {
        web.evaluateJavascript(REFIT_JS, r -> { if (r != null && r.contains("stretch") && !stretched) { autoFsOff = null; setStretched(true); } });
    }

    /** sajo-full: a video started on a site page: full screen by itself, unless Back already took it out on this page */
    private static final String PLAYER_RECT_JS = "(function(){try{if(window.__sajoVS!=null)return '';var vw=innerWidth,vh=innerHeight,best=null,ba=0,bestT='';"
        + "var l=document.querySelectorAll('video,iframe');for(var i=0;i<l.length;i++){var e=l[i];if(e.tagName==='IFRAME'&&!(e.hasAttribute('allowfullscreen')||/fullscreen/i.test(e.getAttribute('allow')||'')||/embed|player|video|stream|watch/i.test(e.src||'')))continue;"
        + "var r=e.getBoundingClientRect();var a=Math.max(0,Math.min(r.right,vw)-Math.max(r.left,0))*Math.max(0,Math.min(r.bottom,vh)-Math.max(r.top,0));if(a>ba){ba=a;best=r;bestT=e.tagName==='VIDEO'?'V':'F'}}"
        + "if(!best||ba<vw*vh*0.08)return '';return [best.left+best.width/2,best.top+best.height/2,best.width>=vw*0.97&&best.height>=vh*0.97?1:0,bestT].join(',')}catch(e){return ''}})()";
    private void autoFsOnPlay() {
        if (!(isTv || isSelftest()) || atHome() || customView != null || stretched || fsPage || !autoFs()) return;
        String here = pageUrl;
        if (here == null || here.equals(autoFsOff) || here.equals(autoFsDone)) return;
        web.evaluateJavascript(PLAYER_RECT_JS, v -> {
            if (v == null || v.length() < 5 || customView != null) return;
            String[] p = v.replace("\"", "").split(",");
            try {
                if ("1".equals(p[2])) return;   // already fills the screen
                if (p.length > 3 && "V".equals(p[3])) {
                    // the video is in the page itself: the app's fitter stretches it over the screen (and keeps it there)
                    autoFsDone = pageUrl;
                    web.evaluateJavascript(FIT_JS, r -> {
                        diag("autofs fit " + r);
                        if (r != null && r.contains("stretch") && !stretched) setStretched(true);
                    });
                    return;
                }
                if (ytHost()) return;
                float d = getResources().getDisplayMetrics().density;
                cursor.x = Float.parseFloat(p[0]) * d; cursor.y = Float.parseFloat(p[1]) * d; cursor.invalidate();
                autoFsDone = pageUrl;
                diag("autofs on play");
                autoFullscreen();
            } catch (Exception ignored) { }
        });
    }

    private void onBack() {
        if (customView != null) {
            // an ad over the full-screen video closes first; otherwise leave full screen
            adClosedInFrame = false;
            web.evaluateJavascript(ASK_FRAMES_JS, v -> web.postDelayed(() -> {
                if (adClosedInFrame || (v != null && v.contains("ad"))) Toast.makeText(this, "🛡 اتقفل إعلان", Toast.LENGTH_SHORT).show();
                else { autoFsOff = pageUrl; exitFullscreen(); }
            }, 350));
            return;
        }
        if (!atHome()) {
            // the player stretched with a double OK comes back first
            // 1) the player stretched with a double OK comes back, 2) an ad laid over the page closes, 3) previous page
            ensureStealth(() -> web.evaluateJavascript(BACK_JS, v -> {
                if (v != null && v.contains("ask")) {
                    // the ad may be inside the player's frame: the frames answer through Android.adClosed()
                    adClosedInFrame = false;
                    web.postDelayed(() -> {
                        if (adClosedInFrame) Toast.makeText(this, "🛡 اتقفل إعلان", Toast.LENGTH_SHORT).show();
                        // no ad: leave the full-screen player first, then go back
                        else web.evaluateJavascript(UNSTRETCH_JS, r -> { if (r != null && r.contains("fs")) setStretched(false); else unfitOrBack(); });
                    }, 350);
                }
                else if (v != null && v.contains("ad")) Toast.makeText(this, "🛡 اتقفل إعلان", Toast.LENGTH_SHORT).show();
                else if (v != null && v.contains("fs")) setStretched(false);
                else unfitOrBack();
            }));
            return;
        }
        web.evaluateJavascript(
            "(function(){var m=document.getElementById('modal'),p=document.getElementById('push');" +
            "if(window.endMove&&endMove())return 1;" +
            "if(window.__sajoBack&&__sajoBack())return 1;" +   /* sajo-back: the page closes its sheet first */
            "if(m&&m.classList.contains('open')){closeModal();return 1}" +
            "if(p&&p.classList.contains('open')){p.classList.remove('open');return 1}return 0})()",
            v -> { if (!"1".equals(v)) finish(); });
    }

    private void freeMove(int code, int repeatCount) {
                float d = getResources().getDisplayMetrics().density;
                int w = root.getWidth(), h = root.getHeight();
                long held = SystemClock.uptimeMillis() - pressStart;
                // short tap = fine move; holding speeds up smoothly
                // starts fine (to land on a small × button) and speeds up the longer the arrow is held
                float step = d * (repeatCount == 0 ? 14 : Math.min(6 + held / 6f, 140));
                if (cursor.x < 0) { cursor.x = w / 2f; cursor.y = h / 2f; }
                float margin = 30 * d;
                cursor.ring = null;
                if ((stretched || ytIn()) && (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
                    // full screen: no page to scroll — the pointer goes all the way down and out of sight
                    cursor.y = Math.max(0, Math.min(h + 40 * d, cursor.y + (code == KeyEvent.KEYCODE_DPAD_UP ? -step : step)));
                } else if (code == KeyEvent.KEYCODE_DPAD_UP) {
                    if (cursor.y - step < margin) scrollPage(-Math.min(step * 3f, 300 * d)); else cursor.y -= step;
                } else if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (cursor.y + step > h - margin) scrollPage(Math.min(step * 3f, 300 * d)); else cursor.y += step;
                } else if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    cursor.x = Math.max(0, cursor.x - step);
                } else {
                    cursor.x = Math.min(w - 4 * d, cursor.x + step);
                }
                cursor.invalidate();
                hoverAtCursor();
    }

    // ---- full screen: boxes of the player's buttons, reported by every frame in screen coordinates
    private final java.util.List<float[]> fsBoxes = new java.util.ArrayList<>();
    private final Runnable fsBoxRefresher = new Runnable() {
        @Override public void run() {
            if (!stretched) return;
            web.evaluateJavascript("window.__sajoBoxes&&__sajoBoxes()", null);
            root.postDelayed(this, 1500);
        }
    };

    private void snapFs(int code) {
        float d = getResources().getDisplayMetrics().density;
        float cx = cursor.x / d, cy = cursor.y / d;
        if (cursor.x < 0) { cx = root.getWidth() / d / 2; cy = root.getHeight() / d / 2; }
        int dx = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
        int dy = code == KeyEvent.KEYCODE_DPAD_UP ? -1 : code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
        float[] best = null; double bs = 1e18;
        synchronized (fsBoxes) {
            for (float[] b : fsBoxes) {
                float bx = b[0] + b[2] / 2, by = b[1] + b[3] / 2;
                float ex = bx - cx, ey = by - cy;
                float main = dx != 0 ? ex * dx : ey * dy, side = dx != 0 ? Math.abs(ey) : Math.abs(ex);
                if (main < 4) continue;                        // not in that direction
                if (side > main * 2.5f + 40) continue;           // too far off to the side
                double sc = main + side * 2.2;
                if (sc < bs) { bs = sc; best = b; }
            }
        }
        if (best == null) {                                    // nothing that way: move the mouse anyway (never frozen) and wake the controls
            freeMove(code, 0);
            web.evaluateJavascript("window.__sajoBoxes&&__sajoBoxes()", null);
            return;
        }
        cursor.x = (best[0] + best[2] / 2) * d;
        cursor.y = (best[1] + best[3] / 2) * d;
        cursor.ring = new android.graphics.RectF((best[0] - 4) * d, (best[1] - 4) * d, (best[0] + best[2] + 4) * d, (best[1] + best[3] + 4) * d);
        cursor.invalidate();
        hoverAtCursorNow();
    }

    private int glideKey = 0;
    private final Runnable glide = new Runnable() {
        @Override public void run() {
            if (glideKey == 0) return;
            if (SystemClock.uptimeMillis() - lastKeyAt > 300) { glideKey = 0; return; }   // key released somewhere we didn't see
            float d = getResources().getDisplayMetrics().density;
            int w = root.getWidth(), h = root.getHeight();
            long held = SystemClock.uptimeMillis() - pressStart;
            float v = d * Math.min(2.5f + held / 70f, 24f);          // per frame: slow and precise at first, then fast
            if (cursor.x < 0) { cursor.x = w / 2f; cursor.y = h / 2f; }
            float margin = 30 * d;
            cursor.ring = null;
            switch (glideKey) {
                case KeyEvent.KEYCODE_DPAD_UP: if (stretched || ytIn()) cursor.y = Math.max(0, cursor.y - v); else if (cursor.y - v < margin) scrollPage(-v * 2.5f); else cursor.y -= v; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (stretched || ytIn()) cursor.y = Math.min(h + 40 * d, cursor.y + v); else if (cursor.y + v > h - margin) scrollPage(v * 2.5f); else cursor.y += v; break;
                case KeyEvent.KEYCODE_DPAD_LEFT: cursor.x = Math.max(0, cursor.x - v); break;
                default: cursor.x = Math.min(w - 4 * d, cursor.x + v);
            }
            cursor.invalidate();
            if (glideYt) { mouseHover(); ytEdgeScroll(glideKey); } else hoverAtCursor();
            root.postOnAnimation(this);
        }
    };
    private boolean glideYt = false;
    private void startGlide(int code) { glideYt = ytTvPage(); glideKey = code; root.removeCallbacks(glide); root.postOnAnimation(glide); }
    private void stopGlide() { glideKey = 0; root.removeCallbacks(glide); }

    private boolean autoFs() { return getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("autofs", true); }

    private boolean snapMode() { return getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("snap", true); }

    private static final String COLLECT_JS = "(function(){var vw=innerWidth,vh=innerHeight,sx=scrollX,sy=scrollY,out=[],seen=[];var sel='a[href],button,input:not([type=hidden]),select,textarea,summary,video,iframe,[role=button],[role=link],[role=tab],[role=menuitem],[onclick],[tabindex]:not([tabindex=\"-1\"]),label[for]';function ok(e,r){if(r.width<8||r.height<8)return false;if(r.bottom+sy<0)return false;var st=getComputedStyle(e);return st.visibility!=='hidden'&&st.display!=='none'&&parseFloat(st.opacity)>0.1}function add(e){var r=e.getBoundingClientRect();if(!ok(e,r))return; for(var i=0;i<seen.length;i++){var p=seen[i];if(p.contains(e)||e.contains(p)){var q=p.getBoundingClientRect();if(Math.abs(q.width-r.width)<12&&Math.abs(q.height-r.height)<12)return}} seen.push(e);out.push([Math.round(r.left+sx),Math.round(r.top+sy),Math.round(r.width),Math.round(r.height)])}var a=document.querySelectorAll(sel);for(var i=0;i<a.length&&out.length<1200;i++)add(a[i]);var b=document.querySelectorAll('div,span,li,img,article,section,figure,h2,h3');for(var j=0;j<b.length&&j<1500&&out.length<1500;j++){var e=b[j];if(e.closest(sel))continue;try{if(getComputedStyle(e).cursor==='pointer')add(e)}catch(x){}}return JSON.stringify({sx:sx,sy:sy,vw:vw,vh:vh,dh:document.documentElement.scrollHeight,it:out})})()";
    private volatile float[][] boxes = new float[0][];
    private volatile float scrX = 0, scrY = 0, docH = 0;
    private volatile long boxesAt = 0;
    private boolean collecting = false;

    private void refreshBoxes() {
        if (collecting || atHome()) return;
        collecting = true;
        web.evaluateJavascript(COLLECT_JS, v -> {
            collecting = false;
            try {
                org.json.JSONObject j = new org.json.JSONObject(new org.json.JSONTokener(v).nextValue().toString());
                org.json.JSONArray it = j.getJSONArray("it");
                float[][] b = new float[it.length()][];
                for (int i = 0; i < it.length(); i++) {
                    org.json.JSONArray q = it.getJSONArray(i);
                    b[i] = new float[]{(float) q.getDouble(0), (float) q.getDouble(1), (float) q.getDouble(2), (float) q.getDouble(3)};
                }
                boxes = b; scrX = (float) j.getDouble("sx"); scrY = (float) j.getDouble("sy"); docH = (float) j.getDouble("dh");
                boxesAt = System.currentTimeMillis();
            } catch (Exception ignored) { }
        });
    }

    private final Runnable boxRefresher = new Runnable() {
        @Override public void run() {
            // not while an arrow is held (the page is busy moving)
            if (!atHome() && customView == null && SystemClock.uptimeMillis() - lastKeyAt > 600) refreshBoxes();
            web.postDelayed(this, 2500);
        }
    };
    private boolean refresherOn = false;
    private volatile long lastKeyAt = 0;

    private void snapTo(int code) {
        final float d = getResources().getDisplayMetrics().density;
        if (!refresherOn) { refresherOn = true; web.post(boxRefresher); }
        if (cursor.x < 0) { cursor.x = root.getWidth() / 2f; cursor.y = root.getHeight() / 2f; }
        float[][] bx0 = boxes;
        if (bx0.length == 0 || System.currentTimeMillis() - boxesAt > 8000) { refreshBoxes(); freeMove(code, 0); return; }
        float[][] bx = bx0;
        int dx = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
        int dy = code == KeyEvent.KEYCODE_DPAD_UP ? -1 : code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
        float vw = root.getWidth() / d, vh = root.getHeight() / d;
        float cx = scrX + cursor.x / d, cy = scrY + cursor.y / d;   // pointer in page coordinates
        float[] best = null; double bs = Double.MAX_VALUE;
        for (float[] b : bx) {
            float l = b[0], t = b[1], rr = b[0] + b[2], bb = b[1] + b[3];
            if (cx >= l && cx <= rr && cy >= t && cy <= bb) continue;            // the box we are on
            float ex = (l + rr) / 2, ey = (t + bb) / 2;
            double along, perp;
            if (dy != 0) {
                along = dy > 0 ? t - cy : cy - bb;
                if (along < -b[3] / 2 || (dy > 0 ? ey <= cy + 4 : ey >= cy - 4)) continue;
                perp = cx < l ? l - cx : cx > rr ? cx - rr : 0;                   // 0 when the box is straight below/above
            } else {
                along = dx > 0 ? l - cx : cx - rr;
                if (dx > 0 ? ex <= cx + 4 : ex >= cx - 4) continue;
                perp = cy < t ? t - cy : cy > bb ? cy - bb : 0;
            }
            double sc = Math.max(along, 0) + perp * 3;
            boolean onScreen = bb > scrY && t < scrY + vh;
            if (!onScreen) sc += 400;                                            // prefer what is visible
            if (sc < bs) { bs = sc; best = b; }
        }
        if (best == null) {
            boolean atTop = scrY <= 1, atBottom = scrY + vh >= docH - 2;
            if ((dy < 0 && !atTop) || (dy > 0 && !atBottom)) { scrollPage(dy * root.getHeight() * 0.6f); { web.removeCallbacks(boxesLater); web.postDelayed(boxesLater, 350); } }
            else freeMove(code, 0);   // top/bottom of the page or sideways: let the pointer move on its own
            return;
        }
        float ex = best[0] + Math.min(best[2], vw) / 2, ey = best[1] + Math.min(best[3], vh * 0.8f) / 2;
        float targetY = ey - scrY;
        if (targetY < 40 || targetY > vh - 40) {                                 // off screen: bring it to the middle
            float newY = Math.max(0, Math.min(ey - vh / 2, Math.max(0, docH - vh)));
            web.evaluateJavascript("window.scrollTo({left:" + Math.round(scrX) + ",top:" + Math.round(newY) + ",behavior:'instant'})", null);
            scrY = newY;
            targetY = ey - newY;
            { web.removeCallbacks(boxesLater); web.postDelayed(boxesLater, 350); }
        }
        cursor.x = Math.max(4 * d, Math.min((ex - scrX) * d, root.getWidth() - 8 * d));
        cursor.y = Math.max(4 * d, Math.min(targetY * d, root.getHeight() - 8 * d));
        cursor.invalidate();
        hoverAtCursor();
        web.evaluateJavascript("(function(x,y){var e=document.elementFromPoint(x,y);if(window.__shPrev){window.__shPrev.style.outline=window.__shPrevO||'';window.__shPrev=null}" +
            "if(!e)return;window.__shPrev=e;window.__shPrevO=e.style.outline;e.style.outline='3px solid #e50914'})(" +
            Math.round(cursor.x / d) + "," + Math.round(cursor.y / d) + ")", null);
    }

    // holding an arrow sends ~30 presses a second: scrolling, hovering and re-reading the page's boxes are
    // coalesced so a heavy page never gets more than it can do (it used to freeze)
    private final Runnable boxesLater = this::refreshBoxes;
    private float pendingScroll = 0;
    private boolean scrolling = false;
    private long lastHover = 0;

    private void scrollPage(float dy) {
        web.removeCallbacks(boxesLater);
        web.postDelayed(boxesLater, 500);
        // the page itself scrolls natively: instant and smooth while an arrow is held (no JS, no fighting
        // the site's own smooth-scroll animation, which made the screen shake)
        int dir = dy > 0 ? 1 : -1;
        if (dy != 0 && pendingScroll == 0 && !scrolling && web.canScrollVertically(dir)) { web.scrollBy(0, Math.round(dy)); return; }
        pendingScroll += dy;
        if (scrolling) return;
        scrolling = true;
        float d = getResources().getDisplayMetrics().density;
        int css = Math.round(pendingScroll / d);
        pendingScroll = 0;
        // scroll the page and, if it scrolls inside a box, the element under the pointer
        web.evaluateJavascript("(function(){var y=" + css + ",x=" + Math.round(cursor.x / d) + ",yy=" + Math.round(cursor.y / d) + ";" +
            "var el=document.elementFromPoint(x,yy),b=window.scrollY;window.scrollBy({top:y,behavior:'instant'});if(window.scrollY!==b)return;" +
            "while(el&&el!==document.body){var s=getComputedStyle(el).overflowY;if((s=='auto'||s=='scroll')&&el.scrollHeight>el.clientHeight){el.scrollBy({top:y,behavior:'instant'});return}el=el.parentElement}})()",
            v -> { scrolling = false; if (pendingScroll != 0) scrollPage(0); });
    }

    private void hoverAtCursor() {
        long t = SystemClock.uptimeMillis();
        if (t - lastHover < 120) return;
        lastHover = t;
        MotionEvent m = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_MOVE, cursor.x, cursor.y, 0);
        m.setSource(android.view.InputDevice.SOURCE_MOUSE);
        (customView != null ? customView : web).dispatchGenericMotionEvent(m);
        m.recycle();
    }

    private void hoverAtCursorNow() { lastHover = 0; hoverAtCursor(); }

    private volatile long playerTapAt = 0;

    private void tapAtCursor() {
        if (zoomBar != null && zoomBar.getVisibility() == View.VISIBLE) {
            if (onButton(zoomMinus, 3)) { zoomText(-10); return; }
            if (onButton(zoomPlus, 3)) { zoomText(10); return; }
        }
        if (navBar.getVisibility() == View.VISIBLE) {
            if (onButton(backBtn)) { goBackPage(); return; }
            if (onButton(homeBtn)) { web.loadUrl(HOME); return; }
        }
        float d = getResources().getDisplayMetrics().density;
        web.evaluateJavascript("(function(x,y){var e=document.elementFromPoint(x,y);for(;e;e=e.parentElement){if(e.tagName==='IFRAME'||e.tagName==='VIDEO')return 'P'}return ''})("
                + Math.round(cursor.x / d) + "," + Math.round(cursor.y / d) + ")", v -> {
            long now = System.currentTimeMillis();
            if (v != null && v.contains("P")) {
                if (customView == null && !(mouseFree() && filmOn()) && now - lastPlayerTap < 500) { lastPlayerTap = 0; fullscreenAtCursor(); return; } // double OK on the player
                lastPlayerTap = now;
                // the first press on the player goes full screen right away: the ad that shows in the seconds
                // before the player appears only shows outside full screen
                if (customView == null && !stretched && !ytIn() && autoFs()) autoFullscreen();
            }
            long t = SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, cursor.x, cursor.y, 0);
            MotionEvent up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, cursor.x, cursor.y, 0);
            down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            View target = customView != null ? customView : web;
            target.dispatchTouchEvent(down);
            target.dispatchTouchEvent(up);
            down.recycle();
            up.recycle();
            { web.removeCallbacks(boxesLater); web.postDelayed(boxesLater, 800); }
        });
    }

    private static final String FS_JS =
        "(function(x,y){var e=document.elementFromPoint(x,y),p=null;for(;e;e=e.parentElement){if(e.tagName==='IFRAME'||e.tagName==='VIDEO'){p=e;break}}if(!p)return '';" +
        "function css(){if(window.__shFs)return;window.__shFs={el:p,st:p.getAttribute('style')||''};p.setAttribute('style',(window.__shFs.st)+';position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;z-index:2147483647!important;background:#000!important;border:0!important;max-width:none!important;max-height:none!important');var a=[];for(var q=p.parentElement;q&&q!==document.documentElement;q=q.parentElement){a.push([q,q.getAttribute('style')]);q.setAttribute('style',(q.getAttribute('style')||'')+';transform:none!important;filter:none!important;backdrop-filter:none!important;contain:none!important;perspective:none!important;will-change:auto!important;overflow:visible!important;z-index:2147483647!important')}window.__shFs.anc=a;document.documentElement.style.overflow='hidden';document.body.style.overflow='hidden'}" +
        "try{var f=p.requestFullscreen||p.webkitRequestFullscreen;var r=f?f.call(p):null;if(r&&r.catch)r.catch(css);else if(!f)css()}catch(z){css()}return 'ok'})";

    /** Double OK on the player: full screen (real full screen, or the player stretched over the whole page). */
    private volatile boolean fsPressed = false;

    /** Double OK on the player: press the player's own ⛶ button (in whatever frame it is); our stretch only if it has none. */
    private void fullscreenAtCursor() {
        fsPressed = false;
        autoFullscreen();
    }

    /** First press on the player: 1) full screen from inside the player frame right now, 2) the player's ⛶ button,
     *  3) our own full screen of the frame — each only if the one before didn't take. */
    private void autoFullscreen() {
        // only the player's OWN ⛶ button (our own full screen doesn't take): pressed as soon as it exists —
        // tried every 0.2 s for 4.5 s (the press on the video gave the page the right to go full screen)
        fsPressed = false;
        final int[] n = {0};
        // 1) a double tap on the player — away from its middle (the play/pause button is there) — which players
        //    answer with their own full screen; two taps leave play/pause as it was
        float d = getResources().getDisplayMetrics().density;
        web.evaluateJavascript("(function(x,y){var e=document.elementFromPoint(x,y);for(;e;e=e.parentElement){if(e.tagName==='IFRAME'||e.tagName==='VIDEO'){var r=e.getBoundingClientRect();return [r.left,r.top,r.width,r.height].join(',')}}return ''})("
                + Math.round(cursor.x / d) + "," + Math.round(cursor.y / d) + ")", v -> {
            if (v == null || v.length() < 5) return;
            String[] p = v.replace("\"", "").split(",");
            try {
                float l = Float.parseFloat(p[0]), t = Float.parseFloat(p[1]), w = Float.parseFloat(p[2]), h = Float.parseFloat(p[3]);
                final float px = (l + w * 0.18f) * d, py = (t + h * 0.3f) * d;      // upper-left part of the picture
                web.postDelayed(() -> tapAt(px, py), 60);
                web.postDelayed(() -> tapAt(px, py), 200);
            } catch (Exception ignored) { }
        });
        // 2) if that didn't take, the player's ⛶ button as soon as it exists
        ensureStealth(() -> web.postDelayed(new Runnable() {
            @Override public void run() {
                if (fsPressed || customView != null || n[0]++ > 22) return;
                web.evaluateJavascript("window.__sajoFsBtn&&__sajoFsBtn()", null);
                web.postDelayed(this, 200);
            }
        }, 700));
    }

    /** One plain tap at a screen point (no extra logic). */
    private void tapAt(float x, float y) {
        long t = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0);
        down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        View target = customView != null ? customView : web;
        target.dispatchTouchEvent(down);
        target.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
    }

    private void fullscreenAtCursorOwn() {
        float d = getResources().getDisplayMetrics().density;
        web.evaluateJavascript(FS_JS + "(" + Math.round(cursor.x / d) + "," + Math.round(cursor.y / d) + ")", v -> {
            if (v != null && v.contains("ok")) { web.postDelayed(() -> { if (customView == null) { setStretched(true); autoCloseAds(); } }, 600); }
        });
    }

    /** Hand a page to another browser installed on the box (the user picks it once, e.g. BrowseHere). */
    private void openExternal(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(Intent.createChooser(i, "افتح في…"));
        } catch (Exception e) { Toast.makeText(this, "مفيش متصفح تاني على الجهاز", Toast.LENGTH_SHORT).show(); }
    }

    // ------------------------------------------------------------------ Menu on a website

    /** The servers blocked on this page; picking one lets it through on this site only. */
    private void showBlocked() {
        final String page = pageHost;
        if (page == null) return;
        final java.util.List<String> hosts = new java.util.ArrayList<>(adblock.blockedHosts());
        for (String h : adblock.allowedHostsFor(page)) if (!hosts.contains(h)) hosts.add(h);
        if (hosts.isEmpty()) {
            Toast.makeText(this, adblock.isAllowed(page) ? "المنع مقفول على الموقع ده أصلًا" : "مفيش حاجة اتمنعت في الصفحة دي", Toast.LENGTH_LONG).show();
            return;
        }
        String[] items = new String[hosts.size()];
        for (int i = 0; i < items.length; i++) items[i] = (adblock.hostAllowed(page, hosts.get(i)) ? "✅ " : "🛡 ") + hosts.get(i);
        new android.app.AlertDialog.Builder(this)
            .setTitle("اختار سيرفر عشان تسمح بيه هنا (✅ = مسموح)")
            .setItems(items, (d, w) -> {
                adblock.toggleHost(page, hosts.get(w));
                Toast.makeText(this, (adblock.hostAllowed(page, hosts.get(w)) ? "✅ اتسمح بـ " : "🛡 رجع المنع على ") + hosts.get(w), Toast.LENGTH_SHORT).show();
                web.reload();
            })
            .setNegativeButton("رجوع", null).show();
    }

    private static String stubFor(int type, String url) {
        String u = url.toLowerCase(java.util.Locale.ROOT);
        int q = u.indexOf('?'); if (q > 0) u = u.substring(0, q);
        if (type == FilterEngine.SCRIPT || u.endsWith(".js")) return "noop.js";
        if (type == FilterEngine.IMAGE) return "1x1.gif";
        if (type == FilterEngine.SUBDOCUMENT) return "noop.html";
        if (type == FilterEngine.STYLESHEET || u.endsWith(".css")) return "noop.css";
        if (type == FilterEngine.MEDIA) return u.endsWith(".mp3") ? "noop-0.1s.mp3" : "noop-1s.mp4";
        if (u.endsWith(".xml") || u.contains("vast") || u.contains("vmap")) return "noop-vast4.xml";
        return null;
    }

    private String asset(String name) {
        try (java.io.InputStream in = getAssets().open(name)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        } catch (Exception e) { return null; }
    }

    // persistent diagnostics (survive a crash / restart): last events around opening a site
    /** A YouTube link opened from the launcher goes straight to the YouTube app (no redirect chain / sign-in detour inside the WebView). */
    /** Saved stop position (seconds) of this YouTube video, from Sajo's own watch records; 0 = none / basically finished. */
    private int savedSeconds(String vid, String url) {
        try {
            org.json.JSONObject all = watchAll();
            double best = 0; long bestAt = -1;
            java.util.Iterator<String> it = all.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (!(k.equals(url) || k.contains("v=" + vid) || k.contains("youtu.be/" + vid))) continue;
                org.json.JSONObject o = all.optJSONObject(k);
                if (o == null) continue;
                long at = o.optLong("at", 0);
                if (at > bestAt) { bestAt = at; double t = o.optDouble("t", 0), d = o.optDouble("d", 0); best = (d > 0 && t / d >= 0.95) ? 0 : t; }
            }
            return best >= 10 ? (int) best : 0;
        } catch (Exception e) { return 0; }
    }

    // ---- مقاس الشاشة (letterbox): التلفزيون بيقص حواف الشاشة، فبنرسم كل حاجة جوه نسبة في النص
    private FrameLayout stageOuter, stageBox;
    private int stageW, stageH;

    int screenPct() {
        int v = getSharedPreferences("adblock", MODE_PRIVATE).getInt("screenPct", 90);
        return v < 70 ? 70 : (v > 140 ? 140 : v);   /* sajo-yt1362 */
    }

    private void applyStage() {
        if (stageBox == null || stageW <= 0) return;
        float f = screenPct() / 100f;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(stageW * f), Math.round(stageH * f), android.view.Gravity.CENTER);
        stageBox.setLayoutParams(lp);
    }

    void setScreenPct(int v) {
        v = Math.round(v / 5f) * 5;   /* sajo-yt1362: خطوات ٥٪ من ٧٠ لـ١٤٠ */
        if (v < 70) v = 70;
        if (v > 140) v = 140;
        getSharedPreferences("adblock", MODE_PRIVATE).edit().putInt("screenPct", v).apply();
        runOnUiThread(new Runnable() { public void run() { applyStage(); } });
        diag("SCREENPCT " + v);
    }

    /** تشخيص: مقاس الـWebView مقابل مقاس الصفحة — عند الفتح وبعد كل حركة ريموت */
    void uiDiag(final String tag) {
        if (web == null) return;
        String js = "(function(){var d=document.documentElement;var vv=window.visualViewport;"
                + "return JSON.stringify({iw:window.innerWidth,ih:window.innerHeight,vh:vv?Math.round(vv.height):-1,vs:vv?vv.scale:-1,"
                + "dpr:window.devicePixelRatio||0,sh:d.scrollHeight,sw:d.scrollWidth,sy:Math.round(window.scrollY||0),"
                + "zoom:getComputedStyle(d).zoom||'1'})})()";
        try {
            web.evaluateJavascript(js, s -> android.util.Log.i("sajo-ui", tag + " view=" + web.getWidth() + "x" + web.getHeight()
                    + " stage=" + (stageBox == null ? "-" : stageBox.getWidth() + "x" + stageBox.getHeight())
                    + " pct=" + screenPct() + " page=" + s));
        } catch (Exception ignored) { }
    }

    /* sajo-yt1360: يوتيوب جوه الويب — بنشغّل الفيديو بنفسنا لو الصفحة وقفت على البوستر */
    private static final String YT_PLAY_JS =
        "(function(){try{"
        + "function deep(d,dep){try{var v=d.querySelector('video');if(v)return v;if(dep>5)return null;var a=d.querySelectorAll('*');for(var i=0;i<a.length;i++){var sr=a[i].shadowRoot;if(sr){v=deep(sr,dep+1);if(v)return v}}}catch(e){}return null}"
        + "var v=deep(document,0);if(!v)return 'novideo';"
        + "if(!v.paused&&v.currentTime>0.2)return 'playing';"
        + "try{var p=v.play();if(p&&p.catch)p.catch(function(){})}catch(e){}"
        + "if(v.paused){var b=document.querySelector('.ytp-large-play-button,.ytp-play-button');if(b){try{b.click()}catch(e){}}}"
        + "return v.paused?('paused:'+(v.readyState||0)):'ok'"
        + "}catch(e){return 'err'}})()";
    private int ytPlayTries = 0;
    private void ytWebPlayStart() { ytPlayTries = 0; ytWebPlayTick(); }
    private void ytWebPlayTick() {
        final int n = ytPlayTries;
        try {
            web.evaluateJavascript(YT_PLAY_JS, r -> {
                String v = r == null ? "" : r.replace("\"", "");
                if (v.startsWith("ok") || v.startsWith("playing")) { diag("YTWEB play ok t=" + n); return; }
                if (n >= 4) { diag("YTWEB play no " + v); return; }
                ytPlayTries = n + 1;
                try { web.postDelayed(MainActivity.this::ytWebPlayTick, 2000); } catch (Exception ignored) { }
            });
        } catch (Exception ignored) { }
    }
    private int ytMode() {
        android.content.SharedPreferences sp = getSharedPreferences("adblock", MODE_PRIVATE);
        return sp.getInt("ytmode", 0);   /* sajo-yt1349: تلقائي — تطبيق يوتيوب الاول، ولو مش موجود يوتيوب جوه التطبيق */
    }

    private boolean tryYoutubeApp(String url) {
        try {
            String h = Uri.parse(url).getHost();
            if (h == null) return false;
            h = h.toLowerCase();
            String[] pk = null;
            int ytm = ytMode();
            /* sajo-ytsajo: YouTube inside Sajo (no ads) is the default again; Settings can pick the YouTube app (0) or SmartTube (2) */
            if (isYt(h) && (ytm == 3 || ytm == 1)) { diag("YT where=sajo " + url); return false; }
            if (isYt(h) && isSelftest()) return false;
            if (isYt(h)) {   // v1339: one line that settles "is the app even visible to us"
                try {
                    StringBuilder sb = new StringBuilder("YTMODE " + ytm);
                    for (String pn : new String[]{"com.google.android.youtube.tv", "com.google.android.youtube",
                            "org.smarttube.stable", "com.liskovsoft.smarttubetv.beta"}) {
                        String st = "no";
                        try { getPackageManager().getPackageInfo(pn, 0); st = "yes"; } catch (Exception ignored) { }
                        sb.append(" ").append(pn).append("=").append(st);
                    }
                    diag(sb.toString());
                } catch (Exception ignored) { }
            }
            if (isYt(h) && ytm == 2) pk = new String[]{"org.smarttube.stable", "org.smarttube.beta", "com.liskovsoft.smarttubetv.beta", "com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv"};   // SmartTube (ad-free)
            else if (isYt(h)) pk = new String[]{"com.google.android.youtube.tv", "com.google.android.youtube"};
            else if (h.endsWith("tiktok.com")) pk = new String[]{"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"};
            else if (h.endsWith("facebook.com") || h.equals("fb.watch")) pk = new String[]{"com.facebook.katana"};
            else if (h.endsWith("instagram.com")) pk = new String[]{"com.instagram.android"};
            else if (h.endsWith("netflix.com")) pk = new String[]{"com.netflix.ninja", "com.netflix.mediaclient"};
            if (pk == null) { diag("APP no handler for " + h); return false; }
            // YouTube: pull the video id (+ playlist) out of /watch?v=, youtu.be/ID or the TV page's #/watch?v= and hand the app a clean link
            java.util.ArrayList<Uri> tries = new java.util.ArrayList<>();
            if (isYt(h)) {
                String vid = null, list = null;
                Uri u0 = Uri.parse(url);
                vid = u0.getQueryParameter("v"); list = u0.getQueryParameter("list");
                if (vid == null && u0.getFragment() != null) {
                    Uri uf = Uri.parse("x://x/" + (u0.getFragment().startsWith("/") ? u0.getFragment().substring(1) : u0.getFragment()));
                    vid = uf.getQueryParameter("v"); if (list == null) list = uf.getQueryParameter("list");
                }
                if (vid == null && h.equals("youtu.be") && u0.getPathSegments().size() > 0) vid = u0.getPathSegments().get(0);
                if (vid != null) {
                    int ts = savedSeconds(vid, url);
                    if (u0.getQueryParameter("t") != null) ts = 0;   // the link already carries a start time
                    if (ts > 0) diag("RESUME t=" + ts + " " + vid);
                    tries.add(Uri.parse("vnd.youtube://" + vid));   /* sajo-yt1355: التطبيق الأول */
                    tries.add(Uri.parse("https://www.youtube.com/watch?v=" + vid + (list != null ? "&list=" + list : "") + (ts > 0 ? "&t=" + ts : "")));
                } else diag("YT try=app home " + url);   /* sajo-ytapp: the YouTube tile (no video) opens the app's own home */
            } else tries.add(Uri.parse(url));
            for (String p : pk) {
                for (Uri tu : tries) {
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW, tu).setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        /* sajo-yt1355: مش بنجرب ونستنى استثناء — بنسأل الأول: فيه حد يفتح الرابط ده؟ */
                        if (i.resolveActivity(getPackageManager()) == null) { diag("YT try=app none " + p + " " + tu.getScheme()); continue; }
                        startActivity(i);
                        diag("YT try=app ok " + p + " " + tu.getScheme() + " " + tu);
                        return true;
                    } catch (Exception ex) { diag("YT try=app fail " + p + " " + tu.getScheme() + " " + ex.getClass().getSimpleName()); }
                }
            }
            for (String p : pk) {
                try {
                    Intent mi = getPackageManager().getLaunchIntentForPackage(p);
                    if (mi == null) { diag("YT try=app home none " + p); continue; }   /* sajo-yt1359 */
                    mi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(mi);
                    diag("YT try=app home ok " + p);   /* sajo-yt1359: آخر حل — شاشة التطبيق الرئيسية */
                    return true;
                } catch (Exception ex) { diag("YT try=app home fail " + p + " " + ex.getClass().getSimpleName()); }   /* sajo-yt1359 */
            }
            if (isYt(h)) diag("YT try=web " + url);
            if (isYt(h) && ytm == 2) {
                diag("SmartTube not installed -> YouTube app");
                runOnUiThread(() -> Toast.makeText(this, "SmartTube مش منصّب — فتحت يوتيوب العادي", Toast.LENGTH_LONG).show());
                for (String p2 : new String[]{"com.google.android.youtube.tv", "com.google.android.youtube"}) {
                    for (Uri tu : tries) {
                        try { startActivity(new Intent(Intent.ACTION_VIEW, tu).setPackage(p2).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); diag("APP " + p2 + " " + tu); return true; } catch (Exception ignored) { }
                    }
                }
            }
            diag("APP none installed for " + h + ", WebView fallback");
        } catch (Exception ignored) { }
        return false;
    }

    /* sajo-yt1355: الطريقتين فشلوا — اسأله، واكتب السبب في اللوج */
    /* sajo-yt1357: تسجيل المشاهدة من ناحية التطبيق كل ٥ ثواني — مش معتمد على أي سكربت محقون */
    private final android.os.Handler recH = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable recTick = new Runnable() {
        @Override public void run() {
            try {
                if (pageUrl != null && !atHome()) {
                    final String recUrl = pageUrl, recTitle = pageTitle;
                    web.evaluateJavascript("(function(){var v=document.querySelector('video');if(!v)return '';var d=v.duration;if(!isFinite(d)||d<600)return '';if(!(v.currentTime>5))return '';return Math.round(v.currentTime*1000)+'|'+Math.round(d*1000)})()", r -> {
                        try {
                            if (r == null) return;
                            String t = r.replace("\"", "").trim();
                            if (t.isEmpty() || "null".equals(t)) return;
                            String[] a = t.split("\\|");
                            if (a.length != 2) return;
                            double tt = Long.parseLong(a[0]) / 1000.0, dd = Long.parseLong(a[1]) / 1000.0;
                            if (dd >= 600 && tt > 5 && recUrl.equals(pageUrl)) saveWatch(recUrl, tt, dd, recTitle, null);
                        } catch (Exception ignored) { }
                    });
                }
            } catch (Exception ignored) { }
            recH.postDelayed(this, 5000);
        }
    };
    private void ytChooser(final String url) {
        diag("YT try=fail " + url);
        try {
            new android.app.AlertDialog.Builder(this)
                .setTitle("يوتيوب مش عارف يفتح")
                .setMessage("جربت تطبيق يوتيوب وجربت صفحة يوتيوب جوه التطبيق. اختار:")
                .setPositiveButton("افتح في يوتيوب", (d, w) -> {
                    diag("YT chooser=app " + url);
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                    } catch (Exception e) { diag("YT chooser app fail " + e.getClass().getSimpleName()); Toast.makeText(MainActivity.this, "مفيش تطبيق يوتيوب", Toast.LENGTH_LONG).show(); }
                })
                .setNegativeButton("افتح في المتصفح", (d, w) -> { diag("YT chooser=web " + url); web.loadUrl(url); })
                .show();
        } catch (Exception ignored) { }
    }
    private void diag(String l) {
        /* v1345: the launcher page finished drawing - log how long the app took to get there */
        if (!bootLogged && l != null && l.startsWith("DONE ") && l.contains("appassets")) {
            bootLogged = true;
            diag("PERF boot=" + (android.os.SystemClock.elapsedRealtime() - BOOT0) + "ms next=" + (autoNextOn() ? 1 : 0) + " intro=" + (getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("introauto", true) ? 1 : 0) + " ytmode=" + ytMode() + " ytapp=" + (ytAppInstalled() ? "yes" : "no") + " vp=" + getResources().getDisplayMetrics().widthPixels + "x" + getResources().getDisplayMetrics().heightPixels + "@" + getResources().getDisplayMetrics().density);
        }
        /* v1344: a main-frame error or a 4xx/5xx page means this site is down right now */
        if (l != null && (l.startsWith("ERR ") || l.startsWith("HTTP 4") || l.startsWith("HTTP 5"))) {
            int k = l.lastIndexOf(' ');
            if (k > 0) reportSiteFail(l.substring(k + 1));
        }
        try {
            if (l.length() > 150) l = l.substring(0, 150);
            android.content.SharedPreferences sp = getSharedPreferences("diag", MODE_PRIVATE);
            /* sajo-yt1356: سطور CW وYT وPERF في حلقة صغيرة لوحدها عشان متتمسحش من اللوج */
            if (l.startsWith("CW ") || l.startsWith("YT ") || l.startsWith("PERF ")) {
                String kold = sp.getString("k", "");
                String[] kl = kold.isEmpty() ? new String[0] : kold.split("\n");
                StringBuilder kb = new StringBuilder();
                int kf = Math.max(0, kl.length - 9);
                for (int i = kf; i < kl.length; i++) kb.append(kl[i]).append("\n");
                kb.append(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date())).append(' ').append(l);
                sp.edit().putString("k", kb.toString()).apply();
            }
            String old = sp.getString("d", "");
            String[] ls = old.isEmpty() ? new String[0] : old.split("\n");
            StringBuilder b = new StringBuilder();
            int from = Math.max(0, ls.length - 19);
            for (int i = from; i < ls.length; i++) b.append(ls[i]).append("\n");
            b.append(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date())).append(' ').append(l);
            sp.edit().putString("d", b.toString()).apply();
        } catch (Exception ignored) { }
    }

    /* v1345: how long the app takes from start to the launcher being drawn - one PERF line in the log */
    private final long BOOT0 = android.os.SystemClock.elapsedRealtime();
    private boolean bootLogged = false;
    private final java.util.ArrayList<String> pageLog = new java.util.ArrayList<>();
    private void logLine(String l) {
        if (l.length() > 220) l = l.substring(0, 220) + "…";
        synchronized (pageLog) { pageLog.add(l); if (pageLog.size() > 80) pageLog.remove(0); }
    }

    /** What went wrong on this page (failed loads, script errors) — to find why a player stays empty. */
    private void showLog() {
        StringBuilder b = new StringBuilder();
        synchronized (pageLog) { for (int i = pageLog.size() - 1; i >= 0; i--) b.append(pageLog.get(i)).append("\n\n"); }
        java.util.List<String> bl = adblock.blockedHosts();
        if (!bl.isEmpty()) b.append("🛡 اتمنع: ").append(android.text.TextUtils.join("، ", bl));
        final String text = b.length() == 0 ? "مفيش أخطاء في الصفحة دي" : b.toString();
        new android.app.AlertDialog.Builder(this).setTitle("🧾 سجل الصفحة").setMessage(text)
            .setPositiveButton("تمام", null)
            .setNeutralButton("📋 انسخ", (d, w) -> {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("log", text));
            }).show();
    }

    // ---------------------------------------------------------------- إصلاح الصفحة (لكل دومين)

    /** إصلاحات المواقع: {"host":{"ua":"desk"|"mob","hide":["selector",...]}} — الزوم محفوظ في tz_<host> زي الأول */
    private org.json.JSONObject fixesAll() {
        try { return new org.json.JSONObject(getSharedPreferences(FIX_PREFS, MODE_PRIVATE).getString("m", "{}")); }
        catch (Exception e) { return new org.json.JSONObject(); }
    }

    private org.json.JSONObject fixFor(String host) {
        if (host == null) return new org.json.JSONObject();
        org.json.JSONObject f = fixesAll().optJSONObject(FilterEngine.base(host));
        return f == null ? new org.json.JSONObject() : f;
    }

    private void saveFixFor(String host, org.json.JSONObject f) {
        if (host == null) return;
        try {
            org.json.JSONObject all = fixesAll();
            String b = FilterEngine.base(host);
            if (f == null || f.length() == 0) all.remove(b); else all.put(b, f);
            getSharedPreferences(FIX_PREFS, MODE_PRIVATE).edit().putString("m", all.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void clearFixes(String host) {
        if (host == null) return;
        try {
            org.json.JSONObject all = fixesAll();
            all.remove(FilterEngine.base(host));
            getSharedPreferences(FIX_PREFS, MODE_PRIVATE).edit().putString("m", all.toString()).apply();
        } catch (Exception ignored) { }
        getSharedPreferences("adblock", MODE_PRIVATE).edit().remove(zoomKey()).apply();
    }

    /** قواعد الإخفاء اللي المستخدم عملها بنفسه على الدومين ده — بتتضاف لقواعد القوايم */
    private String fixCss(String host) {
        if (host == null) return "";
        org.json.JSONArray h = fixFor(host).optJSONArray("hide");
        if (h == null || h.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < h.length(); i++) {
            String sel = h.optString(i, "");
            if (sel == null || sel.isEmpty()) continue;
            sb.append(sel).append("{display:none!important}");
        }
        return sb.toString();
    }

    private int hideCount(String host) {
        org.json.JSONArray h = fixFor(host).optJSONArray("hide");
        return h == null ? 0 : h.length();
    }

    private void addHideRule(String host, String sel) {
        if (host == null || sel == null || sel.isEmpty()) return;
        try {
            org.json.JSONObject f = fixFor(host);
            org.json.JSONArray h = f.optJSONArray("hide");
            if (h == null) h = new org.json.JSONArray();
            for (int i = 0; i < h.length(); i++) if (sel.equals(h.optString(i))) return;
            h.put(sel);
            f.put("hide", h);
            saveFixFor(host, f);
        } catch (Exception ignored) { }
    }

    private void delHideRule(String host, String sel) {
        if (host == null || sel == null) return;
        try {
            org.json.JSONObject f = fixFor(host);
            org.json.JSONArray h = f.optJSONArray("hide");
            if (h == null) return;
            org.json.JSONArray out = new org.json.JSONArray();
            for (int i = 0; i < h.length(); i++) if (!sel.equals(h.optString(i))) out.put(h.optString(i));
            if (out.length() == 0) f.remove("hide"); else f.put("hide", out);
            saveFixFor(host, f);
        } catch (Exception ignored) { }
    }

    /** الإخفاء الجديد بيشتغل على الصفحة المفتوحة على طول، من غير إعادة تحميل */
    private void applyHideNow(String sel) {
        if (sel == null || sel.isEmpty()) return;
        web.evaluateJavascript("(function(){try{var s=document.getElementById('sajoFix');if(!s){s=document.createElement('style');s.id='sajoFix';(document.head||document.documentElement).appendChild(s)}s.textContent+="
            + org.json.JSONObject.quote(sel + "{display:none!important}") + "}catch(e){}})()", null);
    }

    /** نسخة الموقع (كمبيوتر / موبايل / العادية) اللي المستخدم اختارها للدومين ده */
    private void applyFixUA(String url) {
        try {
            String host = url == null ? null : Uri.parse(url).getHost();
            String ua = baseUA;
            String mode = fixFor(host).optString("ua", "");
            if ("desk".equals(mode)) ua = DESKTOP_UA;
            else if ("mob".equals(mode)) ua = MOBILE_UA;
            WebSettings st = web.getSettings();
            if (ua != null && !ua.equals(st.getUserAgentString())) st.setUserAgentString(ua);
        } catch (Exception ignored) { }
    }

    /** بيطلّع محدد CSS للعنصر اللي تحت الماوس: تاج، #id، كلاسين، و:nth-of-type لما يلزم */
    private static final String PICK_JS =
        "(function(){function selOf(e){if(!e||e.nodeType!==1||e===document.body||e===document.documentElement)return '';" +
        "var p=[],n=e,d=0;while(n&&n.nodeType===1&&n!==document.body&&n!==document.documentElement&&d<6){" +
        "var t=n.tagName.toLowerCase(),k=t;" +
        "if(n.id&&/^[A-Za-z][\\w-]*$/.test(n.id)){p.unshift('#'+n.id);break}" +
        "var cl='';try{cl=(n.className&&n.className.toString?n.className.toString():'').trim().split(/\\s+/).filter(function(c){return c&&!/^(active|hover|on|show|visible|open|selected|focus)$/i.test(c)}).slice(0,2).join('.')}catch(x){}" +
        "if(cl)k+='.'+cl;" +
        "var par=n.parentElement;if(par){var same=0,idx=0,ch=par.children;for(var i=0;i<ch.length;i++){if(ch[i].tagName===n.tagName){same++;if(ch[i]===n)idx=same}}if(same>1)k+=':nth-of-type('+idx+')'}" +
        "p.unshift(k);n=par;d++}return p.join(' > ')}" +
        "var x=arguments[0],y=arguments[1];var el=document.elementFromPoint(x,y);if(!el)return '{}';" +
        "var s=selOf(el),r=el.getBoundingClientRect();" +
        "return JSON.stringify({sel:s,tag:el.tagName.toLowerCase(),w:Math.round(r.width),h:Math.round(r.height),txt:(el.innerText||el.getAttribute('alt')||el.getAttribute('src')||'').toString().trim().slice(0,60)})})";

    private void pickAtCursor(boolean adReport) {
        if (pageHost == null) { Toast.makeText(this, "افتح موقع الأول", Toast.LENGTH_SHORT).show(); return; }
        if (cursor == null || cursor.x < 0) { Toast.makeText(this, "حرّك الماوس على العنصر الأول وبعدين اختار تاني", Toast.LENGTH_LONG).show(); return; }
        float d = getResources().getDisplayMetrics().density;
        int x = Math.round(Math.max(0, cursor.x) / d), y = Math.round(Math.max(0, cursor.y) / d);
        web.evaluateJavascript(PICK_JS + "(" + x + "," + y + ")", v -> {
            String sel = "", tag = "", txt = "";
            try {
                if (v != null && !v.equals("null")) {
                    Object o = new org.json.JSONTokener(v).nextValue();
                    if (o instanceof String) o = new org.json.JSONTokener((String) o).nextValue();
                    org.json.JSONObject j = (org.json.JSONObject) o;
                    sel = j.optString("sel", ""); tag = j.optString("tag", ""); txt = j.optString("txt", "");
                }
            } catch (Exception ignored) { }
            if (sel.isEmpty()) { Toast.makeText(this, "مفيش عنصر تحت الماوس", Toast.LENGTH_SHORT).show(); return; }
            if (adReport) { learnedAd(sel, tag, txt); return; }
            addHideRule(pageHost, sel);
            applyHideNow(sel);
            Toast.makeText(this, "🙈 اتخبّى واتحفظ للموقع ده: " + sel, Toast.LENGTH_LONG).show();
        });
    }

    /** «إعلان عدّى»: العنصر اللي عدّى بيتحفظ كقاعدة إخفاء للموقع ده + بيتسجل في عدّاد البلاغات */
    private void learnedAd(String sel, String tag, String txt) {
        addHideRule(pageHost, sel);
        applyHideNow(sel);
        try {
            org.json.JSONObject all = new org.json.JSONObject(getSharedPreferences("adrep", MODE_PRIVATE).getString("m", "{}"));
            String b = FilterEngine.base(pageHost);
            org.json.JSONArray arr = all.optJSONArray(b);
            if (arr == null) arr = new org.json.JSONArray();
            arr.put(new org.json.JSONObject().put("sel", sel).put("tag", tag).put("txt", txt).put("at", System.currentTimeMillis()));
            all.put(b, arr);
            getSharedPreferences("adrep", MODE_PRIVATE).edit().putString("m", all.toString()).apply();
        } catch (Exception ignored) { }
        Toast.makeText(this, "🚩 اتبلّغ — الإعلان ده مش هيظهر تاني على الموقع ده", Toast.LENGTH_LONG).show();
    }

    // ---------------------------------------------------------------- عدّاد الإعلانات و«إعلان عدّى»

    /** sajo-antidetect: الموقع اعترض على الحجب — منيو الموقع فيه «اقفل المنع على الموقع ده بس» (آخر حل) */
    private void showWallChip() {
        if (adChip == null) return;
        adChip.setText("\u26a0 الموقع بيعترض على الحجب — من منيو الموقع: «اقفل المنع على الموقع ده بس»");
        adChip.setVisibility(View.VISIBLE);
        adChip.bringToFront();
        adChip.removeCallbacks(hideAdChip);
        adChip.postDelayed(hideAdChip, 15000);
    }

    private void buildAdChip() {
        float d = getResources().getDisplayMetrics().density;
        adChip = new android.widget.TextView(this);
        adChip.setTextColor(0xFFFFFFFF);
        adChip.setTextSize(isTv ? 16 : 13);
        adChip.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xB3123A2E); bg.setCornerRadius(14 * d); bg.setStroke((int) (1.5f * d), 0x8055D6A0);
        adChip.setBackground(bg);
        adChip.setPadding((int) (12 * d), (int) (5 * d), (int) (12 * d), (int) (5 * d));
        adChip.setFocusable(false);
        adChip.setClickable(false);
        adChip.setAlpha(0.92f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.END);
        lp.setMargins(0, (int) (18 * d), (int) (18 * d), 0);
        adChip.setVisibility(View.GONE);
        root.addView(adChip, lp);
    }

    /** بيتحدّث بعد كل صفحة: «اتمنع N» وبيختفي لوحده بعد شوية (مش بياخد فوكس، الريموت مش بيتلخبط) */
    private void showAdChip() {
        if (adChip == null || adblock == null) return;
        final int n = adblock.count();
        adChipN = n;
        runOnUiThread(() -> {
            if (n <= 0) { adChip.setVisibility(View.GONE); return; }
            adChip.setText("🛡 اتمنع " + n);
            adChip.setVisibility(View.VISIBLE);
            adChip.bringToFront();
            adChip.removeCallbacks(hideAdChip);
            adChip.postDelayed(hideAdChip, 8000);
        });
    }

    private int reportCount(String host) {
        try {
            org.json.JSONArray a = new org.json.JSONObject(getSharedPreferences("adrep", MODE_PRIVATE).getString("m", "{}")).optJSONArray(FilterEngine.base(host));
            return a == null ? 0 : a.length();
        } catch (Exception e) { return 0; }
    }

    private void showAdMenu() {
        if (pageHost == null) { Toast.makeText(this, "افتح موقع الأول", Toast.LENGTH_SHORT).show(); return; }
        final int n = adblock.count(), rep = reportCount(pageHost);
        String[] items = {
            "🚩 إعلان عدّى — علّمني عليه (بيتحفظ للموقع ده)",
            "👀 شوف السيرفرات اللي اتمنعت (" + adblock.blockedHosts().size() + ")",
            "🧾 بلاغاتي على الموقع ده (" + rep + ")",
            "↩️ ارجع لبلاغ سابق وامسحه"
        };
        new android.app.AlertDialog.Builder(this)
            .setTitle("🛡 الإعلانات: اتمنع " + n + " على الصفحة دي")
            .setItems(items, (dlg, w) -> {
                switch (w) {
                    case 0:
                        Toast.makeText(this, "حرّك الماوس على الإعلان اللي عدّى وبعدين اختار البلاغ", Toast.LENGTH_LONG).show();
                        pickAtCursor(true);
                        break;
                    case 1: {
                        StringBuilder b = new StringBuilder();
                        for (String h : adblock.blockedHosts()) b.append("• ").append(h).append("\n");
                        if (b.length() == 0) b.append("مفيش حاجة اتمنعت على الصفحة دي");
                        new android.app.AlertDialog.Builder(this).setTitle("👀 اللي اتمنع").setMessage(b.toString()).setPositiveButton("تمام", null).show();
                        break;
                    }
                    case 2: showReports(pageHost); break;
                    case 3: showReports(pageHost); break;
                }
            })
            .show();
    }

    private void showReports(final String host) {
        final org.json.JSONArray arr;
        try {
            arr = new org.json.JSONObject(getSharedPreferences("adrep", MODE_PRIVATE).getString("m", "{}")).optJSONArray(FilterEngine.base(host));
        } catch (Exception e) { return; }
        if (arr == null || arr.length() == 0) {
            Toast.makeText(this, "مفيش بلاغات على الموقع ده", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] items = new String[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONObject o = arr.optJSONObject(i);
            String t = o == null ? "" : o.optString("txt", "");
            if (t.length() > 40) t = t.substring(0, 40);
            items[i] = "🚩 " + (t.isEmpty() ? (o == null ? "بلاغ" : o.optString("tag", "بلاغ")) : t);
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("🧾 بلاغاتي على " + FilterEngine.base(host))
            .setItems(items, (dlg, w) -> {
                org.json.JSONObject o = arr.optJSONObject(w);
                if (o == null) return;
                String sel = o.optString("sel", "");
                delHideRule(host, sel);
                try {
                    org.json.JSONArray out = new org.json.JSONArray();
                    for (int i = 0; i < arr.length(); i++) if (i != w) out.put(arr.optJSONObject(i));
                    org.json.JSONObject all = new org.json.JSONObject(getSharedPreferences("adrep", MODE_PRIVATE).getString("m", "{}"));
                    if (out.length() == 0) all.remove(FilterEngine.base(host)); else all.put(FilterEngine.base(host), out);
                    getSharedPreferences("adrep", MODE_PRIVATE).edit().putString("m", all.toString()).apply();
                } catch (Exception ignored) { }
                Toast.makeText(this, "البلاغ اتشال وقاعدة الإخفاء بتاعته اتمسحت", Toast.LENGTH_LONG).show();
                web.reload();
            })
            .show();
    }

    // ---------------------------------------------------------------- كمّل من مكانك (سكرول)

    private org.json.JSONObject resumeAll() {
        try { return new org.json.JSONObject(getSharedPreferences("resume", MODE_PRIVATE).getString("m", "{}")); }
        catch (Exception e) { return new org.json.JSONObject(); }
    }

    /** مكان السكرول المحفوظ للصفحة دي (0 = مفيش) */
    private int scrollAtFor(String url) {
        if (url == null) return 0;
        org.json.JSONObject o = resumeAll().optJSONObject(url);
        return o == null ? 0 : o.optInt("y", 0);
    }

    private void saveScrollFor(String url, int y) {
        if (url == null) return;
        try {
            org.json.JSONObject all = resumeAll();
            org.json.JSONObject o = all.optJSONObject(url);
            if (o == null) o = new org.json.JSONObject();
            o.put("y", y);
            o.put("at", System.currentTimeMillis());
            all.put(url, o);
            // آخر ٢٠٠ صفحة بس
            while (all.length() > 200) {
                String oldest = null; long oa = Long.MAX_VALUE;
                java.util.Iterator<String> it = all.keys();
                while (it.hasNext()) { String k = it.next(); org.json.JSONObject w = all.optJSONObject(k); long t = w == null ? 0 : w.optLong("at"); if (t < oa) { oa = t; oldest = k; } }
                if (oldest == null) break;
                all.remove(oldest);
            }
            getSharedPreferences("resume", MODE_PRIVATE).edit().putString("m", all.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void forgetScroll(String url) {
        if (url == null) return;
        try {
            org.json.JSONObject all = resumeAll();
            all.remove(url);
            getSharedPreferences("resume", MODE_PRIVATE).edit().putString("m", all.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** «ابدأ من الأول»: بيمسح آخر موضع للصفحة دي (سكرول وفيديو) ويرجّع الفيديو للصفر */
    private void startOver() {
        final String url = web.getUrl();
        if (url == null) return;
        forgetScroll(url);
        try {
            org.json.JSONObject all = watchAll();
            all.remove(url);
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", all.toString()).apply();
        } catch (Exception ignored) { }
        web.evaluateJavascript("(function(){try{window.scrollTo(0,0);var vs=document.querySelectorAll('video');" +
            "for(var i=0;i<vs.length;i++){try{vs[i].currentTime=0}catch(e){}}return 'ok'}catch(e){return 'no'}})()", null);
        Toast.makeText(this, "⏮ الصفحة رجعت من الأول — آخر موضع اتمسح", Toast.LENGTH_LONG).show();
    }

    private void showFixMenu() {
        if (pageHost == null) { Toast.makeText(this, "افتح موقع الأول", Toast.LENGTH_SHORT).show(); return; }
        final String host = pageHost;
        org.json.JSONObject f = fixFor(host);
        String ua = f.optString("ua", "");
        final int z = getSharedPreferences("adblock", MODE_PRIVATE).getInt(zoomKey(), 100);
        final int n = hideCount(host);
        final String[] items = {
            "🔠 كبّر الكلام (دلوقتي " + z + "٪)",
            "🔡 صغّر الكلام",
            "↩️ رجّع حجم الكلام ١٠٠٪",
            "desk".equals(ua) ? "🖥 نسخة الكمبيوتر شغالة (رجّعها عادية)" : "🖥 افتح الموقع بنسخة الكمبيوتر",
            "🙈 اخفي العنصر اللي تحت الماوس (وافتكره للموقع ده)",
            "🧾 إصلاحاتي على الموقع ده (" + n + " عنصر مخفي)"
        };
        new android.app.AlertDialog.Builder(this)
            .setTitle("🛠 إصلاح " + FilterEngine.base(host))
            .setItems(items, (dlg, w) -> {
                switch (w) {
                    case 0: zoomText(10); break;
                    case 1: zoomText(-10); break;
                    case 2: {
                        getSharedPreferences("adblock", MODE_PRIVATE).edit().putInt(zoomKey(), 100).apply();
                        web.getSettings().setTextZoom(100);
                        Toast.makeText(this, "حجم الكلام رجع ١٠٠٪", Toast.LENGTH_SHORT).show();
                        break;
                    }
                    case 3: {
                        try {
                            org.json.JSONObject nf = fixFor(host);
                            if ("desk".equals(ua)) nf.remove("ua"); else nf.put("ua", "desk");
                            saveFixFor(host, nf);
                        } catch (Exception ignored) { }
                        Toast.makeText(this, "desk".equals(ua) ? "رجعت النسخة العادية — بعيد التحميل" : "الموقع هيفتح بنسخة الكمبيوتر", Toast.LENGTH_LONG).show();
                        applyFixUA(web.getUrl());
                        web.reload();
                        break;
                    }
                    case 4: pickAtCursor(false); break;
                    case 5: showFixesList(host); break;
                }
            })
            .show();
    }

    private void showFixesList(final String host) {
        org.json.JSONObject f = fixFor(host);
        final org.json.JSONArray h = f.optJSONArray("hide");
        final String ua = f.optString("ua", "");
        final int z = getSharedPreferences("adblock", MODE_PRIVATE).getInt(zoomKey(), 100);
        int cnt = h == null ? 0 : h.length();
        String[] items = new String[cnt + 2];
        for (int i = 0; i < cnt; i++) items[i] = "❌ " + h.optString(i);
        items[cnt] = "↩️ رجّع كل حاجة زي الأول على " + FilterEngine.base(host);
        items[cnt + 1] = "ℹ النسخة: " + ("desk".equals(ua) ? "كمبيوتر" : "عادية") + " · حجم الكلام " + z + "٪";
        new android.app.AlertDialog.Builder(this)
            .setTitle("🧾 إصلاحاتي على " + FilterEngine.base(host))
            .setItems(items, (dlg, w) -> {
                if (w < cnt) {
                    delHideRule(host, h.optString(w));
                    Toast.makeText(this, "اتشال — هيتطبق مع إعادة التحميل", Toast.LENGTH_SHORT).show();
                    web.reload();
                } else if (w == cnt) {
                    clearFixes(host);
                    applyFixUA(web.getUrl());
                    Toast.makeText(this, "كل إصلاحات الموقع اتشالت", Toast.LENGTH_LONG).show();
                    web.reload();
                }
            })
            .show();
    }

    // ---- sajo-zoom: the black bars of a cinema-wide film
    /** forced zoom is for this page only: on the next film it would cut a picture that has no bars */
    private volatile boolean zoomForced = false;
    private int zoomMode() {
        if (!isTv) return 0;
        return zoomForced ? 3 : getSharedPreferences("adblock", MODE_PRIVATE).getInt("vzoom", 0);
    }
    private static final String[] ZOOM_NAMES = {"عادي (الصورة كاملة)", "تكبير نص نص (سواد أقل)", "تكبير كامل (من غير سواد)", "تكبير إجباري للفيلم ده بس (لو السواد لسه موجود)"};
    private void showZoomMenu() {
        new android.app.AlertDialog.Builder(this).setTitle("🔍 حجم الصورة")
            .setSingleChoiceItems(ZOOM_NAMES, zoomMode(), (d, w) -> {
                zoomForced = w == 3;
                if (w < 3) getSharedPreferences("adblock", MODE_PRIVATE).edit().putInt("vzoom", w).apply();
                Toast.makeText(this, "🔍 " + ZOOM_NAMES[w], Toast.LENGTH_SHORT).show();
                d.dismiss();
            }).show();
    }

    // ---- sajo-mouse: he chooses who has the remote over a full-screen film: the film (OK = pause, arrows = 30 s)
    //      or the mouse (arrows move it, OK presses the player's own buttons). Kept until he changes it.
    private boolean mouseFree() { return isTv && getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("mousefree", false); }
    private boolean filmOk = false;
    /** OK held over a film / over a page: the menu opens */
    private final Runnable filmHold = () -> { if (filmOk) { filmOk = false; if (filmOn()) showSiteMenu(); } };
    private final Runnable okHold = () -> { if (!longPressed && (!atHome() || ytIn())) { longPressed = true; showSiteMenu(); } };
    /** a site's film fills the screen on the TV (our own player on the launcher has its own menu) */
    private boolean filmOn() { return isTv && (ytIn() || (!atHome() && (customView != null || playerMode()))); }
    /** sajo-ytin: a YouTube video opened inside Sajo (continue watching, search). It plays in a frame on the launcher's
        own page, so it needs what a site's film gets: the ±30 line, held OK's menu, the two buttons. */
    private boolean ytIn() { return ytEmbed && pagePlayer && atHome(); }
    private void showYtInMenu() {
        new android.app.AlertDialog.Builder(this).setTitle("يوتيوب")
            .setItems(new String[]{mouseFree() ? "🖱 تحرير الماوس في الفيلم: شغال (اقفله)" : "🖱 تحرير الماوس في الفيلم: مقفول (شغّله)",
                    "🔍 حجم الصورة: " + ZOOM_NAMES[zoomMode()], "⏭ تخطي المقدمة والسرعة", "✕ اقفل الفيديو"}, (d, w) -> {
                if (w == 0) setMouseFree(!mouseFree());
                else if (w == 1) showZoomMenu();
                else if (w == 2) askStrip(true);
                else web.evaluateJavascript("window.__sajoYtClose&&__sajoYtClose()", null);
            }).show();
    }

    // ---- sajo-strip (TV only): two buttons over a site's film, top left: skip the intro (+85 s a press) and the speed.
    //      They show for 4 s when the remote is used, Up goes to them, Down or Back leaves. They come only if the site's
    //      player answers us, so there is never a button that does nothing. YouTube has its own.
    private static final int[] SPEEDS = {100, 125, 150, 200};
    private android.widget.LinearLayout strip;
    private android.widget.TextView stripSkip, stripSpeed;
    private int stripFocus = -1, stripRate = 100, stripEat = 0;
    private long stripAsked = 0;
    private boolean stripWant = false;
    private final Runnable stripHide = () -> { stripFocus = -1; if (strip != null) strip.setVisibility(View.GONE); };

    private void askStrip(boolean focus) {
        if (!filmOn() || ytHost()) return;
        stripAsked = SystemClock.uptimeMillis(); stripWant = focus;
        seekAct("ask", 0);
    }

    private void stripAnswer(double rate) {
        if (stripAsked == 0 || SystemClock.uptimeMillis() - stripAsked > 2000 || !filmOn()) return;
        stripRate = (int) Math.round(rate * 100);
        if (stripWant) { stripWant = false; stripFocus = 0; }
        if (strip == null) {
            float d = getResources().getDisplayMetrics().density;
            strip = new android.widget.LinearLayout(this);
            strip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            stripSkip = zoomButton("⏭ تخطي المقدمة"); stripSpeed = zoomButton("");
            android.widget.LinearLayout.LayoutParams a = new android.widget.LinearLayout.LayoutParams(-2, -2);
            a.rightMargin = (int) (10 * d);
            strip.addView(stripSkip, a);
            strip.addView(stripSpeed, new android.widget.LinearLayout.LayoutParams(-2, -2));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.LEFT);
            lp.topMargin = (int) (28 * d); lp.leftMargin = (int) (28 * d);
            root.addView(strip, lp);
        }
        stripDraw();
        strip.setVisibility(View.VISIBLE);
        strip.bringToFront();
        stripKeep();
    }

    private void stripKeep() { root.removeCallbacks(stripHide); root.postDelayed(stripHide, 4000); }

    private void stripDraw() {
        String n = stripRate % 100 == 0 ? "" + stripRate / 100 : ("" + stripRate / 100.0);
        stripSpeed.setText("⏩ السرعة \u2066" + n + "×\u2069");
        android.widget.TextView[] bs = {stripSkip, stripSpeed};
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < bs.length; i++) {
            android.graphics.drawable.GradientDrawable bg = (android.graphics.drawable.GradientDrawable) bs[i].getBackground();
            boolean on = i == stripFocus;
            bg.setColor(on ? 0xFFFFFFFF : 0xB3000000); bg.setStroke((int) (1.5f * d), on ? 0xFFFFFFFF : 0x66FFFFFF);
            bs[i].setTextColor(on ? 0xFF000000 : 0xFFFFFFFF);
        }
    }

    /** true = the key was for the two buttons */
    private boolean stripKey(KeyEvent e, int code) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (!down && stripEat == code) { stripEat = 0; return true; }   // the release of a press that was ours
        if (down && stripEat == code && e.getRepeatCount() > 0) return true;                 // still held
        if (down) stripEat = 0;
        if (!filmOn() || ytHost()) { if (strip != null && strip.getVisibility() == View.VISIBLE) stripHide.run(); return false; }
        if (stripFocus < 0) {
            if (code != KeyEvent.KEYCODE_DPAD_UP || mouseFree()) return false;
            if (down) stripEat = code;
            if (!down || e.getRepeatCount() > 0) return true;
            final long at = SystemClock.uptimeMillis();
            askStrip(true);
            root.postDelayed(() -> {   // nobody answered: Up does what it always did
                if (!stripWant || stripAsked < at || !filmOn()) return;
                stripWant = false;
                cursor.setVisibility(View.VISIBLE);
                boolean fs; synchronized (fsBoxes) { fs = !fsBoxes.isEmpty(); }
                if (stretched && fs) snapFs(code); else freeMove(code, 0);
            }, 600);
            return true;
        }
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (!ok && code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT && code != KeyEvent.KEYCODE_DPAD_UP
                && code != KeyEvent.KEYCODE_DPAD_DOWN && code != KeyEvent.KEYCODE_BACK) return false;
        if (!down) return true;
        stripEat = code;
        if (e.getRepeatCount() > 0) return true;
        if (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_BACK) { root.removeCallbacks(stripHide); stripHide.run(); return true; }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT) stripFocus = 0;
        else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) stripFocus = 1;
        else if (ok && stripFocus == 0) { seekAct("rel", 85); showMediaBar("⏭ قدّام ٨٥ ثانية"); }
        else if (ok) {
            int next = SPEEDS[0];
            for (int sp : SPEEDS) if (sp > stripRate) { next = sp; break; }
            stripAsked = SystemClock.uptimeMillis();   // the page answers with the speed it really took
            seekAct("speed", next);
        }
        stripDraw();
        stripKeep();
        return true;
    }

    private void filmToggle(int code) {
        if (ytHost()) ytMediaCmd("toggle", 0, code); else seekAct("toggle", 0);
        showMediaBar(L_TOGGLE);
        long now = SystemClock.uptimeMillis();
        if (customView == null && now - lastMediaOk < 450) { if (atHome()) seekAct("full", 0); else refit(); lastMediaOk = 0; }   // OK twice quickly: fill the screen again
        else lastMediaOk = now;
    }

    private void setMouseFree(boolean on) {
        getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("mousefree", on).apply();
        cursor.ring = null;
        stopGlide();
        if (filmOn()) {
            if (on) {
                hideBar.run();
                cursor.x = root.getWidth() / 2f; cursor.y = root.getHeight() * 0.7f;
                cursor.setVisibility(View.VISIBLE); cursor.bringToFront(); cursor.invalidate();
                web.post(this::hoverAtCursorNow);   // most players show their buttons when the mouse moves
            } else cursor.setVisibility(View.GONE);
        }
        Toast.makeText(this, on ? "🖱 الماوس متحرر: في الفيلم الأسهم تحركه وOK يدوس" : "🎬 الريموت رجع للفيلم: OK إيقاف وتشغيل، والأسهم ٣٠ ثانية", Toast.LENGTH_LONG).show();
    }

    private void showSiteMenu() {
        if (ytIn()) { showYtInMenu(); return; }
        final String url = web.getUrl();
        final String title = web.getTitle() == null ? "" : web.getTitle();
        if (url == null) return;
        String[] list = {
            "⬅ الصفحة اللي قبلها",
            "🏠 الرئيسية",
            "➕ أضف لمواقعي (الموقع كله أو الصفحة دي بس)",
            "▶ احفظ الصفحة دي في تكملة المشاهدة",
            "📋 انسخ الرابط",
            "📑 اعرض الصفحة اللي اتفتحت في الخلفية",
            "🛡 مانع الإعلانات: " + (adblock.enabled() ? "شغال (اقفله)" : "مقفول (شغّله)"),
            adblock.isAllowed(pageHost) ? "🛡 رجّع المنع على الموقع ده" : "✅ اقفل المنع على الموقع ده بس",
            snapMode() ? "🔲 الأسهم: بتنط من زرار لزرار (خليها ماوس بس)" : "🖱 الأسهم: ماوس بس (خليها تنط من زرار لزرار)",
            "🌐 افتح الصفحة دي في متصفح تاني",
            "ℹ معلومات",
            "🔍 المشغّل مش شغال؟ شوف اللي اتمنع في الصفحة دي",
            "🧾 سجل أخطاء الصفحة",
            "🧹 شيل الإعلان اللي تحت الماوس",
            "🔬 افحص اللي تحت الماوس (صوّرهولي)",
            autoFs() ? "⛶ ملء الشاشة أول ما أدوس على المشغّل: شغال (اقفله)" : "⛶ ملء الشاشة أول ما أدوس على المشغّل: مقفول (شغّله)",
            !isTv ? "ℹ أدوات المواقع شغالة على الموبايل" : fullMode() ? "🧪 أدوات المواقع الجديدة على البوكس: شغالة (اقفلها)" : "🧪 أدوات المواقع الجديدة على البوكس: مقفولة (شغّلها)",
            !isTv ? "ℹ يوتيوب على الموبايل بشكله العادي" : ytTv() ? "📺 يوتيوب بواجهة التليفزيون: شغالة (رجّع الشكل العادي)" : "📺 يوتيوب بواجهة التليفزيون: مقفولة (شغّلها)",
            (castSession != null && castSession.isConnected()) ? "📺 الكاست شغال على شاشة تانية…" : "📺 كاست: ابعت الفيديو ده على شاشة تانية",
            "🛠 إصلاح الصفحة (زوم، نسخة الكمبيوتر، اخفي عنصر)",
            "🛡 الإعلانات على الصفحة دي (اتمنع " + adblock.count() + ")",
            "⏮ ابدأ الصفحة دي من الأول (امسح آخر موضع)"
        };
        /* sajo-zoom, sajo-mouse: two lines on top on the TV; the other lines keep their order */
        java.util.ArrayList<String> lines = new java.util.ArrayList<>(java.util.Arrays.asList(list));
        final boolean stripLine = filmOn() && !ytHost();   /* sajo-strip: the way in when the arrows belong to the mouse */
        final int top = isTv ? (stripLine ? 3 : 2) : 0;
        if (isTv) {
            lines.add(0, mouseFree() ? "🖱 تحرير الماوس في الفيلم: شغال (اقفله)" : "🖱 تحرير الماوس في الفيلم: مقفول (شغّله)");
            lines.add(1, "🔍 حجم الصورة: " + ZOOM_NAMES[zoomMode()]);
            if (stripLine) lines.add(2, "⏭ تخطي المقدمة والسرعة");
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle(Uri.parse(url).getHost())
            .setItems(lines.toArray(new String[0]), (dlg, picked) -> {
                if (picked < top) { if (picked == 0) setMouseFree(!mouseFree()); else if (picked == 1) showZoomMenu(); else askStrip(true); return; }
                final int which = picked - top;
                switch (which) {
                    case 0: goBackPage(); break;
                    case 1: web.loadUrl(HOME); break;
                    case 2: {
                        // the whole site (its home page) or exactly this page / tab
                        final String root = Uri.parse(url).getScheme() + "://" + Uri.parse(url).getHost() + "/";
                        new android.app.AlertDialog.Builder(this).setTitle("➕ تضيف إيه لمواقعي؟")
                            .setItems(new String[]{"🏠 الموقع كله (صفحته الرئيسية)", "📌 الصفحة دي بالظبط (القسم/التبويب ده)"}, (d2, w2) -> {
                                String target = w2 == 0 ? root : url;
                                // the site's own icon goes on the tile by itself
                                web.evaluateJavascript(ICON_JS, ic -> {
                                    String icon = "";
                                    try { icon = ic == null || ic.equals("null") ? "" : (String) new org.json.JSONTokener(ic).nextValue(); } catch (Exception ignored) { }
                                    pendingAdd = "quickAdd('site'," + org.json.JSONObject.quote(target) + "," + org.json.JSONObject.quote(title) + "," + org.json.JSONObject.quote(icon) + ")";
                                    web.loadUrl(HOME);
                                });
                            }).show();
                        break;
                    }
                    case 3: {
                        String kind = which == 2 ? "site" : "cont";
                        String target = which == 2 ? Uri.parse(url).getScheme() + "://" + Uri.parse(url).getHost() + "/" : url;
                        pendingAdd = "quickAdd(" + org.json.JSONObject.quote(kind) + "," + org.json.JSONObject.quote(target) + "," + org.json.JSONObject.quote(title) + ")";
                        web.loadUrl(HOME);
                        break;
                    }
                    case 4: {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("url", url));
                        Toast.makeText(this, "📋 اتنسخ: " + url, Toast.LENGTH_LONG).show();
                        break;
                    }
                    case 5:
                        if (bgUrl == null) Toast.makeText(this, "مفيش صفحة اتفتحت في الخلفية", Toast.LENGTH_SHORT).show();
                        else { String go = bgUrl; bgUrl = null; web.loadUrl(go); }
                        break;
                    case 6:
                        adblock.setEnabled(!adblock.enabled());
                        Toast.makeText(this, adblock.enabled() ? "🛡 مانع الإعلانات اشتغل" : "مانع الإعلانات اتقفل", Toast.LENGTH_SHORT).show();
                        web.reload();
                        break;
                    case 7:
                        adblock.toggleAllow(pageHost);
                        Toast.makeText(this, adblock.isAllowed(pageHost) ? "✅ المنع اتقفل على الموقع ده" : "🛡 المنع رجع على الموقع ده", Toast.LENGTH_SHORT).show();
                        web.reload();
                        break;
                    case 8: {
                        boolean sn = !snapMode();
                        getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("snap", sn).apply();
                        Toast.makeText(this, sn ? "🔲 الأسهم بتنط من زرار لزرار — اضغط مطوّل للماوس الحر" : "🖱 الأسهم بقت ماوس بس", Toast.LENGTH_LONG).show();
                        break;
                    }
                    case 9: openExternal(url); break;
                    case 10: {
                        String wv = "?";
                        try { if (Build.VERSION.SDK_INT >= 26) wv = WebView.getCurrentWebViewPackage().versionName; } catch (Exception ignored) { }
                        new android.app.AlertDialog.Builder(this).setTitle("ℹ معلومات")
                            .setMessage("Sajo TV نسخة " + Updater.myCode(this) + "\nأندرويد " + Build.VERSION.RELEASE + "\nWebView " + wv +
                                "\nقواعد منع الإعلانات: " + (adblock.ready ? adblock.rules() + " قاعدة (EasyList + uBlock + القايمة العربية)" : "لسه بتتحمّل…") +
                                "\nالإخفاء جوه المشغّلات: " + (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) ? "شغال ✅" : "مش مدعوم ❌ (حدّث Android System WebView)"))
                            .setPositiveButton("تمام", null).show();
                        break;
                    }
                    case 11: showBlocked(); break;
                    case 12: showLog(); break;
                    case 13: zapAtCursor(); break;
                    case 14: probeAtCursor(); break;
                    case 17: {
                        if (!isTv) break;
                        boolean on = !ytTv();
                        getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("yttv2", on).apply();
                        if (!on && baseUA != null) web.getSettings().setUserAgentString(baseUA);
                        Toast.makeText(this, on ? "📺 يوتيوب هيفتح بواجهة التليفزيون" : "يوتيوب هيفتح بشكله العادي", Toast.LENGTH_SHORT).show();
                        if (pageHost != null && isYt(pageHost)) web.loadUrl(on ? "https://www.youtube.com/tv#/" : "https://m.youtube.com/");
                        break;
                    }
                    case 16: {
                        if (!isTv) break;
                        boolean on = !fullMode();
                        getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("boxfull", on).commit();
                        Toast.makeText(this, on ? "🧪 اتشغّلت — التطبيق هيفتح من جديد" : "اتقفلت — التطبيق هيفتح من جديد", Toast.LENGTH_SHORT).show();
                        web.postDelayed(this::recreate, 800);
                        break;
                    }
                    case 15: {
                        boolean on = !autoFs();
                        getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("autofs", on).apply();
                        Toast.makeText(this, on ? "⛶ هيملا الشاشة أول ما تدوس على المشغّل" : "ملء الشاشة التلقائي اتقفل", Toast.LENGTH_SHORT).show();
                        break;
                    }
                    case 19: showFixMenu(); break;
                    case 20: showAdMenu(); break;
                    case 21: startOver(); break;
                    case 18: {
                        if (castSession != null && castSession.isConnected()) {
                            new android.app.AlertDialog.Builder(this).setTitle("📺 الكاست")
                                .setItems(new String[]{"📺 ابعت الفيديو الحالي", "⏹ اقفل الكاست"}, (d3, w3) -> { if (w3 == 0) castVideo(); else castStop(); }).show();
                        } else castVideo();
                        break;
                    }
                }
            })
            .show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == FILE_REQ && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCallback = null;
            return;
        }
        if (req == VOICE_REQ) {   /* sajo-yt1368 */
            String txt = null;
            if (res == RESULT_OK && data != null) {
                java.util.ArrayList<String> rr = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
                if (rr != null && !rr.isEmpty()) txt = rr.get(0);
            }
            final String t2 = txt;
            runOnUiThread(new Runnable() { public void run() {
                try { web.evaluateJavascript("window.__sajoVoice&&window.__sajoVoice(" + org.json.JSONObject.quote(t2 == null ? "" : t2) + ")", null); } catch (Exception ignored) { }
            } });
            return;
        }
        if (req == SCAN_REQ) {
            String qr = (res == RESULT_OK && data != null) ? data.getStringExtra("qr") : null;
            String url = qrToUrl(qr);
            if (url == null) {
                scanForSync = false;
                if (qr != null) Toast.makeText(this, "الكود ده مش كود ساجو", Toast.LENGTH_SHORT).show();
                return;
            }
            if (scanForSync) { scanForSync = false; wifiPaired(url); return; }   /* sajo-wifi */
            saveTv(url);
            openRemoteView(url);
            return;
        }
        super.onActivityResult(req, res, data);
    }

    private static final int SCAN_REQ = 4711;
    private static final int VOICE_REQ = 4712;   /* sajo-yt1368 */
    private static final int SCAN_PERM = 4712;

    private void startQrScan() {
        try {
            if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.CAMERA}, SCAN_PERM);
                return;
            }
            startActivityForResult(new Intent(this, ScannerActivity.class), SCAN_REQ);
        } catch (Throwable t) {
            Toast.makeText(this, "مش قادر أفتح الكاميرا", Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == SCAN_PERM && res != null && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startQrScan();
    }

    private void saveTv(String url) { getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("tvUrl", url).apply(); }

    private void openRemoteView(String url) {
        try {
            Intent i = new Intent(this, RemoteViewActivity.class);
            i.putExtra("url", url);
            startActivity(i);
        } catch (Throwable ignored) { }
    }

    private String qrToUrl(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.startsWith("http://") || t.startsWith("https://")) return t;
        if (t.startsWith("sajo://")) return "http://" + t.substring(7);
        return null;
    }

    /** بيدور على التلفزيون على نفس الشبكة بالبث، وبيرجّع رابط الريموت. */
    private String discoverTv(String pin) {
        java.net.DatagramSocket so = null;
        try {
            so = new java.net.DatagramSocket();
            so.setBroadcast(true);
            so.setSoTimeout(1800);
            byte[] out = "SAJO?".getBytes("UTF-8");
            java.net.DatagramPacket p = new java.net.DatagramPacket(out, out.length, java.net.InetAddress.getByName("255.255.255.255"), 47823);
            so.send(p);
            byte[] buf = new byte[1024];
            java.net.DatagramPacket in = new java.net.DatagramPacket(buf, buf.length);
            so.receive(in);
            String s = new String(in.getData(), 0, in.getLength(), "UTF-8");
            if (s.indexOf("SAJO") < 0) return null;
            String ip = in.getAddress().getHostAddress();
            int port = 8765;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"port\":(\\d+)").matcher(s);
            if (m.find()) port = Integer.parseInt(m.group(1));
            String usePin = pin == null ? "" : pin.trim();
            if (usePin.length() == 0) {
                m = java.util.regex.Pattern.compile("\"pin\":\"?(\\d+)").matcher(s);
                if (m.find()) usePin = m.group(1);
            }
            return "http://" + ip + ":" + port + "/?k=" + usePin;
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (so != null) so.close(); } catch (Throwable ignored) { }
        }
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); web.saveState(o); }
    // ---- box: YouTube's TV interface (youtube.com/tv) — the remote drives it directly, like the YouTube app
    private String baseUA;
    private static final String TV_UA = "Mozilla/5.0 (Linux; Android 9; SMART-TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 Cobalt/25.lts.30.1034943-gold (unlike Gecko) v8/8.8.278.17-jit gles Starboard/15, SystemIntegratorName_TV_2025/FirmwareVersion (Brand, Model, Wired)";
    private boolean ytTv() { return isTv && getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("yttv2", true); }
    private static boolean isYt(String host) { return host != null && (host.equals("youtube.com") || host.endsWith(".youtube.com") || host.equals("youtu.be")); }

    /** Sites a page may jump to and stay in front: the big platforms and the player libraries' servers.
     *  A jump anywhere else after a tap (a popunder ad) opens behind like a popup. Extend this if a site's own flow breaks. */
    private static final String[] NAV_OK = {"youtube.com", "youtu.be", "google.com", "googleapis.com", "gstatic.com", "googlevideo.com",
            "facebook.com", "instagram.com", "tiktok.com", "netflix.com", "ysscores.com",
            "freex2line.online", "cimanow.cc", "qesen.net", "krmzi.org",
            "jwpcdn.com", "jwplayer.com", "jwpsrv.com", "jwplatform.com", "jsdelivr.net", "cloudflare.com", "unpkg.com"};
    private static boolean navAllowed(String host) {
        for (String d : NAV_OK) if (FilterEngine.onDomain(host, d)) return true;
        return false;
    }
    /** sajo-media2: any page on a youtube host where the remote should drive the video itself. */
    private boolean ytHost() {
        String u = web == null ? null : web.getUrl();
        return u != null && isYt(Uri.parse(u).getHost());
    }

    private String ytKind() {
        String u = web == null ? null : web.getUrl();
        if (u == null) return "none";
        Uri x = Uri.parse(u);
        String p = x.getPath() == null ? "" : x.getPath();
        boolean watch = u.contains("/watch");
        if (p.startsWith("/tv")) return watch ? "tv/watch" : "tv";
        if (p.startsWith("/embed")) return "embed";
        return watch ? "watch" : "page";
    }

    private volatile String lastYt = "";

    /** sajo-media: a youtube watch page (the mobile player the app routes to). */
    private boolean ytWatchPage() {
        String u = web == null ? null : web.getUrl();
        if (u == null || !u.contains("/watch")) return false;
        return isYt(Uri.parse(u).getHost());
    }

    /** sajo-media: play/pause and 30s seeks on the video of the page on screen. */
    private void ytMediaCmd(String op, int d, int fallbackKey) {
        String js = "(function(){"
            + "var C=window.__sajoYtCtl||(window.__sajoYtCtl={paused:null,t:null});"
            + "if(!C.wired){C.wired=true;window.addEventListener('message',function(e){try{var m=(typeof e.data==='string')?JSON.parse(e.data):e.data;if(!m)return;"
            + "if(m.event==='onStateChange'&&typeof m.info==='number')C.paused=(m.info!==1);"
            + "if(m.event==='infoDelivery'&&m.info){if(typeof m.info.playerState==='number')C.paused=(m.info.playerState!==1);if(typeof m.info.currentTime==='number')C.t=m.info.currentTime;}}catch(err){}});}"
            + "function deep(root,out){try{var v=root.querySelector&&root.querySelector('video');if(v)out.push(v);"
            + "var fr=root.querySelectorAll?root.querySelectorAll('iframe'):[];for(var j=0;j<fr.length;j++){try{var dr=fr[j].contentDocument;if(dr)deep(dr,out);}catch(err){}}"
            + "var all=root.querySelectorAll?root.querySelectorAll('*'):[];for(var i=0;i<all.length&&i<4000;i++){var e2=all[i];if(e2.shadowRoot)deep(e2.shadowRoot,out);}}catch(err){}}"
            + "var out=[];deep(document,out);var v=null;"
            + "for(var i=0;i<out.length;i++){var x=out[i];if(!x.paused||x.readyState>0||x.duration>0){v=x;break;}}"
            + "if(!v&&out.length)v=out[0];"
            + "var OP='" + op + "',D=" + d + ";"
            + "if(v){if(OP==='toggle'){if(v.paused){v.play();}else{v.pause();}return 'v1 '+(v.paused?'paused':'playing');}"
            + "var t=v.currentTime+D;if(t<0)t=0;if(v.duration&&t>v.duration)t=v.duration-0.5;v.currentTime=t;return 'v1 seek '+t+' '+(v.duration||0);}"
            + "var f=null,fr=document.querySelectorAll('iframe');"
            + "for(var k=0;k<fr.length;k++){var src=fr[k].src||'';if(/youtube(-nocookie)?\\.com\\/embed/.test(src)||/\\/embed\\//.test(src)){f=fr[k];break;}}"
            + "if(f&&f.contentWindow){var post=function(fn,args){try{f.contentWindow.postMessage(JSON.stringify({event:'command',func:fn,args:args||[]}),'*');}catch(err){}};"
            + "if(OP==='toggle'){if(C.paused===false){post('pauseVideo');return 'f pause';}post('playVideo');return 'f play';}"
            + "var base=(C.t==null?0:C.t),nt=base+D;if(nt<0)nt=0;post('seekTo',[nt]);return 'f seek'+Math.round(nt);}"
            + "return 'v0 none';})()";
        try {
            web.evaluateJavascript(js, res -> {
                String r = res == null ? "null" : res.replace("\"", "");
                lastYt = r;
                android.util.Log.i("sajo-media", op + " " + d + " " + ytKind() + " -> " + r);
                if (r.startsWith("v0 none")) ytJsKey(fallbackKey);
                try {
                    if (r.startsWith("v1 paused")) showMediaBar("إيقاف مؤقت");
                    else if (r.startsWith("v1 playing")) showMediaBar("تشغيل");
                    else if (r.startsWith("v1 seek ")) { String[] q = r.split(" "); showSeekTime(Double.parseDouble(q[2]), Double.parseDouble(q[3])); }
                } catch (Throwable ignored) { }
            });
        } catch (Throwable t) { android.util.Log.i("sajo-media", "ERR " + t); }
    }

    private boolean ytTvPage() { String u = web.getUrl(); return ytTv() && u != null && isYt(Uri.parse(u).getHost()) && Uri.parse(u).getPath() != null && Uri.parse(u).getPath().startsWith("/tv"); }

    /** YouTube's TV page has no text field: its search screen takes the query in the address hash. */
    private boolean ytSearch(String s) {
        String q = s == null ? "" : s.trim();
        if (q.isEmpty() || web == null) return false;
        // the TV interface has no text field and answers a results deep link with a sign-in gate,
        // so the typed text goes to the mobile results page, which lists results without an account
        WebSettings st = web.getSettings();
        String ua = baseUA != null ? baseUA : st.getUserAgentString();
        if (!ua.equals(st.getUserAgentString())) st.setUserAgentString(ua);
        web.loadUrl("https://m.youtube.com/results?search_query=" + Uri.encode(q));
        Toast.makeText(this, "🔎 " + q, Toast.LENGTH_SHORT).show();
        android.util.Log.i("sajo", "yt search " + q);
        return true;
    }

    /** the page in front is YouTube's TV interface (it has no text field) */
    private boolean ytTvUrl() {
        String u = web == null ? null : web.getUrl();
        if (u == null) return false;
        Uri x = Uri.parse(u);
        return isYt(x.getHost()) && x.getPath() != null && x.getPath().startsWith("/tv");
    }

    /** true = handled (we load the TV interface instead) */
    private boolean ytTvCrash() {
        /* sajo-yt1354: the fallback expires after 12 hours, so YouTube TV gets another try */
        try {
            android.content.SharedPreferences yp = getSharedPreferences("ytsafe", MODE_PRIVATE);
            if (yp.getInt("tvcrash", 0) != 1) return false;
            long at = yp.getLong("tvcrashat", 0L);
            if (at > 0 && System.currentTimeMillis() - at < 43200000L) return true;
            yp.edit().putInt("tvcrash", 0).apply();
            diag("YT tvcrash expired -> tv page again");
            return false;
        } catch (Exception e) { return false; }
    }

    private boolean ytAppInstalled() {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            for (String pk : new String[]{"com.google.android.youtube.tv", "com.google.android.youtube"}) {
                try { pm.getPackageInfo(pk, 0); return true; } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
        return false;
    }

    private boolean ytRoute(WebView v, String url) {
        String host = Uri.parse(url).getHost();
        String p0 = Uri.parse(url).getPath();
        WebSettings st = v.getSettings();
        // the mobile site is the one that answers a typed search: keep it on the phone user agent
        if (host != null && host.startsWith("m.youtube.")) {
            // الضغط على فيديو من نتايج البحث لازم يرجع لواجهة التليفزيون، مش يفضل على الصفحة الموبايل
            String mv = Uri.parse(url).getQueryParameter("v");
            String mp = Uri.parse(url).getPath();
            if (mv == null && mp != null && mp.startsWith("/shorts/")) mv = mp.substring(8);
            if (mv != null && ytTv() && ytAppInstalled()) {
                /* sajo-yt1356: مفيش تحويل لـ/tv خلاص — الصفحة الموبايل بتشتغل، وصفحة TV لأ */
                if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);
                diag("YT try=web m " + mv);
                return false;
            }
            if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);
            return false;
        }
        boolean tvPath = isYt(host) && p0 != null && p0.startsWith("/tv");
        if (!isTv && !tvPath) return false;
        boolean ytApp = ytAppInstalled();
        diag("ytRoute app=" + (ytApp ? 1 : 0) + " tv=" + (tvPath ? 1 : 0) + " " + url);
        if (isYt(host) && !ytApp) {
            String vid = Uri.parse(url).getQueryParameter("v");
            if (vid == null && p0 != null && p0.startsWith("/shorts/")) vid = p0.substring(8);
            String target = vid != null ? "https://m.youtube.com/watch?v=" + vid : "https://m.youtube.com/";
            if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);
            diag("yt light (no app) -> " + target);
            v.loadUrl(target);
            return true;
        }
        if (tvPath && ytTvCrash()) diag("YT try=web tvcrash=1 (بنجرب صفحة TV برضه)");   /* sajo-yt1355: مفيش عَلَم بيقرر بدالنا */
        /* sajo-yt1356: صفحة /tv هي اللي مش شغالة على التلفزيون ده — m.youtube بالـUA العادي بدالها */
        if (tvPath) {
            String vid = Uri.parse(url).getQueryParameter("v");
            String target = vid != null ? "https://m.youtube.com/watch?v=" + vid : "https://m.youtube.com/";
            if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);
            diag("YT try=web m " + target);
            v.loadUrl(target);
            return true;
        }
        if (baseUA != null && !baseUA.equals(st.getUserAgentString())) st.setUserAgentString(baseUA);
        return false;
    }

    private long ytMouseAt = 0;

    // a real mouse for YouTube TV (it answers a mouse, not finger taps): hover, click, and wheel at the screen's edges
    private MotionEvent mouseEv(int action, int buttons, float x, float y) {
        long t = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
        pp.id = 0; pp.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
        pc.x = x; pc.y = y; pc.pressure = buttons != 0 ? 1 : 0; pc.size = 1;
        return MotionEvent.obtain(t, t, action, 1, new MotionEvent.PointerProperties[]{pp}, new MotionEvent.PointerCoords[]{pc},
                0, buttons, 1, 1, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0);
    }
    private void mouseHover() {
        MotionEvent m = mouseEv(MotionEvent.ACTION_HOVER_MOVE, 0, cursor.x, cursor.y);
        web.dispatchGenericMotionEvent(m); m.recycle();
    }
    private void mouseClick() {
        float x = cursor.x, y = cursor.y;
        MotionEvent d = mouseEv(MotionEvent.ACTION_DOWN, MotionEvent.BUTTON_PRIMARY, x, y);
        web.dispatchTouchEvent(d); d.recycle();
        if (Build.VERSION.SDK_INT >= 23) {
            MotionEvent bp = mouseEv(MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.BUTTON_PRIMARY, x, y);
            web.dispatchGenericMotionEvent(bp); bp.recycle();
            MotionEvent br = mouseEv(MotionEvent.ACTION_BUTTON_RELEASE, 0, x, y);
            web.dispatchGenericMotionEvent(br); br.recycle();
        }
        MotionEvent u = mouseEv(MotionEvent.ACTION_UP, 0, x, y);
        web.dispatchTouchEvent(u); u.recycle();
    }
    private long lastWheel = 0;
    /** pushing the mouse against a screen edge rolls the wheel: the rows and the page move */
    private void ytEdgeScroll(int code) {
        long t = SystemClock.uptimeMillis();
        if (t - lastWheel < 180) return;
        float d = getResources().getDisplayMetrics().density, w = root.getWidth(), h = root.getHeight(), edge = 6 * d;
        float hs = 0, vs = 0;
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT && cursor.x >= w - edge - 4 * d) hs = 1;
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT && cursor.x <= edge) hs = -1;
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN && cursor.y >= h - edge - 30 * d) vs = -1;
        else if (code == KeyEvent.KEYCODE_DPAD_UP && cursor.y <= edge + 30 * d) vs = 1;
        if (hs == 0 && vs == 0) return;
        lastWheel = t;
        MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
        pp.id = 0; pp.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
        pc.x = cursor.x; pc.y = cursor.y;
        pc.setAxisValue(MotionEvent.AXIS_HSCROLL, hs);
        pc.setAxisValue(MotionEvent.AXIS_VSCROLL, vs);
        MotionEvent m = MotionEvent.obtain(t, t, MotionEvent.ACTION_SCROLL, 1, new MotionEvent.PointerProperties[]{pp}, new MotionEvent.PointerCoords[]{pc},
                0, 0, 1, 1, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0);
        web.dispatchGenericMotionEvent(m); m.recycle();
    }

    private void ytKey(int code) {
        long t = SystemClock.uptimeMillis();
        web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
        web.dispatchKeyEvent(new KeyEvent(t, t + 40, KeyEvent.ACTION_UP, code, 0));
    }

    /** The same remote key as a DOM event: what a TV web app listens for when the native key never reaches it. */
    private void ytJsKey(int code) {
        String key; int kc;
        if (code == KeyEvent.KEYCODE_DPAD_UP) { key = "ArrowUp"; kc = 38; }
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN) { key = "ArrowDown"; kc = 40; }
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT) { key = "ArrowLeft"; kc = 37; }
        else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { key = "ArrowRight"; kc = 39; }
        else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) { key = "Enter"; kc = 13; }
        else return;
        web.evaluateJavascript("(function(){var o={key:'" + key + "',code:'" + key + "',keyCode:" + kc + ",which:" + kc
                + ",bubbles:true,cancelable:true};var t=document.activeElement||document.body||document;"
                + "['keydown','keyup'].forEach(function(n){var ev=new KeyboardEvent(n,o);t.dispatchEvent(ev);window.dispatchEvent(ev);});})()", null);
        android.util.Log.i("sajo-key", "js " + key);
    }

    private static final String YT_SIG = "(function(){try{return (location.href||'').slice(0,100)+'|'+(document.body?document.body.innerText.length:0)}catch(e){return ''}})()";

    /** BACK on the YouTube TV page: ESCAPE closes whatever the page has open; if the page did not change, the
     *  viewer is at the top of it, so the press leaves for Sajo's home instead of doing nothing. */
    private void ytBack() {
        final long at = SystemClock.uptimeMillis();
        ytBackAt = at;
        web.evaluateJavascript(YT_SIG, before -> {
            ytKey(KeyEvent.KEYCODE_ESCAPE);
            web.postDelayed(() -> {
                if (ytBackAt != at) return;   // another BACK came in, it owns the outcome
                web.evaluateJavascript(YT_SIG, after -> {
                    if (before != null && before.equals(after)) {
                        web.loadUrl(HOME);
                        Toast.makeText(this, "🏠 ساجو", Toast.LENGTH_SHORT).show();
                    }
                });
            }, 800);
        });
    }

    // phone + YouTube: the video keeps playing with the phone locked or the app in the background
    private volatile boolean ytEmbed = false;
    private boolean ytBackground() {
        if (isTv) return false;
        if (ytEmbed) return true;
        return pageHost != null && (pageHost.endsWith("youtube.com") || pageHost.equals("youtu.be"));
    }

    // phone + YouTube only: a playing video keeps playing with the screen off or the app in the background
    private volatile boolean activityPaused = false;
    // in every frame: seek / play-pause from the phone remote, and the intro that is learned from the viewer and skipped by itself
    /* sajo-p1348: the continue row asked for the episode to start by itself */
    private volatile long playOnceAt = 0;
    private static final String PO_JS =
        "(function(){if(window.__sajoPo)return;window.__sajoPo=1;var n=0;" +
        "function big(){var s=document.querySelectorAll('video'),b=null,bd=0;for(var i=0;i<s.length;i++){var d=s[i].duration||0;if(d>bd){bd=d;b=s[i]}}return b}" +
        "function go(){n++;var x=big();if(x){if(!x.paused){return}try{x.play().then(function(){try{Android.diag('PLAYONCE ok')}catch(e){}}).catch(function(){try{Android.diag('PLAYONCE refused')}catch(e){}})}catch(e){}}" +
        "if(n<3)setTimeout(go,1500)}" +
        "setTimeout(go,900)})()";
    private static final String SK_JS =
        "(function(){if(window.__sajoSk)return;window.__sajoSk=1;" +
        /* sajo-osd: the video on screen that has started wins over a longer hidden one (a preview, a second copy) */
        "function sc(v){var r=v.getBoundingClientRect(),a=r.width*r.height>4000?2:0;return a+((!v.paused||v.currentTime>0.5)?4:0)}" +
        "function main(){var vs=document.querySelectorAll('video'),b=null,bd=0,bs=-1,lo=/\\/selftest|^\\/embed\\//.test(location.pathname)?1:60;for(var i=0;i<vs.length;i++){var d=vs[i].duration;if(!(d>lo))continue;var s=sc(vs[i]);if(s>bs||(s===bs&&d>bd)){bs=s;bd=d;b=vs[i]}}return b}" +
        "function rep(v){try{if(sc(v)<6)return;var d=v.duration;window.Android&&Android.seekPos&&Android.seekPos(v.currentTime,isFinite(d)?d:0)}catch(x){}}" +
        "function relay(m){for(var i=0;i<frames.length;i++){try{frames[i].postMessage(m,'*')}catch(e){}}}" +
        "function act(m){var v=main(),r='';" +
        "if(v){try{if(m.op==='rel'){v.currentTime=Math.max(0,Math.min(v.duration-2,v.currentTime+m.n));r='ok'}" +
        "else if(m.op==='abs'){v.currentTime=Math.max(0,Math.min(v.duration-2,m.n));r='ok'}" +
        "else if(m.op==='toggle'){if(v.paused)v.play();else v.pause();r=v.paused?'paused':'playing'}" +
        "else if(m.op==='speed'){v.defaultPlaybackRate=m.n/100;v.playbackRate=m.n/100}" +   /* sajo-strip */
        "if((m.op==='speed'||m.op==='ask')&&(sc(v)&2)&&isFinite(v.duration)&&window.Android&&Android.filmHere)Android.filmHere(v.playbackRate);" +
        "if(m.op==='rel'||m.op==='abs'){rep(v);v.addEventListener('seeked',function sk(){v.removeEventListener('seeked',sk);rep(v)})}}catch(e){}}" +
        "relay(m);return r}" +
        "window.addEventListener('message',function(e){var m=e.data;if(m&&m.sajoSk){window.__sajoOwn=Date.now();act(m)}});" +
        "window.__sajoAct=function(op,n){window.__sajoOwn=Date.now();return act({sajoSk:1,op:op,n:n})};" +
        "function watch(v){if(v.__sajoW)return;v.__sajoW=1;var meta=Date.now(),prev=0,done=0;" +
        "v.addEventListener('loadedmetadata',function(){meta=Date.now();prev=0;done=0});" +
        "v.addEventListener('timeupdate',function(){" +
        "if(!v.seeking)prev=v.currentTime;" +
        "if(done||!(v.duration>600)||v.currentTime<3||v.currentTime>20||!window.Android||!Android.introAuto||!Android.introAuto())return;" +
        "done=1;var end=+Android.introEnd(location.hostname);" +
        "if(end>20&&end<v.duration/3&&Date.now()-meta<30000&&v.currentTime<end-8){window.__sajoOwn=Date.now();v.currentTime=end;try{Android.introSkipped(Math.round(end))}catch(e){}}});" +
        "v.addEventListener('seeked',function(){" +
        "if(!(v.duration>600)||Date.now()-(window.__sajoOwn||0)<2500||Date.now()-meta<6000)return;" +
        "var from=prev,to=v.currentTime;" +
        "if(from<180&&to-from>=25&&to-from<=240&&to<=330&&window.Android&&Android.introLearn){try{Android.introLearn(location.hostname,Math.round(to))}catch(e){}}})}" +
        "function scan(){var vs=document.querySelectorAll('video');for(var i=0;i<vs.length;i++)watch(vs[i])}" +
        "try{scan();setInterval(scan,2000)}catch(e){}" +
        "document.addEventListener('click',function(e){try{var a=e.target&&e.target.closest?e.target.closest('a[href]'):null;if(a&&/^https?:/i.test(a.href))window.__sajoTap={u:a.href,t:Date.now()}}catch(x){}},true);" +
        "document.addEventListener('timeupdate',function(e){if(e.target&&e.target.tagName==='VIDEO'&&!e.target.paused)window.__sajoLP=Date.now()},true);" +
        "function fsnow(){try{if(window.top!==window)return;var f=!!(document.fullscreenElement||document.webkitFullscreenElement||window.__shFs);" +
        "if(!f){var v=document.querySelector('video');if(v&&(!v.paused||v.currentTime>0.5)&&v.readyState>=2){var r=v.getBoundingClientRect(),w=window.innerWidth||1,h=window.innerHeight||1;if(r.width*r.height>=0.55*w*h)f=true}}" +
        "if(f!==window.__sajoFs){window.__sajoFs=f;if(window.Android&&Android.fsChanged)Android.fsChanged(f)}}catch(e){}}" +
        "document.addEventListener('keydown',function(e){try{if(window.top!==window)return;if(!window.__sajoFs)return;if(location.hostname==='appassets.androidplatform.net')return;var k=e.keyCode;" +   /* sajo-bar2: Sajo's own page reads its keys itself (the bar's chips) */
        "if(k===13||k===32||k===179){window.__sajoAct&&__sajoAct('toggle',0);e.preventDefault()}" +
        "else if(k===39){window.__sajoAct&&__sajoAct('rel',30);e.preventDefault()}" +
        "else if(k===37){window.__sajoAct&&__sajoAct('rel',-30);e.preventDefault()}}catch(x){}},true);" +
        "document.addEventListener('fullscreenchange',fsnow);document.addEventListener('webkitfullscreenchange',fsnow);setInterval(fsnow,1200);" +
        "function dlBtn(){try{if((window.__sajoDln||0)>6||location.hostname==='appassets.androidplatform.net')return;var vs=document.querySelectorAll('video'),u='';for(var i=0;i<vs.length;i++){var s=vs[i].currentSrc||vs[i].src||'';if(/^https?:/i.test(s)&&(s.indexOf('.mp4')>0||s.indexOf('.m3u8')>0||s.indexOf('.webm')>0)){u=s;break}}if(!u)return;window.__sajoDln=(window.__sajoDln||0)+1;if(window.__sajoDlb)return;var b=document.createElement('div');b.textContent='⤓ تنزيل';b.tabIndex=0;b.style.cssText='position:fixed;left:14px;bottom:14px;z-index:2147483000;background:#c62828;color:#fff;font:700 18px sans-serif;padding:10px 16px;border-radius:12px;opacity:.92';b.onclick=function(e){e.stopPropagation();try{Android.dl(u)}catch(x){}};document.body.appendChild(b);window.__sajoDlb=b;setTimeout(function(){if(window.__sajoDlb){window.__sajoDlb.remove();window.__sajoDlb=null}},12000)}catch(e){}}try{setInterval(dlBtn,4000)}catch(e){}" +
        "})()";

    // auto-next: when an episode ends, the next one opens by itself after a short countdown (opt-in, from the launcher's settings)
    private String autoNextFor = null;
    private Runnable autoNextRun = null;
    private boolean autoNextOn() { return getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("autonext", true); }   /* sajo-p1348: شغّالة من الأول */
    private void scheduleAutoNext(String from, String next) {
        if (autoNextRun != null || from == null || next == null || from.equals(autoNextFor)) return;
        if (pageHost == null || isYt(pageHost)) return;          // not on the launcher, and YouTube plays its own next video
        autoNextFor = from;
        Toast.makeText(this, "▶ الحلقة التالية بعد ٨ ثواني — Back للإلغاء", Toast.LENGTH_LONG).show();
        autoNextRun = () -> { autoNextRun = null; if (from.equals(pageUrl)) web.loadUrl(next); };
        ui.postDelayed(autoNextRun, 8000);
    }
    private boolean cancelAutoNext() {
        if (autoNextRun == null) return false;
        ui.removeCallbacks(autoNextRun); autoNextRun = null;
        Toast.makeText(this, "اتلغى تشغيل الحلقة التالية", Toast.LENGTH_SHORT).show();
        return true;
    }
    // sleep timer: after N minutes the video is paused and the app goes back to the launcher
    private long sleepAt = 0;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable sleepRun = new Runnable() {
        @Override public void run() {
            sleepAt = 0;
            web.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(v){try{v.pause()}catch(e){}})", null);
            stopKeeping();
            web.loadUrl(HOME);
            Toast.makeText(MainActivity.this, "😴 مؤقّت النوم: اتقفل", Toast.LENGTH_LONG).show();
        }
    };
    private int bgIdle = 0;
    private android.os.PowerManager.WakeLock bgLock;
    private static final String PLAYING_JS =
        "(function(){var v=document.querySelectorAll('video');for(var i=0;i<v.length;i++){if(!v[i].paused&&!v[i].ended&&v[i].currentTime>0)return true}return !!window.__sajoLP&&Date.now()-window.__sajoLP<6000&&v.length>0})()";
    // YouTube pauses itself when the page turns "hidden": while we are in the background the page is told it is still visible
    private static final String VIS_LOCK_JS =
        "(function(){if(window.__sajoVis)return;window.__sajoVis=1;" +
        "try{['hidden','webkitHidden'].forEach(function(k){Object.defineProperty(document,k,{configurable:true,get:function(){return false}})});" +
        "['visibilityState','webkitVisibilityState'].forEach(function(k){Object.defineProperty(document,k,{configurable:true,get:function(){return 'visible'}})})}catch(e){}" +
        "window.__sajoVisH=function(e){e.stopImmediatePropagation()};" +
        "document.addEventListener('visibilitychange',window.__sajoVisH,true);document.addEventListener('webkitvisibilitychange',window.__sajoVisH,true);" +
        "window.addEventListener('blur',window.__sajoVisH,true);window.addEventListener('pagehide',window.__sajoVisH,true)})()";
    private static final String VIS_UNLOCK_JS =
        "(function(){if(!window.__sajoVis)return;window.__sajoVis=0;" +
        "try{['hidden','webkitHidden','visibilityState','webkitVisibilityState'].forEach(function(k){delete document[k]})}catch(e){}" +
        "var h=window.__sajoVisH;if(h){document.removeEventListener('visibilitychange',h,true);document.removeEventListener('webkitvisibilitychange',h,true);window.removeEventListener('blur',h,true);window.removeEventListener('pagehide',h,true)}})()";
    // replays a video the page paused; answers p = a video is going, e = it ended, n = none on the page
    private static final String KEEP_JS =
        "(function(){var vs=document.querySelectorAll('video');if(!vs.length)return 'n';var r='e';" +
        "for(var i=0;i<vs.length;i++){var v=vs[i];if(v.ended)continue;r='p';if(@PLAY@&&v.paused&&v.currentTime>0){var p=v.play();if(p&&p.catch)p.catch(function(){})}}return r})()";

    /** keeps the CPU awake while the screen is off (needs <uses-permission android:name="android.permission.WAKE_LOCK"/>; skipped if it is not declared) */
    private void holdCpu(boolean on) {
        try {
            if (on) {
                if (bgLock == null) {
                    bgLock = ((android.os.PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "sajo:bgplay");
                    bgLock.setReferenceCounted(false);
                }
                if (!bgLock.isHeld()) bgLock.acquire(6 * 60 * 60 * 1000L);
            } else if (bgLock != null && bgLock.isHeld()) bgLock.release();
        } catch (Exception ignored) { }
    }

    /* sajo-bgvis: WebView's engine pauses every video by itself once Android tells it that its window is hidden (screen off, or
       another app on top), and refuses play() until the user taps. Telling the page alone that it is "visible" is not enough.
       While YouTube plays in the background this frame does not pass "hidden" down: neither to the page nor to the engine's own
       full-screen view, which is also a child of it. */
    private static final class KeepFrame extends FrameLayout {
        private boolean keep = false;
        private int real = View.VISIBLE;
        KeepFrame(android.content.Context c) { super(c); }
        @Override public void dispatchWindowVisibilityChanged(int v) {
            real = v;
            super.dispatchWindowVisibilityChanged(keep ? View.VISIBLE : v);
        }
        void keep(boolean on) {
            if (keep == on) return;
            keep = on;
            if (!on && real != View.VISIBLE) super.dispatchWindowVisibilityChanged(real);   // let go: the engine hears the truth now
        }
    }
    private void keepVisible(boolean on) { if (root instanceof KeepFrame) ((KeepFrame) root).keep(on); }

    /** a phone call, or another app that is making sound: YouTube must not take the sound back from it */
    private boolean soundBusy() {
        try {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            return am != null && (am.getMode() != android.media.AudioManager.MODE_NORMAL || am.isMusicActive());
        } catch (Exception e) { return false; }
    }

    private void keepPlaying() {
        keepVisible(true);   // before the window is hidden (that comes after onPause)
        PlayService.ctl = new PlayService.Ctl() {
            @Override public void toggle() { ui.post(() -> bgToggle()); }
            @Override public void seekBy(long ms) { ui.post(() -> bgSeek("v.currentTime+" + (ms / 1000.0))); }
            @Override public void seekTo(long ms) { ui.post(() -> bgSeek("" + (ms / 1000.0))); }
            @Override public void stopAll() { ui.post(() -> {
                web.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(v){try{v.pause()}catch(e){}})", null);
                stopKeeping(); }); }
        };
        PlayService.start(this, true, pageTitle);   // keep playing: the page is not paused
        holdCpu(true);
        // the page's renderer keeps its priority while the app is out of sight (else Android slows/stops it)
        if (Build.VERSION.SDK_INT >= 26) web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        web.resumeTimers();
        web.evaluateJavascript(VIS_LOCK_JS, null);
        // only if a video was playing: whenever the page pauses it in the background, play it again
        keepIfPlaying(true);
    }

    /** keeps going only if a video plays; one that was just changing gets a second look, then everything is let go */
    private void keepIfPlaying(boolean again) {
        web.evaluateJavascript(PLAYING_JS, v -> {
            if (!activityPaused || bgPlay) return;
            if (!"true".equals(v)) {
                if (again) web.postDelayed(() -> { if (activityPaused && !bgPlay) keepIfPlaying(false); }, 4000);
                else if (!ytEmbed) stopKeeping();
                return;
            }
            bgIdle = 0;
            bgPlay = true;
            web.removeCallbacks(bgKeeper);
            web.post(bgKeeper);
        });
    }

    private static final String PROG_JS =
        "(function(){var v=document.querySelector('video');if(!v)return '';var d=v.duration;return Math.round(v.currentTime*1000)+'|'+(isFinite(d)?Math.round(d*1000):-1)+'|'+(v.paused?0:1)})()";
    private int progTick = 0;
    /** reads the video's position and length and hands them to the notification's seek bar */
    private void bgProgress() {
        web.evaluateJavascript(PROG_JS, r -> {
            try {
                if (r == null) return;
                String[] a = r.replace("\"", "").split("\\|");
                if (a.length == 3) PlayService.progress(Long.parseLong(a[0]), Long.parseLong(a[1]), "1".equals(a[2]));
            } catch (Exception ignored) { }
        });
    }
    /** jump to a position (a JS expression in seconds) from the notification or lock screen */
    private void bgSeek(String expr) {
        web.evaluateJavascript("(function(){var v=document.querySelector('video');if(!v||!(v.duration>0))return;try{v.currentTime=Math.max(0,Math.min(v.duration-1,"+expr+"))}catch(e){}})()", v -> bgProgress());
    }

    /** play/pause from the notification, the lock screen or a headset button */
    private void bgToggle() {
        if (bgPlay) {
            bgPlay = false;
            web.removeCallbacks(bgKeeper);
            web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){try{v.pause()}catch(e){}})", null);
            PlayService.start(this, false, pageTitle);
        } else {
            bgIdle = 0; bgPlay = true;
            web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){try{if(v.paused)v.play()}catch(e){}})", null);
            PlayService.start(this, true, pageTitle);
            web.removeCallbacks(bgKeeper);
            web.post(bgKeeper);
        }
    }

    /** the video is over (or gone) for good: let go of the service and the wake lock */
    private void stopKeeping() {
        bgPlay = false;
        keepVisible(false);
        web.removeCallbacks(bgKeeper);
        PlayService.stop(this);
        holdCpu(false);
    }

    /* sajo-pip: on the phone, Home while our player is playing shrinks it to a floating
       window (picture-in-picture) instead of stopping the film. The box never does this. */
    private volatile boolean inPip = false;

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (isTv || !pagePlayer || Build.VERSION.SDK_INT < 26) return;
        try {
            android.app.PictureInPictureParams.Builder b = new android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(new android.util.Rational(16, 9));
            if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(true);
            if (enterPictureInPictureMode(b.build())) {
                inPip = true;
                Log.i("sajo-pip", "entered");
            }
        } catch (Throwable t) { Log.i("sajo-pip", "ERR " + t); }
    }

    @Override public void onPictureInPictureModeChanged(boolean isInPip, android.content.res.Configuration cfg) {
        super.onPictureInPictureModeChanged(isInPip, cfg);
        inPip = isInPip;
        Log.i("sajo-pip", isInPip ? "on" : "off");
        if (!isInPip && activityPaused) web.onPause();   /* the floating window was closed */
    }

    @Override protected void onPause() {
        super.onPause();
        activityPaused = true;
        if (castCtx != null) castCtx.getSessionManager().removeSessionManagerListener(castListener, CastSession.class);
        if (inPip) { /* the film keeps playing in the floating window */ }
        else if (ytBackground()) keepPlaying();
        else web.onPause();
    }
    private volatile boolean bgPlay = false;
    private final Runnable bgKeeper = new Runnable() {
        @Override public void run() {
            if (!bgPlay) return;
            web.evaluateJavascript(KEEP_JS.replace("@PLAY@", soundBusy() ? "false" : "true"), r -> {
                if (!bgPlay) return;
                if (++progTick % 3 == 0) bgProgress();
                if (r != null && r.contains("p")) bgIdle = 0;
                else if (++bgIdle >= 40) { stopKeeping(); return; }   // ~40 s without a video: stop holding the phone awake
                web.postDelayed(bgKeeper, 1000);
            });
        }
    };

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        // onResume runs before the window has focus, where requestFocus() is a silent no-op
        if (f && customView == null && !web.hasFocus()) web.requestFocus();
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent);
        if (intent != null && "1".equals(intent.getStringExtra("selftest"))) selftestMode = true;
    }

    /** a tap on the "match in 5 minutes" notification: the first site that answers opens, the rest are the fallback */
    private void openMatchSite() {
        Intent in = getIntent();
        String us = in == null ? null : in.getStringExtra("matchUrls");
        if (us == null) return;
        in.removeExtra("matchUrls");
        final String list = us;
        new Thread(() -> {
            try {
                org.json.JSONArray a = new org.json.JSONArray(list);
                if (a.length() == 0) return;
                String pick = a.getString(0);
                for (int i = 0; i < a.length(); i++) {
                    try {
                        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(a.getString(i)).openConnection();
                        c.setConnectTimeout(5000); c.setReadTimeout(5000); c.setInstanceFollowRedirects(true);
                        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                        int code = c.getResponseCode(); c.disconnect();
                        if (code < 500 && code != 404 && code != 410) { pick = a.getString(i); break; }
                    } catch (Exception ignored) { }
                }
                final String go = pick;
                runOnUiThread(() -> { Toast.makeText(MainActivity.this, "⚽ بفتحلك الماتش", Toast.LENGTH_SHORT).show(); web.loadUrl(go); });
            } catch (Exception ignored) { }
        }).start();
    }

    @Override protected void onResume() {
        super.onResume();
        openMatchSite();
        activityPaused = false;
        CastContext cc = castContext();
        if (cc != null) { cc.getSessionManager().addSessionManagerListener(castListener, CastSession.class); castSession = cc.getSessionManager().getCurrentCastSession(); }
        if (customView == null && !web.hasFocus()) web.requestFocus();
        if (!remoteTried) { remoteTried = true; if (isTv && remoteOn()) startRemote();   /* a phone that answered here was found instead of the TV */ }
        stopKeeping();
        web.evaluateJavascript(VIS_UNLOCK_JS, null);
        web.onResume();
        Updater.resume(this); Updater.check(this, false);
        syncRound(null, false);   // sajo-sync: اسحب أول ما التطبيق يفتح
        if (!isTv && Build.VERSION.SDK_INT >= 33 && !askedNotif) {
            askedNotif = true;
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9);
        }
    }
    private boolean askedNotif = false;
    private boolean remoteTried = false;
    @Override protected void onDestroy() {
        PlayService.stop(this); holdCpu(false); stopRemote(); syncLine.shutdown();
        super.onDestroy();
    }

    // phone + YouTube: turn the phone sideways = the video fills the screen (like the YouTube app); upright = back
    private static final String YT_FILL_JS = "(function(){if(window.__shFs)return 'on';var p=document.querySelector('#player-container-id,.html5-video-player,#movie_player,#player');" +
        "if(!p){var v=document.querySelector('video');p=v&&v.parentElement}if(!p)return '';" +
        "var st=p.getAttribute('style')||'';window.__shFs={el:p,st:st,anc:[]};" +
        "p.setAttribute('style',st+';position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;z-index:2147483647!important;background:#000!important;margin:0!important;transform:none!important');" +
        "for(var q=p.parentElement;q&&q!==document.documentElement;q=q.parentElement){window.__shFs.anc.push([q,q.getAttribute('style')]);q.setAttribute('style',(q.getAttribute('style')||'')+';transform:none!important;filter:none!important;contain:none!important;overflow:visible!important;z-index:2147483647!important')}" +
        "var vs=p.querySelectorAll('video');for(var i=0;i<vs.length;i++){vs[i].dataset.sajoSt=vs[i].getAttribute('style')||'';vs[i].style.cssText+=';width:100vw!important;height:100vh!important;left:0!important;top:0!important;object-fit:contain!important'}" +
        "document.documentElement.style.overflow='hidden';window.dispatchEvent(new Event('resize'));return 'on'})()";

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (isTv || customView != null || pageHost == null || !isYt(pageHost)) return;
        boolean land = c.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if (land) {
            web.evaluateJavascript("document.querySelector('video')&&!document.querySelector('video').paused", v -> {
                if (!"true".equals(v)) return;
                web.evaluateJavascript(YT_FILL_JS, null);
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                if (zoomBar != null) zoomBar.setVisibility(View.GONE);
                if (phoneMenu != null) phoneMenu.setVisibility(View.GONE);
            });
        } else {
            web.evaluateJavascript("(function(){var vs=document.querySelectorAll('video');for(var i=0;i<vs.length;i++){if(vs[i].dataset.sajoSt!==undefined){vs[i].setAttribute('style',vs[i].dataset.sajoSt);delete vs[i].dataset.sajoSt}}})()", null);
            web.evaluateJavascript(UNSTRETCH_JS, null);
            web.evaluateJavascript("window.dispatchEvent(new Event('resize'))", null);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            updatePhoneButton();
        }
    }

    /** Main-frame navigation: remember the address a tile opened; a move the user made by hand ends the tracking. */
    private void trackLaunch(WebResourceRequest r) {
        boolean redirect = (Build.VERSION.SDK_INT >= 24 && r.isRedirect())
                || (!r.hasGesture() && System.currentTimeMillis() - launchAt < 8000);
        if (pageHost == null) {                      // opened from the launcher
            launchUrl = r.getUrl().toString();
            launchAt = System.currentTimeMillis();
            launchNoted = false;
        } else if (!redirect) {
            launchUrl = null;                        // the user went on by themselves: not a redirect
        }
    }

    /** The page that finished loading is on another site than the tile opened: the site moved. Needs the same move twice to count. */
    private void noteRedirect(String finalUrl) {
        String from = launchUrl;
        if (from == null || launchNoted || finalUrl == null || System.currentTimeMillis() - launchAt > 20000) return;
        launchNoted = true;
        try {
            Uri a = Uri.parse(from), b = Uri.parse(finalUrl);
            if (a.getHost() == null || b.getHost() == null) return;
            if (FilterEngine.base(a.getHost()).equals(FilterEngine.base(b.getHost()))) return;   // www / subdomain: same site
            if (isYt(b.getHost())) return;   // a YouTube jump is a hijack, not a move: never rewrite a tile to YouTube
            String oldO = a.getScheme() + "://" + a.getHost(), newO = b.getScheme() + "://" + b.getHost();
            android.content.SharedPreferences sp = getSharedPreferences("redirects", MODE_PRIVATE);
            org.json.JSONObject all = new org.json.JSONObject(sp.getString("m", "{}"));
            org.json.JSONObject e = all.optJSONObject(oldO);
            int n = (e != null && newO.equals(e.optString("to"))) ? e.optInt("n") + 1 : 1;
            all.put(oldO, new org.json.JSONObject().put("to", newO).put("n", n));
            sp.edit().putString("m", all.toString()).apply();
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- phone remote (a small web server on the local network)
    private RemoteServer remoteSrv = null;
    private int remotePort = 0;
    private boolean remoteOn() { return getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("remote", true); }
    private String remotePin() {
        android.content.SharedPreferences sp = getSharedPreferences("adblock", MODE_PRIVATE);
        String pin = sp.getString("rpin", "");
        if (pin.length() != 6) { pin = String.valueOf(100000 + new java.util.Random().nextInt(900000)); sp.edit().putString("rpin", pin).apply(); }
        return pin;
    }
    private String localIp() {
        // sajo-cw1375: عنوان الشبكة المحلية اللي الموبايل شايفه — بنسيب الواي فاي/الإيثرنت وبنطنّش على VPN والبيانات
        try {
            String fallback = "";
            java.util.Enumeration<java.net.NetworkInterface> en = java.net.NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                java.net.NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String nm = ni.getName() == null ? "" : ni.getName().toLowerCase();
                if (nm.startsWith("tun") || nm.startsWith("ppp") || nm.startsWith("rmnet") || nm.startsWith("dummy") || nm.startsWith("clat") || nm.startsWith("p2p")) continue;
                java.util.Enumeration<java.net.InetAddress> ad = ni.getInetAddresses();
                while (ad.hasMoreElements()) {
                    java.net.InetAddress a = ad.nextElement();
                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) {
                        String ip = a.getHostAddress();
                        if (nm.startsWith("wlan") || nm.startsWith("eth")) return ip;
                        if (fallback.isEmpty()) fallback = ip;
                    }
                }
            }
            if (!fallback.isEmpty()) return fallback;
        } catch (Exception ignored) { }
        return "";
    }
    private RemoteBeacon beacon = null;
    /** يخلي الموبايل يلاقي التلفزيون لوحده على الواي فاي (UDP + mDNS). */
    private void startBeacon() {
        try {
            if (beacon == null) beacon = new RemoteBeacon();
            beacon.start(this, remotePort, remotePin(), localIp(), "Sajo TV");
        } catch (Exception ignored) { }
    }
    private void stopBeacon() {
        try { if (beacon != null) { beacon.stop(); beacon = null; } } catch (Exception ignored) { }
    }
    private void startRemote() {
        if (remoteSrv != null) return;
        try {
            remoteSrv = new RemoteServer(remoteHost, remotePin());
            remotePort = remoteSrv.start();
            startBeacon();
        } catch (Exception e) {
            remoteSrv = null; remotePort = 0;
            Toast.makeText(this, "تعذّر تشغيل ريموت الموبايل: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
    private void stopRemote() { stopBeacon(); if (remoteSrv != null) { remoteSrv.stop(); remoteSrv = null; remotePort = 0; } }

    private void sendKey(int code) {
        long t = SystemClock.uptimeMillis();
        dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
        dispatchKeyEvent(new KeyEvent(t, t + 40, KeyEvent.ACTION_UP, code, 0));
    }
    /** the +/− jump step in seconds: one setting for both directions, remembered on the TV */
    private int seekStep() {
        int n = getSharedPreferences("adblock", MODE_PRIVATE).getInt("seekStep", 10);
        if (n < 5) n = 10;
        if (n > 300) n = 300;
        return n;
    }
    private void setSeekStep(int n) {
        if (n < 5) n = 5;
        if (n > 300) n = 300;
        getSharedPreferences("adblock", MODE_PRIVATE).edit().putInt("seekStep", n).apply();
    }
    private void seekAct(String op, int n) {
        web.evaluateJavascript("window.__sajoAct&&__sajoAct('" + op + "'," + n + ")", v -> {
            android.util.Log.i("sajo-key", "act " + op + " " + n + " -> " + v);
            /* sajo-osd: say what OK really did, when the page can tell */
            if ("toggle".equals(op) && v != null && L_TOGGLE.equals(mediaLabel) && mediaBar != null && mediaBar.getVisibility() == View.VISIBLE) {
                if (v.contains("paused")) showMediaBar("إيقاف مؤقت"); else if (v.contains("playing")) showMediaBar("تشغيل");
            }
        });
    }
    private int introEndFor(String host) {
        try { return host == null ? 0 : introMap().optInt(FilterEngine.base(host), 0); } catch (Exception e) { return 0; }
    }
    private org.json.JSONObject introMap() {
        try { return new org.json.JSONObject(getSharedPreferences("adblock", MODE_PRIVATE).getString("intro", "{}")); }
        catch (Exception e) { return new org.json.JSONObject(); }
    }

    private void remoteCmd(String c) {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        switch (c) {
            case "up": sendKey(KeyEvent.KEYCODE_DPAD_UP); break;
            case "down": sendKey(KeyEvent.KEYCODE_DPAD_DOWN); break;
            case "left": sendKey(KeyEvent.KEYCODE_DPAD_LEFT); break;
            case "right": sendKey(KeyEvent.KEYCODE_DPAD_RIGHT); break;
            case "ok": sendKey(KeyEvent.KEYCODE_DPAD_CENTER); break;
            case "back": sendKey(KeyEvent.KEYCODE_BACK); break;
            case "menu": sendKey(KeyEvent.KEYCODE_MENU); break;
            case "home": web.loadUrl(HOME); break;
            case "play": seekAct("toggle", 0); break;
            case "back10": seekAct("rel", -seekStep()); break;
            case "fwd10": seekAct("rel", seekStep()); break;
            case "skip": {                                   // the learned intro end of this site, else 85 s forward
                int end = introEndFor(pageHost);
                if (end > 0) seekAct("abs", end); else seekAct("rel", 85);
                Toast.makeText(this, "⏭ تخطّي المقدمة", Toast.LENGTH_SHORT).show();
                break;
            }
            case "volup": if (am != null) am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI); break;
            case "voldown": if (am != null) am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI); break;
            case "mute": if (am != null && Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_TOGGLE_MUTE, android.media.AudioManager.FLAG_SHOW_UI); break;
            default:
                if (c != null && c.startsWith("step:")) {
                    try { setSeekStep(Integer.parseInt(c.substring(5).trim())); } catch (Exception ignored) { }
                }
                break;
        }
    }

    /** Types into whatever editable field the page has: the real focused one (looking inside shadow roots),
     *  otherwise the first visible input / textarea / contenteditable on the page. */
    private static final String TYPE_JS =
        "(function(t){function deep(e){var r=e;for(var i=0;i<10&&r&&r.shadowRoot&&r.shadowRoot.activeElement;i++)r=r.shadowRoot.activeElement;return r}" +
        "function ed(e){if(!e||e.disabled||e.readOnly)return false;var n=(e.tagName||'').toUpperCase();" +
        "if(n==='TEXTAREA')return true;if(n==='INPUT'){var ty=(e.getAttribute('type')||'text').toLowerCase();return ty!=='hidden'&&ty!=='checkbox'&&ty!=='radio'&&ty!=='submit'&&ty!=='button'&&ty!=='file';}" +
        "return e.isContentEditable===true}" +
        "function vis(e){try{var r=e.getBoundingClientRect();if(r.width<6||r.height<6)return false;var st=getComputedStyle(e);return st.visibility!=='hidden'&&st.display!=='none'&&parseFloat(st.opacity)>0.05}catch(x){return false}}" +
        "function put(e,t){try{if(!e.readOnly&&e.hasAttribute&&e.hasAttribute('readonly'))e.removeAttribute('readonly');e.focus();" +
        "var ok=false;try{if(e.isContentEditable){var rg=document.createRange();rg.selectNodeContents(e);var sl=getSelection();sl.removeAllRanges();sl.addRange(rg)}else if(e.select)e.select();ok=document.execCommand('insertText',false,t)}catch(x){}" +
        "var now=e.isContentEditable?e.textContent:e.value;if(!ok||now!==t){if(e.isContentEditable){e.textContent=t}else{var d=Object.getOwnPropertyDescriptor(Object.getPrototypeOf(e),'value');if(d&&d.set)d.set.call(e,t);else e.value=t}}" +
        "e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));return true}catch(x){return false}}" +
        "function collect(root,out){try{var a=root.querySelectorAll('input,textarea,[contenteditable=\"true\"],[contenteditable=\"\"]');for(var i=0;i<a.length;i++)out.push(a[i]);" +
        "var all=root.querySelectorAll('*');for(var j=0;j<all.length&&j<4000;j++){if(all[j].shadowRoot)collect(all[j].shadowRoot,out)}}catch(x){}return out}" +
        "var a=deep(document.activeElement);if(ed(a)&&vis(a))return put(a,t)?'ok':'none';" +
        "var l=collect(document,[]);for(var i=0;i<l.length;i++){var e=l[i];if(ed(e)&&vis(e))return put(e,t)?'ok':'none'}" +
        "return 'none'})(";

    /** Puts the cursor in the page's first editable field (nothing is typed). */
    private static final String FOCUS_JS =
        "(function(){function ed(e){if(!e||e.disabled||e.readOnly)return false;var n=(e.tagName||'').toUpperCase();" +
        "if(n==='TEXTAREA')return true;if(n==='INPUT'){var ty=(e.getAttribute('type')||'text').toLowerCase();return ty!=='hidden'&&ty!=='checkbox'&&ty!=='radio'&&ty!=='submit'&&ty!=='button'&&ty!=='file';}" +
        "return e.isContentEditable===true}" +
        "function vis(e){try{var r=e.getBoundingClientRect();if(r.width<6||r.height<6)return false;var st=getComputedStyle(e);return st.visibility!=='hidden'&&st.display!=='none'}catch(x){return false}}" +
        "function collect(root,out){try{var a=root.querySelectorAll('input,textarea,[contenteditable=\"true\"],[contenteditable=\"\"]');for(var i=0;i<a.length;i++)out.push(a[i]);" +
        "var all=root.querySelectorAll('*');for(var j=0;j<all.length&&j<4000;j++){if(all[j].shadowRoot)collect(all[j].shadowRoot,out)}}catch(x){}return out}" +
        "var l=collect(document,[]);for(var i=0;i<l.length;i++){var e=l[i];if(ed(e)&&vis(e)){try{e.focus();return 'ok'}catch(x){}}}" +
        "return 'none'})()";

    private final RemoteServer.Host remoteHost = new RemoteServer.Host() {
        @Override public void cmd(String c) { runOnUiThread(() -> remoteCmd(c)); }
        @Override public int step() { return seekStep(); }
        @Override public String id() { return myId(); }
        @Override public String sync(String json) {
            try {
                Joined j = joinState(null, new org.json.JSONObject(json));
                showJoined(j);
                wifiNote("", true);
                return j.all.toString();
            } catch (Exception e) { android.util.Log.w("sajo-sync", "wifi " + e); return null; }
        }
        @Override public void step(int n) { setSeekStep(n); }
        @Override public void text(String s, RemoteServer.Reply r) {
            runOnUiThread(() -> {
                String cu = web.getUrl();
                String ch = cu == null ? null : Uri.parse(cu).getHost();
                if (ch != null && isYt(ch)) { r.done(ytSearch(s) ? "ok" : "none"); return; }
                web.evaluateJavascript(TYPE_JS + org.json.JSONObject.quote(s) + ")",
                    v -> r.done(v != null && v.contains("ok") ? "ok" : "none"));
            });
        }
        @Override public void focusField(RemoteServer.Reply r) {
            runOnUiThread(() -> web.evaluateJavascript(FOCUS_JS, v -> r.done(v != null && v.contains("ok") ? "ok" : "none")));
        }
        @Override public void open(String u) {
            runOnUiThread(() -> {
                String url = u.trim();
                if (!url.matches("(?i)^https?://.*")) url = "https://" + url;
                if (url.length() > 2000) return;
                if (ytRoute(web, url)) return;
                web.loadUrl(url);
            });
        }
    };

    // ------------------------------------------------------------------ chromecast
    /** Cast setup the manifest points to (meta-data OPTIONS_PROVIDER_CLASS_NAME = "com.shashti.tv.MainActivity$CastOpts").
     *  The default receiver plays any direct video address (mp4 / m3u8); no app of ours is registered with Google. */
    public static class CastOpts implements OptionsProvider {
        @Override public CastOptions getCastOptions(android.content.Context c) {
            return new CastOptions.Builder()
                    .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
                    .build();
        }
        @Override public java.util.List<SessionProvider> getAdditionalSessionProviders(android.content.Context c) { return null; }
    }

    private CastContext castCtx = null;
    private boolean castTried = false;
    private CastSession castSession = null;
    private MediaInfo castPending = null;
    private long castStartAt = 0;

    /** null (and stays null) on a device without Google Play services, or before the manifest gets the provider line */
    private CastContext castContext() {
        if (!castTried) { castTried = true; try { castCtx = CastContext.getSharedInstance(this); } catch (Throwable t) { castCtx = null; } }
        return castCtx;
    }

    private final SessionManagerListener<CastSession> castListener = new SessionManagerListener<CastSession>() {
        @Override public void onSessionStarted(CastSession s, String id) { castSession = s; castGo(); }
        @Override public void onSessionResumed(CastSession s, boolean wasSuspended) { castSession = s; }
        @Override public void onSessionEnded(CastSession s, int error) { castSession = null; }
        @Override public void onSessionStarting(CastSession s) { }
        @Override public void onSessionStartFailed(CastSession s, int error) { castSession = null; Toast.makeText(MainActivity.this, "📺 تعذّر الاتصال بالشاشة", Toast.LENGTH_SHORT).show(); }
        @Override public void onSessionEnding(CastSession s) { }
        @Override public void onSessionResuming(CastSession s, String id) { }
        @Override public void onSessionResumeFailed(CastSession s, int error) { }
        @Override public void onSessionSuspended(CastSession s, int reason) { }
    };

    /** the page's main video: where it plays from and where it stopped (a blob: address can't leave the page) */
    private static final String CAST_JS = "(function(){var vs=document.querySelectorAll('video'),b=null,bd=0;for(var i=0;i<vs.length;i++){var v=vs[i],d=v.duration||0;if(d>bd){bd=d;b=v}}" +
        "if(!b)return 'null';var s=b.currentSrc||b.src||'';if(!s)return 'null';return JSON.stringify({src:s,t:b.currentTime||0})})()";

    private void castVideo() {
        if (castContext() == null) { Toast.makeText(this, "📺 الكاست محتاج خدمات جوجل بلاي على الجهاز", Toast.LENGTH_LONG).show(); return; }
        if (isYt(pageHost)) { Toast.makeText(this, "📺 يوتيوب بيتبعت من زرار الكاست اللي فيه", Toast.LENGTH_LONG).show(); return; }
        web.evaluateJavascript(CAST_JS, v -> {
            String src = ""; long pos = 0;
            try {
                if (v != null && !v.equals("null") && !v.equals("\"null\"")) {
                    org.json.JSONObject j = new org.json.JSONObject((String) new org.json.JSONTokener(v).nextValue());
                    src = j.optString("src"); pos = (long) j.optDouble("t");
                }
            } catch (Exception ignored) { }
            if (src.isEmpty() || src.startsWith("blob:")) { Toast.makeText(this, "شغّل الفيديو الأول — ولو رابطه محمي (blob) مش هينفع يتبعت", Toast.LENGTH_LONG).show(); return; }
            MediaMetadata md = new MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE);
            md.putString(MediaMetadata.KEY_TITLE, pageTitle == null || pageTitle.isEmpty() ? String.valueOf(pageHost) : pageTitle);
            String type = src.contains(".m3u8") ? "application/x-mpegURL" : src.contains(".mpd") ? "application/dash+xml" : "video/mp4";
            castPending = new MediaInfo.Builder(src).setStreamType(MediaInfo.STREAM_TYPE_BUFFERED).setContentType(type).setMetadata(md).build();
            castStartAt = pos;
            if (castSession != null && castSession.isConnected()) { castGo(); return; }
            try {
                MediaRouteChooserDialog d = new MediaRouteChooserDialog(new androidx.appcompat.view.ContextThemeWrapper(this, androidx.appcompat.R.style.Theme_AppCompat_Dialog));
                d.setRouteSelector(new MediaRouteSelector.Builder()
                        .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
                        .build());
                d.show();
            } catch (Throwable t) { Toast.makeText(this, "📺 تعذّر فتح قائمة الشاشات", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void castGo() {
        if (castSession == null || castPending == null) return;
        RemoteMediaClient rc = castSession.getRemoteMediaClient();
        if (rc == null) return;
        rc.load(castPending, new MediaLoadOptions.Builder().setAutoplay(true).setPlayPosition(castStartAt * 1000L).build());
        castPending = null;
        Toast.makeText(this, "📺 بيبعت على الشاشة — التحكم من نفس الصفحة", Toast.LENGTH_SHORT).show();
    }

    private void castStop() {
        if (castContext() != null) { try { castCtx.getSessionManager().endCurrentSession(true); } catch (Throwable ignored) { } }
        castSession = null;
        Toast.makeText(this, "📺 الكاست اتقفل", Toast.LENGTH_SHORT).show();
    }

    // ============================================================ sajo-sync
    private void syncNote(String m) {
        try { Sync.prefs(this).edit().putString("msg", m == null ? "" : m).apply(); } catch (Throwable t) { }
        syncRefresh();
    }

    /** يحدّث صف «الحساب والتزامن» في الإعدادات من غير ما يقفل الشاشة. */
    private void syncRefresh() {
        runOnUiThread(() -> {
            try { if (atHome()) web.evaluateJavascript("window.__sajoSyncRefresh&&window.__sajoSyncRefresh()", null); } catch (Throwable t) { }
        });
    }

    /** sajo-sync3: one round at a time */
    private final java.util.concurrent.ExecutorService syncLine = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** sajo-wifi: what a join gave: the full state, and whether the watching list here changed */
    private static final class Joined { org.json.JSONObject all; boolean watchNew; }

    private static org.json.JSONObject jsonOr(String t) {
        try { return t == null || t.isEmpty() ? new org.json.JSONObject() : new org.json.JSONObject(t); } catch (Exception e) { return new org.json.JSONObject(); }
    }

    /**
     * Joins this device's lists with another copy (the phone's, the TV's or the cloud's) and keeps the result.
     * js = the launcher's lists as they are now, or null when the launcher is not on screen: then the last kept ones.
     */
    private synchronized Joined joinState(String js, org.json.JSONObject other) throws Exception {   // no film may save its place between the reading and the writing
        long now = System.currentTimeMillis();
        org.json.JSONObject kept = jsonOr(Sync.local(this)), me = jsonOr(js);
        if (kept.optInt("v") < 3) kept = new org.json.JSONObject();   // kept by a version that did not write down removals
        for (org.json.JSONObject o : new org.json.JSONObject[]{kept, me}) { o.remove("watch"); o.remove("watchgone"); }
        me = SyncMerge.merge(me, kept, now);
        org.json.JSONObject w = watchAll(), g = watchGone();
        me.put("watch", w); me.put("watchgone", g);
        Joined j = new Joined();
        j.all = SyncMerge.merge(me, other, now);
        org.json.JSONObject w2 = j.all.getJSONObject("watch"), g2 = j.all.getJSONObject("watchgone");
        if (!SyncMerge.same(w, w2) || !SyncMerge.same(g, g2)) {
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", w2.toString()).putString("watchgone", g2.toString()).commit();
            j.watchNew = true;
        }
        Sync.setLocal(this, j.all.toString());
        return j;
    }

    private void showJoined(Joined j) {
        final String str = j.all.toString();
        final boolean wn = j.watchNew;
        runOnUiThread(() -> {
            if (!atHome()) return;   // his lists are for the launcher page only
            try { web.evaluateJavascript("window.__sajoSyncApply&&window.__sajoSyncApply(" + org.json.JSONObject.quote(str) + "," + wn + ")", null); }
            catch (Throwable t) { }
        });
    }

    private volatile long cloudRetryAt = 0;

    /** One round: this device, then the TV over the Wi-Fi (from the phone), then the cloud if an account is linked. */
    private void syncRound(final String js, final boolean byHand) {
        if (syncLine.isShutdown()) return;
        syncLine.execute(() -> {
            try {
                showJoined(joinState(js, null));
                if (!isTv) wifiRounds(byHand);
                if (Sync.enabled() && Sync.signedIn(this) && (byHand || System.currentTimeMillis() >= cloudRetryAt)) {
                    boolean ok = cloudRound();
                    cloudRetryAt = ok ? 0 : System.currentTimeMillis() + 15 * 60000L;   // a refused account is not asked every minute
                }
            } catch (Exception e) {
                android.util.Log.w("sajo-sync", "round " + e);
            }
        });
    }

    // ---- sajo-wifi: phone <-> TV over the home network, no account
    private String tvPair() { return getSharedPreferences("adblock", MODE_PRIVATE).getString("tvUrl", ""); }

    // sajo-tvs: every TV the phone syncs with. tvUrl stays the one TV the remote control opens
    private final Object tvsLock = new Object();
    private org.json.JSONArray tvs() {
        synchronized (tvsLock) {
            android.content.SharedPreferences sp = Sync.prefs(this);
            String s = sp.getString("tvs", null);
            if (s != null) return WifiTvs.read(s);
            org.json.JSONArray l = new org.json.JSONArray();   // the one TV linked by an earlier version
            try {
                if (!isTv && WifiSync.isPair(tvPair())) {
                    l = WifiTvs.add(l, sp.getString("tvid", ""), tvPair());
                    l = WifiTvs.change(l, 1, new org.json.JSONObject().put("at", sp.getLong("wat", 0)));
                }
            } catch (Exception ignored) { }
            sp.edit().putString("tvs", l.toString()).putString("wmsg", "").apply();
            return l;
        }
    }
    private void tvsSave(org.json.JSONArray l) { Sync.prefs(this).edit().putString("tvs", l.toString()).apply(); }
    private void tvChange(int k, org.json.JSONObject what) throws Exception {
        synchronized (tvsLock) { tvsSave(WifiTvs.change(tvs(), k, what)); }
        syncRefresh();
    }
    private void tvMsg(int k, String m) throws Exception { tvChange(k, new org.json.JSONObject().put("msg", m)); }
    /** the TV has another address now: the remote follows it if this is its TV */
    private void tvMoved(int k, String from, String to) throws Exception {
        if (from.equals(tvPair())) saveTv(to);
        tvChange(k, new org.json.JSONObject().put("url", to));
    }

    private synchronized String myId() {
        String id = Sync.prefs(this).getString("myid", "");
        if (id.isEmpty()) { id = "sajo:" + java.util.UUID.randomUUID(); Sync.prefs(this).edit().putString("myid", id).apply(); }
        return id;
    }

    private void wifiNote(String m, boolean ok) {
        android.content.SharedPreferences.Editor e = Sync.prefs(this).edit().putString("wmsg", m);
        if (ok) e.putLong("wat", System.currentTimeMillis());
        e.apply();
        syncRefresh();
    }

    private void wifiRounds(boolean byHand) throws Exception {
        org.json.JSONArray l = tvs();
        if (l.length() == 0) return;
        if (localIp().isEmpty()) { wifiNote("الموبايل مش على الواي فاي — هيزامن لما ترجع", false); return; }
        if (!Sync.prefs(this).getString("wmsg", "").isEmpty()) wifiNote("", false);
        for (int i = 0; i < l.length(); i++) {   // a TV that fails does not keep the next one from its turn
            try { wifiRound(l.getJSONObject(i), byHand); } catch (Exception e) { android.util.Log.w("sajo-sync", "tv " + e); }
        }
    }

    private static final String TV_OFF = "مقفولة دلوقتي — هتاخد الجديد لما تفتح ساجو عليها";

    private void wifiRound(org.json.JSONObject tv, boolean byHand) throws Exception {
        final int k = tv.getInt("k");
        String url = tv.optString("url"), want = tv.optString("id"), id = WifiSync.id(WifiSync.base(url), 1500);
        if (WifiSync.OLD.equals(id)) { tvMsg(k, "حدّث ساجو عليها لآخر نسخة"); return; }
        boolean there = !id.isEmpty() && (want.isEmpty() || want.equals(id));
        if (!there) {   // off, or the router gave it another address
            if (!byHand && System.currentTimeMillis() < tv.optLong("find")) { tvMsg(k, TV_OFF); return; }
            tvChange(k, new org.json.JSONObject().put("find", System.currentTimeMillis() + 5 * 60000L));
            String to = want.isEmpty() ? null : findTv(want, false);   // never another TV in its place
            if (to == null) { tvMsg(k, TV_OFF); return; }
            tvMoved(k, url, to);
            url = to; id = want;
        }
        WifiSync.Answer a = null;
        for (int i = 0; i < 2; i++) {
            if (WifiTvs.byKey(tvs(), k) == null) return;   // removed meanwhile
            a = WifiSync.http(WifiSync.base(url) + "/y?k=" + WifiSync.pin(url), joinState(null, null).all.toString(), 2000, 15000);
            if (a.code != 403 || i == 1) break;
            String to = findTv(id, false);   // a new number was made on the TV: it tells it to the phones of the house
            if (to == null) break;
            tvMoved(k, url, to);
            url = to;
        }
        if (a.code == 200) {
            Joined j = joinState(null, new org.json.JSONObject(a.body));
            tvChange(k, new org.json.JSONObject().put("id", id).put("at", System.currentTimeMillis()).put("msg", "").put("find", 0));
            showJoined(j);
        } else tvMsg(k, a.code == 403 ? "رقمها اتغيّر — امسح كودها من جديد" : a.code == 429 ? "رافضة مؤقتًا، هيحاول لوحده" : "ما ردتش (" + a.code + ")، هيحاول لوحده");
    }

    /** the address of the TV with this id, or (fresh) of one that is not in the list yet: every TV of the house answers the broadcast */
    private String findTv(String want, boolean fresh) {
        for (int i = 0; i < 2; i++) for (String u : discoverAll()) {
            String id = WifiSync.id(WifiSync.base(u), 1500);
            if (!id.startsWith("sajo:") || id.equals(myId())) continue;
            if (fresh ? WifiTvs.same(tvs(), id, u) == null : want.equals(id)) return u;
        }
        return null;
    }

    private java.util.List<String> discoverAll() {
        java.util.LinkedHashSet<String> got = new java.util.LinkedHashSet<>();
        try (java.net.DatagramSocket so = new java.net.DatagramSocket()) {
            so.setBroadcast(true);
            byte[] out = "SAJO?".getBytes(StandardCharsets.UTF_8);
            so.send(new java.net.DatagramPacket(out, out.length, java.net.InetAddress.getByName("255.255.255.255"), 47823));
            long end = SystemClock.elapsedRealtime() + 1800;
            for (long left; (left = end - SystemClock.elapsedRealtime()) > 0 && got.size() < 12; ) {
                so.setSoTimeout((int) left);
                java.net.DatagramPacket in = new java.net.DatagramPacket(new byte[1024], 1024);
                so.receive(in);
                String u = WifiSync.answer(new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8), in.getAddress().getHostAddress());
                if (!u.isEmpty()) got.add(u);
            }
        } catch (Exception ignored) { }   // the time is over
        return new java.util.ArrayList<>(got);
    }

    /** a scanned or a found TV joins the list */
    private void wifiPaired(final String url) {
        if (!WifiSync.isPair(url)) { wifiNote("الكود ده مش كود الشاشة", false); return; }
        wifiNote("بزامن…", false);
        syncLine.execute(() -> {
            try {
                String id = WifiSync.id(WifiSync.base(url), 2500);
                if (WifiSync.OLD.equals(id)) { wifiNote("حدّث ساجو على الشاشة دي لآخر نسخة وبعدين ضيفها", false); return; }
                if (id.isEmpty()) { wifiNote("الشاشة ما ردتش — اتأكد إن الموبايل على نفس الواي فاي وامسح الكود تاني", false); return; }
                synchronized (tvsLock) {
                    org.json.JSONArray l = WifiTvs.add(tvs(), id, url);
                    if (l == null) { wifiNote("وصلت لأقصى عدد شاشات — افصل واحدة الأول", false); return; }
                    tvsSave(l);
                }
                if (!WifiSync.isPair(tvPair())) saveTv(url);   // the remote's first TV
                wifiNote("", false);
                syncRound(null, true);
            } catch (Exception e) { wifiNote("الشاشة ما اتضافتش — جرّب تاني", false); }
        });
    }
    private boolean scanForSync = false;

    /** read the cloud, join, save only if the cloud has not changed meanwhile (or join again), then show it here */
    private boolean cloudRound() throws Exception {
        Sync.why = "";
        for (int i = 0; i < 5; i++) {
            Sync.Doc doc = Sync.pull(this);
            if (doc == null) break;
            org.json.JSONObject cloud = jsonOr(doc.state);
            Joined j = joinState(null, cloud);
            int r = SyncMerge.same(j.all, cloud) ? Sync.SAVED : Sync.push(this, j.all.toString(), doc);
            showJoined(j);
            if (r == Sync.CHANGED) { if (i == 4) Sync.why = "جهاز تاني بيكتب دلوقتي، هيحاول لوحده"; Thread.sleep(300 + (long) (Math.random() * 700)); continue; }
            if (r != Sync.SAVED) break;
            Sync.prefs(this).edit().putLong("pushedAt", System.currentTimeMillis()).apply();
            syncNote("");
            return true;
        }
        syncNote("المزامنة فشلت: " + Sync.why);
        return false;
    }

    /** شاشة كود الجهاز: تظهر على التلفزيون والموبايل، والدخول بيتم من أي جهاز تاني. */
    private void syncAsk() {
        if (!Sync.enabled()) {
            new android.app.AlertDialog.Builder(this).setTitle("مزامنة حساب جوجل")
                .setMessage("المزامنة لسه مش مظبوطة على السيرفر.")
                .setPositiveButton("تمام", null).show();
            return;
        }
        if (Sync.signedIn(this)) {
            new android.app.AlertDialog.Builder(this).setTitle("مزامنة حساب جوجل")
                .setMessage("مربوط بحساب: " + Sync.email(this) + "\n\nعايز تزامن دلوقتي؟")
                .setPositiveButton("زامن", (d2, w) -> syncRound(null, true))
                .setNegativeButton("إلغاء", null).show();
            return;
        }
        final android.widget.TextView tv = new android.widget.TextView(this);
        float den = getResources().getDisplayMetrics().density;
        tv.setPadding((int) (20 * den), (int) (16 * den), (int) (20 * den), (int) (8 * den));
        tv.setTextSize(16f);
        tv.setText("بجهّز كود الدخول…");
        final android.app.AlertDialog d = new android.app.AlertDialog.Builder(this)
            .setTitle("مزامنة حساب جوجل").setView(tv).setNegativeButton("إلغاء", null).create();
        d.show();
        Sync.startDevice(this, new Sync.Cb() {
            @Override public void progress(final String code, final String url, final String msg) {
                runOnUiThread(() -> {
                    StringBuilder b = new StringBuilder();
                    if (msg != null && msg.length() > 0) b.append(msg).append("\n\n");
                    if (code != null && code.length() > 0) {
                        b.append("الكود: ").append(code).append("\n\n");
                        b.append("افتح اللينك ده من الموبايل أو الكمبيوتر:\n")
                         .append(url == null || url.length() == 0 ? "https://www.google.com/device" : url).append("\n\n");
                        b.append("اكتب الكود وسجّل بحساب جوجل، والشاشة هتتزامن لوحدها.");
                    }
                    tv.setText(b.toString());
                });
            }
            @Override public void done(final boolean ok, final String msg) {
                runOnUiThread(() -> {
                    if (ok) { try { d.dismiss(); } catch (Throwable t) { } syncNote("مربوط"); syncRefresh(); syncRound(null, true); }
                    else tv.setText(msg == null ? "ما قدرتش أدخل" : msg);
                });
            }
        });
    }

    /** sajo-key: written into the launcher page when it is served, new on every run. Other sites cannot read that page. */
    private final String homeKey = newHomeKey();
    private static String newHomeKey() {
        byte[] b = new byte[24];
        new java.security.SecureRandom().nextBytes(b);
        StringBuilder o = new StringBuilder();
        for (byte x : b) o.append(String.format("%02x", x & 0xff));
        return o.toString();
    }

    /**
     * sajo-key: what every page (and every ad frame in it) can reach as window.Android: only what the scripts we put in
     * the sites call. Everything else in Bridge goes through homeCall, which needs the launcher's key.
     * A new command for the launcher goes in Bridge alone; one that a site script calls is added here too.
     */
    private class SiteBridge {
        private final Bridge all = new Bridge();
        private final java.util.Map<String, java.lang.reflect.Method> cmds = new java.util.HashMap<>();
        SiteBridge() {
            for (java.lang.reflect.Method m : Bridge.class.getDeclaredMethods())
                if (m.isAnnotationPresent(JavascriptInterface.class)) { m.setAccessible(true); cmds.put(m.getName(), m); }
        }
        @JavascriptInterface public String homeNames(String key) {
            return homeKey.equals(key) ? new org.json.JSONArray(cmds.keySet()).toString() : "[]";
        }
        @JavascriptInterface public String homeCall(String key, String name, String argsJson) {
            org.json.JSONObject out = new org.json.JSONObject();
            try {
                java.lang.reflect.Method m = homeKey.equals(key) ? cmds.get(name) : null;
                if (m == null) return "{\"e\":\"no\"}";
                org.json.JSONArray in = new org.json.JSONArray(argsJson);
                Class<?>[] t = m.getParameterTypes();
                Object[] a = new Object[t.length];
                for (int i = 0; i < t.length; i++) {
                    if (t[i] == String.class) a[i] = in.isNull(i) ? null : in.optString(i);
                    else if (t[i] == boolean.class) a[i] = in.optBoolean(i, in.optDouble(i, 0) != 0);
                    else if (t[i] == int.class) a[i] = (int) in.optDouble(i, 0);
                    else if (t[i] == double.class) a[i] = in.optDouble(i, Double.NaN);
                    else throw new IllegalStateException("type " + t[i]);
                }
                Object r = m.invoke(all, a);
                if (r instanceof Double && !Double.isFinite((Double) r)) r = 0;
                if (r != null) out.put("v", r);
                return out.toString();
            } catch (Throwable e) {
                Throwable c = e.getCause() == null ? e : e.getCause();
                android.util.Log.w("sajo-key", name + " " + c);
                return "{\"e\":" + org.json.JSONObject.quote(String.valueOf(c)) + "}";
            }
        }
        @JavascriptInterface public void wallSeen(String what) { all.wallSeen(what); }
        @JavascriptInterface public void fsChanged(boolean on) { all.fsChanged(on); }
        @JavascriptInterface public boolean introAuto() { return all.introAuto(); }
        @JavascriptInterface public double introEnd(String host) { return all.introEnd(host); }
        @JavascriptInterface public void introLearn(String host, int sec) { all.introLearn(host, sec); }
        @JavascriptInterface public void introSkipped(int sec) { all.introSkipped(sec); }
        @JavascriptInterface public void dl(String u) { all.dl(u); }
        @JavascriptInterface public void adClosed() { all.adClosed(); }
        @JavascriptInterface public void progress(double t, double d) { all.progress(t, d); }
        @JavascriptInterface public void catalogProgress(double t, double d, String kind) { all.catalogProgress(t, d, kind); }
        @JavascriptInterface public void scrollSave(int y) { all.scrollSave(y); }
        @JavascriptInterface public int scrollAt() { return all.scrollAt(); }
        @JavascriptInterface public void scrollDone(int y) { all.scrollDone(y); }
        @JavascriptInterface public double resumeAt() { return all.resumeAt(); }
        @JavascriptInterface public double resumeKey(String raw) { return all.resumeKey(raw); }
        @JavascriptInterface public void progressKey(String key, double t, double d, String kind, String title, String poster) { all.progressKey(key, t, d, kind, title, poster); }
        @JavascriptInterface public void videoStarted() { all.videoStarted(); }
        @JavascriptInterface public void note(String l) { all.note(l); }
        @JavascriptInterface public void seekPos(double t, double d) { all.seekPos(t, d); }
        @JavascriptInterface public void filmHere(double rate) { runOnUiThread(() -> stripAnswer(rate)); }   /* sajo-strip */
        @JavascriptInterface public void fsPressed() { all.fsPressed(); }
        @JavascriptInterface public void boxes(String json) { all.boxes(json); }
        @JavascriptInterface public void probe(String line) { all.probe(line); }
        @JavascriptInterface public void fsOn() { all.fsOn(); }
        @JavascriptInterface public void fsOff() { all.fsOff(); }
        @JavascriptInterface public void mediaInfo(String cmd, double cur, double dur, boolean paused) { all.mediaInfo(cmd, cur, dur, paused); }
        @JavascriptInterface public void zapped(String r) { all.zapped(r); }
        @JavascriptInterface public String sl(String host) { return all.sl(host); }
        @JavascriptInterface public String css(String host) { return all.css(host); }
        @JavascriptInterface public int zoomMode() { return MainActivity.this.zoomMode(); }   /* sajo-zoom */
    }

    private class Bridge {
        // ------------------------------------------------ sajo-sync (حساب جوجل)
        @JavascriptInterface
        public String syncInfo() {
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("enabled", Sync.enabled());
                o.put("signed", Sync.signedIn(MainActivity.this));
                o.put("email", Sync.email(MainActivity.this));
                android.content.SharedPreferences sp = Sync.prefs(MainActivity.this);
                o.put("at", sp.getLong("pushedAt", 0));
                o.put("msg", sp.getString("msg", ""));
                o.put("err", sp.getString("fberr", ""));
                o.put("paused", Sync.paused(MainActivity.this));
                o.put("account", Sync.hasAccount(MainActivity.this));
                o.put("tv", isTv);
                o.put("wifi", isTv ? remoteSrv != null : tvs().length() > 0);
                if (!isTv) o.put("tvs", WifiTvs.shown(tvs()));
                o.put("wat", sp.getLong("wat", 0));
                o.put("wmsg", sp.getString("wmsg", ""));
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }

        @JavascriptInterface
        public void syncStart() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    /* فيه حساب محفوظ؟ نرجّعه بضغطة واحدة بدل كود جهاز جديد */
                    if (Sync.hasAccount(MainActivity.this)) {
                        Sync.resume(MainActivity.this);
                        syncNote("مربوط");
                        syncRefresh();
                        syncRound(null, true);
                        return;
                    }
                    syncAsk();
                }
            });
        }

        @JavascriptInterface
        public void syncSignOut() { Sync.pause(MainActivity.this); syncNote(""); syncRefresh(); }

        @JavascriptInterface
        public void syncPush(String json) { syncRound(json, false); }

        @JavascriptInterface
        public void syncNow(String json) { syncRound(json, true); }

        /** sajo-wifi (phone): finds the TV by itself */
        @JavascriptInterface
        public void wifiPair() {
            if (isTv) return;
            wifiNote("بدوّر على الشاشة…", false);
            syncLine.execute(() -> {
                String u = findTv("", true);
                if (u != null) { wifiPaired(u); return; }
                wifiNote("مش لاقي شاشة جديدة — افتح ساجو عليها على نفس الواي فاي، أو امسح كودها", false);
            });
        }
        @JavascriptInterface
        public void wifiScan() { runOnUiThread(() -> { scanForSync = true; startQrScan(); }); }
        /** sajo-tvs: one more TV: by its code, or found on the Wi-Fi */
        @JavascriptInterface
        public void wifiAdd() {
            if (isTv) return;
            runOnUiThread(() -> new android.app.AlertDialog.Builder(MainActivity.this).setTitle("ضيف شاشة")
                .setItems(new String[]{"امسح الكود اللي على الشاشة", "دوّر عليها على الواي فاي"}, (d, w) -> { if (w == 0) wifiScan(); else wifiPair(); })
                .setNegativeButton("رجوع", null).show());
        }
        @JavascriptInterface
        public void wifiForget(int k) {
            try {
                synchronized (tvsLock) {
                    org.json.JSONObject t = WifiTvs.byKey(tvs(), k);
                    if (t == null) return;
                    if (t.optString("url").equals(tvPair())) tvForget();
                    tvsSave(WifiTvs.remove(tvs(), k));
                }
                wifiNote("", false);
            } catch (Exception ignored) { }
        }
        @JavascriptInterface
        public void wifiRename(final int k) {
            runOnUiThread(() -> {
                org.json.JSONObject t = WifiTvs.byKey(tvs(), k);
                if (t == null) return;
                final android.widget.EditText in = new android.widget.EditText(MainActivity.this);
                in.setSingleLine(true);
                in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
                in.setText(t.optString("name"));
                in.setSelection(in.length());
                new android.app.AlertDialog.Builder(MainActivity.this).setTitle("اسم الشاشة").setView(in)
                    .setPositiveButton("احفظ", (d, w) -> {
                        String n = in.getText().toString().trim();
                        try { if (!n.isEmpty()) tvChange(k, new org.json.JSONObject().put("name", n)); } catch (Exception ignored) { }
                    })
                    .setNegativeButton("رجوع", null).show();
            });
        }

        @JavascriptInterface
        public void syncPull() { syncRound(null, true); }

        /** {"m":[{"id":"..","when":ms,"t":"title"}],"u":["https://site1","https://site2"]}: alarms 5 minutes before each match (phone only) */
        @JavascriptInterface
        public void setMatchAlerts(String json) {
            if (isTv) return;
            new Thread(() -> {
                try {
                    org.json.JSONObject o = new org.json.JSONObject(json);
                    org.json.JSONArray m = o.optJSONArray("m"), u = o.optJSONArray("u");
                    android.content.SharedPreferences sp = getSharedPreferences("matchalerts", MODE_PRIVATE);
                    android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
                    for (String old : sp.getStringSet("ids", new java.util.HashSet<String>())) {
                        int code = Integer.parseInt(old);
                        android.app.PendingIntent op = android.app.PendingIntent.getBroadcast(MainActivity.this, code, new Intent(MainActivity.this, MatchReceiver.class), android.app.PendingIntent.FLAG_NO_CREATE | android.app.PendingIntent.FLAG_IMMUTABLE);
                        if (op != null) am.cancel(op);
                    }
                    java.util.HashSet<String> ids = new java.util.HashSet<>();
                    long now = System.currentTimeMillis();
                    for (int i = 0; m != null && i < m.length() && i < 40; i++) {
                        org.json.JSONObject x = m.getJSONObject(i);
                        long at = x.getLong("when") - 5 * 60 * 1000L;
                        if (at <= now + 15000) continue;
                        int code = 0x4d000000 | (x.getString("id").hashCode() & 0xffffff);
                        Intent in = new Intent(MainActivity.this, MatchReceiver.class).putExtra("t", x.optString("t")).putExtra("id", code);
                        android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(MainActivity.this, code, in, android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
                        if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
                        else am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
                        ids.add(String.valueOf(code));
                    }
                    sp.edit().putStringSet("ids", ids).putString("urls", u == null ? "[]" : u.toString()).apply();
                    MainActivity.this.diag("MATCHALERTS " + ids.size());
                } catch (Exception e) { MainActivity.this.diag("MATCHALERTS-ERR " + e); }
            }).start();
        }
        /** phone remote: {"on":true,"ip":"192.168.1.5","port":8765,"pin":"123456"} */
        @JavascriptInterface
        public String remoteInfo() {
            try {
                return new org.json.JSONObject().put("on", remoteSrv != null).put("ip", localIp()).put("port", remotePort).put("pin", remotePin()).toString();
            } catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface
        public void setRemote(boolean on) {
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("remote", on).apply();
            runOnUiThread(() -> { if (on) startRemote(); else stopRemote(); });
        }
        /** عنوان الريموت الكامل (نفس اللي بيتحط في كود الـQR). */
        @JavascriptInterface
        public String pairUrl() {
            try { return "http://" + localIp() + ":" + remotePort + "/?k=" + remotePin(); } catch (Exception e) { return ""; }
        }
        /** كود QR كصورة PNG جاهزة للعرض في صفحة الإعدادات — الموبايل يمسحه فيفتح الريموت على طول. */
        @JavascriptInterface
        public String pairQr() {
            try {
                if (remoteSrv == null) {
                    runOnUiThread(new Runnable() { @Override public void run() { startRemote(); } });
                    for (int i = 0; i < 30 && remotePort == 0; i++) Thread.sleep(50);
                }
                String url = "http://" + localIp() + ":" + remotePort + "/?k=" + remotePin();
                if (remotePort == 0 || localIp().isEmpty()) return "";
                java.util.Map<com.google.zxing.EncodeHintType, Object> hints = new java.util.EnumMap<com.google.zxing.EncodeHintType, Object>(com.google.zxing.EncodeHintType.class);
                hints.put(com.google.zxing.EncodeHintType.MARGIN, 1);
                com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter()
                        .encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 560, 560, hints);
                android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(560, 560, android.graphics.Bitmap.Config.ARGB_8888);
                for (int y = 0; y < 560; y++) for (int x = 0; x < 560; x++)
                    bmp.setPixel(x, y, m.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bo);
                return "data:image/png;base64," + android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
            } catch (Throwable t) { return ""; }
        }
        /* sajo-yt1368: كود QR لأي نص (نسخة احتياطية) */
        @JavascriptInterface
        public String qrPng(final String text) {
            try {
                java.util.Map<com.google.zxing.EncodeHintType, Object> hints = new java.util.EnumMap<com.google.zxing.EncodeHintType, Object>(com.google.zxing.EncodeHintType.class);
                hints.put(com.google.zxing.EncodeHintType.MARGIN, 1);
                com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter()
                        .encode(text == null ? "" : text, com.google.zxing.BarcodeFormat.QR_CODE, 620, 620, hints);
                android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(620, 620, android.graphics.Bitmap.Config.ARGB_8888);
                for (int y = 0; y < 620; y++) for (int x = 0; x < 620; x++)
                    bmp.setPixel(x, y, m.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bo);
                return "data:image/png;base64," + android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
            } catch (Throwable t) { return ""; }
        }
        /* sajo-yt1368: بحث بالصوت */
        @JavascriptInterface
        public void voiceSearch() {
            runOnUiThread(new Runnable() { public void run() {
                try {
                    Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                    i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                    i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
                    startActivityForResult(i, VOICE_REQ);
                } catch (Exception e) { Toast.makeText(MainActivity.this, "مفيش تعرّف صوت على الجهاز ده", Toast.LENGTH_LONG).show(); }
            } });
        }
        @JavascriptInterface
        public void newRemotePin() {
            getSharedPreferences("adblock", MODE_PRIVATE).edit().remove("rpin").apply();
            runOnUiThread(() -> { if (remoteSrv != null) { stopRemote(); startRemote(); } });
        }
        /** الموبايل: آخر تلفزيون محفوظ + فتح الريموت جوه التطبيق نفسه. */
        @JavascriptInterface public void wallSeen(String what) {
            if (pageHost == null) return;
            String h = FilterEngine.base(pageHost);
            if (h == null || h.isEmpty() || h.equals(wallHost)) return;
            wallHost = h;
            MainActivity.this.diag("WALL " + h + " " + what);
            runOnUiThread(MainActivity.this::showWallChip);
        }
        @JavascriptInterface public boolean isTv() { return isTv; }
        @JavascriptInterface public void ytKeep(int on) {
            ytEmbed = (on == 1);
            MainActivity.this.diag("ytKeep " + on + " paused=" + activityPaused);
            if (on != 1 && activityPaused) ui.post(() -> stopKeeping());
        }
        @JavascriptInterface public int screenPct() { return MainActivity.this.screenPct(); }
        @JavascriptInterface public void setScreenPct(int v) { MainActivity.this.setScreenPct(v); }
        @JavascriptInterface public String versionName() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }
        /** الجافاسكريبت بيقولنا دخلنا أو خرجنا من الفول سكرين: نخبّي الماوس جوه ونرجّعه لما نخرج */
        @JavascriptInterface public void fsChanged(final boolean on) {
            runOnUiThread(new Runnable() { public void run() {
                fsPage = on;
                if (!isTv || cursor == null) return;
                cursor.setVisibility(on && !mouseFree() ? View.GONE : (!atHome() ? View.VISIBLE : View.GONE));
            } });
        }
        @JavascriptInterface public String tvUrl() { return getSharedPreferences("adblock", MODE_PRIVATE).getString("tvUrl", ""); }
        @JavascriptInterface public void tvForget() { getSharedPreferences("adblock", MODE_PRIVATE).edit().remove("tvUrl").apply(); }
        @JavascriptInterface public void tvOpen() { final String u = tvUrl(); if (u.length() > 0) runOnUiThread(new Runnable() { public void run() { openRemoteView(u); } }); }
        @JavascriptInterface public void tvScan() { runOnUiThread(new Runnable() { public void run() { startQrScan(); } }); }
        @JavascriptInterface public void tvConnect(final String pin) {
            new Thread(new Runnable() { public void run() {
                final String url = discoverTv(pin);
                runOnUiThread(new Runnable() { public void run() {
                    if (url == null) Toast.makeText(MainActivity.this, "مش لاقي التلفزيون — اتأكد إن الموبايل والتلفزيون على نفس الواي فاي", Toast.LENGTH_LONG).show();
                    else { saveTv(url); openRemoteView(url); }
                } });
            } }).start();
        }
        /** intro skipping: learned from the viewer, applied by itself when the setting is on */
        @JavascriptInterface
        public boolean introAuto() { return getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("introauto", true); }   /* sajo-p1348 */
        @JavascriptInterface
        public void setIntroAuto(boolean on) { getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("introauto", on).apply(); }
        @JavascriptInterface
        public double introEnd(String host) { return introEndFor(host); }
        @JavascriptInterface
        public void introLearn(String host, int sec) {
            try {
                if (host == null || sec < 20 || sec > 330) return;
                org.json.JSONObject m = introMap();
                String key = FilterEngine.base(host);
                int old = m.optInt(key, 0);
                m.put(key, sec);
                getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("intro", m.toString()).apply();
                if (Math.abs(old - sec) > 3) runOnUiThread(() -> Toast.makeText(MainActivity.this, "🧠 اتعلّمت مدة المقدمة: " + sec + " ث", Toast.LENGTH_SHORT).show());
            } catch (Exception ignored) { }
        }
        @JavascriptInterface
        public void introSkipped(int sec) { runOnUiThread(() -> Toast.makeText(MainActivity.this, "⏭ تخطّينا المقدمة", Toast.LENGTH_SHORT).show()); }
        @JavascriptInterface
        public boolean autoNext() { return autoNextOn(); }
        @JavascriptInterface
        public void setAutoNext(boolean on) { getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("autonext", on).apply(); }
        /** sleep timer from the launcher's settings (0 cancels) */
        @JavascriptInterface
        public void sleepTimer(int minutes) {
            runOnUiThread(() -> {
                ui.removeCallbacks(sleepRun);
                if (minutes > 0) { sleepAt = SystemClock.elapsedRealtime() + minutes * 60000L; ui.postDelayed(sleepRun, minutes * 60000L); }
                else sleepAt = 0;
            });
        }
        @JavascriptInterface
        public int sleepLeft() { return sleepAt == 0 ? 0 : (int) Math.max(0, (sleepAt - SystemClock.elapsedRealtime()) / 60000L); }
        /** progress saved on another device: resume from there */
        /** sajo-p1348: ينزّل الفيديو اللي شغّال دلوقتي (رابط مباشر) في الأفلام/SajoTV */
        @JavascriptInterface
        public void dl(final String u) {
            if (u == null || !(u.startsWith("http://") || u.startsWith("https://"))) return;
            runOnUiThread(() -> {
                try {
                    String name = "Sajo-" + System.currentTimeMillis() + ".mp4";
                    android.app.DownloadManager dm = (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    if (dm == null) return;
                    android.app.DownloadManager.Request r = new android.app.DownloadManager.Request(android.net.Uri.parse(u));
                    r.setTitle("Sajo TV");
                    r.setDescription(name);
                    r.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    r.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_MOVIES, "SajoTV/" + name);
                    r.addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 12)");
                    dm.enqueue(r);
                    showMediaBar("⤓ التنزيل بدأ — الأفلام/SajoTV");
                } catch (Exception e) { try { showMediaBar("⤓ مش قادر أنزّل الرابط ده"); } catch (Exception ignored) { } }
            });
        }
        @JavascriptInterface
        public void seedWatch(String url, double t, double d) { if (url != null && d > 60 && t >= 0) saveWatch(url, t, d, null, null); playOnceAt = System.currentTimeMillis(); }
        /** progress records from the cloud (other devices): merged in the background, newest wins */
        @JavascriptInterface
        public void importWatch(final String json) { if (json != null) new Thread(() -> mergeWatch(json)).start(); }
        /** launcher only: downloads a page (no CORS here) and hands the HTML to window.__pageCb(id, html) */
        @JavascriptInterface
        /** sajo-find2: a site behind a browser check (Cloudflare's «Just a moment…», Shahid4u) answers plain requests
            with the check page. This reads it in a hidden page instead, as a browser, with the cookies the main page
            already earned there, waits until the check has let it through, and hands the page's HTML back. */
        public void fetchRendered(final String url, final String id) {
            if (pageUrl != null || url == null || id == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
            runOnUiThread(() -> {
                final WebView w;
                try {
                    w = new WebView(MainActivity.this);
                    w.setLayoutParams(new FrameLayout.LayoutParams(2, 2));
                    w.setAlpha(0f);
                    root.addView(w, 0);
                } catch (Throwable t) { deliverPage(id, ""); return; }
                final String host = Uri.parse(url).getHost();
                final boolean[] over = {false};
                final long t0 = SystemClock.uptimeMillis();
                try {
                    WebSettings ws = w.getSettings();
                    ws.setJavaScriptEnabled(true);
                    ws.setDomStorageEnabled(true);
                    ws.setMediaPlaybackRequiresUserGesture(true);
                    ws.setSupportMultipleWindows(false);
                    ws.setUserAgentString(web.getSettings().getUserAgentString());
                    android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
                } catch (Throwable ignored) { }
                w.setWebViewClient(new WebViewClient() {
                    @Override public boolean onRenderProcessGone(WebView gv, android.webkit.RenderProcessGoneDetail gd) { return true; }   /* sajo-gone */
                    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        String h = r.getUrl().getHost();   /* the check may move it on its own site; nothing else */
                        return h == null || host == null || !(h.equals(host) || h.endsWith("." + host) || host.endsWith("." + h));
                    }
                    @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                        try { if (adblock != null && !r.isForMainFrame() && adblock.match(r.getUrl().toString(), host, typeOf(r)) != null) return new WebResourceResponse("text/plain", "utf-8", new java.io.ByteArrayInputStream(new byte[0])); } catch (Throwable ignored) { }
                        return null;
                    }
                });
                final Runnable[] poll = new Runnable[1];
                poll[0] = () -> {
                    if (over[0]) return;
                    w.evaluateJavascript("(function(){try{var t=document.title||'',h=document.documentElement.outerHTML||'';"
                            + "var chk=/just a moment|attention required|checking your browser|لحظة من فضلك|cf-browser-verification|challenge-platform/i.test(t+' '+h.slice(0,4000));"
                            + "return JSON.stringify({c:chk,r:document.readyState,h:h})}catch(e){return ''}})()", val -> {
                        if (over[0]) return;
                        String html = ""; boolean chk = true; String rs = "";
                        try {
                            Object o = new org.json.JSONTokener(val == null ? "\"\"" : val).nextValue();
                            if (o instanceof String && !((String) o).isEmpty()) {
                                org.json.JSONObject j = new org.json.JSONObject((String) o);
                                html = j.optString("h", ""); chk = j.optBoolean("c", true); rs = j.optString("r", "");
                            }
                        } catch (Throwable ignored) { }
                        long el = SystemClock.uptimeMillis() - t0;
                        boolean ready = !chk && "complete".equals(rs) && html.length() > 1500;
                        if (ready || el > 25000) {
                            over[0] = true;
                            android.util.Log.i("sajo-find", "fetchRendered " + (ready ? "ok" : "gave up") + " " + el + "ms bytes=" + html.length() + " " + url);
                            deliverPage(id, ready ? html : "");
                            w.postDelayed(() -> { try { root.removeView(w); w.destroy(); } catch (Throwable ignored) { } }, 300);
                        } else w.postDelayed(poll[0], 1200);
                    });
                };
                try { w.loadUrl(url); } catch (Throwable t) { over[0] = true; deliverPage(id, ""); return; }
                w.postDelayed(poll[0], 1500);
            });
        }
        @JavascriptInterface
        public void fetchPage(final String url, final String id) {
            if (pageUrl != null || url == null || id == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
            new Thread(() -> {
                String html = "";
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(10000); c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36");
                    c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
                    if (c.getResponseCode() == 200) {
                        java.io.InputStream in = c.getInputStream();
                        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                        byte[] b = new byte[8192]; int n, tot = 0;
                        while (tot < 1500000 && (n = in.read(b)) > 0) { bo.write(b, 0, n); tot += n; }
                        in.close();
                        html = bo.toString("UTF-8");
                    }
                    c.disconnect();
                } catch (Exception ignored) { }
                final String js = "window.__pageCb&&window.__pageCb(" + org.json.JSONObject.quote(id) + "," + org.json.JSONObject.quote(html) + ")";
                runOnUiThread(() -> { if (pageUrl == null) web.evaluateJavascript(js, null); });
            }).start();
        }
        /** for the launcher: sites that moved ({"https://old":{"to":"https://new","n":2}}) */
        @JavascriptInterface
        public String redirects() { return MainActivity.this.getSharedPreferences("redirects", MODE_PRIVATE).getString("m", "{}"); }
        @JavascriptInterface
        public void clearRedirect(String from) {
            try {
                android.content.SharedPreferences sp = MainActivity.this.getSharedPreferences("redirects", MODE_PRIVATE);
                org.json.JSONObject all = new org.json.JSONObject(sp.getString("m", "{}"));
                all.remove(from);
                sp.edit().putString("m", all.toString()).apply();
            } catch (Exception ignored) { }
        }
        /** Hiding rules for a frame of the current page (empty on the launcher). */
        @JavascriptInterface
        public void adClosed() { adClosedInFrame = true; }
        /** a video on the page is at t of d seconds (sent every few seconds while it plays) */
        @JavascriptInterface
        public void progress(double t, double d) { catalogProgress(t, d, ""); }
        @JavascriptInterface
        public void catalogProgress(double t, double d, String kind) {
            final String url = normKey(pageUrl), title = goodTitle(pageUrl);
            if (url == null || d < minDur(url) || t < 1 || !Double.isFinite(t) || !Double.isFinite(d)) return;
            saveWatch(url, t, d, title, null, kind);
            try { String from = fromPage(pageUrl); if (from != null) MainActivity.this.saveWatchFrom(url, from); } catch (Exception ignored) { }
            if ("music".equals(kind) || "clip".equals(kind)) return;
            try {
                org.json.JSONObject wo = MainActivity.this.watchAll().optJSONObject(url);
                if (wo == null || wo.optString("img", "").isEmpty()) runOnUiThread(() -> web.evaluateJavascript(POSTER_JS, pv -> {
                    try {
                        String p = pv == null || pv.equals("null") ? "" : (String) new org.json.JSONTokener(pv).nextValue();
                        if (p == null || !p.startsWith("http")) p = fallbackImg(pageUrl);   // sajo-cwtitle: the episode page's picture
                        if (p != null && p.startsWith("http")) MainActivity.this.saveWatchImg(url, p);
                    } catch (Exception ignored) { }
                }));
            } catch (Exception ignored) { }
            if (t / d >= 0.97) runOnUiThread(() -> web.evaluateJavascript(NEXT_JS, v -> {
                try { String n = v == null || v.equals("null") ? "" : (String) new org.json.JSONTokener(v).nextValue(); if (!n.isEmpty()) { saveWatch(url, t, d, title, n); if (t / d >= 0.985 && autoNextOn()) scheduleAutoNext(url, n); } } catch (Exception ignored) { }
            }));
        }
        /** مكان السكرول في الصفحة دي (بيتسجّل من scroll.js) */
        @JavascriptInterface
        public void scrollSave(int y) { if (y >= 100) saveScrollFor(pageUrl, y); }
        @JavascriptInterface
        public int scrollAt() { return scrollAtFor(pageUrl); }
        @JavascriptInterface
        public void scrollDone(int y) {
            MainActivity.this.diag("scroll resumed " + y);
        }

        /** where to resume this page's video (0 = from the start) */
        @JavascriptInterface
        public double resumeAt() { return resumeKey(pageUrl); }
        /** sajo-cw2: where a video was left, by its key (YouTube passes its video id, our player its page) */
        @JavascriptInterface
        public double resumeKey(String raw) {
            if (raw == null) return 0;
            String url = normKey(raw);
            org.json.JSONObject all = watchAll(), o = all.optJSONObject(url);
            if (o == null) o = all.optJSONObject(raw);
            if (o == null) return 0;
            double t = o.optDouble("t", 0), d = o.optDouble("d", 0);
            android.util.Log.i("sajo-resume", "key=" + url + " t=" + t + " d=" + d);
            if (t > (url.contains("/web/selftest") || url.contains("/selftest-watch") ? 1 : 30) && d >= minDur(url) && o.optString("contentType", "").isEmpty() && t / d < 0.97) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "⏯ كمّلنا من " + hms(t), Toast.LENGTH_SHORT).show());
                return t;
            }
            return 0;
        }
        /** sajo-cw2: progress by key, with the name and the picture (our own player, and YouTube by video id) */
        @JavascriptInterface
        public void progressKey(String key, double t, double d, String kind, String title, String poster) {
            if (key == null || !Double.isFinite(t) || !Double.isFinite(d)) return;
            String k = normKey(key);
            String ttl = (title == null || title.isEmpty()) ? pageTitle : title;
            saveWatch(k, t, d, ttl, null, kind == null ? "" : kind);
            if (poster != null && poster.startsWith("http")) saveWatchImg(k, poster);
            else if (isYt(Uri.parse(k).getHost())) saveWatchImg(k, "https://i.ytimg.com/vi/" + k.substring(k.length() - 11) + "/hqdefault.jpg");
        }
        /** sajo-full: a video started playing on a site page: it goes full screen by itself, once per page */
        @JavascriptInterface
        public void videoStarted() { runOnUiThread(MainActivity.this::autoFsOnPlay); }
        /** for the launcher: every page's progress */
        @JavascriptInterface
        public String watchList() { return watchAll().toString(); }
        /** sajo-maint: a page says it is under maintenance: its site goes in the log (only that line, pages write nothing else) */
        @JavascriptInterface
        public void note(String l) { if (l != null && l.startsWith("MAINT ")) MainActivity.this.diag(l.length() > 120 ? l.substring(0, 120) : l); }
        /** sajo-cwdel: take these videos off continue watching (every record that is the same video) */
        @JavascriptInterface
        public int forgetWatch(String keysJson) {
            int n = 0;
            try {
                org.json.JSONArray ka = new org.json.JSONArray(keysJson);
                java.util.HashSet<String> want = new java.util.HashSet<>();
                java.util.ArrayList<String> titles = new java.util.ArrayList<>();
                for (int i = 0; i < ka.length(); i++) {
                    String raw = ka.optString(i);
                    if (raw.startsWith("title:")) { titles.add(raw); continue; }
                    want.add(raw);
                    String k = normKey(raw); if (k != null) want.add(k);
                }
                synchronized (MainActivity.this) {
                    org.json.JSONObject all = watchAll(), gone = watchGone();
                    java.util.ArrayList<String> drop = new java.util.ArrayList<>();
                    java.util.Iterator<String> it = all.keys();
                    while (it.hasNext()) { String k = it.next(); if (want.contains(k) || want.contains(normKey(k))) drop.add(k); }
                    double tmax = 0;
                    for (String k : drop) {
                        org.json.JSONObject o = all.optJSONObject(k);
                        double t = o == null ? 0 : o.optDouble("t", 0);
                        tmax = Math.max(tmax, t);
                        goneAdd(gone, k, t); goneAdd(gone, normKey(k), t);
                        all.remove(k);
                    }
                    for (String w : want) goneAdd(gone, w, tmax);
                    for (String tk : titles) goneAdd(gone, tk, tmax);
                    n = drop.size();
                    // commit, not apply: the list is drawn again right after, from what is written now
                    getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", all.toString()).commit();
                    putGone(gone);
                }
                MainActivity.this.diag("CW forget " + n + " of " + ka.length());
            } catch (Exception e) { MainActivity.this.diag("CW forget ERR " + e.getClass().getSimpleName()); }
            return n;
        }
        /** sajo-cwall: «امسح الكل» — every card off continue watching */
        @JavascriptInterface
        public int forgetAll() {
            int n = 0;
            try {
                synchronized (MainActivity.this) {
                    org.json.JSONObject all = watchAll(), gone = watchGone();
                    java.util.Iterator<String> it = all.keys();
                    while (it.hasNext()) {
                        String k = it.next(); org.json.JSONObject o = all.optJSONObject(k);
                        double t = o == null ? 0 : o.optDouble("t", 0);
                        goneAdd(gone, k, t); goneAdd(gone, normKey(k), t);
                        n++;
                    }
                    getSharedPreferences("adblock", MODE_PRIVATE).edit().putString("watch", "{}").commit();
                    putGone(gone);
                }
                MainActivity.this.diag("CW forget all " + n);
            } catch (Exception e) { MainActivity.this.diag("CW forget all ERR " + e.getClass().getSimpleName()); }
            return n;
        }
        @JavascriptInterface
        public String watchGoneList() { return watchGone().toString(); }
        /** sajo-qesen: the page that opens this continue card properly: where it was opened from, else the site that
            was seen opening that player's host (old cards: qesen.net is Qirmizi's player) */
        @JavascriptInterface
        public String fromFor(String u) {
            try {
                org.json.JSONObject o = watchAll().optJSONObject(normKey(u));
                if (o != null && o.optString("from", "").startsWith("http")) return o.optString("from");
                String host = Uri.parse(u).getHost();
                if (host == null) return "";
                host = host.toLowerCase().replaceFirst("^www\\.", "");
                String via = getSharedPreferences("adblock", MODE_PRIVATE).getString("via:" + host, "");
                if (via.startsWith("http")) return via;
                if (host.equals("qesen.net") || host.endsWith(".qesen.net")) return "https://krmzi.org/";
            } catch (Exception ignored) { }
            return "";
        }
        /** sajo-seektime: the player that moved tells where it is now, shown with the seek line */
        @JavascriptInterface
        public void seekPos(double t, double d) { runOnUiThread(() -> showSeekTime(t, d)); }
        /* sajo-yt1366: جلب صفحة من ناحية التطبيق (مفيش CORS) وردها للصفحة عبر window.__sajoFetch */
        @JavascriptInterface
        public void httpGet(final String id, final String url) {
            final String ua = (baseUA != null && !baseUA.isEmpty()) ? baseUA : "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36";
            new Thread(new Runnable() { public void run() {
                String body = ""; int code = 0;
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(12000);
                    c.setRequestProperty("User-Agent", ua);
                    c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
                    code = c.getResponseCode();
                    java.io.InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while (is != null && (n = is.read(buf)) > 0 && bo.size() < 400000) bo.write(buf, 0, n);
                    body = new String(bo.toByteArray(), "UTF-8");
                } catch (Exception e) { body = ""; }
                final String b2 = body; final int c2 = code;
                runOnUiThread(new Runnable() { public void run() {
                    try {
                        web.evaluateJavascript("window.__sajoFetch&&window.__sajoFetch(" + org.json.JSONObject.quote(id) + "," + c2 + "," + org.json.JSONObject.quote(b2) + ")", null);
                    } catch (Exception ignored) { }
                } });
            } }).start();
        }
        @JavascriptInterface
        public void fsPressed() { fsPressed = true; }
        @JavascriptInterface
        public void boxes(String json) {
            try {
                org.json.JSONArray a = new org.json.JSONArray(json);
                float now = (float) (SystemClock.uptimeMillis() % 100000000L);
                synchronized (fsBoxes) {
                    // keep the latest report of every frame: drop boxes older than ~3 s (the frames re-report every 1.5 s)
                    java.util.Iterator<float[]> it = fsBoxes.iterator();
                    while (it.hasNext()) { float[] b = it.next(); if (now - b[4] > 3200 || now < b[4]) it.remove(); }
                    for (int i = 0; i < a.length() && fsBoxes.size() < 300; i++) {
                        org.json.JSONArray q = a.getJSONArray(i);
                        float x = (float) q.getDouble(0), y = (float) q.getDouble(1);
                        java.util.Iterator<float[]> it2 = fsBoxes.iterator();
                        while (it2.hasNext()) { float[] b = it2.next(); if (Math.abs(b[0] - x) < 3 && Math.abs(b[1] - y) < 3) it2.remove(); }
                        fsBoxes.add(new float[]{x, y, (float) q.getDouble(2), (float) q.getDouble(3), now});
                    }
                }
            } catch (Exception ignored) { }
        }
        @JavascriptInterface
        public void probe(String line) { synchronized (probeLines) { if (probeLines.size() < 12) probeLines.add(line); } }
        @JavascriptInterface
        public void fsOn() { runOnUiThread(() -> { setStretched(true); autoCloseAds(); showMediaBar("⛶ ملء الشاشة"); }); }
        @JavascriptInterface
        public void fsOff() { runOnUiThread(() -> setStretched(false)); }
        @JavascriptInterface
        public void mediaInfo(String cmd, double cur, double dur, boolean paused) {
            runOnUiThread(() -> {
                String t = (paused ? "⏸" : "▶") + "   " + hms(cur) + (dur > 0 ? " / " + hms(dur) : "");   // the remote-key explanation line was removed at his request
                if (customView != null && mediaToast == null) { /* the full-screen view covers our views: use a toast there */ }
                if (customView != null) {
                    if (mediaToast != null) mediaToast.cancel();
                    mediaToast = Toast.makeText(MainActivity.this, t, Toast.LENGTH_SHORT);
                    mediaToast.show();
                } else showMediaBar(t);
            });
        }
        @JavascriptInterface
        public void zapped(String r) {
            if (r != null && (r.contains("ok") || r.contains("video"))) { zapReplied = true; zapResult(r); }
        }
        @JavascriptInterface
        public String sl(String host) {
            // the page's frame can ask before the app has noted the new page (opening a site from the home screen):
            // then the asking page itself is the page
            String ph = pageHost;
            if (ph == null && host != null && !host.equals("appassets.androidplatform.net")) ph = host;
            return adblock.stealthConfig(ph, host);
        }
        @JavascriptInterface
        public String css(String host) { return (pageHost == null ? "" : adblock.css(host, pageHost)) + fixCss(host); }

        @JavascriptInterface
        public void saveBackup(String json) {
            runOnUiThread(() -> {
                try {
                    String name = "shashti-backup.json";
                    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                        cv.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        try (OutputStream os = getContentResolver().openOutputStream(uri)) { os.write(bytes); }
                    } else {
                        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
                            Toast.makeText(MainActivity.this, "اسمح بالتخزين ودوس نسخة احتياطية تاني", Toast.LENGTH_LONG).show();
                            return;
                        }
                        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                        dir.mkdirs();
                        try (FileOutputStream os = new FileOutputStream(new File(dir, name))) { os.write(bytes); }
                    }
                    Toast.makeText(MainActivity.this, "اتحفظت في Download/" + name, Toast.LENGTH_LONG).show();
                } catch (Exception ex) {
                    Toast.makeText(MainActivity.this, "تعذّر الحفظ: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public int ytMode() { return MainActivity.this.ytMode(); }

        @JavascriptInterface
        public void setYtMode(int m) { getSharedPreferences("adblock", MODE_PRIVATE).edit().putInt("ytmode", m).apply(); }
        /** sajo-ytchoice: is SmartTube (YouTube without the ads) on the box */
        @JavascriptInterface
        public boolean smartTubeInstalled() {
            for (String p : new String[]{"org.smarttube.stable", "org.smarttube.beta", "com.liskovsoft.smarttubetv.beta", "com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv"}) {
                try { getPackageManager().getPackageInfo(p, 0); return true; } catch (Exception ignored) { }
            }
            return false;
        }

        @JavascriptInterface
        public boolean ytApp() { return getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("ytapp", true); }

        @JavascriptInterface
        public void setYtApp(boolean on) { getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("ytapp", on).apply(); }

        /** Bounded catalogue diagnostics, also visible in Android logs. */
        @JavascriptInterface
        public void catalogDiag(String line) {
            if (line == null || !(line.startsWith("GRID poster=") || line.startsWith("RND "))) return;
            final String safe = line.replace('\n', ' ').replace('\r', ' ');
            runOnUiThread(() -> { android.util.Log.i("SajoCatalog", safe); MainActivity.this.diag(safe); });
        }

        /** sajo-selftest: 1 only when the emulator gate asked for the local test catalogue. */
        @JavascriptInterface
        public int selftest() { return isSelftest() ? 1 : 0; }

        /** sajo-media: the page says a player is on screen, so the remote keys drive the video. */
        @JavascriptInterface
        public void playerState(int on) { pagePlayer = (on == 1); if (on != 1) { pmenuOpen = false; osdChipFocus = -1; runOnUiThread(() -> { osdSet(null, 0, 0, 0, false, null, 0); if (atHome()) cursor.setVisibility(View.GONE); }); } }

        /** sajo-pmenu: while the panel is open the remote drives it, not the video */
        @JavascriptInterface
        public void pmenuState(int on) { pmenuOpen = (on == 1); }

        /** sajo-osd: the page tells the app what our player's control bar shows (see osdSet). */
        @JavascriptInterface
        public void osd(String title, double t, double d, double buf, boolean paused, String msg, int mode) {
            runOnUiThread(() -> osdSet(title, t, d, buf, paused, msg, mode));
        }

        /** sajo-bar: the bar's quality / subtitles / speed chips and which one has the remote (-1 = none). */
        @JavascriptInterface
        public void osdChips(String q, String sub, String spd, int focus) { osdChips4(q, sub, spd, null, focus); }

        /** sajo-fit: the same with the fourth chip (how the picture fills the screen). */
        @JavascriptInterface
        public void osdChips4(String q, String sub, String spd, String fit, int focus) {
            runOnUiThread(() -> {
                osdBuild();
                osdChipFocus = focus;
                String[] lb = {q, sub, spd, fit};
                float dd = getResources().getDisplayMetrics().density;
                for (int i = 0; i < 4; i++) {
                    if (osdChips[i] == null) continue;
                    osdChips[i].setText(lb[i] == null ? "" : lb[i]);
                    osdChips[i].setVisibility(lb[i] == null || lb[i].isEmpty() ? View.GONE : View.VISIBLE);
                    android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                    bg.setCornerRadius(999 * dd);
                    if (i == focus) { bg.setColor(0x59E00613); bg.setStroke((int) (2 * dd), 0xFFE00613); }
                    else { bg.setColor(0x8C000000); bg.setStroke((int) (2 * dd), 0x59FFFFFF); }
                    osdChips[i].setBackground(bg);
                }
                if (focus >= 0) root.removeCallbacks(osdHide);
            });
        }

        /** sajo-ownplayer: مفتاح المشغل الخاص. مقفول = الصفحة تشتغل بمشغل الموقع زي ما هي، والكود كله فاضل مكانه. */
        @JavascriptInterface public boolean ownPlayer() { return getSharedPreferences("adblock", MODE_PRIVATE).getBoolean("ownplayer", true); }
        @JavascriptInterface public void setOwnPlayer(boolean on) {
            getSharedPreferences("adblock", MODE_PRIVATE).edit().putBoolean("ownplayer", on).apply();
            MainActivity.this.diag("ownplayer " + on);
        }

        /** sajo-play2: the in-app player. The page asks for a local url (proxy adds Referer, passes Range). */
        @JavascriptInterface
        public String playUrl(String watchUrl) {
            if (!ownPlayer()) return "";
            try { return SajoPlay.playUrl(watchUrl); }
            catch (Throwable t) { MainActivity.this.diag("playUrl ERR " + t); return ""; }
        }

        /** sajo-sniff: the file is looked for two ways at once — reading the page, and catching the stream that the
            site's own player asks for in a hidden page. The first that answers wins; the page gets __sajoPlayGot(id,url,why). */
        @JavascriptInterface
        public void playUrlAsync(final String watchUrl, final int id) {
            if (!ownPlayer()) {   /* المشغل الخاص مقفول: الصفحة تفتح بمشغل الموقع */
                final int fid = id;
                runOnUiThread(() -> web.evaluateJavascript("window.__sajoPlayGot&&__sajoPlayGot(" + fid + ",\"\",\"ownplayer-off\")", null));
                return;
            }
            playReq = id;
            final boolean[] answered = {false};
            final java.util.concurrent.atomic.AtomicInteger left = new java.util.concurrent.atomic.AtomicInteger(2);
            final String[] whyNot = {""};
            final PlayAns answer = (u, why) -> runOnUiThread(() -> {
                if (playReq != id || answered[0]) return;
                if ((u == null || u.isEmpty()) && left.decrementAndGet() > 0) { if (why != null && !why.isEmpty()) whyNot[0] = why; return; }
                answered[0] = true;
                SajoSniff.stop();
                String w = (u == null || u.isEmpty()) ? (why != null && !why.isEmpty() ? why : whyNot[0]) : why;
                MainActivity.this.diag("PLAY " + id + " " + (u == null || u.isEmpty() ? "none " : "ok ") + w + " " + watchUrl);
                web.evaluateJavascript("window.__sajoPlayGot&&__sajoPlayGot(" + id + "," + org.json.JSONObject.quote(u == null ? "" : u)
                        + "," + org.json.JSONObject.quote(w == null ? "" : w) + ")", null);
            });
            new Thread(() -> {
                String u = "";
                try { u = SajoPlay.playUrl(watchUrl); } catch (Throwable t) { MainActivity.this.diag("playUrl ERR " + t); }
                answer.a(u, u.isEmpty() ? SajoPlay.lastErr : "page");
            }).start();
            if (watchUrl == null || !watchUrl.startsWith("http") || watchUrl.toLowerCase().endsWith(".mp4")) { answer.a("", "مفيش صفحة"); return; }
            runOnUiThread(() -> {
                if (playReq != id) return;
                SajoSniff.start(MainActivity.this, root, adblock, watchUrl, web.getSettings().getUserAgentString(), 13000, (media, hd, why, subs) -> {
                    if (media == null) { answer.a("", why); return; }
                    if ("mpd".equals(why)) { answer.a("", "صيغة الفيديو مش مدعومة"); return; }
                    new Thread(() -> {
                        java.util.Map<String, String> sess = hd == null ? new java.util.HashMap<>() : hd;
                        String bad = SajoPlay.check(media, sess);
                        if (!bad.isEmpty()) { answer.a("", bad); return; }
                        answer.a(SajoPlay.playCaptured(media, sess, subs), "sniff-" + why);
                    }).start();
                });
            });
        }

        /** the self-test only: a watch page the walk asks the player to open (adb ... -e selftest 1 -e playtest URL) */
        @JavascriptInterface
        public String playTest() {
            if (!isSelftest()) return "";
            Intent in = getIntent();
            String u = in == null ? null : in.getStringExtra("playtest");
            return u == null ? "" : u;
        }

        @JavascriptInterface
        public void playCancel() {
            playReq = -1;
            runOnUiThread(SajoSniff::stop);
        }

        /** sajo-play3: why the last play attempt failed, for the message on screen. */
        @JavascriptInterface
        public String playError() { return SajoPlay.lastErr == null ? "" : SajoPlay.lastErr; }

        /** sajo-pmenu: subtitle files and quality files for the film that is playing (JSON) */
        @JavascriptInterface
        public String playSubs() { try { return SajoPlay.playSubsJson(); } catch (Throwable t) { return "[]"; } }

        @JavascriptInterface
        public String playQualities() { try { return SajoPlay.playQualsJson(); } catch (Throwable t) { return "[]"; } }

        /** sajo-dl: download what our player plays (or what the sniff found for a watch page) into the app */
        @JavascriptInterface
        public String downloadStream(final String stream, final String page, final String title) {
            if (stream == null || stream.isEmpty()) return "none";
            boolean ok = SajoPlay.downloadStream(MainActivity.this, stream, page, title, (id, st, info) -> runOnUiThread(() -> {
                android.util.Log.i("sajo-dl", id + " " + st + " " + info);
                if ("done".equals(st)) android.widget.Toast.makeText(MainActivity.this, "⬇ اتحمّل: " + info + " — تلاقيه في «تحميلاتي»", android.widget.Toast.LENGTH_LONG).show();
                else if ("fail".equals(st)) android.widget.Toast.makeText(MainActivity.this, "التحميل ما كملش: " + info, android.widget.Toast.LENGTH_LONG).show();
                else if ("stopped".equals(st)) android.widget.Toast.makeText(MainActivity.this, "⏹ وقفت التحميل واتمسح الجزء اللي اتحمّل", android.widget.Toast.LENGTH_LONG).show();
                try { web.evaluateJavascript("window.__sajoDl&&__sajoDl(" + org.json.JSONObject.quote(id) + "," + org.json.JSONObject.quote(st) + "," + org.json.JSONObject.quote(info == null ? "" : info) + ")", null); } catch (Throwable ignored) { }
            }));
            return ok ? "ok" : "busy";
        }
        @JavascriptInterface
        public String dlList() { return SajoPlay.dlList(MainActivity.this); }
        @JavascriptInterface
        public String dlNow() { return SajoPlay.dlNow(); }
        @JavascriptInterface
        public String probeStream(String u) { return isSelftest() ? SajoPlay.probeStream(u) : ""; }   /* the walk only */
        @JavascriptInterface
        public boolean dlStop() { return SajoPlay.dlStop(); }
        @JavascriptInterface
        public boolean dlDelete(String id) { return SajoPlay.dlDelete(MainActivity.this, id); }

        /** sajo-play2: download the episode through the same chain. */
        @JavascriptInterface
        public void downloadVideo(final String url, final String name) {
            try { SajoPlay.download(MainActivity.this, url, name); }
            catch (Throwable t) { MainActivity.this.diag("downloadVideo ERR " + t); }
        }

        /** sajo-gate4: سجل الفوكس من الصفحة يوصل logcat عشان فحص المحاكي يقدر يقراه. */
        @JavascriptInterface
        public void v2log(final String line) {
            if (line == null) return;
            final String safe = line.replace('\n', ' ').replace('\r', ' ');
            android.util.Log.i("SajoV2", safe.length() > 180 ? safe.substring(0, 180) : safe);
        }

        @JavascriptInterface
        public String diag() { android.content.SharedPreferences sp = getSharedPreferences("diag", MODE_PRIVATE); String k = sp.getString("k", ""); return sp.getString("d", "") + (k.isEmpty() ? "" : "\n" + k); }   /* sajo-yt1356 */

        @JavascriptInterface
        public void openExternal(String url) { runOnUiThread(() -> MainActivity.this.openExternal(url)); }

        @JavascriptInterface
        public void checkUpdate() { runOnUiThread(() -> Updater.check(MainActivity.this, true)); }

        @JavascriptInterface
        public boolean isPhone() { return !isTv; }
        @JavascriptInterface
        public String appVersion() { return String.valueOf(Updater.myCode(MainActivity.this)); }

        @JavascriptInterface
        public boolean adblockOn() { return adblock.enabled(); }

        @JavascriptInterface
        public void setAdblock(boolean on) { adblock.setEnabled(on); }

        @JavascriptInterface
        public void goHome() { runOnUiThread(() -> web.loadUrl(HOME)); }
    }
            }
