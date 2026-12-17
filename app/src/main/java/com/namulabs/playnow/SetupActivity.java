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
    private static final int STEPS = 5;
    private int step;

    @Override protected int titleRes() { return R.string.pn_setup_title; }

    // Seen once = done: leaving midway (Home button, an update restarting the app) must not bring it back every launch.
    // It can always be run again from Settings › Run setup again.
    @Override protected void build() { prefs.setupDone(true); show(0); }

    @Override protected boolean categorize() { return false; }   // its own step pages

    @Override protected void onResume() {
        super.onResume();
        if (list != null && step == 2) show(step);   // permission states after coming back
    }

    private void show(int s) {
        step = s;
        list.removeAllViews();
        TextView title = new TextView(this);
        title.setText(getString(R.string.pn_setup_step, s + 1, STEPS) + "  ·  " + getString(stepTitle(s)));
        title.setTextSize(24);
        title.setTypeface(pal.title);
        title.setTextColor(pal.text);
        title.setPadding(px(6), px(4), 0, px(4));
        list.addView(title);

        switch (s) {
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
                break;
            case 1:
                header(R.string.pn_setup_mode);
                choice(R.string.pn_setup_mode, new String[]{getString(R.string.pn_setup_mode_play), getString(R.string.pn_setup_mode_droid)},
                        new String[]{Prefs.PLAY, Prefs.DROID}, prefs::launcherMode, prefs::launcherMode);
                note(prefs.withCombo(getString(R.string.pn_setup_mode_note)));
                note(getString(R.string.pn_setup_home_note));
                row(getString(R.string.pn_perm_home), () -> getString(Permissions.isHome(this) ? R.string.pn_perm_ok : R.string.pn_perm_tap), v -> Permissions.requestHome(this));
                header(R.string.pn_setup_screen);
                toggle(R.string.pn_set_fill_screen, prefs::fillScreen, v -> { prefs.fillScreen(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
                toggle(R.string.pn_set_hide_status, prefs::hideStatusBar, v -> { prefs.hideStatusBar(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
                toggle(R.string.pn_set_hide_nav, prefs::hideNavBar, v -> { prefs.hideNavBar(v); com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs); });
                break;
            case 2:
                note(getString(R.string.pn_setup_perm_note));
                Permissions.rows(this, (t, state, grant) -> row(getString(t), state::get, v -> grant.run()));
                break;
            case 3:
                note(getString(R.string.pn_setup_pc_note));
                row(getString(R.string.pn_setup_pc_find), null, v -> { prefs.setupOpenStream(true); finishSetup(); });
                row(getString(R.string.pn_setup_pc_manual), null, v -> AddPcSheet.show(this, null, d -> android.widget.Toast.makeText(this, R.string.pn_addpc_added, android.widget.Toast.LENGTH_SHORT).show()));
                link(R.string.pn_setup_pc_get, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/kgy9948/PlayNow/releases")));
                toggle(R.string.pn_now_toggle, prefs::nowControl, prefs::nowControl);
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
            case 2: return R.string.pn_perm_title;
            case 3: return R.string.pn_setup_pc;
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
