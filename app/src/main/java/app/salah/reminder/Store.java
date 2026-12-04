package app.salah.reminder;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.Locale;

/** Settings and the prayed log, kept in SharedPreferences on the phone. */
public final class Store {
    private final SharedPreferences p;

    public Store(Context c) {
        p = c.getSharedPreferences("salah", Context.MODE_PRIVATE);
    }

    // Location (default: Sydney)
    public double lat() { return Double.longBitsToDouble(p.getLong("lat", Double.doubleToLongBits(-33.8688))); }
    public double lng() { return Double.longBitsToDouble(p.getLong("lng", Double.doubleToLongBits(151.2093))); }
    public String place() { return p.getString("place", "Sydney"); }
    public void setLocation(double lat, double lng, String place) {
        p.edit().putLong("lat", Double.doubleToLongBits(lat)).putLong("lng", Double.doubleToLongBits(lng))
                .putString("place", place).apply();
    }

    /** Minutes before the prayer time to send the reminder. 0 = off. */
    public int lead() { return p.getInt("lead", 15); }
    public void setLead(int m) { p.edit().putInt("lead", m).apply(); }

    /** Also notify at the prayer time itself. */
    public boolean atTime() { return p.getBoolean("atTime", true); }
    public void setAtTime(boolean b) { p.edit().putBoolean("atTime", b).apply(); }

    /** Minutes after the prayer time to nudge if it hasn't been ticked off. 0 = off. */
    public int nudge() { return p.getInt("nudge", 30); }
    public void setNudge(int m) { p.edit().putInt("nudge", m).apply(); }

    /** Per-prayer reminders on/off, index into PrayerTimes.NAMES. */
    public boolean enabled(int idx) { return p.getBoolean("en" + idx, true); }
    public void setEnabled(int idx, boolean b) { p.edit().putBoolean("en" + idx, b).apply(); }

    // Prayed log: bitmask per day, bit = index into NAMES.
    public static String key(Calendar c) {
        return String.format(Locale.US, "d%04d%02d%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }
    public int doneMask(Calendar day) { return p.getInt(key(day), 0); }
    public boolean isDone(Calendar day, int idx) { return (doneMask(day) & (1 << idx)) != 0; }
    public void setDone(Calendar day, int idx, boolean done) {
        int m = doneMask(day);
        m = done ? (m | (1 << idx)) : (m & ~(1 << idx));
        p.edit().putInt(key(day), m).apply();
    }
    public int doneCount(Calendar day) {
        int n = 0;
        for (int i : PrayerTimes.PRAYERS) if (isDone(day, i)) n++;
        return n;
    }

    /** Days in a row with all five ticked. Today counts once it's complete; an incomplete today doesn't break it. */
    public int streak() {
        Calendar c = Calendar.getInstance();
        int s = 0;
        if (doneCount(c) == 5) s++;
        for (int i = 0; i < 3650; i++) {
            c.add(Calendar.DAY_OF_MONTH, -1);
            if (doneCount(c) == 5) s++; else break;
        }
        return s;
    }
}
