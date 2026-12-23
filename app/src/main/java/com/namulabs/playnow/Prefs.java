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
    public boolean hideStatusBar() { return sp.getBoolean("hide_status", !Edition.STREAM); }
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
    // Home music (Settings › Look): on/off, track, volume %
    public boolean homeMusic() { return sp.getBoolean("home_music", true); }
    public void homeMusic(boolean v) { sp.edit().putBoolean("home_music", v).apply(); }
    public String homeMusicTrack() { return sp.getString("home_music_track", "glass"); }
    public void homeMusicTrack(String v) { sp.edit().putString("home_music_track", v).apply(); }
    public int homeMusicVolume() { return sp.getInt("home_music_vol", 20); }
    public void homeMusicVolume(int v) { sp.edit().putInt("home_music_vol", v).apply(); }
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

    public String displayRole() { return Edition.DUAL ? sp.getString("display_role", DISPLAY_AUTO) : DISPLAY_OFF; }   // no second screen in Compact / AllTimes
    // ── Which screen apps open on (dual-screen handhelds · TV): auto · main · second · ask ──
    public String appScreen() { return sp.getString("app_screen", "auto"); }
    public void appScreen(String v) { sp.edit().putString("app_screen", v).apply(); }
    /** Per-app override: "" (follow the setting) · main · second */
    public String appScreenFor(String pkg) { return pkg == null ? "" : sp.getString("app_screen." + pkg, ""); }
    public void appScreenFor(String pkg, String v) { if (pkg != null) { if (v == null || v.isEmpty()) sp.edit().remove("app_screen." + pkg).apply(); else sp.edit().putString("app_screen." + pkg, v).apply(); } }
    /** Apps to open by themselves when the second screen / TV connects (package names, "" = none) */
    public String display2App() { return sp.getString("display2_app", ""); }
    public void display2App(String v) { sp.edit().putString("display2_app", v).apply(); }
    public String display2MainApp() { return sp.getString("display2_main_app", ""); }
    public void display2MainApp(String v) { sp.edit().putString("display2_main_app", v).apply(); }
    // Second display details
    /** UI scale on the second display in % (0 = auto: big monitors that report a low density get a TV-sized layout) */
    public int display2Scale() { return sp.getInt("display2_scale", 0); }
    public void display2Scale(int v) { sp.edit().putInt("display2_scale", v).apply(); }
    /** Width of the content on the second display in % (centered) */
    public int display2Width() { return sp.getInt("display2_width", 100); }
    public void display2Width(int v) { sp.edit().putInt("display2_width", v).apply(); }
    /** Safe margin (overscan) on every edge in % */
    public int display2Margin() { return sp.getInt("display2_margin", 0); }
    public void display2Margin(int v) { sp.edit().putInt("display2_margin", v).apply(); }
    /** Darken the second display in % (0 = off) */
    public int display2Dim() { return sp.getInt("display2_dim", 0); }
    public void display2Dim(int v) { sp.edit().putInt("display2_dim", v).apply(); }
    /** Which display: "" = the first one found, otherwise its name */
    public String display2Pick() { return sp.getString("display2_pick", ""); }
    public void display2Pick(String v) { sp.edit().putString("display2_pick", v).apply(); }
    public boolean display2Awake() { return sp.getBoolean("display2_awake", true); }
    public void display2Awake(boolean v) { sp.edit().putBoolean("display2_awake", v).apply(); }
    /** Main screen while the home is on the TV: "remote" (touch pad) or "blank" (dark, saves battery) */
    public String display2Main() { return sp.getString("display2_main", "remote"); }
    public void display2Main(String v) { sp.edit().putString("display2_main", v).apply(); }
    /** Second built-in screen (dual role): "info" (focused item, clock, shortcuts) or "blank" */
    public String display2Companion() { return sp.getString("display2_companion", "info"); }
    public void display2Companion(String v) { sp.edit().putString("display2_companion", v).apply(); }
    /** Controller on a TV: "tv" drives the TV home, "main" keeps it on the device screen */
    public String display2Pad() { return sp.getString("display2_pad", "tv"); }
    public void display2Pad(String v) { sp.edit().putString("display2_pad", v).apply(); }
    public void displayRole(String v) { sp.edit().putString("display_role", v).apply(); }

    public boolean autoConnect() { return sp.getBoolean("auto_connect", true); }
    public void autoConnect(boolean v) { sp.edit().putBoolean("auto_connect", v).apply(); }

    /** Animation style: playnow, bigscreen, console or off (see ui.Motion). */
    public String motion() { return sp.getString("motion", "playnow"); }
    public int uiFps() { return sp.getInt("ui_fps", 0); }

    // ── Launcher mode: Play (console home) / Droid (phone-style home) ──
    public static final String PLAY = "play", DROID = "droid";
    public String launcherMode() { return Edition.HOME ? sp.getString("launcher_mode", PLAY) : PLAY; }   // Droid mode is a launcher feature
    public void launcherMode(String v) { sp.edit().putString("launcher_mode", v).apply(); }
    /** last / play / droid */
    public String bootMode() { return Edition.HOME ? sp.getString("boot_mode", PLAY) : PLAY; }   // starts in Play mode unless chosen otherwise
    /** Open PlayNow by itself after the phone starts (after the first unlock) */
    public boolean openOnBoot() { return Edition.HOME && sp.getBoolean("open_on_boot", true); }
    public void openOnBoot(boolean v) { sp.edit().putBoolean("open_on_boot", v).apply(); }
    /** Keep the PlayNow home visible over the lock screen (other apps still ask to unlock).
     *  Off by default since 0.7.2: as the home app it otherwise covered the lock screen after every screen-on.
     *  New key so the old default-on value ("show_on_lock") is not carried over. */
    public boolean showOnLock() { return Edition.HOME && sp.getBoolean("show_on_lock_v2", false); }
    public void showOnLock(boolean v) { sp.edit().putBoolean("show_on_lock_v2", v).remove("show_on_lock").apply(); }
    public void bootMode(String v) { sp.edit().putString("boot_mode", v).apply(); }
    /** auto (follow the phone's rotation lock) / portrait / landscape / free (any way) / locked (stay as it is) */
    public String orient(String mode) { return sp.getString("orient_" + mode, DROID.equals(mode) || Edition.STREAM ? "auto" : "landscape"); }
    public void orient(String mode, String v) { sp.edit().putString("orient_" + mode, v).apply(); }
    public int gridCols() { return sp.getInt("droid_cols", 4); }
    public void gridCols(int v) { sp.edit().putInt("droid_cols", v).apply(); }
    public int gridRows() { return sp.getInt("droid_rows", 5); }
    public void gridRows(int v) { sp.edit().putInt("droid_rows", v).apply(); }
    /** icon size in dp */
    public int iconSize() { return sp.getInt("droid_icon", 52); }
    public void iconSize(int v) { sp.edit().putInt("droid_icon", v).apply(); }
    public boolean labels() { return sp.getBoolean("droid_labels", true); }
    /** Gamepad button guide bar at the bottom of the screens (launcher, Droid home, settings) */
    /** UI scale in % (80–150) for PlayNow's own screens */
    public int uiScale() { return Math.max(70, Math.min(160, sp.getInt("ui_scale", 100))); }
    public void uiScale(int v) { sp.edit().putInt("ui_scale", v).apply(); }
    public boolean buttonHints() { return sp.getBoolean("button_hints", true); }
    public void buttonHints(boolean on) { sp.edit().putBoolean("button_hints", on).apply(); }
    public void labels(boolean v) { sp.edit().putBoolean("droid_labels", v).apply(); }
    public boolean dock() { return sp.getBoolean("droid_dock", true); }
    /** Play ↔ Droid shortcut: l3r3 (default) · selstart · l1r1 · l1r1sel · off */
    public String modeCombo() { return Edition.HOME ? sp.getString("mode_combo", "l3r3") : "off"; }
    public void modeCombo(String v) { sp.edit().putString("mode_combo", v).apply(); }
    public static final String[] COMBOS = {"l3r3", "selstart", "l1r1", "l1r1sel", "off"};
    public static int[] comboKeys(String c) {
        switch (c) {
            case "selstart": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_SELECT, android.view.KeyEvent.KEYCODE_BUTTON_START};
            case "l1r1": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_L1, android.view.KeyEvent.KEYCODE_BUTTON_R1};
            case "l1r1sel": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_L1, android.view.KeyEvent.KEYCODE_BUTTON_R1, android.view.KeyEvent.KEYCODE_BUTTON_SELECT};
            case "off": return new int[0];
            default: return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_THUMBL, android.view.KeyEvent.KEYCODE_BUTTON_THUMBR};
        }
    }
    /** Keys of the quick (side) menu shortcut */
    public static int[] quickComboKeys(String c) {
        switch (c) {
            case "select": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_SELECT};
            case "l3": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_THUMBL};
            case "r3": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_THUMBR};
            case "selstart": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_SELECT, android.view.KeyEvent.KEYCODE_BUTTON_START};
            case "lbrb": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_L1, android.view.KeyEvent.KEYCODE_BUTTON_R1};
            case "lbrbsel": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_L1, android.view.KeyEvent.KEYCODE_BUTTON_R1, android.view.KeyEvent.KEYCODE_BUTTON_SELECT};
            case "l3r3": return new int[]{android.view.KeyEvent.KEYCODE_BUTTON_THUMBL, android.view.KeyEvent.KEYCODE_BUTTON_THUMBR};
            default: return new int[0];
        }
    }
    public static final String[] QCOMBOS = {"off", "select", "l3", "r3", "selstart", "lbrb", "lbrbsel"};
    public static final String[] QCOMBO_LABELS = {null, "SELECT", "L3", "R3", "SELECT + START", "LB + RB", "LB + RB + SELECT"};

    private static boolean subset(int[] a, int[] b) {
        for (int x : a) { boolean f = false; for (int y : b) if (x == y) f = true; if (!f) return false; }
        return true;
    }
    /** Same keys for both shortcuts (pressing them does both) */
    public static boolean sameKeys(int[] a, int[] b) { return a.length > 0 && a.length == b.length && subset(a, b); }

    /** Warning when the quick menu and Play ↔ Droid shortcuts overlap (null = no overlap) */
    public String comboClash(Context c) {
        int[] m = comboKeys(modeCombo()), q = quickComboKeys(quickCombo());
        if (m.length == 0 || q.length == 0) return null;
        if (sameKeys(m, q)) return c.getString(com.limelight.R.string.pn_combo_dup_same);
        if (subset(q, m) || subset(m, q)) return c.getString(com.limelight.R.string.pn_combo_dup_part);
        return null;
    }

    public static String comboLabel(String c) {
        switch (c) {
            case "selstart": return "SELECT+START";
            case "l1r1": return "LB+RB";
            case "l1r1sel": return "LB+RB+SELECT";
            case "off": return "";
            default: return "L3+R3";
        }
    }
    /** Put the chosen shortcut into a text that mentions L3+R3 (hints, notes). */
    public String withCombo(String text) {
        String l = comboLabel(modeCombo());
        if (l.isEmpty()) return text.replace(" · L3 + R3 또는", " ·").replace("L3 + R3 or ", "").replace("L3+R3", "").replace("L3 + R3", "").replace(", .", ".");
        return text.replace("L3 + R3", l).replace("L3+R3", l);
    }
    /** Play mode's top menu: order and hidden sections (Home and Settings always stay). */
    public static final String[] SECTION_IDS = {"home", "games", "stream", "apps", "emu", "collections", "settings"};
    public java.util.List<String> sectionOrder() { return sectionOrderOf(java.util.Arrays.asList(SECTION_IDS)); }
    /** The saved order of the given ids (new ones go before Settings) */
    public java.util.List<String> sectionOrderOf(java.util.Collection<String> all) {
        java.util.List<String> l = new java.util.ArrayList<>();
        for (String s : sp.getString("sec_order", "").split(",")) if (all.contains(s) && !l.contains(s)) l.add(s);
        for (String s : all) if (!l.contains(s)) { int set = l.indexOf("settings"); if (set >= 0) l.add(set, s); else l.add(s); }
        return l;
    }
    /** Every top-menu id this phone can show: the built-in ones, the Now tab (with LauncherNow), pinned categories */
    public java.util.List<String> allSectionIds(android.content.Context c) {
        java.util.List<String> l = new java.util.ArrayList<>(java.util.Arrays.asList(SECTION_IDS));
        if (hasLauncherNow(c)) l.add(l.size() - 1, "now");
        l.add(l.indexOf("collections"), "virt");     // shown only when such apps are installed (Catalog leaves them out otherwise)
        l.add(l.indexOf("collections"), "remote");
        for (String n : pinnedCategories()) l.add(l.size() - 1, "col:" + n);
        return l;
    }
    public static boolean hasLauncherNow(android.content.Context c) {
        try { c.getPackageManager().getPackageInfo("com.namulabs.launchernow", 0); return true; } catch (Exception e) { return false; }
    }
    /** Collections shown as their own top-menu tab */
    public java.util.List<String> pinnedCategories() {
        String s = sp.getString("sec_cats", "");
        java.util.List<String> l = new java.util.ArrayList<>();
        for (String x : s.split("\n")) if (!x.trim().isEmpty() && !l.contains(x)) l.add(x);
        return l;
    }
    public void pinnedCategories(java.util.List<String> l) { sp.edit().putString("sec_cats", android.text.TextUtils.join("\n", l)).apply(); }
    /** Quick menu shortcut besides Start: off · select · l3 · r3 · selstart · lbrb */
    /** What SELECT · X · Y do on the home: settings · quick · mode · fav · details · search · off */
    public String keyAction(String key) {
        String a = sp.getString("key_" + key, "select".equals(key) ? "settings" : "x".equals(key) ? "fav" : "details");
        return !Edition.HOME && "mode".equals(a) ? "off" : a;   // Play ↔ Droid only with the launcher
    }
    /** Button hint for the home's bottom line ("Ⓧ  ★" …); empty when that button is off */
    public static String keyHint(Context c, String key, String glyph) {
        String a = new Prefs(c).keyAction(key);
        switch (a) {
            case "fav": return glyph + "  ★";
            case "details": return glyph + "  " + c.getString(com.limelight.R.string.pn_details);
            case "settings": return glyph + "  " + c.getString(com.limelight.R.string.pn_keys_a_settings);
            case "quick": return glyph + "  " + c.getString(com.limelight.R.string.pn_keys_a_quick);
            case "mode": return glyph + "  " + c.getString(com.limelight.R.string.pn_keys_a_mode);
            default: return "";
        }
    }
    public void keyAction(String key, String v) { sp.edit().putString("key_" + key, v).apply(); }
    // Screen saver (Settings › Screen saver): minutes idle before it shows (0 = off), style, dim, let the screen turn off after N minutes of it
    public int saverMin() { return sp.getInt("saver_min", 0); }
    public void saverMin(int v) { sp.edit().putInt("saver_min", v).apply(); }
    public String saverStyle() { return sp.getString("saver_style", "playnow"); }
    public void saverStyle(String v) { sp.edit().putString("saver_style", v).apply(); }
    public boolean saverDim() { return sp.getBoolean("saver_dim", true); }
    public void saverDim(boolean v) { sp.edit().putBoolean("saver_dim", v).apply(); }
    public int saverOffAfter() { return sp.getInt("saver_off", 60); }
    public void saverOffAfter(int v) { sp.edit().putInt("saver_off", v).apply(); }
    /** Button combo that opens the quick menu from other apps (needs the accessibility switch) */
    public String otherAppCombo() { return Edition.HOME ? sp.getString("qa_combo", "selstart") : "off"; }
    public void otherAppCombo(String v) { sp.edit().putString("qa_combo", v).apply(); }
    public String quickCombo() { return sp.getString("qm_combo", "off"); }
    public void quickCombo(String v) { sp.edit().putString("qm_combo", v).apply(); }
    public void sectionOrder(java.util.List<String> l) { sp.edit().putString("sec_order", android.text.TextUtils.join(",", l)).apply(); }
    public java.util.Set<String> hiddenSections() { return new java.util.HashSet<>(sp.getStringSet("sec_hidden", new java.util.HashSet<>())); }
    public void hiddenSections(java.util.Set<String> s) { sp.edit().putStringSet("sec_hidden", new java.util.HashSet<>(s)).apply(); }
    public static boolean sectionFixed(String id) { return "home".equals(id) || "settings".equals(id); }
    public String sectionsSig() { return sp.getString("sec_order", "") + "/" + new java.util.TreeSet<>(hiddenSections()) + "/" + sp.getString("sec_cats", ""); }

    /** Droid search bar: shown, width 40–100 %. */
    public boolean droidSearch() { return sp.getBoolean("droid_search", true); }
    public void droidSearch(boolean v) { sp.edit().putBoolean("droid_search", v).apply(); }
    public int droidSearchWidth() { return sp.getInt("droid_search_w", 100); }
    public void droidSearchWidth(int v) { sp.edit().putInt("droid_search_w", Math.max(40, Math.min(100, v))).apply(); }
    public void dock(boolean v) { sp.edit().putBoolean("droid_dock", v).apply(); }
    public int dockCount() { return sp.getInt("droid_dock_n", 5); }
    public void dockCount(int v) { sp.edit().putInt("droid_dock_n", v).apply(); }
    /** grid / list */
    public String drawerStyle() { return sp.getString("droid_drawer", "grid"); }
    public void drawerStyle(String v) { sp.edit().putString("droid_drawer", v).apply(); }
    public java.util.Set<String> hiddenApps() { return new java.util.HashSet<>(sp.getStringSet("droid_hidden", new java.util.HashSet<>())); }
    public void hiddenApps(java.util.Set<String> v) { sp.edit().putStringSet("droid_hidden", v).apply(); }
    public boolean homeLock() { return sp.getBoolean("droid_lock", false); }
    public void homeLock(boolean v) { sp.edit().putBoolean("droid_lock", v).apply(); }
    /** drawer / none */
    public String swipeUp() { return sp.getString("g_up", "drawer"); }
    public void swipeUp(String v) { sp.edit().putString("g_up", v).apply(); }
    /** notifications / search / none */
    public String swipeDown() { return sp.getString("g_down", "notifications"); }
    public void swipeDown(String v) { sp.edit().putString("g_down", v).apply(); }
    /** none / lock / settings / play */
    public String doubleTap() { return sp.getString("g_dtap", "none"); }
    public void doubleTap(String v) { sp.edit().putString("g_dtap", v).apply(); }
    /** wallpaper dim in percent */
    public int wallDim() { return sp.getInt("droid_dim", 20); }
    public void wallDim(int v) { sp.edit().putInt("droid_dim", v).apply(); }
    public float fontScale() { return sp.getFloat("droid_font", 1f); }
    public void fontScale(float v) { sp.edit().putFloat("droid_font", v).apply(); }
    /** animation duration multiplier: 0.5 fast … 1.5 slow, 0 = off */
    public float animSpeed() { return sp.getFloat("droid_anim", 1f); }
    public void animSpeed(float v) { sp.edit().putFloat("droid_anim", v).apply(); }
    public String iconPack() { return sp.getString("droid_iconpack", ""); }
    public void iconPack(String v) { sp.edit().putString("droid_iconpack", v).apply(); }
    public String droidLayout() { return sp.getString("droid_layout", ""); }
    public void droidLayout(String v) { sp.edit().putString("droid_layout", v).apply(); }
    public java.util.List<String> droidRecents() {
        String s = sp.getString("droid_recent", "");
        return s.isEmpty() ? new java.util.ArrayList<>() : new java.util.ArrayList<>(java.util.Arrays.asList(s.split("\n")));
    }
    public void droidLaunched(String comp) {
        java.util.List<String> l = droidRecents();
        l.remove(comp);
        l.add(0, comp);
        while (l.size() > 30) l.remove(l.size() - 1);
        sp.edit().putString("droid_recent", android.text.TextUtils.join("\n", l)).apply();
    }
    /** every launcher setting, for backup */
    public java.util.Map<String, ?> all() { return sp.getAll(); }
    public void uiFps(int v) { sp.edit().putInt("ui_fps", v).apply(); }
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
