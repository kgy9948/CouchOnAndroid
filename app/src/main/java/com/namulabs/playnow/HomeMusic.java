package com.namulabs.playnow;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

/**
 * Quiet background music on the home (Settings › Look › Home music), like a console's menu music.
 * Plays only while the Play mode home is in front; fades out when an app, a stream or settings open,
 * and does not start over music another app is already playing. Tracks: Pixabay music (SOUNDS.md).
 */
public final class HomeMusic {
    public static final String[] TRACKS = {"glass", "pads", "piano"};

    private static MediaPlayer mp;
    private static String loaded = "";
    private static float vol, target;
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static final Runnable ramp = new Runnable() {
        @Override public void run() {
            if (mp == null) return;
            float step = 0.02f;
            vol = vol < target ? Math.min(target, vol + step) : Math.max(target, vol - step * 2);
            try { mp.setVolume(vol, vol); } catch (Exception ignored) { }
            if (vol == target) {
                if (target == 0f) { try { mp.pause(); } catch (Exception ignored) { } }
                return;
            }
            h.postDelayed(this, 40);
        }
    };

    private HomeMusic() {}

    private static int res(String track) {
        switch (track) {
            case "pads": return com.limelight.R.raw.music_pads;
            case "piano": return com.limelight.R.raw.music_piano;
            default: return com.limelight.R.raw.music_glass;
        }
    }

    /** The home is in front (or the setting changed): play or stop as set. */
    public static void home(Context c) {
        Prefs p = new Prefs(c);
        if (!p.homeMusic() || Prefs.DROID.equals(p.launcherMode())) { stop(); return; }
        float t = p.homeMusicVolume() / 100f;
        boolean playing = mp != null && mp.isPlaying();
        if (!playing) {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && am.isMusicActive()) return;   // another app is playing music: leave it alone
        }
        String track = p.homeMusicTrack();
        if (mp == null || !track.equals(loaded)) {
            release();
            try {
                mp = MediaPlayer.create(c.getApplicationContext(), res(track),
                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(), 0);
            } catch (Exception e) { mp = null; }
            if (mp == null) return;
            mp.setLooping(true);
            loaded = track;
            vol = 0f;
            mp.setVolume(0f, 0f);
        }
        try { if (!mp.isPlaying()) mp.start(); } catch (Exception e) { release(); return; }
        target = t;
        h.removeCallbacks(ramp);
        h.post(ramp);
    }

    /** Leaving the home: fade out and pause (keeps the place in the track). */
    public static void away() {
        if (mp == null) return;
        target = 0f;
        h.removeCallbacks(ramp);
        h.post(ramp);
    }

    /** Off: stop and free. */
    public static void stop() {
        h.removeCallbacks(ramp);
        release();
    }

    private static void release() {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } }
        mp = null;
        loaded = "";
        vol = 0f;
    }

    public static String label(Context c, String track) {
        switch (track) {
            case "pads": return c.getString(com.limelight.R.string.pn_music_pads);
            case "piano": return c.getString(com.limelight.R.string.pn_music_piano);
            default: return c.getString(com.limelight.R.string.pn_music_glass);
        }
    }
}
