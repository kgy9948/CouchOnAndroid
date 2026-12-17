package com.namulabs.playnow.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Tile;

import java.util.ArrayList;
import java.util.List;

/** Vertical list rows: small tile + title + subtitle. Used by the cross bar and Claude skins and the TV remote. */
public class ListAdapter extends RecyclerView.Adapter<ListAdapter.Holder> {
    public interface KeyHook { boolean onKey(int keyCode); }

    private final Palette pal;
    private final TileView.Style iconStyle;
    private final TileAdapter.Callbacks cb;
    private final boolean cards;
    private final float titleSp;
    private List<Tile> items = new ArrayList<>();
    private KeyHook keyHook;

    public ListAdapter(Palette pal, TileView.Style iconStyle, boolean cards, float titleSp, TileAdapter.Callbacks cb) {
        this.pal = pal;
        this.iconStyle = iconStyle;
        this.cards = cards;
        this.titleSp = titleSp;
        this.cb = cb;
        setHasStableIds(true);
    }

    public void setKeyHook(KeyHook k) { keyHook = k; }

    private RecyclerView rv;
    @Override public void onAttachedToRecyclerView(RecyclerView r) { rv = r; }
    @Override public void onDetachedFromRecyclerView(RecyclerView r) { if (rv == r) rv = null; }

    public void submit(List<Tile> l) {
        List<Tile> copy = new ArrayList<>(l);
        if (rv != null && rv.isComputingLayout()) { rv.post(() -> submit(copy)); return; }   // e.g. focus moved during a layout pass
        items = copy;
        notifyDataSetChanged();
    }

    @Override public long getItemId(int p) { return items.get(p).id.hashCode(); }

    @Override public int getItemCount() { return items.size(); }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context c = parent.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(Math.round(10 * dp), Math.round(6 * dp), Math.round(14 * dp), Math.round(6 * dp));
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Math.round(3 * dp), 0, Math.round(3 * dp));
        row.setLayoutParams(lp);

        TileView icon = new TileView(c, pal, iconStyle);
        icon.setFocusable(false);
        icon.setClickable(false);
        icon.setLongClickable(false);
        row.addView(icon);

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Math.round(14 * dp), 0, 0, 0);
        TextView title = new TextView(c);
        title.setTextSize(titleSp);
        title.setTextColor(pal.text);
        title.setTypeface(pal.title);
        title.setSingleLine(true);
        TextView sub = new TextView(c);
        sub.setTextSize(Math.max(11, titleSp - 5));
        sub.setTextColor(pal.sub);
        sub.setSingleLine(true);
        texts.addView(title);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return new Holder(row, icon, title, sub, dp);
    }

    @Override public void onBindViewHolder(@NonNull Holder h, int position) {
        Tile t = items.get(position);
        h.icon.bind(t);
        h.title.setText(t.title);
        h.sub.setText(t.subtitle == null ? "" : t.subtitle);
        h.sub.setVisibility(t.subtitle == null || t.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        h.row.setContentDescription(t.title);
        h.row.setOnClickListener(v -> cb.onOpen(t));
        h.row.setOnLongClickListener(v -> { cb.onMenu(t); return true; });
        h.row.setOnKeyListener((v, code, ev) -> ev.getAction() == KeyEvent.ACTION_DOWN && keyHook != null && keyHook.onKey(code));
        h.row.setOnFocusChangeListener((v, has) -> {
            styleRow(h, has);
            if (has) cb.onFocus(t);
        });
        styleRow(h, h.row.isFocused());
    }

    private void styleRow(Holder h, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(14 * h.dp);
        if (focused) {
            d.setColor(cards ? pal.card2 : Palette.alpha(pal.text, 0.12f));
            d.setStroke(Math.round(2 * h.dp), pal.focus);
        } else {
            d.setColor(cards ? pal.card : 0x00000000);
        }
        h.row.setBackground(d);
        h.title.setTypeface(h.title.getTypeface(), focused ? Typeface.BOLD : Typeface.NORMAL);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final LinearLayout row; final TileView icon; final TextView title, sub; final float dp;
        Holder(LinearLayout row, TileView icon, TextView title, TextView sub, float dp) {
            super(row);
            this.row = row; this.icon = icon; this.title = title; this.sub = sub; this.dp = dp;
        }
    }
}
