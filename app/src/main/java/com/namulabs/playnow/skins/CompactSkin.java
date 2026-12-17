package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.limelight.R;
import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.ui.TileAdapter;
import com.namulabs.playnow.ui.TileView;

import java.util.ArrayList;
import java.util.List;

/** Compact: a slim section rail on the left, a wide "recent" strip and a dense grid (handheld-PC style, original). */
public class CompactSkin extends Skin {
    private LinearLayout rail;
    private TextView title, clock, empty;
    private TileAdapter wideAdapter, gridAdapter;
    private RecyclerView wide, grid;

    CompactSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        LinearLayout root = new LinearLayout(ctx);
        root.setBackgroundColor(pal.bg);

        rail = new LinearLayout(ctx);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(px(10), px(16), px(10), px(16));
        rail.setBackgroundColor(pal.bg2);
        root.addView(rail, new LinearLayout.LayoutParams(px(150), MATCH));

        LinearLayout main = new LinearLayout(ctx);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(px(22), px(12), 0, px(8));

        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, px(22), px(6));
        title = text(20, pal.text, pal.title);
        top.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        clock = text(13, pal.sub, pal.title);
        top.addView(clock);
        main.addView(top, lin(MATCH, WRAP));

        int unit = host.wide() ? px(104) : px(84);
        TileView.Style ws = style(Math.round(unit * 2.1f), unit, TileView.Shape.ROUND, TileView.Label.INSIDE);
        ws.radius = px(6);
        ws.focusScale = 1.05f;
        wideAdapter = new TileAdapter(pal, ws, this);
        wide = row(wideAdapter);
        wide.setPadding(0, px(4), px(22), px(10));
        main.addView(wide, lin(MATCH, WRAP));

        TileView.Style gs = style(unit, unit, TileView.Shape.ROUND, TileView.Label.BELOW);
        gs.radius = px(6);
        gs.textSize = 12 * dp;
        gs.focusScale = 1.07f;
        gridAdapter = new TileAdapter(pal, gs, this);
        grid = new RecyclerView(ctx);
        grid.setLayoutManager(new GridLayoutManager(ctx, 2, GridLayoutManager.HORIZONTAL, false));
        grid.setAdapter(gridAdapter);
        grid.setClipToPadding(false);
        grid.setItemAnimator(null);
        grid.setPadding(0, px(2), px(22), 0);
        FrameLayout box = new FrameLayout(ctx);
        box.addView(grid, new FrameLayout.LayoutParams(MATCH, WRAP));
        empty = text(14, pal.sub, null);
        empty.setSingleLine(false);
        empty.setPadding(px(4), px(16), px(20), 0);
        box.addView(empty, new FrameLayout.LayoutParams(MATCH, WRAP));
        main.addView(box, new LinearLayout.LayoutParams(MATCH, 0, 1));

        TextView hint = text(11, pal.sub, null);
        hint.setText("Ⓐ " + ctx.getString(R.string.pn_open) + "    ☰ " + ctx.getString(R.string.pn_details) + "    LB / RB  ⇅");
        if (!new com.namulabs.playnow.Prefs(ctx).buttonHints()) hint.setVisibility(android.view.View.GONE);
        main.addView(hint);
        root.addView(main, new LinearLayout.LayoutParams(0, MATCH, 1));
        update();
        return root;
    }

    @Override protected View content() { View v = (View) wide.getParent(); return v != null ? v : root; }

    @Override public void update() {
        if (rail == null) return;
        clock.setText(status());
        rail.removeAllViews();
        for (Section s : host.catalog().sections()) {
            boolean on = s.id.equals(sectionId);
            TextView t = text(14, on ? pal.text : pal.sub, pal.title);
            t.setText(s.title);
            t.setSingleLine(true);
            t.setPadding(px(12), px(9), px(8), px(9));
            if (on) {
                GradientDrawable g = new GradientDrawable();
                g.setColor(Palette.alpha(pal.accent, 0.22f));
                g.setCornerRadius(px(6));
                t.setBackground(g);
                t.setTextColor(pal.accent);
            }
            t.setOnClickListener(v -> showSection(s.id));
            t.setFocusable(false);
            rail.addView(t, lin(MATCH, WRAP));
        }
        for (Section s : host.catalog().sections()) if (s.id.equals(sectionId)) title.setText(s.title);
        List<Tile> all = tiles(sectionId);
        int n = Math.min(3, all.size());
        wideAdapter.submit(new ArrayList<>(all.subList(0, n)));
        gridAdapter.submit(new ArrayList<>(all.subList(n, all.size())));
        wide.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        if (all.isEmpty()) empty.setText(Section.STREAM.equals(sectionId) ? R.string.pn_empty_stream
                : Section.HOME.equals(sectionId) ? R.string.pn_empty_recent : R.string.pn_empty_games);
    }

    @Override protected void applySection(String id) {
        sectionId = id;
        update();
        focusFirst();
    }

    @Override public void focusFirst() { focusIn((View) wide.getParent()); }

    @Override public void tick() { if (clock != null) clock.setText(status()); }
}
