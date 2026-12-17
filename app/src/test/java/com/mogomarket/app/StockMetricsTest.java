package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StockMetricsTest {

    @Test
    public void marketCapIsShortened() {
        assertEquals("$2.91T", StockMetrics.formatCap(2.91e12));
        assertEquals("$85.4B", StockMetrics.formatCap(85.4e9));
        assertEquals("$320M", StockMetrics.formatCap(320e6));
    }

    @Test
    public void atrColorFollowsTheSizeNextToThePrice() {
        assertEquals(StockMetrics.ATR_GREEN, StockMetrics.atrColor(1.9));
        assertEquals(StockMetrics.ATR_GREEN, StockMetrics.atrColor(2.99));
        assertEquals(StockMetrics.ATR_ORANGE, StockMetrics.atrColor(3.0));
        assertEquals(StockMetrics.ATR_ORANGE, StockMetrics.atrColor(6.0));
        assertEquals(StockMetrics.ATR_RED, StockMetrics.atrColor(6.01));
    }

    @Test
    public void atrOfSteadyCandlesIsTheirRange() {
        float[] high = new float[30];
        float[] low = new float[30];
        float[] close = new float[30];
        java.util.Arrays.fill(high, 102f);
        java.util.Arrays.fill(low, 98f);
        java.util.Arrays.fill(close, 100f);
        float[] atr = Indicators.atr(high, low, close, 14);
        assertEquals(4f, atr[29], 0.001f);
        assertTrue(Float.isNaN(atr[5]));
    }
}
