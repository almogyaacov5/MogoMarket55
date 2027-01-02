package com.mogomarket.app;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * Which part of the loaded history the chart opens on. More history than the chosen range is
 * loaded, so swiping sideways has older candles to scroll back to.
 */
final class ChartWindow {
    private static final long DAY_MS = 24L * 60 * 60 * 1000;

    private ChartWindow() {}

    /** Most candles kept on screen data for any range other than MAX. */
    static final int MAX_CANDLES = 6000;

    /**
     * Identifies what the chart is showing: when it changes, the chart zooms to the chosen range
     * again. The range has to be part of it, since every range downloads the same candles.
     */
    static String viewKey(String symbol, boolean candles, String range, int candleMinutes,
                          List<Long> timestamps) {
        int n = timestamps.size();
        return symbol + "|" + candles + "|" + range + "|" + candleMinutes + "|" + n + "|"
                + (n == 0 ? 0 : timestamps.get(0)) + "|" + (n == 0 ? 0 : timestamps.get(n - 1));
    }

    /**
     * The Yahoo range to download, whatever range is shown: all of daily and weekly history, and
     * for intraday candles the longest history Yahoo keeps.
     *
     * @param baseMinutes size of the downloaded intraday bar, or 0 for daily and weekly bars
     */
    static String historyRange(int baseMinutes) {
        if (baseMinutes <= 0) return "max";
        if (baseMinutes == 1) return "7d";
        return baseMinutes >= 60 ? "730d" : "60d";
    }

    /**
     * Index of the first candle that belongs to the chosen range.
     *
     * @param roundTheClock true for markets that never close (crypto), where "1d" means the last
     *                      24 hours rather than the last trading day
     */
    static int startIndex(List<Long> timestamps, String range, boolean roundTheClock) {
        int n = timestamps.size();
        if (n == 0) return 0;
        long last = timestamps.get(n - 1);
        if ("1d".equals(range) || "5d".equals(range)) {
            // Weekly candles: counting days would take five weeks for "5d".
            if (n >= 3 && timestamps.get(n - 2) - timestamps.get(n - 3) >= 6 * DAY_MS) {
                return firstAfter(timestamps, last - 7 * DAY_MS);
            }
            int days = "1d".equals(range) ? 1 : 5;
            if (roundTheClock) {
                return firstAfter(timestamps, last - ("1d".equals(range) ? 1 : 7) * DAY_MS);
            }
            int seen = 0;
            long previousDay = Long.MIN_VALUE;
            for (int i = n - 1; i >= 0; i--) {
                long day = timestamps.get(i) / DAY_MS;
                if (day != previousDay) {
                    if (seen == days) return i + 1;
                    seen++;
                    previousDay = day;
                }
            }
            return 0;
        }
        Calendar cutoff = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cutoff.setTimeInMillis(last);
        switch (range) {
            case "1mo": cutoff.add(Calendar.MONTH, -1); break;
            case "3mo": cutoff.add(Calendar.MONTH, -3); break;
            case "6mo": cutoff.add(Calendar.MONTH, -6); break;
            case "1y": cutoff.add(Calendar.YEAR, -1); break;
            case "2y": cutoff.add(Calendar.YEAR, -2); break;
            case "5y": cutoff.add(Calendar.YEAR, -5); break;
            case "mtd":
            case "ytd":
                // From the first candle of this month or year, in the year of the last candle.
                if ("ytd".equals(range)) cutoff.set(Calendar.MONTH, Calendar.JANUARY);
                cutoff.set(Calendar.DAY_OF_MONTH, 1);
                cutoff.set(Calendar.HOUR_OF_DAY, 0);
                cutoff.set(Calendar.MINUTE, 0);
                cutoff.set(Calendar.SECOND, 0);
                cutoff.set(Calendar.MILLISECOND, 0);
                cutoff.add(Calendar.MILLISECOND, -1);
                break;
            default: return 0;
        }
        return firstAfter(timestamps, cutoff.getTimeInMillis());
    }

    /** Index of the first candle of the last day that has candles. */
    static int lastDayStart(List<Long> timestamps) {
        int i = timestamps.size() - 1;
        if (i < 0) return 0;
        long day = timestamps.get(i) / DAY_MS;
        while (i > 0 && timestamps.get(i - 1) / DAY_MS == day) i--;
        return i;
    }

    /**
     * The price the change over the visible range is measured from: the close just before the
     * range, or the first open when the range reaches back to the first candle.
     *
     * @param previousClose yesterday's close, which is what a one day range starts from
     */
    static float rangeBase(List<Long> timestamps, List<Float> closes, float firstOpen,
                           String range, boolean roundTheClock, float previousClose) {
        if ("1d".equals(range) && !roundTheClock && previousClose > 0) return previousClose;
        int start = startIndex(timestamps, range, roundTheClock);
        return start > 0 ? closes.get(start - 1) : firstOpen;
    }

    private static int firstAfter(List<Long> timestamps, long cutoff) {
        for (int i = 0; i < timestamps.size(); i++) {
            if (timestamps.get(i) > cutoff) return i;
        }
        return 0;
    }
}
