package com.mogomarket.app;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Market breadth: how many of the S&P 500 stocks are up, down and unchanged today. Each stock is
 * compared with its own previous close (Yahoo, a few requests of many symbols each).
 */
final class MarketBreadth {
    /** Settings key: false hides it. */
    static final String KEY_ENABLED = "sp500_breadth";
    private static final String YAHOO_SPARK =
            "https://query1.finance.yahoo.com/v8/finance/spark?range=1d&interval=1d&symbols=";
    private static final int PER_REQUEST = 20;
    private static final long FRESH_MS = 3 * 60 * 1000;
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .callTimeout(20, TimeUnit.SECONDS).build();
    private static volatile Result last;

    private MarketBreadth() {}

    static final class Result {
        int up;
        int down;
        int same;
        /** Stocks in the index list, with or without a price. */
        int total;
        long updatedAt;

        int priced() {
            return up + down + same;
        }

        void count(double price, double previousClose) {
            if (!PositionMath.valid(price) || !PositionMath.valid(previousClose)) return;
            // Prices are quoted in cents: less than half a cent is rounding, not a move.
            if (Math.abs(price - previousClose) < 0.005) same++;
            else if (price > previousClose) up++;
            else down++;
        }

        /** Fewer than half the stocks would not describe the market. */
        boolean usable() {
            return priced() * 2 >= total && total > 0;
        }
    }

    /** Whole percents that always add up to 100 (largest remainder). */
    static int[] percents(int... counts) {
        int sum = 0;
        for (int c : counts) sum += c;
        int[] out = new int[counts.length];
        if (sum == 0) return out;
        double[] rest = new double[counts.length];
        int given = 0;
        for (int i = 0; i < counts.length; i++) {
            double exact = counts[i] * 100.0 / sum;
            out[i] = (int) Math.floor(exact);
            rest[i] = exact - out[i];
            given += out[i];
        }
        for (; given < 100; given++) {
            int best = 0;
            for (int i = 1; i < rest.length; i++) if (rest[i] > rest[best]) best = i;
            out[best]++;
            rest[best] = -1;
        }
        return out;
    }

    static boolean enabled(Context context) {
        return context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    interface Callback {
        /** On the main thread; null when it could not be loaded. */
        void onBreadth(Result result);
    }

    static void load(Callback callback) {
        Result known = last;
        if (known != null && System.currentTimeMillis() - known.updatedAt < FRESH_MS) {
            callback.onBreadth(known);
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Result result = fetch();
            if (result.usable()) last = result;
            main.post(() -> callback.onBreadth(result.usable() ? result : null));
        }, "sp500-breadth").start();
    }

    private static Result fetch() {
        List<String> symbols = new ArrayList<>();
        for (String ticker : Sp500Sectors.tickers()) symbols.add(ticker.replace('.', '-'));
        Result result = new Result();
        result.total = symbols.size();
        ExecutorService pool = Executors.newFixedThreadPool(5);
        List<Future<?>> parts = new ArrayList<>();
        for (int i = 0; i < symbols.size(); i += PER_REQUEST) {
            String chunk = String.join(",", symbols.subList(i, Math.min(symbols.size(), i + PER_REQUEST)));
            parts.add(pool.submit(() -> {
                try (Response r = CLIENT.newCall(new Request.Builder()
                        .url(YAHOO_SPARK + ApiConfig.encode(chunk))
                        .header("User-Agent", "Mozilla/5.0").build()).execute()) {
                    if (!r.isSuccessful() || r.body() == null) return;
                    JSONObject body = new JSONObject(r.body().string());
                    synchronized (result) {
                        read(body, result);
                    }
                } catch (Exception ignored) {
                    // These stocks are counted as "no price".
                }
            }));
        }
        for (Future<?> part : parts) {
            try {
                part.get(40, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // The same.
            }
        }
        pool.shutdownNow();
        result.updatedAt = System.currentTimeMillis();
        return result;
    }

    private static void read(JSONObject body, Result result) {
        for (Iterator<String> it = body.keys(); it.hasNext(); ) {
            JSONObject stock = body.optJSONObject(it.next());
            JSONArray closes = stock == null ? null : stock.optJSONArray("close");
            if (closes == null) continue;
            double price = Double.NaN;
            for (int i = closes.length() - 1; i >= 0 && Double.isNaN(price); i--) {
                if (!closes.isNull(i)) price = closes.optDouble(i, Double.NaN);
            }
            double previous = stock.isNull("previousClose") ? Double.NaN
                    : stock.optDouble("previousClose", Double.NaN);
            if (Double.isNaN(previous)) previous = stock.optDouble("chartPreviousClose", Double.NaN);
            result.count(price, previous);
        }
    }

    // ---------------------------------------------------------------------------------------

    /** Fills {@code box} with the numbers, a bar and the time, and loads them. */
    static void showIn(LinearLayout box) {
        Context context = box.getContext();
        TextView title = line(context, "S&P 500 stocks today", 14, R.color.text_primary);
        title.setTypeface(null, Typeface.BOLD);
        box.addView(title);
        TextView waiting = line(context, "Loading...", 13, R.color.text_secondary);
        box.addView(waiting);
        load(result -> {
            if (!box.isAttachedToWindow()) return;
            if (result == null) {
                waiting.setText(AppLanguage.tr("The number of rising and falling stocks is not available right now."));
                return;
            }
            box.removeView(waiting);
            int[] percent = percents(result.up, result.down, result.same);
            LinearLayout bar = new LinearLayout(context);
            int[] counts = {result.up, result.same, result.down};
            int[] colors = {R.color.gain, R.color.text_secondary, R.color.loss};
            for (int i = 0; i < 3; i++) {
                View part = new View(context);
                part.setBackgroundColor(context.getColor(colors[i]));
                bar.addView(part, new LinearLayout.LayoutParams(0, Ui.dp(context, 8), counts[i]));
            }
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 8));
            barParams.setMargins(0, Ui.dp(context, 6), 0, Ui.dp(context, 6));
            box.addView(bar, barParams);
            box.addView(count(context, "Up: %d stocks (%d%%)", result.up, percent[0], R.color.gain));
            box.addView(count(context, "Down: %d stocks (%d%%)", result.down, percent[1], R.color.loss));
            box.addView(count(context, "Unchanged: %d stocks (%d%%)", result.same, percent[2],
                    R.color.text_secondary));
            String time = new java.text.SimpleDateFormat("d/M HH:mm", Locale.US)
                    .format(new Date(result.updatedAt));
            box.addView(line(context, String.format(Locale.US, "Updated %s, %d of %d stocks",
                    time, result.priced(), result.total), 12, R.color.text_secondary));
        });
    }

    private static TextView count(Context context, String format, int stocks, int percent, int color) {
        return line(context, String.format(Locale.US, format, stocks, percent), 15, color);
    }

    private static TextView line(Context context, String text, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(AppLanguage.tr(text));
        view.setTextSize(sp);
        view.setTextColor(context.getColor(color));
        view.setGravity(AppLanguage.isHebrew() ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        view.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return view;
    }
}
