package com.namulabs.playnow.p2p;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import com.limelight.nvstream.http.ComputerDetails;

import org.json.JSONObject;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Built-in VPN (P2P) on the phone: per-PC connection code, "find my PC" (sealed retained note from PlayNow on the PC),
 * and the fallback used by the PC poller when the home-network addresses don't answer:
 *   Moonlight's own addresses (same network, manual, remote, IPv6) → Tailscale address of the PC → UPnP outside address → P2P tunnel.
 * Each PC gets its own loopback address 127.80.0.x for its tunnel, so Moonlight connects to it like to any PC.
 */
public final class P2p {
    private P2p() {}
    private static final String TAG = "PlayNowP2P";
    static { Tunnel.logger = s -> Log.i(TAG, s); }

    static SharedPreferences sp(Context c) { return c.getApplicationContext().getSharedPreferences("playnow_p2p", Context.MODE_PRIVATE); }

    public static String code(Context c, String uuid) { return uuid == null ? null : sp(c).getString("code:" + uuid, null); }
    public static boolean on(Context c, String uuid) { return uuid != null && sp(c).getBoolean("on:" + uuid, false) && code(c, uuid) != null; }
    public static void set(Context c, String uuid, String code, boolean on) {
        SharedPreferences.Editor e = sp(c).edit();
        if (code == null) e.remove("code:" + uuid).remove("pc:" + uuid); else e.putString("code:" + uuid, code);
        e.putBoolean("on:" + uuid, on && code != null).apply();
        synchronized (P2p.class) { nextTry.remove(uuid); }
        if (!on || code == null) close(uuid);
    }

    /** 127.80.0.x for this PC (kept). */
    public static synchronized InetAddress loopFor(Context c, String uuid) {
        SharedPreferences p = sp(c);
        int slot = p.getInt("slot:" + uuid, 0);
        if (slot == 0) { slot = p.getInt("slots", 0) % 250 + 1; p.edit().putInt("slot:" + uuid, slot).putInt("slots", slot).apply(); }
        try { return InetAddress.getByAddress(new byte[]{127, 80, 0, (byte) slot}); } catch (Exception e) { throw new RuntimeException(e); }
    }
    public static boolean isTunnel(String address) { return address != null && address.startsWith("127.80."); }

    // ── tunnels ──
    private static final Map<String, Tunnel> tunnels = new HashMap<>();
    private static final Map<String, Long> nextTry = new HashMap<>();
    private static final Map<String, Long> lastUse = new HashMap<>();
    private static final Map<String, String> lastError = new HashMap<>();
    private static Thread reaper;

    public static synchronized Tunnel tunnel(String uuid) { Tunnel t = tunnels.get(uuid); return t != null && !t.dead ? t : null; }
    public static synchronized Tunnel tunnelByLoop(String address) {
        for (Tunnel t : tunnels.values()) if (!t.dead && t.loop.getHostAddress().equals(address)) return t;
        return null;
    }
    public static synchronized String lastError(String uuid) { return lastError.get(uuid); }
    public static synchronized void close(String uuid) { Tunnel t = tunnels.remove(uuid); if (t != null) t.close(); }

    /** Open (or reuse) the tunnel to this PC. Blocking: a few seconds. */
    public static Tunnel ensure(Context c, String uuid) throws Exception {
        synchronized (P2p.class) {
            Tunnel t = tunnel(uuid);
            if (t != null) { lastUse.put(uuid, System.currentTimeMillis()); return t; }
        }
        String code = code(c, uuid);
        if (code == null) throw new Exception("no code");
        Tunnel t = new Tunnel(loopFor(c, uuid));
        try {
            t.connect(code, Build.MODEL == null ? "Android" : Build.MODEL, 9000);
        } catch (Exception e) {
            synchronized (P2p.class) { lastError.put(uuid, e.getMessage()); }
            throw e;
        }
        synchronized (P2p.class) {
            Tunnel old = tunnels.put(uuid, t);
            if (old != null) old.close();
            lastUse.put(uuid, System.currentTimeMillis());
            lastError.remove(uuid);
            sp(c).edit().putString("path:" + uuid, "p2p-" + t.pathKind()).apply();
            startReaper();
        }
        return t;
    }

    /** Close tunnels nobody used for 3 minutes (no stream traffic, no polls). */
    private static void startReaper() {
        if (reaper != null) return;
        reaper = new Thread(() -> {
            while (true) {
                try { Thread.sleep(20000); } catch (InterruptedException e) { return; }
                synchronized (P2p.class) {
                    long now = System.currentTimeMillis();
                    for (String id : tunnels.keySet().toArray(new String[0])) {
                        Tunnel t = tunnels.get(id);
                        Long u = lastUse.get(id);
                        long used = Math.max(u == null ? 0 : u, t.lastAppUse());
                        if (t.dead || now - used > 180000) { tunnels.remove(id); t.close(); }
                    }
                }
            }
        }, "p2p-reaper");
        reaper.setDaemon(true);
        reaper.start();
    }

