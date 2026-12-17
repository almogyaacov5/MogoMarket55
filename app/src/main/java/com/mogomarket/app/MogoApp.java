package com.mogomarket.app;

import android.app.Application;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Application class: sets up the app language before any screen is shown. */
public class MogoApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppLanguage.install(this);
        // The chosen light/dark mode is applied before any screen exists. Set only in
        // MainActivity, it was lost whenever the process restarted (the splash, login and a
        // restored screen followed the phone's theme for a moment, so a dark app turned light).
        SharedPreferences prefs = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE);
        AppCompatDelegate.setDefaultNightMode(
                prefs.getBoolean(MainActivity.KEY_THEME, true)
                        ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO);
    }
}
