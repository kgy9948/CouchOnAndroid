package com.namulabs.playnow.data;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import com.limelight.computers.ComputerManagerListener;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.utils.CacheHelper;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PCs found or added for streaming (Artemis ComputerManagerService) and their app lists.
 * Callbacks arrive on the main thread.
 */
public final class StreamSource {
    public interface Listener { void onStreamChanged(); }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, ComputerDetails> pcs = new LinkedHashMap<>();
    private final Map<String, List<NvApp>> apps = new HashMap<>();
    private final Map<String, ComputerManagerService.ApplistPoller> pollers = new HashMap<>();
    private ComputerManagerService.ComputerManagerBinder binder;
    private Listener listener;
    private boolean polling;
    private volatile boolean ready;   // binder.waitForReady() returned

    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            ComputerManagerService.ComputerManagerBinder b = (ComputerManagerService.ComputerManagerBinder) service;
            binder = b;
            new Thread(() -> {
                b.waitForReady();
                main.post(() -> {
                    if (binder != b) return;
                    ready = true;
                    if (polling) startPolling();
                });
            }).start();
        }
        @Override public void onServiceDisconnected(ComponentName name) { binder = null; ready = false; }
    };

    public StreamSource(Context c) {
        ctx = c.getApplicationContext();
    }

    public void bind(Listener l) {
        listener = l;
        ctx.bindService(new Intent(ctx, ComputerManagerService.class), conn, Context.BIND_AUTO_CREATE);
    }

    public void unbind() {
        stop();
        try { ctx.unbindService(conn); } catch (Exception ignored) {}
        binder = null;
        ready = false;
    }

    /** The service binder once it is ready, else null. */
    public ComputerManagerService.ComputerManagerBinder binder() { return ready ? binder : null; }

    /** Start polling PCs (call from onResume). */
    public void start() {
        polling = true;
        if (binder != null && ready) startPolling();
    }

    private void startPolling() {
        binder.startPolling(new ComputerManagerListener() {
            @Override public void notifyComputerUpdated(ComputerDetails details) {
                main.post(() -> onUpdate(details));
            }
        });
    }

    /** Stop polling (call from onPause). */
    public void stop() {
        polling = false;
        for (ComputerManagerService.ApplistPoller p : pollers.values()) p.stop();
        pollers.clear();
        if (binder != null && ready) binder.stopPolling();
    }

    private void onUpdate(ComputerDetails d) {
        if (d.uuid == null) return;
        pcs.put(d.uuid, d);
        // App list: from the live poll, otherwise from the cache
        String raw = d.rawAppList;
        if (raw == null) {
            try { raw = CacheHelper.readInputStreamToString(CacheHelper.openCacheFileForInput(ctx.getCacheDir(), "applist", d.uuid)); }
            catch (Exception ignored) {}
        }
        if (raw != null) {
            try {
                List<NvApp> l = NvHTTP.getAppListByReader(new StringReader(raw));
                for (java.util.Iterator<NvApp> it = l.iterator(); it.hasNext(); )   // the host's "Terminate" pseudo-app: ending a game is in the menus instead
                    if (NvApp.isTerminate(it.next())) it.remove();
                apps.put(d.uuid, l);
            } catch (Exception ignored) {}
        }
        boolean paired = d.pairState == PairingManager.PairState.PAIRED;
        if (polling && binder != null && paired && d.state == ComputerDetails.State.ONLINE && !pollers.containsKey(d.uuid)) {
            ComputerManagerService.ApplistPoller p = binder.createAppListPoller(d);
            pollers.put(d.uuid, p);
            p.start();
        }
        if (listener != null) listener.onStreamChanged();
    }

    public List<ComputerDetails> computers() { return new ArrayList<>(pcs.values()); }

    public ComputerDetails computer(String uuid) { return pcs.get(uuid); }

    public List<NvApp> apps(String uuid) {
        List<NvApp> l = apps.get(uuid);
        return l == null ? new ArrayList<>() : new ArrayList<>(l);
    }

    public void forget(String uuid) {
        pcs.remove(uuid);
        apps.remove(uuid);
        ComputerManagerService.ApplistPoller p = pollers.remove(uuid);
        if (p != null) p.stop();
    }

    /** Ask for a fresh app list now (after pairing). */
    public void refresh(String uuid) {
        ComputerManagerService.ApplistPoller p = pollers.get(uuid);
        if (p != null) p.pollNow();
        if (binder != null && ready) binder.invalidateStateForComputer(uuid);
    }
}
