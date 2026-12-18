package com.namulabs.playnow.p2p;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.computers.ComputerDatabaseManager;
import com.limelight.nvstream.http.ComputerDetails;
import com.namulabs.playnow.SettingsBase;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Away from home (built-in VPN · P2P): per PC the connection code, on/off, "find my PC", the way in use and a tunnel test.
 * Also opens playnow://p2p?c=CODE (the QR code on the PC) and matches the code to a paired PC by its Host id.
 */
public class P2pActivity extends SettingsBase {
    public static final String EXTRA_UUID = "uuid";

    @Override protected int titleRes() { return R.string.p2p_title; }
    @Override protected boolean categorize() { return false; }

    private List<ComputerDetails> pcs() {
        List<ComputerDetails> out = new ArrayList<>();
        try {
            ComputerDatabaseManager db = new ComputerDatabaseManager(this);
            try { out.addAll(db.getAllComputers()); } finally { db.close(); }
        } catch (Exception ignored) {}
        String only = getIntent().getStringExtra(EXTRA_UUID);
        if (only != null) { List<ComputerDetails> one = new ArrayList<>(); for (ComputerDetails d : out) if (only.equals(d.uuid)) one.add(d); return one; }
        return out;
    }

    @Override protected void build() {
        note(getString(R.string.p2p_intro));
        note("⚠ " + getString(R.string.p2p_warn));
        note(getString(R.string.p2p_limits));
        List<ComputerDetails> list = pcs();
        if (list.isEmpty()) note(getString(R.string.p2p_no_pcs));
        for (ComputerDetails d : list) {
            if (d.uuid == null) continue;
            String uuid = d.uuid, name = d.name;
            header(name);
            row(getString(R.string.p2p_code), () -> {
                String c = P2p.code(this, uuid);
                return c == null ? getString(R.string.p2p_code_none) : c.substring(0, 4) + "-…-" + c.substring(c.length() - 4);
            }, v -> P2pUi.askCode(this, name, P2p.code(this, uuid), code -> {
                if (code == null) { P2p.set(this, uuid, null, false); refresh(); return; }
                boolean wasOn = P2p.on(this, uuid);
                P2p.set(this, uuid, code, wasOn);
                if (!wasOn) confirmOn(uuid, name); else refresh();
                readPresence(uuid);
            }));
            toggle(R.string.p2p_on, () -> P2p.on(this, uuid), v -> {
                if (!v) { P2p.set(this, uuid, P2p.code(this, uuid), false); refresh(); return; }
                if (P2p.code(this, uuid) == null) { Toast.makeText(this, R.string.p2p_need_code, Toast.LENGTH_LONG).show(); return; }
                confirmOn(uuid, name);
            });
            row(getString(R.string.p2p_find), () -> {
                JSONObject j = P2p.presence(this, uuid, false);
                if (j == null) return getString(R.string.p2p_find_none);
                String ts = j.optString("ts"), ext = j.optString("ext");
                return ts.length() > 0 ? "Tailscale " + ts : ext.length() > 0 ? "UPnP " + ext : P2pUi.natLabel(this, j.optString("nat"));
            }, v -> {
                if (P2p.code(this, uuid) == null) { Toast.makeText(this, R.string.p2p_need_code, Toast.LENGTH_LONG).show(); return; }
                readPresence(uuid);
            });
            row(getString(R.string.p2p_path), () -> {
                Tunnel t = P2p.tunnel(uuid);
                if (t != null) return P2pUi.pathLabel(this, "p2p-" + t.pathKind()) + (t.srtt >= 0 ? " · " + Math.round(t.srtt) + " ms" : "");
                String p = P2p.sp(this).getString("path:" + uuid, null);
                return p == null ? getString(R.string.p2p_path_unknown) : P2pUi.pathLabel(this, p);
            }, null);
            row(getString(R.string.p2p_test), null, v -> {
                if (P2p.code(this, uuid) == null) { Toast.makeText(this, R.string.p2p_need_code, Toast.LENGTH_LONG).show(); return; }
                P2pUi.test(this, uuid);
            });
        }
        handleLink(getIntent());
    }

    private void confirmOn(String uuid, String name) {
        dialog().setTitle(getString(R.string.p2p_on_title, name))
                .setMessage(getString(R.string.p2p_warn) + "\n\n" + getString(R.string.p2p_limits))
                .setPositiveButton(R.string.p2p_turn_on, (d, w) -> { P2p.set(this, uuid, P2p.code(this, uuid), true); refresh(); })
                .setNegativeButton(android.R.string.cancel, (d, w) -> refresh())
                .show();
    }

    private void readPresence(String uuid) {
        Toast.makeText(this, R.string.p2p_find_reading, Toast.LENGTH_SHORT).show();
        String code = P2p.code(this, uuid);
        new Thread(() -> {
            JSONObject j = null;
            try { j = P2p.fetchPresence(code, 6000); } catch (Exception ignored) {}
            if (j != null) P2p.savePresence(this, uuid, j);
            final JSONObject r = j;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                refresh();
                dialog().setTitle(R.string.p2p_find).setMessage(P2pUi.presenceText(this, r)).setPositiveButton(android.R.string.ok, null).show();
            });
        }, "p2p-find").start();
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); handleLink(intent); }

    /** playnow://p2p?c=CODE */
    private void handleLink(Intent intent) {
        Uri u = intent == null ? null : intent.getData();
        if (u == null || !"p2p".equals(u.getHost())) return;
        String code = P2pCode.normalize(u.getQueryParameter("c"));
        intent.setData(null);
        if (code == null) { Toast.makeText(this, R.string.p2p_code_bad, Toast.LENGTH_LONG).show(); return; }
        AlertDialog wait = dialog().setMessage(R.string.p2p_link_reading).setCancelable(true).show();
        new Thread(() -> {
            JSONObject j = null;
            try { j = P2p.fetchPresence(code, 6000); } catch (Exception ignored) {}
            final JSONObject note = j;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (wait.isShowing()) wait.dismiss();
                List<ComputerDetails> all = pcs();
                if (note != null) {
                    String uuid = note.optString("uuid");
                    for (ComputerDetails d : all) {
                        if (d.uuid != null && d.uuid.equalsIgnoreCase(uuid)) {
                            dialog().setTitle(R.string.p2p_link_title).setMessage(getString(R.string.p2p_link_match, d.name) + "\n\n⚠ " + getString(R.string.p2p_warn))
                                    .setPositiveButton(R.string.p2p_turn_on, (x, w) -> { P2p.set(this, d.uuid, code, true); P2p.savePresence(this, d.uuid, note); refresh(); })
                                    .setNegativeButton(android.R.string.cancel, null).show();
                            return;
                        }
                    }
                    dialog().setTitle(R.string.p2p_link_title).setMessage(getString(R.string.p2p_link_nomatch, note.optString("name"))).setPositiveButton(android.R.string.ok, null).show();
                    return;
                }
                if (all.isEmpty()) { dialog().setTitle(R.string.p2p_link_title).setMessage(R.string.p2p_no_pcs).setPositiveButton(android.R.string.ok, null).show(); return; }
                String[] names = new String[all.size()];
                for (int i = 0; i < names.length; i++) names[i] = all.get(i).name;
                dialog().setTitle(R.string.p2p_link_pick).setItems(names, (x, w) -> {
                    ComputerDetails d = all.get(w);
                    P2p.set(this, d.uuid, code, P2p.on(this, d.uuid));
                    confirmOn(d.uuid, d.name);
                }).setNegativeButton(android.R.string.cancel, null).show();
            });
        }, "p2p-link").start();
    }
}
