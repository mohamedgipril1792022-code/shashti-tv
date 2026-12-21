package com.shashti.tv;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * sajo-fetch2: load the page in a real WebView first, so the request looks like a browser
 * request and the site's bot protection does not answer 403. The WebView is attached to the
 * activity's content root at 1x1 and invisible, because a detached WebView returns an empty
 * page immediately. Plain HTTP stays as the fallback for when the WebView is slow (10s) or fails.
 */
public final class SajoFetcher {

    private SajoFetcher() { }

    public static String get(Activity act, String url) {
        /* http first: it is fast and usually 200. Only when it comes back empty (403, timeout,
           a block page) do we pay for a real WebView request. */
        String http = SajoNet.fetch(url);
        if (http != null && http.length() > 500) return http;
        Log.i("sajo-fetch", "http empty, trying the hidden WebView " + url);
        String web = viaWebView(act, url);
        if (web != null && web.length() > 500) return web;
        return http == null ? "" : http;
    }

    private static String viaWebView(Activity act, final String url) {
        if (act == null || url == null || url.isEmpty()) return null;
        final AtomicReference<String> out = new AtomicReference<String>(null);
        final CountDownLatch done = new CountDownLatch(1);
        act.runOnUiThread(new Runnable() {
            @Override public void run() {
                final WebView w;
                final ViewGroup host;
                try {
                    host = (ViewGroup) act.findViewById(android.R.id.content);
                    w = new WebView(act);
                    ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(1, 1);
                    w.setLayoutParams(lp);
                    w.setAlpha(0f);
                    w.setVisibility(View.INVISIBLE);
                    if (host != null) host.addView(w);
                } catch (Throwable t) {
                    Log.i("sajo-fetch", "web ERR new " + t);
                    done.countDown();
                    return;
                }
                try {
                    WebSettings s = w.getSettings();
                    s.setJavaScriptEnabled(true);
                    s.setDomStorageEnabled(true);
                    s.setUserAgentString(s.getUserAgentString().replace("; wv", ""));
                } catch (Throwable ignored) { }
                w.setWebViewClient(new WebViewClient() {
                    @Override public boolean onRenderProcessGone(WebView gv, android.webkit.RenderProcessGoneDetail gd) { try { android.util.Log.i("sajo-play", "hidden page renderer gone"); } catch (Throwable ignored) { } return true; }   /* sajo-gone: a page that falls over must not close Sajo */
                    @Override public void onPageFinished(WebView v, String u) {
                        try {
                            v.evaluateJavascript(
                                "(function(){try{return document.documentElement.outerHTML}catch(e){return ''}})()",
                                new ValueCallback<String>() {
                                    @Override public void onReceiveValue(String val) {
                                        String html = "";
                                        try {
                                            Object o = new org.json.JSONTokener(val == null ? "\"\"" : val).nextValue();
                                            if (o instanceof String) html = (String) o;
                                        } catch (Throwable ignored) { }
                                        out.set(html);
                                        done.countDown();
                                        cleanup(w, host);
                                    }
                                });
                        } catch (Throwable t) {
                            Log.i("sajo-fetch", "web ERR eval " + t);
                            done.countDown();
                            cleanup(w, host);
                        }
                    }
                });
                try {
                    w.loadUrl(url);
                } catch (Throwable t) {
                    Log.i("sajo-fetch", "web ERR load " + t);
                    done.countDown();
                    cleanup(w, host);
                }
            }
        });
        try { done.await(10, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        String html = out.get();
        if (html != null && html.length() > 500) Log.i("sajo-fetch", "web ok bytes=" + html.length() + " " + url);
        else Log.i("sajo-fetch", "web none " + url);
        return html;
    }

    private static void cleanup(final WebView w, final ViewGroup host) {
        try {
            if (host != null) host.removeView(w);
            w.destroy();
        } catch (Throwable ignored) { }
    }
}
