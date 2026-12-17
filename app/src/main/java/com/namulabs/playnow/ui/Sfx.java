package com.namulabs.playnow.ui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import com.namulabs.playnow.Prefs;

import java.util.HashMap;
import java.util.Map;

/**
 * UI sounds (move, select, back, toggle, launch, error, boot), synthesized for PlayNow — one timbre per theme:
 * PlayNow (bubbly), Cross (glassy), Metro (dry click), Hybrid (snappy pop), Compact (subtle).
 * Settings › Look › Sounds turns them off; the volume follows the media volume scaled by Sounds volume.
 */
public final class Sfx {
    public static final String MOVE = "move", SELECT = "select", BACK = "back", TOGGLE = "toggle", LAUNCH = "launch", ERROR = "error", BOOT = "boot";
    private static SoundPool pool;
    private static final Map<String, Integer> ids = new HashMap<>();
    private static String loadedTheme = "";
    private static boolean on = true;
    private static float volume = 0.7f;
    private static long lastMove;

    private Sfx() {}

    /** Theme of the sound set for a home layout. */
    public static String themeFor(String skin) {
        switch (skin) {
            case Prefs.SKIN_XMB: return "cross";
            case Prefs.SKIN_HUB: return "metro";
            case Prefs.SKIN_SHELF: return "hybrid";
            case Prefs.SKIN_COMPACT: return "compact";
            default: return "playnow";
        }
    }

    /** (Re)load the sound set for the current settings. Cheap when nothing changed. */
    public static synchronized void init(Context c) {
        Prefs p = new Prefs(c);
        on = p.sfx();
        volume = p.sfxVolume() / 100f;
        String theme = themeFor(p.skin());
        if (!on || theme.equals(loadedTheme)) return;
        Context app = c.getApplicationContext();
        if (pool == null) {
            pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        }
        for (Integer id : ids.values()) pool.unload(id);
        ids.clear();
        for (String k : new String[]{MOVE, SELECT, BACK, TOGGLE, LAUNCH, ERROR, BOOT}) {
            int res = app.getResources().getIdentifier("sfx_" + theme + "_" + k, "raw", app.getPackageName());
            if (res != 0) ids.put(k, pool.load(app, res, 1));
        }
        loadedTheme = theme;
    }

    public static void play(String kind) {
        if (!on || pool == null) return;
        if (MOVE.equals(kind)) {   // fast scrolling: at most one tick every 45 ms
            long now = System.currentTimeMillis();
            if (now - lastMove < 45) return;
            lastMove = now;
        }
        Integer id = ids.get(kind);
        if (id != null) pool.play(id, volume, volume, 1, 0, 1f);
    }
}
