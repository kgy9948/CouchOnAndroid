package com.namulabs.playnow;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.namulabs.playnow.ui.Sfx;

import java.util.ArrayList;
import java.util.List;

/**
 * PlayNow's own option menu (the Y button / long press on a tile, and other short choices), drawn in the
 * look of the home's UI/UX instead of an Android dialog:
 * <ul>
 * <li>PlayNow: a bottom sheet with a gradient pill on the chosen item</li>
 * <li>Wave (xmb) · Big row (cross): a tall see-through column on the right, a bar beside the chosen item</li>
 * <li>Hub · Compact: a flat panel on the left with square highlights</li>
 * <li>Shelf · Channel: a row of chips along the bottom (◀ ▶ to move)</li>
 * <li>Bubble and others: a round card in the middle</li>
 * </ul>
 * Gamepad: ▲▼ (or ◀▶ for the row) move, Ⓐ picks, Ⓑ / Back closes. Touch works too.
 */
public class PickMenu {
    public interface OnPick { void pick(int which); }

    private enum Kind { SHEET, COLUMN, PANEL, ROW, CARD }

    private final Activity act;
    private final Palette pal;
    private final Kind kind;
    private float dp;
    private android.content.Context ui;   // views are made for the screen they show on (phone or TV)
    private FrameLayout overlay;
    private ViewGroup container;
    private final List<TextView> items = new ArrayList<>();
    private int sel;
    private OnPick onPick;
    /** Space under the sheet for the navigation bar, when the container draws behind it */
    public int bottomInset;

    public PickMenu(Activity act, Palette pal, String skin) {
        this.act = act;
        this.pal = pal;
        this.dp = act.getResources().getDisplayMetrics().density;
        this.ui = act;
        switch (skin == null ? "" : skin) {
            case Prefs.SKIN_PLAYNOW: kind = Kind.SHEET; break;
            case Prefs.SKIN_XMB: case Prefs.SKIN_CROSS: kind = Kind.COLUMN; break;
            case Prefs.SKIN_HUB: case Prefs.SKIN_COMPACT: kind = Kind.PANEL; break;
            case Prefs.SKIN_SHELF: case Prefs.SKIN_CHANNEL: kind = Kind.ROW; break;
            default: kind = Kind.CARD; break;
        }
    }

    public boolean showing() { return overlay != null; }

    private int px(float v) { return Math.round(v * dp); }

    public void show(ViewGroup container, String title, List<String> labels, OnPick onPick) {
        ui = container.getContext();
        dp = ui.getResources().getDisplayMetrics().density;
        if (overlay != null) dismiss(false);
        Sfx.play(Sfx.SELECT);
        this.container = container;
        this.onPick = onPick;
        items.clear();
        sel = 0;

        overlay = new FrameLayout(ui);
        overlay.setBackgroundColor(kind == Kind.COLUMN ? 0x66000000 : 0x99000000);
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> close());

        LinearLayout box = new LinearLayout(ui);
        box.setOrientation(kind == Kind.ROW ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        box.setClickable(true);   // taps on the panel itself do not close it

        TextView head = new TextView(ui);
        head.setText(title == null ? "" : title);
        head.setTextColor(pal.text);
        head.setSingleLine(true);
        head.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (pal.title != null) head.setTypeface(pal.title);

        ViewGroup list;
        LinearLayout inner = new LinearLayout(ui);
        inner.setOrientation(kind == Kind.ROW ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (kind == Kind.ROW) { HorizontalScrollView h = new HorizontalScrollView(ui); h.setHorizontalScrollBarEnabled(false); h.addView(inner); list = h; }
        else { ScrollView s = new ScrollView(ui); s.setVerticalScrollBarEnabled(false); s.addView(inner); list = s; }

        for (int i = 0; i < labels.size(); i++) {
            TextView t = new TextView(ui);
            t.setText(labels.get(i));
            t.setTextColor(pal.text);
            t.setSingleLine(kind == Kind.ROW);
            t.setGravity(Gravity.CENTER_VERTICAL | (kind == Kind.ROW || kind == Kind.CARD ? Gravity.CENTER_HORIZONTAL : Gravity.START));
            final int w = i;
            t.setOnClickListener(v -> pick(w));
            switch (kind) {
                case SHEET: t.setTextSize(18); t.setPadding(px(22), px(14), px(22), px(14)); break;
                case COLUMN: t.setTextSize(20); t.setPadding(px(26), px(13), px(20), px(13)); if (pal.title != null) t.setTypeface(pal.title); break;
                case PANEL: t.setTextSize(16); t.setPadding(px(20), px(12), px(20), px(12)); t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL)); break;
                case ROW: t.setTextSize(16); t.setPadding(px(20), px(12), px(20), px(12)); break;
                default: t.setTextSize(17); t.setPadding(px(24), px(13), px(24), px(13)); break;
            }
            LinearLayout.LayoutParams lp = kind == Kind.ROW
                    ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (kind == Kind.ROW) lp.rightMargin = px(10); else lp.bottomMargin = px(kind == Kind.PANEL ? 2 : 6);
            inner.addView(t, lp);
            items.add(t);
        }

