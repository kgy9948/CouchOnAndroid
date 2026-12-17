package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.preference.PreferenceManager;
import android.view.Display;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.nvstream.http.NvHTTP;

import org.json.JSONObject;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Connection test to a PlayNow Host: download speed (HTTPS), latency and jitter, and packet loss (UDP echo on the
 * host's base port + 25), then a recommended resolution / frame rate / bitrate that can be applied in one tap.
 */
public final class SpeedTest {
    private SpeedTest() {}

    static final class Result {
        double mbps = -1, rtt = -1, jitter = -1, loss = -1;
        String res;
        int fps, kbps;
        final List<String> notes = new ArrayList<>();
    }

    /** {resolution, fps, bitrate kbps} from the best down to the lightest. */
    private static final Object[][] LEVELS = {
            {"3840x2160", 120, 150000}, {"3840x2160", 60, 80000}, {"2560x1440", 120, 70000}, {"2560x1440", 60, 40000},
            {"1920x1080", 120, 35000}, {"1920x1080", 60, 20000}, {"1280x720", 60, 10000}, {"1280x720", 30, 5000}};

    public static void show(Activity a, String host, AudioOut.HttpSource src) {
        TextView t = new TextView(a);
        int p = Math.round(20 * a.getResources().getDisplayMetrics().density);
        t.setPadding(p, p / 2, p, 0);
        t.setTextSize(15);
        t.setText(R.string.pn_speed_running);
        AlertDialog dlg = new AlertDialog.Builder(a).setTitle(R.string.pn_speed_title).setView(t)
                .setNegativeButton(R.string.pn_speed_close, null).setCancelable(false).show();
        final boolean[] cancelled = {false};
        dlg.setOnDismissListener(d -> cancelled[0] = true);
        new Thread(() -> {
            Result r = new Result();
            String err = null;
            try {
                NvHTTP http = src.get();
                step(a, t, R.string.pn_speed_step_ping);
                int echoPort = ping(http, r);
                if (cancelled[0]) return;
                step(a, t, R.string.pn_speed_step_udp);
                udp(host, echoPort, r);
                if (cancelled[0]) return;
                step(a, t, R.string.pn_speed_step_download);
                download(http, r, cancelled);
                recommend(a, r);
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String er = err;
            a.runOnUiThread(() -> {
                if (cancelled[0] || a.isFinishing()) return;
                if (er != null || r.mbps < 0) {
                    t.setText(a.getString(R.string.pn_speed_failed) + (er == null ? "" : "\n\n" + er));
                    return;
                }
                t.setText(report(a, r));
                com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT);
                AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(R.string.pn_speed_title).setMessage(report(a, r))
                        .setPositiveButton(R.string.pn_speed_apply, (d, w) -> apply(a, r))
                        .setNegativeButton(R.string.pn_speed_close, null)
                        .setNeutralButton(R.string.pn_speed_again, (d, w) -> show(a, host, src));
                dlg.dismiss();
                b.show();
            });
        }).start();
    }

    private static void step(Activity a, TextView t, int res) { a.runOnUiThread(() -> t.setText(res)); }

    /** HTTPS round trips; returns the UDP echo port the host reports. */
    private static int ping(NvHTTP http, Result r) throws Exception {
        int port = 0;
        List<Double> ms = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            long t0 = System.nanoTime();
            String s = http.playNow("playnow/ping", null);
            double d = (System.nanoTime() - t0) / 1e6;
            if (i == 0) port = new JSONObject(s).optInt("echo_port", 0);
            if (i >= 2) ms.add(d);   // the first ones include the TLS handshake
        }
        r.rtt = avg(ms);
        r.jitter = jitter(ms);
        return port;
    }

    /** 300 UDP packets of 1200 bytes, one every 4 ms (about 2.4 Mbps), echoed by the host. */
    private static void udp(String host, int port, Result r) {
        if (port <= 0) { r.notes.add("udp:none"); return; }
        final int n = 300;
        try (DatagramSocket s = new DatagramSocket()) {
            InetAddress addr = InetAddress.getByName(host);
            s.setSoTimeout(1500);
            long[] sent = new long[n];
            double[] back = new double[n];
            Arrays.fill(back, -1);
            Thread rx = new Thread(() -> {
                byte[] buf = new byte[1500];
                DatagramPacket in = new DatagramPacket(buf, buf.length);
                while (true) {
                    try {
                        s.receive(in);
                    } catch (SocketTimeoutException e) {
                        return;
                    } catch (Exception e) {
                        return;
                    }
                    if (in.getLength() < 12) continue;
                    int seq = ByteBuffer.wrap(buf, 8, 4).getInt();
                    if (seq >= 0 && seq < n && back[seq] < 0) back[seq] = (System.nanoTime() - sent[seq]) / 1e6;
                }
            });
            rx.start();
            byte[] out = new byte[1200];
            System.arraycopy("PNSPEED1".getBytes(), 0, out, 0, 8);
            for (int i = 0; i < n; i++) {
                ByteBuffer.wrap(out, 8, 4).putInt(i);
                sent[i] = System.nanoTime();
                s.send(new DatagramPacket(out, out.length, addr, port));
                Thread.sleep(4);
            }
            rx.join(2500);
            List<Double> got = new ArrayList<>();
            for (double b : back) if (b >= 0) got.add(b);
            if (got.isEmpty()) { r.notes.add("udp:none"); return; }
            r.loss = 100.0 * (n - got.size()) / n;
            double j = jitter(got);
            if (j >= 0) r.jitter = j;   // UDP jitter is closer to what the stream sees
            double rtt = avg(got);
            if (rtt >= 0) r.rtt = rtt;
        } catch (Exception e) {
            r.notes.add("udp:none");
        }
    }

    /** Downloads for about 3 seconds (after a warm-up) and measures the speed. */
    private static void download(NvHTTP http, Result r, boolean[] cancelled) throws Exception {
        long[] first = http.playNowDownload(1024);   // warm-up, picks the size
        int kb = first[1] < 150_000_000L ? 16384 : first[1] < 600_000_000L ? 4096 : 1024;
        long bytes = 0, nanos = 0;
        for (int i = 0; i < 8 && nanos < 3_000_000_000L && !cancelled[0]; i++) {
            long[] d = http.playNowDownload(kb);
            bytes += d[0];
            nanos += d[1];
        }
        if (nanos > 0) r.mbps = bytes * 8.0 / (nanos / 1e9) / 1e6;
    }

    private static double avg(List<Double> l) {
        if (l.isEmpty()) return -1;
        double s = 0;
        for (double d : l) s += d;
        return s / l.size();
    }

    /** Mean difference between successive round trips (RFC 3550 style). */
    private static double jitter(List<Double> l) {
        if (l.size() < 2) return -1;
        double s = 0;
        for (int i = 1; i < l.size(); i++) s += Math.abs(l.get(i) - l.get(i - 1));
        return s / (l.size() - 1);
    }

    private static void recommend(Activity a, Result r) {
        Display disp = a.getWindowManager().getDefaultDisplay();
        Point size = new Point();
        disp.getRealSize(size);
        long nativePx = (long) Math.max(size.x, size.y) * Math.min(size.x, size.y);
        float maxHz = disp.getRefreshRate();
        if (android.os.Build.VERSION.SDK_INT >= 23) for (Display.Mode m : disp.getSupportedModes()) maxHz = Math.max(maxHz, m.getRefreshRate());
        double usable = Math.min(150, r.mbps * 0.7) * 1000;   // keep 30 % headroom
        int pick = LEVELS.length - 1;
        for (int i = 0; i < LEVELS.length; i++) {
            String[] wh = ((String) LEVELS[i][0]).split("x");
            long px = Long.parseLong(wh[0]) * Long.parseLong(wh[1]);
            if (px > nativePx * 1.05 || (int) LEVELS[i][1] > maxHz + 1) continue;
            if ((int) LEVELS[i][2] <= usable) { pick = i; break; }
        }
        boolean shaky = r.loss > 2 || r.jitter > 10;
        if (shaky && pick < LEVELS.length - 1) pick++;
        if (r.loss > 2 || r.jitter > 10) r.notes.add(a.getString(R.string.pn_speed_note_wifi));
        if (r.rtt > 40) r.notes.add(a.getString(R.string.pn_speed_note_far));
        if (r.notes.contains("udp:none")) {
            r.notes.remove("udp:none");
            r.notes.add(a.getString(R.string.pn_speed_note_udp));
        }
        r.res = (String) LEVELS[pick][0];
        r.fps = (int) LEVELS[pick][1];
        int base = (int) LEVELS[pick][2];
        int kbps = (int) Math.min(usable, base * 1.5);
        r.kbps = Math.max(base / 2, Math.round(kbps / 5000f) * 5000);
    }

    private static String report(Activity a, Result r) {
        StringBuilder b = new StringBuilder();
        b.append(a.getString(R.string.pn_speed_down, String.format(Locale.ROOT, "%.0f", r.mbps))).append('\n');
        b.append(a.getString(R.string.pn_speed_latency, String.format(Locale.ROOT, "%.1f", r.rtt),
                r.jitter < 0 ? "—" : String.format(Locale.ROOT, "%.1f", r.jitter))).append('\n');
        b.append(a.getString(R.string.pn_speed_loss, r.loss < 0 ? "—" : String.format(Locale.ROOT, "%.1f", r.loss))).append("\n\n");
        b.append(a.getString(R.string.pn_speed_reco, r.res, r.fps, r.kbps / 1000));
        for (String n : r.notes) b.append("\n• ").append(n);
        return b.toString();
    }

    @SuppressWarnings("deprecation")
    private static void apply(Activity a, Result r) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(a);
        sp.edit().putString("list_resolution", r.res).putString("list_fps", String.valueOf(r.fps)).putInt("seekbar_bitrate_kbps", r.kbps).apply();
        Toast.makeText(a, R.string.pn_speed_applied, Toast.LENGTH_SHORT).show();
    }
}
