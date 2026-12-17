package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.nvstream.http.NvHTTP;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * PlayNow Host settings from the phone: device permissions, "full permissions for new devices", streaming sound and
 * updates. Reading needs only pairing; changing anything needs this device to hold the "server commands" permission
 * (the same rule PlayNow PC and the web page follow).
 */
public final class HostSettings {
    private HostSettings() {}

    /** Permission bits of PlayNow Host (Apollo's PERM), with their labels. */
    static final int[] BITS = {0x100, 0x200, 0x400, 0x800, 0x1000, 0x10000, 0x20000, 0x40000, 0x80000, 0x100000, 0x1000000, 0x2000000, 0x4000000};
    static final int[] LABELS = {R.string.pn_hs_p_pad, R.string.pn_hs_p_touch, R.string.pn_hs_p_pen, R.string.pn_hs_p_mouse, R.string.pn_hs_p_kbd,
            R.string.pn_hs_p_clipset, R.string.pn_hs_p_clipget, R.string.pn_hs_p_upload, R.string.pn_hs_p_download, R.string.pn_hs_p_cmd,
            R.string.pn_hs_p_list, R.string.pn_hs_p_view, R.string.pn_hs_p_launch};
    static final int VIEW_ONLY = 0x1000000 | 0x2000000;

    private interface Work { String run(NvHTTP http) throws Exception; }
    private interface Ok { void done(JSONObject j); }

