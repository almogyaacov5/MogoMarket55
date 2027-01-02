package com.mogomarket.app;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The arithmetic of a trade plan. It only reports numbers the user typed; it never gives advice. */
final class TradePlan {
    /** The six questions of the plan. */
    enum Field { SETUP_REASON, PLANNED_ENTRY, STOP_LOSS, TARGET, RISK_REWARD, HORIZON }

    /** Nothing in the plan is required. To make a field required, add it here. */
    static final Set<Field> REQUIRED = EnumSet.noneOf(Field.class);

    static final String DAY_TRADE = "DAY_TRADE";
    static final String SWING = "SWING";
    static final String INVESTMENT = "INVESTMENT";
    static final String[] HORIZONS = {DAY_TRADE, SWING, INVESTMENT};

    static final String FILL_HINT = "Fill entry, stop and target to see the ratio";
    static final String SMALL_REWARD =
            "The potential reward is smaller than the risk, based on the numbers you entered";

    private TradePlan() { }

    /** Prices as typed; 0 = not filled. The app is long-only, so a stop belongs below the entry. */
    static final class Numbers {
        final double entry;
        final double stop;
        final double target;
        /** True when the entry is the real buy price, because no planned entry was typed. */
        final boolean fromBuyPrice;

        Numbers(double plannedEntry, double buyPrice, double stop, double target) {
            fromBuyPrice = !(plannedEntry > 0) && buyPrice > 0;
            entry = plannedEntry > 0 ? plannedEntry : Math.max(0, buyPrice);
            this.stop = Math.max(0, stop);
            this.target = Math.max(0, target);
        }

        /** The names of what does not add up, in English, for the user to see. */
        List<String> warnings() {
            List<String> all = new ArrayList<>();
            if (entry > 0 && stop > 0 && stop == entry) {
                all.add("Stop loss equals the entry price");
            } else if (entry > 0 && stop > entry) {
                all.add("Stop loss is above the entry price");
            }
            if (entry > 0 && target > 0 && target == entry) {
                all.add("Target equals the entry price");
            } else if (entry > 0 && target > 0 && target < entry) {
                all.add("Target is below the entry price");
            }
            return all;
        }

        /** Reward divided by risk, or NaN when it cannot be told. Never negative. */
        double ratio() {
            if (!(entry > 0) || !(stop > 0) || !(target > 0) || !(stop < entry)
                    || !(target > entry)) return Double.NaN;
            double ratio = (target - entry) / (entry - stop);
            return Double.isInfinite(ratio) ? Double.NaN : ratio;
        }

        /** -5 = the stop is 5% below the entry; NaN when it does not apply. */
        double riskPercent() {
            return entry > 0 && stop > 0 && stop < entry ? (stop - entry) / entry * 100 : Double.NaN;
        }

        double rewardPercent() {
            return entry > 0 && target > entry ? (target - entry) / entry * 100 : Double.NaN;
        }
    }

    static Numbers numbers(StockData t) {
        return new Numbers(t.plannedEntryPrice == null ? 0 : t.plannedEntryPrice, t.buyPrice,
                t.stopLossPrice, t.targetPrice);
    }

    /** "1 : 2.35", "1 : 3"; "—" for NaN. */
    static String ratioText(double ratio) {
        return Double.isNaN(ratio) ? "—" : "1 : " + trim(ratio);
    }

    static String percentText(double percent) {
        return (percent < 0 ? "-" : "+") + trim(Math.round(Math.abs(percent) * 10) / 10.0) + "%";
    }

    private static String trim(double value) {
        String s = String.format(Locale.US, "%.2f", value);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** How many of the six are filled; the ratio counts when it can be calculated. */
    static int filled(String reason, double plannedEntry, Numbers n, String horizon) {
        return (blank(reason) ? 0 : 1) + (plannedEntry > 0 ? 1 : 0) + (n.stop > 0 ? 1 : 0)
                + (n.target > 0 ? 1 : 0) + (Double.isNaN(n.ratio()) ? 0 : 1)
                + (horizonLabel(horizon) == null ? 0 : 1);
    }

    static int filled(StockData t) {
        // The buy price the user already gave answers "at what price", once there is a plan.
        Numbers n = numbers(t);
        double entry = t.plannedEntryPrice != null && t.plannedEntryPrice > 0
                ? t.plannedEntryPrice : hasAny(t) ? n.entry : 0;
        return filled(t.setupReason, entry, n, t.timeHorizon);
    }

    /** Null for anything but the three known values. */
    static String horizonLabel(String horizon) {
        if (DAY_TRADE.equals(horizon)) return "Day trade";
        if (SWING.equals(horizon)) return "Swing";
        if (INVESTMENT.equals(horizon)) return "Investment";
        return null;
    }

    /** True when the user wrote any of it; the ratio alone does not count, it is calculated. */
    static boolean hasAny(StockData t) {
        return !blank(t.setupReason) || !blank(t.targetReason) || !blank(t.entryStrategy)
                || t.plannedEntryPrice != null && t.plannedEntryPrice > 0
                || t.stopLossPrice > 0 || t.targetPrice > 0 || horizonLabel(t.timeHorizon) != null;
    }

    /** Null for an empty text, so an old record and a cleared field look the same. */
    static String clean(CharSequence text) {
        String s = text == null ? "" : text.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /** 0 for empty, NaN for something that is not a positive number. Accepts "1,5" as 1.5. */
    static double price(CharSequence text) {
        String s = text == null ? "" : text.toString().trim();
        if (s.isEmpty()) return 0;
        if (s.indexOf(',') >= 0) {
            s = s.indexOf('.') >= 0 ? s.replace(",", "") : s.replace(',', '.');
        }
        try {
            double value = Double.parseDouble(s);
            return value > 0 && value < Float.MAX_VALUE ? value : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** The result of the closed trades of one horizon. */
    static final class HorizonStats {
        final String horizon;
        int trades;
        int wins;
        double totalPnl;

        HorizonStats(String horizon) { this.horizon = horizon; }

        double winRate() { return trades == 0 ? Double.NaN : wins * 100.0 / trades; }
        double averagePnl() { return trades == 0 ? Double.NaN : totalPnl / trades; }
    }

    static List<HorizonStats> byHorizon(List<StockData> closed) {
        List<HorizonStats> all = new ArrayList<>();
        for (String horizon : HORIZONS) {
            HorizonStats s = new HorizonStats(horizon);
            for (StockData t : closed) {
                if (t == null || !horizon.equals(t.timeHorizon)) continue;
                double pnl = StockData.calculateProfitLoss(t);
                s.trades++;
                s.totalPnl += pnl;
                if (pnl > 0) s.wins++;
            }
            if (s.trades > 0) all.add(s);
        }
        return all;
    }

    /** {average ratio, number of trades it is based on}. */
    static double[] averageRatio(List<StockData> closed) {
        double sum = 0;
        int count = 0;
        for (StockData t : closed) {
            double ratio = t == null ? Double.NaN : numbers(t).ratio();
            if (Double.isNaN(ratio)) continue;
            sum += ratio;
            count++;
        }
        return new double[]{count == 0 ? Double.NaN : sum / count, count};
    }
}
