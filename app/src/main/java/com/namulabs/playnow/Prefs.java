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
            SKIN_HUB = "hub", SKIN_SHELF = "shelf", SKIN_CHANNEL = "channel", SKIN_CLAUDE = "claude", SKIN_COMPACT = "compact";
    public static final List<String> SKINS = Arrays.asList(SKIN_PLAYNOW, SKIN_XMB, SKIN_HUB, SKIN_SHELF, SKIN_COMPACT, SKIN_CROSS, SKIN_BUBBLE, SKIN_CHANNEL, SKIN_CLAUDE);

    /** Main theme list: dark / light / auto use the PlayNow layout; the rest pick a layout and follow the brightness setting. */
    public static final String[] THEMES = {"dark", "light", "auto", "cross", "metro", "hybrid", "compact"};
    public String mainTheme() {
        switch (skin()) {
            case SKIN_PLAYNOW: return theme();
            case SKIN_XMB: return "cross";
            case SKIN_HUB: return "metro";
            case SKIN_SHELF: return "hybrid";
            case SKIN_COMPACT: return "compact";
            default: return "";
        }
    }
    public void mainTheme(String v) {
        switch (v) {
            case "cross": skin(SKIN_XMB); break;
            case "metro": skin(SKIN_HUB); break;
            case "hybrid": skin(SKIN_SHELF); break;
            case "compact": skin(SKIN_COMPACT); break;
            default: skin(SKIN_PLAYNOW); theme(v);
        }
    }

    public boolean fillScreen() { return sp.getBoolean("fill_screen", true); }
    public void fillScreen(boolean v) { sp.edit().putBoolean("fill_screen", v).apply(); }
    public boolean hideStatusBar() { return sp.getBoolean("hide_status", true); }
    public void hideStatusBar(boolean v) { sp.edit().putBoolean("hide_status", v).apply(); }
    public boolean hideNavBar() { return sp.getBoolean("hide_nav", false); }
    public void hideNavBar(boolean v) { sp.edit().putBoolean("hide_nav", v).apply(); }

    /** Show and run the PC's other Now apps through PlayNow Host. */
    public boolean nowControl() { return sp.getBoolean("now_control", true); }
    public void nowControl(boolean v) { sp.edit().putBoolean("now_control", v).apply(); }

    public boolean setupDone() { return sp.getBoolean("setup_done", false); }
    public void setupDone(boolean v) { sp.edit().putBoolean("setup_done", v).apply(); }
    /** Setup asked to show the PC list right after it closes. */
    public boolean setupOpenStream() { return sp.getBoolean("setup_open_stream", false); }
    public void setupOpenStream(boolean v) { sp.edit().putBoolean("setup_open_stream", v).apply(); }

    /** UI sounds on / off and their volume (0-100). */
    public boolean sfx() { return sp.getBoolean("sfx", true); }
    public void sfx(boolean v) { sp.edit().putBoolean("sfx", v).apply(); }
    public int sfxVolume() { return sp.getInt("sfx_volume", 70); }
    public void sfxVolume(int v) { sp.edit().putInt("sfx_volume", v).apply(); }

    public boolean bootAnim() { return sp.getBoolean("boot_anim", true); }
    public void bootAnim(boolean v) { sp.edit().putBoolean("boot_anim", v).apply(); }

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
