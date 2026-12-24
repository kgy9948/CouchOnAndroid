package com.namulabs.playnow.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.PairingManager;
import com.namulabs.playnow.Prefs;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.model.Tile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything the launcher shows, grouped into sections. Rebuilt when apps, ROMs, PCs or the library change. */
public final class Catalog implements StreamSource.Listener {
    public interface Listener { void onCatalogChanged(); }

    private final Context ctx;
    public final Prefs prefs;
    public final Library library;
    public final StreamSource stream;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;

    private List<Tile> apps = new ArrayList<>();
    private List<Tile> roms = new ArrayList<>();
    private final Map<String, Tile> byId = new HashMap<>();
    private final Map<String, Section> sections = new LinkedHashMap<>();
    private volatile boolean scanning;

    public Catalog(Context c) {
        ctx = c.getApplicationContext();
        prefs = new Prefs(ctx);
        library = new Library(ctx);
        stream = new StreamSource(ctx);
        roms = RomSource.cached(ctx);
        rebuild();
    }

    public void setListener(Listener l) { listener = l; }

    public void start() {
        stream.bind(this);
        reloadApps();
    }

    public void release() { stream.unbind(); }

    private String streamSig = "";

    /** Rebuild only when something visible about the PCs changed (polls arrive every few seconds). */
    @Override public void onStreamChanged() {
        StringBuilder b = new StringBuilder();
        for (ComputerDetails d : stream.computers()) {
            b.append(d.uuid).append(d.name).append(d.state).append(d.pairState).append(d.runningGameId)
                    .append(d.playNowHost).append(':');
            for (NvApp a : stream.apps(d.uuid)) b.append(a.getAppId()).append(',');
            b.append(';');
        }
        String sig = b.toString();
        if (sig.equals(streamSig)) return;
        streamSig = sig;
        rebuild();
    }

    public void reloadApps() {
        new Thread(() -> {
            List<Tile> a = AppSource.load(ctx, prefs.showSystemApps(), prefs.hidden());
            main.post(() -> { apps = a; rebuild(); });
        }, "pn-apps").start();
    }

    public boolean scanning() { return scanning; }

    public void rescanRoms(Runnable done) {
        if (scanning) return;
        scanning = true;
        new Thread(() -> {
            List<Tile> r = RomSource.scan(ctx, prefs.romFolders());
            main.post(() -> { roms = r; scanning = false; rebuild(); if (done != null) done.run(); });
        }, "pn-roms").start();
    }

    public int romCount() { return roms.size(); }

    /** Pick up a scan done by another screen (settings). */
    public void reloadRoms() { if (!scanning) { roms = RomSource.cached(ctx); rebuild(); } }

    public Tile find(String id) { return byId.get(id); }

    public Section section(String id) { return sections.get(id); }

    /** The top menu: in the order chosen in Launcher settings, hidden ones left out (Home and Settings always stay). */
    public List<Section> sections() {
        List<Section> out = new ArrayList<>();
        java.util.Set<String> hidden = prefs.hiddenSections();
        for (String id : prefs.sectionOrderOf(prefs.allSectionIds(ctx))) {
            Section s = sections.get(id);
            if (s != null && (Prefs.sectionFixed(id) || !hidden.contains(id))) out.add(s);
        }

        return out;
    }

    /** PCs that run PlayNow Host and are paired + online: the "Play on PC" targets. */
    public List<ComputerDetails> playNowPcs() {
        List<ComputerDetails> out = new ArrayList<>();
        for (ComputerDetails d : stream.computers()) {
            if (d.playNowHost && d.pairState == PairingManager.PairState.PAIRED && d.state == ComputerDetails.State.ONLINE) out.add(d);
        }
        return out;
    }

    /** Apollo / PlayNow Host "Remote Input" app: joins a running stream with input only. */
    public static final String REMOTE_INPUT_UUID = "8CB5C136-DA67-4F99-B4A1-F9CD35005CF4";

