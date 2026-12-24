package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.text.InputType;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.binding.PlatformBinding;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.utils.ServerHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Controls the PC's other Now apps (MemNow, TaskNow, ...) through PlayNow Host: lists them, opens their window
 * and runs the commands their own CLI offers ({@code <App> help} is read to build the buttons).
 */
public final class NowApps {
    private NowApps() {}

    private interface Call { String run(NvHTTP http) throws Exception; }
    private interface Done { void ok(String json); }

    private static void request(Activity a, ComputerDetails pc, String uniqueId, Call call, Done done) {
        AlertDialog wait = new AlertDialog.Builder(a).setMessage(R.string.pn_now_loading).setCancelable(true).show();
        new Thread(() -> {
            String res, err = null;
            try {
                NvHTTP http = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(pc), pc.httpsPort, uniqueId, pc.serverCert, PlatformBinding.getCryptoProvider(a));
                res = call.run(http);
            } catch (Exception e) {
                res = null;
                err = e.getMessage();
            }
            final String r = res, er = err;
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (wait.isShowing()) wait.dismiss();
                if (r != null) done.ok(r);
                else com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.ERROR);
                if (r == null) new AlertDialog.Builder(a).setTitle(R.string.pn_now_title)
                        .setMessage(a.getString(R.string.pn_now_error) + (er == null ? "" : "\n\n" + er))
                        .setPositiveButton(android.R.string.ok, null).show();
            });
        }).start();
    }

    /** Lists the Now apps on {@code pc}. */
    public static void show(Activity a, ComputerDetails pc, String uniqueId) {
        request(a, pc, uniqueId, http -> http.playNowNow(null), json -> {
            try {
                JSONArray apps = new JSONObject(json).optJSONArray("apps");
                List<String> names = new ArrayList<>();
                if (apps != null) for (int i = 0; i < apps.length(); i++) {
                    String n = apps.getJSONObject(i).optString("name");
                    if (!n.isEmpty() && !n.equalsIgnoreCase("PlayNow") && !n.equalsIgnoreCase("CouchOn")) names.add(n);
                }
                if (names.isEmpty()) { Toast.makeText(a, R.string.pn_now_none, Toast.LENGTH_LONG).show(); return; }
                new AlertDialog.Builder(a).setTitle(a.getString(R.string.pn_now_tile, pc.name))
                        .setItems(names.toArray(new String[0]), (d, w) -> app(a, pc, uniqueId, names.get(w)))
                        .setNegativeButton(R.string.pn_cancel, null).show();
            } catch (Exception e) { Toast.makeText(a, R.string.pn_now_error, Toast.LENGTH_LONG).show(); }
        });
    }

    /** One command from an app's help text. */
    private static final class Cmd { String name, usage, desc; boolean needsArgs; }

    // "  clean | trim [--all]      Free memory now"  →  name=clean, usage="clean [--all]", desc=...
    private static final Pattern LINE = Pattern.compile("^\\s{1,4}([a-z][a-z0-9-]*)([^\\n]*?)\\s{2,}(\\S.*)$");

    static List<Cmd> parseHelp(String help) {
        List<Cmd> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (String line : help.split("\\r?\\n")) {
            Matcher m = LINE.matcher(line);
            if (!m.matches()) continue;
            Cmd c = new Cmd();
            c.name = m.group(1);
            String rest = m.group(2).trim();
            if (rest.startsWith("|")) rest = rest.replaceFirst("^(\\|\\s*[a-z][a-z0-9-]*\\s*)+", "").trim();
            c.usage = (c.name + " " + rest).trim();
            c.desc = m.group(3).trim();
            c.needsArgs = rest.contains("<");
            if (c.name.equals("help") || seen.contains(c.name)) continue;
            seen.add(c.name);
            out.add(c);
        }
        return out;
    }

    private static void app(Activity a, ComputerDetails pc, String uniqueId, String app) {
        request(a, pc, uniqueId, http -> http.playNowNow("app=" + enc(app) + "&args=help"), json -> {
            List<Cmd> cmds;
            try { cmds = parseHelp(new JSONObject(json).optString("output")); } catch (Exception e) { cmds = new ArrayList<>(); }
            List<String> labels = new ArrayList<>();
            labels.add(a.getString(R.string.pn_now_open_window));
            for (Cmd c : cmds) labels.add(c.usage + "\n" + c.desc);
            labels.add(a.getString(R.string.pn_now_custom));
            List<Cmd> fc = cmds;
            new AlertDialog.Builder(a).setTitle(app)
                    .setItems(labels.toArray(new String[0]), (d, w) -> {
                        if (w == 0) run(a, pc, uniqueId, app, "", true);
                        else if (w == labels.size() - 1) ask(a, pc, uniqueId, app, "");
                        else {
                            Cmd c = fc.get(w - 1);
                            if (c.needsArgs) ask(a, pc, uniqueId, app, c.name + " ");
                            else run(a, pc, uniqueId, app, c.name, false);
                        }
                    })
                    .setNegativeButton(R.string.pn_cancel, null).show();
        });
    }

    private static void ask(Activity a, ComputerDetails pc, String uniqueId, String app, String prefill) {
        EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setText(prefill);
        e.setSelection(prefill.length());
        new AlertDialog.Builder(a).setTitle(app).setMessage(R.string.pn_now_custom_hint).setView(e)
                .setPositiveButton(R.string.pn_now_run, (d, w) -> run(a, pc, uniqueId, app, e.getText().toString().trim(), false))
                .setNegativeButton(R.string.pn_cancel, null).show();
    }

    private static void run(Activity a, ComputerDetails pc, String uniqueId, String app, String args, boolean open) {
        request(a, pc, uniqueId, http -> http.playNowNow("app=" + enc(app) + "&args=" + enc(args) + (open ? "&open=1" : "")), json -> {
            if (open) { Toast.makeText(a, a.getString(R.string.pn_now_opened, app), Toast.LENGTH_SHORT).show(); return; }
            String text;
            int code;
            try { JSONObject o = new JSONObject(json); text = o.optString("output"); code = o.optInt("code", -1); }
            catch (Exception e) { text = json; code = -1; }
            TextView tv = new TextView(a);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(12);
            tv.setTextIsSelectable(true);
            int p = Math.round(16 * a.getResources().getDisplayMetrics().density);
            tv.setPadding(p, p / 2, p, 0);
            tv.setText(text.trim().isEmpty() ? a.getString(R.string.pn_now_no_output) : text.trim());
            ScrollView sv = new ScrollView(a);
            sv.addView(tv);
            new AlertDialog.Builder(a).setTitle(app + " " + args + (code == 0 ? "" : "  (" + code + ")")).setView(sv)
                    .setPositiveButton(android.R.string.ok, null)
                    .setNeutralButton(R.string.pn_now_again, (d, w) -> run(a, pc, uniqueId, app, args, false))
                    .show();
        });
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (Exception e) { return s; }
    }
}
