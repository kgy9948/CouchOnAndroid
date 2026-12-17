package com.namulabs.playnow.ui;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.namulabs.playnow.Palette;
import com.namulabs.playnow.model.Tile;

import java.util.ArrayList;
import java.util.List;

/** RecyclerView adapter of TileViews used by rows and grids in every skin. */
public class TileAdapter extends RecyclerView.Adapter<TileAdapter.Holder> {
    public interface Callbacks {
        void onOpen(Tile t);
        void onMenu(Tile t);
        void onFocus(Tile t);
    }

    private final Palette pal;
    private final TileView.Style style;
    private final Callbacks cb;
    private List<Tile> items = new ArrayList<>();

    public TileAdapter(Palette pal, TileView.Style style, Callbacks cb) {
        this.pal = pal;
        this.style = style;
        this.cb = cb;
        setHasStableIds(true);
    }

    private RecyclerView rv;
    @Override public void onAttachedToRecyclerView(RecyclerView r) { rv = r; }
    @Override public void onDetachedFromRecyclerView(RecyclerView r) { if (rv == r) rv = null; }

    public void submit(List<Tile> list) {
        if (rv != null && rv.isComputingLayout()) { List<Tile> copy = new java.util.ArrayList<>(list); rv.post(() -> submit(copy)); return; }
        items = new ArrayList<>(list);
        notifyDataSetChanged();
    }

    public List<Tile> items() { return items; }

    @Override public long getItemId(int position) { return items.get(position).id.hashCode(); }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        TileView v = new TileView(parent.getContext(), pal, style);
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int m = Math.round(style.w * 0.06f);
        lp.setMargins(m, m, m, m);
        v.setLayoutParams(lp);
        return new Holder(v);
    }

    @Override public void onBindViewHolder(@NonNull Holder h, int position) {
        Tile t = items.get(position);
        h.tv.bind(t);
        h.tv.setOnClickListener(v -> cb.onOpen(t));
        h.tv.setOnLongClickListener(v -> { cb.onMenu(t); return true; });
        View.OnFocusChangeListener prev = h.focusBase;
        h.tv.setOnFocusChangeListener((v, has) -> {
            prev.onFocusChange(v, has);
            if (has) cb.onFocus(t);
        });
    }

    @Override public int getItemCount() { return items.size(); }

    static final class Holder extends RecyclerView.ViewHolder {
        final TileView tv;
        final View.OnFocusChangeListener focusBase;
        Holder(TileView v) {
            super(v);
            tv = v;
            focusBase = v.getOnFocusChangeListener();
        }
    }
}
