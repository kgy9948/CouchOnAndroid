package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.binding.PlatformBinding;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.nvstream.wol.WakeOnLanSender;
import com.limelight.utils.ServerHelper;
import com.namulabs.playnow.data.Catalog;
import com.namulabs.playnow.data.StreamSource;
import com.namulabs.playnow.p2p.P2p;
import com.namulabs.playnow.p2p.P2pCode;
import com.namulabs.playnow.p2p.P2pUi;
import com.namulabs.playnow.p2p.Tunnel;
import com.namulabs.playnow.ui.Art;
import com.namulabs.playnow.ui.Sfx;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What PlayNow Stream does with PCs: find, pair, wake, connect, end a session and add one by its connection code.
 * The streaming itself is Moonlight / Artemis ({@code com.limelight.Game}); this only decides what to start.
 * Everything here runs on the main thread unless it says otherwise.
 */
final class StreamPcs implements StreamSource.Listener {
    interface Ui {
        /** Something about a PC may have changed (called on every poll, so compare before redrawing). */
        void changed();
        /** Show this PC's app list, e.g. because it has no Desktop entry. */
        void openApps(String uuid);
    }

    /** Hosts already asked for their version since the app started (PlayNow Host "hello"). */
    private static final Set<String> greeted = new HashSet<>();

    final StreamSource source;
    private final Activity act;
    private final Ui ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Long> waking = new HashMap<>();
    private final Map<String, Runnable> waiting = new HashMap<>();   // started once the app list arrives
    private String connecting;
    private boolean resumed, pairing;
    /** How this screen was held when the stream started (Configuration.ORIENTATION_…), 0 = nothing started */
    int orientationBefore;

    StreamPcs(Activity act, Ui ui) {
        this.act = act;
        this.ui = ui;
        source = new StreamSource(act);
        source.bind(this);
    }

    void resume() { resumed = true; connecting = null; if (!pairing) source.start(); ui.changed(); }
    void pause() { resumed = false; if (!pairing) source.stop(); }
    void destroy() { main.removeCallbacksAndMessages(null); source.unbind(); }

    ComputerManagerService.ComputerManagerBinder binder() { return source.binder(); }

    @Override public void onStreamChanged() {
        ComputerManagerService.ComputerManagerBinder b = binder();
        if (b != null) Art.setUniqueId(b.getUniqueId());
        for (String id : waiting.keySet().toArray(new String[0]))
            if (!source.apps(id).isEmpty()) waiting.remove(id).run();
        for (ComputerDetails d : source.computers()) if (online(d)) waking.remove(d.uuid);
        ui.changed();
    }

    // ── state ──
    static boolean online(ComputerDetails d) { return d.state == ComputerDetails.State.ONLINE; }
    static boolean paired(ComputerDetails d) { return d.pairState == PairingManager.PairState.PAIRED; }
    static boolean ready(ComputerDetails d) { return online(d) && paired(d); }
    boolean isWaking(String uuid) { Long t = waking.get(uuid); return t != null && t > System.currentTimeMillis(); }
    boolean isPairing() { return pairing; }
    boolean isConnecting(String uuid) { return uuid.equals(connecting); }

    NvApp running(ComputerDetails pc) {
        if (pc.runningGameId == 0) return null;
        for (NvApp a : source.apps(pc.uuid)) if (a.getAppId() == pc.runningGameId) return a;
        return new NvApp("", "", pc.runningGameId, false);
    }
    static String nameOf(NvApp a) { return a == null || a.getAppName() == null ? "" : a.getAppName(); }

    AudioOut.HttpSource http(ComputerDetails pc) {
        ComputerManagerService.ComputerManagerBinder b = binder();
        if (b == null) return null;
        String uid = b.getUniqueId();
        return () -> new NvHTTP(ServerHelper.getCurrentAddressFromComputer(pc), pc.httpsPort, uid, pc.serverCert, PlatformBinding.getCryptoProvider(act));
    }

