package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.hardware.input.InputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.limelight.AppView;
import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.namulabs.playnow.data.Catalog;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.p2p.P2pActivity;
import com.namulabs.playnow.ui.Bars;
import com.namulabs.playnow.ui.BootView;
import com.namulabs.playnow.ui.Motion;
import com.namulabs.playnow.ui.Sfx;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PlayNow Stream's main screen: the PCs as cards, and one PC's apps as a grid. Nothing else of PlayNow (library,
 * launcher, quick menu) is in this edition.
 * Views are built once and updated in place; the PC list is polled every few seconds and must not flicker.
 */
public class StreamHomeActivity extends Activity implements StreamPcs.Ui, StreamPcCard.Actions {
    /** Address of the PC app and the other PlayNow downloads (shown on the empty screen) */
    static final String SITE = "https://kgy9948.github.io/CouchOnStream/";
    private static final String STATE_PC = "open_pc";

    private final Handler main = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private Palette pal;
    private boolean dark;
    private String signature;
    private StreamPcs pcs;
    private PickMenu menu;

    private FrameLayout root;
    private LinearLayout column;
    // PC page
    private View pcPage;
    private StreamUi.Grid grid;
    private View addCard, empty;
    private TextView summary;
    private final Map<String, StreamPcCard> cards = new LinkedHashMap<>();
    // apps page
    private View appsPage;
    private TextView appsTitle, appsState, appsRun, appsEmpty;
    private View appsRunRow;
    private RecyclerView appsList;
    private AppsAdapter appsAdapter;
    private String openUuid;
    private TextView hints;
    private boolean settled;   // the saved PCs had time to load, so an empty list really is empty
    private String[] otp;      // host, port, pin, passphrase of an art:// one-time pairing link

