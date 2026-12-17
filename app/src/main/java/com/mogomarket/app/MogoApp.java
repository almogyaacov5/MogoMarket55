package com.mogomarket.app;

import android.app.Activity;
import android.app.Application;
import android.os.Build;
import android.os.Bundle;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Application class: sets up the app language before any screen is shown. */
public class MogoApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppLanguage.install(this);
        ScreenTransitions.load(this);
        SettingsSync.install(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle state) {
                if (!ScreenTransitions.enabled()) noTransition(activity, true);
            }

            @Override public void onActivityPaused(Activity activity) {
                if (!ScreenTransitions.enabled() && activity.isFinishing()) noTransition(activity, false);
            }

            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityResumed(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
        // The chosen light/dark mode is applied before any screen exists. Set only in
        // MainActivity, it was lost whenever the process restarted (the splash, login and a
        // restored screen followed the phone's theme for a moment, so a dark app turned light).
        SharedPreferences prefs = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE);
        AppCompatDelegate.setDefaultNightMode(
                prefs.getBoolean(MainActivity.KEY_THEME, true)
                        ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO);
    }

    /** Opens or closes a screen without the window animation (the user turned transitions off). */
    @SuppressWarnings("deprecation")
    private static void noTransition(Activity activity, boolean opening) {
        if (Build.VERSION.SDK_INT >= 34) {
            activity.overrideActivityTransition(opening
                    ? Activity.OVERRIDE_TRANSITION_OPEN : Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0);
        } else {
            activity.overridePendingTransition(0, 0);
        }
    }
}
