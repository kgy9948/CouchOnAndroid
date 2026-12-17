package com.namulabs.playnow;

import android.content.Intent;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.util.DisplayMetrics;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.preferences.StreamSettings;

/**
 * PlayNow's own streaming settings: the common options with presets. It writes the same preference
 * keys the Artemis streaming core reads, so the advanced screen stays in sync.
 */
public class StreamSettingsActivity extends SettingsBase {
    private SharedPreferences sp;

    @Override protected int titleRes() { return R.string.pn_ss_title; }

    @SuppressWarnings("deprecation")
    @Override protected void build() {
        sp = PreferenceManager.getDefaultSharedPreferences(this);

        header(R.string.pn_ss_presets);
        row(R.string.pn_ss_preset_battery, null, v -> preset("1280x720", "60", 10000, "auto", false));
        row(R.string.pn_ss_preset_balanced, null, v -> preset("1920x1080", "60", 20000, "auto", false));
        row(R.string.pn_ss_preset_quality, null, v -> preset(nativeRes(), "120", 60000, "auto", true));

        header(R.string.pn_ss_video);
        String nat = nativeRes();
        choice(R.string.pn_ss_resolution,
                new String[]{getString(R.string.pn_ss_res_native) + " (" + nat + ")", "720p", "1080p", "1440p", "4K"},
                new String[]{nat, "1280x720", "1920x1080", "2560x1440", "3840x2160"},
                () -> sp.getString("list_resolution", "1280x720"), v -> str("list_resolution", v));
        int refresh = Math.round(getWindowManager().getDefaultDisplay().getRefreshRate());
        choice(R.string.pn_ss_fps, new String[]{"30", "60", "90", "120", refresh + " Hz"},
                new String[]{"30", "60", "90", "120", String.valueOf(refresh)},
                () -> sp.getString("list_fps", "60"), v -> str("list_fps", v));
        String[] mbps = {"5", "10", "15", "20", "30", "40", "50", "60", "80", "100", "150"};
        String[] mbpsLabels = new String[mbps.length];
        String[] kbps = new String[mbps.length];
        for (int i = 0; i < mbps.length; i++) { mbpsLabels[i] = mbps[i] + " Mbps"; kbps[i] = String.valueOf(Integer.parseInt(mbps[i]) * 1000); }
        choice(R.string.pn_ss_bitrate, mbpsLabels, kbps,
                () -> String.valueOf(sp.getInt("seekbar_bitrate_kbps", 20000)),
                v -> sp.edit().putInt("seekbar_bitrate_kbps", Integer.parseInt(v)).apply());
        choice(R.string.pn_ss_codec, new String[]{getString(R.string.pn_ss_codec_auto), "AV1", "HEVC (H.265)", "H.264"},
                new String[]{"auto", "forceav1", "forceh265", "neverh265"},
                () -> sp.getString("video_format", "auto"), v -> str("video_format", v));
        toggle(R.string.pn_ss_hdr, () -> sp.getBoolean("checkbox_enable_hdr", false), v -> bool("checkbox_enable_hdr", v));
        choice(R.string.pn_ss_pacing, new String[]{getString(R.string.pn_ss_pacing_latency), getString(R.string.pn_ss_pacing_balanced), getString(R.string.pn_ss_pacing_smooth)},
                new String[]{"latency", "balanced", "smoothness"},
                () -> sp.getString("frame_pacing", "latency"), v -> str("frame_pacing", v));
        choice(R.string.pn_ss_scale, new String[]{getString(R.string.pn_ss_fit), getString(R.string.pn_ss_fill), getString(R.string.pn_ss_stretch)},
                new String[]{"fit", "fill", "stretch"},
                () -> sp.getString("list_video_scale_mode", "fit"), v -> str("list_video_scale_mode", v));
        toggle(R.string.pn_ss_vdisplay, () -> sp.getBoolean("checkbox_use_virtual_display", false), v -> bool("checkbox_use_virtual_display", v));

        header(R.string.pn_ss_audio);
        choice(R.string.pn_ss_surround, new String[]{"Stereo", "5.1", "7.1"}, new String[]{"2", "51", "71"},
                () -> sp.getString("list_audio_config", "2"), v -> str("list_audio_config", v));
        toggle(R.string.pn_ss_host_audio, () -> sp.getBoolean("checkbox_host_audio", false), v -> bool("checkbox_host_audio", v));

        header(R.string.pn_ss_controls);
        toggle(R.string.pn_ss_osc, () -> sp.getBoolean("checkbox_show_onscreen_controls", false), v -> bool("checkbox_show_onscreen_controls", v));
        toggle(R.string.pn_ss_osc_hide, () -> sp.getBoolean("checkbox_hide_osc_when_has_gamepad", true), v -> bool("checkbox_hide_osc_when_has_gamepad", v));
        toggle(R.string.pn_ss_rumble, () -> sp.getBoolean("checkbox_enable_rumble", true), v -> bool("checkbox_enable_rumble", v));
        toggle(R.string.pn_ss_flip, () -> sp.getBoolean("checkbox_flip_face_buttons", false), v -> bool("checkbox_flip_face_buttons", v));
        toggle(R.string.pn_ss_motion, () -> sp.getBoolean("checkbox_gamepad_motion_sensors", true), v -> bool("checkbox_gamepad_motion_sensors", v));
        toggle(R.string.pn_ss_back_guide, () -> sp.getBoolean("checkbox_back_as_guide", false), v -> bool("checkbox_back_as_guide", v));
        toggle(R.string.pn_ss_overlay, () -> sp.getBoolean("checkbox_enable_perf_overlay", false), v -> bool("checkbox_enable_perf_overlay", v));

        header(R.string.pn_set_stream_advanced);
        link(R.string.pn_set_stream_advanced, new Intent(this, StreamSettings.class));
    }

    private String nativeRes() {
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        int w = Math.max(m.widthPixels, m.heightPixels), h = Math.min(m.widthPixels, m.heightPixels);
        return w + "x" + h;
    }

    private void preset(String res, String fps, int kbps, String codec, boolean hdr) {
        sp.edit().putString("list_resolution", res).putString("list_fps", fps).putInt("seekbar_bitrate_kbps", kbps)
                .putString("video_format", codec).putBoolean("checkbox_enable_hdr", hdr).apply();
        Toast.makeText(this, R.string.pn_ss_preset_applied, Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void str(String k, String v) { sp.edit().putString(k, v).apply(); }

    private void bool(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
}
