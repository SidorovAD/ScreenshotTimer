package com.example.screenshottimer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class DeleteAlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Deleter.deleteDue(context);
    }
}
