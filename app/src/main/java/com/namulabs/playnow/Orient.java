package com.namulabs.playnow;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.os.Build;
import android.provider.Settings;
import android.view.Display;
import android.view.Surface;

/**
 * Screen orientation of the launcher.
 * Soft choices (auto, sensor portrait/landscape, free, locked) only ask the system. Forced choices
 * (landscape, landscape 180°, portrait, portrait 180°) also lock the system rotation while PlayNow is in front —
 * large-screen Android (12L+ tablets, foldables) may ignore an app's request and letterbox it, but follows the
 * system rotation. The user's own rotation setting is restored when PlayNow leaves the front.
 */
public final class Orient {
    private Orient() {}

    public static final String AUTO = "auto", PORTRAIT = "portrait", LANDSCAPE = "landscape", FREE = "free", LOCKED = "locked",
            LAND_0 = "land0", LAND_180 = "land180", PORT_0 = "port0", PORT_180 = "port180";

    public static boolean forced(String v) { return LAND_0.equals(v) || LAND_180.equals(v) || PORT_0.equals(v) || PORT_180.equals(v); }

    /** The activity's requested orientation for a choice. */
    public static int request(String v) {
        switch (v) {
            case PORTRAIT: return ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
            case LANDSCAPE: return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            case FREE: return ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR;
            case LOCKED: return ActivityInfo.SCREEN_ORIENTATION_LOCKED;
            case LAND_0: return ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            case LAND_180: return ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
            case PORT_0: return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
            case PORT_180: return ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT;
            default: return ActivityInfo.SCREEN_ORIENTATION_USER;   // follows the device's rotation lock
        }
    }

    /** Surface rotation that shows the choice on this display (natural portrait or natural landscape devices). */
    static int rotation(Activity a, String v) {
        Display d = a.getWindowManager().getDefaultDisplay();
        android.graphics.Point p = new android.graphics.Point();
        d.getRealSize(p);
        int r = d.getRotation();
        boolean sideways = r == Surface.ROTATION_90 || r == Surface.ROTATION_270;
        boolean naturalLandscape = sideways ? p.y > p.x : p.x > p.y;
        if (naturalLandscape) {
            switch (v) {
                case LAND_0: return Surface.ROTATION_0;
                case LAND_180: return Surface.ROTATION_180;
                case PORT_0: return Surface.ROTATION_270;
                default: return Surface.ROTATION_90;   // PORT_180
            }
        }
        switch (v) {
            case PORT_0: return Surface.ROTATION_0;
            case PORT_180: return Surface.ROTATION_180;
            case LAND_0: return Surface.ROTATION_90;
            default: return Surface.ROTATION_270;      // LAND_180
        }
    }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("playnow_orient", Context.MODE_PRIVATE); }

    /** PlayNow in front with a forced choice: save the user's rotation once, then lock the system rotation. */
    public static void enter(Activity a, String v) {
        if (!forced(v)) { leave(a); return; }
        if (!Permissions.canWriteSettings(a)) return;   // only the activity request then (may be ignored on tablets)
        ContentResolver cr = a.getContentResolver();
        try {
            SharedPreferences s = sp(a);
            if (!s.getBoolean("saved", false)) {
                s.edit().putBoolean("saved", true)
                        .putInt("accel", Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 1))
                        .putInt("user", Settings.System.getInt(cr, Settings.System.USER_ROTATION, 0)).apply();
            }
            // write only when different: some devices re-apply the display setup on every write
            if (Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 1) != 0) Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0);
            int r = rotation(a, v);
            if (Settings.System.getInt(cr, Settings.System.USER_ROTATION, -1) != r) Settings.System.putInt(cr, Settings.System.USER_ROTATION, r);
        } catch (Exception e) {
            android.util.Log.w("PlayNow", "forced orientation: " + e);
        }
    }

    // PlayNow's own screens showing now (home, settings): moving between them keeps the forced rotation,
    // so the screen does not rotate back and forth (on external monitors and dual-screen devices each
    // rotation blanks the screens for a moment).
    private static int own;
    private static final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());

    /** One of PlayNow's screens came to the front: keep (or apply) the home's forced rotation. */
    public static void ownResumed(Activity a, String v) {
        own++;
        h.removeCallbacksAndMessages(null);
        if (forced(v)) enter(a, v);
    }

    /** One of PlayNow's screens left the front: if none comes back soon, the user went to another app → give their rotation back. */
    public static void ownPaused(Activity a) {
        own = Math.max(0, own - 1);
        Context app = a.getApplicationContext();
        h.removeCallbacksAndMessages(null);
        h.postDelayed(() -> { if (own == 0) leave(app); }, 700);
    }

    /** PlayNow leaves the front (or the choice is not forced): put the user's rotation setting back. */
    public static void leave(Context c) {
        SharedPreferences s = sp(c);
        if (!s.getBoolean("saved", false)) return;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.System.canWrite(c)) return;
        try {
            ContentResolver cr = c.getContentResolver();
            if (Settings.System.getInt(cr, Settings.System.USER_ROTATION, -1) != s.getInt("user", 0)) Settings.System.putInt(cr, Settings.System.USER_ROTATION, s.getInt("user", 0));
            if (Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, -1) != s.getInt("accel", 1)) Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, s.getInt("accel", 1));
            s.edit().putBoolean("saved", false).apply();
        } catch (Exception ignored) {
        }
    }
}
