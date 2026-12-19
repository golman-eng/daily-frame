package com.dailyframe.kiosk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "BootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            PowerScheduleReceiver.scheduleNext(context);
            if (!PowerScheduleReceiver.isActiveHours(context)) {
                return;
            }
            try {
                Intent launch = new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(launch);
            } catch (Exception exception) {
                Log.e(TAG, "Unable to launch kiosk after boot", exception);
            }
        }
    }
}
