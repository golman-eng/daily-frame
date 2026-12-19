package com.dailyframe.kiosk;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AppPreferences preferences = new AppPreferences(this);
    private TextView dateTime;
    private TextView eventsView;
    private TextView statusView;
    private LinearLayout root;

    private final Runnable clock = new Runnable() {
        @Override
        public void run() {
            dateTime.setText(new SimpleDateFormat("EEEE, d MMMM HH:mm", new Locale("ru"))
                    .format(new Date()));
            handler.postDelayed(this, 30_000);
        }
    };

    private final Runnable refreshCalendar = new Runnable() {
        @Override
        public void run() {
            loadCalendar();
            handler.postDelayed(this, 15 * 60_000L);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        requestImmersiveMode();
        buildScreen();
        requestFirstRunPermissions();
        PowerScheduleReceiver.scheduleNext(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        requestImmersiveMode();
        if (dateTime != null) {
            requestAdditionalPermissions();
            applyPreferences();
            handler.removeCallbacks(clock);
            clock.run();
            handler.removeCallbacks(refreshCalendar);
            refreshCalendar.run();
            PowerScheduleReceiver.scheduleNext(this);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(clock);
        handler.removeCallbacks(refreshCalendar);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            requestImmersiveMode();
        }
    }

    private void buildScreen() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 24, 48, 24);

        dateTime = new TextView(this);
        dateTime.setGravity(Gravity.CENTER);
        dateTime.setTypeface(null, Typeface.BOLD);
        root.addView(dateTime, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        statusView = new TextView(this);
        statusView.setGravity(Gravity.CENTER);
        statusView.setTextSize(18);
        root.addView(statusView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        eventsView = new TextView(this);
        eventsView.setGravity(Gravity.CENTER);
        eventsView.setPadding(12, 24, 12, 24);
        scroll.addView(eventsView);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        root.addView(scroll, scrollParams);

        Button settings = new Button(this);
        settings.setText("⚙");
        settings.setTextSize(24);
        settings.setContentDescription("Настройки");
        settings.setOnClickListener(view ->
                startActivity(new Intent(this, SettingsActivity.class)));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                72, 64, Gravity.END);
        root.addView(settings, buttonParams);
        setContentView(root);
        applyPreferences();
    }

    private void applyPreferences() {
        root.setBackgroundColor(preferences.backgroundColor());
        dateTime.setTextColor(preferences.textColor());
        dateTime.setTextSize(preferences.headerSize());
        eventsView.setTextColor(preferences.textColor());
        eventsView.setTextSize(preferences.eventSize());
        statusView.setTextColor(preferences.textColor());
    }

    private void loadCalendar() {
        String url = preferences.calendarUrl();
        if (url.isEmpty()) {
            statusView.setText("Добавьте ссылку на календарь в настройках");
            eventsView.setText("");
            return;
        }
        statusView.setText("Загрузка календаря…");
        CalendarFetcher.fetch(url, (events, error) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (error != null) {
                statusView.setText("Ошибка календаря: " + error);
                eventsView.setText("");
                return;
            }
            statusView.setText(events.isEmpty() ? "На сегодня событий нет" : "");
            eventsView.setText(android.text.TextUtils.join("\n\n", events));
        }));
    }

    private void requestFirstRunPermissions() {
        DevicePolicyManager manager = (DevicePolicyManager) getSystemService(
                Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, DeviceAdminReceiver.class);
        if (!manager.isAdminActive(admin)) {
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Для выключения экрана по расписанию.");
            startActivity(intent);
            return;
        }
        requestAdditionalPermissions();
    }

    private void requestAdditionalPermissions() {
        if (!Settings.canDrawOverlays(this)) {
            if (getPreferences(MODE_PRIVATE).getBoolean("overlay_prompted", false)) {
                return;
            }
            getPreferences(MODE_PRIVATE).edit().putBoolean("overlay_prompted", true).apply();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 31
                && !getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms()) {
            if (getPreferences(MODE_PRIVATE).getBoolean("alarm_prompted", false)) {
                return;
            }
            getPreferences(MODE_PRIVATE).edit().putBoolean("alarm_prompted", true).apply();
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private void requestImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
}
