package com.namulabs.playnow;

import com.limelight.BuildConfig;

/**
 * Which PlayNow this build is (product flavor dimension "edition", see app/build.gradle):
 * <ul>
 *   <li><b>Compact</b> ({@code com.namulabs.playnow.compact}): a normal app — library, PC streaming (incl. P2P),
 *       controller UI and settings. Not a home app, no second screen / TV.</li>
 *   <li><b>AllTimes</b> ({@code com.namulabs.playnow.alltimes}): Compact + the home launcher (Home button quick menu,
 *       lock screen, open on boot, Play ↔ Droid mode, quick menu from other apps). No second screen / TV.</li>
 *   <li><b>Duo</b> ({@code com.namulabs.playnow}, the full app as before 0.9.0): everything, with second screen,
 *       TV and external display.</li>
 *   <li><b>Stream</b> ({@code com.namulabs.playnow.stream}): only the streaming player, like Moonlight or Parsec —
 *       PC list, app list and stream settings (src/stream). No library, launcher, quick menu or lock screen.</li>
 * </ul>
 * The flags are compile-time constants, so code behind {@code if (Edition.HOME)} / {@code if (Edition.DUAL)} is
 * left out of the editions that lack the feature; the manifest pieces live in src/alltimes, src/duo and src/stream.
 */
public final class Edition {
    private Edition() {}

    /** "compact" · "alltimes" · "duo" · "stream" */
    public static final String ID = BuildConfig.EDITION;
    /** "PlayNow Compact" · "PlayNow AllTimes" · "PlayNow Duo" · "PlayNow Stream" */
    public static final String NAME = BuildConfig.EDITION_NAME;
    /** Home launcher: HOME category, Home button, lock screen, open on boot, Droid mode, quick menu from other apps */
    public static final boolean HOME = BuildConfig.EDITION_HOME;
    /** Second screen, TV and external display */
    public static final boolean DUAL = BuildConfig.EDITION_DUAL;
    /** Streaming only: StreamHomeActivity (src/stream) is the main screen, LauncherActivity is not in the app */
    public static final boolean STREAM = BuildConfig.EDITION_STREAM;

    /** Release asset name part: PlayNow-&lt;Tag&gt;-&lt;version&gt;-&lt;abi&gt;.apk ("Compact" · "AllTimes" · "Duo" · "Stream") */
    public static String assetTag() { return NAME.substring(NAME.indexOf(' ') + 1); }

    /**
     * Where Moonlight's own screens go for "the PC list" ({@code PcView}) and "a PC's apps" ({@code AppView}).
     * Stream leaves both out and shows them in its main screen; the extra {@code UUID} opens that PC's apps there.
     */
    public static android.content.Intent moonlightScreen(android.content.Context c, Class<?> original) {
        return STREAM ? new android.content.Intent().setClassName(c, "com.namulabs.playnow.StreamHomeActivity")
                : new android.content.Intent(c, original);
    }
}
