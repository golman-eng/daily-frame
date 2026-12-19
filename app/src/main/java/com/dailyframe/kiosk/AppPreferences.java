package com.dailyframe.kiosk;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

final class AppPreferences {
    private static final String FILE = "daily_frame";
    private final SharedPreferences preferences;

    AppPreferences(Context context) {
        preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    String calendarUrl() {
        return preferences.getString("calendar_url", "");
    }

    String sleepTime() {
        return preferences.getString("sleep_time", "22:00");
    }

    String wakeTime() {
        return preferences.getString("wake_time", "07:00");
    }

    int headerSize() {
        return preferences.getInt("header_size", 32);
    }

    int eventSize() {
        return preferences.getInt("event_size", 28);
    }

    int textColor() {
        return preferences.getInt("text_color", Color.WHITE);
    }

    int backgroundColor() {
        return preferences.getInt("background_color", Color.rgb(24, 28, 36));
    }

    void save(String url, String sleep, String wake, int headerSize, int eventSize,
              int textColor, int backgroundColor) {
        preferences.edit()
                .putString("calendar_url", url.trim())
                .putString("sleep_time", sleep)
                .putString("wake_time", wake)
                .putInt("header_size", headerSize)
                .putInt("event_size", eventSize)
                .putInt("text_color", textColor)
                .putInt("background_color", backgroundColor)
                .apply();
    }
}
