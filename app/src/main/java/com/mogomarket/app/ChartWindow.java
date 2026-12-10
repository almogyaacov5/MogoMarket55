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

    /** The range to download for a chosen visible range. */
    static String historyRange(String range, boolean intraday) {
        switch (range) {
            case "1d": return intraday ? "5d" : "1mo";
            case "5d": return intraday ? "1mo" : "3mo";
            case "1mo": return intraday ? "3mo" : "1y";
            case "3mo": return intraday ? "max" : "1y";
            case "6mo": return intraday ? "max" : "2y";
            case "1y":
            case "2y": return intraday ? "max" : "5y";
            case "5y": return intraday ? "max" : "10y";
            default: return range;
        }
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
            default: return 0;
        }
        return firstAfter(timestamps, cutoff.getTimeInMillis());
    }

    private static int firstAfter(List<Long> timestamps, long cutoff) {
        for (int i = 0; i < timestamps.size(); i++) {
            if (timestamps.get(i) > cutoff) return i;
        }
        return 0;
    }
}
