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
    };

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
            boolean emu = isEmulator(pkg);
            if (system && !includeSystem && !game && !isEssential(pkg)) continue;
            Tile.Kind kind = emu ? Tile.Kind.EMULATOR : game ? Tile.Kind.GAME : Tile.Kind.APP;
            Tile t = new Tile(kind, id, String.valueOf(ri.loadLabel(pm)));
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
