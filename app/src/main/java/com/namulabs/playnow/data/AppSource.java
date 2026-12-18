package com.namulabs.playnow.data;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;

import com.namulabs.playnow.model.Tile;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Installed launchable apps, split into games, emulators and everything else. */
public final class AppSource {
    /** Well-known emulator packages → systems they handle (comma separated, "*" = many). */
    public static final String[][] EMULATORS = {
            {"com.retroarch", "*"}, {"com.retroarch.aarch64", "*"}, {"com.retroarch.ra32", "*"},
            {"com.swordfish.lemuroid", "*"},
            {"org.ppsspp.ppsspp", "psp"}, {"org.ppsspp.ppssppgold", "psp"},
            {"org.dolphinemu.dolphinemu", "gc,wii"}, {"org.dolphinemu.mmjr", "gc,wii"},
            {"com.github.stenzek.duckstation", "psx"}, {"xyz.aethersx2.android", "ps2"},
            {"me.magnum.melonds", "nds"}, {"com.dsemu.drastic", "nds"},
            {"io.github.lime3ds.android", "3ds"}, {"org.citra.citra_emu", "3ds"}, {"org.azahar_emu.azahar", "3ds"},
            {"com.fastemulator.gba", "gba"}, {"com.johnemulators.johngbac", "gb,gbc"},
            {"org.mupen64plusae.v3.fzurita", "n64"}, {"com.flycast.emulator", "dc"}, {"io.recompiled.redream", "dc"},
            {"org.uoyabause.android", "saturn"}, {"com.explusalpha.Snes9xPlus", "snes"}, {"com.explusalpha.NesEmu", "nes"},
            {"com.explusalpha.MdEmu", "md,sms,gg"}, {"com.explusalpha.GbaEmu", "gba"}, {"com.explusalpha.GbcEmu", "gb,gbc"},
            {"xyz.aethersx2.custom", "ps2"}, {"xyz.aethersx2.nether", "ps2"}, {"com.netherSX2", "ps2"},
            {"org.yuzu.yuzu_emu", "switch"}, {"dev.eden.eden_emulator", "switch"}, {"org.citron.citron_emu", "switch"},
            {"org.sudachi.sudachi_emu", "switch"}, {"dev.suyu.suyu_emu", "switch"}, {"org.kenji.kenji_emu", "switch"},
            {"org.vita3k.emulator", "vita"}, {"net.rpcsx", "ps3"}, {"org.ppsspp.ppssppvr", "psp"},
            {"com.github.stenzek.duckstation.debug", "psx"}, {"com.epsxe.ePSXe", "psx"}, {"com.emulator.fpse", "psx"},
            {"org.mupen64plusae.v3.alpha", "n64"}, {"com.m64.fx.plus.emulate", "n64"}, {"com.github.mr0x6c.mupen64", "n64"},
            {"io.github.mandarine3ds.mandarine", "3ds"}, {"org.panda3ds.pandroid", "3ds"}, {"com.antutu.ABenchMark.citra", "3ds"},
            {"me.magnum.melondualds", "nds"}, {"com.dolphinemu.dolphinemu.handheld", "gc,wii"}, {"org.mm.jr", "gc,wii"},
            {"com.seleuco.mame4droid", "arcade"}, {"com.seleuco.mame4d2024", "arcade"}, {"com.fms.mame4all", "arcade"},
            {"org.scummvm.scummvm", "pc"}, {"com.fishstix.dosboxfree", "dos"}, {"bruenor.magicbox", "dos"},
            {"com.reicast.emulator", "dc"}, {"org.es_de.frontend", "*"}, {"com.aethersx2.android", "ps2"},
            {"info.cemu.cemu", "wiiu"}, {"com.github.ryuanguy.ryujinx", "switch"}, {"org.xenia.xenia", "x360"},
            {"com.limelight.retro", "*"}, {"com.daemon.daphne", "arcade"},
    };

    /** PC virtualisation · Windows/Linux on Android · SteamOS-capable runners ("가상화 · PC" tab) */
    public static final String[] VIRT = {
            "com.winlator", "com.winlator.cmod", "com.ewt45.winlator", "com.ludashi.benchmark", "com.ludashi.benchmark2",
            "app.gamenative", "com.xiaoji.egggame", "com.mobox.app", "com.termux", "com.termux.x11", "tech.ula",
            "studio.com.techriz.andronix", "com.vmos.pro", "com.vmos.glb", "com.f1player", "com.max2idea.android.limbo.main",
            "com.limbo.emu.main", "com.vectras.vm", "com.eltechs.ed", "com.eltechs.es", "com.antutu.box64droid",
            "io.github.box64droid", "com.droiddeck", "com.droiddeck.app", "com.steamdeck.droiddeck", "com.utmapp.utm",
            "com.pairip.winemu", "com.mihoyo.winlator", "com.ewt45.exagearsupportv7", "com.moze.winemu",
    };
    /** Remote desktop · game streaming · cloud gaming ("원격" tab) */
    public static final String[] REMOTE = {
            "com.namu.remotenow", "com.limelight", "com.limelight.noir", "com.limelight.unofficial", "app.artemis",
            "com.valvesoftware.steamlink", "com.parsec.app", "tv.parsec.client", "com.google.chromeremotedesktop",
            "com.carriez.flutter_hbb", "com.anydesk.anydeskandroid", "com.teamviewer.teamviewer.market.mobile",
            "com.teamviewer.quicksupport.market", "com.microsoft.rdc.androidx", "com.microsoft.rdc.android",
            "com.microsoft.xboxone.smartglass", "com.microsoft.xcloud", "com.gamepass", "com.playstation.remoteplay",
            "com.scee.psxandroid", "com.nvidia.geforcenow", "com.splashtop.remote.pad.v2", "com.splashtop.remote.business",
            "com.nomachine.nxplayer", "com.blade.shadowcloudgaming", "com.shadow.android", "com.realvnc.viewer.android",
            "com.iiordanov.freebVNC", "com.iiordanov.bVNC", "com.amazon.luna", "com.boosteroid.streaming", "com.namulabs.servernow",
    };

