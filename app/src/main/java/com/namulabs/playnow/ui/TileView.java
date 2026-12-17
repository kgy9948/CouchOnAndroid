package com.namulabs.playnow.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Tile;

/** A launcher tile drawn in code: rounded card, circle bubble, channel, with focus ring and label. */
@SuppressLint("ViewConstructor")
public class TileView extends View {
    public enum Shape { ROUND, CIRCLE, CHANNEL, SQUARE }
    public enum Label { BELOW, INSIDE, NONE }

    public static final class Style {
        public Shape shape = Shape.ROUND;
        public Label label = Label.BELOW;
        public int w = 160, h = 160;     // tile size in px (label area is added below for BELOW)
        public float radius = 18;        // px
        public float focusScale = 1.08f;
        public boolean glow = false;     // soft glow instead of a ring
        public float textSize = 14;      // px
        public boolean iconOnCard = true;// show app icons on a card background
        public Style copy() { Style s = new Style(); s.shape = shape; s.label = label; s.w = w; s.h = h; s.radius = radius; s.focusScale = focusScale; s.glow = glow; s.textSize = textSize; s.iconOnCard = iconOnCard; return s; }
    }

    private Tile tile;
    private final Style style;
    private final Palette pal;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path clip = new Path();
    private final float dp;
    private final int labelH;
    private android.animation.ValueAnimator pulse;
    private float ringAlpha = 1f;

