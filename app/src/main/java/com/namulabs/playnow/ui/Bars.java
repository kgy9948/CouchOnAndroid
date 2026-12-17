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
    }

    @SuppressWarnings("deprecation")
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
