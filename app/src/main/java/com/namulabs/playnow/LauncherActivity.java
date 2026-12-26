package com.namulabs.playnow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.binding.PlatformBinding;
import com.limelight.computers.ComputerManagerService;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.nvstream.wol.WakeOnLanSender;
import com.limelight.preferences.AddComputerManually;
import com.limelight.utils.ServerHelper;
import com.namulabs.playnow.data.AppSource;
import com.namulabs.playnow.data.Catalog;
import com.namulabs.playnow.data.Library;
import com.namulabs.playnow.data.RomSource;
import com.namulabs.playnow.data.Shortcuts;
import com.namulabs.playnow.model.Section;
import com.namulabs.playnow.model.Tile;
import com.namulabs.playnow.skins.Skin;
import com.namulabs.playnow.ui.Art;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PlayNow home: an Android HOME launcher with console-style layouts, streaming from PlayNow / Sunshine
 * hosts built in, a Home-button quick menu and second-display support.
 */
public class LauncherActivity extends Activity implements Skin.Host, Catalog.Listener, QuickMenu.Listener, SecondScreen.Companion {
    private static final int REQ_TREE = 41;
    private static final Set<String> offeredAutoConnect = new HashSet<>();

    private Catalog catalog;
    private Prefs prefs;
    private Skin skin;
    private FrameLayout root;
    private FrameLayout content;
    private QuickMenu quickMenu;
    private DroidHome droid;   // Droid mode (phone-style home); null in Play mode
    private final java.util.Set<Integer> held = new java.util.HashSet<>();
    private int builtScale;
    private SecondScreen second;
    private String secondSig = "";
    private DisplayManager displays;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String signature;
    private boolean away;            // another app covered us since the last Home press
    private boolean openingOwn;      // we started one of our own screens
    private boolean resumed;
    private AlertDialog dialog;
    private PickMenu pick;
    // ── Screen saver ──
    private Saver saver;
    private long lastInput = System.currentTimeMillis();
    private final Runnable saverTick = new Runnable() { @Override public void run() { saverCheck(); main.postDelayed(this, 10000); } };

