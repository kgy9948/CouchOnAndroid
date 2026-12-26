package com.namulabs.playnow;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import org.junit.Test;

import java.util.Collections;
import java.util.Set;

/** The rules of FreeDroidWarn: when to ask, and what counts as opening the app. */
public class FreeDroidWarnTest {
    private static final Set<String> ICON = Collections.singleton(Intent.CATEGORY_LAUNCHER), HOME = Collections.singleton(Intent.CATEGORY_HOME);

    @Test public void asksUntilAnswered() { assertTrue(FreeDroidWarn.due(false, 0, 41)); }
    @Test public void untilTheNextUpdate() { assertFalse(FreeDroidWarn.due(false, 41, 41)); assertTrue(FreeDroidWarn.due(false, 41, 42)); assertFalse(FreeDroidWarn.due(false, 41, 40)); }
    @Test public void never() { assertFalse(FreeDroidWarn.due(true, 0, 99)); }
    @Test public void onlyTheAppIcon() {
        assertTrue(FreeDroidWarn.normal(Intent.ACTION_MAIN, ICON, false));
        assertTrue(FreeDroidWarn.normal(Intent.ACTION_MAIN, Collections.singleton(Intent.CATEGORY_LEANBACK_LAUNCHER), false));
        assertFalse("Home button", FreeDroidWarn.normal(Intent.ACTION_MAIN, HOME, false));
        assertFalse("floating button", FreeDroidWarn.normal(null, null, false));
        assertFalse("link", FreeDroidWarn.normal(Intent.ACTION_VIEW, null, true));
    }
    @Test public void linkColourIsReadable() { assertTrue(FreeDroidWarn.contrast(0xFF000000, 0xFFFFFFFF) > 20); assertTrue(FreeDroidWarn.contrast(0xFF34BEED, 0xFFFFFFFF) < 4.5); }
}
