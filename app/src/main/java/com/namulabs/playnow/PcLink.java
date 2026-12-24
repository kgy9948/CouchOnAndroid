package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * Connecting to a PC with PlayNow Host:
 *  - versions both ways (/playnow/hello): warns when the PC or this app is too old, offers the update
 *  - what to start: PlayNow home / Steam Big Picture / Xbox mode / Desktop, with "don't ask again" per PC
 */
public final class PcLink {
    /** Feature level of this app (0.2.3 = 4). PlayNow Host 0.1.4 is level 4 too. */
    public static final int COMPAT = 4;
    public static final String[] TARGETS = {"playnow", "steam", "xbox", "desktop"};
    /** The PC app is listed as "PlayNow" (kept when it became CouchOn); "CouchOn" is accepted too. */
    static final String[] APP_NAMES = {"PlayNow", "Steam Big Picture", "Xbox", "Desktop"};

    private PcLink() {}

    public interface Go { void start(NvApp app); }

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("playnow_targets", Context.MODE_PRIVATE); }
    /** Remembered target for this PC, or null to ask */
    public static String remembered(Context c, String pcUuid) { return sp(c).getString("t:" + pcUuid, null); }
    public static void remember(Context c, String pcUuid, String id) {
        if (id == null) sp(c).edit().remove("t:" + pcUuid).apply(); else sp(c).edit().putString("t:" + pcUuid, id).apply();
    }

    static int labelOf(String id) {
        switch (id) {
            case "steam": return R.string.pn_target_steam;
            case "xbox": return R.string.pn_target_xbox;
            case "desktop": return R.string.pn_target_desktop;
            default: return R.string.pn_target_playnow;
        }
    }
    public static String label(Context c, String id) { return id == null ? c.getString(R.string.pn_target_ask) : c.getString(labelOf(id)); }

    static NvApp find(List<NvApp> apps, String name) {
        for (NvApp a : apps) if (a.getAppName().equalsIgnoreCase(name)) return a;
        return null;
    }

    /**
     * Before a stream: say hello (in the background), warn about versions, then start the remembered target
     * or ask. {@code http} may be null (no binder): then it just asks.
     */
    public static void connect(Activity a, String pcUuid, String pcName, List<NvApp> apps, AudioOut.HttpSource http, Go go) {
        new Thread(() -> {
            JSONObject hello = null;
            try { if (http != null) hello = new JSONObject(http.get().playNow("playnow/hello", "version=" + Updater.current() + "&compat=" + COMPAT)); }
            catch (Exception ignored) {}   // PlayNow Host 0.1.3 or older: no hello
            final JSONObject h = hello;
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                versions(a, pcUuid, pcName, h, http, () -> choose(a, pcUuid, pcName, apps, h, go, false));
            });
        }).start();
    }

    // ── versions ──
    static void versions(Activity a, String pcUuid, String pcName, JSONObject h, AudioOut.HttpSource http, Runnable then) {
        SharedPreferences p = sp(a);
        if (h == null) {
            // old Host (no hello): warn once per PC per app version
            String k = "old:" + pcUuid + ":" + Updater.current();
            if (p.getBoolean(k, false)) { then.run(); return; }
            p.edit().putBoolean(k, true).apply();
            new AlertDialog.Builder(a).setTitle(R.string.pn_ver_host_old_title)
                    .setMessage(a.getString(R.string.pn_ver_host_old, pcName))
                    .setPositiveButton(R.string.pn_ver_continue, (d, w) -> then.run())
                    .setOnCancelListener(d -> then.run()).show();
            return;
        }
        int hostCompat = h.optInt("compat", 0), minMine = h.optInt("min_android_compat", 0);
        String hostVer = h.optString("version", "?");
        if (minMine > COMPAT || h.optBoolean("android_update", false)) {
            // this app is too old for the PC, or the PC asked us to update
            new AlertDialog.Builder(a).setTitle(minMine > COMPAT ? R.string.pn_ver_app_old_title : R.string.pn_ver_app_asked_title)
                    .setMessage(a.getString(minMine > COMPAT ? R.string.pn_ver_app_old : R.string.pn_ver_app_asked, Updater.current(), pcName, hostVer))
                    .setPositiveButton(R.string.pn_ver_update_app, (d, w) -> updateApp(a))
                    .setNegativeButton(minMine > COMPAT ? R.string.pn_ver_cancel : R.string.pn_ver_continue, (d, w) -> { if (minMine <= COMPAT) then.run(); })
                    .show();
            return;
        }
        if (hostCompat < COMPAT) {
            String k = "hold:" + pcUuid + ":" + hostVer;
            if (p.getBoolean(k, false)) { then.run(); return; }
            p.edit().putBoolean(k, true).apply();
            new AlertDialog.Builder(a).setTitle(R.string.pn_ver_host_old_title)
                    .setMessage(a.getString(R.string.pn_ver_host_older, pcName, hostVer))
                    .setPositiveButton(R.string.pn_ver_update_pc, (d, w) -> updatePc(a, http, then))
                    .setNegativeButton(R.string.pn_ver_continue, (d, w) -> then.run()).show();
            return;
        }
        if (hostCompat > COMPAT && !p.getBoolean("soft:" + pcUuid + ":" + hostVer, false)) {
            p.edit().putBoolean("soft:" + pcUuid + ":" + hostVer, true).apply();
            Toast.makeText(a, a.getString(R.string.pn_ver_soft, hostVer), Toast.LENGTH_LONG).show();
        }
        JSONObject up = h.optJSONObject("update");
        if (up != null && up.optBoolean("available", false) && !p.getBoolean("avail:" + pcUuid + ":" + up.optString("latest"), false)) {
            p.edit().putBoolean("avail:" + pcUuid + ":" + up.optString("latest"), true).apply();
            Toast.makeText(a, a.getString(R.string.pn_ver_host_new, up.optString("latest")), Toast.LENGTH_LONG).show();
        }
        then.run();
    }

    static void updateApp(Activity a) {
        Updater.check(a, (r, err) -> {
            if (r != null) Updater.offer(a, r, false);
            else Toast.makeText(a, err != null ? a.getString(R.string.pn_upd_failed, err) : a.getString(R.string.pn_upd_latest), Toast.LENGTH_LONG).show();
        });
    }

    /** Ask PlayNow Host to update itself (official release, checked on the PC), then follow its progress. */
    public static void updatePc(Activity a, AudioOut.HttpSource http, Runnable after) {
        if (http == null) return;
        AlertDialog dlg = new AlertDialog.Builder(a).setTitle(R.string.pn_ver_update_pc).setMessage(R.string.pn_ver_pc_starting)
                .setNegativeButton(R.string.pn_ver_close, null).show();
        new Thread(() -> {
            String msg;
            try {
                JSONObject j = new JSONObject(http.get().playNow("playnow/update", "action=install"));
                if (j.has("error")) msg = a.getString(R.string.pn_ver_pc_failed, j.optString("error"));
                else {
                    msg = null;
                    for (int i = 0; i < 240 && dlg.isShowing(); i++) {
                        Thread.sleep(1000);
                        try {
                            j = new JSONObject(http.get().playNow("playnow/update", ""));
                            String st = j.optString("state"), m = st.equals("downloading") ? j.optInt("progress") + "%" : j.optString("message");
                            JSONObject last = j.optJSONObject("last");
                            if (st.equals("failed")) { msg = a.getString(R.string.pn_ver_pc_failed, j.optString("message")); break; }
                            if (last != null && "done".equals(last.optString("state")) && !j.optString("installed").isEmpty() && j.optString("installed").equals(last.optString("to"))) {
                                msg = a.getString(R.string.pn_ver_pc_done, j.optString("installed")); break;
                            }
                            String show = a.getString(R.string.pn_ver_pc_progress, st, m);
                            a.runOnUiThread(() -> dlg.setMessage(show));
                        } catch (Exception restarting) {
                            a.runOnUiThread(() -> dlg.setMessage(a.getString(R.string.pn_ver_pc_restarting)));
                        }
                    }
                    if (msg == null) msg = a.getString(R.string.pn_ver_pc_restarting);
                }
            } catch (Exception e) {
                msg = a.getString(R.string.pn_ver_pc_unsupported);
            }
            final String fm = msg;
            a.runOnUiThread(() -> { if (dlg.isShowing()) dlg.setMessage(fm); });
        }).start();
    }

    // ── what to start ──
    public static void choose(Activity a, String pcUuid, String pcName, List<NvApp> apps, JSONObject hello, Go go, boolean forceAsk) {
        String rem = forceAsk ? null : remembered(a, pcUuid);
        boolean[] ok = new boolean[TARGETS.length];
        String[] why = new String[TARGETS.length];
        NvApp[] app = new NvApp[TARGETS.length];
        JSONArray t = hello != null ? hello.optJSONArray("targets") : null;
        for (int i = 0; i < TARGETS.length; i++) {
            app[i] = find(apps, APP_NAMES[i]);
            if (app[i] == null && i == 0) app[i] = find(apps, "CouchOn");
            ok[i] = app[i] != null;
            why[i] = ok[i] ? "" : a.getString(i == 2 ? R.string.pn_target_need_host : R.string.pn_target_missing);
            if (t != null) for (int k = 0; k < t.length(); k++) {
                JSONObject o = t.optJSONObject(k);
                if (o != null && TARGETS[i].equals(o.optString("id")) && !o.optBoolean("available", true)) { ok[i] = false; why[i] = o.optString("reason"); }
            }
        }
        if (rem != null) {
            int i = java.util.Arrays.asList(TARGETS).indexOf(rem);
            if (i >= 0 && ok[i]) { go.start(app[i]); return; }
        }
        String[] labels = new String[TARGETS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = a.getString(labelOf(TARGETS[i])) + (ok[i] ? "" : "\n" + why[i]);
        CheckBox remember = new CheckBox(a);
        remember.setText(R.string.pn_target_remember);
        int pad = (int) (20 * a.getResources().getDisplayMetrics().density);
        remember.setPadding(pad / 3, pad / 2, pad, pad / 2);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, labels) {
            @Override public boolean areAllItemsEnabled() { return false; }
            @Override public boolean isEnabled(int pos) { return ok[pos]; }
            @Override public View getView(int pos, View v, ViewGroup parent) {
                View r = super.getView(pos, v, parent);
                r.setAlpha(ok[pos] ? 1f : 0.4f);
                if (r instanceof TextView) ((TextView) r).setTextSize(16);
                return r;
            }
        };
        AlertDialog[] d = new AlertDialog[1];
        d[0] = new AlertDialog.Builder(a).setTitle(a.getString(R.string.pn_target_title, pcName))
                .setAdapter(ad, (dlg, w) -> {
                    if (!ok[w]) return;
                    if (remember.isChecked()) remember(a, pcUuid, TARGETS[w]);
                    go.start(app[w]);
                })
                .setView(remember)
                .setNegativeButton(android.R.string.cancel, null).create();
        d[0].show();
    }

    /** Settings / PC menu: change the remembered choice */
    public static void changeRemembered(Activity a, String pcUuid, String pcName, Runnable done) {
        String[] labels = new String[TARGETS.length + 1];
        labels[0] = a.getString(R.string.pn_target_ask);
        for (int i = 0; i < TARGETS.length; i++) labels[i + 1] = a.getString(labelOf(TARGETS[i]));
        String rem = remembered(a, pcUuid);
        int cur = rem == null ? 0 : java.util.Arrays.asList(TARGETS).indexOf(rem) + 1;
        new AlertDialog.Builder(a).setTitle(a.getString(R.string.pn_target_title, pcName)).setSingleChoiceItems(labels, cur, (d, w) -> {
            d.dismiss();
            remember(a, pcUuid, w == 0 ? null : TARGETS[w - 1]);
            if (done != null) done.run();
        }).show();
    }
}
