package com.namulabs.playnow;

import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.preferences.AddComputerManually;

/**
 * First-run setup: look (theme, animations, boot animation), home and screen, permissions for changing
 * Android settings, and connecting a PC. Shown once on the first start; Settings › Run setup again.
 */
public class SetupActivity extends SettingsBase {
    /** The pages this edition shows (2 = second screen · TV: Duo only) */
    private static final int[] PAGES = Edition.DUAL ? new int[]{0, 1, 2, 3, 4, 5, 6, 7} : new int[]{0, 1, 3, 4, 5, 6, 7};
    private static final int STEPS = PAGES.length;
    private int step;

    @Override protected int titleRes() { return R.string.pn_setup_title; }

    // Seen once = done: leaving midway (Home button, an update restarting the app) must not bring it back every launch.
    // It can always be run again from Settings › Run setup again.
    @Override protected void build() { prefs.setupDone(true); show(0); }

    @Override protected boolean categorize() { return false; }   // its own step pages

    @Override protected void onResume() {
        super.onResume();
        if (list != null && PAGES[step] == 4) show(step);   // permission states after coming back
    }

    private void show(int s) {
        step = s;
        list.removeAllViews();
        TextView title = new TextView(this);
        title.setText(getString(R.string.pn_setup_step, s + 1, STEPS) + "  ·  " + getString(stepTitle(PAGES[s])));
        title.setTextSize(24);
        title.setTypeface(pal.title);
        title.setTextColor(pal.text);
        title.setPadding(px(6), px(4), 0, px(4));
        list.addView(title);

        switch (PAGES[s]) {
            case 0:
                note(getString(R.string.pn_setup_welcome));
                header(R.string.pn_set_look);
                choice(R.string.pn_set_theme, new String[]{getString(R.string.pn_theme_dark), getString(R.string.pn_theme_light), getString(R.string.pn_theme_auto),
                                getString(R.string.pn_theme_cross), getString(R.string.pn_theme_metro), getString(R.string.pn_theme_hybrid), getString(R.string.pn_theme_compact)},
                        Prefs.THEMES, prefs::mainTheme, prefs::mainTheme);
                choice(R.string.pn_set_motion,
                        new String[]{getString(R.string.pn_motion_playnow), getString(R.string.pn_motion_big), getString(R.string.pn_motion_console), getString(R.string.pn_motion_off)},
                        new String[]{"playnow", "bigscreen", "console", "off"}, prefs::motion, prefs::motion);
                toggle(R.string.pn_set_boot_anim, prefs::bootAnim, prefs::bootAnim);
                toggle(R.string.pn_set_sfx, prefs::sfx, v -> { prefs.sfx(v); com.namulabs.playnow.ui.Sfx.init(this); });
                row(getString(R.string.pn_set_boot_preview), null, v -> com.namulabs.playnow.ui.BootView.play(this, prefs.skin(), Palette.of(prefs.skin(), prefs.dark(this)), true));
                // home music (quiet music on the Play mode home)
                toggle(R.string.pn_music, prefs::homeMusic, v -> { prefs.homeMusic(v); if (!v) HomeMusic.stop(); });
                String[] trL = new String[HomeMusic.TRACKS.length];
                for (int i = 0; i < trL.length; i++) trL[i] = HomeMusic.label(this, HomeMusic.TRACKS[i]);
                choice(R.string.pn_music_track, trL, HomeMusic.TRACKS, prefs::homeMusicTrack, prefs::homeMusicTrack);
                break;
            case 1:
                if (Edition.HOME) {   // Play / Droid: launcher editions only
                    header(R.string.pn_setup_mode);
                    choice(R.string.pn_setup_mode, new String[]{getString(R.string.pn_setup_mode_play), getString(R.string.pn_setup_mode_droid)},
                            new String[]{Prefs.PLAY, Prefs.DROID}, prefs::launcherMode, v -> { prefs.launcherMode(v); prefs.bootMode(v); });
                    note(prefs.withCombo(getString(R.string.pn_setup_mode_note)));
                }
                // No "make PlayNow the home app" here: it stays in Settings › Make PlayNow the home app.
                header(R.string.pn_setup_screen);
                toggle(R.string.pn_set_fill_screen, prefs::fillScreen, v -> { prefs.fillScreen(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
                toggle(R.string.pn_set_hide_status, prefs::hideStatusBar, v -> { prefs.hideStatusBar(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
                toggle(R.string.pn_set_hide_nav, prefs::hideNavBar, v -> { prefs.hideNavBar(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
                header(R.string.pn_setup_start);
                if (Edition.HOME) {   // open on boot · over the lock screen: launcher editions only
                    toggle(R.string.pn_ls_open_boot, prefs::openOnBoot, v -> { prefs.openOnBoot(v); if (v && !Permissions.canOverlay(this)) Permissions.grantOverlay(this); });
                    toggle(R.string.pn_ls_show_lock, prefs::showOnLock, prefs::showOnLock);
                }
                String[] sMinL = {getString(R.string.pn_ls_combo_off), getString(R.string.pn_saver_min, 2), getString(R.string.pn_saver_min, 5), getString(R.string.pn_saver_min, 10)};
                choice(R.string.pn_saver_after, sMinL, new String[]{"0", "2", "5", "10"}, () -> String.valueOf(prefs.saverMin()), v -> prefs.saverMin(Integer.parseInt(v)));
                break;
            case 2:
                // second screen / TV: dual-screen devices and an external monitor
                note(getString(R.string.pn_setup_d2_note));
                choice(R.string.pn_set_display_role, new String[]{getString(R.string.pn_display_auto), getString(R.string.pn_display_dual), getString(R.string.pn_display_tv), getString(R.string.pn_display_off)},
                        new String[]{Prefs.DISPLAY_AUTO, Prefs.DISPLAY_DUAL, Prefs.DISPLAY_TV, Prefs.DISPLAY_OFF}, prefs::displayRole, prefs::displayRole);
                choice(R.string.pn_scr_setting, new String[]{getString(R.string.pn_scr_auto), getString(R.string.pn_scr_main), getString(R.string.pn_scr_second), getString(R.string.pn_scr_ask)},
                        new String[]{"auto", "main", "second", "ask"}, prefs::appScreen, prefs::appScreen);
                note(getString(R.string.pn_scr_note));
                break;
            case 3:
                // controller and shortcuts (same values as Settings › Shortcuts)
                note(getString(R.string.pn_keys_note));
                if (Edition.HOME) choice(R.string.pn_ls_combo, new String[]{"L3 + R3", "SELECT + START", "LB + RB", "LB + RB + SELECT", getString(R.string.pn_ls_combo_off)},
                        Prefs.COMBOS, prefs::modeCombo, v -> { prefs.modeCombo(v); warnComboClash(); });
                choice(R.string.pn_ls_qcombo, new String[]{getString(R.string.pn_ls_combo_off), "SELECT", "L3", "R3", "SELECT + START", "LB + RB", "LB + RB + SELECT"},
                        Prefs.QCOMBOS, prefs::quickCombo, v -> { prefs.quickCombo(v); warnComboClash(); });
                link(R.string.pn_pad_open, new Intent(this, ControllersActivity.class));
                break;
            case 4:
                note(getString(R.string.pn_setup_perm_note));
                Permissions.rows(this, (t, state, grant) -> row(getString(t), state::get, v -> grant.run()));
                break;
            case 5:
                note(getString(R.string.pn_setup_pc_note));
                row(getString(R.string.pn_setup_pc_find), null, v -> { prefs.setupOpenStream(true); finishSetup(); });
                row(getString(R.string.pn_setup_pc_manual), null, v -> AddPcSheet.show(this, null, d -> android.widget.Toast.makeText(this, R.string.pn_addpc_added, android.widget.Toast.LENGTH_SHORT).show()));
                link(R.string.pn_setup_pc_get, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/kgy9948/PlayNow/releases")));
                toggle(R.string.pn_now_toggle, prefs::nowControl, prefs::nowControl);
                break;
            case 6:
                // Labs: unstable features, all off; the ones that change Android settings stay in Settings › Labs with their warning
                note(getString(R.string.pn_labs_warn));
                toggle(R.string.pn_lab_wifill, () -> Labs.on(this, Labs.WIFILL), v -> Labs.set(this, Labs.WIFILL, v));
                toggle(R.string.pn_lab_sustain, () -> Labs.on(this, Labs.SUSTAIN), v -> Labs.set(this, Labs.SUSTAIN, v));
                toggle(R.string.pn_lab_bright, () -> Labs.on(this, Labs.BRIGHT), v -> Labs.set(this, Labs.BRIGHT, v));
                note(getString(R.string.pn_setup_labs_more));
                break;
            default:
                note(getString(R.string.pn_setup_done_note));
                break;
        }

        header(R.string.pn_setup_nav);
        if (s < STEPS - 1) row(getString(R.string.pn_setup_next) + "  ›", null, v -> show(step + 1));
        else row(getString(R.string.pn_setup_finish) + "  ✓", null, v -> finishSetup());
        if (s > 0) row("‹  " + getString(R.string.pn_setup_back), null, v -> show(step - 1));
        if (s < STEPS - 1) row(getString(R.string.pn_setup_skip), null, v -> finishSetup());
        list.post(() -> {
            View f = com.namulabs.playnow.ui.KeyNav.firstFocusable(list);
            if (f != null) f.requestFocus();
        });
        com.namulabs.playnow.ui.Motion.screenIn(list);
    }

    private int stepTitle(int s) {
        switch (s) {
            case 0: return R.string.pn_set_look;
            case 1: return R.string.pn_setup_home;
            case 2: return R.string.pn_setup_d2;
            case 3: return R.string.pn_keys_title;
            case 4: return R.string.pn_perm_title;
            case 5: return R.string.pn_setup_pc;
            case 6: return R.string.pn_labs;
            default: return R.string.pn_setup_ready;
        }
    }

    private void finishSetup() {
        prefs.setupDone(true);
        finish();
    }

    @Override public void onBackPressed() {
        if (step > 0) show(step - 1);
        else finishSetup();
    }

}
