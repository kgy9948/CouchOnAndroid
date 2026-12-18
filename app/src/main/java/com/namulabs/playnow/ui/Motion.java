package com.namulabs.playnow.ui;

import android.animation.Animator;
import android.graphics.Paint;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.animation.ValueAnimator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.namulabs.playnow.model.Tile;

/**
 * All launcher motion in one place, in three original styles (plus off):
 * <ul>
 *   <li>{@link #PLAYNOW} — PlayNow's own: springy focus, sideways slides, a colour bloom when a game starts</li>
 *   <li>{@link #BIG} — big-screen PC style: quick and flat, a pulsing focus ring, the tile flies to the
 *       centre over a dimmed screen with a loading bar</li>
 *   <li>{@link #CONSOLE} — console style: tiles lift and grow, pages zoom, a black splash with the
 *       game's icon before it starts</li>
 * </ul>
 * Each style covers transitions (sections, screens, panels), launches and motion (focus). The system
 * "remove animations" setting turns everything off as well.
 */
public final class Motion {
    public static final String PLAYNOW = "playnow", BIG = "bigscreen", CONSOLE = "console", OFF = "off";
    private static String style = PLAYNOW;
    private static boolean systemOff;
    private static boolean launching;
    private static long launchedAt;
    private static final int TAG_SWAP = 0x50_4e_00_01;
    private static final int TAG_PRESS = 0x50_4e_00_02;
    private static final int TAG_OVERLAY = 0x50_4e_00_02;

    private Motion() {}

    public static void init(Context c, String s) {
        style = s == null ? PLAYNOW : s;
        try { systemOff = Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f; }
        catch (Exception e) { systemOff = false; }
    }

    public static String style() { return style; }
    public static boolean on() { return !systemOff && !OFF.equals(style); }
    private static boolean is(String s) { return on() && s.equals(style); }

    private static final Interpolator EMPHASIS = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator STANDARD = new PathInterpolator(0.4f, 0f, 0.2f, 1f);

    // ───────────────────────── Motion: focus ─────────────────────────

    /** Tile focus change. Returns true when the caller should run a pulsing ring (big-screen style). */
    public static boolean focus(View v, boolean has, float focusScale, float dp) {
        v.animate().cancel();
        if (!on()) {
            v.setScaleX(has ? focusScale : 1f); v.setScaleY(has ? focusScale : 1f);
            v.setTranslationY(0); v.setZ(has ? 8 * dp : 0);
            return false;
        }
        float grow = focusScale - 1f;
        switch (style) {
            case BIG: {
                float s = has ? 1f + grow * 0.6f : 1f;
                v.animate().scaleX(s).scaleY(s).translationY(0).setInterpolator(STANDARD).setDuration(has ? 110 : 90).start();
                v.setZ(has ? 4 * dp : 0);
                return has;
            }
            case CONSOLE: {
                float s = has ? 1f + grow * 1.6f : 1f;
                v.animate().scaleX(s).scaleY(s).translationY(has ? -4 * dp : 0)
                        .setInterpolator(new DecelerateInterpolator(2f)).setDuration(has ? 240 : 200).start();
                v.setZ(has ? 14 * dp : 0);
                return false;
            }
            default: {
                float s = has ? focusScale : 1f;
                v.animate().scaleX(s).scaleY(s).translationY(0)
                        .setInterpolator(has ? new OvershootInterpolator(2.4f) : new DecelerateInterpolator())
                        .setDuration(has ? 230 : 150).start();
                v.setZ(has ? 8 * dp : 0);
                return false;
            }
        }
    }

    /** Small press feedback on A / tap. */
    public static void press(View v) {
        if (!on()) return;
        // The size to come back to: taken once, so a press during the previous press's animation does not
        // treat the half-shrunk size as normal (that left icons smaller and smaller).
        Object base = v.getTag(TAG_PRESS);
        float sx, sy;
        if (base instanceof float[]) { sx = ((float[]) base)[0]; sy = ((float[]) base)[1]; }
        else { sx = v.getScaleX(); sy = v.getScaleY(); v.setTag(TAG_PRESS, new float[]{sx, sy}); }
        v.animate().cancel();
        float k = is(CONSOLE) ? 0.94f : is(BIG) ? 0.97f : 0.92f;
        v.animate().scaleX(sx * k).scaleY(sy * k).setDuration(70).setInterpolator(STANDARD)
                .withEndAction(() -> v.animate().scaleX(sx).scaleY(sy).setDuration(is(PLAYNOW) ? 220 : 120)
                        .setInterpolator(is(PLAYNOW) ? new OvershootInterpolator(3f) : STANDARD)
                        .withEndAction(() -> v.setTag(TAG_PRESS, null)).start()).start();
    }

