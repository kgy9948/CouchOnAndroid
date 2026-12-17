package com.namulabs.playnow.model;

import java.util.ArrayList;
import java.util.List;

/** A named group of tiles: Home, Games, Streaming, Apps, Emulation, Collections, Settings. */
public class Section {
    public static final String HOME = "home", GAMES = "games", STREAM = "stream", APPS = "apps",
            EMU = "emu", COLLECTIONS = "collections", SETTINGS = "settings";

    public final String id;
    public final String title;
    public final char symbol;
    public final List<Tile> tiles = new ArrayList<>();

    public Section(String id, String title, char symbol) {
        this.id = id;
        this.title = title;
        this.symbol = symbol;
    }
}
