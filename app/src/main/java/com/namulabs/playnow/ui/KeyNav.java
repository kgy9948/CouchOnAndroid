package com.namulabs.playnow.ui;

import android.view.FocusFinder;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;

/**
 * Moves focus inside a window that does not have input focus (a Presentation on a TV or a second screen),
 * so the controller attached to the phone can drive it.
 */
public final class KeyNav {
    private KeyNav() {}

    /** @return true if the key was used. */
    public static boolean forward(ViewGroup root, KeyEvent ev) {
        if (root == null) return false;
        View cur = root.findFocus();
        if (ev.getAction() != KeyEvent.ACTION_DOWN) return isNavKey(ev.getKeyCode());
        int dir;
        switch (ev.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: dir = View.FOCUS_UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dir = View.FOCUS_DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: dir = View.FOCUS_LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dir = View.FOCUS_RIGHT; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                if (cur != null) cur.performClick();
                return true;
            default:
                // Let the focused view try (e.g. list key hooks)
                return cur != null && cur.dispatchKeyEvent(ev);
        }
        if (cur != null && cur.dispatchKeyEvent(ev)) return true; // key hooks (cross bar left/right)
        View next = cur == null ? firstFocusable(root) : FocusFinder.getInstance().findNextFocus(root, cur, dir);
        if (next != null) next.requestFocus(dir);
        return true;
    }

    static boolean isNavKey(int code) {
        return code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_LEFT
                || code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_BUTTON_A;
    }

    public static View firstFocusable(View v) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v.isFocusable() && (v.isClickable() || v instanceof TileView)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = firstFocusable(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }
}
