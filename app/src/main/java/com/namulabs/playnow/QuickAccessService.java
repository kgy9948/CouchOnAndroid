package com.namulabs.playnow;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.Set;

/**
 * Opens PlayNow's quick menu (the right-side menu, B on the home) from any other app with a controller button
 * combo (Settings › Shortcuts). Only key events are looked at; no screen content is read. Inside PlayNow itself
 * (home and streaming) nothing changes: those handle their own shortcuts.
 */
public class QuickAccessService extends AccessibilityService {
    private final Set<Integer> held = new HashSet<>();
    private String front = "";
    private boolean swallow;   // the combo fired: eat the rest of its keys until all are released

    public static boolean enabled(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return on != null && on.contains(c.getPackageName() + "/" + QuickAccessService.class.getName());
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e != null && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && e.getPackageName() != null)
            front = e.getPackageName().toString();
    }

    @Override public void onInterrupt() {}

    @Override protected boolean onKeyEvent(KeyEvent ev) {
        int code = ev.getKeyCode();
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN;
        if (down) held.add(code); else held.remove(code);
        if (swallow) { if (held.isEmpty()) swallow = false; return true; }
        if (front.startsWith(getPackageName())) return false;   // PlayNow itself handles its own keys
        if (!down || ev.getRepeatCount() != 0) return false;
        int[] keys = Prefs.quickComboKeys(new Prefs(this).otherAppCombo());
        if (keys.length == 0) return false;
        boolean in = false, all = true;
        for (int k : keys) { if (k == code) in = true; if (!held.contains(k)) all = false; }
        if (!(in && all)) return false;
        swallow = true;
        try {
            startActivity(new Intent(this, LauncherActivity.class).putExtra(Bubble.EXTRA_QUICK, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } catch (Exception ignored) {}
        return true;
    }
}
