package com.namulabs.playnow;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.limelight.R;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.ui.Glyphs;
import com.namulabs.playnow.ui.TileView;

/**
 * The first Home press while a game or app is open lands here: a side panel ("deck" mode) or a
 * centred live card ("vita" mode) with Resume, Home and quick controls. A second Home press goes home.
 */
public final class QuickMenu {
    public interface Listener {
        void onResumeLast();
        void onGoHome();
        void onForgetLast();
        void onLauncherSettings();
    }

    private final Activity act;
    private final Palette pal;
    private final Listener l;
    private float dp;
    private android.content.Context ui;   // views are made for the screen they show on (phone or TV)
    private FrameLayout overlay;
    private ViewGroup panel;
    private ViewGroup container;

    public QuickMenu(Activity act, Palette pal, Listener l) {
        this.act = act;
        this.pal = pal;
        this.l = l;
        this.dp = act.getResources().getDisplayMetrics().density;
        this.ui = act;
    }

    public boolean showing() { return overlay != null; }

    /** The focused view in the menu's window (the phone's or the TV's) */
    private View focused() { return container != null ? container.findFocus() : act.getCurrentFocus(); }

    public void hide() {
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.BACK);
        if (overlay == null) return;
        View o = overlay;
        overlay = null;
        o.animate().alpha(0f).setDuration(120).withEndAction(() -> container.removeView(o)).start();
    }

    /** @param last the last launched tile (may be null) */
    public void show(ViewGroup container, String mode, Tile last, int battery, boolean tvRemote) {
        ui = container.getContext();
        dp = ui.getResources().getDisplayMetrics().density;
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT);
        if (overlay != null) container.removeView(overlay);
        this.container = container;
        overlay = new FrameLayout(ui);
        overlay.setBackgroundColor(0xA0000000);
        overlay.setClickable(true);
        overlay.setFocusable(false);   // clickable views are focusable by default: keep focus on the menu items
        overlay.setOnClickListener(v -> hide());

        boolean vita = Prefs.HOME_VITA.equals(mode);
        LinearLayout panel = new LinearLayout(ui);
        this.panel = panel;
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setFocusable(false);
        panel.setPadding(px(22), px(20), px(22), px(20));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(pal.card);
        bg.setCornerRadius(vita ? px(28) : 0);
        panel.setBackground(bg);

        // Header: status
        TextView status = text(13, pal.sub);
        status.setText(battery > 0 ? act.getString(R.string.pn_qm_battery, battery) : "");
        panel.addView(status);

        // Now playing card
        if (last != null) {
            LinearLayout now = new LinearLayout(ui);
            now.setGravity(Gravity.CENTER_VERTICAL);
            now.setPadding(0, px(12), 0, px(12));
            TileView.Style st = new TileView.Style();
            st.w = px(vita ? 120 : 64); st.h = st.w; st.radius = px(vita ? 24 : 14); st.label = TileView.Label.NONE; st.focusScale = 1f;
            TileView tv = new TileView(act, pal, st);
            tv.setFocusable(false);
            tv.bind(last);
            now.addView(tv);
            TextView name = text(vita ? 22 : 17, pal.text);
            name.setTypeface(pal.title);
            name.setText(last.title);
            name.setPadding(px(14), 0, 0, 0);
            now.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            panel.addView(now);
            panel.addView(button(act.getString(R.string.pn_qm_resume, last.title), 'K', true, v -> { hide(); l.onResumeLast(); }));
        }
        recentRow(panel);
        panel.addView(button(act.getString(R.string.pn_qm_home), 'H', last == null, v -> { hide(); l.onGoHome(); }));
        if (Edition.HOME) {   // Play ↔ Droid and "exit CouchOn (normal home)": launcher editions only
            boolean droidNow = Prefs.DROID.equals(new Prefs(act).launcherMode());
            panel.addView(button(act.getString(droidNow ? R.string.pn_droid_to_play : R.string.pn_droid_to_droid), droidNow ? 'G' : 'A', false,
                    v -> { hide(); if (act instanceof LauncherActivity) ((LauncherActivity) act).toggleMode(); }));
            panel.addView(button(act.getString(R.string.pn_exit_title), 'X', false, v -> { hide(); ExitHome.show(act); }));
        }

        // Quick controls
        LinearLayout quick = new LinearLayout(ui);
        quick.setPadding(0, px(8), 0, px(4));
        quick.addView(round('W', R.string.pn_qm_wifi, v -> openWifi()));
        quick.addView(round('B', R.string.pn_qm_bt, v -> start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))));
        quick.addView(round('N', R.string.pn_qm_notifications, v -> expandNotifications()));
        quick.addView(round('O', R.string.pn_sec_settings, v -> { hide(); l.onLauncherSettings(); }));
        quick.addView(round('A', R.string.pn_qm_settings, v -> start(new Intent(act, SystemSettingsActivity.class))));
        panel.addView(quick);

        panel.addView(label(R.string.pn_qm_volume));
        panel.addView(volumeBar());
        panel.addView(label(R.string.pn_qm_brightness));
        panel.addView(brightnessBar());

        if (last != null) {
            TextView forget = text(13, pal.sub);
            forget.setText("✕  " + act.getString(R.string.pn_qm_close_app, last.title));
            forget.setPadding(px(4), px(14), 0, px(4));
            forget.setFocusable(true);
            forget.setOnClickListener(v -> { hide(); l.onForgetLast(); });
            panel.addView(forget);
        }
        TextView hint = text(12, pal.sub);
        hint.setSingleLine(false);
        hint.setText(tvRemote ? act.getString(R.string.pn_tv_remote_hint) : act.getString(R.string.pn_qm_hint));
        hint.setPadding(px(4), px(12), 0, 0);
        panel.addView(hint);

        ScrollView sv = new ScrollView(ui);
        sv.addView(panel);
        FrameLayout.LayoutParams lp;
        if (vita) {
            lp = new FrameLayout.LayoutParams(Math.min(px(560), Math.round(ui.getResources().getDisplayMetrics().widthPixels * 0.86f)), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER;
            com.namulabs.playnow.ui.Motion.panelIn(sv, false, 0);
        } else {
            lp = new FrameLayout.LayoutParams(px(340), ViewGroup.LayoutParams.MATCH_PARENT);
            lp.gravity = Gravity.END;
            com.namulabs.playnow.ui.Motion.panelIn(sv, true, px(340));
        }
        overlay.addView(sv, lp);
        overlay.setAlpha(0f);
        container.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.animate().alpha(1f).setDuration(140).start();
        panel.post(() -> {
            View first = com.namulabs.playnow.ui.KeyNav.firstFocusable(panel);
            if (first != null) first.requestFocusFromTouch();   // works even when the screen is in touch mode
        });
    }

    /** Back / B closes. */
    public boolean onKey(KeyEvent ev) {
        if (overlay == null) return false;
        int c = ev.getKeyCode();
        if (c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_BUTTON_B) {
            if (ev.getAction() == KeyEvent.ACTION_UP) hide();
            return true;
        }
        if (c == KeyEvent.KEYCODE_BUTTON_START || c == KeyEvent.KEYCODE_MENU) {
            // close on press; the release of the press that opened the menu is ignored
            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) hide();
            return true;
        }
        // Gamepad / D-pad / stick (the stick arrives as D-pad keys): move only inside the menu, never to the launcher behind it
        int dir = c == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : c == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : c == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : c == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        boolean ok = c == KeyEvent.KEYCODE_BUTTON_A || c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER;
        // X / Y on a recent app closes it
        if ((c == KeyEvent.KEYCODE_BUTTON_X || c == KeyEvent.KEYCODE_BUTTON_Y || c == KeyEvent.KEYCODE_DEL || c == KeyEvent.KEYCODE_FORWARD_DEL)
                && focused() != null && focused().getTag() instanceof RecentTag) {
            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) closeRecent(focused());
            return true;
        }
        if (c == KeyEvent.KEYCODE_BUTTON_X || c == KeyEvent.KEYCODE_BUTTON_Y) return true;   // nothing else uses them here
        if (dir == 0 && !ok) return false;
        View cur = focused();
        boolean inside = cur != null && isInside(cur);
        if (!inside) {
            if (ev.getAction() == KeyEvent.ACTION_DOWN) {
                View first = com.namulabs.playnow.ui.KeyNav.firstFocusable(panel);
                if (first != null) first.requestFocusFromTouch();
            }
            return true;
        }
        if (ok) {
            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); cur.performClick(); }
            return true;
        }
        // sliders take left / right themselves
        if (cur instanceof android.widget.SeekBar && (dir == View.FOCUS_LEFT || dir == View.FOCUS_RIGHT)) return false;
        if (ev.getAction() == KeyEvent.ACTION_DOWN) {
            View next = android.view.FocusFinder.getInstance().findNextFocus(panel, cur, dir);
            if (next != null) { next.requestFocus(dir); com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE); }
        }
        return true;
    }

    // ── Recent apps ──
    private static final class RecentTag { final String pkg; RecentTag(String p) { pkg = p; } }
    private LinearLayout recentList;
    private View recentBlock;

    private void recentRow(LinearLayout panel) {
        java.util.List<String> pkgs = Recents.list(act, 10);
        LinearLayout block = new LinearLayout(ui);
        block.setOrientation(LinearLayout.VERTICAL);
        recentBlock = block;
        LinearLayout head = new LinearLayout(ui);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = label(R.string.pn_qm_recent);
        head.addView(h, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView all = text(13, pal.accent);
        all.setText(R.string.pn_qm_close_all);
        all.setPadding(px(10), px(10), px(4), px(2));
        all.setFocusable(true);
        all.setClickable(true);
        all.setOnFocusChangeListener((v, has) -> all.setTextColor(has ? pal.focus : pal.accent));
        all.setOnClickListener(v -> {
            for (String p : Recents.list(act, 10)) Recents.close(act, p);
            l.onForgetLast();
            android.widget.Toast.makeText(act, R.string.pn_qm_closed_all, android.widget.Toast.LENGTH_SHORT).show();
            block.setVisibility(View.GONE);
            View f = com.namulabs.playnow.ui.KeyNav.firstFocusable(panel);
            if (f != null) f.requestFocus();
        });
        block.addView(head);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ui);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFocusable(false);
        LinearLayout row = new LinearLayout(ui);
        recentList = row;
        row.setPadding(0, px(6), 0, px(2));
        for (String p : pkgs) row.addView(recentItem(p));
        if (!pkgs.isEmpty()) {   // "close all" at the end of the row, so focus starts on the newest app
            all.setGravity(Gravity.CENTER);
            row.addView(all, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(70)));
        }
        hs.addView(row);
        block.addView(hs);
        TextView hint = text(11, pal.sub);
        hint.setText(R.string.pn_qm_recent_hint);
        hint.setPadding(px(4), px(2), 0, px(6));
        block.addView(hint);
        if (pkgs.isEmpty()) {
            TextView none = text(13, pal.sub);
            none.setText(Recents.usageAllowed(act) ? R.string.pn_qm_recent_none : R.string.pn_qm_recent_usage);
            none.setSingleLine(false);
            none.setPadding(px(4), px(4), 0, px(6));
            if (!Recents.usageAllowed(act)) {
                none.setFocusable(true);
                none.setClickable(true);
                none.setOnFocusChangeListener((v, has) -> none.setTextColor(has ? pal.focus : pal.sub));
                none.setOnClickListener(v -> start(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
            }
            block.removeView(hs);
            block.removeView(hint);
            block.addView(none);
        }
        panel.addView(block);
    }

    private View recentItem(String pkg) {
        LinearLayout it = new LinearLayout(ui);
        it.setOrientation(LinearLayout.VERTICAL);
        it.setGravity(Gravity.CENTER_HORIZONTAL);
        it.setPadding(px(6), px(6), px(6), px(6));
        it.setFocusable(true);
        it.setClickable(true);
        it.setTag(new RecentTag(pkg));
        ImageView ic = new ImageView(ui);
        ic.setImageDrawable(Recents.icon(act, pkg));
        it.addView(ic, new LinearLayout.LayoutParams(px(46), px(46)));
        TextView t = text(11, pal.text);
        t.setText(Recents.label(act, pkg));
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(4), 0, 0);
        it.addView(t, new LinearLayout.LayoutParams(px(64), ViewGroup.LayoutParams.WRAP_CONTENT));
        GradientDrawable d = new GradientDrawable();
        d.setColor(0);
        d.setCornerRadius(px(12));
        it.setBackground(d);
        it.setOnFocusChangeListener((v, has) -> { d.setColor(has ? pal.card2 : 0); d.setStroke(has ? px(3) : 0, pal.focus); });
        it.setOnClickListener(v -> {
            hide();
            if (!Recents.open(act, pkg)) android.widget.Toast.makeText(act, R.string.pn_qm_recent_fail, android.widget.Toast.LENGTH_SHORT).show();
        });
        it.setOnLongClickListener(v -> { closeRecent(v); return true; });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, px(4), 0);
        it.setLayoutParams(lp);
        return it;
    }

    private void closeRecent(View v) {
        String pkg = ((RecentTag) v.getTag()).pkg;
        Recents.close(act, pkg);
        if (act instanceof LauncherActivity) ((LauncherActivity) act).closedApp(pkg);
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.BACK);
        android.widget.Toast.makeText(act, act.getString(R.string.pn_qm_closed, Recents.label(act, pkg)), android.widget.Toast.LENGTH_SHORT).show();
        int i = recentList.indexOfChild(v);
        recentList.removeView(v);
        if (recentList.getChildCount() > 0 && recentList.getChildAt(0).getTag() instanceof RecentTag) recentList.getChildAt(Math.min(i, recentList.getChildCount() - 1)).requestFocus();
        else {
            recentBlock.setVisibility(View.GONE);
            View f = com.namulabs.playnow.ui.KeyNav.firstFocusable(panel);
            if (f != null) f.requestFocus();
        }
    }

    private boolean isInside(View v) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == panel) return true;
        return false;
    }

    private View button(String s, char glyph, boolean primary, View.OnClickListener click) {
        LinearLayout b = new LinearLayout(ui);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(px(14), px(12), px(14), px(12));
        b.setFocusable(true);
        b.setClickable(true);
        ImageView ic = new ImageView(ui);
        ic.setImageDrawable(Glyphs.icon(glyph, primary ? 0xFFFFFFFF : pal.text));
        b.addView(ic, new LinearLayout.LayoutParams(px(22), px(22)));
        TextView t = text(16, primary ? 0xFFFFFFFF : pal.text);
        t.setText(s);
        t.setPadding(px(12), 0, 0, 0);
        b.addView(t);
        GradientDrawable d = primary ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{pal.accent, pal.accent2}) : new GradientDrawable();
        if (!primary) d.setColor(pal.card2);
        d.setCornerRadius(px(14));
        b.setBackground(d);
        b.setOnFocusChangeListener((v, has) -> d.setStroke(has ? px(3) : 0, pal.focus));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, px(4), 0, px(4));
        b.setLayoutParams(lp);
        return b;
    }

    private View round(char glyph, int label, View.OnClickListener click) {
        ImageView b = new ImageView(ui);
        int p = px(12);
        b.setPadding(p, p, p, p);
        b.setImageDrawable(Glyphs.icon(glyph, pal.text));
        b.setContentDescription(act.getString(label));
        b.setFocusable(true);
        b.setClickable(true);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(pal.card2);
        b.setBackground(d);
        b.setOnFocusChangeListener((v, has) -> d.setStroke(has ? px(3) : 0, pal.focus));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(48), px(48));
        lp.setMargins(0, 0, px(8), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView label(int res) {
        TextView t = text(13, pal.sub);
        t.setText(res);
        t.setPadding(px(4), px(10), 0, 0);
        return t;
    }

    private SeekBar volumeBar() {
        AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
        SeekBar sb = new SeekBar(act);
        sb.setMax(am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        sb.setProgress(am.getStreamVolume(AudioManager.STREAM_MUSIC));
        sb.setKeyProgressIncrement(1);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { if (user) am.setStreamVolume(AudioManager.STREAM_MUSIC, v, AudioManager.FLAG_PLAY_SOUND); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        return sb;
    }

    private SeekBar brightnessBar() {
        SeekBar sb = new SeekBar(act);
        sb.setMax(255);
        sb.setKeyProgressIncrement(16);
        try { sb.setProgress(Settings.System.getInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS)); } catch (Exception ignored) {}
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            boolean asked;
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                if (Build.VERSION.SDK_INT >= 23 && !Settings.System.canWrite(act)) {
                    if (!asked) {
                        asked = true;
                        start(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:" + act.getPackageName())));
                    }
                    return;
                }
                try {
                    Settings.System.putInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    Settings.System.putInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(4, v));
                } catch (Exception ignored) {}
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        return sb;
    }

    private void openWifi() {
        if (Build.VERSION.SDK_INT >= 29) start(new Intent(Settings.Panel.ACTION_WIFI));
        else start(new Intent(Settings.ACTION_WIFI_SETTINGS));
    }

    /** Pull down the notification shade (works on most devices; falls back to notification settings). */
    @SuppressWarnings({"WrongConstant", "JavaReflectionMemberAccess"})
    private void expandNotifications() {
        try {
            Object sb = act.getSystemService("statusbar");
            sb.getClass().getMethod("expandNotificationsPanel").invoke(sb);
            hide();
        } catch (Throwable t) {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, act.getPackageName());
            start(i);
        }
    }

    private void start(Intent i) {
        try { act.startActivity(i); } catch (Exception e) {
            try { act.startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
        }
    }

    private TextView text(float sp, int color) {
        TextView t = new TextView(ui);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private int px(float v) { return Math.round(v * dp); }
}
