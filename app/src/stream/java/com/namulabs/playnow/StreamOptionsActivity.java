package com.namulabs.playnow;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.preference.PreferenceManager;

import com.limelight.BuildConfig;
import com.limelight.R;
import com.limelight.binding.PlatformBinding;
import com.limelight.computers.ComputerDatabaseManager;
import com.limelight.computers.IdentityManager;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.preferences.StreamSettings;
import com.namulabs.playnow.p2p.P2pActivity;
import com.namulabs.playnow.ui.BootView;
import com.namulabs.playnow.ui.Sfx;

import java.util.ArrayList;
import java.util.List;

/** Settings of PlayNow Stream: look, streaming, controllers, outside connection, updates, about. */
public class StreamOptionsActivity extends SettingsBase {
    private String updStatus = "";

    @Override protected int titleRes() { return R.string.st_settings; }

    @SuppressWarnings("deprecation")
    @Override protected void build() {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);

        header(R.string.st_o_look);
        choice(R.string.st_o_theme, new String[]{getString(R.string.st_o_auto), getString(R.string.st_o_dark), getString(R.string.st_o_light)},
                new String[]{"auto", "dark", "light"}, prefs::theme, v -> { prefs.theme(v); recreate(); });
        choice(R.string.st_o_lang, new String[]{getString(R.string.st_o_auto), "한국어", "English"},
                new String[]{"system", "ko", "en"}, prefs::lang, v -> { language(sp, prefs, v); recreate(); });
        String[] sc = {"80", "90", "100", "110", "125", "140"}, scl = new String[sc.length];
        for (int i = 0; i < sc.length; i++) scl[i] = sc[i] + "%";
        choice(R.string.st_o_scale, scl, sc, () -> String.valueOf(prefs.uiScale()), v -> { prefs.uiScale(Integer.parseInt(v)); recreate(); });
        toggle(R.string.st_o_boot, prefs::bootAnim, prefs::bootAnim);
        row(getString(R.string.st_o_boot_play), null, v -> BootView.play(this, Prefs.SKIN_PLAYNOW, pal, true));
        toggle(R.string.st_o_sounds, prefs::sfx, v -> { prefs.sfx(v); Sfx.init(this); });
        toggle(R.string.st_o_hints, prefs::buttonHints, prefs::buttonHints);

        header(R.string.st_o_stream);
        link(R.string.st_o_quality, new Intent(this, StreamSettingsActivity.class));
        toggle(R.string.st_o_exdisplay, () -> sp.getBoolean("checkbox_enable_fullexdisplay", false), v -> sp.edit().putBoolean("checkbox_enable_fullexdisplay", v).apply());
        note(getString(R.string.pn_ss_exdisplay_note));
        row(getString(R.string.st_o_host), null, v -> hostSettings());
        link(R.string.st_o_advanced, new Intent(this, StreamSettings.class));

        header(R.string.st_o_pads);
        link(R.string.st_o_pads_open, new Intent(this, ControllersActivity.class));
        choice(R.string.st_o_combo, new String[]{"LB + RB + START", "SELECT + START", "LB + RB + SELECT", "L3 + R3", "SELECT + R3", getString(R.string.st_o_combo_off)},
                new String[]{"lbrbstart", "selstart", "lbrbselect", "l3r3", "selr3", "off"},
                () -> sp.getString("pn_menu_combo", "lbrbstart"), v -> sp.edit().putString("pn_menu_combo", v).apply());
        note(getString(R.string.st_o_combo_note));
        toggle(R.string.st_o_osc, () -> sp.getBoolean("checkbox_show_onscreen_controls", false), v -> sp.edit().putBoolean("checkbox_show_onscreen_controls", v).apply());

        header(R.string.st_o_outside);
        note(getString(R.string.st_o_outside_note));
        link(R.string.st_o_p2p, new Intent(this, P2pActivity.class));

