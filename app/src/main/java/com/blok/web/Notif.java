package com.blok.web;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

public class Notif {
    static final String FG = "blokweb_fg2";
    static final String ALERT = "blokweb_alert";

    static void kanal(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(
                new NotificationChannel(FG, "BlokWeb berjalan", NotificationManager.IMPORTANCE_MIN));
            nm.createNotificationChannel(
                new NotificationChannel(ALERT, "BlokWeb peringatan", NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

    static Notification buat(Context c, String teks, boolean buka, String kanal) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(c, kanal)
            : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_lock)
         .setContentTitle("BlokWeb")
         .setContentText(teks);
        if (buka) {
            Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            b.setContentIntent(PendingIntent.getActivity(c, 0, i, fl)).setAutoCancel(true);
        }
        return b.build();
    }
}
