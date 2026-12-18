package com.limelight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import com.limelight.binding.input.GameInputDevice;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.KeyConfigHelper;
import com.limelight.utils.KeyMapper;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Provide options for ongoing Game Stream.
 * <p>
 * Shown on back action in game activity.
 */
public class GameMenu implements Game.GameMenuCallbacks {

    public static final long KEY_UP_DELAY = 25;
    private static final long TEST_GAME_FOCUS_DELAY = 10;

    public static final String PREF_NAME = "specialPrefs"; // SharedPreferences的名称

    public static final String KEY_NAME = "special_key"; // 要保存的键名称

    public static class MenuOption {
        private final String label;
        private final boolean withGameFocus;
        private final Runnable runnable;

        public MenuOption(String label, boolean withGameFocus, Runnable runnable) {
            this.label = label;
            this.withGameFocus = withGameFocus;
            this.runnable = runnable;
        }

        public MenuOption(String label, Runnable runnable) {
            this(label, false, runnable);
        }
    }

    private final Game game;
    private final Context dialogScreenContext;

    private AlertDialog currentDialog;

    public GameMenu(Game game, Context dialogScreenContext) {
        this.game = game;
        this.dialogScreenContext = dialogScreenContext;
    }

    public GameMenu(Game game) {
        this.game = game;
        this.dialogScreenContext = game;
    }

    private String getString(int id) {
        return game.getResources().getString(id);
    }


    private void sendKeys(short[] keys) {
        game.sendKeys(keys);
    }

    private void runWithGameFocus(Runnable runnable) {
        // Ensure that the Game activity is still active (not finished)
        if (game.isFinishing()) {
            return;
        }
        // Check if the game window has focus again, if not try again after delay
        if (!game.hasWindowFocus() && dialogScreenContext instanceof Game) {
            new Handler().postDelayed(() -> runWithGameFocus(runnable), TEST_GAME_FOCUS_DELAY);
            return;
        }
        // Game Activity has focus, run runnable
        runnable.run();
    }

    private void run(MenuOption option) {
        if (option.runnable == null) {
            return;
        }

        if (option.withGameFocus) {
            runWithGameFocus(option.runnable);
        } else {
            option.runnable.run();
        }
    }

