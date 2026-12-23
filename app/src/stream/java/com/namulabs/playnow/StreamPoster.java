package com.namulabs.playnow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import com.limelight.R;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.ui.Art;
import com.namulabs.playnow.ui.Glyphs;
import com.namulabs.playnow.ui.Sfx;

/** One app or game of a PC: box art (3:4) with its name under it. */
final class StreamPoster extends View {
    private final Palette pal;
    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG), chip = new TextPaint(Paint.ANTI_ALIAS_FLAG), big = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF(), r = new RectF();
    private final Matrix m = new Matrix();
    private final Drawable desktop;
    private Tile tile;
    private Bitmap shaded;
    private BitmapShader shader;

    StreamPoster(Context c, Palette pal) {
        super(c);
        this.pal = pal;
        dp = c.getResources().getDisplayMetrics().density;
        float sp = c.getResources().getDisplayMetrics().scaledDensity;
        label.setColor(pal.text); label.setTextSize(14 * sp); label.setTypeface(pal.body);
        chip.setColor(Color.WHITE); chip.setTextSize(11 * sp); chip.setTypeface(pal.title);
        big.setColor(Color.WHITE); big.setTypeface(pal.title); big.setTextAlign(Paint.Align.CENTER);
        ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(3 * dp); ring.setColor(pal.focus);
        desktop = Glyphs.icon('M', Color.WHITE);
        setFocusable(true);
        setClickable(true);
        setLongClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        setOnFocusChangeListener((v, has) -> {
            animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f).setDuration(com.namulabs.playnow.ui.Motion.on() ? 120 : 0).start();
            setZ(has ? 6 * dp : 0);
            if (has) Sfx.play(Sfx.MOVE);
            invalidate();
        });
    }

    void bind(Tile t) {
        tile = t;
        setContentDescription(t.title + (t.running ? ", " + getContext().getString(R.string.st_running_badge) : ""));
        Art.load(getContext(), t, this::invalidate);
        invalidate();
    }

    Tile tile() { return tile; }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        setMeasuredDimension(w, Math.round((w - 6 * dp) * 4f / 3f + 6 * dp + label.getFontSpacing() + 14 * dp));
    }

    @Override protected void onDraw(Canvas c) {
        if (tile == null) return;
        float pad = 3 * dp, rad = 14 * dp;
        box.set(pad, pad, getWidth() - pad, pad + (getWidth() - 2 * pad) * 4f / 3f);
        Bitmap art = tile.art;
        if (art != null) {
            if (art != shaded) { shaded = art; shader = new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); }
            float s = Math.max(box.width() / art.getWidth(), box.height() / art.getHeight());
            m.setScale(s, s);
            m.postTranslate(box.centerX() - art.getWidth() * s / 2f, box.centerY() - art.getHeight() * s / 2f);
            shader.setLocalMatrix(m);
            fill.setColor(Color.BLACK);
            fill.setShader(shader);
            c.drawRoundRect(box, rad, rad, fill);
        } else {
            boolean desk = "desktop".equalsIgnoreCase(tile.title);
            int a = desk ? 0xFFE84A9A : mix(tile.color, 0xFF20222C, 0.35f), b = desk ? 0xFF7B3DD0 : mix(tile.color, 0xFF20222C, 0.72f);
            fill.setColor(Color.BLACK);
            fill.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, a, b, Shader.TileMode.CLAMP));
            c.drawRoundRect(box, rad, rad, fill);
            if (desk) {
                int half = Math.round(box.width() * 0.22f);
                desktop.setBounds((int) box.centerX() - half, (int) box.centerY() - half, (int) box.centerX() + half, (int) box.centerY() + half);
                desktop.draw(c);
            } else {
                big.setTextSize(box.width() * 0.42f);
                c.drawText(String.valueOf(tile.glyph), box.centerX(), box.centerY() - (big.ascent() + big.descent()) / 2f, big);
            }
        }
        fill.setShader(null);
        if (tile.running) {
            String s = getContext().getString(R.string.st_running_badge);
            float w = chip.measureText(s) + 16 * dp, h = chip.getFontSpacing() + 8 * dp;
            r.set(box.left + 8 * dp, box.top + 8 * dp, box.left + 8 * dp + w, box.top + 8 * dp + h);
            fill.setColor(0xFFC8327F);
            c.drawRoundRect(r, h / 2, h / 2, fill);
            c.drawText(s, r.left + 8 * dp, r.centerY() - (chip.ascent() + chip.descent()) / 2f, chip);
        }
        if (isFocused() || isPressed()) c.drawRoundRect(box, rad, rad, ring);
        CharSequence t = TextUtils.ellipsize(tile.title, label, box.width() - 4 * dp, TextUtils.TruncateAt.END);
        c.drawText(t, 0, t.length(), box.left + 2 * dp, box.bottom + 8 * dp - label.ascent(), label);
    }

    @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }

    private static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) * (1 - t) + Color.red(b) * t), Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }
}