        GradientDrawable bg = new GradientDrawable();
        FrameLayout.LayoutParams flp;
        int scrW = container.getWidth() > 0 ? container.getWidth() : ui.getResources().getDisplayMetrics().widthPixels;
        switch (kind) {
            case SHEET: {
                bg.setColor(pal.card);
                bg.setCornerRadii(new float[]{px(28), px(28), px(28), px(28), 0, 0, 0, 0});
                box.setPadding(px(18), px(16), px(18), px(20) + bottomInset);
                head.setTextSize(15); head.setTextColor(pal.sub); head.setPadding(px(22), 0, px(22), px(10));
                flp = new FrameLayout.LayoutParams(Math.min(scrW, px(640)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                break;
            }
            case COLUMN: {
                bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
                bg.setColors(new int[]{0x00000000, 0xCC000000 & 0xFF000000 | (pal.bg & 0x00FFFFFF)});
                box.setPadding(px(30), px(40), px(36), px(30));
                head.setTextSize(26); head.setPadding(px(26), 0, 0, px(18));
                flp = new FrameLayout.LayoutParams(Math.min(scrW, px(460)), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
                break;
            }
            case PANEL: {
                bg.setColor(pal.bg2 != 0 ? pal.bg2 : pal.card);
                box.setPadding(px(20), px(28), px(20), px(20));
                head.setTextSize(22); head.setAllCaps(true); head.setPadding(px(20), 0, 0, px(14));
                head.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
                flp = new FrameLayout.LayoutParams(Math.min(scrW, px(380)), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
                break;
            }
            case ROW: {
                bg.setColor(pal.card);
                bg.setCornerRadius(px(20));
                box.setPadding(px(16), px(12), px(16), px(12));
                box.setGravity(Gravity.CENTER_VERTICAL);
                head.setTextSize(15); head.setTextColor(pal.sub); head.setPadding(px(6), 0, px(18), 0);
                head.setMaxWidth(px(220));
                flp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                flp.bottomMargin = px(28); flp.leftMargin = px(24); flp.rightMargin = px(24);
                break;
            }
            default: {
                bg.setColor(pal.card);
                bg.setCornerRadius(px(32));
                box.setPadding(px(18), px(22), px(18), px(18));
                head.setTextSize(19); head.setGravity(Gravity.CENTER); head.setPadding(px(16), 0, px(16), px(14));
                flp = new FrameLayout.LayoutParams(Math.min(scrW - px(48), px(460)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
                break;
            }
        }
        box.setBackground(bg);
        if (title != null && !title.isEmpty()) box.addView(head);
        LinearLayout.LayoutParams llp = kind == Kind.ROW
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        if (kind == Kind.SHEET || kind == Kind.CARD) llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        box.addView(list, llp);
        if (kind == Kind.SHEET || kind == Kind.CARD) {
            int maxH = (int) ((container.getHeight() > 0 ? container.getHeight() : ui.getResources().getDisplayMetrics().heightPixels) * 0.8f);
            box.measure(View.MeasureSpec.makeMeasureSpec(flp.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            if (box.getMeasuredHeight() > maxH) { flp.height = maxH; list.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)); }
        }
        overlay.addView(box, flp);
        container.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        paint();

        // entrance, different per look
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(140).start();
        switch (kind) {
            case SHEET: case ROW: box.setTranslationY(px(60)); box.animate().translationY(0).setDuration(200).start(); break;
            case COLUMN: box.setTranslationX(px(80)); box.animate().translationX(0).setDuration(200).start(); break;
            case PANEL: box.setTranslationX(-px(80)); box.animate().translationX(0).setDuration(180).start(); break;
            default: box.setScaleX(0.9f); box.setScaleY(0.9f); box.animate().scaleX(1f).scaleY(1f).setDuration(180).start(); break;
        }
    }

    /** Draw the chosen item in this look's style */
    private void paint() {
        for (int i = 0; i < items.size(); i++) {
            TextView t = items.get(i);
            boolean on = i == sel;
            GradientDrawable d = new GradientDrawable();
            switch (kind) {
                case SHEET:
                    if (on) { d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT); d.setColors(new int[]{pal.accent, pal.accent2}); }
                    else d.setColor(0x00000000);
                    d.setCornerRadius(px(24));
                    t.setTextColor(on ? 0xFFFFFFFF : pal.text);
                    break;
                case COLUMN:
                    // a thin bar on the left of the chosen item; the text brightens and grows a little
                    d.setColor(0x00000000);
                    t.setTextColor(on ? pal.text : pal.sub);
                    t.setScaleX(on ? 1.06f : 1f); t.setScaleY(on ? 1.06f : 1f);
                    t.setPivotX(0);
                    t.setBackground(on ? bar() : null);
                    continue;
                case PANEL:
                    d.setColor(on ? pal.accent : 0x00000000);
                    t.setTextColor(on ? 0xFFFFFFFF : pal.text);
                    break;
                case ROW:
                    d.setCornerRadius(px(999));
                    if (on) d.setColor(pal.accent); else { d.setColor(0x00000000); d.setStroke(px(1), pal.line != 0 ? pal.line : pal.sub); }
                    t.setTextColor(on ? 0xFFFFFFFF : pal.text);
                    break;
                default:
                    d.setCornerRadius(px(999));
                    d.setColor(on ? pal.accent : (pal.card2 != 0 ? pal.card2 : 0x14FFFFFF));
                    t.setTextColor(on ? 0xFFFFFFFF : pal.text);
                    break;
            }
            t.setBackground(d);
        }
        if (sel >= 0 && sel < items.size()) {
            TextView t = items.get(sel);
            t.post(() -> t.requestRectangleOnScreen(new android.graphics.Rect(0, 0, t.getWidth(), t.getHeight()), false));
        }
    }

    private android.graphics.drawable.Drawable bar() {
        GradientDrawable b = new GradientDrawable();
        b.setColor(pal.accent);
        b.setCornerRadius(px(2));
        android.graphics.drawable.LayerDrawable l = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{b});
        l.setLayerSize(0, px(4), px(26));
        l.setLayerGravity(0, Gravity.START | Gravity.CENTER_VERTICAL);
        return l;
    }

    private void pick(int w) {
        Sfx.play(Sfx.SELECT);
        OnPick p = onPick;
        dismiss(true);
        if (p != null) p.pick(w);
    }

    public void close() { Sfx.play(Sfx.BACK); dismiss(true); }

    private void dismiss(boolean animate) {
        if (overlay == null) return;
        View o = overlay;
        ViewGroup c = container;
        overlay = null;
        onPick = null;
        if (animate) o.animate().alpha(0f).setDuration(110).withEndAction(() -> c.removeView(o)).start();
        else c.removeView(o);
    }

    /** Gamepad / keyboard while open; returns true when the key was used (all keys are, while open). */
    public boolean onKey(KeyEvent ev) {
        if (overlay == null) return false;
        int c = ev.getKeyCode();
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && ev.getRepeatCount() == 0;
        boolean row = kind == Kind.ROW;
        switch (c) {
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_ESCAPE:
                if (ev.getAction() == KeyEvent.ACTION_UP) close();
                return true;
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (first) pick(sel);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (down && !row) move(-1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down && !row) move(1); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down && row) move(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down && row) move(1); return true;
            case KeyEvent.KEYCODE_BUTTON_Y: if (first) close(); return true;   // Y again closes, like it opened
            default: return true;
        }
    }

    private void move(int d) {
        int n = Math.max(0, Math.min(items.size() - 1, sel + d));
        if (n == sel) return;
        sel = n;
        Sfx.play(Sfx.MOVE);
        paint();
    }
}
