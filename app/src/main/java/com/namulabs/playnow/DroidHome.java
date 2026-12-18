package com.namulabs.playnow;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.DragEvent;
import android.view.FocusFinder;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Droid mode: a phone-style home screen (pages of apps and widgets, a dock, an app drawer, folders)
 * in PlayNow's own look. Touch first, every part also works with a gamepad.
 */
public final class DroidHome {
    public interface Host {
        void switchMode(String mode);
        void openLauncherSettings();
        void openSystemSettings();
        void openStreaming();
        void lockScreen();
        Palette palette();
    }

    public static final int REQ_PICK_WIDGET = 0x5701, REQ_CONF_WIDGET = 0x5702;
    private static final int HOST_ID = 0x504e;

    private final Activity act;
    private final Host host;
    private final Prefs prefs;
    private final Palette pal;
    private final float dp;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PackageManager pm;
    private final AppWidgetManager awm;
    private final AppWidgetHost widgets;

    private FrameLayout root, drawer, folderView;
    private Pager pager;
    private LinearLayout dock, dots;
    private View dim;

    // ── data ──
    static final class App { String comp, label; ComponentName cn; }
    private final List<App> apps = new ArrayList<>();
    private final Map<String, App> byComp = new HashMap<>();
    private final LruCache<String, Drawable> icons = new LruCache<>(300);
    private final Map<String, String> packIcons = new HashMap<>();
    private Resources packRes; private String packPkg = "";

    /** one thing on the home screen */
    static final class Item {
        String t = "app";            // app / folder / widget / pn
        String comp;                 // app: package/class · pn: play / stream / sys / launcher
        String name;                 // folder name
        List<String> items = new ArrayList<>();   // folder contents
        int widgetId, x, y, w = 1, h = 1, page;
        JSONObject json() throws Exception {
            JSONObject o = new JSONObject().put("t", t).put("x", x).put("y", y).put("w", w).put("h", h);
            if (comp != null) o.put("c", comp);
            if (name != null) o.put("n", name);
            if (!items.isEmpty()) o.put("items", new JSONArray(items));
            if (widgetId != 0) o.put("id", widgetId);
            return o;
        }
        static Item of(JSONObject o, int page) {
            Item i = new Item();
            i.t = o.optString("t", "app"); i.comp = o.optString("c", null); i.name = o.optString("n", null);
            JSONArray a = o.optJSONArray("items");
            if (a != null) for (int k = 0; k < a.length(); k++) i.items.add(a.optString(k));
            i.widgetId = o.optInt("id"); i.x = o.optInt("x"); i.y = o.optInt("y"); i.w = Math.max(1, o.optInt("w", 1)); i.h = Math.max(1, o.optInt("h", 1));
            i.page = page;
            return i;
        }
    }
    private final List<List<Item>> pages = new ArrayList<>();
    private final List<String> dockItems = new ArrayList<>();
    private Item moving;   // gamepad / menu "Move"
    private int cols, rows;

    public DroidHome(Activity a, Host h) {
        act = a; host = h; prefs = new Prefs(a); pal = h.palette();
        dp = a.getResources().getDisplayMetrics().density;
        pm = a.getPackageManager();
        awm = AppWidgetManager.getInstance(a);
        widgets = new AppWidgetHost(a.getApplicationContext(), HOST_ID);
    }

    public void start() { try { widgets.startListening(); } catch (Exception ignored) {} }
    public void stop() { try { widgets.stopListening(); } catch (Exception ignored) {} }

    private int px(float v) { return Math.round(v * dp); }
    private float anim() { return com.namulabs.playnow.ui.Motion.on() ? prefs.animSpeed() : 0f; }
    private long dur(long ms) { return Math.round(ms * anim()); }