    void toast(String s) { Toast.makeText(act, s, Toast.LENGTH_LONG).show(); }
    private String str(int id, Object... args) { return act.getString(id, args); }
    private boolean gone() { return act.isFinishing() || act.isDestroyed(); }

    // ── connect ──
    /** The big button: resume what runs, otherwise the Desktop (or the screen chosen for this PC). */
    void connect(ComputerDetails pc, boolean vdisplay) {
        if (!online(pc)) { wake(pc); return; }
        if (!paired(pc)) { pair(pc, null, null, null); return; }
        greet(pc, () -> {
            NvApp run = running(pc);
            if (run != null) { start(pc, run, vdisplay); return; }
            withApps(pc, apps -> {
                NvApp a = target(pc, apps);
                if (a != null) start(pc, a, vdisplay);
                else { toast(str(R.string.st_no_desktop)); ui.openApps(pc.uuid); }
            });
        });
    }

    /** Start one entry of the list; asks first when that ends something else. */
    void open(ComputerDetails pc, NvApp app, boolean vdisplay) {
        if (!ready(pc)) { connect(pc, vdisplay); return; }
        NvApp run = running(pc);
        if (run != null && run.getAppId() != app.getAppId() && !Catalog.isRemoteInput(app)) {
            confirmQuit(pc, run, () -> greet(pc, () -> start(pc, app, vdisplay)));   // Moonlight ends the old one and starts this
            return;
        }
        greet(pc, () -> start(pc, app, vdisplay));
    }

    /** What Connect starts on this PC: "desktop" unless the user picked another screen. */
    String targetId(ComputerDetails pc) {
        String t = PcLink.remembered(act, pc.uuid);
        return t == null ? "desktop" : t;
    }

    private NvApp target(ComputerDetails pc, List<NvApp> apps) {
        String id = targetId(pc);
        if (!"desktop".equals(id)) {
            NvApp a = PcLink.find(apps, PcLink.APP_NAMES[java.util.Arrays.asList(PcLink.TARGETS).indexOf(id)]);
            if (a != null) return a;   // removed on the PC since: fall back to the desktop
        }
        for (String n : new String[]{"Desktop", "데스크톱", "데스크탑", "바탕 화면", "바탕화면"}) {
            NvApp a = PcLink.find(apps, n);
            if (a != null) return a;
        }
        return apps.size() == 1 ? apps.get(0) : null;
    }

    private interface Apps { void got(List<NvApp> apps); }

    private void withApps(ComputerDetails pc, Apps then) {
        List<NvApp> apps = source.apps(pc.uuid);
        if (!apps.isEmpty()) { then.got(apps); return; }
        connecting = pc.uuid;
        ui.changed();
        Runnable go = () -> { connecting = null; if (resumed && !gone()) then.got(source.apps(pc.uuid)); };
        waiting.put(pc.uuid, go);
        source.refresh(pc.uuid);
        main.postDelayed(() -> {
            if (waiting.get(pc.uuid) != go) return;
            waiting.remove(pc.uuid);
            connecting = null;
            Sfx.play(Sfx.ERROR);
            toast(str(R.string.st_list_fail, pc.name));
            ui.changed();
        }, 9000);
    }

    /** PlayNow Host: compare versions once per app start; other hosts go straight on. */
    private void greet(ComputerDetails pc, Runnable then) {
        AudioOut.HttpSource src = http(pc);
        if (!pc.playNowHost || src == null || greeted.contains(pc.uuid)) { then.run(); return; }
        connecting = pc.uuid;
        ui.changed();
        new Thread(() -> {
            JSONObject h = null;
            try { h = new JSONObject(src.get().playNow("playnow/hello", "version=" + Updater.current() + "&compat=" + PcLink.COMPAT)); } catch (Exception ignored) {}
            final JSONObject hello = h;
            main.post(() -> {
                connecting = null;
                ui.changed();
                if (gone() || !resumed) return;
                PcLink.versions(act, pc.uuid, pc.name, hello, src, () -> { greeted.add(pc.uuid); then.run(); });
            });
        }, "stream-hello").start();
    }

