
package com.example.lakbay;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

public class TripAlarmService extends Service {

    private static final String CHANNEL_ID =
            "lakbay_trip_reminders";

    private static final int NOTIFICATION_ID = 7401;

    private static volatile long ringingTripId = -1L;

    private MediaPlayer mediaPlayer;

    private long currentTripId = -1L;

    private String currentTripTitle = "Trip Reminder";

    public static boolean isRingingFor(long tripId) {
        return ringingTripId == tripId;
    }

    public static void stop(Context context) {

        context.stopService(
                new Intent(
                        context,
                        TripAlarmService.class
                )
        );
    }

    public static void stopIfTrip(
            Context context,
            long tripId
    ) {

        if (isRingingFor(tripId)) {
            stop(context);
        }

        NotificationManager manager =
                (NotificationManager) context.getSystemService(
                        Context.NOTIFICATION_SERVICE
                );

        if (manager != null) {
            manager.cancel(
                    TripAlarmReceiver.fallbackNotificationId(tripId)
            );
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId
    ) {

        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        currentTripId = intent.getLongExtra(
                TripAlarmReceiver.EXTRA_TRIP_ID,
                -1L
        );

        String title = intent.getStringExtra(
                TripAlarmReceiver.EXTRA_TRIP_TITLE
        );

        currentTripTitle =
                title == null || title.trim().isEmpty()
                        ? "Trip Reminder"
                        : title;

        if (currentTripId <= 0L) {
            stopSelf();
            return START_NOT_STICKY;
        }

        ringingTripId = currentTripId;

        startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        );

        if (mediaPlayer == null || !mediaPlayer.isPlaying()) {
            startAlarmSound();
        }

        return START_NOT_STICKY;
    }

    private void createNotificationChannel() {

        NotificationManager manager =
                (NotificationManager) getSystemService(
                        NOTIFICATION_SERVICE
                );

        if (manager == null) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.trip_alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
        );

        channel.setDescription(
                getString(R.string.trip_alarm_channel_description)
        );

        channel.setSound(null, null);
        channel.enableVibration(true);

        channel.setLockscreenVisibility(
                android.app.Notification.VISIBILITY_PUBLIC
        );

        manager.createNotificationChannel(channel);
    }

    private PendingIntent createActivityPendingIntent() {

        Intent activityIntent = new Intent(
                this,
                TripAlarmRingingActivity.class
        );

        activityIntent.putExtra(
                TripAlarmReceiver.EXTRA_TRIP_ID,
                currentTripId
        );

        activityIntent.putExtra(
                TripAlarmReceiver.EXTRA_TRIP_TITLE,
                currentTripTitle
        );

        activityIntent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
        );

        return PendingIntent.getActivity(
                this,
                (int) (currentTripId & 0x7fffffff),
                activityIntent,
                pendingIntentFlags()
        );
    }

    private PendingIntent createStopPendingIntent() {

        Intent stopIntent = new Intent(
                this,
                TripAlarmStopReceiver.class
        );

        stopIntent.setAction(
                "com.example.lakbay.STOP_TRIP_ALARM"
        );

        stopIntent.putExtra(
                TripAlarmReceiver.EXTRA_FALLBACK_NOTIFICATION_ID,
                TripAlarmReceiver.fallbackNotificationId(currentTripId)
        );

        stopIntent.setData(
                Uri.parse(
                        "lakbay://stop-trip-alarm/" + currentTripId
                )
        );

        return PendingIntent.getBroadcast(
                this,
                (int) (currentTripId & 0x7fffffff),
                stopIntent,
                pendingIntentFlags()
        );
    }

    private android.app.Notification buildNotification() {

        PendingIntent contentPendingIntent =
                createActivityPendingIntent();

        PendingIntent stopPendingIntent =
                createStopPendingIntent();

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(
                        this,
                        CHANNEL_ID
                )
                        .setSmallIcon(
                                android.R.drawable.ic_lock_idle_alarm
                        )
                        .setContentTitle(
                                getString(
                                        R.string.trip_alarm_notification_title
                                )
                        )
                        .setContentText(currentTripTitle)
                        .setStyle(
                                new NotificationCompat.BigTextStyle()
                                        .bigText(currentTripTitle)
                        )
                        .setCategory(NotificationCompat.CATEGORY_ALARM)
                        .setPriority(NotificationCompat.PRIORITY_MAX)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setOngoing(true)
                        .setAutoCancel(false)
                        .setContentIntent(contentPendingIntent)
                        .addAction(
                                android.R.drawable.ic_media_pause,
                                getString(R.string.trip_alarm_stop),
                                stopPendingIntent
                        );

        NotificationManager manager =
                getSystemService(NotificationManager.class);

        if (manager != null && manager.canUseFullScreenIntent()) {
            builder.setFullScreenIntent(contentPendingIntent, true);
        }

        return builder.build();
    }

    private void startAlarmSound() {

        AudioAttributes alarmAttributes =
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(
                                AudioAttributes.CONTENT_TYPE_SONIFICATION
                        )
                        .build();

        try {

            mediaPlayer = MediaPlayer.create(
                    this,
                    R.raw.trip_alarm,
                    alarmAttributes,
                    0
            );

            if (mediaPlayer != null) {

                mediaPlayer.setWakeMode(
                        this,
                        android.os.PowerManager.PARTIAL_WAKE_LOCK
                );

                mediaPlayer.setLooping(true);
                mediaPlayer.start();

                return;
            }

        } catch (Exception exception) {
            releaseMediaPlayer();
        }

        Uri alarmUri = RingtoneManager.getDefaultUri(
                RingtoneManager.TYPE_ALARM
        );

        if (alarmUri == null) {
            alarmUri = RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_NOTIFICATION
            );
        }

        if (alarmUri == null) {
            return;
        }

        try {

            mediaPlayer = MediaPlayer.create(
                    this,
                    alarmUri
            );

            if (mediaPlayer != null) {

                mediaPlayer.setWakeMode(
                        this,
                        android.os.PowerManager.PARTIAL_WAKE_LOCK
                );

                mediaPlayer.setLooping(true);
                mediaPlayer.start();
            }

        } catch (Exception exception) {
            releaseMediaPlayer();
        }
    }

    private int pendingIntentFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT
                | PendingIntent.FLAG_IMMUTABLE;
    }

    private void releaseMediaPlayer() {

        if (mediaPlayer != null) {

            try {

                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }

            } catch (IllegalStateException ignored) {
            }

            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    @Override
    public void onDestroy() {

        releaseMediaPlayer();

        ringingTripId = -1L;
        currentTripId = -1L;

        stopForeground(STOP_FOREGROUND_REMOVE);

        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
