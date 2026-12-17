package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.IBinder;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.utils.ServerHelper;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * "Connect by IP" as a PlayNow popup over the current screen (replaces Moonlight's Add PC screen):
 * address field, a keypad that works with a gamepad, recent addresses, progress and errors in place.
 */
public final class AddPcSheet {
    public interface Added { void added(ComputerDetails pc); }

    private AddPcSheet() {}

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("playnow_recent_pcs", Context.MODE_PRIVATE); }

    static List<String> recent(Context c) {
        String s = sp(c).getString("list", "");
        List<String> l = new ArrayList<>();
        for (String x : s.split("\n")) if (!x.trim().isEmpty()) l.add(x.trim());
        return l;
    }

    static void remember(Context c, String addr) {
        List<String> l = recent(c);
        l.remove(addr);
        l.add(0, addr);
        while (l.size() > 5) l.remove(l.size() - 1);
        sp(c).edit().putString("list", android.text.TextUtils.join("\n", l)).apply();
    }

    static Uri parse(String raw) {
        Uri u = Uri.parse("art://" + raw);
        if (u.getHost() != null && !u.getHost().isEmpty()) return u;
        u = Uri.parse("art://[" + raw + "]");
        return u.getHost() != null && !u.getHost().isEmpty() ? u : null;
    }

    /** PlayNow look: card background, focus ring, press sound */
    private static void style(View v, Palette pal, float dp, int fill, float radius) {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(radius * dp);
        v.setBackground(bg);
        v.setFocusable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
        v.setOnFocusChangeListener((x, has) -> {
            bg.setStroke(has ? Math.round(2.5f * dp) : 0, pal.focus);
            x.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(100).start();
        });
    }

    public static void show(Activity a, AlertDialog.Builder builder, Added onAdded) {
        float dp = a.getResources().getDisplayMetrics().density;
        Prefs prefs = new Prefs(a);
        Palette pal = Palette.of(prefs.skin(), prefs.dark(a));
        boolean land = a.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * dp);
        box.setPadding(0, 0, 0, 0);

        TextView title = new TextView(a);
        title.setText(R.string.pn_add_pc);
        title.setTextColor(pal.text);
        title.setTypeface(pal.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        box.addView(title);
        TextView sub = new TextView(a);
        sub.setText(R.string.pn_addpc_sub);
        sub.setTextColor(pal.sub);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, (int) (2 * dp), 0, (int) (14 * dp));
        box.addView(sub);

        EditText addr = new EditText(a);
        addr.setHint(R.string.pn_addpc_hint);
        addr.setSingleLine(true);
        addr.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        addr.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        addr.setShowSoftInputOnFocus(false);   // the keypad below; "abc" opens the system keyboard
        addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        addr.setTextColor(pal.text);
        addr.setHintTextColor(pal.sub);
        addr.setTypeface(android.graphics.Typeface.MONOSPACE);
        addr.setPadding((int) (18 * dp), (int) (14 * dp), (int) (18 * dp), (int) (14 * dp));
        style(addr, pal, dp, pal.card, 16);
        addr.setOnFocusChangeListener(null);
        { android.graphics.drawable.GradientDrawable ab = (android.graphics.drawable.GradientDrawable) addr.getBackground(); ab.setStroke((int) (2 * dp), pal.accent); }
        box.addView(addr);

        TextView status = new TextView(a);
        status.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        status.setTextColor(pal.sub);
        ProgressBar spin = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        spin.setIndeterminate(true);
        spin.setVisibility(View.GONE);
        box.addView(spin);
        box.addView(status);

        // keypad: works with D-pad / A, and with touch
        GridLayout keys = new GridLayout(a);
        keys.setColumnCount(4);
        String[] k = {"1", "2", "3", "⌫", "4", "5", "6", ".", "7", "8", "9", ":", "abc", "0", "✕", "OK"};
        List<Button> keyButtons = new ArrayList<>();
        for (String s : k) {
            Button b = new Button(a, null, 0);
            b.setText(s);
            b.setAllCaps(false);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, s.length() > 1 && !"OK".equals(s) ? 15 : 22);
            b.setTypeface(pal.title);
            b.setGravity(Gravity.CENTER);
            boolean ok = "OK".equals(s), fn = "⌫".equals(s) || "✕".equals(s) || "abc".equals(s);
            b.setTextColor(ok ? 0xFFFFFFFF : fn ? pal.accent : pal.text);
            style(b, pal, dp, ok ? pal.accent : fn ? pal.card2 : pal.card, 14);
            if (ok) { android.graphics.drawable.GradientDrawable gd = (android.graphics.drawable.GradientDrawable) b.getBackground(); gd.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TL_BR); gd.setColors(new int[]{pal.accent, pal.accent2}); }
            b.setStateListAnimator(null);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.height = (int) ((land ? 52 : 58) * dp);
            lp.setMargins((int) (4 * dp), (int) (4 * dp), (int) (4 * dp), (int) (4 * dp));
            b.setLayoutParams(lp);
            keys.addView(b);
            keyButtons.add(b);
        }

        // recent addresses: chips
        List<String> rec = recent(a);
        if (!rec.isEmpty()) {
            TextView h = new TextView(a);
            h.setText(R.string.pn_addpc_recent);
            h.setTextColor(pal.accent);
            h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            h.setPadding((int) (2 * dp), (int) (8 * dp), 0, (int) (6 * dp));
            box.addView(h);
            LinearLayout chips = new LinearLayout(a);
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(chips);
            for (String r : rec) {
                TextView b = new TextView(a);
                b.setText(r);
                b.setTextColor(pal.text);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                b.setPadding((int) (14 * dp), (int) (8 * dp), (int) (14 * dp), (int) (8 * dp));
                style(b, pal, dp, pal.card2, 18);
                b.setClickable(true);
                b.setOnClickListener(v -> { addr.setText(r); addr.setSelection(r.length()); com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE); });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                clp.rightMargin = (int) (8 * dp);
                chips.addView(b, clp);
            }
            box.addView(hs);
        }

        // connect / cancel
        LinearLayout btns = new LinearLayout(a);
        btns.setPadding(0, (int) (16 * dp), 0, 0);
        TextView cancel = new TextView(a), connect = new TextView(a);
        cancel.setText(android.R.string.cancel); connect.setText(R.string.pn_addpc_connect);
        for (TextView b : new TextView[]{cancel, connect}) {
            b.setGravity(Gravity.CENTER);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            b.setTypeface(pal.title);
            b.setPadding(0, (int) (13 * dp), 0, (int) (13 * dp));
            b.setClickable(true);
        }
        cancel.setTextColor(pal.text);
        style(cancel, pal, dp, pal.card2, 16);
        connect.setTextColor(0xFFFFFFFF);
        style(connect, pal, dp, pal.accent, 16);
        { android.graphics.drawable.GradientDrawable gd = (android.graphics.drawable.GradientDrawable) connect.getBackground(); gd.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TL_BR); gd.setColors(new int[]{pal.accent, pal.accent2}); }
        btns.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
        View sp = new View(a);
        btns.addView(sp, new LinearLayout.LayoutParams((int) (10 * dp), 1));
        btns.addView(connect, new LinearLayout.LayoutParams(0, -2, 1.4f));
        box.addView(btns);

        TextView keysHint = new TextView(a);
        keysHint.setText(R.string.pn_addpc_keys_hint);
        keysHint.setTextColor(pal.sub);
        keysHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        keysHint.setPadding(0, (int) (10 * dp), 0, 0);
        box.addView(keysHint);

        // layout: landscape = form | keypad, portrait = form over keypad
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setPadding(pad + (int) (4 * dp), pad, pad + (int) (4 * dp), pad);
        android.graphics.drawable.GradientDrawable cardBg = new android.graphics.drawable.GradientDrawable();
        cardBg.setColor(pal.bg2);
        cardBg.setCornerRadius(28 * dp);
        body.setBackground(cardBg);
        body.addView(box, land ? new LinearLayout.LayoutParams(0, -2, 1.1f) : new LinearLayout.LayoutParams(-1, -2));
        View gap = new View(a);
        body.addView(gap, land ? new LinearLayout.LayoutParams((int) (20 * dp), 1) : new LinearLayout.LayoutParams(1, (int) (14 * dp)));
        body.addView(keys, land ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-1, -2));
        body.setClickable(true);

        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.setFillViewport(true);
        android.widget.FrameLayout scrim = new android.widget.FrameLayout(a);
        scrim.setBackgroundColor(0xB0000000);
        android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
                Math.min(a.getResources().getDisplayMetrics().widthPixels - (int) (24 * dp), (int) ((land ? 860 : 520) * dp)), -2, Gravity.CENTER);
        scrim.addView(body, blp);
        sv.addView(scrim);
        android.app.Dialog dlg = new android.app.Dialog(a, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        dlg.setContentView(sv);
        scrim.setOnClickListener(v -> dlg.dismiss());
        cancel.setOnClickListener(v -> { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.BACK); dlg.dismiss(); });

        final ComputerManagerService.ComputerManagerBinder[] binder = new ComputerManagerService.ComputerManagerBinder[1];
        ServiceConnection conn = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName n, IBinder s) { binder[0] = (ComputerManagerService.ComputerManagerBinder) s; }
            @Override public void onServiceDisconnected(ComponentName n) { binder[0] = null; }
        };
        a.bindService(new Intent(a, ComputerManagerService.class), conn, Context.BIND_AUTO_CREATE);
        dlg.setOnDismissListener(d -> { try { a.unbindService(conn); } catch (Exception ignored) {} });

        boolean[] busy = {false};
        Runnable go = () -> {
            if (busy[0]) return;
            String raw = addr.getText().toString().trim();
            Uri uri = parse(raw);
            if (raw.isEmpty() || uri == null) { status.setText(R.string.pn_addpc_bad); com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.ERROR); return; }
            if (binder[0] == null) { status.setText(R.string.pn_addpc_wait); return; }
            busy[0] = true;
            spin.setVisibility(View.VISIBLE);
            status.setText(a.getString(R.string.pn_addpc_trying, raw));
            for (Button b : keyButtons) b.setEnabled(false);
            ComputerManagerService.ComputerManagerBinder bb = binder[0];
            new Thread(() -> {
                String err = null;
                ComputerDetails d = new ComputerDetails();
                try {
                    int port = uri.getPort() == -1 ? NvHTTP.DEFAULT_HTTP_PORT : uri.getPort();
                    d.manualAddress = new ComputerDetails.AddressTuple(uri.getHost(), port);
                    if (!bb.addComputerBlocking(d)) {
                        err = a.getString(R.string.pn_addpc_unreachable);
                        try {
                            InetAddress ia = InetAddress.getByName(uri.getHost());
                            if (ia.isSiteLocalAddress()) err += "\n" + a.getString(R.string.pn_addpc_hint_lan);
                        } catch (Exception unknownHost) { err = a.getString(R.string.pn_addpc_unknown_host); }
                        int t = MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER, 443, MoonBridge.ML_PORT_FLAG_TCP_47984 | MoonBridge.ML_PORT_FLAG_TCP_47989);
                        if (t != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && (t & (MoonBridge.ML_PORT_FLAG_TCP_47984 | MoonBridge.ML_PORT_FLAG_TCP_47989)) != 0)
                            err += "\n" + a.getString(R.string.pn_addpc_blocked);
                    }
                } catch (InterruptedException e) {
                    return;
                } catch (IllegalArgumentException e) {
                    err = a.getString(R.string.pn_addpc_bad);
                }
                String fe = err;
                a.runOnUiThread(() -> {
                    busy[0] = false;
                    spin.setVisibility(View.GONE);
                    for (Button b : keyButtons) b.setEnabled(true);
                    if (fe != null) { status.setText(fe); com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.ERROR); return; }
                    remember(a, raw);
                    com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT);
                    dlg.dismiss();
                    if (onAdded != null) onAdded.added(d);
                });
            }).start();
        };

        for (Button b : keyButtons) {
            String s = b.getText().toString();
            b.setOnClickListener(v -> {
                com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE);
                int st = Math.max(0, addr.getSelectionStart()), en = Math.max(0, addr.getSelectionEnd());
                switch (s) {
                    case "⌫":
                        if (st != en) addr.getText().delete(Math.min(st, en), Math.max(st, en));
                        else if (st > 0) addr.getText().delete(st - 1, st);
                        break;
                    case "✕": addr.setText(""); break;
                    case "OK": go.run(); break;
                    case "abc":
                        addr.requestFocus();
                        ((InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(addr, InputMethodManager.SHOW_FORCED);
                        break;
                    default: addr.getText().replace(Math.min(st, en), Math.max(st, en), s);
                }
            });
        }
        addr.setOnEditorActionListener((v, id, ev) -> { if (id == EditorInfo.IME_ACTION_GO) { go.run(); return true; } return false; });
        connect.setOnClickListener(v -> go.run());
        dlg.setOnShowListener(d -> {
            keyButtons.get(0).requestFocusFromTouch();
            body.setAlpha(0f); body.setScaleX(0.96f); body.setScaleY(0.96f);
            body.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(com.namulabs.playnow.ui.Motion.on() ? 180 : 0).start();
        });
        // gamepad A on a focused key / chip / button
        dlg.setOnKeyListener((d, code, ev) -> {
            if (code == KeyEvent.KEYCODE_BUTTON_A && ev.getAction() == KeyEvent.ACTION_UP) { View f = dlg.getCurrentFocus(); if (f != null && f != addr) f.performClick(); return true; }
            if (code == KeyEvent.KEYCODE_BUTTON_A) return true;
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_BUTTON_X) { keyButtons.get(3).performClick(); return true; }
            if (code == KeyEvent.KEYCODE_BUTTON_Y) { go.run(); return true; }
            return false;
        });
        android.view.Window w = dlg.getWindow();
        if (w != null) w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dlg.show();
    }
}
