package com.namulabs.playnow.skins;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.limelight.R;
import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.ui.ListAdapter;
import com.namulabs.playnow.ui.TileView;

import java.util.Calendar;
import java.util.List;

/**
 * "Claude edition": a calm, conversational home on warm paper. A serif greeting, sections as a quiet
 * left column and the content as readable cards. Original design; no third-party logos.
 */
public class ClaudeSkin extends Skin {
    private TextView greeting, clock, prompt;
    private LinearLayout nav;
    private ListAdapter adapter;
    private RecyclerView list;

    ClaudeSkin(Context c, Host h, Palette p) { super(c, h, p); }

    @Override public View create(ViewGroup parent) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(pal.bg);

        // Left column
        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(px(32), px(28), px(16), px(20));
        left.setBackgroundColor(pal.bg2);
        View dot = new View(ctx);
        GradientDrawable dd = new GradientDrawable();
        dd.setShape(GradientDrawable.OVAL);
        dd.setColor(pal.accent);
        dot.setBackground(dd);
        left.addView(dot, new LinearLayout.LayoutParams(px(14), px(14)));
        clock = text(14, pal.sub, null);
        clock.setPadding(0, px(10), 0, px(18));
        left.addView(clock);
        ScrollView navScroll = new ScrollView(ctx);
        navScroll.setFocusable(false);
        nav = new LinearLayout(ctx);
        nav.setOrientation(LinearLayout.VERTICAL);
        navScroll.addView(nav);
        left.addView(navScroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        root.addView(left, new LinearLayout.LayoutParams(host.wide() ? px(260) : px(210), MATCH));

        // Right: greeting + cards
        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(px(36), px(30), px(36), 0);
        greeting = text(32, pal.text, pal.title);
        right.addView(greeting);
        prompt = text(16, pal.sub, pal.body);
        prompt.setPadding(0, px(4), 0, px(18));
        right.addView(prompt);

        TileView.Style icon = style(px(48), px(48), TileView.Shape.ROUND, TileView.Label.NONE);
        icon.radius = px(10);
        icon.focusScale = 1f;
        adapter = new ListAdapter(pal, icon, true, 16, this);
        adapter.setKeyHook(code -> {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) { focusNav(); return true; }
            return false;
        });
        list = new RecyclerView(ctx);
        list.setLayoutManager(new LinearLayoutManager(ctx));
        list.setAdapter(adapter);
        list.setItemAnimator(null);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, px(40));
        right.addView(list, new LinearLayout.LayoutParams(MATCH, 0, 1));
        root.addView(right, new LinearLayout.LayoutParams(0, MATCH, 1));
        update();
        return root;
    }

    private void focusNav() {
        for (int i = 0; i < nav.getChildCount(); i++) {
            View v = nav.getChildAt(i);
            if (Boolean.TRUE.equals(v.getTag())) { v.requestFocus(); return; }
        }
    }

    private String greetingText() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return ctx.getString(h < 12 && h >= 5 ? R.string.pn_greeting_morning : h < 18 && h >= 12 ? R.string.pn_greeting_afternoon : R.string.pn_greeting_evening);
    }

    @Override protected View content() { View v = list; return v != null ? v : root; }

    @Override public void update() {
        if (adapter == null) return;
        tick();
        nav.removeAllViews();
        List<Section> secs = host.catalog().sections();
        for (Section s : secs) {
            boolean on = s.id.equals(sectionId);
            TextView t = text(16, on ? pal.text : pal.sub, on ? Typeface.create(pal.body, Typeface.BOLD) : pal.body);
            t.setText(s.title);
            t.setPadding(px(12), px(9), px(12), px(9));
            t.setFocusable(true);
            t.setClickable(true);
            t.setTag(on);
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(px(10));
            d.setColor(on ? pal.card : 0);
            t.setBackground(d);
            t.setOnFocusChangeListener((v, has) -> {
                d.setStroke(has ? px(2) : 0, pal.focus);
                if (has && !s.id.equals(sectionId)) { sectionId = s.id; refreshContent(); markNav(); }
            });
            t.setOnClickListener(v -> showSection(s.id));
            t.setOnKeyListener((v, code, ev) -> {
                if (ev.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_RIGHT) { focusList(); return true; }
                return false;
            });
            LinearLayout.LayoutParams lp = lin(MATCH, WRAP);
            lp.setMargins(0, px(2), 0, px(2));
            nav.addView(t, lp);
        }
        refreshContent();
    }

    /** Restyle the nav after a focus-driven section change without rebuilding (so focus stays). */
    private void markNav() {
        List<Section> secs = host.catalog().sections();
        for (int i = 0; i < nav.getChildCount() && i < secs.size(); i++) {
            TextView t = (TextView) nav.getChildAt(i);
            boolean on = secs.get(i).id.equals(sectionId);
            t.setTag(on);
            t.setTextColor(on ? pal.text : pal.sub);
            t.setTypeface(on ? Typeface.create(pal.body, Typeface.BOLD) : pal.body);
            ((GradientDrawable) t.getBackground()).setColor(on ? pal.card : 0);
        }
    }

    private void refreshContent() {
        Section s = host.catalog().section(sectionId);
        boolean home = Section.HOME.equals(sectionId);
        greeting.setText(home ? greetingText() : s == null ? "" : s.title);
        List<?> l = tiles(sectionId);
        if (home) prompt.setText(l.isEmpty() ? ctx.getString(R.string.pn_empty_recent) : ctx.getString(R.string.pn_claude_prompt));
        else if (l.isEmpty()) prompt.setText(Section.STREAM.equals(sectionId) ? R.string.pn_empty_stream : R.string.pn_empty_games);
        else prompt.setText(l.size() + "");
        if (list.isComputingLayout()) list.post(() -> adapter.submit(tiles(sectionId)));   // focus moved during a layout pass
        else adapter.submit(tiles(sectionId));
    }

    private void focusList() { focusIn(list); }

    @Override protected void applySection(String id) {
        sectionId = id;
        update();
        focusList();
    }

    @Override public void focusFirst() {
        if (adapter.getItemCount() > 0) focusList(); else nav.post(this::focusNav);
    }

    @Override public void tick() {
        if (clock != null) clock.setText(status());
    }
}
