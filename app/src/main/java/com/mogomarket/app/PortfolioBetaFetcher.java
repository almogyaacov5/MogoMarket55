package com.mogomarket.app;

import android.util.Log;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * The portfolio's beta against the S&amp;P 500 (SPY), from a year of daily closes. Cash counts as
 * beta 0. When any holding lacks enough history the result is "unavailable", never a guess.
 */
public class PortfolioBetaFetcher {

    public interface Callback {
        /** May be called on a background thread. beta is null when it cannot be calculated. */
        void onFetched(Double beta, String error);
    }

    private static final String BENCHMARK = "SPY";
    private static final int MIN_DAILY_RETURNS = 20;
    private static final long CACHE_MS = 6 * 60 * 60 * 1000L;
    private static final long FAILURE_CACHE_MS = 5 * 60 * 1000L;

    private static final class History {
        final Map<Long, Double> closes;
        final long loadedAt = System.currentTimeMillis();

        History(Map<Long, Double> closes) {
            this.closes = closes;
        }

        boolean isUsable() {
            long age = System.currentTimeMillis() - loadedAt;
            return age < (closes.isEmpty() ? FAILURE_CACHE_MS : CACHE_MS);
        }
    }

    // One thread, so the cache needs no locking and a symbol is never downloaded twice at once.
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Map<String, History> CACHE = new HashMap<>();
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    /**
     * The weighted beta of the holdings (symbol to value) against histories.get("SPY"), or null
     * if the benchmark or any holding with a positive weight has too little shared history.
     */
    @Nullable
    public static Double calculateBeta(Map<String, Map<Long, Double>> histories,
                                       Map<String, Double> weights) {
        if (histories == null || weights == null) return null;
        Map<Long, Double> benchmark = histories.get(BENCHMARK);
        if (benchmark == null) return null;

        double weightedBeta = 0;
        double totalWeight = 0;
        for (Map.Entry<String, Double> entry : weights.entrySet()) {
            double weight = entry.getValue();
            if (weight <= 0) continue;
            Double beta = betaForSeries(histories.get(entry.getKey()), benchmark);
            if (beta == null) return null;
            weightedBeta += weight * beta;
            totalWeight += weight;
        }
        return totalWeight > 0 ? weightedBeta / totalWeight : null;
    }

    @Nullable
    private static Double betaForSeries(@Nullable Map<Long, Double> stock,
                                        Map<Long, Double> benchmark) {
        if (stock == null) return null;
        List<Long> days = new ArrayList<>(benchmark.keySet());
        Collections.sort(days);

        List<double[]> returns = new ArrayList<>();
        for (int i = 1; i < days.size(); i++) {
            Long previous = days.get(i - 1);
            Long current = days.get(i);
            if (!stock.containsKey(previous) || !stock.containsKey(current)) continue;
            double benchmarkBefore = benchmark.get(previous);
            double stockBefore = stock.get(previous);
            if (benchmarkBefore <= 0 || stockBefore <= 0) continue;
            returns.add(new double[]{stock.get(current) / stockBefore - 1,
                    benchmark.get(current) / benchmarkBefore - 1});
        }
        if (returns.size() < MIN_DAILY_RETURNS) return null;

        double meanStock = 0;
        double meanBenchmark = 0;
        for (double[] r : returns) {
            meanStock += r[0] / returns.size();
            meanBenchmark += r[1] / returns.size();
        }
        double covariance = 0;
        double variance = 0;
        for (double[] r : returns) {
            covariance += (r[0] - meanStock) * (r[1] - meanBenchmark);
            variance += (r[1] - meanBenchmark) * (r[1] - meanBenchmark);
        }
        return variance > 0 ? covariance / variance : null;
    }

    public static void fetch(List<StockData> positions, double cash, Callback callback) {
        if (callback == null) return;
        // Read the positions now: the caller's objects keep changing while we download.
        Map<String, Double> values = new LinkedHashMap<>();
        boolean missingSymbol = false;
        double invested = 0;
        for (StockData stock : positions) {
            if (stock == null || stock.buyPrice <= 0 || stock.tradeAmount <= 0) continue;
            double price = stock.currentPrice > 0 ? stock.currentPrice : stock.buyPrice;
            double value = stock.tradeAmount * price / stock.buyPrice;
            String symbol = historySymbol(stock.symbol);
            if (symbol == null) {
                missingSymbol = true;
                continue;
            }
            values.merge(symbol, value, Double::sum);
            invested += value;
        }
        if (missingSymbol || values.isEmpty()) {
            callback.onFetched(null, "No price history");
            return;
        }
        double investedShare = invested / (invested + Math.max(0, cash));

        EXECUTOR.execute(() -> {
            Map<String, Map<Long, Double>> histories = new HashMap<>();
            histories.put(BENCHMARK, history(BENCHMARK));
            for (String symbol : values.keySet()) histories.put(symbol, history(symbol));
            Double beta = calculateBeta(histories, values);
            if (beta == null) {
                callback.onFetched(null, "Not enough price history");
            } else {
                callback.onFetched(beta * investedShare, null);
            }
        });
    }

    /** The Yahoo symbol to read history from, or null when there is none. */
    @Nullable
    static String historySymbol(@Nullable String symbol) {
        if (symbol == null) return null;
        String s = symbol.trim().toUpperCase(Locale.US);
        if (s.startsWith("BINANCE:") && s.endsWith("USDT")) {
            return s.substring("BINANCE:".length(), s.length() - 4) + "-USD";
        }
        if (s.equals("SPX") || s.equals("^SPX") || s.equals("GSPC")) return "^GSPC";
        return YahooQuoteFallback.toYahooSymbol(s);
    }

    private static Map<Long, Double> history(String symbol) {
        History cached = CACHE.get(symbol);
        if (cached != null && cached.isUsable()) return cached.closes;
        Map<Long, Double> closes = new HashMap<>();
        try {
            String url = ApiConfig.YAHOO_CHART
                    + URLEncoder.encode(symbol, StandardCharsets.UTF_8)
                    + "?range=1y&interval=1d&includePrePost=false";
            Request request = new Request.Builder().url(url)
                    .header("User-Agent", "Mozilla/5.0").build();
            try (Response response = CLIENT.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    closes = parseCloses(response.body().string());
                }
            }
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w("PortfolioBetaFetcher", "No history for " + symbol, e);
        }
        CACHE.put(symbol, new History(closes));
        return closes;
    }

    /** Day number (in the exchange's time zone) to that day's adjusted close. */
    private static Map<Long, Double> parseCloses(String json) throws JSONException {
        JSONObject item = new JSONObject(json).getJSONObject("chart")
                .getJSONArray("result").getJSONObject(0);
        long offset = item.getJSONObject("meta").optLong("gmtoffset", 0);
        JSONArray times = item.getJSONArray("timestamp");
        JSONObject indicators = item.getJSONObject("indicators");
        JSONArray adjusted = indicators.optJSONArray("adjclose");
        JSONArray closes = adjusted != null
                ? adjusted.getJSONObject(0).getJSONArray("adjclose")
                : indicators.getJSONArray("quote").getJSONObject(0).getJSONArray("close");
        Map<Long, Double> out = new HashMap<>();
        for (int i = 0; i < Math.min(times.length(), closes.length()); i++) {
            double close = closes.optDouble(i, Double.NaN);
            if (close > 0) out.put(Math.floorDiv(times.getLong(i) + offset, 86400L), close);
        }
        return out;
    }
}
