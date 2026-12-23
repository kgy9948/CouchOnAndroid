package com.namulabs.playnow;

import android.content.Intent;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Display;
import android.widget.EditText;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.preferences.StreamSettings;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * PlayNow's own streaming settings. It writes the same preference keys the Artemis streaming core
 * reads, so the full advanced screen stays in sync.
 */
public class StreamSettingsActivity extends SettingsBase {
    private SharedPreferences sp;

    @Override protected int titleRes() { return R.string.pn_ss_title; }

    @SuppressWarnings("deprecation")
    @Override protected void build() {
        sp = PreferenceManager.getDefaultSharedPreferences(this);
        String nat = nativeRes();

        header(R.string.pn_ss_presets);
        row(R.string.pn_speed_title, null, v -> withPc((host, src) -> SpeedTest.show(this, host, src)));
        if (!Edition.STREAM) row(R.string.pn_target_setting, null, v -> pickPc(pc -> PcLink.changeRemembered(this, pc.uuid, pc.name, null)));
        row(R.string.pn_ss_preset_battery, null, v -> preset("1280x720", "60", 10000, "auto", false));
        row(R.string.pn_ss_preset_balanced, null, v -> preset("1920x1080", "60", 20000, "auto", false));
        row(R.string.pn_ss_preset_quality, null, v -> preset(nat, String.valueOf(maxRefresh()), 60000, "auto", true));
        if (extremeOn()) row(R.string.pn_ss_extreme_undo, null, v -> undoExtreme());
        else row(R.string.pn_ss_extreme, () -> getString(R.string.pn_ss_extreme_sub), v -> new android.app.AlertDialog.Builder(this, Edition.STREAM ? 0 : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.pn_ss_extreme_title).setMessage(R.string.pn_ss_extreme_warn)
                .setPositiveButton(R.string.pn_ss_extreme_go, (d, w) -> applyExtreme(nat)).setNegativeButton(android.R.string.cancel, null).show());

        // ---- Stream menu: which button combo opens it (besides double Back · hold Back · hold Start)
        header(R.string.pn_ss_menu_combo_h);
        choice(R.string.pn_ss_menu_combo, new String[]{"LB + RB + START", "SELECT + START", "LB + RB + SELECT", "L3 + R3", "SELECT + R3", getString(R.string.pn_ls_combo_off)},
                new String[]{"lbrbstart", "selstart", "lbrbselect", "l3r3", "selr3", "off"},
                () -> sp.getString("pn_menu_combo", "lbrbstart"), v -> str("pn_menu_combo", v));
        note(getString(R.string.pn_ss_menu_combo_note));

        // ---- Resolution and refresh rate
        header(R.string.pn_ss_display);
        String[][] res = resolutions(nat);
        choice(R.string.pn_ss_resolution, res[0], res[1],
                () -> sp.getString("list_resolution", "1280x720"), v -> str("list_resolution", v));
        row(getString(R.string.pn_ss_res_custom), () -> sp.getString("list_resolution", "1280x720"), v -> customResolution());
        String[][] fps = rates();
        choice(R.string.pn_ss_fps, fps[0], fps[1], () -> sp.getString("list_fps", "60"), v -> str("list_fps", v));
        row(getString(R.string.pn_ss_fps_custom), () -> sp.getString("list_fps", "60") + " fps", v -> customFps());
        toggle(R.string.pn_ss_enforce_mode, () -> sp.getBoolean("checkbox_enforce_display_mode", false), v -> bool("checkbox_enforce_display_mode", v));
        toggle(R.string.pn_ss_reduce_refresh, () -> sp.getBoolean("checkbox_reduce_refresh_rate", false), v -> bool("checkbox_reduce_refresh_rate", v));
        toggle(R.string.pn_ss_vdisplay, () -> sp.getBoolean("checkbox_use_virtual_display", false), v -> bool("checkbox_use_virtual_display", v));
        choice(R.string.pn_ss_scale, new String[]{getString(R.string.pn_ss_fit), getString(R.string.pn_ss_fill), getString(R.string.pn_ss_stretch)},
                new String[]{"fit", "fill", "stretch"},
                () -> sp.getString("list_video_scale_mode", "fit"), v -> str("list_video_scale_mode", v));
        toggle(R.string.pn_ss_fullscreen, () -> sp.getBoolean("checkbox_full_screen", true), v -> bool("checkbox_full_screen", v));
        note(getString(R.string.pn_ss_display_note));
        if (Edition.STREAM) {   // Moonlight's own external display mode: the stream on the TV, this screen becomes a touch pad
            toggle(R.string.pn_ss_exdisplay, () -> sp.getBoolean("checkbox_enable_fullexdisplay", false), v -> bool("checkbox_enable_fullexdisplay", v));
            note(getString(R.string.pn_ss_exdisplay_note));
        }

        // ---- Video quality
        header(R.string.pn_ss_video);
        String[] mbps = {"2", "5", "10", "15", "20", "30", "40", "50", "60", "80", "100", "150", "200", "300"};
        String[] mbpsLabels = new String[mbps.length];
        String[] kbps = new String[mbps.length];
        for (int i = 0; i < mbps.length; i++) { mbpsLabels[i] = mbps[i] + " Mbps"; kbps[i] = String.valueOf(Integer.parseInt(mbps[i]) * 1000); }
        choice(R.string.pn_ss_bitrate, mbpsLabels, kbps,
                () -> String.valueOf(sp.getInt("seekbar_bitrate_kbps", 20000)),
                v -> sp.edit().putInt("seekbar_bitrate_kbps", Integer.parseInt(v)).apply());
        row(getString(R.string.pn_ss_bitrate_custom), () -> fmtMbps(sp.getInt("seekbar_bitrate_kbps", 20000)), v -> customBitrate());
        choice(R.string.pn_ss_codec, new String[]{getString(R.string.pn_ss_codec_auto), "AV1", "HEVC (H.265)", "H.264"},
                new String[]{"auto", "forceav1", "forceh265", "neverh265"},
                () -> sp.getString("video_format", "auto"), v -> str("video_format", v));
        toggle(R.string.pn_ss_hdr, () -> sp.getBoolean("checkbox_enable_hdr", false), v -> bool("checkbox_enable_hdr", v));
        toggle(R.string.pn_ss_full_range, () -> sp.getBoolean("checkbox_full_range", false), v -> bool("checkbox_full_range", v));
        choice(R.string.pn_ss_pacing, new String[]{getString(R.string.pn_ss_pacing_latency), getString(R.string.pn_ss_pacing_balanced), getString(R.string.pn_ss_pacing_smooth)},
                new String[]{"latency", "balanced", "smoothness"},
                () -> sp.getString("frame_pacing", "latency"), v -> str("frame_pacing", v));
        toggle(R.string.pn_ss_ull, () -> sp.getBoolean("checkbox_ultra_low_latency", false), v -> bool("checkbox_ultra_low_latency", v));
        toggle(R.string.pn_ss_packet_loss, () -> sp.getBoolean("checkbox_prevent_packet_loss", false), v -> bool("checkbox_prevent_packet_loss", v));
        note(getString(R.string.pn_ss_encoder_note));

        // ---- Audio
        header(R.string.pn_ss_audio);
        choice(R.string.pn_ss_surround, new String[]{"Stereo", "5.1", "7.1"}, new String[]{"2", "51", "71"},
                () -> sp.getString("list_audio_config", "2"), v -> str("list_audio_config", v));
        row(R.string.pn_audio_title, null, v -> withPc((host, src) -> AudioOut.show(this, src)));
        row(R.string.pn_hs_title, null, v -> withPc((host, src) -> HostSettings.show(this, src)));
        toggle(R.string.pn_ss_host_audio, () -> sp.getBoolean("checkbox_host_audio", false), v -> bool("checkbox_host_audio", v));
        toggle(R.string.pn_ss_audiofx, () -> sp.getBoolean("checkbox_enable_audiofx", false), v -> bool("checkbox_enable_audiofx", v));

        // ---- Touch gamepad
        header(R.string.pn_ss_touchpad);
        toggle(R.string.pn_ss_osc, () -> sp.getBoolean("checkbox_show_onscreen_controls", false), v -> bool("checkbox_show_onscreen_controls", v));
        toggle(R.string.pn_ss_osc_hide, () -> sp.getBoolean("checkbox_hide_osc_when_has_gamepad", true), v -> bool("checkbox_hide_osc_when_has_gamepad", v));
        choice(R.string.pn_ss_osc_opacity, new String[]{"30%", "50%", "70%", "90%", "100%"}, new String[]{"30", "50", "70", "90", "100"},
                () -> String.valueOf(sp.getInt("seekbar_osc_opacity", 90)), v -> sp.edit().putInt("seekbar_osc_opacity", Integer.parseInt(v)).apply());
        toggle(R.string.pn_ss_osc_vibrate, () -> sp.getBoolean("checkbox_vibrate_osc", true), v -> bool("checkbox_vibrate_osc", v));
        if (!Edition.STREAM) toggle(R.string.pn_pad_offer, prefs::padOffer, prefs::padOffer);
        if (!Edition.STREAM) toggle(R.string.pn_now_toggle, prefs::nowControl, prefs::nowControl);
        note(getString(R.string.pn_ss_touchpad_note));

        // ---- Controllers and input
        header(R.string.pn_ss_controls);
        toggle(R.string.pn_ss_rumble, () -> sp.getBoolean("checkbox_enable_rumble", true), v -> bool("checkbox_enable_rumble", v));
        choice(R.string.pn_ss_rumble_strength, new String[]{"25%", "50%", "75%", "100%", "125%", "150%"}, new String[]{"25", "50", "75", "100", "125", "150"},
                () -> String.valueOf(sp.getInt("seekbar_vibrate_fallback_strength", 100)),
                v -> sp.edit().putInt("seekbar_vibrate_fallback_strength", Integer.parseInt(v)).apply());
        toggle(R.string.pn_ss_rumble_phone, () -> sp.getBoolean("checkbox_vibrate_fallback", true), v -> bool("checkbox_vibrate_fallback", v));
        note(getString(R.string.pn_ss_rumble_note));
        toggle(R.string.pn_ss_flip, () -> sp.getBoolean("checkbox_flip_face_buttons", false), v -> bool("checkbox_flip_face_buttons", v));
        toggle(R.string.pn_ss_motion, () -> sp.getBoolean("checkbox_gamepad_motion_sensors", true), v -> bool("checkbox_gamepad_motion_sensors", v));
        toggle(R.string.pn_ss_back_guide, () -> sp.getBoolean("checkbox_back_as_guide", false), v -> bool("checkbox_back_as_guide", v));
        toggle(R.string.pn_ss_multi, () -> sp.getBoolean("checkbox_multi_controller", true), v -> bool("checkbox_multi_controller", v));
        toggle(R.string.pn_ss_usb, () -> sp.getBoolean("checkbox_usb_driver", true), v -> bool("checkbox_usb_driver", v));
        choice(R.string.pn_ss_deadzone, new String[]{"0%", "3%", "5%", "8%", "10%", "15%", "20%"}, new String[]{"0", "3", "5", "8", "10", "15", "20"},
                () -> String.valueOf(sp.getInt("seekbar_deadzone", 5)), v -> sp.edit().putInt("seekbar_deadzone", Integer.parseInt(v)).apply());
        toggle(R.string.pn_ss_mouse_emu, () -> sp.getBoolean("checkbox_mouse_emulation", true), v -> bool("checkbox_mouse_emulation", v));
        choice(R.string.pn_ss_cursor_speed, new String[]{"50%", "75%", "100%", "150%", "200%"}, new String[]{"50", "75", "100", "150", "200"},
                () -> String.valueOf(sp.getInt("pn_cursor_speed", 100)),
                v -> sp.edit().putInt("pn_cursor_speed", Integer.parseInt(v)).apply());
        note(getString(R.string.pn_ss_cursor_note));
        toggle(R.string.pn_ss_abs_mouse, () -> sp.getBoolean("checkbox_absolute_mouse_mode", false), v -> bool("checkbox_absolute_mouse_mode", v));

        // ---- Host and session
        header(R.string.pn_ss_session);
        toggle(R.string.pn_ss_sops, () -> sp.getBoolean("checkbox_enable_sops", true), v -> bool("checkbox_enable_sops", v));
        toggle(R.string.pn_ss_pip, () -> sp.getBoolean("checkbox_enable_pip", false), v -> bool("checkbox_enable_pip", v));
        toggle(R.string.pn_ss_overlay, () -> sp.getBoolean("checkbox_enable_perf_overlay", false), v -> bool("checkbox_enable_perf_overlay", v));
        toggle(R.string.pn_ss_latency_toast, () -> sp.getBoolean("checkbox_enable_post_stream_toast", false), v -> bool("checkbox_enable_post_stream_toast", v));
        note(getString(R.string.pn_ss_host_note));

        // ---- Away from home (built-in VPN · P2P)
        header(R.string.p2p_header);
        note(getString(R.string.p2p_intro));
        link(R.string.p2p_title, new Intent(this, com.namulabs.playnow.p2p.P2pActivity.class));

        header(R.string.pn_set_stream_advanced);
        link(R.string.pn_set_stream_advanced, new Intent(this, StreamSettings.class));
    }

