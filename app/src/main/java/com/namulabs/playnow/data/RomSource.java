package com.namulabs.playnow.data;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import com.namulabs.playnow.model.Tile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** ROM files found in folders the user picked (Storage Access Framework), grouped by system. */
public final class RomSource {
    /** system id → [display name, extensions…]. Ambiguous containers (iso, chd, zip, 7z) use the folder name. */
    public static final Map<String, String[]> SYSTEMS = new LinkedHashMap<>();
    static {
        SYSTEMS.put("gb", new String[]{"Game Boy", "gb"});
        SYSTEMS.put("gbc", new String[]{"Game Boy Color", "gbc"});
        SYSTEMS.put("gba", new String[]{"Game Boy Advance", "gba"});
        SYSTEMS.put("nds", new String[]{"Nintendo DS", "nds"});
        SYSTEMS.put("3ds", new String[]{"Nintendo 3DS", "3ds", "cci", "cia", "3dsx"});
        SYSTEMS.put("nes", new String[]{"NES / Famicom", "nes", "fds", "unf"});
        SYSTEMS.put("snes", new String[]{"SNES / Super Famicom", "sfc", "smc"});
        SYSTEMS.put("n64", new String[]{"Nintendo 64", "n64", "z64", "v64"});
        SYSTEMS.put("gc", new String[]{"GameCube", "gcm", "gcz", "rvz"});
        SYSTEMS.put("wii", new String[]{"Wii", "wbfs", "wia"});
        SYSTEMS.put("psx", new String[]{"PlayStation", "pbp", "cue", "m3u"});
        SYSTEMS.put("ps2", new String[]{"PlayStation 2"});
        SYSTEMS.put("psp", new String[]{"PSP", "cso"});
        SYSTEMS.put("md", new String[]{"Mega Drive / Genesis", "md", "gen", "smd"});
        SYSTEMS.put("sms", new String[]{"Master System", "sms"});
        SYSTEMS.put("gg", new String[]{"Game Gear", "gg"});
        SYSTEMS.put("dc", new String[]{"Dreamcast", "cdi", "gdi"});
        SYSTEMS.put("saturn", new String[]{"Saturn"});
        SYSTEMS.put("pce", new String[]{"PC Engine", "pce"});
        SYSTEMS.put("ngp", new String[]{"Neo Geo Pocket", "ngp", "ngc"});
        SYSTEMS.put("ws", new String[]{"WonderSwan", "ws", "wsc"});
        SYSTEMS.put("arcade", new String[]{"Arcade"});
        SYSTEMS.put("disc", new String[]{"Disc image"});
    }
    private static final String[][] FOLDER_HINTS = {
            {"ps2", "ps2", "playstation 2", "playstation2"}, {"psp", "psp"}, {"psx", "psx", "ps1", "playstation"},
            {"gc", "gamecube", "ngc"}, {"wii", "wii"}, {"dc", "dreamcast"}, {"saturn", "saturn"},
            {"arcade", "arcade", "mame", "fbneo", "neogeo"}, {"3ds", "3ds"}, {"nds", "nds"}, {"n64", "n64"},
            {"snes", "snes", "sfc"}, {"nes", "nes", "famicom"}, {"gba", "gba"}, {"md", "genesis", "megadrive", "mega drive"},
    };
    private static final int MAX_FILES = 4000;
    private static final int MAX_DEPTH = 4;

    private RomSource() {}

    public static String systemName(String id) {
        String[] s = SYSTEMS.get(id);
        return s == null ? id : s[0];
    }

    /** Guess the system for a file name inside a folder path, or null when it is not a game file. */
    public static String guess(String name, String folderPath) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return null;
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String[]> e : SYSTEMS.entrySet()) {
            String[] v = e.getValue();
            for (int i = 1; i < v.length; i++) if (v[i].equals(ext)) return e.getKey();
        }
        if (ext.equals("iso") || ext.equals("chd") || ext.equals("zip") || ext.equals("7z") || ext.equals("bin") || ext.equals("elf")) {
            String p = folderPath.toLowerCase(Locale.ROOT);
            for (String[] h : FOLDER_HINTS) for (int i = 1; i < h.length; i++) if (p.contains(h[i])) return h[0];
            if (ext.equals("iso") || ext.equals("chd")) return "disc";
        }
        return null;
    }

    /** Scan every picked folder (slow: call off the UI thread) and cache the result. */
    public static List<Tile> scan(Context c, Set<String> treeUris) {
        List<Tile> out = new ArrayList<>();
        ContentResolver cr = c.getContentResolver();
        for (String s : treeUris) {
            try {
                Uri tree = Uri.parse(s);
                String rootDoc = DocumentsContract.getTreeDocumentId(tree);
                walk(cr, tree, rootDoc, "", 0, out);
            } catch (Exception ignored) {
                // Permission lost or folder removed: skip
            }
            if (out.size() >= MAX_FILES) break;
        }
        Collections.sort(out, (a, b) -> a.title.compareToIgnoreCase(b.title));
        save(c, out);
        return out;
    }

    private static void walk(ContentResolver cr, Uri tree, String docId, String path, int depth, List<Tile> out) {
        if (depth > MAX_DEPTH || out.size() >= MAX_FILES) return;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        String[] cols = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE};
        try (Cursor cur = cr.query(children, cols, null, null, null)) {
            if (cur == null) return;
            while (cur.moveToNext() && out.size() < MAX_FILES) {
                String id = cur.getString(0), name = cur.getString(1), mime = cur.getString(2);
                if (name == null || name.startsWith(".")) continue;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    walk(cr, tree, id, path + "/" + name, depth + 1, out);
                    continue;
                }
                String sys = guess(name, path);
                if (sys == null) continue;
                // Multi-disc: prefer .m3u / .cue over their .bin parts (bin is never matched), keep everything else
                Uri uri = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                Tile t = new Tile(Tile.Kind.ROM, "rom:" + uri, stripExt(name));
                t.uri = uri;
                t.system = sys;
                t.badge = sys.toUpperCase(Locale.ROOT);
                t.subtitle = systemName(sys);
                out.add(t);
            }
        } catch (Exception ignored) {
        }
    }

    public static String stripExt(String name) {
        int dot = name.lastIndexOf('.');
        String s = dot > 0 ? name.substring(0, dot) : name;
        // Drop common dump tags: "Game (USA) [!]" → "Game"
        s = s.replaceAll("\\s*[\\[(][^\\])]*[\\])]", "").trim();
        return s.isEmpty() ? name : s;
    }

    private static File cacheFile(Context c) { return new File(c.getFilesDir(), "roms.json"); }

    private static void save(Context c, List<Tile> roms) {
        try {
            JSONArray arr = new JSONArray();
            for (Tile t : roms) {
                JSONObject o = new JSONObject();
                o.put("u", t.uri.toString()).put("t", t.title).put("s", t.system);
                arr.put(o);
            }
            try (FileOutputStream fo = new FileOutputStream(cacheFile(c))) {
                fo.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }

    /** Last scan result (fast, for start-up). */
    public static List<Tile> cached(Context c) {
        List<Tile> out = new ArrayList<>();
        File f = cacheFile(c);
        if (!f.exists()) return out;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = in.read(b);
            JSONArray arr = new JSONArray(new String(b, 0, Math.max(0, n), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Uri uri = Uri.parse(o.getString("u"));
                Tile t = new Tile(Tile.Kind.ROM, "rom:" + uri, o.getString("t"));
                t.uri = uri;
                t.system = o.getString("s");
                t.badge = t.system.toUpperCase(Locale.ROOT);
                t.subtitle = systemName(t.system);
                out.add(t);
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
