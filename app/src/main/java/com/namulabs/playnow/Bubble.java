package com.namulabs.playnow;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

/** 🧪 A small PlayNow button over other apps (needs "Display over other apps"): tap = back to PlayNow with the quick menu, drag = move. */
public final class Bubble {
    private Bubble() {}

    public static final String EXTRA_QUICK = "pn_open_quick";
    private static View view;

    public static boolean allowed(Context c) { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c); }

    public static void show(Context ctx) {
        Context c = ctx.getApplicationContext();
        if (view != null || !Labs.on(c, Labs.BUBBLE) || !allowed(c)) return;
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        float dp = c.getResources().getDisplayMetrics().density;
        int size = Math.round(52 * dp);
        ImageView b = new ImageView(c);
        b.setImageResource(com.limelight.R.drawable.app_icon);
        int pad = Math.round(8 * dp);
        b.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xCC1E1E28);
        b.setBackground(bg);
        b.setAlpha(0.9f);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        android.content.SharedPreferences sp = Labs.sp(c);
        lp.x = sp.getInt("bubble_x", Math.round(8 * dp));
        lp.y = sp.getInt("bubble_y", Math.round(160 * dp));
        final float[] down = new float[4];
        final boolean[] moved = {false};
        b.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: down[0] = e.getRawX(); down[1] = e.getRawY(); down[2] = lp.x; down[3] = lp.y; moved[0] = false; return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                    if (Math.abs(dx) + Math.abs(dy) > 12 * dp) moved[0] = true;
                    if (moved[0]) { lp.x = Math.round(down[2] + dx); lp.y = Math.round(down[3] + dy); try { wm.updateViewLayout(v, lp); } catch (Exception ignored) {} }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (moved[0]) sp.edit().putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply();
                    else {
                        Intent i = new Intent(c, LauncherActivity.class).putExtra(EXTRA_QUICK, true)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                        try { c.startActivity(i); } catch (Exception ignored) {}
                    }
                    return true;
            }
            return false;
        });
        try { wm.addView(b, lp); view = b; } catch (Exception ignored) { view = null; }
    }

    public static void hide(Context ctx) {
        if (view == null) return;
        try { ((WindowManager) ctx.getApplicationContext().getSystemService(Context.WINDOW_SERVICE)).removeView(view); } catch (Exception ignored) {}
        view = null;
    }
}
