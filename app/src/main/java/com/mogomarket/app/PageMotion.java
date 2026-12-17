package com.mogomarket.app;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * The way each page builds itself on screen: its parts (cards, rows, buttons) come in one after
 * the other, each page with its own movement, instead of the whole page appearing at once.
 */
final class PageMotion {

    /** How the parts of a page arrive. */
    enum Style { RISE, DROP_RISE, SLIDE_RIGHT, SLIDE_LEFT, ZOOM, FLIP, BOUNCE }

    private static final long PART_MS = 520;
    private static final long TOTAL_STAGGER_MS = 560;
    private static final long MAX_STEP_MS = 90;
    private static final int MAX_PARTS = 16;
    private static final int MAX_DEPTH = 5;

    /** Rows that are in the middle of their entrance. */
    private static final java.util.WeakHashMap<View, Boolean> ENTERING = new java.util.WeakHashMap<>();
    /** Rows that appear later than this after the page opened (scrolling, refreshes) are left alone. */
    private static final long ROW_WINDOW_MS = 10_000;
    /** Rows that attach within this gap of each other count as one wave. */
    private static final long WAVE_GAP_MS = 200;

    private PageMotion() {}

    private static boolean restoring;

    /**
     * Plays the entrance of every page the navigation opens. Pages that are only rebuilt because
     * the whole screen was recreated (rotation, theme change) come in as they were, without it.
     */
    static void install(@NonNull FragmentManager manager, boolean activityRestored) {
        restoring = activityRestored;
        if (activityRestored) {
            new Handler(Looper.getMainLooper()).post(() -> restoring = false);
        }
        manager.registerFragmentLifecycleCallbacks(new FragmentManager.FragmentLifecycleCallbacks() {
            @Override
            public void onFragmentViewCreated(@NonNull FragmentManager fm, @NonNull Fragment f,
                                              @NonNull View view, Bundle savedInstanceState) {
                if (restoring) return;
                if (!(f.getParentFragment() instanceof NavHostFragment)) return;
                play(view, styleFor(f));
            }
        }, true);
    }

    static Style styleFor(Fragment page) {
        if (page instanceof ChartFragment) return Style.ZOOM;
        if (page instanceof PortfolioFragment) return Style.DROP_RISE;
        if (page instanceof WatchlistFragment) return Style.SLIDE_RIGHT;
        if (page instanceof ClosedTradesFragment) return Style.FLIP;
        if (page instanceof SimulatorFragment) return Style.BOUNCE;
        if (page instanceof SettingsFragment) return Style.SLIDE_LEFT;
        return Style.RISE;
    }

    static void play(@NonNull View root, @NonNull Style style) {
        if (!ScreenTransitions.enabled()) return;
        List<View> parts = new ArrayList<>();
        List<RecyclerView> lists = new ArrayList<>();
        collect(root, 0, parts, lists);
        if (parts.size() > MAX_PARTS) parts = parts.subList(0, MAX_PARTS);

        float density = root.getResources().getDisplayMetrics().density;
        long step = parts.size() <= 1 ? 0 : Math.min(MAX_STEP_MS, TOTAL_STAGGER_MS / parts.size());
        for (int i = 0; i < parts.size(); i++) {
            enter(parts.get(i), style, i, density, i * step, false);
        }
        for (RecyclerView list : lists) arm(list, style, density);
    }

    // ---------------------------------------------------------------------------------------

