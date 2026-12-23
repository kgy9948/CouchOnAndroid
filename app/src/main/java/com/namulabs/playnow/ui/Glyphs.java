package com.namulabs.playnow.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.core.graphics.PathParser;

/** Original line icons drawn from 24×24 path data (no third-party icon sets). */
public final class Glyphs {
    private Glyphs() {}

    public static String path(char key) {
        switch (key) {
            case 'H': return "M4,11L12,4L20,11M6,9.5V20H18V9.5M10,20V14H14V20";                       // home
            case 'G': return "M7,8H17C19.5,8 21,10 21,13.5C21,17 19,18 17.5,16.5L15.5,14.5H8.5L6.5,16.5C5,18 3,17 3,13.5C3,10 4.5,8 7,8ZM7,11V14M5.5,12.5H8.5M16,11.5H16.01M18,13.5H18.01"; // gamepad
            case 'S': return "M3,5H21V16H3ZM8,20H16M12,16V20M10,8.5L14.5,10.5L10,12.5Z";                 // stream (monitor + play)
            case 'A': return "M4,4H10V10H4ZM14,4H20V10H14ZM4,14H10V20H4ZM14,14H20V20H14Z";               // apps
            case 'R': return "M6,3H15L18,6V21H6ZM9,7H15M9,10H15M10,14H14V18H10Z";                        // cartridge
            case 'C': return "M12,3.5L14.6,8.8L20.4,9.6L16.2,13.7L17.2,19.5L12,16.8L6.8,19.5L7.8,13.7L3.6,9.6L9.4,8.8Z"; // star
            case 'O': return "M12,8.5A3.5,3.5 0 1,0 12,15.5A3.5,3.5 0 1,0 12,8.5ZM12,2.5V5.5M12,18.5V21.5M2.5,12H5.5M18.5,12H21.5M5.3,5.3L7.4,7.4M16.6,16.6L18.7,18.7M5.3,18.7L7.4,16.6M16.6,7.4L18.7,5.3"; // gear-ish sun
            case 'W': return "M2.5,9A14,14 0 0,1 21.5,9M5.5,12.5A9.5,9.5 0 0,1 18.5,12.5M8.5,16A5,5 0 0,1 15.5,16M12,19.5H12.01"; // wifi
            case 'B': return "M7,7L17,16.5L12,21V3L17,7.5L7,17";                                            // bluetooth
            case 'D': return "M12,7A5,5 0 1,0 12,17A5,5 0 1,0 12,7ZM12,2V4M12,20V22M2,12H4M20,12H22";     // display / brightness
            case 'V': return "M3,6H15V18H3ZM15,10L21,7V17L15,14";                                          // video
            case 'P': return "M3,8H18V16H3ZM18,10.5H21V13.5H18M6,11V13M9,11V13";                           // battery
            case 'N': return "M6,10A6,6 0 0,1 18,10V15L20,17H4L6,15ZM10,20H14";                            // bell
            case 'M': return "M3,4H21V15H3ZM7,20H17M12,15V20";                                             // monitor / PC
            case 'F': return "M3,6H9L11,8H21V19H3Z";                                                       // folder
            case 'K': return "M5,4L19,12L5,20Z";                                                           // play
            case 'X': return "M6,6L18,18M18,6L6,18";                                                       // close
            case 'Q': return "M12,3V12M6.5,6.5A8,8 0 1,0 17.5,6.5";                                        // power
            case 'L': return "M11,4H6V20H18V13M14,4H20V10M20,4L11,13";                                     // external link
            case '+': return "M12,5V19M5,12H19";
            case '.': return "M5.5,12H5.51M12,12H12.01M18.5,12H18.51";                                      // more
            case '<': return "M15,5L8,12L15,19";                                                           // back
            case 'T': return "M4,7.5H13M17.5,7.5H20M13,7.5A2.2,2.2 0 1,0 17.4,7.5A2.2,2.2 0 1,0 13,7.5M4,16.5H6.5M11,16.5H20M6.5,16.5A2.2,2.2 0 1,0 10.9,16.5A2.2,2.2 0 1,0 6.5,16.5"; // sliders
            default: return null;
        }
    }

    /** Line icon drawable; falls back to a filled circle when the key has no path. */
    public static Drawable icon(char key, int color) {
        return new GlyphDrawable(path(key), color);
    }

    public static final class GlyphDrawable extends Drawable {
        private final Path src;
        private final Path scaled = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix m = new Matrix();

        GlyphDrawable(String data, int color) {
            Path p = null;
            try { if (data != null) p = PathParser.createPathFromPathData(data); } catch (Exception ignored) {}
            src = p;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        public void setColor(int c) { paint.setColor(c); invalidateSelf(); }

        @Override protected void onBoundsChange(@NonNull Rect b) {
            if (src == null) return;
            float s = Math.min(b.width(), b.height()) / 24f;
            m.setScale(s, s);
            m.postTranslate(b.left + (b.width() - 24 * s) / 2f, b.top + (b.height() - 24 * s) / 2f);
            src.transform(m, scaled);
            paint.setStrokeWidth(Math.max(1.5f, 1.8f * s));
        }

        @Override public void draw(@NonNull Canvas c) {
            if (src == null) {
                Rect b = getBounds();
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(b.exactCenterX(), b.exactCenterY(), Math.min(b.width(), b.height()) / 5f, paint);
                paint.setStyle(Paint.Style.STROKE);
                return;
            }
            c.drawPath(scaled, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
