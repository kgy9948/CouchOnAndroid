package com.namulabs.playnow.p2p;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * Tiny MQTT 3.1.1 client over WebSocket (QoS 0) for P2P signalling and "find my PC".
 * Public brokers broker.emqx.io / broker.hivemq.com; everything sent is sealed with the code's key, so the broker cannot read it.
 */
public final class Mqtt implements AutoCloseable {
    public static final String[] BROKERS = {"wss://broker.emqx.io:8084/mqtt", "wss://broker.hivemq.com:8884/mqtt"};
    public interface OnMessage { void on(String topic, String payload); }

    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).pingInterval(0, TimeUnit.SECONDS).build();

    private WebSocket ws;
    private volatile boolean closed;
    private final ByteArrayOutputStream in = new ByteArrayOutputStream();
    private final CountDownLatch connack = new CountDownLatch(1);
    private volatile boolean accepted;
    private volatile OnMessage onMessage;
    public String broker;
    private int pid = 1;

    /**
     * Publish a sealed question on {@code topic} through every broker at once and return the first sealed answer that
     * arrives on one of the {@code listen} topics, or null when nobody answered within {@code waitMs}. One broker may be
     * down; when none can be reached this throws "no broker".
     * (Brokers differ: broker.emqx.io stopped keeping retained messages, so a note left behind is not enough.)
     */
    public static String ask(String topic, byte[] key, java.util.List<String> listen, String question, long waitMs) throws Exception {
        final java.util.concurrent.atomic.AtomicReference<String> got = new java.util.concurrent.atomic.AtomicReference<>();
        final java.util.concurrent.atomic.AtomicInteger failed = new java.util.concurrent.atomic.AtomicInteger();
        final CountDownLatch answered = new CountDownLatch(1);          // an answer, or every broker is finished
        final java.util.concurrent.atomic.AtomicInteger open = new java.util.concurrent.atomic.AtomicInteger(BROKERS.length);
        final String sealed = P2pCode.seal(key, question);
        final java.util.List<Mqtt> all = new java.util.ArrayList<>();
        for (String b : BROKERS) {
            final Mqtt m = new Mqtt();
            all.add(m);
            m.onMessage = (tp, msg) -> {
                if (msg.isEmpty() || !listen.contains(tp)) return;
                String t = P2pCode.open(key, msg);
                if (t != null && got.compareAndSet(null, t)) answered.countDown();
            };
            Thread th = new Thread(() -> {
                try {
                    m.open(b);
                    for (String l : listen) m.subscribe(l);
                    Thread.sleep(150);   // the SUBSCRIBE must land before the answer
                    m.publish(topic, sealed, false);
                    answered.await(waitMs, TimeUnit.MILLISECONDS);
                } catch (Exception e) {
                    failed.incrementAndGet();
                } finally {
                    m.close();
                    if (open.decrementAndGet() == 0) answered.countDown();
                }
            }, "p2p-ask");
            th.setDaemon(true);
            th.start();
        }
        try { answered.await(waitMs + 12000, TimeUnit.MILLISECONDS); }
        finally { for (Mqtt m : all) m.close(); }
        if (got.get() == null && failed.get() == BROKERS.length) throw new Exception("no broker");
        return got.get();
    }

    private void open(String url) throws Exception {
        broker = url;
        Request req = new Request.Builder().url(url.replace("wss://", "https://")).header("Sec-WebSocket-Protocol", "mqtt").build();
        final Exception[] fail = new Exception[1];
        ws = HTTP.newWebSocket(req, new WebSocketListener() {
            @Override public void onOpen(WebSocket w, Response r) {
                String id = "pn-" + P2pCode.b64(P2pCode.rand(9));
                ByteArrayOutputStream vh = new ByteArrayOutputStream();
                vh.write(0); vh.write(4); vh.write('M'); vh.write('Q'); vh.write('T'); vh.write('T'); vh.write(4); vh.write(0x02); vh.write(0); vh.write(60);
                writeStr(vh, id);
                packet(0x10, vh.toByteArray());
            }
            @Override public void onMessage(WebSocket w, ByteString bytes) { feed(bytes.toByteArray()); }
            @Override public void onFailure(WebSocket w, Throwable t, Response r) { fail[0] = new Exception(t.getMessage() == null ? t.toString() : t.getMessage()); closed = true; connack.countDown(); }
            @Override public void onClosed(WebSocket w, int code, String reason) { closed = true; connack.countDown(); }
        });
        if (!connack.await(9, TimeUnit.SECONDS)) throw new Exception("broker timeout");
        if (!accepted) throw fail[0] != null ? fail[0] : new Exception("CONNACK");
        Thread k = new Thread(() -> {
            while (!closed) {
                try { Thread.sleep(30000); } catch (InterruptedException e) { return; }
                if (!closed) packet(0xC0, new byte[0]);
            }
        }, "mqtt-ping");
        k.setDaemon(true); k.start();
    }

    private static void writeStr(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        o.write(b.length >> 8); o.write(b.length & 0xFF); o.write(b, 0, b.length);
    }

    private synchronized void packet(int head, byte[] body) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(head);
        int n = body.length;
        do { int d = n % 128; n /= 128; if (n > 0) d |= 128; o.write(d); } while (n > 0);
        o.write(body, 0, body.length);
        if (ws != null) ws.send(ByteString.of(o.toByteArray()));
    }

    private synchronized void feed(byte[] data) {
        in.write(data, 0, data.length);
        while (true) {
            byte[] a = in.toByteArray();
            if (a.length < 2) return;
            int mul = 1, len = 0, i = 1, d;
            do { if (i >= a.length) return; d = a[i++] & 0xFF; len += (d & 127) * mul; mul *= 128; } while ((d & 128) != 0);
            if (a.length < i + len) return;
            int type = a[0] & 0xF0;
            byte[] body = new byte[len]; System.arraycopy(a, i, body, 0, len);
            in.reset(); in.write(a, i + len, a.length - i - len);
            if (type == 0x20) { accepted = body.length >= 2 && body[1] == 0; connack.countDown(); }
            else if (type == 0x30 && body.length >= 2) {
                int tl = ((body[0] & 0xFF) << 8) | (body[1] & 0xFF);
                if (2 + tl > body.length) continue;
                int skip = (a[0] & 0x06) != 0 ? 2 : 0;   // QoS>0 packet id
                String topic = new String(body, 2, tl, StandardCharsets.UTF_8);
                String payload = new String(body, 2 + tl + skip, body.length - 2 - tl - skip, StandardCharsets.UTF_8);
                OnMessage cb = onMessage;
                if (cb != null) try { cb.on(topic, payload); } catch (Exception ignored) {}
            }
        }
    }

    public boolean isClosed() { return closed; }

    public void subscribe(String topic) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int id = pid++; b.write(id >> 8); b.write(id & 0xFF);
        writeStr(b, topic); b.write(0);
        packet(0x82, b.toByteArray());
    }
    public void publish(String topic, String payload, boolean retain) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        writeStr(b, topic);
        byte[] p = payload.getBytes(StandardCharsets.UTF_8); b.write(p, 0, p.length);
        packet(retain ? 0x31 : 0x30, b.toByteArray());
    }

    @Override public void close() {
        try { if (ws != null) { if (!closed) packet(0xE0, new byte[0]); ws.close(1000, ""); } } catch (Exception ignored) {}   // also when it is closed before it finished opening
        closed = true;
        connack.countDown();
    }
}
