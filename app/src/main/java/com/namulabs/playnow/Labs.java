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

    public static final String DND = "dnd", BRIGHT = "bright", SUSTAIN = "sustain", NOTOUCH = "notouch", BUBBLE = "bubble",
            NOANIM = "noanim", NOSCAN = "noscan", WIFILL = "wifill";
    public static final String[] ALL = {DND, BRIGHT, SUSTAIN, NOTOUCH, BUBBLE, NOANIM, NOSCAN, WIFILL};
    /** These change Android system settings (need WRITE_SECURE_SETTINGS, given once over adb): warn first, back up, restore */
    public static boolean system(String id) { return NOANIM.equals(id) || NOSCAN.equals(id); }
    public static final String ADB_GRANT = "adb shell pm grant com.namulabs.playnow android.permission.WRITE_SECURE_SETTINGS";

    public static boolean canWriteSecure(Context c) {
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private static final String[] ANIM_KEYS = {"animator_duration_scale", "transition_animation_scale", "window_animation_scale"};
    private static final String[] SCAN_KEYS = {"wifi_scan_always_enabled", "ble_scan_always_enabled"};
    private static boolean streaming;
    private static android.net.wifi.WifiManager.WifiLock wifiLock;

    /** Save the current values of these Global keys (once) and set them to value */
    private static void tweak(Context c, String bakKey, String[] keys, String value) {
        if (!canWriteSecure(c)) return;
        android.content.ContentResolver cr = c.getContentResolver();
        SharedPreferences s = sp(c);
        if (!s.contains(bakKey)) {
            StringBuilder b = new StringBuilder();
            for (String k : keys) { String v = android.provider.Settings.Global.getString(cr, k); b.append(k).append('=').append(v == null ? "\u0000" : v).append('\n'); }
            s.edit().putString(bakKey, b.toString()).commit();   // commit: saved before we change anything
        }
        for (String k : keys) { try { android.provider.Settings.Global.putString(cr, k, value); } catch (Exception ignored) {} }
    }

    /** Put back the values saved under bakKey exactly (a key that did not exist is removed again) */
    private static void untweak(Context c, String bakKey) {
        SharedPreferences s = sp(c);
        String b = s.getString(bakKey, null);
        if (b == null) return;
        if (canWriteSecure(c)) {
            android.content.ContentResolver cr = c.getContentResolver();
            for (String line : b.split("\n")) {
                int i = line.indexOf('=');
                if (i <= 0) continue;
                String k = line.substring(0, i), v = line.substring(i + 1);
                try {
                    if ("\u0000".equals(v)) android.provider.Settings.Global.putString(cr, k, null);
                    else android.provider.Settings.Global.putString(cr, k, v);
                } catch (Exception ignored) {}
            }
            s.edit().remove(bakKey).commit();
        }
    }

    /** Labs › Restore all: put every changed system value back and turn the system labs off */
    public static void restoreAll(Context c) {
        untweak(c, "lab.bak.anim");
        untweak(c, "lab.bak.scan");
        set(c, NOANIM, false);
        set(c, NOSCAN, false);
    }

    /** At start: a stream that ended without cleanup (crash) left values changed → put them back */
    public static void recover(Context c) {
        if (streaming) return;
        untweak(c, "lab.bak.anim");
        untweak(c, "lab.bak.scan");
    }

    static SharedPreferences sp(Context c) { return c.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE); }
    public static boolean on(Context c, String id) { return sp(c).getBoolean("lab." + id, false); }
    public static void set(Context c, String id, boolean v) { sp(c).edit().putBoolean("lab." + id, v).apply(); }

    private static int dndBefore = -1;

    /** The stream screen opened. */
    public static void streamStart(Activity a) {
        streaming = true;
        try { if (on(a, NOANIM)) tweak(a, "lab.bak.anim", ANIM_KEYS, "0"); } catch (Exception ignored) {}
        try { if (on(a, NOSCAN)) tweak(a, "lab.bak.scan", SCAN_KEYS, "0"); } catch (Exception ignored) {}
        try {
            if (on(a, WIFILL) && wifiLock == null) {
                android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) a.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    wifiLock = wm.createWifiLock(Build.VERSION.SDK_INT >= 29 ? 4 /* WIFI_MODE_FULL_LOW_LATENCY */ : 3 /* WIFI_MODE_FULL_HIGH_PERF */, "PlayNow:stream");
                    wifiLock.setReferenceCounted(false);
                    wifiLock.acquire();
                }
            }
        } catch (Exception ignored) {}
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
        streaming = false;
        try { untweak(a, "lab.bak.anim"); untweak(a, "lab.bak.scan"); } catch (Exception ignored) {}
        try { if (wifiLock != null) { if (wifiLock.isHeld()) wifiLock.release(); wifiLock = null; } } catch (Exception ignored) {}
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
