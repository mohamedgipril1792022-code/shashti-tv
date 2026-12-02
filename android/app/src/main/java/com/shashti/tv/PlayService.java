package com.shashti.tv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;

/** Keeps the app alive while a YouTube video plays with the phone locked: a media notification with play/pause and
    stop buttons plus a media session (lock screen, headset buttons), like music apps. */
public class PlayService extends Service {
    private static final String CH = "play";
    static final String ACT_TOGGLE = "com.shashti.tv.PLAY_TOGGLE", ACT_STOP = "com.shashti.tv.PLAY_STOP";

    /** what the notification buttons do: implemented by the activity (it owns the page) */
    interface Ctl { void toggle(); void stopAll(); }
    static volatile Ctl ctl;

    private android.os.PowerManager.WakeLock wake;
    private android.net.wifi.WifiManager.WifiLock wifi;
    private MediaSession session;

    static void start(Context c) { start(c, true, null); }

    static void start(Context c, boolean playing, String title) {
        try {
            Intent i = new Intent(c, PlayService.class);
            i.putExtra("playing", playing);
            if (title != null) i.putExtra("title", title);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        try { c.stopService(new Intent(c, PlayService.class)); } catch (Exception ignored) { }
    }

    private PendingIntent act(String a, int code) {
        Intent i = new Intent(this, PlayService.class).setAction(a);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getService(this, code, i, fl);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACT_STOP.equals(action)) {
            Ctl c = ctl;
            if (c != null) c.stopAll();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACT_TOGGLE.equals(action)) {
            Ctl c = ctl;
            if (c != null) c.toggle();   // the activity then calls start() again with the new state
            return START_NOT_STICKY;
        }
        boolean playing = intent == null || intent.getBooleanExtra("playing", true);
        String title = intent != null ? intent.getStringExtra("title") : null;
        if (title == null || title.trim().isEmpty()) title = "Sajo TV";

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(new NotificationChannel(CH, "التشغيل في الخلفية", NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));

        try {
            if (session == null) {
                session = new MediaSession(this, "sajo");
                session.setCallback(new MediaSession.Callback() {
                    @Override public void onPlay() { Ctl c = ctl; if (c != null) c.toggle(); }
                    @Override public void onPause() { Ctl c = ctl; if (c != null) c.toggle(); }
                    @Override public void onStop() { Ctl c = ctl; if (c != null) c.stopAll(); stopForeground(true); stopSelf(); }
                });
                session.setActive(true);
            }
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP)
                    .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, playing ? 1f : 0f)
                    .build());
        } catch (Exception ignored) { }

        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(R.mipmap.ic_launcher)
         .setContentTitle(title)
         .setContentText(playing ? "▶ شغال في الخلفية — دوس هنا عشان ترجع" : "⏸ واقف — دوس ▶ عشان يكمّل")
         .setContentIntent(pi)
         .setOngoing(playing)
         .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, playing ? "إيقاف مؤقت" : "تشغيل", act(ACT_TOGGLE, 1))
         .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إغلاق", act(ACT_STOP, 2));
        try {
            Notification.MediaStyle st = new Notification.MediaStyle().setShowActionsInCompactView(0, 1);
            if (session != null) st.setMediaSession(session.getSessionToken());
            b.setStyle(st);
        } catch (Exception ignored) { }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(7, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(7, b.build());
        } catch (Exception e) { stopSelf(); }
        // the screen is off: keep the processor and the Wi-Fi awake while the video plays
        try {
            if (wake == null) {
                wake = ((android.os.PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "sajo:play");
                wake.acquire(4 * 60 * 60 * 1000L);
            }
            if (wifi == null) {
                android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                if (wm != null) { wifi = wm.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "sajo:play"); wifi.acquire(); }
            }
        } catch (Exception ignored) { }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Exception ignored) { }
        try { if (wifi != null && wifi.isHeld()) wifi.release(); } catch (Exception ignored) { }
        try { if (session != null) { session.setActive(false); session.release(); session = null; } } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
