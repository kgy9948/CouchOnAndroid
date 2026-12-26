package com.namulabs.playnow;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import com.limelight.BuildConfig;
import com.limelight.R;
import com.limelight.preferences.AddComputerManually;
import com.limelight.preferences.StreamSettings;
import com.namulabs.playnow.data.Catalog;
import com.namulabs.playnow.data.RomSource;
import com.namulabs.playnow.skins.Skin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Launcher settings, with shortcuts into Android Settings. */
public class SettingsActivity extends SettingsBase {
    private Catalog catalog;

    @Override protected int titleRes() { return R.string.pn_sec_settings; }

    private final Runnable musicOff = HomeMusic::away;
    /** Play the chosen home music for a few seconds here in settings */
    private void musicPreview() {
        if (!prefs.homeMusic()) return;
        HomeMusic.home(this);
        getWindow().getDecorView().removeCallbacks(musicOff);
        getWindow().getDecorView().postDelayed(musicOff, 6000);
    }

    /** A lab that changes Android system settings: say what changes, the risks and how to undo; needs WRITE_SECURE_SETTINGS */
    private void warnSystemLab(String id, int title) {
        String msg = getString(Labs.NOANIM.equals(id) ? R.string.pn_lab_noanim_warn : R.string.pn_lab_noscan_warn);
        boolean can = Labs.canWriteSecure(this);
        if (!can) msg += "\n\n" + getString(R.string.pn_lab_need_adb) + "\n" + Labs.ADB_GRANT;
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("⚠ " + getString(title)).setMessage(msg)
                .setNegativeButton(R.string.pn_cancel, (d, w) -> refresh())
                .setOnCancelListener(d -> refresh());
        if (can) b.setPositiveButton(R.string.pn_lab_understood, (d, w) -> { Labs.set(this, id, true); refresh(); });
        else b.setPositiveButton(R.string.pn_lab_copy_adb, (d, w) -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("adb", Labs.ADB_GRANT));
            refresh();
        });
        b.show();
    }

    @Override protected void build() {
        catalog = new Catalog(this);

        header(R.string.pn_set_look);
        toggle(R.string.pn_set_hints, prefs::buttonHints, prefs::buttonHints);
        String[] sc = {"80", "90", "100", "110", "125", "140", "150"};
        String[] scl = new String[sc.length];
        for (int i = 0; i < sc.length; i++) scl[i] = sc[i] + "%" + ("100".equals(sc[i]) ? " · " + getString(R.string.pn_scale_default) : "");
        choice(R.string.pn_set_scale, scl, sc, () -> String.valueOf(prefs.uiScale()), v -> { prefs.uiScale(Integer.parseInt(v)); recreate(); });
        String[] skinLabels = new String[Prefs.SKINS.size()];
        for (int i = 0; i < skinLabels.length; i++) skinLabels[i] = getString(Skin.labelOf(Prefs.SKINS.get(i)));
        choice(R.string.pn_set_theme, new String[]{getString(R.string.pn_theme_dark), getString(R.string.pn_theme_light), getString(R.string.pn_theme_auto),
                        getString(R.string.pn_theme_cross), getString(R.string.pn_theme_metro), getString(R.string.pn_theme_hybrid), getString(R.string.pn_theme_compact)},
                Prefs.THEMES, prefs::mainTheme, v -> { prefs.mainTheme(v); recreate(); });
        choice(R.string.pn_set_brightness_mode, new String[]{getString(R.string.pn_theme_auto), getString(R.string.pn_theme_dark), getString(R.string.pn_theme_light)},
                new String[]{"auto", "dark", "light"}, prefs::theme, v -> { prefs.theme(v); recreate(); });
        choice(R.string.pn_set_skin, skinLabels, Prefs.SKINS.toArray(new String[0]), prefs::skin, v -> { prefs.skin(v); recreate(); });
        toggle(R.string.pn_set_boot_anim, prefs::bootAnim, prefs::bootAnim);
        toggle(R.string.pn_set_sfx, prefs::sfx, v -> { prefs.sfx(v); com.namulabs.playnow.ui.Sfx.init(this); });
        choice(R.string.pn_set_sfx_volume, new String[]{"20%", "40%", "60%", "80%", "100%"}, new String[]{"20", "40", "60", "80", "100"},
                () -> String.valueOf(Math.round(prefs.sfxVolume() / 20f) * 20), v -> { prefs.sfxVolume(Integer.parseInt(v)); com.namulabs.playnow.ui.Sfx.init(this); com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); });
        // Home music: quiet music while the Play mode home is in front
        toggle(R.string.pn_music, prefs::homeMusic, v -> { prefs.homeMusic(v); if (!v) HomeMusic.stop(); });
        String[] trL = new String[HomeMusic.TRACKS.length];
        for (int i = 0; i < trL.length; i++) trL[i] = HomeMusic.label(this, HomeMusic.TRACKS[i]);
        choice(R.string.pn_music_track, trL, HomeMusic.TRACKS, prefs::homeMusicTrack, v -> { prefs.homeMusicTrack(v); musicPreview(); });
        choice(R.string.pn_music_volume, new String[]{"20%", "35%", "50%", "70%", "100%"}, new String[]{"20", "35", "50", "70", "100"},
                () -> String.valueOf(prefs.homeMusicVolume()), v -> { prefs.homeMusicVolume(Integer.parseInt(v)); musicPreview(); });
        note(getString(R.string.pn_music_note));
        toggle(R.string.pn_set_fill_screen, prefs::fillScreen, v -> { prefs.fillScreen(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
        toggle(R.string.pn_set_hide_status, prefs::hideStatusBar, v -> { prefs.hideStatusBar(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
        toggle(R.string.pn_set_hide_nav, prefs::hideNavBar, v -> { prefs.hideNavBar(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
        row(getString(R.string.pn_set_boot_preview), null, v -> com.namulabs.playnow.ui.BootView.play(this, prefs.skin(), pal, true));
        choice(R.string.pn_set_lang, new String[]{getString(R.string.pn_lang_system), "한국어", "English"},
                new String[]{"system", "ko", "en"}, prefs::lang, v -> { prefs.lang(v); recreate(); });
        toggle(R.string.pn_set_clock24, prefs::clock24, prefs::clock24);
        choice(R.string.pn_set_motion,
                new String[]{getString(R.string.pn_motion_playnow), getString(R.string.pn_motion_big), getString(R.string.pn_motion_console), getString(R.string.pn_motion_off)},
                new String[]{"playnow", "bigscreen", "console", "off"}, prefs::motion,
                v -> { prefs.motion(v); com.namulabs.playnow.ui.Motion.init(this, v); });
        choice(R.string.pn_set_fps, new String[]{getString(R.string.pn_fps_auto, maxHz()), "30", "60", "90", "120"},
                new String[]{"0", "30", "60", "90", "120"}, () -> String.valueOf(prefs.uiFps()),
                v -> { prefs.uiFps(Integer.parseInt(v)); com.namulabs.playnow.ui.Bars.frameRate(getWindow(), prefs.uiFps()); });

        int lsTitle = Edition.HOME ? R.string.pn_ls_title : R.string.pn_ls_title_app;
        header(lsTitle);
        if (Edition.HOME) choice(R.string.pn_ls_mode, new String[]{getString(R.string.pn_droid_to_play), getString(R.string.pn_droid_to_droid)},
                new String[]{Prefs.PLAY, Prefs.DROID}, prefs::launcherMode, prefs::launcherMode);
        row(getString(lsTitle) + "  ›", null, v -> startActivity(new android.content.Intent(this, LauncherSettingsActivity.class)));

        if (Edition.HOME) {   // Home button and default home app: launcher editions only
            header(R.string.pn_set_home);
            choice(R.string.pn_set_home_mode, new String[]{getString(R.string.pn_home_deck), getString(R.string.pn_home_vita), getString(R.string.pn_home_off)},
                    new String[]{Prefs.HOME_DECK, Prefs.HOME_VITA, Prefs.HOME_OFF}, prefs::homeMode, prefs::homeMode);
            link(R.string.pn_set_make_default, new Intent(Settings.ACTION_HOME_SETTINGS));
        }

        // Screen saver (from DeckNow): the home turns into a clock after a while untouched
        header(R.string.pn_saver_title);
        String[] sMinL = {getString(R.string.pn_ls_combo_off), getString(R.string.pn_saver_min, 1), getString(R.string.pn_saver_min, 2), getString(R.string.pn_saver_min, 5),
                getString(R.string.pn_saver_min, 10), getString(R.string.pn_saver_min, 15), getString(R.string.pn_saver_min, 30)};
        String[] sMinV = {"0", "1", "2", "5", "10", "15", "30"};
        choice(R.string.pn_saver_after, sMinL, sMinV, () -> String.valueOf(prefs.saverMin()), v -> prefs.saverMin(Integer.parseInt(v)));
        note(getString(R.string.pn_saver_note));
        String[] stL = new String[Saver.STYLES.length];
        for (int i = 0; i < stL.length; i++) stL[i] = Saver.label(this, Saver.STYLES[i]);
        choice(R.string.pn_saver_style, stL, Saver.STYLES, prefs::saverStyle, prefs::saverStyle);
        toggle(R.string.pn_saver_dim, prefs::saverDim, prefs::saverDim);
        choice(R.string.pn_saver_off, new String[]{getString(R.string.pn_saver_never), getString(R.string.pn_saver_min, 30), getString(R.string.pn_saver_hour, 1), getString(R.string.pn_saver_hour, 2)},
                new String[]{"0", "30", "60", "120"}, () -> String.valueOf(prefs.saverOffAfter()), v -> prefs.saverOffAfter(Integer.parseInt(v)));
        note(getString(R.string.pn_saver_off_note));
        row(getString(R.string.pn_saver_preview), null, v -> Saver.show(this, prefs, prefs.saverStyle(), null));

        if (Edition.DUAL) displaySettings();   // second screen · TV: Duo only

        header(R.string.pn_pad_title);
        link(R.string.pn_pad_open, new Intent(this, ControllersActivity.class));

        // Shortcuts: a guide to every button, with the changeable ones changeable here
        header(R.string.pn_keys_title);
        String[] actL = Edition.HOME
                ? new String[]{getString(R.string.pn_keys_a_settings), getString(R.string.pn_keys_a_quick), getString(R.string.pn_keys_a_mode),
                        getString(R.string.pn_keys_a_fav), getString(R.string.pn_keys_a_details), getString(R.string.pn_ls_combo_off)}
                : new String[]{getString(R.string.pn_keys_a_settings), getString(R.string.pn_keys_a_quick),
                        getString(R.string.pn_keys_a_fav), getString(R.string.pn_keys_a_details), getString(R.string.pn_ls_combo_off)};
        String[] actV = Edition.HOME ? new String[]{"settings", "quick", "mode", "fav", "details", "off"} : new String[]{"settings", "quick", "fav", "details", "off"};
        note(getString(R.string.pn_keys_note));
        if (Edition.HOME) choice(R.string.pn_ls_combo, new String[]{"L3 + R3", "SELECT + START", "LB + RB", "LB + RB + SELECT", getString(R.string.pn_ls_combo_off)},
                Prefs.COMBOS, prefs::modeCombo, v -> { prefs.modeCombo(v); warnComboClash(); });
        choice(R.string.pn_ls_qcombo, new String[]{getString(R.string.pn_ls_combo_off), "SELECT", "L3", "R3", "SELECT + START", "LB + RB", "LB + RB + SELECT"},
                Prefs.QCOMBOS, prefs::quickCombo, v -> { prefs.quickCombo(v); warnComboClash(); });
        if (Edition.HOME) {   // quick menu from other apps (accessibility: key events only) — launcher editions
            row(getString(R.string.pn_qa_title), () -> getString(QuickAccessService.enabled(this) ? R.string.pn_qa_on : R.string.pn_qa_off),
                    v -> { try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) {} });
            choice(R.string.pn_qa_combo, new String[]{"SELECT + START", "LB + RB", "LB + RB + SELECT", "L3 + R3", "SELECT", getString(R.string.pn_ls_combo_off)},
                    new String[]{"selstart", "lbrb", "lbrbsel", "l3r3", "select", "off"}, prefs::otherAppCombo, prefs::otherAppCombo);
            note(getString(R.string.pn_qa_note));
        }
        android.content.SharedPreferences dsp = android.preference.PreferenceManager.getDefaultSharedPreferences(this);
        choice(R.string.pn_ss_menu_combo, new String[]{"LB + RB + START", "SELECT + START", "LB + RB + SELECT", "L3 + R3", "SELECT + R3", getString(R.string.pn_ls_combo_off)},
                new String[]{"lbrbstart", "selstart", "lbrbselect", "l3r3", "selr3", "off"},
                () -> dsp.getString("pn_menu_combo", "lbrbstart"), v -> dsp.edit().putString("pn_menu_combo", v).apply());
        choice(R.string.pn_keys_select, actL, actV, () -> prefs.keyAction("select"), v -> prefs.keyAction("select", v));
        choice(R.string.pn_keys_x, actL, actV, () -> prefs.keyAction("x"), v -> prefs.keyAction("x", v));
        choice(R.string.pn_keys_y, actL, actV, () -> prefs.keyAction("y"), v -> prefs.keyAction("y", v));
        row(getString(R.string.pn_keys_fixed), () -> getString(R.string.pn_keys_fixed_list), null);

        header(R.string.pn_set_stream);
        toggle(R.string.pn_set_auto_connect, prefs::autoConnect, prefs::autoConnect);
        link(R.string.pn_set_stream_settings, new Intent(this, StreamSettingsActivity.class));
        link(R.string.pn_set_stream_advanced, new Intent(this, StreamSettings.class));
        row(getString(R.string.pn_add_pc), null, v -> AddPcSheet.show(this, dialog(), d -> android.widget.Toast.makeText(this, R.string.pn_addpc_added, android.widget.Toast.LENGTH_SHORT).show()));

        header(R.string.pn_set_retro);
        row(R.string.pn_set_rom_folders, () -> String.valueOf(prefs.romFolders().size()), v -> editFolders());
        row(R.string.pn_set_add_folder, null, v -> LauncherActivity.pickRomFolder(this));
        row(R.string.pn_set_rescan, () -> catalog.scanning() ? getString(R.string.pn_set_scanning) : getString(R.string.pn_set_found_roms, catalog.romCount()), v -> {
            catalog.rescanRoms(this::refresh);
            refresh();
        });
        row(R.string.pn_set_emulators, null, v -> chooseSystem());

        header(R.string.pn_set_apps);
        toggle(R.string.pn_set_show_system, prefs::showSystemApps, prefs::showSystemApps);
        row(R.string.pn_set_hidden, () -> String.valueOf(prefs.hidden().size()), v -> {
            prefs.hidden(new java.util.HashSet<>());
            Toast.makeText(this, R.string.pn_set_unhide_all, Toast.LENGTH_SHORT).show();
            refresh();
        });

        header(R.string.pn_set_android);
        row(getString(R.string.pn_setup_again), null, v -> startActivity(new Intent(this, SetupActivity.class)));
        row(getString(R.string.pn_sys_title), null, v -> startActivity(new Intent(this, SystemSettingsActivity.class)));
        link(R.string.pn_set_android_settings, new Intent(Settings.ACTION_SETTINGS));
        if (Edition.HOME) row(getString(R.string.pn_exit_title), null, v -> ExitHome.show(this));

        header(R.string.pn_upd_title);
        row(getString(R.string.pn_upd_version), () -> "v" + Updater.current() + "  ·  " + Edition.NAME, v -> {});
        row(getString(R.string.pn_upd_check), () -> updStatus, v -> checkUpdate());
        toggle(R.string.pn_upd_auto, () -> Updater.auto(this), v -> Updater.auto(this, v));
        toggle(R.string.pn_upd_reopen, () -> AfterUpdate.on(this), v -> AfterUpdate.setOn(this, v));
        toggle(R.string.pn_upd_previews, () -> Updater.previews(this), v -> Updater.previews(this, v));
        link(R.string.pn_upd_all, new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + Updater.REPO + "/releases")));
        row(getString(R.string.pn_warn_again), null, v -> FreeDroidWarn.again(this, () -> pal));
        note(getString(R.string.pn_warn_credit));

        // ── 실험실 ──
        header(R.string.pn_labs);
        note(getString(R.string.pn_labs_warn));
        int[][] labs = {{R.string.pn_lab_dnd, R.string.pn_lab_dnd_d}, {R.string.pn_lab_bright, R.string.pn_lab_bright_d},
                {R.string.pn_lab_sustain, R.string.pn_lab_sustain_d}, {R.string.pn_lab_notouch, R.string.pn_lab_notouch_d},
                {R.string.pn_lab_bubble, R.string.pn_lab_bubble_d},
                {R.string.pn_lab_noanim, R.string.pn_lab_noanim_d}, {R.string.pn_lab_noscan, R.string.pn_lab_noscan_d},
                {R.string.pn_lab_wifill, R.string.pn_lab_wifill_d}};
        for (int i = 0; i < Labs.ALL.length; i++) {
            final String id = Labs.ALL[i];
            final int[] t = labs[i];
            toggle(t[0], () -> Labs.on(this, id), v -> {
                if (v && Labs.system(id)) { warnSystemLab(id, t[0]); return; }   // warn first; turned on only after "I understand"
                Labs.set(this, id, v);
                if (v && Labs.DND.equals(id) && !Permissions.canDnd(this)) Permissions.grantDnd(this);   // needs Do Not Disturb access
                if (v && Labs.BUBBLE.equals(id) && !Bubble.allowed(this)) Permissions.grantOverlay(this);   // needs "Display over other apps"
            });
            note(getString(t[1]));
        }
        row(getString(R.string.pn_lab_restore), null, v -> new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.pn_lab_restore).setMessage(R.string.pn_lab_restore_msg)
                .setPositiveButton(R.string.pn_lab_restore, (d, w) -> { Labs.restoreAll(this); refresh(); })
                .setNegativeButton(R.string.pn_cancel, null).show());

        header(R.string.pn_set_about);
        note(getString(Edition.HOME ? R.string.pn_about_text : R.string.pn_about_text_app) + "\n\n" + Edition.NAME + "  v" + BuildConfig.VERSION_NAME);
        link(R.string.pn_set_about, new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kgy9948/CouchOnAndroid")));
    }

    /** Second screen · TV (Duo) */
    private void displaySettings() {
        header(R.string.pn_set_displays);
        choice(R.string.pn_set_display_role, new String[]{getString(R.string.pn_display_auto), getString(R.string.pn_display_dual), getString(R.string.pn_display_tv), getString(R.string.pn_display_off)},
                new String[]{Prefs.DISPLAY_AUTO, Prefs.DISPLAY_DUAL, Prefs.DISPLAY_TV, Prefs.DISPLAY_OFF}, prefs::displayRole, prefs::displayRole);
        {   // which display, when there are several
            android.hardware.display.DisplayManager dm = (android.hardware.display.DisplayManager) getSystemService(DISPLAY_SERVICE);
            java.util.List<String> names = new java.util.ArrayList<>(), vals = new java.util.ArrayList<>();
            names.add(getString(R.string.pn_d2_first)); vals.add("");
            for (android.view.Display d : dm.getDisplays(android.hardware.display.DisplayManager.DISPLAY_CATEGORY_PRESENTATION))
                if (d.getDisplayId() != android.view.Display.DEFAULT_DISPLAY) {
                    android.graphics.Point sz = new android.graphics.Point(); d.getRealSize(sz);
                    names.add(d.getName() + "  ·  " + sz.x + "×" + sz.y + "  " + Math.round(d.getRefreshRate()) + "Hz"); vals.add(d.getName());
                }
            if (!vals.contains(prefs.display2Pick())) { names.add(prefs.display2Pick() + "  (" + getString(R.string.pn_d2_absent) + ")"); vals.add(prefs.display2Pick()); }
            choice(R.string.pn_d2_pick, names.toArray(new String[0]), vals.toArray(new String[0]), prefs::display2Pick, prefs::display2Pick);
        }
        String[] d2s = {"0", "70", "80", "90", "100", "110", "125", "150", "175", "200"};
        String[] d2l = new String[d2s.length];
        for (int i = 0; i < d2s.length; i++) d2l[i] = "0".equals(d2s[i]) ? getString(R.string.pn_d2_auto) : d2s[i] + "%";
        choice(R.string.pn_d2_scale, d2l, d2s, () -> String.valueOf(prefs.display2Scale()), v -> prefs.display2Scale(Integer.parseInt(v)));
        String[] wd = {"100", "90", "80", "70", "60", "50"};
        choice(R.string.pn_d2_width, pct(wd), wd, () -> String.valueOf(prefs.display2Width()), v -> prefs.display2Width(Integer.parseInt(v)));
        String[] mg = {"0", "2", "4", "6", "8", "10"};
        choice(R.string.pn_d2_margin, pct(mg), mg, () -> String.valueOf(prefs.display2Margin()), v -> prefs.display2Margin(Integer.parseInt(v)));
        String[] dm2 = {"0", "20", "40", "60"};
        choice(R.string.pn_d2_dim, pct(dm2), dm2, () -> String.valueOf(prefs.display2Dim()), v -> prefs.display2Dim(Integer.parseInt(v)));
        choice(R.string.pn_d2_pad, new String[]{getString(R.string.pn_d2_pad_tv), getString(R.string.pn_d2_pad_main)}, new String[]{"tv", "main"}, prefs::display2Pad, prefs::display2Pad);
        choice(R.string.pn_d2_main, new String[]{getString(R.string.pn_d2_main_remote), getString(R.string.pn_d2_main_blank)}, new String[]{"remote", "blank"}, prefs::display2Main, prefs::display2Main);
        choice(R.string.pn_d2_companion, new String[]{getString(R.string.pn_d2_comp_info), getString(R.string.pn_d2_comp_blank)}, new String[]{"info", "blank"}, prefs::display2Companion, prefs::display2Companion);
        toggle(R.string.pn_d2_awake, prefs::display2Awake, prefs::display2Awake);
        // which screen apps open on · apps to open by themselves when the screen connects
        choice(R.string.pn_scr_setting, new String[]{getString(R.string.pn_scr_auto), getString(R.string.pn_scr_main), getString(R.string.pn_scr_second), getString(R.string.pn_scr_ask)},
                new String[]{"auto", "main", "second", "ask"}, prefs::appScreen, prefs::appScreen);
        note(getString(R.string.pn_scr_note));
        {
            android.content.pm.PackageManager pm = getPackageManager();
            Intent li = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            java.util.List<android.content.pm.ResolveInfo> apps = pm.queryIntentActivities(li, 0);
            java.util.Collections.sort(apps, (x, y) -> String.valueOf(x.loadLabel(pm)).compareToIgnoreCase(String.valueOf(y.loadLabel(pm))));
            java.util.List<String> an = new java.util.ArrayList<>(), av = new java.util.ArrayList<>();
            an.add(getString(R.string.pn_scr_none)); av.add("");
            for (android.content.pm.ResolveInfo ri : apps) { if (getPackageName().equals(ri.activityInfo.packageName)) continue; an.add(String.valueOf(ri.loadLabel(pm))); av.add(ri.activityInfo.packageName); }
            choice(R.string.pn_scr_tv_app, an.toArray(new String[0]), av.toArray(new String[0]), prefs::display2App, prefs::display2App);
            choice(R.string.pn_scr_main_app, an.toArray(new String[0]), av.toArray(new String[0]), prefs::display2MainApp, prefs::display2MainApp);
        }
        row(R.string.pn_d2_system, null, v -> { try { startActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS)); } catch (Exception ignored) {} });
        note(getString(R.string.pn_d2_note));
    }

    private String updStatus = "";

    private void checkUpdate() {
        updStatus = getString(R.string.pn_upd_checking);
        refresh();
        Updater.check(this, (r, err) -> {
            if (err != null) updStatus = getString(R.string.pn_upd_failed, err);
            else if (r == null) updStatus = getString(R.string.pn_upd_latest);
            else { updStatus = "v" + r.version; Updater.offer(this, r, false); }
            refresh();
        });
    }

    private void editFolders() {
        List<String> folders = new ArrayList<>(prefs.romFolders());
        if (folders.isEmpty()) { LauncherActivity.pickRomFolder(this); return; }
        String[] labels = new String[folders.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = "✕  " + Uri.decode(Uri.parse(folders.get(i)).getLastPathSegment());
        dialog().setTitle(R.string.pn_set_rom_folders).setItems(labels, (d, w) -> {
            Set<String> f = prefs.romFolders();
            f.remove(folders.get(w));
            prefs.romFolders(f);
            try { getContentResolver().releasePersistableUriPermission(Uri.parse(folders.get(w)), Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            catalog.rescanRoms(this::refresh);
        }).setPositiveButton(R.string.pn_set_add_folder, (d, w) -> LauncherActivity.pickRomFolder(this)).show();
    }

    private void chooseSystem() {
        List<String> ids = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Map.Entry<String, String[]> e : RomSource.SYSTEMS.entrySet()) {
            ids.add(e.getKey());
            String emu = prefs.emulatorFor(e.getKey());
            labels.add(RomSource.systemName(e.getKey()) + (emu == null ? "" : "  →  " + emu));
        }
        dialog().setTitle(R.string.pn_set_emulators).setItems(labels.toArray(new String[0]), (d, w) -> {
            com.namulabs.playnow.model.Tile fake = new com.namulabs.playnow.model.Tile(com.namulabs.playnow.model.Tile.Kind.ROM, "x", "x");
            fake.system = ids.get(w);
            List<String> pkgs = new ArrayList<>();
            List<String> names = new ArrayList<>();
            pkgs.add(null);
            names.add(getString(R.string.pn_system_default));
            for (String[] e : com.namulabs.playnow.data.AppSource.EMULATORS) {
                if (!com.namulabs.playnow.data.AppSource.installed(this, e[0])) continue;
                if (!"*".equals(e[1]) && !("," + e[1] + ",").contains("," + fake.system + ",")) continue;
                pkgs.add(e[0]);
                String n = e[0];
                try { n = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(e[0], 0)).toString(); } catch (Exception ignored) {}
                names.add(n);
            }
            dialog().setTitle(RomSource.systemName(fake.system)).setItems(names.toArray(new String[0]), (d2, w2) -> prefs.emulatorFor(fake.system, pkgs.get(w2))).show();
        }).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (!LauncherActivity.onTreeResult(this, catalog, req, res, data)) super.onActivityResult(req, res, data);
        refresh();
    }

    private int maxHz() {
        float best = 60;
        try { for (android.view.Display.Mode m : getWindowManager().getDefaultDisplay().getSupportedModes()) best = Math.max(best, m.getRefreshRate()); } catch (Throwable ignored) {}
        return Math.round(best);
    }

    private static String[] pct(String[] v) {
        String[] r = new String[v.length];
        for (int i = 0; i < v.length; i++) r[i] = v[i] + "%";
        return r;
    }
}
