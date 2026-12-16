package com.example.screenshottimer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private TextView stOverlay, stFiles, stNotif, stBattery, stService;
    private View serviceDot;
    private Button toggle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestRuntimePermissions();
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void requestRuntimePermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            String[] wanted = {android.Manifest.permission.POST_NOTIFICATIONS,
                    android.Manifest.permission.READ_MEDIA_IMAGES};
            boolean need = false;
            for (String p : wanted) {
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need = true;
            }
            if (need) requestPermissions(wanted, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refresh();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout lin = new LinearLayout(this);
        lin.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        lin.setPadding(pad, pad, pad, pad);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(gradient(getColor(R.color.accent), getColor(R.color.accent2), 24));
        header.setPadding(dp(22), dp(22), dp(22), dp(22));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        logo.setLayoutParams(logoLp);
        header.addView(logo);

        LinearLayout headerTexts = new LinearLayout(this);
        headerTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        htLp.leftMargin = dp(14);
        headerTexts.setLayoutParams(htLp);
        TextView title = new TextView(this);
        title.setText("Скриншот-таймер");
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFFFFFFFF);
        TextView subtitle = new TextView(this);
        subtitle.setText("Автоудаление скриншотов по таймеру");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFFEDE9FF);
        subtitle.setPadding(0, dp(2), 0, 0);
        headerTexts.addView(title);
        headerTexts.addView(subtitle);
        header.addView(headerTexts);
        addWithMargin(lin, header, 0, 0, 0, dp(14));

        LinearLayout how = card();
        TextView howTitle = new TextView(this);
        howTitle.setText("Как это работает");
        howTitle.setTextSize(15);
        howTitle.setTypeface(null, Typeface.BOLD);
        howTitle.setTextColor(getColor(R.color.text));
        how.addView(howTitle);
        TextView steps = new TextView(this);
        steps.setText("1 · Выдайте разрешения ниже — один раз\n" +
                "2 · Нажмите «Включить»\n" +
                "3 · Сделайте скриншот — появится окно выбора времени\n" +
                "4 · В выбранное время скриншот удалится из галереи");
        steps.setTextSize(13);
        steps.setTextColor(getColor(R.color.dim));
        steps.setLineSpacing(dp(4), 1f);
        steps.setPadding(0, dp(8), 0, 0);
        how.addView(steps);
        addWithMargin(lin, how, 0, 0, 0, dp(12));

        stOverlay = permissionCard(lin, R.drawable.ic_overlay,
                "Показ поверх окон", "Чтобы окно выбора всплывало поверх приложений", v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
                    }
                });

        stFiles = permissionCard(lin, R.drawable.ic_files,
                "Доступ ко всем файлам", "Чтобы удалять скриншоты без лишних подтверждений", v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                    }
                });

        stNotif = permissionCard(lin, R.drawable.ic_notif,
                "Уведомления", "Статус службы и результаты удаления", v -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
                    }
                });

        stBattery = permissionCard(lin, R.drawable.ic_battery,
                "Без ограничений батареи", "Чтобы таймеры срабатывали вовремя", v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                    }
                });

        LinearLayout serviceCard = card();
        serviceCard.setOrientation(LinearLayout.HORIZONTAL);
        serviceCard.setGravity(Gravity.CENTER_VERTICAL);
        serviceDot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(getColor(R.color.faint));
        serviceDot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
        serviceDot.setLayoutParams(dotLp);
        serviceCard.addView(serviceDot);
        stService = new TextView(this);
        stService.setTextSize(15);
        stService.setTextColor(getColor(R.color.text));
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        stLp.leftMargin = dp(12);
        stService.setLayoutParams(stLp);
        serviceCard.addView(stService);
        addWithMargin(lin, serviceCard, 0, dp(4), 0, dp(12));

        toggle = new Button(this);
        toggle.setAllCaps(false);
        toggle.setTextSize(16);
        toggle.setTypeface(null, Typeface.BOLD);
        toggle.setStateListAnimator(null);
        toggle.setPadding(dp(16), dp(16), dp(16), dp(16));
        toggle.setOnClickListener(v -> toggleService());
        addWithMargin(lin, toggle, 0, 0, 0, dp(14));

        TextView hint = new TextView(this);
        hint.setText("Если в окне ничего не выбрать, оно закроется через минуту, и скриншот останется.");
        hint.setTextSize(12);
        hint.setTextColor(getColor(R.color.faint));
        hint.setGravity(Gravity.CENTER);
        lin.addView(hint);

        scroll.addView(lin);
        setContentView(scroll);
    }

    private TextView permissionCard(LinearLayout parent, int iconRes, String name, String desc,
                                    View.OnClickListener action) {
        LinearLayout row = card();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconBox = new FrameLayout(this);
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setColor(getColor(R.color.chip));
        boxBg.setCornerRadius(dp(14));
        iconBox.setBackground(boxBg);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        iconBox.setLayoutParams(boxLp);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(getColor(R.color.accent));
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER);
        icon.setLayoutParams(iconLp);
        iconBox.addView(icon);
        row.addView(iconBox);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textLp.leftMargin = dp(14);
        textLp.rightMargin = dp(10);
        texts.setLayoutParams(textLp);
        TextView nameView = new TextView(this);
        nameView.setText(name);
        nameView.setTextSize(15);
        nameView.setTextColor(getColor(R.color.text));
        TextView descView = new TextView(this);
        descView.setText(desc);
        descView.setTextSize(12);
        descView.setTextColor(getColor(R.color.faint));
        descView.setPadding(0, dp(1), 0, dp(2));
        TextView status = new TextView(this);
        status.setTextSize(12);
        status.setTypeface(null, Typeface.BOLD);
        texts.addView(nameView);
        texts.addView(descView);
        texts.addView(status);
        row.addView(texts);

        Button btn = chipButton("Настроить");
        btn.setOnClickListener(action);
        row.addView(btn);

        addWithMargin(parent, row, 0, 0, 0, dp(10));
        return status;
    }

    private void toggleService() {
        SharedPreferences prefs = getSharedPreferences("prefs", MODE_PRIVATE);
        boolean enabled = prefs.getBoolean("enabled", false);
        if (enabled) {
            prefs.edit().putBoolean("enabled", false).apply();
            stopService(new Intent(this, ScreenshotService.class));
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Сначала разрешите показ поверх других окон", Toast.LENGTH_LONG).show();
                return;
            }
            if (!Environment.isExternalStorageManager()) {
                Toast.makeText(this, "Сначала разрешите доступ ко всем файлам", Toast.LENGTH_LONG).show();
                return;
            }
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Сначала разрешите уведомления", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit().putBoolean("enabled", true).apply();
            startForegroundService(new Intent(this, ScreenshotService.class));
        }
        refresh();
    }

    private void refresh() {
        setStatus(stOverlay, Settings.canDrawOverlays(this));
        setStatus(stFiles, Environment.isExternalStorageManager());
        boolean notif = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        setStatus(stNotif, notif);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        setStatus(stBattery, pm.isIgnoringBatteryOptimizations(getPackageName()));

        boolean enabled = getSharedPreferences("prefs", MODE_PRIVATE).getBoolean("enabled", false);
        stService.setText(enabled ? "Служба работает" : "Служба остановлена");
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(getColor(enabled ? R.color.green : R.color.faint));
        serviceDot.setBackground(dotBg);

        if (enabled) {
            toggle.setText("Выключить");
            toggle.setTextColor(getColor(R.color.red));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(getColor(R.color.chip));
            bg.setCornerRadius(dp(16));
            bg.setStroke(dp(1), getColor(R.color.stroke));
            toggle.setBackground(bg);
        } else {
            toggle.setText("Включить");
            toggle.setTextColor(0xFFFFFFFF);
            toggle.setBackground(gradient(getColor(R.color.accent), getColor(R.color.accent2), 16));
        }
    }

    private void setStatus(TextView tv, boolean ok) {
        tv.setText(ok ? "Разрешено" : "Нужно разрешить");
        tv.setTextColor(getColor(ok ? R.color.green : R.color.amber));
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(R.color.card));
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), getColor(R.color.stroke));
        card.setBackground(bg);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        return card;
    }

    private Button chipButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(getColor(R.color.accent));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(R.color.chip));
        bg.setCornerRadius(dp(12));
        b.setBackground(bg);
        b.setStateListAnimator(null);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setMinWidth(0);
        b.setMinHeight(0);
        return b;
    }

    private GradientDrawable gradient(int c1, int c2, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private void addWithMargin(LinearLayout parent, View child, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        child.setLayoutParams(lp);
        parent.addView(child);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
