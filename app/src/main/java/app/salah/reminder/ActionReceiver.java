package app.salah.reminder;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/** Handles the notification buttons: "Prayed ✓" and "Snooze 10 min". */
public class ActionReceiver extends BroadcastReceiver {
    public static final String ACTION_DONE = "app.salah.reminder.DONE";
    public static final String ACTION_SNOOZE = "app.salah.reminder.SNOOZE";

    @Override
    public void onReceive(Context c, Intent in) {
        int idx = in.getIntExtra("idx", 0);
        String dayKey = in.getStringExtra("day");
        c.getSystemService(NotificationManager.class).cancel(100 + idx);

        if (ACTION_DONE.equals(in.getAction())) {
            Calendar day = AlarmReceiver.dayFromKey(dayKey);
            if (day != null) new Store(c).setDone(day, idx, true);
        } else if (ACTION_SNOOZE.equals(in.getAction())) {
            int type = in.getIntExtra("type", Scheduler.TYPE_BEFORE);
            long at = in.getLongExtra("at", System.currentTimeMillis());
            // After snoozing a pre-prayer reminder past the prayer time, show the "time for" alert instead.
            if (type == Scheduler.TYPE_BEFORE && System.currentTimeMillis() + 600000L >= at) type = Scheduler.TYPE_AT;
            Scheduler.snooze(c, idx, type, at, dayKey, 10);
        }
    }
}
