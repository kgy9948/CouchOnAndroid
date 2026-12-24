package com.namulabs.playnow;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.namulabs.playnow.p2p.P2p;
import com.namulabs.playnow.p2p.P2pUi;
import com.namulabs.playnow.ui.Glyphs;

/**
 * One PC on the main screen: name, state, how it is reached, and its buttons.
 * The view is made once per PC; {@link #bind} only touches what changed, so polling never flickers or moves the focus.
 */
final class StreamPcCard extends LinearLayout {
    interface Actions {
        void primary(ComputerDetails pc);
        void apps(ComputerDetails pc);
        void end(ComputerDetails pc);
        void more(ComputerDetails pc);
    }

    private static final int GREY = 0xFF8A8F9E, GREEN_DARK = 0xFF43D08A, GREEN_LIGHT = 0xFF14894F, AMBER_DARK = 0xFFF2B640, AMBER_LIGHT = 0xFF9A6200;

    private final Palette pal;
    private final GradientDrawable bg, tileBg, dotBg;
    private final Glyphs.GlyphDrawable monitor;
    private final TextView name, badge, state, run, primary, apps, end;
    private final View more;
    ComputerDetails pc;
    private String look = "";
    private int primaryStyle = StreamUi.PRIMARY;

    StreamPcCard(Context c, Palette pal, Actions act) {
        super(c);
        this.pal = pal;
        setOrientation(VERTICAL);
        int p = StreamUi.px(c, 18);
        setPadding(p, p, p, p);
        bg = StreamUi.round(c, pal.card, 22);
        bg.setStroke(StreamUi.px(c, 1), pal.line);
        setBackground(bg);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout tile = new FrameLayout(c);
        tileBg = StreamUi.round(c, pal.card2, 16);
        tileBg.setOrientation(GradientDrawable.Orientation.TL_BR);
        tile.setBackground(tileBg);
        ImageView mon = new ImageView(c);
        monitor = (Glyphs.GlyphDrawable) Glyphs.icon('M', pal.sub);
        mon.setImageDrawable(monitor);
        int ic = StreamUi.px(c, 28);
        tile.addView(mon, new FrameLayout.LayoutParams(ic, ic, Gravity.CENTER));
        top.addView(tile, new LayoutParams(StreamUi.px(c, 54), StreamUi.px(c, 54)));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        LinearLayout first = new LinearLayout(c);
        first.setGravity(Gravity.CENTER_VERTICAL);
        name = StreamUi.text(c, pal, 19, pal.text);
        name.setTypeface(pal.title);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        badge = StreamUi.text(c, pal, 11, pal.accent);
        badge.setTypeface(pal.title);
        badge.setText("StreamOn");
        badge.setPadding(StreamUi.px(c, 8), StreamUi.px(c, 4), StreamUi.px(c, 8), StreamUi.px(c, 4));
        badge.setBackground(StreamUi.round(c, Palette.alpha(pal.accent, pal.dark ? 0.18f : 0.10f), 8));
        first.addView(name, new LayoutParams(0, -2, 1));
        LayoutParams bp = new LayoutParams(-2, -2);
        bp.leftMargin = StreamUi.px(c, 8);
        first.addView(badge, bp);
        col.addView(first, new LayoutParams(-1, -2));

        LinearLayout second = new LinearLayout(c);
        second.setGravity(Gravity.CENTER_VERTICAL);
        second.setPadding(0, StreamUi.px(c, 7), 0, 0);
        View dot = new View(c);
        dotBg = StreamUi.round(c, GREY, 5);
        dot.setBackground(dotBg);
        LayoutParams dp = new LayoutParams(StreamUi.px(c, 9), StreamUi.px(c, 9));
        dp.rightMargin = StreamUi.px(c, 8);
        second.addView(dot, dp);
        state = StreamUi.text(c, pal, 14, pal.sub);
        state.setSingleLine(true);
        state.setEllipsize(TextUtils.TruncateAt.END);
        second.addView(state, new LayoutParams(0, -2, 1));
        col.addView(second, new LayoutParams(-1, -2));
        LayoutParams cp = new LayoutParams(0, -2, 1);
        cp.leftMargin = StreamUi.px(c, 14);
        top.addView(col, cp);
        addView(top, new LayoutParams(-1, -2));

        // running session: its name and "End"
        run = StreamUi.text(c, pal, 14, pal.text);
        run.setSingleLine(true);
        run.setEllipsize(TextUtils.TruncateAt.END);
        run.setGravity(Gravity.CENTER_VERTICAL);
        end = StreamUi.button(c, pal, c.getString(R.string.st_end), StreamUi.PLAIN, v -> act.end(pc));
        end.setTextSize(14);
        end.setTextColor(pal.accent);
        end.setMinHeight(StreamUi.px(c, 44));
        runRow = new LinearLayout(c);
        runRow.setGravity(Gravity.CENTER_VERTICAL);
        runRow.setPadding(StreamUi.px(c, 14), 0, StreamUi.px(c, 2), 0);
        runRow.setBackground(StreamUi.round(c, pal.dark ? pal.bg2 : pal.card2, 14));
        runRow.addView(run, new LayoutParams(0, -2, 1));
        runRow.addView(end, new LayoutParams(-2, -2));
        LayoutParams rp = new LayoutParams(-1, -2);
        rp.topMargin = StreamUi.px(c, 14);
        addView(runRow, rp);

        // spare height of a taller neighbour goes above the buttons
        addView(new View(c), new LayoutParams(1, 0, 1));

        LinearLayout btns = new LinearLayout(c);
        primary = StreamUi.button(c, pal, "", StreamUi.PRIMARY, v -> act.primary(pc));
        apps = StreamUi.button(c, pal, c.getString(R.string.st_apps), StreamUi.TONAL, v -> act.apps(pc));
        more = StreamUi.iconButton(c, pal, '.', c.getString(R.string.st_more), true, v -> act.more(pc));
        StreamUi.fit(primary);
        StreamUi.fit(apps);
        int gap = StreamUi.px(c, 8), h = StreamUi.px(c, 48);
        btns.addView(primary, new LayoutParams(0, h, 1.15f));
        LayoutParams ap = new LayoutParams(0, h, 1);
        ap.leftMargin = gap;
        btns.addView(apps, ap);
        LayoutParams mp = new LayoutParams(h, h);
        mp.leftMargin = gap;
        btns.addView(more, mp);
        LayoutParams rowp = new LayoutParams(-1, -2);
        rowp.topMargin = StreamUi.px(c, 16);
        addView(btns, rowp);
    }

