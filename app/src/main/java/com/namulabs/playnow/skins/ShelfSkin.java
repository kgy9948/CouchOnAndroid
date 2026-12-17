package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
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

import java.util.List;

/** Shelf: one row of big square tiles with the focused title above, round section buttons below (Switch-like layout, original). */
public class ShelfSkin extends Skin {
    private TextView clock, title, empty;
    private TileAdapter adapter;
    private RecyclerView shelf;
    private LinearLayout buttons;

    ShelfSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(pal.bg);

        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(36), px(18), px(36), 0);
        View avatar = new View(ctx);
        GradientDrawable av = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal.accent, pal.accent2});
        av.setShape(GradientDrawable.OVAL);
        avatar.setBackground(av);
        top.addView(avatar, new LinearLayout.LayoutParams(px(34), px(34)));
        View sp = new View(ctx);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        clock = text(16, pal.text, pal.title);
        top.addView(clock);
        root.addView(top, lin(MATCH, WRAP));

        title = text(18, pal.accent, pal.title);
        title.setPadding(px(48), px(26), px(48), px(2));
        root.addView(title);

        FrameLayout mid = new FrameLayout(ctx);
        int size = host.wide() ? px(200) : px(160);
        TileView.Style st = style(size, size, TileView.Shape.SQUARE, TileView.Label.NONE);
        st.radius = px(4);
        st.focusScale = 1.04f;
        adapter = new TileAdapter(pal, st, this);
        shelf = row(adapter);
        shelf.setPadding(px(36), px(6), px(36), px(6));
        mid.addView(shelf, new FrameLayout.LayoutParams(MATCH, WRAP));
        empty = text(15, pal.sub, null);
        empty.setSingleLine(false);
        empty.setPadding(px(48), px(30), px(48), 0);
        mid.addView(empty, new FrameLayout.LayoutParams(MATCH, WRAP));
        root.addView(mid, new LinearLayout.LayoutParams(MATCH, 0, 1));

        buttons = new LinearLayout(ctx);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(0, px(6), 0, px(10));
        root.addView(buttons, lin(MATCH, WRAP));

        View line = new View(ctx);
        line.setBackgroundColor(pal.line);
        root.addView(line, lin(MATCH, px(1)));
        TextView hint = text(12, pal.sub, null);
        hint.setGravity(Gravity.END);
        hint.setPadding(px(36), px(8), px(36), px(10));
        hint.setText("Ⓑ  ←     Ⓐ  " + ctx.getString(R.string.pn_start));
        root.addView(hint, lin(MATCH, WRAP));
        update();
        return root;
    }

    private View roundButton(Section s, boolean on) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView b = new ImageView(ctx);
        int pad = px(14);
        b.setPadding(pad, pad, pad, pad);
        b.setImageDrawable(Glyphs.icon(s.symbol, on ? 0xFFFFFFFF : pal.accent));
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription(s.title);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(on ? pal.accent : pal.card);
        b.setBackground(d);
        TextView label = text(11, pal.sub, null);
        label.setText(s.title);
        label.setVisibility(View.INVISIBLE);
        b.setOnFocusChangeListener((v, has) -> {
            d.setStroke(has ? px(3) : 0, pal.focus);
            label.setVisibility(has ? View.VISIBLE : View.INVISIBLE);
        });
        b.setOnClickListener(v -> { sectionId = s.id; update(); focusFirst(); });
        col.addView(b, new LinearLayout.LayoutParams(px(56), px(56)));
        col.addView(label);
        LinearLayout.LayoutParams lp = lin(px(84), WRAP);
        col.setLayoutParams(lp);
        return col;
    }

    @Override protected View content() { View v = shelf; return v != null ? v : root; }

    @Override public void update() {
        if (adapter == null) return;
        clock.setText(status());
        buttons.removeAllViews();
        for (Section s : host.catalog().sections()) buttons.addView(roundButton(s, s.id.equals(sectionId)));
        List<Tile> l = tiles(sectionId);
        adapter.submit(l);
        title.setText(l.isEmpty() ? "" : l.get(0).title);
        empty.setVisibility(l.isEmpty() ? View.VISIBLE : View.GONE);
        if (l.isEmpty()) empty.setText(Section.STREAM.equals(sectionId) ? R.string.pn_empty_stream
                : Section.HOME.equals(sectionId) ? R.string.pn_empty_recent : R.string.pn_empty_games);
    }

    @Override protected void onFocusChanged(Tile t) { if (title != null) title.setText(t.title); }

    @Override protected void applySection(String id) {
        sectionId = id;
        update();
        focusFirst();
    }

    @Override public void focusFirst() {
        if (adapter.getItemCount() > 0) focusIn(shelf); else focusIn(buttons);
    }

    @Override public void tick() { if (clock != null) clock.setText(status()); }
}
