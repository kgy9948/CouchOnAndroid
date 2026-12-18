package com.namulabs.playnow;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Opens PlayNow after the phone starts. Android lets an app open itself from the background only when
 *  it may draw over other apps, so without that permission this does nothing (the home key still works). */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent in) {
        String a = in.getAction();
        if (a == null || !(a.equals(Intent.ACTION_BOOT_COMPLETED) || a.equals("android.intent.action.QUICKBOOT_POWERON") || a.equals("com.htc.intent.action.QUICKBOOT_POWERON"))) return;
        if (!new Prefs(c).openOnBoot()) return;
        try {
            Intent i = new Intent(c, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            c.startActivity(i);
        } catch (Exception ignored) { }
    }
}
