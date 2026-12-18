package com.namulabs.playnow;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import com.limelight.R;

/** Special permissions PlayNow asks for so it can change Android settings itself, with their grant pages. */
public final class Permissions {
    private Permissions() {}

    public interface State { String get(); }
    public interface Row { void add(int title, State state, Runnable grant); }

    public static boolean canWriteSettings(Context c) { return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(c); }

    public static boolean canDnd(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    public static boolean canInstall(Context c) { return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls(); }

    public static boolean isHome(Context c) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = c.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && c.getPackageName().equals(r.activityInfo.packageName);
    }

    public static void grantWriteSettings(Activity a) {
        open(a, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.getPackageName())));
    }

    public static boolean canOverlay(Context c) { return Bubble.allowed(c); }
    public static void grantOverlay(Activity a) {
        if (Build.VERSION.SDK_INT >= 23) open(a, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())));
    }

    public static void grantDnd(Activity a) { open(a, new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); }

    public static void grantInstall(Activity a) {
        if (Build.VERSION.SDK_INT >= 26) open(a, new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
    }

    /** Ask to become the home app (system dialog on Android 10+, else the home settings). */
    public static void requestHome(Activity a) {
        if (Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager rm = a.getSystemService(android.app.role.RoleManager.class);
            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                try { a.startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 7); return; } catch (Exception ignored) {}
            }
        }
        open(a, new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    /** The rows for a settings page: title, "Allowed / Tap to allow", grant action. */
    public static void rows(Activity a, Row row) {
        row.add(R.string.pn_perm_write, () -> state(a, canWriteSettings(a)), () -> grantWriteSettings(a));
        if (Build.VERSION.SDK_INT >= 23) row.add(R.string.pn_perm_dnd, () -> state(a, canDnd(a)), () -> grantDnd(a));
        if (Build.VERSION.SDK_INT >= 26) row.add(R.string.pn_perm_install, () -> state(a, canInstall(a)), () -> grantInstall(a));
        if (Edition.HOME) row.add(R.string.pn_perm_home, () -> state(a, isHome(a)), () -> requestHome(a));
        if (Build.VERSION.SDK_INT >= 23) row.add(R.string.pn_perm_overlay, () -> state(a, canOverlay(a)), () -> grantOverlay(a));
        row.add(R.string.pn_perm_usage, () -> state(a, Recents.usageAllowed(a)), () -> open(a, new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
    }

    private static String state(Context c, boolean ok) { return c.getString(ok ? R.string.pn_perm_ok : R.string.pn_perm_tap); }

    private static void open(Activity a, Intent i) {
        try { a.startActivity(i); } catch (Exception e) { try { a.startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {} }
    }
}
