package com.mogomarket.app;

import android.content.Context;

import androidx.navigation.NavOptions;

/** The movement between screens, so a screen fades in instead of popping in. */
final class ScreenTransitions {

    /** Settings key: false turns off every transition and entrance animation. */
    static final String KEY_ENABLED = "screen_motion";

    private static volatile boolean enabled = true;

    private ScreenTransitions() {}

    /** Reads the user's choice; called once when the app starts. */
    static void load(Context context) {
        enabled = context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    static void setEnabled(Context context, boolean on) {
        enabled = on;
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, on).apply();
    }

    static boolean enabled() {
        return enabled;
    }

    /** A screen opened from another screen; going back reverses it. */
    static NavOptions forward() {
        if (!enabled) return new NavOptions.Builder().build();
        return new NavOptions.Builder()
                .setEnterAnim(R.anim.screen_enter)
                .setExitAnim(0)
                // The screen underneath stays still and is revealed as the top one fades away.
                .setPopEnterAnim(0)
                .setPopExitAnim(R.anim.screen_pop_exit)
                .build();
    }

    /** Applies the fade to NavOptions that already carry the dock's settings. */
    static NavOptions.Builder tab(NavOptions.Builder builder) {
        if (!enabled) return builder;
        // Only the new screen fades in (over the same dark background). Fading the old one out
        // as well exposed the background and looked like a flicker.
        return builder.setEnterAnim(R.anim.nav_fade_in)
                .setExitAnim(0)
                .setPopEnterAnim(R.anim.nav_fade_in)
                .setPopExitAnim(0);
    }
}
