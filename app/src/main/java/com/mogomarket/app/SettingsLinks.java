package com.mogomarket.app;

import android.app.Activity;
import android.view.View;

/**
 * Links into the Settings screen and into the chart's own menus: the tips' "Show me", the
 * shortcuts on the chart and the portfolio, and the settings search all go through here.
 * The screen that is asked to act takes the pending request once it is on screen.
 */
final class SettingsLinks {
    /** Key of the setting or section Settings should open and flash. */
    static String pendingFocus;
    /** "menu" opens the chart's options, "draw" the drawing tools. */
    static String pendingChart;
    /** Set while the screen is showing, so a request made on it acts at once. */
    static Runnable settingsListener;
    static Runnable chartListener;

    private static java.lang.ref.WeakReference<View> shown = new java.lang.ref.WeakReference<>(null);

    private SettingsLinks() {}

    /** The row Settings last opened for somebody who asked for it. */
    static void setShownSetting(View row) {
        shown = new java.lang.ref.WeakReference<>(row);
    }

    static View shownSetting() {
        return shown.get();
    }

    static void openSettings(Activity activity, String key) {
        pendingFocus = key;
        if (settingsListener != null) {
            settingsListener.run();
            return;
        }
        click(activity, R.id.nav_settings_button);
    }

    static void openChartAction(Activity activity, String action) {
        pendingChart = action;
        if (chartListener != null) {
            chartListener.run();
            return;
        }
        click(activity, R.id.nav_chart_button);
    }

    static String takeFocus() {
        String key = pendingFocus;
        pendingFocus = null;
        return key;
    }

    static String takeChartAction() {
        String action = pendingChart;
        pendingChart = null;
        return action;
    }

    private static void click(Activity activity, int id) {
        if (activity == null) return;
        View button = activity.findViewById(id);
        if (button != null) button.performClick();
    }
}
