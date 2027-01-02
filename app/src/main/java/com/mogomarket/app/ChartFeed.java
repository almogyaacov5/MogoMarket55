package com.mogomarket.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.TreeMap;

/** Reading price data for the chart: the last day, averages, and trading outside market hours. */
final class ChartFeed {
    static final int MA_DAYS = 150;

    private ChartFeed() { }

    static long dayOf(long millis, TimeZone zone) {
        return Math.floorDiv(millis + zone.getOffset(millis), 86_400_000L);
    }

    /** The exchange's own time zone, so a daily candle never carries the phone's date. */
    static TimeZone zone(JSONObject meta) {
        String name = meta == null ? "" : meta.optString("exchangeTimezoneName", "");
        return name.isEmpty() ? TimeZone.getDefault() : TimeZone.getTimeZone(name);
    }

    /**
     * Yahoo sometimes lists the newest day without prices, or not at all, while its quote already
     * has them. Returns that day as {time ms, open, high, low, close, volume}, or null when the
     * daily candles are complete.
     */
    static double[] missingDay(long lastBarMillis, double lastClose, JSONObject meta) {
        if (meta == null) return null;
        return missingDay(lastBarMillis, lastClose, zone(meta),
                meta.optLong("regularMarketTime", 0) * 1000L,
                meta.optDouble("regularMarketPrice", Double.NaN),
                meta.optDouble("regularMarketDayHigh", Double.NaN),
                meta.optDouble("regularMarketDayLow", Double.NaN),
                meta.optDouble("regularMarketVolume", 0));
    }

    static double[] missingDay(long lastBarMillis, double lastClose, TimeZone zone, long time,
                               double price, double high, double low, double volume) {
        if (time <= 0 || !(price > 0)
                || dayOf(time, zone) <= dayOf(lastBarMillis, zone)) return null;
        high = high > price ? high : price;
        low = low > 0 && low < price ? low : price;
        // The quote has no opening price: the day starts from yesterday's close, inside its range.
        double open = Math.max(low, Math.min(high, lastClose > 0 ? lastClose : price));
        return new double[]{time, open, high, low, price, Math.max(0, volume)};
    }

    /** The average of the last {@code days} daily closes, by day; empty with fewer days. */
    static TreeMap<Long, Float> average(List<Long> times, List<Float> closes, int days) {
        TreeMap<Long, Float> result = new TreeMap<>();
        double sum = 0;
        List<Float> used = new ArrayList<>();
        for (int i = 0; i < closes.size(); i++) {
            Float close = closes.get(i);
            if (close == null || !Float.isFinite(close) || close <= 0f) continue;
            used.add(close);
            sum += close;
            if (used.size() > days) sum -= used.get(used.size() - 1 - days);
            if (used.size() >= days) result.put(times.get(i), (float) (sum / days));
        }
        return result;
    }

    /** Prices before the opening bell or after the close, whichever came after the last candle. */
    static final class Extended {
        final boolean pre;
        final List<Float> prices;

        Extended(boolean pre, List<Float> prices) {
            this.pre = pre;
            this.prices = prices;
        }

        float last() { return prices.get(prices.size() - 1); }
    }

    /** From a one day answer with includePrePost=true; null during regular hours or without data. */
    static Extended extended(JSONObject item, long nowMillis) {
        JSONObject meta = item == null ? null : item.optJSONObject("meta");
        JSONObject period = meta == null ? null : meta.optJSONObject("currentTradingPeriod");
        JSONObject regular = period == null ? null : period.optJSONObject("regular");
        JSONArray times = item == null ? null : item.optJSONArray("timestamp");
        if (regular == null || times == null) return null;
        JSONObject pre = period.optJSONObject("pre"), post = period.optJSONObject("post");
        try {
            JSONArray closes = item.getJSONObject("indicators").getJSONArray("quote")
                    .getJSONObject(0).getJSONArray("close");
            int n = Math.min(times.length(), closes.length());
            long[] t = new long[n];
            double[] c = new double[n];
            for (int i = 0; i < n; i++) {
                t[i] = times.getLong(i);
                c[i] = closes.isNull(i) ? Double.NaN : closes.getDouble(i);
            }
            long open = regular.optLong("start"), close = regular.optLong("end");
            return extended(t, c, pre == null ? open - PRE_SECONDS : pre.optLong("start"),
                    open, close, post == null ? close + POST_SECONDS : post.optLong("end"),
                    nowMillis / 1000L);
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    /** All times in seconds; {@code open} and {@code close} are of the current session. */
    static Extended extended(long[] times, double[] closes, long open, long close, long now) {
        return extended(times, closes, open - PRE_SECONDS, open, close, close + POST_SECONDS, now);
    }

    private static final long PRE_SECONDS = 5 * 3600 + 1800, POST_SECONDS = 4 * 3600;

    /** Only while the pre-market or the after-hours session is running; null otherwise. */
    static Extended extended(long[] times, double[] closes, long preStart, long open, long close,
                             long postEnd, long now) {
        if (now >= open && now < close || now < preStart || now >= postEnd) return null;
        boolean pre = now < open;
        List<Float> prices = new ArrayList<>();
        for (int i = 0; i < times.length; i++) {
            boolean outside = pre ? times[i] >= preStart && times[i] < open
                    : times[i] >= close && times[i] < postEnd;
            if (outside && closes[i] > 0) prices.add((float) closes[i]);
        }
        return prices.isEmpty() ? null : new Extended(pre, prices);
    }

    /** At most {@code max} prices, always with the first and the last. */
    static List<Float> thin(List<Float> prices, int max) {
        if (prices.size() <= max) return prices;
        List<Float> out = new ArrayList<>();
        for (int i = 0; i < max; i++) {
            out.add(prices.get(Math.round(i * (prices.size() - 1f) / (max - 1))));
        }
        return out;
    }
}
