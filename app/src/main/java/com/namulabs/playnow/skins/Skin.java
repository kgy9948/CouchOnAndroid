package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.Typeface;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.limelight.R;
import com.namulabs.playnow.Palette;
import com.namulabs.playnow.Prefs;
import com.namulabs.playnow.data.Catalog;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.ui.TileAdapter;
import com.namulabs.playnow.ui.TileView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * A home-screen layout. Each skin is an original design inspired by a console home layout,
 * built from code (no console assets, logos, fonts or sounds).
 */
public abstract class Skin implements TileAdapter.Callbacks {
    /** What the launcher activity offers a skin. */
    public interface Host {
        Catalog catalog();
        Prefs prefs();
        void open(Tile t);
        void menu(Tile t);
        void focused(Tile t);
        void openSettings();
        void openQuickMenu();
        boolean wide();       // large screen / unfolded foldable
        boolean tvMode();     // this skin instance renders on a TV
    }

    protected final Context ctx;
    protected final Host host;
    protected final Palette pal;
    protected final float dp;
    protected Tile focusedTile;
    protected String sectionId = Section.HOME;

    protected Skin(Context ctx, Host host, Palette pal) {
        this.ctx = ctx;
        this.host = host;
        this.pal = pal;
        this.dp = ctx.getResources().getDisplayMetrics().density;
    }

    public static Skin create(String id, Context c, Host host, boolean dark) {
        Palette p = Palette.of(id, dark);
        switch (id) {
            case Prefs.SKIN_XMB: return new XmbSkin(c, host, p);
            case Prefs.SKIN_CROSS: return new CrossSkin(c, host, p);
            case Prefs.SKIN_BUBBLE: return new BubbleSkin(c, host, p);
            case Prefs.SKIN_HUB: return new HubSkin(c, host, p);
            case Prefs.SKIN_SHELF: return new ShelfSkin(c, host, p);
            case Prefs.SKIN_CHANNEL: return new ChannelSkin(c, host, p);
            case Prefs.SKIN_CLAUDE: return new ClaudeSkin(c, host, p);
            case Prefs.SKIN_COMPACT: return new CompactSkin(c, host, p);
            default: return new PlayNowSkin(c, host, p);
        }
    }

    public static int labelOf(String id) {
        switch (id) {
            case Prefs.SKIN_XMB: return R.string.pn_skin_xmb;
            case Prefs.SKIN_CROSS: return R.string.pn_skin_cross;
            case Prefs.SKIN_BUBBLE: return R.string.pn_skin_bubble;
            case Prefs.SKIN_HUB: return R.string.pn_skin_hub;
            case Prefs.SKIN_SHELF: return R.string.pn_skin_shelf;
            case Prefs.SKIN_CHANNEL: return R.string.pn_skin_channel;
            case Prefs.SKIN_CLAUDE: return R.string.pn_skin_claude;
            case Prefs.SKIN_COMPACT: return R.string.pn_skin_compact;
            default: return R.string.pn_skin_playnow;
        }
    }

    public Palette palette() { return pal; }

    /** Build the root view. */
    public abstract View create(ViewGroup parent);

    /** Catalog changed: refresh content, keep focus where possible. */
    public abstract void update();

    /** LB / RB: move between sections. */
    public void shift(int dir) {
        List<Section> secs = host.catalog().sections();
        int i = indexOf(secs, sectionId);
        i = (i + dir + secs.size()) % secs.size();
        showSection(secs.get(i).id);
    }

