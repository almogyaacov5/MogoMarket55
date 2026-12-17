package com.mogomarket.app;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.LayoutAnimationController;
import android.view.animation.OvershootInterpolator;
import android.view.animation.ScaleAnimation;
import android.view.animation.TranslateAnimation;
import android.widget.HorizontalScrollView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.navigation.fragment.NavHostFragment;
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
            enter(parts.get(i), style, i, density, i * step);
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

    private static boolean isPlainContainer(View view) {
        if (!(view instanceof ViewGroup)) return false;
        if (view instanceof HorizontalScrollView) return false;
        if (view.getBackground() != null) return false;
        String name = view.getClass().getName();
        return name.equals("android.widget.LinearLayout")
                || name.equals("android.widget.FrameLayout")
                || name.equals("android.widget.ScrollView")
                || name.equals("android.widget.RelativeLayout")
                || name.equals("androidx.core.widget.NestedScrollView")
                || name.equals("androidx.constraintlayout.widget.ConstraintLayout")
                || name.equals("com.mogomarket.app.PullRefreshLayout");
    }

    private static void enter(View part, Style style, int index, float density, long delay) {
        float alpha = part.getAlpha();
        float tx = part.getTranslationX();
        float ty = part.getTranslationY();
        float sx = part.getScaleX();
        float sy = part.getScaleY();
        float rx = part.getRotationX();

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
                .start();
    }

    // ---------------------------------------------------------------------------------------

    /** The rows of a list come in one after the other when the first of them appears. */
    private static void arm(RecyclerView list, Style style, float density) {
        list.setLayoutAnimation(new LayoutAnimationController(rowAnimation(style, density), 0.16f));
        armWhenFilled(list, 12);
    }

    private static void armWhenFilled(RecyclerView list, int triesLeft) {
        RecyclerView.Adapter<?> adapter = list.getAdapter();
        if (adapter == null) {
            if (triesLeft > 0) list.postDelayed(() -> armWhenFilled(list, triesLeft - 1), 150);
            return;
        }
        if (adapter.getItemCount() > 0) {
            list.scheduleLayoutAnimation();
            return;
        }
        adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            private void filled() {
                if (adapter.getItemCount() == 0) return;
                adapter.unregisterAdapterDataObserver(this);
                list.scheduleLayoutAnimation();
            }

            @Override public void onChanged() { filled(); }
            @Override public void onItemRangeInserted(int positionStart, int itemCount) { filled(); }
        });
    }

    private static Animation rowAnimation(Style style, float density) {
        AnimationSet set = new AnimationSet(true);
        set.setInterpolator(new DecelerateInterpolator(2f));
        set.setDuration(PART_MS - 60);
        set.addAnimation(new AlphaAnimation(0f, 1f));
        switch (style) {
            case SLIDE_RIGHT:
                set.addAnimation(new TranslateAnimation(80 * density, 0, 0, 0));
                break;
            case SLIDE_LEFT:
                set.addAnimation(new TranslateAnimation(-80 * density, 0, 0, 0));
                break;
            case ZOOM:
            case BOUNCE:
                set.addAnimation(new ScaleAnimation(0.8f, 1f, 0.8f, 1f,
                        Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
                break;
            case FLIP:
                set.addAnimation(new TranslateAnimation(0, 0, 36 * density, 0));
                set.addAnimation(new ScaleAnimation(0.92f, 1f, 0.92f, 1f,
                        Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0f));
                break;
            default:
                set.addAnimation(new TranslateAnimation(0, 0, 56 * density, 0));
        }
        return set;
    }
}
