package com.mogomarket.app;

import android.view.View;

/** One thing the settings search can find: a row on the Settings screen or a chart menu item. */
final class SettingsEntry {
    final String key;
    final String title;
    /** Where it lives, in English: "Display & design > Chart". */
    final String where;
    /** Extra words, English and Hebrew, that should find it. */
    final String keywords;
    /** The row to scroll to and flash; null when {@link #action} does the job. */
    final View target;
    final Runnable action;

    SettingsEntry(String key, String title, String where, String keywords,
                  View target, Runnable action) {
        this.key = key;
        this.title = title;
        this.where = where;
        this.keywords = keywords == null ? "" : keywords;
        this.target = target;
        this.action = action;
    }
}
