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
        if (prefs.buttonHints()) {   // button guide at the bottom
            LinearLayout outer = new LinearLayout(this);
            outer.setOrientation(LinearLayout.VERTICAL);
            outer.setBackgroundColor(pal.bg);
            outer.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
            TextView hb = new TextView(this);
            hb.setText(getString(com.limelight.R.string.pn_hints_settings));
            hb.setTextColor(pal.sub);
            hb.setTextSize(13);
            hb.setGravity(Gravity.CENTER);
            hb.setPadding(px(12), px(8), px(12), px(10));
            hb.setBackgroundColor(pal.bg2);
            outer.addView(hb, new LinearLayout.LayoutParams(-1, -2));
            setContentView(outer);
        } else setContentView(sv);
        page = wrap;
        com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs);
        if (state == null) com.namulabs.playnow.ui.Motion.screenIn(wrap);
        getWindow().setStatusBarColor(pal.bg);
        getWindow().setNavigationBarColor(pal.bg);
        TextView title = new TextView(this);
        title.setText(titleRes());
        title.setTextSize(28);
        title.setTypeface(pal.title);
        title.setTextColor(pal.text);
        title.setPadding(px(6), px(4), 0, px(8));
        list.addView(title);
        build();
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

    @Override protected void onResume() {
        super.onResume();
        refresh();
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
        list.addView(t);
    }

    protected LinearLayout rowBase(String title) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(16), px(14), px(16), px(14));
        row.setFocusable(true);
        row.setClickable(true);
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
        row(getString(title) + "  ↗", null, v -> {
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
        return new AlertDialog.Builder(this, dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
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