    // ───────────────────────── Transitions ─────────────────────────

    /** Section change (LB / RB, tabs): old page out, {@code swap} replaces the content, new page in. */
    /**
     * Seamless section switch: only the content area moves. The old content is captured as a picture that slides /
     * fades away on top while the new content comes in underneath at the same time, so the header, tabs and
     * background never blink and there is no empty frame.
     */
    public static void section(View content, int dir, Runnable swap) {
        Object pending = content.getTag(TAG_SWAP);   // a switch still running: finish it at once
        content.setTag(TAG_SWAP, null);
        if (pending instanceof Runnable) ((Runnable) pending).run();
        content.animate().cancel();
        reset(content);
        if (!on() || !content.isLaidOut() || content.getWidth() == 0 || !(content.getParent() instanceof ViewGroup)) { swap.run(); return; }
        ViewGroup parent = (ViewGroup) content.getParent();
        Bitmap snap;
        try {
            snap = Bitmap.createBitmap(content.getWidth(), content.getHeight(), Bitmap.Config.ARGB_8888);
            content.draw(new Canvas(snap));
        } catch (Throwable e) { swap.run(); return; }
        Ghost ghost = new Ghost(snap, content.getLeft(), content.getTop());
        parent.getOverlay().add(ghost);
        float dp = content.getResources().getDisplayMetrics().density, w = content.getWidth();
        float dist; long dur; Interpolator ease; boolean zoom = false;
        switch (style) {
            case BIG: dist = w * 0.10f; dur = 280; ease = EMPHASIS; break;
            case CONSOLE: dist = 0; dur = 260; ease = new DecelerateInterpolator(2f); zoom = true; break;
            default: dist = 40 * dp; dur = 240; ease = new DecelerateInterpolator(1.8f);
        }
        swap.run();
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f).setDuration(dur);
        va.setInterpolator(ease);
        boolean z = zoom;
        Runnable finish = () -> {
            va.removeAllUpdateListeners();
            va.cancel();
            parent.getOverlay().remove(ghost);
            snap.recycle();
            reset(content);
        };
        content.setTag(TAG_SWAP, finish);
        content.setAlpha(0f);
        va.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            float out = Math.min(1f, f / 0.6f);   // the old picture leaves a little faster
            ghost.set(-dir * dist * f, z ? 1f - 0.04f * f : 1f, (int) (255 * (1f - out)));
            content.setTranslationX(dir * dist * (1f - f));
            if (z) { float sc = 1.04f - 0.04f * f; content.setScaleX(sc); content.setScaleY(sc); }
            content.setAlpha(f);
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) {
                if (content.getTag(TAG_SWAP) == finish) { content.setTag(TAG_SWAP, null); finish.run(); }
            }
        });
        va.start();
    }

    /** The old content's picture, clipped to where it was, moved / scaled / faded by {@link #section}. */
    private static final class Ghost extends Drawable {
        private final Bitmap bmp;
        private final int x, y;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private float dx, scale = 1f;

        Ghost(Bitmap bmp, int x, int y) {
            this.bmp = bmp; this.x = x; this.y = y;
            setBounds(x, y, x + bmp.getWidth(), y + bmp.getHeight());
        }

        void set(float dx, float scale, int alpha) { this.dx = dx; this.scale = scale; paint.setAlpha(alpha); invalidateSelf(); }

        @Override public void draw(Canvas c) {
            if (bmp.isRecycled()) return;
            c.save();
            c.clipRect(getBounds());
            c.translate(x + dx, y);
            c.scale(scale, scale, bmp.getWidth() / 2f, bmp.getHeight() / 2f);
            c.drawBitmap(bmp, 0, 0, paint);
            c.restore();
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    private static void reset(View v) {
        v.setAlpha(1f); v.setTranslationX(0); v.setTranslationY(0); v.setScaleX(1f); v.setScaleY(1f);
    }

    /** A screen (settings page) appears. */
    public static void screenIn(View root) {
        if (!on()) return;
        float dp = root.getResources().getDisplayMetrics().density;
        root.setAlpha(0f);
        switch (style) {
            case BIG:
                root.setTranslationY(24 * dp);
                root.animate().alpha(1f).translationY(0).setDuration(220).setInterpolator(EMPHASIS).start();
                break;
            case CONSOLE:
                root.setScaleX(1.06f); root.setScaleY(1.06f);
                root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(new DecelerateInterpolator(2f)).start();
                break;
            default:
                root.setTranslationX(40 * dp);
                root.animate().alpha(1f).translationX(0).setDuration(240).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }

    /** A screen closes; {@code done} runs when it has animated away. */
    public static void screenOut(View root, Runnable done) {
        if (!on()) { done.run(); return; }
        float dp = root.getResources().getDisplayMetrics().density;
        root.animate().cancel();
        switch (style) {
            case BIG: root.animate().alpha(0f).translationY(16 * dp).setDuration(140); break;
            case CONSOLE: root.animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setDuration(180); break;
            default: root.animate().alpha(0f).translationX(40 * dp).setDuration(160);
        }
        root.animate().setInterpolator(new AccelerateInterpolator()).withEndAction(done).start();
    }

    /** Side or centred panel (quick menu) appears. */
    public static void panelIn(View panel, boolean side, float width) {
        if (!on()) return;
        if (side) {
            panel.setTranslationX(width);
            int d = is(BIG) ? 140 : is(CONSOLE) ? 240 : 200;
            Interpolator ip = is(PLAYNOW) ? new OvershootInterpolator(0.8f) : is(CONSOLE) ? new DecelerateInterpolator(2f) : EMPHASIS;
            panel.animate().translationX(0).setDuration(d).setInterpolator(ip).start();
        } else {
            float s = is(CONSOLE) ? 0.88f : is(BIG) ? 0.96f : 0.9f;
            panel.setScaleX(s); panel.setScaleY(s);
            panel.animate().scaleX(1f).scaleY(1f).setDuration(is(BIG) ? 140 : 220)
                    .setInterpolator(is(PLAYNOW) ? new OvershootInterpolator(1.6f) : new DecelerateInterpolator(2f)).start();
        }
    }

    // ───────────────────────── Launch ─────────────────────────

    /**
     * Plays the launch animation over the launcher, then runs {@code go} (which starts the game or app).
     * Returns false (and does nothing) while another launch is still playing.
     */
    public static boolean launch(Activity a, View from, Tile t, int accent, Runnable go) {
        if (launching && System.currentTimeMillis() - launchedAt < 1500) return false;
        if (!on()) { go.run(); return true; }
        launching = true;
        launchedAt = System.currentTimeMillis();
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        FrameLayout ov = new FrameLayout(a);
        ov.setClickable(true);
        ov.setTag(TAG_OVERLAY);
        decor.addView(ov, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        float dp = a.getResources().getDisplayMetrics().density;
        int W = decor.getWidth(), H = decor.getHeight();
        int[] at = new int[2];
        float cx = W / 2f, cy = H / 2f, fw = 160 * dp, fh = 160 * dp;
        if (from != null && from.isLaidOut()) {
            from.getLocationInWindow(at);
            fw = from.getWidth() * from.getScaleX(); fh = from.getHeight() * from.getScaleY();
            cx = at[0] + from.getWidth() / 2f; cy = at[1] + from.getHeight() / 2f;
        }
        int color = t != null && t.color != 0 ? t.color : accent;
        Runnable fire = () -> {
            try { go.run(); } finally { launching = false; }
            a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            // If nothing covered the launcher (a dialog opened instead), clear the overlay soon
            ov.postDelayed(() -> { if (a.hasWindowFocus()) clearLaunch(a); }, 1600);
        };
        ImageView icon = iconView(a, t, accent);
        switch (style) {
            case BIG: {
                View dim = new View(a);
                dim.setBackgroundColor(Color.BLACK);
                dim.setAlpha(0f);
                ov.addView(dim, new FrameLayout.LayoutParams(-1, -1));
                int size = Math.round(Math.max(fw, fh));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
                ov.addView(icon, lp);
                icon.setX(cx - size / 2f); icon.setY(cy - size / 2f);
                View bar = new View(a);
                bar.setBackgroundColor(accent);
                FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(W, Math.round(4 * dp), Gravity.BOTTOM);
                ov.addView(bar, bl);
                bar.setPivotX(0); bar.setScaleX(0f);
                dim.animate().alpha(0.88f).setDuration(220).start();
                icon.animate().x(W / 2f - size / 2f).y(H / 2f - size / 2f).scaleX(1.6f).scaleY(1.6f).setDuration(300).setInterpolator(EMPHASIS).start();
                bar.animate().scaleX(1f).setDuration(380).setInterpolator(STANDARD).withEndAction(fire).start();
                break;
            }
            case CONSOLE: {
                View black = new View(a);
                black.setBackgroundColor(Color.BLACK);
                black.setAlpha(0f);
                ov.addView(black, new FrameLayout.LayoutParams(-1, -1));
                int size = Math.round(Math.min(W, H) * 0.32f);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
                icon.setElevation(24 * dp);
                if (android.os.Build.VERSION.SDK_INT >= 28) { icon.setOutlineAmbientShadowColor(color); icon.setOutlineSpotShadowColor(color); }
                ov.addView(icon, lp);
                icon.setAlpha(0f); icon.setScaleX(0.82f); icon.setScaleY(0.82f);
                black.animate().alpha(1f).setDuration(220).start();
                icon.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(140).setDuration(320).setInterpolator(new DecelerateInterpolator(2f))
                        .withEndAction(() -> icon.postDelayed(fire, 200)).start();
                break;
            }
            default: {
                View bloom = new View(a);
                bloom.setBackgroundColor(color);
                ov.addView(bloom, new FrameLayout.LayoutParams(-1, -1));
                int size = Math.round(Math.max(fw, fh));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
                ov.addView(icon, lp);
                icon.setX(cx - size / 2f); icon.setY(cy - size / 2f);
                float r = (float) Math.hypot(Math.max(cx, W - cx), Math.max(cy, H - cy));
                float fcx = cx, fcy = cy, start = Math.max(fw, fh) / 2f;
                ov.post(() -> {
                    Animator rv = ViewAnimationUtils.createCircularReveal(bloom, Math.round(fcx), Math.round(fcy), start, r);
                    rv.setDuration(340);
                    rv.setInterpolator(new AccelerateInterpolator(1.2f));
                    rv.addListener(new AnimatorListenerAdapter() { @Override public void onAnimationEnd(Animator x) { fire.run(); } });
                    rv.start();
                    icon.animate().x(W / 2f - size / 2f).y(H / 2f - size / 2f).scaleX(1.35f).scaleY(1.35f)
                            .setDuration(340).setInterpolator(new OvershootInterpolator(1.2f)).start();
                });
            }
        }
        return true;
    }

    /** Back on the launcher after a launch: fade the overlay away and bring the home back in. */
    public static void returnHome(Activity a, View content) {
        boolean had = clearLaunch(a);
        if (!had || !on()) return;
        float dp = a.getResources().getDisplayMetrics().density;
        switch (style) {
            case BIG:
                content.setAlpha(0f); content.setTranslationY(12 * dp);
                content.animate().alpha(1f).translationY(0).setDuration(220).setInterpolator(EMPHASIS).start();
                break;
            case CONSOLE:
                content.setAlpha(0f); content.setScaleX(1.05f); content.setScaleY(1.05f);
                content.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(new DecelerateInterpolator(2f)).start();
                break;
            default:
                content.setAlpha(0.4f); content.setScaleX(0.96f); content.setScaleY(0.96f);
                content.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new OvershootInterpolator(1.2f)).start();
        }
    }

    /** Removes a launch overlay if one is showing. */
    public static boolean clearLaunch(Activity a) {
        launching = false;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        boolean found = false;
        for (int i = decor.getChildCount() - 1; i >= 0; i--) {
            View c = decor.getChildAt(i);
            if (Integer.valueOf(TAG_OVERLAY).equals(c.getTag())) {
                found = true;
                c.animate().cancel();
                c.animate().alpha(0f).setDuration(on() ? 200 : 0).withEndAction(() -> decor.removeView(c)).start();
            }
        }
        return found;
    }

    private static ImageView iconView(Context c, Tile t, int accent) {
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable d = null;
        if (t != null && t.art != null) { d = new BitmapDrawable(c.getResources(), t.art); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); }
        else if (t != null && t.icon != null) d = t.icon.getConstantState() != null ? t.icon.getConstantState().newDrawable().mutate() : t.icon;
        if (d == null) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(t != null && t.color != 0 ? t.color : accent);
            g.setCornerRadius(28 * c.getResources().getDisplayMetrics().density);
            iv.setBackground(g);
            d = Glyphs.icon(t != null ? t.glyph : 'K', Color.WHITE);
            int p = Math.round(24 * c.getResources().getDisplayMetrics().density);
            iv.setPadding(p, p, p, p);
        }
        iv.setImageDrawable(d);
        iv.setClipToOutline(true);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(24 * c.getResources().getDisplayMetrics().density);
        if (iv.getBackground() == null) iv.setBackground(shape);
        return iv;
    }
}
