package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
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
import com.namulabs.playnow.ui.TileAdapter;
import com.namulabs.playnow.ui.TileView;

import java.util.List;

/** Bubble pages: round icons on soft pages, one page per section, page dots on the right (Vita-like, original). */
public class BubbleSkin extends Skin {
    private TileAdapter adapter;
    private RecyclerView grid;
    private LinearLayout dots;
    private TextView clock, pageTitle, empty;

    BubbleSkin(Context c, Host h, Palette p) { super(c, h, p); }

    /** Soft floating circles behind the page. */
    private final class Backdrop extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Backdrop(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.drawColor(pal.bg);
            float[][] b = {{0.12f, 0.2f, 0.22f}, {0.85f, 0.15f, 0.18f}, {0.7f, 0.85f, 0.28f}, {0.25f, 0.9f, 0.16f}, {0.5f, 0.45f, 0.1f}};
            for (int i = 0; i < b.length; i++) {
                p.setColor(Palette.alpha(i % 2 == 0 ? pal.accent : pal.accent2, pal.dark ? 0.10f : 0.16f));
                c.drawCircle(b[i][0] * w, b[i][1] * h, b[i][2] * Math.min(w, h), p);
            }
        }
    }

    @Override public View create(ViewGroup parent) {
        FrameLayout root = new FrameLayout(ctx);
        root.addView(new Backdrop(ctx), new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout top = new LinearLayout(ctx);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(24), px(14), px(24), px(6));
        pageTitle = text(15, pal.sub, pal.title);
        top.addView(pageTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        clock = text(15, pal.text, pal.title);
        top.addView(clock);
        root.addView(top, frame(MATCH, WRAP, Gravity.TOP));

        int cell = host.wide() ? px(104) : px(86);
        TileView.Style st = style(cell, cell, TileView.Shape.CIRCLE, TileView.Label.BELOW);
        st.glow = true;
        st.focusScale = 1.14f;
        adapter = new TileAdapter(pal, st, this);
        int usable = ctx.getResources().getDisplayMetrics().widthPixels - px(110);
        grid = grid(adapter, Math.max(3, Math.min(6, usable / Math.round(cell * 1.35f))));
        grid.setPadding(px(40), px(12), px(40), px(30));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(MATCH, MATCH);
        glp.topMargin = px(48);
        glp.rightMargin = px(44);
        root.addView(grid, glp);

        empty = text(15, pal.sub, null);
        empty.setSingleLine(false);
        empty.setGravity(Gravity.CENTER);
        root.addView(empty, frame(MATCH, MATCH, Gravity.CENTER));

        dots = new LinearLayout(ctx);
        dots.setOrientation(LinearLayout.VERTICAL);
        dots.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams dlp = frame(px(36), MATCH, Gravity.END);
        root.addView(dots, dlp);
        update();
        return root;
    }

    @Override public void update() {
        if (adapter == null) return;
        clock.setText(status());
        List<Section> secs = host.catalog().sections();
        int sel = indexOf(secs, sectionId);
        pageTitle.setText(secs.isEmpty() ? "" : secs.get(sel).title);
        dots.removeAllViews();
        for (int i = 0; i < secs.size(); i++) {
            View d = new View(ctx);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == sel ? pal.accent : Palette.alpha(pal.text, 0.25f));
            d.setBackground(g);
            int s = i == sel ? px(11) : px(8);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
            lp.setMargins(0, px(6), 0, px(6));
            final String id = secs.get(i).id;
            d.setOnClickListener(v -> showSection(id));
            d.setFocusable(false);
            dots.addView(d, lp);
        }
        adapter.submit(tiles(sectionId));
        boolean none = adapter.getItemCount() == 0;
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        if (none) empty.setText(Section.STREAM.equals(sectionId) ? R.string.pn_empty_stream
                : Section.HOME.equals(sectionId) ? R.string.pn_empty_recent
                : Section.COLLECTIONS.equals(sectionId) ? R.string.pn_empty_collection : R.string.pn_empty_games);
    }

    @Override public void showSection(String id) {
        int from = indexOf(host.catalog().sections(), sectionId), to = indexOf(host.catalog().sections(), id);
        sectionId = id;
        update();
        // slide the page vertically like turning to the next bubble page
        grid.setTranslationY((to >= from ? 1 : -1) * px(60));
        grid.setAlpha(0f);
        grid.animate().translationY(0).alpha(1f).setDuration(180).start();
        focusFirst();
    }

    @Override public void focusFirst() { focusIn(grid); }

    @Override public void tick() { if (clock != null) clock.setText(status()); }
}