    private void showMenuDialog(String title, MenuOption[] options) {
        int themeResId = R.style.PlayNow_Launcher; // PlayNow: menu in the launcher's dialog style

        Context themedContext = new ContextThemeWrapper(dialogScreenContext, themeResId);
        AlertDialog.Builder builder = new AlertDialog.Builder(themedContext);
        builder.setTitle(title);

        final ArrayAdapter<String> actions = new ArrayAdapter<>(themedContext, android.R.layout.simple_list_item_1);

        builder.setAdapter(actions, (dialog, which) -> {
            String label = actions.getItem(which);
            for (MenuOption option : options) {
                if (label != null && label.equals(option.label)) {
                    run(option);
                    break;
                }
            }
        });

        builder.setOnCancelListener(dialog -> hideMenu());

        if (currentDialog != null) {
            currentDialog.dismiss();
        }
        currentDialog = builder.show();

        Window window = currentDialog.getWindow();

        if (window != null) {
            View decorView = window.getDecorView();
            decorView.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {

                    decorView.getViewTreeObserver().removeOnGlobalLayoutListener(this);

                    new Handler(Looper.getMainLooper()).post(() -> {
                        for (MenuOption option : options) {
                            actions.add(option.label);
                        }
                        actions.notifyDataSetChanged();
                        // PlayNow: focus the first item even when opened by touch, so a gamepad can drive it at once
                        android.widget.ListView lv = currentDialog != null ? currentDialog.getListView() : null;
                        if (lv != null) lv.post(() -> { lv.requestFocusFromTouch(); lv.setSelection(0); });
                    });
                }
            });
        }
    }

    private void showSpecialKeysMenu() {
        List<MenuOption> options = new ArrayList<>();

        if(!PreferenceConfiguration.readPreferences(game).disableDefaultExtraKeys){
            options.add(new MenuOption(getString(R.string.game_menu_send_keys_esc),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_ESCAPE})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_f11),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_F11})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_f4),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_F4})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_enter),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_RETURN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_v),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_V})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_d),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_g),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_G})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_shift_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_shift_left),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_LEFT})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f1),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F1})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f12),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F12})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_b),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_B})));
        }

        // Import custom shortcuts
        SharedPreferences preferences = game.getSharedPreferences(PREF_NAME, Activity.MODE_PRIVATE);
        String value = preferences.getString(KEY_NAME,"");

        if(!TextUtils.isEmpty(value)){
            try {
                KeyConfigHelper.ShortcutFile shortcutFile = KeyConfigHelper.parseShortcutFile(value);
                if (shortcutFile != null && shortcutFile.data != null && !shortcutFile.data.isEmpty()) {
                    List<KeyConfigHelper.Shortcut> data = shortcutFile.data;
                    for (KeyConfigHelper.Shortcut sc : data) {
                        List<String> keys = sc.keys;
                        short[] keyCodes = new short[keys.size()];

                        for (int i = 0; i < keys.size(); i++) {
                            String code = keys.get(i);
                            int keycode;

                            if (code.startsWith("0x")) {               // literal hex value
                                keycode = Integer.parseInt(code.substring(2), 16);
                            } else if (code.startsWith("VK_")) {       // symbolic constant in KeyMapper
                                Field field = KeyMapper.class.getDeclaredField(code);
                                keycode = field.getInt(null);
                            } else {                                   // unsupported
                                throw new IllegalArgumentException("Unknown key code: " + code);
                            }
                            keyCodes[i] = (short) keycode;
                        }

                        // Whatever MenuOption looks like in your project
                        MenuOption option = new MenuOption(sc.name, () -> sendKeys(keyCodes));
                        options.add(option);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(game,getString(R.string.wrong_import_format),Toast.LENGTH_SHORT).show();
            }
        }
        options.add(new MenuOption(getString(R.string.game_menu_cancel), null));

        showMenuDialog(getString(R.string.game_menu_send_keys), options.toArray(new MenuOption[options.size()]));
    }

    private boolean hdrOn() { return android.preference.PreferenceManager.getDefaultSharedPreferences(game).getBoolean("checkbox_enable_hdr", false); }

    /** HDR streaming on / off: the stream negotiates it when it starts, so offer to reconnect now. */
    private void toggleHdr() {
        boolean on = !hdrOn();
        android.preference.PreferenceManager.getDefaultSharedPreferences(game).edit().putBoolean("checkbox_enable_hdr", on).apply();
        hideMenu();
        new android.app.AlertDialog.Builder(game, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(on ? R.string.pn_sm_hdr_on : R.string.pn_sm_hdr_off)
                .setMessage(R.string.pn_sm_hdr_msg)
                .setPositiveButton(R.string.pn_sm_hdr_reconnect, (d, w) -> game.reconnectForSettings())
                .setNegativeButton(R.string.pn_sm_hdr_later, null).show();
    }

    private void showAdvancedMenu(GameInputDevice device) {
        List<MenuOption> options = new ArrayList<>();
        if (game.allowChangeMouseMode) {
            options.add(new MenuOption(getString(R.string.game_menu_select_mouse_mode), true, () -> game.selectMouseMode(dialogScreenContext)));
        }
        
        options.add(new MenuOption(getString(R.string.game_menu_toggle_hud), true, game::toggleHUD));
        options.add(new MenuOption(getString(R.string.game_menu_toggle_floating_button), true, game::toggleFloatingButtonVisibility));
        options.add(new MenuOption(getString(R.string.game_menu_toggle_keyboard_model), true, game::toggleKeyboardController));
        if (!game.isOnExternalDisplay()) {
            options.add(new MenuOption(getString(R.string.game_menu_toggle_virtual_model), true, game::toggleVirtualController));
        }
        options.add(new MenuOption(getString(R.string.game_menu_toggle_virtual_keyboard_model), true, game::toggleFullKeyboard));
        options.add(new MenuOption(getString(R.string.game_menu_task_manager), true, () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_ESCAPE})));

        // **FIXED:** This is a UI navigation action, so it should not use withGameFocus.
        options.add(new MenuOption(getString(R.string.game_menu_send_keys), () -> {
            hideMenu();
            showSpecialKeysMenu();
        }));

        options.add(new MenuOption(getString(R.string.game_menu_switch_touch_sensitivity_model), true, game::switchTouchSensitivity));
        if (device != null) {
            options.addAll(device.getGameMenuOptions());
        }
        options.add(new MenuOption(getString(R.string.game_menu_cancel), null));
        showMenuDialog(getString(R.string.game_menu_advanced), options.toArray(new MenuOption[options.size()]));
    }

    private void showServerCmd(ArrayList<String> serverCmds) {
        List<MenuOption> options = new ArrayList<>();

        AtomicInteger index = new AtomicInteger(0);
        for (String str : serverCmds) {
            final int finalI = index.getAndIncrement();
            options.add(new MenuOption("> " + str, true, () -> game.sendExecServerCmd(finalI)));
        };

        options.add(new MenuOption(getString(R.string.game_menu_cancel), null));

        showMenuDialog(getString(R.string.game_menu_server_cmd), options.toArray(new MenuOption[options.size()]));
    }

    public void showMenu(GameInputDevice device) {
        showPanel(device);
    }

    // ───────── PlayNow stream menu: a side panel (touch + gamepad) ─────────
    private android.app.Dialog panel;

    private android.content.Intent intentOf(Class<?> c) { return new android.content.Intent(game, c); }

    private void showPanel(GameInputDevice device) {
        hideMenu();
        com.namulabs.playnow.Prefs prefs = new com.namulabs.playnow.Prefs(game);
        com.namulabs.playnow.Palette pal = com.namulabs.playnow.Palette.of(prefs.skin(), prefs.dark(game));
        float dp = game.getResources().getDisplayMetrics().density * new com.namulabs.playnow.Prefs(game).uiScale() / 100f;
        java.util.function.IntUnaryOperator px = v -> Math.round(v * dp);

        android.app.Dialog d = new android.app.Dialog(game, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        panel = d;
        android.widget.FrameLayout root = new android.widget.FrameLayout(game);
        root.setBackgroundColor(0x88000000);
        root.setOnClickListener(v -> hideMenu());

        android.widget.ScrollView sv = new android.widget.ScrollView(game);
        sv.setFillViewport(true);
        sv.setClickable(true);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(pal.bg2);
        bg.setCornerRadii(new float[]{px.applyAsInt(24), px.applyAsInt(24), 0, 0, 0, 0, px.applyAsInt(24), px.applyAsInt(24)});
        sv.setBackground(bg);
        android.widget.LinearLayout col = new android.widget.LinearLayout(game);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setPadding(px.applyAsInt(20), px.applyAsInt(18), px.applyAsInt(20), px.applyAsInt(20));
        sv.addView(col);
        int w = Math.min(px.applyAsInt(440), (int) (game.getResources().getDisplayMetrics().widthPixels * 0.5f));
        w = Math.max(w, Math.min(px.applyAsInt(340), game.getResources().getDisplayMetrics().widthPixels));
        root.addView(sv, new android.widget.FrameLayout.LayoutParams(w, -1, android.view.Gravity.END));
        // keep the content clear of a camera cutout / navigation bar on the panel's side, top and bottom
        final int padL = px.applyAsInt(20), padT = px.applyAsInt(18), padR = px.applyAsInt(20), padB = px.applyAsInt(20);
        root.setOnApplyWindowInsetsListener((v, wi) -> {
            int t0 = 0, r0 = 0, b0 = 0;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets in = wi.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                t0 = in.top; r0 = in.right; b0 = in.bottom;
            } else if (android.os.Build.VERSION.SDK_INT >= 28 && wi.getDisplayCutout() != null) {
                t0 = wi.getDisplayCutout().getSafeInsetTop(); r0 = wi.getDisplayCutout().getSafeInsetRight(); b0 = wi.getDisplayCutout().getSafeInsetBottom();
            }
            col.setPadding(padL, padT + t0, padR + r0, padB + b0);
            // measure the rows again with the new padding: they were laid out for the old width and the
            // right part (cutout / navigation bar side) was cut off
            col.post(col::requestLayout);
            return wi;
        });

        // header
        String pc = game.getIntent().getStringExtra(Game.EXTRA_PC_NAME), app = game.getIntent().getStringExtra(Game.EXTRA_APP_NAME);
        android.widget.TextView t = text(getString(R.string.pn_sm_title), 22, pal.text, pal);
        t.setTypeface(pal.title);
        col.addView(t);
        android.widget.TextView st = text((pc == null ? "" : pc) + (app == null ? "" : "  ·  " + app), 13, pal.sub, pal);
        st.setPadding(0, px.applyAsInt(2), 0, px.applyAsInt(14));
        col.addView(st);

        // the two ways out
        android.widget.LinearLayout two = new android.widget.LinearLayout(game);
        two.addView(bigButton(pal, getString(R.string.pn_sm_disconnect), getString(R.string.pn_sm_disconnect_sub), true, () -> { hideMenu(); game.disconnect(); }),
                new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        android.view.View gap = new android.view.View(game);
        two.addView(gap, new android.widget.LinearLayout.LayoutParams(px.applyAsInt(10), 1));
        two.addView(bigButton(pal, getString(R.string.pn_sm_quit), getString(R.string.pn_sm_quit_sub), false, () -> confirmQuit(pal)),
                new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        col.addView(two);

        // quick actions
        col.addView(section(pal, R.string.pn_sm_quick));
        android.widget.GridLayout g = new android.widget.GridLayout(game);
        g.setColumnCount(3);
        Object[][] quick = {
                {R.string.pn_sm_keyboard, (Runnable) () -> later(game::toggleKeyboard)},
                {R.string.pn_sm_clip_send, (Runnable) () -> later(() -> game.sendClipboard(true))},
                {R.string.pn_sm_clip_get, (Runnable) () -> later(() -> game.getClipboard(0))},
                {R.string.pn_audio_title, (Runnable) () -> { hideMenu(); com.namulabs.playnow.AudioOut.show(game, () -> { if (game.playNowHttp() == null) throw new java.io.IOException("no connection"); return game.playNowHttp(); }); }},
                {game.isZoomModeEnabled() ? R.string.pn_sm_zoom_off : R.string.pn_sm_zoom_on, (Runnable) () -> later(game::toggleZoomMode)},
                {R.string.game_menu_send_keys, (Runnable) () -> { hideMenu(); showSpecialKeysMenu(); }},
                {R.string.game_menu_task_manager, (Runnable) () -> later(() -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_ESCAPE}))},
                {R.string.game_menu_server_cmd, (Runnable) () -> { hideMenu(); ArrayList<String> c = game.getServerCmds(); if (c.isEmpty()) Toast.makeText(game, R.string.game_dialog_message_server_cmd_empty, Toast.LENGTH_LONG).show(); else showServerCmd(c); }},
                {R.string.pn_sm_win, (Runnable) () -> later(() -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN}))},
                // HDR: the PC's Windows HDR (Win + Alt + B) and HDR streaming itself (next connection)
                {R.string.pn_sm_pc_hdr, (Runnable) () -> later(() -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, (short) KeyboardTranslator.VK_B}))},
                {hdrOn() ? R.string.pn_sm_hdr_off : R.string.pn_sm_hdr_on, (Runnable) this::toggleHdr},
        };
        int cw = (w - px.applyAsInt(40) - px.applyAsInt(16)) / 3;
        for (Object[] q : quick) {
            android.view.View b = tile(pal, getString((Integer) q[0]), (Runnable) q[1]);
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = 0; lp.height = android.widget.GridLayout.LayoutParams.WRAP_CONTENT;   // grows with long labels
            lp.columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f);   // 3 equal columns of the width really there
            ((android.widget.TextView) b).setMinHeight(px.applyAsInt(64));
            ((android.widget.TextView) b).setEllipsize(android.text.TextUtils.TruncateAt.END);
            lp.setMargins(0, 0, px.applyAsInt(8), px.applyAsInt(8));
            g.addView(b, lp);
        }
        col.addView(g);

        // screen & input
        col.addView(section(pal, R.string.pn_sm_input));
        if (device != null) for (MenuOption o : device.getGameMenuOptions()) col.addView(row(pal, o.label, null, () -> { hideMenu(); run(o); }));
        if (game.allowChangeMouseMode) col.addView(row(pal, getString(R.string.game_menu_select_mouse_mode), null, () -> { hideMenu(); game.selectMouseMode(dialogScreenContext); }));
        col.addView(row(pal, getString(R.string.game_menu_switch_touch_sensitivity_model), null, () -> later(game::switchTouchSensitivity)));
        col.addView(row(pal, getString(R.string.game_menu_toggle_virtual_model), null, () -> later(game::toggleVirtualController)));
        col.addView(row(pal, getString(R.string.game_menu_toggle_keyboard_model), null, () -> later(game::toggleKeyboardController)));
        col.addView(row(pal, getString(R.string.game_menu_toggle_virtual_keyboard_model), null, () -> later(game::toggleFullKeyboard)));
        col.addView(row(pal, getString(R.string.game_menu_toggle_hud), null, () -> later(game::toggleHUD)));
        col.addView(row(pal, getString(R.string.game_menu_toggle_floating_button), null, () -> later(game::toggleFloatingButtonVisibility)));

        // settings (open after leaving the stream; the PC keeps streaming)
        col.addView(section(pal, R.string.pn_sm_settings));
        col.addView(row(pal, getString(R.string.pn_sm_stream_settings), getString(R.string.pn_sm_settings_note),
                () -> openOutside(pal, intentOf(com.namulabs.playnow.StreamSettingsActivity.class))));
        col.addView(row(pal, getString(R.string.pn_sm_input_settings), getString(R.string.pn_sm_settings_note),
                () -> openOutside(pal, intentOf(com.namulabs.playnow.ControllersActivity.class))));
        col.addView(row(pal, getString(R.string.game_menu_advanced), null, () -> { hideMenu(); showAdvancedMenu(device); }));

        android.widget.TextView hint = text(getString(R.string.pn_sm_hint), 12, pal.sub, pal);
        hint.setPadding(0, px.applyAsInt(14), 0, 0);
        col.addView(hint);

        d.setContentView(root);
        // Only a release whose press happened while the menu was open counts: the button combo / held Start that
        // opened the menu would otherwise close it (or click something) the moment its buttons are let go.
        final java.util.Set<Integer> pressedHere = new java.util.HashSet<>();
        d.setOnKeyListener((di, code, ev) -> {
            if (ev.getAction() == android.view.KeyEvent.ACTION_DOWN) pressedHere.add(code);
            else if (ev.getAction() == android.view.KeyEvent.ACTION_UP && !pressedHere.remove(code)) return true;   // leftover release
            if (code == android.view.KeyEvent.KEYCODE_BUTTON_B || code == android.view.KeyEvent.KEYCODE_BACK || code == android.view.KeyEvent.KEYCODE_BUTTON_START) {
                if (ev.getAction() == android.view.KeyEvent.ACTION_UP) hideMenu();
                return true;
            }
            if (code == android.view.KeyEvent.KEYCODE_BUTTON_A && ev.getAction() == android.view.KeyEvent.ACTION_UP) {
                android.view.View f = d.getCurrentFocus();
                if (f != null) f.performClick();
                return true;
            }
            return code == android.view.KeyEvent.KEYCODE_BUTTON_A;
        });
        d.setOnCancelListener(x -> hideMenu());
        android.view.Window win = d.getWindow();
        if (win != null) {
            win.setLayout(-1, -1);
            if (android.os.Build.VERSION.SDK_INT >= 28) {   // draw edge to edge like the stream; the insets above keep the content clear
                android.view.WindowManager.LayoutParams a = win.getAttributes();
                a.layoutInDisplayCutoutMode = android.os.Build.VERSION.SDK_INT >= 30 ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                win.setAttributes(a);
            }
            if (android.os.Build.VERSION.SDK_INT >= 30) win.setDecorFitsSystemWindows(false);
            win.getDecorView().setSystemUiVisibility(game.getWindow().getDecorView().getSystemUiVisibility());
            win.setFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        }
        d.show();
        if (win != null) {   // immersive: show without popping the bars, then take focus for keys
            win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        }
        sv.setTranslationX(w);
        sv.animate().translationX(0).setDuration(com.namulabs.playnow.ui.Motion.on() ? 200 : 0).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.TOGGLE);
        two.getChildAt(0).post(() -> two.getChildAt(0).requestFocusFromTouch());
    }

    private void later(Runnable r) { hideMenu(); runWithGameFocus(r); }

    private android.widget.TextView text(String s, float sp, int color, com.namulabs.playnow.Palette pal) {
        android.widget.TextView t = new android.widget.TextView(game);
        // Sized like the panel (dp × UI scale) so text never outgrows its boxes; a large system font counts up to 115 %
        float fs = Math.min(1.15f, game.getResources().getConfiguration().fontScale);
        t.setText(s);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sp * fs * game.getResources().getDisplayMetrics().density * new com.namulabs.playnow.Prefs(game).uiScale() / 100f);
        t.setTextColor(color); t.setTypeface(pal.body);
        return t;
    }

    private android.view.View section(com.namulabs.playnow.Palette pal, int title) {
        android.widget.TextView t = text(getString(title).toUpperCase(java.util.Locale.ROOT), 12, pal.accent, pal);
        float dp = game.getResources().getDisplayMetrics().density * new com.namulabs.playnow.Prefs(game).uiScale() / 100f;
        t.setPadding(Math.round(4 * dp), Math.round(18 * dp), 0, Math.round(8 * dp));
        t.setLetterSpacing(0.08f);
        return t;
    }

    private void focusable(android.view.View v, com.namulabs.playnow.Palette pal, float radius, int fill) {
        float dp = game.getResources().getDisplayMetrics().density * new com.namulabs.playnow.Prefs(game).uiScale() / 100f;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(radius * dp);
        v.setBackground(bg);
        v.setFocusable(true);
        v.setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
        v.setOnFocusChangeListener((x, has) -> {
            bg.setStroke(has ? Math.round(2.5f * dp) : 0, pal.focus);
            x.animate().scaleX(has ? 1.03f : 1f).scaleY(has ? 1.03f : 1f).setDuration(110).start();
            if (has) com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.MOVE);
        });
    }

    private android.view.View bigButton(com.namulabs.playnow.Palette pal, String title, String sub, boolean primary, Runnable run) {
        float dp = game.getResources().getDisplayMetrics().density * new com.namulabs.playnow.Prefs(game).uiScale() / 100f;
        android.widget.LinearLayout b = new android.widget.LinearLayout(game);
        b.setOrientation(android.widget.LinearLayout.VERTICAL);
        b.setPadding(Math.round(14 * dp), Math.round(12 * dp), Math.round(14 * dp), Math.round(12 * dp));
        focusable(b, pal, 18, primary ? pal.accent : pal.card2);
        if (primary) {
            android.graphics.drawable.GradientDrawable gd = (android.graphics.drawable.GradientDrawable) b.getBackground();
            gd.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TL_BR);
            gd.setColors(new int[]{pal.accent, pal.accent2});
        }
        android.widget.TextView t = text(title, 16, primary ? 0xFFFFFFFF : pal.text, pal);
        t.setTypeface(pal.title);
        b.addView(t);
        android.widget.TextView s2 = text(sub, 11, primary ? 0xDDFFFFFF : pal.sub, pal);
        s2.setPadding(0, Math.round(3 * dp), 0, 0);
        b.addView(s2);
        b.setOnClickListener(v -> { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); run.run(); });
        return b;
    }

    private android.view.View tile(com.namulabs.playnow.Palette pal, String label, Runnable run) {
        android.widget.TextView t = text(label, 12.5f, pal.text, pal);
        t.setGravity(android.view.Gravity.CENTER);
        t.setMaxLines(2);
        float dp = game.getResources().getDisplayMetrics().density * new com.namulabs.playnow.Prefs(game).uiScale() / 100f;
        t.setPadding(Math.round(6 * dp), 0, Math.round(6 * dp), 0);
        focusable(t, pal, 14, pal.card);
        t.setOnClickListener(v -> { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); run.run(); });
        return t;
    }

    private android.view.View row(com.namulabs.playnow.Palette pal, String label, String sub, Runnable run) {
        float dp = game.getResources().getDisplayMetrics().density * new com.namulabs.playnow.Prefs(game).uiScale() / 100f;
        android.widget.LinearLayout r = new android.widget.LinearLayout(game);
        r.setOrientation(android.widget.LinearLayout.VERTICAL);
        r.setPadding(Math.round(14 * dp), Math.round(11 * dp), Math.round(14 * dp), Math.round(11 * dp));
        focusable(r, pal, 14, pal.card);
        r.addView(text(label, 14.5f, pal.text, pal));
        if (sub != null) { android.widget.TextView s2 = text(sub, 11, pal.sub, pal); s2.setPadding(0, Math.round(2 * dp), 0, 0); r.addView(s2); }
        r.setOnClickListener(v -> { com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.SELECT); run.run(); });
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Math.round(6 * dp);
        r.setLayoutParams(lp);
        return r;
    }

    private void confirmQuit(com.namulabs.playnow.Palette pal) {
        new AlertDialog.Builder(new ContextThemeWrapper(dialogScreenContext, R.style.PlayNow_Launcher))
                .setTitle(R.string.pn_sm_quit_confirm)
                .setMessage(R.string.pn_sm_quit_confirm_msg)
                .setPositiveButton(R.string.pn_sm_quit, (x, y) -> { hideMenu(); game.quit(); })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Settings screens are separate pages: leave the stream (the PC keeps it running) and open one. */
    private void openOutside(com.namulabs.playnow.Palette pal, android.content.Intent i) {
        new AlertDialog.Builder(new ContextThemeWrapper(dialogScreenContext, R.style.PlayNow_Launcher))
                .setTitle(R.string.pn_sm_leave_title)
                .setMessage(R.string.pn_sm_leave_msg)
                .setPositiveButton(android.R.string.ok, (x, y) -> { hideMenu(); game.startActivity(i); game.disconnect(); })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void hideMenu() {
        if (panel != null && panel.isShowing()) panel.dismiss();
        panel = null;
        if (currentDialog != null && currentDialog.isShowing()) {
            currentDialog.dismiss();
        }
        currentDialog = null;
    }

    @Override
    public boolean isMenuOpen() {
        return (panel != null && panel.isShowing()) || (currentDialog != null && currentDialog.isShowing());
    }
}
