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
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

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
    private static final int GOLD = Color.parseColor("#E6B84A");
    private FrameLayout root;
    private View topBar, bottomBar, osdBox;
    private TextView titleTv, timeTv, osdTv;
    private ProgressBar spinner;
    private Seek seek;
    private TextView[] btns;
    private final float[] speeds = {1f, 1.25f, 1.5f, 2f, 0.75f};
    private int speedIx = 0;
    private boolean zoom = false;
    private boolean ctrlVisible = false;
    private int focusRow = 0, btnIx = 0;
    private boolean scrubbing = false;
    private long scrubTarget = 0;
    private final Runnable hideCtl = new Runnable() { @Override public void run() { if (player != null && player.getPlayWhenReady() && !scrubbing) setControls(false); } };
    private final Runnable hideOsd = new Runnable() { @Override public void run() { osdBox.animate().alpha(0f).setDuration(200).start(); } };
    private final Runnable applySeek = new Runnable() { @Override public void run() { if (player != null) player.seekTo(scrubTarget); scrubbing = false; showControls(); } };
    private final Runnable ticker = new Runnable() { @Override public void run() { tick(); h.postDelayed(this, 400); } };

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    /** Seek bar: track, buffered part, played part and a thumb that grows when focused. */
    private static class Seek extends View {
        long dur = 0, pos = 0, buf = 0; boolean focus = false;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Seek(Context c) { super(c); }
        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), hh = getHeight(), cy = hh / 2;
            float d = getResources().getDisplayMetrics().density;
            float th = (focus ? 6 : 4) * d, r = th / 2;
            p.setColor(Color.argb(70, 255, 255, 255));
            cv.drawRoundRect(new RectF(0, cy - r, w, cy + r), r, r, p);
            if (dur > 0) {
                float bx = w * Math.min(1f, (float) buf / dur), px = w * Math.min(1f, (float) pos / dur);
                p.setColor(Color.argb(120, 255, 255, 255));
                cv.drawRoundRect(new RectF(0, cy - r, bx, cy + r), r, r, p);
                p.setColor(GOLD);
                cv.drawRoundRect(new RectF(0, cy - r, px, cy + r), r, r, p);
                float tr = (focus ? 9 : 6) * d;
                cv.drawCircle(Math.max(tr, Math.min(w - tr, px)), cy, tr, p);
            }
        }
    }

    private static String fmt(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000, hh = s / 3600, m = (s % 3600) / 60, ss = s % 60;
        return hh > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", hh, m, ss) : String.format(java.util.Locale.US, "%02d:%02d", m, ss);
    }

    private TextView mkBtn(String t) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextColor(Color.WHITE); v.setTextSize(16); v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER); v.setPadding(dp(18), dp(8), dp(18), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(6), 0, dp(6), 0); v.setLayoutParams(lp);
        return v;
    }

    private void buildUi(String title) {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(pv, new FrameLayout.LayoutParams(-1, -1));
        // top gradient + title
        topBar = new FrameLayout(this);
        GradientDrawable tg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.argb(200, 0, 0, 0), Color.TRANSPARENT});
        topBar.setBackground(tg);
        titleTv = new TextView(this);
        titleTv.setText(title); titleTv.setTextColor(Color.WHITE); titleTv.setTextSize(20); titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setSingleLine(true); titleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleTv.setPadding(dp(32), dp(22), dp(32), dp(40));
        ((FrameLayout) topBar).addView(titleTv, new FrameLayout.LayoutParams(-1, -2));
        root.addView(topBar, new FrameLayout.LayoutParams(-1, dp(110), Gravity.TOP));
        // bottom gradient + seek + buttons
        LinearLayout bb = new LinearLayout(this);
        bb.setOrientation(LinearLayout.VERTICAL);
        bb.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bb.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{Color.argb(230, 0, 0, 0), Color.TRANSPARENT}));
        bb.setPadding(dp(32), dp(48), dp(32), dp(18));
        seek = new Seek(this);
        bb.addView(seek, new LinearLayout.LayoutParams(-1, dp(24)));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        timeTv = new TextView(this);
        timeTv.setTextColor(Color.WHITE); timeTv.setTextSize(15); timeTv.setText("00:00 / 00:00");
        row.addView(timeTv, new LinearLayout.LayoutParams(dp(150), -2));
        LinearLayout mid = new LinearLayout(this);
        mid.setGravity(Gravity.CENTER); mid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        btns = new TextView[]{ mkBtn("⏪ ١٠"), mkBtn("⏸"), mkBtn("١٠ ⏩"), mkBtn("1x"), mkBtn("⛶") };
        for (TextView b : btns) mid.addView(b);
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
        View sp2 = new View(this);
        row.addView(sp2, new LinearLayout.LayoutParams(dp(150), 1));
        bb.addView(row, new LinearLayout.LayoutParams(-1, -2));
        bottomBar = bb;
        root.addView(bb, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        // center OSD (seek amount / speed / mode)
        LinearLayout ob = new LinearLayout(this);
        ob.setGravity(Gravity.CENTER);
        GradientDrawable og = new GradientDrawable(); og.setColor(Color.argb(170, 0, 0, 0)); og.setCornerRadius(dp(14));
        ob.setBackground(og); ob.setPadding(dp(28), dp(14), dp(28), dp(14));
        osdTv = new TextView(this); osdTv.setTextColor(Color.WHITE); osdTv.setTextSize(24); osdTv.setTypeface(Typeface.DEFAULT_BOLD);
        ob.addView(osdTv);
        osdBox = ob; ob.setAlpha(0f);
        root.addView(ob, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        // buffering spinner
        spinner = new ProgressBar(this);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(GOLD));
        root.addView(spinner, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
        setContentView(root);
        bottomBar.setAlpha(0f); topBar.setAlpha(0f);
        bottomBar.setVisibility(View.INVISIBLE); topBar.setVisibility(View.INVISIBLE);
    }

    private void paintFocus() {
        seek.focus = ctrlVisible && focusRow == 0; seek.invalidate();
        for (int i = 0; i < btns.length; i++) {
            boolean on = focusRow == 1 && i == btnIx;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(22));
            g.setColor(on ? GOLD : Color.argb(60, 255, 255, 255));
            btns[i].setBackground(g);
            btns[i].setTextColor(on ? Color.BLACK : Color.WHITE);
        }
    }

    private void setControls(boolean on) {
        if (on == ctrlVisible && (on || bottomBar.getAlpha() == 0f)) return;
        ctrlVisible = on;
        h.removeCallbacks(hideCtl);
        final View[] vs = {topBar, bottomBar};
        for (final View v : vs) {
            if (on) { v.setVisibility(View.VISIBLE); v.animate().alpha(1f).setDuration(180).start(); }
            else { v.animate().alpha(0f).setDuration(260).withEndAction(new Runnable() { @Override public void run() { if (!ctrlVisible) v.setVisibility(View.INVISIBLE); } }).start(); }
        }
        if (on) { paintFocus(); h.postDelayed(hideCtl, 4500); } else { focusRow = 0; paintFocus(); }
    }

    private void showControls() { setControls(true); h.removeCallbacks(hideCtl); h.postDelayed(hideCtl, 4500); }

    private void osd(String t) {
        osdTv.setText(t); osdBox.animate().cancel(); osdBox.setAlpha(1f);
        h.removeCallbacks(hideOsd); h.postDelayed(hideOsd, 900);
    }

    private void tick() {
        if (player == null) return;
        long d = player.getDuration(); if (d < 0) d = 0;
        long p = scrubbing ? scrubTarget : player.getCurrentPosition();
        seek.dur = d; seek.pos = p; seek.buf = player.getBufferedPosition(); seek.invalidate();
        timeTv.setText(fmt(p) + " / " + fmt(d));
        btns[1].setText(player.getPlayWhenReady() ? "⏸" : "▶");
        int st = player.getPlaybackState();
        spinner.setVisibility(st == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
        if (!player.getPlayWhenReady() && !ctrlVisible) showControls();
    }

    private void scrub(int dir, int repeat) {
        long d = player.getDuration();
        long step = repeat < 4 ? 10000 : repeat < 14 ? 30000 : 60000;
        if (!scrubbing) { scrubbing = true; scrubTarget = player.getCurrentPosition(); }
        scrubTarget += dir * step;
        if (scrubTarget < 0) scrubTarget = 0;
        if (d > 0 && scrubTarget > d - 1000) scrubTarget = Math.max(0, d - 1000);
        osd((dir > 0 ? "+" : "-") + (step / 1000) + " ث   " + fmt(scrubTarget));
        showControls(); tick();
        h.removeCallbacks(applySeek); h.postDelayed(applySeek, 450);
    }

    private void activate(int i) {
        switch (i) {
            case 0: scrub(-1, 0); break;
            case 1: player.setPlayWhenReady(!player.getPlayWhenReady()); osd(player.getPlayWhenReady() ? "▶" : "⏸"); break;
            case 2: scrub(1, 0); break;
            case 3:
                speedIx = (speedIx + 1) % speeds.length;
                player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speeds[speedIx]));
                String s = (speeds[speedIx] == (int) speeds[speedIx]) ? String.valueOf((int) speeds[speedIx]) : String.valueOf(speeds[speedIx]);
                btns[3].setText(s + "x"); osd("السرعة " + s + "x"); break;
            case 4:
                zoom = !zoom;
                pv.setResizeMode(zoom ? androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM : androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
                osd(zoom ? "ملء الشاشة" : "حجم أصلي"); break;
        }
        showControls();
    }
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
        pv.setUseController(false);
        pv.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER);
        String tt = getIntent().getStringExtra("title");
        if (tt == null || tt.isEmpty()) { try { tt = android.net.Uri.parse(pageUrl != null ? pageUrl : url).getHost(); } catch (Throwable ignored) { } }
        buildUi(tt == null ? "" : tt);
        paintFocus();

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
        h.post(ticker);
        showControls();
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
        int rep = e.getRepeatCount();
        switch (c) {
            case KeyEvent.KEYCODE_BACK:
                if (!down) finish();
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (down) scrub(-1, rep);
                return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (down) scrub(1, rep);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: {
                if (!down) return true;
                int dir = c == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (ctrlVisible && focusRow == 1) {
                    btnIx = Math.max(0, Math.min(btns.length - 1, btnIx + dir)); paintFocus(); showControls();
                } else scrub(dir, rep);
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (down && rep == 0) {
                    if (ctrlVisible && focusRow == 1) activate(btnIx);
                    else { player.setPlayWhenReady(!player.getPlayWhenReady()); osd(player.getPlayWhenReady() ? "▶" : "⏸"); showControls(); }
                }
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_SPACE:
                if (down && rep == 0) { player.setPlayWhenReady(!player.getPlayWhenReady()); osd(player.getPlayWhenReady() ? "▶" : "⏸"); showControls(); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                if (down) { player.setPlayWhenReady(true); showControls(); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (down) { player.setPlayWhenReady(false); showControls(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) { if (!ctrlVisible) showControls(); else { focusRow = 1; paintFocus(); showControls(); } }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) { if (!ctrlVisible) showControls(); else if (focusRow == 1) { focusRow = 0; paintFocus(); showControls(); } else setControls(false); }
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
