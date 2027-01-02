package com.mogomarket.app;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.GregorianCalendar;

public class PositionMathTest {

    private static StockData position(float buy, float now, double amount) {
        StockData stock = new StockData("TEST", buy, now);
        stock.tradeAmount = amount;
        return stock;
    }

    @Test
    public void knownExamples() {
        // 10 shares bought at 150, now 180: +$300, +20%.
        assertEquals(10, PositionMath.quantity(150, 1500, 0), 1e-9);
        assertEquals(300, PositionMath.gain(150, 180, 10), 1e-9);
        assertEquals(20, PositionMath.gainPercent(150, 180), 1e-9);
        // 4 shares from 250 to 200: -$200, -20%.
        assertEquals(-200, PositionMath.gain(250, 200, 4), 1e-9);
        assertEquals(-20, PositionMath.gainPercent(250, 200), 1e-9);
        assertEquals(1800, position(150, 180, 1500).valueNow(), 0.01);
    }

    @Test
    public void aMissingPriceIsNeverZeroPercent() {
        assertTrue(Double.isNaN(PositionMath.gainPercent(0, 180)));
        assertTrue(Double.isNaN(PositionMath.gainPercent(150, 0)));
        assertTrue(Double.isNaN(PositionMath.gain(0, 180, 10)));
        assertTrue(Double.isNaN(PositionMath.gain(150, 180, PositionMath.quantity(150, 0, 0))));
        // No amount, but the number of shares is known.
        assertEquals(300, PositionMath.gain(150, 180, PositionMath.quantity(150, 0, 10)), 1e-9);
    }

    @Test
    public void aSplitDoesNotLookLikeALoss() {
        // Bought one share at 1,200; it split 10 for 1 and one share is now 130: +8.33%.
        StockData stock = position(1200, 130, 1200);
        stock.splitFactor = PositionMath.splitFactor(10, 1200, 119);
        assertEquals(10, stock.splitFactor, 0);
        assertEquals(1300, stock.valueNow(), 0.01);
        assertEquals(8.333, PositionMath.gainPercent(stock.buyPrice, stock.comparablePrice()), 0.001);
        // A reverse split, 1 for 10: bought at 2, one share is now 15 = 1.5 before it.
        assertEquals(0.1, PositionMath.splitFactor(0.1, 2, 19.5), 0);
    }

    @Test
    public void aBuyPriceAlreadyCorrectedIsLeftAlone() {
        assertEquals(1, PositionMath.splitFactor(10, 120, 119), 0);
        assertEquals(1, PositionMath.splitFactor(1, 1200, 119), 0);
        assertEquals(1, PositionMath.splitFactor(10, 1200, Double.NaN), 0);
    }

    @Test
    public void agorotAndShekels() {
        StockData typedInShekels = position(35.2f, 3696, 1000);
        typedInShekels.quoteCurrency = "ILA";
        assertEquals(5, PositionMath.gainPercent(35.2, typedInShekels.comparablePrice()), 0.001);
        StockData typedInAgorot = position(3520, 3696, 1000);
        typedInAgorot.quoteCurrency = "ILA";
        assertEquals(5, PositionMath.gainPercent(3520, typedInAgorot.comparablePrice()), 0.001);
        // Dollars are never divided, however far the price moved.
        assertEquals(1, PositionMath.unitFactor("USD", 1, 100), 0);
    }

    @Test
    public void closingAfterASplitKeepsTheProfitRight() {
        StockData stock = position(1200, 130, 1200);
        stock.shares = 1;
        assertFalse(PositionMath.typedBeforeSplit(130, 131, 10));
        assertTrue(PositionMath.typedBeforeSplit(1300, 131, 10));
        stock.toTodaysUnits(10);
        stock.sellPrice = 130;
        assertEquals(120, stock.buyPrice, 0.001);
        assertEquals(10, stock.shares, 0.001);
        assertEquals(1200, stock.buyPriceBeforeSplit, 0.001);
        assertEquals(100, StockData.calculateProfitLoss(stock), 0.01);
    }

    @Test
    public void previousCloseWhenYahooLeavesTheNewestDayOut() {
        long day = 86400;
        long open = 14 * 3600 + 1800;
        long[] times = {100 * day + open, 101 * day + open, 102 * day + open};
        double[] closes = {50, 51, 52};
        // Price of day 102: the close before it is day 101.
        assertArrayEquals(new double[]{52, 51},
                YahooQuoteMath.lastCloses(times, closes, 102 * day + 20 * 3600, 0), 0);
        // Price of day 103, whose candle is missing: the close before it is day 102.
        assertArrayEquals(new double[]{52, 52},
                YahooQuoteMath.lastCloses(times, closes, 103 * day + 20 * 3600, 0), 0);
        // The newest candle is there but empty.
        closes[2] = Double.NaN;
        assertArrayEquals(new double[]{51, 51},
                YahooQuoteMath.lastCloses(times, closes, 102 * day + 20 * 3600, 0), 0);
    }

    @Test
    public void everySummaryCoversTheTimeSinceTheOneBefore() {
        Calendar tuesday = new GregorianCalendar(2027, Calendar.JANUARY, 5, 8, 0);
        long[] window = DailySummaryEmailService.reportWindow(tuesday);
        // 1 January is a holiday: Saturday the 2nd sends nothing, so Friday the 1st was the last.
        assertEquals(new GregorianCalendar(2027, Calendar.JANUARY, 1).getTimeInMillis(), window[0]);
        assertEquals(new GregorianCalendar(2027, Calendar.JANUARY, 5).getTimeInMillis(), window[1]);
        Calendar wednesday = new GregorianCalendar(2027, Calendar.JANUARY, 6, 8, 0);
        assertEquals(new GregorianCalendar(2027, Calendar.JANUARY, 5).getTimeInMillis(),
                DailySummaryEmailService.reportWindow(wednesday)[0]);
    }

    @Test
    public void breadthPercentsAddUpTo100() {
        assertArrayEquals(new int[]{34, 33, 33}, MarketBreadth.percents(1, 1, 1));
        int[] real = MarketBreadth.percents(311, 187, 5);
        assertArrayEquals(new int[]{62, 37, 1}, real);
        assertEquals(100, Arrays.stream(real).sum());
        MarketBreadth.Result result = new MarketBreadth.Result();
        result.count(101, 100);
        result.count(99, 100);
        result.count(100.001, 100);
        result.count(100, Double.NaN);
        assertEquals("1 1 1 3", result.up + " " + result.down + " " + result.same + " " + result.priced());
    }
}
