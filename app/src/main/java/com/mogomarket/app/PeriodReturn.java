package com.mogomarket.app;

import java.util.Calendar;
import java.util.List;

/**
 * Return of the portfolio over a period the user picks (a month, three months, N days).
 *
 * It is an estimate built from what the app stores:
 * <ul>
 *   <li>open positions: value now against their value at the start of the period (or against
 *       the entry, for positions bought inside the period);</li>
 *   <li>trades closed inside the period: their profit or loss, against the amount invested in
 *       them. A trade opened before the period is counted from its entry.</li>
 * </ul>
 * Cash and deposits are not part of it, so it measures the trades, not the account.
 */
final class PeriodReturn {

    double percent;
    double pnl;
    /** The money the return is measured against. */
    double base;
    int openCount;
    int closedCount;
    /** Open positions that could not be priced for the whole period (counted as unchanged). */
    int unpriced;
    long startMillis;

    private PeriodReturn() {}

    static long startOfPeriod(int days) {
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        start.add(Calendar.DAY_OF_YEAR, -Math.max(1, days));
        return start.getTimeInMillis();
    }

    /** Fetches quotes: call from a background thread. */
    static PeriodReturn calculate(List<StockData> open, List<StockData> closed, int days) {
        PeriodReturn out = new PeriodReturn();
        long start = startOfPeriod(days);
        long now = System.currentTimeMillis();
        out.startMillis = start;

        PortfolioDailyPerformance.Result result =
                PortfolioDailyPerformance.calculate(open, closed, start, now, true);
        out.pnl = result.dailyPnl;
        out.base = result.marketValue - result.dailyPnl;
        out.openCount = result.valuedPositions;
        out.unpriced = result.positionsWithoutAmount;

        if (closed != null) {
            for (StockData trade : closed) {
                if (trade == null || trade.closedAt < start || trade.tradeAmount <= 0) continue;
                out.pnl += StockData.calculateProfitLoss(trade);
                out.base += trade.tradeAmount;
                out.closedCount++;
            }
        }
        out.percent = out.base > 0 ? out.pnl / out.base * 100.0 : 0.0;
        return out;
    }
}
