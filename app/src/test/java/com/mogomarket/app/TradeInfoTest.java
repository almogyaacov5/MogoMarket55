package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TradeInfoTest {

    @Test
    public void stopLossPercentIsMeasuredFromTheEntryPrice() {
        assertEquals(-5.0, StockData.stopLossPercent(200, 190), 1e-9);
        assertTrue(Double.isNaN(StockData.stopLossPercent(200, 0)));
        assertTrue(Double.isNaN(StockData.stopLossPercent(0, 190)));
    }

    @Test
    public void updateNoticeShowsOncePerDayAndOnlyForANewerVersion() {
        assertTrue(AppUpdateNotice.shouldShow(36, 35, 0, "", "20261211"));
        assertFalse(AppUpdateNotice.shouldShow(35, 35, 0, "", "20261211"));
        assertFalse(AppUpdateNotice.shouldShow(36, 35, 36, "20261211", "20261211"));
        assertTrue(AppUpdateNotice.shouldShow(36, 35, 36, "20261210", "20261211"));
    }
}