    @Override public boolean performClick() { Motion.press(this); Sfx.play(Sfx.SELECT); return super.performClick(); }

    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); if (pulse != null) { pulse.cancel(); pulse = null; } }

    public TileView(Context c, Palette pal, Style style) {
        super(c);
        this.pal = pal;
        this.style = style;
        dp = c.getResources().getDisplayMetrics().density;
        setFocusable(true);
        setClickable(true);
        setLongClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3 * dp);
        text.setColor(pal.text);
        text.setTextSize(style.textSize);
        text.setTypeface(pal.body);
        small.setTextSize(Math.max(9 * dp, style.textSize * 0.72f));
        small.setTypeface(pal.title);
        labelH = style.label == Label.BELOW ? Math.round(style.textSize * 2.2f) : 0;
        setOnFocusChangeListener((v, has) -> {
            boolean pulseRing = Motion.focus(this, has, style.focusScale, dp);
            if (has) Sfx.play(Sfx.MOVE);
            if (pulse != null) { pulse.cancel(); pulse = null; }
            ringAlpha = 1f;
            if (pulseRing) {
                pulse = android.animation.ValueAnimator.ofFloat(1f, 0.35f);
                pulse.setDuration(760);
                pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                pulse.addUpdateListener(a -> { ringAlpha = (float) a.getAnimatedValue(); invalidate(); });
                pulse.start();
            }
            invalidate();
        });
    }

    public void bind(Tile t) {
        tile = t;
        setContentDescription(t.title + (t.subtitle == null || t.subtitle.isEmpty() ? "" : ", " + t.subtitle));
        setAlpha(t.online ? 1f : 0.55f);
        Art.load(getContext(), t, this::invalidate);
        invalidate();
    }

    public Tile tile() { return tile; }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(style.w, style.h + labelH);
    }

    @Override protected void onDraw(Canvas c) {
        if (tile == null) return;
        float pad = 2 * dp;
        box.set(pad, pad, style.w - pad, style.h - pad);
        buildClip();

        // Background
        Bitmap art = tile.art;
        Drawable icon = tile.icon;
        int base = tile.kind == Tile.Kind.SETTING || tile.kind == Tile.Kind.ACTION ? pal.card2 : tile.color;
        if (art == null && (icon == null || style.iconOnCard)) {
            if (icon != null) fill.setShader(null);
            if (icon != null) fill.setColor(pal.card);
            else fill.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, lighten(base, 0.18f), darken(base, 0.18f), Shader.TileMode.CLAMP));
            c.drawPath(clip, fill);
            fill.setShader(null);
        }
        if (style.shape == Shape.CHANNEL) {
            // soft inner shine
            fill.setShader(new LinearGradient(0, box.top, 0, box.centerY(), Palette.alpha(Color.WHITE, pal.dark ? 0.10f : 0.55f), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawPath(clip, fill);
            fill.setShader(null);
        }

        // Content
        int save = c.save();
        c.clipPath(clip);
        if (art != null) {
            BitmapShader sh = new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float s = Math.max(box.width() / art.getWidth(), box.height() / art.getHeight());
            Matrix m = new Matrix();
            m.setScale(s, s);
            m.postTranslate(box.centerX() - art.getWidth() * s / 2f, box.centerY() - art.getHeight() * s / 2f);
            sh.setLocalMatrix(m);
            fill.setShader(sh);
            c.drawRect(box, fill);
            fill.setShader(null);
        } else if (icon != null) {
            float isz = Math.min(box.width(), box.height()) * (style.shape == Shape.CIRCLE ? 0.56f : 0.52f);
            int l = Math.round(box.centerX() - isz / 2), t = Math.round(box.centerY() - isz / 2 - (style.label == Label.INSIDE ? box.height() * 0.08f : 0));
            icon.setBounds(l, t, Math.round(l + isz), Math.round(t + isz));
            icon.draw(c);
        } else {
            String path = Glyphs.path(tile.glyph);
            float isz = Math.min(box.width(), box.height()) * 0.42f;
            if (path != null) {
                Drawable g = Glyphs.icon(tile.glyph, tile.kind == Tile.Kind.SETTING || tile.kind == Tile.Kind.ACTION ? pal.text : Color.WHITE);
                int l = Math.round(box.centerX() - isz / 2), t = Math.round(box.centerY() - isz / 2 - (style.label == Label.INSIDE ? box.height() * 0.08f : 0));
                g.setBounds(l, t, Math.round(l + isz), Math.round(t + isz));
                g.draw(c);
            } else {
                TextPaint big = new TextPaint(text);
                big.setColor(Color.WHITE);
                big.setTextSize(isz);
                big.setTypeface(pal.title);
                String s = String.valueOf(tile.glyph);
                float tw = big.measureText(s);
                c.drawText(s, box.centerX() - tw / 2, box.centerY() + isz * 0.35f, big);
            }
        }
        // Inside label with scrim
        if (style.label == Label.INSIDE) {
            float sh = box.height() * 0.34f;
            fill.setShader(new LinearGradient(0, box.bottom - sh, 0, box.bottom, Color.TRANSPARENT, 0xAA000000, Shader.TileMode.CLAMP));
            c.drawRect(box.left, box.bottom - sh, box.right, box.bottom, fill);
            fill.setShader(null);
            TextPaint tp = new TextPaint(text);
            tp.setColor(Color.WHITE);
            CharSequence s = TextUtils.ellipsize(tile.title, tp, box.width() - 16 * dp, TextUtils.TruncateAt.END);
            c.drawText(s, 0, s.length(), box.left + 8 * dp, box.bottom - 9 * dp, tp);
        }
        c.restoreToCount(save);

        // Badge
        if (tile.badge != null) {
            float bw = small.measureText(tile.badge) + 10 * dp, bh = small.getTextSize() + 6 * dp;
            float bx = style.shape == Shape.CIRCLE ? box.centerX() - bw / 2 : box.left + 6 * dp;
            float by = style.shape == Shape.CIRCLE ? box.bottom - bh - 4 * dp : box.top + 6 * dp;
            fill.setColor(0xCC000000);
            c.drawRoundRect(bx, by, bx + bw, by + bh, bh / 2, bh / 2, fill);
            small.setColor(Color.WHITE);
            c.drawText(tile.badge, bx + 5 * dp, by + bh - 4 * dp, small);
        }
        // Running dot
        if (tile.running) {
            fill.setColor(0xFF2ECC71);
            c.drawCircle(box.right - 10 * dp, box.top + 10 * dp, 5 * dp, fill);
        }
        // Focus
        if (isFocused()) {
            ring.setColor(Palette.alpha(pal.focus, ringAlpha));
            if (style.glow) ring.setShadowLayer(10 * dp, 0, 0, pal.focus);
            else ring.clearShadowLayer();
            c.drawPath(clip, ring);
        }
        // Label below
        if (style.label == Label.BELOW) {
            text.setColor(isFocused() ? pal.text : pal.sub);
            CharSequence s = TextUtils.ellipsize(tile.title, text, style.w - 4 * dp, TextUtils.TruncateAt.END);
            float tw = text.measureText(s, 0, s.length());
            c.drawText(s, 0, s.length(), (style.w - tw) / 2, style.h + style.textSize * 1.35f, text);
        }
    }

    private void buildClip() {
        clip.reset();
        switch (style.shape) {
            case CIRCLE: clip.addCircle(box.centerX(), box.centerY(), Math.min(box.width(), box.height()) / 2f, Path.Direction.CW); break;
            case SQUARE: clip.addRoundRect(box, 4 * dp, 4 * dp, Path.Direction.CW); break;
            case CHANNEL: clip.addRoundRect(box, box.height() * 0.22f, box.height() * 0.22f, Path.Direction.CW); break;
            default: clip.addRoundRect(box, style.radius, style.radius, Path.Direction.CW); break;
        }
    }

    static int lighten(int c, float f) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return 0xFF000000 | (Math.min(255, Math.round(r + (255 - r) * f)) << 16) | (Math.min(255, Math.round(g + (255 - g) * f)) << 8) | Math.min(255, Math.round(b + (255 - b) * f));
    }

    static int darken(int c, float f) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return 0xFF000000 | (Math.round(r * (1 - f)) << 16) | (Math.round(g * (1 - f)) << 8) | Math.round(b * (1 - f));
    }
}
