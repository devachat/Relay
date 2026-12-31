package com.relay.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.relay.ui.MainActivity;
import com.relay.utils.Constants;

/**
 * Manages notification channels, foreground service notifications, and incoming message alerts.
 */
public class NotificationHelper {

    private final Context context;
    private final NotificationManager notificationManager;

    public NotificationHelper(Context context) {
        this.context = context.getApplicationContext();
        this.notificationManager = (NotificationManager) this.context.getSystemService(Context.NOTIFICATION_SERVICE);
        createChannels();
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && notificationManager != null) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    Constants.NOTIFICATION_CHANNEL_SERVICE,
                    "Relay Mesh Service",
                    NotificationManager.IMPORTANCE_LOW
            );
            serviceChannel.setDescription("Keeps offline Bluetooth and Wi-Fi Direct mesh active");
            notificationManager.createNotificationChannel(serviceChannel);

            NotificationChannel msgChannel = new NotificationChannel(
                    Constants.NOTIFICATION_CHANNEL_MESSAGES,
                    "Relay Messages",
                    NotificationManager.IMPORTANCE_HIGH
            );
            msgChannel.setDescription("Notifications for incoming encrypted messages");
            notificationManager.createNotificationChannel(msgChannel);
        }
    }

    public Notification buildServiceNotification(int connectedPeersCount) {
        Intent openApp = new Intent(context, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                openApp,
                PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(context, Constants.NOTIFICATION_CHANNEL_SERVICE)
                .setContentTitle("Relay Mesh Active")
                .setContentText("Connected peers: " + connectedPeersCount)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    public void showMessageNotification(String senderId, String content) {
        if (notificationManager == null) {
            return;
        }
        Intent openApp = new Intent(context, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                1,
                openApp,
                PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(context, Constants.NOTIFICATION_CHANNEL_MESSAGES)
                .setContentTitle("Message from " + senderId)
                .setContentText(content)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build();

        notificationManager.notify((int) (System.currentTimeMillis() % 10000), notification);
    }
}