    /** "virt", "remote" or null: which extra tab an app belongs to (known packages first, then name hints) */
    public static String groupOf(String pkg, String label) {
        if (pkg == null) return null;
        for (String p : VIRT) if (p.equals(pkg)) return "virt";
        for (String p : REMOTE) if (p.equals(pkg)) return "remote";
        String s = (pkg + " " + (label == null ? "" : label)).toLowerCase(java.util.Locale.ROOT);
        if (s.contains("winlator") || s.contains("box64") || s.contains("box86") || s.contains("qemu") || s.contains("limbo")
                || s.contains("steamos") || s.contains("droiddeck") || s.contains("vmos") || s.contains("wine ") || s.contains("exagear")) return "virt";
        if (s.contains("moonlight") || s.contains("limelight") || s.contains("remote desktop") || s.contains("remoteplay")
                || s.contains("rustdesk") || s.contains("anydesk") || s.contains("teamviewer") || s.contains("parsec")
                || s.contains("steam link") || s.contains("vnc") || s.contains("geforce now") || s.contains("cloud gaming")) return "remote";
        return null;
    }

    /** Extra emulator detection for apps not in the list (package / label hints) */
    static boolean looksLikeEmulator(String pkg, String label) {
        String s = (pkg + " " + label).toLowerCase(java.util.Locale.ROOT);
        return s.contains("emulator") || s.contains("_emu") || s.contains(".emu.") || s.endsWith(".emu") || s.contains("retroarch")
                || s.contains("ppsspp") || s.contains("dolphin") || s.contains("duckstation") || s.contains("citra") || s.contains("yuzu");
    }

    private AppSource() {}

    public static boolean isEmulator(String pkg) {
        for (String[] e : EMULATORS) if (e[0].equals(pkg) && !e[1].isEmpty()) return true;
        return false;
    }

    public static String systemsOf(String pkg) {
        for (String[] e : EMULATORS) if (e[0].equals(pkg)) return e[1];
        return "";
    }

    public static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    /** All launchable apps (except ourselves), sorted by label. Icons are loaded lazily by the views. */
    public static List<Tile> load(Context c, boolean includeSystem, Set<String> hidden) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(main, 0);
        Set<String> seen = new HashSet<>();
        List<Tile> out = new ArrayList<>();
        String self = c.getPackageName();
        for (ResolveInfo ri : infos) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(self)) continue;
            ComponentName cn = new ComponentName(pkg, ri.activityInfo.name);
            String id = "app:" + cn.flattenToShortString();
            if (!seen.add(id) || (hidden != null && hidden.contains(id))) continue;
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            boolean game = isGame(ai);
            String label0 = String.valueOf(ri.loadLabel(pm));
            boolean emu = isEmulator(pkg) || (groupOf(pkg, label0) == null && looksLikeEmulator(pkg, label0));
            if (system && !includeSystem && !game && !isEssential(pkg)) continue;
            Tile.Kind kind = emu ? Tile.Kind.EMULATOR : game ? Tile.Kind.GAME : Tile.Kind.APP;
            Tile t = new Tile(kind, id, label0);
            t.pkg = pkg;
            t.component = cn;
            if (emu) t.badge = "EMU";
            out.add(t);
        }
        final Collator col = Collator.getInstance();
        Collections.sort(out, (a, b) -> col.compare(a.title, b.title));
        return out;
    }

    @SuppressWarnings("deprecation")
    static boolean isGame(ApplicationInfo ai) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ai.category == ApplicationInfo.CATEGORY_GAME) return true;
        return (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
    }

    /** System apps worth showing even when system apps are hidden. */
    static boolean isEssential(String pkg) {
        return pkg.contains("camera") || pkg.contains("gallery") || pkg.contains("photos") || pkg.contains("chrome")
                || pkg.contains("browser") || pkg.contains("settings") || pkg.contains("vending") || pkg.contains("youtube")
                || pkg.contains("files") || pkg.contains("documentsui") || pkg.contains("music") || pkg.contains("messag")
                || pkg.contains("dialer") || pkg.contains("contacts") || pkg.contains("clock") || pkg.contains("calendar")
                || pkg.contains("calculator") || pkg.contains("maps") || pkg.contains("gm");
    }
}
