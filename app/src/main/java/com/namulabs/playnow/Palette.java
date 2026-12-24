package com.namulabs.playnow;

import android.graphics.Color;
import android.graphics.Typeface;

/** Colours and type for one skin in dark or light mode. All original, no console branding. */
public final class Palette {
    public int bg, bg2, card, card2, text, sub, accent, accent2, focus, line;
    public Typeface title = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public Typeface body = Typeface.create("sans-serif", Typeface.NORMAL);
    public boolean dark;

    public static Palette of(String skin, boolean dark) {
        Palette p = new Palette();
        p.dark = dark;
        // Neutral base
        if (dark) { p.bg = 0xFF0F1014; p.bg2 = 0xFF16171D; p.card = 0xFF1E1F27; p.card2 = 0xFF2A2B35; p.text = 0xFFECEEF3; p.sub = 0xFF9A9EAE; p.line = 0xFF2C2D38; }
        else { p.bg = 0xFFF5F6F8; p.bg2 = 0xFFE9EBF0; p.card = 0xFFFFFFFF; p.card2 = 0xFFF0F1F5; p.text = 0xFF15161B; p.sub = 0xFF5D6172; p.line = 0xFFE1E3EA; }
        // CouchOn brand
        p.accent = dark ? 0xFFE06DAF : 0xFFB62779; p.accent2 = dark ? 0xFFB62779 : 0xFFE06DAF; p.focus = dark ? 0xFFFFFFFF : 0xFFB62779;
        switch (skin) {
            case Prefs.SKIN_XMB: // deep wave background
                if (dark) { p.bg = 0xFF0B1230; p.bg2 = 0xFF1B2A6B; } else { p.bg = 0xFFDDE6FF; p.bg2 = 0xFFB7C6F5; p.text = 0xFF0E1530; }
                p.accent = 0xFF7FB2FF; p.accent2 = 0xFFB37BFF; p.focus = dark ? Color.WHITE : 0xFF2A3E9A;
                p.title = Typeface.create("sans-serif-light", Typeface.NORMAL);
                break;
            case Prefs.SKIN_CROSS: // cool blue gradient, big tiles
                if (dark) { p.bg = 0xFF06142B; p.bg2 = 0xFF0D2E5C; p.card = 0xFF153A6E; } else { p.bg = 0xFFE7EEF8; p.bg2 = 0xFFC9D9F0; }
                p.accent = 0xFF3FA9FF; p.accent2 = 0xFF1C5FD8; p.focus = dark ? Color.WHITE : 0xFF1C5FD8;
                p.title = Typeface.create("sans-serif-light", Typeface.NORMAL);
                break;
            case Prefs.SKIN_BUBBLE: // pastel bubbles
                if (dark) { p.bg = 0xFF141A2A; p.bg2 = 0xFF24304C; } else { p.bg = 0xFFF2F6FF; p.bg2 = 0xFFDDE7FF; }
                p.accent = 0xFF55C7F0; p.accent2 = 0xFFB98CFF; p.focus = dark ? Color.WHITE : 0xFF2F6FD6;
                break;
            case Prefs.SKIN_HUB: // hub tiles
                if (dark) { p.bg = 0xFF101213; p.card = 0xFF1F2326; p.card2 = 0xFF2B3034; } else { p.bg = 0xFFF1F2F2; }
                p.accent = 0xFF3DDC97; p.accent2 = 0xFF1E9E6A; p.focus = dark ? Color.WHITE : 0xFF1E9E6A;
                p.title = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
                break;
            case Prefs.SKIN_SHELF: // clean shelf
                if (dark) { p.bg = 0xFF2D2D2D; p.card = 0xFF3B3B3B; p.text = 0xFFF2F2F2; } else { p.bg = 0xFFEBEBEB; p.card = 0xFFFFFFFF; p.text = 0xFF2D2D2D; }
                p.accent = 0xFF00B4E6; p.accent2 = 0xFFFF4554; p.focus = 0xFF22C7E8;
                break;
            case Prefs.SKIN_CHANNEL: // soft channels
                if (dark) { p.bg = 0xFF1C1F24; p.card = 0xFF2A2E35; } else { p.bg = 0xFFF7F8FA; p.card = 0xFFFFFFFF; p.card2 = 0xFFE4E8EE; p.sub = 0xFF8A93A0; }
                p.accent = 0xFF34BEED; p.accent2 = 0xFF8FD9F5; p.focus = 0xFF34BEED;
                break;
            case Prefs.SKIN_CLAUDE: // warm paper, ink and clay
                if (dark) { p.bg = 0xFF1F1E1D; p.bg2 = 0xFF262624; p.card = 0xFF30302E; p.card2 = 0xFF3A3936; p.text = 0xFFF4F1EA; p.sub = 0xFFB7B1A5; p.line = 0xFF3E3D39; }
                else { p.bg = 0xFFF5F1E8; p.bg2 = 0xFFEDE7DA; p.card = 0xFFFFFDF8; p.card2 = 0xFFF0EBDF; p.text = 0xFF1F1E1D; p.sub = 0xFF6B665C; p.line = 0xFFE3DCCD; }
                p.accent = 0xFFD97757; p.accent2 = 0xFFB85C3E; p.focus = 0xFFD97757;
                p.title = Typeface.create("serif", Typeface.NORMAL);
                break;
            case Prefs.SKIN_COMPACT: // slate, dense, cool blue
                if (dark) { p.bg = 0xFF161A22; p.bg2 = 0xFF0E1117; p.card = 0xFF232935; p.card2 = 0xFF2D3442; p.text = 0xFFE8ECF3; p.sub = 0xFF8C95A6; p.line = 0xFF2A303C; }
                else { p.bg = 0xFFEEF1F6; p.bg2 = 0xFFDDE2EA; p.card = 0xFFFFFFFF; p.card2 = 0xFFE6EAF0; }
                p.accent = 0xFF3D9BF5; p.accent2 = 0xFF6BD0FF; p.focus = dark ? Color.WHITE : 0xFF1F6FD0;
                break;
            default:
                if (Edition.STREAM) {   // simple dark / simple light, PlayNow pink; the light one is deeper so text on white stays readable
                    p.accent = dark ? 0xFFE06DAF : 0xFFB62779; p.accent2 = dark ? 0xFFB62779 : 0xFF9A2166;
                    p.focus = dark ? Color.WHITE : 0xFFB62779;
                    if (!dark) { p.card2 = 0xFFE8EAF1; p.line = 0xFFDFE2EA; }
                }
                break;
        }
        return p;
    }

    public static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | (Math.round(a * 255) << 24);
    }
}
