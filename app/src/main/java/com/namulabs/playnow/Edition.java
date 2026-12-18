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
 * </ul>
 * The flags are compile-time constants, so code behind {@code if (Edition.HOME)} / {@code if (Edition.DUAL)} is
 * left out of the editions that lack the feature; the manifest pieces live in src/alltimes and src/duo.
 */
public final class Edition {
    private Edition() {}

    /** "compact" · "alltimes" · "duo" */
    public static final String ID = BuildConfig.EDITION;
    /** "PlayNow Compact" · "PlayNow AllTimes" · "PlayNow Duo" */
    public static final String NAME = BuildConfig.EDITION_NAME;
    /** Home launcher: HOME category, Home button, lock screen, open on boot, Droid mode, quick menu from other apps */
    public static final boolean HOME = BuildConfig.EDITION_HOME;
    /** Second screen, TV and external display */
    public static final boolean DUAL = BuildConfig.EDITION_DUAL;

    /** Release asset name part: PlayNow-&lt;Tag&gt;-&lt;version&gt;-&lt;abi&gt;.apk ("Compact" · "AllTimes" · "Duo") */
    public static String assetTag() { return NAME.substring(NAME.indexOf(' ') + 1); }
}
