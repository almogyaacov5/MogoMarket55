package com.mogomarket.app;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.Calendar;

/**
 * The last quote of each symbol, so the portfolio can show a price at once while a new one loads.
 * Only a quote from today and from the last 12 hours is returned: an older daily change would be
 * misleading.
 */
final class QuoteCache {

    /** A quote this recent is not requested again (unless the user pulls to refresh). */
    static final long FRESH_MS = 30 * 1000L;
    private static final long MAX_AGE_MS = 12 * 60 * 60 * 1000L;
    private static final String PREFS = "quote_cache";

    static final class Entry {
        final float price;
        final float dailyChangePercent;
        final long savedAt;

        Entry(float price, float dailyChangePercent, long savedAt) {
            this.price = price;
            this.dailyChangePercent = dailyChangePercent;
            this.savedAt = savedAt;
        }
    }

    private QuoteCache() {}

    static void put(Context context, String symbol, float price, float dailyChangePercent) {
        if (symbol == null || !(price > 0) || !Float.isFinite(dailyChangePercent)) return;
        prefs(context).edit()
                .putString(symbol, price + ";" + dailyChangePercent + ";" + System.currentTimeMillis())
                .apply();
    }

    @Nullable
    static Entry get(Context context, String symbol) {
        String raw = prefs(context).getString(symbol, null);
        if (raw == null) return null;
        try {
            String[] parts = raw.split(";");
            long savedAt = Long.parseLong(parts[2]);
            long age = System.currentTimeMillis() - savedAt;
            if (age < 0 || age > MAX_AGE_MS || !isToday(savedAt)) return null;
            return new Entry(Float.parseFloat(parts[0]), Float.parseFloat(parts[1]), savedAt);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean isToday(long time) {
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(time);
        Calendar now = Calendar.getInstance();
        return then.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                && then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
