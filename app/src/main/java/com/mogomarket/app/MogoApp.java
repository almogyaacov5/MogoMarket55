package com.mogomarket.app;

import android.app.Application;

/** Application class: sets up the app language before any screen is shown. */
public class MogoApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppLanguage.install(this);
    }
}