        header(R.string.st_o_updates);
        row(getString(R.string.pn_upd_version), () -> "v" + Updater.current(), v -> {});
        row(getString(R.string.pn_upd_check), () -> updStatus, v -> checkUpdate());
        toggle(R.string.pn_upd_auto, () -> Updater.auto(this), v -> Updater.auto(this, v));
        toggle(R.string.pn_upd_previews, () -> Updater.previews(this), v -> Updater.previews(this, v));
        row(getString(R.string.pn_warn_again), null, v -> FreeDroidWarn.again(this, () -> pal));
        note(getString(R.string.pn_warn_credit));

        header(R.string.st_o_about);
        note(getString(R.string.st_about) + "\n\n" + Edition.NAME + "  v" + BuildConfig.VERSION_NAME);
        row(getString(R.string.st_get_pc_app), null, v -> StreamHomeActivity.pcApp(this));
        row(getString(R.string.st_o_setup), null, v -> startActivity(new Intent(this, StreamSetupActivity.class)));
        row(getString(R.string.st_o_licenses), null, v -> dialog().setTitle(R.string.st_o_licenses).setMessage(LICENSES).setPositiveButton(R.string.st_close, null).show());
        link(R.string.st_o_source, new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + Updater.REPO)));
        row(getString(R.string.st_o_contact), () -> "kgy9948@naver.com", v -> {
            try { startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:kgy9948@naver.com"))); } catch (Exception ignored) {}
        });
        link(R.string.st_o_x, new Intent(Intent.ACTION_VIEW, Uri.parse("https://x.com/daenamu_Labs")));
    }

    /** Also tells Moonlight's own screens (stream menu, advanced settings), which keep the language separately. */
    @SuppressWarnings("deprecation")
    static void language(SharedPreferences moonlight, Prefs prefs, String v) {
        prefs.lang(v);
        moonlight.edit().putString("list_languages", "system".equals(v) ? "default" : v).apply();
    }

    private static final String LICENSES = "GPL-3.0\nArtemis · Moonlight Android · moonlight-common-c\n\n"
            + "Apache-2.0\nAndroidX · Material Components · OkHttp · Okio · Gson · jmDNS · LiteRT · OpenCV · MPAndroidChart\n\n"
            + "MIT\nBouncy Castle · ENet · SearchPreference\n\nBSD\nJCodec · Opus\n\nOpenSSL License\nOpenSSL 1.1.1";

    private void checkUpdate() {
        updStatus = getString(R.string.pn_upd_checking);
        refresh();
        Updater.check(this, (r, err) -> {
            if (isFinishing()) return;
            if (err != null) updStatus = getString(R.string.pn_upd_failed, err);
            else if (r == null) updStatus = getString(R.string.pn_upd_latest);
            else { updStatus = "v" + r.version; Updater.offer(this, r, false); }
            refresh();
        });
    }

    /** Settings of PlayNow Host on a paired PC (asks which when there are several). */
    private void hostSettings() {
        List<ComputerDetails> list = new ArrayList<>();
        ComputerDatabaseManager db = new ComputerDatabaseManager(this);
        try { for (ComputerDetails d : db.getAllComputers()) if (d.serverCert != null) list.add(d); } finally { db.close(); }
        if (list.isEmpty()) { android.widget.Toast.makeText(this, R.string.pn_audio_no_pc, android.widget.Toast.LENGTH_LONG).show(); return; }
        if (list.size() == 1) { hostSettings(list.get(0)); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).name;
        dialog().setTitle(R.string.st_o_host).setItems(names, (d, w) -> hostSettings(list.get(w))).show();
    }

    private void hostSettings(ComputerDetails pc) {
        ComputerDetails.AddressTuple at = pc.localAddress != null ? pc.localAddress : pc.manualAddress != null ? pc.manualAddress
                : pc.remoteAddress != null ? pc.remoteAddress : pc.ipv6Address;
        if (at == null) return;
        String uid = new IdentityManager(this).getUniqueId();
        HostSettings.show(this, () -> new NvHTTP(at, pc.httpsPort, uid, pc.serverCert, PlatformBinding.getCryptoProvider(this)));
    }
}
