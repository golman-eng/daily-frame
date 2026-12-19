package com.dailyframe.kiosk;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    private final AppPreferences preferences = new AppPreferences(this);
    private EditText calendarUrl;
    private EditText sleepTime;
    private EditText wakeTime;
    private SeekBar headerSize;
    private SeekBar eventSize;
    private int textColor;
    private int backgroundColor;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        textColor = preferences.textColor();
        backgroundColor = preferences.backgroundColor();
        buildSettings();
    }

    private void buildSettings() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(24);
        form.setPadding(padding, padding, padding, padding);
        form.setBackgroundColor(Color.rgb(245, 245, 245));

        addLabel(form, "Настройки Daily Frame", 26);
        calendarUrl = addInput(form, "Приватная ссылка Google Календаря (.ics)",
                preferences.calendarUrl(), InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_URI);
        sleepTime = addInput(form, "Выключать экран (HH:mm)", preferences.sleepTime(),
                InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
        wakeTime = addInput(form, "Включать экран (HH:mm)", preferences.wakeTime(),
                InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
        headerSize = addSizeControl(form, "Размер даты и времени", preferences.headerSize());
        eventSize = addSizeControl(form, "Размер событий", preferences.eventSize());

        Button textColorButton = addButton(form, "Цвет текста");
        textColorButton.setOnClickListener(view -> chooseColor(true));
        Button backgroundButton = addButton(form, "Цвет фона");
        backgroundButton.setOnClickListener(view -> chooseColor(false));
        addButton(form, "Включить администратора устройства").setOnClickListener(
                view -> requestDeviceAdmin());
        addButton(form, "Разрешить запуск поверх окон").setOnClickListener(
                view -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            addButton(form, "Разрешить точные будильники").setOnClickListener(
                    view -> startActivity(new Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()))));
        }

        Button save = addButton(form, "Сохранить");
        save.setOnClickListener(view -> saveAndClose());
        Button exit = addButton(form, "Выйти из приложения");
        exit.setOnClickListener(view -> finishAffinity());

        scroll.addView(form);
        setContentView(scroll);
    }

    private EditText addInput(LinearLayout parent, String label, String value, int inputType) {
        addLabel(parent, label, 16);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(value);
        input.setInputType(inputType);
        parent.addView(input, matchWrap());
        return input;
    }

    private SeekBar addSizeControl(LinearLayout parent, String label, int size) {
        addLabel(parent, label + ": " + size + " sp", 16);
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(48);
        seekBar.setProgress(Math.max(0, Math.min(48, size - 16)));
        parent.addView(seekBar, matchWrap());
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                ((TextView) parent.getChildAt(parent.getChildCount() - 2))
                        .setText(label + ": " + (progress + 16) + " sp");
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        return seekBar;
    }

    private void addLabel(LinearLayout parent, String text, int size) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(Color.DKGRAY);
        label.setPadding(0, dp(14), 0, dp(4));
        parent.addView(label, matchWrap());
    }

    private Button addButton(LinearLayout parent, String text) {
        Button button = new Button(this);
        button.setText(text);
        parent.addView(button, matchWrap());
        return button;
    }

    private void chooseColor(boolean chooseText) {
        String[] names = {"Белый", "Чёрный", "Тёплый белый", "Светло-серый", "Тёмно-синий"};
        int[] colors = {Color.WHITE, Color.BLACK, Color.rgb(255, 244, 214),
                Color.LTGRAY, Color.rgb(24, 40, 72)};
        new android.app.AlertDialog.Builder(this)
                .setTitle(chooseText ? "Цвет текста" : "Цвет фона")
                .setItems(names, (dialog, index) -> {
                    if (chooseText) {
                        textColor = colors[index];
                    } else {
                        backgroundColor = colors[index];
                    }
                })
                .show();
    }

    private void requestDeviceAdmin() {
        DevicePolicyManager manager = (DevicePolicyManager) getSystemService(
                Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, DeviceAdminReceiver.class);
        if (!manager.isAdminActive(admin)) {
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Для выключения экрана по расписанию.");
            startActivity(intent);
        } else {
            Toast.makeText(this, "Администратор устройства уже включён", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveAndClose() {
        String sleep = sleepTime.getText().toString().trim();
        String wake = wakeTime.getText().toString().trim();
        if (!validTime(sleep) || !validTime(wake)) {
            Toast.makeText(this, "Укажите время в формате HH:mm", Toast.LENGTH_LONG).show();
            return;
        }
        preferences.save(calendarUrl.getText().toString(), sleep, wake,
                headerSize.getProgress() + 16, eventSize.getProgress() + 16,
                textColor, backgroundColor);
        PowerScheduleReceiver.scheduleNext(this);
        finish();
    }

    private boolean validTime(String value) {
        return value.matches("([01]\\d|2[0-3]):[0-5]\\d");
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
