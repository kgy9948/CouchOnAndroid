package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.nvstream.http.NvHTTP;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Streaming sound: where the PC's sound plays while streaming — the phone only, the PC's default output device,
 * another PC output device, or both. The choice lives on PlayNow Host (so PlayNow PC shows the same) and applies at
 * once to a running stream; the phone mutes itself when only the PC plays.
 */
public final class AudioOut {
    public static final String PHONE = "phone", PC = "pc", PC_DEVICE = "pcdevice", BOTH = "both";
    private static final String[] MODES = {PHONE, PC, PC_DEVICE, BOTH};

    public interface HttpSource { NvHTTP get() throws Exception; }

    private AudioOut() {}

    /** Whether the phone stays silent in this mode. */
    public static boolean mutesPhone(String mode) { return PC.equals(mode) || PC_DEVICE.equals(mode); }

    /** At stream start: follow the host's choice (silent phone for PC-only modes). Call off the main thread. */
    public static void sync(NvHTTP http) {
        AndroidAudioRenderer.playNowMuted = false;
        try {
            JSONObject j = new JSONObject(http.playNow("playnow/audio", null));
            AndroidAudioRenderer.playNowMuted = j.optBoolean("chosen") && mutesPhone(j.optString("mode"));
        } catch (Exception ignored) {   // an older host: leave the sound on the phone
        }
    }

    private interface Work { String run(NvHTTP http) throws Exception; }
    private interface Ok { void done(JSONObject j); }

    private static void call(Activity a, HttpSource src, Work w, Ok ok) {
        AlertDialog wait = new AlertDialog.Builder(a).setMessage(R.string.pn_now_loading).setCancelable(true).show();
        new Thread(() -> {
            JSONObject res = null;
            String err = null;
            try {
                res = new JSONObject(w.run(src.get()));
            } catch (Exception e) {
                err = e.getMessage();
            }
            final JSONObject r = res;
            final String er = err;
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (wait.isShowing()) wait.dismiss();
                if (r != null && !r.has("error")) { ok.done(r); return; }
                com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.ERROR);
                String msg = a.getString(R.string.pn_audio_error) + (r != null ? "\n\n" + r.optString("error") : er == null ? "" : "\n\n" + er);
                new AlertDialog.Builder(a).setTitle(R.string.pn_audio_title).setMessage(msg).setPositiveButton(android.R.string.ok, null).show();
            });
        }).start();
    }

    /** The streaming sound dialog. */
    public static void show(Activity a, HttpSource src) {
        call(a, src, http -> http.playNow("playnow/audio", null), j -> choose(a, src, j));
    }

    private static String defaultName(JSONObject j) {
        JSONArray d = j.optJSONArray("devices");
        if (d != null) for (int i = 0; i < d.length(); i++) if (d.optJSONObject(i).optBoolean("default")) return d.optJSONObject(i).optString("name");
        return "";
    }

    private static String nameOf(JSONObject j, String id) {
        JSONArray d = j.optJSONArray("devices");
        if (d != null) for (int i = 0; i < d.length(); i++) if (d.optJSONObject(i).optString("id").equals(id)) return d.optJSONObject(i).optString("name");
        return "";
    }

    private static void choose(Activity a, HttpSource src, JSONObject j) {
        String mode = j.optString("mode", PHONE);
        String def = defaultName(j), dev = nameOf(j, j.optString("device"));
        String[] items = {
                a.getString(R.string.pn_audio_phone) + (j.optBoolean("virtual") ? "" : "\n" + a.getString(R.string.pn_audio_no_virtual)),
                a.getString(R.string.pn_audio_pc) + (def.isEmpty() ? "" : "\n" + def),
                a.getString(R.string.pn_audio_pc_device) + (PC_DEVICE.equals(mode) && !dev.isEmpty() ? "\n" + dev : ""),
                a.getString(R.string.pn_audio_both),
        };
        int sel = 0;
        for (int i = 0; i < MODES.length; i++) if (MODES[i].equals(mode)) sel = i;
        new AlertDialog.Builder(a).setTitle(R.string.pn_audio_title).setSingleChoiceItems(items, sel, (d, w) -> {
            d.dismiss();
            if (MODES[w].equals(PC_DEVICE)) pickDevice(a, src, j);
            else apply(a, src, MODES[w], "");
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void pickDevice(Activity a, HttpSource src, JSONObject j) {
        JSONArray d = j.optJSONArray("devices");
        if (d == null || d.length() == 0) {
            Toast.makeText(a, R.string.pn_audio_no_devices, Toast.LENGTH_LONG).show();
            return;
        }
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        int sel = -1;
        for (int i = 0; i < d.length(); i++) {
            JSONObject o = d.optJSONObject(i);
            ids.add(o.optString("id"));
            names.add(o.optString("name") + (o.optBoolean("default") ? "  · " + a.getString(R.string.pn_audio_default_tag) : ""));
            if (o.optString("id").equals(j.optString("device"))) sel = i;
        }
        new AlertDialog.Builder(a).setTitle(R.string.pn_audio_pc_device).setSingleChoiceItems(names.toArray(new String[0]), sel, (dlg, w) -> {
            dlg.dismiss();
            apply(a, src, PC_DEVICE, ids.get(w));
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void apply(Activity a, HttpSource src, String mode, String device) {
        call(a, src, http -> http.playNow("playnow/audio", "mode=" + mode + "&device=" + URLEncoder.encode(device, "UTF-8")), j -> {
            AndroidAudioRenderer.playNowMuted = mutesPhone(j.optString("mode"));
            com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.TOGGLE);
            Toast.makeText(a, j.optBoolean("streaming") ? R.string.pn_audio_applied_now : R.string.pn_audio_applied, Toast.LENGTH_SHORT).show();
        });
    }
}
