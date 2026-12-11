package com.mogomarket.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TradeScreenshotParserTest {

    private static void assertSpyPosition(TradeScreenshotParser.ParsedTrade trade) {
        assertEquals("SPY", trade.symbol);
        assertEquals(7.7155, trade.shares, 0.00001);
        assertEquals(739.33, trade.buyPrice, 0.001);
        assertEquals(5704.30, trade.tradeAmount, 0.001);
    }

    @Test
    public void statusBarWordsAreNotTakenAsTheTicker() {
        assertSpyPosition(TradeScreenshotParser.parse(
                "35%\n4G+\nVo)\nLTE\nO\n13:54\n< SPY\ni\n10:00 11:45 13:30 15:30\n"
                        + "1D\n1W\n1M\n3M\n1Y\n5Y\n7.7155\n$5,862.31\n$739.33\n92.09%\n"
                        + "$0.00 (0%)\n$158.04 (2.77%)"));
    }

    @Test
    public void losingPositionKeepsTheRealBuyPrice() {
        assertSpyPosition(TradeScreenshotParser.parse(
                "SPY\n7.7155\n$5,546.23\n$739.33\n92.09%\n-$12.00 (-0.2%)\n-$158.04 (-2.77%)"));
    }

    @Test
    public void lineOrderAndMergedColumnsDoNotMatter() {
        assertSpyPosition(TradeScreenshotParser.parse(
                "SPY\n$158.04 (2.77%)\n$739.33 92.09%\n$5,862.31 7.7155\n$0.00 (0%)"));
    }

    @Test
    public void oneWholeShareIsNotConfusedWithTheProfit() {
        TradeScreenshotParser.ParsedTrade trade = TradeScreenshotParser.parse(
                "AAPL\n1\n$210.00\n$200.00\n$10.00 (5%)");

        assertEquals(1, trade.shares, 0.00001);
        assertEquals(200, trade.buyPrice, 0.001);
    }

    @Test
    public void priceIsLeftEmptyWhenTheNumbersDoNotAddUp() {
        TradeScreenshotParser.ParsedTrade trade = TradeScreenshotParser.parse(
                "SPY\n7.7155\n$5,862.31\n$158.04 (2.77%)");

        assertEquals("SPY", trade.symbol);
        assertEquals(7.7155, trade.shares, 0.00001);
        assertEquals(0, trade.buyPrice, 0.001);
        assertEquals(0, trade.tradeAmount, 0.001);
    }
}
