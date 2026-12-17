package com.mogomarket.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Request;
import okhttp3.Response;

/**
 * The two extra numbers a portfolio card can show next to the ticker: the ATR (how far the price
 * usually travels in a day, from the last three months of daily candles) and the market cap.
 * Each number is looked up once every few hours and kept on the phone, so the cards fill in at
 * once. A number that cannot be found (crypto has no market cap) is simply left out.
 */
final class StockMetrics {

    static final class Info {
        final double atr;
        final double lastClose;
        final double marketCap;
        final long savedAt;

        Info(double atr, double lastClose, double marketCap, long savedAt) {
            this.atr = atr;
            this.lastClose = lastClose;
            this.marketCap = marketCap;
            this.savedAt = savedAt;
        }
    }

    interface Listener {
        /** Called on the main thread. */
        void onInfo(Info info);
    }

    /** What the cards show for ATR: off, dollars, percent of the price, or both. */
    static final int ATR_OFF = 0, ATR_DOLLARS = 1, ATR_PERCENT = 2, ATR_BOTH = 3;
    static final String PREFS_NAME = "card_info";
    static final String KEY_ATR = "atr_mode";
    static final String KEY_CAP = "cap_mode";
    /** Colour the ATR by how big it is next to the price (green, orange, red); off = plain. */
    static final String KEY_ATR_COLORS = "atr_colors";
    /** Size of the ATR and market cap text on the chart: index into {@link #TEXT_SIZES_SP}. */
    static final String KEY_SIZE = "card_text_size";
    static final int[] TEXT_SIZES_SP = {9, 11, 14, 16};
    static final int DEFAULT_SIZE = 1;
    static final int ATR_GREEN = 0xFF22C55E, ATR_ORANGE = 0xFFF59E0B, ATR_RED = 0xFFEF4444;

    private static final long FRESH_MS = 6 * 60 * 60 * 1000L;
    private static final long RETRY_MS = 10 * 60 * 1000L;
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Map<String, Info> MEMORY = new ConcurrentHashMap<>();
    private static final Map<String, Long> FAILED_AT = new ConcurrentHashMap<>();
    private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();

    private StockMetrics() {}

    static int atrMode(Context context) {
        return prefs(context).getInt(KEY_ATR, ATR_OFF);
    }

    /** 0 = hidden, 1 = shown. */
    static int capMode(Context context) {
        return prefs(context).getInt(KEY_CAP, 0);
    }

    static int sizeIndex(Context context) {
        int i = prefs(context).getInt(KEY_SIZE, DEFAULT_SIZE);
        return i >= 0 && i < TEXT_SIZES_SP.length ? i : DEFAULT_SIZE;
    }

    static int textSizeSp(Context context) {
        return TEXT_SIZES_SP[sizeIndex(context)];
    }

    static boolean atrColored(Context context) {
        return prefs(context).getBoolean(KEY_ATR_COLORS, true);
    }

    /** Green under 3% of the price, orange from 3% to 6%, red above 6%. */
    static int atrColor(double percentOfPrice) {
        if (percentOfPrice < 3.0) return ATR_GREEN;
        return percentOfPrice <= 6.0 ? ATR_ORANGE : ATR_RED;
    }

    static boolean anyShown(Context context) {
        return atrMode(context) != ATR_OFF || capMode(context) != 0;
    }

