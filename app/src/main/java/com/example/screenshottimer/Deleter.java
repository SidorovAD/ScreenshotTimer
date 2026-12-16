package com.example.screenshottimer;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import java.util.List;

class Deleter {
    static void deleteDue(Context c) {
        List<PendingStore.Item> due = PendingStore.takeDue(c, System.currentTimeMillis());
        for (PendingStore.Item it : due) {
            cancelAlarm(c, it.id);
            boolean deleted = false;
            try {
                int n = c.getContentResolver().delete(Uri.parse(it.uri), null, null);
                deleted = n > 0;
            } catch (Exception ignored) {
            }
            String msg = deleted ? "Скриншот удалён по таймеру" : "Скриншот не найден (уже удалён?)";
            Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
        }
    }

    static void scheduleAlarm(Context c, PendingStore.Item it) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) return;
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it.deleteAt, alarmIntent(c, it.id));
        } catch (Exception ignored) {
        }
    }

    static void cancelAlarm(Context c, long id) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            am.cancel(alarmIntent(c, id));
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent alarmIntent(Context c, long id) {
        Intent i = new Intent(c, DeleteAlarmReceiver.class);
        return PendingIntent.getBroadcast(c, (int) id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