    private void start(ComputerDetails pc, NvApp app, boolean vdisplay) {
        ComputerManagerService.ComputerManagerBinder b = binder();
        if (b == null || pc.activeAddress == null || gone()) return;
        boolean pref = android.preference.PreferenceManager.getDefaultSharedPreferences(act).getBoolean("checkbox_use_virtual_display", false);
        Intent i = ServerHelper.createStartIntent(act, app, pc, b, vdisplay || pref);
        if (Catalog.isRemoteInput(app)) i.putExtra(com.limelight.Game.EXTRA_PN_TOUCH_PAD, true);
        connecting = pc.uuid;   // until this screen comes back
        android.graphics.Point size = new android.graphics.Point();
        act.getWindowManager().getDefaultDisplay().getRealSize(size);
        orientationBefore = size.y > size.x ? android.content.res.Configuration.ORIENTATION_PORTRAIT : android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        ui.changed();
        Sfx.play(Sfx.LAUNCH);
        try { act.startActivity(i); } catch (Exception e) { connecting = null; toast(String.valueOf(e.getMessage())); }
    }

    // ── end the session ──
    void quit(ComputerDetails pc) {
        NvApp run = running(pc);
        if (run == null) return;
        confirmQuit(pc, run, () -> {
            ComputerManagerService.ComputerManagerBinder b = binder();
            if (b != null) ServerHelper.doQuit(act, pc, run, b, () -> main.post(() -> source.refresh(pc.uuid)));
        });
    }

    private void confirmQuit(ComputerDetails pc, NvApp run, Runnable then) {
        String n = nameOf(run);
        StreamUi.dialog(act).setTitle(n.isEmpty() ? str(R.string.st_quit_any, pc.name) : str(R.string.st_quit_title, n))
                .setMessage(R.string.st_quit_msg)
                .setPositiveButton(R.string.st_end, (d, w) -> then.run())
                .setNegativeButton(R.string.st_cancel, null).show();
    }

    // ── wake ──
    void wake(ComputerDetails pc) {
        if (pc.macAddress == null) { source.refresh(pc.uuid); toast(str(R.string.st_searching)); return; }
        waking.put(pc.uuid, System.currentTimeMillis() + 60000);
        main.postDelayed(ui::changed, 60500);
        ui.changed();
        new Thread(() -> {
            String err = null;
            try { WakeOnLanSender.sendWolPacket(pc); } catch (Exception e) { err = String.valueOf(e.getMessage()); }
            final String fe = err;
            main.post(() -> {
                if (gone()) return;
                if (fe != null) { waking.remove(pc.uuid); ui.changed(); }
                toast(fe == null ? str(R.string.st_wake_sent, pc.name) : str(R.string.st_wake_fail, fe));
            });
        }, "stream-wake").start();
    }

