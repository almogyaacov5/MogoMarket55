package com.mogomarket.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the position screen of a broker app (built around Blink's "my holdings" card) from the
 * text recognized in a screenshot. The recognizer cannot read the Hebrew labels and does not
 * promise a line order, so the numbers are identified by how they fit together.
 */
public class TradeScreenshotParser {

    public static class ParsedTrade {
        public String symbol;
        public double shares;
        /** Average buy price, or 0 when it could not be identified. */
        public double buyPrice;
        public double tradeAmount;

        public ParsedTrade() {}

        public ParsedTrade(String symbol, double shares, double buyPrice, double tradeAmount) {
            this.symbol = symbol;
            this.shares = shares;
            this.buyPrice = buyPrice;
            this.tradeAmount = tradeAmount;
        }
    }

    /** Capital words of the phone's status bar and the broker screen that are not tickers. */
    private static final List<String> NOT_TICKERS =
            Arrays.asList("LTE", "VOLTE", "NR", "SIM", "ESIM", "USD", "ILS", "AM", "PM");
    private static final Pattern TICKER_LINE =
            Pattern.compile("^([^A-Za-z0-9$]*)([A-Z]{1,5}(?:\\.[A-Z])?)$");
    private static final Pattern BACK_ARROW = Pattern.compile("[<‹〈«←く]");
    private static final Pattern DOLLARS =
            Pattern.compile("\\$\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)");
    private static final Pattern PLAIN_NUMBER = Pattern.compile("[0-9][0-9,]*(?:\\.[0-9]+)?");
    private static final Pattern PERCENT = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*%");

    public static ParsedTrade parse(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }

        ParsedTrade trade = new ParsedTrade();
        trade.symbol = findSymbol(text);
        if (trade.symbol == null) return null;

        List<Double> dollars = new ArrayList<>();
        Matcher money = DOLLARS.matcher(text);
        while (money.find()) dollars.add(number(money.group(1)));

        // Share counts are the numbers without "$", "%" or ":" around them.
        List<Double> fractions = new ArrayList<>();
        List<Double> wholes = new ArrayList<>();
        for (String token : DOLLARS.matcher(text).replaceAll(" ").split("\\s+")) {
            if (!PLAIN_NUMBER.matcher(token).matches()) continue;
            (token.contains(".") ? fractions : wholes).add(number(token));
        }

        List<Double> percents = new ArrayList<>();
        Matcher percent = PERCENT.matcher(text);
        while (percent.find()) percents.add(number(percent.group(1)));

        if (!matchPosition(trade, fractions, dollars, percents)
                && !matchPosition(trade, wholes, dollars, percents)
                && !fractions.isEmpty()) {
            // Better to leave the price empty than to guess it.
            trade.shares = fractions.get(0);
        }
        return trade;
    }

    /** The ticker next to the back arrow, otherwise the first capital word that can be one. */
    private static String findSymbol(String text) {
        String first = null;
        String singleLetter = null;
        for (String line : text.split("\n")) {
            Matcher match = TICKER_LINE.matcher(line.trim());
            if (!match.matches() || NOT_TICKERS.contains(match.group(2))) continue;
            String word = match.group(2);
            if (BACK_ARROW.matcher(match.group(1)).find()) return word;
            // Round icons are often read as a lone "O", so longer words win.
            if (word.length() == 1) {
                if (singleLetter == null) singleLetter = word;
            } else if (first == null) {
                first = word;
            }
        }
        return first != null ? first : singleLetter;
    }

    /**
     * Finds the share count and average price for which shares x price differs from one of the
     * amounts (the position's value) by another one (the profit or loss). This works for a gain
     * and for a loss, whatever sign the recognizer saw.
     */
    private static boolean matchPosition(ParsedTrade trade, List<Double> shareCounts,
                                         List<Double> dollars, List<Double> percents) {
        double bestChange = Double.MAX_VALUE;
        boolean bestConfirmed = false;
        for (double shares : shareCounts) {
            for (int p = 0; p < dollars.size(); p++) {
                double cost = shares * dollars.get(p);
                if (cost <= 0) continue;
                // The screen rounds both the price and the share count.
                double tolerance = Math.max(0.25, cost * 0.0002);
                for (int v = 0; v < dollars.size(); v++) {
                    if (v == p) continue;
                    double difference = Math.abs(dollars.get(v) - cost);
                    // With one share, price and value are interchangeable: prefer the reading
                    // whose percentage is on the screen, then the smaller change.
                    boolean confirmed = false;
                    for (double shown : percents) {
                        if (Math.abs(difference / cost * 100 - shown) <= 0.05) confirmed = true;
                    }
                    if (bestConfirmed && !confirmed) continue;
                    if (bestConfirmed == confirmed && difference / cost >= bestChange) continue;
                    for (int g = 0; g < dollars.size(); g++) {
                        if (g == p || g == v
                                || Math.abs(difference - dollars.get(g)) > tolerance) continue;
                        bestChange = difference / cost;
                        bestConfirmed = confirmed;
                        trade.shares = shares;
                        trade.buyPrice = dollars.get(p);
                        trade.tradeAmount = Math.round(cost * 100.0) / 100.0;
                        break;
                    }
                }
            }
        }
        return bestChange < Double.MAX_VALUE;
    }

    private static double number(String value) {
        return Double.parseDouble(value.replace(",", ""));
    }
}
