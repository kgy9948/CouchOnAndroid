package com.namulabs.playnow.p2p;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Build;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;

import org.json.JSONObject;

import java.net.InetAddress;

/** Labels and small dialogs for the built-in VPN (P2P). */
public final class P2pUi {
    private P2pUi() {}

    public static String pathLabel(Context c, String path) {
        if (path == null) return c.getString(R.string.p2p_path_unknown);
        switch (path) {
            case "lan": return c.getString(R.string.p2p_path_lan);
            case "tailscale": return c.getString(R.string.p2p_path_tailscale);
            case "upnp": return c.getString(R.string.p2p_path_upnp);
            case "internet": return c.getString(R.string.p2p_path_internet);
            case "p2p-lan": return c.getString(R.string.p2p_path_p2p_lan);
            case "p2p-ipv6": return c.getString(R.string.p2p_path_p2p_ipv6);
            case "p2p-internet": return c.getString(R.string.p2p_path_p2p_internet);
            default: return c.getString(R.string.p2p_path_p2p);
        }
    }
    public static String natLabel(Context c, String nat) {
        switch (nat == null ? "" : nat) {
            case "open": return c.getString(R.string.p2p_nat_open);
            case "cone": return c.getString(R.string.p2p_nat_cone);
            case "symmetric": return c.getString(R.string.p2p_nat_symmetric);
            default: return c.getString(R.string.p2p_nat_unknown);
        }
    }

    /** Short way-label for the PC list, or null on the home network (the usual case). */
    public static String pathShort(Context c, ComputerDetails d) {
        String p = P2p.path(c, d);
        if (p == null || "lan".equals(p)) return null;
        return p.startsWith("p2p") ? c.getString(R.string.p2p_path_p2p) : pathLabel(c, p);
    }

    /** Toast at stream start when not on the home network. */
    public static void streamStarted(Activity a, String host) {
        try {
            String path;
            if (P2p.isTunnel(host)) {
                Tunnel t = P2p.tunnelByLoop(host);
                path = t == null ? "p2p" : "p2p-" + t.pathKind();
            } else {
                InetAddress ip = InetAddress.getByName(host);
                byte[] b = ip.getAddress();
                if (b.length == 4 && (b[0] & 0xFF) == 100 && (b[1] & 0xC0) == 64) path = "tailscale";
                else if (Tunnel.isPublic(ip)) path = "internet";
                else return;
            }
            Toast.makeText(a, a.getString(R.string.p2p_stream_via, pathLabel(a, path)), Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {}
    }
    /** Ask for a code (paste or type). */
    public interface CodeDone { void done(String code); }
    public static void askCode(Activity a, String pcName, String current, CodeDone done) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * a.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView note = new TextView(a);
        note.setText(R.string.p2p_code_note);
        box.addView(note);
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setHint("XXXX-XXXX-XXXX-XXXX-XXXX-XXXX");
        if (current != null) e.setText(current);
        box.addView(e);
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(a.getString(R.string.p2p_code_title, pcName)).setView(box)
                .setPositiveButton(android.R.string.ok, null).setNegativeButton(android.R.string.cancel, null);
        if (current != null) b.setNeutralButton(R.string.p2p_code_clear, (d, w) -> done.done(null));
        AlertDialog d = b.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = P2pCode.normalize(e.getText().toString());
            if (n == null) { Toast.makeText(a, R.string.p2p_code_bad, Toast.LENGTH_LONG).show(); return; }
            d.dismiss();
            done.done(n);
        });
    }

    /** Connect through the tunnel and measure (round trip, TCP, stream-like UDP). */
    public static void test(Activity a, String uuid) {
        AlertDialog wait = new AlertDialog.Builder(a).setMessage(R.string.p2p_testing).setCancelable(true).show();
        new Thread(() -> {
            String msg;
            Tunnel t = null;
            try {
                long t0 = System.currentTimeMillis();
                boolean fresh = P2p.tunnel(uuid) == null;
                t = P2p.ensure(a, uuid);
                long ms = fresh ? System.currentTimeMillis() - t0 : 0;
                double[] e = t.udpEcho(40);
                double tcp = t.tcpBench(8L << 20);
                int pps = 2500;   // ~ 22 Mbit/s of 1100-byte packets
                double[] u = t.burst(pps * 2, 1100, pps);
                msg = a.getString(R.string.p2p_result, ms, pathLabel(a, "p2p-" + t.pathKind()),
                        e == null ? -1.0 : e[1], e == null ? -1.0 : e[0], e == null ? -1.0 : e[2], tcp, u[0], pps, u[1],
                        natLabel(a, t.myNat), natLabel(a, t.pcNat));
            } catch (Exception ex) {
                msg = failText(a, ex.getMessage());
            }
            final String m = msg;
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (wait.isShowing()) wait.dismiss();
                new AlertDialog.Builder(a).setTitle(R.string.p2p_test).setMessage(m).setPositiveButton(android.R.string.ok, null).show();
            });
        }, "p2p-test").start();
    }
    public static String failText(Context c, String why) {
        if ("no answer".equals(why)) return c.getString(R.string.p2p_fail_answer);
        if ("no broker".equals(why)) return c.getString(R.string.p2p_fail_broker);
        if ("no path".equals(why)) return c.getString(R.string.p2p_fail_path);
        if ("symmetric nat".equals(why)) return c.getString(R.string.p2p_fail_sym);
        return c.getString(R.string.p2p_fail_other, why);
    }

    /** "Find my PC" note as text. */
    public static String presenceText(Context c, JSONObject j) {
        if (j == null) return c.getString(R.string.p2p_find_none);
        String none = c.getString(R.string.p2p_none);
        String ts = j.optString("ts"); String ext = j.optString("ext");
        String extText = ext.isEmpty() ? (j.optBoolean("cgnat") ? c.getString(R.string.p2p_cgnat) : none) : ext + ":" + j.optInt("port", 47989);
        long at = j.optLong("at") * 1000;
        String when = at == 0 ? none : android.text.format.DateUtils.getRelativeTimeSpanString(at).toString();
        return c.getString(R.string.p2p_find_detail, j.optString("name"), j.optString("v"), ts.isEmpty() ? none : ts, extText, natLabel(c, j.optString("nat")), when);
    }
    public static String deviceName() { return Build.MODEL == null ? "Android" : Build.MODEL; }
}
