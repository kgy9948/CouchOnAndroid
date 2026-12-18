package com.namulabs.playnow.data;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Process;

import com.namulabs.playnow.model.Tile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * App shortcuts as home tiles: games / VMs / hosts that emulator, PC-on-Android and remote apps create.
 * Only the default home app may read and start other apps' shortcuts, so this is empty unless PlayNow is the home.
 * "PIN" tiles are the ones pinned to PlayNow ("Add to home screen" from any app, accepted by PinShortcutActivity).
 */
public final class Shortcuts {
    private Shortcuts() {}

    static LauncherApps la(Context c) { return (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE); }

    public static boolean available(Context c) {
        try { return Build.VERSION.SDK_INT >= 25 && la(c).hasShortcutHostPermission(); } catch (Exception e) { return false; }
    }

    /** Pinned shortcuts of every app + the own shortcuts (manifest / dynamic) of emulator, virtualisation and remote apps */
    public static List<Tile> load(Context c, List<Tile> apps) {
        List<Tile> out = new ArrayList<>();
        if (!available(c)) return out;
        LauncherApps l = la(c);
        Set<String> seen = new HashSet<>();
        try {
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> pinned = l.getShortcuts(q, Process.myUserHandle());
            if (pinned != null) for (ShortcutInfo si : pinned) add(c, l, si, true, out, seen);
        } catch (Exception ignored) {}
        Set<String> pkgs = new HashSet<>();
        for (Tile t : apps) if (t.pkg != null && (AppSource.groupOf(t.pkg, t.title) != null || AppSource.isEmulator(t.pkg))) pkgs.add(t.pkg);
        for (String pkg : pkgs) {
            try {
                LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
                q.setPackage(pkg);
                q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
                List<ShortcutInfo> own = l.getShortcuts(q, Process.myUserHandle());
                int n = 0;
                if (own != null) for (ShortcutInfo si : own) { if (n++ >= 6) break; add(c, l, si, false, out, seen); }
            } catch (Exception ignored) {}
        }
        return out;
    }

    private static void add(Context c, LauncherApps l, ShortcutInfo si, boolean pinned, List<Tile> out, Set<String> seen) {
        if (Build.VERSION.SDK_INT < 25 || !si.isEnabled()) return;
        String id = "sc:" + si.getPackage() + "/" + si.getId();
        if (!seen.add(id)) return;
        CharSequence label = si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel();
        Tile t = new Tile(Tile.Kind.APP, id, label == null ? si.getId() : label.toString());
        t.pkg = si.getPackage();
        t.shortcutId = si.getId();
        t.badge = pinned ? "PIN" : null;
        try { Drawable d = l.getShortcutIconDrawable(si, c.getResources().getDisplayMetrics().densityDpi); if (d != null) t.icon = d; } catch (Exception ignored) {}
        try { t.subtitle = String.valueOf(c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(si.getPackage(), 0))); } catch (Exception ignored) {}
        out.add(t);
    }

    /** Open a shortcut tile */
    public static boolean start(Context c, Tile t) {
        try { la(c).startShortcut(t.pkg, t.shortcutId, null, null, Process.myUserHandle()); return true; }
        catch (Exception e) { android.widget.Toast.makeText(c, com.limelight.R.string.pn_sc_failed, android.widget.Toast.LENGTH_SHORT).show(); return false; }
    }

    /** Remove a shortcut pinned to PlayNow */
    public static void unpin(Context c, Tile t) {
        try {
            LauncherApps l = la(c);
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setPackage(t.pkg);
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<String> keep = new ArrayList<>();
            List<ShortcutInfo> pinned = l.getShortcuts(q, Process.myUserHandle());
            if (pinned != null) for (ShortcutInfo si : pinned) if (!si.getId().equals(t.shortcutId)) keep.add(si.getId());
            l.pinShortcuts(t.pkg, keep, Process.myUserHandle());
        } catch (Exception ignored) {}
    }
}
