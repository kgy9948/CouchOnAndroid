package com.namulabs.playnow;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Recent apps: what was opened from PlayNow (Play and Droid), plus — when "Usage access" is allowed — apps opened
 * any other way. Switching brings the app's existing task back; closing ends its background process.
 * (A home app cannot remove another app's task from the system's recents screen; that stays with the system.)
 */
public final class Recents {
    private Recents() {}

    private static final int MAX = 20;
    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("playnow_recents", Context.MODE_PRIVATE); }

    /** Remember a launch. */
    public static void track(Context c, String pkg) {
        if (pkg == null || pkg.equals(c.getPackageName())) return;
        Map<String, Long> m = own(c);
        m.put(pkg, System.currentTimeMillis());
        save(c, m);
    }

    private static Map<String, Long> own(Context c) {
        Map<String, Long> m = new HashMap<>();
        for (String line : sp(c).getString("list", "").split("\n")) {
            int i = line.indexOf('|');
            if (i <= 0) continue;
            try { m.put(line.substring(0, i), Long.parseLong(line.substring(i + 1))); } catch (Exception ignored) {}
        }
        return m;
    }

    private static void save(Context c, Map<String, Long> m) {
        List<Map.Entry<String, Long>> l = new ArrayList<>(m.entrySet());
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size() && i < MAX; i++) sb.append(l.get(i).getKey()).append('|').append(l.get(i).getValue()).append('\n');
        sp(c).edit().putString("list", sb.toString()).apply();
    }

    public static boolean usageAllowed(Context c) {
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int mode = Build.VERSION.SDK_INT >= 29
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    /** Newest first; only apps that are still installed and can be opened. */
    public static List<String> list(Context c, int max) {
        Map<String, Long> m = own(c);
        if (usageAllowed(c)) {
            try {
                UsageStatsManager um = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
                long now = System.currentTimeMillis();
                List<UsageStats> st = um.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 3 * 86400_000L, now);
                if (st != null) for (UsageStats u : st) {
                    if (u.getTotalTimeInForeground() <= 0 || closedSince(c, u.getPackageName(), u.getLastTimeUsed())) continue;
                    Long t = m.get(u.getPackageName());
                    if (t == null || u.getLastTimeUsed() > t) m.put(u.getPackageName(), u.getLastTimeUsed());
                }
            } catch (Exception ignored) {}
        }
        List<Map.Entry<String, Long>> l = new ArrayList<>(m.entrySet());
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        String home = homePackage(c);
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : l) {
            String p = e.getKey();
            if (p.equals(c.getPackageName()) || p.equals(home) || p.startsWith("com.android.systemui")) continue;
            if (c.getPackageManager().getLaunchIntentForPackage(p) == null) continue;
            out.add(p);
            if (out.size() >= max) break;
        }
        return out;
    }

    private static String homePackage(Context c) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo r = c.getPackageManager().resolveActivity(i, 0);
            return r != null && r.activityInfo != null ? r.activityInfo.packageName : "";
        } catch (Exception e) {
            return "";
        }
    }

    /** Bring the app back where it was (its existing task), or start it. */
    public static boolean open(Context c, String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            c.startActivity(i);
            track(c, pkg);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** End the app's background process and drop it from the list. */
    public static void close(Context c, String pkg) {
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            am.killBackgroundProcesses(pkg);
        } catch (Exception ignored) {}
        Map<String, Long> m = own(c);
        m.remove(pkg);
        save(c, m);
        // hide it until it is used again (usage history would bring it straight back)
        sp(c).edit().putLong("closed." + pkg, System.currentTimeMillis()).apply();
    }

    /** Usage history newer than the close brings it back; older doesn't. */
    static boolean closedSince(Context c, String pkg, long used) { return sp(c).getLong("closed." + pkg, 0) >= used; }

    public static String label(Context c, String pkg) {
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return pkg; }
    }

    public static android.graphics.drawable.Drawable icon(Context c, String pkg) {
        try { return c.getPackageManager().getApplicationIcon(pkg); } catch (Exception e) { return null; }
    }
}
