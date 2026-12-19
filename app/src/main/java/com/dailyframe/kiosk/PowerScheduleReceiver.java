package com.dailyframe.kiosk;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;

import java.util.Calendar;

public class PowerScheduleReceiver extends BroadcastReceiver {
    static final String ACTION_SLEEP = "com.dailyframe.kiosk.SLEEP";
    static final String ACTION_WAKE = "com.dailyframe.kiosk.WAKE";
    private static final String TAG = "PowerScheduleReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        DevicePolicyManager policy = (DevicePolicyManager) context.getSystemService(
                Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(context, DeviceAdminReceiver.class);
        if (ACTION_SLEEP.equals(intent.getAction())) {
            if (policy.isAdminActive(admin)) {
                policy.lockNow();
            } else {
                Log.w(TAG, "Screen-off alarm fired without active device administrator");
            }
        } else if (ACTION_WAKE.equals(intent.getAction())) {
            PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            PowerManager.WakeLock wakeLock = power.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "DailyFrame:Wake");
            wakeLock.acquire(10_000);
            try {
                Intent launch = new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(launch);
            } catch (Exception exception) {
                Log.e(TAG, "Unable to wake kiosk", exception);
            }
        } else {
            Log.w(TAG, "Received unknown power schedule action");
        }
        scheduleNext(context);
    }

    static void scheduleNext(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        AppPreferences preferences = new AppPreferences(context);
        if (preferences.sleepTime().equals(preferences.wakeTime())) {
            cancel(alarms, context, ACTION_SLEEP);
            cancel(alarms, context, ACTION_WAKE);
            return;
        }
        schedule(alarms, context, ACTION_SLEEP, preferences.sleepTime());
        schedule(alarms, context, ACTION_WAKE, preferences.wakeTime());

        if (!isActiveHours(preferences)) {
            DevicePolicyManager policy = (DevicePolicyManager) context.getSystemService(
                    Context.DEVICE_POLICY_SERVICE);
            ComponentName admin = new ComponentName(context, DeviceAdminReceiver.class);
            if (policy.isAdminActive(admin)) {
                policy.lockNow();
            } else {
                Log.w(TAG, "Outside active hours without active device administrator");
            }
        }
    }

    static boolean isActiveHours(Context context) {
        return isActiveHours(new AppPreferences(context));
    }

    private static boolean isActiveHours(AppPreferences preferences) {
        String[] sleepParts = preferences.sleepTime().split(":");
        String[] wakeParts = preferences.wakeTime().split(":");
        int sleep = Integer.parseInt(sleepParts[0]) * 60 + Integer.parseInt(sleepParts[1]);
        int wake = Integer.parseInt(wakeParts[0]) * 60 + Integer.parseInt(wakeParts[1]);
        if (sleep == wake) {
            return true;
        }
        Calendar now = Calendar.getInstance();
        int current = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return sleep > wake ? current >= wake && current < sleep
                : current >= wake || current < sleep;
    }

    private static void cancel(AlarmManager alarms, Context context, String action) {
        Intent intent = new Intent(context, PowerScheduleReceiver.class).setAction(action);
        PendingIntent pending = PendingIntent.getBroadcast(context, action.hashCode(), intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            alarms.cancel(pending);
            pending.cancel();
        }
    }

    private static void schedule(AlarmManager alarms, Context context, String action, String time) {
        String[] parts = time.split(":");
        int hour = Integer.parseInt(parts[0]);
        int minute = Integer.parseInt(parts[1]);
        Calendar at = Calendar.getInstance();
        at.set(Calendar.HOUR_OF_DAY, hour);
        at.set(Calendar.MINUTE, minute);
        at.set(Calendar.SECOND, 0);
        at.set(Calendar.MILLISECOND, 0);
        if (!at.after(Calendar.getInstance())) {
            at.add(Calendar.DAY_OF_YEAR, 1);
        }

        Intent intent = new Intent(context, PowerScheduleReceiver.class).setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pending = PendingIntent.getBroadcast(context,
                action.hashCode(), intent, flags);
        if (Build.VERSION.SDK_INT >= 23) {
            if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
                Log.w(TAG, "Exact alarm access not granted; using an inexact alarm");
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.getTimeInMillis(), pending);
            } else {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                        at.getTimeInMillis(), pending);
            }
        } else {
            alarms.setExact(AlarmManager.RTC_WAKEUP, at.getTimeInMillis(), pending);
        }
    }
}
