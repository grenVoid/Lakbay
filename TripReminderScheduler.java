
package com.example.lakbay;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import java.util.List;

public final class TripReminderScheduler {

    private TripReminderScheduler() {
    }

    public static boolean canScheduleExactAlarms(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);

        return alarmManager != null && alarmManager.canScheduleExactAlarms();
    }

    public static void schedule(
            Context context,
            long tripId,
            String title,
            long eventAt
    ) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);

        if (alarmManager == null || tripId <= 0L) {
            return;
        }

        if (eventAt <= System.currentTimeMillis()) {
            cancel(context, tripId);
            return;
        }

        PendingIntent alarmPendingIntent = createAlarmPendingIntent(
                context,
                tripId,
                title
        );

        Intent showIntent = new Intent(context, TripPlannerActivity.class);
        showIntent.putExtra(TripPlannerActivity.EXTRA_TRIP_ID, tripId);
        showIntent.setData(Uri.parse("lakbay://trip-plan/" + tripId));

        PendingIntent showPendingIntent = PendingIntent.getActivity(
                context,
                requestCode(tripId) + 100000,
                showIntent,
                pendingIntentFlags()
        );

        try {
            if (canScheduleExactAlarms(context)) {
                AlarmManager.AlarmClockInfo alarmClockInfo =
                        new AlarmManager.AlarmClockInfo(
                                eventAt,
                                showPendingIntent
                        );

                alarmManager.setAlarmClock(
                        alarmClockInfo,
                        alarmPendingIntent
                );

            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {

                alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        eventAt,
                        alarmPendingIntent
                );

            } else {

                alarmManager.set(
                        AlarmManager.RTC_WAKEUP,
                        eventAt,
                        alarmPendingIntent
                );
            }

        } catch (SecurityException exception) {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {

                alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        eventAt,
                        alarmPendingIntent
                );

            } else {

                alarmManager.set(
                        AlarmManager.RTC_WAKEUP,
                        eventAt,
                        alarmPendingIntent
                );
            }
        }
    }

    public static void cancel(Context context, long tripId) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);

        if (alarmManager == null || tripId <= 0L) {
            return;
        }

        PendingIntent pendingIntent = createAlarmPendingIntent(
                context,
                tripId,
                ""
        );

        alarmManager.cancel(pendingIntent);
        pendingIntent.cancel();
    }

    public static void scheduleAll(Context context) {
        TripPlanner_DB database = new TripPlanner_DB(context);
        List<TripPlanner_DB.TripPlan> trips = database.getReminderTrips();
        long now = System.currentTimeMillis();

        for (TripPlanner_DB.TripPlan trip : trips) {
            if (trip.eventAt > now) {
                schedule(
                        context,
                        trip.id,
                        trip.title,
                        trip.eventAt
                );
            } else {
                cancel(context, trip.id);
            }
        }
    }

    public static void scheduleCompletedCleanup(
            Context context,
            long tripId,
            long cleanupAt
    ) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);

        if (alarmManager == null || tripId <= 0L) {
            return;
        }

        Intent intent = new Intent(
                context,
                TripCompletedCleanupReceiver.class
        );

        intent.setAction("com.example.lakbay.CLEAN_COMPLETED_TRIP");
        intent.setData(Uri.parse("lakbay://trip-cleanup/" + tripId));

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode(tripId) + 200000,
                intent,
                pendingIntentFlags()
        );

        long triggerAt = Math.max(
                System.currentTimeMillis() + 1000L,
                cleanupAt
        );

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && canScheduleExactAlarms(context)) {

            alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
            );

        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {

            alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
            );

        } else {

            alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
            );
        }
    }

    public static void scheduleCompletedCleanups(Context context) {
        TripPlanner_DB database = new TripPlanner_DB(context);
        List<TripPlanner_DB.TripPlan> trips = database.getVisibleTrips();

        for (TripPlanner_DB.TripPlan trip : trips) {
            if (trip.completedAt > 0L) {
                scheduleCompletedCleanup(
                        context,
                        trip.id,
                        trip.completedAt + 300000L
                );
            }
        }
    }

    private static PendingIntent createAlarmPendingIntent(
            Context context,
            long tripId,
            String title
    ) {
        Intent intent = new Intent(context, TripAlarmReceiver.class);

        intent.setAction("com.example.lakbay.TRIP_REMINDER");
        intent.setData(Uri.parse("lakbay://trip-reminder/" + tripId));
        intent.putExtra(TripAlarmReceiver.EXTRA_TRIP_ID, tripId);
        intent.putExtra(TripAlarmReceiver.EXTRA_TRIP_TITLE, title);

        return PendingIntent.getBroadcast(
                context,
                requestCode(tripId),
                intent,
                pendingIntentFlags()
        );
    }

    private static int requestCode(long tripId) {
        return (int) (tripId & 0x7fffffff);
    }

    private static int pendingIntentFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        return flags;
    }
}
