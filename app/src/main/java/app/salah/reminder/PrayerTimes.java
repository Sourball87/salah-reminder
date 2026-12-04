package app.salah.reminder;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Prayer time calculation (PrayTimes.org algorithm).
 * Method: Egyptian General Authority of Survey — Fajr 19.5°, Isha 17.5°, Asr standard (shadow = 1).
 */
public final class PrayerTimes {
    public static final String[] NAMES = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
    /** Indexes into NAMES for the five prayers (Sunrise excluded). */
    public static final int[] PRAYERS = {0, 2, 3, 4, 5};

    private static final double FAJR_ANGLE = 19.5;
    private static final double ISHA_ANGLE = 17.5;
    private static final double RISE_SET_ANGLE = 0.833;

    private PrayerTimes() {}

    /** Returns epoch millis for Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha on the given local date. */
    public static long[] forDate(int year, int month, int day, double lat, double lng) {
        double jd = julian(year, month, day) - lng / (15.0 * 24.0);
        double[] t = {5, 6, 12, 13, 18, 18};
        double[] p = new double[6];
        for (int i = 0; i < 6; i++) p[i] = t[i] / 24.0;

        double fajr = sunAngleTime(jd, FAJR_ANGLE, p[0], true, lat);
        double sunrise = sunAngleTime(jd, RISE_SET_ANGLE, p[1], true, lat);
        double dhuhr = midDay(jd, p[2]);
        double asr = asrTime(jd, 1, p[3], lat);
        double maghrib = sunAngleTime(jd, RISE_SET_ANGLE, p[4], false, lat);
        double isha = sunAngleTime(jd, ISHA_ANGLE, p[5], false, lat);
        double[] hours = {fajr, sunrise, dhuhr, asr, maghrib, isha};

        // Hours above are local solar; convert to UTC hours, then to epoch millis.
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(year, month - 1, day, 0, 0, 0);
        long base = utc.getTimeInMillis();
        long[] out = new long[6];
        for (int i = 0; i < 6; i++) {
            double h = hours[i] - lng / 15.0;
            long ms = base + Math.round(h * 3600000.0);
            out[i] = (ms / 60000L) * 60000L + (ms % 60000L >= 30000L ? 60000L : 0L); // round to minute
        }
        return out;
    }

    private static double julian(int year, int month, int day) {
        if (month <= 2) { year -= 1; month += 12; }
        double a = Math.floor(year / 100.0);
        double b = 2 - a + Math.floor(a / 4.0);
        return Math.floor(365.25 * (year + 4716)) + Math.floor(30.6001 * (month + 1)) + day + b - 1524.5;
    }

    private static double[] sunPosition(double jd) {
        double d = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * d);
        double q = fixAngle(280.459 + 0.98564736 * d);
        double l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g));
        double e = 23.439 - 0.00000036 * d;
        double ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0;
        double eqt = q / 15.0 - fixHour(ra);
        double decl = darcsin(dsin(e) * dsin(l));
        return new double[]{decl, eqt};
    }

    private static double midDay(double jd, double t) {
        double eqt = sunPosition(jd + t)[1];
        return fixHour(12 - eqt);
    }

    private static double sunAngleTime(double jd, double angle, double t, boolean ccw, double lat) {
        double decl = sunPosition(jd + t)[0];
        double noon = midDay(jd, t);
        double x = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat));
        x = Math.max(-1, Math.min(1, x));
        double tt = darccos(x) / 15.0;
        return noon + (ccw ? -tt : tt);
    }

    private static double asrTime(double jd, double factor, double t, double lat) {
        double decl = sunPosition(jd + t)[0];
        double angle = -darccot(factor + dtan(Math.abs(lat - decl)));
        return sunAngleTime(jd, angle, t, false, lat);
    }

    private static double dsin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double dcos(double d) { return Math.cos(Math.toRadians(d)); }
    private static double dtan(double d) { return Math.tan(Math.toRadians(d)); }
    private static double darcsin(double x) { return Math.toDegrees(Math.asin(x)); }
    private static double darccos(double x) { return Math.toDegrees(Math.acos(x)); }
    private static double darctan2(double y, double x) { return Math.toDegrees(Math.atan2(y, x)); }
    private static double darccot(double x) { return Math.toDegrees(Math.atan(1 / x)); }
    private static double fixAngle(double a) { a = a - 360.0 * Math.floor(a / 360.0); return a < 0 ? a + 360 : a; }
    private static double fixHour(double a) { a = a - 24.0 * Math.floor(a / 24.0); return a < 0 ? a + 24 : a; }
}
