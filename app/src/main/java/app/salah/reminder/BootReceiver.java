package app.salah.reminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-creates alarms after a reboot, app update, or clock/time-zone change. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent in) {
        Scheduler.scheduleAll(c);
    }
}
