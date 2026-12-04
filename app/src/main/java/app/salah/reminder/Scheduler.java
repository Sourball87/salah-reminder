package app.salah.reminder;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

import java.util.Calendar;

/** Schedules exact alarms for reminders, prayer-time alerts and nudges over the next few days. */
public final class Scheduler {
    public static final int TYPE_BEFORE = 0, TYPE_AT = 1, TYPE_NUDGE = 2;
    public static final String CHANNEL = "prayer_alerts";

    private Scheduler() {}

    public static long[] timesFor(Store s, Calendar day) {
        return PrayerTimes.forDate(day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1,
                day.get(Calendar.DAY_OF_MONTH), s.lat(), s.lng());
    }

    private static int code(Calendar day, int idx, int type) {
        return ((day.get(Calendar.YEAR) % 10) * 400 + day.get(Calendar.DAY_OF_YEAR)) * 30 + idx * 3 + type;
    }

    private static PendingIntent pi(Context c, Calendar day, int idx, int type, long prayerAt) {
        Intent i = new Intent(c, AlarmReceiver.class);
        i.putExtra("idx", idx);
        i.putExtra("type", type);
        i.putExtra("at", prayerAt);
        i.putExtra("day", Store.key(day));
        return PendingIntent.getBroadcast(c, code(day, idx, type), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Cancel and re-create every alarm from yesterday through two days ahead. */
    public static void scheduleAll(Context c) {
        ensureChannel(c);
        Store s = new Store(c);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        long now = System.currentTimeMillis();
        for (int d = -1; d <= 2; d++) {
            Calendar day = Calendar.getInstance();
            day.add(Calendar.DAY_OF_MONTH, d);
            long[] t = timesFor(s, day);
            for (int idx : PrayerTimes.PRAYERS) {
                for (int type = 0; type < 3; type++) am.cancel(pi(c, day, idx, type, t[idx]));
                if (d < 0 || !s.enabled(idx)) continue;
                long at = t[idx];
                if (s.lead() > 0) set(c, am, at - s.lead() * 60000L, pi(c, day, idx, TYPE_BEFORE, at), now);
                if (s.atTime()) set(c, am, at, pi(c, day, idx, TYPE_AT, at), now);
                if (s.nudge() > 0) set(c, am, at + s.nudge() * 60000L, pi(c, day, idx, TYPE_NUDGE, at), now);
            }
        }
    }

    /** One-off snooze for a prayer, re-shows the same alert later. */
    public static void snooze(Context c, int idx, int type, long prayerAt, String dayKey, int minutes) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(c, AlarmReceiver.class);
        i.putExtra("idx", idx);
        i.putExtra("type", type);
        i.putExtra("at", prayerAt);
        i.putExtra("day", dayKey);
        i.putExtra("snoozed", true);
        PendingIntent p = PendingIntent.getBroadcast(c, 900000 + idx, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        set(c, am, System.currentTimeMillis() + minutes * 60000L, p, 0);
    }

    private static void set(Context c, AlarmManager am, long when, PendingIntent p, long now) {
        if (when <= now) return;
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        }
    }

    public static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Prayer reminders", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Reminders before each prayer, at prayer time, and a nudge if not ticked off");
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 400, 200, 400});
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build());
        ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }
}