    /** What is known about the symbol, even if a little old; null when nothing is saved. */
    @Nullable
    static Info cached(Context context, String symbol) {
        Info info = MEMORY.get(symbol);
        if (info != null) return info;
        String raw = prefs(context).getString("v_" + symbol, null);
        if (raw == null) return null;
        try {
            String[] p = raw.split(";");
            info = new Info(Double.parseDouble(p[0]), Double.parseDouble(p[1]),
                    Double.parseDouble(p[2]), Long.parseLong(p[3]));
            MEMORY.put(symbol, info);
            return info;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static boolean isFresh(@Nullable Info info) {
        return info != null && System.currentTimeMillis() - info.savedAt < FRESH_MS;
    }

    /** Looks the numbers up (if they are old) and reports them on the main thread. */
    static void load(Context context, String symbol, Listener listener) {
        Context app = context.getApplicationContext();
        Info known = cached(app, symbol);
        if (isFresh(known)) return;
        Long failed = FAILED_AT.get(symbol);
        if (failed != null && System.currentTimeMillis() - failed < RETRY_MS) return;
        if (!LOADING.add(symbol)) return;
        EXECUTOR.execute(() -> {
            try {
                Info info = download(symbol);
                if (info == null) {
                    FAILED_AT.put(symbol, System.currentTimeMillis());
                    return;
                }
                MEMORY.put(symbol, info);
                prefs(app).edit().putString("v_" + symbol, info.atr + ";" + info.lastClose + ";"
                        + info.marketCap + ";" + info.savedAt).apply();
                new Handler(Looper.getMainLooper()).post(() -> listener.onInfo(info));
            } finally {
                LOADING.remove(symbol);
            }
        });
    }

    @Nullable
    private static Info download(String symbol) {
        double atr = Double.NaN;
        double lastClose = Double.NaN;
        String yahoo = PortfolioBetaFetcher.historySymbol(symbol);
        if (yahoo != null) {
            try {
                String url = ApiConfig.YAHOO_CHART + ApiConfig.encode(yahoo)
                        + "?range=3mo&interval=1d&includePrePost=false";
                Request request = new Request.Builder().url(url)
                        .header("User-Agent", "Mozilla/5.0").build();
                try (Response response = FinnhubProxy.client().newCall(request).execute()) {
                    if (response.isSuccessful() && response.body() != null) {
                        double[] result = parseAtr(response.body().string());
                        if (result != null) {
                            atr = result[0];
                            lastClose = result[1];
                        }
                    }
                }
            } catch (Exception e) {
                Log.w("StockMetrics", "No candles for " + symbol, e);
            }
        }
        double cap = Double.NaN;
        if (!symbol.contains(":") && FinnhubProxy.isAvailable()) {
            try {
                Request request = new Request.Builder()
                        .url(ApiConfig.FINNHUB_PROFILE + ApiConfig.encode(symbol)).build();
                try (Response response = FinnhubProxy.client().newCall(request).execute()) {
                    if (response.isSuccessful() && response.body() != null) {
                        // Finnhub reports the market cap in millions of dollars.
                        double millions = new JSONObject(response.body().string())
                                .optDouble("marketCapitalization", Double.NaN);
                        if (millions > 0) cap = millions * 1_000_000d;
                    }
                }
            } catch (Exception e) {
                Log.w("StockMetrics", "No market cap for " + symbol, e);
            }
        }
        if (Double.isNaN(atr) && Double.isNaN(cap)) return null;
        return new Info(atr, lastClose, cap, System.currentTimeMillis());
    }

    /** {ATR of 14 days in dollars, last close}, or null with too few candles. */
    @Nullable
    static double[] parseAtr(String json) throws Exception {
        JSONObject quote = new JSONObject(json).getJSONObject("chart").getJSONArray("result")
                .getJSONObject(0).getJSONObject("indicators").getJSONArray("quote")
                .getJSONObject(0);
        JSONArray highs = quote.getJSONArray("high");
        JSONArray lows = quote.getJSONArray("low");
        JSONArray closes = quote.getJSONArray("close");
        int n = Math.min(highs.length(), Math.min(lows.length(), closes.length()));
        float[] h = new float[n];
        float[] l = new float[n];
        float[] c = new float[n];
        int count = 0;
        for (int i = 0; i < n; i++) {
            double high = highs.optDouble(i, Double.NaN);
            double low = lows.optDouble(i, Double.NaN);
            double close = closes.optDouble(i, Double.NaN);
            if (Double.isNaN(high) || Double.isNaN(low) || Double.isNaN(close)) continue;
            h[count] = (float) high;
            l[count] = (float) low;
            c[count] = (float) close;
            count++;
        }
        if (count < 15) return null;
        float[] atr = Indicators.atr(java.util.Arrays.copyOf(h, count),
                java.util.Arrays.copyOf(l, count), java.util.Arrays.copyOf(c, count), 14);
        float last = atr[count - 1];
        if (Float.isNaN(last)) return null;
        return new double[]{last, c[count - 1]};
    }

    /** The lines for a card ("ATR $3.20 · 1.8%", "Market cap $2.9T"), or "" for nothing. */
    static CharSequence cardText(Context context, @Nullable Info info, double currentPrice) {
        if (info == null) return "";
        StringBuilder sb = new StringBuilder();
        int atrEnd = 0;
        int spanColor = 0;
        int atrMode = atrMode(context);
        if (atrMode != ATR_OFF && !Double.isNaN(info.atr)) {
            double price = currentPrice > 0 ? currentPrice : info.lastClose;
            String dollars = String.format(Locale.US, "$%.2f", info.atr);
            String percent = price > 0
                    ? String.format(Locale.US, "%.1f%%", info.atr / price * 100.0) : "";
            String value;
            if (price > 0 && atrColored(context)) spanColor = atrColor(info.atr / price * 100.0);
            if (atrMode == ATR_DOLLARS || percent.isEmpty()) value = dollars;
            else if (atrMode == ATR_PERCENT) value = percent;
            else value = dollars + " \u00B7 " + percent;
            sb.append("ATR \u200E").append(value).append("\u200E");
        }
        atrEnd = sb.length();
        if (capMode(context) != 0 && info.marketCap > 0) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(AppLanguage.tr("Market cap")).append(" \u200E")
                    .append(formatCap(info.marketCap)).append("\u200E");
        }
        android.text.SpannableString text = new android.text.SpannableString(sb.toString());
        if (spanColor != 0) {
            text.setSpan(new android.text.style.ForegroundColorSpan(spanColor), 0, atrEnd,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text;
    }

    static String formatCap(double cap) {
        if (cap >= 1e12) return String.format(Locale.US, "$%.2fT", cap / 1e12);
        if (cap >= 1e9) return String.format(Locale.US, "$%.1fB", cap / 1e9);
        return String.format(Locale.US, "$%.0fM", cap / 1e6);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
