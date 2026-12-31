package com.mogomarket.app;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * The fixed top part of a list page. On a short window (a small phone, a phone lying on its side,
 * split screen) it becomes the first row of the list, so the page scrolls as a whole and the list
 * is never squeezed to nothing. On a normal window everything stays where the layout put it.
 */
final class ScrollHeader extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    static final int VIEW_TYPE = 0x5C0;

    private final LinearLayout parent;
    private final List<View> views;
    private final LinearLayout box;
    private final int minHeightDp;
    private boolean inList;

    /** {@code views} are direct children of {@code parent}, in order. */
    ScrollHeader(LinearLayout parent, List<View> views, int minHeightDp) {
        this.parent = parent;
        this.views = views;
        this.minHeightDp = minHeightDp;
        box = new LinearLayout(parent.getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * Call once the page is fully wired (a moved header is no longer found through the page),
     * and after every size change.
     */
    void update() {
        boolean wanted = parent.getResources().getConfiguration().screenHeightDp < minHeightDp;
        if (wanted == inList) return;
        inList = wanted;
        if (wanted) {
            for (View v : views) {
                parent.removeView(v);
                box.addView(v);
            }
            notifyItemInserted(0);
        } else {
            for (int i = 0; i < views.size(); i++) {
                box.removeView(views.get(i));
                parent.addView(views.get(i), i);
            }
            notifyItemRemoved(0);
        }
    }

    boolean isInList() {
        return inList;
    }

    @Override
    public int getItemCount() {
        return inList ? 1 : 0;
    }

    @Override
    public int getItemViewType(int position) {
        return VIEW_TYPE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup list, int type) {
        FrameLayout row = new FrameLayout(list.getContext());
        row.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return new RecyclerView.ViewHolder(row) { };
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (box.getParent() == holder.itemView) return;
        if (box.getParent() != null) ((ViewGroup) box.getParent()).removeView(box);
        ((ViewGroup) holder.itemView).addView(box);
    }
}
