package com.mogomarket.app;

import android.content.Context;
import android.util.TypedValue;
import android.widget.TextView;

/** User-chosen size of the numbers on each portfolio item (Settings > Appearance). */
final class PortfolioNumberSize {
    static final String KEY = "portfolio_number_size";
    /** Smaller, Normal (what the app always used), Large, Largest. */
    static final float[] SCALES = {0.8f, 1f, 1.25f, 1.5f};
    static final int DEFAULT = 1;

    private PortfolioNumberSize() {}

    static int index(Context context) {
        int i = context.getApplicationContext()
                .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY, DEFAULT);
        return i >= 0 && i < SCALES.length ? i : DEFAULT;
    }

    static void setIndex(Context context, int index) {
        context.getApplicationContext()
                .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putInt(KEY, index).apply();
    }

    static float scale(Context context) {
        return SCALES[index(context)];
    }

    /**
     * Two cards a row fit the normal numbers; the two larger sizes need a card's full width. A
     * narrow window or a large system font takes one card a row, a tablet more.
     */
    static int columns(Context context) {
        return index(context) >= 2 ? Ui.columns(context, 340, 2) : Ui.columns(context, 170, 4);
    }

    /** Sets {@code view} to {@code baseSp} times the chosen scale. */
    static void apply(TextView view, float baseSp, float scale) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * scale);
    }

    /** The same, for a number whose width is set by the card: it shrinks rather than being cut. */
    static void applyFitted(TextView view, float baseSp, float scale) {
        Ui.fitText(view, baseSp * scale, 8f, view::getWidth);
    }
}