    // ── find my PC ──
    /** Read the PC's sealed note from the broker (retained). Blocking. */
    public static JSONObject fetchPresence(String code, int timeoutMs) throws Exception {
        byte[] secret = P2pCode.parse(code);
        if (secret == null) throw new Exception("bad code");
        String topic = P2pCode.topic(secret) + "/pc";
        byte[] key = P2pCode.sealKey(secret);
        final String[] got = new String[1];
        CountDownLatch done = new CountDownLatch(1);
        try (Mqtt mq = Mqtt.connect((tp, msg) -> {
            if (!tp.equals(topic) || msg.isEmpty()) return;
            String t = P2pCode.open(key, msg);
            if (t != null) { got[0] = t; done.countDown(); }
        })) {
            mq.subscribe(topic);
            done.await(timeoutMs, TimeUnit.MILLISECONDS);
        }
        return got[0] == null ? null : new JSONObject(got[0]);
    }
    /** Cached note (refreshed when older than 10 minutes if {@code refresh}). */
    public static JSONObject presence(Context c, String uuid, boolean refresh) {
        SharedPreferences p = sp(c);
        String raw = p.getString("pc:" + uuid, null);
        long at = p.getLong("pcat:" + uuid, 0);
        if (refresh && System.currentTimeMillis() - at > 600000) {
            try {
                JSONObject j = fetchPresence(code(c, uuid), 5000);
                p.edit().putLong("pcat:" + uuid, System.currentTimeMillis()).apply();
                if (j != null) { p.edit().putString("pc:" + uuid, j.toString()).apply(); return j; }
            } catch (Exception ignored) {}
        }
        try { return raw == null ? null : new JSONObject(raw); } catch (Exception e) { return null; }
    }
    public static void savePresence(Context c, String uuid, JSONObject j) {
        sp(c).edit().putString("pc:" + uuid, j.toString()).putLong("pcat:" + uuid, System.currentTimeMillis()).apply();
    }

    // ── poll fallback (called by ComputerManagerService when no usual address answers) ──
    public interface Poller { ComputerDetails poll(ComputerDetails.AddressTuple a); }

    public static ComputerDetails fallbackPoll(Context c, ComputerDetails d, Poller poller) {
        if (d == null || d.uuid == null || !on(c, d.uuid)) return null;
        String uuid = d.uuid;
        // A tunnel that is already up: just use it
        Tunnel live = tunnel(uuid);
        if (live != null) {
            ComputerDetails r = poller.poll(new ComputerDetails.AddressTuple(live.loop.getHostAddress(), live.basePort));
            if (r != null) { r.activeAddress = new ComputerDetails.AddressTuple(live.loop.getHostAddress(), live.basePort); use(c, uuid, "p2p-" + live.pathKind()); return r; }
        }
        synchronized (P2p.class) {
            Long next = nextTry.get(uuid);
            if (next != null && System.currentTimeMillis() < next) return null;
            nextTry.put(uuid, System.currentTimeMillis() + 30000);   // at most one try every 30 s while the PC is unreachable
        }
        JSONObject pc = presence(c, uuid, true);
        int port = pc != null ? pc.optInt("port", 47989) : 47989;
        // Tailscale, then the UPnP outside address
        if (pc != null) {
            for (String[] k : new String[][]{{"ts", "tailscale"}, {"ext", "upnp"}}) {
                String ip = pc.optString(k[0]);
                if (ip.isEmpty()) continue;
                ComputerDetails.AddressTuple a = new ComputerDetails.AddressTuple(ip, port);
                ComputerDetails r = poller.poll(a);
                if (r != null) { r.activeAddress = a; use(c, uuid, k[1]); synchronized (P2p.class) { nextTry.remove(uuid); } return r; }
            }
        }
        // P2P tunnel
        try {
            Tunnel t = ensure(c, uuid);
            ComputerDetails.AddressTuple a = new ComputerDetails.AddressTuple(t.loop.getHostAddress(), t.basePort);
            ComputerDetails r = poller.poll(a);
            if (r != null) { r.activeAddress = a; use(c, uuid, "p2p-" + t.pathKind()); synchronized (P2p.class) { nextTry.remove(uuid); } return r; }
        } catch (Exception e) {
            Log.i(TAG, "tunnel to " + d.name + ": " + e.getMessage());
        }
        return null;
    }
    private static void use(Context c, String uuid, String path) {
        synchronized (P2p.class) { lastUse.put(uuid, System.currentTimeMillis()); }
        if (!path.equals(sp(c).getString("path:" + uuid, ""))) sp(c).edit().putString("path:" + uuid, path).apply();
    }

    // ── which way we reach a PC ──
    /** lan / tailscale / upnp / internet / p2p-lan / p2p-internet / p2p-ipv6, or null when offline. */
    public static String path(Context c, ComputerDetails d) {
        if (d == null || d.activeAddress == null || d.state != ComputerDetails.State.ONLINE) return null;
        String a = d.activeAddress.address;
        if (isTunnel(a)) { Tunnel t = tunnel(d.uuid); return t != null ? "p2p-" + t.pathKind() : "p2p-internet"; }
        try {
            InetAddress ip = InetAddress.getByName(a);
            byte[] b = ip.getAddress();
            if (b.length == 4 && (b[0] & 0xFF) == 100 && (b[1] & 0xC0) == 64) return "tailscale";
            if (!Tunnel.isPublic(ip)) return "lan";
            JSONObject pc = presence(c, d.uuid, false);
            if (pc != null && a.equals(pc.optString("ext"))) return "upnp";
            return "internet";
        } catch (Exception e) { return "lan"; }
    }
}