    /** Switch to a section, with the chosen transition style. Skins override {@link #applySection}. */
    public void showSection(String id) {
        if (id == null || id.equals(sectionId) || root == null) { applySection(id); return; }
        List<Section> secs = host.catalog().sections();
        int dir = indexOf(secs, id) >= indexOf(secs, sectionId) ? 1 : -1;
        sectionId = id;   // so quick repeated LB / RB keep counting from the newest section
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE);
        com.namulabs.playnow.ui.Motion.section(content(), dir, () -> applySection(id));
    }

    /** Actually show a section (no animation). */
    protected void applySection(String id) { sectionId = id; update(); }

    protected View root;

    /** The part of the screen that changes with the section (the rest stays still while switching). */
    protected View content() { return root; }

    /** Builds the root view and remembers it for transitions. */
    public final View build(ViewGroup parent) { root = create(parent); return root; }

    public String section() { return sectionId; }

    public Tile focused() { return focusedTile; }

    /** Focus the first tile inside {@code in} once it has been laid out (retries for a short while). */
    protected void focusIn(View in) { focusIn(in, 0); }

    private void focusIn(View in, int tries) {
        if (in == null) return;   // section not built (e.g. Droid mode is showing)
        in.postDelayed(() -> {
            View v = com.namulabs.playnow.ui.KeyNav.firstFocusable(in);
            if (v != null && v.isLaidOut()) { v.requestFocus(); return; }
            if (tries < 12) focusIn(in, tries + 1);
        }, tries == 0 ? 0 : 40);
    }

    /** Give initial focus to the most useful tile. */
    public void focusFirst() {}

    /** Called every 30 s and on battery changes so status bars can refresh. */
    public void tick() {}

    // ── TileAdapter callbacks ──
    @Override public void onOpen(Tile t) { host.open(t); }
    @Override public void onMenu(Tile t) { host.menu(t); }
    @Override public void onFocus(Tile t) { focusedTile = t; host.focused(t); onFocusChanged(t); }

    protected void onFocusChanged(Tile t) {}

    // ── helpers ──
    protected static int indexOf(List<Section> secs, String id) {
        for (int i = 0; i < secs.size(); i++) if (secs.get(i).id.equals(id)) return i;
        return 0;
    }

    protected List<Tile> tiles(String id) {
        Section s = host.catalog().section(id);
        return s == null ? new ArrayList<>() : s.tiles;
    }

    protected int px(float v) { return Math.round(v * dp); }

    protected TextView text(float sp, int color, Typeface tf) {
        TextView t = new TextView(ctx);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (tf != null) t.setTypeface(tf);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    protected RecyclerView row(TileAdapter adapter) {
        RecyclerView rv = new RecyclerView(ctx);
        rv.setLayoutManager(new LinearLayoutManager(ctx, LinearLayoutManager.HORIZONTAL, false));
        rv.setAdapter(adapter);
        rv.setClipToPadding(false);
        rv.setClipChildren(false);
        rv.setItemAnimator(null);
        rv.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        return rv;
    }

    protected RecyclerView grid(TileAdapter adapter, int columns) {
        RecyclerView rv = new RecyclerView(ctx);
        rv.setLayoutManager(new GridLayoutManager(ctx, Math.max(1, columns)));
        rv.setAdapter(adapter);
        rv.setClipToPadding(false);
        rv.setItemAnimator(null);
        return rv;
    }

    protected TileView.Style style(int w, int h, TileView.Shape shape, TileView.Label label) {
        TileView.Style s = new TileView.Style();
        s.w = w; s.h = h; s.shape = shape; s.label = label;
        s.radius = px(14);
        s.textSize = 13 * ctx.getResources().getDisplayMetrics().scaledDensity;
        return s;
    }

    protected String clock() {
        return DateFormat.format(host.prefs().clock24() ? "HH:mm" : "h:mm a", new Date()).toString();
    }

    protected int battery() {
        android.os.BatteryManager bm = (android.os.BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
        return bm == null ? -1 : bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    /** "18:42 · 87%" style status text. */
    protected String status() {
        int b = battery();
        return clock() + (b > 0 ? "   " + b + "%" : "");
    }

    protected FrameLayout.LayoutParams frame(int w, int h, int gravity) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.gravity = gravity;
        return lp;
    }

    protected LinearLayout.LayoutParams lin(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    protected static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    protected static final int CENTER = Gravity.CENTER;
}
