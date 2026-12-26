package com.namulabs.playnow.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import com.namulabs.playnow.Palette;
import com.namulabs.playnow.Prefs;

/**
 * Start-up animation, drawn in code and different for every theme (all original):
 * PlayNow (dark / light) — a dot blooms into rings and the play mark; Cross — light ribbons sweep in;
 * Metro — square tiles drop in one by one; Hybrid — two halves slide together and click;
 * Compact — a turning mark over a thin loading line; PlayNow Stream (edition) — a monitor beams its picture to a phone. Tap or any key skips it.
 */
public class BootView extends View {
    public static final String PLAYNOW = "playnow", CROSS = "cross", METRO = "metro", HYBRID = "hybrid", COMPACT = "compact", BEAM = "beam";
    private static boolean shownThisProcess;

    private final String kind;
    private final Palette pal;
    private final float dp;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint word = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private final ValueAnimator anim;
    private float t;
    private boolean ending;

    /** Which boot animation a layout uses. */
    public static String kindFor(String skin) {
        if (com.namulabs.playnow.Edition.STREAM) return BEAM;
        switch (skin) {
            case Prefs.SKIN_XMB: return CROSS;
            case Prefs.SKIN_HUB: return METRO;
            case Prefs.SKIN_SHELF: return HYBRID;
            case Prefs.SKIN_COMPACT: return COMPACT;
            default: return PLAYNOW;
        }
    }

    /** Still on top of this activity (notices wait for its end). */
    public static boolean showing(Activity a) {
        ViewGroup d = (ViewGroup) a.getWindow().getDecorView();
        for (int i = d.getChildCount() - 1; i >= 0; i--) if (d.getChildAt(i) instanceof BootView) return true;
        return false;
    }

    /** Plays once per app start (unless {@code force}) on top of the activity. */
    public static void play(Activity a, String skin, Palette pal, boolean force) {
        if (!force && shownThisProcess) return;
        shownThisProcess = true;
        if (!Motion.on() && !force) return;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        BootView v = new BootView(a, kindFor(skin), pal);
        decor.addView(v, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        v.requestFocus();
        v.anim.start();
        Sfx.init(a);
        v.postDelayed(() -> Sfx.play(Sfx.BOOT), 150);
    }

    private BootView(Context c, String kind, Palette pal) {
        super(c);
        this.kind = kind;
        this.pal = pal;
        dp = c.getResources().getDisplayMetrics().density;
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);
        setElevation(100 * dp);
        word.setTextAlign(Paint.Align.CENTER);
        word.setTypeface(Typeface.create(CROSS.equals(kind) ? "sans-serif-light" : METRO.equals(kind) ? "sans-serif-condensed" : "sans-serif-medium", Typeface.NORMAL));
        // Frame clock: each frame advances at most 1/30 s, so a busy start-up pauses the animation
        // instead of skipping to its end (ValueAnimator follows the wall clock).
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(Long.MAX_VALUE / 4);
        anim.setInterpolator(new LinearInterpolator());
        final float dur = COMPACT.equals(kind) ? 1.7f : 2.0f;
        anim.addUpdateListener(x -> {
            long now = System.nanoTime();
            if (lastFrame != 0) t = Math.min(1f, t + Math.min((now - lastFrame) / 1e9f, 1f / 30f) / dur);
            lastFrame = now;
            invalidate();
            if (t >= 1f) finish();
        });
        startedAt = android.os.SystemClock.uptimeMillis();
    }

    private long lastFrame, startedAt;
    private boolean sawDown;

