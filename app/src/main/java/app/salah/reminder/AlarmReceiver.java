package app.salah.reminder;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;

/** Fires for each scheduled alert, shows the notification, and keeps the schedule rolling forward. */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent in) {
        int idx = in.getIntExtra("idx", 0);
        int type = in.getIntExtra("type", Scheduler.TYPE_BEFORE);
        long at = in.getLongExtra("at", System.currentTimeMillis());
        String dayKey = in.getStringExtra("day");
        Store s = new Store(c);
        Calendar day = dayFromKey(dayKey);

        boolean done = day != null && s.isDone(day, idx);
        if (!done) show(c, idx, type, at, dayKey);

        if (!in.getBooleanExtra("snoozed", false)) Scheduler.scheduleAll(c);
    }

    static void show(Context c, int idx, int type, long at, String dayKey) {
        Scheduler.ensureChannel(c);
        String name = PrayerTimes.NAMES[idx];
        String time = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(at));
        long mins = Math.max(1, Math.round((at - System.currentTimeMillis()) / 60000.0));
        long ago = Math.max(1, Math.round((System.currentTimeMillis() - at) / 60000.0));

        String title, text;
        if (type == Scheduler.TYPE_BEFORE) {
            title = name + " in " + mins + " min";
            text = name + " is at " + time + ". Time to make wudu and get ready.";
        } else if (type == Scheduler.TYPE_AT) {
            title = "It's time for " + name;
            text = name + " has come in (" + time + "). Tick it off once you've prayed.";
        } else {
            title = "Have you prayed " + name + "?";
            text = name + " came in " + ago + " min ago. Pray now, then tick it off.";
        }

        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(c, 500 + idx, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(c, Scheduler.CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(Color.parseColor("#0E5A4A"))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openPi)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setWhen(at);

        if (type != Scheduler.TYPE_BEFORE) {
            b.addAction(new Notification.Action.Builder(null, "Prayed ✓", action(c, ActionReceiver.ACTION_DONE, idx, type, at, dayKey, 600)).build());
        }
        b.addAction(new Notification.Action.Builder(null, "Snooze 10 min", action(c, ActionReceiver.ACTION_SNOOZE, idx, type, at, dayKey, 700)).build());

        c.getSystemService(NotificationManager.class).notify(100 + idx, b.build());
    }

    private static PendingIntent action(Context c, String act, int idx, int type, long at, String dayKey, int base) {
        Intent i = new Intent(c, ActionReceiver.class).setAction(act);
        i.putExtra("idx", idx);
        i.putExtra("type", type);
        i.putExtra("at", at);
        i.putExtra("day", dayKey);
        return PendingIntent.getBroadcast(c, base + idx, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Calendar dayFromKey(String k) {
        if (k == null || k.length() != 9) return null;
        try {
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(Integer.parseInt(k.substring(1, 5)), Integer.parseInt(k.substring(5, 7)) - 1, Integer.parseInt(k.substring(7, 9)));
            return c;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
