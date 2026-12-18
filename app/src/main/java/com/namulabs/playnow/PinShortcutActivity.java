package com.namulabs.playnow;

import android.app.Activity;
import android.content.pm.LauncherApps;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/**
 * "Add to home screen" from another app (a Winlator game, a RetroArch playlist, a VM, a remote host …) while
 * PlayNow is the home app: keep it as a PlayNow shortcut tile (Collections, and the app's own tab).
 */
public class PinShortcutActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                LauncherApps la = (LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE);
                LauncherApps.PinItemRequest req = la.getPinItemRequest(getIntent());
                if (req != null && req.isValid() && req.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT && req.accept()) {
                    CharSequence label = req.getShortcutInfo() != null ? req.getShortcutInfo().getShortLabel() : "";
                    Toast.makeText(this, getString(com.limelight.R.string.pn_sc_added, label), Toast.LENGTH_SHORT).show();
                }
            }
        } catch (Exception ignored) {}
        finish();
    }
}
