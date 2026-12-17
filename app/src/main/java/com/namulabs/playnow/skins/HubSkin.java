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

/** Hub: text tabs, one large "pinned" tile and a two-row strip of square tiles (XB1-like layout, original). */
public class HubSkin extends Skin {
    private LinearLayout tabs;
    private TextView clock, heroTitle, heroSub, empty;
    private TileAdapter heroAdapter, stripAdapter;
    private RecyclerView heroRv, strip;

    HubSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(pal.bg);

        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(40), px(18), px(40), px(10));
        tabs = new LinearLayout(ctx);
        top.addView(tabs, new LinearLayout.LayoutParams(0, WRAP, 1));
        clock = text(15, pal.sub, pal.title);
        top.addView(clock);
        root.addView(top, lin(MATCH, WRAP));

        LinearLayout body = new LinearLayout(ctx);
        body.setPadding(px(34), px(4), px(10), px(10));
        int unit = host.wide() ? px(120) : px(96);

        LinearLayout heroCol = new LinearLayout(ctx);
        heroCol.setOrientation(LinearLayout.VERTICAL);
        TileView.Style hs = style(unit * 2 + px(12), unit * 2 + px(12), TileView.Shape.SQUARE, TileView.Label.NONE);
        hs.radius = px(3);
        hs.focusScale = 1.04f;
        heroAdapter = new TileAdapter(pal, hs, this);
        heroRv = row(heroAdapter);
        heroCol.addView(heroRv, lin(WRAP, WRAP));
        heroTitle = text(18, pal.text, pal.title);
        heroTitle.setPadding(px(8), px(6), 0, 0);
        heroSub = text(13, pal.sub, null);
        heroSub.setPadding(px(8), 0, 0, 0);
        heroCol.addView(heroTitle);
        heroCol.addView(heroSub);
        body.addView(heroCol, lin(WRAP, WRAP));

        TileView.Style ss = style(unit, unit, TileView.Shape.SQUARE, TileView.Label.INSIDE);
        ss.radius = px(3);
        ss.focusScale = 1.06f;
        stripAdapter = new TileAdapter(pal, ss, this);
        strip = new RecyclerView(ctx);
        strip.setLayoutManager(new GridLayoutManager(ctx, 2, GridLayoutManager.HORIZONTAL, false));
        strip.setAdapter(stripAdapter);
        strip.setClipToPadding(false);
        strip.setItemAnimator(null);
        strip.setPadding(px(8), 0, px(30), 0);
        FrameLayout stripBox = new FrameLayout(ctx);
        stripBox.addView(strip, new FrameLayout.LayoutParams(MATCH, WRAP));
        empty = text(15, pal.sub, null);
        empty.setSingleLine(false);
        empty.setPadding(px(20), px(20), px(20), 0);
        stripBox.addView(empty, new FrameLayout.LayoutParams(MATCH, WRAP));
        body.addView(stripBox, new LinearLayout.LayoutParams(0, WRAP, 1));
        root.addView(body, new LinearLayout.LayoutParams(MATCH, 0, 1));

        TextView hint = text(12, pal.sub, null);
        hint.setPadding(px(40), 0, 0, px(12));
        hint.setText("Ⓐ " + ctx.getString(R.string.pn_open) + "    ☰ " + ctx.getString(R.string.pn_details) + "    LB / RB  ⇄");
        if (!new com.namulabs.playnow.Prefs(ctx).buttonHints()) hint.setVisibility(android.view.View.GONE);
        root.addView(hint);
        update();
        return root;
    }

    @Override protected View content() { View v = (View) heroRv.getParent().getParent(); return v != null ? v : root; }

    @Override public void update() {
        if (tabs == null) return;
        clock.setText(status());
        tabs.removeAllViews();
        for (Section s : host.catalog().sections()) {
            boolean on = s.id.equals(sectionId);
            TextView t = text(on ? 22 : 16, on ? pal.text : pal.sub, pal.title);
            t.setText(s.title);
            t.setGravity(Gravity.BOTTOM);
            t.setPadding(0, 0, px(26), px(2));
            if (on) t.setTextColor(pal.accent);
            t.setOnClickListener(v -> showSection(s.id));
            t.setFocusable(false);
            tabs.addView(t, lin(WRAP, WRAP));
        }
        List<Tile> all = tiles(sectionId);
        List<Tile> hero = new ArrayList<>();
        List<Tile> rest = new ArrayList<>(all);
        if (!rest.isEmpty()) hero.add(rest.remove(0));
        heroAdapter.submit(hero);
        stripAdapter.submit(rest);
        heroTitle.setText(hero.isEmpty() ? "" : hero.get(0).title);
        heroSub.setText(hero.isEmpty() ? "" : hero.get(0).subtitle);
        empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        if (all.isEmpty()) empty.setText(Section.STREAM.equals(sectionId) ? R.string.pn_empty_stream
                : Section.HOME.equals(sectionId) ? R.string.pn_empty_recent : R.string.pn_empty_games);
    }

    @Override protected void onFocusChanged(Tile t) {
        if (heroTitle == null) return;
        heroTitle.setText(t.title);
        heroSub.setText(t.subtitle == null ? "" : t.subtitle);
    }

    @Override protected void applySection(String id) {
        sectionId = id;
        update();
        focusFirst();
    }

    @Override public void focusFirst() { focusIn((View) heroRv.getParent().getParent()); }

    @Override public void tick() { if (clock != null) clock.setText(status()); }
}
