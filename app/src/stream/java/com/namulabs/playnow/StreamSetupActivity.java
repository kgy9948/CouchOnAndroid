package com.namulabs.playnow;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.namulabs.playnow.ui.Bars;
import com.namulabs.playnow.ui.BootView;
import com.namulabs.playnow.ui.KeyNav;
import com.namulabs.playnow.ui.Motion;
import com.namulabs.playnow.ui.Sfx;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** First start, three short steps: language and theme, a PC, the picture quality. Each can be skipped. */
public class StreamSetupActivity extends Activity implements StreamPcs.Ui {
    private static final int STEPS = 3;
    private static final String STATE_STEP = "step";

    private Prefs prefs;
    private Palette pal;
    private boolean dark;
    private int step;
    private LinearLayout root, body, foot;   // the page scrolls, its Back / Next stay in view
    private StreamPcs pcs;
    // step 2
    private LinearLayout found;
    private TextView foundNote;
    private final Map<String, TextView> rows = new HashMap<>();

    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(Lang.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        prefs = new Prefs(this);
        dark = prefs.dark(this);
        setTheme(dark ? R.style.PlayNow_Settings : R.style.PlayNow_Settings_Light);
        super.onCreate(state);
        pal = Palette.of(Prefs.SKIN_PLAYNOW, dark);
        Motion.init(this, prefs.motion());
        Sfx.init(this);
        pcs = new StreamPcs(this, this);
        boolean first = !prefs.setupDone();
        if (state != null) step = state.getInt(STATE_STEP);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        body = new StreamUi.Narrow(this, 520);
        body.setPadding(px(24), px(20), px(24), px(20));
        center.addView(body, new LinearLayout.LayoutParams(-1, -2));
        sv.addView(center, new ScrollView.LayoutParams(-1, -2));
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(pal.bg);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        foot = new StreamUi.Narrow(this, 520);
        foot.setPadding(px(24), px(10), px(24), px(16));
        root.addView(foot, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        Bars.normalApp(getWindow(), root, dark);
        show(step, false);
        if (state == null && first && prefs.bootAnim()) BootView.play(this, Prefs.SKIN_PLAYNOW, pal, false);
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putInt(STATE_STEP, step); }
    @Override protected void onResume() { super.onResume(); pcs.resume(); }
    @Override protected void onPause() { super.onPause(); pcs.pause(); }
    @Override protected void onDestroy() { super.onDestroy(); pcs.destroy(); }

    private void show(int s, boolean animate) {
        step = s;
        body.removeAllViews();
        rows.clear();
        found = null;

        TextView n = StreamUi.text(this, pal, 13, pal.accent);
        n.setTypeface(pal.title);
        n.setText(getString(R.string.st_s_step, s + 1, STEPS));
        body.addView(n);
        TextView t = StreamUi.text(this, pal, 27, pal.text);
        t.setTypeface(pal.title);
        t.setText(s == 0 ? R.string.st_s_title : s == 1 ? R.string.st_s_pc : R.string.st_s_quality);
        t.setPadding(0, px(8), 0, 0);
        t.setLineSpacing(0, 1.1f);
        body.addView(t);
        TextView sub = StreamUi.text(this, pal, 15, pal.sub);
        sub.setLineSpacing(0, 1.25f);
        sub.setPadding(0, px(8), 0, px(8));
        body.addView(sub);

        if (s == 0) {
            sub.setText(R.string.st_s_sub);
            boolean tall = getResources().getConfiguration().screenHeightDp >= 600;
            if (tall) { LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, px(150)); ap.topMargin = px(8); body.addView(new StreamArt(this, pal), ap); }
            label(R.string.st_o_lang);
            chips(new String[]{getString(R.string.st_s_auto), "한국어", "English"}, new String[]{"system", "ko", "en"}, prefs.lang(), v -> {
                StreamOptionsActivity.language(PreferenceManager.getDefaultSharedPreferences(this), prefs, v);
                recreate();
            });
            label(R.string.st_o_theme);
            chips(new String[]{getString(R.string.st_s_auto), getString(R.string.st_o_dark), getString(R.string.st_o_light)}, new String[]{"auto", "dark", "light"}, prefs.theme(), v -> {
                prefs.theme(v);
                recreate();
            });
        } else if (s == 1) {
            foundNote = sub;
            found = new LinearLayout(this);
            found.setOrientation(LinearLayout.VERTICAL);
            body.addView(found, new LinearLayout.LayoutParams(-1, -2));
            option(body, getString(R.string.st_by_address), null, false, v -> pcs.addByAddress());
            option(body, getString(R.string.st_by_code), null, false, v -> StreamHomeActivity.askCode(this, pcs));
            option(body, getString(R.string.st_get_pc_app), getString(R.string.st_empty_1), false, v -> StreamHomeActivity.pcApp(this));
            changed();
        } else {
            sub.setText(R.string.st_s_quality_sub);
            SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
            String cur = sp.getString("list_resolution", "") + "|" + sp.getString("list_fps", "") + "|" + sp.getInt("seekbar_bitrate_kbps", 0);
            String nat = nativeRes(), hz = String.valueOf(maxHz());
            Object[][] q = {{R.string.st_s_q_low, "1280x720", "60", 10000}, {R.string.st_s_q_mid, "1920x1080", "60", 20000}, {R.string.st_s_q_high, nat, hz, 60000}};
            boolean any = false;
            for (Object[] o : q) any |= cur.equals(o[1] + "|" + o[2] + "|" + o[3]);
            for (int i = 0; i < q.length; i++) {
                Object[] o = q[i];
                boolean on = any ? cur.equals(o[1] + "|" + o[2] + "|" + o[3]) : i == 1;
                if (on && !any) quality(sp, o);   // nothing chosen yet: balanced
                option(body, getString((int) o[0]), String.valueOf(o[1]).replace("x", " × ") + " · " + o[2] + " fps · " + (int) o[3] / 1000 + " Mbps", on, v -> { quality(sp, o); show(2, false); });
            }
        }

        LinearLayout nav = new LinearLayout(this);
        foot.removeAllViews();
        nav.addView(StreamUi.button(this, pal, getString(s == 0 ? R.string.st_s_skip : R.string.st_s_prev), StreamUi.TONAL, v -> { if (step == 0) done(); else show(step - 1, true); }),
                new LinearLayout.LayoutParams(0, px(50), 1));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, px(50), 1.6f);
        np.leftMargin = px(10);
        TextView next = StreamUi.button(this, pal, getString(s == STEPS - 1 ? R.string.st_s_done : R.string.st_s_next), StreamUi.PRIMARY, v -> { if (step == STEPS - 1) done(); else show(step + 1, true); });
        nav.addView(next, np);
        foot.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        ((ScrollView) ((View) body.getParent()).getParent()).scrollTo(0, 0);
        if (animate) Motion.screenIn(body);
        if (!body.isInTouchMode()) next.post(next::requestFocus);
    }

    private static void quality(SharedPreferences sp, Object[] o) {
        sp.edit().putString("list_resolution", (String) o[1]).putString("list_fps", (String) o[2]).putInt("seekbar_bitrate_kbps", (int) o[3]).putString("video_format", "auto").apply();
    }

    // ── step 2: PCs of this network ──
    @Override public void changed() {
        if (found == null || isFinishing()) return;
        List<ComputerDetails> list = pcs.source.computers();
        for (ComputerDetails d : list) {
            TextView st = rows.get(d.uuid);
            if (st == null) {
                st = option(found, d.name, " ", false, v -> { ComputerDetails now = pcs.source.computer(d.uuid); if (now != null && StreamPcs.online(now) && !StreamPcs.paired(now)) pcs.pair(now, null, null, null); });
                rows.put(d.uuid, st);
            }
            StreamUi.set(st, StreamPcs.online(d) ? getString(StreamPcs.paired(d) ? R.string.st_s_ready : R.string.st_need_pair)
                    : getString(d.state == ComputerDetails.State.UNKNOWN ? R.string.st_checking : R.string.st_offline));
        }
        StreamUi.set(foundNote, getString(list.isEmpty() ? R.string.st_s_pc_none : R.string.st_s_pc_found));
    }
    @Override public void openApps(String uuid) {}

    // ── pieces ──
    private void label(int res) {
        TextView t = StreamUi.text(this, pal, 14, pal.sub);
        t.setText(res);
        t.setPadding(px(2), px(18), 0, px(8));
        body.addView(t);
    }

    private interface Pick { void pick(String v); }

    private void chips(String[] labels, String[] values, String cur, Pick p) {
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        for (int i = 0; i < labels.length; i++) {
            String v = values[i];
            TextView b = StreamUi.button(this, pal, labels[i], v.equals(cur) ? StreamUi.PRIMARY : StreamUi.TONAL, x -> { if (!v.equals(cur)) p.pick(v); });
            StreamUi.fit(b);
            b.setSelected(v.equals(cur));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(48), 1);
            if (i > 0) lp.leftMargin = px(8);
            row.addView(b, lp);
        }
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** A card row with a title and a second line; returns the second line. */
    private TextView option(ViewGroup to, String title, String sub, boolean on, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setMinimumHeight(px(56));
        c.setPadding(px(18), px(12), px(18), px(12));
        android.graphics.drawable.GradientDrawable g = StreamUi.round(this, on ? Palette.alpha(pal.accent, dark ? 0.16f : 0.08f) : pal.card, 16);
        g.setStroke(px(on ? 2 : 1), on ? pal.accent : pal.line);
        c.setBackground(StreamUi.ripple(this, pal, g, 16));
        TextView t = StreamUi.text(this, pal, 16, pal.text);
        t.setTypeface(pal.title);
        t.setText(title);
        c.addView(t);
        TextView s = StreamUi.text(this, pal, 14, pal.sub);
        if (sub != null) {
            s.setText(sub);
            s.setLineSpacing(0, 1.2f);
            s.setPadding(0, px(5), 0, 0);
            c.addView(s);
        }
        c.setSelected(on);
        StreamUi.press(c, pal, 16, click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = px(10);
        to.addView(c, lp);
        return s;
    }

    @SuppressWarnings("deprecation")
    private String nativeRes() {
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        return Math.max(m.widthPixels, m.heightPixels) + "x" + Math.min(m.widthPixels, m.heightPixels);
    }

    @SuppressWarnings("deprecation")
    private int maxHz() {
        float h = 60;
        for (float r : getWindowManager().getDefaultDisplay().getSupportedRefreshRates()) h = Math.max(h, r);
        return Math.round(h);
    }

    private void done() {
        prefs.setupDone(true);
        finish();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent ev) {
        int k = ev.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_B) { if (ev.getAction() == KeyEvent.ACTION_UP) onBackPressed(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_A) {
            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                View f = getCurrentFocus();
                if (f == null || body.isInTouchMode()) { View v = KeyNav.firstFocusable(root); if (v != null) v.requestFocusFromTouch(); }
                else f.performClick();
            }
            return true;
        }
        return super.dispatchKeyEvent(ev);
    }

    @Override public void onBackPressed() {
        if (step > 0) show(step - 1, true);
        else done();
    }

    private int px(float v) { return StreamUi.px(this, v); }
}