    // ── pair ──
    /** @param pin PIN and passphrase of a one-time pairing link (Apollo), otherwise null: a PIN is made and shown */
    void pair(ComputerDetails pc, String pin, String passphrase, Runnable after) {
        ComputerManagerService.ComputerManagerBinder b = binder();
        if (b == null || pc.activeAddress == null || pairing) return;
        String code = pin != null ? pin : PairingManager.generatePinString();
        Palette pal = Palette.of(Prefs.SKIN_PLAYNOW, new Prefs(act).dark(act));
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = StreamUi.px(act, 24);
        box.setPadding(p, StreamUi.px(act, 8), p, 0);
        TextView msg = StreamUi.text(act, pal, 15, pal.sub);
        msg.setText(passphrase == null ? str(R.string.st_pair_msg) : str(R.string.st_pairing));
        msg.setLineSpacing(0, 1.25f);
        box.addView(msg);
        if (passphrase == null) {
            TextView big = StreamUi.text(act, pal, 46, pal.text);
            big.setText(code);
            big.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
            big.setLetterSpacing(0.28f);
            big.setGravity(Gravity.CENTER);
            big.setPadding(StreamUi.px(act, 12), StreamUi.px(act, 18), 0, StreamUi.px(act, 14));
            box.addView(big, new LinearLayout.LayoutParams(-1, -2));
        }
        android.widget.ProgressBar bar = new android.widget.ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        final boolean[] cancelled = {false};
        AlertDialog d = StreamUi.dialog(act).setTitle(str(R.string.st_pair_title, pc.name)).setView(box)
                .setNegativeButton(R.string.st_cancel, (x, w) -> cancelled[0] = true).setCancelable(false).show();
        pairing = true;
        source.stop();   // polling during the handshake confuses the host
        new Thread(() -> {
            int res;
            NvHTTP http = null;
            try {
                http = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(pc), pc.httpsPort, b.getUniqueId(), pc.serverCert, PlatformBinding.getCryptoProvider(act));
                if (http.getPairState() == PairingManager.PairState.PAIRED) res = R.string.st_pair_ok;
                else {
                    PairingManager pm = http.getPairingManager();
                    PairingManager.PairState st = pm.pair(http.getServerInfo(true), code, passphrase);
                    if (st == PairingManager.PairState.PAIRED) {
                        ComputerDetails live = b.getComputer(pc.uuid);
                        if (live != null) live.serverCert = pm.getPairedCert();
                        b.invalidateStateForComputer(pc.uuid);
                        res = R.string.st_pair_ok;
                    } else res = st == PairingManager.PairState.PIN_WRONG ? R.string.st_pair_pin
                            : st == PairingManager.PairState.ALREADY_IN_PROGRESS ? R.string.st_pair_busy : R.string.st_pair_fail;
                }
            } catch (Exception e) { res = R.string.st_pair_fail; }
            final int r = res;
            main.post(() -> {
                pairing = false;
                if (gone()) return;
                if (d.isShowing()) d.dismiss();
                if (resumed) source.start();
                source.refresh(pc.uuid);
                if (r == R.string.st_pair_ok) { Sfx.play(Sfx.SELECT); toast(str(r, pc.name)); if (after != null) after.run(); }
                else if (!cancelled[0]) {
                    Sfx.play(Sfx.ERROR);
                    StreamUi.dialog(act).setTitle(str(R.string.st_pair_title, pc.name)).setMessage(r)
                            .setPositiveButton(R.string.st_again, (x, w) -> pair(pc, null, null, after))
                            .setNegativeButton(R.string.st_close, null).show();
                }
            });
        }, "stream-pair").start();
    }

    // ── add ──
    void addByAddress() {
        AddPcSheet.show(act, null, d -> {
            if (resumed && !pairing) source.start();
            if (d.uuid != null) { source.refresh(d.uuid); pairSoon(d.uuid, 8); }
        });
    }

    /** Right after adding: go straight to the PIN step once the PC answered. */
    private void pairSoon(String uuid, int tries) {
        main.postDelayed(() -> {
            if (gone() || !resumed || pairing) return;
            ComputerDetails pc = source.computer(uuid);
            if (pc != null && online(pc)) { if (!paired(pc)) pair(pc, null, null, null); }
            else if (tries > 0) pairSoon(uuid, tries - 1);
        }, 700);
    }

    /**
     * A connection code (typed, or from playnow://p2p?c=…). A known PC gets the code; an unknown one is added through
     * the tunnel and paired there, so a PC can be set up without ever being on the same network.
     */
    void addByCode(String raw) {
        String code = P2pCode.normalize(raw);
        if (code == null) { Sfx.play(Sfx.ERROR); toast(str(R.string.p2p_code_bad)); return; }
        final boolean[] stop = {false};
        AlertDialog wait = StreamUi.dialog(act).setMessage(R.string.st_code_reading).setOnCancelListener(x -> stop[0] = true).show();
        new Thread(() -> {
            JSONObject j = null;
            String why = str(R.string.st_code_none);
            try { j = P2p.fetchPresence(code, 7000); } catch (Exception e) { why = P2pUi.failText(act, e.getMessage()); }
            final JSONObject note = j;
            final String reason = why;
            main.post(() -> {
                if (gone() || stop[0]) return;
                wait.dismiss();
                if (note == null) {
                    Sfx.play(Sfx.ERROR);
                    StreamUi.dialog(act).setTitle(R.string.st_code_title).setMessage(reason).setPositiveButton(R.string.st_close, null).show();
                    return;
                }
                ComputerDetails known = null;
                for (ComputerDetails d : source.computers()) if (d.uuid.equalsIgnoreCase(note.optString("uuid"))) known = d;
                final ComputerDetails have = known;
                String name = have != null ? have.name : note.optString("name", "PC");
                StreamUi.dialog(act).setTitle(str(R.string.st_code_use, name)).setMessage(R.string.p2p_warn)
                        .setPositiveButton(R.string.st_connect, (d, w) -> {
                            // a PC whose PlayNow does not know its host id yet gets a temporary one until the host itself answers
                            String told = note.optString("uuid"), uuid = have != null ? have.uuid : told.isEmpty() ? "code-" + Integer.toHexString(code.hashCode()) : told;
                            P2p.set(act, uuid, code, true);
                            P2p.savePresence(act, uuid, note);
                            if (have != null) { toast(str(R.string.st_code_ready, name)); source.refresh(uuid); }
                            else addThroughTunnel(uuid, name, code, note);
                        }).setNegativeButton(R.string.st_cancel, null).show();
            });
        }, "stream-code").start();
    }

    private void addThroughTunnel(String uuid, String name, String code, JSONObject note) {
        ComputerManagerService.ComputerManagerBinder b = binder();
        if (b == null) return;
        AlertDialog wait = StreamUi.dialog(act).setMessage(str(R.string.st_code_connecting, name)).setCancelable(false).show();
        new Thread(() -> {
            String err = null;
            ComputerDetails d = new ComputerDetails();
            try {
                Tunnel t = P2p.ensure(act, uuid);
                d.manualAddress = new ComputerDetails.AddressTuple(t.loop.getHostAddress(), t.basePort);
                if (!b.addComputerBlocking(d)) err = str(R.string.st_code_no_host);
                else if (!uuid.equals(d.uuid)) {   // same PC, id written differently: keep the code under the id Moonlight uses
                    P2p.set(act, uuid, null, false);
                    P2p.set(act, d.uuid, code, true);
                    P2p.savePresence(act, d.uuid, note);
                }
            } catch (Exception e) { err = P2pUi.failText(act, e.getMessage()); }
            final String fe = err;
            main.post(() -> {
                if (gone()) return;
                wait.dismiss();
                if (fe != null) {
                    P2p.set(act, uuid, null, false);
                    Sfx.play(Sfx.ERROR);
                    StreamUi.dialog(act).setTitle(name).setMessage(fe).setPositiveButton(R.string.st_close, null).show();
                    return;
                }
                toast(str(R.string.st_code_added, name));
                if (resumed && !pairing) source.start();
                source.refresh(d.uuid);
                pairSoon(d.uuid, 12);
            });
        }, "stream-tunnel").start();
    }

    void forget(ComputerDetails pc) {
        StreamUi.dialog(act).setTitle(str(R.string.st_forget_title, pc.name)).setMessage(R.string.st_forget_msg)
                .setPositiveButton(R.string.st_forget_ok, (d, w) -> {
                    ComputerManagerService.ComputerManagerBinder b = binder();
                    if (b != null) b.removeComputer(pc);
                    P2p.set(act, pc.uuid, null, false);
                    source.forget(pc.uuid);
                    ui.changed();
                }).setNegativeButton(R.string.st_cancel, null).show();
    }
}
