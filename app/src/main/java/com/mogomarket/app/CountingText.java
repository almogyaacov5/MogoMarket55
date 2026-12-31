package com.mogomarket.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

import java.util.function.DoubleFunction;

/**
 * An amount that counts from the number on screen to the new one, green while it rises and red
 * while it falls, and then settles back to its own colour.
 */
final class CountingText {
    /** Settings key: false makes the amount change at once. */
    static final String KEY_ENABLED = "count_animation";
    private static final long DURATION_MS = 850;

    private final TextView view;
    private final int restingColor;
    /** What kind of amount is shown; a different kind is never counted from the old number. */
    private String kind;
    private double shown = Double.NaN;
    private double target = Double.NaN;
    private ValueAnimator animator;

    CountingText(TextView view) {
        this.view = view;
        restingColor = view.getCurrentTextColor();
    }

    static boolean enabled(Context context) {
        return context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    /** Text that is not a number ("…"). */
    void setText(String text) {
        stop();
        kind = null;
        shown = Double.NaN;
        target = Double.NaN;
        view.setText(text);
    }

    void show(String newKind, double value, DoubleFunction<String> format) {
        if (newKind.equals(kind) && value == target) return; // already there, or on its way
        boolean count = newKind.equals(kind) && !Double.isNaN(shown)
                && Math.abs(value - shown) >= 0.01
                // The phone's "remove animations" and the app's own motion switch count too.
                && ValueAnimator.areAnimatorsEnabled() && ScreenTransitions.enabled()
                && enabled(view.getContext()) && view.isShown();
        stop();
        kind = newKind;
        target = value;
        if (!count) {
            shown = value;
            view.setText(format.apply(value));
            return;
        }
        double from = shown;
        int tint = view.getContext().getColor(value > from ? R.color.gain : R.color.loss);
        ArgbEvaluator mix = new ArgbEvaluator();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(null); // the number and the colour ease on their own
        DecelerateInterpolator ease = new DecelerateInterpolator(2f);
        String[] last = {null};
        animator.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            shown = from + (value - from) * ease.getInterpolation(Math.min(1f, t / 0.75f));
            String text = format.apply(shown);
            // Laying the text out again is the expensive part, so only for a different one.
            if (!text.equals(last[0])) view.setText(last[0] = text);
            view.setTextColor(t < 0.7f ? tint
                    : (int) mix.evaluate((t - 0.7f) / 0.3f, tint, restingColor));
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator ended) {
                if (animator != ended) return; // replaced by a newer amount
                animator = null;
                shown = value;
                view.setText(format.apply(value));
                view.setTextColor(restingColor);
            }
        });
        animator.start();
    }

    /** Stops where it is; the next amount counts on from there. */
    void stop() {
        ValueAnimator running = animator;
        animator = null;
        if (running != null) running.cancel();
        view.setTextColor(restingColor);
    }
}
