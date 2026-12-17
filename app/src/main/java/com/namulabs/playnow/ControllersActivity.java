package com.namulabs.playnow;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.input.InputManager;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.SparseIntArray;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.nvstream.jni.MoonBridge;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Controllers: every HID game controller Android reports — what it is, how it is connected, how Android reads it
 * (input sources, key layout, axes), what it supports (vibration, motion, light, battery), what the PC sees while
 * streaming — plus a live button / stick test and button remapping per controller model.
 */
public class ControllersActivity extends SettingsBase implements InputManager.InputDeviceListener {
    /** Buttons that can be remapped, and their names. */
    static final int[] BUTTONS = {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};
    static final String[] NAMES = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "L3", "R3", "Start", "Select", "Home", "D-pad ↑", "D-pad ↓", "D-pad ←", "D-pad →"};

    private InputManager im;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable rebuild = this::recreate;
    // test / capture overlay
    private FrameLayout overlay;
    private TextView ovKeys, ovAxes;
    private InputDevice ovDev;
    private boolean capture;
    private final Set<Integer> held = new LinkedHashSet<>();
    private final Runnable closeOverlay = this::closeOverlay;

    @Override protected int titleRes() { return R.string.pn_pad_title; }

    @Override protected void build() {
        im = (InputManager) getSystemService(INPUT_SERVICE);
        note(getString(R.string.pn_pad_intro));
        List<InputDevice> pads = pads();
        if (pads.isEmpty()) {
            note(getString(R.string.pn_pad_none));
            link(R.string.pn_set_bt, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            return;
        }
        for (InputDevice d : pads) section(d);
    }

    @Override protected void onResume() {
        super.onResume();
        if (im != null) im.registerInputDeviceListener(this, main);
    }

    @Override protected void onPause() {
        super.onPause();
        if (im != null) im.unregisterInputDeviceListener(this);
        main.removeCallbacks(rebuild);
    }

    @Override public void onInputDeviceAdded(int id) { later(); }
    @Override public void onInputDeviceRemoved(int id) { later(); }
    @Override public void onInputDeviceChanged(int id) { }
    private void later() { if (overlay == null) { main.removeCallbacks(rebuild); main.postDelayed(rebuild, 600); } }

    static boolean isPad(InputDevice d) {
        if (d == null || d.isVirtual()) return false;
        int s = d.getSources();
        return (s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    private static List<InputDevice> pads() {
        List<InputDevice> out = new ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (isPad(d)) out.add(d);
        }
        return out;
    }

    // ── one controller ──
    private void section(InputDevice d) {
        header(d.getName());
        String key = PadMap.key(d);
        row(getString(R.string.pn_pad_type), () -> brand(d.getVendorId()), v -> details(d));
        row(getString(R.string.pn_pad_conn), () -> connection(d), v -> details(d));
        row(getString(R.string.pn_pad_method), () -> method(d), v -> details(d));
        row(getString(R.string.pn_pad_inputs), () -> inputs(d), v -> details(d));
        row(getString(R.string.pn_pad_features), () -> features(d), v -> details(d));
        row(getString(R.string.pn_pad_pc), () -> pcType(d), v -> pickType(d));
        row(getString(R.string.pn_pad_test), null, v -> openOverlay(d, false));
        row(getString(R.string.pn_pad_remap), () -> {
            int n = PadMap.get(this, key).size();
            return n == 0 ? getString(R.string.pn_pad_default) : getString(R.string.pn_pad_changed, n);
        }, v -> remapMenu(d));
        row(getString(R.string.pn_pad_details), null, v -> details(d));
    }

    static String brand(int vid) {
        switch (vid) {
            case 0x045e: return "Microsoft Xbox";
            case 0x054c: return "Sony PlayStation";
            case 0x057e: return "Nintendo";
            case 0x2dc8: return "8BitDo";
            case 0x0f0d: return "HORI";
            case 0x0e6f: return "PDP";
            case 0x20d6: return "PowerA";
            case 0x046d: return "Logitech";
            case 0x1532: return "Razer";
            case 0x0738: return "Mad Catz";
            case 0x28de: return "Valve (Steam)";
            case 0x0955: return "NVIDIA SHIELD";
            case 0x18d1: return "Google";
            case 0x3537: return "GameSir";
            case 0x2e24: return "Hyperkin";
            case 0x0079: case 0x0810: case 0x11c0: return "Generic (DragonRise etc.)";
            case 0x1949: return "Amazon";
            case 0x0b05: return "ASUS";
            case 0x0000: return "—";
            default: return String.format(Locale.ROOT, "Vendor %04x", vid);
        }
    }

    private String connection(InputDevice d) {
        boolean external = Build.VERSION.SDK_INT < 29 || d.isExternal();
        if (!external) return getString(R.string.pn_pad_builtin);
        try {
            UsbManager um = (UsbManager) getSystemService(USB_SERVICE);
            for (UsbDevice u : um.getDeviceList().values())
                if (u.getVendorId() == d.getVendorId() && u.getProductId() == d.getProductId()) return getString(R.string.pn_pad_usb);
        } catch (Exception ignored) {}
        try {
            if (Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
                if (a != null) for (BluetoothDevice b : a.getBondedDevices())
                    if (b.getName() != null && d.getName().toLowerCase(Locale.ROOT).contains(b.getName().toLowerCase(Locale.ROOT))) return getString(R.string.pn_pad_bt);
            }
        } catch (Exception ignored) {}
        return getString(R.string.pn_pad_ext);
    }

    /** Device-specific key layout file, if Android has one for this model. */
    static String layoutFile(InputDevice d) {
        String f = String.format(Locale.ROOT, "Vendor_%04x_Product_%04x.kl", d.getVendorId(), d.getProductId());
        for (String dir : new String[]{"/odm/usr/keylayout/", "/vendor/usr/keylayout/", "/product/usr/keylayout/", "/system/usr/keylayout/"})
            if (new File(dir + f).exists()) return dir + f;
        return null;
    }

    private String method(InputDevice d) {
        int s = d.getSources();
        String kind = (s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ? getString(R.string.pn_pad_hid) : getString(R.string.pn_pad_joystick);
        return kind + " · " + (layoutFile(d) != null ? getString(R.string.pn_pad_layout_model) : getString(R.string.pn_pad_layout_generic));
    }

    private List<Integer> presentButtons(InputDevice d) {
        boolean[] has = d.hasKeys(BUTTONS);
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < BUTTONS.length; i++) if (has[i]) out.add(BUTTONS[i]);
        return out;
    }

    private static boolean hasAxis(InputDevice d, int axis) { return d.getMotionRange(axis, InputDevice.SOURCE_JOYSTICK) != null; }

    private String inputs(InputDevice d) {
        List<String> p = new ArrayList<>();
        int btn = 0;
        for (int c : presentButtons(d)) if (c < KeyEvent.KEYCODE_DPAD_UP || c > KeyEvent.KEYCODE_DPAD_RIGHT) btn++;
        p.add(getString(R.string.pn_pad_buttons, btn));
        int sticks = (hasAxis(d, MotionEvent.AXIS_X) && hasAxis(d, MotionEvent.AXIS_Y) ? 1 : 0)
                + ((hasAxis(d, MotionEvent.AXIS_Z) && hasAxis(d, MotionEvent.AXIS_RZ)) || (hasAxis(d, MotionEvent.AXIS_RX) && hasAxis(d, MotionEvent.AXIS_RY)) ? 1 : 0);
        if (sticks > 0) p.add(getString(R.string.pn_pad_sticks, sticks));
        if ((hasAxis(d, MotionEvent.AXIS_LTRIGGER) || hasAxis(d, MotionEvent.AXIS_BRAKE)) && (hasAxis(d, MotionEvent.AXIS_RTRIGGER) || hasAxis(d, MotionEvent.AXIS_GAS)))
            p.add(getString(R.string.pn_pad_triggers_analog));
        else if (d.hasKeys(KeyEvent.KEYCODE_BUTTON_L2)[0]) p.add(getString(R.string.pn_pad_triggers_digital));
        if (hasAxis(d, MotionEvent.AXIS_HAT_X)) p.add(getString(R.string.pn_pad_hat));
        else if (d.hasKeys(KeyEvent.KEYCODE_DPAD_UP)[0]) p.add(getString(R.string.pn_pad_dpad_keys));
        return join(p);
    }

    private String features(InputDevice d) {
        List<String> p = new ArrayList<>();
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                int vib = d.getVibratorManager().getVibratorIds().length;
                if (vib > 0) p.add(getString(R.string.pn_pad_vib) + (vib > 1 ? " ×" + vib : ""));
                if (d.getSensorManager().getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null || d.getSensorManager().getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null)
                    p.add(getString(R.string.pn_pad_motion));
                if (!d.getLightsManager().getLights().isEmpty()) p.add(getString(R.string.pn_pad_light));
                if (d.getBatteryState().isPresent()) {
                    float cap = d.getBatteryState().getCapacity();
                    p.add(Float.isNaN(cap) ? getString(R.string.pn_pad_battery_on) : getString(R.string.pn_pad_battery, Math.round(cap * 100)));
                }
            } else if (d.getVibrator().hasVibrator()) p.add(getString(R.string.pn_pad_vib));
        } catch (Exception ignored) {}
        int extra = 0;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice o = InputDevice.getDevice(id);
            if (o != null && o.getId() != d.getId() && !isPad(o) && d.getVendorId() != 0
                    && o.getVendorId() == d.getVendorId() && o.getProductId() == d.getProductId()) extra++;
        }
        if (extra > 0) p.add(getString(R.string.pn_pad_parts, extra));
        return p.isEmpty() ? getString(R.string.pn_pad_no_features) : join(p);
    }

    private String[] typeLabels() {
        return new String[] { getString(R.string.pn_pad_pc_auto), getString(R.string.pn_pad_pc_xbox), getString(R.string.pn_pad_pc_ps),
                getString(R.string.pn_pad_pc_ns), getString(R.string.pn_pad_pc_di) };
    }

    private void pickType(InputDevice d) {
        String k = PadMap.key(d);
        int cur = java.util.Arrays.asList(PadMap.TYPES).indexOf(PadMap.type(this, k));
        dialog().setTitle(R.string.pn_pad_pc).setSingleChoiceItems(typeLabels(), Math.max(0, cur), (dlg, w) -> {
            dlg.dismiss();
            PadMap.setType(this, k, PadMap.TYPES[w]);
            refresh();
        }).setNeutralButton(R.string.pn_pad_pc_note_btn, (dlg, w) -> dialog().setTitle(R.string.pn_pad_pc).setMessage(R.string.pn_pad_pc_note).setPositiveButton(android.R.string.ok, null).show()).show();
    }

    private String pcType(InputDevice d) {
        String chosen = PadMap.type(this, PadMap.key(d));
        if (!"auto".equals(chosen)) return typeLabels()[java.util.Arrays.asList(PadMap.TYPES).indexOf(chosen)];
        return getString(R.string.pn_pad_pc_auto);
    }

    @SuppressWarnings("unused")
    private String pcTypeGuess(InputDevice d) {
        byte t;
        switch (d.getVendorId()) {
            case 0x045e: t = MoonBridge.LI_CTYPE_XBOX; break;
            case 0x054c: t = MoonBridge.LI_CTYPE_PS; break;
            case 0x057e: t = MoonBridge.LI_CTYPE_NINTENDO; break;
            default:
                try { t = MoonBridge.guessControllerType(d.getVendorId(), d.getProductId()); } catch (Throwable e) { t = MoonBridge.LI_CTYPE_UNKNOWN; }
        }
        switch (t) {
            case MoonBridge.LI_CTYPE_XBOX: return getString(R.string.pn_pad_pc_xbox);
            case MoonBridge.LI_CTYPE_PS: return getString(R.string.pn_pad_pc_ps);
            case MoonBridge.LI_CTYPE_NINTENDO: return getString(R.string.pn_pad_pc_ns);
            default: return getString(R.string.pn_pad_pc_auto);
        }
    }

    private void details(InputDevice d) {
        StringBuilder b = new StringBuilder();
        b.append(d.getName()).append('\n');
        b.append(String.format(Locale.ROOT, "VID:PID  %04x:%04x  (%s)\n", d.getVendorId(), d.getProductId(), brand(d.getVendorId())));
        b.append("Android id ").append(d.getId()).append(" · player ").append(d.getControllerNumber() == 0 ? "—" : String.valueOf(d.getControllerNumber())).append('\n');
        String desc = d.getDescriptor();
        b.append("Descriptor ").append(desc == null ? "—" : desc.substring(0, Math.min(16, desc.length())) + "…").append('\n');
        b.append(getString(R.string.pn_pad_conn)).append(": ").append(connection(d)).append('\n');
        b.append("Sources: ").append(sources(d.getSources())).append('\n');
        String kl = layoutFile(d);
        b.append("Key layout: ").append(kl != null ? kl : "Generic.kl (" + getString(R.string.pn_pad_layout_generic) + ")").append('\n');
        b.append("Keyboard type: ").append(d.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC ? "alphabetic"
                : d.getKeyboardType() == InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC ? "non-alphabetic" : "none").append("\n\n");
        b.append(getString(R.string.pn_pad_inputs)).append(": ").append(inputs(d)).append('\n');
        List<String> names = new ArrayList<>();
        for (int c : presentButtons(d)) names.add(label(c));
        b.append("Buttons: ").append(names.isEmpty() ? "—" : join(names)).append('\n');
        b.append("Axes:\n");
        for (InputDevice.MotionRange r : d.getMotionRanges()) {
            if ((r.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) == 0) continue;
            b.append(String.format(Locale.ROOT, "  %-10s %6.2f … %5.2f  flat %.2f\n",
                    MotionEvent.axisToString(r.getAxis()).replace("AXIS_", ""), r.getMin(), r.getMax(), r.getFlat()));
        }
        b.append('\n').append(getString(R.string.pn_pad_features)).append(": ").append(features(d)).append('\n');
        b.append(getString(R.string.pn_pad_pc)).append(": ").append(pcType(d)).append('\n');
        SparseIntArray m = PadMap.get(this, PadMap.key(d));
        if (m.size() > 0) {
            b.append('\n').append(getString(R.string.pn_pad_remap)).append(":\n");
            for (int i = 0; i < m.size(); i++)
                b.append("  ").append(label(m.keyAt(i))).append(" → ").append(m.valueAt(i) == PadMap.DISABLED ? getString(R.string.pn_pad_disabled) : label(m.valueAt(i))).append('\n');
        }
        b.append('\n').append(getString(R.string.pn_pad_how));
        TextView t = new TextView(this);
        t.setText(b);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextSize(12);
        t.setTextIsSelectable(true);
        t.setPadding(px(20), px(12), px(20), px(4));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        dialog().setTitle(R.string.pn_pad_details).setView(sv).setPositiveButton(android.R.string.ok, null).show();
    }

    static String sources(int s) {
        List<String> p = new ArrayList<>();
        if ((s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) p.add("gamepad");
        if ((s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) p.add("joystick");
        if ((s & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD) p.add("dpad");
        if ((s & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) p.add("keyboard");
        if ((s & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) p.add("mouse");
        if ((s & InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD) p.add("touchpad");
        if (Build.VERSION.SDK_INT >= 26 && (s & InputDevice.SOURCE_SENSOR) == InputDevice.SOURCE_SENSOR) p.add("sensor");
        return p.isEmpty() ? String.format(Locale.ROOT, "0x%x", s) : join(p);
    }

    static String label(int code) {
        for (int i = 0; i < BUTTONS.length; i++) if (BUTTONS[i] == code) return NAMES[i];
        return KeyEvent.keyCodeToString(code).replace("KEYCODE_", "").replace("BUTTON_", "Button ");
    }

    static String join(List<String> p) {
        StringBuilder b = new StringBuilder();
        for (String s : p) { if (b.length() > 0) b.append(" · "); b.append(s); }
        return b.toString();
    }

    // ── remapping ──
    private void remapMenu(InputDevice d) {
        String key = PadMap.key(d);
        SparseIntArray m = PadMap.get(this, key);
        List<Integer> codes = new ArrayList<>(presentButtons(d));
        if (codes.isEmpty()) for (int c : BUTTONS) codes.add(c);
        for (int i = 0; i < m.size(); i++) if (!codes.contains(m.keyAt(i))) codes.add(m.keyAt(i));
        List<String> items = new ArrayList<>();
        for (int c : codes) {
            int to = m.get(c, c);
            items.add(label(c) + (to == c ? "" : "  →  " + (to == PadMap.DISABLED ? getString(R.string.pn_pad_disabled) : label(to))));
        }
        int n = codes.size();
        items.add(getString(R.string.pn_pad_press));
        items.add(getString(R.string.pn_pad_swap));
        items.add(getString(R.string.pn_pad_reset));
        dialog().setTitle(getString(R.string.pn_pad_remap) + " · " + d.getName()).setItems(items.toArray(new String[0]), (dlg, w) -> {
            if (w < n) pickTarget(d, codes.get(w));
            else if (w == n) openOverlay(d, true);
            else if (w == n + 1) {
                PadMap.set(this, key, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B);
                PadMap.set(this, key, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_A);
                PadMap.set(this, key, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y);
                PadMap.set(this, key, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_X);
                changed();
            } else { PadMap.clear(this, key); changed(); }
        }).show();
    }

    private void pickTarget(InputDevice d, int from) {
        String key = PadMap.key(d);
        String[] items = new String[BUTTONS.length + 1];
        for (int i = 0; i < BUTTONS.length; i++) items[i] = NAMES[i] + (BUTTONS[i] == from ? "  (" + getString(R.string.pn_pad_default) + ")" : "");
        items[BUTTONS.length] = getString(R.string.pn_pad_disabled);
        int cur = PadMap.get(this, key).get(from, from);
        int sel = cur == PadMap.DISABLED ? BUTTONS.length : -1;
        for (int i = 0; i < BUTTONS.length; i++) if (BUTTONS[i] == cur) sel = i;
        dialog().setTitle(getString(R.string.pn_pad_pick, label(from))).setSingleChoiceItems(items, sel, (dlg, w) -> {
            dlg.dismiss();
            PadMap.set(this, key, from, w < BUTTONS.length ? BUTTONS[w] : PadMap.DISABLED);
            changed();
        }).show();
    }

    private void changed() {
        refresh();
        com.namulabs.playnow.ui.Sfx.play(com.namulabs.playnow.ui.Sfx.TOGGLE);
        Toast.makeText(this, R.string.pn_pad_saved, Toast.LENGTH_SHORT).show();
    }

    // ── live test / "press a button" overlay ──
    private void openOverlay(InputDevice d, boolean forCapture) {
        closeOverlay();
        ovDev = d;
        capture = forCapture;
        held.clear();
        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xCC000000);
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> closeOverlay());
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(24), px(20), px(24), px(20));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(18));
        bg.setColor(pal.card);
        bg.setStroke(px(2), pal.accent);
        card.setBackground(bg);
        TextView title = text(18, pal.text, true);
        title.setText(forCapture ? getString(R.string.pn_pad_capture_title) : getString(R.string.pn_pad_test) + " · " + d.getName());
        card.addView(title);
        ovKeys = text(22, pal.accent, true);
        ovKeys.setPadding(0, px(14), 0, px(10));
        ovKeys.setText(forCapture ? getString(R.string.pn_pad_capture_hint) : getString(R.string.pn_pad_test_wait));
        card.addView(ovKeys);
        ovAxes = text(13, pal.sub, false);
        ovAxes.setTypeface(Typeface.MONOSPACE);
        if (!forCapture) card.addView(ovAxes);
        TextView hint = text(12, pal.sub, false);
        hint.setPadding(0, px(12), 0, 0);
        hint.setText(R.string.pn_pad_test_hint);
        card.addView(hint);
        int w = Math.min(px(620), getResources().getDisplayMetrics().widthPixels - px(32));
        overlay.addView(card, new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        addContentView(overlay, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (forCapture) main.postDelayed(closeOverlay, 8000);
    }

    private TextView text(float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private void closeOverlay() {
        main.removeCallbacks(closeOverlay);
        if (overlay != null && overlay.getParent() instanceof ViewGroup) ((ViewGroup) overlay.getParent()).removeView(overlay);
        overlay = null;
        ovDev = null;
        refresh();
    }

    private boolean fromOvDevice(int deviceId) {
        if (ovDev == null) return false;
        InputDevice d = InputDevice.getDevice(deviceId);
        return d != null && (d.getId() == ovDev.getId() || (d.getDescriptor() != null && d.getDescriptor().equals(ovDev.getDescriptor())));
    }

    @Override public boolean dispatchKeyEvent(KeyEvent ev) {
        if (overlay == null) return super.dispatchKeyEvent(ev);
        int code = ev.getKeyCode();
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN;
        if (!fromOvDevice(ev.getDeviceId())) {
            if (code == KeyEvent.KEYCODE_BACK && !down) closeOverlay();
            return true;
        }
        if (capture) {
            if (down && ev.getRepeatCount() == 0) { InputDevice d = ovDev; closeOverlay(); pickTarget(d, code); }
            return true;
        }
        if (down && ev.getRepeatCount() == 0) {
            held.add(code);
            if (code == KeyEvent.KEYCODE_BUTTON_B) main.postDelayed(closeOverlay, 1000);
            int to = PadMap.map(this, ovDev.getVendorId(), ovDev.getProductId(), ovDev.getName(), code);
            String sent = to == code ? "" : "  →  " + (to == PadMap.DISABLED ? getString(R.string.pn_pad_disabled) : label(to));
            ovKeys.setText(label(code) + sent + "\n" + String.format(Locale.ROOT, "%s · scan %d", KeyEvent.keyCodeToString(code), ev.getScanCode()));
        } else if (!down) {
            held.remove(code);
            if (code == KeyEvent.KEYCODE_BUTTON_B) main.removeCallbacks(closeOverlay);
        }
        return true;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent ev) {
        if (overlay == null) return super.dispatchGenericMotionEvent(ev);
        if (capture || !fromOvDevice(ev.getDeviceId()) || ovAxes == null) return true;
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (InputDevice.MotionRange r : ovDev.getMotionRanges()) {
            if ((r.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) == 0) continue;
            b.append(String.format(Locale.ROOT, "%-9s%6.2f", MotionEvent.axisToString(r.getAxis()).replace("AXIS_", ""), ev.getAxisValue(r.getAxis())));
            b.append(++n % 3 == 0 ? "\n" : "    ");
        }
        ovAxes.setText(b);
        return true;
    }
}
