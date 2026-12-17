package com.namulabs.playnow.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Recents, favourites and user collections (ids only; resolved against the catalog). */
public final class Library {
    private static final int MAX_RECENTS = 30;
    private final SharedPreferences sp;

    public Library(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("playnow_library", Context.MODE_PRIVATE);
    }

    // ── recents: [{id, t}] newest first ──
    public List<String> recents() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("recents", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i).getString("id"));
        } catch (Exception ignored) {}
        return out;
    }

    public long lastUsed(String id) {
        try {
            JSONArray a = new JSONArray(sp.getString("recents", "[]"));
            for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).getString("id").equals(id)) return a.getJSONObject(i).optLong("t");
        } catch (Exception ignored) {}
        return 0;
    }

    public void touch(String id) {
        try {
            JSONArray a = new JSONArray(sp.getString("recents", "[]"));
            JSONArray b = new JSONArray();
            b.put(new JSONObject().put("id", id).put("t", System.currentTimeMillis()));
            for (int i = 0; i < a.length() && b.length() < MAX_RECENTS; i++) {
                if (!a.getJSONObject(i).getString("id").equals(id)) b.put(a.getJSONObject(i));
            }
            sp.edit().putString("recents", b.toString()).apply();
        } catch (Exception ignored) {}
    }

    public void forget(String id) {
        try {
            JSONArray a = new JSONArray(sp.getString("recents", "[]"));
            JSONArray b = new JSONArray();
            for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).getString("id").equals(id)) b.put(a.getJSONObject(i));
            sp.edit().putString("recents", b.toString()).apply();
        } catch (Exception ignored) {}
    }

    // ── the last app/game launched from the launcher (for the quick menu "resume") ──
    public void setLastLaunched(String id, String pkg) {
        sp.edit().putString("last_id", id).putString("last_pkg", pkg).putLong("last_t", System.currentTimeMillis()).apply();
    }
    public String lastLaunchedId() { return sp.getString("last_id", null); }
    public String lastLaunchedPkg() { return sp.getString("last_pkg", null); }
    public long lastLaunchedTime() { return sp.getLong("last_t", 0); }

    // ── collections: name → [ids]; "★" is favourites ──
    public static final String FAVORITES = "★";

    public Map<String, List<String>> collections() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        try {
            JSONObject o = new JSONObject(sp.getString("collections", "{}"));
            Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONArray a = o.getJSONArray(k);
                List<String> ids = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) ids.add(a.getString(i));
                out.put(k, ids);
            }
        } catch (Exception ignored) {}
        if (!out.containsKey(FAVORITES)) {
            Map<String, List<String>> m = new LinkedHashMap<>();
            m.put(FAVORITES, new ArrayList<>());
            m.putAll(out);
            out = m;
        }
        return out;
    }

    private void saveCollections(Map<String, List<String>> m) {
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, List<String>> e : m.entrySet()) o.put(e.getKey(), new JSONArray(e.getValue()));
            sp.edit().putString("collections", o.toString()).apply();
        } catch (Exception ignored) {}
    }

    public boolean inCollection(String name, String id) {
        List<String> l = collections().get(name);
        return l != null && l.contains(id);
    }

    /** Add or remove; returns true when the id is now in the collection. */
    public boolean toggle(String name, String id) {
        Map<String, List<String>> m = collections();
        List<String> l = m.get(name);
        if (l == null) { l = new ArrayList<>(); m.put(name, l); }
        boolean now;
        if (l.contains(id)) { l.remove(id); now = false; } else { l.add(0, id); now = true; }
        saveCollections(m);
        return now;
    }

    public void createCollection(String name) {
        Map<String, List<String>> m = collections();
        if (!m.containsKey(name)) { m.put(name, new ArrayList<>()); saveCollections(m); }
    }

    public void deleteCollection(String name) {
        if (FAVORITES.equals(name)) return;
        Map<String, List<String>> m = collections();
        m.remove(name);
        saveCollections(m);
    }
}
