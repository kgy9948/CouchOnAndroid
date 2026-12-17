package com.namulabs.playnow;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** PlayNow launcher settings (separate file from the streaming preferences). */
public final class Prefs {
    public static final String FILE = "playnow_launcher";

    // Skins
    public static final String SKIN_PLAYNOW = "playnow", SKIN_XMB = "xmb", SKIN_CROSS = "cross", SKIN_BUBBLE = "bubble",
            SKIN_HUB = "hub", SKIN_SHELF = "shelf", SKIN_CHANNEL = "channel", SKIN_CLAUDE = "claude";
    public static final List<String> SKINS = Arrays.asList(SKIN_PLAYNOW, SKIN_XMB, SKIN_CROSS, SKIN_BUBBLE, SKIN_HUB, SKIN_SHELF, SKIN_CHANNEL, SKIN_CLAUDE);

    // Home button behaviour
    public static final String HOME_OFF = "off", HOME_DECK = "deck", HOME_VITA = "vita";
    // Second display role
    public static final String DISPLAY_AUTO = "auto", DISPLAY_DUAL = "dual", DISPLAY_TV = "tv", DISPLAY_OFF = "off";

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() { return sp; }

    public String skin() { return sp.getString("skin", SKIN_PLAYNOW); }
    public void skin(String v) { sp.edit().putString("skin", v).apply(); }

    /** "auto", "dark", "light" */
    public String theme() { return sp.getString("theme", "auto"); }
    public void theme(String v) { sp.edit().putString("theme", v).apply(); }

    /** "system", "ko", "en" */
    public String lang() { return sp.getString("lang", "system"); }
    public void lang(String v) { sp.edit().putString("lang", v).apply(); }

    public String homeMode() { return sp.getString("home_mode", HOME_DECK); }
    public void homeMode(String v) { sp.edit().putString("home_mode", v).apply(); }

    public String displayRole() { return sp.getString("display_role", DISPLAY_AUTO); }
    public void displayRole(String v) { sp.edit().putString("display_role", v).apply(); }

    public boolean autoConnect() { return sp.getBoolean("auto_connect", true); }
    public void autoConnect(boolean v) { sp.edit().putBoolean("auto_connect", v).apply(); }

    /** Animation style: playnow, bigscreen, console or off (see ui.Motion). */
    public String motion() { return sp.getString("motion", "playnow"); }
    public void motion(String v) { sp.edit().putString("motion", v).apply(); }

    /** Offer "use this device as a gamepad" for a PC that is already streaming to another device. */
    public boolean padOffer() { return sp.getBoolean("pad_offer", true); }
    public void padOffer(boolean v) { sp.edit().putBoolean("pad_offer", v).apply(); }

    public boolean showSystemApps() { return sp.getBoolean("show_system", false); }
    public void showSystemApps(boolean v) { sp.edit().putBoolean("show_system", v).apply(); }

    public boolean sounds() { return sp.getBoolean("sounds", true); }
    public void sounds(boolean v) { sp.edit().putBoolean("sounds", v).apply(); }

    public boolean clock24() { return sp.getBoolean("clock24", true); }
    public void clock24(boolean v) { sp.edit().putBoolean("clock24", v).apply(); }

    public Set<String> romFolders() { return new HashSet<>(sp.getStringSet("rom_folders", new HashSet<String>())); }
    public void romFolders(Set<String> v) { sp.edit().putStringSet("rom_folders", v).apply(); }

    public Set<String> hidden() { return new HashSet<>(sp.getStringSet("hidden", new HashSet<String>())); }
    public void hidden(Set<String> v) { sp.edit().putStringSet("hidden", v).apply(); }

    /** Emulator package chosen for a system id (e.g. "gba"), or null for the system default / chooser. */
    public String emulatorFor(String system) { return sp.getString("emu_" + system, null); }
    public void emulatorFor(String system, String pkg) {
        if (pkg == null) sp.edit().remove("emu_" + system).apply();
        else sp.edit().putString("emu_" + system, pkg).apply();
    }

    public boolean dark(Context c) {
        String t = theme();
        if ("dark".equals(t)) return true;
        if ("light".equals(t)) return false;
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night != Configuration.UI_MODE_NIGHT_NO;
    }

    public static List<String> csv(String s) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        out.addAll(Arrays.asList(s.split(",")));
        return out;
    }
}
