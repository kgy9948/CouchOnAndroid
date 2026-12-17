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

    @Override protected void build() {
        catalog = new Catalog(this);

        header(R.string.pn_set_look);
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

        header(R.string.pn_set_home);
        choice(R.string.pn_set_home_mode, new String[]{getString(R.string.pn_home_deck), getString(R.string.pn_home_vita), getString(R.string.pn_home_off)},
                new String[]{Prefs.HOME_DECK, Prefs.HOME_VITA, Prefs.HOME_OFF}, prefs::homeMode, prefs::homeMode);
        link(R.string.pn_set_make_default, new Intent(Settings.ACTION_HOME_SETTINGS));

        header(R.string.pn_set_displays);
        choice(R.string.pn_set_display_role, new String[]{getString(R.string.pn_display_auto), getString(R.string.pn_display_dual), getString(R.string.pn_display_tv), getString(R.string.pn_display_off)},
                new String[]{Prefs.DISPLAY_AUTO, Prefs.DISPLAY_DUAL, Prefs.DISPLAY_TV, Prefs.DISPLAY_OFF}, prefs::displayRole, prefs::displayRole);

        header(R.string.pn_pad_title);
        link(R.string.pn_pad_open, new Intent(this, ControllersActivity.class));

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
        row(getString(R.string.pn_exit_title), null, v -> ExitHome.show(this));

        header(R.string.pn_upd_title);
        row(getString(R.string.pn_upd_version), () -> "v" + Updater.current(), v -> {});
        row(getString(R.string.pn_upd_check), () -> updStatus, v -> checkUpdate());
        toggle(R.string.pn_upd_auto, () -> Updater.auto(this), v -> Updater.auto(this, v));
        toggle(R.string.pn_upd_previews, () -> Updater.previews(this), v -> Updater.previews(this, v));
        link(R.string.pn_upd_all, new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + Updater.REPO + "/releases")));

        header(R.string.pn_set_about);
        note(getString(R.string.pn_about_text) + "\n\nv" + BuildConfig.VERSION_NAME);
        link(R.string.pn_set_about, new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kgy9948/PlayNowAndroid")));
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
}
