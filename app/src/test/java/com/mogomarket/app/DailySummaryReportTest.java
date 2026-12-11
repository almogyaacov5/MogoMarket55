package com.mogomarket.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DailySummaryReportTest {

    private static DailySummaryReport.Input portfolioInput(boolean hebrew) {
        DailySummaryReport.Input in = new DailySummaryReport.Input();
        in.hebrew = hebrew;
        in.dateTitle = "11.12.2026";
        in.enabledItems.add(DailySummaryReport.ITEM_PORTFOLIO);
        in.portfolio.valuedPositions = 1;
        in.portfolio.dailyPnl = 120;
        in.portfolio.dailyReturnPercent = 0.97;
        return in;
    }

    @Test
    public void hebrewSummaryKeepsTheSignInFrontOfTheNumber() {
        DailySummaryReport.Rendered out = DailySummaryReport.build(portfolioInput(true));

        assertTrue(out.html.contains("‎+$120.00‎"));
        assertTrue(out.html.contains("‎+0.97%‎"));
        assertTrue(out.text.contains("‎+$120.00‎"));
    }

    @Test
    public void englishSummaryHasNoDirectionMarks() {
        DailySummaryReport.Rendered out = DailySummaryReport.build(portfolioInput(false));

        assertFalse(out.html.contains("‎"));
        assertFalse(out.text.contains("‎"));
    }
}