    public static boolean isRemoteInput(NvApp a) {
        return a != null && (REMOTE_INPUT_UUID.equalsIgnoreCase(a.getAppUUID()) || "Remote Input".equalsIgnoreCase(a.getAppName()));
    }

    public static NvApp remoteInputApp(List<NvApp> apps) {
        for (NvApp a : apps) if (isRemoteInput(a)) return a;
        return null;
    }

    public static NvApp playNowApp(List<NvApp> apps) {
        NvApp desktop = null;
        for (NvApp a : apps) {
            if ("playnow".equalsIgnoreCase(a.getAppName())) return a;
            if ("desktop".equalsIgnoreCase(a.getAppName())) desktop = a;
        }
        return desktop;
    }

    public void rebuild() {
        byId.clear();
        sections.clear();
        for (Tile t : apps) { t.lastUsed = library.lastUsed(t.id); byId.put(t.id, t); }
        for (Tile t : roms) { t.lastUsed = library.lastUsed(t.id); byId.put(t.id, t); }

        // Streaming: PCs and their apps
        List<Tile> pcTiles = new ArrayList<>();
        List<Tile> streamApps = new ArrayList<>();
        List<Tile> playOnPc = new ArrayList<>();
        for (ComputerDetails d : stream.computers()) {
            Tile pc = new Tile(Tile.Kind.PC, "pc:" + d.uuid, d.name);
            pc.pc = d;
            pc.glyph = 'M';
            pc.online = d.state == ComputerDetails.State.ONLINE;
            boolean paired = d.pairState == PairingManager.PairState.PAIRED;
            pc.subtitle = !pc.online ? ctx.getString(R.string.pn_pc_offline) : !paired ? ctx.getString(R.string.pn_pc_unpaired) : ctx.getString(R.string.pn_pc_online);
            if (pc.online) { String way = com.namulabs.playnow.p2p.P2pUi.pathShort(ctx, d); if (way != null) pc.subtitle += " · " + way; }
            if (d.playNowHost) pc.badge = "StreamOn";
            pc.lastUsed = library.lastUsed(pc.id);
            pcTiles.add(pc);
            byId.put(pc.id, pc);
            if (!paired) continue;
            List<NvApp> list = stream.apps(d.uuid);
            for (NvApp a : list) {
                if (isRemoteInput(a)) continue;   // offered as "use as gamepad" below
                Tile t = new Tile(Tile.Kind.STREAM_APP, "sapp:" + d.uuid + ":" + a.getAppId(), a.getAppName());
                t.pc = d;
                t.nvApp = a;
                t.online = pc.online;
                t.subtitle = d.name;
                t.running = d.runningGameId == a.getAppId();
                t.lastUsed = library.lastUsed(t.id);
                if (t.running) t.subtitle = ctx.getString(R.string.pn_pc_ingame, d.name);
                streamApps.add(t);
                byId.put(t.id, t);
            }
            NvApp pad = remoteInputApp(list);
            if (pad != null && pc.online && d.runningGameId != 0 && prefs.padOffer()) {
                Tile t = new Tile(Tile.Kind.STREAM_APP, "pad:" + d.uuid, ctx.getString(R.string.pn_pad_join, d.name));
                t.pc = d;
                t.nvApp = pad;
                t.glyph = 'G';
                t.badge = ctx.getString(R.string.pn_pad_badge);
                t.subtitle = ctx.getString(R.string.pn_pad_join_sub);
                playOnPc.add(t);
                byId.put(t.id, t);
            }
            if (d.playNowHost && pc.online && prefs.nowControl()) {
                Tile t = new Tile(Tile.Kind.ACTION, "now:" + d.uuid, ctx.getString(R.string.pn_now_tile, d.name));
                t.pc = d;
                t.glyph = 'A';
                t.subtitle = ctx.getString(R.string.pn_now_sub);
                streamApps.add(t);
                byId.put(t.id, t);
            }
            if (d.playNowHost && pc.online) {
                NvApp target = playNowApp(list);
                if (target != null) {
                    Tile t = new Tile(Tile.Kind.STREAM_APP, "sapp:" + d.uuid + ":" + target.getAppId(), ctx.getString(R.string.pn_play_on_pc, d.name));
                    t.pc = d;
                    t.nvApp = target;
                    t.badge = "CouchOn";
                    t.subtitle = ctx.getString(R.string.pn_playnow_pc);
                    playOnPc.add(t);
                }
            }
        }

        // Home: PlayNow PCs first, then recents, then favourites
        Section home = new Section(Section.HOME, ctx.getString(R.string.pn_sec_home), 'H');
        home.tiles.addAll(playOnPc);
        for (String id : library.recents()) {
            Tile t = byId.get(id);
            if (t != null && !home.tiles.contains(t)) home.tiles.add(t);
            if (home.tiles.size() >= 18) break;
        }
        List<String> fav = library.collections().get(Library.FAVORITES);
        if (fav != null) for (String id : fav) {
            Tile t = byId.get(id);
            if (t != null && !home.tiles.contains(t)) home.tiles.add(t);
        }
        put(home);

        // Games: installed games, PC games, ROMs
        Section games = new Section(Section.GAMES, ctx.getString(R.string.pn_sec_games), 'G');
        for (Tile t : apps) if (t.kind == Tile.Kind.GAME) games.tiles.add(t);
        for (Tile t : streamApps) if (!"desktop".equalsIgnoreCase(t.title) && !"playnow".equalsIgnoreCase(t.title)) games.tiles.add(t);
        games.tiles.addAll(roms);
        put(games);

        // Streaming
        Section st = new Section(Section.STREAM, ctx.getString(R.string.pn_sec_stream), 'S');
        st.tiles.addAll(pcTiles);
        st.tiles.addAll(streamApps);
        Tile addPc = new Tile(Tile.Kind.ACTION, "act:add_pc", ctx.getString(R.string.pn_add_pc));
        addPc.glyph = '+';
        st.tiles.add(addPc);
        byId.put(addPc.id, addPc);
        put(st);

        // Apps
        Section ap = new Section(Section.APPS, ctx.getString(R.string.pn_sec_apps), 'A');
        if (com.namulabs.playnow.Edition.HOME) {   // Droid mode: launcher editions only
            Tile droidTile = new Tile(Tile.Kind.ACTION, "act:droid", ctx.getString(R.string.pn_droid_to_droid));
            droidTile.glyph = 'A';
            ap.tiles.add(droidTile);
            byId.put(droidTile.id, droidTile);
        }
        ap.tiles.addAll(apps);
        put(ap);

        // Retro: emulators + ROMs
        Section emu = new Section(Section.EMU, ctx.getString(R.string.pn_sec_emu), 'R');
        for (Tile t : apps) if (t.kind == Tile.Kind.EMULATOR) emu.tiles.add(t);
        emu.tiles.addAll(roms);
        Tile addFolder = new Tile(Tile.Kind.ACTION, "act:add_rom_folder", ctx.getString(R.string.pn_set_add_folder));
        addFolder.glyph = '+';
        emu.tiles.add(addFolder);
        byId.put(addFolder.id, addFolder);
        put(emu);

        // Collections
        Section col = new Section(Section.COLLECTIONS, ctx.getString(R.string.pn_sec_collections), 'C');
        for (Map.Entry<String, List<String>> e : library.collections().entrySet()) {
            String name = Library.FAVORITES.equals(e.getKey()) ? ctx.getString(R.string.pn_favorites) : e.getKey();
            for (String id : e.getValue()) {
                Tile t = byId.get(id);
                if (t == null) continue;
                if (!col.tiles.contains(t)) col.tiles.add(t);
                if (t.subtitle == null || t.subtitle.isEmpty()) t.subtitle = name;
            }
        }
        put(col);

        // Now apps (with LauncherNow): the Now series apps on this phone
        sections.remove("now");
        if (Prefs.hasLauncherNow(ctx)) {
            Section now = new Section("now", ctx.getString(R.string.pn_sec_now), 'N');
            for (Tile t : apps) if (t.pkg != null && (t.pkg.startsWith("com.namulabs.") || t.pkg.startsWith("com.namu.")) && !t.pkg.startsWith(ctx.getPackageName())) now.tiles.add(t);
            put(now);
        }
        // 가상화 · PC and 원격 tabs: only when something of that kind is installed
        Section virt = new Section("virt", ctx.getString(R.string.pn_sec_virt), 'M');
        Section remote = new Section("remote", ctx.getString(R.string.pn_sec_remote), 'L');
        for (Tile t : apps) {
            String g = AppSource.groupOf(t.pkg, t.title);
            if ("virt".equals(g)) virt.tiles.add(t); else if ("remote".equals(g)) remote.tiles.add(t);
        }
        // App shortcuts (games / VMs / hosts made inside those apps): the apps' own shortcuts and the ones pinned to PlayNow
        List<Tile> pinned = new ArrayList<>();
        for (Tile sc : Shortcuts.load(ctx, apps)) {
            byId.put(sc.id, sc);
            sc.lastUsed = library.lastUsed(sc.id);
            String g = AppSource.groupOf(sc.pkg, null);
            boolean emuApp = AppSource.isEmulator(sc.pkg);
            if ("virt".equals(g)) virt.tiles.add(sc); else if ("remote".equals(g)) remote.tiles.add(sc); else if (emuApp) emu.tiles.add(emu.tiles.size() - 1, sc);
            if (sc.badge != null && sc.badge.equals("PIN")) pinned.add(sc);
        }
        sections.remove("virt"); sections.remove("remote");
        if (!virt.tiles.isEmpty()) put(virt);
        if (!remote.tiles.isEmpty()) put(remote);
        // shortcuts pinned to PlayNow ("홈 화면에 추가" from any app) also show in Collections
        for (Tile t : pinned) if (!col.tiles.contains(t)) col.tiles.add(t);

        // Categories the user pinned to the top menu (each a collection)
        for (String k : new ArrayList<>(sections.keySet())) if (k.startsWith("col:")) sections.remove(k);
        for (String name : prefs.pinnedCategories()) {
            Section c = new Section("col:" + name, name, 'C');
            List<String> ids = library.collections().get(name);
            if (ids != null) for (String id : ids) { Tile t = byId.get(id); if (t != null) c.tiles.add(t); }
            put(c);
        }

        // Settings
        Section set = new Section(Section.SETTINGS, ctx.getString(R.string.pn_sec_settings), 'O');
        addSetting(set, "set:launcher", R.string.pn_sec_settings, 'O');
        addSetting(set, "set:stream", R.string.pn_set_stream_settings, 'V');
        addSetting(set, "set:wifi", R.string.pn_set_wifi, 'W');
        addSetting(set, "set:bt", R.string.pn_set_bt, 'B');
        addSetting(set, "set:pads", R.string.pn_pad_title, 'G');
        addSetting(set, "set:display", R.string.pn_set_display, 'D');
        addSetting(set, "set:sound", R.string.pn_set_sound, 'S');
        addSetting(set, "set:battery", R.string.pn_set_battery, 'P');
        if (com.namulabs.playnow.Edition.HOME) addSetting(set, "set:home_app", R.string.pn_set_make_default, 'H');
        addSetting(set, "set:android", R.string.pn_set_android_settings, 'A');
        if (com.namulabs.playnow.Edition.HOME) addSetting(set, "set:exit", R.string.pn_exit_title, 'X');
        put(set);

        if (listener != null) listener.onCatalogChanged();
    }

    private void addSetting(Section s, String id, int label, char glyph) {
        Tile t = new Tile(Tile.Kind.SETTING, id, ctx.getString(label));
        t.glyph = glyph;
        s.tiles.add(t);
        byId.put(id, t);
    }

    private void put(Section s) { sections.put(s.id, s); }
}
