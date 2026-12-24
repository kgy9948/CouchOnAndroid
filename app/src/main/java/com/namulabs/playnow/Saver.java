package com.namulabs.playnow;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import java.util.Calendar;
import java.util.Locale;

/**
 * Screen saver for the home (Settings › Screen saver): after the chosen idle time the home turns into a
 * clock. Styles: PlayNow (logo, time, date), analog clock, digital clock, standby (clock + month), bouncing logo.
 * Everything drifts slowly so nothing stays on one spot (burn-in). Any touch or button wakes it; that input is
 * used only to wake. Optional: dim the screen while it shows.
 */
public class Saver extends View {
    public static final String[] STYLES = {"playnow", "analog", "digital", "standby", "bounce"};

    private final Prefs prefs;
    private final String style;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable logo;
    private final float dp;
    private final long started = System.currentTimeMillis();
    private float bx = 0.3f, by = 0.4f, vx = 0.0011f, vy = 0.0008f;
    private int hue;
    private Runnable onEnd;
    private Activity act;
    private float oldBright = -2f;

    private Saver(Activity a, Prefs prefs, String style) {
        super(a);
        this.act = a;
        this.prefs = prefs;
        this.style = style;
        this.dp = a.getResources().getDisplayMetrics().density;
        Drawable d = null;
        try { d = a.getPackageManager().getApplicationIcon(a.getPackageName()); } catch (Exception ignored) { }
        logo = d;
        setBackgroundColor(Color.BLACK);
        setFocusable(true);
        setClickable(true);
    }

    /** Show over the whole activity; onEnd runs when it wakes. */
    public static Saver show(Activity a, Prefs prefs, String style, Runnable onEnd) {
        Saver s = new Saver(a, prefs, style);
        s.onEnd = onEnd;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        decor.addView(s, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        s.setAlpha(0f);
        s.animate().alpha(1f).setDuration(600).start();
        s.requestFocus();
        if (prefs.saverDim()) {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            s.oldBright = lp.screenBrightness;
            lp.screenBrightness = 0.03f;
            a.getWindow().setAttributes(lp);
        }
        return s;
    }

    public boolean showing() { return getParent() != null; }

    /** Wake: remove, put the brightness back, run onEnd. */
    public void wake() {
        if (getParent() == null) return;
        if (oldBright != -2f) {
            WindowManager.LayoutParams lp = act.getWindow().getAttributes();
            lp.screenBrightness = oldBright;
            act.getWindow().setAttributes(lp);
            oldBright = -2f;
        }
        ((ViewGroup) getParent()).removeView(this);
        if (onEnd != null) onEnd.run();
    }

    /** Minutes the saver has been showing */
    public long shownMinutes() { return (System.currentTimeMillis() - started) / 60000L; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) wake();
        return true;
    }

    /** Any key wakes; the key itself does nothing else. */
    public boolean onKey(KeyEvent ev) {
        if (getParent() == null) return false;
        if (ev.getAction() == KeyEvent.ACTION_UP) wake();
        return true;
    }

    private String time() {
        return android.text.format.DateFormat.format(prefs.clock24() ? "HH:mm" : "h:mm", new java.util.Date()).toString();
    }