    /** Finds the parts of a page, in reading order. Plain containers are opened, cards are kept whole. */
    private static void collect(View view, int depth, List<View> parts, List<RecyclerView> lists) {
        if (view.getVisibility() == View.GONE) return;
        if (view instanceof RecyclerView) {
            lists.add((RecyclerView) view);
            return;
        }
        if (isPlainContainer(view) && depth < MAX_DEPTH) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), depth + 1, parts, lists);
            }
            return;
        }
        if (view.getWidth() == 0 && view.getHeight() == 0
                && view.getLayoutParams() != null
                && view.getLayoutParams().width == 0 && view.getLayoutParams().height == 0) {
            return; // the hidden placeholder views some layouts keep
        }
        parts.add(view);
    }

    private static boolean fillsPage(View view) {
        ViewGroup.LayoutParams p = view.getLayoutParams();
        return p != null && p.width == ViewGroup.LayoutParams.MATCH_PARENT
                && p.height == ViewGroup.LayoutParams.MATCH_PARENT;
    }

    private static boolean isPlainContainer(View view) {
        if (!(view instanceof ViewGroup)) return false;
        if (view instanceof HorizontalScrollView) return false;
        // A card or panel with its own background moves as one piece; the page background
        // (a container that fills the whole page) stays still and its contents move.
        if (view.getBackground() != null && !fillsPage(view)) return false;
        String name = view.getClass().getName();
        return name.equals("android.widget.LinearLayout")
                || name.equals("android.widget.FrameLayout")
                || name.equals("android.widget.ScrollView")
                || name.equals("android.widget.RelativeLayout")
                || name.equals("androidx.core.widget.NestedScrollView")
                || name.equals("androidx.constraintlayout.widget.ConstraintLayout")
                || name.equals("com.mogomarket.app.PullRefreshLayout");
    }

    private static void enter(View part, Style style, int index, float density, long delay,
                              boolean row) {
        if (row) part.animate().cancel();
        float alpha = row ? 1f : part.getAlpha();
        float tx = row ? 0f : part.getTranslationX();
        float ty = row ? 0f : part.getTranslationY();
        float sx = row ? 1f : part.getScaleX();
        float sy = row ? 1f : part.getScaleY();
        float rx = row ? 0f : part.getRotationX();

        float fromX = 0, fromY = 0, fromScale = 1, fromRotation = 0;
        Interpolator interpolator = new DecelerateInterpolator(2f);
        switch (style) {
            case RISE: fromY = 56 * density; break;
            case DROP_RISE: fromY = (index == 0 ? -56 : 56) * density; break;
            case SLIDE_RIGHT: fromX = 80 * density; break;
            case SLIDE_LEFT: fromX = -80 * density; break;
            case ZOOM: fromScale = 0.86f; break;
            case FLIP:
                fromRotation = -38f;
                fromY = 28 * density;
                part.setCameraDistance(12000f * density);
                break;
            case BOUNCE:
                fromScale = 0.62f;
                interpolator = new OvershootInterpolator(1.5f);
                break;
        }

        part.setAlpha(0f);
        part.setTranslationX(tx + fromX);
        part.setTranslationY(ty + fromY);
        part.setScaleX(sx * fromScale);
        part.setScaleY(sy * fromScale);
        part.setRotationX(rx + fromRotation);
        if (row) ENTERING.put(part, Boolean.TRUE);
        part.animate()
                .alpha(alpha)
                .translationX(tx)
                .translationY(ty)
                .scaleX(sx)
                .scaleY(sy)
                .rotationX(rx)
                .setStartDelay(delay)
                .setDuration(PART_MS)
                .setInterpolator(interpolator)
                .withEndAction(() -> ENTERING.remove(part))
                .start();
    }

    // ---------------------------------------------------------------------------------------

    /**
     * The rows of a list come in one after the other, each the first time it shows. Rows arrive
     * when the data does (often a second after the page opens), so this works per row and not
     * per list: a row already shown is never animated again by a refresh, a re-sort or a scroll.
     */
    private static void arm(RecyclerView list, Style style, float density) {
        final long openedAt = android.os.SystemClock.uptimeMillis();
        // The list's own fade-in for new rows (120 ms) and cross-fade for changed rows would
        // take over the row's animation and cut it short, so during the entrance they step aside.
        if (list.getItemAnimator() instanceof DefaultItemAnimator) {
            list.setItemAnimator(new EntranceFriendlyAnimator(openedAt));
        }
        final java.util.BitSet shown = new java.util.BitSet();
        final long[] lastAttach = {0};
        final int[] wave = {0};
        list.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
            @Override
            public void onChildViewAttachedToWindow(@NonNull View row) {
                int position = list.getChildAdapterPosition(row);
                if (position == RecyclerView.NO_POSITION) return;
                long now = android.os.SystemClock.uptimeMillis();
                if (shown.get(position)) {
                    // Back after a refresh: it must not stay half faded in.
                    if (!ENTERING.containsKey(row)) rest(row);
                    return;
                }
                if (now - openedAt > ROW_WINDOW_MS) return;
                shown.set(position);
                if (now - lastAttach[0] > WAVE_GAP_MS) wave[0] = 0;
                lastAttach[0] = now;
                enter(row, style, wave[0], density, Math.min(wave[0], 10) * 60L, true);
                wave[0]++;
            }

            @Override
            public void onChildViewDetachedFromWindow(@NonNull View row) {}
        });
    }

    /** The default row animator, except that it leaves rows alone while a page is entering. */
    private static final class EntranceFriendlyAnimator extends DefaultItemAnimator {
        private final long openedAt;

        EntranceFriendlyAnimator(long openedAt) {
            this.openedAt = openedAt;
            setSupportsChangeAnimations(false);
        }

        @Override
        public boolean animateAdd(RecyclerView.ViewHolder holder) {
            if (android.os.SystemClock.uptimeMillis() - openedAt < ROW_WINDOW_MS) {
                dispatchAddFinished(holder);
                return false;
            }
            return super.animateAdd(holder);
        }
    }

    private static void rest(View row) {
        row.setAlpha(1f);
        row.setTranslationX(0f);
        row.setTranslationY(0f);
        row.setScaleX(1f);
        row.setScaleY(1f);
        row.setRotationX(0f);
    }
}
