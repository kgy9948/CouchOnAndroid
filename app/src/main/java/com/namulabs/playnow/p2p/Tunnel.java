package com.namulabs.playnow.p2p;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Built-in VPN (P2P tunnel), phone side. One UDP socket punched through both NATs (STUN + same-network + IPv6 candidates
 * exchanged over sealed MQTT), carrying encrypted frames — same rules as PlayNow for Windows (src/P2p/Tunnel.cs):
 *  - streaming UDP (video / control / audio = Host base port +9 / +10 / +11) as is, never resent (lowest latency)
 *  - TCP (HTTPS -5, HTTP +0, RTSP +21) with sequence numbers, ACK + SACK and resends.
 * Moonlight then simply connects to {@link #loop} (127.80.0.x) on the usual ports; nothing in Moonlight changes.
 * Plain Java (no Android APIs).
 */
public final class Tunnel {
    public interface Log { void log(String s); }
    public static volatile Log logger = s -> {};
    private static void log(String s) { try { logger.log(s); } catch (Exception ignored) {} }

    static final byte PING = 1, PONG = 2, CLOSE = 3, UDP = 0x10, BURST = 0x11, SEG = 0x20, ACK = 0x21, RST = 0x22;
    static final int MSS = 1150, MAX_WND = 256, MAX_RECV_BUF = 1024;

    public final InetAddress loop;
    public int basePort = 47989;
    /** Tests only: shift the local listening ports (a desktop JVM next to the Host cannot take the Host's own ports). */
    public int listenOffset = 0;
    /** Tests only: offer and try public (STUN) addresses only, to force the internet path. */
    public static volatile boolean testPublicOnly;
    public String pcName = "", pcUuid = "", pcNat = "", myNat = "";
    private DatagramSocket sock;
    private Cipher enc, dec;
    private SecretKeySpec key;
    private final byte[] sendSalt = {0, 0, 0, 1}, recvSalt = {0, 0, 0, 2};   // phone → PC = 1, PC → phone = 2
    private long sendCtr;
    private final Replay replay = new Replay();
    private volatile InetSocketAddress path;
    private long maxRecvCtr = -1;
    private final List<InetSocketAddress> remote = new ArrayList<>();
    public volatile boolean dead;
    private volatile long lastRecv = now(), probeUntil;
    public volatile double srtt = -1;
    public final AtomicLong bytesIn = new AtomicLong(), bytesOut = new AtomicLong();
    public final long since = System.currentTimeMillis();
    private final List<AutoCloseable> listeners = new ArrayList<>();
    private final ConcurrentHashMap<Integer, CStream> streams = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, UdpPort> udp = new ConcurrentHashMap<>();
    private final AtomicInteger nextSid = new AtomicInteger(1);
    public volatile Runnable onClosed;
    private volatile long appUse = System.currentTimeMillis();
    /** Last time Moonlight used the tunnel (wall clock ms); now while a TCP connection is open. */
    public long lastAppUse() { return streams.isEmpty() ? appUse : System.currentTimeMillis(); }

    static long now() { return System.nanoTime() / 1_000_000L; }

    public Tunnel(InetAddress loop) { this.loop = loop; }

    public InetSocketAddress path() { return path; }
    /** "same network", "IPv6" or "internet" */
    public String pathKind() {
        InetSocketAddress p = path;
        if (p == null) return "";
        if (p.getAddress() instanceof Inet6Address) return "ipv6";
        return isPublic(p.getAddress()) ? "internet" : "lan";
    }
    public static boolean isPublic(InetAddress a) {
        if (!(a instanceof Inet4Address)) return !a.isLinkLocalAddress() && !a.isSiteLocalAddress() && !a.isLoopbackAddress();
        byte[] b = a.getAddress(); int b0 = b[0] & 0xFF, b1 = b[1] & 0xFF;
        return !(b0 == 10 || b0 == 127 || b0 == 0 || (b0 == 172 && (b1 & 0xF0) == 16) || (b0 == 192 && b1 == 168) || (b0 == 100 && (b1 & 0xC0) == 64) || (b0 == 169 && b1 == 254) || b0 >= 224);
    }

    // ── candidates ──
    public static List<InetAddress> localAddresses() {
        List<InetAddress> list = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName() == null ? "" : ni.getName();
                if (n.startsWith("dummy")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address) { if (!a.isLinkLocalAddress() && !a.isLoopbackAddress()) list.add(a); }
                    else if (a instanceof Inet6Address) { byte[] b = a.getAddress(); if ((b[0] & 0xE0) == 0x20) list.add(InetAddress.getByAddress(b)); }
                }
            }
        } catch (Exception ignored) {}
        return list.size() > 10 ? list.subList(0, 10) : list;
    }

    public static final String[] STUN = {"stun.l.google.com:19302", "stun.cloudflare.com:3478"};
    public final List<InetSocketAddress> stunMapped = new ArrayList<>();

    private List<String> gather(int timeoutMs) {
        List<String> c = new ArrayList<>();
        int port = sock.getLocalPort();
        for (InetAddress a : localAddresses()) c.add(fmt(new InetSocketAddress(a, port)));
        Map<String, String> tx = new HashMap<>();
        for (String s : STUN) {
            try {
                int i = s.lastIndexOf(':');
                InetAddress ip = null;
                for (InetAddress x : InetAddress.getAllByName(s.substring(0, i))) if (x instanceof Inet4Address) { ip = x; break; }
                if (ip == null) continue;
                byte[] id = P2pCode.rand(12);
                byte[] req = new byte[20]; req[1] = 1; req[4] = 0x21; req[5] = 0x12; req[6] = (byte) 0xA4; req[7] = 0x42;
                System.arraycopy(id, 0, req, 8, 12);
                tx.put(P2pCode.b64(id), s);
                DatagramPacket p = new DatagramPacket(req, 20, new InetSocketAddress(ip, Integer.parseInt(s.substring(i + 1))));
                sock.send(p); sock.send(p);
            } catch (Exception ignored) {}
        }
        long end = now() + timeoutMs;
        byte[] buf = new byte[2048];
        try {
            while (now() < end && !tx.isEmpty()) {
                sock.setSoTimeout((int) Math.max(1, end - now()));
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try { sock.receive(p); } catch (java.net.SocketTimeoutException e) { break; }
                byte[] id = new byte[12];
                InetSocketAddress m = parseStun(buf, p.getLength(), id);
                if (m != null && tx.remove(P2pCode.b64(id)) != null) stunMapped.add(m);
            }
            sock.setSoTimeout(0);
        } catch (Exception ignored) {}
        for (InetSocketAddress m : stunMapped) { String f = fmt(m); if (!c.contains(f)) c.add(f); }
        return c;
    }
    public String natKind() {
        if (stunMapped.isEmpty()) return "unknown";
        int p0 = stunMapped.get(0).getPort();
        for (InetSocketAddress m : stunMapped) if (m.getPort() != p0) return "symmetric";
        return "cone";
    }
    static InetSocketAddress parseStun(byte[] b, int n, byte[] txOut) {
        if (n < 20 || b[0] != 1 || b[1] != 1 || b[4] != 0x21 || b[5] != 0x12 || b[6] != (byte) 0xA4 || b[7] != 0x42) return null;
        System.arraycopy(b, 8, txOut, 0, 12);
        int len = ((b[2] & 0xFF) << 8) | (b[3] & 0xFF), i = 20;
        InetSocketAddress found = null;
        while (i + 4 <= Math.min(n, 20 + len)) {
            int t = ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF), l = ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF), v = i + 4;
            if ((t == 0x20 || t == 0x01) && l >= 8 && v + l <= n) {
                boolean x = t == 0x20; int fam = b[v + 1];
                int port = ((b[v + 2] & 0xFF) << 8) | (b[v + 3] & 0xFF); if (x) port ^= 0x2112;
                try {
                    byte[] a = new byte[fam == 1 ? 4 : 16];
                    if (fam == 2 && l < 20) a = null;
                    if (a != null) {
                        for (int k = 0; k < a.length; k++) a[k] = (byte) (b[v + 4 + k] ^ (x ? b[4 + k] : 0));
                        found = new InetSocketAddress(InetAddress.getByAddress(a), port);
                        if (x) return found;
                    }
                } catch (Exception ignored) {}
            }
            i = v + ((l + 3) & ~3);
        }
        return found;
    }
    static String fmt(InetSocketAddress e) {
        return e.getAddress() instanceof Inet6Address ? "[" + e.getAddress().getHostAddress().replaceAll("%.*$", "") + "]:" + e.getPort() : e.getAddress().getHostAddress() + ":" + e.getPort();
    }
    static InetSocketAddress parseEp(String s) {
        try {
            int c = s.lastIndexOf(':');
            String h = s.substring(0, c); if (h.startsWith("[")) h = h.substring(1, h.length() - 1);
            return new InetSocketAddress(InetAddress.getByName(h), Integer.parseInt(s.substring(c + 1)));
        } catch (Exception e) { return null; }
    }

    /**
     * Signal through the broker, punch, and open the local ports. Throws with a short reason on failure.
     * @param name this phone's name (shown on the PC)
     */
    public void connect(String code, String name, int answerTimeoutMs) throws Exception {
        byte[] secret = P2pCode.parse(code);
        if (secret == null) throw new Exception("bad code");
        String topic = P2pCode.topic(secret);
        byte[] sk = P2pCode.sealKey(secret);
        sock = new DatagramSocket(null);
        sock.setReuseAddress(false);
        sock.setReceiveBufferSize(4 << 20); sock.setSendBufferSize(2 << 20);
        sock.bind(new InetSocketAddress(0));
        List<String> mine = gather(1200);
        if (testPublicOnly) { List<String> pub = new ArrayList<>(); for (InetSocketAddress m : stunMapped) pub.add(fmt(m)); mine = pub; }
        myNat = natKind();
        String id = P2pCode.b64(P2pCode.rand(9));
        byte[] offerNonce = P2pCode.rand(16);
        final String[] answer = new String[1];
        CountDownLatch got = new CountDownLatch(1);
        String replyTopic = topic + "/" + id;
        try (Mqtt mq = Mqtt.connect((tp, msg) -> {
            if (!tp.equals(replyTopic)) return;
            String t = P2pCode.open(sk, msg);
            if (t != null) { answer[0] = t; got.countDown(); }
        })) {
            mq.subscribe(replyTopic);
            JSONObject o = new JSONObject();
            o.put("t", "offer"); o.put("id", id); o.put("at", System.currentTimeMillis() / 1000); o.put("n", P2pCode.b64(offerNonce));
            o.put("c", new JSONArray(mine)); o.put("name", name);
            Thread.sleep(150);   // the SUBSCRIBE must land before the answer
            mq.publish(topic, P2pCode.seal(sk, o.toString()), false);
            if (!got.await(answerTimeoutMs, TimeUnit.MILLISECONDS)) { close(); throw new Exception("no answer"); }
        }
        JSONObject a = new JSONObject(answer[0]);
        if (!"answer".equals(a.optString("t"))) { close(); throw new Exception(a.optString("e", "refused")); }
        basePort = a.optInt("port", 47989); pcName = a.optString("name"); pcUuid = a.optString("uuid"); pcNat = a.optString("nat");
        JSONArray c = a.optJSONArray("c");
        if (c != null) for (int i = 0; i < c.length() && remote.size() < 16; i++) { InetSocketAddress e = parseEp(c.optString(i)); if (e != null && (!testPublicOnly || isPublic(e.getAddress()))) remote.add(e); }
        byte[] k = P2pCode.sessionKey(sk, offerNonce, P2pCode.unb64(a.optString("n")));
        key = new SecretKeySpec(k, "AES");
        enc = Cipher.getInstance("AES/GCM/NoPadding"); dec = Cipher.getInstance("AES/GCM/NoPadding");
        log("P2P answer from " + pcName + " cands " + c);
        probeUntil = now() + 12000;
        lastRecv = now();
        Thread r = new Thread(this::recvLoop, "p2p-recv"); r.setDaemon(true); r.setPriority(Thread.MAX_PRIORITY); r.start();
        Thread t = new Thread(this::tick, "p2p-tick"); t.setDaemon(true); t.start();
        long end = now() + 12000;
        while (path == null && now() < end && !dead) Thread.sleep(20);
        if (path == null) {
            close();
            throw new Exception("symmetric".equals(myNat) && "symmetric".equals(pcNat) ? "symmetric nat" : "no path");
        }
        // wait for one round trip so srtt is known
        for (int i = 0; i < 50 && srtt < 0; i++) Thread.sleep(10);
        openListeners();
    }

    private void openListeners() throws Exception {
        for (int p : new int[]{basePort - 5, basePort, basePort + 21}) {
            ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(loop, p + listenOffset), 16);
            listeners.add(ss);
            final int port = p;
            Thread th = new Thread(() -> {
                while (!dead) {
                    try {
                        Socket s = ss.accept();
                        s.setTcpNoDelay(true);
                        openStream(port, s);
                    } catch (Exception e) { if (dead) return; }
                }
            }, "p2p-accept-" + p);
            th.setDaemon(true); th.start();
        }
        for (int p : new int[]{basePort + 9, basePort + 10, basePort + 11}) {
            UdpPort u = new UdpPort(p);
            udp.put(p, u);
            listeners.add(u.s);
        }
    }

    // ── sending ──
    void send(byte[] frame, int len) {
        InetSocketAddress p = path;
        if (p != null) sendTo(frame, len, p);
    }
    private void sendTo(byte[] frame, int len, InetSocketAddress to) {
        if (dead || key == null) return;
        byte[] pkt = new byte[10 + len + 16];
        pkt[0] = 0x50; pkt[1] = 1;
        try {
            synchronized (enc) {
                long c = ++sendCtr;
                for (int i = 0; i < 8; i++) pkt[2 + i] = (byte) (c >> (56 - 8 * i));
                byte[] nonce = new byte[12];
                System.arraycopy(sendSalt, 0, nonce, 0, 4); System.arraycopy(pkt, 2, nonce, 4, 8);
                enc.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
                enc.updateAAD(pkt, 0, 10);
                enc.doFinal(frame, 0, len, pkt, 10);
            }
            sock.send(new DatagramPacket(pkt, pkt.length, to));
            bytesOut.addAndGet(pkt.length);
        } catch (Exception ignored) {}
    }

    private void recvLoop() {
        byte[] buf = new byte[65536], plain = new byte[65536], nonce = new byte[12];
        System.arraycopy(recvSalt, 0, nonce, 0, 4);
        DatagramPacket p = new DatagramPacket(buf, buf.length);
        while (!dead) {
            try {
                p.setLength(buf.length);
                sock.receive(p);
            } catch (Exception e) { if (dead) break; continue; }
            int n = p.getLength();
            if (n < 26 || buf[0] != 0x50 || buf[1] != 1) continue;
            long ctr = 0; for (int i = 0; i < 8; i++) ctr = (ctr << 8) | (buf[2 + i] & 0xFF);
            System.arraycopy(buf, 2, nonce, 4, 8);
            int len;
            try {
                synchronized (dec) {
                    dec.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, nonce));
                    dec.updateAAD(buf, 0, 10);
                    len = dec.doFinal(buf, 10, n - 10, plain, 0);
                }
            } catch (Exception e) { continue; }
            if (!replay.check(ctr)) continue;
            lastRecv = now(); bytesIn.addAndGet(n);
            InetSocketAddress src = (InetSocketAddress) p.getSocketAddress();
            if (ctr > maxRecvCtr) {
                maxRecvCtr = ctr;
                if (path == null || !path.equals(src)) { if (path == null) log("P2P path " + fmt(src)); path = src; }
            }
            try { handle(plain, len); } catch (Exception e) { log("P2P frame: " + e); }
        }
    }

    static int u16(byte[] b, int o) { return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF); }
    static long u32(byte[] b, int o) { return ((long) (b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF); }
    static void p16(byte[] b, int o, int v) { b[o] = (byte) (v >> 8); b[o + 1] = (byte) v; }
    static void p32(byte[] b, int o, long v) { b[o] = (byte) (v >> 24); b[o + 1] = (byte) (v >> 16); b[o + 2] = (byte) (v >> 8); b[o + 3] = (byte) v; }
    static void p64(byte[] b, int o, long v) { for (int i = 0; i < 8; i++) b[o + i] = (byte) (v >> (56 - 8 * i)); }
    static long g64(byte[] b, int o) { long v = 0; for (int i = 0; i < 8; i++) v = (v << 8) | (b[o + i] & 0xFF); return v; }

    private void handle(byte[] f, int len) {
        if (len < 1) return;
        switch (f[0]) {
            case PING:
                if (len >= 9) { byte[] r = new byte[9]; r[0] = PONG; System.arraycopy(f, 1, r, 1, 8); send(r, 9); }
                break;
            case PONG:
                if (len >= 9) rtt(now() - g64(f, 1));
                break;
            case CLOSE:
                log("P2P: PC closed the tunnel");
                close();
                break;
            case UDP: {
                if (len < 3) return;
                int port = u16(f, 1);
                if (port == 0) { BenchSink b = bench; if (b != null) b.on(f, len); return; }
                UdpPort u = udp.get(port);
                if (u != null) u.toApp(f, 3, len - 3);
                break;
            }
            case SEG: {
                if (len < 8) return;
                CStream s = streams.get(u16(f, 1));
                if (s == null) { byte[] r = new byte[3]; r[0] = RST; p16(r, 1, u16(f, 1)); send(r, 3); return; }
                byte[] data = new byte[len - 8]; System.arraycopy(f, 8, data, 0, data.length);
                s.onSeg(u32(f, 3), f[7], data);
                break;
            }
            case ACK: {
                CStream s = len >= 11 ? streams.get(u16(f, 1)) : null;
                if (s != null) s.onAck(u32(f, 3), u32(f, 7));
                break;
            }
            case RST: {
                CStream s = len >= 3 ? streams.get(u16(f, 1)) : null;
                if (s != null) s.abort(false);
                break;
            }
        }
    }

    void rtt(long ms) {
        if (ms < 0 || ms > 10000) return;
        srtt = srtt < 0 ? ms : srtt * 0.85 + ms * 0.15;
    }
    int rto() { return (int) Math.max(60, Math.min(1500, srtt < 0 ? 300 : srtt * 2 + 40)); }

    private void tick() {
        long lastPing = 0, lastProbe = 0;
        byte[] ping = new byte[9]; ping[0] = PING;
        while (!dead) {
            try { Thread.sleep(10); } catch (InterruptedException e) { return; }
            long now = now();
            if (path == null && now < probeUntil && now - lastProbe >= 100) {
                lastProbe = now; p64(ping, 1, now);
                for (InetSocketAddress r : remote) sendTo(ping, 9, r);
            } else if (path != null && now - lastPing >= 2000) { lastPing = now; p64(ping, 1, now); send(ping, 9); }
            if (path == null && now >= probeUntil) { close(); return; }
            if (now - lastRecv > 15000) { log("P2P: no answer for 15 s, closing"); close(); return; }
            for (CStream s : streams.values()) s.tick(now, rto());
        }
    }

    public synchronized void close() {
        if (dead) return;
        try { InetSocketAddress p = path; if (p != null && key != null) sendTo(new byte[]{CLOSE}, 1, p); } catch (Exception ignored) {}
        dead = true;
        for (AutoCloseable c : listeners) try { c.close(); } catch (Exception ignored) {}
        for (CStream s : streams.values()) s.abort(false);
        try { if (sock != null) sock.close(); } catch (Exception ignored) {}
        Runnable r = onClosed;
        if (r != null) try { r.run(); } catch (Exception ignored) {}
    }

    // ── UDP ports for Moonlight (video / control / audio) ──
    private final class UdpPort {
        final int port; final DatagramSocket s; volatile SocketAddress app;
        UdpPort(int port) throws Exception {
            this.port = port;
            s = new DatagramSocket(null);
            s.setReuseAddress(true);
            s.setReceiveBufferSize(1 << 20); s.setSendBufferSize(4 << 20);
            s.bind(new InetSocketAddress(loop, port + listenOffset));
            Thread t = new Thread(this::loop, "p2p-udp-" + port); t.setDaemon(true); t.setPriority(Thread.MAX_PRIORITY); t.start();
        }
        void loop() {
            byte[] buf = new byte[65536];
            DatagramPacket p = new DatagramPacket(buf, 3, buf.length - 3);
            buf[0] = UDP; p16(buf, 1, port);
            while (!dead) {
                try {
                    p.setData(buf, 3, buf.length - 3);
                    s.receive(p);
                    app = p.getSocketAddress();
                    appUse = System.currentTimeMillis();
                    send(buf, 3 + p.getLength());
                } catch (Exception e) { if (dead) return; }
            }
        }
        void toApp(byte[] b, int off, int len) {
            SocketAddress a = app;
            if (a == null) return;
            try { s.send(new DatagramPacket(b, off, len, a)); } catch (Exception ignored) {}
        }
    }

    // ── reliable stream (one TCP connection) ──
    CStream openStream(int port, Socket s) {
        appUse = System.currentTimeMillis();
        int sid = nextSid.getAndIncrement() & 0xFFFF;
        CStream c = new CStream(sid, port, s);
        streams.put(sid, c);
        c.start();
        return c;
    }

    final class CStream {
        final int sid, port; final Socket tcp;
        volatile boolean closed;
        // sending
        final Object sl = new Object();
        final TreeMap<Long, Seg> unacked = new TreeMap<>();
        long nextSeq = 0;   // 0 = SYN
        double cwnd = 32; long lastCut;
        /** congestion: halve the window, at most once per round trip */
        void cut(long now, double min) { if (now - lastCut > Math.max(20, srtt)) { cwnd = Math.max(min, cwnd / 2); lastCut = now; } }
        boolean finSent, finAcked; long finSeq;
        // receiving
        final Object rl = new Object();
        long rcvNext = 1;   // the PC sends no SYN
        final HashMap<Long, Object[]> ooo = new HashMap<>();
        final LinkedBlockingQueue<byte[]> out = new LinkedBlockingQueue<>();
        final AtomicLong outBytes = new AtomicLong();
        boolean finRecv;
        final byte[] EOF = new byte[0];

        CStream(int sid, int port, Socket tcp) { this.sid = sid; this.port = port; this.tcp = tcp; }

        void start() {
            push((byte) 1, new byte[]{(byte) (port >> 8), (byte) port});
            if (tcp == null) return;
            Thread r = new Thread(() -> {
                byte[] buf = new byte[MSS];
                try {
                    InputStream in = tcp.getInputStream();
                    while (!closed) {
                        int n = in.read(buf);
                        if (n < 0) break;
                        if (n == 0) continue;
                        byte[] d = new byte[n]; System.arraycopy(buf, 0, d, 0, n);
                        if (!push((byte) 0, d)) return;
                    }
                    push((byte) 2, new byte[0]);
                } catch (Exception e) { if (!closed) abort(true); }
            }, "p2p-tcpr-" + port);
            r.setDaemon(true); r.start();
            Thread w = new Thread(() -> {
                try {
                    OutputStream o = tcp.getOutputStream();
                    while (true) {
                        byte[] d = out.take();
                        if (d == EOF) { try { tcp.shutdownOutput(); } catch (Exception ignored) {} break; }
                        o.write(d); outBytes.addAndGet(-d.length);
                    }
                } catch (Exception e) { if (!closed) abort(true); }
            }, "p2p-tcpw-" + port);
            w.setDaemon(true); w.start();
        }

        boolean push(byte flags, byte[] data) {
            synchronized (sl) {
                while (!closed && unacked.size() >= (int) cwnd) { try { sl.wait(200); } catch (InterruptedException e) { return false; } }
                if (closed) return false;
                long seq = nextSeq++;
                byte[] f = new byte[8 + data.length];
                f[0] = SEG; p16(f, 1, sid); p32(f, 3, seq); f[7] = flags; System.arraycopy(data, 0, f, 8, data.length);
                Seg s = new Seg(); s.f = f; s.at = now(); s.tries = 1;
                unacked.put(seq, s);
                if ((flags & 2) != 0) { finSent = true; finSeq = seq; }
                send(f, f.length);
            }
            return true;
        }

        void onAck(long next, long sack) {
            synchronized (sl) {
                long now = now();
                Iterator<Map.Entry<Long, Seg>> it = unacked.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<Long, Seg> e = it.next();
                    long k = e.getKey();
                    boolean acked = k < next || (k > next && k - next - 1 < 32 && (sack & (1L << (k - next - 1))) != 0);
                    if (!acked) continue;
                    if (e.getValue().tries == 1) rtt(now - e.getValue().at);
                    it.remove();
                    if (cwnd < MAX_WND) cwnd += cwnd < 64 ? 1 : 4.0 / cwnd;
                    if (finSent && k == finSeq) finAcked = true;
                }
                // SACK shows a hole (later ones arrived): resend what is older than one round trip right away
                if (sack != 0) {
                    int hi = 31; while (hi >= 0 && (sack & (1L << hi)) == 0) hi--;
                    long top = next + 1 + hi;
                    long wait = (long) Math.max(10, (srtt < 0 ? 50 : srtt) * 1.25);
                    boolean any = false;
                    for (Map.Entry<Long, Seg> e : unacked.entrySet()) {
                        if (e.getKey() >= top) break;
                        Seg s = e.getValue();
                        if (now - s.at < wait) continue;
                        s.at = now; s.tries++; send(s.f, s.f.length); any = true;
                    }
                    if (any) cut(now, 8);
                }
                sl.notifyAll();
            }
            maybeEnd();
        }

        int recvSinceAck; volatile boolean ackPending;
        void sendAck() {
            synchronized (rl) {
                long sack = 0;
                for (int i = 0; i < 32; i++) if (ooo.containsKey(rcvNext + 1 + i)) sack |= 1L << i;
                byte[] a = new byte[11]; a[0] = ACK; p16(a, 1, sid); p32(a, 3, rcvNext); p32(a, 7, sack);
                recvSinceAck = 0; ackPending = false;
                send(a, 11);
            }
        }

        void tick(long now, int rto) {
            if (ackPending) sendAck();
            if (closed) return;
            boolean lost = false;
            synchronized (sl) {
                for (Seg s : unacked.values()) {
                    if (now - s.at < (long) rto * Math.min(8, 1 << Math.min(3, s.tries - 1))) continue;
                    if (s.tries > 40) { lost = true; break; }
                    s.at = now; s.tries++; send(s.f, s.f.length); cut(now, 4);
                }
            }
            if (lost) { log("P2P stream " + sid + " lost"); new Thread(() -> abort(true)).start(); }
        }

        void onSeg(long seq, byte flags, byte[] data) {
            synchronized (rl) {
                if (seq >= rcvNext && seq < rcvNext + MAX_RECV_BUF) {
                    if (seq == rcvNext && outBytes.get() > (4 << 20)) return;   // reader is behind: no ACK → resent later
                    if (!ooo.containsKey(seq)) ooo.put(seq, new Object[]{flags, data});
                    Object[] x;
                    while ((x = ooo.remove(rcvNext)) != null) {
                        rcvNext++;
                        byte fl = (Byte) x[0]; byte[] d = (byte[]) x[1];
                        if (d.length > 0) { outBytes.addAndGet(d.length); out.add(d); }
                        if ((fl & 2) != 0) { finRecv = true; out.add(EOF); }
                    }
                }
                // ACK: right away on a hole, FIN or every 4th segment; otherwise from tick() within 10 ms (fewer packets upstream)
                if (!ooo.isEmpty() || (flags & 2) != 0 || ++recvSinceAck >= 4 || seq < rcvNext - 1) sendAck(); else ackPending = true;
            }
            maybeEnd();
        }

        void maybeEnd() {
            boolean end;
            synchronized (sl) { end = finSent && finAcked && finRecv; }
            if (end) {
                closed = true; streams.remove(sid);
                synchronized (sl) { sl.notifyAll(); }
                new Thread(() -> { try { Thread.sleep(500); if (tcp != null) tcp.close(); } catch (Exception ignored) {} }).start();
            }
        }

        void abort(boolean sendRst) {
            if (closed) return;
            if (sendRst) { byte[] r = new byte[3]; r[0] = RST; p16(r, 1, sid); send(r, 3); }
            closed = true; streams.remove(sid);
            synchronized (sl) { sl.notifyAll(); }
            out.add(EOF);
            try { if (tcp != null) tcp.close(); } catch (Exception ignored) {}
        }

        /** bench: next delivered chunk, or null at the end / timeout */
        byte[] read(long timeoutMs) throws InterruptedException {
            byte[] d = out.poll(timeoutMs, TimeUnit.MILLISECONDS);
            if (d != null && d != EOF) outBytes.addAndGet(-d.length);
            return d == EOF ? null : d;
        }
    }
    static final class Seg { byte[] f; long at; int tries; }

    /** Sliding replay window (2048). */
    static final class Replay {
        long max = -1; final long[] bits = new long[32];
        synchronized boolean check(long c) {
            if (c <= 0) return false;
            if (c > max) {
                long shift = max < 0 ? 2048 : c - max;
                if (shift >= 2048) java.util.Arrays.fill(bits, 0);
                else for (long i = max + 1; i <= c; i++) bits[(int) ((i % 2048) / 64)] &= ~(1L << (i % 64));
                max = c;
            } else if (max - c >= 2048) return false;
            int w = (int) ((c % 2048) / 64), b = (int) (c % 64);
            if ((bits[w] & (1L << b)) != 0) return false;
            bits[w] |= 1L << b;
            return true;
        }
    }

    // ── speed test (port 0 on the PC) ──
    private interface BenchSink { void on(byte[] f, int len); }
    private volatile BenchSink bench;

    /** Reliable path: download {@code bytes} from the PC. Returns Mbit/s, or -1. */
    public double tcpBench(long bytes) throws Exception {
        CStream c = new CStream(nextSid.getAndIncrement() & 0xFFFF, 0, null);
        streams.put(c.sid, c);
        c.start();
        byte[] req = new byte[8]; p64(req, 0, bytes);
        c.push((byte) 0, req);
        long t0 = now(), got = 0;
        while (got < bytes) {
            byte[] d = c.read(10000);
            if (d == null) break;
            got += d.length;
        }
        long ms = Math.max(1, now() - t0);
        c.push((byte) 2, new byte[0]);
        return got < bytes ? -1 : got * 8.0 / ms / 1000.0;
    }

    /** Unreliable path round trips: [min, avg, max] ms over {@code n} echoes, or null. */
    public double[] udpEcho(int n) throws Exception {
        final List<Long> rtts = Collections.synchronizedList(new ArrayList<>());
        bench = (f, len) -> { if (len >= 11) rtts.add(now() - g64(f, 3)); };
        byte[] b = new byte[3 + 8 + 100]; b[0] = UDP;
        for (int i = 0; i < n; i++) { p64(b, 3, now()); send(b, b.length); Thread.sleep(20); }
        Thread.sleep(Math.max(300, (long) (srtt * 3)));
        bench = null;
        if (rtts.isEmpty()) return null;
        long min = Long.MAX_VALUE, max = 0, sum = 0;
        synchronized (rtts) { for (long r : rtts) { min = Math.min(min, r); max = Math.max(max, r); sum += r; } }
        return new double[]{min, (double) sum / rtts.size(), max, rtts.size()};
    }

    /** Unreliable path like video: the PC sends {@code count} packets of {@code size} bytes at {@code pps}. Returns [Mbit/s received, loss %]. */
    public double[] burst(int count, int size, int pps) throws Exception {
        final AtomicInteger got = new AtomicInteger();
        final AtomicLong first = new AtomicLong(), last = new AtomicLong();
        bench = (f, len) -> { long t = now(); first.compareAndSet(0, t); last.set(t); got.incrementAndGet(); };
        byte[] b = new byte[11]; b[0] = BURST; p32(b, 1, count); p16(b, 5, size); p32(b, 7, pps);
        send(b, b.length);
        long expect = (long) count * 1000 / pps;
        Thread.sleep(expect + 800 + (long) Math.max(0, srtt));
        bench = null;
        int n = got.get();
        long ms = Math.max(1, last.get() - first.get());
        return new double[]{n * (size + 3) * 8.0 / ms / 1000.0, 100.0 * (count - n) / count};
    }
}
