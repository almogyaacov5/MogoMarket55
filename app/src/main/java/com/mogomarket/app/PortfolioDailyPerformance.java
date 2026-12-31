package com.mogomarket.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PortfolioDailyPerformance {

    /** One open position: how much it moved today and since entry. */
    public static class Position {
        public String symbol;
        public double value;
        public double dailyPnl;
        public double dailyPercent;
        public double totalPnl;
        public double totalPercent;
        /** False when no price could be loaded: its figures are not shown. */
        public boolean priced = true;
    }

    public static class Result {
        public List<Position> positions = new ArrayList<>();
        public double profitLoss;          // same as dailyPnl (kept for older callers)
        public double totalPnl;            // unrealized P&L since entry
        public double dailyPnl;            // today's change in dollars
        public double dailyReturnPercent;  // today's change in percent
        public double marketValue;         // current value of counted positions
        public double invested;            // amount put into counted positions
        public int valuedPositions;
        public int positionsWithoutAmount;
        public double cash;                // cash balance of the portfolio
        public double realizedPnl;         // profit of every closed trade, after fees and taxes
        /** Positions whose price could not be loaded just now. */
        public int positionsWithoutPrice;

        /** The figure at the top of the Portfolio screen. */
        public double accountValue() {
            return marketValue + cash;
        }

        /** Open and closed trades together, like Total Return on the Portfolio screen. */
        public double allTimePnl() {
            return totalPnl + realizedPnl;
        }

        public Result() {}
    }

    public static double calculatePnl(double portfolioValue, double positionValue, double prevPrice, double currPrice) {
        if (positionValue == 0) return 0;
        return (currPrice - prevPrice) * (portfolioValue / positionValue);
    }

    public static Result calculate(List<StockData> openTrades, List<StockData> closedTrades, double initialCash) {
        return calculate(openTrades, closedTrades, 0L, 0L);
    }

    /**
     * Daily P&L of the open positions, computed like the Portfolio screen does: the value of
     * each position now, minus its value at the previous close. Fetches live quotes, so call it
     * from a background thread.
     */
    public static Result calculate(List<StockData> openTrades, List<StockData> closedTrades,
                                   long startTimestamp, long endTimestamp) {
        return calculate(openTrades, closedTrades, startTimestamp, endTimestamp, false);
    }

    /**
     * With {@code weekly} the "daily" fields hold the change since {@code startTimestamp}
     * (the start of the week) instead of since the previous close. A position opened during
     * the week is measured from its entry.
     */
    public static Result calculate(List<StockData> openTrades, List<StockData> closedTrades,
                                   long startTimestamp, long endTimestamp, boolean weekly) {
        Result result = new Result();
        if (openTrades == null) return result;

        List<StockData> counted = new ArrayList<>();
        List<DailySummaryReport.Quote> quotes = new ArrayList<>();
        for (StockData stock : openTrades) {
            if (stock == null) continue;
            if (stock.buyPrice <= 0 || stock.tradeAmount <= 0) {
                result.positionsWithoutAmount++;
                continue;
            }
            counted.add(stock);
            // Crypto pairs (BINANCE:XXX) come from Binance, everything else from Yahoo.
            DailySummaryReport.Quote quote = new DailySummaryReport.Quote(
                    stock.symbol == null ? "" : stock.symbol, quoteSymbol(stock.symbol));
            if (weekly) quote.changeSince = startTimestamp;
            quotes.add(quote);
        }
        List<DailySummaryReport.Quote> toLoad = new ArrayList<>();
        for (DailySummaryReport.Quote q : quotes) if (!q.symbol.isEmpty()) toLoad.add(q);
        DailySummaryReport.loadAll(toLoad);

        double previousValueSum = 0;
        for (int i = 0; i < counted.size(); i++) {
            StockData stock = counted.get(i);
            DailySummaryReport.Quote q = quotes.get(i);

            // Never the price saved with the trade: that is the one it was added with.
            stock.currentPrice = q.ok() ? (float) q.price : 0;
            double value = stock.valueNow();
            double dayPercent = 0;
            double previousValue = value;
            if (!q.ok()) {
                result.positionsWithoutPrice++;
            } else if (weekly && stock.openedAt > 0 && stock.openedAt >= startTimestamp) {
                // Bought this week: the whole move since entry belongs to this week.
                previousValue = stock.tradeAmount;
                dayPercent = (value / stock.tradeAmount - 1.0) * 100.0;
            } else {
                dayPercent = q.changePercent;
                previousValue = value - DailyQuoteMath.dailyChange(value, dayPercent);
            }

            Position position = new Position();
            position.symbol = stock.symbol == null ? "N/A" : stock.symbol;
            position.priced = q.ok();
            position.value = value;
            position.dailyPnl = value - previousValue;
            position.dailyPercent = dayPercent;
            position.totalPnl = value - stock.tradeAmount;
            position.totalPercent = (value / stock.tradeAmount - 1.0) * 100.0;
            result.positions.add(position);

            result.invested += stock.tradeAmount;
            result.marketValue += value;
            result.totalPnl += value - stock.tradeAmount;
            result.dailyPnl += value - previousValue;
            previousValueSum += previousValue;
            result.valuedPositions++;
        }
        if (closedTrades != null) {
            for (StockData trade : closedTrades) {
                if (trade != null) result.realizedPnl += StockData.calculateProfitLoss(trade);
            }
        }
        result.profitLoss = result.dailyPnl;
        result.dailyReturnPercent = previousValueSum > 0
                ? result.dailyPnl / previousValueSum * 100.0 : 0.0;
        return result;
    }

    /** The symbol to ask Yahoo for, or a "BINANCE:PAIR". */
    static String quoteSymbol(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toUpperCase(Locale.US);
        if ("SPX".equals(s) || "^SPX".equals(s) || "GSPC".equals(s)) return "^GSPC";
        String mapped = ChartFragment.FOREX_MAP.get(s);
        if (mapped != null) return mapped;
        String crypto = ChartFragment.CRYPTO_MAP.get(s);
        if (crypto != null) return crypto;
        if (s.contains(":")) return s;
        String yahoo = YahooQuoteFallback.toYahooSymbol(s);
        return yahoo != null ? yahoo : s;
    }
}