    private static void call(Activity a, AudioOut.HttpSource src, Work w, Ok ok) {
        AlertDialog wait = new AlertDialog.Builder(a).setMessage(R.string.pn_now_loading).setCancelable(true).show();
        new Thread(() -> {
            JSONObject res = null;
            String err = null;
            try { res = new JSONObject(w.run(src.get())); } catch (Exception e) { err = e.getMessage(); }
            final JSONObject r = res;
            final String er = err;
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (wait.isShowing()) wait.dismiss();
                if (r != null && !r.has("error")) { ok.done(r); return; }
                com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.ERROR);
                String why = r != null ? r.optString("error") : er;
                String msg = a.getString("permission".equals(why) ? R.string.pn_hs_noperm : R.string.pn_hs_error) + (why == null || "permission".equals(why) ? "" : "\n\n" + why);
                new AlertDialog.Builder(a).setTitle(R.string.pn_hs_title).setMessage(msg).setPositiveButton(android.R.string.ok, null).show();
            });
        }).start();
    }

    /** The PlayNow Host settings dialog. */
    public static void show(Activity a, AudioOut.HttpSource src) {
        call(a, src, http -> http.playNow("playnow/host", null), j -> main(a, src, j));
    }

    private static void main(Activity a, AudioOut.HttpSource src, JSONObject j) {
        boolean admin = j.optBoolean("admin");
        boolean full = j.optBoolean("new_device_full");
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add(a.getString(R.string.pn_hs_my_perm, permSummary(a, j.optInt("perm"), j.optInt("all"))));
        acts.add(() -> new AlertDialog.Builder(a).setTitle(R.string.pn_hs_title).setMessage(permList(a, j.optInt("perm"))).setPositiveButton(android.R.string.ok, (d, w) -> main(a, src, j)).show());
        if (admin) {
            labels.add(a.getString(R.string.pn_hs_devices));
            acts.add(() -> devices(a, src, j));
            labels.add(a.getString(full ? R.string.pn_hs_newfull_on : R.string.pn_hs_newfull_off));
            acts.add(() -> newFull(a, src, !full));
        }
        labels.add(a.getString(R.string.pn_audio_title));
        acts.add(() -> AudioOut.show(a, src));
        labels.add(a.getString(R.string.pn_ver_update_pc));
        acts.add(() -> PcLink.updatePc(a, src, null));
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(a.getString(R.string.pn_hs_title) + "  ·  v" + j.optString("version"))
                .setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run())
                .setNegativeButton(android.R.string.cancel, null);
        if (!admin) b.setMessage(null).setPositiveButton(R.string.pn_hs_why, (d, w) ->
                new AlertDialog.Builder(a).setTitle(R.string.pn_hs_title).setMessage(R.string.pn_hs_noperm).setPositiveButton(android.R.string.ok, null).show());
        b.show();
    }

    private static String permSummary(Activity a, int perm, int all) {
        if (all != 0 && (perm & all) == all) return a.getString(R.string.pn_hs_all);
        if ((perm & ~VIEW_ONLY) == 0) return a.getString(R.string.pn_hs_viewonly);
        return a.getString(R.string.pn_hs_custom);
    }

    private static String permList(Activity a, int perm) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < BITS.length; i++) s.append((perm & BITS[i]) != 0 ? "✓  " : "✗  ").append(a.getString(LABELS[i])).append('\n');
        return s.toString().trim();
    }

    private static void newFull(Activity a, AudioOut.HttpSource src, boolean on) {
        if (!on) {
            call(a, src, http -> http.playNow("playnow/host", "newfull=0"), j -> { Toast.makeText(a, R.string.pn_hs_saved, Toast.LENGTH_SHORT).show(); main(a, src, j); });
            return;
        }
        // Warning, then type the phrase exactly
        String phrase = a.getString(R.string.pn_hs_phrase);
        EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_TEXT);
        in.setHint(phrase);
        new AlertDialog.Builder(a).setTitle(R.string.pn_hs_newfull_title)
                .setMessage(a.getString(R.string.pn_hs_newfull_warn, phrase))
                .setView(in)
                .setPositiveButton(R.string.pn_hs_turn_on, (d, w) -> {
                    if (!phrase.equals(in.getText().toString().trim())) { Toast.makeText(a, R.string.pn_hs_phrase_wrong, Toast.LENGTH_LONG).show(); return; }
                    call(a, src, http -> http.playNow("playnow/host", "newfull=1"), j -> { Toast.makeText(a, R.string.pn_hs_saved, Toast.LENGTH_SHORT).show(); main(a, src, j); });
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void devices(Activity a, AudioOut.HttpSource src, JSONObject j) {
        JSONArray cs = j.optJSONArray("clients");
        if (cs == null || cs.length() == 0) { Toast.makeText(a, R.string.pn_hs_nodevices, Toast.LENGTH_SHORT).show(); return; }
        String[] names = new String[cs.length()];
        for (int i = 0; i < cs.length(); i++) {
            JSONObject c = cs.optJSONObject(i);
            names[i] = c.optString("name") + "  ·  " + permSummary(a, c.optInt("perm"), j.optInt("all"))
                    + (c.optString("uuid").equals(j.optString("uuid")) ? "  (" + a.getString(R.string.pn_hs_this) + ")" : "");
        }
        new AlertDialog.Builder(a).setTitle(R.string.pn_hs_devices)
                .setItems(names, (d, w) -> device(a, src, j, cs.optJSONObject(w)))
                .setNegativeButton(android.R.string.cancel, (d, w) -> main(a, src, j)).show();
    }

    private static void device(Activity a, AudioOut.HttpSource src, JSONObject j, JSONObject c) {
        String uuid = c.optString("uuid");
        int all = j.optInt("all");
        String[] items = {a.getString(R.string.pn_hs_set_all), a.getString(R.string.pn_hs_set_view), a.getString(R.string.pn_hs_set_custom), a.getString(R.string.pn_hs_unpair)};
        new AlertDialog.Builder(a).setTitle(c.optString("name"))
                .setItems(items, (d, w) -> {
                    if (w == 0) setPerm(a, src, uuid, all);
                    else if (w == 1) setPerm(a, src, uuid, VIEW_ONLY);
                    else if (w == 2) custom(a, src, c);
                    else new AlertDialog.Builder(a).setTitle(c.optString("name")).setMessage(R.string.pn_hs_unpair_q)
                                .setPositiveButton(R.string.pn_hs_unpair, (d2, w2) -> call(a, src, http -> http.playNow("playnow/host", "unpair=" + uuid), r -> devices(a, src, r)))
                                .setNegativeButton(android.R.string.cancel, null).show();
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> devices(a, src, j)).show();
    }

    private static void custom(Activity a, AudioOut.HttpSource src, JSONObject c) {
        int perm = c.optInt("perm");
        String[] names = new String[BITS.length];
        boolean[] on = new boolean[BITS.length];
        for (int i = 0; i < BITS.length; i++) { names[i] = a.getString(LABELS[i]); on[i] = (perm & BITS[i]) != 0; }
        new AlertDialog.Builder(a).setTitle(c.optString("name"))
                .setMultiChoiceItems(names, on, (d, w, v) -> on[w] = v)
                .setPositiveButton(R.string.pn_hs_save, (d, w) -> {
                    int p = 0;
                    for (int i = 0; i < BITS.length; i++) if (on[i]) p |= BITS[i];
                    setPerm(a, src, c.optString("uuid"), p);
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void setPerm(Activity a, AudioOut.HttpSource src, String uuid, int perm) {
        call(a, src, http -> http.playNow("playnow/host", "uuid=" + uuid + "&perm=" + (perm & 0xFFFFFFFFL)), j -> {
            Toast.makeText(a, R.string.pn_hs_saved, Toast.LENGTH_SHORT).show();
            devices(a, src, j);
        });
    }
}
