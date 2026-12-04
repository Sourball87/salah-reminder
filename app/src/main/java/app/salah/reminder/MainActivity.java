package app.salah.reminder;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#F4F1EA");
    private static final int INK = Color.parseColor("#1C2420");
    private static final int MUTED = Color.parseColor("#6B736E");
    private static final int GREEN = Color.parseColor("#0E5A4A");
    private static final int GREEN_SOFT = Color.parseColor("#DCEBE5");
    private static final int GOLD = Color.parseColor("#C9A227");
    private static final int AMBER = Color.parseColor("#B5651D");
    private static final int CARD = Color.WHITE;
    private static final int LINE = Color.parseColor("#E3DED3");

    private Store store;
    private LinearLayout root;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { render(); handler.postDelayed(this, 30000); }
    };
    private LocationManager lm;
    private LocationListener pendingListener;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        getWindow().setStatusBarColor(GREEN);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(32));
        sv.addView(root);
        setContentView(sv);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Scheduler.scheduleAll(this);
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == 2 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) locate();
        else render();
    }

    // ---------- UI ----------

    private void render() {
        root.removeAllViews();
        Calendar today = Calendar.getInstance();
        long[] t = Scheduler.timesFor(store, today);
        long now = System.currentTimeMillis();

        // Find the next prayer (today or tomorrow's Fajr)
        int nextIdx = -1;
        long nextAt = 0;
        for (int i : PrayerTimes.PRAYERS) if (t[i] > now) { nextIdx = i; nextAt = t[i]; break; }
        if (nextIdx < 0) {
            Calendar tm = Calendar.getInstance();
            tm.add(Calendar.DAY_OF_MONTH, 1);
            nextIdx = 0;
            nextAt = Scheduler.timesFor(store, tm)[0];
        }
        renderHero(nextIdx, nextAt, now);
        renderWarnings();
        renderToday(today, t, now, nextIdx);
        renderWeek();
        renderSettings();
    }

    private void renderHero(int idx, long at, long now) {
        LinearLayout hero = card(GREEN);
        hero.addView(text("Next prayer", 14, Color.parseColor("#BFE0D5"), false));
        hero.addView(text(PrayerTimes.NAMES[idx] + "  " + fmt(at), 34, Color.WHITE, true));
        long mins = Math.max(0, (at - now + 59999) / 60000);
        String in = mins >= 60 ? (mins / 60) + "h " + (mins % 60) + "m" : mins + " min";
        TextView tv = text("in " + in, 20, GOLD, true);
        tv.setPadding(0, dp(2), 0, dp(10));
        hero.addView(tv);
        String reminder = store.lead() > 0 ? "Reminder " + store.lead() + " min before" : "Reminder before prayer is off";
        hero.addView(text(store.place() + "  ·  " + new SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(new Date()) + "  ·  " + reminder,
                13, Color.parseColor("#BFE0D5"), false));
        root.addView(hero);
    }

    private void renderWarnings() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) {
            warning("Notifications are off, so reminders can't reach you.", "Turn on", v -> {
                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                startActivity(i);
            });
        }
        AlarmManager am = getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            warning("Exact alarms aren't allowed, so reminders may arrive late.", "Allow", v ->
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            warning("Your phone may put this app to sleep and drop reminders. Let it run in the background.", "Allow", v -> {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
            });
        }
    }

    private void warning(String msg, String btn, View.OnClickListener l) {
        LinearLayout w = card(Color.parseColor("#FFF1DE"));
        w.setOrientation(LinearLayout.HORIZONTAL);
        w.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = text(msg, 14, Color.parseColor("#6A3B0C"), false);
        w.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button b = button(btn, true);
        b.setOnClickListener(l);
        w.addView(b);
        root.addView(w);
    }

    private void renderToday(Calendar today, long[] t, long now, int nextIdx) {
        root.addView(heading("Today"));
        LinearLayout c = card(CARD);
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            boolean isPrayer = i != 1;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(52));
            if (i > 0) row.setBackground(topLine());

            boolean done = isPrayer && store.isDone(today, i);
            boolean passed = t[i] <= now;
            boolean missed = isPrayer && passed && !done;
            boolean next = i == nextIdx && t[i] > now;

            TextView name = text(PrayerTimes.NAMES[i], 18, isPrayer ? INK : MUTED, isPrayer);
            if (next) name.setTextColor(GREEN);
            LinearLayout nameCol = new LinearLayout(this);
            nameCol.setOrientation(LinearLayout.VERTICAL);
            nameCol.addView(name);
            String sub = null;
            if (done) sub = "Prayed";
            else if (missed) sub = "Not ticked yet";
            else if (next) sub = "Next";
            if (sub != null) nameCol.addView(text(sub, 12, done ? GREEN : missed ? AMBER : GREEN, false));
            row.addView(nameCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            TextView time = text(fmt(t[i]), 18, isPrayer ? INK : MUTED, next);
            time.setPadding(dp(8), 0, dp(8), 0);
            row.addView(time);

            if (isPrayer) {
                CheckBox cb = new CheckBox(this);
                cb.setChecked(done);
                cb.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
                cb.setScaleX(1.25f);
                cb.setScaleY(1.25f);
                cb.setOnCheckedChangeListener((v, checked) -> {
                    store.setDone(Calendar.getInstance(), idx, checked);
                    if (checked) getSystemService(NotificationManager.class).cancel(100 + idx);
                    handler.post(this::render);
                });
                row.addView(cb);
            } else {
                View spacer = new View(this);
                row.addView(spacer, new LinearLayout.LayoutParams(dp(40), 1));
            }
            c.addView(row);
        }
        root.addView(c);
    }

    private void renderWeek() {
        root.addView(heading("Accountability"));
        LinearLayout c = card(CARD);
        int streak = store.streak();
        c.addView(text(streak == 0 ? "No full days in a row yet. Start today." :
                streak + (streak == 1 ? " day" : " days") + " in a row with all five prayers", 17, INK, true));

        LinearLayout week = new LinearLayout(this);
        week.setOrientation(LinearLayout.HORIZONTAL);
        week.setPadding(0, dp(12), 0, 0);
        SimpleDateFormat dn = new SimpleDateFormat("EEE", Locale.getDefault());
        int total = 0;
        for (int d = 6; d >= 0; d--) {
            Calendar day = Calendar.getInstance();
            day.add(Calendar.DAY_OF_MONTH, -d);
            int n = store.doneCount(day);
            total += n;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, dp(8), 0, dp(8));
            int fill = n == 5 ? GREEN : n == 0 ? Color.parseColor("#EFEBE2") : GREEN_SOFT;
            cell.setBackground(round(fill, 10));
            cell.addView(text(dn.format(day.getTime()), 12, n == 5 ? Color.WHITE : MUTED, false));
            cell.addView(text(n + "/5", 15, n == 5 ? Color.WHITE : INK, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            week.addView(cell, lp);
        }
        c.addView(week);
        TextView sum = text(total + " of 35 prayers ticked in the last 7 days", 13, MUTED, false);
        sum.setPadding(0, dp(10), 0, 0);
        c.addView(sum);
        root.addView(c);
    }

    private void renderSettings() {
        root.addView(heading("Reminders"));
        LinearLayout c = card(CARD);

        c.addView(label("Remind me before each prayer"));
        int[] leads = {0, 5, 10, 15, 20, 30, 45, 60};
        c.addView(chips(leads, store.lead(), "Off", v -> { store.setLead(v); changed(); }));
        LinearLayout custom = new LinearLayout(this);
        custom.setGravity(Gravity.CENTER_VERTICAL);
        custom.setPadding(0, dp(6), 0, dp(4));
        custom.addView(text("Or set your own: ", 14, MUTED, false));
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setHint("min");
        et.setTextSize(16);
        et.setMinWidth(dp(72));
        custom.addView(et);
        Button set = button("Set", false);
        set.setOnClickListener(v -> {
            try {
                int m = Integer.parseInt(et.getText().toString().trim());
                if (m < 0 || m > 180) throw new NumberFormatException();
                store.setLead(m);
                changed();
            } catch (NumberFormatException e) {
                toast("Enter minutes between 0 and 180");
            }
        });
        custom.addView(set);
        c.addView(custom);

        Switch at = sw("Alert when the prayer time comes in", store.atTime());
        at.setOnCheckedChangeListener((v, b) -> { store.setAtTime(b); changed(); });
        c.addView(at);

        c.addView(label("Nudge me if I haven't ticked it off after"));
        int[] nudges = {0, 15, 30, 45, 60, 90};
        c.addView(chips(nudges, store.nudge(), "Off", v -> { store.setNudge(v); changed(); }));

        c.addView(label("Remind me for"));
        for (int i : PrayerTimes.PRAYERS) {
            final int idx = i;
            Switch s = sw(PrayerTimes.NAMES[i], store.enabled(i));
            s.setOnCheckedChangeListener((v, b) -> { store.setEnabled(idx, b); changed(); });
            c.addView(s);
        }

        Button test = button("Send a test reminder", false);
        test.setOnClickListener(v -> {
            Calendar now = Calendar.getInstance();
            AlarmReceiver.show(this, 4, Scheduler.TYPE_BEFORE, System.currentTimeMillis() + store.lead() * 60000L, Store.key(now));
            toast("Sent. If nothing showed up, check the banners at the top.");
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(12);
        c.addView(test, tlp);
        root.addView(c);

        // Location
        root.addView(heading("Location"));
        LinearLayout lc = card(CARD);
        lc.addView(text(store.place(), 17, INK, true));
        lc.addView(text(String.format(Locale.US, "%.4f, %.4f", store.lat(), store.lng()), 13, MUTED, false));
        Button gps = button("Use my current location", true);
        gps.setOnClickListener(v -> locate());
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(10);
        lc.addView(gps, glp);

        LinearLayout manual = new LinearLayout(this);
        manual.setGravity(Gravity.CENTER_VERTICAL);
        manual.setPadding(0, dp(8), 0, 0);
        EditText la = coordField("Latitude");
        EditText lo = coordField("Longitude");
        manual.addView(la, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        manual.addView(lo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button save = button("Save", false);
        save.setOnClickListener(v -> {
            try {
                double a = Double.parseDouble(la.getText().toString().trim());
                double o = Double.parseDouble(lo.getText().toString().trim());
                if (Math.abs(a) > 66 || Math.abs(o) > 180) throw new NumberFormatException();
                store.setLocation(a, o, "Custom location");
                changed();
            } catch (NumberFormatException e) {
                toast("Enter a valid latitude and longitude");
            }
        });
        manual.addView(save);
        lc.addView(manual);
        root.addView(lc);

        TextView foot = text("Times use the Egyptian General Authority of Survey method (Fajr 19.5°, Isha 17.5°) with standard Asr. "
                + "If your masjid's timetable differs by a minute or two, follow the masjid.", 12, MUTED, false);
        foot.setPadding(dp(4), dp(14), dp(4), 0);
        root.addView(foot);
    }

    private void changed() {
        Scheduler.scheduleAll(this);
        render();
    }

    // ---------- Location ----------

    private void locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 2);
            return;
        }
        lm = getSystemService(LocationManager.class);
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) { }
        if (best != null && System.currentTimeMillis() - best.getTime() < 6L * 3600000L) {
            applyLocation(best);
            return;
        }
        String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (provider == null) {
            if (best != null) applyLocation(best);
            else toast("Turn on location in your phone settings, or enter it below");
            return;
        }
        toast("Finding your location…");
        final Location fallback = best;
        pendingListener = new LocationListener() {
            @Override public void onLocationChanged(Location l) { stopListening(); applyLocation(l); }
            @Override public void onStatusChanged(String p, int s, Bundle e) { }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
        };
        try {
            lm.requestLocationUpdates(provider, 0, 0, pendingListener, Looper.getMainLooper());
        } catch (SecurityException e) {
            return;
        }
        handler.postDelayed(() -> {
            if (pendingListener != null) {
                stopListening();
                if (fallback != null) applyLocation(fallback);
                else toast("Couldn't get a location fix. Try again outside, or enter it below.");
            }
        }, 20000);
    }

    private void stopListening() {
        if (lm != null && pendingListener != null) lm.removeUpdates(pendingListener);
        pendingListener = null;
    }

    private void applyLocation(Location l) {
        final double a = l.getLatitude(), o = l.getLongitude();
        store.setLocation(a, o, "Current location");
        changed();
        new Thread(() -> {
            try {
                List<Address> r = new Geocoder(this, Locale.getDefault()).getFromLocation(a, o, 1);
                if (r != null && !r.isEmpty()) {
                    Address ad = r.get(0);
                    String name = ad.getLocality() != null ? ad.getLocality() : ad.getSubAdminArea() != null ? ad.getSubAdminArea() : ad.getAdminArea();
                    if (name != null) {
                        store.setLocation(a, o, name);
                        runOnUiThread(this::render);
                    }
                }
            } catch (Exception ignored) { }
        }).start();
    }

    // ---------- helpers ----------

    private String fmt(long ms) {
        return DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(ms));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private TextView heading(String s) {
        TextView t = text(s, 15, MUTED, true);
        t.setPadding(dp(4), dp(18), 0, dp(8));
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 15, INK, true);
        t.setPadding(0, dp(12), 0, dp(8));
        return t;
    }

    private LinearLayout card(int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(color, 16));
        c.setElevation(color == CARD ? dp(1) : 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private android.graphics.drawable.Drawable topLine() {
        GradientDrawable line = new GradientDrawable();
        line.setColor(LINE);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{line, round(CARD, 0)});
        ld.setLayerInset(1, 0, 1, 0, 0);
        return ld;
    }

    private Button button(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(primary ? Color.WHITE : GREEN);
        GradientDrawable g = round(primary ? GREEN : Color.WHITE, 12);
        if (!primary) g.setStroke(dp(1), GREEN);
        b.setBackground(g);
        b.setMinHeight(dp(44));
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setStateListAnimator(null);
        return b;
    }

    private Switch sw(String s, boolean on) {
        Switch w = new Switch(this);
        w.setText(s);
        w.setTextSize(16);
        w.setTextColor(INK);
        w.setChecked(on);
        w.setMinHeight(dp(48));
        w.setThumbTintList(android.content.res.ColorStateList.valueOf(GREEN));
        return w;
    }

    private EditText coordField(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(15);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return e;
    }

    interface IntPick { void pick(int v); }

    private View chips(int[] values, int selected, String zeroLabel, IntPick pick) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        boolean matched = false;
        for (int v : values) if (v == selected) matched = true;
        for (int v : values) {
            boolean on = v == selected;
            TextView chip = text(v == 0 ? zeroLabel : v + " min", 15, on ? Color.WHITE : INK, on);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(40));
            chip.setPadding(dp(14), 0, dp(14), 0);
            GradientDrawable g = round(on ? GREEN : Color.WHITE, 20);
            if (!on) g.setStroke(dp(1), LINE);
            chip.setBackground(g);
            chip.setOnClickListener(x -> pick.pick(v));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            row.addView(chip, lp);
        }
        if (!matched) {
            TextView chip = text(selected + " min", 15, Color.WHITE, true);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(40));
            chip.setPadding(dp(14), 0, dp(14), 0);
            chip.setBackground(round(GREEN, 20));
            row.addView(chip);
        }
        hs.addView(row);
        return hs;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
