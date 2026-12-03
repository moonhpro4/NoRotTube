package com.liskovsoft.smartyoutubetv2.common.norot;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Saves the last crash so it can be read on the parent dashboard (Settings > Last crash report). */
public final class CrashLog {
    private CrashLog() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("norot_crash", Context.MODE_PRIVATE);
    }

    public static void install(final Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    String text = sw.toString();
                    if (text.length() > 6000) text = text.substring(0, 6000);
                    String when = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
                    prefs(app).edit().putString("text", "Thread: " + t.getName() + "\n" + text)
                            .putString("time", when).putBoolean("shown", false).commit();
                } catch (Throwable ignored) {
                }
                if (previous != null) previous.uncaughtException(t, e);
            }
        });

        SharedPreferences p = prefs(app);
        if (p.getString("text", null) != null && !p.getBoolean("shown", true)) {
            p.edit().putBoolean("shown", true).apply();
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    Toast.makeText(app, "The app crashed last time. A parent can read the report on the dashboard (Settings).", Toast.LENGTH_LONG).show();
                }
            }, 3000);
        }
    }

    public static String text(Context c) { return prefs(c).getString("text", ""); }
    public static String time(Context c) { return prefs(c).getString("time", ""); }
    public static void clear(Context c) { prefs(c).edit().clear().apply(); }
}
