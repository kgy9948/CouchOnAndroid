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

    public static void show(Activity a, AlertDialog.Builder builder, Added onAdded) {
        float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * dp);
        box.setPadding(pad, (int) (8 * dp), pad, 0);

        EditText addr = new EditText(a);
        addr.setHint(R.string.pn_addpc_hint);
        addr.setSingleLine(true);
        addr.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        addr.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        addr.setShowSoftInputOnFocus(false);   // the keypad below; "abc" opens the system keyboard
        addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        box.addView(addr);

        TextView status = new TextView(a);
        status.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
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
            Button b = new Button(a);
            b.setText(s);
            b.setAllCaps(false);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.height = (int) (44 * dp);
            lp.setMargins((int) (2 * dp), (int) (2 * dp), (int) (2 * dp), (int) (2 * dp));
            b.setLayoutParams(lp);
            keys.addView(b);
            keyButtons.add(b);
        }
        box.addView(keys);

        // recent addresses
        List<String> rec = recent(a);
        if (!rec.isEmpty()) {
            TextView h = new TextView(a);
            h.setText(R.string.pn_addpc_recent);
            h.setPadding(0, (int) (10 * dp), 0, (int) (2 * dp));
            h.setAlpha(0.7f);
            box.addView(h);
            for (String r : rec) {
                Button b = new Button(a, null, android.R.attr.borderlessButtonStyle);
                b.setText(r);
                b.setAllCaps(false);
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                b.setOnClickListener(v -> { addr.setText(r); addr.setSelection(r.length()); });
                box.addView(b);
            }
        }

        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(box);
        AlertDialog dlg = builder.setTitle(R.string.pn_add_pc).setView(sv)
                .setPositiveButton(R.string.pn_addpc_connect, null)
                .setNegativeButton(android.R.string.cancel, null).create();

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
        // gamepad shortcuts: X = backspace, Y = OK
        dlg.setOnKeyListener((d, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_BUTTON_X) { keyButtons.get(3).performClick(); return true; }
            if (code == KeyEvent.KEYCODE_BUTTON_Y) { go.run(); return true; }
            return false;
        });
        dlg.setOnShowListener(d -> {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> go.run());
            keyButtons.get(0).requestFocus();
        });
        dlg.show();
    }
}
