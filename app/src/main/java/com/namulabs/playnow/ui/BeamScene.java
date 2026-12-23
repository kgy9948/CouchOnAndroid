package com.namulabs.playnow.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import com.namulabs.playnow.Palette;

/**
 * PlayNow Stream's picture: a PC monitor sends a beam of light to a phone, whose screen lights up.
 * {@code t} runs 0..1 for the start-up animation; {@code flow} moves the light packets for as long as it is shown.
 */
public final class BeamScene {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private final Palette pal;

    public BeamScene(Palette pal) { this.pal = pal; }

    private static float seg(float t, float a, float b) {
        float x = Math.max(0f, Math.min(1f, (t - a) / (b - a)));
        return 1f - (1f - x) * (1f - x) * (1f - x);
    }

    public void draw(Canvas c, float cx, float cy, float u, float t, float flow) {
        float mon = seg(t, 0f, 0.28f), link = seg(t, 0.22f, 0.6f), phone = seg(t, 0.12f, 0.4f), lit = seg(t, 0.55f, 0.8f);
        float mx = cx - u * 1.95f, px = cx + u * 2.45f, sw = u * 0.15f;

        // light between the two: a soft cone and packets travelling along it
        float x0 = mx + u * 1.5f, x1 = px - u * 0.72f, end = x0 + (x1 - x0) * link;
        if (link > 0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.BLACK);
            p.setShader(new LinearGradient(x0, 0, x1, 0, Palette.alpha(pal.accent, 0.30f), Palette.alpha(0xFF8A3FD1, 0.10f), Shader.TileMode.CLAMP));
            float h0 = u * 0.62f, h1 = h0 + (u * 0.86f - h0) * link;
            path.reset();
            path.moveTo(x0, cy - h0); path.lineTo(end, cy - h1); path.lineTo(end, cy + h1); path.lineTo(x0, cy + h0);
            path.close();
            c.drawPath(path, p);
            p.setShader(null);
            for (int i = 0; i < 3; i++) {
                float k = (flow * 1.6f + i / 3f) % 1f;
                float x = x0 + (x1 - x0) * k;
                if (x > end) continue;
                float a = (float) Math.sin(k * Math.PI);
                p.setColor(Palette.alpha(pal.accent, a));
                r.set(x - u * 0.2f, cy - u * 0.055f + (i - 1) * u * 0.3f, x + u * 0.2f, cy + u * 0.055f + (i - 1) * u * 0.3f);
                c.drawRoundRect(r, u * 0.055f, u * 0.055f, p);
            }
        }

        // monitor
        float my = cy - (1f - mon) * u * 0.4f;
        r.set(mx - u * 1.4f, my - u * 0.92f, mx + u * 1.4f, my + u * 0.8f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.BLACK);
        p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, 0xFFE84A9A, 0xFF8A3FD1, Shader.TileMode.CLAMP));
        p.setAlpha(Math.round(255 * mon));
        c.drawRoundRect(r, u * 0.26f, u * 0.26f, p);
        p.setShader(null);
        p.setColor(Palette.alpha(Color.WHITE, mon));
        tri(c, mx, my - u * 0.06f, u * 0.62f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Palette.alpha(pal.sub, mon * 0.8f));
        c.drawLine(mx, my + u * 0.88f, mx, my + u * 1.12f, p);
        c.drawLine(mx - u * 0.5f, my + u * 1.2f, mx + u * 0.5f, my + u * 1.2f, p);

        // phone
        float py = cy + (1f - phone) * u * 0.4f;
        r.set(px - u * 0.56f, py - u * 1.08f, px + u * 0.56f, py + u * 1.08f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Palette.alpha(pal.card2, phone));
        c.drawRoundRect(r, u * 0.24f, u * 0.24f, p);
        if (lit > 0) {
            p.setColor(Color.BLACK);
            p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, 0xFFE84A9A, 0xFF8A3FD1, Shader.TileMode.CLAMP));
            p.setAlpha(Math.round(255 * lit));
            c.drawRoundRect(r, u * 0.24f, u * 0.24f, p);
            p.setShader(null);
            p.setColor(Palette.alpha(Color.WHITE, lit));
            tri(c, px, py, u * 0.5f * (0.7f + 0.3f * lit));
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw * 0.8f);
        p.setColor(Palette.alpha(pal.text, phone * 0.85f));
        c.drawRoundRect(r, u * 0.24f, u * 0.24f, p);
    }

    private void tri(Canvas c, float cx, float cy, float s) {
        path.reset();
        path.moveTo(cx - s * 0.38f, cy - s * 0.5f);
        path.lineTo(cx + s * 0.52f, cy);
        path.lineTo(cx - s * 0.38f, cy + s * 0.5f);
        path.close();
        p.setStyle(Paint.Style.FILL);
        c.drawPath(path, p);
    }
}
