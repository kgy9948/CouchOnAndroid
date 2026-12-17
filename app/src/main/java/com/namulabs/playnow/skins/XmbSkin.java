package com.namulabs.playnow.skins;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.ui.Glyphs;
import com.namulabs.playnow.ui.ListAdapter;
import com.namulabs.playnow.ui.TileView;
import com.namulabs.playnow.ui.WaveView;

import java.util.List;

/** Cross bar: a horizontal row of category icons and a vertical list under the selected one (PSP-like, original). */
public class XmbSkin extends Skin {
    private LinearLayout bar;
    private RecyclerView list;
    private ListAdapter adapter;
    private TextView clock;

    XmbSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        FrameLayout root = new FrameLayout(ctx);
        root.addView(new WaveView(ctx, pal.bg2, pal.bg, pal.dark ? 0xFFFFFFFF : 0xFF3A55C8), new FrameLayout.LayoutParams(MATCH, MATCH));

        clock = text(18, pal.text, pal.title);
        clock.setPadding(0, px(16), px(28), 0);
        root.addView(clock, frame(WRAP, WRAP, Gravity.TOP | Gravity.END));

        bar = new LinearLayout(ctx);
        bar.setGravity(Gravity.BOTTOM);
        FrameLayout.LayoutParams blp = frame(WRAP, WRAP, Gravity.TOP | Gravity.START);
        blp.topMargin = px(56);
        root.addView(bar, blp);

        TileView.Style icon = style(px(54), px(54), TileView.Shape.ROUND, TileView.Label.NONE);
        icon.focusScale = 1f;
        icon.radius = px(12);
        adapter = new ListAdapter(pal, icon, false, 17, this);
        adapter.setKeyHook(code -> {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) { shift(-1); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { shift(1); return true; }
            return false;
        });
        list = new RecyclerView(ctx);
        list.setLayoutManager(new LinearLayoutManager(ctx));
        list.setAdapter(adapter);
        list.setItemAnimator(null);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, px(60));
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(px(host.wide() ? 520 : 420), MATCH);
        llp.topMargin = px(150);
        root.addView(list, llp);
        update();
        return root;
    }

    @Override protected View content() { View v = list; return v != null ? v : root; }

    @Override public void update() {
        if (bar == null) return;
        clock.setText(status());
        bar.removeAllViews();
        List<Section> secs = host.catalog().sections();
        int sel = indexOf(secs, sectionId);
        int iconSize = px(46);
        int startX = px(host.wide() ? 120 : 60);
        int gap = px(96);
        // Keep the selected category at a fixed x: shift the bar left
        FrameLayout.LayoutParams blp = (FrameLayout.LayoutParams) bar.getLayoutParams();
        blp.leftMargin = startX - sel * gap;
        bar.setLayoutParams(blp);
        for (int i = 0; i < secs.size(); i++) {
            Section s = secs.get(i);
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(Glyphs.icon(s.symbol, pal.text));
            iv.setAlpha(i == sel ? 1f : 0.45f);
            float sc = i == sel ? 1.25f : 1f;
            col.addView(iv, new LinearLayout.LayoutParams(Math.round(iconSize * sc), Math.round(iconSize * sc)));
            TextView label = text(13, pal.text, pal.title);
            label.setText(s.title);
            label.setVisibility(i == sel ? View.VISIBLE : View.INVISIBLE);
            col.addView(label);
            final String id = s.id;
            col.setOnClickListener(v -> showSection(id));
            col.setFocusable(false);
            bar.addView(col, new LinearLayout.LayoutParams(gap, WRAP));
        }
        FrameLayout.LayoutParams llp = (FrameLayout.LayoutParams) list.getLayoutParams();
        llp.leftMargin = startX - px(4);
        list.setLayoutParams(llp);
        adapter.submit(tiles(sectionId));
    }

    static char iconKey(String sectionId) {
        switch (sectionId) {
            case Section.HOME: return 'H';
            case Section.GAMES: return 'G';
            case Section.STREAM: return 'S';
            case Section.APPS: return 'A';
            case Section.EMU: return 'R';
            case Section.COLLECTIONS: return 'C';
            default: return 'O';
        }
    }

    @Override protected void applySection(String id) {
        sectionId = id;
        update();
        focusFirst();
    }

    @Override public void focusFirst() { focusIn(list); }

    @Override public void tick() { if (clock != null) clock.setText(status()); }
}
