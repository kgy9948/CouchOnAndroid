package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.limelight.R;
import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.ui.Glyphs;
import com.namulabs.playnow.ui.TileAdapter;
import com.namulabs.playnow.ui.TileView;

import java.util.Date;
import java.util.List;

/** Channels: a 4-wide grid of rounded "TV channel" tiles, a curved bottom bar with a big clock (Wii-like layout, original). */
public class ChannelSkin extends Skin {
    private TileAdapter adapter;
    private RecyclerView grid;
    private TextView clock, date, sectionName, empty;

    ChannelSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        // fine horizontal stripes as a background texture
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{pal.bg, pal.bg, pal.card2});
        root.setBackground(bg);

        FrameLayout mid = new FrameLayout(ctx);
        int dw = ctx.getResources().getDisplayMetrics().widthPixels;
        int cols = 4;
        int w = Math.min(px(220), (dw - px(80)) / cols - px(14));
        int h = Math.round(w * 0.62f);
        TileView.Style st = style(w, h, TileView.Shape.CHANNEL, TileView.Label.INSIDE);
        st.radius = px(18);
        st.glow = true;
        st.focusScale = 1.07f;
        adapter = new TileAdapter(pal, st, this);
        grid = grid(adapter, cols);
        grid.setPadding(px(34), px(26), px(34), px(16));
        mid.addView(grid, new FrameLayout.LayoutParams(MATCH, MATCH));
        empty = text(15, pal.sub, null);
        empty.setSingleLine(false);
        empty.setGravity(Gravity.CENTER);
        mid.addView(empty, frame(MATCH, MATCH, Gravity.CENTER));
        root.addView(mid, new LinearLayout.LayoutParams(MATCH, 0, 1));

        // Bottom bar
        LinearLayout bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(30), px(10), px(30), px(14));
        GradientDrawable bd = new GradientDrawable();
        bd.setColor(pal.card);
        bd.setCornerRadii(new float[]{px(60), px(60), px(60), px(60), 0, 0, 0, 0});
        bd.setStroke(px(2), Palette.alpha(pal.accent, 0.6f));
        bar.setBackground(bd);
        bar.addView(round('O', v -> host.openSettings()));
        LinearLayout mid2 = new LinearLayout(ctx);
        mid2.setOrientation(LinearLayout.VERTICAL);
        mid2.setGravity(Gravity.CENTER);
        clock = text(34, pal.sub, pal.title);
        date = text(14, pal.sub, null);
        sectionName = text(13, pal.accent, pal.title);
        mid2.addView(clock);
        mid2.addView(date);
        mid2.addView(sectionName);
        bar.addView(mid2, new LinearLayout.LayoutParams(0, WRAP, 1));
        bar.addView(round('N', v -> host.openQuickMenu()));
        root.addView(bar, lin(MATCH, WRAP));
        update();
        return root;
    }

    private View round(char glyph, View.OnClickListener l) {
        ImageView b = new ImageView(ctx);
        int pad = px(16);
        b.setPadding(pad, pad, pad, pad);
        b.setImageDrawable(Glyphs.icon(glyph, pal.accent));
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(pal.bg);
        d.setStroke(px(2), Palette.alpha(pal.accent, 0.5f));
        b.setBackground(d);
        b.setFocusable(true);
        b.setOnClickListener(l);
        b.setOnFocusChangeListener((v, has) -> d.setStroke(px(has ? 4 : 2), has ? pal.focus : Palette.alpha(pal.accent, 0.5f)));
        b.setLayoutParams(new LinearLayout.LayoutParams(px(64), px(64)));
        return b;
    }

    @Override protected View content() { View v = grid; return v != null ? v : root; }

    @Override public void update() {
        if (adapter == null) return;
        tick();
        Section s = host.catalog().section(sectionId);
        sectionName.setText(s == null ? "" : s.title + "   ‹ LB · RB ›");
        List<Tile> l = tiles(sectionId);
        adapter.submit(l);
        empty.setVisibility(l.isEmpty() ? View.VISIBLE : View.GONE);
        if (l.isEmpty()) empty.setText(Section.STREAM.equals(sectionId) ? R.string.pn_empty_stream
                : Section.HOME.equals(sectionId) ? R.string.pn_empty_recent : R.string.pn_empty_games);
    }

    @Override protected void applySection(String id) {
        sectionId = id;
        update();
        focusFirst();
    }

    @Override public void focusFirst() { focusIn(grid); }

    @Override public void tick() {
        if (clock == null) return;
        clock.setText(clock());
        String d = DateFormat.format(DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEMMMd"), new Date()).toString();
        int b = battery();
        date.setText(d + (b > 0 ? "   ·   " + b + "%" : ""));
    }
}