    // ---- Lists built for this device

    private String[][] resolutions(String nat) {
        List<String> labels = new ArrayList<>(), values = new ArrayList<>();
        labels.add(getString(R.string.pn_ss_res_native) + " (" + nat + ")"); values.add(nat);
        String[][] std = {{"480p", "854x480"}, {"540p", "960x540"}, {"720p", "1280x720"}, {"900p", "1600x900"},
                {"1080p", "1920x1080"}, {"1200p (16:10)", "1920x1200"}, {"1440p", "2560x1440"}, {"1600p (16:10)", "2560x1600"},
                {"Ultrawide 1080p", "2560x1080"}, {"Ultrawide 1440p", "3440x1440"}, {"4K", "3840x2160"}};
        for (String[] r : std) { if (r[1].equals(nat)) continue; labels.add(r[0] + " · " + r[1]); values.add(r[1]); }
        // Same shape as this screen, at common heights (handhelds are often 16:9.x or 20:9)
        String[] wh = nat.split("x");
        double aspect = Double.parseDouble(wh[0]) / Double.parseDouble(wh[1]);
        if (Math.abs(aspect - 16.0 / 9) > 0.02) {
            for (int h : new int[]{720, 1080, 1440}) {
                int w = (int) Math.round(h * aspect / 2) * 2;
                String v = w + "x" + h;
                if (!values.contains(v)) { labels.add(getString(R.string.pn_ss_res_screen_shape, h) + " · " + v); values.add(v); }
            }
        }
        String cur = sp.getString("list_resolution", "1280x720");
        if (!values.contains(cur)) { labels.add(getString(R.string.pn_ss_custom) + " · " + cur); values.add(cur); }
        return new String[][]{labels.toArray(new String[0]), values.toArray(new String[0])};
    }

