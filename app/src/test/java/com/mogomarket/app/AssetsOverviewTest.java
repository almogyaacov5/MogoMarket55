package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AssetsOverviewTest {

    @Test
    public void totalConvertsShekelsToDollars() {
        assertEquals(2000.0, AssetsOverview.totalUsd(1000, 3500, 3.5), 0.0001);
    }

    @Test
    public void totalIsUnknownWithoutAnExchangeRate() {
        assertTrue(Double.isNaN(AssetsOverview.totalUsd(1000, 3500, 0)));
        assertTrue(Double.isNaN(AssetsOverview.totalUsd(1000, 3500, Double.NaN)));
    }

    @Test
    public void heroModeDefaultsToStocks() {
        assertEquals(AssetsOverview.HeroMode.STOCKS, AssetsOverview.parseMode(""));
        assertEquals(AssetsOverview.HeroMode.TOTAL, AssetsOverview.parseMode("TOTAL"));
    }
}