    private void saverCheck() {
        int min = prefs.saverMin();
        android.view.Window w = getWindow();
        if (min <= 0 || !resumed) { w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); return; }
        if (saver != null && saver.showing()) {
            int off = prefs.saverOffAfter();   // after this long the system may turn the screen off as usual
            if (off > 0 && saver.shownMinutes() >= off) w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            return;
        }
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);   // stay on so the saver can show
        boolean busy = quickMenu.showing() || (pick != null && pick.showing()) || (droidPick != null && droidPick.showing()) || (dialog != null && dialog.isShowing());
        if (!busy && System.currentTimeMillis() - lastInput >= min * 60000L)
            saver = Saver.show(this, prefs, prefs.saverStyle(), () -> { saver = null; lastInput = System.currentTimeMillis(); saverCheck(); });
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        lastInput = System.currentTimeMillis();
        return super.dispatchTouchEvent(ev);
    }   // PlayNow's own option menu, in the look of the home

    /** Show a short choice in the home's own look (not an Android dialog). */
    void choose(String title, List<String> labels, PickMenu.OnPick p) { pick.show(menuHost(), title, labels, p); }

    /** Where PlayNow's menus show: on the TV / external screen when the home is there (TV mode), else here. */
    ViewGroup menuHost() {
        if (second != null && second.isTv() && second.overlayHost() != null) return second.overlayHost();
        return root;
    }
    void choose(String title, String[] labels, PickMenu.OnPick p) { choose(title, java.util.Arrays.asList(labels), p); }
    private PickMenu droidPick;
    /** Droid mode's menus: a round card in the middle, in Droid mode's colours */
    void chooseDroid(String title, String[] labels, PickMenu.OnPick p) {
        if (droidPick == null) droidPick = new PickMenu(this, Palette.of("droid", dark), "droid");
        droidPick.show(menuHost(), title, java.util.Arrays.asList(labels), p);
    }
    private boolean dark;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (skin != null) skin.tick();
            if (second != null) second.tick();
            main.postDelayed(this, 30_000);
        }
    };

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { refreshDisplays(); }
        @Override public void onDisplayRemoved(int id) { refreshDisplays(); }
        @Override public void onDisplayChanged(int id) {}
    };

    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(Lang.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        AfterUpdate.seen(this);
        prefs = new Prefs(this);
        Labs.recover(this);   // a stream that crashed may have left system values changed by Labs
        applyLockScreen();
        if (state == null) new com.limelight.utils.ShortcutHelper(this).retireTerminateShortcuts();
        builtScale = prefs.uiScale();
        if (state == null && !"last".equals(prefs.bootMode())) prefs.launcherMode(prefs.bootMode());
        com.namulabs.playnow.ui.Motion.init(this, prefs.motion());
        com.namulabs.playnow.ui.Sfx.init(this);
        catalog = new Catalog(this);
        catalog.setListener(this);
        // Always a translucent surface, in Play mode too: the renderer decides once, when the window is created,
        // whether it must clear each frame. Created opaque (Play) and switched to Droid (see-through, wallpaper)
        // it never clears again — black background and afterimages until the app restarts.
        getWindow().setFormat(android.graphics.PixelFormat.TRANSLUCENT);
        root = new FrameLayout(this);
        content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        buildSkin();
        cfgSig = cfgSigOf(getResources().getConfiguration());
        immersive();
        if (state == null && prefs.bootAnim()) com.namulabs.playnow.ui.BootView.play(this, prefs.skin(), skin.palette(), false);
        if (!prefs.setupDone()) {   // after the boot animation
            openingOwn = true;
            main.postDelayed(() -> { if (!isFinishing()) startActivity(new Intent(this, SetupActivity.class)); }, prefs.bootAnim() ? 2300 : 0);
        }
        // the notice about Android developer verification: only when opened with the app icon, never with the Home button
        FreeDroidWarn.attach(this, state, () -> skin.palette(), () -> prefs.setupDone() && !openingOwn && !quickMenu.showing() && !com.namulabs.playnow.ui.BootView.showing(this));
        catalog.start();
        if (Edition.DUAL) {   // second screen / TV: Duo only
            displays = (DisplayManager) getSystemService(DISPLAY_SERVICE);
            displays.registerDisplayListener(displayListener, main);
        }
    }

    private String currentSignature() {
        return prefs.skin() + "|" + prefs.theme() + "|" + prefs.lang() + "|" + prefs.homeMode() + "|" + prefs.displayRole()
                + "|" + prefs.launcherMode() + "|" + prefs.orient(prefs.launcherMode()) + "|" + prefs.gridCols() + "x" + prefs.gridRows()
                + "|" + prefs.iconSize() + prefs.labels() + prefs.dock() + prefs.dockCount() + prefs.drawerStyle() + prefs.hiddenApps().hashCode()
                + "|" + prefs.wallDim() + prefs.fontScale() + prefs.animSpeed() + prefs.iconPack() + prefs.homeLock() + (prefs.droidLayout().isEmpty() ? "0" : "1") + prefs.droidSearch() + prefs.droidSearchWidth() + prefs.modeCombo() + prefs.sectionsSig()
                + "|" + prefs.display2Main() + prefs.display2Pick() + prefs.display2Scale() + prefs.display2Width() + prefs.display2Margin() + prefs.display2Dim() + prefs.display2Awake() + prefs.display2Companion();
    }

    private void buildSkin() {
        dark = prefs.dark(this);
        signature = currentSignature();
        String keep = skin == null ? Section.HOME : skin.section();
        skin = Skin.create(prefs.skin(), this, this, dark);
        quickMenu = new QuickMenu(this, skin.palette(), this);
        if (pick != null && pick.showing()) pick.close();
        pick = new PickMenu(this, skin.palette(), prefs.skin());
        content.removeAllViews();
        applyOrientation();
        if (droid != null) { droid.stop(); droid = null; }
        if (Prefs.DROID.equals(prefs.launcherMode()) && !(second != null && second.isTv())) {
            droid = new DroidHome(this, droidHost());
            content.addView(droid.build(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            droid.start();
            wallpaper(true);
            return;
        }
        wallpaper(false);
        if (second != null && second.isTv()) {
            if ("blank".equals(prefs.display2Main())) {
                View blank = new View(this);
                blank.setBackgroundColor(0xFF000000);
                content.addView(blank);
            } else content.addView(remotePanel());
        } else {
            content.addView(skin.build(content), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (!Section.HOME.equals(keep)) skin.showSection(keep);
            skin.focusFirst();
        }
        getWindow().setNavigationBarColor(skin.palette().bg);
    }

    private void immersive() {
        if (droid != null) {   // a phone home keeps the status bar
            com.namulabs.playnow.ui.Bars.apply(getWindow(), true, false, false);
            com.namulabs.playnow.ui.Bars.frameRate(getWindow(), prefs.uiFps());
            com.namulabs.playnow.ui.Bars.edgeToEdge(getWindow(), true);
        } else {
            com.namulabs.playnow.ui.Bars.edgeToEdge(getWindow(), false);
            com.namulabs.playnow.ui.Bars.apply(getWindow(), prefs);
        }
    }

    // ── Play ↔ Droid ──
    private void wallpaper(boolean on) {
        if (on) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            getWindow().setStatusBarColor(0);
            getWindow().setNavigationBarColor(0);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(skin.palette().bg));
            getWindow().setNavigationBarColor(skin.palette().bg);
        }
        immersive();
    }

    private void applyOrientation() {
        String v = prefs.orient(prefs.launcherMode());
        int o = Orient.request(v);
        if (Orient.forced(v)) {   // forced: the system rotation follows too (works where app requests are ignored)
            if (resumed) Orient.enter(this, v);
            if (getRequestedOrientation() != o) setRequestedOrientation(o);
            return;
        }
        Orient.leave(this);
        // Large screens (Android 12L+ tablets, foldables): the system may ignore a home app's orientation request and
        // letterbox it instead — a landscape box on a portrait screen. Once that happens, stop forcing and fill the screen.
        if (orientIgnored && o != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER) o = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER;
        if (getRequestedOrientation() != o) setRequestedOrientation(o);
    }

    private static boolean orientIgnored;

    /** True when the window is a letterbox inside a bigger screen (not split screen / freeform). */
    private boolean letterboxed() {
        if (android.os.Build.VERSION.SDK_INT < 30 || isInMultiWindowMode()) return false;
        android.graphics.Rect cur = getWindowManager().getCurrentWindowMetrics().getBounds();
        android.graphics.Rect max = getWindowManager().getMaximumWindowMetrics().getBounds();
        return cur.width() < max.width() * 0.97f || cur.height() < max.height() * 0.97f;
    }

    private void checkLetterbox() {
        if (!orientIgnored && letterboxed()) {
            orientIgnored = true;
            applyOrientation();
        }
    }

    /** Switch launcher mode with a short zoom-and-fade. */
    public void switchMode(String mode) {
        if (!Edition.HOME && Prefs.DROID.equals(mode)) return;   // Droid mode is part of the launcher (AllTimes · Duo)
        if (mode.equals(prefs.launcherMode())) return;
        quickMenu.hide();
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.LAUNCH);
        prefs.launcherMode(mode);
        HomeMusic.home(this);   // Play mode plays the home music, Droid mode does not
        boolean anim = com.namulabs.playnow.ui.Motion.on();
        Runnable swap = () -> {
            buildSkin();
            signature = currentSignature();
            if (anim) {
                content.setAlpha(0f); content.setScaleX(1.06f); content.setScaleY(1.06f);
                content.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
            }
            Toast.makeText(this, prefs.withCombo(getString(Prefs.DROID.equals(mode) ? R.string.pn_droid_now_droid : R.string.pn_droid_now_play)), Toast.LENGTH_SHORT).show();
        };
        if (anim) content.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(170).withEndAction(swap).start();
        else swap.run();
    }

    public void toggleMode() { switchMode(Prefs.DROID.equals(prefs.launcherMode()) ? Prefs.PLAY : Prefs.DROID); }

    public void openLauncherSettings() { openingOwn = true; startActivity(new Intent(this, LauncherSettingsActivity.class)); }

    private DroidHome.Host droidHost() {
        LauncherActivity self = this;
        return new DroidHome.Host() {
            @Override public void switchMode(String mode) { self.switchMode(mode); }
            @Override public void openLauncherSettings() { self.openLauncherSettings(); }
            @Override public void openSystemSettings() { openingOwn = true; startActivity(new Intent(self, SystemSettingsActivity.class)); }
            @Override public void openStreaming() { self.switchMode(Prefs.PLAY); main.postDelayed(() -> showSection(Section.STREAM), 260); }
            @Override public void lockScreen() {
                if (!com.limelight.KeyboardAccessibilityService.lockScreen()) {
                    Toast.makeText(self, R.string.pn_droid_lock_need, Toast.LENGTH_LONG).show();
                    try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) {}
                }
            }
            @Override public Palette palette() { return skin.palette(); }
        };
    }

    @Override protected void onStart() {
        super.onStart();
        Bubble.hide(this);
        if (droid != null) droid.start();
    }

    @Override protected void onResume() {
        super.onResume();
        applyLockScreen();
        lastInput = System.currentTimeMillis();
        main.removeCallbacks(saverTick);
        main.postDelayed(saverTick, 10000);
        if (prefs.uiScale() != builtScale) { recreate(); return; }   // UI scale changed in settings
        root.post(this::checkLetterbox);
        Orient.ownResumed(this, prefs.orient(prefs.launcherMode()));
        resumed = true;
        openingOwn = false;
        if (!prefs.lang().equals(signature.split("\\|")[2])) { recreate(); return; }
        if (!currentSignature().equals(signature)) { buildSkin(); refreshDisplays(); }
        if (prefs.setupOpenStream()) {
            prefs.setupOpenStream(false);
            showSection(Section.STREAM);
            Toast.makeText(this, R.string.pn_setup_pc_hint, Toast.LENGTH_LONG).show();
        }
        catalog.stream.start();
        catalog.reloadRoms();
        catalog.reloadApps();
        com.namulabs.playnow.ui.Motion.init(this, prefs.motion());
        com.namulabs.playnow.ui.Sfx.init(this);
        com.namulabs.playnow.ui.Motion.returnHome(this, content);
        Updater.autoCheck(this);
        main.removeCallbacks(ticker);
        main.post(ticker);
        if (away) secondAside = false;   // back from another app: the second-screen home comes back too
        refreshDisplays();
        away = false;
        HomeMusic.home(this);
    }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) immersive();
        // Back from an app without a pause / resume (with a second screen both screens stay active):
        // the launch animation would otherwise stay over the home.
        if (has && resumed) { com.namulabs.playnow.ui.Motion.returnHome(this, content); HomeMusic.home(this); }
    }

    @Override public void onTopResumedActivityChanged(boolean top) {
        super.onTopResumedActivityChanged(top);
        if (top && resumed) com.namulabs.playnow.ui.Motion.returnHome(this, content);
    }

    @Override protected void onPause() {
        HomeMusic.away();
        main.removeCallbacks(saverTick);
        if (saver != null) saver.wake();
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onPause();
        Orient.ownPaused(this);   // other apps get the user's own rotation back (not CouchOn's own settings screens)
        resumed = false;
        catalog.stream.stop();
        main.removeCallbacks(ticker);
    }

    @Override protected void onStop() {
        super.onStop();
        if (droid != null) droid.stop();
        if (!openingOwn) away = true;
        Bubble.show(this);   // 🧪 floating PlayNow button over other apps
    }

    @Override protected void onDestroy() {
        if (displays != null) displays.unregisterDisplayListener(displayListener);
        if (second != null) second.dismiss();
        catalog.release();
        super.onDestroy();
    }

    // ── Home button ──
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home button or the floating button: the notice waits for the next start with the icon. A plain intent is only our own
        // BootReceiver (Android 15+ also calls it at the first start after installing), it must not take the notice away.
        if (intent.getAction() != null || intent.getBooleanExtra(Bubble.EXTRA_QUICK, false)) FreeDroidWarn.newIntent(this, intent);
        if (!Edition.HOME && intent.hasCategory(Intent.CATEGORY_HOME)) return;   // not a home app (Compact)
        if (intent.getBooleanExtra(Bubble.EXTRA_QUICK, false)) { main.post(this::openQuickMenu); return; }   // from the floating button
        if (!Intent.ACTION_MAIN.equals(intent.getAction()) || !intent.hasCategory(Intent.CATEGORY_HOME)) return;
        secondBack();
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        if (droid != null) { quickMenu.hide(); droid.onHomePressed(); return; }
        Tile last = lastTile();
        boolean fromApp = away && last != null && System.currentTimeMillis() - catalog.library.lastLaunchedTime() < 12 * 3600_000L;
        if (fromApp && !Prefs.HOME_OFF.equals(prefs.homeMode()) && !quickMenu.showing()) {
            openQuickMenu();
        } else {
            // second press (or Home while already home): go to the home section
            quickMenu.hide();
            onGoHome();
        }
        away = false;
    }

    @Override public void onBackPressed() {
        if (quickMenu.showing()) { quickMenu.hide(); return; }
        if (droid != null) { droid.back(); return; }
        Skin s = activeSkin();
        if (s != null && !Section.HOME.equals(s.section())) { s.showSection(Section.HOME); s.focusFirst(); }
        // A launcher never closes itself on Back.
    }

    private Skin activeSkin() { return second != null && second.isTv() && second.skin() != null ? second.skin() : skin; }

    // ── Controller ──
    private boolean remapping;

    @Override public boolean dispatchKeyEvent(KeyEvent ev) {
        lastInput = System.currentTimeMillis();
        if (saver != null && saver.onKey(ev)) return true;   // a key only wakes the screen saver
        if (!remapping) {   // controller button remapping (Settings > Controllers)
            KeyEvent m = PadMap.remap(this, ev);
            if (m == null) return true;
            if (m != ev) { remapping = true; try { return dispatchKeyEvent(m); } finally { remapping = false; } }
        }
        if (pick != null && pick.onKey(ev)) return true;
        if (droidPick != null && droidPick.onKey(ev)) return true;
        if (quickMenu.onKey(ev)) return true;
        if (quickMenu.showing()) return super.dispatchKeyEvent(ev);
        int code = ev.getKeyCode();
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN;
        // A controller press while the screen is in touch mode: leave touch mode and focus a tile first
        if (down && (KeyEvent.isGamepadButton(code) || isDpad(code)) && (root.isInTouchMode() || getCurrentFocus() == null)
                && !(second != null && second.isTv())) {
            View f = getCurrentFocus();
            if (f == null || !f.isClickable()) f = com.namulabs.playnow.ui.KeyNav.firstFocusable(content);
            if (f != null) {
                f.requestFocusFromTouch();
                if (isDpad(code) || code == KeyEvent.KEYCODE_BUTTON_A) return true;
            }
        }
        boolean first = down && ev.getRepeatCount() == 0;
        // Play ↔ Droid shortcut (L3 + R3 by default; Launcher settings › mode)
        if (down) held.add(code); else held.remove(code);
        if (first) {
            int[] combo = Prefs.comboKeys(prefs.modeCombo());
            boolean inCombo = false, all = combo.length > 0;
            for (int k : combo) { if (k == code) inCombo = true; if (!held.contains(k)) all = false; }
            if (inCombo && all) {
                held.clear();
                toggleMode();
                // the same buttons also chosen for the quick menu (warned in settings): do both
                if (Prefs.sameKeys(combo, quickComboKeys(prefs.quickCombo()))) main.postDelayed(this::openQuickMenu, 300);
                return true;
            }
            // the side (quick) menu shortcut chosen in Launcher settings (Start still opens it too)
            int[] qc = quickComboKeys(prefs.quickCombo());
            boolean qIn = false, qAll = qc.length > 0;
            for (int k : qc) { if (k == code) qIn = true; if (!held.contains(k)) qAll = false; }
            if (qIn && qAll) { held.clear(); if (quickMenu.showing()) quickMenu.hide(); else openQuickMenu(); return true; }
        }
        if (droid != null && !quickMenu.showing() && droid.onKey(ev)) return true;
        if (droid != null && (code == KeyEvent.KEYCODE_BUTTON_START || code == KeyEvent.KEYCODE_MENU)) { if (first) openQuickMenu(); return true; }
        if (droid != null && code != KeyEvent.KEYCODE_BUTTON_A) return super.dispatchKeyEvent(ev);
        if (onGlobalKey(ev)) return true;
        if (second != null && second.isTv() && !"main".equals(prefs.display2Pad())) {
            if (second.forwardKey(ev)) return true;
        }
        if (code == KeyEvent.KEYCODE_BUTTON_A) {
            View f = getCurrentFocus();
            if (f != null) {
                if (first) f.performClick();
                return true;
            }
        }
        return super.dispatchKeyEvent(ev);
    }

    @Override public boolean onGlobalKey(KeyEvent ev) {
        if (quickMenu.showing()) return quickMenu.onKey(ev);
        int code = ev.getKeyCode();
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && ev.getRepeatCount() == 0;
        Skin s = activeSkin();
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_L1:
                if (first) s.shift(-1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (first) s.shift(1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_MENU:
                if (first) openQuickMenu();
                return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (first) keyAction(prefs.keyAction("select"), s);
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (first) keyAction(prefs.keyAction("y"), s);
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
                if (first) keyAction(prefs.keyAction("x"), s);
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
                if (ev.getAction() == KeyEvent.ACTION_UP) {
                    // On the home itself B opens the quick menu; on release, so this same press cannot close it again
                    if (!quickMenu.showing() && Section.HOME.equals(s.section())) openQuickMenu();
                    else onBackPressed();
                }
                return true;
            default:
                break;
        }
        return false;
    }

    private static boolean isDpad(int code) {
        return code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_LEFT
                || code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_CENTER;
    }

    // ── Skin.Host ──
    @Override public Catalog catalog() { return catalog; }
    @Override public Prefs prefs() { return prefs; }
    @Override public boolean wide() { return getResources().getConfiguration().smallestScreenWidthDp >= 600; }
    @Override public boolean tvMode() { return false; }
    @Override public void focused(Tile t) { if (second != null) second.focused(t); }
    /** A button's action chosen in Settings › Shortcuts */
    private void keyAction(String a, Skin s) {
        switch (a) {
            case "settings": openSettings(); break;
            case "quick": openQuickMenu(); break;
            case "mode": toggleMode(); break;
            case "fav": if (s.focused() != null) toggleFavorite(s.focused()); break;
            case "details": if (s.focused() != null) menu(s.focused()); break;
            default: break;   // off
        }
    }

    @Override public void openSettings() {
        openingOwn = true;
        Intent i = new Intent(this, SettingsActivity.class);
        // TV mode (output on the external screen): settings open there too, not on the phone
        if (second != null && second.isTv() && android.os.Build.VERSION.SDK_INT >= 26) {
            int tv = second.getDisplay().getDisplayId();
            try {
                android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                o.setLaunchDisplayId(tv);
                super.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), o.toBundle());
                second.dismiss(); second = null; secondAside = true; asideFor = "settings";
                SettingsBase.allGone = () -> { if ("settings".equals(asideFor)) secondBack(); };
                return;
            } catch (Exception ignored) { }
        }
        startActivity(i);
    }

    @Override public void openQuickMenu() {
        int b = -1;
        android.os.BatteryManager bm = (android.os.BatteryManager) getSystemService(BATTERY_SERVICE);
        if (bm != null) b = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
        String mode = prefs.homeMode();
        if (Prefs.HOME_OFF.equals(mode)) mode = Prefs.HOME_DECK;
        quickMenu.show(menuHost(), mode, lastTile(), b, second != null && second.isTv());
    }

    @Override public void showSection(String id) {
        Skin s = activeSkin();
        s.showSection(id);
        s.focusFirst();
    }

    // ── Catalog ──
    @Override public void onCatalogChanged() {
        ComputerManagerService.ComputerManagerBinder b = catalog.stream.binder();
        if (b != null) Art.setUniqueId(b.getUniqueId());
        View had = getCurrentFocus();
        String focusId = had instanceof com.namulabs.playnow.ui.TileView && ((com.namulabs.playnow.ui.TileView) had).tile() != null
                ? ((com.namulabs.playnow.ui.TileView) had).tile().id
                : skin != null && skin.focused() != null ? skin.focused().id : null;
        if (skin != null) skin.update();
        if (second != null) second.update();
        if (had != null && focusId != null && !(second != null && second.isTv())) restoreFocus(focusId, 0);
        maybeAutoConnect();
    }

    /** After a rebuild, put focus back on the tile with the same id (or the first tile). */
    private void restoreFocus(String id, int tries) {
        main.postDelayed(() -> {
            View f = getCurrentFocus();
            if (f != null && f.isAttachedToWindow() && f.isShown()) return;
            View t = findTile(content, id);
            if (t != null) {
                View target = t.isFocusable() ? t : (View) t.getParent();
                target.requestFocus();
            } else if (tries < 10) {
                restoreFocus(id, tries + 1);
            } else if (skin != null) {
                skin.focusFirst();
            }
        }, tries == 0 ? 0 : 40);
    }

    private static View findTile(View v, String id) {
        if (v instanceof com.namulabs.playnow.ui.TileView) {
            Tile t = ((com.namulabs.playnow.ui.TileView) v).tile();
            return t != null && id.equals(t.id) && v.isShown() ? v : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findTile(g.getChildAt(i), id);
                if (r != null) return r;
            }
        }
        return null;
    }

    private Tile lastTile() {
        String id = catalog.library.lastLaunchedId();
        if (id == null) return null;
        Tile t = catalog.find(id);
        if (t != null) return t;
        String pkg = catalog.library.lastLaunchedPkg();
        if (pkg == null) return null;
        Tile p = new Tile(Tile.Kind.APP, "app:" + pkg, pkg);
        try { p.title = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception ignored) {}
        p.pkg = pkg;
        return p;
    }

    // ── QuickMenu.Listener ──
    @Override public void onResumeLast() {
        String pkg = catalog.library.lastLaunchedPkg();
        Tile t = lastTile();
        if (t != null && (t.kind == Tile.Kind.STREAM_APP)) { open(t); return; }
        if (pkg != null) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED); safeStart(i); return; }
        }
        if (t != null) open(t);
    }

    @Override public void onGoHome() {
        if (droid != null && !(second != null && second.isTv())) { droid.goHome(); return; }   // Droid mode: its own first page
        Skin s = activeSkin();
        if (s == null) return;
        s.showSection(Section.HOME);
        s.focusFirst();
    }

    @Override public void onForgetLast() {
        String pkg = catalog.library.lastLaunchedPkg();
        if (pkg != null) Recents.close(this, pkg);   // "close": end it too, not only forget it
        catalog.library.setLastLaunched(null, null);
    }

    /** A recent app was closed from the quick menu: forget it as the last one too. */
    void closedApp(String pkg) {
        if (pkg.equals(catalog.library.lastLaunchedPkg())) catalog.library.setLastLaunched(null, null);
    }

    /** Droid mode opened an app: it becomes the one Home offers to go back to. */
    void droidLaunched(String pkg) {
        catalog.library.setLastLaunched("app:" + pkg, pkg);
        Recents.track(this, pkg);
    }

    @Override public void onLauncherSettings() { openSettings(); }

    // ── Opening things ──
    @Override public void open(Tile t) {
        switch (t.kind) {
            case APP: case GAME: case EMULATOR: {
                if (t.shortcutId != null) { playLaunch(t, () -> { if (Shortcuts.start(this, t)) launched(t, t.pkg); }); break; }
                Intent i;
                if (t.component != null) {
                    i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(t.component);
                } else {
                    i = getPackageManager().getLaunchIntentForPackage(t.pkg);
                    if (i == null) return;
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                Intent fi = i;
                withScreen(t.pkg, display -> playLaunch(t, () -> { if (safeStart(fi, display)) launched(t, t.pkg); }));
                break;
            }
            case ROM:
                if (prefs.emulatorFor(t.system) != null) playLaunch(t, () -> openRom(t)); else openRom(t);
                break;
            case PC: openPc(t.pc); break;
            case STREAM_APP:
                if (t.pc != null && t.pc.pairState == PairingManager.PairState.PAIRED && t.pc.state == ComputerDetails.State.ONLINE)
                    playLaunch(t, () -> startStream(t.pc, t.nvApp, t, false));
                else startStream(t.pc, t.nvApp, t, false);
                break;
            case ACTION:
                if (t.id.startsWith("now:") && t.pc != null && catalog.stream.binder() != null) NowApps.show(this, t.pc, catalog.stream.binder().getUniqueId());
                else action(t.id);
                break;
            case SETTING: setting(t.id); break;
        }
    }

    /** Launch animation in the chosen style, then start. The focused tile is the animation's origin. */
    private void playLaunch(Tile t, Runnable go) {
        View f = getCurrentFocus();
        View from = f instanceof com.namulabs.playnow.ui.TileView && ((com.namulabs.playnow.ui.TileView) f).tile() == t ? f : null;
        openingOwn = false;
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.LAUNCH);
        com.namulabs.playnow.ui.Motion.launch(this, from, t, skin.palette().accent, go);
    }

    /** Own screens (settings) use PlayNow's transitions instead of the system's. */
    @Override public void startActivity(Intent intent, Bundle options) {
        super.startActivity(intent, options);
        if (intent.getComponent() != null && getPackageName().equals(intent.getComponent().getPackageName())
                && com.namulabs.playnow.ui.Motion.on() && !com.limelight.Game.class.getName().equals(intent.getComponent().getClassName()))
            overridePendingTransition(0, 0);
    }

    private void launched(Tile t, String pkg) {
        catalog.library.touch(t.id);
        catalog.library.setLastLaunched(t.id, pkg);
        Recents.track(this, pkg);
    }

    // ── Which screen an app opens on ──
    interface OnScreen { void go(int displayId); }

    /** The other screen: the TV / second display PlayNow uses, else the first presentation display (-1 = none). */
    /** Over the lock screen (setting): the home shows without unlocking; opening another app asks to unlock first. */
    void applyLockScreen() {
        if (android.os.Build.VERSION.SDK_INT >= 27) setShowWhenLocked(prefs.showOnLock());
        else if (prefs.showOnLock()) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
    }

    int otherDisplayId() {
        if (!Edition.DUAL) return -1;   // Compact / AllTimes: this screen only
        if (second != null) return second.getDisplay().getDisplayId();
        if (displays != null) for (Display d : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION))
            if (d.getDisplayId() != Display.DEFAULT_DISPLAY) return d.getDisplayId();
        return -1;
    }

    /** Decide the screen (per-app choice › setting; auto = the TV when the home is on the TV, else this screen), asking when set to. */
    void withScreen(String pkg, OnScreen go) {
        int other = otherDisplayId();
        if (other < 0 || android.os.Build.VERSION.SDK_INT < 26) { go.go(-1); return; }
        String c = prefs.appScreenFor(pkg);
        if (c.isEmpty()) c = prefs.appScreen();
        if ("auto".equals(c)) c = second != null && second.isTv() ? "second" : "main";
        if ("second".equals(c)) { go.go(other); return; }
        if (!"ask".equals(c)) { go.go(-1); return; }
        String otherName = second != null ? second.getDisplay().getName() : getString(R.string.pn_scr_second);
        choose(getString(R.string.pn_scr_ask_title), new String[]{getString(R.string.pn_scr_main), getString(R.string.pn_scr_second) + "  ·  " + otherName},
                w -> go.go(w == 0 ? -1 : other));
    }

    private boolean safeStart(Intent i, int displayId) {
        if (displayId < 0 || android.os.Build.VERSION.SDK_INT < 26) return safeStart(i);
        try {
            android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
            o.setLaunchDisplayId(displayId);
            startActivity(i, o.toBundle());
            // PlayNow's own second-screen home (TV / companion) is drawn above every app on that screen,
            // so an app opened there was hidden under it: step aside until the home is used again.
            if (second != null && second.getDisplay().getDisplayId() == displayId) {
                second.dismiss();
                second = null;
                secondAside = true;
                asideFor = "app";
            }
            return true;
        } catch (Exception e) {
            Toast.makeText(this, R.string.pn_scr_failed, Toast.LENGTH_SHORT).show();
            return safeStart(i);   // fall back to this screen
        }
    }

    /** When the second screen / TV connects: open the chosen apps on it and on this screen. */
    private void autoOpenOnConnect() {
        int other = otherDisplayId();
        if (other < 0) return;
        String tvApp = prefs.display2App(), mainApp = prefs.display2MainApp();
        if (!tvApp.isEmpty()) { Intent i = getPackageManager().getLaunchIntentForPackage(tvApp); if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); safeStart(i, other); } }
        if (!mainApp.isEmpty()) { Intent i = getPackageManager().getLaunchIntentForPackage(mainApp); if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); main.postDelayed(() -> safeStart(i, -1), 600); } }
    }

    private boolean safeStart(Intent i) {
        try { startActivity(i); return true; }
        catch (ActivityNotFoundException | SecurityException e) {
            com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.ERROR);
            Toast.makeText(this, R.string.pn_no_emulator, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void openRom(Tile t) {
        String emu = prefs.emulatorFor(t.system);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(t.uri, "*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        if (emu != null) i.setPackage(emu);
        android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(i, 0);
        if (ri == null && emu == null) {
            // No viewer for */*: offer the installed emulators for this system
            chooseEmulator(t, true);
            return;
        }
        if (safeStart(emu == null ? Intent.createChooser(i, t.title) : i)) launched(t, emu);
    }

    private void chooseEmulator(Tile rom, boolean launchAfter) {
        List<String> pkgs = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.pn_system_default));
        pkgs.add(null);
        for (String[] e : AppSource.EMULATORS) {
            if (!AppSource.installed(this, e[0])) continue;
            if (!"*".equals(e[1]) && !("," + e[1] + ",").contains("," + rom.system + ",")) continue;
            pkgs.add(e[0]);
            String label = e[0];
            try { label = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(e[0], 0)).toString(); } catch (Exception ignored) {}
            labels.add(label);
        }
        if (pkgs.size() == 1 && launchAfter) {
            Toast.makeText(this, R.string.pn_no_emulator, Toast.LENGTH_LONG).show();
            return;
        }
        choose(getString(R.string.pn_choose_emulator) + " · " + RomSource.systemName(rom.system), labels, w -> {
                    prefs.emulatorFor(rom.system, pkgs.get(w));
                    if (launchAfter && pkgs.get(w) != null) openRom(rom);
                });
    }

    private void openPc(ComputerDetails pc) {
        if (pc == null) return;
        if (pc.state != ComputerDetails.State.ONLINE) { wake(pc); return; }
        if (pc.pairState != PairingManager.PairState.PAIRED) { pair(pc); return; }
        List<NvApp> apps = catalog.stream.apps(pc.uuid);
        if (pc.playNowHost && !apps.isEmpty()) {
            // PlayNow Host: versions, then PlayNow home / Steam Big Picture / Xbox mode / Desktop (or the remembered one)
            ComputerManagerService.ComputerManagerBinder b = catalog.stream.binder();
            AudioOut.HttpSource src = b == null ? null : pcHttp(pc, b.getUniqueId());
            PcLink.connect(this, pc.uuid, pc.name, apps, src, app -> startStream(pc, app, null, false));
            return;
        }
        if (apps.isEmpty()) { catalog.stream.refresh(pc.uuid); Toast.makeText(this, R.string.pn_refresh, Toast.LENGTH_SHORT).show(); return; }
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = apps.get(i).getAppName();
        choose(pc.name, names, w -> startStream(pc, apps.get(w), null, false));
    }

    private AudioOut.HttpSource pcHttp(ComputerDetails pc, String uid) {
        return () -> new NvHTTP(ServerHelper.getCurrentAddressFromComputer(pc), pc.httpsPort, uid, pc.serverCert,
                com.limelight.binding.PlatformBinding.getCryptoProvider(this));
    }

    private void startStream(ComputerDetails pc, NvApp app, Tile tile, boolean vdisplay) {
        if (pc == null || app == null) return;
        if (pc.pairState != PairingManager.PairState.PAIRED) { pair(pc); return; }
        if (pc.state != ComputerDetails.State.ONLINE || pc.activeAddress == null) { wake(pc); return; }
        ComputerManagerService.ComputerManagerBinder b = catalog.stream.binder();
        if (b == null) return;
        Intent i = ServerHelper.createStartIntent(this, app, pc, b, vdisplay);
        if (Catalog.isRemoteInput(app)) i.putExtra(com.limelight.Game.EXTRA_PN_TOUCH_PAD, true);
        if (safeStart(i)) {
            String id = tile != null ? tile.id : "sapp:" + pc.uuid + ":" + app.getAppId();
            catalog.library.touch(id);
            catalog.library.setLastLaunched(id, null);
        }
    }

    private void wake(ComputerDetails pc) {
        if (pc.macAddress == null) { Toast.makeText(this, R.string.pn_pc_offline, Toast.LENGTH_SHORT).show(); return; }
        new Thread(() -> {
            try { WakeOnLanSender.sendWolPacket(pc); runOnUiThread(() -> Toast.makeText(this, getString(R.string.pn_wake_sent, pc.name), Toast.LENGTH_LONG).show()); }
            catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show()); }
        }).start();
    }

    private void pair(ComputerDetails pc) {
        ComputerManagerService.ComputerManagerBinder b = catalog.stream.binder();
        if (b == null || pc.activeAddress == null) { Toast.makeText(this, R.string.pn_pc_offline, Toast.LENGTH_SHORT).show(); return; }
        String pin = PairingManager.generatePinString();
        TextView big = new TextView(this);
        big.setText(pin);
        big.setTextSize(44);
        big.setLetterSpacing(0.3f);
        big.setGravity(Gravity.CENTER);
        big.setPadding(0, 30, 0, 30);
        AlertDialog d = builder().setTitle(getString(R.string.pn_pair_title, pc.name)).setMessage(R.string.pn_pair_msg).setView(big)
                .setNegativeButton(R.string.pn_cancel, null).setCancelable(false).show();
        dialog = d;
        catalog.stream.stop();
        new Thread(() -> {
            int msg;
            try {
                NvHTTP http = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(pc), pc.httpsPort, b.getUniqueId(), pc.serverCert, PlatformBinding.getCryptoProvider(this));
                if (http.getPairState() == PairingManager.PairState.PAIRED) msg = R.string.pn_pair_ok;
                else {
                    PairingManager pm = http.getPairingManager();
                    PairingManager.PairState st = pm.pair(http.getServerInfo(true), pin, null);
                    if (st == PairingManager.PairState.PAIRED) {
                        ComputerDetails live = b.getComputer(pc.uuid);
                        if (live != null) live.serverCert = pm.getPairedCert();
                        b.invalidateStateForComputer(pc.uuid);
                        msg = R.string.pn_pair_ok;
                    } else msg = st == PairingManager.PairState.PIN_WRONG ? R.string.pn_pair_wrong_pin : R.string.pn_pair_fail;
                }
            } catch (Exception e) {
                msg = R.string.pn_pair_fail;
            }
            final int m = msg;
            runOnUiThread(() -> {
                if (d.isShowing()) d.dismiss();
                Toast.makeText(this, getString(m, pc.name), Toast.LENGTH_LONG).show();
                if (resumed) catalog.stream.start();
                catalog.stream.refresh(pc.uuid);
            });
        }).start();
    }

    private void action(String id) {
        switch (id) {
            case "act:droid":
                switchMode(Prefs.DROID);
                break;
            case "act:add_pc":
                AddPcSheet.show(this, builder(), d -> {
                    catalog.stream.start();
                    if (d.uuid == null) return;
                    catalog.stream.refresh(d.uuid);
                    // not paired yet: go straight to the PIN step
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                        ComputerManagerService.ComputerManagerBinder b = catalog.stream.binder();
                        ComputerDetails pc = b == null ? null : b.getComputer(d.uuid);
                        if (pc != null && pc.pairState != PairingManager.PairState.PAIRED) pair(pc);
                    }, 1200);
                });
                break;
            case "act:add_rom_folder":
                pickRomFolder(this);
                break;
        }
    }

    static void pickRomFolder(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { a.startActivityForResult(i, REQ_TREE); } catch (ActivityNotFoundException ignored) {}
    }

    /** Shared with SettingsActivity: keep a picked ROM folder and rescan. */
    static boolean onTreeResult(Activity a, Catalog catalog, int req, int res, Intent data) {
        if (req != REQ_TREE) return false;
        if (res != RESULT_OK || data == null || data.getData() == null) return true;
        Uri uri = data.getData();
        try { a.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
        Set<String> f = catalog.prefs.romFolders();
        f.add(uri.toString());
        catalog.prefs.romFolders(f);
        Toast.makeText(a, R.string.pn_set_scanning, Toast.LENGTH_SHORT).show();
        catalog.rescanRoms(() -> Toast.makeText(a, a.getString(R.string.pn_set_found_roms, catalog.romCount()), Toast.LENGTH_LONG).show());
        return true;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (droid != null && droid.onResult(req, res, data)) return;
        if (!onTreeResult(this, catalog, req, res, data)) super.onActivityResult(req, res, data);
    }

    private void setting(String id) {
        Intent i = null;
        switch (id) {
            case "set:launcher": openSettings(); return;
            case "set:stream": openingOwn = true; i = new Intent(this, StreamSettingsActivity.class); break;
            case "set:wifi": i = new Intent(Settings.ACTION_WIFI_SETTINGS); break;
            case "set:bt": i = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS); break;
            case "set:display": i = new Intent(Settings.ACTION_DISPLAY_SETTINGS); break;
            case "set:sound": i = new Intent(Settings.ACTION_SOUND_SETTINGS); break;
            case "set:battery": i = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY); break;
            case "set:home_app": i = new Intent(Settings.ACTION_HOME_SETTINGS); break;
            case "set:android": i = new Intent(this, SystemSettingsActivity.class); break;
            case "set:pads": openingOwn = true; i = new Intent(this, ControllersActivity.class); break;
            case "set:exit": ExitHome.show(this); return;
        }
        if (i == null) return;
        try { startActivity(i); } catch (Exception e) { safeStart(new Intent(Settings.ACTION_SETTINGS)); }
    }

    // ── Context menu (long press / Y) ──
    @Override public void menu(Tile t) {
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        boolean fav = catalog.library.inCollection(Library.FAVORITES, t.id);
        switch (t.kind) {
            case PC: {
                ComputerDetails pc = t.pc;
                if (pc.state != ComputerDetails.State.ONLINE) add(labels, acts, getString(R.string.pn_wake), () -> wake(pc));
                if (pc.state == ComputerDetails.State.ONLINE && pc.pairState != PairingManager.PairState.PAIRED) add(labels, acts, getString(R.string.pn_pair_title, pc.name), () -> pair(pc));
                add(labels, acts, getString(R.string.pn_refresh), () -> catalog.stream.refresh(pc.uuid));
                NvApp padApp = Catalog.remoteInputApp(catalog.stream.apps(pc.uuid));
                if (padApp != null && pc.state == ComputerDetails.State.ONLINE && pc.pairState == PairingManager.PairState.PAIRED)
                    add(labels, acts, getString(R.string.pn_pad_use), () -> startStream(pc, padApp, null, false));
                if (pc.playNowHost && pc.state == ComputerDetails.State.ONLINE && pc.pairState == PairingManager.PairState.PAIRED && prefs.nowControl() && catalog.stream.binder() != null)
                    add(labels, acts, getString(R.string.pn_now_title), () -> NowApps.show(this, pc, catalog.stream.binder().getUniqueId()));
                if (pc.state == ComputerDetails.State.ONLINE && pc.pairState == PairingManager.PairState.PAIRED && catalog.stream.binder() != null) {
                    String uid = catalog.stream.binder().getUniqueId();
                    AudioOut.HttpSource src = () -> new NvHTTP(ServerHelper.getCurrentAddressFromComputer(pc), pc.httpsPort, uid, pc.serverCert,
                            com.limelight.binding.PlatformBinding.getCryptoProvider(this));
                    add(labels, acts, getString(R.string.pn_audio_title), () -> AudioOut.show(this, src));
                    if (pc.playNowHost) {
                        add(labels, acts, getString(R.string.pn_hs_title), () -> HostSettings.show(this, src));
                        add(labels, acts, getString(R.string.pn_target_menu, PcLink.label(this, PcLink.remembered(this, pc.uuid))),
                                () -> PcLink.choose(this, pc.uuid, pc.name, catalog.stream.apps(pc.uuid), null, app -> startStream(pc, app, null, false), true));
                        add(labels, acts, getString(R.string.pn_target_setting), () -> PcLink.changeRemembered(this, pc.uuid, pc.name, null));
                        add(labels, acts, getString(R.string.pn_ver_update_pc), () -> PcLink.updatePc(this, src, null));
                    }
                    add(labels, acts, getString(R.string.pn_speed_title), () -> {
                        try { SpeedTest.show(this, ServerHelper.getCurrentAddressFromComputer(pc).address, src); } catch (Exception ignored) {}
                    });
                }
                if (pc.runningGameId != 0) add(labels, acts, getString(R.string.pn_quit_app), () -> quit(pc));
                add(labels, acts, getString(R.string.p2p_menu), () -> startActivity(new Intent(this, com.namulabs.playnow.p2p.P2pActivity.class).putExtra(com.namulabs.playnow.p2p.P2pActivity.EXTRA_UUID, pc.uuid)));
                add(labels, acts, getString(R.string.pn_stream_settings), () -> setting("set:stream"));
                add(labels, acts, getString(R.string.pn_remove_pc), () -> {
                    ComputerManagerService.ComputerManagerBinder b = catalog.stream.binder();
                    if (b != null) b.removeComputer(pc);
                    catalog.stream.forget(pc.uuid);
                    catalog.rebuild();
                });
                break;
            }
            case STREAM_APP: {
                add(labels, acts, getString(R.string.pn_start), () -> open(t));
                add(labels, acts, getString(R.string.pn_ss_vdisplay), () -> startStream(t.pc, t.nvApp, t, true));
                if (t.pc != null && t.pc.runningGameId != 0) add(labels, acts, getString(R.string.pn_quit_app), () -> quit(t.pc));
                break;
            }
            case ROM:
                add(labels, acts, getString(R.string.pn_start), () -> open(t));
                add(labels, acts, getString(R.string.pn_choose_emulator), () -> chooseEmulator(t, false));
                break;
            case APP: case GAME: case EMULATOR:
                add(labels, acts, getString(R.string.pn_open), () -> open(t));
                if (otherDisplayId() >= 0 && android.os.Build.VERSION.SDK_INT >= 26) {
                    String pk = t.pkg;
                    add(labels, acts, getString(R.string.pn_scr_open_main), () -> launchOn(t, -1));
                    add(labels, acts, getString(R.string.pn_scr_open_second), () -> launchOn(t, otherDisplayId()));
                    String cur = prefs.appScreenFor(pk);
                    add(labels, acts, getString(R.string.pn_scr_this_app, getString(cur.isEmpty() ? R.string.pn_scr_follow : "main".equals(cur) ? R.string.pn_scr_main : R.string.pn_scr_second)), () ->
                            choose(t.title, new String[]{getString(R.string.pn_scr_follow), getString(R.string.pn_scr_main), getString(R.string.pn_scr_second)},
                                    w -> prefs.appScreenFor(pk, w == 0 ? "" : w == 1 ? "main" : "second")));
                }
                break;
            default:
                open(t);
                return;
        }
        add(labels, acts, (fav ? "☆  " : "★  ") + getString(R.string.pn_favorites), () -> toggleFavorite(t));
        add(labels, acts, getString(R.string.pn_add_to), () -> addToCollection(t));
        if (t.kind == Tile.Kind.APP || t.kind == Tile.Kind.GAME || t.kind == Tile.Kind.EMULATOR) {
            add(labels, acts, getString(R.string.pn_hide), () -> {
                Set<String> h = prefs.hidden();
                h.add(t.id);
                prefs.hidden(h);
                catalog.reloadApps();
            });
            if (t.shortcutId != null && "PIN".equals(t.badge))
                add(labels, acts, getString(R.string.pn_sc_remove), () -> { Shortcuts.unpin(this, t); catalog.rebuild(); });
            add(labels, acts, getString(R.string.pn_app_info), () -> safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + t.pkg))));
            add(labels, acts, getString(R.string.pn_uninstall), () -> safeStart(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + t.pkg))));
        }
        if (catalog.library.lastUsed(t.id) > 0) add(labels, acts, "✕  " + getString(R.string.pn_recent), () -> { catalog.library.forget(t.id); catalog.rebuild(); });
        choose(t.title, labels, w -> acts.get(w).run());
    }

    private static void add(List<String> l, List<Runnable> a, String s, Runnable r) { l.add(s); a.add(r); }

    /** End the game running on the PC (what the host's "Terminate" app did), after asking. */
    private void quit(ComputerDetails pc) {
        if (catalog.stream.binder() == null) return;
        NvApp found = null;
        for (NvApp a : catalog.stream.apps(pc.uuid)) if (a.getAppId() == pc.runningGameId) found = a;
        final NvApp running = found != null ? found : new NvApp("", "", pc.runningGameId, false);
        String title = running.getAppName() == null || running.getAppName().isEmpty()
                ? getString(R.string.pn_quit_confirm_any, pc.name) : getString(R.string.pn_quit_confirm, running.getAppName(), pc.name);
        builder().setTitle(title).setMessage(R.string.pn_sm_quit_confirm_msg)
                .setPositiveButton(R.string.pn_quit_confirm_ok, (x, y) -> {
                    ComputerManagerService.ComputerManagerBinder b = catalog.stream.binder();
                    if (b != null) ServerHelper.doQuit(this, pc, running, b, () -> catalog.stream.refresh(pc.uuid));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void toggleFavorite(Tile t) {
        if (t.kind == Tile.Kind.ACTION || t.kind == Tile.Kind.SETTING) return;
        boolean now = catalog.library.toggle(Library.FAVORITES, t.id);
        Toast.makeText(this, getString(now ? R.string.pn_added : R.string.pn_removed, getString(R.string.pn_favorites)), Toast.LENGTH_SHORT).show();
        catalog.rebuild();
    }

    private void addToCollection(Tile t) {
        Map<String, List<String>> cols = catalog.library.collections();
        List<String> names = new ArrayList<>();
        for (String k : cols.keySet()) if (!Library.FAVORITES.equals(k)) names.add(k);
        List<String> labels = new ArrayList<>();
        for (String n : names) labels.add((catalog.library.inCollection(n, t.id) ? "✓  " : "") + n);
        labels.add("+  " + getString(R.string.pn_new_collection));
        choose(getString(R.string.pn_add_to), labels, w -> {
            if (w < names.size()) { catalog.library.toggle(names.get(w), t.id); catalog.rebuild(); return; }
            EditText e = new EditText(this);
            e.setSingleLine(true);
            dialog = builder().setTitle(R.string.pn_new_collection).setView(e).setPositiveButton(R.string.pn_ok, (d2, w2) -> {
                String n = e.getText().toString().trim();
                if (n.isEmpty()) return;
                catalog.library.createCollection(n);
                catalog.library.toggle(n, t.id);
                catalog.rebuild();
            }).setNegativeButton(R.string.pn_cancel, null).show();
        });
    }

    AlertDialog.Builder builder() {
        return new AlertDialog.Builder(this, dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    // ── Auto-connect to a PlayNow PC ──
    private void maybeAutoConnect() {
        if (!prefs.autoConnect() || !resumed || quickMenu.showing() || (pick != null && pick.showing()) || (dialog != null && dialog.isShowing())) return;
        for (ComputerDetails pc : catalog.playNowPcs()) {
            if (offeredAutoConnect.contains(pc.uuid)) continue;
            NvApp app = Catalog.playNowApp(catalog.stream.apps(pc.uuid));
            if (app == null) continue;
            offeredAutoConnect.add(pc.uuid);
            final int[] left = {8};
            AlertDialog d = builder().setTitle(getString(R.string.pn_play_on_pc, pc.name))
                    .setMessage(getString(R.string.pn_auto_connect_msg, pc.name) + "  " + left[0])
                    .setPositiveButton(R.string.pn_start, (x, w) -> openPc(pc))
                    .setNegativeButton(R.string.pn_cancel, null).show();
            dialog = d;
            Runnable count = new Runnable() {
                @Override public void run() {
                    if (!d.isShowing()) return;
                    left[0]--;
                    if (left[0] <= 0) { d.dismiss(); openPc(pc); return; }   // versions + launch choice (or the remembered one)
                    d.setMessage(getString(R.string.pn_auto_connect_msg, pc.name) + "  " + left[0]);
                    main.postDelayed(this, 1000);
                }
            };
            main.postDelayed(count, 1000);
            return;
        }
    }

    // ── Second display ──
    private static int[] quickComboKeys(String c) { return Prefs.quickComboKeys(c); }

    private int lastOther = -1;

    /** Open an app on a given screen right away (tile menu). */
    private void launchOn(Tile t, int displayId) {
        Intent i = t.component != null ? new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(t.component) : getPackageManager().getLaunchIntentForPackage(t.pkg);
        if (i == null) return;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        playLaunch(t, () -> { if (safeStart(i, displayId)) launched(t, t.pkg); });
    }

    private boolean secondAside;   // the second-screen home stepped aside for an app opened on that screen
    private String asideFor = "";   // "app" or "settings"

    /** Back to the home (Home button, PlayNow in front again): show the second-screen home again. */
    private void secondBack() {
        if (!secondAside) return;
        secondAside = false;
        asideFor = "";
        refreshDisplays();
    }

    private void refreshDisplays() {
        if (!Edition.DUAL || displays == null) return;   // Compact / AllTimes: no second screen / TV
        if (secondAside) { lastOther = otherDisplayId(); return; }
        String pref = prefs.displayRole();
        Display target = null;
        if (!Prefs.DISPLAY_OFF.equals(pref)) {
            String pick = prefs.display2Pick();
            for (Display d : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
                if (d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
                if (target == null) target = d;
                if (!pick.isEmpty() && pick.equals(d.getName())) { target = d; break; }
            }
        }
        boolean wasTv = second != null && second.isTv();
        String d2 = prefs.display2Scale() + "|" + prefs.display2Width() + "|" + prefs.display2Margin() + "|" + prefs.display2Dim() + "|" + prefs.display2Awake() + "|" + prefs.display2Companion() + "|" + prefs.skin() + "|" + prefs.uiScale();
        if (second != null && !d2.equals(secondSig)) { second.dismiss(); second = null; }
        secondSig = d2;
        if (second != null && (target == null || second.getDisplay().getDisplayId() != target.getDisplayId()
                || !second.role().equals(SecondScreen.roleFor(target, pref)))) {
            second.dismiss();
            second = null;
        }
        if (second == null && target != null) {
            String role = SecondScreen.roleFor(target, pref);
            SecondScreen s = new SecondScreen(this, target, role, Prefs.DISPLAY_TV.equals(role) ? tvHost() : this, this, dark);
            s.owner(this);
            try { s.show(); second = s; } catch (WindowManager.InvalidDisplayException e) { second = null; }
        }
        boolean isTv = second != null && second.isTv();
        if (isTv != wasTv) buildSkin();
        int nowOther = otherDisplayId();
        if (nowOther >= 0 && lastOther != nowOther) autoOpenOnConnect();   // just connected
        lastOther = nowOther;
    }

    /** Host for the TV copy of the home: same data, larger layout. */
    private Skin.Host tvHost() {
        LauncherActivity self = this;
        return new Skin.Host() {
            @Override public Catalog catalog() { return catalog; }
            @Override public Prefs prefs() { return prefs; }
            @Override public void open(Tile t) { self.open(t); }
            @Override public void menu(Tile t) { self.menu(t); }
            @Override public void focused(Tile t) {}
            @Override public void openSettings() { self.openSettings(); }
            @Override public void openQuickMenu() { self.openQuickMenu(); }
            @Override public boolean wide() { return true; }
            @Override public boolean tvMode() { return true; }
        };
    }

    /** On-device screen while the home is on a TV: a simple pad that drives the TV. */
    private View remotePanel() {
        Palette p = skin.palette();
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(p.bg);
        float dp = getResources().getDisplayMetrics().density;
        TextView t = new TextView(this);
        t.setText(R.string.pn_tv_remote);
        t.setTextColor(p.text);
        t.setTextSize(20);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        TextView h = new TextView(this);
        h.setText(R.string.pn_tv_remote_hint);
        h.setTextColor(p.sub);
        h.setTextSize(14);
        h.setGravity(Gravity.CENTER);
        h.setPadding(0, Math.round(6 * dp), 0, Math.round(20 * dp));
        col.addView(h);
        int[][] pad = {
                {0, KeyEvent.KEYCODE_DPAD_UP, 0},
                {KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_RIGHT},
                {0, KeyEvent.KEYCODE_DPAD_DOWN, 0}};
        String[][] labels = {{"", "▲", ""}, {"◀", "A", "▶"}, {"", "▼", ""}};
        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER);
            for (int c = 0; c < 3; c++) {
                int code = pad[r][c];
                TextView b = new TextView(this);
                b.setGravity(Gravity.CENTER);
                b.setTextSize(22);
                b.setTextColor(p.text);
                b.setText(labels[r][c]);
                b.setFocusable(false);
                if (code != 0) {
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(code == KeyEvent.KEYCODE_BUTTON_A ? p.accent : p.card);
                    b.setBackground(g);
                    b.setOnClickListener(v -> sendToTv(code));
                }
                int padSize = Math.round(Math.min(76 * dp, getResources().getDisplayMetrics().heightPixels / 6.5f));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(padSize, padSize);
                lp.setMargins(Math.round(6 * dp), Math.round(6 * dp), Math.round(6 * dp), Math.round(6 * dp));
                row.addView(b, lp);
            }
            col.addView(row);
        }
        LinearLayout extra = new LinearLayout(this);
        extra.setGravity(Gravity.CENTER);
        extra.setPadding(0, Math.round(16 * dp), 0, 0);
        extra.addView(chip("LB", v -> activeSkin().shift(-1), p, dp));
        extra.addView(chip("B", v -> onBackPressed(), p, dp));
        extra.addView(chip("☰", v -> openQuickMenu(), p, dp));
        extra.addView(chip("Y", v -> { Skin s = activeSkin(); if (s.focused() != null) menu(s.focused()); }, p, dp));
        extra.addView(chip("RB", v -> activeSkin().shift(1), p, dp));
        col.addView(extra);
        return col;
    }

    private View chip(String s, View.OnClickListener l, Palette p, float dp) {
        TextView b = new TextView(this);
        b.setText(s);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(p.text);
        b.setTextSize(16);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(20 * dp);
        g.setColor(p.card);
        b.setBackground(g);
        b.setOnClickListener(l);
        b.setFocusable(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(58 * dp), Math.round(42 * dp));
        lp.setMargins(Math.round(5 * dp), 0, Math.round(5 * dp), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void sendToTv(int code) {
        if (second == null) return;
        second.forwardKey(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        second.forwardKey(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private String cfgSig;

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        // Rebuild only when the layout really changes (fold / unfold / rotate / size / density / dark mode).
        // Keyboard, touch, navigation and controller changes also land here, often with a second screen
        // attached; rebuilding the whole home for those made the screen blink.
        String sig = cfgSigOf(c);
        if (sig.equals(cfgSig)) return;
        cfgSig = sig;
        checkLetterbox();
        buildSkin(); // fold / unfold / rotate: re-layout for the new size
    }

    private static String cfgSigOf(Configuration c) {
        return c.screenWidthDp + "x" + c.screenHeightDp + "/" + c.smallestScreenWidthDp + "/" + c.densityDpi + "/" + c.orientation
                + "/" + (c.uiMode & Configuration.UI_MODE_NIGHT_MASK) + "/" + c.fontScale + "/" + c.getLayoutDirection();
    }
}
