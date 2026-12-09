package net.streamnova.tv;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.util.Map;

/** Account-scoped reminders while StreamNova is in the foreground. */
final class GuideReminders {
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static SharedPreferences reminders;
    private static Context app;
    private static boolean visible;
    private static final Runnable check = GuideReminders::schedule;

    static void activate(Activity owner, String account) {
        app = owner.getApplicationContext();
        reminders = app.getSharedPreferences("guide_reminders_" + account, Context.MODE_PRIVATE);
        resume();
    }

    static void resume() {
        visible = true;
        schedule();
    }

    static void pause() {
        visible = false;
        handler.removeCallbacks(check);
    }

    static void stop() {
        pause();
        reminders = null;
    }

    static boolean has(String key) {
        return reminders != null && reminders.contains(key);
    }

    static void toggle(String key, String message) {
        if (reminders == null) return;
        boolean removing = has(key);
        if (removing) reminders.edit().remove(key).apply();
        else reminders.edit().putString(key, message).apply();
        Toast.makeText(app, removing ? "Reminder removed" : "Reminder saved for when StreamNova is open", Toast.LENGTH_SHORT).show();
        schedule();
    }

    private static void schedule() {
        handler.removeCallbacks(check);
        if (reminders == null || !visible) return;
        long now = System.currentTimeMillis();
        long next = Long.MAX_VALUE;
        for (Map.Entry<String, ?> item : reminders.getAll().entrySet()) {
            String key = item.getKey();
            long start = Long.parseLong(key.substring(0, key.indexOf('/')));
            if (start > now) {
                next = Math.min(next, start);
                continue;
            }
            if (now - start < 300000)
                Toast.makeText(app, "Starting now • " + item.getValue(), Toast.LENGTH_LONG).show();
            reminders.edit().remove(key).apply();
        }
        if (next != Long.MAX_VALUE) handler.postDelayed(check, Math.min(next - now, 60000));
    }
}
