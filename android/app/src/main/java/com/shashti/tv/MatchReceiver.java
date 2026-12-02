package com.shashti.tv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** fires 5 minutes before a match that matters: a notification that opens the best working football site */
public class MatchReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent in) {
        try {
            String title = in.getStringExtra("t");
            if (title == null) title = "⚽ ماتش";
            String urls = c.getSharedPreferences("matchalerts", Context.MODE_PRIVATE).getString("urls", "[]");
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("match") == null)
                nm.createNotificationChannel(new NotificationChannel("match", "الماتشات", NotificationManager.IMPORTANCE_HIGH));
            Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("matchUrls", urls);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getActivity(c, in.getIntExtra("id", 0), open, fl);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "match") : new Notification.Builder(c);
            b.setSmallIcon(R.mipmap.ic_launcher).setContentTitle("⚽ الماتش بعد ٥ دقايق").setContentText(title + " — دوس يفتحلك أحسن قناة")
             .setContentIntent(pi).setAutoCancel(true);
            nm.notify(7000 + (in.getIntExtra("id", 0) & 0xfff), b.build());
        } catch (Exception ignored) { }
    }
}
