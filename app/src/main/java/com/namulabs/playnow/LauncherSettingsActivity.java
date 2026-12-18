package com.namulabs.playnow;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.Toast;

import com.limelight.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Launcher settings: mode, screen direction per mode, the Droid home's grid, dock, drawer, gestures, look, backup. */
public class LauncherSettingsActivity extends SettingsBase {
    private static final int REQ_BACKUP = 0x5801, REQ_RESTORE = 0x5802;

    @Override protected int titleRes() { return Edition.HOME ? R.string.pn_ls_title : R.string.pn_ls_title_app; }

    private String sectionName(String id) {
        switch (id) {
            case "home": return getString(R.string.pn_sec_home);
            case "games": return getString(R.string.pn_sec_games);
            case "stream": return getString(R.string.pn_sec_stream);
            case "apps": return getString(R.string.pn_sec_apps);
            case "emu": return getString(R.string.pn_sec_emu);
            case "collections": return getString(R.string.pn_sec_collections);
            case "now": return getString(R.string.pn_sec_now);
            case "virt": return getString(R.string.pn_sec_virt);
            case "remote": return getString(R.string.pn_sec_remote);
            case "settings": return getString(R.string.pn_sec_settings);
            default: return id.startsWith("col:") ? id.substring(4) : id;
        }
    }

