package com.namulabs.playnow;

import android.app.Presentation;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.skins.Skin;
import com.namulabs.playnow.ui.Glyphs;
import com.namulabs.playnow.ui.KeyNav;
import com.namulabs.playnow.ui.TileView;

import java.util.List;

/**
 * Content for a second display.
 * TV role: the full home (a skin in TV size) is shown there and the controller drives it.
 * Dual role (a second built-in screen, e.g. a dual-screen handheld or a foldable cover screen):
 * a touch companion with the focused item, clock, battery and section shortcuts.
 */
public final class SecondScreen extends Presentation {
    public interface Companion {
        void showSection(String id);
        void openQuickMenu();
        void openSettings();
        /** Launcher-wide controller buttons (LB/RB, Start, Select, X, Y, B). @return true if used. */
        boolean onGlobalKey(KeyEvent ev);
    }

    /** "dual" or "tv" for a display, resolving the "auto" preference. */
    public static String roleFor(Display d, String pref) {
        if (!Prefs.DISPLAY_AUTO.equals(pref)) return pref;
        int type = -1;
        try { type = (int) Display.class.getMethod("getType").invoke(d); } catch (Throwable ignored) {}
        // 1 internal, 2 external (HDMI/USB-C), 3 wifi display, 5 virtual
        if (type == 2 || type == 3) return Prefs.DISPLAY_TV;
        if (type == 1) return Prefs.DISPLAY_DUAL;
        DisplayMetrics m = new DisplayMetrics();
        d.getRealMetrics(m);
        double inches = Math.hypot(m.widthPixels / Math.max(1f, m.xdpi), m.heightPixels / Math.max(1f, m.ydpi));
        return inches < 8.0 ? Prefs.DISPLAY_DUAL : Prefs.DISPLAY_TV;
    }

    private final String role;
    private final Skin.Host host;
    private final Companion companion;
    private final boolean dark;
    private Skin skin;
    private FrameLayout root;
    // companion views
    private TileView now;
    private TextView nowTitle, nowSub, clock;
    private Palette pal;

    public SecondScreen(Context outer, Display display, String role, Skin.Host host, Companion companion, boolean dark) {
        super(outer, display);
        this.role = role;
        this.host = host;
        this.companion = companion;
        this.dark = dark;
    }

    public String role() { return role; }

    public boolean isTv() { return Prefs.DISPLAY_TV.equals(role); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(getContext());
        setCancelable(false);
        if (!isTv()) {
            // The companion is touch-only: never take the controller's key focus from the main screen
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        }
        if (isTv()) {
            skin = Skin.create(host.prefs().skin(), getContext(), host, dark);
            root.addView(skin.create(root), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            root.post(() -> skin.focusFirst());
        } else {
            pal = Palette.of(host.prefs().skin(), dark);
            root.addView(buildCompanion());
        }
        setContentView(root);
    }

    public Skin skin() { return skin; }

    /** Catalog changed. */
    public void update() {
        if (skin != null) skin.update();
    }

    public void tick() {
        if (skin != null) skin.tick();
        if (clock != null) clock.setText(android.text.format.DateFormat.format(host.prefs().clock24() ? "HH:mm" : "h:mm a", new java.util.Date()) + battery());
    }

    /** Main screen focus moved: mirror it on the companion. */
    public void focused(Tile t) {
        if (now == null || t == null) return;
        now.bind(t);
        nowTitle.setText(t.title);
        nowSub.setText(t.subtitle == null ? "" : t.subtitle);
    }

    /** Keys that reach the TV window directly (it can hold key focus on its display). */
    @Override public boolean dispatchKeyEvent(KeyEvent ev) {
        int c = ev.getKeyCode();
        if (c == KeyEvent.KEYCODE_BACK) {
            if (ev.getAction() == KeyEvent.ACTION_UP) companion.onGlobalKey(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B));
            return true;
        }
        if (companion.onGlobalKey(ev)) return true;
        if (c == KeyEvent.KEYCODE_BUTTON_A) {
            View f = root.findFocus();
            if (f != null && ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) f.performClick();
            return true;
        }
        return super.dispatchKeyEvent(ev);
    }

    /** Controller input for the TV home. */
    public boolean forwardKey(KeyEvent ev) {
        return isTv() && KeyNav.forward(root, ev);
    }

    private String battery() {
        android.os.BatteryManager bm = (android.os.BatteryManager) getContext().getSystemService(Context.BATTERY_SERVICE);
        int b = bm == null ? -1 : bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return b > 0 ? "   " + b + "%" : "";
    }

    private View buildCompanion() {
        Context c = getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(px(dp, 20), px(dp, 16), px(dp, 20), px(dp, 16));
        col.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{pal.bg2, pal.bg}));

        clock = new TextView(c);
        clock.setTextSize(28);
        clock.setTextColor(pal.text);
        clock.setTypeface(pal.title);
        col.addView(clock);

        TextView label = new TextView(c);
        label.setTextSize(12);
        label.setTextColor(pal.sub);
        label.setText(R.string.pn_companion_now);
        label.setPadding(0, px(dp, 10), 0, px(dp, 4));
        col.addView(label);

        TileView.Style st = new TileView.Style();
        st.w = px(dp, 150); st.h = px(dp, 150); st.radius = px(dp, 20); st.label = TileView.Label.NONE; st.focusScale = 1f;
        now = new TileView(c, pal, st);
        now.setFocusable(false);
        col.addView(now);
        nowTitle = new TextView(c);
        nowTitle.setTextSize(18);
        nowTitle.setTextColor(pal.text);
        nowTitle.setTypeface(pal.title);
        nowTitle.setGravity(Gravity.CENTER);
        nowTitle.setPadding(0, px(dp, 8), 0, 0);
        col.addView(nowTitle);
        nowSub = new TextView(c);
        nowSub.setTextSize(13);
        nowSub.setTextColor(pal.sub);
        nowSub.setGravity(Gravity.CENTER);
        col.addView(nowSub);

        View spacer = new View(c);
        col.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1));

        // Section shortcuts (touch)
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        List<Section> secs = host.catalog().sections();
        for (Section s : secs) {
            if (Section.SETTINGS.equals(s.id)) continue;
            row.addView(round(c, dp, s.symbol, v -> companion.showSection(s.id)));
        }
        row.addView(round(c, dp, 'N', v -> companion.openQuickMenu()));
        row.addView(round(c, dp, 'O', v -> companion.openSettings()));
        col.addView(row);
        tick();
        return col;
    }

    private View round(Context c, float dp, char glyph, View.OnClickListener l) {
        ImageView b = new ImageView(c);
        int p = px(dp, 10);
        b.setPadding(p, p, p, p);
        b.setImageDrawable(Glyphs.icon(glyph, pal.text));
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(pal.card);
        b.setBackground(d);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(dp, 46), px(dp, 46));
        lp.setMargins(px(dp, 4), 0, px(dp, 4), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private static int px(float dp, float v) { return Math.round(v * dp); }
}
