package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.limelight.R;
import com.namulabs.playnow.ui.Glyphs;
import com.namulabs.playnow.ui.Sfx;

/** Small building blocks of PlayNow Stream's own screens: buttons with a clear focus ring, labels, a grid. */
final class StreamUi {
    static final int PRIMARY = 0, TONAL = 1, PLAIN = 2;

    private StreamUi() {}

    static int px(Context c, float dp) { return Math.round(dp * c.getResources().getDisplayMetrics().density); }

    static TextView text(Context c, Palette pal, float sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(pal.body);
        t.setIncludeFontPadding(false);
        return t;
    }

    static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(c, radiusDp));
        return d;
    }

    /** A text button. {@link #look} changes its style later without making a new view. */
    static TextView button(Context c, Palette pal, String label, int style, View.OnClickListener click) {
        TextView b = text(c, pal, 15, pal.text);
        b.setTypeface(pal.title);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(px(c, 16), 0, px(c, 16), 0);
        b.setMinHeight(px(c, 48));
        b.setText(label);
        look(b, pal, style);
        press(b, pal, 14, click);
        return b;
    }

    /** For buttons with a fixed share of the width: large system fonts shrink a little instead of cutting the word off. */
    static TextView fit(TextView b) {
        if (Build.VERSION.SDK_INT >= 26) b.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        b.setPadding(px(b.getContext(), 8), 0, px(b.getContext(), 8), 0);
        return b;
    }

    static void look(TextView b, Palette pal, int style) {
        Context c = b.getContext();
        GradientDrawable d = round(c, style == PRIMARY ? pal.accent : style == TONAL ? pal.card2 : 0, 14);
        if (style == PRIMARY) { d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT); d.setColors(new int[]{0xFFDB3C8C, 0xFFB92F93}); }
        b.setTextColor(style == PRIMARY ? Color.WHITE : pal.text);
        b.setBackground(ripple(c, pal, d, 14));
        b.setTag(R.id.st_plain_background, null);
        if (b.isFocused()) focusRing(b, pal, 14, true);
    }

    static Drawable ripple(Context c, Palette pal, Drawable content, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(Palette.alpha(pal.text, 0.16f)), content, round(c, Color.WHITE, radius));
    }

    static ImageView icon(Context c, Palette pal, char glyph, int color, float sizeDp) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(Glyphs.icon(glyph, color));
        v.setLayoutParams(new ViewGroup.LayoutParams(px(c, sizeDp), px(c, sizeDp)));
        return v;
    }

    static ImageView iconButton(Context c, Palette pal, char glyph, String description, boolean tonal, View.OnClickListener click) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(Glyphs.icon(glyph, pal.text));
        int p = px(c, 13);
        v.setPadding(p, p, p, p);
        v.setContentDescription(description);
        v.setBackground(ripple(c, pal, round(c, tonal ? pal.card2 : 0, 14), 14));
        if (Build.VERSION.SDK_INT >= 26) v.setTooltipText(description);
        press(v, pal, 14, click);
        return v;
    }

    /** Focusable + clickable with sound and a focus ring drawn on top, so every control looks the same with a controller. */
    static void press(View v, Palette pal, float radius, View.OnClickListener click) {
        Context c = v.getContext();
        v.setFocusable(true);
        v.setClickable(true);
        if (Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
        v.setOnFocusChangeListener((x, has) -> {
            focusRing(x, pal, radius, has);
            if (has) Sfx.play(Sfx.MOVE);
        });
        v.setOnClickListener(x -> { Sfx.play(Sfx.SELECT); click.onClick(x); });
    }

    /** The ring is a layer over the background (a foreground is not drawn on single-line text views). */
    private static void focusRing(View v, Palette pal, float radius, boolean on) {
        Drawable plain = (Drawable) v.getTag(R.id.st_plain_background);
        if (on && plain == null && v.getBackground() != null) {
            GradientDrawable ring = round(v.getContext(), 0, radius);
            ring.setStroke(px(v.getContext(), 2.5f), pal.focus);
            v.setTag(R.id.st_plain_background, v.getBackground());
            v.setBackground(new LayerDrawable(new Drawable[]{v.getBackground(), ring}));
        } else if (!on && plain != null) {
            v.setTag(R.id.st_plain_background, null);
            v.setBackground(plain);
        }
    }

    /** Update text only when it changed: no needless layout while the PC list refreshes. */
    static void set(TextView t, String s) {
        if (!TextUtils.equals(t.getText(), s)) t.setText(s);
    }

    static void show(View v, boolean on) {
        int w = on ? View.VISIBLE : View.GONE;
        if (v.getVisibility() != w) v.setVisibility(w);
    }

    /** Dialog in the screen's own light or dark look. */
    static AlertDialog.Builder dialog(Activity a) { return new AlertDialog.Builder(a); }

    /** A column that never gets wider than {@code maxDp}. */
    static final class Narrow extends android.widget.LinearLayout {
        private final int max;
        Narrow(Context c, float maxDp) { super(c); max = px(c, maxDp); setOrientation(VERTICAL); }
        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws);
            super.onMeasure(w > max ? MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY) : ws, hs);
        }
    }

    /** Equal columns, as many as fit; rows as tall as their tallest child. */
    static final class Grid extends ViewGroup {
        private final int minCol, gap;
        private int cols = 1;

        Grid(Context c, float minColDp, float gapDp) {
            super(c);
            minCol = px(c, minColDp);
            gap = px(c, gapDp);
        }

        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws);
            cols = Math.max(1, (w + gap) / (minCol + gap));
            int cw = (w - gap * (cols - 1)) / cols, y = 0, row = 0, i = 0;
            for (int k = 0; k < getChildCount(); k++) {
                View v = getChildAt(k);
                if (v.getVisibility() == GONE) continue;
                v.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (i > 0 && i % cols == 0) { y += row + gap; row = 0; }
                row = Math.max(row, v.getMeasuredHeight());
                i++;
            }
            // cards of one row share their height
            for (int k = 0, n = 0, start = 0; k <= getChildCount(); k++) {
                boolean end = k == getChildCount();
                if (!end && getChildAt(k).getVisibility() == GONE) continue;
                if (n > 0 && (end || n % cols == 0)) {
                    int h = 0;
                    for (int j = start; j < k; j++) if (getChildAt(j).getVisibility() != GONE) h = Math.max(h, getChildAt(j).getMeasuredHeight());
                    for (int j = start; j < k; j++) {
                        View v = getChildAt(j);
                        if (v.getVisibility() != GONE && v.getMeasuredHeight() != h)
                            v.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
                    }
                    start = k;
                }
                n++;
            }
            setMeasuredDimension(w, y + row);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int cw = (r - l - gap * (cols - 1)) / cols, y = 0, row = 0, i = 0;
            for (int k = 0; k < getChildCount(); k++) {
                View v = getChildAt(k);
                if (v.getVisibility() == GONE) continue;
                if (i > 0 && i % cols == 0) { y += row + gap; row = 0; }
                int x = (i % cols) * (cw + gap);
                if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) x = r - l - cw - x;
                v.layout(x, y, x + cw, y + v.getMeasuredHeight());
                row = Math.max(row, v.getMeasuredHeight());
                i++;
            }
        }
    }
}