    private final InputManager.InputDeviceListener pads = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { showHints(); }
        @Override public void onInputDeviceRemoved(int id) { showHints(); }
        @Override public void onInputDeviceChanged(int id) {}
    };

    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(Lang.wrap(base)); }

    private String sig() { return prefs.theme() + "|" + prefs.lang() + "|" + prefs.uiScale(); }

    @Override protected void onCreate(Bundle state) {
        prefs = new Prefs(this);
        dark = prefs.dark(this);
        setTheme(dark ? R.style.PlayNow_Settings : R.style.PlayNow_Settings_Light);
        super.onCreate(state);
        signature = sig();
        pal = Palette.of(Prefs.SKIN_PLAYNOW, dark);
        Motion.init(this, prefs.motion());
        Sfx.init(this);
        if (state == null && !prefs.setupDone()) {   // first start: short setup, then back here
            startActivity(new Intent(this, StreamSetupActivity.class));
            overridePendingTransition(0, 0);
        }
        pcs = new StreamPcs(this, this);
        menu = new PickMenu(this, pal, Prefs.SKIN_PLAYNOW);

        root = new FrameLayout(this);
        root.setBackgroundColor(pal.bg);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        FrameLayout pages = new FrameLayout(this);
        pcPage = buildPcPage();
        appsPage = buildAppsPage();
        appsPage.setVisibility(View.GONE);
        pages.addView(pcPage, new FrameLayout.LayoutParams(-1, -1));
        pages.addView(appsPage, new FrameLayout.LayoutParams(-1, -1));
        column.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));
        hints = StreamUi.text(this, pal, 13, pal.sub);
        hints.setGravity(Gravity.CENTER);
        hints.setSingleLine(true);
        hints.setEllipsize(TextUtils.TruncateAt.END);
        hints.setPadding(px(12), px(9), px(12), px(10));
        column.addView(hints, new LinearLayout.LayoutParams(-1, -2));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        Bars.normalApp(getWindow(), null, dark);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int[] p = Bars.insets(in);
            column.setPadding(p[0], p[1], p[2], p[3]);
            menu.bottomInset = p[3];
            return in;
        });
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> { for (StreamPcCard c : cards.values()) c.hot(c.hasFocus()); });
        ((InputManager) getSystemService(INPUT_SERVICE)).registerInputDeviceListener(pads, main);

        if (state != null && state.getString(STATE_PC) != null) openApps(state.getString(STATE_PC));
        showHints();
        main.postDelayed(() -> { settled = true; changed(); }, 1200);
        if (state == null && prefs.setupDone() && prefs.bootAnim()) BootView.play(this, Prefs.SKIN_PLAYNOW, pal, false);
        FreeDroidWarn.attach(this, state, () -> pal, () -> prefs.setupDone() && !BootView.showing(this));
        handle(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); FreeDroidWarn.newIntent(this, i); setIntent(i); handle(i); }

    /** playnow://p2p?c=CODE · a shortcut or Moonlight screen that asks for one PC's apps · an art:// one-time pairing link */
    private void handle(Intent i) {
        if (i == null) return;
        Uri u = i.getData();
        if (u != null && "p2p".equals(u.getHost())) {
            i.setData(null);
            String code = u.getQueryParameter("c");
            main.postDelayed(() -> { if (!isFinishing()) pcs.addByCode(code == null ? "" : code); }, 900);   // after the saved PCs loaded
        }
        String uuid = i.getStringExtra(AppView.UUID_EXTRA);
        if (uuid != null) { i.removeExtra(AppView.UUID_EXTRA); openApps(uuid); }
        if (i.getStringExtra("hostname") != null && i.getStringExtra("pin") != null && i.getStringExtra("passphrase") != null) {
            otp = new String[]{i.getStringExtra("hostname"), i.getStringExtra("pin"), i.getStringExtra("passphrase")};
            i.removeExtra("hostname");
        }
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle out) { super.onSaveInstanceState(out); out.putString(STATE_PC, openUuid); }

    @Override protected void onResume() {
        super.onResume();
        if (!signature.equals(sig())) { recreate(); return; }
        wayBack();
        pcs.resume();
        showHints();
        if (prefs.setupDone()) Updater.autoCheck(this);
    }

    @Override protected void onPause() { super.onPause(); pcs.pause(); }

    /**
     * Streams run in landscape. With the rotation locked, newer Android versions then keep that rotation for every
     * app, so a phone held upright would come back sideways: turn back to how the screen was before the stream.
     */
    private void wayBack() {
        int before = pcs.orientationBefore;
        pcs.orientationBefore = 0;
        boolean locked = android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.ACCELEROMETER_ROTATION, 1) == 0;
        if (!locked) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        else if (before == Configuration.ORIENTATION_PORTRAIT) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        ((InputManager) getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(pads);
        pcs.destroy();
    }

    // ── PC page ──
    private View buildPcPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(20), px(10), px(12), px(6));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.mipmap.ic_launcher);
        bar.addView(mark, new LinearLayout.LayoutParams(px(36), px(36)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(px(12), 0, px(8), 0);
        TextView title = StreamUi.text(this, pal, 20, pal.text);
        title.setTypeface(pal.title);
        title.setText(Edition.NAME);
        title.setSingleLine(true);
        summary = StreamUi.text(this, pal, 13, pal.sub);
        summary.setSingleLine(true);
        summary.setEllipsize(TextUtils.TruncateAt.END);
        summary.setPadding(0, px(3), 0, 0);
        names.addView(title);
        names.addView(summary);
        bar.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(StreamUi.iconButton(this, pal, '+', getString(R.string.st_add), false, v -> addMenu()), new LinearLayout.LayoutParams(px(48), px(48)));
        bar.addView(StreamUi.iconButton(this, pal, 'T', getString(R.string.st_settings), false, v -> openSettings()), new LinearLayout.LayoutParams(px(48), px(48)));
        page.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        sv.setClipToPadding(false);
        sv.setPadding(px(16), px(10), px(16), px(24));
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        FrameLayout body = new FrameLayout(this);
        grid = new StreamUi.Grid(this, 310, 14);
        addCard = buildAddCard();
        grid.addView(addCard);
        grid.setVisibility(View.GONE);
        body.addView(grid, new FrameLayout.LayoutParams(-1, -2));
        empty = buildEmpty(getResources().getConfiguration());
        empty.setVisibility(View.GONE);
        body.addView(empty, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        sv.addView(body, new ScrollView.LayoutParams(-1, -2));
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    private View buildAddCard() {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER);
        c.setPadding(px(18), px(18), px(18), px(18));
        c.setMinimumHeight(px(84));
        android.graphics.drawable.GradientDrawable g = StreamUi.round(this, 0, 22);
        g.setStroke(px(1.5f), Palette.alpha(pal.sub, 0.55f), px(7), px(6));
        c.setBackground(StreamUi.ripple(this, pal, g, 22));
        ImageView plus = StreamUi.icon(this, pal, '+', pal.accent, 24);
        c.addView(plus, new LinearLayout.LayoutParams(px(24), px(24)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(px(12), 0, 0, 0);
        TextView a = StreamUi.text(this, pal, 16, pal.text);
        a.setTypeface(pal.title);
        a.setText(R.string.st_add);
        TextView b = StreamUi.text(this, pal, 13, pal.sub);
        b.setText(R.string.st_add_sub);
        b.setPadding(0, px(4), 0, 0);
        t.addView(a);
        t.addView(b);
        c.addView(t);
        StreamUi.press(c, pal, 22, v -> addMenu());
        return c;
    }

    /** No PC yet: what to install on the PC and what happens next. */
    private View buildEmpty(Configuration cfg) {
        boolean land = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE && cfg.screenHeightDp < 560;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout inner = new StreamUi.Narrow(this, 560);
        inner.setPadding(px(8), px(land ? 4 : 20), px(8), px(8));
        box.addView(inner, new LinearLayout.LayoutParams(-1, -2));

        if (!land) inner.addView(new StreamArt(this, pal), new LinearLayout.LayoutParams(-1, px(150)));
        TextView t = StreamUi.text(this, pal, 25, pal.text);
        t.setTypeface(pal.title);
        t.setText(R.string.st_empty_title);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(land ? 4 : 18), 0, px(6));
        inner.addView(t, new LinearLayout.LayoutParams(-1, -2));
        int[] steps = {R.string.st_empty_1, R.string.st_empty_2, R.string.st_empty_3};
        for (int i = 0; i < steps.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setPadding(0, px(14), 0, 0);
            TextView n = StreamUi.text(this, pal, 14, pal.accent);
            n.setTypeface(pal.title);
            n.setText(String.valueOf(i + 1));
            n.setGravity(Gravity.CENTER);
            n.setBackground(StreamUi.round(this, Palette.alpha(pal.accent, dark ? 0.18f : 0.10f), 14));
            row.addView(n, new LinearLayout.LayoutParams(px(28), px(28)));
            TextView s = StreamUi.text(this, pal, 15, pal.text);
            s.setText(steps[i]);
            s.setLineSpacing(0, 1.25f);
            s.setPadding(px(14), px(4), 0, 0);
            row.addView(s, new LinearLayout.LayoutParams(0, -2, 1));
            inner.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout btns = new LinearLayout(this);
        btns.setPadding(0, px(24), 0, 0);
        LinearLayout.LayoutParams one = new LinearLayout.LayoutParams(0, px(50), 1), two = new LinearLayout.LayoutParams(0, px(50), 1);
        two.leftMargin = px(10);
        btns.addView(StreamUi.fit(StreamUi.button(this, pal, getString(R.string.st_add), StreamUi.PRIMARY, v -> addMenu())), one);
        btns.addView(StreamUi.fit(StreamUi.button(this, pal, getString(R.string.st_get_pc_app), StreamUi.TONAL, v -> pcApp(this))), two);
        inner.addView(btns, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    /** The PC program is installed on the PC, so show the address and offer to send it. */
    static void pcApp(Activity a) {
        StreamUi.dialog(a).setTitle(R.string.st_get_pc_app).setMessage(a.getString(R.string.st_get_pc_app_msg, SITE.substring(8, SITE.length() - 1)))
                .setPositiveButton(R.string.st_share, (d, w) -> {
                    try { a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, SITE), null)); } catch (Exception ignored) {}
                })
                .setNeutralButton(R.string.st_open_here, (d, w) -> { try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(SITE))); } catch (Exception ignored) {} })
                .setNegativeButton(R.string.st_close, null).show();
    }

    @Override public void changed() {
        if (grid == null || isFinishing()) return;
        List<ComputerDetails> list = pcs.source.computers();
        Set<String> seen = new HashSet<>();
        int on = 0;
        for (ComputerDetails d : list) {
            seen.add(d.uuid);
            if (StreamPcs.ready(d)) on++;
            StreamPcCard c = cards.get(d.uuid);
            if (c == null) {
                c = new StreamPcCard(this, pal, this);
                cards.put(d.uuid, c);
                grid.addView(c, place(d.uuid));
                c.bind(d, pcs);
                if (cards.size() == 1 && !grid.isInTouchMode() && openUuid == null) { View f = c.focusTarget(); grid.post(f::requestFocus); }
            } else c.bind(d, pcs);
        }
        for (String id : cards.keySet().toArray(new String[0])) if (!seen.contains(id)) grid.removeView(cards.remove(id));
        boolean none = list.isEmpty();
        StreamUi.show(grid, !none);
        boolean showEmpty = none && settled;
        if (showEmpty && empty.getVisibility() != View.VISIBLE && Motion.on()) { empty.setAlpha(0f); empty.animate().alpha(1f).setDuration(200).start(); }
        StreamUi.show(empty, showEmpty);
        StreamUi.set(summary, none ? getString(R.string.st_searching) : getString(R.string.st_pc_count, list.size(), on));
        if (openUuid != null) bindApps();
        if (otp != null) for (ComputerDetails d : list) if (StreamPcs.online(d) && hasAddress(d, otp[0])) {
            String[] o = otp;
            otp = null;
            if (!StreamPcs.paired(d)) pcs.pair(d, o[1], o[2], null);
            break;
        }
    }

    /** PCs answer in any order after a start, so their places are remembered; a new PC goes to the end. */
    private int place(String uuid) {
        List<String> order = new ArrayList<>(java.util.Arrays.asList(prefs.raw().getString("st_order", "").split(",")));
        if (!order.contains(uuid)) { order.add(uuid); order.remove(""); prefs.raw().edit().putString("st_order", TextUtils.join(",", order)).apply(); }
        int at = 0, mine = order.indexOf(uuid);
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            if (v instanceof StreamPcCard && ((StreamPcCard) v).pc != null && order.indexOf(((StreamPcCard) v).pc.uuid) < mine) at = i + 1;
        }
        return at;
    }

    private static boolean hasAddress(ComputerDetails d, String host) {
        for (ComputerDetails.AddressTuple a : new ComputerDetails.AddressTuple[]{d.activeAddress, d.manualAddress, d.localAddress, d.remoteAddress, d.ipv6Address})
            if (a != null && a.address.equalsIgnoreCase(host)) return true;
        return false;
    }

    // card buttons
    @Override public void primary(ComputerDetails pc) { pcs.connect(pc, false); }
    @Override public void apps(ComputerDetails pc) { openApps(pc.uuid); }
    @Override public void end(ComputerDetails pc) { pcs.quit(pc); }

    @Override public void more(ComputerDetails pc) {
        List<String> l = new ArrayList<>();
        List<Runnable> a = new ArrayList<>();
        boolean on = StreamPcs.online(pc), ready = StreamPcs.ready(pc);
        AudioOut.HttpSource src = ready ? pcs.http(pc) : null;
        NvApp run = ready ? pcs.running(pc) : null;
        if (ready) {
            add(l, a, getString(run != null ? R.string.st_resume : R.string.st_connect), () -> pcs.connect(pc, false));
            add(l, a, getString(R.string.st_apps), () -> openApps(pc.uuid));
            if (run != null) add(l, a, getString(R.string.st_end), () -> pcs.quit(pc));
            else if (pc.vDisplaySupported) add(l, a, getString(R.string.st_m_vdisplay), () -> pcs.connect(pc, true));
            NvApp pad = Catalog.remoteInputApp(pcs.source.apps(pc.uuid));
            if (pad != null) add(l, a, getString(R.string.st_m_pad), () -> pcs.open(pc, pad, false));
            add(l, a, getString(R.string.st_m_target, PcLink.label(this, pcs.targetId(pc))), () -> chooseTarget(pc));
        } else if (on) add(l, a, getString(R.string.st_pair), () -> pcs.pair(pc, null, null, null));
        else if (pc.macAddress != null) add(l, a, getString(R.string.st_wake), () -> pcs.wake(pc));
        if (src != null && pc.playNowHost) {   // these talk to PlayNow Host
            add(l, a, getString(R.string.st_m_speed), () -> { try { SpeedTest.show(this, ServerHelper.getCurrentAddressFromComputer(pc).address, src); } catch (Exception ignored) {} });
            add(l, a, getString(R.string.st_m_sound), () -> AudioOut.show(this, src));
            add(l, a, getString(R.string.st_m_host), () -> HostSettings.show(this, src));
            add(l, a, getString(R.string.st_m_update_pc), () -> PcLink.updatePc(this, src, null));
        }
        add(l, a, getString(R.string.st_m_p2p), () -> startActivity(new Intent(this, P2pActivity.class).putExtra(P2pActivity.EXTRA_UUID, pc.uuid)));
        add(l, a, getString(R.string.st_m_refresh), () -> pcs.source.refresh(pc.uuid));
        add(l, a, getString(R.string.st_m_details), () -> details(pc));
        add(l, a, getString(R.string.st_m_forget), () -> pcs.forget(pc));
        menu.show(root, pc.name, l, w -> a.get(w).run());
    }

    private static void add(List<String> l, List<Runnable> a, String s, Runnable r) { l.add(s); a.add(r); }

    private void chooseTarget(ComputerDetails pc) {
        List<String> ids = new ArrayList<>(), labels = new ArrayList<>();
        List<NvApp> apps = pcs.source.apps(pc.uuid);
        for (int i = PcLink.TARGETS.length - 1; i >= 0; i--) {   // the desktop first
            if (i < 3 && PcLink.find(apps, PcLink.APP_NAMES[i]) == null) continue;
            ids.add(PcLink.TARGETS[i]);
            labels.add(PcLink.label(this, PcLink.TARGETS[i]));
        }
        StreamUi.dialog(this).setTitle(R.string.st_m_target_title)
                .setSingleChoiceItems(labels.toArray(new String[0]), ids.indexOf(pcs.targetId(pc)), (d, w) -> {
                    d.dismiss();
                    PcLink.remember(this, pc.uuid, "desktop".equals(ids.get(w)) ? null : ids.get(w));
                }).show();
    }

    private void details(ComputerDetails pc) {
        StringBuilder b = new StringBuilder();
        boolean on = StreamPcs.online(pc);
        line(b, R.string.st_d_status, getString(on ? R.string.st_online : pc.state == ComputerDetails.State.UNKNOWN ? R.string.st_checking : pc.macAddress != null ? R.string.st_asleep : R.string.st_offline));
        if (on) line(b, R.string.st_d_way, StreamPcCard.way(this, pc));
        ComputerDetails.AddressTuple at = pc.activeAddress != null ? pc.activeAddress : pc.localAddress != null ? pc.localAddress : pc.manualAddress;
        if (at != null) line(b, R.string.st_d_address, at.toString());
        if (on || pc.serverCert != null) line(b, R.string.st_d_paired, getString(StreamPcs.paired(pc) || !on ? R.string.st_yes : R.string.st_no));
        if (on) line(b, R.string.st_d_host, pc.playNowHost ? "StreamOn" : getString(R.string.st_d_host_other));
        NvApp run = on ? pcs.running(pc) : null;
        if (run != null) line(b, R.string.st_d_running, StreamPcs.nameOf(run).isEmpty() ? getString(R.string.st_yes) : StreamPcs.nameOf(run));
        int n = tiles(pc).size();
        if (n > 0) line(b, R.string.st_d_apps, getString(R.string.st_d_apps_n, n));
        if (pc.macAddress != null) line(b, R.string.st_d_mac, pc.macAddress);
        StreamUi.dialog(this).setTitle(pc.name).setMessage(b.toString().trim()).setPositiveButton(R.string.st_close, null).show();
    }
    private void line(StringBuilder b, int label, String v) { b.append(getString(label)).append(":  ").append(v).append('\n'); }

    // ── add a PC ──
    private void addMenu() {
        List<String> l = new ArrayList<>();
        List<Runnable> a = new ArrayList<>();
        add(l, a, getString(R.string.st_by_address), pcs::addByAddress);
        add(l, a, getString(R.string.st_by_code), () -> askCode(this, pcs));
        if (!cards.isEmpty()) add(l, a, getString(R.string.st_get_pc_app), () -> pcApp(this));
        menu.show(root, getString(R.string.st_add), l, w -> a.get(w).run());
    }

    static void askCode(Activity a, StreamPcs pcs) {
        Palette pal = Palette.of(Prefs.SKIN_PLAYNOW, new Prefs(a).dark(a));
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = StreamUi.px(a, 24);
        box.setPadding(p, StreamUi.px(a, 8), p, 0);
        TextView m = StreamUi.text(a, pal, 14, pal.sub);
        m.setText(R.string.st_code_msg);
        m.setLineSpacing(0, 1.25f);
        box.addView(m);
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setHint("XXXX-XXXX-XXXX-XXXX-XXXX-XXXX");
        e.setTextSize(16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = StreamUi.px(a, 12);
        box.addView(e, lp);
        AlertDialog d = StreamUi.dialog(a).setTitle(R.string.st_code_title).setView(box)
                .setPositiveButton(R.string.st_code_next, null).setNegativeButton(R.string.st_cancel, null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = com.namulabs.playnow.p2p.P2pCode.normalize(e.getText().toString());
            if (n == null) { e.setError(a.getString(R.string.p2p_code_bad)); return; }
            d.dismiss();
            pcs.addByCode(n);
        });
    }

    private void openSettings() { startActivity(new Intent(this, StreamOptionsActivity.class)); }

    // ── apps page ──
    private View buildAppsPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(8), px(10), px(12), px(6));
        bar.addView(StreamUi.iconButton(this, pal, '<', getString(R.string.st_back), false, v -> closeApps()), new LinearLayout.LayoutParams(px(48), px(48)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(px(6), 0, px(8), 0);
        appsTitle = StreamUi.text(this, pal, 20, pal.text);
        appsTitle.setTypeface(pal.title);
        appsTitle.setSingleLine(true);
        appsTitle.setEllipsize(TextUtils.TruncateAt.END);
        appsState = StreamUi.text(this, pal, 13, pal.sub);
        appsState.setPadding(0, px(3), 0, 0);
        appsState.setSingleLine(true);
        names.addView(appsTitle);
        names.addView(appsState);
        bar.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(StreamUi.iconButton(this, pal, '.', getString(R.string.st_more), false, v -> { ComputerDetails d = openPc(); if (d != null) more(d); }), new LinearLayout.LayoutParams(px(48), px(48)));
        page.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        // running session: name, resume, end
        LinearLayout run = new LinearLayout(this);
        run.setGravity(Gravity.CENTER_VERTICAL);
        run.setPadding(px(16), px(6), px(6), px(6));
        run.setBackground(StreamUi.round(this, pal.card, 18));
        appsRun = StreamUi.text(this, pal, 15, pal.text);
        appsRun.setSingleLine(true);
        appsRun.setEllipsize(TextUtils.TruncateAt.END);
        run.addView(appsRun, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams g = new LinearLayout.LayoutParams(-2, px(46));
        g.leftMargin = px(8);
        run.addView(StreamUi.button(this, pal, getString(R.string.st_resume), StreamUi.PRIMARY, v -> { ComputerDetails d = openPc(); if (d != null) pcs.connect(d, false); }), g);
        LinearLayout.LayoutParams g2 = new LinearLayout.LayoutParams(-2, px(46));
        g2.leftMargin = px(4);
        run.addView(StreamUi.button(this, pal, getString(R.string.st_end), StreamUi.PLAIN, v -> { ComputerDetails d = openPc(); if (d != null) pcs.quit(d); }), g2);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.setMargins(px(16), px(4), px(16), px(8));
        page.addView(run, rp);
        appsRunRow = run;

        FrameLayout body = new FrameLayout(this);
        appsList = new RecyclerView(this);
        appsList.setClipToPadding(false);
        appsList.setPadding(px(12), px(4), px(12), px(24));
        appsList.setItemAnimator(null);
        GridLayoutManager lm = new GridLayoutManager(this, 3);
        appsList.setLayoutManager(lm);
        appsAdapter = new AppsAdapter();
        appsList.setAdapter(appsAdapter);
        appsList.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int n = Math.max(2, Math.round((r - l - px(24)) / (float) px(138)));
            if (r > l && n != lm.getSpanCount()) v.post(() -> lm.setSpanCount(n));
        });
        body.addView(appsList, new FrameLayout.LayoutParams(-1, -1));
        appsEmpty = StreamUi.text(this, pal, 15, pal.sub);
        appsEmpty.setGravity(Gravity.CENTER);
        appsEmpty.setPadding(px(32), 0, px(32), px(40));
        body.addView(appsEmpty, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        return page;
    }

    private ComputerDetails openPc() { return openUuid == null ? null : pcs.source.computer(openUuid); }

    @Override public void openApps(String uuid) {
        boolean was = openUuid != null;
        openUuid = uuid;
        appsAdapter.submit(new ArrayList<>());
        bindApps();
        pcPage.setVisibility(View.GONE);
        appsPage.setVisibility(View.VISIBLE);
        if (!was) Motion.screenIn(appsPage);
        showHints();
        focusFirstApp();
    }

    private void closeApps() {
        String id = openUuid;
        openUuid = null;
        Sfx.play(Sfx.BACK);
        appsPage.setVisibility(View.GONE);
        pcPage.setVisibility(View.VISIBLE);
        Motion.screenIn(pcPage);
        showHints();
        StreamPcCard c = cards.get(id);
        if (c != null) c.focusTarget().requestFocus();
    }

    /** With a controller or keyboard the first entry takes the focus as soon as there is one. */
    private void focusFirstApp() {
        if (root.isInTouchMode()) return;
        appsList.post(() -> {
            View f = getCurrentFocus();
            if (openUuid == null || (f != null && f.isShown() && f instanceof StreamPoster)) return;
            if (appsList.getChildCount() > 0) appsList.getChildAt(0).requestFocus();
        });
    }

    private List<Tile> tiles(ComputerDetails pc) {
        List<Tile> out = new ArrayList<>();
        for (NvApp a : pcs.source.apps(pc.uuid)) {
            if (Catalog.isRemoteInput(a)) continue;   // in the menu as "use as gamepad"
            if (NvApp.isTerminate(a) || "Terminate".equalsIgnoreCase(a.getAppName())) continue;   // ending the session has its own button
            Tile t = new Tile(Tile.Kind.STREAM_APP, "sapp:" + pc.uuid + ":" + a.getAppId(), a.getAppName());
            t.pc = pc;
            t.nvApp = a;
            t.running = pc.runningGameId != 0 && pc.runningGameId == a.getAppId();
            out.add(t);
        }
        return out;
    }

    private void bindApps() {
        ComputerDetails pc = openPc();
        if (pc == null) {   // opened from a shortcut before the saved PCs loaded, or the PC was removed
            StreamUi.set(appsTitle, "");
            StreamUi.set(appsState, getString(R.string.st_checking));
            StreamUi.show(appsRunRow, false);
            StreamUi.show(appsEmpty, false);
            if (settled) closeApps();
            return;
        }
        StreamUi.set(appsTitle, pc.name);
        boolean on = StreamPcs.online(pc), ready = StreamPcs.ready(pc);
        StreamUi.set(appsState, on ? (ready ? getString(R.string.st_online) + " · " + StreamPcCard.way(this, pc) : getString(R.string.st_need_pair))
                : getString(pc.state == ComputerDetails.State.UNKNOWN ? R.string.st_checking : R.string.st_offline));
        NvApp run = ready ? pcs.running(pc) : null;
        StreamUi.show(appsRunRow, run != null);
        if (run != null) StreamUi.set(appsRun, StreamPcs.nameOf(run).isEmpty() ? getString(R.string.st_running_any) : getString(R.string.st_running, StreamPcs.nameOf(run)));
        List<Tile> t = tiles(pc);
        boolean first = appsAdapter.items.isEmpty() && !t.isEmpty();
        appsAdapter.submit(t);
        if (first) focusFirstApp();
        StreamUi.show(appsEmpty, t.isEmpty());
        if (t.isEmpty()) StreamUi.set(appsEmpty, ready ? getString(R.string.st_list_reading, pc.name) : getString(R.string.st_list_empty));
        appsList.setAlpha(on || pc.state == ComputerDetails.State.UNKNOWN ? 1f : 0.5f);
    }

    private void appMenu(Tile t) {
        List<String> l = new ArrayList<>();
        List<Runnable> a = new ArrayList<>();
        add(l, a, getString(t.running ? R.string.st_resume : R.string.st_m_start), () -> pcs.open(t.pc, t.nvApp, false));
        if (t.running) add(l, a, getString(R.string.st_end), () -> pcs.quit(t.pc));
        else if (t.pc.vDisplaySupported) add(l, a, getString(R.string.st_m_vdisplay), () -> pcs.open(t.pc, t.nvApp, true));
        if (android.os.Build.VERSION.SDK_INT >= 26) add(l, a, getString(R.string.st_m_shortcut), () -> {
            try { new ShortcutHelper(this).createPinnedGameShortcut(t.pc, t.nvApp, t.art); } catch (Exception e) { Toast.makeText(this, String.valueOf(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        menu.show(root, t.title, l, w -> a.get(w).run());
    }

    private final class AppsAdapter extends RecyclerView.Adapter<AppsAdapter.Holder> {
        List<Tile> items = new ArrayList<>();

        final class Holder extends RecyclerView.ViewHolder { Holder(View v) { super(v); } }

        void submit(List<Tile> next) {
            List<Tile> old = items;
            DiffUtil.DiffResult d = DiffUtil.calculateDiff(new DiffUtil.Callback() {
                @Override public int getOldListSize() { return old.size(); }
                @Override public int getNewListSize() { return next.size(); }
                @Override public boolean areItemsTheSame(int a, int b) { return old.get(a).id.equals(next.get(b).id); }
                @Override public boolean areContentsTheSame(int a, int b) { return old.get(a).title.equals(next.get(b).title) && old.get(a).running == next.get(b).running; }
                @Override public Object getChangePayload(int a, int b) { return Boolean.TRUE; }   // same view, no re-creation: keeps the focus
            }, false);
            for (Tile n : next) for (Tile o : old) if (o.id.equals(n.id)) { n.art = o.art; break; }
            items = next;
            d.dispatchUpdatesTo(this);
        }

        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            StreamPoster p = new StreamPoster(StreamHomeActivity.this, pal);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2);
            lp.setMargins(px(3), px(3), px(3), px(6));
            p.setLayoutParams(lp);
            return new Holder(p);
        }

        @Override public void onBindViewHolder(@NonNull Holder h, int pos) {
            StreamPoster p = (StreamPoster) h.itemView;
            p.bind(items.get(pos));
            p.setOnClickListener(v -> { Motion.press(v); Tile t = current(p.tile()); pcs.open(t.pc, t.nvApp, false); });
            p.setOnLongClickListener(v -> { appMenu(current(p.tile())); return true; });
        }

        @Override public int getItemCount() { return items.size(); }

        /** The newest state of this entry: the poll replaces items without rebinding unchanged views. */
        Tile current(Tile t) { for (Tile i : items) if (i.id.equals(t.id)) return i; return t; }
    }

    // ── keys ──
    private void showHints() {
        if (hints == null) return;
        boolean on = prefs.buttonHints() && Bars.padConnected();
        StreamUi.show(hints, on);
        if (on) StreamUi.set(hints, getString(openUuid == null ? R.string.st_hint_pcs : R.string.st_hint_apps));
    }

    /** The card the controller is on; with one PC, that one. */
    private StreamPcCard focusedCard() {
        for (StreamPcCard c : cards.values()) if (c.hasFocus()) return c;
        return cards.size() == 1 ? cards.values().iterator().next() : null;
    }

    private boolean remapping;

    @Override public boolean dispatchKeyEvent(KeyEvent ev) {
        if (!remapping) {   // controller button remapping (Settings › Controllers)
            KeyEvent m = PadMap.remap(this, ev);
            if (m == null) return true;
            if (m != ev) { remapping = true; try { return dispatchKeyEvent(m); } finally { remapping = false; } }
        }
        if (menu.showing()) return menu.onKey(ev);
        int k = ev.getKeyCode();
        boolean press = ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0;
        switch (k) {
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
                if (ev.getAction() == KeyEvent.ACTION_UP && openUuid != null) closeApps();   // on the PC list B does nothing (no accidental exit)
                return true;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_MENU:
                if (press) openSettings();
                return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (press && openUuid == null) addMenu();
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
                if (press && openUuid == null) { StreamPcCard c = focusedCard(); if (c != null && StreamPcs.ready(c.pc)) apps(c.pc); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (press) {
                    View f = getCurrentFocus();
                    if (openUuid != null && f instanceof StreamPoster) appMenu(appsAdapter.current(((StreamPoster) f).tile()));
                    else if (openUuid != null) { ComputerDetails d = openPc(); if (d != null) more(d); }
                    else { StreamPcCard c = focusedCard(); if (c != null) more(c.pc); }
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
                if (press) {
                    View f = getCurrentFocus();
                    if (f == null || root.isInTouchMode()) firstFocus();
                    else f.performClick();
                }
                return true;
        }
        return super.dispatchKeyEvent(ev);
    }

    private void firstFocus() {
        View f = openUuid != null ? (appsList.getChildCount() > 0 ? appsList.getChildAt(0) : null)
                : cards.isEmpty() ? com.namulabs.playnow.ui.KeyNav.firstFocusable(empty) : cards.values().iterator().next().focusTarget();
        if (f != null) f.requestFocusFromTouch();
    }

    @Override public void onBackPressed() {
        if (menu.showing()) menu.close();
        else if (openUuid != null) closeApps();
        else super.onBackPressed();
    }

    @Override public void onConfigurationChanged(@NonNull Configuration c) {
        super.onConfigurationChanged(c);
        // a chosen language or size lives in a fixed copy of the configuration: start over with the new one
        if ((!"system".equals(prefs.lang()) || prefs.uiScale() != 100) && !pcs.isPairing()) { recreate(); return; }
        // the empty screen is laid out differently in landscape; cards and grids adapt by themselves
        ViewGroup p = (ViewGroup) empty.getParent();
        int vis = empty.getVisibility();
        p.removeView(empty);
        empty = buildEmpty(c);
        empty.setVisibility(vis);
        p.addView(empty, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        root.requestApplyInsets();
    }

    private int px(float v) { return StreamUi.px(this, v); }
}
