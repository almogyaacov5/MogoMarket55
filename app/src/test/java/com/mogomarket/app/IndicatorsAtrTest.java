package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IndicatorsAtrTest {
    @Test
    public void averagesTheTrueRangeAndCountsGaps() {
        float[] high = {10f, 11f, 12f, 20f};
        float[] low = {8f, 9f, 10f, 19f};
        float[] close = {9f, 10f, 11f, 19.5f};

        float[] atr = Indicators.atr(high, low, close, 3);

        assertTrue(Float.isNaN(atr[1]));
        assertEquals(2f, atr[2], 0.0001f);
        // The gap from 11 to a high of 20 is a true range of 9: (2 * 2 + 9) / 3.
        assertEquals(13f / 3f, atr[3], 0.0001f);
    }
}
