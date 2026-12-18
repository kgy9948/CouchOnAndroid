package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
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

/** Big row: one row of large square tiles, the focused one grows; details and actions below (PS4-like, original). */
public class CrossSkin extends Skin {
    private TextView sectionLabel, clock, title, sub;
    private TileAdapter adapter;
    private RecyclerView row;
    private LinearLayout chips;
    private View root;

    CrossSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{pal.bg2, pal.bg}));
        root = col;

        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(36), px(20), px(36), 0);
        chips = new LinearLayout(ctx);
        top.addView(chips, new LinearLayout.LayoutParams(0, WRAP, 1));
        clock = text(16, pal.text, pal.title);
        top.addView(clock);
        col.addView(top, lin(MATCH, WRAP));

        sectionLabel = text(14, pal.sub, pal.title);
        sectionLabel.setPadding(px(44), px(28), 0, px(6));
        col.addView(sectionLabel);

        int big = host.wide() ? px(190) : px(150);
        TileView.Style st = style(big, big, TileView.Shape.SQUARE, TileView.Label.NONE);
        st.focusScale = 1.18f;
        adapter = new TileAdapter(pal, st, this);
        row = row(adapter);
        row.setPadding(px(36), px(18), px(36), px(18));
        col.addView(row, lin(MATCH, WRAP));

        title = text(30, pal.text, pal.title);
        title.setPadding(px(44), px(10), px(44), 0);
        sub = text(15, pal.sub, null);
        sub.setPadding(px(44), px(4), px(44), 0);
        col.addView(title);
        col.addView(sub);

        TextView hint = text(13, pal.sub, null);
        hint.setPadding(px(44), px(18), 0, 0);
        { String hy = com.namulabs.playnow.Prefs.keyHint(ctx, "y", "Ⓨ");
          hint.setText("Ⓐ " + ctx.getString(R.string.pn_start) + (hy.isEmpty() ? "" : "    " + hy) + "    LB / RB  ⇄"); }
        if (!new com.namulabs.playnow.Prefs(ctx).buttonHints()) hint.setVisibility(android.view.View.GONE);
        col.addView(hint);
        update();
        return col;
    }

    @Override protected View content() { View v = row; return v != null ? v : root; }

    @Override public void update() {
        if (adapter == null) return;
        clock.setText(status());
        chips.removeAllViews();
        for (Section s : host.catalog().sections()) {
            TextView t = text(14, s.id.equals(sectionId) ? pal.text : pal.sub, pal.title);
            t.setText(s.title);
            t.setPadding(px(10), px(4), px(10), px(4));
            if (s.id.equals(sectionId)) {
                GradientDrawable d = new GradientDrawable();
                d.setCornerRadius(px(4));
                d.setStroke(px(1), pal.text);
                t.setBackground(d);
            }
            t.setOnClickListener(v -> showSection(s.id));
            t.setFocusable(false);
            chips.addView(t);
        }
        Section s = host.catalog().section(sectionId);
        sectionLabel.setText(s == null ? "" : s.title);
        List<Tile> l = new ArrayList<>(tiles(sectionId));
        adapter.submit(l);
        if (!l.isEmpty() && focusedTile == null) onFocusChanged(l.get(0));
        if (l.isEmpty()) { title.setText(""); sub.setText(Section.STREAM.equals(sectionId) ? ctx.getString(R.string.pn_empty_stream) : ""); }
    }

    @Override protected void onFocusChanged(Tile t) {
        if (title == null) return;
        title.setText(t.title);
        sub.setText(t.subtitle == null ? "" : t.subtitle);
        // tint the background towards the focused tile colour
        int c = t.color;
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{blend(pal.bg2, c, pal.dark ? 0.25f : 0.15f), pal.bg}));
    }

    static int blend(int a, int b, float f) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | (Math.round(ar + (br - ar) * f) << 16) | (Math.round(ag + (bg - ag) * f) << 8) | Math.round(ab + (bb - ab) * f);
    }

    @Override protected void applySection(String id) {
        sectionId = id;
        focusedTile = null;
        update();
        focusFirst();
    }

    @Override public void focusFirst() { focusIn(row); }

    @Override public void tick() { if (clock != null) clock.setText(status()); }
}
