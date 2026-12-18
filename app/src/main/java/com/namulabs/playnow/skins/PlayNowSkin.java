package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.limelight.R;
import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.ui.TileAdapter;
import com.namulabs.playnow.ui.TileView;

import java.util.ArrayList;
import java.util.List;

/** PlayNow's own home: section tabs (LB/RB), a large "continue" row and content rows / grids. */
public class PlayNowSkin extends Skin {
    private LinearLayout tabs;
    private TextView status, hint;
    private FrameLayout body;
    private TileAdapter hero, gamesRow, streamRow, gridAdapter;
    private TextView heroTitle, heroSub;

    PlayNowSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal.bg2, pal.bg, pal.bg});
        root.setBackground(bg);

        // Top bar: tabs + status
        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(28), px(18), px(28), px(6));
        TextView lb = pill("LB");
        top.addView(lb);
        HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFocusable(false);
        tabs = new LinearLayout(ctx);
        hs.addView(tabs);
        top.addView(hs, new LinearLayout.LayoutParams(0, WRAP, 1));
        top.addView(pill("RB"));
        status = text(15, pal.sub, pal.title);
        status.setPadding(px(18), 0, 0, 0);
        top.addView(status);
        root.addView(top, lin(MATCH, WRAP));

        body = new FrameLayout(ctx);
        root.addView(body, new LinearLayout.LayoutParams(MATCH, 0, 1));

        hint = text(12, pal.sub, null);
        hint.setPadding(px(28), px(6), px(28), px(12));
        { String hx = com.namulabs.playnow.Prefs.keyHint(ctx, "x", "Ⓧ"), hy = com.namulabs.playnow.Prefs.keyHint(ctx, "y", "Ⓨ");
          hint.setText("Ⓐ  " + ctx.getString(R.string.pn_open) + (hx.isEmpty() ? "" : "     " + hx) + (hy.isEmpty() ? "" : "     " + hy) + "     ☰  " + ctx.getString(R.string.pn_qm_home)); }
        if (!new com.namulabs.playnow.Prefs(ctx).buttonHints()) hint.setVisibility(android.view.View.GONE);
        root.addView(hint, lin(MATCH, WRAP));
        update();
        return root;
    }

    private TextView pill(String s) {
        TextView t = text(11, pal.sub, pal.title);
        t.setText(s);
        t.setPadding(px(8), px(2), px(8), px(2));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(px(8));
        d.setStroke(px(1), pal.line);
        t.setBackground(d);
        LinearLayout.LayoutParams lp = lin(WRAP, WRAP);
        lp.setMargins(px(6), 0, px(6), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private void drawTabs() {
        tabs.removeAllViews();
        for (Section s : host.catalog().sections()) {
            TextView t = text(17, s.id.equals(sectionId) ? pal.text : pal.sub, pal.title);
            t.setText(s.title);
            t.setPadding(px(14), px(6), px(14), px(8));
            if (s.id.equals(sectionId)) {
                GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{pal.accent, pal.accent2});
                d.setCornerRadius(px(20));
                t.setBackground(d);
                t.setTextColor(0xFFFFFFFF);
            }
            t.setOnClickListener(v -> showSection(s.id));
            t.setFocusable(false);
            tabs.addView(t);
        }
    }

    @Override protected View content() { View v = body; return v != null ? v : root; }

    @Override public void update() {
        if (tabs == null) return;
        drawTabs();
        status.setText(status());
        body.removeAllViews();
        if (Section.HOME.equals(sectionId)) buildHome();
        else buildGrid();
    }

    private void buildHome() {
        ScrollView sv = new ScrollView(ctx);
        sv.setFocusable(false);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(20), px(8), px(20), px(20));
        sv.addView(col);

        heroTitle = text(26, pal.text, pal.title);
        heroSub = text(14, pal.sub, null);
        heroTitle.setPadding(px(10), px(6), 0, 0);
        heroSub.setPadding(px(10), 0, 0, px(4));
        col.addView(heroTitle);
        col.addView(heroSub);

        List<Tile> home = tiles(Section.HOME);
        int hw = host.wide() ? px(300) : px(220);
        TileView.Style hs = style(hw, Math.round(hw * 0.5625f), TileView.Shape.ROUND, TileView.Label.INSIDE);
        hs.radius = px(16);
        hero = new TileAdapter(pal, hs, this);
        RecyclerView heroRow = row(hero);
        col.addView(heroRow, lin(MATCH, WRAP));
        if (home.isEmpty()) {
            TextView e = text(14, pal.sub, null);
            e.setSingleLine(false);
            e.setText(R.string.pn_empty_recent);
            e.setPadding(px(10), px(10), 0, px(10));
            col.addView(e);
        }
        hero.submit(home);
        if (!home.isEmpty()) onFocusChanged(home.get(0));

        TileView.Style small = style(px(112), px(112), TileView.Shape.ROUND, TileView.Label.BELOW);
        col.addView(header(ctx.getString(R.string.pn_sec_games)));
        gamesRow = new TileAdapter(pal, small, this);
        col.addView(row(gamesRow), lin(MATCH, WRAP));
        gamesRow.submit(limit(tiles(Section.GAMES), 30));

        col.addView(header(ctx.getString(R.string.pn_sec_stream)));
        streamRow = new TileAdapter(pal, small, this);
        col.addView(row(streamRow), lin(MATCH, WRAP));
        streamRow.submit(limit(tiles(Section.STREAM), 30));

        body.addView(sv, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private TextView header(String s) {
        TextView t = text(16, pal.text, pal.title);
        t.setText(s);
        t.setPadding(px(10), px(14), 0, px(2));
        return t;
    }

    private void buildGrid() {
        int cell = host.wide() ? px(128) : px(112);
        TileView.Style st = style(cell, cell, TileView.Shape.ROUND, TileView.Label.BELOW);
        if (Section.STREAM.equals(sectionId) || Section.SETTINGS.equals(sectionId)) st.iconOnCard = true;
        gridAdapter = new TileAdapter(pal, st, this);
        int w = ctx.getResources().getDisplayMetrics().widthPixels - px(40);
        RecyclerView rv = grid(gridAdapter, w / Math.round(cell * 1.12f));
        rv.setPadding(px(20), px(8), px(20), px(20));
        gridAdapter.submit(tiles(sectionId));
        body.addView(rv, new FrameLayout.LayoutParams(MATCH, MATCH));
        if (gridAdapter.getItemCount() == 0) {
            TextView e = text(15, pal.sub, null);
            e.setSingleLine(false);
            e.setGravity(Gravity.CENTER);
            e.setText(Section.STREAM.equals(sectionId) ? R.string.pn_empty_stream : Section.COLLECTIONS.equals(sectionId) ? R.string.pn_empty_collection : R.string.pn_empty_games);
            body.addView(e, frame(MATCH, MATCH, Gravity.CENTER));
        }
    }

    @Override protected void onFocusChanged(Tile t) {
        if (heroTitle == null || !Section.HOME.equals(sectionId)) return;
        heroTitle.setText(t.title);
        heroSub.setText(t.subtitle == null ? "" : t.subtitle);
    }

    @Override public void focusFirst() { focusIn(body); }

    static View findFirstTile(View v) {
        if (v instanceof TileView) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findFirstTile(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    @Override public void tick() { if (status != null) status.setText(status()); }

    static List<Tile> limit(List<Tile> l, int n) { return new ArrayList<>(l.subList(0, Math.min(n, l.size()))); }
}
