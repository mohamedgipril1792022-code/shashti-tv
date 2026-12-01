package com.shashti.tv;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.HashMap;
import java.util.Map;

/** Sajo's own player: plays the video address captured from the page. Any failure closes it and the site's player stays as it was. */
public class PlayerActivity extends Activity {
    static final int RESULT_FALLBACK = RESULT_FIRST_USER + 1;
    private ExoPlayer player;
    private PlayerView pv;
    private String key;
    private SharedPreferences sp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean failed = false;
    private final Runnable saver = new Runnable() {
        @Override public void run() { savePos(); h.postDelayed(this, 5000); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String url = getIntent().getStringExtra("url");
        if (url == null) { finish(); return; }
        String ref = getIntent().getStringExtra("referer");
        String origin = getIntent().getStringExtra("origin");
        String ua = getIntent().getStringExtra("ua");
        String cookie = getIntent().getStringExtra("cookie");
        String pageUrl = getIntent().getStringExtra("pageUrl");
        key = "p" + Integer.toHexString((pageUrl != null ? pageUrl : url).hashCode());
        sp = getSharedPreferences("ownplayer", MODE_PRIVATE);

        Map<String, String> hd = new HashMap<>();
        if (ref != null && !ref.isEmpty()) hd.put("Referer", ref);
        if (origin != null && !origin.isEmpty()) hd.put("Origin", origin);
        if (cookie != null && !cookie.isEmpty()) hd.put("Cookie", cookie);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(hd);
        if (ua != null && !ua.isEmpty()) http.setUserAgent(ua);

        pv = new PlayerView(this);
        pv.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        pv.setControllerShowTimeoutMs(4000);
        setContentView(pv);

        player = new ExoPlayer.Builder(this)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultDataSource.Factory(this, http)))
            .setSeekBackIncrementMs(10000)
            .setSeekForwardIncrementMs(10000)
            .build();
        pv.setPlayer(player);
        long start = sp.getLong(key, 0);
        player.setMediaItem(MediaItem.fromUri(url), start > 10000 ? start : 0);
        player.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException e) { String m = e.getErrorCodeName(); try { Throwable c = e.getCause(); if (c != null && c.getMessage() != null) m += " " + c.getMessage(); } catch (Throwable ignored) { } fallback(m.length() > 90 ? m.substring(0, 90) : m); }
            @Override public void onPlaybackStateChanged(int st) {
                if (st == Player.STATE_ENDED) { sp.edit().remove(key).apply(); }
            }
        });
        player.prepare();
        player.setPlayWhenReady(true);
        if (start > 10000) Toast.makeText(this, "كملنا من حيث وقفت", Toast.LENGTH_SHORT).show();
        h.postDelayed(saver, 5000);
    }

    private void fallback(String err) {
        if (failed) return;
        failed = true;
        setResult(RESULT_FALLBACK, new android.content.Intent().putExtra("err", err));
        finish();
    }

    private void savePos() {
        try {
            if (player == null || failed) return;
            long p = player.getCurrentPosition(), d = player.getDuration();
            if (d > 0 && p > d - 30000) sp.edit().remove(key).apply();
            else if (p > 10000) sp.edit().putLong(key, p).apply();
        } catch (Throwable ignored) { }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (player == null) return super.dispatchKeyEvent(e);
        int c = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (c) {
            case KeyEvent.KEYCODE_BACK:
                if (!down) finish();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (down) { player.seekBack(); pv.showController(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (down) { player.seekForward(); pv.showController(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_SPACE:
                if (down && e.getRepeatCount() == 0) { player.setPlayWhenReady(!player.getPlayWhenReady()); pv.showController(); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                if (down) player.setPlayWhenReady(true);
                return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (down) player.setPlayWhenReady(false);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) pv.showController();
                return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override protected void onPause() { super.onPause(); savePos(); if (player != null) player.setPlayWhenReady(false); }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        savePos();
        if (player != null) { try { player.release(); } catch (Throwable ignored) { } player = null; }
        super.onDestroy();
    }
}
