package com.mogomarket.app;

import androidx.navigation.NavOptions;

/** The movement between screens, so a screen fades in instead of popping in. */
final class ScreenTransitions {

    private ScreenTransitions() {}

    /** A screen opened from another screen; going back reverses it. */
    static NavOptions forward() {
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
        // Only the new screen fades in (over the same dark background). Fading the old one out
        // as well exposed the background and looked like a flicker.
        return builder.setEnterAnim(R.anim.nav_fade_in)
                .setExitAnim(0)
                .setPopEnterAnim(R.anim.nav_fade_in)
                .setPopExitAnim(0);
    }
}