    // ───────────────────────── build ─────────────────────────
    public View build() {
        cols = Math.max(3, Math.min(8, prefs.gridCols()));
        rows = Math.max(3, Math.min(9, prefs.gridRows()));
        android.content.res.Configuration cf = act.getResources().getConfiguration();
        if (cf.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && cols < rows) {   // wide screen: wide grid
            int t = cols; cols = Math.min(8, rows + 2); rows = Math.max(2, t - 1);
        }
        loadApps();
        loadPack();
        loadLayout();

        root = new FrameLayout(act);
        dim = new View(act);
        dim.setBackgroundColor(Color.argb(Math.round(prefs.wallDim() * 2.55f), 0, 0, 0));
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        ins = new int[]{0, statusBar(), 0, navBar()};   // until the real insets arrive
        mainCol = col;
        col.setPadding(ins[0], ins[1], ins[2], ins[3]);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        // Edge to edge: dimming and the drawer reach under the status / navigation bars; the content keeps clear of them
        // using the real insets (the navigation bar sits on the side in landscape, gesture bars are thin, cutouts…).
        root.setOnApplyWindowInsetsListener((v, wi) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = wi.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                ins = new int[]{i.left, i.top, i.right, i.bottom};
            } else {
                ins = new int[]{wi.getSystemWindowInsetLeft(), wi.getSystemWindowInsetTop(), wi.getSystemWindowInsetRight(), wi.getSystemWindowInsetBottom()};
            }
            applyInsets();
            return wi;
        });

        if (prefs.droidSearch()) {   // optional; width 40–100 %, centred, kept off the screen edges
            FrameLayout sbw = new FrameLayout(act);
            FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, px(48), Gravity.CENTER_HORIZONTAL);
            sbw.addView(searchBar(), slp);
            sbw.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int w = Math.round((r - l - px(24)) * prefs.droidSearchWidth() / 100f);
                View sb = sbw.getChildAt(0);
                if (sb.getLayoutParams().width != w) { sb.getLayoutParams().width = w; sb.post(sb::requestLayout); }
            });
            sbw.setPadding(px(12), px(4), px(12), 0);
            col.addView(sbw, new LinearLayout.LayoutParams(-1, px(52)));
        }
        pager = new Pager(act);
        col.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));
        dots = new LinearLayout(act);
        dots.setGravity(Gravity.CENTER);
        col.addView(dots, new LinearLayout.LayoutParams(-1, px(18)));
        dock = new LinearLayout(act);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(px(10), px(6), px(10), px(6));
        GradientDrawable db = new GradientDrawable();
        db.setColor((pal.card & 0x00FFFFFF) | 0x99000000);
        db.setCornerRadius(px(26));
        dock.setBackground(db);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.setMargins(px(12), px(4), px(12), px(10));
        if (prefs.dock()) col.addView(dock, dlp);
        dock.setOnDragListener(this::onDockDrag);

        if (prefs.buttonHints()) {
            TextView hb = label(prefs.withCombo(act.getString(R.string.pn_hints_droid)), 11.5f, 0xCCFFFFFF);
            hb.setGravity(Gravity.CENTER);
            hb.setShadowLayer(px(3), 0, px(1), 0xCC000000);
            hb.setPadding(px(8), 0, px(8), px(4));
            col.addView(hb, new LinearLayout.LayoutParams(-1, -2));
        }
        renderPages();
        renderDock();
        root.setOnDragListener((v, e) -> true);
        return root;
    }

    private int[] ins = {0, 0, 0, 0};
    private LinearLayout mainCol, drawerCol;

    private void applyInsets() {
        if (mainCol != null) mainCol.setPadding(ins[0] + px(6), ins[1], ins[2] + px(6), ins[3]);   // focus rings stay on screen
        if (drawerCol != null) drawerCol.setPadding(px(14) + ins[0], ins[1] + px(8), px(14) + ins[2], ins[3] + px(8));
    }

    private int statusBar() { int id = act.getResources().getIdentifier("status_bar_height", "dimen", "android"); return id > 0 ? act.getResources().getDimensionPixelSize(id) : px(24); }
    private int navBar() { int id = act.getResources().getIdentifier("navigation_bar_height", "dimen", "android"); return id > 0 ? act.getResources().getDimensionPixelSize(id) : 0; }

    private View searchBar() {
        LinearLayout b = new LinearLayout(act);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(px(18), 0, px(12), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor((pal.card & 0x00FFFFFF) | 0xB0000000);
        g.setCornerRadius(px(24));
        b.setBackground(g);
        TextView t = label(act.getString(R.string.pn_droid_search), 15, pal.sub);
        b.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView mode = label("▶ Play", 14, pal.accent);
        mode.setPadding(px(12), px(6), px(12), px(6));
        mode.setFocusable(true);
        mode.setOnClickListener(v -> host.switchMode(Prefs.PLAY));
        focusRing(mode, px(16));
        b.addView(mode);
        b.setFocusable(true);
        b.setOnClickListener(v -> openDrawer(true));
        focusRing(b, px(24));
        FrameLayout wrap = new FrameLayout(act);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        lp.setMargins(px(14), px(4), px(14), px(4));
        wrap.addView(b, lp);
        return wrap;
    }

    // ───────────────────────── apps ─────────────────────────
    private void loadApps() {
        apps.clear(); byComp.clear();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(i, 0);
        Set<String> hidden = prefs.hiddenApps();
        for (ResolveInfo r : ris) {
            App a = new App();
            a.cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            a.comp = a.cn.flattenToShortString();
            a.label = String.valueOf(r.loadLabel(pm));
            byComp.put(a.comp, a);
            if (!hidden.contains(a.comp)) apps.add(a);
        }
        Collator c = Collator.getInstance(Locale.getDefault());
        Collections.sort(apps, (x, y) -> c.compare(x.label, y.label));
    }

    private Drawable icon(String comp) {
        Drawable d = icons.get(comp);
        if (d != null) return d;
        try {
            String pn = packIcons.get(comp);
            if (pn != null && packRes != null) {
                int id = packRes.getIdentifier(pn, "drawable", packPkg);
                if (id != 0) d = packRes.getDrawable(id, null);
            }
            if (d == null) d = pm.getActivityIcon(ComponentName.unflattenFromString(comp));
        } catch (Exception e) { d = pm.getDefaultActivityIcon(); }
        icons.put(comp, d);
        return d;
    }

    /** Icon packs (ADW / Nova format): appfilter.xml maps components to drawables. */
    private void loadPack() {
        packIcons.clear(); packRes = null; packPkg = prefs.iconPack();
        if (packPkg.isEmpty()) return;
        try {
            packRes = pm.getResourcesForApplication(packPkg);
            int id = packRes.getIdentifier("appfilter", "xml", packPkg);
            XmlPullParser x;
            if (id != 0) x = packRes.getXml(id);
            else {
                x = android.util.Xml.newPullParser();
                x.setInput(packRes.getAssets().open("appfilter.xml"), "UTF-8");
            }
            for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = x.next()) {
                if (ev != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue;
                String c = x.getAttributeValue(null, "component"), dr = x.getAttributeValue(null, "drawable");
                if (c == null || dr == null || !c.startsWith("ComponentInfo{")) continue;
                ComponentName cn = ComponentName.unflattenFromString(c.substring(14, c.length() - 1));
                if (cn != null) packIcons.put(cn.flattenToShortString(), dr);
            }
        } catch (Exception e) { packRes = null; }
    }

    /** Installed icon packs: package → name */
    public static Map<String, String> iconPacks(Context c) {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        PackageManager pm = c.getPackageManager();
        for (String action : new String[]{"org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme"})
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(action), 0))
                m.put(r.activityInfo.packageName, String.valueOf(r.loadLabel(pm)));
        return m;
    }

    private void launch(String comp, View from) {
        if (comp == null) return;
        if (comp.startsWith("pn:")) { pn(comp.substring(3)); return; }
        App a = byComp.get(comp);
        if (a == null) return;
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.LAUNCH);
        try {
            LauncherApps la = (LauncherApps) act.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            android.graphics.Rect r = new android.graphics.Rect();
            if (from != null) from.getGlobalVisibleRect(r);
            android.os.Bundle opts = from != null && anim() > 0
                    ? android.app.ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle() : null;
            la.startMainActivity(a.cn, android.os.Process.myUserHandle(), r, opts);
            prefs.droidLaunched(comp);
            if (act instanceof LauncherActivity) ((LauncherActivity) act).droidLaunched(a.cn.getPackageName());
        } catch (Exception e) {
            Toast.makeText(act, e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void pn(String k) {
        switch (k) {
            case "play": host.switchMode(Prefs.PLAY); break;
            case "stream": host.openStreaming(); break;
            case "sys": host.openSystemSettings(); break;
            case "launcher": host.openLauncherSettings(); break;
        }
    }

    private String pnLabel(String k) {
        switch (k) {
            case "play": return act.getString(R.string.pn_droid_play);
            case "stream": return act.getString(R.string.pn_sec_stream);
            case "sys": return act.getString(R.string.pn_sys_title);
            default: return act.getString(R.string.pn_droid_launcher_settings);
        }
    }
    private char pnGlyph(String k) { return "play".equals(k) ? 'K' : "stream".equals(k) ? 'S' : "sys".equals(k) ? 'A' : 'O'; }

    // ───────────────────────── layout ─────────────────────────
    private void loadLayout() {
        pages.clear(); dockItems.clear();
        String s = prefs.droidLayout();
        try {
            if (!s.isEmpty()) {
                JSONObject o = new JSONObject(s);
                JSONArray ps = o.getJSONArray("pages");
                for (int p = 0; p < ps.length(); p++) {
                    List<Item> l = new ArrayList<>();
                    JSONArray a = ps.getJSONArray(p);
                    for (int k = 0; k < a.length(); k++) {
                        Item it = Item.of(a.getJSONObject(k), p);
                        if ("app".equals(it.t) && !byComp.containsKey(it.comp)) continue;   // uninstalled
                        l.add(it);
                    }
                    pages.add(l);
                }
                JSONArray d = o.optJSONArray("dock");
                if (d != null) for (int k = 0; k < d.length(); k++) {
                    String c = d.getString(k);
                    if (c.startsWith("pn:") || byComp.containsKey(c)) dockItems.add(c);
                }
            }
        } catch (Exception e) { pages.clear(); dockItems.clear(); }
        if (pages.isEmpty()) defaults();
        // keep everything inside the grid (it may have shrunk)
        for (List<Item> pg : pages) for (Item it : new ArrayList<>(pg)) {
            it.w = Math.min(it.w, cols); it.h = Math.min(it.h, rows);
            if (it.x + it.w > cols || it.y + it.h > rows) {
                pg.remove(it);
                int[] f = free(pg, it.w, it.h);
                if (f != null) { it.x = f[0]; it.y = f[1]; pg.add(it); }
            }
        }
    }

    private void defaults() {
        List<Item> first = new ArrayList<>();
        String[] pn = {"play", "stream", "sys", "launcher"};
        for (int i = 0; i < pn.length && i < cols; i++) { Item it = new Item(); it.t = "pn"; it.comp = "pn:" + pn[i]; it.x = i; it.y = 0; first.add(it); }
        int n = 0;
        for (App a : apps) {
            if (a.comp.startsWith(act.getPackageName())) continue;
            int x = n % cols, y = 1 + n / cols;
            if (y >= rows) break;
            Item it = new Item(); it.comp = a.comp; it.x = x; it.y = y; first.add(it);
            n++;
            if (n >= cols * 2) break;
        }
        pages.add(first);
        String[] roles = {Intent.CATEGORY_APP_BROWSER, Intent.CATEGORY_APP_MESSAGING, Intent.CATEGORY_APP_GALLERY, Intent.CATEGORY_APP_MUSIC};
        for (String r : roles) {
            ResolveInfo ri = pm.resolveActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, r), 0);
            if (ri == null || ri.activityInfo == null) continue;
            String c = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name).flattenToShortString();
            if (byComp.containsKey(c) && !dockItems.contains(c)) dockItems.add(c);
        }
        Intent cam = new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        ResolveInfo ci = pm.resolveActivity(cam, 0);
        if (ci != null && ci.activityInfo != null) {
            for (App a : apps) if (a.cn.getPackageName().equals(ci.activityInfo.packageName) && !dockItems.contains(a.comp)) { dockItems.add(a.comp); break; }
        }
        dockItems.add(0, "pn:play");
    }

    private void save() {
        try {
            JSONArray ps = new JSONArray();
            for (List<Item> pg : pages) { JSONArray a = new JSONArray(); for (Item it : pg) a.put(it.json()); ps.put(a); }
            prefs.droidLayout(new JSONObject().put("pages", ps).put("dock", new JSONArray(dockItems)).toString());
        } catch (Exception ignored) {}
    }

    private boolean occupied(List<Item> pg, int x, int y, Item skip) {
        for (Item it : pg) if (it != skip && x >= it.x && x < it.x + it.w && y >= it.y && y < it.y + it.h) return true;
        return false;
    }
    private Item at(List<Item> pg, int x, int y) {
        for (Item it : pg) if (x >= it.x && x < it.x + it.w && y >= it.y && y < it.y + it.h) return it;
        return null;
    }
    private int[] free(List<Item> pg, int w, int h) {
        for (int y = 0; y + h <= rows; y++) for (int x = 0; x + w <= cols; x++) {
            boolean ok = true;
            for (int yy = y; yy < y + h && ok; yy++) for (int xx = x; xx < x + w && ok; xx++) if (occupied(pg, xx, yy, null)) ok = false;
            if (ok) return new int[]{x, y};
        }
        return null;
    }

    // ───────────────────────── render ─────────────────────────
    private void renderPages() {
        int keep = pager.cur;
        pager.removeAllViews();
        // a trailing empty page to drop things on
        if (pages.isEmpty() || !pages.get(pages.size() - 1).isEmpty()) pages.add(new ArrayList<>());
        while (pages.size() > 1 && pages.get(pages.size() - 1).isEmpty() && pages.get(pages.size() - 2).isEmpty()) pages.remove(pages.size() - 1);
        for (int p = 0; p < pages.size(); p++) {
            Cells c = new Cells(act, cols, rows, p);
            List<Item> pg = pages.get(p);
            for (Item it : pg) { it.page = p; View v = cell(it); if (v != null) c.addView(v, new Cells.LP(it.x, it.y, it.w, it.h)); }
            if (moving != null) {   // empty spots to place the moving item with a gamepad
                for (int y = 0; y < rows; y++) for (int x = 0; x < cols; x++) if (!occupied(pg, x, y, null)) c.addView(spot(p, x, y), new Cells.LP(x, y, 1, 1));
            }
            c.setOnDragListener(this::onPageDrag);
            pager.addView(c);
        }
        pager.cur = Math.min(keep, pager.getChildCount() - 1);
        pager.requestLayout();
        renderDots();
    }

    private void renderDots() {
        dots.removeAllViews();
        int n = pager.getChildCount();
        for (int i = 0; i < n; i++) {
            View d = new View(act);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == pager.cur ? pal.accent : 0x66FFFFFF);
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(i == pager.cur ? 8 : 6), px(i == pager.cur ? 8 : 6));
            lp.setMargins(px(4), 0, px(4), 0);
            dots.addView(d, lp);
        }
    }

    private void renderDock() {
        dock.removeAllViews();
        int n = Math.min(prefs.dockCount(), dockItems.size());
        for (int i = 0; i < n; i++) {
            String c = dockItems.get(i);
            Item it = new Item();
            it.t = c.startsWith("pn:") ? "pn" : "app";
            it.comp = c;
            it.page = -1;
            it.x = i;
            View v = appView(it, false);
            boolean land = act.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            dock.addView(v, new LinearLayout.LayoutParams(0, px(land ? Math.min(prefs.iconSize(), 44) + 8 : prefs.iconSize() + 20), 1));
        }
        if (n == 0) {
            TextView t = label(act.getString(R.string.pn_droid_dock_empty), 12, pal.sub);
            t.setGravity(Gravity.CENTER);
            dock.addView(t, new LinearLayout.LayoutParams(-1, px(prefs.iconSize() + 20)));
        }
    }

    private View cell(Item it) {
        switch (it.t) {
            case "widget": return widgetView(it);
            case "folder": return folderCell(it);
            default: return appView(it, prefs.labels());
        }
    }

    private TextView label(String s, float sp, int color) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextSize(sp * prefs.fontScale());
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    private void focusRing(View v, int radius) {
        Drawable bg0 = v.getBackground();
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(radius);
        ring.setColor(0x00000000);
        v.setOnFocusChangeListener((x, has) -> {
            ring.setStroke(has ? px(3) : 0, pal.focus);
            x.setForeground(has ? ring : null);
            x.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(dur(120)).start();
            if (has) com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE);
        });
    }

    /** A cell that shrinks its icon to fit (short landscape rows, small grids). */
    private final class Fit extends LinearLayout {
        View icon; TextView text;
        Fit(Context c) { super(c); }
        @Override protected void onMeasure(int ws, int hs) {
            int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
            if (icon != null && MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED && H > 0) {
                int lab = text != null && text.getVisibility() == VISIBLE ? Math.round(text.getTextSize() * 1.5f) + px(4) : 0;
                if (text != null) text.setVisibility(H - lab < px(28) ? GONE : VISIBLE);
                if (text != null && text.getVisibility() == GONE) lab = 0;
                int s = Math.max(px(20), Math.min(px(prefs.iconSize()), Math.min(W - px(8), H - lab - px(6))));
                ViewGroup.LayoutParams lp = icon.getLayoutParams();
                if (lp.width != s) {
                    lp.width = s; lp.height = s; icon.setLayoutParams(lp);
                    if (Boolean.TRUE.equals(icon.getTag())) { int pd = Math.round(s * 0.22f); icon.setPadding(pd, pd, pd, pd); }
                    if (icon.getBackground() instanceof GradientDrawable) ((GradientDrawable) icon.getBackground()).setCornerRadius(s * 0.3f);
                }
            }
            super.onMeasure(ws, hs);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private View appView(Item it, boolean withLabel) {
        Fit v = new Fit(act);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        v.setClickable(true);
        ImageView iv = new ImageView(act);
        String title;
        if ("pn".equals(it.t)) {
            String k = it.comp.substring(3);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal.accent, pal.accent2});
            g.setCornerRadius(px(prefs.iconSize() * 0.3f));
            iv.setBackground(g);
            iv.setImageDrawable(com.namulabs.playnow.ui.Glyphs.icon(pnGlyph(k), 0xFFFFFFFF));
            int pad = px(prefs.iconSize() * 0.22f);
            iv.setPadding(pad, pad, pad, pad);
            iv.setTag(Boolean.TRUE);
            title = pnLabel(k);
        } else {
            App a = byComp.get(it.comp);
            iv.setImageDrawable(icon(it.comp));
            title = a == null ? "" : a.label;
        }
        v.addView(iv, new LinearLayout.LayoutParams(px(prefs.iconSize()), px(prefs.iconSize())));
        v.icon = iv;
        if (withLabel) {
            TextView t = label(title, 12, 0xFFFFFFFF);
            v.text = t;
            t.setShadowLayer(px(3), 0, px(1), 0xCC000000);
            t.setGravity(Gravity.CENTER);
            t.setPadding(px(2), px(4), px(2), 0);
            v.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        v.setContentDescription(title);
        focusRing(v, px(16));
        v.setOnClickListener(x -> { if (moving != null) { place(it.page, it.x, it.y); return; } launch(it.comp, iv); });
        v.setOnLongClickListener(x -> { startDrag(it, x); return true; });
        return v;
    }

    private View folderCell(Item it) {
        Fit v = new Fit(act);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        v.setClickable(true);
        android.widget.GridLayout g = new android.widget.GridLayout(act);
        g.setColumnCount(2);
        int s = px(prefs.iconSize());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x55FFFFFF);
        bg.setCornerRadius(s * 0.3f);
        g.setBackground(bg);
        g.setPadding(px(5), px(5), px(5), px(5));
        int mini = (s - px(12)) / 2;
        for (int i = 0; i < Math.min(4, it.items.size()); i++) {
            ImageView iv = new ImageView(act);
            iv.setImageDrawable(icon(it.items.get(i)));
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = mini; lp.height = mini;
            lp.setMargins(px(1), px(1), px(1), px(1));
            g.addView(iv, lp);
        }
        v.addView(g, new LinearLayout.LayoutParams(s, s));
        v.icon = g;
        String name = it.name == null ? act.getString(R.string.pn_droid_folder) : it.name;
        if (prefs.labels()) {
            TextView t = label(name, 12, 0xFFFFFFFF);
            v.text = t;
            t.setShadowLayer(px(3), 0, px(1), 0xCC000000);
            t.setGravity(Gravity.CENTER);
            t.setPadding(px(2), px(4), px(2), 0);
            v.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        v.setContentDescription(name);
        focusRing(v, px(16));
        v.setOnClickListener(x -> { if (moving != null) { place(it.page, it.x, it.y); return; } openFolder(it); });
        v.setOnLongClickListener(x -> { startDrag(it, x); return true; });
        return v;
    }

    private View widgetView(Item it) {
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(it.widgetId);
        if (info == null) return null;
        AppWidgetHostView hv = widgets.createView(act.getApplicationContext(), it.widgetId, info);
        hv.setAppWidget(it.widgetId, info);
        FrameLayout f = new FrameLayout(act) {
            @Override public boolean onInterceptTouchEvent(MotionEvent e) { return false; }
        };
        f.setPadding(px(4), px(4), px(4), px(4));
        f.addView(hv, new FrameLayout.LayoutParams(-1, -1));
        f.setFocusable(true);
        focusRing(f, px(18));
        f.setOnLongClickListener(x -> { itemMenu(it, x); return true; });
        hv.setOnLongClickListener(x -> { itemMenu(it, f); return true; });
        f.setOnClickListener(x -> { if (moving != null) place(it.page, it.x, it.y); });
        return f;
    }

    private View spot(int page, int x, int y) {
        View v = new View(act);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x22FFFFFF);
        g.setStroke(px(2), 0x66FFFFFF, px(6), px(4));
        g.setCornerRadius(px(16));
        FrameLayout f = new FrameLayout(act);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(prefs.iconSize()), px(prefs.iconSize()), Gravity.CENTER);
        f.addView(v, lp);
        v.setBackground(g);
        f.setFocusable(true);
        f.setClickable(true);
        focusRing(f, px(16));
        f.setOnClickListener(z -> place(page, x, y));
        return f;
    }

    // ───────────────────────── drag, drop, move ─────────────────────────
    private Item dragging; private int dragPage; private int[] dragFrom;
    private long edgeSince; private int edgeDir;

    private void startDrag(Item it, View v) {
        if (prefs.homeLock()) { itemMenu(it, v); return; }
        dragging = it; dragPage = it.page; dragFrom = new int[]{it.x, it.y};
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT);
        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        try {
            v.startDragAndDrop(ClipData.newPlainText("pn", it.comp == null ? "" : it.comp), new View.DragShadowBuilder(v), it, 0);
            v.setAlpha(0.3f);
        } catch (Exception e) { dragging = null; itemMenu(it, v); }
    }

    private boolean onPageDrag(View page, DragEvent e) {
        if (!(e.getLocalState() instanceof Item)) return false;
        Item it = (Item) e.getLocalState();
        Cells c = (Cells) page;
        switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED: return true;
            case DragEvent.ACTION_DRAG_LOCATION: {
                int dir = e.getX() < px(24) ? -1 : e.getX() > page.getWidth() - px(24) ? 1 : 0;
                long now = System.currentTimeMillis();
                if (dir != edgeDir) { edgeDir = dir; edgeSince = now; }
                else if (dir != 0 && now - edgeSince > 650) { pager.go(pager.cur + dir); edgeSince = now; }
                return true;
            }
            case DragEvent.ACTION_DROP: {
                int x = Math.max(0, Math.min(cols - 1, (int) (e.getX() / (page.getWidth() / (float) cols))));
                int y = Math.max(0, Math.min(rows - 1, (int) (e.getY() / (page.getHeight() / (float) rows))));
                if (c.page == dragPage && it.page >= 0 && x == dragFrom[0] && y == dragFrom[1]) {   // let go where it was: the menu
                    dragging = null;
                    main.post(() -> { renderPages(); View v = findView(it); itemMenu(it, v != null ? v : pager); });
                    return true;
                }
                dropOn(it, c.page, x, y);
                return true;
            }
            case DragEvent.ACTION_DRAG_ENDED:
                if (dragging != null) { dragging = null; main.post(this::renderPages); }
                edgeDir = 0;
                return true;
        }
        return true;
    }

    private boolean onDockDrag(View v, DragEvent e) {
        if (!(e.getLocalState() instanceof Item)) return false;
        Item it = (Item) e.getLocalState();
        if (e.getAction() == DragEvent.ACTION_DROP && it.comp != null && !"folder".equals(it.t) && !"widget".equals(it.t)) {
            int idx = Math.max(0, Math.min(dockItems.size(), (int) (e.getX() / (v.getWidth() / (float) Math.max(1, Math.min(prefs.dockCount(), dockItems.size() + 1))))));
            if (it.page >= 0) pages.get(it.page).remove(it);
            dockItems.remove(it.comp);
            dockItems.add(Math.min(idx, dockItems.size()), it.comp);
            while (dockItems.size() > prefs.dockCount()) dockItems.remove(dockItems.size() - 1);
            dragging = null;
            save(); renderPages(); renderDock();
        }
        return true;
    }

    private View findView(Item it) {
        if (it.page < 0 || it.page >= pager.getChildCount()) return null;
        ViewGroup c = (ViewGroup) pager.getChildAt(it.page);
        for (int i = 0; i < c.getChildCount(); i++) {
            Cells.LP lp = (Cells.LP) c.getChildAt(i).getLayoutParams();
            if (lp.x == it.x && lp.y == it.y) return c.getChildAt(i);
        }
        return null;
    }

    /** Put item on (page, x, y): empty → move · app → new folder · folder → into it */
    private void dropOn(Item it, int page, int x, int y) {
        dragging = null;
        while (page >= pages.size()) pages.add(new ArrayList<>());
        List<Item> pg = pages.get(page);
        Item target = at(pg, x, y);
        if (it.page == -1) dockItems.remove(it.comp);   // from the dock
        if (target != null && target != it && !"widget".equals(it.t) && !"folder".equals(it.t) && it.comp != null && !it.comp.startsWith("pn:")) {
            if ("folder".equals(target.t)) { if (!target.items.contains(it.comp)) target.items.add(it.comp); removeItem(it); }
            else if ("app".equals(target.t)) {
                Item f = new Item();
                f.t = "folder"; f.name = act.getString(R.string.pn_droid_folder);
                f.items.add(target.comp); f.items.add(it.comp);
                f.x = target.x; f.y = target.y; f.page = page;
                pg.remove(target); removeItem(it); pg.add(f);
            }
        } else if (target == null || target == it) {
            int w = Math.min(it.w, cols - x), h = Math.min(it.h, rows - y);
            boolean fits = true;
            for (int yy = y; yy < y + it.h && fits; yy++) for (int xx = x; xx < x + it.w && fits; xx++)
                if (xx >= cols || yy >= rows || occupied(pg, xx, yy, it)) fits = false;
            if (fits) {
                removeItem(it);
                Item n = it.page == -1 ? copyFromDock(it) : it;
                n.x = x; n.y = y; n.page = page; n.w = Math.max(1, w); n.h = Math.max(1, h);
                pg.add(n);
            }
        }
        save(); renderPages(); renderDock();
    }

    private Item copyFromDock(Item d) { Item n = new Item(); n.t = d.t; n.comp = d.comp; return n; }
    private void removeItem(Item it) { if (it.page >= 0 && it.page < pages.size()) pages.get(it.page).remove(it); }

    private void beginMove(Item it) {
        moving = it;
        Toast.makeText(act, R.string.pn_droid_move_hint, Toast.LENGTH_LONG).show();
        renderPages();
        View first = com.namulabs.playnow.ui.KeyNav.firstFocusable(pager.getChildAt(pager.cur));
        if (first != null) first.requestFocusFromTouch();
    }

    private void place(int page, int x, int y) {
        Item it = moving;
        moving = null;
        if (it != null && !(it.page == page && it.x == x && it.y == y)) dropOn(it, page, x, y);
        else renderPages();
    }

    // ───────────────────────── menus ─────────────────────────
    /** A short choice in PlayNow's own menu (not an Android dialog) */
    private void pickMenu(CharSequence title, String[] labels, PickMenu.OnPick p) {
        if (act instanceof LauncherActivity) ((LauncherActivity) act).chooseDroid(title == null ? "" : title.toString(), labels, p);
        else dialog().setTitle(title).setItems(labels, (d, w) -> p.pick(w)).show();
    }

    private AlertDialog.Builder dialog() {
        boolean dark = Color.luminance(pal.bg) < 0.5f;
        return new AlertDialog.Builder(act, dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    private void itemMenu(Item it, View v) {
        List<String> labels = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        if (!"widget".equals(it.t)) { labels.add(act.getString(R.string.pn_droid_open)); runs.add(() -> { if ("folder".equals(it.t)) openFolder(it); else launch(it.comp, v); }); }
        if (!prefs.homeLock() && it.page >= 0) { labels.add(act.getString(R.string.pn_droid_move)); runs.add(() -> beginMove(it)); }
        if ("app".equals(it.t)) {
            labels.add(act.getString(R.string.pn_droid_info)); runs.add(() -> appInfo(it.comp));
            labels.add(act.getString(R.string.pn_droid_uninstall)); runs.add(() -> uninstall(it.comp));
        }
        if ("folder".equals(it.t)) { labels.add(act.getString(R.string.pn_droid_rename)); runs.add(() -> rename(it)); }
        if (!prefs.homeLock()) {
            labels.add(act.getString(R.string.pn_droid_remove));
            runs.add(() -> {
                if (it.page == -1) dockItems.remove(it.comp);
                else { removeItem(it); if ("widget".equals(it.t)) widgets.deleteAppWidgetId(it.widgetId); }
                save(); renderPages(); renderDock();
            });
        }
        pickMenu(v.getContentDescription(), labels.toArray(new String[0]), w -> runs.get(w).run());
    }

    private void emptyMenu() {
        List<String> labels = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        labels.add(act.getString(R.string.pn_droid_add_widget)); runs.add(this::pickWidget);
        labels.add(act.getString(R.string.pn_droid_wallpaper)); runs.add(() -> {
            try { act.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), act.getString(R.string.pn_droid_wallpaper))); } catch (Exception ignored) {}
        });
        labels.add(act.getString(R.string.pn_droid_launcher_settings)); runs.add(host::openLauncherSettings);
        labels.add(act.getString(R.string.pn_droid_play)); runs.add(() -> host.switchMode(Prefs.PLAY));
        pickMenu(null, labels.toArray(new String[0]), w -> runs.get(w).run());
    }

    private void appInfo(String comp) {
        App a = byComp.get(comp);
        if (a == null) return;
        try { act.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.cn.getPackageName()))); } catch (Exception ignored) {}
    }

    private void uninstall(String comp) {
        App a = byComp.get(comp);
        if (a == null) return;
        try { act.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.cn.getPackageName()))); } catch (Exception ignored) {}
    }

    private void rename(Item f) {
        EditText e = new EditText(act);
        e.setText(f.name);
        e.setSingleLine(true);
        dialog().setTitle(R.string.pn_droid_rename).setView(e)
                .setPositiveButton(android.R.string.ok, (d, w) -> { f.name = e.getText().toString().trim(); save(); renderPages(); })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void addToHome(String comp) {
        for (int p = 0; p < pages.size() + 1; p++) {
            if (p == pages.size()) pages.add(new ArrayList<>());
            int[] f = free(pages.get(p), 1, 1);
            if (f == null) continue;
            Item it = new Item(); it.comp = comp; it.x = f[0]; it.y = f[1]; it.page = p;
            pages.get(p).add(it);
            save(); renderPages();
            pager.go(p);
            Toast.makeText(act, R.string.pn_droid_added, Toast.LENGTH_SHORT).show();
            return;
        }
    }

    // ───────────────────────── folders ─────────────────────────
    private void openFolder(Item f) {
        closeFolder();
        folderView = new FrameLayout(act);
        folderView.setBackgroundColor(0x99000000);
        folderView.setClickable(true);
        folderView.setOnClickListener(v -> closeFolder());
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(16), px(14), px(16), px(16));
        card.setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(pal.card);
        bg.setCornerRadius(px(24));
        card.setBackground(bg);
        TextView t = label(f.name == null ? act.getString(R.string.pn_droid_folder) : f.name, 18, pal.text);
        t.setPadding(px(4), 0, 0, px(10));
        card.addView(t);
        android.widget.GridLayout g = new android.widget.GridLayout(act);
        int c = Math.min(4, Math.max(3, cols - 1));
        g.setColumnCount(c);
        for (String comp : new ArrayList<>(f.items)) {
            if (!byComp.containsKey(comp)) continue;
            Item tmp = new Item(); tmp.comp = comp; tmp.page = -2;
            View v = appView(tmp, true);
            v.setOnLongClickListener(x -> {
                pickMenu(null, new String[]{act.getString(R.string.pn_droid_take_out), act.getString(R.string.pn_droid_info)}, w -> {
                    if (w == 0) { f.items.remove(comp); if (f.items.size() <= 1) unfold(f); addToHome(comp); closeFolder(); }
                    else appInfo(comp);
                });
                return true;
            });
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = px(prefs.iconSize() + 30); lp.height = px(prefs.iconSize() + 40);
            g.addView(v, lp);
        }
        card.addView(g);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        folderView.addView(card, lp);
        root.addView(folderView, new FrameLayout.LayoutParams(-1, -1));
        card.setScaleX(0.9f); card.setScaleY(0.9f); card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(dur(180)).start();
        View first = com.namulabs.playnow.ui.KeyNav.firstFocusable(g);
        if (first != null) first.requestFocusFromTouch();
    }

    private void unfold(Item f) {
        if (f.items.size() == 1) { Item a = new Item(); a.comp = f.items.get(0); a.x = f.x; a.y = f.y; a.page = f.page; pages.get(f.page).add(a); }
        removeItem(f);
        save(); renderPages();
    }

    private boolean closeFolder() {
        if (folderView == null) return false;
        root.removeView(folderView);
        folderView = null;
        return true;
    }

    // ───────────────────────── drawer ─────────────────────────
    private boolean recentFirst;
    private EditText search;

    public void openDrawer(boolean typing) {
        if (drawer != null) return;
        drawer = new FrameLayout(act);
        drawer.setBackgroundColor((pal.bg & 0x00FFFFFF) | 0xF0000000);
        drawer.setClickable(true);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        drawerCol = col;
        applyInsets();
        drawer.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(act);
        top.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(act);
        search.setHint(R.string.pn_droid_search);
        search.setSingleLine(true);
        search.setTextColor(pal.text);
        search.setHintTextColor(pal.sub);
        search.setTextSize(16 * prefs.fontScale());
        search.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(pal.card2);
        sb.setCornerRadius(px(22));
        search.setBackground(sb);
        search.setPadding(px(18), px(10), px(18), px(10));
        top.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        TextView sort = label(act.getString(recentFirst ? R.string.pn_droid_recent : R.string.pn_droid_az), 14, pal.accent);
        sort.setPadding(px(14), px(10), px(14), px(10));
        sort.setFocusable(true);
        focusRing(sort, px(18));
        top.addView(sort);
        col.addView(top);

        List<App> shown = new ArrayList<>();
        BaseAdapter ad = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View cv, ViewGroup parent) {
                App a = shown.get(i);
                boolean list = "list".equals(prefs.drawerStyle());
                LinearLayout v = new LinearLayout(act);
                v.setOrientation(list ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                v.setGravity(list ? Gravity.CENTER_VERTICAL : Gravity.CENTER);
                v.setPadding(px(6), px(8), px(6), px(8));
                ImageView iv = new ImageView(act);
                iv.setImageDrawable(icon(a.comp));
                int s = px(list ? 40 : prefs.iconSize());
                v.addView(iv, new LinearLayout.LayoutParams(s, s));
                TextView t = label(a.label, list ? 16 : 12, pal.text);
                t.setGravity(list ? Gravity.START : Gravity.CENTER);
                t.setPadding(list ? px(14) : 0, list ? 0 : px(4), 0, 0);
                v.addView(t, new LinearLayout.LayoutParams(list ? 0 : -1, -2, list ? 1 : 0));
                return v;
            }
        };
        Runnable filter = () -> {
            shown.clear();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            List<App> src = new ArrayList<>(apps);
            if (recentFirst) {
                List<String> rec = prefs.droidRecents();
                Collections.sort(src, (x, y) -> {
                    int a = rec.indexOf(x.comp), b = rec.indexOf(y.comp);
                    return (a < 0 ? 999 : a) - (b < 0 ? 999 : b);
                });
            }
            for (App a : src) if (q.isEmpty() || a.label.toLowerCase(Locale.ROOT).contains(q)) shown.add(a);
            ad.notifyDataSetChanged();
        };
        android.widget.AbsListView lv;
        if ("list".equals(prefs.drawerStyle())) lv = new ListView(act);
        else { GridView g = new GridView(act); g.setNumColumns(Math.max(4, cols)); g.setVerticalSpacing(px(6)); lv = g; }
        lv.setAdapter(ad);
        lv.setSelector(new ColorDrawable(0x33FFFFFF));
        lv.setDrawSelectorOnTop(false);
        lv.setOnItemClickListener((p, v, i, id) -> { launch(shown.get(i).comp, v); closeDrawer(); });
        lv.setOnItemLongClickListener((p, v, i, id) -> {
            App a = shown.get(i);
            pickMenu(a.label, new String[]{
                    act.getString(R.string.pn_droid_add_home), act.getString(R.string.pn_droid_add_dock),
                    act.getString(R.string.pn_droid_info), act.getString(R.string.pn_droid_uninstall), act.getString(R.string.pn_droid_hide)}, w -> {
                switch (w) {
                    case 0: addToHome(a.comp); break;
                    case 1:
                        if (!dockItems.contains(a.comp)) { dockItems.add(a.comp); while (dockItems.size() > prefs.dockCount()) dockItems.remove(0); save(); renderDock(); }
                        break;
                    case 2: appInfo(a.comp); break;
                    case 3: uninstall(a.comp); break;
                    case 4: { Set<String> h = prefs.hiddenApps(); h.add(a.comp); prefs.hiddenApps(h); loadApps(); filter.run(); break; }
                }
            });
            return true;
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, 0, 1);
        llp.topMargin = px(10);
        col.addView(lv, llp);
        sort.setOnClickListener(v -> { recentFirst = !recentFirst; sort.setText(recentFirst ? R.string.pn_droid_recent : R.string.pn_droid_az); filter.run(); });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { filter.run(); }
        });
        search.setOnEditorActionListener((v, id, e) -> { if (!shown.isEmpty()) { launch(shown.get(0).comp, null); closeDrawer(); } return true; });
        filter.run();

        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
        drawer.setTranslationY(root.getHeight() > 0 ? root.getHeight() * 0.25f : px(200));
        drawer.setAlpha(0f);
        drawer.animate().translationY(0).alpha(1f).setDuration(dur(220)).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        if (typing) {
            search.requestFocus();
            main.postDelayed(() -> { InputMethodManager im = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE); if (im != null && search != null) im.showSoftInput(search, 0); }, 200);
        } else lv.post(() -> { lv.requestFocusFromTouch(); lv.setSelection(0); });
    }

    public boolean closeDrawer() {
        if (drawer == null) return false;
        View d = drawer;
        drawer = null;
        InputMethodManager im = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(d.getWindowToken(), 0);
        d.animate().translationY(px(120)).alpha(0f).setDuration(dur(160)).withEndAction(() -> root.removeView(d)).start();
        return true;
    }

    // ───────────────────────── widgets ─────────────────────────
    private int pendingWidget;

    private void pickWidget() {
        pendingWidget = widgets.allocateAppWidgetId();
        Intent pick = new Intent(AppWidgetManager.ACTION_APPWIDGET_PICK);
        pick.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget);
        try { act.startActivityForResult(pick, REQ_PICK_WIDGET); }
        catch (Exception e) { widgets.deleteAppWidgetId(pendingWidget); Toast.makeText(act, R.string.pn_droid_no_widgets, Toast.LENGTH_LONG).show(); }
    }

    /** From LauncherActivity.onActivityResult */
    public boolean onResult(int req, int res, Intent data) {
        if (req != REQ_PICK_WIDGET && req != REQ_CONF_WIDGET) return false;
        int id = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget) : pendingWidget;
        if (res != Activity.RESULT_OK) { widgets.deleteAppWidgetId(id); return true; }
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
        if (info == null) return true;
        if (req == REQ_PICK_WIDGET && info.configure != null) {
            try { widgets.startAppWidgetConfigureActivityForResult(act, id, 0, REQ_CONF_WIDGET, null); return true; }
            catch (Exception ignored) {}
        }
        int cellH = Math.max(1, pager.getHeight() / rows), cellW = Math.max(1, pager.getWidth() / cols);
        int w = Math.max(1, Math.min(cols, (int) Math.ceil(info.minWidth / (float) cellW)));
        int h = Math.max(1, Math.min(rows, (int) Math.ceil(info.minHeight / (float) cellH)));
        if (w < cols && w * cellW < px(200)) w = Math.min(cols, Math.max(w, 2));
        for (int p = pager.cur; p < pages.size() + 1; p++) {
            if (p == pages.size()) pages.add(new ArrayList<>());
            int[] f = free(pages.get(p), w, h);
            if (f == null) continue;
            Item it = new Item(); it.t = "widget"; it.widgetId = id; it.x = f[0]; it.y = f[1]; it.w = w; it.h = h; it.page = p;
            pages.get(p).add(it);
            save(); renderPages(); pager.go(p);
            return true;
        }
        return true;
    }

    // ───────────────────────── keys & gestures ─────────────────────────
    /** Gamepad / keyboard. Returns true when handled. */
    /** Back to the first page with the drawer closed. */
    public void goHome() {
        if (drawer != null) closeDrawer();
        if (pager != null && pager.getChildCount() > 0) pager.go(0);
        if (pager != null) pager.post(() -> {
            View f = com.namulabs.playnow.ui.KeyNav.firstFocusable(pager.getChildAt(Math.max(0, pager.cur)));
            if (f != null) f.requestFocus();
        });
    }

    public boolean onKey(KeyEvent ev) {
        int c = ev.getKeyCode();
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN, first = down && ev.getRepeatCount() == 0;
        switch (c) {
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                if (ev.getAction() == KeyEvent.ACTION_UP) back();
                return true;
            case KeyEvent.KEYCODE_BUTTON_L1:
                if (first && drawer == null && folderView == null) { pager.go(pager.cur - 1); focusPage(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (first && drawer == null && folderView == null) { pager.go(pager.cur + 1); focusPage(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (first) { if (drawer != null) closeDrawer(); else openDrawer(false); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (first) {
                    View f = act.getCurrentFocus();
                    if (f != null && drawer == null) f.performLongClick();
                    else if (f != null) f.performLongClick();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down && drawer == null && folderView == null) {
                    View f = act.getCurrentFocus();
                    ViewGroup page = (ViewGroup) pager.getChildAt(pager.cur);
                    if (f != null && page != null && isIn(f, page)) {
                        int dir = c == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : View.FOCUS_RIGHT;
                        if (FocusFinder.getInstance().findNextFocus(page, f, dir) == null) {
                            int to = pager.cur + (dir == View.FOCUS_LEFT ? -1 : 1);
                            if (to >= 0 && to < pager.getChildCount()) { pager.go(to); focusPage(); return true; }
                        }
                    }
                }
                return false;
        }
        return false;
    }

    private void focusPage() {
        View p = pager.getChildAt(pager.cur);
        View f = p == null ? null : com.namulabs.playnow.ui.KeyNav.firstFocusable(p);
        if (f != null) f.requestFocusFromTouch();
    }

    private static boolean isIn(View v, ViewGroup g) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == g) return true;
        return false;
    }

    /** Back / B: close what is open; false when there was nothing (the home stays). */
    public boolean back() {
        if (moving != null) { moving = null; renderPages(); return true; }
        if (closeFolder()) return true;
        if (closeDrawer()) return true;
        if (pager.cur != 0) { pager.go(0); return true; }
        return false;
    }

    public void onHomePressed() { if (!back()) focusPage(); }

    private void gesture(String what) {
        switch (what) {
            case "drawer": openDrawer(false); break;
            case "search": openDrawer(true); break;
            case "notifications":
                try { Object sb = act.getSystemService("statusbar"); sb.getClass().getMethod("expandNotificationsPanel").invoke(sb); } catch (Throwable ignored) {}
                break;
            case "lock": host.lockScreen(); break;
            case "settings": host.openLauncherSettings(); break;
            case "play": host.switchMode(Prefs.PLAY); break;
        }
    }

    // ───────────────────────── views ─────────────────────────
    /** A page grid: children sit on (x, y) with a span. */
    static final class Cells extends ViewGroup {
        final int cols, rows, page;
        static final class LP extends ViewGroup.LayoutParams {
            final int x, y, w, h;
            LP(int x, int y, int w, int h) { super(-1, -1); this.x = x; this.y = y; this.w = w; this.h = h; }
        }
        Cells(Context c, int cols, int rows, int page) { super(c); this.cols = cols; this.rows = rows; this.page = page; }
        @Override protected void onMeasure(int ws, int hs) {
            int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
            float cw = W / (float) cols, ch = H / (float) rows;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                LP lp = (LP) v.getLayoutParams();
                v.measure(MeasureSpec.makeMeasureSpec(Math.round(cw * lp.w), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.round(ch * lp.h), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(W, H);
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            float cw = (r - l) / (float) cols, ch = (b - t) / (float) rows;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                LP lp = (LP) v.getLayoutParams();
                int x = Math.round(lp.x * cw), y = Math.round(lp.y * ch);
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
            }
        }
        @Override protected boolean checkLayoutParams(ViewGroup.LayoutParams p) { return p instanceof LP; }
    }

    /** Horizontal pages with swipe, plus vertical swipes and double tap / long press on empty space. */
    final class Pager extends FrameLayout {
        int cur;
        private float downX, downY, offset;
        private boolean horiz, vert;
        private final int slop;
        private android.view.VelocityTracker vt;
        private final GestureDetector gd;

        Pager(Context c) {
            super(c);
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
            gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onDoubleTap(MotionEvent e) { gesture(prefs.doubleTap()); return true; }
                @Override public void onLongPress(MotionEvent e) { if (!horiz && !vert) emptyMenu(); }
            });
        }

        private void cancelGestures(MotionEvent e) {
            MotionEvent c = MotionEvent.obtain(e);
            c.setAction(MotionEvent.ACTION_CANCEL);
            gd.onTouchEvent(c);
            c.recycle();
        }

        @Override public boolean onInterceptHoverEvent(MotionEvent e) { return false; }

        void go(int p) {
            int n = getChildCount();
            if (n == 0) return;
            p = Math.max(0, Math.min(n - 1, p));
            boolean changed = p != cur;
            cur = p;
            settle();
            if (changed) com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE);
            renderDots();
        }

        private void place(float off) {
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).setTranslationX((i - cur) * getWidth() + off);
        }
        private void settle() {
            offset = 0;
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).animate().translationX((i - cur) * getWidth()).setDuration(dur(240)).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            place(offset);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX(); downY = e.getY(); horiz = vert = false;
                    if (vt != null) vt.recycle();
                    vt = android.view.VelocityTracker.obtain();
                    vt.addMovement(e);
                    // no gd here: a tap on an icon never reaches us again (no UP), so its long-press timer would fire
                    // and open the empty-area menu. Empty-area touches come to onTouchEvent instead.
                    return false;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getX() - downX, dy = e.getY() - downY;
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) { horiz = true; return true; }
                    if (Math.abs(dy) > slop * 2 && Math.abs(dy) > Math.abs(dx)) { vert = true; return true; }
                    return false;
                }
            }
            return false;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (vt == null) vt = android.view.VelocityTracker.obtain();
            vt.addMovement(e);
            if (!horiz && !vert) gd.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX(); downY = e.getY(); horiz = vert = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getX() - downX, dy = e.getY() - downY;
                    if (!horiz && !vert) {
                        if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) horiz = true;
                        else if (Math.abs(dy) > slop * 2) vert = true;
                        if (horiz || vert) cancelGestures(e);   // a swipe is not a long press
                    }
                    if (horiz) { offset = dx; if ((cur == 0 && dx > 0) || (cur == getChildCount() - 1 && dx < 0)) offset = dx / 3; place(offset); }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float dx = e.getX() - downX, dy = e.getY() - downY;
                    vt.computeCurrentVelocity(1000);
                    float vx = vt.getXVelocity(), vy = vt.getYVelocity();
                    if (horiz) {
                        int to = cur;
                        if (dx < -getWidth() / 4f || vx < -1200) to++;
                        else if (dx > getWidth() / 4f || vx > 1200) to--;
                        go(to);
                    } else if (vert && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        if (dy < -px(60) || vy < -1500) gesture(prefs.swipeUp());
                        else if (dy > px(60) || vy > 1500) gesture(prefs.swipeDown());
                    }
                    horiz = vert = false;
                    vt.recycle(); vt = null;
                    return true;
                }
            }
            return true;
        }
    }
}
