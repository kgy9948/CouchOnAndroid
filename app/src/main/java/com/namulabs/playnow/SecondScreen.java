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
    private android.app.Activity owner;
    /** The activity that handles controller input (remaps, quick menu, stick → d-pad). */
    public void owner(android.app.Activity a) { owner = a; }
    private final Skin.Host host;
    private final Companion companion;
    private final boolean dark;
    private Skin skin;
    private FrameLayout root;
    private FrameLayout menuLayer;
    /** Whole-screen layer for PlayNow's menus shown on this screen (TV mode) */
    public ViewGroup overlayHost() { return menuLayer; }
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
        Prefs p = host.prefs();
        Context ctx = scaled(getContext(), p.display2Scale());
        FrameLayout outer = new FrameLayout(getContext());
        menuLayer = outer;
        outer.setBackgroundColor(0xFF000000);
        root = new FrameLayout(ctx);
        setCancelable(false);
        if (!isTv()) {
            // The companion is touch-only: never take the controller's key focus from the main screen
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        }
        if (p.display2Awake()) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (isTv()) {
            skin = Skin.create(p.skin(), ctx, host, dark);
            root.addView(skin.build(root), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            // A tap on the phone (touch pad) switches the system to touch mode, which would drop the TV's focus:
            // keep it, so the controller and the touch pad always move from where you are
            root.getViewTreeObserver().addOnGlobalLayoutListener(() -> KeyNav.keepFocusInTouchMode(root));
            root.post(() -> { KeyNav.keepFocusInTouchMode(root); skin.focusFirst(); });
        } else if (!"blank".equals(p.display2Companion())) {
            pal = Palette.of(p.skin(), dark);
            root.addView(buildCompanion(ctx));
        }
        // Content width (centered) and a safe margin for TVs that cut the edges
        DisplayMetrics m = new DisplayMetrics();
        getDisplay().getRealMetrics(m);
        int mx = Math.round(m.widthPixels * p.display2Margin() / 100f), my = Math.round(m.heightPixels * p.display2Margin() / 100f);
        int w = Math.round((m.widthPixels - 2 * mx) * Math.max(40, Math.min(100, p.display2Width())) / 100f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        lp.setMargins(0, my, 0, my);
        outer.addView(root, lp);
        if (p.display2Dim() > 0) {
            View dim = new View(getContext());
            dim.setBackgroundColor(Math.round(255 * Math.min(80, p.display2Dim()) / 100f) << 24);
            dim.setClickable(false);
            dim.setFocusable(false);
            outer.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        setContentView(outer);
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

    /**
     * A context whose density follows the chosen UI scale. Auto: a large monitor that reports a low density
     * (so the layout would be very wide) gets a TV-sized layout of about 540 dp on its short side.
     */
    private static Context scaled(Context base, int pct) {
        android.content.res.Configuration cfg = new android.content.res.Configuration(base.getResources().getConfiguration());
        int dpi = cfg.densityDpi;
        float k;
        if (pct > 0) k = pct / 100f;
        else k = Math.max(1f, Math.min(3f, cfg.smallestScreenWidthDp / 540f));
        if (Math.abs(k - 1f) < 0.01f) return base;
        cfg.densityDpi = Math.round(dpi * k);
        float r = dpi / (float) cfg.densityDpi;
        cfg.screenWidthDp = Math.round(cfg.screenWidthDp * r);
        cfg.screenHeightDp = Math.round(cfg.screenHeightDp * r);
        cfg.smallestScreenWidthDp = Math.round(cfg.smallestScreenWidthDp * r);
        return new android.view.ContextThemeWrapper(base.createConfigurationContext(cfg), android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
    }

    /** Keys that reach the TV window directly (it takes key focus once it is touched or shown). */
    @Override public boolean dispatchKeyEvent(KeyEvent ev) {
        int c = ev.getKeyCode();
        // Controller and d-pad: the launcher handles them as if its own window had focus (remaps, quick menu,
        // global buttons), then forwards navigation back here — so the pad works whichever window has focus.
        if (isTv() && owner != null && c != KeyEvent.KEYCODE_BACK && (KeyEvent.isGamepadButton(c) || (c >= KeyEvent.KEYCODE_DPAD_UP && c <= KeyEvent.KEYCODE_DPAD_CENTER) || c == KeyEvent.KEYCODE_ENTER))
            return owner.dispatchKeyEvent(ev);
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

    private View buildCompanion(Context c) {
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
