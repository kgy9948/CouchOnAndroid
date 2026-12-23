package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Controller-friendly settings screen built in code: section headers, value rows and switches. */
public abstract class SettingsBase extends Activity {
    protected Prefs prefs;
    protected Palette pal;
    protected boolean dark;
    protected LinearLayout list;
    protected float dp;
    private final List<Runnable> refreshers = new ArrayList<>();

    public interface Getter { String get(); }
    public interface BoolGetter { boolean get(); }
    public interface BoolSetter { void set(boolean v); }
    public interface Setter { void set(String v); }

    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(Lang.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        if (Edition.STREAM) setTheme(new Prefs(this).dark(this) ? com.limelight.R.style.PlayNow_Settings : com.limelight.R.style.PlayNow_Settings_Light);
        super.onCreate(state);
        prefs = new Prefs(this);
        com.namulabs.playnow.ui.Motion.init(this, prefs.motion());
        com.namulabs.playnow.ui.Sfx.init(this);
        dark = prefs.dark(this);
        pal = Palette.of(prefs.skin(), dark);
        dp = getResources().getDisplayMetrics().density;
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(pal.bg);
        sv.setFillViewport(true);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(20), px(20), px(20), px(40));
        int max = px(720);
        wrap.addView(list, new LinearLayout.LayoutParams(Math.min(max, getResources().getDisplayMetrics().widthPixels), ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.addView(wrap);
        scroll = sv;
        body = new LinearLayout(this);
        body.setBackgroundColor(pal.bg);
        body.addView(sv, new LinearLayout.LayoutParams(-1, -1));
        if (prefs.buttonHints() && (!Edition.STREAM || com.namulabs.playnow.ui.Bars.padConnected())) {   // button guide at the bottom
            LinearLayout outer = new LinearLayout(this);
            outer.setOrientation(LinearLayout.VERTICAL);
            outer.setBackgroundColor(pal.bg);
            outer.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
            TextView hb = new TextView(this);
            hb.setText(getString(com.limelight.R.string.pn_hints_settings));
            hb.setTextColor(pal.sub);
            hb.setTextSize(13);
            hb.setGravity(Gravity.CENTER);
            hb.setPadding(px(12), px(8), px(12), px(10));
            hb.setBackgroundColor(pal.bg2);
            outer.addView(hb, new LinearLayout.LayoutParams(-1, -2));
            setContentView(outer);
        } else setContentView(body);
        page = wrap;
        com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs);
        if (state == null) com.namulabs.playnow.ui.Motion.screenIn(wrap);
        getWindow().setStatusBarColor(pal.bg);
        getWindow().setNavigationBarColor(pal.bg);
        if (Edition.STREAM) sv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {   // bars and cut-out take some of the width
            int w = Math.min(px(720), r - l);
            if (r - l > 0 && list.getLayoutParams().width != w) list.post(() -> { list.getLayoutParams().width = w; list.requestLayout(); });
        });
        if (Edition.STREAM) com.namulabs.playnow.ui.Bars.normalApp(getWindow(), ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0), dark);
        TextView title = new TextView(this);
        title.setText(titleRes());
        title.setTextSize(28);
        title.setTypeface(pal.title);
        title.setTextColor(pal.text);
        title.setPadding(px(6), px(4), 0, px(8));
        list.addView(title);
        titleView = title;
        build();
        if (categorize()) organize();
        list.post(() -> {
            View f = com.namulabs.playnow.ui.KeyNav.firstFocusable(list);
            if (f != null) f.requestFocus();
        });
    }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs);
    }

    private View page;
    private boolean closing;

    /** Close with the chosen transition style. */
    @Override public void finish() {
        if (!closing) com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.BACK);
        if (closing || page == null || !com.namulabs.playnow.ui.Motion.on()) { super.finish(); return; }
        closing = true;
        com.namulabs.playnow.ui.Motion.screenOut(page, () -> { super.finish(); overridePendingTransition(0, 0); });
    }

    @Override public void startActivity(Intent intent, Bundle options) {
        super.startActivity(intent, options);
        if (intent.getComponent() != null && getPackageName().equals(intent.getComponent().getPackageName()) && com.namulabs.playnow.ui.Motion.on())
            overridePendingTransition(0, 0);
    }

    protected abstract int titleRes();
    protected abstract void build();

    /** Warn when the quick menu shortcut overlaps the Play ↔ Droid shortcut (allowed, but both react). */
    protected void warnComboClash() {
        String w = prefs.comboClash(this);
        if (w == null) return;
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(com.limelight.R.string.pn_combo_dup_title).setMessage(w).setPositiveButton(android.R.string.ok, null).show();
    }

    // PlayNow's settings screens open now; when the last closes the TV home comes back (TV mode)
    private static int shown;
    public static Runnable allGone;
    @Override protected void onStart() { super.onStart(); shown++; }
    @Override protected void onStop() {
        super.onStop();
        shown = Math.max(0, shown - 1);
        if (shown == 0 && allGone != null) { Runnable r = allGone; allGone = null; new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r, 150); }
    }

    @Override protected void onResume() {
        super.onResume();
        Orient.ownResumed(this, prefs.orient(prefs.launcherMode()));   // same rotation as the home: no rotate back and forth
        refresh();
    }

    @Override protected void onPause() {
        super.onPause();
        Orient.ownPaused(this);
    }

    protected void refresh() { for (Runnable r : refreshers) r.run(); }
    /** Runs now and on every refresh (e.g. coming back from an Android settings screen). */
    protected void onRefresh(Runnable r) { refreshers.add(r); r.run(); }

    private boolean remapping;

    @Override public boolean dispatchKeyEvent(KeyEvent ev) {
        if (!remapping) {   // controller button remapping (Settings > Controllers)
            KeyEvent m = PadMap.remap(this, ev);
            if (m == null) return true;
            if (m != ev) { remapping = true; try { return dispatchKeyEvent(m); } finally { remapping = false; } }
        }
        if (ev.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) {
            if (ev.getAction() == KeyEvent.ACTION_UP) finish();
            return true;
        }
        // LB / RB: previous / next category
        if (groups.size() > 1 && (ev.getKeyCode() == KeyEvent.KEYCODE_BUTTON_L1 || ev.getKeyCode() == KeyEvent.KEYCODE_BUTTON_R1)) {
            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                showGroup((current + (ev.getKeyCode() == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : groups.size() - 1)) % groups.size(), true);
                com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE);
            }
            return true;
        }
        if (ev.getAction() == KeyEvent.ACTION_DOWN && KeyEvent.isGamepadButton(ev.getKeyCode()) && list.isInTouchMode()) {
            View f = getCurrentFocus() != null ? getCurrentFocus() : com.namulabs.playnow.ui.KeyNav.firstFocusable(list);
            if (f != null) { f.requestFocusFromTouch(); if (ev.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A) return true; }
        }
        if (ev.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A && ev.getAction() == KeyEvent.ACTION_DOWN && getCurrentFocus() != null) {
            if (ev.getRepeatCount() == 0) getCurrentFocus().performClick();
            return true;
        }
        return super.dispatchKeyEvent(ev);
    }

    // ── categories: one page per header instead of one long list ──
    private ScrollView scroll;
    private LinearLayout body;
    private View titleView;
    private final List<String> groupNames = new ArrayList<>();
    private final List<List<View>> groups = new ArrayList<>();
    private final List<TextView> tabs = new ArrayList<>();
    private int current;
    private static final java.util.Map<String, Integer> remembered = new java.util.HashMap<>();
    private static final Object HEADER = new Object();

    /** Split into category pages (on by default when there are 3+ headers). */
    protected boolean categorize() { return true; }

    private void organize() {
        List<View> all = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) all.add(list.getChildAt(i));
        int headers = 0;
        for (View v : all) if (v.getTag() == HEADER) headers++;
        if (headers < 3) return;
        List<View> cur = null;
        for (View v : all) {
            if (v == titleView) continue;
            if (v.getTag() == HEADER) {
                cur = new ArrayList<>();
                groups.add(cur);
                groupNames.add(((TextView) v).getText().toString());
                continue;   // the tab names it; the page does not repeat it
            }
            if (cur == null) { cur = new ArrayList<>(); groups.add(cur); groupNames.add(getString(titleRes())); }
            cur.add(v);
        }
        list.removeAllViews();
        list.addView(titleView);

        boolean wide = getResources().getConfiguration().screenWidthDp >= 640;
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        bar.setPadding(px(12), px(16), px(12), px(wide ? 24 : 8));
        for (int i = 0; i < groups.size(); i++) {
            final int gi = i;
            TextView t = new TextView(this);
            t.setText(groupNames.get(i));
            t.setTextSize(15);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(px(16), px(12), px(16), px(12));
            t.setFocusable(true);
            t.setClickable(true);
            t.setOnClickListener(v -> { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); showGroup(gi, false); });
            t.setOnFocusChangeListener((v, has) -> { styleTab(gi); if (has) com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE); });
            LinearLayout.LayoutParams lp = wide ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(0, 0, wide ? 0 : px(6), px(wide ? 4 : 0));
            bar.addView(t, lp);
            tabs.add(t);
        }
        body.removeAllViews();
        int railW = Math.min(px(260), getResources().getDisplayMetrics().widthPixels / 3);
        // the page gets only the width left beside the rail (it was sized for the whole screen and spilled over both edges)
        int pageW = wide ? getResources().getDisplayMetrics().widthPixels - railW : getResources().getDisplayMetrics().widthPixels;
        ViewGroup.LayoutParams lpList = list.getLayoutParams();
        lpList.width = Math.min(px(720), pageW);
        list.setLayoutParams(lpList);
        if (wide) {   // a category list on the left, the chosen page on the right
            body.setOrientation(LinearLayout.HORIZONTAL);
            ScrollView rail = new ScrollView(this);
            rail.setBackgroundColor(pal.bg2);
            rail.addView(bar);
            body.addView(rail, new LinearLayout.LayoutParams(railW, -1));
            body.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1));
        } else {      // tabs across the top
            body.setOrientation(LinearLayout.VERTICAL);
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setBackgroundColor(pal.bg2);
            hs.addView(bar);
            body.addView(hs, new LinearLayout.LayoutParams(-1, -2));
            body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        Integer keep = remembered.get(getClass().getName());
        showGroup(keep != null && keep < groups.size() ? keep : 0, false);
    }

    private void styleTab(int i) {
        TextView t = tabs.get(i);
        boolean sel = i == current, foc = t.hasFocus();
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(px(12));
        d.setColor(sel ? (Edition.STREAM ? pal.card : pal.card2) : 0);
        if (foc) d.setStroke(px(3), pal.focus);
        t.setBackground(d);
        t.setTextColor(sel ? pal.text : pal.sub);
        t.setTypeface(sel ? pal.title : pal.body);
    }

    private void showGroup(int i, boolean focusContent) {
        if (groups.isEmpty()) return;
        current = i;
        remembered.put(getClass().getName(), i);
        list.removeAllViews();
        list.addView(titleView);
        for (View v : groups.get(i)) { if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v); list.addView(v); }
        for (int k = 0; k < tabs.size(); k++) styleTab(k);
        scroll.scrollTo(0, 0);
        TextView tab = tabs.get(i);
        // LB / RB: straight into the page; a tab picked with A / touch keeps focus on the tabs
        if (focusContent && !list.isInTouchMode())
            list.post(() -> { View f = com.namulabs.playnow.ui.KeyNav.firstFocusable(list); if (f != null) f.requestFocus(); });
        View p = (View) tab.getParent();
        if (p != null && p.getParent() instanceof android.widget.HorizontalScrollView)
            tab.post(() -> ((android.widget.HorizontalScrollView) p.getParent()).smoothScrollTo(Math.max(0, tab.getLeft() - px(24)), 0));   // after layout: the tab has no place yet when the screen opens
    }

    // ── building blocks ──
    protected void header(int res) { header(getString(res)); }

    protected void header(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setAllCaps(true);
        t.setLetterSpacing(0.08f);
        t.setTextColor(pal.accent);
        t.setPadding(px(8), px(22), 0, px(6));
        t.setTag(HEADER);
        list.addView(t);
    }

    protected LinearLayout rowBase(String title) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(16), px(14), px(16), px(14));
        row.setFocusable(true);
        row.setClickable(true);
        if (Edition.STREAM && android.os.Build.VERSION.SDK_INT >= 26) row.setDefaultFocusHighlightEnabled(false);   // the ring is enough
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(px(14));
        d.setColor(pal.card);
        row.setBackground(d);
        row.setOnFocusChangeListener((v, has) -> { d.setStroke(has ? px(2) : 0, pal.focus); if (has) com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE); });
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTextColor(pal.text);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, px(3), 0, px(3));
        list.addView(row, lp);
        return row;
    }

    protected TextView row(String title, Getter value, View.OnClickListener click) {
        LinearLayout row = rowBase(title);
        if (click != null) { View.OnClickListener c0 = click; click = v -> { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); c0.onClick(v); }; }
        TextView v = new TextView(this);
        v.setTextSize(14);
        v.setTextColor(pal.sub);
        v.setGravity(Gravity.END);
        v.setPadding(px(12), 0, 0, 0);
        if (Edition.STREAM) v.setMaxWidth(px(getResources().getConfiguration().screenWidthDp >= 640 ? 320 : 175));   // upright phones: a long value must leave room for the title
        row.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (value != null) {
            Runnable r = () -> v.setText(value.get());
            refreshers.add(r);
            r.run();
        }
        row.setOnClickListener(click);
        return v;
    }

    protected void row(int title, Getter value, View.OnClickListener click) { row(getString(title), value, click); }

    protected void link(int title, Intent i) {
        row(getString(title) + (Edition.STREAM && i.getComponent() != null ? "  ›" : "  ↗"), null, v -> {
            try { startActivity(i); } catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show(); }
        });
    }

    @SuppressWarnings("UseSwitchCompatOrMaterialCode")
    protected LinearLayout toggle(int title, BoolGetter get, BoolSetter set) {
        LinearLayout row = rowBase(getString(title));
        Switch sw = new Switch(this);
        sw.setFocusable(false);
        sw.setClickable(false);
        row.addView(sw);
        Runnable r = () -> sw.setChecked(get.get());
        refreshers.add(r);
        r.run();
        row.setOnClickListener(v -> { set.set(!get.get()); sw.setChecked(get.get()); com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.TOGGLE); });
        return row;
    }

    protected void choice(int title, String[] labels, String[] values, Getter get, Setter set) {
        row(getString(title), () -> labelFor(labels, values, get.get()), v -> {
            int cur = indexOf(values, get.get());
            dialog().setTitle(title).setSingleChoiceItems(labels, cur, (d, w) -> {
                d.dismiss();
                set.set(values[w]);
                refresh();
            }).show();
        });
    }

    protected void note(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(pal.sub);
        t.setPadding(px(8), px(8), px(8), px(4));
        list.addView(t);
    }

    protected AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, Edition.STREAM ? 0 : dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    static String labelFor(String[] labels, String[] values, String v) {
        int i = indexOf(values, v);
        return i < 0 ? (v == null ? "" : v) : labels[i];
    }

    static int indexOf(String[] values, String v) {
        for (int i = 0; i < values.length; i++) if (values[i].equals(v)) return i;
        return -1;
    }

    protected int px(float v) { return Math.round(v * dp); }
}
