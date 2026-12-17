package com.limelight.utils;

import java.util.ArrayList;
import java.util.Iterator;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.DialogInterface.OnCancelListener;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.namulabs.playnow.Palette;
import com.namulabs.playnow.Prefs;

/**
 * Progress screen ("connecting", "starting", "pairing"). PlayNow shows it as a full-screen splash in the
 * launcher's theme instead of a system progress box, so starting a stream stays inside PlayNow's look.
 * Same API as before: displayDialog / setMessage / dismiss / closeDialogs; Back cancels when {@code finish}.
 */
public class SpinnerDialog implements Runnable, OnCancelListener {
    private final String title;
    private final String message;
    private final Activity activity;
    private Dialog progress;
    private TextView messageView;
    private final boolean finish;

    private static final ArrayList<SpinnerDialog> rundownDialogs = new ArrayList<>();

    private SpinnerDialog(Activity activity, String title, String message, boolean finish) {
        this.activity = activity;
        this.title = title;
        this.message = message;
        this.progress = null;
        this.finish = finish;
    }

    public static SpinnerDialog displayDialog(Activity activity, String title, String message, boolean finish) {
        SpinnerDialog spinner = new SpinnerDialog(activity, title, message, finish);
        activity.runOnUiThread(spinner);
        return spinner;
    }

    public static void closeDialogs(Activity activity) {
        synchronized (rundownDialogs) {
            Iterator<SpinnerDialog> i = rundownDialogs.iterator();
            while (i.hasNext()) {
                SpinnerDialog dialog = i.next();
                if (dialog.activity == activity) {
                    i.remove();
                    if (dialog.progress != null && dialog.progress.isShowing()) {
                        dialog.progress.dismiss();
                    }
                }
            }
        }
    }

    public void dismiss() {
        // Running again with progress != null will destroy it
        activity.runOnUiThread(this);
    }

    public void setMessage(final String message) {
        activity.runOnUiThread(() -> { if (messageView != null) messageView.setText(message); });
    }

    @Override
    public void run() {
        // If we're dying, don't bother doing anything
        if (activity.isFinishing()) {
            return;
        }

        if (progress == null) {
            progress = build();
            progress.setOnCancelListener(this);
            // If we want to finish the activity when this is killed, make it cancellable
            progress.setCancelable(finish);
            progress.setCanceledOnTouchOutside(false);

            synchronized (rundownDialogs) {
                rundownDialogs.add(this);
                progress.show();
            }
        } else {
            synchronized (rundownDialogs) {
                if (rundownDialogs.remove(this) && progress.isShowing()) {
                    progress.dismiss();
                }
            }
        }
    }

    private Dialog build() {
        Prefs prefs = new Prefs(activity);
        Palette pal = Palette.of(prefs.skin(), prefs.dark(activity));
        float dp = activity.getResources().getDisplayMetrics().density;

        Dialog d = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{pal.bg, pal.bg2}));

        Loader loader = new Loader(activity, pal);
        int ls = Math.round(64 * dp);
        box.addView(loader, new LinearLayout.LayoutParams(ls, ls));

        // Headline: the game and PC when a stream passes them, else the title
        String app = activity.getIntent() != null ? activity.getIntent().getStringExtra("AppName") : null;
        String pc = activity.getIntent() != null ? activity.getIntent().getStringExtra("PcName") : null;
        TextView head = new TextView(activity);
        head.setText(app != null && !app.isEmpty() ? app : title);
        head.setTextColor(pal.text);
        head.setTextSize(26);
        head.setTypeface(pal.title);
        head.setGravity(Gravity.CENTER);
        head.setPadding(Math.round(24 * dp), Math.round(22 * dp), Math.round(24 * dp), 0);
        box.addView(head);

        if (pc != null && !pc.isEmpty()) {
            TextView on = new TextView(activity);
            on.setText(pc);
            on.setTextColor(pal.accent);
            on.setTextSize(14);
            on.setGravity(Gravity.CENTER);
            box.addView(on);
        }

        messageView = new TextView(activity);
        messageView.setText(message);
        messageView.setTextColor(pal.sub);
        messageView.setTextSize(14);
        messageView.setGravity(Gravity.CENTER);
        messageView.setPadding(Math.round(32 * dp), Math.round(12 * dp), Math.round(32 * dp), 0);
        box.addView(messageView);

        if (finish) {
            TextView hint = new TextView(activity);
            hint.setText("⟵  " + activity.getString(android.R.string.cancel));
            hint.setTextColor(Palette.alpha(pal.sub, 0.7f));
            hint.setTextSize(12);
            hint.setPadding(0, Math.round(28 * dp), 0, 0);
            box.addView(hint);
        }

        d.setContentView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            w.setWindowAnimations(android.R.style.Animation_Dialog);
            com.namulabs.playnow.ui.Bars.apply(w, prefs.fillScreen(), true, true);
        }
        return d;
    }

    /** Two arcs chasing each other in the theme's accent colours. */
    private static final class Loader extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Palette pal;
        private final long start = System.currentTimeMillis();

        Loader(Context c, Palette pal) {
            super(c);
            this.pal = pal;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override protected void onDraw(Canvas c) {
            float t = (System.currentTimeMillis() - start) / 1000f;
            float w = getWidth(), sw = w * 0.09f;
            p.setStrokeWidth(sw);
            r.set(sw, sw, w - sw, w - sw);
            p.setShader(null);
            p.setColor(Palette.alpha(pal.sub, 0.18f));
            c.drawOval(r, p);
            float sweep = 60 + 200 * (0.5f + 0.5f * (float) Math.sin(t * 2.6));
            p.setShader(new LinearGradient(0, 0, w, w, pal.accent, pal.accent2, Shader.TileMode.CLAMP));
            c.drawArc(r, (t * 300) % 360, sweep, false, p);
            postInvalidateOnAnimation();
        }
    }

    @Override
    public void onCancel(DialogInterface dialog) {
        synchronized (rundownDialogs) {
            rundownDialogs.remove(this);
        }

        // This will only be called if finish was true, so we don't need to check again
        activity.finish();
    }
}