    @Override protected void build() {
        String[] orientL = {getString(R.string.pn_ls_o_auto), getString(R.string.pn_ls_o_land0), getString(R.string.pn_ls_o_land180), getString(R.string.pn_ls_o_port0), getString(R.string.pn_ls_o_port180),
                getString(R.string.pn_ls_o_landscape), getString(R.string.pn_ls_o_portrait), getString(R.string.pn_ls_o_free), getString(R.string.pn_ls_o_locked)};
        String[] orientV = {Orient.AUTO, Orient.LAND_0, Orient.LAND_180, Orient.PORT_0, Orient.PORT_180, Orient.LANDSCAPE, Orient.PORTRAIT, Orient.FREE, Orient.LOCKED};

        header(Edition.HOME ? R.string.pn_ls_mode : R.string.pn_setup_screen);
        if (Edition.HOME) {   // Play ↔ Droid, start on boot, lock screen: launcher editions only
            choice(R.string.pn_ls_mode, new String[]{getString(R.string.pn_droid_to_play), getString(R.string.pn_droid_to_droid)},
                    new String[]{Prefs.PLAY, Prefs.DROID}, prefs::launcherMode, prefs::launcherMode);
            choice(R.string.pn_ls_boot, new String[]{getString(R.string.pn_ls_last), getString(R.string.pn_droid_to_play), getString(R.string.pn_droid_to_droid)},
                    new String[]{"last", Prefs.PLAY, Prefs.DROID}, prefs::bootMode, prefs::bootMode);
            toggle(R.string.pn_ls_open_boot, prefs::openOnBoot, v -> { prefs.openOnBoot(v); if (v && !Permissions.canOverlay(this)) Permissions.grantOverlay(this); });
            note(getString(R.string.pn_ls_open_boot_note));
            toggle(R.string.pn_ls_show_lock, prefs::showOnLock, prefs::showOnLock);
            note(getString(R.string.pn_ls_show_lock_note));
        }
        choice(R.string.pn_ls_orient_play, orientL, orientV, () -> prefs.orient(Prefs.PLAY), v -> { prefs.orient(Prefs.PLAY, v); askForced(v); });
        if (Edition.HOME) choice(R.string.pn_ls_orient_droid, orientL, orientV, () -> prefs.orient(Prefs.DROID), v -> { prefs.orient(Prefs.DROID, v); askForced(v); });
        note(getString(R.string.pn_ls_o_note));
        if (Edition.HOME) {
            choice(R.string.pn_ls_combo, new String[]{"L3 + R3", "SELECT + START", "LB + RB", "LB + RB + SELECT", getString(R.string.pn_ls_combo_off)},
                    Prefs.COMBOS, prefs::modeCombo, v -> { prefs.modeCombo(v); warnComboClash(); });
            note(prefs.withCombo(getString(R.string.pn_ls_switch_note)));
        }
        choice(R.string.pn_ls_qcombo, new String[]{getString(R.string.pn_ls_combo_off), "SELECT", "L3", "R3", "SELECT + START", "LB + RB", "LB + RB + SELECT"},
                Prefs.QCOMBOS, prefs::quickCombo, v -> { prefs.quickCombo(v); warnComboClash(); });
        note(getString(R.string.pn_ls_qcombo_note));

        if (Edition.HOME) droidSettings();

        // ── Play mode's top menu: show · hide · order ──
        menuSettings();

        if (Edition.HOME) gestureAndLook();

        header(R.string.pn_ls_backup);
        row(getString(R.string.pn_ls_backup), null, v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "playnow-launcher.json");
            try { startActivityForResult(i, REQ_BACKUP); } catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show(); }
        });
        row(getString(R.string.pn_ls_restore), null, v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(i, REQ_RESTORE); } catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show(); }
        });
        if (Edition.HOME) row(getString(R.string.pn_ls_reset), null, v -> dialog().setTitle(R.string.pn_ls_reset)
                .setPositiveButton(android.R.string.ok, (x, w) -> { prefs.droidLayout(""); Toast.makeText(this, R.string.pn_ls_saved, Toast.LENGTH_SHORT).show(); })
                .setNegativeButton(android.R.string.cancel, null).show());
    }

    /** The Droid home's grid, dock, drawer (AllTimes · Duo) */
    private void droidSettings() {
        header(R.string.pn_ls_droid);
        String[] n3to8 = {"3", "4", "5", "6", "7", "8"};
        choice(R.string.pn_ls_cols, n3to8, n3to8, () -> String.valueOf(prefs.gridCols()), v -> prefs.gridCols(Integer.parseInt(v)));
        String[] n3to9 = {"3", "4", "5", "6", "7", "8", "9"};
        choice(R.string.pn_ls_rows, n3to9, n3to9, () -> String.valueOf(prefs.gridRows()), v -> prefs.gridRows(Integer.parseInt(v)));
        choice(R.string.pn_ls_icon, new String[]{"40 dp", "48 dp", "52 dp", "58 dp", "64 dp", "72 dp"}, new String[]{"40", "48", "52", "58", "64", "72"},
                () -> String.valueOf(prefs.iconSize()), v -> prefs.iconSize(Integer.parseInt(v)));
        toggle(R.string.pn_ls_labels, prefs::labels, prefs::labels);
        Map<String, String> packs = DroidHome.iconPacks(this);
        List<String> pl = new ArrayList<>(), pv = new ArrayList<>();
        pl.add(getString(R.string.pn_ls_pack_none)); pv.add("");
        for (Map.Entry<String, String> e : packs.entrySet()) { pl.add(e.getValue()); pv.add(e.getKey()); }
        choice(R.string.pn_ls_pack, pl.toArray(new String[0]), pv.toArray(new String[0]), prefs::iconPack, prefs::iconPack);
        toggle(R.string.pn_ls_dock, prefs::dock, prefs::dock);
        toggle(R.string.pn_ls_search, prefs::droidSearch, prefs::droidSearch);
        choice(R.string.pn_ls_search_w, new String[]{"40%", "50%", "60%", "70%", "80%", "90%", "100%"}, new String[]{"40", "50", "60", "70", "80", "90", "100"},
                () -> String.valueOf(prefs.droidSearchWidth()), v -> prefs.droidSearchWidth(Integer.parseInt(v)));
        String[] d = {"3", "4", "5", "6", "7"};
        choice(R.string.pn_ls_dock_n, d, d, () -> String.valueOf(prefs.dockCount()), v -> prefs.dockCount(Integer.parseInt(v)));
        choice(R.string.pn_ls_drawer, new String[]{getString(R.string.pn_ls_drawer_grid), getString(R.string.pn_ls_drawer_list)},
                new String[]{"grid", "list"}, prefs::drawerStyle, prefs::drawerStyle);
        row(getString(R.string.pn_ls_hidden), () -> String.valueOf(prefs.hiddenApps().size()), v -> hiddenApps());
        toggle(R.string.pn_ls_lock, prefs::homeLock, prefs::homeLock);
    }

    /** Play mode's top menu: show · hide · order */
    private void menuSettings() {
        header(R.string.pn_ls_menus);
        note(getString(R.string.pn_ls_menus_note));
        java.util.List<String> order = prefs.sectionOrderOf(prefs.allSectionIds(this));
        java.util.Set<String> hidden = prefs.hiddenSections();
        for (int i = 0; i < order.size(); i++) {
            final String id = order.get(i);
            final int pos = i;
            String name = sectionName(id);
            boolean shown = Prefs.sectionFixed(id) || !hidden.contains(id);
            row((shown ? "● " : "○ ") + name, () -> getString(Prefs.sectionFixed(id) ? R.string.pn_ls_menu_fixed : hidden.contains(id) ? R.string.pn_ls_menu_hidden : R.string.pn_ls_menu_shown), v -> {
                java.util.List<String> acts = new java.util.ArrayList<>();
                java.util.List<Runnable> run = new java.util.ArrayList<>();
                if (!Prefs.sectionFixed(id)) {
                    acts.add(getString(hidden.contains(id) ? R.string.pn_ls_menu_show : R.string.pn_ls_menu_hide));
                    run.add(() -> { java.util.Set<String> h = prefs.hiddenSections(); if (!h.remove(id)) h.add(id); prefs.hiddenSections(h); });
                }
                if (id.startsWith("col:")) {   // a category the user made: take it off the top menu (its apps stay in Collections)
                    acts.add(getString(R.string.pn_ls_cat_remove));
                    run.add(() -> { java.util.List<String> l = prefs.pinnedCategories(); l.remove(id.substring(4)); prefs.pinnedCategories(l); });
                }
                if (pos > 0) { acts.add(getString(R.string.pn_ls_menu_up)); run.add(() -> { java.util.List<String> o = prefs.sectionOrderOf(prefs.allSectionIds(this)); java.util.Collections.swap(o, pos, pos - 1); prefs.sectionOrder(o); }); }
                if (pos < order.size() - 1) { acts.add(getString(R.string.pn_ls_menu_down)); run.add(() -> { java.util.List<String> o = prefs.sectionOrderOf(prefs.allSectionIds(this)); java.util.Collections.swap(o, pos, pos + 1); prefs.sectionOrder(o); }); }
                new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(name)
                        .setItems(acts.toArray(new String[0]), (dlg, which) -> { run.get(which).run(); recreate(); }).show();
            });
        }
        row(getString(R.string.pn_ls_cat_add), null, v -> {   // new category: a named collection shown as its own top tab
            com.namulabs.playnow.data.Library lib = new com.namulabs.playnow.data.Library(this);
            java.util.List<String> names = new java.util.ArrayList<>();
            for (String k : lib.collections().keySet()) if (!com.namulabs.playnow.data.Library.FAVORITES.equals(k) && !prefs.pinnedCategories().contains(k)) names.add(k);
            names.add("+  " + getString(R.string.pn_new_collection));
            new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(R.string.pn_ls_cat_add)
                    .setItems(names.toArray(new String[0]), (dlg0, w) -> {
                        if (w < names.size() - 1) { java.util.List<String> l = prefs.pinnedCategories(); l.add(names.get(w)); prefs.pinnedCategories(l); recreate(); return; }
                        android.widget.EditText e = new android.widget.EditText(this);
                        e.setSingleLine(true);
                        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(R.string.pn_new_collection).setView(e)
                                .setPositiveButton(R.string.pn_ok, (dlg2, w2) -> {
                                    String n2 = e.getText().toString().trim();
                                    if (n2.isEmpty()) return;
                                    lib.createCollection(n2);
                                    java.util.List<String> l = prefs.pinnedCategories(); if (!l.contains(n2)) l.add(n2); prefs.pinnedCategories(l);
                                    android.widget.Toast.makeText(this, R.string.pn_ls_cat_added, android.widget.Toast.LENGTH_LONG).show();
                                    recreate();
                                }).setNegativeButton(R.string.pn_cancel, null).show();
                    }).show();
        });
        row(getString(R.string.pn_ls_menu_reset), null, v -> { prefs.sectionOrder(new java.util.ArrayList<>(java.util.Arrays.asList(Prefs.SECTION_IDS))); prefs.hiddenSections(new java.util.HashSet<>()); recreate(); });
    }

    /** Droid home gestures and look (AllTimes · Duo) */
    private void gestureAndLook() {
        header(R.string.pn_ls_gestures);
        choice(R.string.pn_ls_up, new String[]{getString(R.string.pn_ls_g_drawer), getString(R.string.pn_ls_g_search), getString(R.string.pn_ls_g_none)},
                new String[]{"drawer", "search", "none"}, prefs::swipeUp, prefs::swipeUp);
        choice(R.string.pn_ls_down, new String[]{getString(R.string.pn_ls_g_notif), getString(R.string.pn_ls_g_search), getString(R.string.pn_ls_g_none)},
                new String[]{"notifications", "search", "none"}, prefs::swipeDown, prefs::swipeDown);
        choice(R.string.pn_ls_dtap, new String[]{getString(R.string.pn_ls_g_none), getString(R.string.pn_ls_g_lock), getString(R.string.pn_ls_g_settings), getString(R.string.pn_ls_g_play)},
                new String[]{"none", "lock", "settings", "play"}, prefs::doubleTap, prefs::doubleTap);

        header(R.string.pn_ls_look);
        String[] dim = {"0%", "10%", "20%", "30%", "40%", "50%", "60%"};
        String[] dimV = {"0", "10", "20", "30", "40", "50", "60"};
        choice(R.string.pn_ls_dim, dim, dimV, () -> String.valueOf(prefs.wallDim()), v -> prefs.wallDim(Integer.parseInt(v)));
        choice(R.string.pn_ls_font, new String[]{"85%", "100%", "115%", "130%"}, new String[]{"0.85", "1.0", "1.15", "1.3"},
                () -> prefs.fontScale() == 1f ? "1.0" : String.valueOf(prefs.fontScale()), v -> prefs.fontScale(Float.parseFloat(v)));
        choice(R.string.pn_ls_anim, new String[]{getString(R.string.pn_ls_anim_off), getString(R.string.pn_ls_anim_fast), getString(R.string.pn_ls_anim_normal), getString(R.string.pn_ls_anim_slow)},
                new String[]{"0.0", "0.6", "1.0", "1.5"}, () -> String.valueOf(prefs.animSpeed()), v -> prefs.animSpeed(Float.parseFloat(v)));
        note(getString(R.string.pn_ls_theme_note));
    }

    private void hiddenApps() {
        android.content.pm.PackageManager pm = getPackageManager();
        List<android.content.pm.ResolveInfo> ris = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        java.util.Collections.sort(ris, (a, b) -> String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm))));
        String[] labels = new String[ris.size()], comps = new String[ris.size()];
        boolean[] on = new boolean[ris.size()];
        Set<String> hidden = prefs.hiddenApps();
        for (int i = 0; i < ris.size(); i++) {
            labels[i] = String.valueOf(ris.get(i).loadLabel(pm));
            comps[i] = new android.content.ComponentName(ris.get(i).activityInfo.packageName, ris.get(i).activityInfo.name).flattenToShortString();
            on[i] = hidden.contains(comps[i]);
        }
        dialog().setTitle(R.string.pn_ls_hidden).setMultiChoiceItems(labels, on, (x, w, c) -> on[w] = c)
                .setPositiveButton(android.R.string.ok, (x, w) -> {
                    Set<String> h = new java.util.HashSet<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) h.add(comps[i]);
                    prefs.hiddenApps(h);
                    refresh();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            if (req == REQ_BACKUP) {
                JSONObject o = new JSONObject().put("playnow_launcher", 1);
                JSONObject p = new JSONObject();
                for (Map.Entry<String, ?> e : prefs.all().entrySet()) {
                    Object v = e.getValue();
                    if (v instanceof Set) v = new JSONArray((Set<?>) v);
                    p.put(e.getKey(), new JSONObject().put("t", v == null ? "n" : v.getClass().getSimpleName()).put("v", v));
                }
                o.put("prefs", p);
                try (OutputStream os = getContentResolver().openOutputStream(u)) { os.write(o.toString(2).getBytes(StandardCharsets.UTF_8)); }
                Toast.makeText(this, R.string.pn_ls_saved, Toast.LENGTH_SHORT).show();
            } else if (req == REQ_RESTORE) {
                StringBuilder sb = new StringBuilder();
                try (InputStream is = getContentResolver().openInputStream(u)) {
                    byte[] b = new byte[8192]; int n;
                    while ((n = is.read(b)) > 0) sb.append(new String(b, 0, n, StandardCharsets.UTF_8));
                }
                JSONObject o = new JSONObject(sb.toString());
                if (o.optInt("playnow_launcher") != 1) throw new Exception("not a PlayNow launcher backup");
                JSONObject p = o.getJSONObject("prefs");
                SharedPreferences.Editor ed = getSharedPreferences("playnow_launcher", MODE_PRIVATE).edit();
                for (Iterator<String> it = p.keys(); it.hasNext(); ) {
                    String k = it.next();
                    JSONObject e = p.getJSONObject(k);
                    String t = e.optString("t");
                    switch (t) {
                        case "Boolean": ed.putBoolean(k, e.getBoolean("v")); break;
                        case "Integer": ed.putInt(k, e.getInt("v")); break;
                        case "Long": ed.putLong(k, e.getLong("v")); break;
                        case "Float": case "Double": ed.putFloat(k, (float) e.getDouble("v")); break;
                        case "String": ed.putString(k, e.getString("v")); break;
                        case "JSONArray": {
                            JSONArray a = e.getJSONArray("v");
                            Set<String> s = new java.util.HashSet<>();
                            for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
                            ed.putStringSet(k, s);
                            break;
                        }
                    }
                }
                ed.apply();
                Toast.makeText(this, R.string.pn_ls_restored, Toast.LENGTH_SHORT).show();
                recreate();
            }
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.pn_ls_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** A forced orientation needs "modify system settings" to lock the system rotation. */
    private void askForced(String v) {
        if (!Orient.forced(v) || Permissions.canWriteSettings(this)) return;
        new android.app.AlertDialog.Builder(this).setTitle(R.string.pn_ls_o_perm_title).setMessage(R.string.pn_ls_o_perm)
                .setPositiveButton(R.string.pn_ls_o_perm_go, (d, w) -> Permissions.grantWriteSettings(this))
                .setNegativeButton(android.R.string.cancel, null).show();
    }
}
