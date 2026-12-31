package com.mogomarket.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Finds the splits and the quote currency of the open positions (Yahoo) and puts them on
 * {@link StockData}, where they stay in memory: the user's saved trade is never changed.
 */
final class PositionFactors {
    private static final String PREFS = "position_factors";
    private static final long FRESH_MS = 20L * 60 * 60 * 1000;
    private static final long DAY = 24L * 60 * 60;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .callTimeout(20, TimeUnit.SECONDS).build();

    private PositionFactors() {}

    /** What was found for one symbol bought on one day. */
    static final class Facts {
        double splits = 1;
        double closeAtPurchase = Double.NaN;
        String currency = "";
        long savedAt;

        String save() {
            return splits + ";" + closeAtPurchase + ";" + currency + ";" + savedAt;
        }

        static Facts read(String raw) {
            if (raw == null) return null;
            String[] p = raw.split(";", -1);
            if (p.length != 4) return null;
            try {
                Facts f = new Facts();
                f.splits = Double.parseDouble(p[0]);
                f.closeAtPurchase = Double.parseDouble(p[1]);
                f.currency = p[2];
                f.savedAt = Long.parseLong(p[3]);
                return f;
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    static void apply(StockData stock, Facts facts) {
        // A position already converted has post-split prices.
        stock.splitFactor = stock.buyPriceBeforeSplit != null ? 1
                : PositionMath.splitFactor(facts.splits, stock.buyPrice, facts.closeAtPurchase);
        stock.quoteCurrency = facts.currency;
    }

    private static boolean relevant(StockData stock) {
        return stock != null && stock.symbol != null && stock.buyPrice > 0
                && !CryptoHelper.isCryptoSymbol(stock.symbol)
                && YahooQuoteFallback.toYahooSymbol(stock.symbol) != null;
    }

    private static String key(StockData stock) {
        return stock.symbol.trim().toUpperCase(Locale.US) + "@" + stock.openedAt / (DAY * 1000);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Only what an earlier look-up found; no network. */
    static void applySaved(Context context, StockData stock) {
        if (!relevant(stock)) return;
        Facts saved = Facts.read(prefs(context).getString(key(stock), null));
        if (saved != null) apply(stock, saved);
    }

    /** Fills in what is known at once, and looks the rest up; {@code changed} runs on the main thread. */
    static void load(Context context, List<StockData> stocks, Runnable changed) {
        Context app = context.getApplicationContext();
        List<StockData> missing = new ArrayList<>();
        for (StockData stock : stocks) {
            if (!relevant(stock)) continue;
            Facts saved = Facts.read(prefs(app).getString(key(stock), null));
            if (saved != null) apply(stock, saved);
            if (saved == null || System.currentTimeMillis() - saved.savedAt > FRESH_MS) missing.add(stock);
        }
        if (missing.isEmpty()) return;
        Handler main = new Handler(Looper.getMainLooper());
        for (StockData stock : missing) {
            POOL.execute(() -> {
                Facts facts = look(stock);
                if (facts == null) return;
                prefs(app).edit().putString(key(stock), facts.save()).apply();
                main.post(() -> {
                    double before = stock.priceFactor();
                    apply(stock, facts);
                    if (before != stock.priceFactor()) changed.run();
                });
            });
        }
    }

    /** The same for a background job: returns when every position is done. */
    static void loadBlocking(Context context, List<StockData> stocks) {
        for (StockData stock : stocks) {
            if (!relevant(stock)) continue;
            Facts facts = Facts.read(prefs(context).getString(key(stock), null));
            if (facts == null || System.currentTimeMillis() - facts.savedAt > FRESH_MS) {
                Facts found = look(stock);
                if (found != null) {
                    facts = found;
                    prefs(context).edit().putString(key(stock), facts.save()).apply();
                }
            }
            if (facts != null) apply(stock, facts);
        }
    }

    private static Facts look(StockData stock) {
        long now = System.currentTimeMillis() / 1000;
        // Without a purchase date only the currency can be known.
        long from = stock.openedAt > 0 ? stock.openedAt / 1000 - 7 * DAY : now - 7 * DAY;
        String url = ApiConfig.YAHOO_CHART
                + ApiConfig.encode(YahooQuoteFallback.toYahooSymbol(stock.symbol))
                + "?period1=" + from + "&period2=" + now + "&interval=1d&events=split";
        try (Response response = CLIENT.newCall(new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0").build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) return null;
            JSONArray results = new JSONObject(response.body().string())
                    .getJSONObject("chart").optJSONArray("result");
            if (results == null || results.length() == 0) return null;
            JSONObject item = results.getJSONObject(0);
            Facts facts = new Facts();
            facts.savedAt = System.currentTimeMillis();
            JSONObject meta = item.optJSONObject("meta");
            facts.currency = meta == null ? "" : meta.optString("currency", "").replace(";", "");
            if (stock.openedAt <= 0) return facts;

            long openedSec = stock.openedAt / 1000;
            JSONArray times = item.optJSONArray("timestamp");
            JSONObject quote = item.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0);
            JSONArray closes = quote.optJSONArray("close");
            if (times != null && closes != null) {
                for (int i = 0; i < times.length(); i++) {
                    if (closes.isNull(i)) continue;
                    if (times.getLong(i) > openedSec + DAY && !Double.isNaN(facts.closeAtPurchase)) break;
                    facts.closeAtPurchase = closes.getDouble(i);
                }
            }
            JSONObject events = item.optJSONObject("events");
            JSONObject splits = events == null ? null : events.optJSONObject("splits");
            if (splits != null) {
                for (Iterator<String> it = splits.keys(); it.hasNext(); ) {
                    JSONObject split = splits.getJSONObject(it.next());
                    double parts = split.optDouble("numerator") / split.optDouble("denominator");
                    // The purchase day itself counts too: splitFactor() checks the price anyway.
                    if (split.optLong("date") >= openedSec - DAY && PositionMath.valid(parts)) {
                        facts.splits *= parts;
                    }
                }
            }
            return facts;
        } catch (Exception e) {
            return null; // offline or unknown symbol: tried again next time
        }
    }
}
