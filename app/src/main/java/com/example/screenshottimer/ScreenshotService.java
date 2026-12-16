package com.example.screenshottimer;

import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ScreenshotService extends Service {
    private static final String CHANNEL_ID = "screenshot_cleanup";
    private static final int NOTIF_ID = 1;
    static final String ACTION_STOP = "com.example.screenshottimer.STOP";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<Long> handled = new HashSet<>();
    private final ArrayDeque<Shot> queue = new ArrayDeque<>();
    private final Map<Long, Runnable> runnables = new HashMap<>();
    private Dialog currentDialog;
    private boolean foreground = false;

    private static class Shot {
        final long id;
        final Uri uri;

        Shot(long id, Uri uri) {
            this.id = id;
            this.uri = uri;
        }
    }

    private final android.database.ContentObserver observer =
            new android.database.ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    scanForScreenshots();
                }

                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    scanForScreenshots();
                }
            };

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                "Очистка скриншотов", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);

        SharedPreferences prefs = getSharedPreferences("prefs", MODE_PRIVATE);
        for (String s : prefs.getStringSet("handled", new HashSet<>())) {
            try {
                handled.add(Long.parseLong(s));
            } catch (NumberFormatException ignored) {
            }
        }

        Deleter.deleteDue(this);
        long now = System.currentTimeMillis();
        for (PendingStore.Item it : PendingStore.load(this)) {
            scheduleHandler(it, now);
            Deleter.scheduleAlarm(this, it);
        }

        getContentResolver().registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean("enabled", false).apply();
            foreground = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        foreground = true;
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        getContentResolver().unregisterContentObserver(observer);
        handler.removeCallbacksAndMessages(null);
        if (currentDialog != null && currentDialog.isShowing()) currentDialog.dismiss();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void scanForScreenshots() {
        long cutoff = System.currentTimeMillis() / 1000 - 20;
        String[] proj = {
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.RELATIVE_PATH
        };
        try (Cursor c = getContentResolver().query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj,
                MediaStore.Images.Media.DATE_ADDED + " >= ?",
                new String[]{String.valueOf(cutoff)},
                MediaStore.Images.Media.DATE_ADDED + " DESC")) {
            if (c == null) return;
            while (c.moveToNext()) {
                long id = c.getLong(0);
                String path = c.getString(2);
                if (path == null || !path.toLowerCase(Locale.ROOT).contains("screenshot")) continue;
                if (handled.contains(id) || isPending(id)) continue;
                handled.add(id);
                saveHandled();
                enqueue(new Shot(id, ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)));
            }
        } catch (Exception ignored) {
        }
    }

    private boolean isPending(long id) {
        for (PendingStore.Item it : PendingStore.load(this)) {
            if (it.id == id) return true;
        }
        return false;
    }

    private void saveHandled() {
        if (handled.size() > 500) handled.clear();
        Set<String> strings = new HashSet<>();
        for (Long id : handled) strings.add(String.valueOf(id));
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putStringSet("handled", strings).apply();
    }

    private void enqueue(Shot s) {
        queue.add(s);
        if (currentDialog == null) showNext();
    }

    private void showNext() {
        Shot s = queue.poll();
        if (s == null) return;

        Dialog d = new Dialog(this);
        Window w = d.getWindow();
        if (w == null) return;
        w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
        w.setGravity(Gravity.CENTER);
        w.setDimAmount(0.6f);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(cardBackground(28));
        root.setPadding(dp(22), dp(22), dp(22), dp(18));

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView clockIcon = new ImageView(this);
        clockIcon.setImageResource(R.drawable.ic_clock);
        clockIcon.setColorFilter(getColor(R.color.accent));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        clockIcon.setLayoutParams(iconLp);
        headerRow.addView(clockIcon);
        TextView title = new TextView(this);
        title.setText("Новый скриншот");
        title.setTextSize(18);
        title.setTextColor(getColor(R.color.text));
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleLp.leftMargin = dp(10);
        title.setLayoutParams(titleLp);
        headerRow.addView(title);
        root.addView(headerRow);

        TextView subtitle = new TextView(this);
        subtitle.setText("Удалить его из галереи через…");
        subtitle.setTextSize(13);
        subtitle.setTextColor(getColor(R.color.dim));
        subtitle.setPadding(0, dp(4), 0, dp(14));
        root.addView(subtitle);

        try {
            Bitmap thumb = getContentResolver().loadThumbnail(s.uri, new Size(dp(400), dp(400)), null);
            ImageView img = new ImageView(this);
            img.setImageBitmap(thumb);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(18));
                }
            });
            img.setClipToOutline(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(190));
            lp.bottomMargin = dp(14);
            img.setLayoutParams(lp);
            root.addView(img);
        } catch (Exception ignored) {
        }

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        String[] labels = {"1 минута", "5 минут", "30 минут", "1 час", "24 часа", "Свой вариант"};
        long[] minutes = {1, 5, 30, 60, 1440, -1};
        for (int i = 0; i < labels.length; i++) {
            Button b = timeChip(labels[i], minutes[i] < 0);
            final long m = minutes[i];
            b.setOnClickListener(v -> {
                if (m < 0) {
                    showCustomInput(d, s);
                } else {
                    choose(s, m);
                    d.dismiss();
                }
            });
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.columnSpec = GridLayout.spec(i % 2, 1, 1f);
            glp.setMargins(dp(4), dp(4), dp(4), dp(4));
            b.setLayoutParams(glp);
            grid.addView(b);
        }
        root.addView(grid);

        Button keep = ghostButton("Оставить навсегда");
        keep.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        klp.topMargin = dp(10);
        keep.setLayoutParams(klp);
        root.addView(keep);

        TextView hint = new TextView(this);
        hint.setText("Без выбора окно закроется через минуту");
        hint.setTextSize(11);
        hint.setTextColor(getColor(R.color.faint));
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(10), 0, 0);
        root.addView(hint);

        d.setContentView(root);
        d.setCancelable(true);

        Runnable autoCancel = () -> {
            if (d.isShowing()) d.cancel();
        };
        d.setOnDismissListener(dialog -> {
            handler.removeCallbacks(autoCancel);
            currentDialog = null;
            showNext();
        });
        currentDialog = d;
        d.show();
        handler.postDelayed(autoCancel, 60_000);
    }

    private void showCustomInput(Dialog parent, Shot s) {
        Dialog d = new Dialog(this);
        Window w = d.getWindow();
        if (w == null) return;
        w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(cardBackground(28));
        root.setPadding(dp(22), dp(22), dp(22), dp(22));

        TextView label = new TextView(this);
        label.setText("Свой интервал");
        label.setTextSize(17);
        label.setTypeface(null, Typeface.BOLD);
        label.setTextColor(getColor(R.color.text));
        root.addView(label);

        TextView sub = new TextView(this);
        sub.setText("Через сколько минут удалить скриншот?");
        sub.setTextSize(13);
        sub.setTextColor(getColor(R.color.dim));
        sub.setPadding(0, dp(4), 0, dp(12));
        root.addView(sub);

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Например: 15");
        input.setTextSize(15);
        input.setTextColor(getColor(R.color.text));
        input.setHintTextColor(getColor(R.color.faint));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(getColor(R.color.chip));
        inputBg.setCornerRadius(dp(14));
        input.setBackground(inputBg);
        input.setPadding(dp(14), dp(14), dp(14), dp(14));
        root.addView(input);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = dp(16);
        buttons.setLayoutParams(btnRowLp);

        Button cancel = ghostButton("Отмена");
        cancel.setOnClickListener(v -> d.dismiss());
        buttons.addView(cancel);

        Button ok = gradientButton("Запустить таймер");
        ok.setOnClickListener(v -> {
            long minutes;
            try {
                minutes = Long.parseLong(input.getText().toString().trim());
            } catch (NumberFormatException e) {
                minutes = 0;
            }
            if (minutes < 1 || minutes > 43200) {
                Toast.makeText(this, "Введите число от 1 до 43200 (30 дней)", Toast.LENGTH_SHORT).show();
                return;
            }
            choose(s, minutes);
            d.dismiss();
            parent.dismiss();
        });
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        okLp.leftMargin = dp(10);
        ok.setLayoutParams(okLp);
        buttons.addView(ok);
        root.addView(buttons);

        d.setContentView(root);
        d.show();
    }

    private void choose(Shot s, long minutes) {
        PendingStore.Item it = new PendingStore.Item(s.id, s.uri.toString(),
                System.currentTimeMillis() + minutes * 60_000L);
        PendingStore.add(this, it);
        Deleter.scheduleAlarm(this, it);
        scheduleHandler(it, System.currentTimeMillis());
        updateNotification();
        Toast.makeText(this, "Скриншот будет удалён через " + minutes + " мин", Toast.LENGTH_SHORT).show();
    }

    private void scheduleHandler(PendingStore.Item it, long now) {
        Runnable r = () -> {
            runnables.remove(it.id);
            Deleter.deleteDue(this);
            updateNotification();
        };
        runnables.put(it.id, r);
        handler.postDelayed(r, Math.max(0, it.deleteAt - now));
    }

    private Notification buildNotification() {
        int n = PendingStore.count(this);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ScreenshotService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle("Скриншот-таймер активен")
                .setContentText(n == 0 ? "Жду новые скриншоты" : "Запланировано удалений: " + n)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Стоп", stop).build())
                .setOngoing(true)
                .build();
    }

    private void updateNotification() {
        if (!foreground) return;
        try {
            getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification());
        } catch (Exception ignored) {
        }
    }

    private GradientDrawable cardBackground(float radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(R.color.card));
        bg.setCornerRadius(dp(radiusDp));
        bg.setStroke(dp(1), getColor(R.color.stroke));
        return bg;
    }

    private Button timeChip(String text, boolean accentText) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(getColor(accentText ? R.color.accent : R.color.text));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(R.color.chip));
        bg.setCornerRadius(dp(16));
        b.setBackground(bg);
        b.setStateListAnimator(null);
        b.setPadding(dp(8), dp(14), dp(8), dp(14));
        b.setMinWidth(0);
        b.setMinHeight(0);
        return b;
    }

    private Button ghostButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(getColor(R.color.dim));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.TRANSPARENT);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), getColor(R.color.stroke));
        b.setBackground(bg);
        b.setStateListAnimator(null);
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setMinWidth(0);
        b.setMinHeight(0);
        return b;
    }

    private Button gradientButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(0xFFFFFFFF);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{getColor(R.color.accent), getColor(R.color.accent2)});
        g.setCornerRadius(dp(16));
        b.setBackground(g);
        b.setStateListAnimator(null);
        b.setPadding(dp(18), dp(12), dp(18), dp(12));
        b.setMinWidth(0);
        b.setMinHeight(0);
        return b;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
