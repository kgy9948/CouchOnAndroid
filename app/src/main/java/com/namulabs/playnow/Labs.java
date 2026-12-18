package com.namulabs.playnow;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.WindowManager;

/** 실험실 (Labs): unstable or changing features, all off by default, keys "lab.<name>" in the launcher prefs. */
public final class Labs {
    private Labs() {}

    public static final String DND = "dnd", BRIGHT = "bright", SUSTAIN = "sustain", NOTOUCH = "notouch", BUBBLE = "bubble";
    public static final String[] ALL = {DND, BRIGHT, SUSTAIN, NOTOUCH, BUBBLE};

    static SharedPreferences sp(Context c) { return c.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE); }
    public static boolean on(Context c, String id) { return sp(c).getBoolean("lab." + id, false); }
    public static void set(Context c, String id, boolean v) { sp(c).edit().putBoolean("lab." + id, v).apply(); }

    private static int dndBefore = -1;

    /** The stream screen opened. */
    public static void streamStart(Activity a) {
        try {
            if (on(a, BRIGHT)) {
                WindowManager.LayoutParams lp = a.getWindow().getAttributes();
                lp.screenBrightness = 1f;
                a.getWindow().setAttributes(lp);
            }
            if (on(a, SUSTAIN) && Build.VERSION.SDK_INT >= 24) {
                PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
                if (pm != null && pm.isSustainedPerformanceModeSupported()) a.getWindow().setSustainedPerformanceMode(true);
            }
            if (on(a, DND) && Build.VERSION.SDK_INT >= 23) {
                NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.isNotificationPolicyAccessGranted() && nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    dndBefore = NotificationManager.INTERRUPTION_FILTER_ALL;
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                }
            }
        } catch (Exception ignored) {}
    }

    /** The stream screen closed: put back what we changed. */
    public static void streamEnd(Activity a) {
        try {
            if (dndBefore != -1 && Build.VERSION.SDK_INT >= 23) {
                NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.isNotificationPolicyAccessGranted()) nm.setInterruptionFilter(dndBefore);
                dndBefore = -1;
            }
        } catch (Exception ignored) {}
    }

    /** True when a touch on the stream should be ignored (a gamepad is connected and the lab is on). */
    public static boolean dropTouch(Context c, MotionEvent ev) {
        if (!on(c, NOTOUCH) || (ev.getSource() & InputDevice.SOURCE_TOUCHSCREEN) != InputDevice.SOURCE_TOUCHSCREEN) return false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && !d.isVirtual() && (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) return true;
        }
        return false;
    }
}