    private String[][] rates() {
        Set<String> vals = new LinkedHashSet<>();
        for (String f : new String[]{"30", "40", "45", "50", "60", "72", "75", "90", "100", "120", "144", "165", "240"}) vals.add(f);
        for (float r : supportedRates()) vals.add(fmtRate(r));
        String cur = sp.getString("list_fps", "60");
        vals.add(cur);
        List<String> sorted = new ArrayList<>(vals);
        sorted.sort((a, b) -> Float.compare(Float.parseFloat(a), Float.parseFloat(b)));
        Set<String> screen = new LinkedHashSet<>();
        for (float r : supportedRates()) screen.add(fmtRate(r));
        String[] labels = new String[sorted.size()];
        for (int i = 0; i < labels.length; i++) {
            String v = sorted.get(i);
            labels[i] = v + " fps" + (screen.contains(v) ? "  · " + getString(R.string.pn_ss_fps_screen) : "");
        }
        return new String[][]{labels, sorted.toArray(new String[0])};
    }

    @SuppressWarnings("deprecation")
    private float[] supportedRates() {
        Display d = getWindowManager().getDefaultDisplay();
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            float[] r = d.getSupportedRefreshRates();
            if (r != null && r.length > 0) return r;
        }
        return new float[]{d.getRefreshRate()};
    }

    private int maxRefresh() {
        float m = 60;
        for (float r : supportedRates()) m = Math.max(m, r);
        return Math.round(m);
    }

    private static String fmtRate(float r) {
        float rounded = Math.round(r);
        if (Math.abs(r - rounded) < 0.05f) return String.valueOf((int) rounded);
        return String.format(Locale.US, "%.2f", r);
    }

    private static String fmtMbps(int kbps) {
        return kbps % 1000 == 0 ? (kbps / 1000) + " Mbps" : String.format(Locale.US, "%.1f Mbps", kbps / 1000f);
    }

    @SuppressWarnings("deprecation")
    private String nativeRes() {
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        int w = Math.max(m.widthPixels, m.heightPixels), h = Math.min(m.widthPixels, m.heightPixels);
        return w + "x" + h;
    }

    // ---- Custom entry dialogs

    private void customResolution() {
        EditText e = input(sp.getString("list_resolution", "1280x720"), InputType.TYPE_CLASS_TEXT);
        dialog().setTitle(R.string.pn_ss_res_custom).setMessage(R.string.pn_ss_res_custom_hint).setView(e)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String v = e.getText().toString().trim().toLowerCase(Locale.US).replace('*', 'x').replace(' ', 'x');
                    String[] p = v.split("x");
                    try {
                        int W = Integer.parseInt(p[0]), H = Integer.parseInt(p[1]);
                        if (p.length != 2 || W < 256 || H < 144 || W > 7680 || H > 4320) throw new NumberFormatException();
                        // Encoders need even sizes
                        str("list_resolution", (W & ~1) + "x" + (H & ~1));
                        refreshList();
                    } catch (Exception ex) { Toast.makeText(this, R.string.pn_ss_invalid, Toast.LENGTH_SHORT).show(); }
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void customFps() {
        EditText e = input(sp.getString("list_fps", "60"), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        dialog().setTitle(R.string.pn_ss_fps_custom).setMessage(R.string.pn_ss_fps_custom_hint).setView(e)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        float f = Float.parseFloat(e.getText().toString().trim());
                        if (f < 10 || f > 480) throw new NumberFormatException();
                        String v = fmtRate(f);
                        sp.edit().putString("list_fps", v).putString("custom_refresh_rate", v).apply();
                        refreshList();
                    } catch (Exception ex) { Toast.makeText(this, R.string.pn_ss_invalid, Toast.LENGTH_SHORT).show(); }
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void customBitrate() {
        EditText e = input(String.valueOf(sp.getInt("seekbar_bitrate_kbps", 20000) / 1000f).replaceAll("\\.0$", ""),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        dialog().setTitle(R.string.pn_ss_bitrate_custom).setMessage(R.string.pn_ss_bitrate_custom_hint).setView(e)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        float m = Float.parseFloat(e.getText().toString().trim());
                        if (m < 0.5f || m > 500) throw new NumberFormatException();
                        sp.edit().putInt("seekbar_bitrate_kbps", Math.round(m * 1000)).apply();
                        refresh();
                    } catch (Exception ex) { Toast.makeText(this, R.string.pn_ss_invalid, Toast.LENGTH_SHORT).show(); }
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private EditText input(String value, int type) {
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setText(value);
        e.setSelectAllOnFocus(true);
        return e;
    }

    /** Lists depend on the current value (a custom entry is added), so rebuild the screen. */
    private void refreshList() { recreate(); }

    private void preset(String res, String fps, int kbps, String codec, boolean hdr) {
        sp.edit().putString("list_resolution", res).putString("list_fps", fps).putInt("seekbar_bitrate_kbps", kbps)
                .putString("video_format", codec).putBoolean("checkbox_enable_hdr", hdr).apply();
        Toast.makeText(this, R.string.pn_ss_preset_applied, Toast.LENGTH_SHORT).show();
        refreshList();
    }

    // ── 극한 성능: 지연 · 응답 · 화면 전환 최우선 (바꾸기 전 값을 저장해 두고 되돌림) ──
    private static final String[] X_KEYS = {"list_resolution", "list_fps", "seekbar_bitrate_kbps", "video_format", "checkbox_enable_hdr", "frame_pacing",
            "checkbox_ultra_low_latency", "checkbox_enable_perf_overlay", "checkbox_enable_audiofx", "checkbox_reduce_refresh_rate"};
    private android.content.SharedPreferences xb() { return getSharedPreferences("playnow_extreme", MODE_PRIVATE); }
    private boolean extremeOn() { return xb().getBoolean("on", false); }

    private void applyExtreme(String nat) {
        android.content.SharedPreferences.Editor b = xb().edit().clear();
        for (String k : X_KEYS) {
            Object v = sp.getAll().get(k);
            if (v == null) b.putString("x." + k, "\u0000");
            else if (v instanceof Boolean) b.putString("b." + k, String.valueOf(v));
            else if (v instanceof Integer) b.putString("i." + k, String.valueOf(v));
            else b.putString("s." + k, String.valueOf(v));
        }
        b.putInt("ui_fps", prefs.uiFps()).putFloat("anim", prefs.animSpeed()).putBoolean("on", true).apply();
        String[] wh = nat.split("x");
        long px = Long.parseLong(wh[0]) * Long.parseLong(wh[1]);
        String res = px > 1920L * 1080 ? "1920x1080" : nat;   // fewer pixels = faster encode · send · decode
        int fps = maxRefresh();
        sp.edit().putString("list_resolution", res).putString("list_fps", String.valueOf(fps)).putInt("seekbar_bitrate_kbps", fps >= 100 ? 80000 : 50000)
                .putString("video_format", "auto").putBoolean("checkbox_enable_hdr", false).putString("frame_pacing", "latency")
                .putBoolean("checkbox_ultra_low_latency", true).putBoolean("checkbox_enable_perf_overlay", false)
                .putBoolean("checkbox_enable_audiofx", false).putBoolean("checkbox_reduce_refresh_rate", false).apply();
        prefs.uiFps(0);           // launcher at the screen's top refresh rate
        prefs.animSpeed(0.6f);    // quicker transitions
        com.namulabs.playnow.ui.Bars.frameRate(getWindow(), 0);
        Toast.makeText(this, R.string.pn_ss_extreme_done, Toast.LENGTH_LONG).show();
        refreshList();
    }

    private void undoExtreme() {
        android.content.SharedPreferences x = xb();
        android.content.SharedPreferences.Editor e = sp.edit();
        for (String k : X_KEYS) {
            if (x.contains("b." + k)) e.putBoolean(k, Boolean.parseBoolean(x.getString("b." + k, "false")));
            else if (x.contains("i." + k)) e.putInt(k, Integer.parseInt(x.getString("i." + k, "0")));
            else if (x.contains("s." + k)) e.putString(k, x.getString("s." + k, ""));
            else e.remove(k);
        }
        e.apply();
        prefs.uiFps(x.getInt("ui_fps", 0));
        prefs.animSpeed(x.getFloat("anim", 1f));
        x.edit().clear().apply();
        Toast.makeText(this, R.string.pn_ss_extreme_undone, Toast.LENGTH_SHORT).show();
        refreshList();
    }

    private void str(String k, String v) { sp.edit().putString(k, v).apply(); }

    private void bool(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }

    private interface WithPc { void go(String host, AudioOut.HttpSource src); }
    private interface PcGo { void go(com.limelight.nvstream.http.ComputerDetails pc); }

    /** A paired PC for the streaming sound / connection test (asks when there are several). */
    private void withPc(WithPc go) {
        String uid = new com.limelight.computers.IdentityManager(this).getUniqueId();
        pickPc(pc -> {
            com.limelight.nvstream.http.ComputerDetails.AddressTuple at = pc.activeAddress != null ? pc.activeAddress
                    : pc.localAddress != null ? pc.localAddress : pc.manualAddress != null ? pc.manualAddress : pc.remoteAddress != null ? pc.remoteAddress : pc.ipv6Address;
            if (at == null) return;
            go.go(at.address, () -> new com.limelight.nvstream.http.NvHTTP(at, pc.httpsPort, uid, pc.serverCert,
                    com.limelight.binding.PlatformBinding.getCryptoProvider(this)));
        });
    }

    private void pickPc(PcGo start) {
        java.util.List<com.limelight.nvstream.http.ComputerDetails> pcs = new java.util.ArrayList<>();
        com.limelight.computers.ComputerDatabaseManager db = new com.limelight.computers.ComputerDatabaseManager(this);
        try {
            for (com.limelight.nvstream.http.ComputerDetails c : db.getAllComputers()) if (c.serverCert != null) pcs.add(c);
        } finally { db.close(); }
        if (pcs.isEmpty()) { android.widget.Toast.makeText(this, R.string.pn_audio_no_pc, android.widget.Toast.LENGTH_LONG).show(); return; }
        if (pcs.size() == 1) { start.go(pcs.get(0)); return; }
        String[] names = new String[pcs.size()];
        for (int i = 0; i < names.length; i++) names[i] = pcs.get(i).name;
        dialog().setTitle(R.string.pn_audio_pick_pc).setItems(names, (d, w) -> start.go(pcs.get(w))).show();
    }
}