    private final LinearLayout runRow;

    void bind(ComputerDetails pc, StreamPcs pcs) {
        this.pc = pc;
        Context c = getContext();
        boolean on = StreamPcs.online(pc), paired = StreamPcs.paired(pc), unknown = pc.state == ComputerDetails.State.UNKNOWN;
        boolean waking = pcs.isWaking(pc.uuid) && !on, busy = pcs.isConnecting(pc.uuid);
        StreamUi.set(name, pc.name == null || pc.name.isEmpty() ? "PC" : pc.name);
        StreamUi.show(badge, pc.playNowHost);

        String s;
        if (on) s = c.getString(R.string.st_online) + " · " + (paired ? way(c, pc) : c.getString(R.string.st_need_pair));
        else if (waking) s = c.getString(R.string.st_waking);
        else if (unknown) s = c.getString(R.string.st_checking);
        else s = c.getString(pc.macAddress != null ? R.string.st_asleep : R.string.st_offline);
        StreamUi.set(state, s);

        NvApp r = on && paired ? pcs.running(pc) : null;
        boolean endHadFocus = end.isFocused();
        StreamUi.show(runRow, r != null);
        if (r != null) StreamUi.set(run, StreamPcs.nameOf(r).isEmpty() ? c.getString(R.string.st_running_any) : c.getString(R.string.st_running, StreamPcs.nameOf(r)));
        else if (endHadFocus) primary.requestFocus();

        int label = busy ? R.string.st_connecting : on ? (!paired ? R.string.st_pair : r != null ? R.string.st_resume : R.string.st_connect)
                : waking ? R.string.st_waking : unknown ? R.string.st_checking : pc.macAddress != null ? R.string.st_wake : R.string.st_retry;
        StreamUi.set(primary, c.getString(label));
        int style = on ? StreamUi.PRIMARY : StreamUi.TONAL;
        if (style != primaryStyle) { primaryStyle = style; StreamUi.look(primary, pal, style); }
        boolean hadFocus = apps.isFocused();
        StreamUi.show(apps, on && paired);
        if (hadFocus && !(on && paired)) primary.requestFocus();

        String l = on + "|" + paired + "|" + waking;
        if (!l.equals(look)) {
            look = l;
            dotBg.setColor(on ? (paired ? (pal.dark ? GREEN_DARK : GREEN_LIGHT) : (pal.dark ? AMBER_DARK : AMBER_LIGHT)) : waking ? (pal.dark ? AMBER_DARK : AMBER_LIGHT) : GREY);
            tileBg.setColors(on ? new int[]{0xFFB62779, 0xFFE06DAF} : new int[]{pal.card2, pal.card2});
            monitor.setColor(on ? 0xFFFFFFFF : pal.sub);
        }
        setContentDescription(name.getText() + ", " + s);
    }

    /** "Same network", "Outside · P2P", "Outside · Tailscale"… */
    static String way(Context c, ComputerDetails pc) {
        String p = P2p.path(c, pc);
        if (p == null || "lan".equals(p)) return c.getString(R.string.st_same_net);
        if (p.startsWith("p2p")) return c.getString(R.string.st_out_p2p);
        return c.getString(R.string.st_out_via, P2pUi.pathLabel(c, p));
    }

    /** The card a controller is on gets the accent outline. */
    void hot(boolean on) { bg.setStroke(StreamUi.px(getContext(), on ? 2 : 1), on ? pal.accent : pal.line); }

    View focusTarget() { return primary; }
}
