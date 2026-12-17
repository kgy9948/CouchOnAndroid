package com.namulabs.playnow;

import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.format.Formatter;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;

import com.limelight.R;

/**
 * System settings controlled from the launcher: what Android lets an app change is changed here
 * directly (brightness, screen timeout, volumes, Do Not Disturb, touch vibration, font size); the
 * rest opens the matching Android screen.
 */
public class SystemSettingsActivity extends SettingsBase {
    private AudioManager audio;

    @Override protected int titleRes() { return R.string.pn_sys_title; }

    @Override protected void build() {
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        ContentResolver cr = getContentResolver();

        // ---- Guidance: with the permission PlayNow changes things itself, without it each item opens Android's own screen
        banner(R.string.pn_sys_banner_write, this::writeOk,
                () -> open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName()))));
        if (Build.VERSION.SDK_INT >= 23) banner(R.string.pn_sys_banner_dnd, this::dndOk,
                () -> open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));

        // ---- Permissions PlayNow needs to change settings itself
        header(R.string.pn_perm_title);
        Permissions.rows(this, (title, state, grant) -> row(getString(title), state::get, v -> grant.run()));

        // ---- Status
        header(R.string.pn_sys_status);
        row(getString(R.string.pn_sys_battery), this::batteryText, v -> open(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY)));
        row(getString(R.string.pn_sys_network), this::networkText, v -> openPanel(Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_INTERNET_CONNECTIVITY : Settings.ACTION_WIRELESS_SETTINGS));
        row(getString(R.string.pn_sys_storage), this::storageText, v -> open(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)));

        // ---- Display
        header(R.string.pn_sys_display);
        String[] pct = {"10%", "20%", "30%", "40%", "50%", "60%", "70%", "80%", "90%", "100%"};
        String[] pctV = {"10", "20", "30", "40", "50", "60", "70", "80", "90", "100"};
        Intent display = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
        gatedChoice(R.string.pn_sys_brightness, pct, pctV, this::brightnessPct, v -> {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(3, Math.round(Integer.parseInt(v) * 255 / 100f)));
        }, this::writeOk, display);
        gatedToggle(R.string.pn_sys_auto_brightness,
                () -> sysInt(Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                v -> Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, v ? 1 : 0), this::writeOk, display);
        gatedChoice(R.string.pn_sys_timeout,
                new String[]{"15 s", "30 s", "1 min", "2 min", "5 min", "10 min", "30 min"},
                new String[]{"15000", "30000", "60000", "120000", "300000", "600000", "1800000"},
                () -> String.valueOf(sysInt(Settings.System.SCREEN_OFF_TIMEOUT, 30000)),
                v -> Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, Integer.parseInt(v)), this::writeOk, display);
        gatedChoice(R.string.pn_sys_font,
                new String[]{"85%", "100%", "115%", "130%"}, new String[]{"0.85", "1.0", "1.15", "1.3"},
                () -> { float f = Settings.System.getFloat(cr, Settings.System.FONT_SCALE, 1f); return f == 1f ? "1.0" : String.valueOf(f); },
                v -> Settings.System.putFloat(cr, Settings.System.FONT_SCALE, Float.parseFloat(v)), this::writeOk, display);
        gatedToggle(R.string.pn_sys_rotate,
                () -> sysInt(Settings.System.ACCELEROMETER_ROTATION, 0) == 1,
                v -> Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, v ? 1 : 0), this::writeOk, display);
        link(R.string.pn_sys_night, new Intent("android.settings.NIGHT_DISPLAY_SETTINGS"));
        link(R.string.pn_set_display, new Intent(Settings.ACTION_DISPLAY_SETTINGS));

        // ---- Sound
        header(R.string.pn_sys_sound);
        volume(R.string.pn_sys_vol_media, AudioManager.STREAM_MUSIC);
        volume(R.string.pn_sys_vol_ring, AudioManager.STREAM_RING);
        volume(R.string.pn_sys_vol_notif, AudioManager.STREAM_NOTIFICATION);
        volume(R.string.pn_sys_vol_alarm, AudioManager.STREAM_ALARM);
        if (Build.VERSION.SDK_INT >= 23) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            gatedToggle(R.string.pn_sys_dnd,
                    () -> nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL,
                    v -> nm.setInterruptionFilter(v ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL),
                    this::dndOk, new Intent("android.settings.ZEN_MODE_SETTINGS"));
        }
        Intent sound = new Intent(Settings.ACTION_SOUND_SETTINGS);
        gatedChoice(R.string.pn_sys_ringer,
                new String[]{getString(R.string.pn_sys_ring_normal), getString(R.string.pn_sys_ring_vibrate), getString(R.string.pn_sys_ring_silent)},
                new String[]{"2", "1", "0"}, () -> String.valueOf(audio.getRingerMode()),
                v -> { try { audio.setRingerMode(Integer.parseInt(v)); } catch (SecurityException e) { open(sound); } },
                this::dndOk, sound);
        gatedToggle(R.string.pn_sys_touch_sounds,
                () -> sysInt(Settings.System.SOUND_EFFECTS_ENABLED, 1) == 1,
                v -> Settings.System.putInt(cr, Settings.System.SOUND_EFFECTS_ENABLED, v ? 1 : 0), this::writeOk, sound);
        gatedToggle(R.string.pn_sys_haptic,
                () -> sysInt(Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 1,
                v -> Settings.System.putInt(cr, Settings.System.HAPTIC_FEEDBACK_ENABLED, v ? 1 : 0), this::writeOk, sound);
        link(R.string.pn_set_sound, new Intent(Settings.ACTION_SOUND_SETTINGS));

        // ---- Connections
        header(R.string.pn_sys_connections);
        row(getString(R.string.pn_set_wifi), this::wifiText, v -> toggleWifi());
        row(getString(R.string.pn_set_bt), this::btText, v -> open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        if (Build.VERSION.SDK_INT >= 29) link(R.string.pn_sys_nfc, new Intent(Settings.Panel.ACTION_NFC));
        link(R.string.pn_sys_location, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        link(R.string.pn_sys_hotspot, new Intent("android.settings.TETHER_SETTINGS"));
        link(R.string.pn_sys_vpn, new Intent(Settings.ACTION_VPN_SETTINGS));
        link(R.string.pn_sys_airplane, new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS));
        link(R.string.pn_sys_mobile, new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS));
        link(R.string.pn_sys_cast, new Intent(Settings.ACTION_CAST_SETTINGS));

        // ---- Power and device
        header(R.string.pn_sys_device);
        if (Build.VERSION.SDK_INT >= 22) link(R.string.pn_sys_saver, new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS));
        link(R.string.pn_set_battery, new Intent(Intent.ACTION_POWER_USAGE_SUMMARY));
        link(R.string.pn_sys_notifications, new Intent("android.settings.NOTIFICATION_SETTINGS"));
        link(R.string.pn_set_apps_android, new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        link(R.string.pn_set_storage, new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        link(R.string.pn_sys_datetime, new Intent(Settings.ACTION_DATE_SETTINGS));
        link(R.string.pn_sys_language, new Intent(Settings.ACTION_LOCALE_SETTINGS));
        link(R.string.pn_sys_keyboard, new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
        link(R.string.pn_sys_a11y, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        link(R.string.pn_sys_security, new Intent(Settings.ACTION_SECURITY_SETTINGS));
        link(R.string.pn_set_dev, new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        link(R.string.pn_sys_about, new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));
        link(R.string.pn_set_android_settings, new Intent(Settings.ACTION_SETTINGS));
        note(getString(R.string.pn_sys_note));
    }

    private void volume(int title, int stream) {
        int max = Math.max(1, audio.getStreamMaxVolume(stream));
        int steps = Math.min(max, 10);
        String[] labels = new String[steps + 1], values = new String[steps + 1];
        for (int i = 0; i <= steps; i++) {
            int level = Math.round(i * max / (float) steps);
            values[i] = String.valueOf(level);
            labels[i] = i == 0 ? getString(R.string.pn_sys_mute) : Math.round(level * 100f / max) + "%";
        }
        choice(title, labels, values, () -> nearest(values, audio.getStreamVolume(stream)), v -> {
            try { audio.setStreamVolume(stream, Integer.parseInt(v), AudioManager.FLAG_SHOW_UI); }
            catch (SecurityException e) { Toast.makeText(this, R.string.pn_sys_need_dnd, Toast.LENGTH_LONG).show(); }
        });
    }

    private static String nearest(String[] values, int v) {
        String best = values[0];
        int bd = Integer.MAX_VALUE;
        for (String s : values) { int d = Math.abs(Integer.parseInt(s) - v); if (d < bd) { bd = d; best = s; } }
        return best;
    }

    private String brightnessPct() {
        int b = sysInt(Settings.System.SCREEN_BRIGHTNESS, 128);
        int p = Math.max(10, Math.min(100, Math.round(b * 10 / 255f) * 10));
        return String.valueOf(p);
    }

    private int sysInt(String key, int def) {
        try { return Settings.System.getInt(getContentResolver(), key); } catch (Exception e) { return def; }
    }

    // ── Special permissions: with them PlayNow changes the setting itself, without them the item opens Android's screen ──
    private boolean writeOk() { return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this); }
    private boolean dndOk() {
        if (Build.VERSION.SDK_INT < 23) return true;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    private interface Check { boolean ok(); }

    /** Card at the top: what the permission changes and a "Give permission" button; gone once granted. */
    private void banner(int text, Check ok, Runnable grant) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(16), px(14), px(16), px(14));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(pal.card2);
        bg.setStroke(px(1), pal.accent);
        bg.setCornerRadius(px(14));
        card.setBackground(bg);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(pal.text);
        card.addView(t);
        TextView b = new TextView(this);
        b.setText(R.string.pn_sys_grant);
        b.setTextSize(15);
        b.setTextColor(0xFFFFFFFF);
        b.setPadding(px(18), px(9), px(18), px(9));
        android.graphics.drawable.GradientDrawable bb = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{pal.accent, pal.accent2});
        bb.setCornerRadius(px(20));
        b.setBackground(bb);
        b.setFocusable(true);
        b.setClickable(true);
        b.setOnFocusChangeListener((v, has) -> bb.setStroke(has ? px(3) : 0, pal.focus));
        b.setOnClickListener(v -> { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); grant.run(); });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = px(10);
        card.addView(b, blp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, px(6), 0, px(6));
        list.addView(card, lp);
        onRefresh(() -> card.setVisibility(ok.ok() ? View.GONE : View.VISIBLE));
    }

    /** A choice the app writes itself when allowed; otherwise it shows "Opens in Settings" and opens the Android screen. */
    private void gatedChoice(int title, String[] labels, String[] values, Getter get, Setter set, Check ok, Intent fallback) {
        String hint = getString(R.string.pn_sys_opens_settings);
        row(getString(title), () -> shown(title, labels, values, get.get()) + (ok.ok() ? "" : "  ·  " + hint), v -> {
            if (!ok.ok()) { open(fallback); return; }
            int cur = indexOf(values, get.get());
            dialog().setTitle(title).setSingleChoiceItems(labels, cur, (d, w) -> {
                d.dismiss();
                try { set.set(values[w]); } catch (SecurityException e) { open(fallback); }
                refresh();
            }).show();
        });
    }

    /** Values set elsewhere that are not in the list (e.g. "never" as a screen timeout) shown readably. */
    private String shown(int title, String[] labels, String[] values, String v) {
        if (indexOf(values, v) >= 0 || title != R.string.pn_sys_timeout) return labelFor(labels, values, v);
        try {
            long ms = Long.parseLong(v);
            if (ms >= 24L * 3600 * 1000) return getString(R.string.pn_sys_never);
            return ms >= 60000 ? (ms / 60000) + " min" : (ms / 1000) + " s";
        } catch (Exception e) { return v; }
    }

    private void gatedToggle(int title, BoolGetter get, BoolSetter set, Check ok, Intent fallback) {
        LinearLayout row = toggle(title, get, v -> {
            if (!ok.ok()) { open(fallback); return; }
            try { set.set(v); } catch (SecurityException e) { open(fallback); }
        });
        TextView h = new TextView(this);
        h.setText(R.string.pn_sys_opens_settings);
        h.setTextSize(12);
        h.setTextColor(pal.sub);
        h.setPadding(px(8), 0, px(8), 0);
        row.addView(h, row.getChildCount() - 1);
        onRefresh(() -> h.setVisibility(ok.ok() ? View.GONE : View.VISIBLE));
    }

    private String batteryText() {
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return "";
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        return Math.round(level * 100f / scale) + "%" + (charging ? " · " + getString(R.string.pn_sys_charging) : "");
    }

    private String networkText() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return "";
        if (Build.VERSION.SDK_INT >= 23) {
            NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (c == null) return getString(R.string.pn_sys_offline);
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return getString(R.string.pn_sys_mobile);
            return getString(R.string.pn_sys_online);
        }
        @SuppressWarnings("deprecation") android.net.NetworkInfo n = cm.getActiveNetworkInfo();
        return n != null && n.isConnected() ? n.getTypeName() : getString(R.string.pn_sys_offline);
    }

    private String storageText() {
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        return getString(R.string.pn_sys_free, Formatter.formatShortFileSize(this, s.getAvailableBytes()), Formatter.formatShortFileSize(this, s.getTotalBytes()));
    }

    private void openPanel(String action) { open(new Intent(action)); }

    private String wifiText() {
        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return getString(wm != null && wm.isWifiEnabled() ? R.string.pn_on : R.string.pn_off);
        } catch (Exception e) { return ""; }
    }

    /** Wi-Fi on / off: direct before Android 10, the system's quick panel after (apps may not switch it). */
    @SuppressWarnings("deprecation")
    private void toggleWifi() {
        if (Build.VERSION.SDK_INT < 29) {
            try {
                android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                wm.setWifiEnabled(!wm.isWifiEnabled());
                refresh();
                return;
            } catch (Exception ignored) {}
        }
        openPanel(Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS);
    }

    @SuppressWarnings("deprecation")
    private String btText() {
        try {
            android.bluetooth.BluetoothAdapter a = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
            return a == null ? "" : getString(a.isEnabled() ? R.string.pn_on : R.string.pn_off);
        } catch (Exception e) { return ""; }
    }

    private void open(Intent i) {
        try { startActivity(i); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
        }
    }
}
