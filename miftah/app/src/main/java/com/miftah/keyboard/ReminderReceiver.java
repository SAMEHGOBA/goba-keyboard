package com.miftah.keyboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** v2.27: the monthly backup reminder firing. */
public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Reminder.fire(c);
    }
}
