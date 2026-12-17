package com.namulabs.playnow.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.provider.Settings;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Slow flowing ribbon background (original), used by the cross bar skin. Respects "remove animations". */
@SuppressLint("ViewConstructor")
public class WaveView extends View {
    private final int top, bottom, ribbon;
    private final Paint bg = new Paint();
    private final Paint wave = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float phase;
    private ValueAnimator anim;

    public WaveView(Context c, int top, int bottom, int ribbon) {
        super(c);
        this.top = top;
        this.bottom = bottom;
        this.ribbon = ribbon;
        wave.setStyle(Paint.Style.FILL);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        float scale = 1f;
        try { scale = Settings.Global.getFloat(getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f); } catch (Exception ignored) {}
        if (scale == 0f) return;
        anim = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        anim.setDuration(18000);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        bg.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bg);
        for (int k = 0; k < 3; k++) {
            path.reset();
            float base = h * (0.55f + k * 0.06f);
            float amp = h * (0.05f + k * 0.015f);
            path.moveTo(0, base);
            for (int x = 0; x <= w; x += 12) {
                double t = x / (double) w * Math.PI * 2;
                float y = (float) (base + Math.sin(t * (1.0 + k * 0.35) + phase * (k % 2 == 0 ? 1 : -1)) * amp);
                path.lineTo(x, y);
            }
            for (int x = w; x >= 0; x -= 12) {
                double t = x / (double) w * Math.PI * 2;
                float y = (float) (base + h * 0.025f + Math.sin(t * (1.1 + k * 0.3) + phase * 0.8 + k) * amp * 0.8f);
                path.lineTo(x, y);
            }
            path.close();
            wave.setColor((ribbon & 0x00FFFFFF) | ((28 - k * 6) << 24));
            c.drawPath(path, wave);
        }
    }
}
