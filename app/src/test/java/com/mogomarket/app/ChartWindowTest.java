package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class ChartWindowTest {
    @Test
    public void theChangeIsMeasuredFromTheCloseBeforeTheRange() {
        java.util.List<Long> days = daily(10);
        java.util.List<Float> closes = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) closes.add(100f + i);
        // One day: yesterday's close. Five days: the close before them. All: the first open.
        assertEquals(108f, ChartWindow.rangeBase(days, closes, 99f, "1d", false, 108f), 0f);
        assertEquals(104f, ChartWindow.rangeBase(days, closes, 99f, "5d", false, 108f), 0f);
        assertEquals(99f, ChartWindow.rangeBase(days, closes, 99f, "max", false, 108f), 0f);
    }

    @Test
    public void weeklyCandlesDoNotTurnFiveDaysIntoFiveWeeks() {
        java.util.List<Long> weeks = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) weeks.add(i * 7L * 86_400_000L);
        assertEquals(9, ChartWindow.startIndex(weeks, "5d", false));
        assertEquals(9, ChartWindow.lastDayStart(weeks));
    }

    private static final long DAY = 24L * 60 * 60 * 1000;

    private static List<Long> daily(int count) {
        List<Long> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(20_000L * DAY + i * DAY);
        return out;
    }

    @Test
    public void opensOnTheChosenRangeAndKeepsOlderHistory() {
        assertEquals(400 - 365, ChartWindow.startIndex(daily(400), "1y", false), 1);
        assertEquals(399, ChartWindow.startIndex(daily(400), "1d", false));
        assertEquals(395, ChartWindow.startIndex(daily(400), "5d", false));
        assertEquals(0, ChartWindow.startIndex(daily(400), "max", false));
        assertEquals(0, ChartWindow.startIndex(daily(10), "1y", false));
    }

    @Test
    public void downloadsMoreThanIsShown() {
        assertEquals("max", ChartWindow.historyRange(0));
        assertEquals("7d", ChartWindow.historyRange(1));
        assertEquals("60d", ChartWindow.historyRange(15));
        assertEquals("730d", ChartWindow.historyRange(60));
    }

    @Test
    public void aNewRangeOverTheSameCandlesIsANewView() {
        List<Long> candles = daily(400);
        String year = ChartWindow.viewKey("SPY", true, "1y", 0, candles);

        assertEquals(year, ChartWindow.viewKey("SPY", true, "1y", 0, candles));
        assertNotEquals(year, ChartWindow.viewKey("SPY", true, "1mo", 0, candles));
        assertNotEquals(year, ChartWindow.viewKey("SPY", true, "1y", -1, candles));
    }
}
