package com.namulabs.playnow.model;

import android.content.ComponentName;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;

/** One launchable thing shown by every skin: an app, a game, a ROM, a PC, a PC app, an action or a setting. */
public class Tile {
    public enum Kind { APP, GAME, EMULATOR, ROM, PC, STREAM_APP, ACTION, SETTING }

    public final Kind kind;
    /** Stable id used for recents, favourites and collections, e.g. "app:com.foo/.Main", "rom:content://…", "pc:UUID", "sapp:UUID:123". */
    public final String id;
    public String title;
    public String subtitle = "";
    public String badge;          // small label, e.g. "PlayNow", "GBA"
    public Drawable icon;         // app icon
    public Bitmap art;            // box art / cover
    public int color;             // fallback tile colour
    public char glyph;            // fallback letter or symbol
    public boolean online = true;
    public boolean running;
    public long lastUsed;

    // References used by launch actions
    public String pkg;
    public ComponentName component;
    public Uri uri;
    public String system;
    public ComputerDetails pc;
    public NvApp nvApp;
    public Runnable action;
    public String shortcutId;     // an app shortcut (LauncherApps): opened with startShortcut

    public Tile(Kind kind, String id, String title) {
        this.kind = kind;
        this.id = id;
        this.title = title == null ? "" : title;
        this.glyph = this.title.isEmpty() ? '?' : Character.toUpperCase(this.title.charAt(0));
        this.color = colorFor(id);
    }

    /** Pleasant stable colour from the id (used when there is no icon or art). */
    public static int colorFor(String id) {
        int[] colors = {0xFFFF5FA2, 0xFF7B3DFF, 0xFF3FA9FF, 0xFF2ECC9A, 0xFFFFB020, 0xFFFF7849, 0xFF8E7CFF, 0xFF22C7E8};
        return colors[Math.abs(id == null ? 0 : id.hashCode()) % colors.length];
    }
}
