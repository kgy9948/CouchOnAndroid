package com.namulabs.playnow;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.SparseIntArray;
import android.view.InputDevice;
import android.view.KeyEvent;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Button remapping per controller model (vendor:product, or the name when a device reports no IDs).
 * Used by the PlayNow menus (LauncherActivity / SettingsBase) and while streaming (ControllerHandler).
 * Stored as "from:to,from:to" in playnow_padmap; DISABLED drops the button.
 */
public final class PadMap {
    public static final int DISABLED = -1;
    private static SharedPreferences sp;
    private static final Map<String, SparseIntArray> cache = new HashMap<>();

    private PadMap() {}

    private static synchronized SharedPreferences sp(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("playnow_padmap", Context.MODE_PRIVATE);
        return sp;
    }

    public static String key(int vid, int pid, String name) {
        return (vid != 0 || pid != 0) ? String.format(Locale.ROOT, "%04x:%04x", vid, pid) : "n:" + (name == null ? "" : name);
    }

    public static String key(InputDevice d) { return key(d.getVendorId(), d.getProductId(), d.getName()); }

    public static synchronized SparseIntArray get(Context c, String key) {
        SparseIntArray m = cache.get(key);
        if (m != null) return m;
        m = new SparseIntArray();
        String s = sp(c).getString(key, "");
        for (String part : s.split(",")) {
            int i = part.indexOf(':');
            if (i <= 0) continue;
            try { m.put(Integer.parseInt(part.substring(0, i)), Integer.parseInt(part.substring(i + 1))); } catch (NumberFormatException ignored) {}
        }
        cache.put(key, m);
        return m;
    }

    private static void save(Context c, String key, SparseIntArray m) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < m.size(); i++) {
            if (b.length() > 0) b.append(',');
            b.append(m.keyAt(i)).append(':').append(m.valueAt(i));
        }
        if (b.length() == 0) sp(c).edit().remove(key).apply(); else sp(c).edit().putString(key, b.toString()).apply();
    }

    /** Make the physical button {@code from} act as {@code to}; to == from resets it. */
    public static synchronized void set(Context c, String key, int from, int to) {
        SparseIntArray m = get(c, key);
        if (to == from) m.delete(from); else m.put(from, to);
        save(c, key, m);
    }

    // ── What the PC sees (per controller model) ──
    public static final String[] TYPES = {"auto", "xbox", "ps", "switch", "dinput"};
    /** Set in the controller-arrival capabilities: the type was picked on purpose (PlayNow Host honors it). */
    public static final short EXPLICIT = (short) 0x8000;

    public static String type(Context c, String key) { return sp(c).getString("t:" + key, "auto"); }

    public static void setType(Context c, String key, String t) {
        if ("auto".equals(t)) sp(c).edit().remove("t:" + key).apply(); else sp(c).edit().putString("t:" + key, t).apply();
    }

    /** Nintendo layout: A/B and X/Y by position, so the swap happens before the PC (an Xbox pad) sees it. */
    public static boolean nintendo(Context c, int vid, int pid, String name) { return "switch".equals(type(c, key(vid, pid, name))); }

    public static synchronized void clear(Context c, String key) {
        cache.remove(key);
        sp(c).edit().remove(key).apply();
    }

    public static int map(Context c, int vid, int pid, String name, int code) {
        SparseIntArray m = get(c, key(vid, pid, name));
        return m.size() == 0 ? code : m.get(code, code);
    }

    /** The event as the remapping says (the same object when unchanged), or null for a disabled button. */
    public static KeyEvent remap(Context c, KeyEvent ev) {
        InputDevice d = ev.getDevice();
        if (d == null || d.isVirtual() || (ev.getSource() & (InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_JOYSTICK | InputDevice.SOURCE_DPAD)) == 0) return ev;
        int to = map(c, d.getVendorId(), d.getProductId(), d.getName(), ev.getKeyCode());
        if (to == ev.getKeyCode()) return ev;
        if (to == DISABLED) return null;
        return new KeyEvent(ev.getDownTime(), ev.getEventTime(), ev.getAction(), to, ev.getRepeatCount(), ev.getMetaState(),
                ev.getDeviceId(), ev.getScanCode(), ev.getFlags(), ev.getSource());
    }
}
