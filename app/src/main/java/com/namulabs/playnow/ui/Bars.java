package com.namulabs.playnow.ui;

import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import com.namulabs.playnow.Prefs;

/** Screen options: fill the screen (camera cut-out too), hide the status bar, hide the navigation buttons. */
public final class Bars {
    private Bars() {}

    public static void apply(Window w, Prefs prefs) {
        apply(w, prefs.fillScreen(), prefs.hideStatusBar(), prefs.hideNavBar());
        frameRate(w, prefs.uiFps());
    }

    /** Screen frame rate for PlayNow's screens: 0 = the display's highest rate (smooth menus), else the nearest mode at or under it. */
    public static void frameRate(Window w, int fps) {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            android.view.Display d = w.getWindowManager().getDefaultDisplay();
            android.view.Display.Mode cur = d.getMode(), pick = null;
            for (android.view.Display.Mode m : d.getSupportedModes()) {
                if (m.getPhysicalWidth() != cur.getPhysicalWidth() || m.getPhysicalHeight() != cur.getPhysicalHeight()) continue;
                float r = m.getRefreshRate();
                boolean fits = fps == 0 || r <= fps + 0.5f;
                if (!fits) continue;
                if (pick == null || r > pick.getRefreshRate()) pick = m;
            }
            if (pick == null) return;
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.preferredDisplayModeId = pick.getModeId();
            lp.preferredRefreshRate = pick.getRefreshRate();
            w.setAttributes(lp);
        } catch (Exception ignored) {}
    }

    @SuppressWarnings("deprecation")
    /** Draw under transparent status / navigation bars (no grey scrim); the content pads itself with the insets. */
    public static void edgeToEdge(Window w, boolean on) {
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(!on);
        else {
            int f = w.getDecorView().getSystemUiVisibility();
            int e = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            w.getDecorView().setSystemUiVisibility(on ? f | e : f & ~(View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION));
        }
        if (on) {
            w.setStatusBarColor(0);
            w.setNavigationBarColor(0);
            if (Build.VERSION.SDK_INT >= 29) { w.setNavigationBarContrastEnforced(false); w.setStatusBarContrastEnforced(false); }
            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30 ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                w.setAttributes(lp);
            }
        } else if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarContrastEnforced(true);
        }
    }

    /** A game controller is connected (then the button guide is worth its space). */
    public static boolean padConnected() {
        for (int id : android.view.InputDevice.getDeviceIds()) {
            android.view.InputDevice d = android.view.InputDevice.getDevice(id);
            if (d != null && !d.isVirtual() && (d.supportsSource(android.view.InputDevice.SOURCE_GAMEPAD) || d.supportsSource(android.view.InputDevice.SOURCE_JOYSTICK))) return true;
        }
        return false;
    }

    /** PlayNow Stream: visible system bars with readable icons; {@code root} keeps clear of bars, cut-out and keyboard. */
    @SuppressWarnings("deprecation")
    public static void normalApp(Window w, View root, boolean dark) {
        edgeToEdge(w, true);
        if (Build.VERSION.SDK_INT >= 30 && w.getInsetsController() != null) {
            int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            w.getInsetsController().setSystemBarsAppearance(dark ? 0 : m, m);
        } else if (Build.VERSION.SDK_INT >= 23) {
            int f = w.getDecorView().getSystemUiVisibility(), l = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | (Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
            w.getDecorView().setSystemUiVisibility(dark ? f & ~l : f | l);
        }
        if (root == null) return;
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int[] p = insets(in);
            v.setPadding(p[0], p[1], p[2], p[3]);
            return in;
        });
        root.requestApplyInsets();
    }

    /** left · top · right · bottom taken by system bars, cut-out and keyboard */
    @SuppressWarnings("deprecation")
    public static int[] insets(WindowInsets in) {
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            return new int[]{i.left, i.top, i.right, i.bottom};
        }
        return new int[]{in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom()};
    }

    public static void apply(Window w, boolean fill, boolean hideStatus, boolean hideNav) {
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = !fill ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    : Build.VERSION.SDK_INT >= 30 ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30 && w.getInsetsController() != null) {
            WindowInsetsController c = w.getInsetsController();
            if (hideStatus) c.hide(WindowInsets.Type.statusBars()); else c.show(WindowInsets.Type.statusBars());
            if (hideNav) c.hide(WindowInsets.Type.navigationBars()); else c.show(WindowInsets.Type.navigationBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            if (hideStatus) f |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (hideNav) f |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (hideStatus || hideNav) f |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            w.getDecorView().setSystemUiVisibility(f);
            if (hideStatus) w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            else w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
    }
}
