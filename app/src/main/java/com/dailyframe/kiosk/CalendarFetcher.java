package com.dailyframe.kiosk;

import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class CalendarFetcher {
    interface Callback {
        void onResult(List<String> events, String error);
    }

    private static final String TAG = "CalendarFetcher";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    static void fetch(String address, Callback callback) {
        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(address);
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(12_000);
                connection.setReadTimeout(12_000);
                connection.setRequestProperty("Accept", "text/calendar, text/plain");
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    throw new IllegalStateException("HTTP " + status);
                }

                StringBuilder content = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        connection.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if ((line.startsWith(" ") || line.startsWith("\t"))
                                && content.length() > 0) {
                            content.setLength(content.length() - 1);
                            content.append(line.substring(1)).append('\n');
                        } else {
                            content.append(line).append('\n');
                        }
                    }
                }
                callback.onResult(todayTitles(content.toString()), null);
            } catch (Exception exception) {
                String reason = exception instanceof IllegalStateException
                        ? exception.getMessage() : exception.getClass().getSimpleName();
                Log.e(TAG, "Unable to load calendar: " + reason);
                callback.onResult(null, reason);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static List<String> todayTitles(String calendar) {
        List<String> titles = new ArrayList<>();
        String today = new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date());
        String[] lines = calendar.split("\\r?\\n");
        boolean inEvent = false;
        String start = null;
        String startTimeZone = null;
        String summary = null;
        String status = null;

        for (String line : lines) {
            if ("BEGIN:VEVENT".equals(line)) {
                inEvent = true;
                start = null;
                startTimeZone = null;
                summary = null;
                status = null;
            } else if ("END:VEVENT".equals(line)) {
                if (inEvent && !"CANCELLED".equalsIgnoreCase(status)
                        && start != null && summary != null
                        && isToday(start, startTimeZone, today)) {
                    titles.add(unescape(summary));
                }
                inEvent = false;
            } else if (inEvent) {
                int separator = line.indexOf(':');
                if (separator < 0) {
                    continue;
                }
                String rawProperty = line.substring(0, separator);
                String property = rawProperty.toUpperCase(Locale.ROOT);
                String value = line.substring(separator + 1);
                if (property.startsWith("DTSTART")) {
                    start = value;
                    for (String parameter : rawProperty.split(";")) {
                        if (parameter.toUpperCase(Locale.ROOT).startsWith("TZID=")) {
                            startTimeZone = parameter.substring("TZID=".length())
                                    .replace("\"", "");
                        }
                    }
                } else if (property.startsWith("SUMMARY")) {
                    summary = value;
                } else if (property.startsWith("STATUS")) {
                    status = value;
                }
            }
        }
        return titles;
    }

    private static boolean isToday(String value, String timeZone, String today) {
        if (value.length() < 8) {
            return false;
        }
        try {
            String datePart = value.substring(0, 8);
            if (value.length() == 8 || value.charAt(8) != 'T') {
                return today.equals(datePart);
            }
            String dateTime = value.endsWith("Z") || value.endsWith("z")
                    ? value.substring(0, value.length() - 1) : value;
            String pattern = dateTime.length() > 13
                    ? "yyyyMMdd'T'HHmmss" : "yyyyMMdd'T'HHmm";
            SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.ROOT);
            parser.setLenient(false);
            TimeZone zone = value.endsWith("Z") || value.endsWith("z")
                    ? TimeZone.getTimeZone("UTC")
                    : TimeZone.getTimeZone(timeZone == null ? TimeZone.getDefault().getID() : timeZone);
            parser.setTimeZone(zone);
            Date parsed = parser.parse(dateTime);
            return parsed != null && today.equals(
                    new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(parsed));
        } catch (Exception exception) {
            Log.w(TAG, "Ignoring invalid calendar date: " + value, exception);
            return false;
        }
    }

    private static String unescape(String value) {
        return value.replace("\\n", "\n").replace("\\N", "\n")
                .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\");
    }

    private CalendarFetcher() {
    }
}
