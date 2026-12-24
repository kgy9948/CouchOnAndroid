package com.namulabs.playnow;

import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.limelight.R;

/**
 * Reopen after updating (Java version of NowKit/Android/AfterUpdate.kt).
 * Android closes an app that updates itself. When the new version is in place we open it again,
 * or show a notification when Android does not allow that from the background.
 */
public final class AfterUpdate {
    private static final int NOTE = 7301;
    private AfterUpdate() {}
    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("after_update", Context.MODE_PRIVATE); }

    public static boolean on(Context c) { return sp(c).getBoolean("on", true); }
    public static void setOn(Context c, boolean v) { sp(c).edit().putBoolean("on", v).apply(); }

    /** Call right before our own APK goes to the installer. */
    public static void mark(Context c) { sp(c).edit().putLong("at", System.currentTimeMillis()).putInt("from", code(c)).commit(); }

    /** Call when the update button is pressed: asks for notifications once (Android 13+). The update goes on either way. */
    public static void ask(Activity a) {
        if (Build.VERSION.SDK_INT < 33 || !on(a) || sp(a).getBoolean("asked", false)
                || a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED) return;
        sp(a).edit().putBoolean("asked", true).apply();
        try { a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, NOTE); } catch (Exception ignored) {}
    }

    /** Call in the first screen's onCreate. */
    public static void seen(Context c) { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTE); }

    @SuppressWarnings("deprecation")
    private static int code(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    private static void replaced(Context c, Runnable end) {
        SharedPreferences p = sp(c);
        long at = p.getLong("at", 0), age = System.currentTimeMillis() - at; int from = p.getInt("from", 0);
        p.edit().remove("at").remove("from").commit();
        // only an update we started ourselves: a launcher or store opens the app on its own
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (!on(c) || age < 0 || age > 30 * 60_000L || from == code(c) || open == null) { end.run(); return; }
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // a blocked start gives no error, so look whether a screen really came up
        boolean[] shown = {false}; Application app = (Application) c.getApplicationContext();
        Application.ActivityLifecycleCallbacks watch = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle s) { shown[0] = true; }
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle s) {}
            @Override public void onActivityDestroyed(Activity a) {}
        };
        app.registerActivityLifecycleCallbacks(watch);
        try { c.startActivity(open); } catch (Exception ignored) {}
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            app.unregisterActivityLifecycleCallbacks(watch);
            if (!shown[0]) try { note(Lang.wrap(c), open); } catch (Exception ignored) {}
            end.run();
        }, 2500);
    }

    @SuppressWarnings("deprecation")
    private static void note(Context c, Intent open) {
        NotificationManager n = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        PendingIntent go = PendingIntent.getActivity(c, NOTE, open, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("after_update", c.getString(R.string.pn_upd_title), NotificationManager.IMPORTANCE_DEFAULT);
            ch.setSound(null, null); n.createNotificationChannel(ch);
            b = new Notification.Builder(c, "after_update");
        } else b = new Notification.Builder(c);
        n.notify(NOTE, b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(c.getString(R.string.pn_upd_done, c.getApplicationInfo().loadLabel(c.getPackageManager())))
                .setContentText(c.getString(R.string.pn_upd_tap)).setContentIntent(go).setAutoCancel(true).build());
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
            PendingResult r = goAsync();
            replaced(c, r::finish);
        }
    }
}
