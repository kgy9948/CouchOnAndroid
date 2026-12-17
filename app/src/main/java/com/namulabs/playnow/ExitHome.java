package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import com.limelight.R;

import java.util.ArrayList;
import java.util.List;

/** Leave PlayNow and go back to the phone's normal home screen (for now, or for good). */
public final class ExitHome {
    private ExitHome() {}

    /** Other home apps installed on the device (the phone's own launcher first). */
    static List<ResolveInfo> others(Activity a) {
        PackageManager pm = a.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> out = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(home, PackageManager.MATCH_ALL)) {
            String p = r.activityInfo.packageName;
            if (p.equals(a.getPackageName()) || p.equals("com.android.settings") || p.contains("fallbackhome")) continue;
            if ((r.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) out.add(0, r);
            else out.add(r);
        }
        return out;
    }

    public static void show(Activity a) {
        List<ResolveInfo> others = others(a);
        PackageManager pm = a.getPackageManager();
        String name = others.isEmpty() ? a.getString(R.string.pn_exit_phone_home) : String.valueOf(others.get(0).loadLabel(pm));
        String[] items = {
                a.getString(R.string.pn_exit_switch, name),
                a.getString(R.string.pn_exit_once, name)
        };
        new AlertDialog.Builder(a)
                .setTitle(R.string.pn_exit_title)
                .setItems(items, (d, which) -> {
                    if (which == 0) switchForGood(a, others);
                    else openOther(a, others);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Clear PlayNow as the default, open the system "Home app" choice and show the phone's launcher. */
    private static void switchForGood(Activity a, List<ResolveInfo> others) {
        try { a.getPackageManager().clearPackagePreferredActivities(a.getPackageName()); } catch (Exception ignored) {}
        if (!start(a, new Intent(Settings.ACTION_HOME_SETTINGS))
                && !start(a, new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                && !start(a, new Intent(Settings.ACTION_SETTINGS))) openOther(a, others);
        android.widget.Toast.makeText(a, R.string.pn_exit_hint, android.widget.Toast.LENGTH_LONG).show();
    }

    /** Show the phone's own home screen once (Home returns to PlayNow while it is still the default). */
    private static void openOther(Activity a, List<ResolveInfo> others) {
        if (others.isEmpty()) { start(a, new Intent(Settings.ACTION_HOME_SETTINGS)); return; }
        ResolveInfo r = others.get(0);
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setComponent(new ComponentName(r.activityInfo.packageName, r.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        start(a, i);
    }

    private static boolean start(Activity a, Intent i) {
        try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); a.startActivity(i); return true; }
        catch (Exception e) { return false; }
    }
}