    private String date() {
        String skel = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMMdEEEE");
        return android.text.format.DateFormat.format(skel, new java.util.Date()).toString();
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        // slow drift: the whole content moves a little over minutes
        double t = (System.currentTimeMillis() - started) / 1000.0;
        float dx = (float) (Math.sin(t / 47.0) * w * 0.06), dy = (float) (Math.cos(t / 61.0) * h * 0.06);
        switch (style) {
            case "analog": analog(c, w / 2f + dx, h / 2f + dy, Math.min(w, h) * 0.36f); break;
            case "digital": digital(c, w / 2f + dx, h / 2f + dy, Math.min(w, h)); break;
            case "standby": standby(c, w, h, dx, dy); break;
            case "bounce": bounce(c, w, h); postInvalidateOnAnimation(); return;
            default: playnow(c, w / 2f + dx, h / 2f + dy, Math.min(w, h)); break;
        }
        postInvalidateDelayed(1000 - (System.currentTimeMillis() % 1000));
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Typeface tf) {
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size);
        p.setColor(color);
        p.setTypeface(tf);
        c.drawText(s, x, y, p);
    }

    private void playnow(Canvas c, float cx, float cy, int m) {
        float ls = m * 0.16f;
        if (logo != null) { logo.setBounds((int) (cx - ls / 2), (int) (cy - ls * 1.55f), (int) (cx + ls / 2), (int) (cy - ls * 0.55f)); logo.draw(c); }
        text(c, time(), cx, cy + m * 0.12f, m * 0.2f, Color.WHITE, Typeface.create("sans-serif-light", Typeface.NORMAL));
        text(c, date(), cx, cy + m * 0.22f, m * 0.05f, 0xFFAAAAAA, Typeface.DEFAULT);
    }

    private void digital(Canvas c, float cx, float cy, int m) {
        Calendar k = Calendar.getInstance();
        text(c, time(), cx, cy + m * 0.08f, m * 0.3f, Color.WHITE, Typeface.create("sans-serif-thin", Typeface.NORMAL));
        text(c, String.format(Locale.US, "%02d", k.get(Calendar.SECOND)), cx, cy + m * 0.2f, m * 0.05f, 0xFF888888, Typeface.MONOSPACE);
        text(c, date(), cx, cy + m * 0.3f, m * 0.045f, 0xFFAAAAAA, Typeface.DEFAULT);
    }

    private void analog(Canvas c, float cx, float cy, float r) {
        Calendar k = Calendar.getInstance();
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0x55FFFFFF);
        p.setStrokeWidth(2 * dp);
        c.drawCircle(cx, cy, r, p);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            float in = i % 3 == 0 ? r * 0.82f : r * 0.9f;
            p.setStrokeWidth((i % 3 == 0 ? 4 : 2) * dp);
            p.setColor(i % 3 == 0 ? 0xCCFFFFFF : 0x77FFFFFF);
            c.drawLine(cx + (float) Math.sin(a) * in, cy - (float) Math.cos(a) * in, cx + (float) Math.sin(a) * r * 0.97f, cy - (float) Math.cos(a) * r * 0.97f, p);
        }
        float sec = k.get(Calendar.SECOND), min = k.get(Calendar.MINUTE) + sec / 60f, hr = k.get(Calendar.HOUR) + min / 60f;
        hand(c, cx, cy, hr / 12f, r * 0.5f, 7 * dp, Color.WHITE);
        hand(c, cx, cy, min / 60f, r * 0.75f, 4 * dp, Color.WHITE);
        hand(c, cx, cy, sec / 60f, r * 0.85f, 2 * dp, 0xFFE06DAF);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFE06DAF);
        c.drawCircle(cx, cy, 6 * dp, p);
        text(c, date(), cx, cy + r + 40 * dp, 18 * dp, 0xFFAAAAAA, Typeface.DEFAULT);
    }

    private void hand(Canvas c, float cx, float cy, float frac, float len, float width, int color) {
        double a = Math.PI * 2 * frac;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawLine(cx, cy, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
    }

    private void standby(Canvas c, int w, int h, float dx, float dy) {
        boolean wide = w > h;
        float m = Math.min(w, h);
        float lx = wide ? w * 0.3f : w / 2f, ly = wide ? h / 2f : h * 0.3f;
        text(c, time(), lx + dx, ly + dy + m * 0.07f, m * 0.22f, Color.WHITE, Typeface.create("sans-serif-light", Typeface.NORMAL));
        text(c, date(), lx + dx, ly + dy + m * 0.17f, m * 0.045f, 0xFFAAAAAA, Typeface.DEFAULT);
        // month calendar
        Calendar k = Calendar.getInstance();
        int today = k.get(Calendar.DAY_OF_MONTH);
        k.set(Calendar.DAY_OF_MONTH, 1);
        int first = (k.get(Calendar.DAY_OF_WEEK) - k.getFirstDayOfWeek() + 7) % 7;
        int days = k.getActualMaximum(Calendar.DAY_OF_MONTH);
        float cw = m * 0.065f, ch = m * 0.07f;
        float ox = (wide ? w * 0.72f : w / 2f) - cw * 3.5f + dx, oy = (wide ? h / 2f - ch * 3.2f : h * 0.62f) + dy;
        text(c, new java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMM"), Locale.getDefault()).format(k.getTime()),
                ox + cw * 3.5f, oy - ch * 0.9f, m * 0.042f, Color.WHITE, Typeface.DEFAULT_BOLD);
        String[] wd = new java.text.DateFormatSymbols().getShortWeekdays();
        for (int i = 0; i < 7; i++) {
            int d = (k.getFirstDayOfWeek() - 1 + i) % 7 + 1;
            text(c, wd[d].substring(0, Math.min(2, wd[d].length())), ox + cw * (i + 0.5f), oy, m * 0.03f, 0xFF888888, Typeface.DEFAULT);
        }
        for (int d = 1; d <= days; d++) {
            int idx = first + d - 1;
            float x = ox + cw * (idx % 7 + 0.5f), y = oy + ch * (idx / 7 + 1);
            if (d == today) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFE06DAF);
                c.drawCircle(x, y - m * 0.012f, cw * 0.42f, p);
            }
            text(c, String.valueOf(d), x, y, m * 0.032f, d == today ? Color.WHITE : 0xFFCCCCCC, Typeface.DEFAULT);
        }
    }

    private void bounce(Canvas c, int w, int h) {
        float s = Math.min(w, h) * 0.18f;
        bx += vx; by += vy;
        float fx = s / w, fy = s / h;
        if (bx < 0 || bx > 1 - fx) { vx = -vx; bx = Math.max(0, Math.min(1 - fx, bx)); hue = (hue + 67) % 360; }
        if (by < 0 || by > 1 - fy - 0.08f) { vy = -vy; by = Math.max(0, Math.min(1 - fy - 0.08f, by)); hue = (hue + 67) % 360; }
        float x = bx * w, y = by * h;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.HSVToColor(new float[]{hue, 0.6f, 0.9f}));
        c.drawRoundRect(new RectF(x, y, x + s, y + s), s * 0.25f, s * 0.25f, p);
        if (logo != null) { int in = (int) (s * 0.12f); logo.setBounds((int) x + in, (int) y + in, (int) (x + s) - in, (int) (y + s) - in); logo.draw(c); }
        text(c, time(), x + s / 2, y + s + s * 0.32f, s * 0.26f, Color.WHITE, Typeface.DEFAULT);
    }

    /** Label for a style */
    public static String label(Context c, String style) {
        switch (style) {
            case "analog": return c.getString(com.limelight.R.string.pn_saver_analog);
            case "digital": return c.getString(com.limelight.R.string.pn_saver_digital);
            case "standby": return c.getString(com.limelight.R.string.pn_saver_standby);
            case "bounce": return c.getString(com.limelight.R.string.pn_saver_bounce);
            default: return "CouchOn";
        }
    }
}