    private void finish() {
        if (ending) return;
        ending = true;
        anim.cancel();
        animate().alpha(0f).setDuration(260).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        }).start();
    }

    // Skip only with a new press made while the boot screen shows (not the release of the button that opened it)
    private boolean fresh(long downTime) { return downTime >= startedAt + 250; }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) sawDown = fresh(e.getDownTime());
        else if (e.getAction() == MotionEvent.ACTION_UP && sawDown) finish();
        return true;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_UP && e.getRepeatCount() == 0 && fresh(e.getDownTime())) finish();
        return true;
    }

    /** 0..1 progress of t inside [a, b], eased out. */
    private float seg(float a, float b) {
        float x = Math.max(0f, Math.min(1f, (t - a) / (b - a)));
        return 1f - (1f - x) * (1f - x) * (1f - x);
    }

    private static float back(float x) { // overshoot ease
        float s = 1.9f; x -= 1f;
        return x * x * ((s + 1) * x + s) + 1f;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, u = Math.min(w, h) / 10f;
        switch (kind) {
            case CROSS: drawCross(c, w, h, cx, cy, u); break;
            case METRO: drawMetro(c, w, h, cx, cy, u); break;
            case HYBRID: drawHybrid(c, w, h, cx, cy, u); break;
            case COMPACT: drawCompact(c, w, h, cx, cy, u); break;
            case BEAM: drawBeam(c, cx, cy, u); break;
            default: drawPlayNow(c, w, h, cx, cy, u);
        }
    }

    private BeamScene beam;
    private android.graphics.drawable.Drawable icon;

    // PlayNow Stream: monitor → beam of light → phone lights up → wordmark
    private void drawBeam(Canvas c, float cx, float cy, float u) {
        c.drawColor(pal.bg);
        if (beam == null) beam = new BeamScene(pal);
        beam.draw(c, cx, cy - u * 0.7f, u * 1.05f, t, t * 1.6f);
        float a = seg(0.5f, 0.78f);
        word.setTextSize(u * 0.82f);
        word.setColor(Palette.alpha(pal.text, a));
        c.drawText("CouchOn Stream", cx, cy + u * 2.1f + (1f - a) * u * 0.4f, word);
    }

    private void wordmark(Canvas c, float x, float y, float size, float a, int color) {
        word.setTextSize(size);
        word.setColor(Palette.alpha(color, Math.max(0f, Math.min(1f, a))));
        c.drawText("CouchOn", x, y, word);
    }

    private void playMark(Canvas c, float cx, float cy, float s, int color) {
        path.reset();
        path.moveTo(cx - s * 0.35f, cy - s * 0.5f);
        path.lineTo(cx + s * 0.55f, cy);
        path.lineTo(cx - s * 0.35f, cy + s * 0.5f);
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(path, p);
    }

    // CouchOn: the app icon grows → two rings → wordmark
    private void drawPlayNow(Canvas c, float w, float h, float cx, float cy, float u) {
        c.drawColor(pal.bg);
        float dotY = cy - u * 0.6f;
        float grow = back(seg(0f, 0.3f));
        for (int i = 0; i < 2; i++) {
            float k = seg(0.18f + i * 0.12f, 0.7f + i * 0.1f);
            if (k <= 0) continue;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 0.12f * (1f - k) + 1);
            p.setColor(Palette.alpha(i == 0 ? pal.accent : pal.accent2, 1f - k));
            c.drawCircle(cx, dotY, u * (1.1f + k * 3.2f), p);
        }
        if (grow > 0) {
            if (icon == null) icon = getContext().getApplicationInfo().loadIcon(getContext().getPackageManager());
            int r = Math.round(u * 1.35f * grow);
            icon.setBounds(Math.round(cx) - r, Math.round(dotY) - r, Math.round(cx) + r, Math.round(dotY) + r);
            icon.draw(c);
        }
        float a = seg(0.45f, 0.75f);
        wordmark(c, cx, dotY + u * 2.4f + (1f - a) * u * 0.5f, u * 0.9f, a, pal.text);
    }

    // Cross: dark gradient, three flowing ribbons sweep across, wordmark with a line
    private void drawCross(Canvas c, float w, float h, float cx, float cy, float u) {
        p.setColor(Color.BLACK);   // opaque: a shader is drawn with the paint's alpha
        p.setShader(new LinearGradient(0, 0, w, h, pal.bg, pal.bg2, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        float sweep = seg(0f, 0.6f);
        for (int i = 0; i < 3; i++) {
            path.reset();
            float amp = u * (0.5f + i * 0.25f), ph = t * 6f + i * 1.3f, base = cy + u * (0.6f + i * 0.35f);
            float end = w * sweep;
            for (float x = 0; x <= end; x += 8 * dp) {
                float y = base + (float) Math.sin(x / w * Math.PI * 2 * (1.0 + i * 0.3) + ph) * amp;
                if (x == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * (0.05f + i * 0.03f));
            p.setColor(Palette.alpha(Color.WHITE, 0.18f + 0.12f * (2 - i)));
            c.drawPath(path, p);
        }
        float a = seg(0.35f, 0.7f);
        wordmark(c, cx, cy - u * 0.4f, u * 1.05f, a, pal.text);
        float line = seg(0.5f, 0.85f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Palette.alpha(pal.accent, 0.9f));
        c.drawRect(cx - u * 3f * line, cy - u * 0.05f, cx + u * 3f * line, cy + u * 0.02f, p);
    }

    // Metro: 2x3 squares drop in one after another, then the wordmark slides out beside them
    private void drawMetro(Canvas c, float w, float h, float cx, float cy, float u) {
        c.drawColor(pal.bg);
        float s = u * 0.62f, gap = u * 0.08f;
        float gx = cx - u * 2.2f, gy = cy - s - gap / 2f;
        int[] cols = {pal.accent, pal.accent2, Palette.alpha(pal.accent, 0.7f), pal.accent2, pal.accent, Palette.alpha(pal.accent2, 0.7f)};
        float slide = seg(0.6f, 0.85f);
        for (int i = 0; i < 6; i++) {
            float k = seg(0.05f + i * 0.07f, 0.25f + i * 0.07f);
            if (k <= 0) continue;
            int col = i % 3, row = i / 3;
            float x = gx + col * (s + gap) - slide * u * 0.6f, y = gy + row * (s + gap) - (1f - k) * u * 0.8f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Palette.alpha(cols[i], k * Color.alpha(cols[i]) / 255f));
            c.drawRect(x, y, x + s, y + s, p);
        }
        word.setTextAlign(Paint.Align.LEFT);
        wordmark(c, gx + 3 * (s + gap) + u * 0.2f - slide * u * 0.6f, cy + u * 0.32f, u * 0.95f, slide, pal.text);
        word.setTextAlign(Paint.Align.CENTER);
    }

    // Hybrid: two rounded halves slide in from the sides, meet with a click flash
    private void drawHybrid(Canvas c, float w, float h, float cx, float cy, float u) {
        c.drawColor(pal.bg);
        float k = seg(0.05f, 0.42f);
        float bw = u * 0.9f, bh = u * 2.4f, gap = u * 0.06f;
        float off = (1f - k) * (w / 2f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(pal.accent);
        r.set(cx - gap - bw - off, cy - bh / 2f - u * 0.4f, cx - gap - off, cy + bh / 2f - u * 0.4f);
        c.drawRoundRect(r, bw / 2f, bw / 2f, p);
        p.setColor(pal.accent2);
        r.set(cx + gap + off, cy - bh / 2f - u * 0.4f, cx + gap + bw + off, cy + bh / 2f - u * 0.4f);
        c.drawRoundRect(r, bw / 2f, bw / 2f, p);
        float f = seg(0.42f, 0.62f);
        if (f > 0 && f < 1) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 0.08f);
            p.setColor(Palette.alpha(pal.focus, 1f - f));
            c.drawCircle(cx, cy - u * 0.4f, u * (1.2f + f * 2f), p);
        }
        float a = seg(0.5f, 0.8f);
        wordmark(c, cx, cy + bh / 2f + u * 0.6f, u * 0.75f, a, pal.text);
    }

    // Compact: soft glow, a square mark turning upright, a thin loading line
    private void drawCompact(Canvas c, float w, float h, float cx, float cy, float u) {
        c.drawColor(pal.bg);
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * Math.PI * 3);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.BLACK);
        p.setShader(new RadialGradient(cx, cy - u * 0.5f, u * 3.5f, Palette.alpha(pal.accent, 0.10f + 0.10f * pulse), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        float k = seg(0f, 0.45f);
        c.save();
        c.translate(cx, cy - u * 0.5f);
        c.rotate(45f * (1f - k) + 90f * (1f - k));
        float s = u * 0.7f * (0.6f + 0.4f * k);
        r.set(-s, -s, s, s);
        p.setColor(Palette.alpha(pal.accent, Math.max(0.2f, k)));
        c.drawRoundRect(r, u * 0.18f, u * 0.18f, p);
        c.restore();
        if (k > 0.6f) playMark(c, cx + u * 0.06f, cy - u * 0.5f, u * 0.6f, Palette.alpha(Color.WHITE, (k - 0.6f) / 0.4f));
        float lw = u * 3f, lp = seg(0.15f, 0.95f);
        p.setColor(Palette.alpha(pal.sub, 0.3f));
        c.drawRect(cx - lw / 2f, cy + u * 1.1f, cx + lw / 2f, cy + u * 1.1f + 2 * dp, p);
        p.setColor(pal.accent);
        c.drawRect(cx - lw / 2f, cy + u * 1.1f, cx - lw / 2f + lw * lp, cy + u * 1.1f + 2 * dp, p);
        wordmark(c, cx, cy + u * 1.9f, u * 0.5f, seg(0.3f, 0.6f), pal.sub);
    }
}
